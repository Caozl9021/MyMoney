package io.github.mymoney.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class DeltaDirection { UP, DOWN, FLAT }

enum class DeltaTone { GOOD, BAD, NEUTRAL }

data class MetricDelta(
    val previousCents: Long,
    val previousCount: Int,
    val diffCents: Long,
    val percent: Double?,
    val direction: DeltaDirection,
    val tone: DeltaTone,
    val smallBase: Boolean,
    val baselineLabel: String,
)

data class DashboardPeriodTotals(
    val expenseCents: Long = 0L,
    val incomeCents: Long = 0L,
    val refundCents: Long = 0L,
    val transferCents: Long = 0L,
    val balanceCents: Long = 0L,
    val expenseCount: Int = 0,
    val incomeCount: Int = 0,
    val refundCount: Int = 0,
    val transferCount: Int = 0,
    val totalCount: Int = 0,
    val pendingReimburseCents: Long = 0L,
    val pendingReimburseCount: Int = 0,
    val reimbursedCents: Long = 0L,
    val reimbursedCount: Int = 0,
)

data class DashboardTrendPoint(
    val date: LocalDate,
    val label: String,
    val fromMillis: Long,
    val toMillis: Long,
    val expenseCents: Long,
    val incomeCents: Long,
    val refundCents: Long,
    val balanceCents: Long,
    val prevExpenseCents: Long,
    val prevIncomeCents: Long,
    val count: Int,
    val isPartial: Boolean,
    val isFuture: Boolean,
)

data class AnnualFlowBucket(
    val period: LedgerMonthPeriod,
    val key: String,
    val label: String,
    val expenseCents: Long,
    val incomeCents: Long,
    val refundCents: Long,
    val balanceCents: Long,
    val isPartial: Boolean,
)

data class DashboardRankItem(
    val name: String,
    val parentCategory: String?,
    val cents: Long,
    val count: Int,
    val avgCents: Long,
    val ratio: Double,
    val delta: MetricDelta?,
)

data class OverviewDashboardSnapshot(
    val period: LedgerMonthPeriod,
    val isPartial: Boolean,
    val totalDays: Int,
    val elapsedDays: Int,
    val baselineLabel: String,
    val totals: DashboardPeriodTotals,
    val netExpenseDelta: MetricDelta,
    val incomeDelta: MetricDelta,
    val balanceDelta: MetricDelta,
    val dailyAvgExpenseCents: Long,
    val dailyAvgDelta: MetricDelta,
    val savingsRatePercent: Double?,
    val netWorth: AssetSummary,
    val trendPoints: List<DashboardTrendPoint>,
    val annualFlow: List<AnnualFlowBucket>,
    val topCategories: List<DashboardRankItem>,
    val topSubCategories: List<DashboardRankItem>,
    val topAccounts: List<DashboardRankItem>,
    val pendingReimburseCents: Long,
    val pendingReimburseCount: Int,
    val periodUncategorizedCount: Int,
    val totalUncategorizedCount: Int,
    val topLargeBills: List<BillEntity>,
)

data class AssetTimelinePoint(
    val label: String,
    val timestampMillis: Long,
    val assetsCents: Long,
    val debtsCents: Long,
    val netCents: Long,
    val accountBalances: Map<String, Long>,
)

data class AssetAuditRow(
    val id: String,
    val accountId: String,
    val createdAt: Long,
    val kind: String,
    val note: String,
    val deltaCents: Long,
    val runningBalanceCents: Long,
    val billKey: String?,
    val billId: Long?,
    val reversalOf: String?,
)

data class HeatmapCategoryPart(
    val name: String,
    val cents: Long,
)

data class CalendarHeatmapDay(
    val date: LocalDate,
    val weekday: Int,
    val cents: Long,
    val count: Int,
    val tier: Int,
    val inRange: Boolean,
    val topCategories: List<HeatmapCategoryPart>,
)

data class CalendarHeatmapData(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val thresholds: List<Long>,
    val days: List<CalendarHeatmapDay>,
)

data class WeekdayHourCell(
    val weekday: Int,
    val weekdayLabel: String,
    val slot: Int,
    val slotLabel: String,
    val cents: Long,
    val count: Int,
    val intensity: Double,
)

data class SubCategoryRankItem(
    val name: String,
    val cents: Long,
    val count: Int,
    val avgCents: Long,
    val ratioInCategory: Double,
)

data class CategoryPeriodPoint(
    val period: LedgerMonthPeriod,
    val label: String,
    val cents: Long,
    val count: Int,
)

data class MerchantRankItem(
    val name: String,
    val cents: Long,
    val count: Int,
    val avgCents: Long,
    val topCategory: String,
    val ratio: Double,
)

data class AmountBucketItem(
    val label: String,
    val minCentsInclusive: Long,
    val maxCentsExclusive: Long,
    val count: Int,
    val cents: Long,
    val countRatio: Double,
    val centsRatio: Double,
)

data class PeriodComparisonRow(
    val period: LedgerMonthPeriod,
    val label: String,
    val expenseCents: Long,
    val incomeCents: Long,
    val refundCents: Long,
    val balanceCents: Long,
    val savingsRatePercent: Double?,
    val billCount: Int,
    val expenseCount: Int,
    val dailyAvgExpenseCents: Long,
)

data class DeepAnalyticsSnapshot(
    val period: LedgerMonthPeriod,
    val totalExpenseCents: Long,
    val totalExpenseCount: Int,
    val calendarHeatmap: CalendarHeatmapData,
    val weekdayHourMatrix: List<WeekdayHourCell>,
    val categories: List<DashboardRankItem>,
    val activeCategory: String?,
    val subCategories: List<SubCategoryRankItem>,
    val categoryTrend: List<CategoryPeriodPoint>,
    val merchants: List<MerchantRankItem>,
    val amountBuckets: List<AmountBucketItem>,
    val periodComparison: List<PeriodComparisonRow>,
)

enum class TabletBillSort {
    TIME_DESC,
    TIME_ASC,
    PRICE_DESC,
    PRICE_ASC,
    CATEGORY_ASC,
    ACCOUNT_ASC,
}

data class TabletBillFilter(
    val keyword: String = "",
    val fromMillis: Long = Long.MIN_VALUE,
    val toMillis: Long = Long.MAX_VALUE,
    val type: String? = null,
    val category: String? = null,
    val subCategory: String? = null,
    val accountName: String? = null,
    val reimburseStatus: String? = null,
    val minCents: Long? = null,
    val maxCents: Long? = null,
    val statisticsScope: StatisticsDrilldown? = null,
    val sort: TabletBillSort = TabletBillSort.TIME_DESC,
)

data class TabletBillFacets(
    val categories: List<String>,
    val subCategoriesByCategory: Map<String, List<String>>,
    val accounts: List<String>,
)

data class TabletFilteredBillsResult(
    val items: List<BillEntity>,
    val totalCount: Int,
    val expenseCents: Long,
    val expenseCount: Int,
    val incomeCents: Long,
    val refundCents: Long,
    val balanceCents: Long,
    val avgExpenseCents: Long,
    val pendingReimburseCount: Int,
    val pendingReimburseCents: Long,
    val uncategorizedCount: Int,
    val facets: TabletBillFacets,
)

/**
 * 纯本地离线分析引擎：复用 Room 全量账单与资产分录数据，严格对齐 Web 端 `accounting.rs`/`queries.rs`
 * 以及 App `Reimburse.countsInExpense` / `AssetMath` 口径。
 */
object TabletDashboardAnalytics {

    fun makeDelta(
        currentCents: Long,
        prevCents: Long,
        prevCount: Int,
        lowerIsBetter: Boolean,
        baselineLabel: String,
    ): MetricDelta {
        val diff = currentCents - prevCents
        val smallBase = prevCount < 5 || prevCents == 0L
        val direction = when {
            diff > 0L -> DeltaDirection.UP
            diff < 0L -> DeltaDirection.DOWN
            else -> DeltaDirection.FLAT
        }
        if (smallBase) {
            return MetricDelta(
                previousCents = prevCents,
                previousCount = prevCount,
                diffCents = diff,
                percent = null,
                direction = direction,
                tone = DeltaTone.NEUTRAL,
                smallBase = true,
                baselineLabel = baselineLabel,
            )
        }
        val rawPct = (diff.toDouble() / abs(prevCents).toDouble()) * 100.0
        val pct = (rawPct * 10.0).roundToLong() / 10.0
        val tone = when {
            diff == 0L -> DeltaTone.NEUTRAL
            lowerIsBetter -> if (diff > 0L) DeltaTone.BAD else DeltaTone.GOOD
            else -> if (diff > 0L) DeltaTone.GOOD else DeltaTone.BAD
        }
        return MetricDelta(
            previousCents = prevCents,
            previousCount = prevCount,
            diffCents = diff,
            percent = pct,
            direction = direction,
            tone = tone,
            smallBase = false,
            baselineLabel = baselineLabel,
        )
    }

    fun computeTotals(
        bills: List<BillEntity>,
        fromMillis: Long,
        toMillis: Long,
    ): DashboardPeriodTotals {
        var expenseCents = 0L
        var incomeCents = 0L
        var refundCents = 0L
        var transferCents = 0L
        var expenseCount = 0
        var incomeCount = 0
        var refundCount = 0
        var transferCount = 0
        var totalCount = 0
        var pendingReimburseCents = 0L
        var pendingReimburseCount = 0
        var reimbursedCents = 0L
        var reimbursedCount = 0

        for (b in bills) {
            if (b.deletedAt != null) continue
            if (b.timeMillis < fromMillis || b.timeMillis >= toMillis) continue
            totalCount++
            when (b.type) {
                "EXPENSE" -> {
                    if (Reimburse.countsInExpense(b)) {
                        expenseCents = Math.addExact(expenseCents, b.priceCents)
                        expenseCount++
                    }
                    when (b.reimburseStatus) {
                        Reimburse.PENDING -> {
                            pendingReimburseCents = Math.addExact(pendingReimburseCents, b.priceCents)
                            pendingReimburseCount++
                        }
                        Reimburse.REIMBURSED -> {
                            reimbursedCents = Math.addExact(reimbursedCents, b.priceCents)
                            reimbursedCount++
                        }
                    }
                }
                "INCOME" -> {
                    incomeCents = Math.addExact(incomeCents, b.priceCents)
                    incomeCount++
                }
                "REFUND" -> {
                    refundCents = Math.addExact(refundCents, b.priceCents)
                    refundCount++
                }
                "TRANSFER" -> {
                    transferCents = Math.addExact(transferCents, b.priceCents)
                    transferCount++
                }
            }
        }
        val balanceCents = incomeCents - expenseCents + refundCents
        return DashboardPeriodTotals(
            expenseCents = expenseCents,
            incomeCents = incomeCents,
            refundCents = refundCents,
            transferCents = transferCents,
            balanceCents = balanceCents,
            expenseCount = expenseCount,
            incomeCount = incomeCount,
            refundCount = refundCount,
            transferCount = transferCount,
            totalCount = totalCount,
            pendingReimburseCents = pendingReimburseCents,
            pendingReimburseCount = pendingReimburseCount,
            reimbursedCents = reimbursedCents,
            reimbursedCount = reimbursedCount,
        )
    }

    private data class DayBucket(
        var expenseCents: Long = 0L,
        var incomeCents: Long = 0L,
        var refundCents: Long = 0L,
        var expenseCount: Int = 0,
    )

    private data class GroupAccum(
        var cents: Long = 0L,
        var count: Int = 0,
    )

    fun computeOverview(
        bills: List<BillEntity>,
        accounts: List<AssetAccount>,
        entries: List<AssetEntry>,
        period: LedgerMonthPeriod,
        today: LocalDate,
        zone: ZoneId = period.zone,
    ): OverviewDashboardSnapshot {
        val activeBills = bills.filter { it.deletedAt == null }
        val activeEntries = entries.filter { it.deletedAt == null }
        val prevPeriod = period.shift(-1L)

        val totalDays = ChronoUnit.DAYS.between(period.startDate, period.endExclusiveDate)
            .toInt()
            .coerceAtLeast(1)
        val isPartial = !today.isBefore(period.startDate) && today.isBefore(period.endExclusiveDate)
        val elapsedDays = if (isPartial) {
            (ChronoUnit.DAYS.between(period.startDate, today).toInt() + 1).coerceIn(1, totalDays)
        } else {
            totalDays
        }

        val compareEndExclusive = if (isPartial) {
            minOf(prevPeriod.startDate.plusDays(elapsedDays.toLong()), prevPeriod.endExclusiveDate)
        } else {
            prevPeriod.endExclusiveDate
        }
        val compareFromMillis = prevPeriod.fromMillis
        val compareToMillis = compareEndExclusive.atStartOfDay(zone).toInstant().toEpochMilli()
        val compDays = ChronoUnit.DAYS.between(prevPeriod.startDate, compareEndExclusive)
            .toInt()
            .coerceAtLeast(1)

        val curr = computeTotals(activeBills, period.fromMillis, period.toMillis)
        val prev = computeTotals(activeBills, compareFromMillis, compareToMillis)

        val baselineLabel = if (isPartial) "vs 上期前${elapsedDays}天" else "vs 上期"
        val dailyAvgExpenseCents = curr.expenseCents / elapsedDays.coerceAtLeast(1)
        val prevDailyAvgExpenseCents = prev.expenseCents / compDays.coerceAtLeast(1)
        val savingsRatePercent = if (curr.incomeCents > 0L) {
            ((curr.balanceCents.toDouble() / curr.incomeCents.toDouble()) * 1000.0).roundToLong() / 10.0
        } else {
            null
        }
        val netWorth = AssetMath.summary(accounts, activeEntries)

        val accountsById = accounts.associateBy { it.id }
        val dayMap = HashMap<LocalDate, DayBucket>()
        val catCurr = HashMap<String, GroupAccum>()
        val catPrev = HashMap<String, GroupAccum>()
        val subCurr = HashMap<Pair<String, String>, GroupAccum>()
        val accCurr = HashMap<String, GroupAccum>()
        val periodLargeBills = ArrayList<BillEntity>()
        var periodUncategorizedCount = 0
        var totalUncategorizedCount = 0
        var totalPendingReimburseCents = 0L
        var totalPendingReimburseCount = 0

        for (b in activeBills) {
            if (b.category.isNullOrBlank() && b.type != "TRANSFER") {
                totalUncategorizedCount++
            }
            if (Reimburse.eligible(b) && b.reimburseStatus == Reimburse.PENDING) {
                totalPendingReimburseCents = Math.addExact(totalPendingReimburseCents, b.priceCents)
                totalPendingReimburseCount++
            }

            val inCurr = b.timeMillis >= period.fromMillis && b.timeMillis < period.toMillis
            val inPrev = b.timeMillis >= compareFromMillis && b.timeMillis < compareToMillis
            if (!inCurr && !inPrev) continue

            val d = Instant.ofEpochMilli(b.timeMillis).atZone(zone).toLocalDate()
            val bucket = dayMap.getOrPut(d) { DayBucket() }
            if (Reimburse.countsInExpense(b)) {
                bucket.expenseCents = Math.addExact(bucket.expenseCents, b.priceCents)
                bucket.expenseCount++
            } else if (b.type == "INCOME") {
                bucket.incomeCents = Math.addExact(bucket.incomeCents, b.priceCents)
            } else if (b.type == "REFUND") {
                bucket.refundCents = Math.addExact(bucket.refundCents, b.priceCents)
            }

            if (inCurr) {
                if (b.category.isNullOrBlank() && b.type != "TRANSFER") {
                    periodUncategorizedCount++
                }
                if (Reimburse.countsInExpense(b)) {
                    periodLargeBills.add(b)
                    val catName = b.category?.trim()?.takeIf { it.isNotEmpty() } ?: "未分类"
                    catCurr.getOrPut(catName) { GroupAccum() }.apply {
                        cents = Math.addExact(cents, b.priceCents)
                        count++
                    }
                    b.subCategory?.trim()?.takeIf { it.isNotEmpty() }?.let { subName ->
                        subCurr.getOrPut(catName to subName) { GroupAccum() }.apply {
                            cents = Math.addExact(cents, b.priceCents)
                            count++
                        }
                    }
                    val accName = accountsById[b.accountId]?.name?.takeIf { it.isNotBlank() }
                        ?: b.account?.trim()?.takeIf { it.isNotEmpty() }
                        ?: "未知账户"
                    accCurr.getOrPut(accName) { GroupAccum() }.apply {
                        cents = Math.addExact(cents, b.priceCents)
                        count++
                    }
                }
            } else if (inPrev && Reimburse.countsInExpense(b)) {
                val catName = b.category?.trim()?.takeIf { it.isNotEmpty() } ?: "未分类"
                catPrev.getOrPut(catName) { GroupAccum() }.apply {
                    cents = Math.addExact(cents, b.priceCents)
                    count++
                }
            }
        }

        val trendPoints = ArrayList<DashboardTrendPoint>(totalDays)
        for (i in 0 until totalDays) {
            val d = period.startDate.plusDays(i.toLong())
            val prevD = prevPeriod.startDate.plusDays(i.toLong())
            val curBucket = dayMap[d]
            val prevBucket = if (prevD.isBefore(compareEndExclusive)) dayMap[prevD] else null
            val exp = curBucket?.expenseCents ?: 0L
            val inc = curBucket?.incomeCents ?: 0L
            val ref = curBucket?.refundCents ?: 0L
            trendPoints.add(
                DashboardTrendPoint(
                    date = d,
                    label = "${d.monthValue}/${d.dayOfMonth}",
                    fromMillis = d.atStartOfDay(zone).toInstant().toEpochMilli(),
                    toMillis = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
                    expenseCents = exp,
                    incomeCents = inc,
                    refundCents = ref,
                    balanceCents = inc - exp + ref,
                    prevExpenseCents = prevBucket?.expenseCents ?: 0L,
                    prevIncomeCents = prevBucket?.incomeCents ?: 0L,
                    count = curBucket?.expenseCount ?: 0,
                    isPartial = d == today && isPartial,
                    isFuture = d.isAfter(today),
                ),
            )
        }

        val annualFlow = (-11L..0L).map { offset ->
            val p = period.shift(offset)
            val tot = computeTotals(activeBills, p.fromMillis, p.toMillis)
            val lbl = if (p.month.monthValue == 1 || offset == -11L) {
                String.format(Locale.US, "%d/%02d", p.month.year % 100, p.month.monthValue)
            } else {
                "${p.month.monthValue}月"
            }
            AnnualFlowBucket(
                period = p,
                key = String.format(Locale.US, "%04d-%02d", p.month.year, p.month.monthValue),
                label = lbl,
                expenseCents = tot.expenseCents,
                incomeCents = tot.incomeCents,
                refundCents = tot.refundCents,
                balanceCents = tot.balanceCents,
                isPartial = !today.isBefore(p.startDate) && today.isBefore(p.endExclusiveDate),
            )
        }

        val topCategories = catCurr.entries.map { (name, acc) ->
            val prevAcc = catPrev[name]
            val ratio = if (curr.expenseCents > 0L) acc.cents.toDouble() / curr.expenseCents.toDouble() else 0.0
            DashboardRankItem(
                name = name,
                parentCategory = null,
                cents = acc.cents,
                count = acc.count,
                avgCents = if (acc.count > 0) acc.cents / acc.count else 0L,
                ratio = ratio,
                delta = makeDelta(
                    currentCents = acc.cents,
                    prevCents = prevAcc?.cents ?: 0L,
                    prevCount = prevAcc?.count ?: 0,
                    lowerIsBetter = true,
                    baselineLabel = baselineLabel,
                ),
            )
        }.sortedWith(compareByDescending<DashboardRankItem> { it.cents }.thenBy { it.name })

        val topSubCategories = subCurr.entries.map { (pair, acc) ->
            val ratio = if (curr.expenseCents > 0L) acc.cents.toDouble() / curr.expenseCents.toDouble() else 0.0
            DashboardRankItem(
                name = pair.second,
                parentCategory = pair.first,
                cents = acc.cents,
                count = acc.count,
                avgCents = if (acc.count > 0) acc.cents / acc.count else 0L,
                ratio = ratio,
                delta = null,
            )
        }.sortedWith(compareByDescending<DashboardRankItem> { it.cents }.thenBy { it.name }).take(8)

        val topAccounts = accCurr.entries.map { (name, acc) ->
            val ratio = if (curr.expenseCents > 0L) acc.cents.toDouble() / curr.expenseCents.toDouble() else 0.0
            DashboardRankItem(
                name = name,
                parentCategory = null,
                cents = acc.cents,
                count = acc.count,
                avgCents = if (acc.count > 0) acc.cents / acc.count else 0L,
                ratio = ratio,
                delta = null,
            )
        }.sortedWith(compareByDescending<DashboardRankItem> { it.cents }.thenBy { it.name })

        val topLargeBills = periodLargeBills
            .sortedWith(
                compareByDescending<BillEntity> { it.priceCents }
                    .thenByDescending { it.timeMillis }
                    .thenByDescending { it.id },
            )
            .take(3)

        return OverviewDashboardSnapshot(
            period = period,
            isPartial = isPartial,
            totalDays = totalDays,
            elapsedDays = elapsedDays,
            baselineLabel = baselineLabel,
            totals = curr,
            netExpenseDelta = makeDelta(
                curr.expenseCents,
                prev.expenseCents,
                prev.expenseCount,
                lowerIsBetter = true,
                baselineLabel = baselineLabel,
            ),
            incomeDelta = makeDelta(
                curr.incomeCents,
                prev.incomeCents,
                prev.incomeCount,
                lowerIsBetter = false,
                baselineLabel = baselineLabel,
            ),
            balanceDelta = makeDelta(
                curr.balanceCents,
                prev.balanceCents,
                prev.incomeCount + prev.expenseCount,
                lowerIsBetter = false,
                baselineLabel = baselineLabel,
            ),
            dailyAvgExpenseCents = dailyAvgExpenseCents,
            dailyAvgDelta = makeDelta(
                dailyAvgExpenseCents,
                prevDailyAvgExpenseCents,
                prev.expenseCount,
                lowerIsBetter = true,
                baselineLabel = baselineLabel,
            ),
            savingsRatePercent = savingsRatePercent,
            netWorth = netWorth,
            trendPoints = trendPoints,
            annualFlow = annualFlow,
            topCategories = topCategories,
            topSubCategories = topSubCategories,
            topAccounts = topAccounts,
            pendingReimburseCents = totalPendingReimburseCents,
            pendingReimburseCount = totalPendingReimburseCount,
            periodUncategorizedCount = periodUncategorizedCount,
            totalUncategorizedCount = totalUncategorizedCount,
            topLargeBills = topLargeBills,
        )
    }

    /**
     * 基于本地 `asset_entries` 按时间正序回放历史净资产与各初始化账户余额曲线；
     * 终结采样点截止到 `Long.MAX_VALUE`，确保末点严格对齐当前 `AssetMath.summary`。
     */
    fun computeAssetTimeline(
        accounts: List<AssetAccount>,
        entries: List<AssetEntry>,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<AssetTimelinePoint> {
        val initialized = accounts.filter { it.initialized }
        if (initialized.isEmpty()) return emptyList()

        val sortedEntries = entries
            .filter { it.deletedAt == null }
            .sortedWith(compareBy<AssetEntry> { it.createdAt }.thenBy { it.id })

        val minEntryMs = sortedEntries.firstOrNull()?.createdAt ?: nowMillis
        val maxMs = maxOf(nowMillis, minEntryMs)
        val minMs = minOf(minEntryMs, maxMs)

        val startDate = Instant.ofEpochMilli(minMs).atZone(zone).toLocalDate()
        val endDate = Instant.ofEpochMilli(maxMs).atZone(zone).toLocalDate()
        val totalDays = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0L)

        val sampleDates = ArrayList<Pair<String, Long>>()
        when {
            totalDays <= 90L -> {
                var d = startDate
                while (d.isBefore(endDate)) {
                    val nextDay = d.plusDays(1)
                    val cutoff = nextDay.atStartOfDay(zone).toInstant().toEpochMilli()
                    sampleDates.add(d.toString() to cutoff)
                    d = nextDay
                }
            }
            totalDays <= 400L -> {
                var d = startDate
                while (d.isBefore(endDate)) {
                    val nextD = minOf(d.plusDays(7), endDate)
                    val cutoff = nextD.atStartOfDay(zone).toInstant().toEpochMilli()
                    sampleDates.add(d.toString() to cutoff)
                    d = nextD
                }
            }
            else -> {
                var ym = YearMonth.from(startDate)
                val endYm = YearMonth.from(endDate)
                while (ym < endYm) {
                    val nextYm = ym.plusMonths(1)
                    val cutoff = nextYm.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    val label = String.format(Locale.US, "%04d-%02d", ym.year, ym.monthValue)
                    sampleDates.add(label to cutoff)
                    ym = nextYm
                }
            }
        }
        sampleDates.add(endDate.toString() to Long.MAX_VALUE)

        val runningBalances = HashMap<String, Long>(initialized.size)
        for (a in initialized) runningBalances[a.id] = 0L

        var entryIdx = 0
        val points = ArrayList<AssetTimelinePoint>(sampleDates.size)
        for ((label, cutoff) in sampleDates) {
            while (entryIdx < sortedEntries.size && sortedEntries[entryIdx].createdAt < cutoff) {
                val e = sortedEntries[entryIdx]
                val cur = runningBalances[e.accountId]
                if (cur != null) {
                    runningBalances[e.accountId] = Math.addExact(cur, e.deltaCents)
                }
                entryIdx++
            }

            var assets = 0L
            var debts = 0L
            for (a in initialized) {
                if (!a.included) continue
                val bal = runningBalances[a.id] ?: 0L
                if (bal >= 0L) assets = Math.addExact(assets, bal)
                else debts = Math.addExact(debts, Math.negateExact(bal))
            }
            val ts = if (cutoff == Long.MAX_VALUE) maxMs else cutoff - 1L
            points.add(
                AssetTimelinePoint(
                    label = label,
                    timestampMillis = ts,
                    assetsCents = assets,
                    debtsCents = debts,
                    netCents = Math.subtractExact(assets, debts),
                    accountBalances = runningBalances.toMap(),
                ),
            )
        }
        return points
    }

    /** 生成单账户倒序逐笔审计表（含每笔累计结后余额与关联账单 ID）。 */
    fun computeAccountAuditRows(
        accountId: String,
        entries: List<AssetEntry>,
        bills: List<BillEntity>,
    ): List<AssetAuditRow> {
        val sorted = entries
            .filter { it.accountId == accountId && it.deletedAt == null }
            .sortedWith(compareBy<AssetEntry> { it.createdAt }.thenBy { it.id })
        if (sorted.isEmpty()) return emptyList()

        val billByAssetKey = HashMap<String, BillEntity>()
        for (b in bills) {
            if (b.deletedAt == null && b.assetKey.isNotBlank()) {
                billByAssetKey[b.assetKey] = b
            }
        }

        var running = 0L
        val ascending = ArrayList<AssetAuditRow>(sorted.size)
        for (e in sorted) {
            running = Math.addExact(running, e.deltaCents)
            val linkedBill = e.billKey?.let { billByAssetKey[it] }
            val resolvedNote = e.note.trim().ifEmpty {
                linkedBill?.note?.trim()?.takeIf { it.isNotEmpty() }
                    ?: linkedBill?.merchant?.trim()?.takeIf { it.isNotEmpty() }
                    ?: linkedBill?.category?.trim()?.takeIf { it.isNotEmpty() }
                    ?: ""
            }
            ascending.add(
                AssetAuditRow(
                    id = e.id,
                    accountId = e.accountId,
                    createdAt = e.createdAt,
                    kind = e.kind,
                    note = resolvedNote,
                    deltaCents = e.deltaCents,
                    runningBalanceCents = running,
                    billKey = e.billKey,
                    billId = linkedBill?.id,
                    reversalOf = e.reversalOf,
                ),
            )
        }
        ascending.reverse()
        return ascending
    }

    private data class HeatmapDayAccum(
        var cents: Long = 0L,
        var count: Int = 0,
        val categories: HashMap<String, Long> = HashMap(),
    )

    private class MerchantAccum {
        var cents: Long = 0L
        var count: Int = 0
        val categories: HashMap<String, Long> = HashMap()
    }

    /**
     * Phase 3 平板深度可视化工作台离线聚合：52 周消费热力日历、7×8 星期×时段分布、
     * 一/二级分类联动及近 6 期趋势、6 档单笔金额直方图、Top 20 商户去向、近 12 期对比表。
     */
    fun computeDeepAnalytics(
        bills: List<BillEntity>,
        period: LedgerMonthPeriod,
        today: LocalDate,
        selectedCategory: String? = null,
        zone: ZoneId = period.zone,
    ): DeepAnalyticsSnapshot {
        val activeBills = bills.filter { it.deletedAt == null }
        val endDate = period.endExclusiveDate.minusDays(1)
        val heatmapStart = endDate.minusDays(364)
        val hmFromMillis = heatmapStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val hmToMillis = period.toMillis

        val dayAgg = HashMap<LocalDate, HeatmapDayAccum>()
        val matrixCents = Array(7) { LongArray(8) }
        val matrixCounts = Array(7) { IntArray(8) }
        val catMap = HashMap<String, GroupAccum>()
        val subByCat = HashMap<String, HashMap<String, GroupAccum>>()
        val merchantMap = HashMap<String, MerchantAccum>()

        val bucketDefs = listOf(
            Triple("<¥20", 0L, 2_000L),
            Triple("¥20–50", 2_000L, 5_000L),
            Triple("¥50–100", 5_000L, 10_000L),
            Triple("¥100–300", 10_000L, 30_000L),
            Triple("¥300–1k", 30_000L, 100_000L),
            Triple(">¥1k", 100_000L, Long.MAX_VALUE),
        )
        val histCounts = IntArray(bucketDefs.size)
        val histCents = LongArray(bucketDefs.size)

        var totalRangeExpense = 0L
        var totalRangeExpCount = 0

        for (b in activeBills) {
            if (!Reimburse.countsInExpense(b)) continue

            val zdt = Instant.ofEpochMilli(b.timeMillis).atZone(zone)
            val resolvedCat = b.category?.trim()?.takeIf { it.isNotEmpty() } ?: "未分类"

            if (b.timeMillis >= hmFromMillis && b.timeMillis < hmToMillis) {
                val d = zdt.toLocalDate()
                val acc = dayAgg.getOrPut(d) { HeatmapDayAccum() }
                acc.cents = Math.addExact(acc.cents, b.priceCents)
                acc.count++
                acc.categories[resolvedCat] = Math.addExact(acc.categories[resolvedCat] ?: 0L, b.priceCents)
            }

            if (b.timeMillis < period.fromMillis || b.timeMillis >= period.toMillis) continue

            totalRangeExpense = Math.addExact(totalRangeExpense, b.priceCents)
            totalRangeExpCount++

            val wd = (zdt.dayOfWeek.value - 1).coerceIn(0, 6)
            val slot = (zdt.hour / 3).coerceIn(0, 7)
            matrixCents[wd][slot] = Math.addExact(matrixCents[wd][slot], b.priceCents)
            matrixCounts[wd][slot]++

            catMap.getOrPut(resolvedCat) { GroupAccum() }.apply {
                cents = Math.addExact(cents, b.priceCents)
                count++
            }

            val subName = b.subCategory?.trim()?.takeIf { it.isNotEmpty() } ?: "无二级分类"
            subByCat.getOrPut(resolvedCat) { HashMap() }
                .getOrPut(subName) { GroupAccum() }
                .apply {
                    cents = Math.addExact(cents, b.priceCents)
                    count++
                }

            val merchantLabel = b.merchant?.trim()?.takeIf { it.isNotEmpty() }
                ?: b.productName?.trim()?.takeIf { it.isNotEmpty() }
                ?: b.note?.trim()?.takeIf { it.isNotEmpty() }
                ?: "未记商户/备注"
            merchantMap.getOrPut(merchantLabel) { MerchantAccum() }.apply {
                cents = Math.addExact(cents, b.priceCents)
                count++
                categories[resolvedCat] = Math.addExact(categories[resolvedCat] ?: 0L, b.priceCents)
            }

            for (i in bucketDefs.indices) {
                val (_, lo, hi) = bucketDefs[i]
                if (b.priceCents >= lo && b.priceCents < hi) {
                    histCounts[i]++
                    histCents[i] = Math.addExact(histCents[i], b.priceCents)
                    break
                }
            }
        }

        val nonZero = dayAgg.values.map { it.cents }.filter { it > 0L }.sorted()
        fun pct(p: Int): Long = if (nonZero.isEmpty()) 0L else nonZero[((nonZero.size - 1) * p) / 100]
        val t1 = pct(35).coerceAtLeast(1L)
        val t2 = pct(65).coerceAtLeast(t1 + 1L)
        val t3 = pct(85).coerceAtLeast(t2 + 1L)
        val t4 = pct(95).coerceAtLeast(t3 + 1L)

        val heatmapDays = ArrayList<CalendarHeatmapDay>(370)
        var curD = heatmapStart
        while (!curD.isAfter(endDate)) {
            val acc = dayAgg[curD]
            val cents = acc?.cents ?: 0L
            val count = acc?.count ?: 0
            val tier = when {
                cents <= 0L -> 0
                cents >= t4 -> 4
                cents >= t3 -> 3
                cents >= t2 -> 2
                else -> 1
            }
            val topCats = acc?.categories?.entries
                ?.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
                ?.take(2)
                ?.map { HeatmapCategoryPart(it.key, it.value) }
                ?: emptyList()
            heatmapDays.add(
                CalendarHeatmapDay(
                    date = curD,
                    weekday = curD.dayOfWeek.value - 1,
                    cents = cents,
                    count = count,
                    tier = tier,
                    inRange = !curD.isBefore(period.startDate) && curD.isBefore(period.endExclusiveDate),
                    topCategories = topCats,
                ),
            )
            curD = curD.plusDays(1)
        }

        val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        val slotLabels = listOf("00–03", "03–06", "06–09", "09–12", "12–15", "15–18", "18–21", "21–24")
        var maxSlotCents = 0L
        for (w in 0..6) {
            for (h in 0..7) {
                if (matrixCents[w][h] > maxSlotCents) maxSlotCents = matrixCents[w][h]
            }
        }
        val matrixCells = ArrayList<WeekdayHourCell>(56)
        for (w in 0..6) {
            for (h in 0..7) {
                val c = matrixCents[w][h]
                matrixCells.add(
                    WeekdayHourCell(
                        weekday = w,
                        weekdayLabel = weekdayNames[w],
                        slot = h,
                        slotLabel = slotLabels[h],
                        cents = c,
                        count = matrixCounts[w][h],
                        intensity = if (maxSlotCents > 0L) c.toDouble() / maxSlotCents.toDouble() else 0.0,
                    ),
                )
            }
        }

        val categories = catMap.entries.map { (name, acc) ->
            val ratio = if (totalRangeExpense > 0L) acc.cents.toDouble() / totalRangeExpense.toDouble() else 0.0
            DashboardRankItem(
                name = name,
                parentCategory = null,
                cents = acc.cents,
                count = acc.count,
                avgCents = if (acc.count > 0) acc.cents / acc.count else 0L,
                ratio = ratio,
                delta = null,
            )
        }.sortedWith(compareByDescending<DashboardRankItem> { it.cents }.thenBy { it.name })

        val activeCategory = selectedCategory?.trim()?.takeIf { it.isNotEmpty() && catMap.containsKey(it) }
            ?: categories.firstOrNull()?.name

        val subCategories = if (activeCategory != null) {
            val catTotal = catMap[activeCategory]?.cents ?: 0L
            subByCat[activeCategory]?.entries?.map { (subName, acc) ->
                SubCategoryRankItem(
                    name = subName,
                    cents = acc.cents,
                    count = acc.count,
                    avgCents = if (acc.count > 0) acc.cents / acc.count else 0L,
                    ratioInCategory = if (catTotal > 0L) acc.cents.toDouble() / catTotal.toDouble() else 0.0,
                )
            }?.sortedWith(compareByDescending<SubCategoryRankItem> { it.cents }.thenBy { it.name })
                ?: emptyList()
        } else {
            emptyList()
        }

        val categoryTrend = if (activeCategory != null) {
            (-5L..0L).map { offset ->
                val p = period.shift(offset)
                var sumC = 0L
                var cntC = 0
                for (b in activeBills) {
                    if (!Reimburse.countsInExpense(b)) continue
                    if (b.timeMillis < p.fromMillis || b.timeMillis >= p.toMillis) continue
                    val resolvedCat = b.category?.trim()?.takeIf { it.isNotEmpty() } ?: "未分类"
                    if (resolvedCat == activeCategory) {
                        sumC = Math.addExact(sumC, b.priceCents)
                        cntC++
                    }
                }
                val lbl = if (offset == -5L || p.month.monthValue == 1) {
                    String.format(Locale.US, "%d/%02d", p.month.year % 100, p.month.monthValue)
                } else {
                    "${p.month.monthValue}月"
                }
                CategoryPeriodPoint(period = p, label = lbl, cents = sumC, count = cntC)
            }
        } else {
            emptyList()
        }

        val merchants = merchantMap.entries.map { (name, acc) ->
            val topCat = acc.categories.entries
                .maxWithOrNull(compareBy<Map.Entry<String, Long>> { it.value }.thenByDescending { it.key })
                ?.key ?: "未分类"
            MerchantRankItem(
                name = name,
                cents = acc.cents,
                count = acc.count,
                avgCents = if (acc.count > 0) acc.cents / acc.count else 0L,
                topCategory = topCat,
                ratio = if (totalRangeExpense > 0L) acc.cents.toDouble() / totalRangeExpense.toDouble() else 0.0,
            )
        }.sortedWith(compareByDescending<MerchantRankItem> { it.cents }.thenByDescending { it.count }.thenBy { it.name })
            .take(20)

        val amountBuckets = bucketDefs.mapIndexed { i, (label, lo, hi) ->
            AmountBucketItem(
                label = label,
                minCentsInclusive = lo,
                maxCentsExclusive = hi,
                count = histCounts[i],
                cents = histCents[i],
                countRatio = if (totalRangeExpCount > 0) histCounts[i].toDouble() / totalRangeExpCount.toDouble() else 0.0,
                centsRatio = if (totalRangeExpense > 0L) histCents[i].toDouble() / totalRangeExpense.toDouble() else 0.0,
            )
        }

        val periodComparison = (-11L..0L).map { offset ->
            val p = period.shift(offset)
            val tot = computeTotals(activeBills, p.fromMillis, p.toMillis)
            val fullDays = ChronoUnit.DAYS.between(p.startDate, p.endExclusiveDate).toInt().coerceAtLeast(1)
            val isPPartial = !today.isBefore(p.startDate) && today.isBefore(p.endExclusiveDate)
            val divisorDays = if (isPPartial) {
                (ChronoUnit.DAYS.between(p.startDate, today).toInt() + 1).coerceIn(1, fullDays)
            } else {
                fullDays
            }
            val sr = if (tot.incomeCents > 0L) {
                ((tot.balanceCents.toDouble() / tot.incomeCents.toDouble()) * 1000.0).roundToLong() / 10.0
            } else {
                null
            }
            PeriodComparisonRow(
                period = p,
                label = String.format(Locale.US, "%04d-%02d", p.month.year, p.month.monthValue),
                expenseCents = tot.expenseCents,
                incomeCents = tot.incomeCents,
                refundCents = tot.refundCents,
                balanceCents = tot.balanceCents,
                savingsRatePercent = sr,
                billCount = tot.totalCount,
                expenseCount = tot.expenseCount,
                dailyAvgExpenseCents = tot.expenseCents / divisorDays.toLong(),
            )
        }

        return DeepAnalyticsSnapshot(
            period = period,
            totalExpenseCents = totalRangeExpense,
            totalExpenseCount = totalRangeExpCount,
            calendarHeatmap = CalendarHeatmapData(
                startDate = heatmapStart,
                endDate = endDate,
                thresholds = listOf(t1, t2, t3, t4),
                days = heatmapDays,
            ),
            weekdayHourMatrix = matrixCells,
            categories = categories,
            activeCategory = activeCategory,
            subCategories = subCategories,
            categoryTrend = categoryTrend,
            merchants = merchants,
            amountBuckets = amountBuckets,
            periodComparison = periodComparison,
        )
    }

    /**
     * Phase 4 平板明细多维检索与排序：支持关键词（商户/商品名/备注/尾号/分类/账户/方式）、
     * 日期范围、收支类型、一二级分类、账户、报销状态、金额区间、统计下钻口径及 6 种排序。
     */
    fun filterAndSortBills(
        bills: List<BillEntity>,
        accounts: List<AssetAccount>,
        filter: TabletBillFilter,
        configuredCategories: List<String> = emptyList(),
    ): TabletFilteredBillsResult {
        val activeBills = bills.filter { it.deletedAt == null }
        val accountsById = accounts.associateBy { it.id }

        fun resolvedAccountName(b: BillEntity): String? =
            b.accountId?.let { accountsById[it]?.name }?.takeIf { it.isNotBlank() }
                ?: b.account?.trim()?.takeIf { it.isNotEmpty() }

        val categoriesSet = LinkedHashSet<String>()
        configuredCategories.forEach { c ->
            val trimmed = c.trim()
            if (trimmed.isNotEmpty()) categoriesSet.add(trimmed)
        }
        val subSetByCategory = HashMap<String, LinkedHashSet<String>>()
        val accountSet = LinkedHashSet<String>()
        accounts.forEach { a ->
            if (!a.archived && a.name.isNotBlank()) accountSet.add(a.name.trim())
        }

        var pendingReimburseCount = 0
        var pendingReimburseCents = 0L
        var uncategorizedCount = 0

        for (b in activeBills) {
            if (Reimburse.eligible(b) && b.reimburseStatus == Reimburse.PENDING) {
                pendingReimburseCount++
                pendingReimburseCents = Math.addExact(pendingReimburseCents, b.priceCents)
            }
            if (b.category.isNullOrBlank() && b.type != "TRANSFER") {
                uncategorizedCount++
            }
            val cat = b.category?.trim()?.takeIf { it.isNotEmpty() }
            if (cat != null) {
                categoriesSet.add(cat)
                val subs = subSetByCategory.getOrPut(cat) { LinkedHashSet() }
                val sub = b.subCategory?.trim()?.takeIf { it.isNotEmpty() }
                subs.add(sub ?: "无二级分类")
            }
            resolvedAccountName(b)?.let { accountSet.add(it) }
        }

        val needle = filter.keyword.trim().lowercase(Locale.ROOT)
        val scope = filter.statisticsScope
        val effectiveFrom = scope?.fromMillis ?: filter.fromMillis
        val effectiveTo = scope?.toMillis ?: filter.toMillis
        val effectiveType = scope?.type ?: filter.type

        val matched = ArrayList<BillEntity>()
        var expenseCents = 0L
        var expenseCount = 0
        var incomeCents = 0L
        var refundCents = 0L

        for (b in activeBills) {
            if (b.timeMillis < effectiveFrom || b.timeMillis >= effectiveTo) continue
            if (effectiveType != null && b.type != effectiveType) continue

            val accName = resolvedAccountName(b)
            if (scope != null) {
                if (!scope.byAccount) {
                    val catGroup = b.category?.trim()?.takeIf { it.isNotEmpty() } ?: "未分类"
                    if (catGroup != scope.groupName) continue
                } else {
                    val accGroup = accName ?: "未知账户"
                    if (accGroup != scope.groupName) continue
                }
            } else {
                val filterCat = filter.category
                if (filterCat != null) {
                    if (filterCat.isEmpty()) {
                        if (!b.category.isNullOrBlank() || b.type == "TRANSFER") continue
                    } else if (b.category?.trim() != filterCat) {
                        continue
                    }
                }
                val filterSub = filter.subCategory
                if (filterSub != null) {
                    if (filterSub == "无二级分类") {
                        if (!b.subCategory.isNullOrBlank()) continue
                    } else if (b.subCategory?.trim() != filterSub) {
                        continue
                    }
                }
                val filterAcc = filter.accountName
                if (filterAcc != null) {
                    if (accName != filterAcc) continue
                }
                val filterReimburse = filter.reimburseStatus
                if (filterReimburse != null && b.reimburseStatus != filterReimburse) continue
                val minC = filter.minCents
                if (minC != null && b.priceCents < minC) continue
                val maxC = filter.maxCents
                if (maxC != null && b.priceCents >= maxC) continue
            }

            if (needle.isNotEmpty()) {
                val haystacks = listOfNotNull(
                    b.merchant,
                    b.productName,
                    b.note,
                    b.orderTail,
                    b.category,
                    b.subCategory,
                    accName,
                    b.method,
                )
                if (haystacks.none { it.lowercase(Locale.ROOT).contains(needle) }) continue
            }

            matched.add(b)
            when (b.type) {
                "EXPENSE" -> if (Reimburse.countsInExpense(b)) {
                    expenseCents = Math.addExact(expenseCents, b.priceCents)
                    expenseCount++
                }
                "INCOME" -> incomeCents = Math.addExact(incomeCents, b.priceCents)
                "REFUND" -> refundCents = Math.addExact(refundCents, b.priceCents)
            }
        }

        val comparator: Comparator<BillEntity> = when (filter.sort) {
            TabletBillSort.TIME_DESC -> compareByDescending<BillEntity> { it.timeMillis }.thenByDescending { it.id }
            TabletBillSort.TIME_ASC -> compareBy<BillEntity> { it.timeMillis }.thenBy { it.id }
            TabletBillSort.PRICE_DESC -> compareByDescending<BillEntity> { it.priceCents }.thenByDescending { it.timeMillis }.thenByDescending { it.id }
            TabletBillSort.PRICE_ASC -> compareBy<BillEntity> { it.priceCents }.thenByDescending { it.timeMillis }.thenByDescending { it.id }
            TabletBillSort.CATEGORY_ASC -> compareBy<BillEntity> {
                if (it.type == "TRANSFER") "转账" else it.category?.trim()?.takeIf { c -> c.isNotEmpty() } ?: "未分类"
            }.thenByDescending { it.timeMillis }.thenByDescending { it.id }
            TabletBillSort.ACCOUNT_ASC -> compareBy<BillEntity> {
                resolvedAccountName(it) ?: "未知账户"
            }.thenByDescending { it.timeMillis }.thenByDescending { it.id }
        }
        matched.sortWith(comparator)

        val balanceCents = incomeCents - expenseCents + refundCents
        val avgExpenseCents = if (expenseCount > 0) expenseCents / expenseCount.toLong() else 0L

        return TabletFilteredBillsResult(
            items = matched,
            totalCount = matched.size,
            expenseCents = expenseCents,
            expenseCount = expenseCount,
            incomeCents = incomeCents,
            refundCents = refundCents,
            balanceCents = balanceCents,
            avgExpenseCents = avgExpenseCents,
            pendingReimburseCount = pendingReimburseCount,
            pendingReimburseCents = pendingReimburseCents,
            uncategorizedCount = uncategorizedCount,
            facets = TabletBillFacets(
                categories = categoriesSet.toList(),
                subCategoriesByCategory = subSetByCategory.mapValues { (_, set) -> set.toList() },
                accounts = accountSet.toList(),
            ),
        )
    }
}
