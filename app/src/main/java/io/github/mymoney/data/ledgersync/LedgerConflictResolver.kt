package io.github.mymoney.data.ledgersync

import io.github.mymoney.data.AssetAccount
import io.github.mymoney.data.AssetEntry
import io.github.mymoney.data.BillEntity
import io.github.mymoney.data.CategoryGroup

object LedgerConflictReason {
    const val CORE_FIELDS_CONFLICT = "CORE_FIELDS_CONFLICT"
    const val LOCAL_DELETED_REMOTE_EDITED = "LOCAL_DELETED_REMOTE_EDITED"
    const val REMOTE_DELETED_LOCAL_EDITED = "REMOTE_DELETED_LOCAL_EDITED"
}

/**
 * 纯 Kotlin 双向同步冲突解决引擎：
 * - 账单（bill）：基于 last-synced basePayload 做真 3-way 字段合并；
 *   单侧修改或双端仅低风险字段修改自动收敛；双端改敏感核心字段或删改冲突交由用户裁决。
 * - 账户（account）：3-way 字段合并 + LWW 自动收敛。
 * - 流水（entry）：独立分录按 updatedAt / 删除墓碑自动收敛。
 * - 元配置（meta）：记账日 LWW + 分类树按名称智能合并。
 */
object LedgerConflictResolver {

    sealed class BillResolution {
        data class AutoResolved(
            val bill: BillEntity?,
            val deleted: Boolean,
            val needsPush: Boolean,
        ) : BillResolution()

        data class NeedsUser(val reason: String) : BillResolution()
    }

    sealed class AccountResolution {
        data class AutoResolved(
            val account: AssetAccount?,
            val deleted: Boolean,
            val updatedAt: Long,
            val needsPush: Boolean,
        ) : AccountResolution()
    }

    sealed class EntryResolution {
        data class AutoResolved(
            val entry: AssetEntry?,
            val deleted: Boolean,
            val updatedAt: Long,
            val needsPush: Boolean,
        ) : EntryResolution()
    }

    data class MetaResolution(
        val meta: LedgerPayloadCodec.LedgerMetaSnapshot,
        val needsPush: Boolean,
    )

    fun resolveBill(
        base: BillEntity?,
        local: BillEntity?,
        localDeleted: Boolean,
        remote: BillEntity?,
        remoteDeleted: Boolean,
    ): BillResolution {
        if (localDeleted && remoteDeleted) {
            return BillResolution.AutoResolved(bill = null, deleted = true, needsPush = false)
        }
        if (localDeleted && !remoteDeleted) {
            return if (remote == null) {
                BillResolution.AutoResolved(bill = null, deleted = true, needsPush = false)
            } else {
                BillResolution.NeedsUser(LedgerConflictReason.LOCAL_DELETED_REMOTE_EDITED)
            }
        }
        if (!localDeleted && remoteDeleted) {
            return if (local == null) {
                BillResolution.AutoResolved(bill = null, deleted = true, needsPush = false)
            } else {
                BillResolution.NeedsUser(LedgerConflictReason.REMOTE_DELETED_LOCAL_EDITED)
            }
        }

        if (local == null) {
            return BillResolution.AutoResolved(bill = remote, deleted = false, needsPush = false)
        }
        if (remote == null) {
            return BillResolution.AutoResolved(bill = local, deleted = false, needsPush = true)
        }

        if (sameBillBusiness(local, remote)) {
            val synced = local.copy(updatedAt = maxOf(local.updatedAt, remote.updatedAt), deletedAt = null)
            return BillResolution.AutoResolved(bill = synced, deleted = false, needsPush = false)
        }

        val localNewer = local.updatedAt > remote.updatedAt

        if (base == null) {
            if (hasCoreBillDifference(local, remote)) {
                return BillResolution.NeedsUser(LedgerConflictReason.CORE_FIELDS_CONFLICT)
            }
            val merged = mergeBillFields(base = null, local = local, remote = remote, localNewer = localNewer)
            return BillResolution.AutoResolved(
                bill = merged,
                deleted = false,
                needsPush = !sameBillBusiness(merged, remote),
            )
        }

        val coreConflict =
            dualConflict(base.priceCents, local.priceCents, remote.priceCents) ||
                dualConflict(base.type, local.type, remote.type) ||
                dualConflict(base.timeMillis, local.timeMillis, remote.timeMillis) ||
                dualConflict(base.accountId, local.accountId, remote.accountId) ||
                dualConflict(base.transferAccountId, local.transferAccountId, remote.transferAccountId) ||
                dualConflict(base.transferFeeCents, local.transferFeeCents, remote.transferFeeCents) ||
                dualConflict(base.assetLinked, local.assetLinked, remote.assetLinked) ||
                dualConflict(base.reimburseStatus, local.reimburseStatus, remote.reimburseStatus) ||
                dualConflict(base.reimburseAccountId, local.reimburseAccountId, remote.reimburseAccountId)

        if (coreConflict) {
            return BillResolution.NeedsUser(LedgerConflictReason.CORE_FIELDS_CONFLICT)
        }

        val merged = mergeBillFields(base = base, local = local, remote = remote, localNewer = localNewer)
        return BillResolution.AutoResolved(
            bill = merged,
            deleted = false,
            needsPush = !sameBillBusiness(merged, remote),
        )
    }

    fun resolveAccount(
        base: AssetAccount?,
        local: AssetAccount?,
        localDeleted: Boolean,
        remote: AssetAccount?,
        remoteDeleted: Boolean,
        localUpdatedAt: Long = local?.updatedAt ?: 0L,
        remoteUpdatedAt: Long = remote?.updatedAt ?: 0L,
    ): AccountResolution {
        if (localDeleted && remoteDeleted) {
            return AccountResolution.AutoResolved(
                account = null,
                deleted = true,
                updatedAt = maxOf(localUpdatedAt, remoteUpdatedAt),
                needsPush = false,
            )
        }
        if (localDeleted || remoteDeleted) {
            val lTime = localUpdatedAt.takeIf { it > 0 } ?: local?.updatedAt ?: 0L
            val rTime = remoteUpdatedAt.takeIf { it > 0 } ?: remote?.updatedAt ?: 0L
            return if (rTime >= lTime) {
                AccountResolution.AutoResolved(
                    account = if (remoteDeleted) null else remote,
                    deleted = remoteDeleted,
                    updatedAt = rTime,
                    needsPush = false,
                )
            } else {
                AccountResolution.AutoResolved(
                    account = if (localDeleted) null else local,
                    deleted = localDeleted,
                    updatedAt = lTime,
                    needsPush = true,
                )
            }
        }

        if (local == null) {
            val t = remote?.updatedAt ?: remoteUpdatedAt
            return AccountResolution.AutoResolved(remote, deleted = false, updatedAt = t, needsPush = false)
        }
        if (remote == null) {
            return AccountResolution.AutoResolved(local, deleted = false, updatedAt = local.updatedAt, needsPush = true)
        }

        if (sameAccountBusiness(local, remote)) {
            val maxU = maxOf(local.updatedAt, remote.updatedAt, localUpdatedAt, remoteUpdatedAt)
            return AccountResolution.AutoResolved(
                account = local.copy(updatedAt = maxU),
                deleted = false,
                updatedAt = maxU,
                needsPush = false,
            )
        }

        val lTime = maxOf(local.updatedAt, localUpdatedAt)
        val rTime = maxOf(remote.updatedAt, remoteUpdatedAt)
        val localNewer = lTime > rTime
        val createdAt = listOfNotNull(base?.createdAt, local.createdAt, remote.createdAt)
            .filter { it >= 0L }
            .minOrNull() ?: 0L
        val updatedAt = maxOf(lTime, rTime, createdAt)

        val hasBase = base != null
        val merged = AssetAccount(
            id = local.id,
            name = pick3Way(hasBase, base?.name, local.name, remote.name, localNewer),
            kind = pick3Way(hasBase, base?.kind, local.kind, remote.kind, localNewer),
            aliases = pick3Way(hasBase, base?.aliases, local.aliases, remote.aliases, localNewer),
            sortOrder = pick3Way(hasBase, base?.sortOrder, local.sortOrder, remote.sortOrder, localNewer),
            archived = pick3Way(hasBase, base?.archived, local.archived, remote.archived, localNewer),
            included = pick3Way(hasBase, base?.included, local.included, remote.included, localNewer),
            initialized = pick3Way(hasBase, base?.initialized, local.initialized, remote.initialized, localNewer),
            createdAt = createdAt,
            updatedAt = updatedAt,
            quickSelect = pick3Way(hasBase, base?.quickSelect, local.quickSelect, remote.quickSelect, localNewer),
            cardTail = pick3Way(hasBase, base?.cardTail, local.cardTail, remote.cardTail, localNewer),
            creditLimitCents = pick3Way(hasBase, base?.creditLimitCents, local.creditLimitCents, remote.creditLimitCents, localNewer),
            billingDay = pick3Way(hasBase, base?.billingDay, local.billingDay, remote.billingDay, localNewer),
            repaymentDay = pick3Way(hasBase, base?.repaymentDay, local.repaymentDay, remote.repaymentDay, localNewer),
            iconKey = pick3Way(hasBase, base?.iconKey, local.iconKey, remote.iconKey, localNewer),
            colorHex = pick3Way(hasBase, base?.colorHex, local.colorHex, remote.colorHex, localNewer),
        )
        return AccountResolution.AutoResolved(
            account = merged,
            deleted = false,
            updatedAt = updatedAt,
            needsPush = !sameAccountBusiness(merged, remote),
        )
    }

    fun resolveEntry(
        local: AssetEntry?,
        localDeleted: Boolean,
        remote: AssetEntry?,
        remoteDeleted: Boolean,
        localUpdatedAt: Long = local?.updatedAt ?: local?.createdAt ?: 0L,
        remoteUpdatedAt: Long = remote?.updatedAt ?: remote?.createdAt ?: 0L,
    ): EntryResolution {
        if (localDeleted && remoteDeleted) {
            return EntryResolution.AutoResolved(
                entry = null,
                deleted = true,
                updatedAt = maxOf(localUpdatedAt, remoteUpdatedAt),
                needsPush = false,
            )
        }
        if (local == null && !localDeleted) {
            return EntryResolution.AutoResolved(
                entry = if (remoteDeleted) null else remote,
                deleted = remoteDeleted,
                updatedAt = remoteUpdatedAt,
                needsPush = false,
            )
        }
        if (remote == null && !remoteDeleted) {
            return EntryResolution.AutoResolved(
                entry = if (localDeleted) null else local,
                deleted = localDeleted,
                updatedAt = localUpdatedAt,
                needsPush = !localDeleted,
            )
        }
        val lTime = localUpdatedAt.takeIf { it > 0L }
            ?: local?.updatedAt?.takeIf { it > 0L }
            ?: local?.createdAt
            ?: 0L
        val rTime = remoteUpdatedAt.takeIf { it > 0L }
            ?: remote?.updatedAt?.takeIf { it > 0L }
            ?: remote?.createdAt
            ?: 0L
        return if (rTime >= lTime) {
            EntryResolution.AutoResolved(
                entry = if (remoteDeleted) null else remote,
                deleted = remoteDeleted,
                updatedAt = rTime,
                needsPush = false,
            )
        } else {
            val same = !localDeleted && !remoteDeleted && local != null && remote != null &&
                sameEntryBusiness(local, remote)
            EntryResolution.AutoResolved(
                entry = if (localDeleted) null else local,
                deleted = localDeleted,
                updatedAt = lTime,
                needsPush = !same,
            )
        }
    }

    fun mergeMeta(
        base: LedgerPayloadCodec.LedgerMetaSnapshot?,
        local: LedgerPayloadCodec.LedgerMetaSnapshot,
        remote: LedgerPayloadCodec.LedgerMetaSnapshot,
    ): MetaResolution {
        val localNewer = local.updatedAt > remote.updatedAt
        val mergedDay = pick3Way(base != null, base?.monthStartDay, local.monthStartDay, remote.monthStartDay, localNewer)
            .coerceIn(1, 31)
        val mergedExpense = mergeCategoryGroups(
            baseGroups = base?.expenseGroups,
            localGroups = local.expenseGroups,
            remoteGroups = remote.expenseGroups,
            localNewer = localNewer,
        )
        val mergedIncome = mergeCategoryGroups(
            baseGroups = base?.incomeGroups,
            localGroups = local.incomeGroups,
            remoteGroups = remote.incomeGroups,
            localNewer = localNewer,
        )
        val merged = LedgerPayloadCodec.LedgerMetaSnapshot(
            monthStartDay = mergedDay,
            expenseGroups = mergedExpense,
            incomeGroups = mergedIncome,
            updatedAt = maxOf(local.updatedAt, remote.updatedAt),
        )
        val needsPush = merged.monthStartDay != remote.monthStartDay ||
            merged.expenseGroups != remote.expenseGroups ||
            merged.incomeGroups != remote.incomeGroups
        return MetaResolution(meta = merged, needsPush = needsPush)
    }

    private fun mergeCategoryGroups(
        baseGroups: List<CategoryGroup>?,
        localGroups: List<CategoryGroup>,
        remoteGroups: List<CategoryGroup>,
        localNewer: Boolean,
    ): List<CategoryGroup> {
        val baseMap = baseGroups?.associateBy { it.name }
        val localMap = localGroups.associateBy { it.name }
        val remoteMap = remoteGroups.associateBy { it.name }

        val primary = if (localNewer) localGroups else remoteGroups
        val secondary = if (localNewer) remoteGroups else localGroups
        val orderedNames = LinkedHashSet<String>()
        primary.forEach { orderedNames += it.name }
        secondary.forEach { orderedNames += it.name }

        val result = ArrayList<CategoryGroup>(orderedNames.size)
        for (name in orderedNames) {
            val bg = baseMap?.get(name)
            val lg = localMap[name]
            val rg = remoteMap[name]
            if (bg != null) {
                if (lg == null && rg != null && rg == bg) continue
                if (rg == null && lg != null && lg == bg) continue
            }
            val group = when {
                lg != null && rg != null -> {
                    val baseSubs = bg?.subs?.toSet()
                    val newerSubs = if (localNewer) lg.subs else rg.subs
                    val olderSubs = if (localNewer) rg.subs else lg.subs
                    val mergedSubs = LinkedHashSet<String>(newerSubs.size + olderSubs.size)
                    mergedSubs.addAll(newerSubs)
                    for (sub in olderSubs) {
                        if (baseSubs == null || sub !in baseSubs) {
                            mergedSubs.add(sub)
                        }
                    }
                    val iconKey = if (bg != null) {
                        pick3Way(true, bg.iconKey, lg.iconKey, rg.iconKey, localNewer)
                    } else {
                        val newerIcon = if (localNewer) lg.iconKey else rg.iconKey
                        val olderIcon = if (localNewer) rg.iconKey else lg.iconKey
                        newerIcon ?: olderIcon
                    }
                    val colorHex = if (bg != null) {
                        pick3Way(true, bg.colorHex, lg.colorHex, rg.colorHex, localNewer)
                    } else {
                        val newerColor = if (localNewer) lg.colorHex else rg.colorHex
                        val olderColor = if (localNewer) rg.colorHex else lg.colorHex
                        newerColor ?: olderColor
                    }
                    CategoryGroup(
                        name = name,
                        subs = mergedSubs.toList(),
                        iconKey = iconKey,
                        colorHex = colorHex,
                    )
                }
                lg != null -> lg
                rg != null -> rg
                else -> continue
            }
            result += group
        }
        return result
    }

    private fun hasCoreBillDifference(local: BillEntity, remote: BillEntity): Boolean =
        local.priceCents != remote.priceCents ||
            local.type != remote.type ||
            local.timeMillis != remote.timeMillis ||
            local.accountId != remote.accountId ||
            local.transferAccountId != remote.transferAccountId ||
            local.transferFeeCents != remote.transferFeeCents ||
            local.assetLinked != remote.assetLinked ||
            local.reimburseStatus != remote.reimburseStatus ||
            local.reimburseAccountId != remote.reimburseAccountId

    private fun mergeBillFields(
        base: BillEntity?,
        local: BillEntity,
        remote: BillEntity,
        localNewer: Boolean,
    ): BillEntity {
        val hasBase = base != null
        return local.copy(
            id = local.id,
            syncId = local.syncId,
            priceCents = pick3Way(hasBase, base?.priceCents, local.priceCents, remote.priceCents, localNewer),
            type = pick3Way(hasBase, base?.type, local.type, remote.type, localNewer),
            timeMillis = pick3Way(hasBase, base?.timeMillis, local.timeMillis, remote.timeMillis, localNewer),
            merchant = pick3Way(hasBase, base?.merchant, local.merchant, remote.merchant, localNewer),
            method = pick3Way(hasBase, base?.method, local.method, remote.method, localNewer),
            orderTail = pick3Way(hasBase, base?.orderTail, local.orderTail, remote.orderTail, localNewer),
            sourcePkg = pick3Way(hasBase, base?.sourcePkg, local.sourcePkg, remote.sourcePkg, localNewer),
            strategy = pick3Way(hasBase, base?.strategy, local.strategy, remote.strategy, localNewer),
            fingerprint = pick3Way(hasBase, base?.fingerprint, local.fingerprint, remote.fingerprint, localNewer),
            createdAt = pick3Way(hasBase, base?.createdAt, local.createdAt, remote.createdAt, localNewer),
            category = pick3Way(hasBase, base?.category, local.category, remote.category, localNewer),
            subCategory = pick3Way(hasBase, base?.subCategory, local.subCategory, remote.subCategory, localNewer),
            account = pick3Way(hasBase, base?.account, local.account, remote.account, localNewer),
            note = pick3Way(hasBase, base?.note, local.note, remote.note, localNewer),
            recognitionId = pick3Way(hasBase, base?.recognitionId, local.recognitionId, remote.recognitionId, localNewer),
            accountId = pick3Way(hasBase, base?.accountId, local.accountId, remote.accountId, localNewer),
            transferAccountId = pick3Way(hasBase, base?.transferAccountId, local.transferAccountId, remote.transferAccountId, localNewer),
            assetLinked = pick3Way(hasBase, base?.assetLinked, local.assetLinked, remote.assetLinked, localNewer),
            assetKey = pick3Way(hasBase, base?.assetKey, local.assetKey, remote.assetKey, localNewer),
            transferFeeCents = pick3Way(hasBase, base?.transferFeeCents, local.transferFeeCents, remote.transferFeeCents, localNewer),
            feeParentKey = pick3Way(hasBase, base?.feeParentKey, local.feeParentKey, remote.feeParentKey, localNewer),
            transferAccount = pick3Way(hasBase, base?.transferAccount, local.transferAccount, remote.transferAccount, localNewer),
            productName = pick3Way(hasBase, base?.productName, local.productName, remote.productName, localNewer),
            productSource = pick3Way(hasBase, base?.productSource, local.productSource, remote.productSource, localNewer),
            noteOrigin = pick3Way(hasBase, base?.noteOrigin, local.noteOrigin, remote.noteOrigin, localNewer),
            noteTemplateSnapshot = pick3Way(hasBase, base?.noteTemplateSnapshot, local.noteTemplateSnapshot, remote.noteTemplateSnapshot, localNewer),
            updatedAt = maxOf(local.updatedAt, remote.updatedAt),
            deletedAt = null,
            reimburseStatus = pick3Way(hasBase, base?.reimburseStatus, local.reimburseStatus, remote.reimburseStatus, localNewer),
            reimbursedAt = pick3Way(hasBase, base?.reimbursedAt, local.reimbursedAt, remote.reimbursedAt, localNewer),
            reimburseAccountId = pick3Way(hasBase, base?.reimburseAccountId, local.reimburseAccountId, remote.reimburseAccountId, localNewer),
        )
    }

    internal fun sameBillBusiness(a: BillEntity, b: BillEntity): Boolean =
        a.syncId == b.syncId &&
            a.priceCents == b.priceCents &&
            a.type == b.type &&
            a.timeMillis == b.timeMillis &&
            a.merchant == b.merchant &&
            a.method == b.method &&
            a.orderTail == b.orderTail &&
            a.sourcePkg == b.sourcePkg &&
            a.strategy == b.strategy &&
            a.fingerprint == b.fingerprint &&
            a.createdAt == b.createdAt &&
            a.category == b.category &&
            a.subCategory == b.subCategory &&
            a.account == b.account &&
            a.note == b.note &&
            a.recognitionId == b.recognitionId &&
            a.accountId == b.accountId &&
            a.transferAccountId == b.transferAccountId &&
            a.assetLinked == b.assetLinked &&
            a.assetKey == b.assetKey &&
            a.transferFeeCents == b.transferFeeCents &&
            a.feeParentKey == b.feeParentKey &&
            a.transferAccount == b.transferAccount &&
            a.productName == b.productName &&
            a.productSource == b.productSource &&
            a.noteOrigin == b.noteOrigin &&
            a.noteTemplateSnapshot == b.noteTemplateSnapshot &&
            a.reimburseStatus == b.reimburseStatus &&
            a.reimbursedAt == b.reimbursedAt &&
            a.reimburseAccountId == b.reimburseAccountId

    private fun sameAccountBusiness(a: AssetAccount, b: AssetAccount): Boolean =
        a.id == b.id &&
            a.name == b.name &&
            a.kind == b.kind &&
            a.aliases == b.aliases &&
            a.sortOrder == b.sortOrder &&
            a.archived == b.archived &&
            a.included == b.included &&
            a.initialized == b.initialized &&
            a.quickSelect == b.quickSelect &&
            a.cardTail == b.cardTail &&
            a.creditLimitCents == b.creditLimitCents &&
            a.billingDay == b.billingDay &&
            a.repaymentDay == b.repaymentDay &&
            a.iconKey == b.iconKey &&
            a.colorHex == b.colorHex

    private fun sameEntryBusiness(a: AssetEntry, b: AssetEntry): Boolean =
        a.id == b.id &&
            a.operationId == b.operationId &&
            a.accountId == b.accountId &&
            a.deltaCents == b.deltaCents &&
            a.kind == b.kind &&
            a.note == b.note &&
            a.createdAt == b.createdAt &&
            a.billKey == b.billKey &&
            a.reversalOf == b.reversalOf &&
            a.deletedAt == b.deletedAt

    private fun <T> dualConflict(base: T, local: T, remote: T): Boolean =
        local != remote && local != base && remote != base

    private fun <T> pick3Way(hasBase: Boolean, base: Any?, local: T, remote: T, localNewer: Boolean): T {
        if (local == remote) return local
        if (hasBase) {
            if (local == base && remote != base) return remote
            if (remote == base && local != base) return local
        }
        return if (localNewer) local else remote
    }
}
