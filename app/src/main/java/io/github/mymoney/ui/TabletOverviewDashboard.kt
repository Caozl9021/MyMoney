package io.github.mymoney.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mymoney.data.AssetAccount
import io.github.mymoney.data.AssetStore
import io.github.mymoney.data.BillEntity
import io.github.mymoney.data.DashboardRankItem
import io.github.mymoney.data.DashboardTrendPoint
import io.github.mymoney.data.DeltaDirection
import io.github.mymoney.data.DeltaTone
import io.github.mymoney.data.LedgerMonthPeriod
import io.github.mymoney.data.MetricDelta
import io.github.mymoney.data.OverviewDashboardSnapshot
import io.github.mymoney.data.Reimburse
import io.github.mymoney.data.StatisticsDrilldown
import io.github.mymoney.ui.design.AbCardDensity
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbMotion
import io.github.mymoney.ui.design.AbPalette
import io.github.mymoney.ui.design.AbRadius
import io.github.mymoney.ui.design.AbSpacing
import io.github.mymoney.ui.design.AbTextButton
import io.github.mymoney.ui.design.AbType
import io.github.mymoney.ui.design.AccountAvatar
import io.github.mymoney.ui.design.BillListRow
import io.github.mymoney.ui.design.CategoryBadge
import io.github.mymoney.ui.design.DrivenDualCardRow
import io.github.mymoney.ui.design.EmptyState
import io.github.mymoney.ui.design.InsetDivider
import io.github.mymoney.ui.design.InsetGroup
import io.github.mymoney.ui.design.ListRow
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.PeriodNavArrowButton
import io.github.mymoney.ui.design.Segmented
import io.github.mymoney.ui.design.abHoverHighlight
import io.github.mymoney.ui.design.abPressFeedback
import io.github.mymoney.ui.design.abSecondaryClick
import io.github.mymoney.ui.design.formatAmount
import io.github.mymoney.ui.design.rememberAbHaptic
import io.github.mymoney.ui.design.selectedRowBg
import io.github.mymoney.ui.design.swatchFor
import io.github.mymoney.ui.design.tabular
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TabletOverviewDashboard(
    snapshot: OverviewDashboardSnapshot?,
    clock: LedgerClock,
    homePeriod: LedgerMonthPeriod,
    periodBack: Int,
    maxPeriodBack: Int?,
    hidden: Boolean,
    health: CaptureHealth,
    pendingRecognitionsCount: Int,
    dailyState: HomeDailyState,
    dailySamePeriodMore: Boolean,
    listState: LazyListState,
    topPadding: Dp,
    bottomPadding: Dp,
    assetAccounts: List<AssetAccount>,
    onSelectPeriodBack: (Int) -> Unit,
    onSelectAnnualPeriod: (LedgerMonthPeriod) -> Unit,
    onOpenAssets: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenPending: () -> Unit,
    onOpenUncategorized: () -> Unit,
    onOpenDrilldown: (StatisticsDrilldown) -> Unit,
    onOpenDayRange: (String, String, String?) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPendingRecognition: () -> Unit,
    onOpenHealthDetails: () -> Unit,
    onAddBill: () -> Unit,
    onOpenBill: (Long) -> Unit,
    onBillLongPress: (BillEntity, Rect?) -> Unit,
    onBillSecondaryClick: (BillEntity, Rect) -> Unit = { _, _ -> },
    onLoadMoreDaily: () -> Unit,
    onRetryDaily: () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()

    var chartTab by rememberSaveable { mutableIntStateOf(0) } // 0=周期趋势, 1=近12期
    var trendMetric by rememberSaveable { mutableStateOf(OverviewTrendMetric.EXPENSE) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val contentWidth = (maxWidth - AbSpacing.page * 2).coerceAtLeast(0.dp)
        val wideHeader = contentWidth >= 680.dp
        val wideKpiStrip = contentWidth >= 780.dp
        val wideTrendHeader = contentWidth >= 820.dp
        val wideRankHeader = contentWidth >= 780.dp

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentPadding = PaddingValues(
            start = AbSpacing.page,
            end = AbSpacing.page,
            top = topPadding,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(AbCardDensity.gap),
    ) {
        // 1) Top Period Switcher & Status Pills
        item(key = "overview-header-controls") {
            val hasAlertPills = health.attention || pendingRecognitionsCount > 0
            val periodNavRow: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val canPrev = maxPeriodBack == null || periodBack < maxPeriodBack
                    val canNext = periodBack > 0
                    PeriodNavArrowButton(
                        isPrevious = true,
                        enabled = canPrev,
                        contentDescription = "上一账期",
                    ) {
                        onSelectPeriodBack(periodBack + 1)
                    }

                    val periodInteraction = remember { MutableInteractionSource() }
                    val periodShape = RoundedCornerShape(AbRadius.capsule)
                    Row(
                        Modifier
                            .clip(periodShape)
                            .background(p.cardBg)
                            .abHoverHighlight(periodInteraction, shape = periodShape, enabled = periodBack > 0)
                            .abPressFeedback(periodInteraction, enabled = periodBack > 0, pressedScale = 0.97f)
                            .clickable(
                                interactionSource = periodInteraction,
                                indication = null,
                                enabled = periodBack > 0,
                            ) {
                                haptic.select()
                                onSelectPeriodBack(0)
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Text(
                            text = if (periodBack == 0) "本期 · ${homePeriod.label()}" else homePeriod.label(),
                            style = AbType.subhead.copy(fontWeight = FontWeight.SemiBold).tabular(),
                            color = if (periodBack == 0) p.label else p.accent,
                        )
                        if (snapshot != null) {
                            Text(
                                text = if (snapshot.isPartial) "已过 ${snapshot.elapsedDays}/${snapshot.totalDays} 天" else "完整 ${snapshot.totalDays} 天",
                                style = AbType.caption2.tabular(),
                                color = p.secondaryLabel,
                            )
                        }
                    }

                    PeriodNavArrowButton(
                        isPrevious = false,
                        enabled = canNext,
                        contentDescription = "下一账期",
                    ) {
                        onSelectPeriodBack((periodBack - 1).coerceAtLeast(0))
                    }
                }
            }
            val statusPillsRow: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                ) {
                    if (health.attention) {
                        StatusCapsulePill(
                            text = if (health.title.startsWith("已开启")) "自动记账需处理" else health.title,
                            accentColor = p.red,
                            onClick = onOpenHealthDetails,
                        )
                    }
                    if (pendingRecognitionsCount > 0) {
                        StatusCapsulePill(
                            text = "待处理 $pendingRecognitionsCount 笔",
                            accentColor = p.accent,
                            onClick = onOpenPendingRecognition,
                        )
                    }
                    StatusCapsulePill(
                        text = "记录历史",
                        accentColor = null,
                        icon = AbIcons.Clock,
                        onClick = onOpenHistory,
                    )
                }
            }
            if (wideHeader || !hasAlertPills) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    periodNavRow()
                    statusPillsRow()
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                ) {
                    periodNavRow()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        statusPillsRow()
                    }
                }
            }
        }

        if (snapshot == null) {
            item(key = "overview-loading") {
                InsetGroup {
                    ListRow(title = "正在计算全周期账单分析…")
                }
            }
        } else {
            // 2) 5-Card Interactive KPI Strip
            item(key = "overview-kpis") {
                val totals = snapshot.totals
                val nw = snapshot.netWorth
                val expenseCard: @Composable (Modifier) -> Unit = { cardMod ->
                    OverviewKpiCard(
                        title = "净支出",
                        topTrailing = "${totals.expenseCount}笔",
                        valueText = formatOverviewAmount(totals.expenseCents, hidden),
                        valueColor = p.expense,
                        selected = chartTab == 0 && trendMetric == OverviewTrendMetric.EXPENSE,
                        modifier = cardMod,
                        onClick = {
                            haptic.tick()
                            chartTab = 0
                            trendMetric = OverviewTrendMetric.EXPENSE
                        },
                    ) {
                        MetricDeltaLine(snapshot.netExpenseDelta, hidden)
                    }
                }
                val incomeCard: @Composable (Modifier) -> Unit = { cardMod ->
                    OverviewKpiCard(
                        title = "总收入",
                        topTrailing = "${totals.incomeCount}笔",
                        valueText = formatOverviewAmount(totals.incomeCents, hidden),
                        valueColor = p.income,
                        selected = chartTab == 0 && trendMetric == OverviewTrendMetric.INCOME,
                        modifier = cardMod,
                        onClick = {
                            haptic.tick()
                            chartTab = 0
                            trendMetric = OverviewTrendMetric.INCOME
                        },
                    ) {
                        MetricDeltaLine(snapshot.incomeDelta, hidden)
                    }
                }
                val balanceCard: @Composable (Modifier) -> Unit = { cardMod ->
                    OverviewKpiCard(
                        title = "净结余",
                        topTrailing = snapshot.savingsRatePercent?.let { "储蓄 ${String.format(Locale.US, "%.1f", it)}%" } ?: "无收入",
                        valueText = formatOverviewAmount(totals.balanceCents, hidden),
                        valueColor = if (!hidden && totals.balanceCents < 0L) p.expense else p.label,
                        selected = chartTab == 0 && trendMetric == OverviewTrendMetric.BALANCE,
                        modifier = cardMod,
                        onClick = {
                            haptic.tick()
                            chartTab = 0
                            trendMetric = OverviewTrendMetric.BALANCE
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MetricDeltaLine(snapshot.balanceDelta, hidden)
                            if (totals.refundCents > 0L) {
                                Text(
                                    "退 ${formatCompactYuan(totals.refundCents, hidden)}",
                                    style = AbType.caption2.tabular(),
                                    color = p.accent,
                                )
                            }
                        }
                    }
                }
                val dailyAvgCard: @Composable (Modifier) -> Unit = { cardMod ->
                    OverviewKpiCard(
                        title = "日均支出",
                        topTrailing = "已过${snapshot.elapsedDays}天",
                        valueText = formatOverviewAmount(snapshot.dailyAvgExpenseCents, hidden),
                        valueColor = p.label,
                        selected = false,
                        modifier = cardMod,
                        onClick = null,
                    ) {
                        MetricDeltaLine(snapshot.dailyAvgDelta, hidden)
                    }
                }
                val netWorthCard: @Composable (Modifier) -> Unit = { cardMod ->
                    OverviewKpiCard(
                        title = "当前净资产",
                        topTrailing = "查看资产",
                        topTrailingIcon = AbIcons.ChevronRight,
                        valueText = formatOverviewAmount(nw.net, hidden),
                        valueColor = if (!hidden && nw.net < 0L) p.expense else p.label,
                        selected = false,
                        modifier = cardMod,
                        onClick = {
                            haptic.select()
                            onOpenAssets()
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Text(
                                "资产 ${formatCompactYuan(nw.assets, hidden)}",
                                style = AbType.caption2.tabular(),
                                color = p.secondaryLabel,
                                maxLines = 1,
                            )
                            if (nw.debts > 0L) {
                                Text(
                                    "负债 ${formatCompactYuan(nw.debts, hidden)}",
                                    style = AbType.caption2.tabular(),
                                    color = if (hidden) p.secondaryLabel else p.expense,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                if (wideKpiStrip) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.m),
                    ) {
                        expenseCard(Modifier.weight(1f).fillMaxHeight())
                        incomeCard(Modifier.weight(1f).fillMaxHeight())
                        balanceCard(Modifier.weight(1f).fillMaxHeight())
                        dailyAvgCard(Modifier.weight(1f).fillMaxHeight())
                        netWorthCard(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AbSpacing.m),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.m),
                        ) {
                            expenseCard(Modifier.weight(1f).fillMaxHeight())
                            incomeCard(Modifier.weight(1f).fillMaxHeight())
                            balanceCard(Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.m),
                        ) {
                            dailyAvgCard(Modifier.weight(1f).fillMaxHeight())
                            netWorthCard(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }

            // 3) Row 2: Trend / 12-Period Flow Chart (Left) + Top Expense Breakdown (Right) — 同高对齐
            item(key = "overview-charts-row") {
                DrivenDualCardRow(
                    leftWeight = 1.55f,
                    rightWeight = 1.0f,
                    gap = AbSpacing.l,
                    driveByLeft = true,
                    modifier = Modifier.fillMaxWidth(),
                    left = {
                        OverviewTrendChartCard(
                            snapshot = snapshot,
                            homePeriod = homePeriod,
                            chartTab = chartTab,
                            trendMetric = trendMetric,
                            hidden = hidden,
                            wideTrendHeader = wideTrendHeader,
                            onSelectChartTab = { chartTab = it },
                            onSelectTrendMetric = { trendMetric = it },
                            onSelectAnnualPeriod = onSelectAnnualPeriod,
                            onOpenDayRange = onOpenDayRange,
                        )
                    },
                    right = {
                        OverviewExpenseBreakdownCard(
                            snapshot = snapshot,
                            homePeriod = homePeriod,
                            hidden = hidden,
                            wideRankHeader = wideRankHeader,
                            assetAccounts = assetAccounts,
                            onOpenDrilldown = onOpenDrilldown,
                        )
                    },
                )
            }

            // 4) Row 3: 待关注 (Left) + 本期大额支出 Top 3 (Right) — 同高对齐
            item(key = "overview-signals-and-top-bills") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(AbSpacing.l),
                ) {
                    InsetGroup(Modifier.weight(1.0f).fillMaxHeight()) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(AbCardDensity.content),
                            verticalArrangement = Arrangement.spacedBy(AbSpacing.m),
                        ) {
                            Text("待关注", style = AbType.headline, color = p.label)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                            ) {
                                SignalActionTile(
                                    label = "待报销",
                                    primary = formatOverviewAmount(snapshot.pendingReimburseCents, hidden),
                                    secondary = "${snapshot.pendingReimburseCount} 笔未核销",
                                    accent = p.expense,
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    onClick = {
                                        haptic.select()
                                        onOpenPending()
                                    },
                                )
                                SignalActionTile(
                                    label = "未分类",
                                    primary = "${snapshot.periodUncategorizedCount} 笔",
                                    secondary = "全库 ${snapshot.totalUncategorizedCount} 笔",
                                    accent = p.accent,
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    onClick = {
                                        haptic.select()
                                        onOpenUncategorized()
                                    },
                                )
                            }
                        }
                    }

                    InsetGroup(Modifier.weight(1.55f).fillMaxHeight()) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(AbCardDensity.content),
                            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Text("本期大额支出 Top 3", style = AbType.headline, color = p.label)
                            if (snapshot.topLargeBills.isEmpty()) {
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "本周期暂无支出记录",
                                        style = AbType.footnote,
                                        color = p.secondaryLabel,
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.xs)) {
                                    snapshot.topLargeBills.forEachIndexed { idx, bill ->
                                        val catName = bill.category?.takeIf { it.isNotBlank() } ?: "未分类"
                                        val tint = swatchFor(catName, idx)
                                        val tileInteraction = remember(bill.id) { MutableInteractionSource() }
                                        val boundsHolder = remember(bill.id) { arrayOfNulls<Rect>(1) }
                                        val tileShape = RoundedCornerShape(AbRadius.chip)
                                        val dateStr = Instant.ofEpochMilli(bill.timeMillis).atZone(clock.zone).toLocalDate()
                                            .format(DateTimeFormatter.ofPattern("MM/dd", Locale.CHINA))
                                        val titleText = bill.merchant?.takeIf { it.isNotBlank() }
                                            ?: bill.note?.takeIf { it.isNotBlank() }
                                            ?: bill.subCategory
                                            ?: catName
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .onGloballyPositioned { boundsHolder[0] = it.boundsInRoot() }
                                                .clip(tileShape)
                                                .abHoverHighlight(tileInteraction, shape = tileShape)
                                                .abPressFeedback(tileInteraction, pressedScale = 0.985f)
                                                .abSecondaryClick(key = bill.id) { localOffset ->
                                                    val b = boundsHolder[0]
                                                    val rootPt = b?.topLeft?.plus(localOffset)
                                                    val anchor = if (rootPt != null) {
                                                        Rect(rootPt.x - 2f, rootPt.y - 2f, rootPt.x + 2f, rootPt.y + 2f)
                                                    } else {
                                                        b ?: Rect.Zero
                                                    }
                                                    onBillSecondaryClick(bill, anchor)
                                                }
                                                .clickable(interactionSource = tileInteraction, indication = null) {
                                                    haptic.select()
                                                    onOpenBill(bill.id)
                                                }
                                                .padding(horizontal = AbSpacing.s, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.m),
                                        ) {
                                            CategoryBadge(category = catName, tint = tint, size = 32.dp)
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Text(
                                                    text = titleText,
                                                    style = AbType.subhead.copy(fontWeight = FontWeight.Medium),
                                                    color = p.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "$dateStr · $catName${bill.account?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                                                    style = AbType.caption1,
                                                    color = p.secondaryLabel,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                text = formatOverviewAmount(bill.priceCents, hidden),
                                                style = AbType.amountRow,
                                                color = p.expense,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5) Full-Width 本期账单流（按自然日惰性卡片 + 双列网格排布）
            item(key = "overview-bills-header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AbSpacing.xs, vertical = AbSpacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("本期账单流", style = AbType.headline, color = p.label)
                        val subtitle = when {
                            dailyState.snapshot != null -> "已加载 ${dailyState.snapshot.loadedCount} 笔 · 点按在右侧检视"
                            dailyState.failed -> "账单加载失败"
                            else -> "正在读取本期账单…"
                        }
                        Text(subtitle, style = AbType.caption1.tabular(), color = p.secondaryLabel)
                    }
                    AbTextButton(
                        text = "查看全部明细",
                        trailingIcon = AbIcons.ChevronRight,
                        onClick = onOpenBills,
                    )
                }
            }

            val dailySnapshot = dailyState.snapshot
            when {
                dailySnapshot == null && dailyState.loading -> {
                    item(key = "overview-bills-loading") {
                        InsetGroup {
                            ListRow(title = "正在读取账单…")
                        }
                    }
                }
                dailySnapshot == null && dailyState.failed -> {
                    item(key = "overview-bills-failed") {
                        InsetGroup {
                            ListRow(title = "账单读取失败", subtitle = "点此重新加载", onClick = onRetryDaily)
                        }
                    }
                }
                dailySnapshot != null && dailySnapshot.days.isEmpty() -> {
                    item(key = "overview-bills-empty") {
                        InsetGroup {
                            EmptyState(
                                icon = AbIcons.Wallet,
                                title = "这个账期还没有账单",
                                message = "可切换上方账期，或直接记一笔。",
                                actionLabel = "记一笔",
                                onAction = onAddBill,
                            )
                        }
                    }
                }
                dailySnapshot != null -> {
                    dailySnapshot.days.forEach { day ->
                        item(key = "overview-day-${day.date}") {
                            InsetGroup {
                                Column(Modifier.fillMaxWidth().padding(bottom = AbCardDensity.insetGroupVerticalPad)) {
                                    val dayLabel = day.date.format(DateTimeFormatter.ofPattern("MM/dd")) +
                                        if (day.date.year != clock.date.year) " · ${day.date.year}" else ""
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = AbSpacing.l, vertical = AbSpacing.s),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            dayLabel,
                                            style = AbType.footnote.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                            color = p.secondaryLabel,
                                        )
                                        Text(
                                            "支出 ${formatOverviewAmount(day.expenseCents, hidden)}",
                                            style = AbType.footnote.copy(fontWeight = FontWeight.Medium).tabular(),
                                            color = if (hidden) p.secondaryLabel else p.expense,
                                        )
                                    }
                                    InsetDivider(inset = AbSpacing.l, endInset = AbSpacing.l)
                                    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = AbCardDensity.insetGroupVerticalPad)) {
                                        val columns = if (maxWidth >= 680.dp) 2 else 1
                                        if (columns == 2) {
                                            val billRows = remember(day.bills) { day.bills.chunked(2) }
                                            Column(Modifier.fillMaxWidth()) {
                                                billRows.forEachIndexed { rowIdx, pair ->
                                                    if (rowIdx > 0) InsetDivider(inset = AbSpacing.l, endInset = AbSpacing.l)
                                                    Row(
                                                        Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.l),
                                                    ) {
                                                        pair.forEach { bill ->
                                                            Box(Modifier.weight(1f)) {
                                                                OverviewStreamBillRow(
                                                                    bill = bill,
                                                                    hidden = hidden,
                                                                    onOpenBill = onOpenBill,
                                                                    onBillLongPress = onBillLongPress,
                                                                    onBillSecondaryClick = onBillSecondaryClick,
                                                                )
                                                            }
                                                        }
                                                        if (pair.size == 1) {
                                                            Spacer(Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Column(Modifier.fillMaxWidth()) {
                                                day.bills.forEachIndexed { idx, bill ->
                                                    if (idx > 0) InsetDivider(inset = AbSpacing.l, endInset = AbSpacing.l)
                                                    OverviewStreamBillRow(
                                                        bill = bill,
                                                        hidden = hidden,
                                                        onOpenBill = onOpenBill,
                                                        onBillLongPress = onBillLongPress,
                                                        onBillSecondaryClick = onBillSecondaryClick,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (dailyState.failed || (dailyState.loading && dailySamePeriodMore) || dailySnapshot.hasMore) {
                        item(key = "overview-bills-more") {
                            InsetGroup {
                                ListRow(
                                    title = when {
                                        dailyState.failed -> "加载失败 · 重试"
                                        dailyState.loading && dailySamePeriodMore -> "正在加载…"
                                        else -> "加载更早记录"
                                    },
                                    subtitle = "已显示 ${dailySnapshot.loadedCount} 笔",
                                    onClick = if (dailyState.loading) null else onLoadMoreDaily,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun OverviewTrendChartCard(
    snapshot: OverviewDashboardSnapshot,
    homePeriod: LedgerMonthPeriod,
    chartTab: Int,
    trendMetric: OverviewTrendMetric,
    hidden: Boolean,
    wideTrendHeader: Boolean,
    onSelectChartTab: (Int) -> Unit,
    onSelectTrendMetric: (OverviewTrendMetric) -> Unit,
    onSelectAnnualPeriod: (LedgerMonthPeriod) -> Unit,
    onOpenDayRange: (String, String, String?) -> Unit,
) {
    val p = LocalAbPalette.current
    val reduceMotion = LocalReduceMotion.current
    val chartTextMeasurer = rememberTextMeasurer(cacheSize = 48)
    val metricAlpha = animateFloatAsState(
        targetValue = if (chartTab == 0) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 80 else 150, easing = AbEasing.EaseOut),
        label = "trend-metric-alpha",
    )

    InsetGroup(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(AbCardDensity.content),
            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
        ) {
            val trendTitleBlock: @Composable (Modifier) -> Unit = { titleMod ->
                Column(titleMod, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (chartTab == 0) "收支趋势与同口径对比" else "近 12 个周期收支流向",
                        style = AbType.headline,
                        color = p.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (chartTab == 0) {
                            "${homePeriod.shortLabel()} · ${snapshot.baselineLabel}（点击数据点可下钻当期/当日）"
                        } else {
                            "最近 12 个账期收入与净支出对比（点击柱状条目切换周期）"
                        },
                        style = AbType.caption1,
                        color = p.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val metricModifierBase = Modifier
                .graphicsLayer { alpha = metricAlpha.value }
                .then(if (chartTab != 0) Modifier.clearAndSetSemantics {} else Modifier)

            if (wideTrendHeader) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    trendTitleBlock(Modifier.weight(1f))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Segmented(
                            options = listOf("支出", "收入", "结余"),
                            selected = OverviewTrendMetric.entries.indexOf(trendMetric),
                            onSelect = { onSelectTrendMetric(OverviewTrendMetric.entries[it]) },
                            enabled = chartTab == 0,
                            compact = true,
                            modifier = Modifier
                                .width(156.dp)
                                .then(metricModifierBase),
                        )
                        Segmented(
                            options = listOf("周期趋势", "近12期"),
                            selected = chartTab,
                            onSelect = onSelectChartTab,
                            compact = true,
                            modifier = Modifier.width(164.dp),
                        )
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                ) {
                    trendTitleBlock(Modifier.fillMaxWidth())
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Segmented(
                            options = listOf("支出", "收入", "结余"),
                            selected = OverviewTrendMetric.entries.indexOf(trendMetric),
                            onSelect = { onSelectTrendMetric(OverviewTrendMetric.entries[it]) },
                            enabled = chartTab == 0,
                            compact = true,
                            modifier = Modifier
                                .weight(1f)
                                .then(metricModifierBase),
                        )
                        Segmented(
                            options = listOf("周期趋势", "近12期"),
                            selected = chartTab,
                            onSelect = onSelectChartTab,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = chartTab,
                transitionSpec = {
                    (fadeIn(tween(if (reduceMotion) 100 else 180, easing = AbEasing.EaseOut)) togetherWith
                        fadeOut(tween(if (reduceMotion) 80 else 120, easing = AbEasing.EaseOut))) using null
                },
                label = "overview-chart-tab",
            ) { activeChart ->
                if (activeChart == 0) {
                    TabletTrendChart(
                        series = snapshot.trendPoints,
                        metric = trendMetric,
                        hidden = hidden,
                        textMeasurer = chartTextMeasurer,
                        onSelectDay = { pt ->
                            val typeFilter = when (trendMetric) {
                                OverviewTrendMetric.EXPENSE -> "EXPENSE"
                                OverviewTrendMetric.INCOME -> "INCOME"
                                OverviewTrendMetric.BALANCE -> null
                            }
                            onOpenDayRange(pt.date.toString(), pt.date.toString(), typeFilter)
                        },
                    )
                } else {
                    TabletAnnualFlowChart(
                        buckets = snapshot.annualFlow,
                        hidden = hidden,
                        activePeriod = homePeriod,
                        textMeasurer = chartTextMeasurer,
                        onSelectPeriod = onSelectAnnualPeriod,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewExpenseBreakdownCard(
    snapshot: OverviewDashboardSnapshot,
    homePeriod: LedgerMonthPeriod,
    hidden: Boolean,
    wideRankHeader: Boolean,
    assetAccounts: List<AssetAccount>,
    onOpenDrilldown: (StatisticsDrilldown) -> Unit,
) {
    val p = LocalAbPalette.current
    val haptic = rememberAbHaptic()
    var rankTab by rememberSaveable { mutableIntStateOf(0) } // 0=分类, 1=二级, 2=账户

    InsetGroup(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(AbCardDensity.content),
            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
        ) {
            if (wideRankHeader) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("支出构成", style = AbType.headline, color = p.label, maxLines = 1)
                        Text(
                            "净支出 ${formatOverviewAmount(snapshot.totals.expenseCents, hidden)}",
                            style = AbType.caption1.tabular(),
                            color = p.secondaryLabel,
                            maxLines = 1,
                        )
                    }
                    Segmented(
                        options = listOf("分类", "二级", "账户"),
                        selected = rankTab,
                        onSelect = { rankTab = it },
                        compact = true,
                        modifier = Modifier.width(152.dp),
                    )
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("支出构成", style = AbType.headline, color = p.label, maxLines = 1)
                        Text(
                            "净支出 ${formatOverviewAmount(snapshot.totals.expenseCents, hidden)}",
                            style = AbType.caption1.tabular(),
                            color = p.secondaryLabel,
                            maxLines = 1,
                        )
                    }
                    Segmented(
                        options = listOf("分类", "二级", "账户"),
                        selected = rankTab,
                        onSelect = { rankTab = it },
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            val rankItems = when (rankTab) {
                1 -> snapshot.topSubCategories
                2 -> snapshot.topAccounts
                else -> snapshot.topCategories
            }.take(10)

            if (rankItems.isEmpty()) {
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("本周期暂无支出排行数据", style = AbType.footnote, color = p.secondaryLabel)
                }
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                ) {
                    rankItems.forEachIndexed { idx, item ->
                        OverviewRankRow(
                            index = idx,
                            item = item,
                            isAccount = rankTab == 2,
                            hidden = hidden,
                            assetAccounts = assetAccounts,
                            onClick = {
                                haptic.select()
                                when (rankTab) {
                                    2 -> onOpenDrilldown(
                                        StatisticsDrilldown(
                                            homePeriod.fromMillis,
                                            homePeriod.toMillis,
                                            "EXPENSE",
                                            item.name,
                                            byAccount = true,
                                            periodLabel = homePeriod.shortLabel(),
                                        ),
                                    )
                                    1 -> onOpenDrilldown(
                                        StatisticsDrilldown(
                                            homePeriod.fromMillis,
                                            homePeriod.toMillis,
                                            "EXPENSE",
                                            item.parentCategory ?: item.name,
                                            byAccount = false,
                                            periodLabel = homePeriod.shortLabel(),
                                        ),
                                    )
                                    else -> onOpenDrilldown(
                                        StatisticsDrilldown(
                                            homePeriod.fromMillis,
                                            homePeriod.toMillis,
                                            "EXPENSE",
                                            item.name,
                                            byAccount = false,
                                            periodLabel = homePeriod.shortLabel(),
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OverviewStreamBillRow(
    bill: BillEntity,
    hidden: Boolean,
    onOpenBill: (Long) -> Unit,
    onBillLongPress: (BillEntity, Rect?) -> Unit,
    onBillSecondaryClick: (BillEntity, Rect) -> Unit,
) {
    val boundsHolder = remember(bill.id) { arrayOfNulls<Rect>(1) }
    val rowInteraction = remember(bill.id) { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { boundsHolder[0] = it.boundsInRoot() },
    ) {
        BillListRow(
            bill = bill,
            hideAmount = hidden,
            modifier = Modifier
                .abHoverHighlight(
                    interactionSource = rowInteraction,
                    horizontalInset = AbCardDensity.insetRowHorizontal,
                    verticalInset = AbCardDensity.insetRowVertical,
                    cornerRadius = AbCardDensity.insetRowCorner,
                )
                .abPressFeedback(rowInteraction, pressedScale = 0.99f, pressedAlpha = 0.78f)
                .abSecondaryClick(key = bill.id) { localOffset ->
                    val b = boundsHolder[0]
                    val rootPt = b?.topLeft?.plus(localOffset)
                    val anchor = if (rootPt != null) {
                        Rect(rootPt.x - 2f, rootPt.y - 2f, rootPt.x + 2f, rootPt.y + 2f)
                    } else {
                        b ?: Rect.Zero
                    }
                    onBillSecondaryClick(bill, anchor)
                }
                .combinedClickable(
                    interactionSource = rowInteraction,
                    indication = null,
                    onClick = { onOpenBill(bill.id) },
                    onLongClick = if (Reimburse.eligible(bill)) ({
                        onBillLongPress(bill, boundsHolder[0])
                    }) else null,
                ),
        )
    }
}

private fun formatOverviewAmount(cents: Long, hidden: Boolean): String =
    if (hidden) "••••" else formatAmount(cents)

@Composable
private fun StatusCapsulePill(
    text: String,
    accentColor: Color?,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val shape = RoundedCornerShape(AbRadius.capsule)
    val interaction = remember { MutableInteractionSource() }
    val bgColor = if (accentColor != null) {
        accentColor.copy(alpha = if (isDark) 0.22f else 0.12f)
    } else {
        p.cardBg
    }
    Row(
        Modifier
            .clip(shape)
            .background(bgColor)
            .abHoverHighlight(interaction, shape = shape)
            .abPressFeedback(interaction, pressedScale = 0.95f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = accentColor ?: p.secondaryLabel, modifier = Modifier.size(14.dp))
        }
        Text(
            text = text,
            style = AbType.caption1.copy(fontWeight = FontWeight.Medium),
            color = accentColor ?: p.secondaryLabel,
            maxLines = 1,
        )
    }
}

@Composable
private fun OverviewKpiCard(
    title: String,
    topTrailing: String,
    valueText: String,
    valueColor: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    topTrailingIcon: ImageVector? = null,
    onClick: (() -> Unit)?,
    footer: @Composable () -> Unit,
) {
    val p = LocalAbPalette.current
    val reduceMotion = LocalReduceMotion.current
    val shape = RoundedCornerShape(AbRadius.group)
    val interaction = remember(onClick != null) { MutableInteractionSource() }
    val selectedTint by animateColorAsState(
        targetValue = if (selected) p.selectedRowBg else Color.Transparent,
        animationSpec = tween(if (reduceMotion) 90 else 200, easing = AbEasing.SmoothFade),
        label = "kpi-card-tint",
    )

    Column(
        modifier
            .clip(shape)
            .background(p.cardBg)
            .drawBehind {
                if (selectedTint.alpha > 0.005f) drawRect(selectedTint)
            }
            .then(
                if (onClick != null) {
                    Modifier
                        .abHoverHighlight(interaction, shape = shape, enabled = !selected)
                        .abPressFeedback(interaction, pressedScale = 0.975f)
                        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else Modifier,
            )
            .padding(AbCardDensity.content),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = AbType.caption1.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (selected) p.label else p.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (topTrailingIcon != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(topTrailing, style = AbType.caption2.tabular(), color = p.tertiaryLabel, maxLines = 1)
                        Icon(topTrailingIcon, contentDescription = null, tint = p.tertiaryLabel, modifier = Modifier.size(12.dp))
                    }
                } else {
                    Text(topTrailing, style = AbType.caption2.tabular(), color = p.tertiaryLabel, maxLines = 1)
                }
            }
            Text(
                text = valueText,
                style = AbType.title2.copy(fontSize = 19.sp).tabular(),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.padding(top = 6.dp)) {
            footer()
        }
    }
}

@Composable
private fun MetricDeltaLine(delta: MetricDelta, hidden: Boolean) {
    val p = LocalAbPalette.current
    if (hidden) {
        Text("${delta.baselineLabel} ••••", style = AbType.caption2.tabular(), color = p.secondaryLabel, maxLines = 1)
        return
    }
    val tint = when (delta.tone) {
        DeltaTone.GOOD -> p.income
        DeltaTone.BAD -> p.expense
        DeltaTone.NEUTRAL -> p.secondaryLabel
    }
    if (delta.smallBase || delta.percent == null) {
        val diffAbs = formatCompactYuan(abs(delta.diffCents), false)
        val sign = if (delta.diffCents > 0L) "+" else if (delta.diffCents < 0L) "−" else ""
        Text(
            text = "${delta.baselineLabel} $sign$diffAbs",
            style = AbType.caption2.copy(fontWeight = FontWeight.Medium).tabular(),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        val arrowIcon = when (delta.direction) {
            DeltaDirection.UP -> AbIcons.ArrowUp
            DeltaDirection.DOWN -> AbIcons.ArrowDown
            DeltaDirection.FLAT -> AbIcons.Minus
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = delta.baselineLabel,
                style = AbType.caption2.copy(fontWeight = FontWeight.Medium).tabular(),
                color = tint,
                maxLines = 1,
            )
            Icon(
                imageVector = arrowIcon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = "${String.format(Locale.US, "%.1f", abs(delta.percent))}%",
                style = AbType.caption2.copy(fontWeight = FontWeight.Medium).tabular(),
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OverviewRankRow(
    index: Int,
    item: DashboardRankItem,
    isAccount: Boolean,
    hidden: Boolean,
    assetAccounts: List<AssetAccount>,
    onClick: () -> Unit,
) {
    val p = LocalAbPalette.current
    val reduceMotion = LocalReduceMotion.current
    val colorKey = item.parentCategory ?: item.name
    val swatch = swatchFor(colorKey, index)
    val interaction = remember(item.name, item.parentCategory) { MutableInteractionSource() }
    val shape = RoundedCornerShape(AbRadius.chip)
    val animatedRatio by animateFloatAsState(
        targetValue = item.ratio.toFloat().coerceIn(0f, 1f),
        animationSpec = tween(if (reduceMotion) 100 else 280, easing = AbEasing.EaseOut),
        label = "rank-bar-ratio",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .abHoverHighlight(interaction, shape = shape)
            .abPressFeedback(interaction, pressedScale = 0.985f)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
    ) {
        if (isAccount) {
            val matched = remember(assetAccounts, item.name) { assetAccounts.firstOrNull { it.name == item.name } }
            if (matched != null) AccountAvatar(account = matched, size = 28.dp)
            else AccountAvatar(name = item.name, size = 28.dp)
        } else {
            CategoryBadge(category = colorKey, tint = swatch, size = 28.dp)
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (item.parentCategory != null) "${item.parentCategory} · ${item.name}" else item.name,
                        style = AbType.footnote.copy(fontWeight = FontWeight.Medium),
                        color = p.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = String.format(Locale.US, "%.0f%%", item.ratio * 100.0),
                        style = AbType.caption2.tabular(),
                        color = p.secondaryLabel,
                    )
                }
                Text(
                    text = formatOverviewAmount(item.cents, hidden),
                    style = AbType.footnote.copy(fontWeight = FontWeight.SemiBold).tabular(),
                    color = p.label,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(p.fill),
            ) {
                if (animatedRatio > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(animatedRatio)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(swatch),
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalActionTile(
    label: String,
    primary: String,
    secondary: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val shape = RoundedCornerShape(AbRadius.row)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .clip(shape)
            .background(accent.copy(alpha = if (isDark) 0.16f else 0.09f))
            .abHoverHighlight(interaction, shape = shape)
            .abPressFeedback(interaction, pressedScale = 0.965f)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = AbSpacing.m, vertical = AbSpacing.s),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Text(label, style = AbType.caption1, color = p.secondaryLabel)
        Text(primary, style = AbType.subhead.copy(fontWeight = FontWeight.SemiBold).tabular(), color = accent, maxLines = 1)
        Text(secondary, style = AbType.caption2.tabular(), color = p.secondaryLabel, maxLines = 1)
    }
}
