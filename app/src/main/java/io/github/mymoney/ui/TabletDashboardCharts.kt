package io.github.mymoney.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mymoney.data.AnnualFlowBucket
import io.github.mymoney.data.AssetAccount
import io.github.mymoney.data.AssetTimelinePoint
import io.github.mymoney.data.DashboardTrendPoint
import io.github.mymoney.data.LedgerMonthPeriod
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbMotion
import io.github.mymoney.ui.design.AbPalette
import io.github.mymoney.ui.design.AbRadius
import io.github.mymoney.ui.design.AbSpacing
import io.github.mymoney.ui.design.AbType
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalLiquidGlassEnabled
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.abHoverHighlight
import io.github.mymoney.ui.design.abPressFeedback
import io.github.mymoney.ui.design.formatAmount
import io.github.mymoney.ui.design.liquidSpecularRimBrush
import io.github.mymoney.ui.design.rememberAbHaptic
import io.github.mymoney.ui.design.tabular
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal enum class OverviewTrendMetric { EXPENSE, INCOME, BALANCE }

private val SERIES_COMPARE_PALETTE = listOf(
    Color(0xFF0E9B6E),
    Color(0xFFE67E22),
    Color(0xFF8B5CF6),
    Color(0xFFE04F5F),
    Color(0xFF0E7490),
    Color(0xFFD97706),
    Color(0xFF2563EB),
    Color(0xFFDB2777),
)

internal fun formatCompactYuan(cents: Long, hidden: Boolean): String {
    if (hidden) return "••••"
    val sign = if (cents < 0L) "−" else ""
    val yuan = abs(cents) / 100.0
    return when {
        yuan >= 10_000.0 -> sign + "¥" + String.format(Locale.US, "%.1f万", yuan / 10_000.0)
        yuan >= 1_000.0 -> sign + "¥" + String.format(Locale.US, "%.1fk", yuan / 1_000.0)
        else -> sign + "¥" + String.format(Locale.US, "%.0f", yuan)
    }
}

private fun formatOverviewMoney(cents: Long, hidden: Boolean): String =
    if (hidden) "••••" else formatAmount(cents)

private class YTickDraw(
    val y: Float,
    val topLeft: Offset,
    val layout: TextLayoutResult,
)

private class XLabelDraw(
    val topLeft: Offset,
    val layout: TextLayoutResult,
)

private class CachedCompareSeries(
    val color: Color,
    val path: Path?,
    val singleDot: Offset?,
)

@Composable
internal fun TabletTrendChart(
    series: List<DashboardTrendPoint>,
    metric: OverviewTrendMetric,
    hidden: Boolean,
    onSelectDay: ((DashboardTrendPoint) -> Unit)? = null,
    modifier: Modifier = Modifier,
    textMeasurer: TextMeasurer = rememberTextMeasurer(cacheSize = 32),
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val density = LocalDensity.current
    val dashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) }
    }

    val visibleSeries = remember(series) {
        val elapsed = series.filter { !it.isFuture }
        elapsed.ifEmpty { series }
    }
    var selectedIdx by remember(visibleSeries, metric) { mutableStateOf<Int?>(null) }
    val revealProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(visibleSeries, metric, reduceMotion) {
        if (reduceMotion) {
            revealProgress.snapTo(1f)
        } else {
            revealProgress.snapTo(0f)
            revealProgress.animateTo(1f, tween(380, easing = AbEasing.EaseOut))
        }
    }

    if (visibleSeries.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth().height(228.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("当前周期暂无趋势数据", style = AbType.footnote, color = p.secondaryLabel)
        }
        return
    }

    val activeVals = remember(visibleSeries, metric) {
        visibleSeries.map { pt ->
            when (metric) {
                OverviewTrendMetric.EXPENSE -> pt.expenseCents
                OverviewTrendMetric.INCOME -> pt.incomeCents
                OverviewTrendMetric.BALANCE -> pt.balanceCents
            }
        }
    }
    val prevVals = remember(visibleSeries, metric) {
        visibleSeries.map { pt ->
            when (metric) {
                OverviewTrendMetric.EXPENSE -> pt.prevExpenseCents
                OverviewTrendMetric.INCOME -> pt.prevIncomeCents
                OverviewTrendMetric.BALANCE -> 0L
            }
        }
    }

    val (minVal, maxVal) = remember(activeVals, prevVals, metric) {
        val combined = if (metric == OverviewTrendMetric.BALANCE) {
            activeVals + 0L
        } else {
            activeVals + prevVals + 0L
        }
        var mn = combined.minOrNull()?.toDouble() ?: 0.0
        var mx = combined.maxOrNull()?.toDouble() ?: 10_000.0
        if (mn == mx) mx = mn + 10_000.0
        if (metric != OverviewTrendMetric.BALANCE) {
            mn = 0.0
        } else {
            val pad = (mx - mn) * 0.08
            mn -= pad
            mx += pad
        }
        mn to (mx * if (metric == OverviewTrendMetric.BALANCE) 1.0 else 1.08)
    }

    val lineColorState = animateColorAsState(
        targetValue = when (metric) {
            OverviewTrendMetric.EXPENSE -> p.expense
            OverviewTrendMetric.INCOME -> p.income
            OverviewTrendMetric.BALANCE -> p.accent
        },
        animationSpec = tween(if (reduceMotion) 100 else AbMotion.selection, easing = AbEasing.EaseOut),
        label = "trend-stroke",
    )

    val axisStyle = remember(p.secondaryLabel) { AbType.caption2.tabular().copy(color = p.secondaryLabel) }
    val yTickLayouts = remember(minVal, maxVal, hidden, axisStyle, textMeasurer) {
        listOf(0f, 0.5f, 1f).map { tickT ->
            val v = minVal + (maxVal - minVal) * tickT
            val lbl = formatCompactYuan(v.roundToLong(), hidden)
            v to textMeasurer.measure(AnnotatedString(lbl), axisStyle, softWrap = false)
        }
    }
    val xStep = when {
        visibleSeries.size > 20 -> 5
        visibleSeries.size > 10 -> 2
        else -> 1
    }
    val xCandidateLayouts = remember(visibleSeries, xStep, axisStyle, textMeasurer) {
        visibleSeries.indices
            .filter { i -> i % xStep == 0 || i == visibleSeries.lastIndex }
            .map { i -> i to textMeasurer.measure(AnnotatedString(visibleSeries[i].label), axisStyle, softWrap = false) }
    }
    val activePoint = selectedIdx?.let { visibleSeries.getOrNull(it) }
    val activeValue = selectedIdx?.let { activeVals.getOrNull(it) } ?: 0L
    val prevValue = selectedIdx?.let { prevVals.getOrNull(it) } ?: 0L

    Box(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.xs)) {
            Row(
                Modifier.fillMaxWidth().height(18.dp),
                horizontalArrangement = Arrangement.spacedBy(AbSpacing.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendLineSample(colorProvider = { lineColorState.value }, dashed = false, label = "本期")
                if (metric != OverviewTrendMetric.BALANCE) {
                    LegendLineSample(colorProvider = { p.tertiaryLabel }, dashed = true, label = "上期对照")
                }
            }

            Box(Modifier.fillMaxWidth().height(206.dp)) {
                Spacer(
                    Modifier
                        .fillMaxSize()
                        .chartPointerTrack(
                            count = visibleSeries.size,
                            padLeftDp = 52f,
                            padRightDp = 12f,
                            onIndexHover = { idx ->
                                if (selectedIdx != idx) {
                                    if (idx != null) haptic.tick()
                                    selectedIdx = idx
                                }
                            },
                            onTapIndex = { idx ->
                                val prev = selectedIdx
                                selectedIdx = idx
                                if (idx != null && prev == idx && onSelectDay != null) {
                                    val pt = visibleSeries.getOrNull(idx)
                                    if (pt != null && pt.count > 0) {
                                        haptic.select()
                                        onSelectDay(pt)
                                    }
                                } else if (idx != null) {
                                    haptic.tick()
                                }
                            },
                        )
                        .drawWithCache {
                            val padL = 52.dp.toPx()
                            val padR = 12.dp.toPx()
                            val padT = 14.dp.toPx()
                            val padB = 26.dp.toPx()
                            val plotW = (size.width - padL - padR).coerceAtLeast(1f)
                            val plotH = (size.height - padT - padB).coerceAtLeast(1f)
                            val n = visibleSeries.size
                            val span = max(1.0, maxVal - minVal)

                            fun xAt(i: Int): Float =
                                if (n <= 1) padL + plotW / 2f else padL + (i.toFloat() / (n - 1)) * plotW

                            fun yAt(v: Double): Float {
                                val ratio = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                                return padT + plotH - ratio * plotH
                            }

                            val yTickDraws = yTickLayouts.map { (v, laid) ->
                                val y = yAt(v)
                                YTickDraw(
                                    y = y,
                                    topLeft = Offset(
                                        (padL - 8.dp.toPx() - laid.size.width).coerceAtLeast(0f),
                                        (y - laid.size.height / 2f).coerceIn(0f, size.height - laid.size.height),
                                    ),
                                    layout = laid,
                                )
                            }
                            val zeroY = if (minVal < 0.0 && maxVal > 0.0) yAt(0.0) else null
                            val currOffsets = activeVals.mapIndexed { i, v -> Offset(xAt(i), yAt(v.toDouble())) }
                            val prevOffsets = prevVals.mapIndexed { i, v -> Offset(xAt(i), yAt(v.toDouble())) }
                            val prevPath = if (metric != OverviewTrendMetric.BALANCE && prevOffsets.size > 1) {
                                buildSmoothPath(prevOffsets, padT, padT + plotH)
                            } else null
                            val strokePath = if (currOffsets.size > 1) {
                                buildSmoothPath(currOffsets, padT, padT + plotH)
                            } else null
                            val areaPath = if (strokePath != null) {
                                val baselineY = yAt(max(0.0, minVal))
                                Path().apply {
                                    addPath(strokePath)
                                    lineTo(currOffsets.last().x, baselineY)
                                    lineTo(currOffsets.first().x, baselineY)
                                    close()
                                }
                            } else null

                            val canvasW = size.width
                            val canvasH = size.height
                            val minLabelGap = 42.dp.toPx()
                            val lastX = if (n > 0) xAt(n - 1) else padL
                            var lastLblX = -999f
                            val xLabelDraws = buildList {
                                for ((i, laid) in xCandidateLayouts) {
                                    val cx = xAt(i)
                                    if (i < n - 1 && lastX - cx < minLabelGap) continue
                                    if (cx - lastLblX >= minLabelGap || i == 0 || i == n - 1) {
                                        val drawX = (cx - laid.size.width / 2f).coerceIn(padL, canvasW - laid.size.width)
                                        add(XLabelDraw(Offset(drawX, canvasH - laid.size.height - 2.dp.toPx()), laid))
                                        lastLblX = cx
                                    }
                                }
                            }

                            val clipMargin = 6.dp.toPx()
                            val gridColor = p.separator.copy(alpha = 0.55f)
                            val gridStroke = 0.8.dp.toPx()
                            val zeroColor = p.tertiaryLabel.copy(alpha = 0.55f)
                            val zeroStroke = 1.dp.toPx()
                            val prevColor = p.tertiaryLabel.copy(alpha = 0.65f)
                            val prevStrokeStyle = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = dashEffect)
                            val mainStrokeStyle = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            val singleDotRadius = 4.5.dp.toPx()
                            val hoverLineStroke = 1.dp.toPx()
                            val hoverHaloRadius = 9.dp.toPx()
                            val hoverRingRadius = 5.dp.toPx()
                            val hoverCoreRadius = 3.5.dp.toPx()
                            var cachedBrushColor = Color.Unspecified
                            var cachedAreaBrush: Brush? = null

                            onDrawBehind {
                                yTickDraws.forEach { tick ->
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(padL, tick.y),
                                        end = Offset(padL + plotW, tick.y),
                                        strokeWidth = gridStroke,
                                        pathEffect = dashEffect,
                                    )
                                    drawText(tick.layout, topLeft = tick.topLeft)
                                }

                                if (zeroY != null) {
                                    drawLine(
                                        color = zeroColor,
                                        start = Offset(padL, zeroY),
                                        end = Offset(padL + plotW, zeroY),
                                        strokeWidth = zeroStroke,
                                    )
                                }

                                val lineColor = lineColorState.value
                                val revealRight = padL + plotW * revealProgress.value
                                clipRect(left = padL - clipMargin, right = revealRight + clipMargin, top = 0f, bottom = size.height) {
                                    if (prevPath != null) {
                                        drawPath(
                                            path = prevPath,
                                            color = prevColor,
                                            style = prevStrokeStyle,
                                        )
                                    }

                                    if (strokePath != null && areaPath != null) {
                                        if (lineColor != cachedBrushColor || cachedAreaBrush == null) {
                                            cachedBrushColor = lineColor
                                            cachedAreaBrush = Brush.verticalGradient(
                                                0f to lineColor.copy(alpha = if (isDark) 0.28f else 0.18f),
                                                1f to Color.Transparent,
                                                startY = padT,
                                                endY = padT + plotH,
                                            )
                                        }
                                        cachedAreaBrush?.let { areaBrush ->
                                            drawPath(path = areaPath, brush = areaBrush)
                                        }
                                        drawPath(
                                            path = strokePath,
                                            color = lineColor,
                                            style = mainStrokeStyle,
                                        )
                                    } else if (currOffsets.size == 1) {
                                        drawCircle(color = lineColor, radius = singleDotRadius, center = currOffsets[0])
                                    }
                                }

                                xLabelDraws.forEach { xLbl ->
                                    drawText(xLbl.layout, topLeft = xLbl.topLeft)
                                }

                                selectedIdx?.let { idx ->
                                    currOffsets.getOrNull(idx)?.let { center ->
                                        drawLine(
                                            color = p.separator,
                                            start = Offset(center.x, padT),
                                            end = Offset(center.x, padT + plotH),
                                            strokeWidth = hoverLineStroke,
                                        )
                                        drawCircle(color = lineColor.copy(alpha = 0.22f), radius = hoverHaloRadius, center = center)
                                        drawCircle(color = p.cardBg, radius = hoverRingRadius, center = center)
                                        drawCircle(color = lineColor, radius = hoverCoreRadius, center = center)
                                    }
                                }
                            }
                        },
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = activePoint != null,
                    enter = fadeIn(tween(120, easing = AbEasing.EaseOut)),
                    exit = fadeOut(tween(110, easing = AbEasing.EaseOut)),
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    activePoint?.let { pt ->
                        val activeLineColor = lineColorState.value
                        GlassChartTooltipPill {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                            ) {
                                Text(pt.date.toString(), style = AbType.caption2.copy(fontWeight = FontWeight.SemiBold).tabular(), color = p.label)
                                Text("本期 ${formatOverviewMoney(activeValue, hidden)}", style = AbType.caption2.tabular(), color = activeLineColor)
                                if (metric != OverviewTrendMetric.BALANCE) {
                                    Text("上期 ${formatOverviewMoney(prevValue, hidden)}", style = AbType.caption2.tabular(), color = p.secondaryLabel)
                                }
                                Text("${pt.count}笔", style = AbType.caption2.tabular(), color = p.secondaryLabel)
                                if (onSelectDay != null && pt.count > 0) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(AbRadius.chip))
                                            .clickable {
                                                haptic.select()
                                                onSelectDay(pt)
                                            }
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                                    ) {
                                        Text(
                                            "明细",
                                            style = AbType.caption2.copy(fontWeight = FontWeight.Medium),
                                            color = p.accent,
                                        )
                                        Icon(
                                            AbIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = p.accent,
                                            modifier = Modifier.size(12.dp),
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

@Composable
internal fun TabletAnnualFlowChart(
    buckets: List<AnnualFlowBucket>,
    hidden: Boolean,
    activePeriod: LedgerMonthPeriod,
    onSelectPeriod: (LedgerMonthPeriod) -> Unit,
    modifier: Modifier = Modifier,
    textMeasurer: TextMeasurer = rememberTextMeasurer(cacheSize = 32),
) {
    val p = LocalAbPalette.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val density = LocalDensity.current
    val dashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) }
    }

    var selectedIdx by remember(buckets) { mutableStateOf<Int?>(null) }
    val growth = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(buckets, reduceMotion) {
        if (reduceMotion) {
            growth.snapTo(1f)
        } else {
            growth.snapTo(0f)
            growth.animateTo(1f, tween(420, easing = AbEasing.EaseOut))
        }
    }

    if (buckets.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(228.dp), contentAlignment = Alignment.Center) {
            Text("暂无近12期数据", style = AbType.footnote, color = p.secondaryLabel)
        }
        return
    }

    val maxVal = remember(buckets) {
        val peak = buckets.maxOfOrNull { max(it.incomeCents, it.expenseCents) } ?: 0L
        max(10_000L, peak) * 1.12
    }
    val axisStyle = remember(p.secondaryLabel) { AbType.caption2.tabular().copy(color = p.secondaryLabel) }
    val yTickLayouts = remember(maxVal, hidden, axisStyle, textMeasurer) {
        listOf(0f, 0.5f, 1f).map { tickT ->
            val valCents = (maxVal * tickT).roundToLong()
            valCents to textMeasurer.measure(AnnotatedString(formatCompactYuan(valCents, hidden)), axisStyle, softWrap = false)
        }
    }
    val xBucketLayouts = remember(buckets, axisStyle, textMeasurer) {
        buckets.map { b -> textMeasurer.measure(AnnotatedString(b.label), axisStyle, softWrap = false) }
    }
    val activePeriodIdx = remember(buckets, activePeriod) {
        buckets.indexOfFirst { it.period.month == activePeriod.month }
    }
    val activeBucket = selectedIdx?.let { buckets.getOrNull(it) }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.xs)) {
            Row(
                Modifier.fillMaxWidth().height(18.dp),
                horizontalArrangement = Arrangement.spacedBy(AbSpacing.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendSwatchSample(color = p.income, label = "收入")
                LegendSwatchSample(color = p.expense, label = "净支出")
            }

            Box(Modifier.fillMaxWidth().height(206.dp)) {
                Spacer(
                    Modifier
                        .fillMaxSize()
                        .chartPointerTrack(
                            count = buckets.size,
                            padLeftDp = 52f,
                            padRightDp = 12f,
                            useSlots = true,
                            onIndexHover = { idx ->
                                if (selectedIdx != idx) {
                                    if (idx != null) haptic.tick()
                                    selectedIdx = idx
                                }
                            },
                            onTapIndex = { idx ->
                                selectedIdx = idx
                                if (idx != null) {
                                    buckets.getOrNull(idx)?.let { bucket ->
                                        haptic.select()
                                        onSelectPeriod(bucket.period)
                                    }
                                }
                            },
                        )
                        .drawWithCache {
                            val padL = 52.dp.toPx()
                            val padR = 12.dp.toPx()
                            val padT = 14.dp.toPx()
                            val padB = 26.dp.toPx()
                            val plotW = (size.width - padL - padR).coerceAtLeast(1f)
                            val plotH = (size.height - padT - padB).coerceAtLeast(1f)
                            val n = buckets.size
                            val slotW = plotW / n.coerceAtLeast(1)
                            val barW = min(14.dp.toPx(), max(5.dp.toPx(), slotW * 0.28f))
                            val baseY = padT + plotH

                            fun yAt(v: Long): Float =
                                baseY - ((v.coerceAtLeast(0L).toDouble() / maxVal) * plotH).toFloat()

                            val yTickDraws = yTickLayouts.map { (valCents, laid) ->
                                val y = yAt(valCents)
                                YTickDraw(
                                    y = y,
                                    topLeft = Offset(
                                        (padL - 8.dp.toPx() - laid.size.width).coerceAtLeast(0f),
                                        (y - laid.size.height / 2f).coerceIn(0f, size.height - laid.size.height),
                                    ),
                                    layout = laid,
                                )
                            }

                            val slotLefts = FloatArray(n) { idx -> padL + slotW * idx }
                            val centers = FloatArray(n) { idx -> slotLefts[idx] + slotW / 2f }
                            val incFullHeights = FloatArray(n) { idx -> max(0f, baseY - yAt(buckets[idx].incomeCents)) }
                            val expFullHeights = FloatArray(n) { idx -> max(0f, baseY - yAt(buckets[idx].expenseCents)) }
                            val incBarColors = Array(n) { idx -> p.income.copy(alpha = if (buckets[idx].isPartial) 0.58f else 0.92f) }
                            val expBarColors = Array(n) { idx -> p.expense.copy(alpha = if (buckets[idx].isPartial) 0.58f else 0.92f) }
                            val xLabelTopLefts = Array(n) { idx ->
                                val laid = xBucketLayouts[idx]
                                Offset(
                                    (centers[idx] - laid.size.width / 2f).coerceIn(padL, size.width - laid.size.width),
                                    size.height - laid.size.height - 2.dp.toPx(),
                                )
                            }

                            val gridColor = p.separator.copy(alpha = 0.55f)
                            val gridStroke = 0.8.dp.toPx()
                            val slotPadX = 2.dp.toPx()
                            val slotHighlightW = (slotW - 4.dp.toPx()).coerceAtLeast(4f)
                            val slotHighlightCorner = CornerRadius(8.dp.toPx())
                            val barGapHalf = 1.5.dp.toPx()
                            val barCorner = CornerRadius(3.dp.toPx())
                            val hoverFill = p.accent.copy(alpha = 0.10f)
                            val currentFill = p.fill

                            onDrawBehind {
                                yTickDraws.forEach { tick ->
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(padL, tick.y),
                                        end = Offset(padL + plotW, tick.y),
                                        strokeWidth = gridStroke,
                                        pathEffect = dashEffect,
                                    )
                                    drawText(tick.layout, topLeft = tick.topLeft)
                                }

                                val t = growth.value
                                val curSelected = selectedIdx
                                for (idx in 0 until n) {
                                    val slotLeft = slotLefts[idx]
                                    val cx = centers[idx]
                                    val isHovered = curSelected == idx
                                    val isCurrent = idx == activePeriodIdx
                                    if (isHovered || isCurrent) {
                                        drawRoundRect(
                                            color = if (isHovered) hoverFill else currentFill,
                                            topLeft = Offset(slotLeft + slotPadX, padT),
                                            size = Size(slotHighlightW, plotH),
                                            cornerRadius = slotHighlightCorner,
                                        )
                                    }

                                    val incH = incFullHeights[idx] * t
                                    val expH = expFullHeights[idx] * t
                                    if (incH > 0.5f) {
                                        drawRoundRect(
                                            color = incBarColors[idx],
                                            topLeft = Offset(cx - barW - barGapHalf, baseY - incH),
                                            size = Size(barW, incH),
                                            cornerRadius = barCorner,
                                        )
                                    }
                                    if (expH > 0.5f) {
                                        drawRoundRect(
                                            color = expBarColors[idx],
                                            topLeft = Offset(cx + barGapHalf, baseY - expH),
                                            size = Size(barW, expH),
                                            cornerRadius = barCorner,
                                        )
                                    }

                                    drawText(xBucketLayouts[idx], topLeft = xLabelTopLefts[idx])
                                }
                            }
                        },
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = activeBucket != null,
                    enter = fadeIn(tween(120, easing = AbEasing.EaseOut)),
                    exit = fadeOut(tween(110, easing = AbEasing.EaseOut)),
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    activeBucket?.let { b ->
                        GlassChartTooltipPill {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                            ) {
                                Text(b.period.shortLabel(), style = AbType.caption2.copy(fontWeight = FontWeight.SemiBold).tabular(), color = p.label)
                                Text("收 ${formatOverviewMoney(b.incomeCents, hidden)}", style = AbType.caption2.tabular(), color = p.income)
                                Text("支 ${formatOverviewMoney(b.expenseCents, hidden)}", style = AbType.caption2.tabular(), color = p.expense)
                                Text("余 ${formatOverviewMoney(b.balanceCents, hidden)}", style = AbType.caption2.tabular(), color = p.accent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TabletAssetTimelineChart(
    timeline: List<AssetTimelinePoint>,
    accounts: List<AssetAccount>,
    comparedIds: Set<String>,
    onToggleCompare: (String) -> Unit,
    hidden: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    val dashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) }
    }

    val initializedAccounts = remember(accounts) {
        accounts.filter { it.initialized && !it.archived }.take(8)
    }
    var hoverIdx by remember(timeline) { mutableStateOf<Int?>(null) }
    val revealProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(timeline, reduceMotion) {
        if (reduceMotion) revealProgress.snapTo(1f)
        else {
            revealProgress.snapTo(0f)
            revealProgress.animateTo(1f, tween(420, easing = AbEasing.EaseOut))
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
        val animDuration = if (reduceMotion) 100 else AbMotion.selection
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
        ) {
            val badgeShape = RoundedCornerShape(AbRadius.capsule)
            Row(
                Modifier
                    .heightIn(min = 34.dp)
                    .clip(badgeShape)
                    .background(p.accent.copy(alpha = if (isDark) 0.24f else 0.14f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.width(10.dp).height(3.dp).clip(CircleShape).background(p.accent))
                Text("净资产", style = AbType.footnote.copy(fontWeight = FontWeight.SemiBold), color = p.accent)
            }
            initializedAccounts.forEachIndexed { idx, acc ->
                val isSelected = acc.id in comparedIds
                val color = SERIES_COMPARE_PALETTE[idx % SERIES_COMPARE_PALETTE.size]
                val interaction = remember(acc.id) { MutableInteractionSource() }
                val bg by animateColorAsState(
                    targetValue = if (isSelected) color.copy(alpha = if (isDark) 0.28f else 0.16f) else p.fill,
                    animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                    label = "timeline-acc-bg",
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) p.label else p.secondaryLabel,
                    animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                    label = "timeline-acc-fg",
                )
                val dotColor by animateColorAsState(
                    targetValue = if (isSelected) color else color.copy(alpha = if (isDark) 0.45f else 0.36f),
                    animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                    label = "timeline-acc-dot",
                )
                val dotScale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.85f,
                    animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                    label = "timeline-acc-dot-scale",
                )
                Row(
                    Modifier
                        .heightIn(min = 34.dp)
                        .clip(badgeShape)
                        .background(bg)
                        .abHoverHighlight(interaction, shape = badgeShape, enabled = !isSelected)
                        .abPressFeedback(interaction, pressedScale = 0.95f, pressedAlpha = 0.82f)
                        .clickable(interactionSource = interaction, indication = null, role = Role.Checkbox) {
                            haptic.select()
                            onToggleCompare(acc.id)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics {
                            selected = isSelected
                            contentDescription = "对比 ${acc.name}"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .graphicsLayer { scaleX = dotScale; scaleY = dotScale }
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        acc.name,
                        style = AbType.footnote.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = AbIcons.Check,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }

        if (timeline.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                Text("暂无可回放的资产流水历史", style = AbType.footnote, color = p.secondaryLabel)
            }
            return
        }

        val (minVal, maxVal) = remember(timeline, comparedIds) {
            var mn = 0L
            var mx = 0L
            for (pt in timeline) {
                mn = min(mn, pt.netCents)
                mx = max(mx, pt.netCents)
                for (id in comparedIds) {
                    val v = pt.accountBalances[id] ?: 0L
                    mn = min(mn, v)
                    mx = max(mx, v)
                }
            }
            if (mn == mx) mx = mn + 10_000L
            val span = (mx - mn).toDouble()
            (mn - span * 0.06) to (mx + span * 0.08)
        }

        val axisStyle = remember(p.secondaryLabel) { AbType.caption2.tabular().copy(color = p.secondaryLabel) }
        val yTickLayouts = remember(minVal, maxVal, hidden, axisStyle, textMeasurer) {
            listOf(0f, 0.5f, 1f).map { tickT ->
                val v = minVal + (maxVal - minVal) * tickT
                v to textMeasurer.measure(AnnotatedString(formatCompactYuan(v.roundToLong(), hidden)), axisStyle, softWrap = false)
            }
        }
        val xStep = when {
            timeline.size > 18 -> (timeline.size + 5) / 6
            timeline.size > 8 -> 2
            else -> 1
        }
        val xCandidateLayouts = remember(timeline, xStep, axisStyle, textMeasurer) {
            timeline.indices
                .filter { i -> i % xStep == 0 || i == timeline.lastIndex }
                .map { i -> i to textMeasurer.measure(AnnotatedString(timeline[i].label), axisStyle, softWrap = false) }
        }
        val activePt = hoverIdx?.let { timeline.getOrNull(it) }

        Box(Modifier.fillMaxWidth().height(206.dp)) {
            Spacer(
                Modifier
                    .fillMaxSize()
                    .chartPointerTrack(
                        count = timeline.size,
                        padLeftDp = 56f,
                        padRightDp = 14f,
                        onIndexHover = { idx ->
                            if (hoverIdx != idx) {
                                if (idx != null) haptic.tick()
                                hoverIdx = idx
                            }
                        },
                        onTapIndex = { idx ->
                            hoverIdx = if (hoverIdx == idx) null else idx
                            if (idx != null) haptic.tick()
                        },
                    )
                    .drawWithCache {
                        val padL = 56.dp.toPx()
                        val padR = 14.dp.toPx()
                        val padT = 16.dp.toPx()
                        val padB = 26.dp.toPx()
                        val plotW = (size.width - padL - padR).coerceAtLeast(1f)
                        val plotH = (size.height - padT - padB).coerceAtLeast(1f)
                        val n = timeline.size
                        val span = max(1.0, maxVal - minVal)

                        fun xAt(i: Int): Float =
                            if (n <= 1) padL + plotW / 2f else padL + (i.toFloat() / (n - 1)) * plotW

                        fun yAt(v: Double): Float {
                            val ratio = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                            return padT + plotH - ratio * plotH
                        }

                        val yTickDraws = yTickLayouts.map { (v, laid) ->
                            val y = yAt(v)
                            YTickDraw(
                                y = y,
                                topLeft = Offset(
                                    (padL - 8.dp.toPx() - laid.size.width).coerceAtLeast(0f),
                                    (y - laid.size.height / 2f).coerceIn(0f, size.height - laid.size.height),
                                ),
                                layout = laid,
                            )
                        }
                        val zeroY = if (minVal < 0.0 && maxVal > 0.0) yAt(0.0) else null

                        val compareSeries = buildList {
                            initializedAccounts.forEachIndexed { idx, acc ->
                                if (acc.id !in comparedIds) return@forEachIndexed
                                val color = SERIES_COMPARE_PALETTE[idx % SERIES_COMPARE_PALETTE.size]
                                val pts = timeline.mapIndexed { i, pt ->
                                    Offset(xAt(i), yAt((pt.accountBalances[acc.id] ?: 0L).toDouble()))
                                }
                                if (pts.size > 1) {
                                    add(
                                        CachedCompareSeries(
                                            color = color.copy(alpha = 0.86f),
                                            path = buildSmoothPath(pts, padT, padT + plotH),
                                            singleDot = null,
                                        ),
                                    )
                                } else if (pts.size == 1) {
                                    add(CachedCompareSeries(color = color, path = null, singleDot = pts[0]))
                                }
                            }
                        }

                        val netPts = timeline.mapIndexed { i, pt -> Offset(xAt(i), yAt(pt.netCents.toDouble())) }
                        val netPath = if (netPts.size > 1) buildSmoothPath(netPts, padT, padT + plotH) else null
                        val areaPath = if (netPath != null) {
                            val baselineY = padT + plotH
                            Path().apply {
                                addPath(netPath)
                                lineTo(netPts.last().x, baselineY)
                                lineTo(netPts.first().x, baselineY)
                                close()
                            }
                        } else null
                        val areaBrush = if (areaPath != null) {
                            Brush.verticalGradient(
                                0f to p.accent.copy(alpha = if (isDark) 0.26f else 0.16f),
                                1f to Color.Transparent,
                                startY = padT,
                                endY = padT + plotH,
                            )
                        } else null

                        val canvasW = size.width
                        val canvasH = size.height
                        val minLabelGap = 64.dp.toPx()
                        val lastX = if (n > 0) xAt(n - 1) else padL
                        var lastLblX = -999f
                        val xLabelDraws = buildList {
                            for ((i, laid) in xCandidateLayouts) {
                                val cx = xAt(i)
                                if (i < n - 1 && lastX - cx < minLabelGap) continue
                                if (cx - lastLblX >= minLabelGap || i == 0 || i == n - 1) {
                                    val drawX = (cx - laid.size.width / 2f).coerceIn(padL, canvasW - laid.size.width)
                                    add(XLabelDraw(Offset(drawX, canvasH - laid.size.height - 2.dp.toPx()), laid))
                                    lastLblX = cx
                                }
                            }
                        }

                        val clipMargin = 6.dp.toPx()
                        val gridColor = p.separator.copy(alpha = 0.55f)
                        val gridStroke = 0.8.dp.toPx()
                        val zeroColor = p.tertiaryLabel.copy(alpha = 0.6f)
                        val zeroStroke = 1.dp.toPx()
                        val compareStroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val compareDotRadius = 3.5.dp.toPx()
                        val netStroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val netDotRadius = 4.5.dp.toPx()
                        val hoverLineStroke = 1.dp.toPx()
                        val hoverHaloRadius = 9.dp.toPx()
                        val hoverRingRadius = 5.dp.toPx()
                        val hoverCoreRadius = 3.5.dp.toPx()

                        onDrawBehind {
                            yTickDraws.forEach { tick ->
                                drawLine(
                                    color = gridColor,
                                    start = Offset(padL, tick.y),
                                    end = Offset(padL + plotW, tick.y),
                                    strokeWidth = gridStroke,
                                    pathEffect = dashEffect,
                                )
                                drawText(tick.layout, topLeft = tick.topLeft)
                            }

                            if (zeroY != null) {
                                drawLine(
                                    color = zeroColor,
                                    start = Offset(padL, zeroY),
                                    end = Offset(padL + plotW, zeroY),
                                    strokeWidth = zeroStroke,
                                    pathEffect = dashEffect,
                                )
                            }

                            val revealRight = padL + plotW * revealProgress.value
                            clipRect(left = padL - clipMargin, right = revealRight + clipMargin, top = 0f, bottom = size.height) {
                                compareSeries.forEach { s ->
                                    if (s.path != null) {
                                        drawPath(path = s.path, color = s.color, style = compareStroke)
                                    } else if (s.singleDot != null) {
                                        drawCircle(color = s.color, radius = compareDotRadius, center = s.singleDot)
                                    }
                                }

                                if (netPath != null && areaPath != null && areaBrush != null) {
                                    drawPath(path = areaPath, brush = areaBrush)
                                    drawPath(path = netPath, color = p.accent, style = netStroke)
                                } else if (netPts.size == 1) {
                                    drawCircle(color = p.accent, radius = netDotRadius, center = netPts[0])
                                }
                            }

                            xLabelDraws.forEach { xLbl ->
                                drawText(xLbl.layout, topLeft = xLbl.topLeft)
                            }

                            hoverIdx?.let { idx ->
                                netPts.getOrNull(idx)?.let { center ->
                                    drawLine(
                                        color = p.separator,
                                        start = Offset(center.x, padT),
                                        end = Offset(center.x, padT + plotH),
                                        strokeWidth = hoverLineStroke,
                                    )
                                    drawCircle(color = p.accent.copy(alpha = 0.22f), radius = hoverHaloRadius, center = center)
                                    drawCircle(color = p.cardBg, radius = hoverRingRadius, center = center)
                                    drawCircle(color = p.accent, radius = hoverCoreRadius, center = center)
                                }
                            }
                        }
                    },
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = activePt != null,
                enter = fadeIn(tween(120, easing = AbEasing.EaseOut)),
                exit = fadeOut(tween(110, easing = AbEasing.EaseOut)),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                activePt?.let { pt ->
                    GlassChartTooltipPill {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Text(pt.label, style = AbType.caption2.copy(fontWeight = FontWeight.SemiBold).tabular(), color = p.label)
                            Text("净资产 ${formatOverviewMoney(pt.netCents, hidden)}", style = AbType.caption2.tabular(), color = p.accent)
                            Text("资产 ${formatOverviewMoney(pt.assetsCents, hidden)}", style = AbType.caption2.tabular(), color = p.secondaryLabel)
                            if (pt.debtsCents > 0L) {
                                Text("负债 ${formatOverviewMoney(pt.debtsCents, hidden)}", style = AbType.caption2.tabular(), color = p.expense)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlassChartTooltipPill(content: @Composable () -> Unit) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val glass = LocalLiquidGlassEnabled.current
    val shape = RoundedCornerShape(AbRadius.capsule)
    Box(
        Modifier
            .shadow(if (glass) 10.dp else 4.dp, shape = shape, clip = false, ambientColor = p.glassShadow, spotColor = p.glassShadow)
            .clip(shape)
            .background((if (isDark) p.elevatedBg else p.cardBg).copy(alpha = if (glass) 0.90f else 0.98f))
            .border(
                width = 0.75.dp,
                brush = if (glass) liquidSpecularRimBrush(isDark, alphaScale = 0.85f)
                else Brush.linearGradient(listOf(p.separator, p.separator)),
                shape = shape,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        content()
    }
}

@Composable
private fun LegendLineSample(colorProvider: () -> Color, dashed: Boolean, label: String) {
    val p = LocalAbPalette.current
    val density = LocalDensity.current
    val dashEffect = remember(density, dashed) {
        if (dashed) with(density) { PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())) } else null
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Canvas(Modifier.width(16.dp).height(4.dp)) {
            drawLine(
                color = colorProvider(),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = dashEffect,
            )
        }
        Text(label, style = AbType.caption2, color = p.secondaryLabel)
    }
}

@Composable
private fun LegendSwatchSample(color: Color, label: String) {
    val p = LocalAbPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.5.dp)).background(color))
        Text(label, style = AbType.caption2, color = p.secondaryLabel)
    }
}

private fun buildSmoothPath(
    points: List<Offset>,
    minYBound: Float,
    maxYBound: Float,
): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 1) return path
    for (i in 0 until points.lastIndex) {
        val p0 = points[(i - 1).coerceAtLeast(0)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[(i + 2).coerceAtMost(points.lastIndex)]
        val c1x = p1.x + (p2.x - p0.x) / 6f
        val c1y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(minYBound, maxYBound)
        val c2x = p2.x - (p3.x - p1.x) / 6f
        val c2y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(minYBound, maxYBound)
        path.cubicTo(c1x, c1y, c2x, c2y, p2.x, p2.y)
    }
    return path
}

@Composable
internal fun Modifier.chartPointerTrack(
    count: Int,
    padLeftDp: Float,
    padRightDp: Float,
    useSlots: Boolean = false,
    onIndexHover: (Int?) -> Unit,
    onTapIndex: (Int?) -> Unit,
): Modifier {
    val density = LocalDensity.current
    fun resolveIndex(xPx: Float, widthPx: Float): Int? {
        if (count <= 0) return null
        val padL = with(density) { padLeftDp.dp.toPx() }
        val padR = with(density) { padRightDp.dp.toPx() }
        val plotW = (widthPx - padL - padR).coerceAtLeast(1f)
        if (xPx < padL - 12f || xPx > widthPx) return null
        val norm = ((xPx - padL) / plotW).coerceIn(0f, 1f)
        return if (useSlots) {
            (norm * count).toInt().coerceIn(0, count - 1)
        } else {
            if (count == 1) 0 else (norm * (count - 1)).roundToInt().coerceIn(0, count - 1)
        }
    }

    return this
        .pointerInput(count, padLeftDp, padRightDp, useSlots) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    when (event.type) {
                        PointerEventType.Move, PointerEventType.Enter -> {
                            val change = event.changes.firstOrNull()
                            if (change != null && !change.pressed) {
                                onIndexHover(resolveIndex(change.position.x, size.width.toFloat()))
                            }
                        }
                        PointerEventType.Exit -> onIndexHover(null)
                    }
                }
            }
        }
        .pointerInput(count, padLeftDp, padRightDp, useSlots) {
            detectHorizontalDragGestures(
                onDragStart = { offset -> onIndexHover(resolveIndex(offset.x, size.width.toFloat())) },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    onIndexHover(resolveIndex(change.position.x, size.width.toFloat()))
                },
            )
        }
        .pointerInput(count, padLeftDp, padRightDp, useSlots) {
            detectTapGestures { offset ->
                onTapIndex(resolveIndex(offset.x, size.width.toFloat()))
            }
        }
}
