package io.github.mymoney.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Room is authoritative. The synchronous candidate API is a compatibility projection only. */
object AssetStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var db: AppDb
    private lateinit var appContext: Context
    private val _accounts = MutableStateFlow<List<AssetAccount>>(emptyList())
    private val _entries = MutableStateFlow<List<AssetEntry>>(emptyList())
    private val _ready = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)
    val accounts = _accounts.asStateFlow()
    val entries = _entries.asStateFlow()
    val ready = _ready.asStateFlow()
    val error = _error.asStateFlow()
    @Volatile private var started = false

    /** 实时增量 diff 的上一次已入队状态；只在进程内使用，冷启动首次只建立基线。 */
    private var ledgerBaseline: AssetSnapshot? = null
    private val publishLock = Mutex()

    @Synchronized fun init(context: Context) {
        if (started) return
        started = true
        appContext = context.applicationContext
        db = AppDb.get(appContext)
        val legacy = LedgerConfig.legacyAccounts
        scope.launch {
            try {
                migrateAccounts(db, legacy)
                ensureCatchAllWallet(db)
                openUnsetPlaceholdersAsZero(db)
                refresh()
                _ready.value = true
                launch { db.assets().observeAccounts().collect { _accounts.value = it } }
                launch { db.assets().observeEntries().collect { _entries.value = it } }
            } catch (e: Exception) { _error.value = e.message ?: "账户迁移失败" }
        }
    }
    suspend fun awaitReady() {
        check(started) { "账户仓库尚未初始化" }
        combine(ready, error) { ready, error -> ready to error }.first { it.first || it.second != null }
            .second?.let { error(it) }
    }
    suspend fun refresh() {
        val snapshot = db.withTransaction { AssetSnapshot(db.assets().accounts(), db.assets().entries()) }
        _accounts.value = snapshot.accounts; _entries.value = snapshot.entries
        publishSnapshotDiff(snapshot)
        if (_ready.value) io.github.mymoney.systems.SystemIntegration.refresh(appContext)
    }

    /** 远端同步落地或共享初始化后静默刷新内存基线与小组件，不反推回 Outbox，防止回环死循环。 */
    suspend fun refreshFromSync() {
        if (!::db.isInitialized || !::appContext.isInitialized) return
        val snapshot = withContext(Dispatchers.IO) {
            db.withTransaction { AssetSnapshot(db.assets().accounts(), db.assets().entries()) }
        }
        publishLock.withLock {
            ledgerBaseline = snapshot
        }
        _accounts.value = snapshot.accounts
        _entries.value = snapshot.entries
        if (_ready.value) io.github.mymoney.systems.SystemIntegration.refresh(appContext)
    }

    /**
     * 实时增量：把本次操作前后账户/流水的差异入 Outbox（按 itemId 原地合并）。
     * 所有写路径最终都会经过 [refresh]；账单联动流水由 BillWriter 在事务提交后显式调用无参版本。
     */
    suspend fun publishAssetChanges() {
        if (!::db.isInitialized || !::appContext.isInitialized) return
        val snapshot = withContext(Dispatchers.IO) {
            db.withTransaction { AssetSnapshot(db.assets().accounts(), db.assets().entries()) }
        }
        publishSnapshotDiff(snapshot)
    }

    private suspend fun publishSnapshotDiff(snapshot: AssetSnapshot) {
        publishLock.withLock {
            val base = ledgerBaseline
            ledgerBaseline = snapshot
            if (base == null) return  // 冷启动首次只建立基线，历史数据由全量快照覆盖
            val beforeAccounts = base.accounts.associateBy { it.id }
            val beforeEntries = base.entries.associateBy { it.id }
            val nowAccounts = snapshot.accounts.associateBy { it.id }
            val nowEntries = snapshot.entries.associateBy { it.id }
            val changedAccounts = snapshot.accounts.filter { beforeAccounts[it.id] != it }
            val removedAccounts = beforeAccounts.keys - nowAccounts.keys
            val changedEntries = snapshot.entries.filter { beforeEntries[it.id] != it }
            val removedEntries = beforeEntries.keys - nowEntries.keys
            if (changedAccounts.isEmpty() && removedAccounts.isEmpty() &&
                changedEntries.isEmpty() && removedEntries.isEmpty()
            ) return
            val count = runCatching {
                io.github.mymoney.data.ledgersync.LedgerSyncRepository.enqueueAssetChanges(
                    appContext, changedAccounts, removedAccounts, changedEntries, removedEntries,
                )
            }.getOrDefault(0)
            if (count > 0) io.github.mymoney.data.ledgersync.RealtimeSyncTrigger.notifyChanged(appContext)
        }
    }

    /** 备份恢复/整包替换后调用：清掉基线，避免把旧数据误判为变化。 */
    fun resetLedgerBaseline() {
        ledgerBaseline = null
    }
    fun candidateNames(): List<String>? = if (ready.value) _accounts.value.filterNot { it.archived }.map { it.name } else null

    /**
     * 按展示列表的新顺序重写未归档账户的 [AssetAccount.sortOrder]。
     * [orderedDisplayedIds] 可以是全量未归档，也可以是资产页「已设置」子集；
     * 未出现在该列表中的未归档账户保持相对槽位，资产页与账户管理 / 确认卡共用。
     */
    fun reorderActive(orderedDisplayedIds: List<String>) = runBlocking(Dispatchers.IO) {
        awaitReady()
        if (orderedDisplayedIds.size <= 1) return@runBlocking
        require(orderedDisplayedIds.distinct().size == orderedDisplayedIds.size) { "排序账户重复" }
        db.withTransaction {
            val all = db.assets().accounts()
            val byId = all.associateBy { it.id }
            orderedDisplayedIds.forEach { id ->
                val row = byId[id] ?: error("账户不存在")
                require(!row.archived) { "账户已归档" }
            }
            val active = all.filter { !it.archived }
            val displayedSet = orderedDisplayedIds.toSet()
            val slots = active.mapIndexedNotNull { index, account ->
                if (account.id in displayedSet) index else null
            }
            require(slots.size == orderedDisplayedIds.size) { "排序账户不一致" }
            val merged = active.toMutableList()
            slots.forEachIndexed { i, slot -> merged[slot] = byId.getValue(orderedDisplayedIds[i]) }
            val now = System.currentTimeMillis()
            merged.forEachIndexed { index, account ->
                if (account.sortOrder != index) {
                    db.assets().upsertAccount(account.copy(sortOrder = index, updatedAt = now))
                }
            }
        }
        refresh()
    }

    fun moveAmongActive(displayedIds: List<String>, from: Int, to: Int) {
        if (from !in displayedIds.indices || to !in displayedIds.indices || from == to) return
        reorderActive(Reorder.move(displayedIds, from, to))
    }

    fun changeCandidates(names: List<String>, restoreArchived: Boolean = false) = runBlocking(Dispatchers.IO) {
        awaitReady()
        db.withTransaction {
            val normalized = names.map(String::trim).filter(String::isNotEmpty).distinct()
            val old = db.assets().accounts()
            old.filter { !it.archived && it.name !in normalized }.forEach {
                db.assets().upsertAccount(it.copy(archived = true, updatedAt = System.currentTimeMillis()))
            }
            normalized.forEachIndexed { index, name ->
                val existing = old.firstOrNull { it.name == name }
                require(existing == null || !existing.archived || restoreArchived) { "同名账户已归档，请在资产中恢复" }
                if (existing != null) db.assets().upsertAccount(existing.copy(sortOrder = index, archived = false))
                else createInTransaction(db, name, "PAYMENT", index)
            }
        }
        refresh()
    }
    suspend fun createAccount(name: String, kind: String): String = withContext(Dispatchers.IO) {
        awaitReady()
        val id = db.withTransaction { createInTransaction(db, name, kind, db.assets().accounts().size) }
        refresh(); id
    }
    suspend fun createAccountWithDetails(name: String, kind: String, aliases: String, included: Boolean, sortOrder: Int? = null): String = withContext(Dispatchers.IO) {
        awaitReady()
        val id = db.withTransaction {
            val id = createInTransaction(db, name, kind, db.assets().accounts().size)
            val created = db.assets().account(id)!!
            val updated = created.copy(aliases = aliases, included = included, sortOrder = sortOrder ?: created.sortOrder)
            AssetMath.validate(AssetSnapshot(db.assets().accounts().map { if (it.id == id) updated else it }, db.assets().entries()))
            db.assets().upsertAccount(updated)
            id
        }
        refresh(); id
    }

    /**
     * 向导开通账户：写入即已设置。空余额视为头寸 0，登记 OPENING。
     * [positionCents] 为净资产口径（信用欠款为负）。
     */
    suspend fun openAccount(
        name: String,
        kind: String,
        aliases: String = "[]",
        included: Boolean = true,
        positionCents: Long = 0L,
        reason: String = "开通账户",
        quickSelect: Boolean = true,
        cardTail: String? = null,
        creditLimitCents: Long? = null,
        billingDay: Int? = null,
        repaymentDay: Int? = null,
        iconKey: String? = null,
        colorHex: String? = null,
    ): String = withContext(Dispatchers.IO) {
        awaitReady()
        val trimmed = name.trim()
        val cleanTail = cardTail?.trim()?.takeIf { it.isNotEmpty() }
        val cleanIcon = iconKey?.trim()?.takeIf { it.isNotEmpty() }
        val cleanColor = colorHex?.trim()?.takeIf { it.isNotEmpty() }
        require(trimmed.isNotEmpty()) { "请输入账户名称" }
        require(reason.isNotBlank()) { "请填写开通原因" }
        require(positionCents != Long.MIN_VALUE) { "金额超出范围" }
        val id = db.withTransaction {
            val existing = db.assets().accounts().firstOrNull { it.name == trimmed }
            require(existing == null || existing.archived) { "已有同名账户「$trimmed」" }
            val now = System.currentTimeMillis()
            val accountId = if (existing != null) {
                val restored = existing.copy(
                    kind = kind,
                    aliases = aliases,
                    included = included,
                    archived = false,
                    quickSelect = quickSelect,
                    cardTail = cleanTail,
                    creditLimitCents = creditLimitCents,
                    billingDay = billingDay,
                    repaymentDay = repaymentDay,
                    iconKey = cleanIcon,
                    colorHex = cleanColor,
                    updatedAt = now,
                )
                db.assets().upsertAccount(restored)
                if (!existing.initialized) {
                    db.assets().upsertAccount(restored.copy(initialized = true, updatedAt = now))
                    db.assets().insertEntry(
                        AssetEntry(
                            UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                            existing.id, positionCents, "OPENING", reason.trim(), nextEntryTime(db),
                            updatedAt = now,
                        ),
                    )
                }
                // 已开通的归档账户：仅恢复，不在此改余额（避免静默冲账）。
                existing.id
            } else {
                val createdId = createInTransaction(db, trimmed, kind, db.assets().accounts().size)
                val created = db.assets().account(createdId)!!
                db.assets().upsertAccount(
                    created.copy(
                        aliases = aliases,
                        included = included,
                        initialized = true,
                        quickSelect = quickSelect,
                        cardTail = cleanTail,
                        creditLimitCents = creditLimitCents,
                        billingDay = billingDay,
                        repaymentDay = repaymentDay,
                        iconKey = cleanIcon,
                        colorHex = cleanColor,
                        updatedAt = now,
                    ),
                )
                db.assets().insertEntry(
                    AssetEntry(
                        UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                        createdId, positionCents, "OPENING", reason.trim(), nextEntryTime(db),
                        updatedAt = now,
                    ),
                )
                createdId
            }
            AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
            accountId
        }
        refresh(); id
    }
    private suspend fun createInTransaction(db: AppDb, name: String, kind: String, order: Int): String {
        val now = System.currentTimeMillis()
        val row = AssetAccount(UUID.randomUUID().toString(), name.trim(), kind, sortOrder = order, createdAt = now, updatedAt = now)
        AssetMath.validate(AssetSnapshot(db.assets().accounts() + row, db.assets().entries()))
        db.assets().upsertAccount(row)
        return row.id
    }
    suspend fun updateAccount(account: AssetAccount) = withContext(Dispatchers.IO) {
        awaitReady()
        db.withTransaction {
            val current = db.assets().account(account.id) ?: error("账户不存在")
            val updated = account.copy(name = account.name.trim(), initialized = current.initialized,
                createdAt = current.createdAt, updatedAt = System.currentTimeMillis())
            val all = db.assets().accounts().map { if (it.id == updated.id) updated else it }
            AssetMath.validate(AssetSnapshot(all, db.assets().entries()))
            db.assets().upsertAccount(updated)
        }; refresh()
    }
    /** 永久删除账户及其余额流水；关联的历史账单保留记录，仅解除账户 ID 绑定与余额联动。 */
    suspend fun deleteAccount(id: String) = withContext(Dispatchers.IO) {
        awaitReady()
        val now = System.currentTimeMillis()
        val touchedBills = db.withTransaction {
            val allAccounts = db.assets().accounts()
            val allEntries = db.assets().entries()
            val allBills = db.bills().allOnce()
            val plan = buildAccountDeletionPlan(id, allAccounts, allEntries, allBills, now)
            plan.deleteEntryIds.forEach { entryId -> db.assets().deleteEntry(entryId) }
            plan.updateEntries.forEach { updated -> db.assets().updateEntry(updated) }
            plan.updateBills.forEach { bill -> db.bills().update(bill) }
            db.assets().deleteAccount(id)
            AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
            plan.updateBills
        }
        refresh()
        if (::appContext.isInitialized && touchedBills.isNotEmpty()) {
            val synced = touchedBills.filter { it.syncId.isNotBlank() }
            if (synced.isNotEmpty()) {
                synced.forEach { bill ->
                    runCatching {
                        io.github.mymoney.data.ledgersync.LedgerSyncRepository.enqueueBill(appContext, bill, deleted = false)
                    }
                }
                io.github.mymoney.data.ledgersync.RealtimeSyncTrigger.notifyChanged(appContext)
            }
        }
    }
    suspend fun setArchived(accountId: String, archived: Boolean) {
        awaitReady(); val row = withContext(Dispatchers.IO) { db.assets().account(accountId) } ?: error("账户不存在")
        updateAccount(row.copy(archived = archived))
    }
    suspend fun setBalance(accountId: String, positionCents: Long, reason: String, expectedPosition: Long? = null) = withContext(Dispatchers.IO) {
        awaitReady(); require(reason.isNotBlank()) { "请填写调整原因" }
        require(positionCents != Long.MIN_VALUE) { "金额超出范围" }
        db.withTransaction {
            val row = db.assets().account(accountId) ?: error("账户不存在")
            require(!row.archived) { "请先恢复归档账户" }
            val balance = AssetMath.balance(accountId, db.assets().entries())
            require(expectedPosition == null || expectedPosition == balance) { "余额已变化，请重新预览后调整" }
            val delta = Math.subtractExact(positionCents, balance)
            val now = System.currentTimeMillis()
            db.assets().upsertAccount(row.copy(initialized = true, updatedAt = now))
            db.assets().insertEntry(AssetEntry(UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                accountId, delta, if (row.initialized) "ADJUSTMENT" else "OPENING", reason.trim(), nextEntryTime(db),
                updatedAt = now))
            AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
        }; refresh()
    }
    suspend fun reverseAdjustment(entryId: String) = withContext(Dispatchers.IO) {
        awaitReady()
        db.withTransaction {
            val all = db.assets().entries()
            val e = all.firstOrNull { it.id == entryId } ?: error("流水不存在")
            require(e.kind == "ADJUSTMENT") { "只能撤销余额调整，初始化请使用新调整" }
            require(all.none { it.reversalOf == entryId }) { "此调整已撤销" }
            reverse(db, listOf(e), "撤销余额调整")
            AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
        }; refresh()
    }
    suspend fun resolveAccount(db: AppDb, name: String?): AssetAccount? {
        if (name.isNullOrBlank()) return null
        val trimmed = name.trim()
        val active = db.assets().accounts().filter { !it.archived }
        active.filter { it.name == trimmed || trimmed in AssetMath.aliases(it) }.singleOrNull()?.let { return it }
        val tail = AccountNormalizer.tailDigits(trimmed)
        if (tail.isNotEmpty()) {
            active.filter { it.cardTail == tail && AccountNormalizer.sameAccount(trimmed, it.name) }
                .singleOrNull()?.let { return it }
        }
        return null
    }
    /** Caller owns the surrounding Room transaction, including the final BillEntity write. */
    suspend fun syncBill(db: AppDb, before: BillEntity?, after: BillEntity?, forceLink: Boolean = false): BillEntity? {
        val key = after?.assetKey?.takeIf(String::isNotBlank) ?: before?.assetKey?.takeIf(String::isNotBlank) ?: UUID.randomUUID().toString()
        val existing = db.assets().entriesForBill(key)
        val reversed = existing.mapNotNull { it.reversalOf }.toSet()
        val active = existing.filter { it.reversalOf == null && it.id !in reversed }
        if (after == null) {
            reverse(db, active, "删除账单")
            AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
            return null
        }
        val payment = active.filter { it.kind != "REIMBURSE" }
        val account = if (before != null && before.account == after.account && after.accountId != null)
            db.assets().account(after.accountId) else after.accountId?.let { id -> db.assets().account(id) }
                ?.takeIf { it.name == after.account || before == null } ?: resolveAccount(db, after.account)
        val destination = after.transferAccountId?.let { db.assets().account(it) }
        val requested = forceLink || before?.assetLinked == true || (before == null && (after.assetKey.isBlank() || after.assetLinked))
        val linked = requested && account?.initialized == true &&
            (after.type != "TRANSFER" || destination?.initialized == true && destination.id != account.id)
        if (linked && (before == null && after.assetKey.isBlank() || before != null && before.accountId != account?.id)) require(account?.archived == false) { "账户已归档" }
        if (linked && after.type == "TRANSFER" && (before != null && before.transferAccountId != destination?.id)) require(destination?.archived == false) { "转入账户已归档" }
        val row = after.copy(accountId = account?.id, assetKey = key, assetLinked = linked)
        val desired = if (!linked) emptyList() else if (after.type == "TRANSFER") listOf(account!!.id to -after.priceCents, destination!!.id to after.priceCents)
            else listOf(account!!.id to AssetMath.delta(after.type, after.priceCents))
        val actual = payment.map { it.accountId to it.deltaCents }.sortedBy { it.first }
        if (actual == desired.sortedBy { it.first }) return row
        reverse(db, payment, "修改账单")
        val operation = UUID.randomUUID().toString(); val now = System.currentTimeMillis()
        desired.forEach { (id, delta) ->
            db.assets().insertEntry(AssetEntry(UUID.randomUUID().toString(), operation, id, delta,
                if (after.type == "TRANSFER") "TRANSFER" else "BILL", after.note?.takeIf { it.isNotBlank() } ?: after.merchant ?: "账单", nextEntryTime(db), key, updatedAt = now))
        }
        AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
        return row
    }

    /**
     * 报销退回单独维护，不进入 [syncBill] 的扣款对比。
     * 改备注或改金额时原支出扣款保持不动；金额变化只改这一条，换账户才冲销后重写。
     */
    suspend fun syncReimbursement(db: AppDb, bill: BillEntity): BillEntity {
        val key = bill.assetKey.takeIf { it.isNotBlank() } ?: return bill
        val existing = db.assets().entriesForBill(key)
        val reversed = existing.mapNotNull { it.reversalOf }.toSet()
        val active = existing.filter { it.kind == "REIMBURSE" && it.reversalOf == null && it.id !in reversed }
        val payment = bill.accountId?.let { db.assets().account(it) }
        val target = bill.reimburseAccountId?.let { db.assets().account(it) }
        val want = bill.reimburseStatus == Reimburse.REIMBURSED && bill.type == "EXPENSE" && bill.feeParentKey == null &&
            bill.assetLinked && payment?.initialized == true && target?.initialized == true && target.archived == false
        if (!want) {
            if (active.isNotEmpty()) {
                reverse(db, active, "撤销报销")
                AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
            }
            return bill
        }
        val delta = bill.priceCents
        val only = active.singleOrNull()
        if (only != null && only.accountId == target!!.id && only.deltaCents == delta) return bill
        if (only != null && only.accountId == target.id) {
            db.assets().updateEntry(only.copy(deltaCents = delta, note = "报销退回", updatedAt = System.currentTimeMillis()))
        } else {
            if (active.isNotEmpty()) reverse(db, active, "调整报销退回")
            val now = System.currentTimeMillis()
            db.assets().insertEntry(AssetEntry(
                UUID.randomUUID().toString(), UUID.randomUUID().toString(), target.id, delta,
                "REIMBURSE", "报销退回", bill.reimbursedAt ?: now, key, updatedAt = now,
            ))
        }
        AssetMath.validate(AssetSnapshot(db.assets().accounts(), db.assets().entries()))
        return bill
    }

    private suspend fun nextEntryTime(db: AppDb): Long = maxOf(System.currentTimeMillis(),
        Math.addExact(db.assets().latestEntryTime() ?: 0L, 1L))
    private suspend fun reverse(db: AppDb, entries: List<AssetEntry>, note: String) {
        val operation = UUID.randomUUID().toString(); val now = System.currentTimeMillis()
        entries.forEach { db.assets().insertEntry(AssetEntry(UUID.randomUUID().toString(), operation, it.accountId,
            Math.negateExact(it.deltaCents), "REVERSAL", note, nextEntryTime(db), it.billKey, it.id, updatedAt = now)) }
    }
    suspend fun migrateAccounts(db: AppDb, legacyNames: List<String>) = db.withTransaction {
        if (db.assets().meta("legacy-accounts-v1") != null) return@withTransaction
        val allBills = db.bills().allOnce()
        val names = legacyNames.map(String::trim).filter(String::isNotEmpty).distinct()
        val historical = allBills.mapNotNull { it.account?.trim()?.takeIf(String::isNotEmpty) }.distinct().filterNot { it in names }
        val now = System.currentTimeMillis()
        (names + historical).forEachIndexed { index, name ->
            val account = AssetAccount(UUID.nameUUIDFromBytes(("legacy-account:" + name).toByteArray(Charsets.UTF_8)).toString(),
                name, sortOrder = index, archived = name !in names, createdAt = now, updatedAt = now)
            db.assets().upsertAccount(account)
            allBills.filter { it.account?.trim() == name }.forEach { bill ->
                db.bills().update(bill.copy(accountId = account.id, assetKey = bill.assetKey.ifBlank { "legacy-${bill.id}" }))
            }
        }
        allBills.filter { it.assetKey.isBlank() && it.account.isNullOrBlank() }.forEach { db.bills().update(it.copy(assetKey = "legacy-${it.id}")) }
        db.assets().putMeta(AssetMeta("legacy-accounts-v1", "complete"))
    }

    /** 保证兜底账户「钱包」存在；已有同名则只恢复归档。 */
    private suspend fun ensureCatchAllWallet(db: AppDb) = db.withTransaction {
        val existing = db.assets().accounts().firstOrNull { it.name == "钱包" }
        if (existing != null) {
            if (existing.archived) {
                db.assets().upsertAccount(existing.copy(archived = false, updatedAt = System.currentTimeMillis()))
            }
            return@withTransaction
        }
        createInTransaction(db, "钱包", "PAYMENT", 0)
    }

    /**
     * 旧「未设置」占位：无流水、无账单/识别关联则直接开通为 0。
     * 有关联但仍未设置的留给账户管理/详情补余额，不做归档替代。
     */
    private suspend fun openUnsetPlaceholdersAsZero(db: AppDb) = db.withTransaction {
        if (db.assets().meta("open-unset-v1") != null) return@withTransaction
        val entryIds = db.assets().entries().map { it.accountId }.toSet()
        val bills = db.bills().allOnce()
        val billAccountIds = bills.flatMap { listOfNotNull(it.accountId, it.transferAccountId) }.toSet()
        val billNames = bills.mapNotNull { it.account?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        val recogNames = db.recognitions().allOnce()
            .mapNotNull { it.account?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        db.assets().accounts().filter { !it.initialized && !it.archived }.forEach { acc ->
            val linked = acc.id in entryIds || acc.id in billAccountIds ||
                acc.name in billNames || acc.name in recogNames
            if (!linked) {
                val now = System.currentTimeMillis()
                db.assets().upsertAccount(acc.copy(initialized = true, updatedAt = now))
                db.assets().insertEntry(
                    AssetEntry(
                        UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                        acc.id, 0L, "OPENING", "开通账户", nextEntryTime(db), updatedAt = now,
                    ),
                )
            }
        }
        db.assets().putMeta(AssetMeta("open-unset-v1", "complete"))
    }
}

internal data class AccountDeletionPlan(
    val deleteEntryIds: List<String>,
    val updateEntries: List<AssetEntry>,
    val updateBills: List<BillEntity>,
    val remainingSnapshot: AssetSnapshot,
)

/**
 * 计算永久删除账户 [accountId] 的事务变更计划：
 * - 删除被删账户名下的全部流水；
 * - 跨账户转账或异卡报销产生的对方账户流水保留净额并转为独立 ADJUSTMENT，避免对方余额突跳；
 * - 解除关联账单对该账户 ID 的绑定与余额联动，账单本身及文字账户名完整保留。
 */
internal fun buildAccountDeletionPlan(
    accountId: String,
    accounts: List<AssetAccount>,
    entries: List<AssetEntry>,
    bills: List<BillEntity>,
    now: Long = System.currentTimeMillis(),
): AccountDeletionPlan {
    val target = accounts.firstOrNull { it.id == accountId } ?: error("账户不存在")
    val affectedBills = bills.filter {
        it.accountId == accountId || it.transferAccountId == accountId || it.reimburseAccountId == accountId
    }
    val affectedBillKeys = affectedBills.mapNotNull { it.assetKey.takeIf(String::isNotBlank) }.toSet()

    val deleteIds = mutableListOf<String>()
    val updateEntries = mutableListOf<AssetEntry>()
    val remainingEntries = mutableListOf<AssetEntry>()

    val ownEntries = entries.filter { it.accountId == accountId }
    ownEntries.forEach { deleteIds.add(it.id) }

    val otherEntries = entries.filter { it.accountId != accountId }
    val otherAffected = if (affectedBillKeys.isEmpty()) emptyList() else otherEntries.filter { it.billKey in affectedBillKeys }
    val otherAffectedIds = otherAffected.map { it.id }.toSet()
    val reversedOtherIds = otherAffected.mapNotNull { it.reversalOf }.toSet()

    otherEntries.forEach { entry ->
        if (entry.billKey !in affectedBillKeys) {
            remainingEntries.add(entry)
        } else if (entry.id in reversedOtherIds || entry.reversalOf in otherAffectedIds) {
            deleteIds.add(entry.id)
        } else {
            val detached = entry.copy(
                kind = "ADJUSTMENT",
                billKey = null,
                reversalOf = null,
                note = entry.note.ifBlank { "原关联账户「${target.name}」已删除" },
                updatedAt = now,
            )
            updateEntries.add(detached)
            remainingEntries.add(detached)
        }
    }

    val updateBills = affectedBills.map { bill ->
        bill.copy(
            accountId = if (bill.accountId == accountId) null else bill.accountId,
            transferAccountId = if (bill.transferAccountId == accountId) null else bill.transferAccountId,
            reimburseAccountId = if (bill.reimburseAccountId == accountId) null else bill.reimburseAccountId,
            assetLinked = false,
            updatedAt = now,
        )
    }

    val remainingAccounts = accounts.filterNot { it.id == accountId }
    val remainingSnapshot = AssetSnapshot(remainingAccounts, remainingEntries)
    AssetMath.validate(remainingSnapshot)
    return AccountDeletionPlan(
        deleteEntryIds = deleteIds,
        updateEntries = updateEntries,
        updateBills = updateBills,
        remainingSnapshot = remainingSnapshot,
    )
}
