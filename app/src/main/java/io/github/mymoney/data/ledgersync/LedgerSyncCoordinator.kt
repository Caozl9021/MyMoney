package io.github.mymoney.data.ledgersync

import android.content.Context
import io.github.mymoney.data.AssetAccount
import io.github.mymoney.data.AssetEntry
import io.github.mymoney.data.AssetStore
import io.github.mymoney.data.BackupStore
import io.github.mymoney.data.BillEntity
import io.github.mymoney.data.MiniJson
import io.github.mymoney.data.rulesync.FamilyTransport
import io.github.mymoney.data.rulesync.FamilyTransportProvider
import io.github.mymoney.data.rulesync.RuleSyncApiException
import io.github.mymoney.data.rulesync.RuleSyncConfig
import io.github.mymoney.data.rulesync.RuleSyncSecrets
import io.github.mymoney.data.rulesync.RuleSyncSettings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class LedgerSyncUiState(
    val busy: Boolean = false,
    val message: String = "尚未连接家庭服务",
    val pending: Int = 0,
    val conflicts: Int = 0,
    val lastSyncAt: Long? = null,
    val initialMergeDone: Boolean = true,
    val sharedLedgerId: String? = null,
    val sharedLedgerName: String? = null,
    val sharedPeerNames: List<String> = emptyList(),
    val lastPulledCount: Int = 0,
    val lastPushedCount: Int = 0,
)

/**
 * 手机 + 平板共享同一本账 & 单设备副本的双向同步协调器。
 *
 * - 支持多设备绑定到同一个共享 [ledgerId]（[joinSharedLedger] / [leaveSharedLedger]）。
 * - 同步顺序：先拉取远端变更（`META -> ACCOUNT -> ENTRY -> BILL`），经 3-way 合并或冲突检测后，
 *   再推送本机 Outbox；遇到 `conflict` 回执时立即尝试低风险自动合并，无法自动收敛的账单保留到冲突队列。
 */
object LedgerSyncCoordinator {
    /** 单次 push 请求的条目上限（与服务端 max_push_items 一致）。 */
    private const val PUSH_BATCH = 50

    /** 一次 sync 最多推多少批，防止异常情况下无限循环（50 × 200 = 10000 条）。 */
    private const val MAX_PUSH_ROUNDS = 200

    /** 同一条冲突在单次 push 中最多自动变基重推次数，避免高并发震荡死循环。 */
    private const val MAX_AUTO_MERGE_RETRIES = 2

    private val mutex = Mutex()
    private val _state = MutableStateFlow(LedgerSyncUiState())
    val state: StateFlow<LedgerSyncUiState> = _state.asStateFlow()

    private fun transport(context: Context, config: RuleSyncConfig): FamilyTransport =
        FamilyTransportProvider.select(context, config)

    private fun kindOrder(kind: String): Int = when (kind) {
        LedgerItemKind.META -> 0
        LedgerItemKind.ACCOUNT -> 1
        LedgerItemKind.ENTRY -> 2
        LedgerItemKind.BILL -> 3
        else -> 4
    }

    suspend fun refreshStatus(context: Context) = withContext(Dispatchers.IO) {
        val pending = runCatching { LedgerSyncRepository.pendingCount(context) }.getOrDefault(0)
        val conflicts = runCatching { LedgerSyncRepository.conflictCount(context) }.getOrDefault(0)
        val st = runCatching { LedgerSyncRepository.state(context) }.getOrNull()
        val binding = runCatching { LedgerSyncSettings.sharedBinding(context) }.getOrNull()
        val peerNames = if (binding == null) {
            runCatching { LedgerSyncSettings.sharedPeerNames(context) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        _state.value = _state.value.copy(
            pending = pending,
            conflicts = conflicts,
            lastSyncAt = st?.lastSyncAt,
            initialMergeDone = st?.initialMergeDone ?: true,
            sharedLedgerId = binding?.ledgerId,
            sharedLedgerName = binding?.ownerName,
            sharedPeerNames = peerNames,
        )
    }

    suspend fun refreshSharedOverview(context: Context): SharedLedgerOverview = withContext(Dispatchers.IO) {
        val config = RuleSyncSettings.load(context)
        if (!config.paired) throw IOException("请先连接家庭服务")
        val token = RuleSyncSecrets.loadToken(context) ?: throw IOException("设备令牌不存在，请重新配对")
        val overview = LedgerSyncApi.sharedOverview(config.serverUrl, token, transport(context, config))
        applySharedPeersOverview(context, overview.sharedPeers)
        overview
    }

    suspend fun listSharedSources(context: Context): List<SharedLedgerSource> =
        refreshSharedOverview(context).sources

    private fun applySharedPeersOverview(context: Context, peers: List<SharedLedgerPeer>) {
        if (LedgerSyncSettings.sharedBinding(context) == null) {
            val names = peers.map { it.deviceName }.distinct()
            LedgerSyncSettings.setSharedPeerNames(context, names)
            _state.value = _state.value.copy(sharedPeerNames = names)
        } else {
            LedgerSyncSettings.setSharedPeerNames(context, emptyList())
            _state.value = _state.value.copy(sharedPeerNames = emptyList())
        }
    }

    /**
     * 加入另一台设备的共享账本：
     * 1) 若对方已有全量基准备份，则流式下载+SHA-256 校验并以 REPLACE（不反推 Outbox）恢复，
     *    同时在本地自动保留 `pre-restore` 恢复点；否则先保留 `pre-shared` 恢复点后清空本机账本。
     * 2) 拉取并按 META -> ACCOUNT -> ENTRY -> BILL 顺序叠加 Overlay 快照。
     * 3) 为全本账写入持久化 revision 与 3-way 合并基线，切换 `effectiveLedgerId` 并保存游标。
     */
    suspend fun joinSharedLedger(context: Context, source: SharedLedgerSource): Unit = withContext(Dispatchers.IO) { mutex.withLock {
        _state.value = _state.value.copy(busy = true, message = "正在切换到「${source.deviceName}」的共享账本…")
        try {
            val config = RuleSyncSettings.load(context)
            if (!config.paired) throw IOException("请先连接家庭服务")
            val token = RuleSyncSecrets.loadToken(context) ?: throw IOException("设备令牌不存在，请重新配对")
            val wire = transport(context, config)
            val previousBinding = LedgerSyncSettings.sharedBinding(context)
            if (previousBinding != null && previousBinding.ledgerId != source.ledgerId) {
                runCatching {
                    LedgerSyncApi.leaveSharedLedger(config.serverUrl, token, previousBinding.ledgerId, wire)
                }
            }
            AssetStore.init(context)
            AssetStore.awaitReady()

            val backup = source.latestBackup
            if (backup != null) {
                val temp = File(context.cacheDir, "shared-base-${source.ledgerId}.json")
                try {
                    val json = LedgerSyncApi.downloadSharedBaseBackup(
                        serverUrl = config.serverUrl,
                        token = token,
                        ledgerId = source.ledgerId,
                        backup = backup,
                        target = temp,
                        transport = wire,
                    )
                    BackupStore.restoreLedger(
                        context = context,
                        json = json,
                        mode = BackupStore.Mode.REPLACE,
                        restoreConfiguration = true,
                        enqueueForSync = false,
                    )
                } finally {
                    temp.delete()
                }
            } else {
                BackupStore.clearForSharedJoinWithRecoveryPoint(context)
            }

            val snapshot = LedgerSyncApi.snapshot(config.serverUrl, token, source.ledgerId, wire)
            val ordered = snapshot.items.sortedBy { kindOrder(it.itemKind) }
            ordered.forEach { item ->
                LedgerSyncRepository.applyRemoteItem(context, item)
            }
            AssetStore.refreshFromSync()

            LedgerSyncRepository.resetSyncCaches(context)
            LedgerSyncRepository.seedRevisionsFromLocal(context, ordered)
            LedgerSyncSettings.setSharedBinding(context, source.ledgerId, source.deviceName)
            val now = System.currentTimeMillis()
            LedgerSyncRepository.saveState(
                context,
                LedgerSyncStateEntity(
                    spaceId = config.spaceId,
                    ledgerId = source.ledgerId,
                    epoch = config.epoch,
                    cursor = snapshot.serverRevision,
                    lastPulledRevision = snapshot.serverRevision,
                    initialMergeDone = true,
                    lastSyncAt = now,
                ),
            )
            runCatching {
                LedgerSyncApi.ack(config.serverUrl, token, source.ledgerId, snapshot.serverRevision, config.epoch, wire)
            }
            io.github.mymoney.systems.SystemIntegration.refresh(context)
            _state.value = _state.value.copy(
                busy = false,
                message = "已加入「${source.deviceName}」的共享账本",
                lastSyncAt = now,
                sharedLedgerId = source.ledgerId,
                sharedLedgerName = source.deviceName,
                sharedPeerNames = emptyList(),
            )
            refreshStatus(context)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.value = _state.value.copy(busy = false, message = e.message ?: "切换共享账本失败")
            throw e
        }
    } }

    /** 切回本机独立账本：解绑共享标识并重置游标，本机全部账单与资产数据完整保留。 */
    suspend fun leaveSharedLedger(context: Context): Unit = withContext(Dispatchers.IO) { mutex.withLock {
        val previousBinding = LedgerSyncSettings.sharedBinding(context)
        val config = RuleSyncSettings.load(context)
        if (previousBinding != null && config.paired) {
            val token = RuleSyncSecrets.loadToken(context)
            if (!token.isNullOrBlank()) {
                runCatching {
                    LedgerSyncApi.leaveSharedLedger(
                        config.serverUrl,
                        token,
                        previousBinding.ledgerId,
                        transport(context, config),
                    )
                }
            }
        }
        LedgerSyncSettings.clearSharedBinding(context)
        LedgerSyncRepository.resetSyncCaches(context)
        val ownLedger = LedgerSyncSettings.effectiveLedgerId(context)
        LedgerSyncRepository.saveState(
            context,
            LedgerSyncStateEntity(
                spaceId = config.spaceId.takeIf { it.isNotBlank() },
                ledgerId = ownLedger,
                epoch = config.epoch.takeIf { it.isNotBlank() },
                cursor = 0L,
                lastPulledRevision = 0L,
                initialMergeDone = true,
                lastSyncAt = null,
            ),
        )
        _state.value = _state.value.copy(
            busy = false,
            message = "已切回本机独立账本（已保留本机数据）",
            sharedLedgerId = null,
            sharedLedgerName = null,
            sharedPeerNames = emptyList(),
        )
        refreshStatus(context)
    } }

    /** 连接后首次合并：拉取全 4 类增量 Overlay 并记录修订基线，未上云账单入队待推。 */
    suspend fun prepareInitialMerge(context: Context): Unit = withContext(Dispatchers.IO) { mutex.withLock {
        _state.value = _state.value.copy(busy = true, message = "正在准备首次合并…")
        try {
            val config = RuleSyncSettings.load(context)
            val token = RuleSyncSecrets.loadToken(context) ?: throw IOException("设备令牌不存在，请重新配对")
            if (!config.paired) throw IOException("请先连接家庭服务")
            val ledgerId = LedgerSyncSettings.effectiveLedgerId(context)
            LedgerSyncRepository.bindSpace(context, config.spaceId, ledgerId, config.epoch)
            val snapshot = LedgerSyncApi.snapshot(config.serverUrl, token, ledgerId, transport(context, config))
            val remoteIds = snapshot.items.map { it.itemId }.toSet()
            var assetTouched = false
            snapshot.items.sortedBy { kindOrder(it.itemKind) }.forEach { item ->
                LedgerSyncRepository.applyRemoteItem(context, item)
                if (item.itemKind == LedgerItemKind.ACCOUNT || item.itemKind == LedgerItemKind.ENTRY) {
                    assetTouched = true
                }
            }
            if (assetTouched) AssetStore.refreshFromSync()
            val localBills = LedgerSyncRepository.localBills(context)
            for (bill in localBills) {
                if (bill.syncId.isNotBlank() && "bill:${bill.syncId}" !in remoteIds) {
                    LedgerSyncRepository.enqueueBill(context, bill, deleted = bill.deletedAt != null)
                }
            }
            val st = LedgerSyncRepository.state(context)
            LedgerSyncRepository.saveState(
                context,
                st.copy(cursor = snapshot.serverRevision, lastPulledRevision = snapshot.serverRevision),
            )
            LedgerSyncRepository.setInitialMergeDone(context, true)
            _state.value = _state.value.copy(
                busy = false,
                message = "首次合并已准备，${localBills.size} 笔本机账单",
                initialMergeDone = true,
            )
            refreshStatus(context)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.value = _state.value.copy(busy = false, message = e.message ?: "首次合并失败")
            throw e
        }
    } }

    /** 只排空 Outbox（手动备份上传前冲洗用），不做 pull。 */
    suspend fun pushPending(context: Context): Int = withContext(Dispatchers.IO) { mutex.withLock {
        val config = RuleSyncSettings.load(context)
        if (!config.paired) throw IOException("请先连接家庭服务")
        val token = RuleSyncSecrets.loadToken(context) ?: throw IOException("设备令牌不存在，请重新配对")
        val ledgerId = LedgerSyncSettings.effectiveLedgerId(context)
        LedgerSyncRepository.bindSpace(context, config.spaceId, ledgerId, config.epoch)
        val pushed = pushPendingLocked(context, config, token, ledgerId, transport(context, config))
        if (pushed > 0) {
            _state.value = _state.value.copy(
                busy = false,
                message = "已上传 $pushed 项",
                lastSyncAt = System.currentTimeMillis(),
                lastPushedCount = pushed,
            )
        }
        runCatching { refreshStatus(context) }
        pushed
    } }

    /** 完整自动双向同步：先 Pull 远端增量并按策略合并，再 Push 本机变更。 */
    suspend fun syncNow(context: Context): Unit = withContext(Dispatchers.IO) { mutex.withLock {
        _state.value = _state.value.copy(busy = true, message = "正在同步账本…")
        try {
            val config = RuleSyncSettings.load(context)
            val token = RuleSyncSecrets.loadToken(context) ?: throw IOException("设备令牌不存在，请重新配对")
            if (!config.paired) throw IOException("请先连接家庭服务")
            val ledgerId = LedgerSyncSettings.effectiveLedgerId(context)
            LedgerSyncRepository.bindSpace(context, config.spaceId, ledgerId, config.epoch)
            val wire = transport(context, config)
            AssetStore.init(context)
            AssetStore.awaitReady()

            val pulledCount = pullChangesLocked(context, config, token, ledgerId, wire)
            val pushedTotal = pushPendingLocked(context, config, token, ledgerId, wire)
            if (LedgerSyncSettings.sharedBinding(context) == null) {
                runCatching {
                    val overview = LedgerSyncApi.sharedOverview(config.serverUrl, token, wire)
                    applySharedPeersOverview(context, overview.sharedPeers)
                }
            }

            val now = System.currentTimeMillis()
            val summary = when {
                pulledCount > 0 && pushedTotal > 0 -> "同步完成：拉取 $pulledCount 条，上传 $pushedTotal 条"
                pulledCount > 0 -> "同步完成：已拉取 $pulledCount 条变更"
                pushedTotal > 0 -> "同步完成：已上传 $pushedTotal 条变更"
                else -> "已是最新"
            }
            _state.value = _state.value.copy(
                busy = false,
                message = summary,
                lastSyncAt = now,
                lastPulledCount = pulledCount,
                lastPushedCount = pushedTotal,
            )
            refreshStatus(context)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val message = when (e) {
                is RuleSyncApiException -> e.message ?: "账本同步失败"
                else -> e.message ?: "账本同步失败"
            }
            _state.value = _state.value.copy(busy = false, message = message)
            throw e
        }
    } }

    /** 前台切换等静默场景使用：遇到离线/超时不抛异常打扰用户。 */
    suspend fun syncSilently(context: Context) {
        try {
            syncNow(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            runCatching { refreshStatus(context) }
        }
    }

    /** 裁决一条手工冲突并立刻尝试与家庭端双向对齐。 */
    suspend fun resolveConflict(context: Context, itemId: String, choice: ConflictResolutionChoice) = withContext(Dispatchers.IO) {
        mutex.withLock {
            LedgerSyncRepository.resolveConflict(context, itemId, choice)
        }
        refreshStatus(context)
        syncSilently(context)
    }

    private suspend fun pullChangesLocked(
        context: Context,
        config: RuleSyncConfig,
        token: String,
        ledgerId: String,
        transport: FamilyTransport,
    ): Int {
        var cursor = LedgerSyncRepository.state(context).cursor
        var page: LedgerPullPage
        var totalApplied = 0
        do {
            page = LedgerSyncApi.pull(config.serverUrl, token, ledgerId, cursor, transport = transport)
            val conflictIds = LedgerSyncRepository.conflicts(context).map { it.itemId }.toMutableSet()
            var assetTouched = false
            var anyUiTouched = false
            val orderedChanges = page.changes.sortedBy { kindOrder(it.snapshot.itemKind) }
            for (change in orderedChanges) {
                val ownDevice = change.deviceId == config.deviceId
                if (ownDevice) {
                    val baseJson = if (change.snapshot.deletedAt != null) null else change.snapshot.payloadJson
                    val existingOutbox = LedgerSyncRepository.outboxItem(context, change.itemId)
                    LedgerSyncRepository.noteRevision(
                        context = context,
                        itemId = change.itemId,
                        itemKind = change.snapshot.itemKind,
                        revision = change.revision,
                        basePayloadJson = baseJson,
                        updatedAt = change.snapshot.contentUpdatedAt ?: System.currentTimeMillis(),
                    )
                    if (existingOutbox != null) {
                        LedgerSyncRepository.updateOutboxBaseRevision(context, change.itemId, change.revision)
                    }
                    continue
                }

                val outbox = LedgerSyncRepository.outboxItem(context, change.itemId)
                val existingConflict = if (change.itemId in conflictIds) {
                    LedgerSyncRepository.conflicts(context).firstOrNull { it.itemId == change.itemId }
                } else null

                if (outbox == null && existingConflict == null) {
                    LedgerSyncRepository.applyRemoteItem(context, change.snapshot)
                    totalApplied++
                    anyUiTouched = true
                    if (change.snapshot.itemKind == LedgerItemKind.ACCOUNT ||
                        change.snapshot.itemKind == LedgerItemKind.ENTRY
                    ) {
                        assetTouched = true
                    }
                } else {
                    val outcome = resolveWithRemote(
                        context = context,
                        itemId = change.itemId,
                        itemKind = change.snapshot.itemKind,
                        outbox = outbox,
                        existingConflict = existingConflict,
                        remoteItem = change.snapshot,
                        remoteRevision = change.revision,
                        remoteDevice = change.deviceId,
                    )
                    when (outcome) {
                        ConflictOutcome.AUTO_RESOLVED -> {
                            conflictIds.remove(change.itemId)
                            totalApplied++
                            anyUiTouched = true
                            if (change.snapshot.itemKind == LedgerItemKind.ACCOUNT ||
                                change.snapshot.itemKind == LedgerItemKind.ENTRY
                            ) {
                                assetTouched = true
                            }
                        }
                        ConflictOutcome.USER_CONFLICT -> {
                            conflictIds.add(change.itemId)
                        }
                    }
                }
            }
            if (assetTouched) AssetStore.refreshFromSync()
            if (anyUiTouched) io.github.mymoney.systems.SystemIntegration.refresh(context)

            cursor = page.nextCursor
            LedgerSyncRepository.setCursor(context, cursor, page.nextCursor, System.currentTimeMillis())
            runCatching {
                LedgerSyncApi.ack(config.serverUrl, token, ledgerId, page.nextCursor, config.epoch, transport)
            }
        } while (page.hasMore)
        return totalApplied
    }

    private suspend fun pushPendingLocked(
        context: Context,
        config: RuleSyncConfig,
        token: String,
        ledgerId: String,
        transport: FamilyTransport,
    ): Int {
        var pushedTotal = 0
        var rounds = 0
        val autoRetryCounts = HashMap<String, Int>()
        while (rounds < MAX_PUSH_ROUNDS) {
            val pending = LedgerSyncRepository.pendingOutbox(context)
                .sortedWith(compareBy({ kindOrder(it.itemKind) }, { it.createdAt }, { it.operationId }))
            if (pending.isEmpty()) break
            rounds++
            val batchOutbox = pending.take(PUSH_BATCH)
            val batch = batchOutbox.mapNotNull { outbox ->
                val map = MiniJson.decode(outbox.requestJson) as? Map<*, *> ?: return@mapNotNull null
                val item = map.entries.associate { it.key.toString() to it.value }.toMutableMap()
                item["epoch"] = config.epoch
                item["ledgerId"] = ledgerId
                item["operationId"] = outbox.operationId
                item["baseRevision"] = outbox.baseRevision
                item
            }
            if (batch.isEmpty()) {
                batchOutbox.forEach { LedgerSyncRepository.markFailed(context, it.operationId, "同步请求损坏") }
                continue
            }
            val results = LedgerSyncApi.push(config.serverUrl, token, config.spaceId, ledgerId, config.epoch, batch, transport)
            var progressed = 0
            var assetTouched = false
            var anyUiTouched = false
            for (result in results) {
                val matchedOutbox = batchOutbox.firstOrNull { it.operationId == result.operationId }
                when (result.status) {
                    "ok" -> {
                        LedgerSyncRepository.markSynced(context, result.operationId)
                        if (result.revision != null && matchedOutbox != null) {
                            val reqMap = LedgerPayloadCodec.decodePayloadMap(matchedOutbox.requestJson)
                            val op = reqMap?.get("operation") as? String ?: "put"
                            val payloadObj = reqMap?.get("payload") as? Map<*, *>
                            val basePayload = if (op == "delete" || payloadObj == null) null else MiniJson.encode(payloadObj)
                            val contentTs = (reqMap?.get("contentUpdatedAt") as? Number)?.toLong()
                                ?: System.currentTimeMillis()
                            LedgerSyncRepository.noteRevision(
                                context = context,
                                itemId = result.itemId,
                                itemKind = matchedOutbox.itemKind,
                                revision = result.revision,
                                basePayloadJson = basePayload,
                                updatedAt = contentTs,
                            )
                        }
                        progressed++
                        pushedTotal++
                    }

                    "conflict" -> {
                        val remoteRev = result.remoteRevision ?: 0L
                        val remoteItem = result.remote
                        if (matchedOutbox != null && remoteItem != null) {
                            val retries = autoRetryCounts[result.itemId] ?: 0
                            if (retries < MAX_AUTO_MERGE_RETRIES) {
                                val outcome = resolveWithRemote(
                                    context = context,
                                    itemId = result.itemId,
                                    itemKind = matchedOutbox.itemKind,
                                    outbox = matchedOutbox,
                                    existingConflict = null,
                                    remoteItem = remoteItem,
                                    remoteRevision = remoteRev,
                                    remoteDevice = null,
                                    forceRemoteDeleted = result.error == "remote_deleted",
                                )
                                if (outcome == ConflictOutcome.AUTO_RESOLVED) {
                                    autoRetryCounts[result.itemId] = retries + 1
                                    anyUiTouched = true
                                    if (matchedOutbox.itemKind == LedgerItemKind.ACCOUNT ||
                                        matchedOutbox.itemKind == LedgerItemKind.ENTRY
                                    ) {
                                        assetTouched = true
                                    }
                                    progressed++
                                    continue
                                }
                            } else {
                                saveManualConflictFromOutbox(
                                    context = context,
                                    outbox = matchedOutbox,
                                    remoteItem = remoteItem,
                                    remoteRevision = remoteRev,
                                    remoteDevice = null,
                                    reason = LedgerConflictReason.CORE_FIELDS_CONFLICT,
                                    forceRemoteDeleted = result.error == "remote_deleted",
                                )
                            }
                        } else if (matchedOutbox != null) {
                            saveManualConflictFromOutbox(
                                context = context,
                                outbox = matchedOutbox,
                                remoteItem = null,
                                remoteRevision = remoteRev,
                                remoteDevice = null,
                                reason = if (result.error == "remote_deleted") LedgerConflictReason.REMOTE_DELETED_LOCAL_EDITED else LedgerConflictReason.CORE_FIELDS_CONFLICT,
                                forceRemoteDeleted = result.error == "remote_deleted",
                            )
                        }
                        progressed++
                    }

                    else -> LedgerSyncRepository.markFailed(context, result.operationId, "同步结果未知")
                }
            }
            if (assetTouched) AssetStore.refreshFromSync()
            if (anyUiTouched) io.github.mymoney.systems.SystemIntegration.refresh(context)
            if (progressed == 0) {
                batchOutbox.forEach { LedgerSyncRepository.markFailed(context, it.operationId, "同步未推进") }
                break
            }
            runCatching { refreshStatus(context) }
        }
        return pushedTotal
    }

    private enum class ConflictOutcome {
        AUTO_RESOLVED,
        USER_CONFLICT,
    }

    private data class ParsedOutbox(
        val operation: String,
        val payloadMap: Map<*, *>?,
        val payloadJson: String,
        val contentUpdatedAt: Long,
    )

    private fun parseOutbox(rawJson: String): ParsedOutbox? {
        val m = LedgerPayloadCodec.decodePayloadMap(rawJson) ?: return null
        val op = m["operation"] as? String ?: "put"
        val payloadMap = m["payload"] as? Map<*, *>
        val payloadJson = payloadMap?.let { MiniJson.encode(it) } ?: ""
        val ts = (m["contentUpdatedAt"] as? Number)?.toLong() ?: 0L
        return ParsedOutbox(op, payloadMap, payloadJson, ts)
    }

    private fun isPayloadDeleted(remoteItem: LedgerRemoteItem, forceRemoteDeleted: Boolean): Boolean {
        if (forceRemoteDeleted || remoteItem.deletedAt != null) return true
        val map = LedgerPayloadCodec.decodePayloadMap(remoteItem.payloadJson) ?: return false
        return map["deleted"] == true || (map["deletedAt"] as? Number)?.toLong() != null
    }

    private suspend fun resolveWithRemote(
        context: Context,
        itemId: String,
        itemKind: String,
        outbox: LedgerOutboxEntity?,
        existingConflict: LedgerConflictEntity?,
        remoteItem: LedgerRemoteItem,
        remoteRevision: Long,
        remoteDevice: String?,
        forceRemoteDeleted: Boolean = false,
    ): ConflictOutcome {
        val parsedOutbox = outbox?.let { parseOutbox(it.requestJson) }
        val baseEntity = LedgerSyncRepository.revisionOf(context, itemId)
        val baseJson = baseEntity?.basePayloadJson ?: existingConflict?.basePayloadJson
        val baseMap = baseJson?.let { LedgerPayloadCodec.decodePayloadMap(it) }
        val remoteDeleted = isPayloadDeleted(remoteItem, forceRemoteDeleted)
        val remoteMap = if (remoteDeleted) null else LedgerPayloadCodec.decodePayloadMap(remoteItem.payloadJson)
        val remoteUpdatedAt = remoteItem.contentUpdatedAt ?: System.currentTimeMillis()
        val remoteBaseJson = if (remoteDeleted) null else remoteItem.payloadJson

        when (itemKind) {
            LedgerItemKind.BILL -> {
                val syncId = itemId.removePrefix("bill:")
                val baseBill = baseMap?.let { runCatching { LedgerPayloadCodec.decodeBill(it, 0L) }.getOrNull() }
                val conflictLocalMap = existingConflict?.localPayload?.let { LedgerPayloadCodec.decodePayloadMap(it) }
                val localDeleted = when {
                    parsedOutbox != null -> parsedOutbox.operation == "delete"
                    conflictLocalMap != null -> conflictLocalMap["deleted"] == true ||
                        (conflictLocalMap["deletedAt"] as? Number)?.toLong() != null
                    else -> false
                }
                val localBill: BillEntity? = if (localDeleted) null else {
                    LedgerSyncRepository.localBillBySyncId(context, syncId)
                        ?: parsedOutbox?.payloadMap?.let { runCatching { LedgerPayloadCodec.decodeBill(it, parsedOutbox.contentUpdatedAt) }.getOrNull() }
                        ?: conflictLocalMap?.let { runCatching { LedgerPayloadCodec.decodeBill(it, 0L) }.getOrNull() }
                }
                val remoteBill = remoteMap?.let { runCatching { LedgerPayloadCodec.decodeBill(it, remoteUpdatedAt) }.getOrNull() }

                return when (val decision = LedgerConflictResolver.resolveBill(baseBill, localBill, localDeleted, remoteBill, remoteDeleted)) {
                    is LedgerConflictResolver.BillResolution.AutoResolved -> {
                        LedgerSyncRepository.applyAutoResolvedBill(context, decision.bill, decision.deleted, syncId)
                        LedgerSyncRepository.noteRevision(
                            context = context,
                            itemId = itemId,
                            itemKind = LedgerItemKind.BILL,
                            revision = remoteRevision,
                            basePayloadJson = remoteBaseJson,
                            updatedAt = remoteUpdatedAt,
                        )
                        LedgerSyncRepository.clearConflict(context, itemId)
                        if (decision.needsPush) {
                            val op = if (decision.deleted) "delete" else if (remoteDeleted) "restore" else "put"
                            val payload = if (decision.deleted || decision.bill == null) {
                                linkedMapOf<String, Any?>("syncId" to syncId)
                            } else {
                                LedgerPayloadCodec.encodeBill(decision.bill)
                            }
                            val ts = decision.bill?.updatedAt ?: System.currentTimeMillis()
                            LedgerSyncRepository.requeueWithBase(context, itemId, LedgerItemKind.BILL, op, payload, ts, remoteRevision)
                        } else {
                            LedgerSyncRepository.clearOutboxForItem(context, itemId)
                        }
                        ConflictOutcome.AUTO_RESOLVED
                    }

                    is LedgerConflictResolver.BillResolution.NeedsUser -> {
                        val localJson = if (localDeleted || localBill == null) {
                            val ts = parsedOutbox?.contentUpdatedAt ?: System.currentTimeMillis()
                            MiniJson.encode(mapOf("syncId" to syncId, "deleted" to true, "updatedAt" to ts))
                        } else {
                            MiniJson.encode(LedgerPayloadCodec.encodeBill(localBill))
                        }
                        val remoteJson = if (remoteDeleted) {
                            MiniJson.encode(mapOf("syncId" to syncId, "deleted" to true, "updatedAt" to remoteUpdatedAt))
                        } else {
                            remoteItem.payloadJson
                        }
                        outbox?.let { LedgerSyncRepository.markFailed(context, it.operationId, "双端修改了同一笔账单") }
                        LedgerSyncRepository.saveConflict(
                            context,
                            LedgerConflictEntity(
                                itemId = itemId,
                                itemKind = LedgerItemKind.BILL,
                                localPayload = localJson,
                                remotePayload = remoteJson,
                                remoteRevision = remoteRevision,
                                remoteDevice = remoteDevice ?: existingConflict?.remoteDevice,
                                remoteUpdatedAt = remoteUpdatedAt,
                                createdAt = existingConflict?.createdAt ?: System.currentTimeMillis(),
                                basePayloadJson = baseJson,
                                conflictReason = decision.reason,
                            ),
                        )
                        ConflictOutcome.USER_CONFLICT
                    }
                }
            }

            LedgerItemKind.ACCOUNT -> {
                val accId = itemId.removePrefix("account:")
                val baseAcc = baseMap?.let { runCatching { LedgerPayloadCodec.decodeAccount(it) }.getOrNull() }
                val localDeleted = parsedOutbox?.operation == "delete"
                val localAcc: AssetAccount? = if (localDeleted) null else {
                    LedgerSyncRepository.localAccountById(context, accId)
                        ?: parsedOutbox?.payloadMap?.let { runCatching { LedgerPayloadCodec.decodeAccount(it) }.getOrNull() }
                }
                val remoteAcc = remoteMap?.let { runCatching { LedgerPayloadCodec.decodeAccount(it) }.getOrNull() }
                val localTs = maxOf(localAcc?.updatedAt ?: 0L, parsedOutbox?.contentUpdatedAt ?: 0L)
                val decision = LedgerConflictResolver.resolveAccount(
                    base = baseAcc,
                    local = localAcc,
                    localDeleted = localDeleted,
                    remote = remoteAcc,
                    remoteDeleted = remoteDeleted,
                    localUpdatedAt = localTs,
                    remoteUpdatedAt = maxOf(remoteAcc?.updatedAt ?: 0L, remoteUpdatedAt),
                ) as LedgerConflictResolver.AccountResolution.AutoResolved

                if (decision.deleted || decision.account == null) {
                    LedgerSyncRepository.deleteAccountDirect(context, accId, decision.updatedAt)
                } else {
                    LedgerSyncRepository.upsertAccountDirect(context, decision.account)
                }
                LedgerSyncRepository.noteRevision(
                    context, itemId, LedgerItemKind.ACCOUNT, remoteRevision, remoteBaseJson, decision.updatedAt,
                )
                LedgerSyncRepository.clearConflict(context, itemId)
                if (decision.needsPush) {
                    val op = if (decision.deleted) "delete" else if (remoteDeleted) "restore" else "put"
                    val payload = if (decision.deleted || decision.account == null) {
                        linkedMapOf<String, Any?>("syncId" to accId)
                    } else {
                        LedgerPayloadCodec.encodeAccount(decision.account)
                    }
                    LedgerSyncRepository.requeueWithBase(
                        context, itemId, LedgerItemKind.ACCOUNT, op, payload, decision.updatedAt, remoteRevision,
                    )
                } else {
                    LedgerSyncRepository.clearOutboxForItem(context, itemId)
                }
                return ConflictOutcome.AUTO_RESOLVED
            }

            LedgerItemKind.ENTRY -> {
                val entryId = itemId.removePrefix("entry:")
                val localDeleted = parsedOutbox?.operation == "delete"
                val localEntry: AssetEntry? = if (localDeleted) null else {
                    LedgerSyncRepository.localEntryById(context, entryId)
                        ?: parsedOutbox?.payloadMap?.let { runCatching { LedgerPayloadCodec.decodeEntry(it) }.getOrNull() }
                }
                val remoteEntry = remoteMap?.let { runCatching { LedgerPayloadCodec.decodeEntry(it) }.getOrNull() }
                val decision = LedgerConflictResolver.resolveEntry(
                    local = localEntry,
                    localDeleted = localDeleted,
                    remote = remoteEntry,
                    remoteDeleted = remoteDeleted,
                    localUpdatedAt = maxOf(localEntry?.updatedAt ?: 0L, parsedOutbox?.contentUpdatedAt ?: 0L),
                    remoteUpdatedAt = maxOf(remoteEntry?.updatedAt ?: 0L, remoteUpdatedAt),
                ) as LedgerConflictResolver.EntryResolution.AutoResolved

                if (decision.deleted || decision.entry == null) {
                    io.github.mymoney.data.AppDb.get(context).assets().deleteEntry(entryId)
                } else {
                    LedgerSyncRepository.upsertEntryDirect(context, decision.entry)
                }
                LedgerSyncRepository.noteRevision(
                    context, itemId, LedgerItemKind.ENTRY, remoteRevision, remoteBaseJson, decision.updatedAt,
                )
                LedgerSyncRepository.clearConflict(context, itemId)
                if (decision.needsPush) {
                    val op = if (decision.deleted) "delete" else if (remoteDeleted) "restore" else "put"
                    val payload = if (decision.deleted || decision.entry == null) {
                        linkedMapOf<String, Any?>("syncId" to entryId)
                    } else {
                        LedgerPayloadCodec.encodeEntry(decision.entry)
                    }
                    LedgerSyncRepository.requeueWithBase(
                        context, itemId, LedgerItemKind.ENTRY, op, payload, decision.updatedAt, remoteRevision,
                    )
                } else {
                    LedgerSyncRepository.clearOutboxForItem(context, itemId)
                }
                return ConflictOutcome.AUTO_RESOLVED
            }

            LedgerItemKind.META -> {
                val baseMeta = baseMap?.let { LedgerPayloadCodec.decodeMeta(it, 0L) }
                val localMeta = parsedOutbox?.payloadMap?.let {
                    LedgerPayloadCodec.decodeMeta(it, parsedOutbox.contentUpdatedAt)
                } ?: LedgerSyncRepository.currentMetaSnapshot(context)
                val remoteMeta = remoteMap?.let { LedgerPayloadCodec.decodeMeta(it, remoteUpdatedAt) }
                    ?: return ConflictOutcome.AUTO_RESOLVED
                val resolved = LedgerConflictResolver.mergeMeta(baseMeta, localMeta, remoteMeta)
                LedgerSyncRepository.applyMetaDirect(context, resolved.meta)
                LedgerSyncRepository.noteRevision(
                    context, itemId, LedgerItemKind.META, remoteRevision, remoteItem.payloadJson, resolved.meta.updatedAt,
                )
                LedgerSyncRepository.clearConflict(context, itemId)
                if (resolved.needsPush) {
                    val payload = LedgerPayloadCodec.encodeMeta(
                        resolved.meta.monthStartDay,
                        resolved.meta.expenseGroups,
                        resolved.meta.incomeGroups,
                        resolved.meta.updatedAt,
                    )
                    LedgerSyncRepository.requeueWithBase(
                        context, itemId, LedgerItemKind.META, "put", payload, resolved.meta.updatedAt, remoteRevision,
                    )
                } else {
                    LedgerSyncRepository.clearOutboxForItem(context, itemId)
                }
                return ConflictOutcome.AUTO_RESOLVED
            }

            else -> {
                LedgerSyncRepository.noteRevision(context, itemId, itemKind, remoteRevision, remoteBaseJson)
                LedgerSyncRepository.clearOutboxForItem(context, itemId)
                return ConflictOutcome.AUTO_RESOLVED
            }
        }
    }

    private suspend fun saveManualConflictFromOutbox(
        context: Context,
        outbox: LedgerOutboxEntity,
        remoteItem: LedgerRemoteItem?,
        remoteRevision: Long,
        remoteDevice: String?,
        reason: String,
        forceRemoteDeleted: Boolean,
    ) {
        val parsed = parseOutbox(outbox.requestJson)
        val syncId = outbox.itemId.removePrefix("bill:")
        val localBill = if (parsed?.operation == "delete") null else {
            LedgerSyncRepository.localBillBySyncId(context, syncId)
                ?: parsed?.payloadMap?.let { runCatching { LedgerPayloadCodec.decodeBill(it, parsed.contentUpdatedAt) }.getOrNull() }
        }
        val localJson = if (parsed?.operation == "delete" || localBill == null) {
            MiniJson.encode(mapOf("syncId" to syncId, "deleted" to true, "updatedAt" to (parsed?.contentUpdatedAt ?: System.currentTimeMillis())))
        } else {
            MiniJson.encode(LedgerPayloadCodec.encodeBill(localBill))
        }
        val remoteDeleted = remoteItem == null || isPayloadDeleted(remoteItem, forceRemoteDeleted)
        val remoteJson = if (remoteDeleted || remoteItem == null) {
            MiniJson.encode(mapOf("syncId" to syncId, "deleted" to true, "updatedAt" to (remoteItem?.contentUpdatedAt ?: System.currentTimeMillis())))
        } else {
            remoteItem.payloadJson
        }
        val baseJson = LedgerSyncRepository.revisionOf(context, outbox.itemId)?.basePayloadJson
        LedgerSyncRepository.markFailed(context, outbox.operationId, "双端同步冲突，请核对处理")
        LedgerSyncRepository.saveConflict(
            context,
            LedgerConflictEntity(
                itemId = outbox.itemId,
                itemKind = outbox.itemKind,
                localPayload = localJson,
                remotePayload = remoteJson,
                remoteRevision = remoteRevision,
                remoteDevice = remoteDevice,
                remoteUpdatedAt = remoteItem?.contentUpdatedAt,
                createdAt = System.currentTimeMillis(),
                basePayloadJson = baseJson,
                conflictReason = reason,
            ),
        )
    }
}
