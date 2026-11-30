package io.github.mymoney.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.mymoney.data.AmountBucketItem
import io.github.mymoney.data.CalendarHeatmapData
import io.github.mymoney.data.CalendarHeatmapDay
import io.github.mymoney.data.WeekdayHourCell
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbRadius
import io.github.mymoney.ui.design.AbSpacing
import io.github.mymoney.ui.design.AbType
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.Segmented
import io.github.mymoney.ui.design.formatAmount
import io.github.mymoney.ui.design.rememberAbHaptic
import io.github.mymoney.ui.design.tabular
import java.time.LocalDate
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToLong

private val WD_LABELS_SHORT = listOf("一", "", "三", "", "五", "", "日")
private val WD_LABELS_FULL = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val HOUR_SLOTS_LABEL = listOf("00–03", "03–06", "06–09", "09–12", "12–15", "15–18", "18–21", "21–24")

private fun formatAnalyticsMoney(cents: Long, hidden: Boolean): String =
    if (hidden) "••••" else formatAmount(cents)

@Composable
internal fun TabletCalendarHeatmapChart(
    heatmap: CalendarHeatmapData,
    hidden: Boolean,
    onSelectDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current

    val tierColors = remember(p.accent, isDark) {
        listOf(
            if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f),
            p.accent.copy(alpha = if (isDark) 0.24f else 0.20f),
            p.accent.copy(alpha = if (isDark) 0.44f else 0.42f),
            p.accent.copy(alpha = if (isDark) 0.68f else 0.68f),
            p.accent,
        )
    }

    val columns: List<List<CalendarHeatmapDay?>> = remember(heatmap.days) {
        if (heatmap.days.isEmpty()) emptyList()
        else {
            val padBefore = heatmap.days.first().weekday.coerceIn(0, 6)
            (List<CalendarHeatmapDay?>(padBefore) { null } + heatmap.days).chunked(7)
        }
    }
    val monthMarkers = remember(columns) {
        val list = ArrayList<Pair<Int, String>>()
        var lastYm = -1
        var lastMarkerCol = -10
        columns.forEachIndexed { colIdx, col ->
            val firstDay = col.firstOrNull { it != null } ?: return@forEachIndexed
            val ym = firstDay.date.year * 12 + firstDay.date.monthValue
            if (ym != lastYm) {
                lastYm = ym
                if (colIdx - lastMarkerCol >= 2) {
                    list.add(colIdx to "${firstDay.date.monthValue}月")
                    lastMarkerCol = colIdx
                }
            }
        }
        list
    }

    var activeDay by remember(heatmap) { mutableStateOf<CalendarHeatmapDay?>(null) }
    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(heatmap, reduceMotion) {
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(340, easing = AbEasing.EaseOut))
        }
    }

    if (columns.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth().height(150.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("暂无日历消费数据", style = AbType.footnote, color = p.secondaryLabel)
        }
        return
    }

    val axisStyle = remember(p.secondaryLabel) { AbType.caption2.tabular().copy(color = p.secondaryLabel) }
    val weekdayLayouts = remember(axisStyle, textMeasurer) {
        WD_LABELS_SHORT.mapIndexedNotNull { rowIdx, lbl ->
            if (lbl.isEmpty()) null else rowIdx to textMeasurer.measure(AnnotatedString(lbl), axisStyle, softWrap = false)
        }
    }
    val monthMarkerLayouts = remember(monthMarkers, axisStyle, textMeasurer) {
        monthMarkers.map { (colIdx, label) ->
            colIdx to textMeasurer.measure(AnnotatedString(label), axisStyle, softWrap = false)
        }
    }
    val scrollState = rememberScrollState()
    LaunchedEffect(columns.size) {
        if (scrollState.maxValue > 0) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
            Row(
                Modifier.fillMaxWidth().height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("低", style = AbType.caption2, color = p.secondaryLabel)
                tierColors.forEach { fill ->
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(fill),
                    )
                }
                Text("高", style = AbType.caption2, color = p.secondaryLabel)
            }

            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
            ) {
                val colCount = columns.size.coerceAtLeast(1)
                val padLeftDp = 22f
                val padRightDp = 6f
                val padTopDp = 18f
                val padBottomDp = 4f
                val stepDp = ((maxWidth.value - padLeftDp - padRightDp) / colCount.toFloat())
                    .coerceIn(13.5f, 18.5f)
                val gapDp = (stepDp * 0.22f).coerceIn(2.5f, 3.5f)
                val cellDp = (stepDp - gapDp).coerceAtLeast(9f)
                val canvasWidthDp = (padLeftDp + colCount * stepDp + padRightDp).dp
                val canvasHeightDp = (padTopDp + 7f * stepDp + padBottomDp).dp

                fun hitDay(pos: Offset): CalendarHeatmapDay? {
                    val padL = with(density) { padLeftDp.dp.toPx() }
                    val padT = with(density) { padTopDp.dp.toPx() }
                    val step = with(density) { stepDp.dp.toPx() }
                    val col = ((pos.x - padL) / step).toInt()
                    val row = ((pos.y - padT) / step).toInt()
                    if (col !in columns.indices || row !in 0..6) return null
                    return columns[col].getOrNull(row)
                }

                Canvas(
                    Modifier
                        .width(canvasWidthDp)
                        .height(canvasHeightDp)
                        .semantics { contentDescription = "52 周消费日历热力图" }
                        .pointerInput(columns) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    when (event.type) {
                                        PointerEventType.Enter, PointerEventType.Move -> {
                                            val ch = event.changes.firstOrNull()
                                            if (ch != null && !ch.pressed) {
                                                val hit = hitDay(ch.position)
                                                if (hit != activeDay) {
                                                    if (hit != null) haptic.tick()
                                                    activeDay = hit
                                                }
                                            }
                                        }
                                        PointerEventType.Exit -> activeDay = null
                                    }
                                }
                            }
                        }
                        .pointerInput(columns) {
                            detectTapGestures { offset ->
                                val hit = hitDay(offset) ?: return@detectTapGestures
                                if (activeDay?.date == hit.date && hit.count > 0) {
                                    haptic.select()
                                    onSelectDay(hit.date)
                                } else {
                                    haptic.tick()
                                    activeDay = hit
                                }
                            }
                        },
                ) {
                    val padL = padLeftDp.dp.toPx()
                    val padT = padTopDp.dp.toPx()
                    val step = stepDp.dp.toPx()
                    val cellPx = cellDp.dp.toPx()
                    val corner = CornerRadius(2.8.dp.toPx(), 2.8.dp.toPx())
                    val revealT = reveal.value

                    weekdayLayouts.forEach { (rowIdx, laid) ->
                        drawText(
                            laid,
                            topLeft = Offset(0f, padT + rowIdx * step + (cellPx - laid.size.height) / 2f),
                        )
                    }

                    monthMarkerLayouts.forEach { (colIdx, laid) ->
                        drawText(
                            laid,
                            topLeft = Offset(padL + colIdx * step, 0f),
                        )
                    }

                    columns.forEachIndexed { colIdx, col ->
                        col.forEachIndexed { rowIdx, cell ->
                            if (cell == null) return@forEachIndexed
                            val x = padL + colIdx * step
                            val y = padT + rowIdx * step
                            val baseColor = tierColors[cell.tier.coerceIn(0, 4)]
                            val drawColor = if (cell.tier == 0) baseColor else baseColor.copy(alpha = baseColor.alpha * revealT)
                            drawRoundRect(
                                color = drawColor,
                                topLeft = Offset(x, y),
                                size = Size(cellPx, cellPx),
                                cornerRadius = corner,
                            )
                            val isSelected = activeDay?.date == cell.date
                            if (isSelected) {
                                drawRoundRect(
                                    color = p.accent,
                                    topLeft = Offset(x, y),
                                    size = Size(cellPx, cellPx),
                                    cornerRadius = corner,
                                    style = Stroke(width = 1.4.dp.toPx()),
                                )
                                val innerInset = 1.dp.toPx()
                                val innerSize = (cellPx - innerInset * 2f).coerceAtLeast(1f)
                                drawRoundRect(
                                    color = Color.White.copy(alpha = if (isDark) 0.24f else 0.45f),
                                    topLeft = Offset(x + innerInset, y + innerInset),
                                    size = Size(innerSize, innerSize),
                                    cornerRadius = CornerRadius((corner.x - innerInset).coerceAtLeast(1f)),
                                    style = Stroke(width = 0.75.dp.toPx()),
                                )
                            } else if (cell.inRange) {
                                drawRoundRect(
                                    color = p.secondaryLabel.copy(alpha = if (isDark) 0.40f else 0.30f),
                                    topLeft = Offset(x, y),
                                    size = Size(cellPx, cellPx),
                                    cornerRadius = corner,
                                    style = Stroke(width = 0.75.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = activeDay != null,
            enter = fadeIn(tween(110, easing = AbEasing.EaseOut)),
            exit = fadeOut(tween(100, easing = AbEasing.EaseOut)),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            activeDay?.let { day ->
                GlassChartTooltipPill {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Text(day.date.toString(), style = AbType.caption2.copy(fontWeight = FontWeight.SemiBold).tabular(), color = p.label)
                        Text(formatAnalyticsMoney(day.cents, hidden), style = AbType.caption2.tabular(), color = p.expense)
                        Text("${day.count}笔", style = AbType.caption2.tabular(), color = p.secondaryLabel)
                        if (day.topCategories.isNotEmpty()) {
                            Text(
                                day.topCategories.joinToString(" · ") { it.name },
                                style = AbType.caption2,
                                color = p.secondaryLabel,
                            )
                        }
                        if (day.count > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AbRadius.chip))
                                    .clickable {
                                        haptic.select()
                                        onSelectDay(day.date)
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

@Composable
internal fun TabletWeekdayHourMatrixChart(
    cells: List<WeekdayHourCell>,
    hidden: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current

    var hovered by remember(cells) { mutableStateOf<WeekdayHourCell?>(null) }
    val peakCell = remember(cells) { cells.maxByOrNull { it.cents }?.takeIf { it.cents > 0L } }
    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(cells, reduceMotion) {
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(340, easing = AbEasing.EaseOut))
        }
    }

    val cellLookup = remember(cells) {
        cells.associateBy { it.weekday to it.slot }
    }
    val axisStyle = remember(p.secondaryLabel) { AbType.caption2.tabular().copy(color = p.secondaryLabel) }
    val hourSlotLayouts = remember(axisStyle, textMeasurer) {
        HOUR_SLOTS_LABEL.map { slotLabel ->
            textMeasurer.measure(AnnotatedString(slotLabel), axisStyle, softWrap = false)
        }
    }
    val weekdayFullLayouts = remember(axisStyle, textMeasurer) {
        WD_LABELS_FULL.map { wdLabel ->
            textMeasurer.measure(AnnotatedString(wdLabel), axisStyle, softWrap = false)
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
            Row(
                Modifier.fillMaxWidth().height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val hint = if (peakCell != null) {
                    "峰值：${peakCell.weekdayLabel} ${peakCell.slotLabel} · ${formatAnalyticsMoney(peakCell.cents, hidden)}"
                } else {
                    "颜色深度按消费金额强度归一"
                }
                Text(hint, style = AbType.caption2.tabular(), color = p.secondaryLabel)
            }

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .semantics { contentDescription = "星期与消费时段分布矩阵" }
                    .pointerInput(cellLookup) {
                        val padL = with(density) { 36.dp.toPx() }
                        val padT = with(density) { 22.dp.toPx() }
                        val gap = with(density) { 5.dp.toPx() }
                        fun hit(pos: Offset): WeekdayHourCell? {
                            val cellW = ((size.width - padL - 7f * gap) / 8f).coerceAtLeast(1f)
                            val cellH = ((size.height - padT - 6f * gap) / 7f).coerceAtLeast(1f)
                            val s = ((pos.x - padL) / (cellW + gap)).toInt()
                            val w = ((pos.y - padT) / (cellH + gap)).toInt()
                            if (w !in 0..6 || s !in 0..7) return null
                            return cellLookup[w to s]
                        }
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Enter, PointerEventType.Move -> {
                                        val ch = event.changes.firstOrNull()
                                        if (ch != null && !ch.pressed) {
                                            val h = hit(ch.position)
                                            if (h != hovered) {
                                                if (h != null) haptic.tick()
                                                hovered = h
                                            }
                                        }
                                    }
                                    PointerEventType.Exit -> hovered = null
                                }
                            }
                        }
                    }
                    .pointerInput(cellLookup) {
                        val padL = with(density) { 36.dp.toPx() }
                        val padT = with(density) { 22.dp.toPx() }
                        val gap = with(density) { 5.dp.toPx() }
                        detectTapGestures { pos ->
                            val cellW = ((size.width - padL - 7f * gap) / 8f).coerceAtLeast(1f)
                            val cellH = ((size.height - padT - 6f * gap) / 7f).coerceAtLeast(1f)
                            val s = ((pos.x - padL) / (cellW + gap)).toInt()
                            val w = ((pos.y - padT) / (cellH + gap)).toInt()
                            val hit = if (w in 0..6 && s in 0..7) cellLookup[w to s] else null
                            if (hit != null) {
                                haptic.tick()
                                hovered = if (hovered == hit) null else hit
                            }
                        }
                    },
            ) {
                val padL = 36.dp.toPx()
                val padT = 22.dp.toPx()
                val gap = 5.dp.toPx()
                val cellW = ((size.width - padL - 7f * gap) / 8f).coerceAtLeast(4f)
                val cellH = ((size.height - padT - 6f * gap) / 7f).coerceAtLeast(4f)
                val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                val revealT = reveal.value

                hourSlotLayouts.forEachIndexed { sIdx, laid ->
                    val cx = padL + sIdx * (cellW + gap) + (cellW - laid.size.width) / 2f
                    drawText(laid, topLeft = Offset(cx.coerceAtLeast(padL), 0f))
                }

                weekdayFullLayouts.forEachIndexed { wIdx, laid ->
                    val cy = padT + wIdx * (cellH + gap) + (cellH - laid.size.height) / 2f
                    drawText(laid, topLeft = Offset((padL - 8.dp.toPx() - laid.size.width).coerceAtLeast(0f), cy))
                }

                val emptyColor = if (isDark) Color.White.copy(alpha = 0.06f) else p.fill
                for (w in 0..6) {
                    for (s in 0..7) {
                        val cell = cellLookup[w to s]
                        val x = padL + s * (cellW + gap)
                        val y = padT + w * (cellH + gap)
                        val cents = cell?.cents ?: 0L
                        val intensity = cell?.intensity ?: 0.0
                        val fillColor = if (cents <= 0L) {
                            emptyColor
                        } else {
                            val alpha = (0.20f + intensity.toFloat() * 0.80f).coerceIn(0.20f, 1f) * revealT
                            p.accent.copy(alpha = alpha)
                        }
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(x, y),
                            size = Size(cellW, cellH),
                            cornerRadius = corner,
                        )
                        if (hovered != null && hovered?.weekday == w && hovered?.slot == s) {
                            drawRoundRect(
                                color = p.accent,
                                topLeft = Offset(x, y),
                                size = Size(cellW, cellH),
                                cornerRadius = corner,
                                style = Stroke(width = 1.4.dp.toPx()),
                            )
                            val innerInset = 1.dp.toPx()
                            val innerW = (cellW - innerInset * 2f).coerceAtLeast(1f)
                            val innerH = (cellH - innerInset * 2f).coerceAtLeast(1f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = if (isDark) 0.24f else 0.45f),
                                topLeft = Offset(x + innerInset, y + innerInset),
                                size = Size(innerW, innerH),
                                cornerRadius = CornerRadius((corner.x - innerInset).coerceAtLeast(1f)),
                                style = Stroke(width = 0.75.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = hovered != null,
            enter = fadeIn(tween(110, easing = AbEasing.EaseOut)),
            exit = fadeOut(tween(100, easing = AbEasing.EaseOut)),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            hovered?.let { cell ->
                GlassChartTooltipPill {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Text("${cell.weekdayLabel} ${cell.slotLabel}", style = AbType.caption2.copy(fontWeight = FontWeight.SemiBold).tabular(), color = p.label)
                        Text(formatAnalyticsMoney(cell.cents, hidden), style = AbType.caption2.tabular(), color = p.accent)
                        Text("${cell.count}笔", style = AbType.caption2.tabular(), color = p.secondaryLabel)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TabletAmountHistogramChart(
    buckets: List<AmountBucketItem>,
    hidden: Boolean,
    onSelectBucket: (AmountBucketItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalAbPalette.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    val dashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) }
    }

    var mode by remember { mutableIntStateOf(0) } // 0 = 按笔数, 1 = 按金额
    var hoverIdx by remember(buckets, mode) { mutableStateOf<Int?>(null) }
    val growth = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(buckets, mode, reduceMotion) {
        if (reduceMotion) {
            growth.snapTo(1f)
        } else {
            growth.snapTo(0f)
            growth.animateTo(1f, tween(360, easing = AbEasing.EaseOut))
        }
    }

    if (buckets.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(246.dp), contentAlignment = Alignment.Center) {
            Text("当前周期暂无消费记录", style = AbType.footnote, color = p.secondaryLabel)
        }
        return
    }

    val vals = remember(buckets, mode) {
        buckets.map { b -> if (mode == 0) b.count.toLong() else b.cents }
    }
    val maxVal = remember(vals) { max(1.0, (vals.maxOrNull() ?: 1L).toDouble() * 1.15) }
    val axisStyle = remember(p.secondaryLabel) { AbType.caption2.tabular().copy(color = p.secondaryLabel) }
    val yTickLayouts = remember(maxVal, mode, hidden, axisStyle, textMeasurer) {
        listOf(0f, 0.5f, 1f).map { tick ->
            val tickVal = (maxVal * tick).roundToLong()
            val lbl = if (mode == 0) {
                tickVal.toString()
            } else {
                formatCompactYuan(tickVal, hidden)
            }
            tick to textMeasurer.measure(AnnotatedString(lbl), axisStyle, softWrap = false)
        }
    }
    val xBucketLayouts = remember(buckets, axisStyle, textMeasurer) {
        buckets.map { b -> textMeasurer.measure(AnnotatedString(b.label), axisStyle, softWrap = false) }
    }
    val activeBucket = hoverIdx?.let { buckets.getOrNull(it) }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
            Row(
                Modifier.fillMaxWidth().height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Segmented(
                    options = listOf("按笔数", "按金额"),
                    selected = mode,
                    onSelect = { mode = it },
                    compact = true,
                    modifier = Modifier.width(136.dp),
                )
            }

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .semantics { contentDescription = "单笔消费金额分布直方图" }
                    .chartPointerTrack(
                        count = buckets.size,
                        padLeftDp = 46f,
                        padRightDp = 12f,
                        useSlots = true,
                        onIndexHover = { idx ->
                            if (hoverIdx != idx) {
                                if (idx != null) haptic.tick()
                                hoverIdx = idx
                            }
                        },
                        onTapIndex = { idx ->
                            val prev = hoverIdx
                            hoverIdx = idx
                            if (idx != null && prev == idx) {
                                val chosen = buckets.getOrNull(idx)
                                if (chosen != null && chosen.count > 0) {
                                    haptic.select()
                                    onSelectBucket(chosen)
                                }
                            } else if (idx != null) {
                                haptic.tick()
                            }
                        },
                    ),
            ) {
                val padL = 46.dp.toPx()
                val padR = 12.dp.toPx()
                val padT = 14.dp.toPx()
                val padB = 26.dp.toPx()
                val plotW = (size.width - padL - padR).coerceAtLeast(1f)
                val plotH = (size.height - padT - padB).coerceAtLeast(1f)

                yTickLayouts.forEach { (tick, laid) ->
                    val y = padT + plotH - tick * plotH
                    drawLine(
                        color = p.separator.copy(alpha = 0.55f),
                        start = Offset(padL, y),
                        end = Offset(padL + plotW, y),
                        strokeWidth = 0.8.dp.toPx(),
                        pathEffect = dashEffect,
                    )
                    drawText(
                        laid,
                        topLeft = Offset(
                            (padL - 8.dp.toPx() - laid.size.width).coerceAtLeast(0f),
                            (y - laid.size.height / 2f).coerceIn(0f, size.height - laid.size.height),
                        ),
                    )
                }

                val slotW = plotW / buckets.size.coerceAtLeast(1)
                val barW = minOf(34.dp.toPx(), slotW * 0.56f)
                val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                val g = growth.value

                buckets.forEachIndexed { idx, _ ->
                    val value = vals[idx].toDouble()
                    val rawH = ((value / maxVal).toFloat() * plotH).coerceIn(0f, plotH) * g
                    val cx = padL + slotW * idx + slotW / 2f
                    val isHov = hoverIdx == idx
                    if (rawH > 0.5f) {
                        val h = max(rawH, 3.dp.toPx())
                        drawRoundRect(
                            color = p.accent.copy(alpha = if (isHov) 1f else 0.78f),
                            topLeft = Offset(cx - barW / 2f, padT + plotH - h),
                            size = Size(barW, h),
                            cornerRadius = corner,
                        )
                    }
                    val laid = xBucketLayouts[idx]
                    drawText(
                        laid,
                        topLeft = Offset(
                            (cx - laid.size.width / 2f).coerceIn(padL, size.width - laid.size.width),
                            size.height - laid.size.height - 2.dp.toPx(),
                        ),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = activeBucket != null,
            enter = fadeIn(tween(110, easing = AbEasing.EaseOut)),
            exit = fadeOut(tween(100, easing = AbEasing.EaseOut)),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            activeBucket?.let { b ->
                GlassChartTooltipPill {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        Text(b.label, style = AbType.caption2.copy(fontWeight = FontWeight.SemiBold), color = p.label)
                        Text("${b.count}笔", style = AbType.caption2.tabular(), color = p.accent)
                        Text(formatAnalyticsMoney(b.cents, hidden), style = AbType.caption2.tabular(), color = p.secondaryLabel)
                        if (b.count > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AbRadius.chip))
                                    .clickable {
                                        haptic.select()
                                        onSelectBucket(b)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    "筛选",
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
