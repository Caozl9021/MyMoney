package io.github.mymoney.data.ledgersync

import android.content.Context
import androidx.room.withTransaction
import io.github.mymoney.data.AppDb
import io.github.mymoney.data.AssetAccount
import io.github.mymoney.data.AssetEntry
import io.github.mymoney.data.AssetStore
import io.github.mymoney.data.BillEntity
import io.github.mymoney.data.LedgerConfig
import io.github.mymoney.data.LedgerPeriodStore
import io.github.mymoney.data.MiniJson
import java.util.UUID

enum class ConflictResolutionChoice {
    KEEP_LOCAL,
    USE_REMOTE,
    KEEP_BOTH,
}

/**
 * 双向账本同步本地仓库：outbox 入队、持久化修订与 3-way 基线、全 4 类条目远端应用、
 * 冲突存取/解决与状态游标管理。
 */
object LedgerSyncRepository {

    private fun ledgerDb(context: Context) = LedgerSyncDb.get(context)
    private fun appDb(context: Context): AppDb = AppDb.get(context)

    // ---------------- outbox ----------------

    suspend fun enqueue(context: Context, entity: LedgerOutboxEntity) {
        ledgerDb(context).outbox().upsert(entity)
    }

    /** 在业务写入后调用：把一张账单的变化放入 outbox（幂等，按 itemId 覆盖旧待推送）。 */
    suspend fun enqueueBill(context: Context, bill: BillEntity, deleted: Boolean) {
        val syncId = bill.syncId
        if (syncId.isBlank()) return
        val operation = if (deleted) "delete" else "put"
        val payload: Map<String, Any?> =
            if (deleted) linkedMapOf("syncId" to syncId) else LedgerPayloadCodec.encodeBill(bill)
        enqueueItem(context, "bill:$syncId", LedgerItemKind.BILL, operation, payload, bill.updatedAt)
    }

    suspend fun enqueueAccount(context: Context, account: AssetAccount, deleted: Boolean = false) {
        if (account.id.isBlank()) return
        enqueueItem(
            context,
            "account:${account.id}",
            LedgerItemKind.ACCOUNT,
            if (deleted) "delete" else "put",
            if (deleted) linkedMapOf("syncId" to account.id) else LedgerPayloadCodec.encodeAccount(account),
            account.updatedAt,
        )
    }

    suspend fun enqueueEntry(context: Context, entry: AssetEntry, deleted: Boolean = false) {
        if (entry.id.isBlank()) return
        val effectiveUpdatedAt = if (entry.updatedAt > 0L) {
            entry.updatedAt
        } else {
            maxOf(entry.createdAt, System.currentTimeMillis())
        }
        val effectiveEntry = if (entry.updatedAt > 0L) entry else entry.copy(updatedAt = effectiveUpdatedAt)
        enqueueItem(
            context,
            "entry:${entry.id}",
            LedgerItemKind.ENTRY,
            if (deleted) "delete" else "put",
            if (deleted) linkedMapOf("syncId" to entry.id) else LedgerPayloadCodec.encodeEntry(effectiveEntry),
            effectiveUpdatedAt,
        )
    }

    /** 记账周期起始日 + 支出/收入分类树，整体作为一个 meta:config 条目。 */
    suspend fun enqueueMeta(context: Context) {
        LedgerConfig.init(context)
        val payload = LedgerPayloadCodec.encodeMeta(
            monthStartDay = LedgerPeriodStore.read(context),
            expenseGroups = LedgerConfig.expenseGroups,
            incomeGroups = LedgerConfig.incomeGroups,
            updatedAt = System.currentTimeMillis(),
        )
        enqueueItem(
            context,
            "meta:config",
            LedgerItemKind.META,
            "put",
            payload,
            (payload["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
        )
    }

    private suspend fun enqueueItem(
        context: Context,
        itemId: String,
        itemKind: String,
        operation: String,
        payload: Map<String, Any?>,
        contentUpdatedAt: Long,
    ) {
        val baseRev = ledgerDb(context).revisions().get(itemId)?.revision ?: 0L
        requeueWithBase(context, itemId, itemKind, operation, payload, contentUpdatedAt, baseRev)
    }

    suspend fun requeueWithBase(
        context: Context,
        itemId: String,
        itemKind: String,
        operation: String,
        payload: Map<String, Any?>,
        contentUpdatedAt: Long,
        baseRevision: Long,
    ) {
        val request = linkedMapOf<String, Any?>(
            "itemId" to itemId,
            "itemKind" to itemKind,
            "operation" to operation,
            "schemaVersion" to 1,
            "contentUpdatedAt" to contentUpdatedAt,
            "payload" to payload,
        )
        ledgerDb(context).outbox().replaceForItem(
            itemId,
            LedgerOutboxEntity(
                operationId = UUID.randomUUID().toString(),
                itemId = itemId,
                itemKind = itemKind,
                baseRevision = baseRevision,
                requestJson = MiniJson.encode(request),
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun pendingOutbox(context: Context): List<LedgerOutboxEntity> =
        ledgerDb(context).outbox().byStatus(LedgerOutboxEntity.STATUS_PENDING)

    suspend fun outboxItem(context: Context, itemId: String): LedgerOutboxEntity? =
        ledgerDb(context).outbox().byItem(itemId)

    suspend fun pendingCount(context: Context): Int =
        ledgerDb(context).outbox().count(LedgerOutboxEntity.STATUS_PENDING)

    suspend fun markSynced(context: Context, operationId: String) {
        ledgerDb(context).outbox().delete(operationId)
    }

    suspend fun markFailed(context: Context, operationId: String, error: String) {
        ledgerDb(context).outbox().updateStatus(operationId, LedgerOutboxEntity.STATUS_FAILED, error.take(500))
    }

    suspend fun updateOutboxBaseRevision(context: Context, itemId: String, revision: Long) {
        ledgerDb(context).outbox().setBaseRevision(itemId, revision)
    }

    suspend fun clearOutboxForItem(context: Context, itemId: String) {
        ledgerDb(context).outbox().deleteByItem(itemId)
    }

    suspend fun pendingForItem(context: Context, itemId: String): Boolean =
        ledgerDb(context).outbox().byItem(itemId) != null

    // ---------------- 持久化修订与 3-way 合并基线 ----------------

    suspend fun revisionOf(context: Context, itemId: String): LedgerItemRevisionEntity? =
        ledgerDb(context).revisions().get(itemId)

    suspend fun noteRevision(
        context: Context,
        itemId: String,
        itemKind: String,
        revision: Long,
        basePayloadJson: String?,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        ledgerDb(context).revisions().upsert(
            LedgerItemRevisionEntity(
                itemId = itemId,
                itemKind = itemKind,
                revision = revision,
                basePayloadJson = basePayloadJson,
                updatedAt = updatedAt,
            ),
        )
    }

    // ---------------- 冲突 ----------------

    suspend fun saveConflict(context: Context, conflict: LedgerConflictEntity) {
        ledgerDb(context).conflicts().upsert(conflict)
    }

    suspend fun conflicts(context: Context): List<LedgerConflictEntity> = ledgerDb(context).conflicts().all()

    suspend fun conflictCount(context: Context): Int = ledgerDb(context).conflicts().count()

    suspend fun clearConflict(context: Context, itemId: String) {
        ledgerDb(context).conflicts().delete(itemId)
    }

    // ---------------- 状态 ----------------

    suspend fun state(context: Context): LedgerSyncStateEntity =
        ledgerDb(context).state().get() ?: LedgerSyncStateEntity()

    suspend fun saveState(context: Context, state: LedgerSyncStateEntity) {
        ledgerDb(context).state().upsert(state)
    }

    suspend fun setCursor(context: Context, cursor: Long, lastPulledRevision: Long, lastSyncAt: Long) {
        ledgerDb(context).state().updateCursor(cursor, lastPulledRevision, lastSyncAt)
    }

    suspend fun setInitialMergeDone(context: Context, done: Boolean) {
        ledgerDb(context).state().setInitialMergeDone(done)
    }

    internal suspend fun clearLocalLedgerForSharedJoin(context: Context) {
        val db = appDb(context)
        db.withTransaction {
            db.bills().deleteAll()
            db.assets().clearEntries()
            db.assets().clearAccounts()
            db.recognitions().allOnce().forEach { rec ->
                if (rec.billId != null) db.recognitions().update(rec.copy(billId = null))
            }
        }
    }

    internal suspend fun applyAutoResolvedBill(
        context: Context,
        bill: BillEntity?,
        deleted: Boolean,
        syncId: String,
    ) {
        if (deleted || bill == null) {
            appDb(context).bills().deleteBySyncId(syncId)
        } else {
            upsertBillDirect(context, bill)
        }
    }

    suspend fun resetSyncCaches(context: Context) {
        val db = ledgerDb(context)
        db.outbox().clearAll()
        db.conflicts().clearAll()
        db.revisions().clearAll()
    }

    /** 空间/epoch 变化时重置本地同步状态与 outbox（换家庭服务/重配对场景）。 */
    suspend fun bindSpace(context: Context, spaceId: String, ledgerId: String, epoch: String) {
        val current = state(context)
        val changed = current.spaceId != spaceId || current.epoch != epoch || current.ledgerId != ledgerId
        if (changed) {
            val switchedSpace = current.spaceId != null && current.spaceId.isNotBlank() &&
                (current.spaceId != spaceId || current.epoch != epoch)
            if (switchedSpace) {
                resetSyncCaches(context)
            }
            saveState(
                context,
                LedgerSyncStateEntity(
                    spaceId = spaceId,
                    ledgerId = ledgerId,
                    epoch = epoch,
                    cursor = 0,
                    lastPulledRevision = 0,
                    initialMergeDone = false,
                ),
            )
        }
    }

    // ---------------- 本机数据快照（供差量与冲突判断） ----------------

    suspend fun localBills(context: Context): List<BillEntity> = appDb(context).bills().listAllForSync()

    suspend fun localBillBySyncId(context: Context, syncId: String): BillEntity? =
        appDb(context).bills().bySyncId(syncId)

    suspend fun localAccountById(context: Context, id: String): AssetAccount? =
        appDb(context).assets().account(id)

    suspend fun localEntryById(context: Context, id: String): AssetEntry? =
        appDb(context).assets().entryById(id)

    fun currentMetaSnapshot(context: Context): LedgerPayloadCodec.LedgerMetaSnapshot {
        LedgerConfig.init(context)
        return LedgerPayloadCodec.LedgerMetaSnapshot(
            monthStartDay = LedgerPeriodStore.read(context),
            expenseGroups = LedgerConfig.expenseGroups,
            incomeGroups = LedgerConfig.incomeGroups,
            updatedAt = System.currentTimeMillis(),
        )
    }

    // ---------------- 应用远端（全部 4 类，均防回环） ----------------

    suspend fun applyRemoteItem(context: Context, remote: LedgerRemoteItem) {
        when (remote.itemKind) {
            LedgerItemKind.META -> applyRemoteMeta(context, remote)
            LedgerItemKind.ACCOUNT -> applyRemoteAccount(context, remote)
            LedgerItemKind.ENTRY -> applyRemoteEntry(context, remote)
            LedgerItemKind.BILL -> applyRemoteBill(context, remote)
            else -> noteRevision(context, remote.itemId, remote.itemKind, remote.revision, remote.payloadJson)
        }
    }

    suspend fun applyRemoteMeta(context: Context, remote: LedgerRemoteItem) {
        if (remote.deletedAt != null) {
            noteRevision(context, remote.itemId, LedgerItemKind.META, remote.revision, null)
            return
        }
        val payload = LedgerPayloadCodec.decodePayloadMap(remote.payloadJson) ?: return
        val meta = LedgerPayloadCodec.decodeMeta(payload, remote.contentUpdatedAt ?: System.currentTimeMillis())
        applyMetaDirect(context, meta)
        noteRevision(context, remote.itemId, LedgerItemKind.META, remote.revision, remote.payloadJson, meta.updatedAt)
    }

    internal fun applyMetaDirect(context: Context, meta: LedgerPayloadCodec.LedgerMetaSnapshot) {
        LedgerConfig.init(context)
        LedgerPeriodStore.saveFromSync(context, meta.monthStartDay)
        LedgerConfig.applyFromSync(meta.expenseGroups, meta.incomeGroups)
    }

    suspend fun applyRemoteAccount(context: Context, remote: LedgerRemoteItem) {
        val payloadMap = LedgerPayloadCodec.decodePayloadMap(remote.payloadJson)
        val accountId = (payloadMap?.get("syncId") as? String)?.takeIf { it.isNotBlank() }
            ?: remote.itemId.removePrefix("account:")
        val deleted = remote.deletedAt != null || (payloadMap?.get("deletedAt") as? Number)?.toLong() != null
        if (deleted) {
            deleteAccountDirect(context, accountId, remote.contentUpdatedAt ?: System.currentTimeMillis())
            noteRevision(context, remote.itemId, LedgerItemKind.ACCOUNT, remote.revision, null)
            return
        }
        val account = LedgerPayloadCodec.decodeAccount(
            payloadMap ?: throw IllegalArgumentException("账户同步内容为空"),
        )
        upsertAccountDirect(context, account)
        noteRevision(
            context,
            remote.itemId,
            LedgerItemKind.ACCOUNT,
            remote.revision,
            remote.payloadJson,
            account.updatedAt,
        )
    }

    internal suspend fun deleteAccountDirect(context: Context, accountId: String, now: Long) {
        val db = appDb(context)
        db.withTransaction {
            db.assets().deleteEntriesForAccount(accountId)
            db.assets().deleteAccount(accountId)
            db.bills().allOnce().filter {
                it.accountId == accountId || it.transferAccountId == accountId || it.reimburseAccountId == accountId
            }.forEach { b ->
                db.bills().update(
                    b.copy(
                        accountId = if (b.accountId == accountId) null else b.accountId,
                        transferAccountId = if (b.transferAccountId == accountId) null else b.transferAccountId,
                        reimburseAccountId = if (b.reimburseAccountId == accountId) null else b.reimburseAccountId,
                        assetLinked = false,
                        updatedAt = maxOf(b.updatedAt, now),
                    ),
                )
            }
        }
    }

    internal suspend fun upsertAccountDirect(context: Context, account: AssetAccount) {
        val db = appDb(context)
        db.withTransaction {
            val assetDao = db.assets()
            val byName = assetDao.accountByName(account.name)
            if (byName != null && byName.id != account.id) {
                // 让位避免触发 asset_accounts(name) 唯一索引崩溃
                var suffixIdx = 0
                var disambiguated = "${byName.name} (${byName.id.take(4)})"
                while (assetDao.accountByName(disambiguated) != null) {
                    suffixIdx++
                    disambiguated = "${byName.name} (${byName.id.take(4)}-$suffixIdx)"
                }
                assetDao.upsertAccount(byName.copy(name = disambiguated, updatedAt = System.currentTimeMillis()))
            }
            assetDao.upsertAccount(account)
        }
    }

    suspend fun applyRemoteEntry(context: Context, remote: LedgerRemoteItem) {
        val payloadMap = LedgerPayloadCodec.decodePayloadMap(remote.payloadJson)
        val entryId = (payloadMap?.get("syncId") as? String)?.takeIf { it.isNotBlank() }
            ?: remote.itemId.removePrefix("entry:")
        val deleted = remote.deletedAt != null || (payloadMap?.get("deletedAt") as? Number)?.toLong() != null
        if (deleted) {
            appDb(context).assets().deleteEntry(entryId)
            noteRevision(context, remote.itemId, LedgerItemKind.ENTRY, remote.revision, null)
            return
        }
        val entry = LedgerPayloadCodec.decodeEntry(
            payloadMap ?: throw IllegalArgumentException("资产流水同步内容为空"),
        )
        upsertEntryDirect(context, entry)
        noteRevision(
            context,
            remote.itemId,
            LedgerItemKind.ENTRY,
            remote.revision,
            remote.payloadJson,
            entry.updatedAt,
        )
    }

    internal suspend fun upsertEntryDirect(context: Context, entry: AssetEntry) {
        val db = appDb(context)
        var deletePendingOutboxId: String? = null
        var duplicateEntryToDelete: AssetEntry? = null
        db.withTransaction {
            val assetDao = db.assets()
            val existing = assetDao.entryById(entry.id)
            val revTarget = entry.reversalOf
            if (revTarget != null) {
                val revConflict = assetDao.entryByReversalOf(revTarget)
                if (revConflict != null && revConflict.id != entry.id) {
                    val revItemId = "entry:${revConflict.id}"
                    val revInOutbox = ledgerDb(context).outbox().byItem(revItemId) != null
                    if (revInOutbox || entry.id < revConflict.id) {
                        assetDao.deleteEntry(revConflict.id)
                        if (revInOutbox) deletePendingOutboxId = revItemId
                        else duplicateEntryToDelete = revConflict
                    } else {
                        // 当前已有更小 id 的冲销占住 reversalOf：放弃插入多余远端冲销并通知远端删除
                        duplicateEntryToDelete = entry
                        return@withTransaction
                    }
                }
            }
            if (existing != null) assetDao.updateEntry(entry) else assetDao.insertEntry(entry)
        }
        deletePendingOutboxId?.let { clearOutboxForItem(context, it) }
        duplicateEntryToDelete?.let { dup ->
            enqueueEntry(context, dup.copy(updatedAt = System.currentTimeMillis()), deleted = true)
        }
    }

    /** 应用一条远端账单：删除墓碑执行硬删；存活按 syncId 更新或插入，不再本地重复生成报销流水。 */
    suspend fun applyRemoteBill(context: Context, remote: LedgerRemoteItem) {
        val payload = LedgerPayloadCodec.decodeBillPayload(remote.payloadJson)
        val remoteDeletedAt = (payload["deletedAt"] as? Number)?.toLong()
        val syncId = (payload["syncId"] as? String)?.takeIf { it.isNotBlank() }
            ?: remote.itemId.removePrefix("bill:")
        if (remote.deletedAt != null || remoteDeletedAt != null) {
            appDb(context).bills().deleteBySyncId(syncId)
            noteRevision(context, remote.itemId, LedgerItemKind.BILL, remote.revision, null)
            return
        }
        val bill = LedgerPayloadCodec.decodeBill(payload, remote.contentUpdatedAt ?: 0L)
        upsertBillDirect(context, bill)
        noteRevision(
            context,
            remote.itemId,
            LedgerItemKind.BILL,
            remote.revision,
            remote.payloadJson,
            bill.updatedAt,
        )
    }

    internal suspend fun upsertBillDirect(context: Context, rawBill: BillEntity) {
        val dao = appDb(context).bills()
        var bill = rawBill.copy(deletedAt = null)
        val recId = bill.recognitionId
        if (recId != null) {
            val recOwner = dao.byRecognitionId(recId)
            if (recOwner != null && recOwner.syncId != bill.syncId) {
                bill = bill.copy(recognitionId = null)
            }
        }
        val existing = dao.bySyncId(bill.syncId)
        if (existing != null) {
            dao.applyRemoteBySyncId(
                syncId = bill.syncId,
                type = bill.type,
                priceCents = bill.priceCents,
                timeMillis = bill.timeMillis,
                merchant = bill.merchant,
                method = bill.method,
                orderTail = bill.orderTail,
                sourcePkg = bill.sourcePkg,
                strategy = bill.strategy,
                fingerprint = bill.fingerprint,
                createdAt = bill.createdAt,
                category = bill.category,
                subCategory = bill.subCategory,
                account = bill.account,
                note = bill.note,
                recognitionId = bill.recognitionId,
                accountId = bill.accountId,
                transferAccountId = bill.transferAccountId,
                assetLinked = bill.assetLinked,
                assetKey = bill.assetKey,
                transferFeeCents = bill.transferFeeCents,
                feeParentKey = bill.feeParentKey,
                transferAccount = bill.transferAccount,
                productName = bill.productName,
                productSource = bill.productSource,
                noteOrigin = bill.noteOrigin,
                noteTemplateSnapshot = bill.noteTemplateSnapshot,
                updatedAt = bill.updatedAt,
                deletedAt = null,
                reimburseStatus = bill.reimburseStatus,
                reimbursedAt = bill.reimbursedAt,
                reimburseAccountId = bill.reimburseAccountId,
            )
        } else {
            dao.insert(bill)
        }
    }

    /** 共享初始化完成后，为本机全要素落盘修订号与 3-way 合并基线，保障后续离线协同不丢失基线。 */
    suspend fun seedRevisionsFromLocal(context: Context, overlayItems: List<LedgerRemoteItem>) {
        val overlayById = overlayItems.associateBy { it.itemId }
        val records = ArrayList<LedgerItemRevisionEntity>()
        val db = appDb(context)
        val bills = db.bills().listAllForSync()
        val accounts = db.assets().accounts()
        val entries = db.assets().entries()

        bills.forEach { bill ->
            if (bill.syncId.isNotBlank()) {
                val itemId = "bill:${bill.syncId}"
                val ov = overlayById[itemId]
                val baseJson = ov?.takeIf { it.deletedAt == null }?.payloadJson
                    ?: MiniJson.encode(LedgerPayloadCodec.encodeBill(bill))
                records += LedgerItemRevisionEntity(
                    itemId = itemId,
                    itemKind = LedgerItemKind.BILL,
                    revision = ov?.revision ?: 0L,
                    basePayloadJson = baseJson,
                    updatedAt = bill.updatedAt,
                )
            }
        }
        accounts.forEach { acc ->
            val itemId = "account:${acc.id}"
            val ov = overlayById[itemId]
            val baseJson = ov?.takeIf { it.deletedAt == null }?.payloadJson
                ?: MiniJson.encode(LedgerPayloadCodec.encodeAccount(acc))
            records += LedgerItemRevisionEntity(
                itemId = itemId,
                itemKind = LedgerItemKind.ACCOUNT,
                revision = ov?.revision ?: 0L,
                basePayloadJson = baseJson,
                updatedAt = acc.updatedAt,
            )
        }
        entries.forEach { entry ->
            val itemId = "entry:${entry.id}"
            val ov = overlayById[itemId]
            val baseJson = ov?.takeIf { it.deletedAt == null }?.payloadJson
                ?: MiniJson.encode(LedgerPayloadCodec.encodeEntry(entry))
            records += LedgerItemRevisionEntity(
                itemId = itemId,
                itemKind = LedgerItemKind.ENTRY,
                revision = ov?.revision ?: 0L,
                basePayloadJson = baseJson,
                updatedAt = entry.updatedAt,
            )
        }
        val metaSnap = currentMetaSnapshot(context)
        val metaOv = overlayById["meta:config"]
        val metaJson = metaOv?.takeIf { it.deletedAt == null }?.payloadJson ?: MiniJson.encode(
            LedgerPayloadCodec.encodeMeta(
                metaSnap.monthStartDay,
                metaSnap.expenseGroups,
                metaSnap.incomeGroups,
                metaSnap.updatedAt,
            ),
        )
        records += LedgerItemRevisionEntity(
            itemId = "meta:config",
            itemKind = LedgerItemKind.META,
            revision = metaOv?.revision ?: 0L,
            basePayloadJson = metaJson,
            updatedAt = metaSnap.updatedAt,
        )

        val seededIds = records.map { it.itemId }.toSet()
        overlayItems.filter { it.itemId !in seededIds }.forEach { ov ->
            records += LedgerItemRevisionEntity(
                itemId = ov.itemId,
                itemKind = ov.itemKind,
                revision = ov.revision,
                basePayloadJson = if (ov.deletedAt != null) null else ov.payloadJson,
                updatedAt = ov.contentUpdatedAt ?: System.currentTimeMillis(),
            )
        }
        ledgerDb(context).revisions().upsertAll(records)
    }

    // ---------------- 冲突裁决 ----------------

    suspend fun resolveConflict(
        context: Context,
        itemId: String,
        choice: ConflictResolutionChoice,
    ) {
        val conflict = ledgerDb(context).conflicts().all().firstOrNull { it.itemId == itemId } ?: return
        AssetStore.init(context)
        AssetStore.awaitReady()
        val syncId = itemId.removePrefix("bill:")
        val remoteMap = LedgerPayloadCodec.decodePayloadMap(conflict.remotePayload)
        val remoteDeleted = conflict.remotePayload.isBlank() ||
            remoteMap?.get("deleted") == true ||
            (remoteMap?.get("deletedAt") as? Number)?.toLong() != null

        when (choice) {
            ConflictResolutionChoice.KEEP_LOCAL -> {
                val localBill = appDb(context).bills().bySyncId(syncId)
                    ?: LedgerPayloadCodec.decodePayloadMap(conflict.localPayload)?.let { m ->
                        val localDeleted = m["deleted"] == true || (m["deletedAt"] as? Number)?.toLong() != null
                        if (localDeleted) null else LedgerPayloadCodec.decodeBill(m, System.currentTimeMillis())
                    }
                val now = System.currentTimeMillis()
                if (localBill != null) {
                    val refreshed = localBill.copy(updatedAt = now, deletedAt = null)
                    val db = appDb(context)
                    val saved = db.withTransaction {
                        val dao = db.bills()
                        val existing = dao.bySyncId(syncId)
                        val linked = AssetStore.syncBill(db, existing, refreshed, forceLink = refreshed.assetLinked)!!
                        val finalLinked = AssetStore.syncReimbursement(db, linked)
                        if (existing != null) dao.update(finalLinked.copy(id = existing.id))
                        else dao.insert(finalLinked.copy(id = 0L))
                        dao.bySyncId(syncId) ?: finalLinked
                    }
                    AssetStore.refresh()
                    requeueWithBase(
                        context = context,
                        itemId = itemId,
                        itemKind = LedgerItemKind.BILL,
                        operation = if (remoteDeleted) "restore" else "put",
                        payload = LedgerPayloadCodec.encodeBill(saved),
                        contentUpdatedAt = saved.updatedAt,
                        baseRevision = conflict.remoteRevision,
                    )
                } else {
                    // 本地已删除：顺便冲销可能由远端写入的同 assetKey 残留流水
                    val remoteKey = remoteMap?.get("assetKey") as? String
                    if (!remoteKey.isNullOrBlank()) {
                        val db = appDb(context)
                        db.withTransaction {
                            val active = db.assets().entriesForBill(remoteKey).let { list ->
                                val rev = list.mapNotNull { it.reversalOf }.toSet()
                                list.filter { it.reversalOf == null && it.id !in rev }
                            }
                            if (active.isNotEmpty()) {
                                val fakeBill = BillEntity(
                                    priceCents = 1, type = "EXPENSE", timeMillis = now,
                                    merchant = null, method = null, orderTail = null,
                                    sourcePkg = "", strategy = "", fingerprint = "",
                                    createdAt = now, assetKey = remoteKey, syncId = syncId,
                                )
                                AssetStore.syncBill(db, fakeBill, null)
                            }
                        }
                        AssetStore.refresh()
                    }
                    requeueWithBase(
                        context = context,
                        itemId = itemId,
                        itemKind = LedgerItemKind.BILL,
                        operation = "delete",
                        payload = linkedMapOf("syncId" to syncId),
                        contentUpdatedAt = now,
                        baseRevision = conflict.remoteRevision,
                    )
                }
                clearConflict(context, itemId)
            }

            ConflictResolutionChoice.USE_REMOTE -> {
                clearOutboxForItem(context, itemId)
                applyRemoteBillWithAssetReconcile(
                    context = context,
                    syncId = syncId,
                    remoteDeleted = remoteDeleted,
                    remoteMap = remoteMap,
                    remoteUpdatedAt = conflict.remoteUpdatedAt ?: System.currentTimeMillis(),
                )
                noteRevision(
                    context = context,
                    itemId = itemId,
                    itemKind = conflict.itemKind,
                    revision = conflict.remoteRevision,
                    basePayloadJson = if (remoteDeleted) null else conflict.remotePayload,
                )
                clearConflict(context, itemId)
            }

            ConflictResolutionChoice.KEEP_BOTH -> {
                val localMap = LedgerPayloadCodec.decodePayloadMap(conflict.localPayload)
                val localDeleted = localMap == null ||
                    localMap["deleted"] == true ||
                    (localMap["deletedAt"] as? Number)?.toLong() != null
                val localCopy = if (!localDeleted) {
                    appDb(context).bills().bySyncId(syncId)
                        ?: runCatching {
                            LedgerPayloadCodec.decodeBill(localMap!!, System.currentTimeMillis())
                        }.getOrNull()
                } else null

                clearOutboxForItem(context, itemId)
                applyRemoteBillWithAssetReconcile(
                    context = context,
                    syncId = syncId,
                    remoteDeleted = remoteDeleted,
                    remoteMap = remoteMap,
                    remoteUpdatedAt = conflict.remoteUpdatedAt ?: System.currentTimeMillis(),
                )
                noteRevision(
                    context = context,
                    itemId = itemId,
                    itemKind = conflict.itemKind,
                    revision = conflict.remoteRevision,
                    basePayloadJson = if (remoteDeleted) null else conflict.remotePayload,
                )

                if (localCopy != null) {
                    val now = System.currentTimeMillis()
                    val dupBase = localCopy.copy(
                        id = 0L,
                        syncId = UUID.randomUUID().toString(),
                        assetKey = UUID.randomUUID().toString(),
                        recognitionId = null,
                        feeParentKey = null,
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                    )
                    val db = appDb(context)
                    val inserted = db.withTransaction {
                        val linked = AssetStore.syncBill(db, null, dupBase, forceLink = dupBase.assetLinked)!!
                        val finalLinked = AssetStore.syncReimbursement(db, linked)
                        val newId = db.bills().insert(finalLinked)
                        finalLinked.copy(id = newId)
                    }
                    AssetStore.refresh()
                    enqueueBill(context, inserted, deleted = false)
                }
                clearConflict(context, itemId)
            }
        }
        io.github.mymoney.systems.SystemIntegration.refresh(context)
    }

    private suspend fun applyRemoteBillWithAssetReconcile(
        context: Context,
        syncId: String,
        remoteDeleted: Boolean,
        remoteMap: Map<*, *>?,
        remoteUpdatedAt: Long,
    ) {
        val db = appDb(context)
        db.withTransaction {
            val dao = db.bills()
            val existing = dao.bySyncId(syncId)
            if (remoteDeleted || remoteMap == null) {
                if (existing != null) {
                    AssetStore.syncBill(db, existing, null)
                    dao.deleteBySyncId(syncId)
                }
            } else {
                var target = LedgerPayloadCodec.decodeBill(remoteMap, remoteUpdatedAt).copy(deletedAt = null)
                val recId = target.recognitionId
                if (recId != null) {
                    val recOwner = dao.byRecognitionId(recId)
                    if (recOwner != null && recOwner.syncId != syncId) {
                        target = target.copy(recognitionId = null)
                    }
                }
                val linked = AssetStore.syncBill(db, existing, target, forceLink = target.assetLinked)!!
                val finalLinked = AssetStore.syncReimbursement(db, linked)
                if (existing != null) {
                    dao.update(finalLinked.copy(id = existing.id))
                } else {
                    dao.insert(finalLinked.copy(id = 0L))
                }
            }
        }
        AssetStore.refresh()
    }

    suspend fun localBillSyncIds(context: Context): Set<String> =
        localBills(context).map { it.syncId }.filter { it.isNotBlank() }.toSet()

    /** 备份恢复/整包替换后，把本机全要素（账单/账户/流水/配置）重新入队，保证新数据能同步上去。 */
    suspend fun syncAllLocal(context: Context) {
        AssetStore.resetLedgerBaseline()
        localBills(context).forEach { bill ->
            if (bill.syncId.isNotBlank()) runCatching { enqueueBill(context, bill, deleted = false) }
        }
        runCatching { enqueueAllAssets(context) }
        runCatching { enqueueMeta(context) }
    }

    /** 把当前本机全部资产账户与流水入队（恢复/导入后使用；日常走增量 diff）。 */
    suspend fun enqueueAllAssets(context: Context) {
        val db = appDb(context)
        db.assets().accounts().forEach { account -> runCatching { enqueueAccount(context, account) } }
        db.assets().entries().forEach { entry -> runCatching { enqueueEntry(context, entry) } }
    }

    /**
     * 增量 diff 入队：只推本进程观察到发生变化的账户/流水。
     * 已删除（物理删除）的账户/流水写删除墓碑。
     */
    suspend fun enqueueAssetChanges(
        context: Context,
        changedAccounts: List<AssetAccount>,
        removedAccountIds: Collection<String>,
        changedEntries: List<AssetEntry>,
        removedEntryIds: Collection<String>,
    ): Int {
        var count = 0
        changedAccounts.forEach { account ->
            runCatching { enqueueAccount(context, account) }.onSuccess { count++ }
        }
        removedAccountIds.forEach { id ->
            val tomb = AssetAccount(id = id, name = "", createdAt = 0, updatedAt = System.currentTimeMillis())
            runCatching { enqueueAccount(context, tomb, deleted = true) }.onSuccess { count++ }
        }
        changedEntries.forEach { entry ->
            runCatching { enqueueEntry(context, entry) }.onSuccess { count++ }
        }
        removedEntryIds.forEach { id ->
            val tomb = AssetEntry(
                id = id,
                operationId = "",
                accountId = "",
                deltaCents = 0,
                kind = "REVERSAL",
                note = "",
                createdAt = 0,
                updatedAt = System.currentTimeMillis(),
            )
            runCatching { enqueueEntry(context, tomb, deleted = true) }.onSuccess { count++ }
        }
        return count
    }

    /** 手动全量备份成功后：清掉已被快照覆盖的待推项（只清 STATUS_PENDING）。 */
    suspend fun clearCoveredOutbox(context: Context, cutoffMillis: Long) {
        ledgerDb(context).outbox().deleteCreatedBefore(cutoffMillis)
    }
}
