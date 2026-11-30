package io.github.mymoney.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class TabletDashboardAnalyticsTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun atDay(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        LocalDate.of(year, month, day)
            .atTime(hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun bill(
        id: Long,
        priceCents: Long,
        type: String,
        timeMillis: Long,
        category: String? = "餐饮",
        subCategory: String? = null,
        accountId: String? = "acc-wx",
        account: String? = "微信",
        reimburseStatus: String = Reimburse.NONE,
        assetKey: String = "",
        deletedAt: Long? = null,
        merchant: String? = "商户$id",
        productName: String? = null,
        note: String? = null,
        orderTail: String? = null,
        method: String? = null,
    ) = BillEntity(
        id = id,
        priceCents = priceCents,
        type = type,
        timeMillis = timeMillis,
        merchant = merchant,
        method = method,
        orderTail = orderTail,
        sourcePkg = "io.github.mymoney.manual",
        strategy = "MANUAL",
        fingerprint = "fp-$id",
        createdAt = timeMillis,
        category = category,
        subCategory = subCategory,
        account = account,
        note = note,
        productName = productName,
        accountId = accountId,
        assetKey = assetKey,
        deletedAt = deletedAt,
        reimburseStatus = reimburseStatus,
    )

    private fun account(
        id: String,
        name: String,
        kind: String = "PAYMENT",
        included: Boolean = true,
        initialized: Boolean = true,
    ) = AssetAccount(
        id = id,
        name = name,
        kind = kind,
        included = included,
        initialized = initialized,
        createdAt = 1_000L,
        updatedAt = 1_000L,
    )

    private fun entry(
        id: String,
        accountId: String,
        deltaCents: Long,
        kind: String,
        createdAt: Long,
        billKey: String? = null,
        reversalOf: String? = null,
        deletedAt: Long? = null,
    ) = AssetEntry(
        id = id,
        operationId = "op-$id",
        accountId = accountId,
        deltaCents = deltaCents,
        kind = kind,
        note = "note-$id",
        createdAt = createdAt,
        billKey = billKey,
        reversalOf = reversalOf,
        deletedAt = deletedAt,
    )

    @Test
    fun reimbursedExpenseExcludedFromNetExpenseWhilePendingRemainsIncluded() {
        val period = LedgerMonthPeriod(YearMonth.of(2026, 11), day = 1, zone = zone)
        val bills = listOf(
            bill(1, 50_00, "EXPENSE", atDay(2026, 11, 2), reimburseStatus = Reimburse.NONE),
            bill(2, 30_00, "EXPENSE", atDay(2026, 11, 3), reimburseStatus = Reimburse.PENDING),
            bill(3, 40_00, "EXPENSE", atDay(2026, 11, 4), reimburseStatus = Reimburse.REIMBURSED),
            bill(4, 200_00, "INCOME", atDay(2026, 11, 5), category = "工资"),
            bill(5, 10_00, "REFUND", atDay(2026, 11, 6), category = "退款"),
            bill(6, 500_00, "TRANSFER", atDay(2026, 11, 7), category = null),
            bill(7, 999_00, "EXPENSE", atDay(2026, 11, 8), deletedAt = 123L),
        )

        val totals = TabletDashboardAnalytics.computeTotals(bills, period.fromMillis, period.toMillis)
        assertEquals(80_00L, totals.expenseCents)
        assertEquals(2, totals.expenseCount)
        assertEquals(200_00L, totals.incomeCents)
        assertEquals(10_00L, totals.refundCents)
        assertEquals(500_00L, totals.transferCents)
        assertEquals(130_00L, totals.balanceCents) // 200 - 80 + 10
        assertEquals(30_00L, totals.pendingReimburseCents)
        assertEquals(1, totals.pendingReimburseCount)
        assertEquals(40_00L, totals.reimbursedCents)
        assertEquals(1, totals.reimbursedCount)
    }

    @Test
    fun partialPeriodComparesEqualElapsedDaysAndAppliesSmallBaseThreshold() {
        val period = LedgerMonthPeriod(YearMonth.of(2026, 11), day = 1, zone = zone)
        val today = LocalDate.of(2026, 11, 10)
        // 5 previous bills in Oct 1..10 (100_00 total) + 1 late bill Oct 25 ignored in partial compare
        val bills = listOf(
            bill(1, 20_00, "EXPENSE", atDay(2026, 10, 1)),
            bill(2, 20_00, "EXPENSE", atDay(2026, 10, 3)),
            bill(3, 20_00, "EXPENSE", atDay(2026, 10, 5)),
            bill(4, 20_00, "EXPENSE", atDay(2026, 10, 7)),
            bill(5, 20_00, "EXPENSE", atDay(2026, 10, 10)),
            bill(6, 900_00, "EXPENSE", atDay(2026, 10, 25)),
            // Current month Nov 1..10 = 120_00 (+20.0%)
            bill(7, 120_00, "EXPENSE", atDay(2026, 11, 4)),
            // Nov 11 is future relative to today -> excluded from visible trend future filter via isFuture
            bill(8, 50_00, "INCOME", atDay(2026, 11, 12), category = "工资"),
        )

        val snap = TabletDashboardAnalytics.computeOverview(
            bills = bills,
            accounts = emptyList(),
            entries = emptyList(),
            period = period,
            today = today,
            zone = zone,
        )

        assertTrue(snap.isPartial)
        assertEquals(10, snap.elapsedDays)
        assertEquals(30, snap.totalDays)
        assertEquals("vs 上期前10天", snap.baselineLabel)
        assertEquals(100_00L, snap.netExpenseDelta.previousCents)
        assertFalse(snap.netExpenseDelta.smallBase)
        assertEquals(20.0, snap.netExpenseDelta.percent!!, 0.01)
        assertEquals(DeltaDirection.UP, snap.netExpenseDelta.direction)
        assertEquals(DeltaTone.BAD, snap.netExpenseDelta.tone)

        val smallIncomeDelta = TabletDashboardAnalytics.makeDelta(
            currentCents = 100_00L,
            prevCents = 50_00L,
            prevCount = 3,
            lowerIsBetter = false,
            baselineLabel = "vs 上期",
        )
        assertTrue(smallIncomeDelta.smallBase)
        assertNull(smallIncomeDelta.percent)
        assertEquals(DeltaTone.NEUTRAL, smallIncomeDelta.tone)

        val nov12 = snap.trendPoints.first { it.date == LocalDate.of(2026, 11, 12) }
        assertTrue(nov12.isFuture)
    }

    @Test
    fun overviewComputesSavingsRateUncategorizedTopLargeBillsAnd12PeriodFlow() {
        val period = LedgerMonthPeriod(YearMonth.of(2026, 11), day = 1, zone = zone)
        val today = LocalDate.of(2026, 12, 1)
        val bills = listOf(
            bill(1, 1000_00, "INCOME", atDay(2026, 11, 1), category = "工资"),
            bill(2, 300_00, "EXPENSE", atDay(2026, 11, 2), category = "购物"),
            bill(3, 150_00, "EXPENSE", atDay(2026, 11, 5), category = null),
            bill(4, 50_00, "EXPENSE", atDay(2026, 11, 8), category = "餐饮"),
            bill(5, 25_00, "EXPENSE", atDay(2026, 11, 9), category = "交通"),
            bill(6, 40_00, "EXPENSE", atDay(2026, 9, 12), category = null),
        )

        val snap = TabletDashboardAnalytics.computeOverview(
            bills = bills,
            accounts = listOf(account("acc-wx", "微信")),
            entries = emptyList(),
            period = period,
            today = today,
            zone = zone,
        )

        assertFalse(snap.isPartial)
        assertEquals(525_00L, snap.totals.expenseCents)
        assertEquals(1000_00L, snap.totals.incomeCents)
        assertEquals(475_00L, snap.totals.balanceCents)
        assertEquals(47.5, snap.savingsRatePercent!!, 0.01)
        assertEquals(1, snap.periodUncategorizedCount)
        assertEquals(2, snap.totalUncategorizedCount)
        assertEquals(listOf(2L, 3L, 4L), snap.topLargeBills.map { it.id })
        assertEquals(12, snap.annualFlow.size)
        assertEquals(YearMonth.of(2025, 12), snap.annualFlow.first().period.month)
        assertEquals(YearMonth.of(2026, 11), snap.annualFlow.last().period.month)
    }

    @Test
    fun assetTimelineFinalPointStrictlyMatchesAssetMathSummary() {
        val accounts = listOf(
            account("a1", "招商储蓄", kind = "SAVINGS", included = true, initialized = true),
            account("a2", "招行信用卡", kind = "CREDIT", included = true, initialized = true),
            account("a3", "理财专户", kind = "OTHER_ASSET", included = false, initialized = true),
            account("a4", "未设余额", kind = "CASH", included = true, initialized = false),
        )
        val entries = listOf(
            entry("e1", "a1", 5000_00, "OPENING", atDay(2026, 10, 1)),
            entry("e2", "a1", -200_00, "BILL", atDay(2026, 10, 15), billKey = "b1"),
            entry("e3", "a2", -800_00, "BILL", atDay(2026, 10, 20), billKey = "b2"),
            entry("e4", "a1", 100_00, "ADJUSTMENT", atDay(2026, 11, 2)),
            entry("e5", "a1", -100_00, "REVERSAL", atDay(2026, 11, 3), reversalOf = "e4"),
            entry("e6", "a3", 9999_00, "OPENING", atDay(2026, 10, 10)),
            entry("e7", "a1", 7777_00, "BILL", atDay(2026, 11, 5), deletedAt = 999L),
        )
        val activeEntries = entries.filter { it.deletedAt == null }
        val expectedSummary = AssetMath.summary(accounts, activeEntries)
        val timeline = TabletDashboardAnalytics.computeAssetTimeline(
            accounts = accounts,
            entries = entries,
            nowMillis = atDay(2026, 11, 29),
            zone = zone,
        )

        assertTrue(timeline.isNotEmpty())
        val last = timeline.last()
        assertEquals(expectedSummary.assets, last.assetsCents)
        assertEquals(expectedSummary.debts, last.debtsCents)
        assertEquals(expectedSummary.net, last.netCents)
        assertEquals(AssetMath.balance("a1", activeEntries), last.accountBalances["a1"])
        assertEquals(AssetMath.balance("a2", activeEntries), last.accountBalances["a2"])
        assertEquals(AssetMath.balance("a3", activeEntries), last.accountBalances["a3"])
    }

    @Test
    fun assetTimelineUsesMonthlySamplingOver400Days() {
        val accounts = listOf(account("a1", "主账户"))
        val entries = listOf(
            entry("e1", "a1", 1000_00, "OPENING", atDay(2024, 1, 5)),
            entry("e2", "a1", 500_00, "BILL", atDay(2026, 11, 20)),
        )
        val timeline = TabletDashboardAnalytics.computeAssetTimeline(
            accounts = accounts,
            entries = entries,
            nowMillis = atDay(2026, 11, 29),
            zone = zone,
        )
        assertEquals("2024-01", timeline.first().label)
        assertEquals("2026-11-29", timeline.last().label)
        assertEquals(1500_00L, timeline.last().netCents)
    }

    @Test
    fun accountAuditRowsAccumulatesRunningBalanceAndResolvesLinkedBillIdDescending() {
        val entries = listOf(
            entry("e1", "a1", 1000_00, "OPENING", atDay(2026, 11, 1)),
            entry("e2", "a1", -250_00, "BILL", atDay(2026, 11, 2), billKey = "key-2"),
            entry("e3", "a1", 50_00, "REIMBURSE", atDay(2026, 11, 3), billKey = "key-2"),
            entry("e4", "a2", 999_00, "OPENING", atDay(2026, 11, 1)),
        )
        val bills = listOf(
            bill(id = 42L, priceCents = 250_00, type = "EXPENSE", timeMillis = atDay(2026, 11, 2), assetKey = "key-2"),
        )

        val rows = TabletDashboardAnalytics.computeAccountAuditRows("a1", entries, bills)
        assertEquals(3, rows.size)
        // Newest first (e3 -> e2 -> e1)
        assertEquals("e3", rows[0].id)
        assertEquals(800_00L, rows[0].runningBalanceCents)
        assertNotNull(rows[0].billId)
        assertEquals(42L, rows[0].billId)

        assertEquals("e2", rows[1].id)
        assertEquals(750_00L, rows[1].runningBalanceCents)
        assertEquals(42L, rows[1].billId)

        assertEquals("e1", rows[2].id)
        assertEquals(1000_00L, rows[2].runningBalanceCents)
        assertNull(rows[2].billId)
    }

    @Test
    fun deepAnalyticsComputesHeatmapMatrixBucketsMerchantsDrilldownAnd12Periods() {
        val period = LedgerMonthPeriod(YearMonth.of(2026, 11), day = 1, zone = zone)
        val today = LocalDate.of(2026, 11, 20)
        // Nov 2, 2026 is Monday; hour 19 -> slot 6 ("18–21")
        val bills = listOf(
            bill(1, 19_99, "EXPENSE", atDay(2026, 11, 2, 19), category = "餐饮", subCategory = "晚餐", merchant = "星巴克"),
            bill(2, 20_00, "EXPENSE", atDay(2026, 11, 2, 19), category = "餐饮", subCategory = null, merchant = null, productName = "手冲豆"),
            bill(3, 50_00, "EXPENSE", atDay(2026, 11, 4, 10), category = "购物", merchant = null, productName = null, note = "日用品补货"),
            bill(4, 150_00, "EXPENSE", atDay(2026, 11, 6, 21), category = "购物", subCategory = "数码", merchant = "京东"),
            bill(5, 350_00, "EXPENSE", atDay(2026, 11, 8, 9), category = "餐饮", subCategory = "聚餐", merchant = "海底捞"),
            bill(6, 1000_00, "EXPENSE", atDay(2026, 11, 10, 14), category = "旅行", merchant = "国航"),
            // Reimbursed & deleted excluded from net expense deep analytics
            bill(7, 888_00, "EXPENSE", atDay(2026, 11, 11, 12), category = "旅行", reimburseStatus = Reimburse.REIMBURSED, merchant = "差旅"),
            bill(8, 999_00, "EXPENSE", atDay(2026, 11, 12, 12), category = "餐饮", deletedAt = 1L, merchant = "已删商户"),
            // Earlier month inside 52-week heatmap & 6-period trend
            bill(9, 120_00, "EXPENSE", atDay(2026, 9, 15, 12), category = "餐饮", merchant = "麦当劳"),
            bill(10, 3000_00, "INCOME", atDay(2026, 11, 5, 10), category = "工资", merchant = "发薪"),
        )

        val snap = TabletDashboardAnalytics.computeDeepAnalytics(
            bills = bills,
            period = period,
            today = today,
            selectedCategory = "餐饮",
            zone = zone,
        )

        assertEquals(365, snap.calendarHeatmap.days.size)
        assertEquals(LocalDate.of(2026, 11, 30), snap.calendarHeatmap.endDate)
        val nov2 = snap.calendarHeatmap.days.first { it.date == LocalDate.of(2026, 11, 2) }
        assertTrue(nov2.inRange)
        assertEquals(39_99L, nov2.cents)
        assertEquals(2, nov2.count)
        assertEquals(0, nov2.weekday)
        assertEquals("餐饮", nov2.topCategories.first().name)
        val nov11 = snap.calendarHeatmap.days.first { it.date == LocalDate.of(2026, 11, 11) }
        assertEquals(0L, nov11.cents)
        assertEquals(0, nov11.tier)
        val peakHeatDay = snap.calendarHeatmap.days.first { it.date == LocalDate.of(2026, 11, 10) }
        assertEquals(4, peakHeatDay.tier)

        assertEquals(56, snap.weekdayHourMatrix.size)
        val monEvening = snap.weekdayHourMatrix.first { it.weekday == 0 && it.slot == 6 }
        assertEquals("周一", monEvening.weekdayLabel)
        assertEquals("18–21", monEvening.slotLabel)
        assertEquals(39_99L, monEvening.cents)
        assertEquals(2, monEvening.count)

        assertEquals("餐饮", snap.activeCategory)
        assertEquals(listOf("聚餐", "无二级分类", "晚餐"), snap.subCategories.map { it.name })
        assertEquals(6, snap.categoryTrend.size)
        assertEquals(120_00L, snap.categoryTrend.first { it.period.month == YearMonth.of(2026, 9) }.cents)
        assertEquals(389_99L, snap.categoryTrend.last().cents)

        assertEquals(listOf(1, 1, 1, 1, 1, 1), snap.amountBuckets.map { it.count })
        assertEquals("<¥20", snap.amountBuckets[0].label)
        assertEquals(">¥1k", snap.amountBuckets[5].label)

        val merchantNames = snap.merchants.map { it.name }
        assertTrue("国航" in merchantNames)
        assertTrue("手冲豆" in merchantNames)
        assertTrue("日用品补货" in merchantNames)
        assertFalse("差旅" in merchantNames)
        assertFalse("已删商户" in merchantNames)

        assertEquals(12, snap.periodComparison.size)
        val currentComp = snap.periodComparison.last()
        assertEquals("2026-11", currentComp.label)
        assertEquals(1589_99L, currentComp.expenseCents)
        assertEquals(3000_00L, currentComp.incomeCents)
        // today=Nov 20 -> elapsed 20 days
        assertEquals(1589_99L / 20L, currentComp.dailyAvgExpenseCents)
    }

    @Test
    fun filterAndSortBillsSupportsMultiDimensionalFacetsSearchSortingAndDrilldown() {
        val accounts = listOf(
            account("acc-wx", "微信零钱"),
            account("acc-cmb", "招行储蓄卡"),
        )
        val bills = listOf(
            bill(1, 35_00, "EXPENSE", atDay(2026, 11, 2, 12), category = "餐饮", subCategory = "午餐", accountId = "acc-wx", account = "旧名", merchant = "萨莉亚", orderTail = "9527"),
            bill(2, 120_00, "EXPENSE", atDay(2026, 11, 5, 18), category = null, accountId = "acc-cmb", account = "招行储蓄卡", reimburseStatus = Reimburse.PENDING, merchant = "机场快轨", note = "出差交通"),
            bill(3, 80_00, "EXPENSE", atDay(2026, 11, 6, 19), category = "交通", subCategory = null, accountId = "acc-cmb", account = "招行储蓄卡", reimburseStatus = Reimburse.REIMBURSED, merchant = "滴滴出行"),
            bill(4, 500_00, "INCOME", atDay(2026, 11, 7, 9), category = "工资", accountId = "acc-cmb", account = "招行储蓄卡", merchant = "公司转账"),
            bill(5, 999_00, "EXPENSE", atDay(2026, 11, 8, 9), category = "餐饮", deletedAt = 55L, merchant = "已删除"),
        )

        // Default all active
        val allRes = TabletDashboardAnalytics.filterAndSortBills(
            bills = bills,
            accounts = accounts,
            filter = TabletBillFilter(),
            configuredCategories = listOf("餐饮", "交通", "娱乐"),
        )
        assertEquals(listOf(4L, 3L, 2L, 1L), allRes.items.map { it.id })
        assertEquals(4, allRes.totalCount)
        assertEquals(155_00L, allRes.expenseCents) // bill 1 (35) + bill 2 (120); bill 3 is REIMBURSED
        assertEquals(500_00L, allRes.incomeCents)
        assertEquals(345_00L, allRes.balanceCents)
        assertEquals(1, allRes.pendingReimburseCount)
        assertEquals(120_00L, allRes.pendingReimburseCents)
        assertEquals(1, allRes.uncategorizedCount)
        assertTrue("微信零钱" in allRes.facets.accounts)
        assertTrue("招行储蓄卡" in allRes.facets.accounts)
        assertTrue("无二级分类" in allRes.facets.subCategoriesByCategory["交通"].orEmpty())

        // Order tail & resolved AssetAccount.name search
        val tailSearch = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(keyword = "9527"),
        )
        assertEquals(listOf(1L), tailSearch.items.map { it.id })

        val resolvedAccFilter = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(accountName = "微信零钱"),
        )
        assertEquals(listOf(1L), resolvedAccFilter.items.map { it.id })

        // Uncategorized filter + PENDING filter
        val uncatRes = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(category = "", reimburseStatus = Reimburse.PENDING),
        )
        assertEquals(listOf(2L), uncatRes.items.map { it.id })

        // Price descending sort
        val priceDesc = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(sort = TabletBillSort.PRICE_DESC),
        )
        assertEquals(listOf(4L, 2L, 3L, 1L), priceDesc.items.map { it.id })

        // Price ascending + minCents/maxCents
        val ranged = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(minCents = 30_00L, maxCents = 100_00L, sort = TabletBillSort.PRICE_ASC),
        )
        assertEquals(listOf(1L, 3L), ranged.items.map { it.id })

        // Category & Account sort
        val catSort = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(sort = TabletBillSort.CATEGORY_ASC),
        )
        assertEquals(listOf(3L, 4L, 2L, 1L), catSort.items.map { it.id }) // 交通 < 工资 < 未分类 < 餐饮

        val accSort = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(sort = TabletBillSort.ACCOUNT_ASC),
        )
        assertEquals(listOf(1L, 4L, 3L, 2L), accSort.items.map { it.id }) // 微信零钱 < 招行储蓄卡

        // StatisticsDrilldown scope
        val scope = StatisticsDrilldown(
            fromMillis = atDay(2026, 11, 1, 0),
            toMillis = atDay(2026, 11, 30, 0),
            type = "EXPENSE",
            groupName = "未分类",
            byAccount = false,
            periodLabel = "2026年11月",
        )
        val scopedRes = TabletDashboardAnalytics.filterAndSortBills(
            bills, accounts, TabletBillFilter(statisticsScope = scope),
        )
        assertEquals(listOf(2L), scopedRes.items.map { it.id })
    }
}
