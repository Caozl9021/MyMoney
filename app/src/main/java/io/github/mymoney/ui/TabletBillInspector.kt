package io.github.mymoney.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mymoney.data.BillEntity
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbSpring
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalAbWindowLayout
import io.github.mymoney.ui.design.LocalInModalSurface
import io.github.mymoney.ui.design.LocalLiquidGlassClaritySpec
import io.github.mymoney.ui.design.LocalLiquidGlassEnabled
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.LocalReduceTransparency
import io.github.mymoney.ui.design.LocalTabletShortcutSignals
import io.github.mymoney.ui.design.glassBlurRadiusDp
import io.github.mymoney.ui.design.glassSurfaceAlpha
import io.github.mymoney.ui.design.liquidSpecularRimBrush
import io.github.mymoney.ui.design.rememberAbHaptic
import kotlinx.coroutines.launch

internal data class RootBillEditorHost(
    val editBill: (BillEntity) -> Unit,
    val newBill: () -> Unit,
)

internal val LocalRootBillEditorHost = compositionLocalOf<RootBillEditorHost?> { null }

/**
 * 平板双栏/宽屏右侧悬浮液态玻璃账单检视器（`400.dp`）。
 *
 * - 非模态驻留右侧，左侧列表仍可直接点击切换账单（内置跨账单轻过渡动效）；
 * - 支持右滑手势弹性关闭（速度/位移阈值），并接入系统返回拦截；
 * - API 31+ 采样同级主画布 [backdrop] 做实时高斯模糊与镜面高光描边。
 */
@Composable
internal fun TabletBillInspectorHost(
    billId: Long?,
    backdrop: GraphicsLayer?,
    backdropOrigin: Offset,
    onDismiss: () -> Unit,
    onRequestEdit: (BillEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val effectiveGlass = LocalLiquidGlassEnabled.current && !LocalReduceTransparency.current
    val clarity = LocalLiquidGlassClaritySpec.current.sheet
    val density = LocalDensity.current.density
    val haptic = rememberAbHaptic()
    val scope = rememberCoroutineScope()

    var retainedBillId by remember { mutableStateOf(billId) }
    if (billId != null) retainedBillId = billId

    val dragOffsetPx = remember { Animatable(0f) }
    val windowLayout = LocalAbWindowLayout.current
    val targetPanelWidth = minOf(400.dp, (windowLayout.widthDp.dp - 32.dp).coerceAtLeast(280.dp))
    val defaultPanelWidthPx = with(LocalDensity.current) { targetPanelWidth.toPx() }
    var panelWidthPx by remember { mutableFloatStateOf(defaultPanelWidthPx) }
    LaunchedEffect(billId) {
        dragOffsetPx.snapTo(0f)
    }

    val shortcuts = LocalTabletShortcutSignals.current
    var handledEscapeSeq by remember { mutableIntStateOf(shortcuts.escapeSeq) }
    LaunchedEffect(shortcuts.escapeSeq) {
        if (shortcuts.escapeSeq != handledEscapeSeq) {
            handledEscapeSeq = shortcuts.escapeSeq
            if (shortcuts.escapeSeq > 0 && billId != null) {
                onDismiss()
            }
        }
    }

    ActiveBackHandler(enabled = billId != null) { onDismiss() }

    AnimatedVisibility(
        visible = billId != null,
        enter = if (reduceMotion) {
            fadeIn(tween(120, easing = AbEasing.EaseOut))
        } else {
            slideInHorizontally(animationSpec = AbSpring.navigationOffset(false)) { width ->
                width + width / 8
            } + fadeIn(tween(150, easing = AbEasing.EaseOut))
        },
        exit = if (reduceMotion) {
            fadeOut(tween(100, easing = AbEasing.EaseOut))
        } else {
            slideOutHorizontally(animationSpec = AbSpring.navigationOffset(false)) { width ->
                width + width / 8
            } + fadeOut(tween(120, easing = AbEasing.EaseOut))
        },
        modifier = modifier,
    ) {
        val currentId = retainedBillId ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(26.dp)
        var panelTopLeft by remember { mutableStateOf(Offset.Zero) }
        val useBackdrop = effectiveGlass && Build.VERSION.SDK_INT >= 31 && backdrop != null

        val surfaceColor = if (effectiveGlass) {
            (if (isDark) p.elevatedBg else p.cardBg).copy(
                alpha = glassSurfaceAlpha(
                    baseLight = if (backdrop != null) 0.72f else 0.90f,
                    baseDark = if (backdrop != null) 0.70f else 0.86f,
                    isDark = isDark,
                    clarity = clarity,
                ),
            )
        } else {
            p.cardBg
        }

        Box(
            Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 12.dp, end = 16.dp)
                .width(targetPanelWidth)
                .fillMaxHeight()
                .semantics { paneTitle = "账单详情检视器" }
                .graphicsLayer {
                    translationX = dragOffsetPx.value
                }
                .onSizeChanged { size ->
                    if (size.width > 0) panelWidthPx = size.width.toFloat()
                }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) panelTopLeft = coords.boundsInRoot().topLeft
                }
                .pointerInput(currentId) {
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { velocityTracker.resetTracking() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val next = (dragOffsetPx.value + dragAmount).coerceAtLeast(0f)
                            scope.launch { dragOffsetPx.snapTo(next) }
                        },
                        onDragEnd = {
                            val vx = velocityTracker.calculateVelocity().x
                            val shouldDismiss = dragOffsetPx.value > panelWidthPx * 0.28f || vx > 650f
                            if (shouldDismiss) {
                                haptic.tick()
                                onDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetPx.animateTo(
                                        0f,
                                        if (reduceMotion) tween(100, easing = AbEasing.EaseOut)
                                        else spring(dampingRatio = 0.82f, stiffness = 420f),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetPx.animateTo(
                                    0f,
                                    if (reduceMotion) tween(100, easing = AbEasing.EaseOut)
                                    else spring(dampingRatio = 0.82f, stiffness = 420f),
                                )
                            }
                        },
                    )
                }
                .shadow(
                    elevation = if (effectiveGlass) 22.dp else 8.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = p.glassShadow,
                    spotColor = p.glassShadow,
                )
                .clip(shape),
        ) {
            if (useBackdrop) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val blurPx = glassBlurRadiusDp(clarity, baseDp = 16f, minDp = 8f, maxDp = 24f) * density
                            renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                        }
                        .drawWithContent {
                            translate(
                                left = -(panelTopLeft.x - backdropOrigin.x),
                                top = -(panelTopLeft.y - backdropOrigin.y),
                            ) {
                                drawLayer(backdrop!!)
                            }
                        },
                )
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .background(surfaceColor)
                    .drawBehind {
                        drawRect(
                            Brush.verticalGradient(
                                0f to if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.36f),
                                0.24f to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                        )
                    }
                    .border(
                        width = if (effectiveGlass) 0.9.dp else 0.5.dp,
                        brush = if (effectiveGlass) liquidSpecularRimBrush(isDark = isDark)
                        else Brush.linearGradient(listOf(p.separator, p.separator)),
                        shape = shape,
                    ),
            ) {
                CompositionLocalProvider(LocalInModalSurface provides true) {
                    AnimatedContent(
                        targetState = currentId,
                        transitionSpec = {
                            val ease = AbEasing.EaseOut
                            if (reduceMotion) {
                                fadeIn(tween(110, easing = ease)) togetherWith fadeOut(tween(90, easing = ease))
                            } else {
                                (fadeIn(tween(150, easing = ease)) + slideInHorizontally(tween(170, easing = ease)) { it / 16 }) togetherWith
                                    (fadeOut(tween(110, easing = ease)) + slideOutHorizontally(tween(130, easing = ease)) { -it / 24 })
                            }
                        },
                        label = "inspector-bill-switch",
                        modifier = Modifier.fillMaxSize(),
                    ) { targetId ->
                        BillActionsHost(
                            billId = targetId,
                            onClose = onDismiss,
                            inspectorMode = true,
                            onRequestEdit = onRequestEdit,
                        )
                    }
                }
            }
        }
    }
}
