package io.github.mymoney

import io.github.mymoney.data.AssetAccount
import io.github.mymoney.data.AssetEntry
import io.github.mymoney.data.BillEntity
import io.github.mymoney.data.CategoryGroup
import io.github.mymoney.data.Reimburse
import io.github.mymoney.data.ledgersync.LedgerConflictReason
import io.github.mymoney.data.ledgersync.LedgerConflictResolver
import io.github.mymoney.data.ledgersync.LedgerConflictResolver.AccountResolution
import io.github.mymoney.data.ledgersync.LedgerConflictResolver.BillResolution
import io.github.mymoney.data.ledgersync.LedgerConflictResolver.EntryResolution
import io.github.mymoney.data.ledgersync.LedgerPayloadCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 手机 + 平板共享账本双向同步冲突解决引擎单元测试。 */
class LedgerConflictResolverTest {

    private fun bill(
        syncId: String = "s1",
        priceCents: Long = 2500L,
        type: String = "EXPENSE",
        timeMillis: Long = 1_730_000_000_000L,
        category: String? = "餐饮",
        subCategory: String? = "午餐",
        accountId: String? = "acc-wx",
        account: String? = "微信支付",
        note: String? = "工作餐",
        reimburseStatus: String = Reimburse.NONE,
        reimbursedAt: Long? = null,
        reimburseAccountId: String? = null,
        updatedAt: Long = 1000L,
    ) = BillEntity(
        id = 1L,
        priceCents = priceCents,
        type = type,
        timeMillis = timeMillis,
        merchant = "麦当劳",
        method = "微信",
        orderTail = "1234",
        sourcePkg = "com.tencent.mm",
        strategy = "manual",
        fingerprint = "fp-$syncId",
        createdAt = 1_730_000_000_000L,
        category = category,
        subCategory = subCategory,
        account = account,
        note = note,
        recognitionId = null,
        accountId = accountId,
        transferAccountId = null,
        assetLinked = true,
        assetKey = "key-$syncId",
        transferFeeCents = 0L,
        feeParentKey = null,
        transferAccount = null,
        syncId = syncId,
        updatedAt = updatedAt,
        reimburseStatus = reimburseStatus,
        reimbursedAt = reimbursedAt,
        reimburseAccountId = reimburseAccountId,
    )

    private fun account(
        id: String = "acc-1",
        name: String = "微信支付",
        sortOrder: Int = 0,
        archived: Boolean = false,
        iconKey: String? = "wallet",
        colorHex: String? = "#0070F5",
        updatedAt: Long = 1000L,
    ) = AssetAccount(
        id = id,
        name = name,
        kind = "PAYMENT",
        aliases = "[]",
        sortOrder = sortOrder,
        archived = archived,
        included = true,
        initialized = true,
        createdAt = 500L,
        updatedAt = updatedAt,
        quickSelect = true,
        cardTail = "8888",
        iconKey = iconKey,
        colorHex = colorHex,
    )

    private fun entry(
        id: String = "e1",
        deltaCents: Long = -2500L,
        note: String = "午餐",
        updatedAt: Long = 1000L,
    ) = AssetEntry(
        id = id,
        operationId = "op-$id",
        accountId = "acc-wx",
        deltaCents = deltaCents,
        kind = "BILL",
        note = note,
        createdAt = 900L,
        billKey = "key-s1",
        updatedAt = updatedAt,
    )

    @Test
    fun bill3WayMergesDisjointLowRiskFields() {
        val base = bill(category = "餐饮", subCategory = "午餐", note = "原备注", updatedAt = 1000L)
        val local = base.copy(note = "手机修改的备注", updatedAt = 2000L)
        val remote = base.copy(category = "公司", subCategory = "加班餐", updatedAt = 3000L)

        val res = LedgerConflictResolver.resolveBill(base, local, false, remote, false)
        assertTrue(res is BillResolution.AutoResolved)
        val auto = res as BillResolution.AutoResolved
        assertFalse(auto.deleted)
        assertTrue(auto.needsPush)
        assertEquals("手机修改的备注", auto.bill?.note)
        assertEquals("公司", auto.bill?.category)
        assertEquals("加班餐", auto.bill?.subCategory)
        assertEquals(3000L, auto.bill?.updatedAt)
    }

    @Test
    fun bill3WayMergesReimburseAndNoteEditedOnDifferentDevices() {
        val base = bill(reimburseStatus = Reimburse.NONE, note = "打车", updatedAt = 1000L)
        val local = base.copy(
            reimburseStatus = Reimburse.REIMBURSED,
            reimbursedAt = 2200L,
            reimburseAccountId = "acc-bank",
            updatedAt = 2200L,
        )
        val remote = base.copy(note = "去客户公司打车", updatedAt = 2500L)

        val res = LedgerConflictResolver.resolveBill(base, local, false, remote, false)
        assertTrue(res is BillResolution.AutoResolved)
        val auto = res as BillResolution.AutoResolved
        assertEquals(Reimburse.REIMBURSED, auto.bill?.reimburseStatus)
        assertEquals("acc-bank", auto.bill?.reimburseAccountId)
        assertEquals(2200L, auto.bill?.reimbursedAt)
        assertEquals("去客户公司打车", auto.bill?.note)
        assertTrue(auto.needsPush)
    }

    @Test
    fun bill3WayUsesLwwForSameLowRiskFieldAndRemoteOnTie() {
        val base = bill(note = "初始", updatedAt = 1000L)
        val localNewer = base.copy(note = "本机较新", updatedAt = 5000L)
        val remoteOlder = base.copy(note = "远端较旧", updatedAt = 4000L)
        val r1 = LedgerConflictResolver.resolveBill(base, localNewer, false, remoteOlder, false) as BillResolution.AutoResolved
        assertEquals("本机较新", r1.bill?.note)
        assertTrue(r1.needsPush)

        val localTie = base.copy(note = "本机同刻", updatedAt = 5000L)
        val remoteTie = base.copy(note = "远端同刻", updatedAt = 5000L)
        val r2 = LedgerConflictResolver.resolveBill(base, localTie, false, remoteTie, false) as BillResolution.AutoResolved
        assertEquals("远端同刻", r2.bill?.note)
        assertFalse(r2.needsPush)
    }

    @Test
    fun bill3WayFlagsCoreFieldConflictsForUser() {
        val base = bill(priceCents = 2500L, accountId = "acc-wx", type = "EXPENSE", timeMillis = 1_730_000_000_000L)

        // 1) 双端改金额
        val amountRes = LedgerConflictResolver.resolveBill(
            base, base.copy(priceCents = 2800L, updatedAt = 2000L), false,
            base.copy(priceCents = 3000L, updatedAt = 3000L), false,
        )
        assertEquals(BillResolution.NeedsUser(LedgerConflictReason.CORE_FIELDS_CONFLICT), amountRes)

        // 2) 双端改账户 ID
        val accRes = LedgerConflictResolver.resolveBill(
            base, base.copy(accountId = "acc-zfb", updatedAt = 2000L), false,
            base.copy(accountId = "acc-bank", updatedAt = 3000L), false,
        )
        assertEquals(BillResolution.NeedsUser(LedgerConflictReason.CORE_FIELDS_CONFLICT), accRes)

        // 3) 双端改类型
        val typeRes = LedgerConflictResolver.resolveBill(
            base, base.copy(type = "REFUND", updatedAt = 2000L), false,
            base.copy(type = "INCOME", updatedAt = 3000L), false,
        )
        assertEquals(BillResolution.NeedsUser(LedgerConflictReason.CORE_FIELDS_CONFLICT), typeRes)

        // 4) 双端改账单时间
        val timeRes = LedgerConflictResolver.resolveBill(
            base, base.copy(timeMillis = 1_730_000_100_000L, updatedAt = 2000L), false,
            base.copy(timeMillis = 1_730_000_200_000L, updatedAt = 3000L), false,
        )
        assertEquals(BillResolution.NeedsUser(LedgerConflictReason.CORE_FIELDS_CONFLICT), timeRes)
    }

    @Test
    fun billDeleteVsEditAndBothDeletedHandling() {
        val base = bill()
        val remoteEdited = base.copy(priceCents = 4200L, updatedAt = 3000L)
        val localEdited = base.copy(note = "改一下", updatedAt = 3000L)

        val localDel = LedgerConflictResolver.resolveBill(base, null, true, remoteEdited, false)
        assertEquals(BillResolution.NeedsUser(LedgerConflictReason.LOCAL_DELETED_REMOTE_EDITED), localDel)

        val remoteDel = LedgerConflictResolver.resolveBill(base, localEdited, false, null, true)
        assertEquals(BillResolution.NeedsUser(LedgerConflictReason.REMOTE_DELETED_LOCAL_EDITED), remoteDel)

        val bothDel = LedgerConflictResolver.resolveBill(base, null, true, null, true) as BillResolution.AutoResolved
        assertTrue(bothDel.deleted)
        assertNull(bothDel.bill)
        assertFalse(bothDel.needsPush)
    }

    @Test
    fun billFallbackWithoutBaseAllowsLowRiskLwwButRejectsCoreDifference() {
        val localLow = bill(note = "本机备注", updatedAt = 6000L)
        val remoteLow = bill(category = "交通", note = "远端备注", updatedAt = 5000L)
        val lowRes = LedgerConflictResolver.resolveBill(null, localLow, false, remoteLow, false) as BillResolution.AutoResolved
        assertEquals("本机备注", lowRes.bill?.note)
        assertEquals("餐饮", lowRes.bill?.category)
        assertTrue(lowRes.needsPush)

        val remoteDiffPrice = bill(priceCents = 9900L, updatedAt = 7000L)
        val priceRes = LedgerConflictResolver.resolveBill(null, localLow, false, remoteDiffPrice, false)
        assertEquals(BillResolution.NeedsUser(LedgerConflictReason.CORE_FIELDS_CONFLICT), priceRes)
    }

    @Test
    fun account3WayMergeAndDeleteLwwConvergeAutomatically() {
        val base = account(name = "微信", sortOrder = 0, archived = false, iconKey = "wallet", updatedAt = 1000L)
        val local = base.copy(name = "微信零钱", updatedAt = 2000L)
        val remote = base.copy(iconKey = "smartphone", sortOrder = 3, updatedAt = 3000L)

        val mergedRes = LedgerConflictResolver.resolveAccount(base, local, false, remote, false) as AccountResolution.AutoResolved
        assertFalse(mergedRes.deleted)
        assertTrue(mergedRes.needsPush)
        assertEquals("微信零钱", mergedRes.account?.name)
        assertEquals("smartphone", mergedRes.account?.iconKey)
        assertEquals(3, mergedRes.account?.sortOrder)

        // 删除 vs 编辑按 updatedAt LWW 自动收敛
        val delWins = LedgerConflictResolver.resolveAccount(
            base = base,
            local = local,
            localDeleted = false,
            remote = null,
            remoteDeleted = true,
            localUpdatedAt = 2000L,
            remoteUpdatedAt = 5000L,
        ) as AccountResolution.AutoResolved
        assertTrue(delWins.deleted)
        assertFalse(delWins.needsPush)

        val keepLocalWins = LedgerConflictResolver.resolveAccount(
            base = base,
            local = local,
            localDeleted = false,
            remote = null,
            remoteDeleted = true,
            localUpdatedAt = 6000L,
            remoteUpdatedAt = 5000L,
        ) as AccountResolution.AutoResolved
        assertFalse(keepLocalWins.deleted)
        assertEquals("微信零钱", keepLocalWins.account?.name)
        assertTrue(keepLocalWins.needsPush)
    }

    @Test
    fun entryAutoResolvesByTimestampAndTombstone() {
        val local = entry(deltaCents = -2500L, note = "本机新", updatedAt = 5000L)
        val remote = entry(deltaCents = -2500L, note = "远端旧", updatedAt = 4000L)

        val keepLocal = LedgerConflictResolver.resolveEntry(local, false, remote, false) as EntryResolution.AutoResolved
        assertEquals("本机新", keepLocal.entry?.note)
        assertTrue(keepLocal.needsPush)

        val remoteTomb = LedgerConflictResolver.resolveEntry(
            local = local,
            localDeleted = false,
            remote = null,
            remoteDeleted = true,
            localUpdatedAt = 5000L,
            remoteUpdatedAt = 8000L,
        ) as EntryResolution.AutoResolved
        assertTrue(remoteTomb.deleted)
        assertNull(remoteTomb.entry)
        assertFalse(remoteTomb.needsPush)
    }

    @Test
    fun metaMergeRespects3WayDeletionAndNoBaseUnion() {
        val base = LedgerPayloadCodec.LedgerMetaSnapshot(
            monthStartDay = 1,
            expenseGroups = listOf(
                CategoryGroup("餐饮", listOf("早餐", "午餐"), iconKey = "utensils", colorHex = "#E11D48"),
                CategoryGroup("旧分类", emptyList()),
            ),
            incomeGroups = listOf(CategoryGroup("工资", listOf("基本工资"))),
            updatedAt = 1000L,
        )
        // 本机删除了"旧分类"、新增"宠物"并添加"外卖"；远端更改"餐饮"配色、新增"旅行"并添加"夜宵"。
        val local = LedgerPayloadCodec.LedgerMetaSnapshot(
            monthStartDay = 1,
            expenseGroups = listOf(
                CategoryGroup("餐饮", listOf("早餐", "午餐", "外卖"), iconKey = "utensils", colorHex = "#E11D48"),
                CategoryGroup("宠物", listOf("猫粮")),
            ),
            incomeGroups = listOf(CategoryGroup("工资", listOf("基本工资"))),
            updatedAt = 2000L,
        )
        val remote = LedgerPayloadCodec.LedgerMetaSnapshot(
            monthStartDay = 15,
            expenseGroups = listOf(
                CategoryGroup("餐饮", listOf("早餐", "午餐", "夜宵"), iconKey = "utensils", colorHex = "#0070F5"),
                CategoryGroup("旧分类", emptyList()),
                CategoryGroup("旅行", listOf("机票")),
            ),
            incomeGroups = listOf(CategoryGroup("工资", listOf("基本工资"))),
            updatedAt = 3000L,
        )

        val resolved = LedgerConflictResolver.mergeMeta(base, local, remote)
        assertEquals(15, resolved.meta.monthStartDay)
        assertTrue(resolved.needsPush)
        val expNames = resolved.meta.expenseGroups.map { it.name }
        assertFalse("单侧删除且另一侧未改动的分类不应被幽灵复活", "旧分类" in expNames)
        assertTrue("旅行" in expNames)
        assertTrue("宠物" in expNames)
        val food = resolved.meta.expenseGroups.first { it.name == "餐饮" }
        assertEquals(setOf("早餐", "午餐", "夜宵", "外卖"), food.subs.toSet())
        assertEquals("#0070F5", food.colorHex)

        // 无 base 时并集保留两侧新增与二级分类
        val noBaseLocal = LedgerPayloadCodec.LedgerMetaSnapshot(
            monthStartDay = 1,
            expenseGroups = listOf(CategoryGroup("餐饮", listOf("外卖"), iconKey = "utensils")),
            incomeGroups = emptyList(),
            updatedAt = 1000L,
        )
        val noBaseRemote = LedgerPayloadCodec.LedgerMetaSnapshot(
            monthStartDay = 5,
            expenseGroups = listOf(
                CategoryGroup("餐饮", listOf("堂食"), colorHex = "#0070F5"),
                CategoryGroup("娱乐", listOf("电影")),
            ),
            incomeGroups = emptyList(),
            updatedAt = 2000L,
        )
        val unionRes = LedgerConflictResolver.mergeMeta(null, noBaseLocal, noBaseRemote)
        assertEquals(5, unionRes.meta.monthStartDay)
        val unionFood = unionRes.meta.expenseGroups.first { it.name == "餐饮" }
        assertEquals(setOf("堂食", "外卖"), unionFood.subs.toSet())
        assertEquals("utensils", unionFood.iconKey)
        assertEquals("#0070F5", unionFood.colorHex)
        assertTrue(unionRes.meta.expenseGroups.any { it.name == "娱乐" })
    }
}
