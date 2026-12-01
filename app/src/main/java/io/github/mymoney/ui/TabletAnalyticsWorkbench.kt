package io.github.mymoney.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mymoney.data.DeepAnalyticsSnapshot
import io.github.mymoney.data.LedgerMonthPeriod
import io.github.mymoney.ui.design.AbCardDensity
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbMotion
import io.github.mymoney.ui.design.AbRadius
import io.github.mymoney.ui.design.AbSpacing
import io.github.mymoney.ui.design.AbTextButton
import io.github.mymoney.ui.design.AbType
import io.github.mymoney.ui.design.CategoryBadge
import io.github.mymoney.ui.design.DrivenDualCardRow
import io.github.mymoney.ui.design.InsetDivider
import io.github.mymoney.ui.design.InsetGroup
import io.github.mymoney.ui.design.InsetSelectionHost
import io.github.mymoney.ui.design.ListRow
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.PeriodNavArrowButton
import io.github.mymoney.ui.design.abHoverHighlight
import io.github.mymoney.ui.design.abPressFeedback
import io.github.mymoney.ui.design.formatAmount
import io.github.mymoney.ui.design.insetSelectionItem
import io.github.mymoney.ui.design.rememberAbHaptic
import io.github.mymoney.ui.design.selectedRowBg
import io.github.mymoney.ui.design.swatchFor
import io.github.mymoney.ui.design.tabular
import java.io.Serializable
import java.util.Locale

data class TabletBillRouteFilter(
    val keyword: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val type: String? = null,
    val category: String? = null,
    val subCategory: String? = null,
    val accountName: String? = null,
    val reimburseStatus: String? = null,
    val minCents: Long? = null,
    val maxCents: Long? = null,
) : Serializable

private fun formatWorkbenchMoney(cents: Long, hidden: Boolean): String =
    if (hidden) "••••" else formatAmount(cents)

@Composable
internal fun TabletAnalyticsWorkbench(
    snapshot: DeepAnalyticsSnapshot?,
    activePeriod: LedgerMonthPeriod,
    periodBack: Int,
    maxPeriodBack: Int?,
    hidden: Boolean,
    onSelectCategory: (String) -> Unit,
    onSelectPeriodBack: (Int) -> Unit,
    onSelectPeriod: (LedgerMonthPeriod) -> Unit,
    onDrillFilter: (TabletBillRouteFilter) -> Unit,
    listState: LazyListState,
    topPadding: Dp,
    bottomPadding: Dp,
    modeSwitcher: @Composable () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val periodStartStr = activePeriod.startDate.toString()
    val periodEndStr = activePeriod.endExclusiveDate.minusDays(1).toString()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val contentWidth = (maxWidth - AbSpacing.page * 2).coerceAtLeast(0.dp)
        val wideAnalyticsHeader = contentWidth >= 760.dp
        val wideSubCategorySplit = contentWidth >= 760.dp
        val wideBottomComparisonRow = contentWidth >= 780.dp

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
        // 1) Top Bar: Mode Switcher + Period Navigator + Summary Pill
        item(key = "deep-analytics-header") {
            val periodNavRow: @Composable (Modifier) -> Unit = { navMod ->
                Row(
                    navMod,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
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
                            .padding(horizontal = 2.dp)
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
                            text = if (periodBack == 0) "本期 · ${activePeriod.label()}" else activePeriod.label(),
                            style = AbType.subhead.copy(fontWeight = FontWeight.SemiBold).tabular(),
                            color = if (periodBack == 0) p.label else p.accent,
                        )
                        Text(
                            text = "${activePeriod.startDate} ~ $periodEndStr",
                            style = AbType.caption2.tabular(),
                            color = p.secondaryLabel,
                        )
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
            val summaryPill: @Composable () -> Unit = {
                if (snapshot != null) {
                    val summaryShape = RoundedCornerShape(AbRadius.capsule)
                    Row(
                        Modifier
                            .clip(summaryShape)
                            .background(p.cardBg)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Text(
                            "净支出 ${formatWorkbenchMoney(snapshot.totalExpenseCents, hidden)}",
                            style = AbType.caption1.copy(fontWeight = FontWeight.SemiBold).tabular(),
                            color = if (hidden) p.label else p.expense,
                        )
                        Text(
                            "${snapshot.totalExpenseCount} 笔",
                            style = AbType.caption2.tabular(),
                            color = p.secondaryLabel,
                        )
                    }
                }
            }

            if (wideAnalyticsHeader) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AbSpacing.m),
                ) {
                    modeSwitcher()
                    periodNavRow(Modifier.weight(1f))
                    summaryPill()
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
                        modeSwitcher()
                        summaryPill()
                    }
                    periodNavRow(Modifier.fillMaxWidth())
                }
            }
        }

        if (snapshot == null) {
            item(key = "deep-analytics-loading") {
                InsetGroup {
                    ListRow(title = "正在生成深度可视化分析…")
                }
            }
            return@LazyColumn
        }

        // 2) Full-width 52-Week Calendar Heatmap
        item(key = "deep-analytics-heatmap") {
            InsetGroup {
                Column(
                    Modifier.fillMaxWidth().padding(AbCardDensity.content),
                    verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("消费日历热力图", style = AbType.headline, color = p.label)
                        Text(
                            "${snapshot.calendarHeatmap.startDate} ~ ${snapshot.calendarHeatmap.endDate} · 点击任意日期下钻该日支出",
                            style = AbType.caption1.tabular(),
                            color = p.secondaryLabel,
                        )
                    }
                    TabletCalendarHeatmapChart(
                        heatmap = snapshot.calendarHeatmap,
                        hidden = hidden,
                        onSelectDay = { day ->
                            val ds = day.toString()
                            onDrillFilter(
                                TabletBillRouteFilter(
                                    startDate = ds,
                                    endDate = ds,
                                    type = "EXPENSE",
                                ),
                            )
                        },
                    )
                }
            }
        }

        // 3) Primary Category Rank (5f) + SubCategory & 6-Period Trend (7f) — 同高对齐
        item(key = "deep-analytics-categories") {
            DrivenDualCardRow(
                leftWeight = 5f,
                rightWeight = 7f,
                gap = AbSpacing.l,
                driveByLeft = false,
                modifier = Modifier.fillMaxWidth(),
                left = {
                    InsetGroup(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().padding(AbCardDensity.content),
                            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("一级分类排行", style = AbType.headline, color = p.label)
                                Text(
                                    "${activePeriod.shortLabel()} · 点击分类查看二级构成",
                                    style = AbType.caption1,
                                    color = p.secondaryLabel,
                                )
                            }
                            if (snapshot.categories.isEmpty()) {
                                Box(
                                    Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("该区间无净支出分类", style = AbType.footnote, color = p.secondaryLabel)
                                }
                            } else {
                                InsetSelectionHost(
                                    selectedKey = snapshot.activeCategory,
                                    horizontalInset = 0.dp,
                                    verticalInset = 0.dp,
                                    cornerRadius = AbRadius.chip,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        snapshot.categories.forEachIndexed { idx, cat ->
                                            val isActive = snapshot.activeCategory == cat.name
                                            val swatch = swatchFor(cat.name, idx)
                                            val shape = RoundedCornerShape(AbRadius.chip)
                                            val interaction = remember(cat.name) { MutableInteractionSource() }
                                            val barRatio by animateFloatAsState(
                                                cat.ratio.toFloat().coerceIn(0f, 1f),
                                                tween(if (reduceMotion) 100 else 280, easing = AbEasing.EaseOut),
                                                label = "deep-cat-ratio",
                                            )
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .insetSelectionItem(cat.name)
                                                    .clip(shape)
                                                    .abHoverHighlight(interaction, shape = shape, enabled = !isActive)
                                                    .abPressFeedback(interaction, pressedScale = 0.985f)
                                                    .clickable(interactionSource = interaction, indication = null) {
                                                        haptic.select()
                                                        onSelectCategory(cat.name)
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                                        ) {
                                            CategoryBadge(category = cat.name, tint = swatch, size = 28.dp)
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Row(
                                                        Modifier.weight(1f),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                    ) {
                                                        Text(
                                                            cat.name,
                                                            style = AbType.footnote.copy(fontWeight = FontWeight.Medium),
                                                            color = p.label,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                        )
                                                        Text(
                                                            "${cat.count}笔",
                                                            style = AbType.caption2.tabular(),
                                                            color = p.secondaryLabel,
                                                        )
                                                    }
                                                    Text(
                                                        formatWorkbenchMoney(cat.cents, hidden),
                                                        style = AbType.footnote.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                                        color = p.label,
                                                    )
                                                }
                                                Box(
                                                    Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.fill),
                                                ) {
                                                    if (barRatio > 0f) {
                                                        Box(
                                                            Modifier.fillMaxWidth(barRatio).fillMaxHeight()
                                                                .clip(RoundedCornerShape(2.dp)).background(swatch),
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
                    }
                },
                right = {
                    InsetGroup(Modifier.fillMaxWidth().heightIn(min = 320.dp)) {
                        AnimatedContent(
                            targetState = Triple(snapshot.activeCategory, snapshot.subCategories, snapshot.categoryTrend),
                            contentKey = { it.first },
                            transitionSpec = {
                                fadeIn(tween(if (reduceMotion) 90 else 180, easing = AbEasing.SmoothFade)) togetherWith
                                    fadeOut(tween(if (reduceMotion) 70 else 120, easing = AbEasing.SmoothFade))
                            },
                            label = "deep-cat-detail-crossfade",
                        ) { (activeCat, subCategories, categoryTrend) ->
                        Column(
                            Modifier.fillMaxWidth().padding(AbCardDensity.content),
                            verticalArrangement = Arrangement.spacedBy(AbSpacing.m),
                        ) {
                            val activeSwatch = activeCat?.let { swatchFor(it, 0) } ?: p.accent
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (activeCat != null) "「$activeCat」二级细分与近 6 期趋势" else "分类二级构成",
                                    style = AbType.headline,
                                    color = p.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (activeCat != null) {
                                    AbTextButton(
                                        text = "筛选该分类账单",
                                        trailingIcon = AbIcons.ChevronRight,
                                        onClick = {
                                            onDrillFilter(
                                                TabletBillRouteFilter(
                                                    startDate = periodStartStr,
                                                    endDate = periodEndStr,
                                                    category = if (activeCat == "未分类") "" else activeCat,
                                                    type = "EXPENSE",
                                                ),
                                            )
                                        },
                                    )
                                }
                            }

                            val subCategoryCol: @Composable (Modifier) -> Unit = { colMod ->
                                Column(colMod, verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
                                    Text("二级分类占比", style = AbType.caption1.copy(fontWeight = FontWeight.Medium), color = p.secondaryLabel)
                                    if (subCategories.isEmpty()) {
                                        Text("该分类暂无二级子分类数据", style = AbType.footnote, color = p.secondaryLabel)
                                    } else {
                                        subCategories.forEach { sub ->
                                            val interaction = remember(activeCat, sub.name) { MutableInteractionSource() }
                                            val shape = RoundedCornerShape(AbRadius.chip)
                                            val subRatio by animateFloatAsState(
                                                sub.ratioInCategory.toFloat().coerceIn(0f, 1f),
                                                tween(if (reduceMotion) 100 else 260, easing = AbEasing.EaseOut),
                                                label = "sub-ratio",
                                            )
                                            Column(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(shape)
                                                    .abHoverHighlight(interaction, shape = shape)
                                                    .abPressFeedback(interaction, pressedScale = 0.985f)
                                                    .clickable(interactionSource = interaction, indication = null) {
                                                        if (activeCat != null) {
                                                            haptic.select()
                                                            onDrillFilter(
                                                                TabletBillRouteFilter(
                                                                    startDate = periodStartStr,
                                                                    endDate = periodEndStr,
                                                                    category = if (activeCat == "未分类") "" else activeCat,
                                                                    subCategory = sub.name,
                                                                    type = "EXPENSE",
                                                                ),
                                                            )
                                                        }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        "${sub.name} (${sub.count}笔)",
                                                        style = AbType.footnote.copy(fontWeight = FontWeight.Medium).tabular(),
                                                        color = p.label,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Text(
                                                        formatWorkbenchMoney(sub.cents, hidden),
                                                        style = AbType.footnote.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                                        color = p.label,
                                                    )
                                                }
                                                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.fill)) {
                                                    if (subRatio > 0f) {
                                                        Box(Modifier.fillMaxWidth(subRatio).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(activeSwatch))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            val categoryTrendCol: @Composable (Modifier) -> Unit = { colMod ->
                                Column(colMod, verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
                                    Text("近 6 个周期走势", style = AbType.caption1.copy(fontWeight = FontWeight.Medium), color = p.secondaryLabel)
                                    val maxTrend = (categoryTrend.maxOfOrNull { it.cents } ?: 0L).coerceAtLeast(1L)
                                    categoryTrend.forEach { pt ->
                                        val interaction = remember(pt.period.month, activeCat) { MutableInteractionSource() }
                                        val shape = RoundedCornerShape(AbRadius.chip)
                                        val ratio by animateFloatAsState(
                                            (pt.cents.toDouble() / maxTrend.toDouble()).toFloat().coerceIn(0f, 1f),
                                            tween(if (reduceMotion) 100 else 280, easing = AbEasing.EaseOut),
                                            label = "cat-trend-ratio",
                                        )
                                        val isCur = pt.period.month == activePeriod.month
                                        Column(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(shape)
                                                .abHoverHighlight(interaction, shape = shape)
                                                .abPressFeedback(interaction, pressedScale = 0.985f)
                                                .clickable(interactionSource = interaction, indication = null) {
                                                    haptic.select()
                                                    onSelectPeriod(pt.period)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    pt.label,
                                                    style = AbType.footnote.copy(fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Normal).tabular(),
                                                    color = if (isCur) p.accent else p.secondaryLabel,
                                                )
                                                Text(
                                                    "${formatWorkbenchMoney(pt.cents, hidden)} (${pt.count}笔)",
                                                    style = AbType.footnote.copy(fontWeight = FontWeight.Medium).tabular(),
                                                    color = p.label,
                                                )
                                            }
                                            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.fill)) {
                                                if (ratio > 0f) {
                                                    Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(activeSwatch))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (wideSubCategorySplit) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AbSpacing.l),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    subCategoryCol(Modifier.weight(1f))
                                    categoryTrendCol(Modifier.weight(1f))
                                }
                            } else {
                                Column(
                                    Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(AbSpacing.m),
                                ) {
                                    subCategoryCol(Modifier.fillMaxWidth())
                                    categoryTrendCol(Modifier.fillMaxWidth())
                                }
                            }
                        }
                        }
                    }
                },
            )
        }

        // 4) Weekday × Hour Matrix (7f) + Amount Distribution Histogram (5f) — 同高对齐
        item(key = "deep-analytics-matrix-histogram") {
            DrivenDualCardRow(
                leftWeight = 7f,
                rightWeight = 5f,
                gap = AbSpacing.l,
                driveByLeft = false,
                modifier = Modifier.fillMaxWidth(),
                left = {
                    InsetGroup(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().padding(AbCardDensity.content),
                            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("星期 × 时段消费分布", style = AbType.headline, color = p.label)
                                Text(activePeriod.shortLabel(), style = AbType.caption1, color = p.secondaryLabel)
                            }
                            TabletWeekdayHourMatrixChart(
                                cells = snapshot.weekdayHourMatrix,
                                hidden = hidden,
                            )
                        }
                    }
                },
                right = {
                    InsetGroup(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth().padding(AbCardDensity.content),
                            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("单笔消费金额分布", style = AbType.headline, color = p.label)
                                Text("按消费区间统计笔数与总额（点击直方下钻）", style = AbType.caption1, color = p.secondaryLabel)
                            }
                            TabletAmountHistogramChart(
                                buckets = snapshot.amountBuckets,
                                hidden = hidden,
                                onSelectBucket = { bucket ->
                                    onDrillFilter(
                                        TabletBillRouteFilter(
                                            startDate = periodStartStr,
                                            endDate = periodEndStr,
                                            type = "EXPENSE",
                                            minCents = bucket.minCentsInclusive,
                                            maxCents = bucket.maxCentsExclusive.takeIf { it < Long.MAX_VALUE },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                },
            )
        }

        // 5) High-Frequency Merchants Top 20 (5f) + 12-Period Horizontal Comparison Table (7f)
        item(key = "deep-analytics-merchants-comparison") {
            val merchantsCard: @Composable (Boolean) -> Unit = { fillHeight ->
                InsetGroup(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                    Column(
                        (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).padding(AbCardDensity.content),
                        verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("高频商户与消费去向 Top 20", style = AbType.headline, color = p.label)
                            Text("点击商户可下钻历史账单", style = AbType.caption1, color = p.secondaryLabel)
                        }
                        if (snapshot.merchants.isEmpty()) {
                            Box(
                                (if (fillHeight) Modifier.weight(1f) else Modifier.height(120.dp)).fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("该区间无消费记录", style = AbType.footnote, color = p.secondaryLabel)
                            }
                        } else {
                            Column(
                                (if (fillHeight) Modifier.weight(1f) else Modifier.heightIn(max = 360.dp))
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                snapshot.merchants.forEachIndexed { idx, m ->
                                    val swatch = swatchFor(m.topCategory, idx)
                                    val interaction = remember(m.name) { MutableInteractionSource() }
                                    val hovered by interaction.collectIsHoveredAsState()
                                    val shape = RoundedCornerShape(AbRadius.chip)
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(shape)
                                            .abHoverHighlight(interaction, shape = shape)
                                            .abPressFeedback(interaction, pressedScale = 0.985f)
                                            .clickable(interactionSource = interaction, indication = null) {
                                                haptic.select()
                                                onDrillFilter(
                                                    TabletBillRouteFilter(
                                                        keyword = if (m.name == "未记商户/备注") null else m.name,
                                                        startDate = periodStartStr,
                                                        endDate = periodEndStr,
                                                        type = "EXPENSE",
                                                    ),
                                                )
                                            }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                                    ) {
                                        Box(Modifier.size(8.dp).clip(CircleShape).background(swatch))
                                        Row(
                                            Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                m.name,
                                                style = AbType.footnote.copy(fontWeight = FontWeight.Medium),
                                                color = p.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Text(m.topCategory, style = AbType.caption2, color = p.secondaryLabel)
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                                        ) {
                                            Text("${m.count}笔", style = AbType.caption2.tabular(), color = p.secondaryLabel)
                                            Text(
                                                formatWorkbenchMoney(m.cents, hidden),
                                                style = AbType.footnote.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                                color = p.label,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.width(82.dp),
                                            )
                                        }
                                    }
                                    if (idx < snapshot.merchants.lastIndex) {
                                        val divAlpha by animateFloatAsState(
                                            targetValue = if (hovered) 0f else 1f,
                                            animationSpec = tween(if (reduceMotion) 60 else 120, easing = AbEasing.EaseOut),
                                            label = "merchant-div-alpha",
                                        )
                                        InsetDivider(inset = 18.dp, alpha = divAlpha)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val comparisonCard: @Composable () -> Unit = {
                InsetGroup(Modifier.fillMaxWidth().heightIn(min = 280.dp)) {
                    Column(
                        Modifier.fillMaxWidth().padding(AbCardDensity.content),
                        verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("近 12 个周期横向对比", style = AbType.headline, color = p.label)
                            Text("点击任意周期行切换当前分析区间", style = AbType.caption1, color = p.secondaryLabel)
                        }

                        // Table Header
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("周期", style = AbType.caption1, color = p.secondaryLabel, modifier = Modifier.weight(1.05f))
                            Text("净支出", style = AbType.caption1, color = p.secondaryLabel, textAlign = TextAlign.End, modifier = Modifier.weight(1.05f))
                            Text("收入", style = AbType.caption1, color = p.secondaryLabel, textAlign = TextAlign.End, modifier = Modifier.weight(1.0f))
                            Text("结余", style = AbType.caption1, color = p.secondaryLabel, textAlign = TextAlign.End, modifier = Modifier.weight(1.0f))
                            Text("储蓄率", style = AbType.caption1, color = p.secondaryLabel, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                            Text("日均", style = AbType.caption1, color = p.secondaryLabel, textAlign = TextAlign.End, modifier = Modifier.weight(0.95f))
                            Text("笔数", style = AbType.caption1, color = p.secondaryLabel, textAlign = TextAlign.End, modifier = Modifier.weight(0.6f))
                        }
                        InsetDivider(inset = 8.dp, endInset = 8.dp)

                        InsetSelectionHost(
                            selectedKey = activePeriod.month,
                            horizontalInset = 0.dp,
                            verticalInset = 0.dp,
                            cornerRadius = AbRadius.chip,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            snapshot.periodComparison.forEachIndexed { idx, row ->
                                val isCur = row.period.month == activePeriod.month
                                val nextIsCur = snapshot.periodComparison.getOrNull(idx + 1)?.period?.month == activePeriod.month
                                val interaction = remember(row.label) { MutableInteractionSource() }
                                val shape = RoundedCornerShape(AbRadius.chip)
                                val divAlpha by animateFloatAsState(
                                    targetValue = if (isCur || nextIsCur) 0f else 1f,
                                    animationSpec = tween(if (reduceMotion) 90 else 200, easing = AbEasing.SmoothFade),
                                    label = "comp-div-alpha",
                                )
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .insetSelectionItem(row.period.month)
                                        .clip(shape)
                                        .abHoverHighlight(interaction, shape = shape, enabled = !isCur)
                                        .abPressFeedback(interaction, pressedScale = 0.99f)
                                        .clickable(interactionSource = interaction, indication = null) {
                                            haptic.select()
                                            onSelectPeriod(row.period)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        row.label,
                                        style = AbType.footnote.copy(fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Medium).tabular(),
                                        color = p.label,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1.05f),
                                    )
                                    Text(
                                        formatWorkbenchMoney(row.expenseCents, hidden),
                                        style = AbType.footnote.tabular(),
                                        color = if (hidden) p.label else p.expense,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1.05f),
                                    )
                                    Text(
                                        formatWorkbenchMoney(row.incomeCents, hidden),
                                        style = AbType.footnote.tabular(),
                                        color = if (hidden) p.label else p.income,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1.0f),
                                    )
                                    Text(
                                        formatWorkbenchMoney(row.balanceCents, hidden),
                                        style = AbType.footnote.copy(fontWeight = FontWeight.Medium).tabular(),
                                        color = p.label,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1.0f),
                                    )
                                    Text(
                                        if (hidden) "••" else row.savingsRatePercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—",
                                        style = AbType.footnote.tabular(),
                                        color = p.secondaryLabel,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(0.75f),
                                    )
                                    Text(
                                        formatWorkbenchMoney(row.dailyAvgExpenseCents, hidden),
                                        style = AbType.footnote.tabular(),
                                        color = p.secondaryLabel,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(0.95f),
                                    )
                                    Text(
                                        row.billCount.toString(),
                                        style = AbType.footnote.tabular(),
                                        color = p.tertiaryLabel,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        modifier = Modifier.weight(0.6f),
                                    )
                                }
                                if (idx < snapshot.periodComparison.lastIndex) {
                                    InsetDivider(inset = 8.dp, endInset = 8.dp, alpha = divAlpha)
                                }
                            }
                        }
                    }
                }
            }

            if (wideBottomComparisonRow) {
                DrivenDualCardRow(
                    leftWeight = 5f,
                    rightWeight = 7f,
                    gap = AbSpacing.l,
                    driveByLeft = false,
                    modifier = Modifier.fillMaxWidth(),
                    left = { merchantsCard(true) },
                    right = comparisonCard,
                )
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AbCardDensity.gap),
                ) {
                    merchantsCard(false)
                    comparisonCard()
                }
            }
        }
    }
    }
}
