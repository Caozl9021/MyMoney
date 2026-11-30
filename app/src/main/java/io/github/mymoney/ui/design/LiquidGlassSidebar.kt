package io.github.mymoney.ui.design

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mymoney.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 平板横屏悬浮液态玻璃导航（小米相册风格双形态无缝变形）：
 *
 * - 侧边栏态（`morphProgress = 0f`）：左侧 `212.dp` 悬浮玻璃面板，含左上角收起到顶栏按钮、
 *   品牌标题、`PrimaryButton` 同款镜面高光玻璃 `+ 记一笔` CTA 与垂直弹簧胶囊列表；
 * - 顶部悬浮胶囊态（`morphProgress = 1f`）：居中悬浮玻璃药丸，最左 `[|]` 展开回侧边栏，
 *   右侧横向弹簧胶囊切换各主页面；
 * - 双形态共用同一采样背景 [backdrop]，通过对称物理弹簧位移 + 缩放 + 透明交叉过渡，且不可见态不拦截点击。
 */
@Composable
internal fun LiquidGlassSidebar(
    items: List<TabItem>,
    selected: Int,
    dockedTop: Boolean,
    morphProgress: Float,
    onToggleMode: () -> Unit,
    onSelect: (Int) -> Unit,
    onAddBill: () -> Unit,
    backdrop: GraphicsLayer?,
    backdropOrigin: Offset,
    modifier: Modifier = Modifier,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val effectiveGlass = LocalLiquidGlassEnabled.current && !LocalReduceTransparency.current
    val clarity = LocalLiquidGlassClaritySpec.current.dock
    val densityState = LocalDensity.current
    val density = densityState.density
    val fontScale = densityState.fontScale
    val haptic = rememberAbHaptic()

    val m = morphProgress.coerceIn(0f, 1f)
    val useBackdrop = effectiveGlass && Build.VERSION.SDK_INT >= 31 && backdrop != null
    val sidebarBlurDp = remember(clarity) { glassBlurRadiusDp(clarity, baseDp = 5.5f, minDp = 2.0f, maxDp = 12.0f) }
    val capsuleBlurDp = remember(clarity) { glassBlurRadiusDp(clarity, baseDp = 4.5f, minDp = 1.8f, maxDp = 11.0f) }

    val sidebarTintColor = if (effectiveGlass) {
        (if (isDark) p.elevatedBg else Color.White).copy(
            alpha = glassSurfaceAlpha(
                baseLight = if (backdrop != null) 0.56f else 0.88f,
                baseDark = if (backdrop != null) 0.38f else 0.84f,
                isDark = isDark,
                clarity = clarity,
            ),
        )
    } else {
        p.cardBg
    }
    val capsuleTintColor = if (effectiveGlass) {
        (if (isDark) p.cardBg else Color.White).copy(
            alpha = glassSurfaceAlpha(
                baseLight = if (backdrop != null) 0.32f else 0.84f,
                baseDark = if (backdrop != null) 0.44f else 0.80f,
                isDark = isDark,
                clarity = clarity,
            ),
        )
    } else {
        p.cardBg
    }

    Box(modifier = modifier) {
        // 1) 左侧悬浮侧边栏态
        if (m < 0.995f) {
            val sidebarPhase = if (reduceMotion) (1f - m).coerceIn(0f, 1f) else (1f - m * 1.45f).coerceIn(0f, 1f)
            val sidebarShape = RoundedCornerShape(26.dp)
            var panelTopLeft by remember { mutableStateOf(Offset.Zero) }
            // 未受 graphicsLayer 形变影响的布局原点：玻璃采样必须以它为基准再做逆变换，否则形变期间会采到错位的主体页残影。
            var panelLayoutTopLeft by remember { mutableStateOf(Offset.Zero) }
            val sidebarBgLayer = rememberGraphicsLayer()
            val sidebarBgRecorded = remember { booleanArrayOf(false) }
            val sidebarLens = remember { Animatable(0f) }
            val canSidebarLens = effectiveGlass && !reduceMotion && Build.VERSION.SDK_INT >= 33 && m <= 0.01f

            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, top = 8.dp, bottom = 12.dp)
                    .width(212.dp)
                    .fillMaxHeight()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) panelLayoutTopLeft = coords.boundsInRoot().topLeft
                    }
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        if (!reduceMotion) {
                            scaleX = 1f - 0.28f * m
                            scaleY = 1f - 0.84f * m
                            translationX = 160.dp.toPx() * m
                            translationY = (-6).dp.toPx() * m
                        }
                        alpha = sidebarPhase
                    }
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) panelTopLeft = coords.boundsInRoot().topLeft
                    },
            ) {
                GlassPanelBackdrop(
                    shape = sidebarShape,
                    cornerRadiusDp = 26.dp,
                    elevationDp = if (effectiveGlass) 14.dp else 4.dp,
                    blurDp = sidebarBlurDp,
                    tintColor = sidebarTintColor,
                    separatorColor = p.separator,
                    isDark = isDark,
                    effectiveGlass = effectiveGlass,
                    highlightBottomFraction = 0.24f,
                    useBackdrop = useBackdrop,
                    backdrop = backdrop,
                    backdropOrigin = backdropOrigin,
                    panelTopLeft = panelLayoutTopLeft,
                    layerScaleX = if (reduceMotion) 1f else 1f - 0.28f * m,
                    layerScaleY = if (reduceMotion) 1f else 1f - 0.84f * m,
                    layerTranslationXDp = if (reduceMotion) 0f else 160f * m,
                    layerTranslationYDp = if (reduceMotion) 0f else -6f * m,
                    layerPivotFractionX = 0.5f,
                    layerPivotFractionY = 0f,
                    panelBgLayer = sidebarBgLayer,
                    canLens = canSidebarLens,
                    lensValue = { sidebarLens.value },
                    onBgRecorded = { sidebarBgRecorded[0] = it },
                )

                Column(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                ) {
                    // 顶部：小米相册风格左上收起至顶栏按钮 + 品牌标识
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp)
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val dockInteraction = remember { MutableInteractionSource() }
                        val dockShape = RoundedCornerShape(11.dp)
                        Box(
                            Modifier
                                .size(36.dp)
                                .abHoverHighlight(dockInteraction, shape = dockShape, enabled = !dockedTop)
                                .abPressFeedback(dockInteraction, enabled = !dockedTop, pressedScale = 0.92f, pressedAlpha = 0.76f)
                                .clip(dockShape)
                                .clickable(
                                    interactionSource = dockInteraction,
                                    indication = null,
                                    enabled = !dockedTop,
                                    role = Role.Button,
                                ) {
                                    haptic.select()
                                    onToggleMode()
                                }
                                .semantics { contentDescription = "收起到顶部导航胶囊" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AbIcons.PanelTop,
                                contentDescription = null,
                                tint = p.secondaryLabel,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        val badgeShape = RoundedCornerShape(10.dp)
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(badgeShape)
                                .background(p.cardBg.copy(alpha = if (isDark) 0.75f else 0.92f))
                                .border(
                                    0.65.dp,
                                    if (effectiveGlass) liquidSpecularRimBrush(isDark, 0.8f)
                                    else Brush.linearGradient(listOf(p.separator, p.separator)),
                                    badgeShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_brand_small),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(p.accent),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = "麦米记账",
                            style = AbType.subhead.copy(fontWeight = FontWeight.Bold),
                            color = p.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // 醒目玻璃质感「+ 记一笔」按钮（与 设置 -> 关于 中 PrimaryButton 一致）
                    val addInteraction = remember { MutableInteractionSource() }
                    val addPressed by addInteraction.collectIsPressedAsState()
                    val addScale by animateFloatAsState(
                        targetValue = if (addPressed && !dockedTop && !reduceMotion) 0.965f else 1f,
                        animationSpec = if (reduceMotion) tween(90, easing = AbEasing.EaseOut)
                        else spring(dampingRatio = 0.72f, stiffness = 560f),
                        label = "sidebar-add-scale",
                    )
                    val addPressHighlight by animateFloatAsState(
                        targetValue = if (addPressed && !dockedTop) 1f else 0f,
                        animationSpec = tween(if (reduceMotion) 80 else 110, easing = AbEasing.EaseOut),
                        label = "sidebar-add-highlight",
                    )
                    val ctaShape = RoundedCornerShape(AbRadius.capsule)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .scale(if (reduceMotion) 1f else addScale)
                            .then(
                                if (effectiveGlass) {
                                    Modifier.shadow(
                                        elevation = 6.dp,
                                        shape = ctaShape,
                                        clip = false,
                                        ambientColor = p.accent.copy(alpha = 0.35f),
                                        spotColor = p.accent.copy(alpha = 0.35f),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clip(ctaShape)
                            .background(p.accent)
                            .drawWithContent {
                                drawContent()
                                if (effectiveGlass) {
                                    val h = size.height
                                    val stroke = 0.75.dp.toPx()
                                    drawRoundRect(
                                        brush = liquidSpecularRimBrush(isDark = false, alphaScale = 0.65f),
                                        topLeft = Offset(stroke * 0.5f, stroke * 0.5f),
                                        size = Size((size.width - stroke).coerceAtLeast(1f), (h - stroke).coerceAtLeast(1f)),
                                        cornerRadius = CornerRadius(h * 0.5f),
                                        style = Stroke(stroke),
                                    )
                                }
                                if (addPressHighlight > 0.01f) {
                                    drawRect(Color.White.copy(alpha = 0.14f * addPressHighlight))
                                }
                            }
                            .clickable(
                                interactionSource = addInteraction,
                                indication = null,
                                enabled = !dockedTop,
                                role = Role.Button,
                            ) {
                                haptic.select()
                                onAddBill()
                            }
                            .semantics { contentDescription = "记一笔" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = AbIcons.Plus,
                                contentDescription = null,
                                tint = p.onAccent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "记一笔",
                                style = AbType.subhead.copy(fontWeight = FontWeight.SemiBold),
                                color = p.onAccent,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 7.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // 垂直流体弹簧胶囊列表（含 8dp 内部留白避免 verticalScroll 裁切水滴 bleed）
                    SidebarNavList(
                        items = items,
                        selected = selected,
                        enabled = !dockedTop,
                        effectiveGlass = effectiveGlass,
                        isDark = isDark,
                        reduceMotion = reduceMotion,
                        suppressLens = m > 0.01f,
                        backdrop = backdrop,
                        backdropOrigin = backdropOrigin,
                        panelBgLayer = sidebarBgLayer,
                        panelBgRecorded = { sidebarBgRecorded[0] },
                        panelTopLeft = panelTopLeft,
                        lens = sidebarLens,
                        onSelect = onSelect,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        }

        // 2) 顶部居中悬浮胶囊态（小米相册风格）
        if (m > 0.005f) {
            val capsulePhase = if (reduceMotion) m else ((m - 0.22f) / 0.78f).coerceIn(0f, 1f)
            val capsuleShape = RoundedCornerShape(AbRadius.capsule)
            val capsuleHeight = 42.dp * fontScale.coerceAtLeast(1f)
            val headerHeight = maxOf(48.dp, capsuleHeight)
            var capsuleTopLeft by remember { mutableStateOf(Offset.Zero) }
            var capsuleLayoutTopLeft by remember { mutableStateOf(Offset.Zero) }
            val capsuleBgLayer = rememberGraphicsLayer()
            val capsuleBgRecorded = remember { booleanArrayOf(false) }
            val capsuleLens = remember { Animatable(0f) }
            val canCapsuleLens = effectiveGlass && !reduceMotion && Build.VERSION.SDK_INT >= 33 && m >= 0.99f

            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = AbSpacing.xs)
                    .heightIn(min = headerHeight),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) capsuleLayoutTopLeft = coords.boundsInRoot().topLeft
                        }
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            if (!reduceMotion) {
                                val inv = 1f - m
                                scaleX = 0.76f + 0.24f * m
                                scaleY = 0.82f + 0.18f * m
                                translationX = (-180).dp.toPx() * inv
                                translationY = 10.dp.toPx() * inv
                            }
                            alpha = capsulePhase
                        }
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) capsuleTopLeft = coords.boundsInRoot().topLeft
                        }
                        .height(capsuleHeight),
                ) {
                    GlassPanelBackdrop(
                        shape = capsuleShape,
                        cornerRadiusDp = null,
                        elevationDp = if (effectiveGlass) 9.dp else 2.dp,
                        blurDp = capsuleBlurDp,
                        tintColor = capsuleTintColor,
                        separatorColor = p.separator,
                        isDark = isDark,
                        effectiveGlass = effectiveGlass,
                        highlightBottomFraction = 0.48f,
                        useBackdrop = useBackdrop,
                        backdrop = backdrop,
                        backdropOrigin = backdropOrigin,
                        panelTopLeft = capsuleLayoutTopLeft,
                        layerScaleX = if (reduceMotion) 1f else 0.76f + 0.24f * m,
                        layerScaleY = if (reduceMotion) 1f else 0.82f + 0.18f * m,
                        layerTranslationXDp = if (reduceMotion) 0f else -180f * (1f - m),
                        layerTranslationYDp = if (reduceMotion) 0f else 10f * (1f - m),
                        layerPivotFractionX = 0.5f,
                        layerPivotFractionY = 0.5f,
                        panelBgLayer = capsuleBgLayer,
                        canLens = canCapsuleLens,
                        lensValue = { capsuleLens.value },
                        onBgRecorded = { capsuleBgRecorded[0] = it },
                    )

                    Row(
                        Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 最左悬浮侧栏切换按钮
                        val expandInteraction = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .size(36.dp)
                                .abHoverHighlight(expandInteraction, shape = CircleShape, enabled = dockedTop)
                                .abPressFeedback(expandInteraction, enabled = dockedTop, pressedScale = 0.90f, pressedAlpha = 0.76f)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = expandInteraction,
                                    indication = null,
                                    enabled = dockedTop,
                                    role = Role.Button,
                                ) {
                                    haptic.select()
                                    onToggleMode()
                                }
                                .semantics { contentDescription = "展开左侧边栏" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AbIcons.PanelLeft,
                                contentDescription = null,
                                tint = p.label,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Box(
                            Modifier
                                .padding(horizontal = 4.dp)
                                .width(0.5.dp)
                                .height(18.dp)
                                .background(p.separator.copy(alpha = 0.35f)),
                        )

                        TopCapsuleNavRow(
                            items = items,
                            selected = selected,
                            enabled = dockedTop,
                            fontScale = fontScale,
                            effectiveGlass = effectiveGlass,
                            isDark = isDark,
                            reduceMotion = reduceMotion,
                            suppressLens = m < 0.99f,
                            backdrop = backdrop,
                            backdropOrigin = backdropOrigin,
                            capsuleBgLayer = capsuleBgLayer,
                            capsuleBgRecorded = { capsuleBgRecorded[0] },
                            capsuleTopLeft = capsuleTopLeft,
                            lens = capsuleLens,
                            onSelect = onSelect,
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/** 共享侧栏与顶部悬浮胶囊的背景折射玻璃底板（API 33+ 边缘凸镜折射 + 高斯模糊 + 双重镜面高光环）。 */
@Composable
private fun BoxScope.GlassPanelBackdrop(
    shape: Shape,
    cornerRadiusDp: Dp?,
    elevationDp: Dp,
    blurDp: Float,
    tintColor: Color,
    separatorColor: Color,
    isDark: Boolean,
    effectiveGlass: Boolean,
    highlightBottomFraction: Float,
    useBackdrop: Boolean,
    backdrop: GraphicsLayer?,
    backdropOrigin: Offset,
    panelTopLeft: Offset,
    layerScaleX: Float,
    layerScaleY: Float,
    layerTranslationXDp: Float,
    layerTranslationYDp: Float,
    layerPivotFractionX: Float,
    layerPivotFractionY: Float,
    panelBgLayer: GraphicsLayer,
    canLens: Boolean,
    lensValue: () -> Float,
    onBgRecorded: (Boolean) -> Unit,
) {
    val density = LocalDensity.current.density
    var measuredSize by remember { mutableStateOf(IntSize.Zero) }
    val glassHolder = remember(useBackdrop, density) {
        if (useBackdrop && Build.VERSION.SDK_INT >= 33) PanelGlassApi33Holder(density, blurDp) else null
    }
    val rim = remember(isDark) { liquidSpecularRimBrush(isDark) }
    val shadowClipPath = remember { Path() }
    val effect = remember(measuredSize, cornerRadiusDp, density, useBackdrop, glassHolder, blurDp) {
        if (!useBackdrop || measuredSize == IntSize.Zero) null
        else if (Build.VERSION.SDK_INT >= 33 && glassHolder != null) {
            val radiusPx = cornerRadiusDp?.let { it.value * density }
                ?: (minOf(measuredSize.width, measuredSize.height) * 0.5f)
            runCatching { glassHolder.effect(measuredSize, radiusPx, blurDp) }
                .getOrElse { BlurEffect(blurDp * density, blurDp * density, TileMode.Clamp) }
        } else {
            BlurEffect(blurDp * density, blurDp * density, TileMode.Clamp)
        }
    }

    Box(
        Modifier
            .matchParentSize()
            .onSizeChanged { measuredSize = it }
            .drawBehind {
                val maxSpread = elevationDp.toPx().coerceAtLeast(1f)
                val cornerPx = minOf(
                    size.width * 0.5f,
                    size.height * 0.5f,
                    cornerRadiusDp?.toPx() ?: Float.MAX_VALUE,
                )
                shadowClipPath.rewind()
                shadowClipPath.addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    ),
                )
                val baseAlpha = if (effectiveGlass) {
                    if (isDark) 0.09f else 0.032f
                } else {
                    if (isDark) 0.06f else 0.020f
                }
                clipPath(shadowClipPath, clipOp = ClipOp.Difference) {
                    val steps = 6
                    for (i in steps downTo 1) {
                        val f = i / (steps + 1f)
                        val spread = maxSpread * f
                        val offsetY = spread * 0.28f
                        val falloff = (1f - f) * (1f - f)
                        val alpha = baseAlpha * falloff
                        if (alpha > 0.001f) {
                            drawRoundRect(
                                color = Color.Black.copy(alpha = alpha),
                                topLeft = Offset(-spread, offsetY - spread * 0.72f),
                                size = Size(size.width + spread * 2f, size.height + spread * 2f),
                                cornerRadius = CornerRadius(cornerPx + spread, cornerPx + spread),
                            )
                        }
                    }
                }
            }
            .drawWithContent {
                if (canLens && lensValue() > 0.005f) {
                    panelBgLayer.record { this@drawWithContent.drawContent() }
                    onBgRecorded(true)
                    drawLayer(panelBgLayer)
                } else {
                    onBgRecorded(false)
                    drawContent()
                }
            }
            .clip(shape),
    ) {
        if (useBackdrop && backdrop != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { renderEffect = effect }
                    .drawWithContent {
                        // 面板自身被 graphicsLayer 缩放/位移，采样图必须施加逆变换，才能与屏幕上真实的主体页逐像素对齐，
                        // 否则形变中会在玻璃里看到随面板一起缩放位移的主体页左侧残影。
                        val sx = layerScaleX.coerceAtLeast(0.05f)
                        val sy = layerScaleY.coerceAtLeast(0.05f)
                        val pivotX = size.width * layerPivotFractionX
                        val pivotY = size.height * layerPivotFractionY
                        val trX = layerTranslationXDp.dp.toPx()
                        val trY = layerTranslationYDp.dp.toPx()
                        val offsetX = pivotX * (1f - 1f / sx) + (backdropOrigin.x - panelTopLeft.x - trX) / sx
                        val offsetY = pivotY * (1f - 1f / sy) + (backdropOrigin.y - panelTopLeft.y - trY) / sy
                        withTransform({
                            translate(left = offsetX, top = offsetY)
                            scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero)
                        }) {
                            drawLayer(backdrop)
                        }
                    },
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(tintColor)
                    val radius = minOf(
                        size.width * 0.5f,
                        size.height * 0.5f,
                        cornerRadiusDp?.toPx() ?: Float.MAX_VALUE,
                    )
                    if (effectiveGlass) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (isDark) 0.10f else 0.22f),
                                highlightBottomFraction to Color.Transparent,
                            ),
                        )
                        val outerGlassRim = 0.45.dp.toPx()
                        drawRoundRect(
                            color = if (isDark) Color(0x28000000) else Color(0x12000000),
                            topLeft = Offset(outerGlassRim * 0.5f, outerGlassRim * 0.5f),
                            size = Size((size.width - outerGlassRim).coerceAtLeast(1f), (size.height - outerGlassRim).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(radius),
                            style = Stroke(outerGlassRim),
                        )
                        val hairline = 0.9.dp.toPx()
                        drawRoundRect(
                            brush = rim,
                            topLeft = Offset(outerGlassRim + hairline * 0.5f, outerGlassRim + hairline * 0.5f),
                            size = Size(
                                (size.width - (outerGlassRim * 2f + hairline)).coerceAtLeast(1f),
                                (size.height - (outerGlassRim * 2f + hairline)).coerceAtLeast(1f),
                            ),
                            cornerRadius = CornerRadius((radius - outerGlassRim).coerceAtLeast(1f)),
                            style = Stroke(hairline),
                        )
                    } else {
                        val flatStroke = 0.65.dp.toPx()
                        drawRoundRect(
                            color = separatorColor.copy(alpha = 0.55f),
                            topLeft = Offset(flatStroke * 0.5f, flatStroke * 0.5f),
                            size = Size((size.width - flatStroke).coerceAtLeast(1f), (size.height - flatStroke).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(radius),
                            style = Stroke(flatStroke),
                        )
                    }
                },
        )
    }
}

private fun computeTopCapsulePillFrame(
    canvasWidth: Float,
    canvasHeight: Float,
    bleedPx: Float,
    cellWidthPx: Float,
    cellGapPx: Float,
    position: Float,
    velocityTabsPerSec: Float,
    lift: Float,
    lens: Float,
    baseFillAlpha: Float,
    isDark: Boolean,
    dragSqueeze: Float,
    liftY: Float,
): ControlPillFrame {
    val trackLeft = bleedPx
    val trackTop = bleedPx
    val trackW = (canvasWidth - bleedPx * 2f).coerceAtLeast(1f)
    val trackH = (canvasHeight - bleedPx * 2f).coerceAtLeast(1f)
    val speed = abs(velocityTabsPerSec)
    val flow = speed / (speed + 5f)
    val lx = lift.coerceIn(-0.18f, 1.20f)
    val ly = liftY.coerceIn(-0.14f, 1.20f)
    val posLift = maxOf(lift, liftY).coerceIn(0f, 1.15f)
    val squeeze = dragSqueeze.coerceIn(-0.30f, 1.15f)
    val posSqueeze = dragSqueeze.coerceIn(0f, 1.15f)
    val scaleX = (1f + 0.24f * lx - 0.28f * squeeze - 0.10f * flow).coerceAtLeast(0.76f)
    val scaleY = (1f + 0.26f * ly + 0.10f * posSqueeze + 0.05f * flow).coerceAtLeast(0.92f)
    val overhangX = if (bleedPx > 0f) minOf(bleedPx * 0.55f, cellWidthPx * 0.12f) else 0f
    val overhangY = if (bleedPx > 0f) bleedPx * 0.92f else 0f
    val maxW = (trackW + overhangX * 2f).coerceAtLeast(1f)
    val maxH = (trackH + overhangY * 2f).coerceAtLeast(1f)
    val width = (cellWidthPx * scaleX).coerceIn(1f, maxW)
    val height = (trackH * scaleY).coerceIn(1f, maxH)
    val centerX = trackLeft + cellWidthPx * 0.5f + position * (cellWidthPx + cellGapPx)
    val centerY = trackTop + trackH * 0.5f
    val minX = (trackLeft - overhangX).coerceAtLeast(0f)
    val maxX = (trackLeft + trackW + overhangX - width).coerceAtMost(canvasWidth - width).coerceAtLeast(minX)
    val minY = (trackTop - overhangY).coerceAtLeast(0f)
    val maxY = (trackTop + trackH + overhangY - height).coerceAtMost(canvasHeight - height).coerceAtLeast(minY)
    val left = (centerX - width * 0.5f).coerceIn(minX, maxX)
    val top = (centerY - height * 0.5f).coerceIn(minY, maxY)
    val lensMix = lens.coerceIn(0f, 1f)
    val energy = (posLift * 0.75f + flow * 0.35f + posSqueeze * 0.25f).coerceIn(0f, 1f)
    val fillAlpha = (baseFillAlpha + (if (isDark) 0.12f else 0.07f) * energy)
        .coerceIn(0f, if (isDark) 0.40f else 0.26f)
    val highlightAlpha = ((if (isDark) 0.22f else 0.48f) * energy).coerceIn(0f, 1f)
    val rimAlpha = ((if (isDark) 0.40f else 0.72f) * energy).coerceIn(0f, 1f)
    val shadowAlpha = ((if (isDark) 0.12f else 0.05f) * posLift).coerceIn(0f, 1f)
    return ControlPillFrame(
        left = left,
        top = top,
        width = width,
        height = height,
        fillAlpha = fillAlpha,
        highlightAlpha = highlightAlpha,
        rimAlpha = rimAlpha,
        shadowAlpha = shadowAlpha,
        lensMix = lensMix,
    )
}

@Composable
private fun TopCapsuleNavRow(
    items: List<TabItem>,
    selected: Int,
    enabled: Boolean,
    fontScale: Float,
    effectiveGlass: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    suppressLens: Boolean,
    backdrop: GraphicsLayer?,
    backdropOrigin: Offset,
    capsuleBgLayer: GraphicsLayer,
    capsuleBgRecorded: () -> Boolean,
    capsuleTopLeft: Offset,
    lens: Animatable<Float, AnimationVector1D>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val p = LocalAbPalette.current
    val haptic = rememberAbHaptic()
    val density = LocalDensity.current.density
    val count = items.size
    val target = selected.coerceIn(0, count - 1)
    val cellWidth = 70.dp * fontScale.coerceIn(1f, 1.2f)
    val cellGap = 2.dp
    val totalRowWidth = cellWidth * count + cellGap * (count - 1).coerceAtLeast(0)
    val bleedDp = if (effectiveGlass && !reduceMotion) 10.dp else 0.dp
    val useApi33Lens = effectiveGlass && !reduceMotion && !suppressLens && Build.VERSION.SDK_INT >= 33

    val position = remember { Animatable(target.toFloat()) }
    val lift = remember { Animatable(0f) }
    val liftY = remember { Animatable(0f) }
    val dragSqueeze = remember { Animatable(0f) }
    val previousSelection = remember { intArrayOf(target) }
    val isDragging = remember { booleanArrayOf(false) }
    val committedFromDrag = remember { booleanArrayOf(false) }
    val releaseVel = remember { floatArrayOf(0f) }
    var scrubbingIdx by remember { mutableIntStateOf(-1) }
    val visualActive = if (scrubbingIdx >= 0) scrubbingIdx else target
    val scope = rememberCoroutineScope()

    val currentTarget by rememberUpdatedState(target)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val currentEffectiveGlass by rememberUpdatedState(effectiveGlass)

    LaunchedEffect(target, reduceMotion, effectiveGlass) {
        val changed = previousSelection[0] != target
        previousSelection[0] = target
        val fromDrag = committedFromDrag[0]
        val vel = releaseVel[0]
        committedFromDrag[0] = false
        releaseVel[0] = 0f

        if (reduceMotion) {
            position.snapTo(target.toFloat())
            lift.snapTo(0f)
            liftY.snapTo(0f)
            lens.snapTo(0f)
            dragSqueeze.snapTo(0f)
        } else if (!effectiveGlass) {
            lift.snapTo(0f)
            liftY.snapTo(0f)
            lens.snapTo(0f)
            dragSqueeze.snapTo(0f)
            position.animateTo(target.toFloat(), tween(AbMotion.selection, easing = AbEasing.EaseOut))
        } else if (fromDrag || changed) {
            val targetPos = target.toFloat()
            coroutineScope {
                launch {
                    position.animateTo(
                        targetValue = targetPos,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = if (fromDrag) 520f else 620f,
                        ),
                        initialVelocity = if (fromDrag) vel else position.velocity,
                    )
                }
                launch { lift.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = 460f)) }
                launch { liftY.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = 520f)) }
                launch { lens.animateTo(1f, spring(dampingRatio = 0.94f, stiffness = 480f)) }
                launch { dragSqueeze.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 220f)) }
                launch {
                    delay(110)
                    withTimeoutOrNull(120) {
                        snapshotFlow { abs(position.value - targetPos) to abs(position.velocity) }
                            .first { (dist, v) -> dist <= 0.12f && v <= 2.2f }
                    }
                    launch { lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 210f)) }
                    launch { liftY.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 260f)) }
                    launch { lens.animateTo(0f, spring(dampingRatio = 0.98f, stiffness = 135f)) }
                }
            }
        } else if (!isDragging[0]) {
            launch { lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f)) }
            launch { liftY.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 270f)) }
            launch { lens.animateTo(0f, spring(dampingRatio = 0.98f, stiffness = 145f)) }
            launch { dragSqueeze.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 220f)) }
        }
    }

    val navContentLayer = rememberGraphicsLayer()
    val outsideClipPath = remember { Path() }
    val insideClipPath = remember { Path() }
    val glowClipPath = remember { Path() }
    var navTopLeft by remember { mutableStateOf(Offset.Zero) }
    val inactiveColor = p.label.copy(alpha = if (isDark) 0.72f else 0.78f)

    Box(
        modifier = modifier
            .width(totalRowWidth)
            .layout { measurable, constraints ->
                val bleedPx = bleedDp.roundToPx()
                val extra = bleedPx * 2
                val childConstraints = constraints.copy(
                    minWidth = (constraints.minWidth + extra).coerceAtLeast(0),
                    maxWidth = if (constraints.maxWidth == Constraints.Infinity) Constraints.Infinity else constraints.maxWidth + extra,
                    minHeight = (constraints.minHeight + extra).coerceAtLeast(0),
                    maxHeight = if (constraints.maxHeight == Constraints.Infinity) Constraints.Infinity else constraints.maxHeight + extra,
                )
                val placeable = measurable.measure(childConstraints)
                layout((placeable.width - extra).coerceAtLeast(0), (placeable.height - extra).coerceAtLeast(0)) {
                    placeable.place(-bleedPx, -bleedPx)
                }
            },
    ) {
        Box(
            Modifier
                .matchParentSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) navTopLeft = coords.boundsInRoot().topLeft
                }
                .drawWithContent {
                    val frame = computeTopCapsulePillFrame(
                        canvasWidth = size.width,
                        canvasHeight = size.height,
                        bleedPx = bleedDp.toPx(),
                        cellWidthPx = cellWidth.toPx(),
                        cellGapPx = cellGap.toPx(),
                        position = if (reduceMotion) target.toFloat() else position.value,
                        velocityTabsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                        lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                        lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                        baseFillAlpha = p.tabIndicator.alpha,
                        isDark = isDark,
                        dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                        liftY = if (reduceMotion || !effectiveGlass) 0f else liftY.value,
                    )
                    if (useApi33Lens && frame.lensMix > 0.005f) {
                        navContentLayer.record {
                            if (backdrop != null) {
                                translate(
                                    left = -(navTopLeft.x - backdropOrigin.x),
                                    top = -(navTopLeft.y - backdropOrigin.y),
                                ) {
                                    drawLayer(backdrop)
                                }
                            } else {
                                drawRect(p.pageBg)
                            }
                            if (capsuleBgRecorded()) {
                                translate(
                                    left = -(navTopLeft.x - capsuleTopLeft.x),
                                    top = -(navTopLeft.y - capsuleTopLeft.y),
                                ) {
                                    drawLayer(capsuleBgLayer)
                                }
                            } else {
                                drawRect(if (isDark) p.cardBg else Color.White)
                            }
                            this@drawWithContent.drawContent()
                        }
                    }
                    drawContent()
                }
                .drawBehind {
                    val bleedPx = bleedDp.toPx()
                    val trackLeft = bleedPx
                    val trackTop = bleedPx
                    val trackW = (size.width - bleedPx * 2f).coerceAtLeast(1f)
                    val trackH = (size.height - bleedPx * 2f).coerceAtLeast(1f)
                    val frame = computeTopCapsulePillFrame(
                        canvasWidth = size.width,
                        canvasHeight = size.height,
                        bleedPx = bleedPx,
                        cellWidthPx = cellWidth.toPx(),
                        cellGapPx = cellGap.toPx(),
                        position = if (reduceMotion) target.toFloat() else position.value,
                        velocityTabsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                        lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                        lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                        baseFillAlpha = p.tabIndicator.alpha,
                        isDark = isDark,
                        dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                        liftY = if (reduceMotion || !effectiveGlass) 0f else liftY.value,
                    )
                    if (effectiveGlass && !reduceMotion && frame.lensMix > 0.005f) {
                        val glowStrength = smoothstep01(frame.lensMix)
                        val glowCenter = Offset(frame.left + frame.width * 0.5f, trackTop + trackH * 0.5f)
                        val glowRadius = (trackH * 1.45f).coerceAtLeast(1f)
                        val coreAlpha = (if (isDark) 0.14f else 0.22f) * glowStrength
                        val midAlpha = (if (isDark) 0.045f else 0.07f) * glowStrength
                        glowClipPath.rewind()
                        glowClipPath.addRoundRect(
                            RoundRect(
                                left = trackLeft,
                                top = trackTop,
                                right = trackLeft + trackW,
                                bottom = trackTop + trackH,
                                cornerRadius = CornerRadius(trackH * 0.5f),
                            ),
                        )
                        clipPath(glowClipPath) {
                            drawRect(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0f to Color.White.copy(alpha = coreAlpha),
                                        0.45f to Color.White.copy(alpha = midAlpha),
                                        1f to Color.Transparent,
                                    ),
                                    center = glowCenter,
                                    radius = glowRadius,
                                ),
                                topLeft = Offset(trackLeft, trackTop),
                                size = Size(trackW, trackH),
                                blendMode = BlendMode.Plus,
                            )
                        }
                    }
                    val corner = CornerRadius(frame.height * 0.5f)
                    val pillTopLeft = Offset(frame.left, frame.top)
                    val pillSize = Size(frame.width, frame.height)
                    if (useApi33Lens) {
                        val t = smoothstep01(frame.lensMix)
                        val restingAlpha = p.tabIndicator.alpha * (1f - t)
                        if (restingAlpha > 0.004f) {
                            drawRoundRect(
                                color = p.tabIndicator.copy(alpha = restingAlpha),
                                topLeft = pillTopLeft,
                                size = pillSize,
                                cornerRadius = corner,
                            )
                        }
                    } else {
                        if (frame.shadowAlpha > 0.005f) {
                            drawRoundRect(
                                color = Color.Black.copy(alpha = frame.shadowAlpha),
                                topLeft = Offset(frame.left, frame.top + 0.5.dp.toPx()),
                                size = pillSize,
                                cornerRadius = corner,
                            )
                        }
                        drawRoundRect(
                            color = p.tabIndicator.copy(alpha = frame.fillAlpha),
                            topLeft = pillTopLeft,
                            size = pillSize,
                            cornerRadius = corner,
                        )
                        if (frame.highlightAlpha > 0.005f) {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = frame.highlightAlpha),
                                        Color.Transparent,
                                    ),
                                    startY = frame.top,
                                    endY = frame.top + frame.height,
                                ),
                                topLeft = pillTopLeft,
                                size = pillSize,
                                cornerRadius = corner,
                            )
                        }
                        if (frame.rimAlpha > 0.005f) {
                            val rimStroke = 0.9.dp.toPx()
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = frame.rimAlpha),
                                        Color.White.copy(alpha = frame.rimAlpha * 0.25f),
                                    ),
                                    startY = frame.top,
                                    endY = frame.top + frame.height,
                                ),
                                topLeft = Offset(frame.left + rimStroke * 0.5f, frame.top + rimStroke * 0.5f),
                                size = Size((frame.width - rimStroke).coerceAtLeast(1f), (frame.height - rimStroke).coerceAtLeast(1f)),
                                cornerRadius = CornerRadius(((frame.height - rimStroke) * 0.5f).coerceAtLeast(1f)),
                                style = Stroke(rimStroke),
                            )
                        }
                    }
                },
        ) {
            // 未选中外区文字/图标（ClipOp.Difference）
            Box(
                Modifier
                    .matchParentSize()
                    .drawWithContent {
                        val frame = computeTopCapsulePillFrame(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            bleedPx = bleedDp.toPx(),
                            cellWidthPx = cellWidth.toPx(),
                            cellGapPx = cellGap.toPx(),
                            position = if (reduceMotion) target.toFloat() else position.value,
                            velocityTabsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                            lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                            lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                            baseFillAlpha = p.tabIndicator.alpha,
                            isDark = isDark,
                            dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                            liftY = if (reduceMotion || !effectiveGlass) 0f else liftY.value,
                        )
                        outsideClipPath.rewind()
                        outsideClipPath.addRoundRect(
                            RoundRect(
                                left = frame.left,
                                top = frame.top,
                                right = frame.left + frame.width,
                                bottom = frame.top + frame.height,
                                cornerRadius = CornerRadius(frame.height * 0.5f),
                            ),
                        )
                        clipPath(outsideClipPath, clipOp = ClipOp.Difference) {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                Row(
                    Modifier
                        .matchParentSize()
                        .padding(bleedDp)
                        .selectableGroup()
                        .pointerInput(count, enabled) {
                            if (!currentEnabled) return@pointerInput
                            val lastIndex = (count - 1).coerceAtLeast(0)
                            val cellW = cellWidth.toPx().coerceAtLeast(1f)
                            val gapPx = cellGap.toPx()
                            fun hitTab(x: Float): Int =
                                ((x + gapPx * 0.5f) / (cellW + gapPx)).toInt().coerceIn(0, lastIndex)

                            awaitEachGesture {
                                val rowW = size.width.toFloat().coerceAtLeast(1f)
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                val startTab = hitTab(downPos.x)
                                val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, downPos) }
                                var dragging = false
                                var cancelled = false
                                var lastHovered = startTab
                                var lastPointer = downPos
                                var prevPointerPos = downPos
                                var prevTimeMillis = down.uptimeMillis
                                var dragStartPos = currentTarget.toFloat()
                                var dragAnchorX = downPos.x
                                var squeezeDecayJob: kotlinx.coroutines.Job? = null
                                val slop = viewConfiguration.touchSlop * 0.65f

                                fun settleVisualsToRest() {
                                    if (currentReduceMotion) {
                                        scope.launch {
                                            lift.snapTo(0f)
                                            liftY.snapTo(0f)
                                            lens.snapTo(0f)
                                            dragSqueeze.snapTo(0f)
                                        }
                                    } else {
                                        scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f)) }
                                        scope.launch { liftY.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 270f)) }
                                        scope.launch { lens.animateTo(0f, spring(dampingRatio = 0.98f, stiffness = 145f)) }
                                        scope.launch { dragSqueeze.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 220f)) }
                                    }
                                }

                                if (currentEffectiveGlass && !currentReduceMotion) {
                                    scope.launch { lift.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = 440f)) }
                                    scope.launch { liftY.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = 500f)) }
                                    scope.launch { lens.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 420f)) }
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (change == null) {
                                        cancelled = true
                                        break
                                    }
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    lastPointer = change.position
                                    if (!change.pressed) {
                                        if (dragging) change.consume()
                                        break
                                    }
                                    if (change.isConsumed) {
                                        cancelled = true
                                        break
                                    }
                                    val dx = change.position.x - downPos.x
                                    val dy = change.position.y - downPos.y
                                    if (!dragging && abs(dx) > slop && abs(dx) >= abs(dy) * 0.8f) {
                                        dragging = true
                                        isDragging[0] = true
                                        if (startTab == currentTarget) {
                                            dragAnchorX = downPos.x
                                            dragStartPos = position.value
                                        } else {
                                            dragAnchorX = change.position.x
                                            dragStartPos = ((change.position.x / (cellW + gapPx)) - 0.5f).coerceIn(0f, lastIndex.toFloat())
                                        }
                                        lastHovered = dragStartPos.roundToInt().coerceIn(0, lastIndex)
                                        scrubbingIdx = lastHovered
                                        prevPointerPos = downPos
                                        prevTimeMillis = down.uptimeMillis
                                    }
                                    if (dragging) {
                                        change.consume()
                                        val rawPos = dragStartPos + (change.position.x - dragAnchorX) / (cellW + gapPx)
                                        val nextPos = rubberBandSegmentPosition(rawPos, lastIndex)
                                        val hovered = nextPos.roundToInt().coerceIn(0, lastIndex)
                                        if (hovered != lastHovered) {
                                            lastHovered = hovered
                                            scrubbingIdx = hovered
                                            haptic.tick()
                                        }
                                        if (currentReduceMotion) {
                                            scope.launch { position.snapTo(hovered.toFloat()) }
                                        } else {
                                            scope.launch {
                                                position.animateTo(
                                                    targetValue = nextPos,
                                                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 900f),
                                                )
                                            }
                                            if (currentEffectiveGlass) {
                                                val dtSec = ((change.uptimeMillis - prevTimeMillis).coerceAtLeast(4L)) / 1000f
                                                val instVel = abs((change.position.x - prevPointerPos.x) / (cellW + gapPx)) / dtSec
                                                val trackerVel = abs(tracker.calculateVelocity().x / (cellW + gapPx))
                                                val activeSpeed = maxOf(trackerVel, instVel * 0.65f)
                                                val targetSqueeze = (activeSpeed / (activeSpeed + 3.2f)).coerceIn(0f, 1f)
                                                scope.launch {
                                                    dragSqueeze.animateTo(
                                                        targetValue = targetSqueeze,
                                                        animationSpec = spring(dampingRatio = 0.46f, stiffness = 340f),
                                                    )
                                                }
                                                squeezeDecayJob?.cancel()
                                                squeezeDecayJob = scope.launch {
                                                    delay(45)
                                                    dragSqueeze.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(dampingRatio = 0.42f, stiffness = 240f),
                                                    )
                                                }
                                            }
                                        }
                                        prevPointerPos = change.position
                                        prevTimeMillis = change.uptimeMillis
                                    }
                                }

                                squeezeDecayJob?.cancel()
                                scrubbingIdx = -1
                                isDragging[0] = false
                                if (cancelled) {
                                    if (currentReduceMotion) {
                                        scope.launch { position.snapTo(currentTarget.toFloat()) }
                                    } else {
                                        scope.launch {
                                            position.animateTo(currentTarget.toFloat(), spring(dampingRatio = 0.82f, stiffness = 520f))
                                        }
                                    }
                                    settleVisualsToRest()
                                } else if (dragging) {
                                    val vel = (tracker.calculateVelocity().x / (cellW + gapPx)).coerceIn(-16f, 16f)
                                    val chosen = resolveSegmentTarget(position.value, vel, count)
                                    if (chosen != currentTarget) {
                                        if (lastHovered != chosen) haptic.tick()
                                        committedFromDrag[0] = true
                                        releaseVel[0] = vel
                                        currentOnSelect(chosen)
                                    } else {
                                        if (currentReduceMotion) {
                                            scope.launch { position.snapTo(chosen.toFloat()) }
                                        } else {
                                            scope.launch {
                                                position.animateTo(
                                                    targetValue = chosen.toFloat(),
                                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                                                    initialVelocity = vel,
                                                )
                                            }
                                        }
                                        settleVisualsToRest()
                                    }
                                } else {
                                    val inBounds = lastPointer.y in (-size.height * 0.6f)..(size.height * 1.6f) &&
                                        lastPointer.x in (-cellW * 0.25f)..(rowW + cellW * 0.25f)
                                    if (inBounds) {
                                        val tapped = hitTab(lastPointer.x)
                                        if (tapped != currentTarget) {
                                            haptic.tick()
                                            currentOnSelect(tapped)
                                        } else {
                                            currentOnSelect(tapped)
                                            settleVisualsToRest()
                                        }
                                    } else {
                                        settleVisualsToRest()
                                    }
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.spacedBy(cellGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        val active = index == visualActive
                        val interaction = remember(index) { MutableInteractionSource() }
                        val pillShape = RoundedCornerShape(AbRadius.capsule)
                        TopCapsuleCell(
                            item = item,
                            active = active,
                            color = inactiveColor,
                            modifier = Modifier
                                .width(cellWidth)
                                .fillMaxHeight()
                                .abHoverHighlight(interaction, shape = pillShape, enabled = enabled && !active)
                                .hoverable(interactionSource = interaction, enabled = enabled && !active)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    this.selected = active
                                    this.contentDescription = item.label
                                    onClick {
                                        if (enabled) {
                                            if (index != target) haptic.tick()
                                            onSelect(index)
                                            true
                                        } else false
                                    }
                                },
                        )
                    }
                }
            }

            // 选中滑块内区主题色文字/图标（ClipOp.Intersect）
            Box(
                Modifier
                    .matchParentSize()
                    .drawWithContent {
                        val frame = computeTopCapsulePillFrame(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            bleedPx = bleedDp.toPx(),
                            cellWidthPx = cellWidth.toPx(),
                            cellGapPx = cellGap.toPx(),
                            position = if (reduceMotion) target.toFloat() else position.value,
                            velocityTabsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                            lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                            lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                            baseFillAlpha = p.tabIndicator.alpha,
                            isDark = isDark,
                            dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                            liftY = if (reduceMotion || !effectiveGlass) 0f else liftY.value,
                        )
                        insideClipPath.rewind()
                        insideClipPath.addRoundRect(
                            RoundRect(
                                left = frame.left,
                                top = frame.top,
                                right = frame.left + frame.width,
                                bottom = frame.top + frame.height,
                                cornerRadius = CornerRadius(frame.height * 0.5f),
                            ),
                        )
                        clipPath(insideClipPath, clipOp = ClipOp.Intersect) {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                Row(
                    Modifier
                        .matchParentSize()
                        .padding(bleedDp)
                        .clearAndSetSemantics {},
                    horizontalArrangement = Arrangement.spacedBy(cellGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        TopCapsuleCell(
                            item = item,
                            active = index == visualActive,
                            color = p.accent,
                            modifier = Modifier.width(cellWidth).fillMaxHeight(),
                        )
                    }
                }
            }
        }

        // Android 13+ AGSL 实时凸镜折射层（仅飞行/拖拽帧启用，静止零开销）
        if (useApi33Lens) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val frame = computeTopCapsulePillFrame(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            bleedPx = bleedDp.toPx(),
                            cellWidthPx = cellWidth.toPx(),
                            cellGapPx = cellGap.toPx(),
                            position = position.value,
                            velocityTabsPerSec = position.velocity,
                            lift = lift.value,
                            lens = lens.value,
                            baseFillAlpha = p.tabIndicator.alpha,
                            isDark = isDark,
                            dragSqueeze = dragSqueeze.value,
                            liftY = liftY.value,
                        )
                        renderEffect = if (frame.lensMix > 0.005f && Build.VERSION.SDK_INT >= 33) {
                            ControlLensApi33.createEffect(
                                canvasWidth = size.width,
                                canvasHeight = size.height,
                                frame = frame,
                                density = density,
                                isDark = isDark,
                                refractionBandDp = 9f,
                                refractionAmountDp = 10f,
                                magnification = 0.06f,
                                dispersion = 0.18f,
                                verticalRefraction = 0.08f,
                                verticalMagnify = 0.40f,
                            )
                        } else null
                    }
                    .drawBehind {
                        val frame = computeTopCapsulePillFrame(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            bleedPx = bleedDp.toPx(),
                            cellWidthPx = cellWidth.toPx(),
                            cellGapPx = cellGap.toPx(),
                            position = position.value,
                            velocityTabsPerSec = position.velocity,
                            lift = lift.value,
                            lens = lens.value,
                            baseFillAlpha = p.tabIndicator.alpha,
                            isDark = isDark,
                            dragSqueeze = dragSqueeze.value,
                            liftY = liftY.value,
                        )
                        if (frame.lensMix > 0.005f) {
                            drawLayer(navContentLayer)
                        }
                    },
            )
        }
    }
}

@Composable
private fun TopCapsuleCell(
    item: TabItem,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val targetScale = if (active) 1f else 0.94f
    val iconScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reduceMotion) tween(100, easing = AbEasing.EaseOut) else spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "topCapsuleIconScale",
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val glyphModifier = Modifier.size(18.dp).graphicsLayer {
            val s = if (reduceMotion) targetScale else iconScale
            scaleX = s
            scaleY = s
        }
        val glyph = item.glyph
        if (glyph != null) {
            TabGlyphIcon(
                glyph = glyph,
                active = active,
                tint = color,
                modifier = glyphModifier,
            )
        } else {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = color,
                modifier = glyphModifier,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = item.label,
            style = AbType.footnote.copy(
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SidebarNavList(
    items: List<TabItem>,
    selected: Int,
    enabled: Boolean,
    effectiveGlass: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    suppressLens: Boolean,
    backdrop: GraphicsLayer?,
    backdropOrigin: Offset,
    panelBgLayer: GraphicsLayer,
    panelBgRecorded: () -> Boolean,
    panelTopLeft: Offset,
    lens: Animatable<Float, AnimationVector1D>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val p = LocalAbPalette.current
    val haptic = rememberAbHaptic()
    val density = LocalDensity.current.density
    val scrollState = rememberScrollState()
    val count = items.size
    val target = selected.coerceIn(0, count - 1)
    val itemHeight = 46.dp
    val itemGap = 6.dp
    val totalHeight = itemHeight * count + itemGap * (count - 1).coerceAtLeast(0)
    val bleedDp = if (effectiveGlass && !reduceMotion) 8.dp else 0.dp
    val useApi33Lens = effectiveGlass && !reduceMotion && !suppressLens && Build.VERSION.SDK_INT >= 33

    val position = remember { Animatable(target.toFloat()) }
    val lift = remember { Animatable(0f) }
    val liftX = remember { Animatable(0f) }
    val dragSqueeze = remember { Animatable(0f) }
    val previousSelection = remember { intArrayOf(target) }
    val isDragging = remember { booleanArrayOf(false) }
    val committedFromDrag = remember { booleanArrayOf(false) }
    val releaseVel = remember { floatArrayOf(0f) }
    var scrubbingIdx by remember { mutableIntStateOf(-1) }
    val visualActive = if (scrubbingIdx >= 0) scrubbingIdx else target
    val scope = rememberCoroutineScope()

    val currentTarget by rememberUpdatedState(target)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val currentEffectiveGlass by rememberUpdatedState(effectiveGlass)
    val currentCanDrag by rememberUpdatedState(scrollState.maxValue == 0)

    LaunchedEffect(target, reduceMotion, effectiveGlass) {
        val changed = previousSelection[0] != target
        previousSelection[0] = target
        val fromDrag = committedFromDrag[0]
        val vel = releaseVel[0]
        committedFromDrag[0] = false
        releaseVel[0] = 0f

        if (reduceMotion) {
            position.snapTo(target.toFloat())
            lift.snapTo(0f)
            liftX.snapTo(0f)
            lens.snapTo(0f)
            dragSqueeze.snapTo(0f)
        } else if (!effectiveGlass) {
            lift.snapTo(0f)
            liftX.snapTo(0f)
            lens.snapTo(0f)
            dragSqueeze.snapTo(0f)
            position.animateTo(target.toFloat(), tween(AbMotion.selection, easing = AbEasing.EaseOut))
        } else if (fromDrag || changed) {
            val targetPos = target.toFloat()
            coroutineScope {
                launch {
                    position.animateTo(
                        targetValue = targetPos,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = if (fromDrag) 520f else 620f,
                        ),
                        initialVelocity = if (fromDrag) vel else position.velocity,
                    )
                }
                launch { lift.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = 460f)) }
                launch { liftX.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = 520f)) }
                launch { lens.animateTo(1f, spring(dampingRatio = 0.94f, stiffness = 480f)) }
                launch { dragSqueeze.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 220f)) }
                launch {
                    delay(110)
                    withTimeoutOrNull(120) {
                        snapshotFlow { abs(position.value - targetPos) to abs(position.velocity) }
                            .first { (dist, v) -> dist <= 0.12f && v <= 2.2f }
                    }
                    launch { lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 210f)) }
                    launch { liftX.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 260f)) }
                    launch { lens.animateTo(0f, spring(dampingRatio = 0.98f, stiffness = 135f)) }
                }
            }
        } else if (!isDragging[0]) {
            launch { lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f)) }
            launch { liftX.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 270f)) }
            launch { lens.animateTo(0f, spring(dampingRatio = 0.98f, stiffness = 145f)) }
            launch { dragSqueeze.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 220f)) }
        }
    }

    val navContentLayer = rememberGraphicsLayer()
    val outsideClipPath = remember { Path() }
    val insideClipPath = remember { Path() }
    var navTopLeft by remember { mutableStateOf(Offset.Zero) }
    val inactiveColor = p.label.copy(alpha = if (isDark) 0.72f else 0.78f)

    Box(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(vertical = 8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(totalHeight)
                .layout { measurable, constraints ->
                    val bleedPx = bleedDp.roundToPx()
                    val extra = bleedPx * 2
                    val childConstraints = constraints.copy(
                        minWidth = (constraints.minWidth + extra).coerceAtLeast(0),
                        maxWidth = if (constraints.maxWidth == Constraints.Infinity) Constraints.Infinity else constraints.maxWidth + extra,
                        minHeight = (constraints.minHeight + extra).coerceAtLeast(0),
                        maxHeight = if (constraints.maxHeight == Constraints.Infinity) Constraints.Infinity else constraints.maxHeight + extra,
                    )
                    val placeable = measurable.measure(childConstraints)
                    layout((placeable.width - extra).coerceAtLeast(0), (placeable.height - extra).coerceAtLeast(0)) {
                        placeable.place(-bleedPx, -bleedPx)
                    }
                },
        ) {
            Box(
                Modifier
                    .matchParentSize()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) navTopLeft = coords.boundsInRoot().topLeft
                    }
                    .drawWithContent {
                        val frame = computeVerticalNavPillFrame(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            bleedPx = bleedDp.toPx(),
                            itemHeightPx = itemHeight.toPx(),
                            itemGapPx = itemGap.toPx(),
                            count = count,
                            position = if (reduceMotion) target.toFloat() else position.value,
                            velocityItemsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                            lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                            lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                            baseFillAlpha = p.tabIndicator.alpha,
                            isDark = isDark,
                            dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                            liftX = if (reduceMotion || !effectiveGlass) 0f else liftX.value,
                        )
                        if (useApi33Lens && frame.lensMix > 0.005f) {
                            navContentLayer.record {
                                if (backdrop != null) {
                                    translate(
                                        left = -(navTopLeft.x - backdropOrigin.x),
                                        top = -(navTopLeft.y - backdropOrigin.y),
                                    ) {
                                        drawLayer(backdrop)
                                    }
                                } else {
                                    drawRect(p.pageBg)
                                }
                                if (panelBgRecorded()) {
                                    translate(
                                        left = -(navTopLeft.x - panelTopLeft.x),
                                        top = -(navTopLeft.y - panelTopLeft.y),
                                    ) {
                                        drawLayer(panelBgLayer)
                                    }
                                } else {
                                    drawRect(if (isDark) p.elevatedBg else Color.White)
                                }
                                this@drawWithContent.drawContent()
                            }
                        }
                        drawContent()
                    }
                    .drawBehind {
                        val bleedPx = bleedDp.toPx()
                        val itemH = itemHeight.toPx()
                        val frame = computeVerticalNavPillFrame(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            bleedPx = bleedPx,
                            itemHeightPx = itemH,
                            itemGapPx = itemGap.toPx(),
                            count = count,
                            position = if (reduceMotion) target.toFloat() else position.value,
                            velocityItemsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                            lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                            lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                            baseFillAlpha = p.tabIndicator.alpha,
                            isDark = isDark,
                            dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                            liftX = if (reduceMotion || !effectiveGlass) 0f else liftX.value,
                        )
                        val corner = CornerRadius(frame.height * 0.5f)
                        val pillTopLeft = Offset(frame.left, frame.top)
                        val pillSize = Size(frame.width, frame.height)
                        if (useApi33Lens) {
                            val t = smoothstep01(frame.lensMix)
                            val restingAlpha = p.tabIndicator.alpha * (1f - t)
                            if (restingAlpha > 0.004f) {
                                drawRoundRect(
                                    color = p.tabIndicator.copy(alpha = restingAlpha),
                                    topLeft = pillTopLeft,
                                    size = pillSize,
                                    cornerRadius = corner,
                                )
                            }
                        } else {
                            if (frame.shadowAlpha > 0.005f) {
                                drawRoundRect(
                                    color = Color.Black.copy(alpha = frame.shadowAlpha),
                                    topLeft = Offset(frame.left, frame.top + 0.5.dp.toPx()),
                                    size = pillSize,
                                    cornerRadius = corner,
                                )
                            }
                            drawRoundRect(
                                color = p.tabIndicator.copy(alpha = frame.fillAlpha),
                                topLeft = pillTopLeft,
                                size = pillSize,
                                cornerRadius = corner,
                            )
                            if (frame.highlightAlpha > 0.005f) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = frame.highlightAlpha),
                                            Color.Transparent,
                                        ),
                                        startY = frame.top,
                                        endY = frame.top + frame.height,
                                    ),
                                    topLeft = pillTopLeft,
                                    size = pillSize,
                                    cornerRadius = corner,
                                )
                            }
                            if (frame.rimAlpha > 0.005f) {
                                val rimStroke = 0.9.dp.toPx()
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = frame.rimAlpha),
                                            Color.White.copy(alpha = frame.rimAlpha * 0.25f),
                                        ),
                                        startY = frame.top,
                                        endY = frame.top + frame.height,
                                    ),
                                    topLeft = Offset(frame.left + rimStroke * 0.5f, frame.top + rimStroke * 0.5f),
                                    size = Size((frame.width - rimStroke).coerceAtLeast(1f), (frame.height - rimStroke).coerceAtLeast(1f)),
                                    cornerRadius = CornerRadius(((frame.height - rimStroke) * 0.5f).coerceAtLeast(1f)),
                                    style = Stroke(rimStroke),
                                )
                            }
                        }
                    },
            ) {
                // 未选中外区文字/图标（ClipOp.Difference）
                Box(
                    Modifier
                        .matchParentSize()
                        .drawWithContent {
                            val frame = computeVerticalNavPillFrame(
                                canvasWidth = size.width,
                                canvasHeight = size.height,
                                bleedPx = bleedDp.toPx(),
                                itemHeightPx = itemHeight.toPx(),
                                itemGapPx = itemGap.toPx(),
                                count = count,
                                position = if (reduceMotion) target.toFloat() else position.value,
                                velocityItemsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                                lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                                lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                                baseFillAlpha = p.tabIndicator.alpha,
                                isDark = isDark,
                                dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                                liftX = if (reduceMotion || !effectiveGlass) 0f else liftX.value,
                            )
                            outsideClipPath.rewind()
                            outsideClipPath.addRoundRect(
                                RoundRect(
                                    left = frame.left,
                                    top = frame.top,
                                    right = frame.left + frame.width,
                                    bottom = frame.top + frame.height,
                                    cornerRadius = CornerRadius(frame.height * 0.5f),
                                ),
                            )
                            clipPath(outsideClipPath, clipOp = ClipOp.Difference) {
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    Column(
                        Modifier
                            .matchParentSize()
                            .padding(bleedDp)
                            .selectableGroup()
                            .pointerInput(count, enabled) {
                                if (!currentEnabled) return@pointerInput
                                val lastIndex = (count - 1).coerceAtLeast(0)
                                val itemH = itemHeight.toPx().coerceAtLeast(1f)
                                val gapPx = itemGap.toPx()
                                val stepPx = (itemH + gapPx).coerceAtLeast(1f)

                                awaitEachGesture {
                                    val colW = size.width.toFloat().coerceAtLeast(1f)
                                    val colH = size.height.toFloat().coerceAtLeast(1f)
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downPos = down.position
                                    val startTab = verticalItemIndexForY(downPos.y, itemH, gapPx, count)
                                    val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, downPos) }
                                    var dragging = false
                                    var cancelled = false
                                    var lastHovered = startTab
                                    var lastPointer = downPos
                                    var prevPointerPos = downPos
                                    var prevTimeMillis = down.uptimeMillis
                                    var dragStartPos = currentTarget.toFloat()
                                    var dragAnchorY = downPos.y
                                    var squeezeDecayJob: kotlinx.coroutines.Job? = null
                                    val slop = viewConfiguration.touchSlop * 0.65f

                                    fun settleVisualsToRest() {
                                        if (currentReduceMotion) {
                                            scope.launch {
                                                lift.snapTo(0f)
                                                liftX.snapTo(0f)
                                                lens.snapTo(0f)
                                                dragSqueeze.snapTo(0f)
                                            }
                                        } else {
                                            scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f)) }
                                            scope.launch { liftX.animateTo(0f, spring(dampingRatio = 0.74f, stiffness = 270f)) }
                                            scope.launch { lens.animateTo(0f, spring(dampingRatio = 0.98f, stiffness = 145f)) }
                                            scope.launch { dragSqueeze.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 220f)) }
                                        }
                                    }

                                    if (currentEffectiveGlass && !currentReduceMotion) {
                                        scope.launch { lift.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = 440f)) }
                                        scope.launch { liftX.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = 500f)) }
                                        scope.launch { lens.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 420f)) }
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                        if (change == null) {
                                            cancelled = true
                                            break
                                        }
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        lastPointer = change.position
                                        if (!change.pressed) {
                                            if (dragging) change.consume()
                                            break
                                        }
                                        if (change.isConsumed) {
                                            cancelled = true
                                            break
                                        }
                                        val dx = change.position.x - downPos.x
                                        val dy = change.position.y - downPos.y
                                        if (!dragging && abs(dy) > slop) {
                                            if (!currentCanDrag) {
                                                cancelled = true
                                                break
                                            }
                                            if (abs(dy) >= abs(dx) * 0.8f) {
                                                dragging = true
                                                isDragging[0] = true
                                                if (startTab == currentTarget) {
                                                    dragAnchorY = downPos.y
                                                    dragStartPos = position.value
                                                } else {
                                                    dragAnchorY = change.position.y
                                                    dragStartPos = ((change.position.y / stepPx) - 0.5f).coerceIn(0f, lastIndex.toFloat())
                                                }
                                                lastHovered = dragStartPos.roundToInt().coerceIn(0, lastIndex)
                                                scrubbingIdx = lastHovered
                                                prevPointerPos = downPos
                                                prevTimeMillis = down.uptimeMillis
                                            }
                                        }
                                        if (dragging) {
                                            change.consume()
                                            val rawPos = dragStartPos + (change.position.y - dragAnchorY) / stepPx
                                            val nextPos = rubberBandVerticalNavPosition(rawPos, lastIndex)
                                            val hovered = nextPos.roundToInt().coerceIn(0, lastIndex)
                                            if (hovered != lastHovered) {
                                                lastHovered = hovered
                                                scrubbingIdx = hovered
                                                haptic.tick()
                                            }
                                            if (currentReduceMotion) {
                                                scope.launch { position.snapTo(hovered.toFloat()) }
                                            } else {
                                                scope.launch {
                                                    position.animateTo(
                                                        targetValue = nextPos,
                                                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 900f),
                                                    )
                                                }
                                                if (currentEffectiveGlass) {
                                                    val dtSec = ((change.uptimeMillis - prevTimeMillis).coerceAtLeast(4L)) / 1000f
                                                    val instVel = abs((change.position.y - prevPointerPos.y) / stepPx) / dtSec
                                                    val trackerVel = abs(tracker.calculateVelocity().y / stepPx)
                                                    val activeSpeed = maxOf(trackerVel, instVel * 0.65f)
                                                    val targetSqueeze = (activeSpeed / (activeSpeed + 3.2f)).coerceIn(0f, 1f)
                                                    scope.launch {
                                                        dragSqueeze.animateTo(
                                                            targetValue = targetSqueeze,
                                                            animationSpec = spring(dampingRatio = 0.46f, stiffness = 340f),
                                                        )
                                                    }
                                                    squeezeDecayJob?.cancel()
                                                    squeezeDecayJob = scope.launch {
                                                        delay(45)
                                                        dragSqueeze.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(dampingRatio = 0.42f, stiffness = 240f),
                                                        )
                                                    }
                                                }
                                            }
                                            prevPointerPos = change.position
                                            prevTimeMillis = change.uptimeMillis
                                        }
                                    }

                                    squeezeDecayJob?.cancel()
                                    scrubbingIdx = -1
                                    isDragging[0] = false
                                    if (cancelled) {
                                        if (currentReduceMotion) {
                                            scope.launch { position.snapTo(currentTarget.toFloat()) }
                                        } else {
                                            scope.launch {
                                                position.animateTo(currentTarget.toFloat(), spring(dampingRatio = 0.82f, stiffness = 520f))
                                            }
                                        }
                                        settleVisualsToRest()
                                    } else if (dragging) {
                                        val vel = (tracker.calculateVelocity().y / stepPx).coerceIn(-16f, 16f)
                                        val chosen = resolveVerticalNavTarget(position.value, vel, count)
                                        if (chosen != currentTarget) {
                                            if (lastHovered != chosen) haptic.tick()
                                            committedFromDrag[0] = true
                                            releaseVel[0] = vel
                                            currentOnSelect(chosen)
                                        } else {
                                            if (currentReduceMotion) {
                                                scope.launch { position.snapTo(chosen.toFloat()) }
                                            } else {
                                                scope.launch {
                                                    position.animateTo(
                                                        targetValue = chosen.toFloat(),
                                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                                                        initialVelocity = vel,
                                                    )
                                                }
                                            }
                                            settleVisualsToRest()
                                        }
                                    } else {
                                        val inBounds = lastPointer.x in (-colW * 0.1f)..(colW * 1.1f) &&
                                            lastPointer.y in (-itemH * 0.25f)..(colH + itemH * 0.25f)
                                        if (inBounds) {
                                            val tapped = verticalItemIndexForY(lastPointer.y, itemH, gapPx, count)
                                            if (tapped != currentTarget) {
                                                haptic.tick()
                                                currentOnSelect(tapped)
                                            } else {
                                                currentOnSelect(tapped)
                                                settleVisualsToRest()
                                            }
                                        } else {
                                            settleVisualsToRest()
                                        }
                                    }
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(itemGap),
                    ) {
                        items.forEachIndexed { index, item ->
                            val active = index == visualActive
                            val interaction = remember(index) { MutableInteractionSource() }
                            val rowShape = RoundedCornerShape(AbRadius.capsule)
                            SidebarNavCell(
                                item = item,
                                active = active,
                                color = inactiveColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(itemHeight)
                                    .abHoverHighlight(interaction, shape = rowShape, enabled = enabled && !active)
                                    .hoverable(interactionSource = interaction, enabled = enabled && !active)
                                    .padding(horizontal = 14.dp)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Tab
                                        this.selected = active
                                        this.contentDescription = item.label
                                        onClick {
                                            if (enabled) {
                                                if (index != target) haptic.tick()
                                                onSelect(index)
                                                true
                                            } else false
                                        }
                                    },
                            )
                        }
                    }
                }

                // 选中滑块内区主题色文字/图标（ClipOp.Intersect）
                Box(
                    Modifier
                        .matchParentSize()
                        .drawWithContent {
                            val frame = computeVerticalNavPillFrame(
                                canvasWidth = size.width,
                                canvasHeight = size.height,
                                bleedPx = bleedDp.toPx(),
                                itemHeightPx = itemHeight.toPx(),
                                itemGapPx = itemGap.toPx(),
                                count = count,
                                position = if (reduceMotion) target.toFloat() else position.value,
                                velocityItemsPerSec = if (reduceMotion || !effectiveGlass) 0f else position.velocity,
                                lift = if (reduceMotion || !effectiveGlass) 0f else lift.value,
                                lens = if (reduceMotion || !effectiveGlass) 0f else lens.value,
                                baseFillAlpha = p.tabIndicator.alpha,
                                isDark = isDark,
                                dragSqueeze = if (reduceMotion || !effectiveGlass) 0f else dragSqueeze.value,
                                liftX = if (reduceMotion || !effectiveGlass) 0f else liftX.value,
                            )
                            insideClipPath.rewind()
                            insideClipPath.addRoundRect(
                                RoundRect(
                                    left = frame.left,
                                    top = frame.top,
                                    right = frame.left + frame.width,
                                    bottom = frame.top + frame.height,
                                    cornerRadius = CornerRadius(frame.height * 0.5f),
                                ),
                            )
                            clipPath(insideClipPath, clipOp = ClipOp.Intersect) {
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    Column(
                        Modifier
                            .matchParentSize()
                            .padding(bleedDp)
                            .clearAndSetSemantics {},
                        verticalArrangement = Arrangement.spacedBy(itemGap),
                    ) {
                        items.forEachIndexed { index, item ->
                            SidebarNavCell(
                                item = item,
                                active = index == visualActive,
                                color = p.accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(itemHeight)
                                    .padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }

            // Android 13+ AGSL 实时凸镜折射层（仅飞行/拖拽帧启用，静止零开销）
            if (useApi33Lens) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val frame = computeVerticalNavPillFrame(
                                canvasWidth = size.width,
                                canvasHeight = size.height,
                                bleedPx = bleedDp.toPx(),
                                itemHeightPx = itemHeight.toPx(),
                                itemGapPx = itemGap.toPx(),
                                count = count,
                                position = position.value,
                                velocityItemsPerSec = position.velocity,
                                lift = lift.value,
                                lens = lens.value,
                                baseFillAlpha = p.tabIndicator.alpha,
                                isDark = isDark,
                                dragSqueeze = dragSqueeze.value,
                                liftX = liftX.value,
                            )
                            renderEffect = if (frame.lensMix > 0.005f && Build.VERSION.SDK_INT >= 33) {
                                ControlLensApi33.createEffect(
                                    canvasWidth = size.width,
                                    canvasHeight = size.height,
                                    frame = frame,
                                    density = density,
                                    isDark = isDark,
                                    refractionBandDp = 6.5f,
                                    refractionAmountDp = 5.5f,
                                    magnification = 0f,
                                    dispersion = 0.14f,
                                    verticalRefraction = 0.14f,
                                    verticalMagnify = 0.35f,
                                )
                            } else null
                        }
                        .drawBehind {
                            val frame = computeVerticalNavPillFrame(
                                canvasWidth = size.width,
                                canvasHeight = size.height,
                                bleedPx = bleedDp.toPx(),
                                itemHeightPx = itemHeight.toPx(),
                                itemGapPx = itemGap.toPx(),
                                count = count,
                                position = position.value,
                                velocityItemsPerSec = position.velocity,
                                lift = lift.value,
                                lens = lens.value,
                                baseFillAlpha = p.tabIndicator.alpha,
                                isDark = isDark,
                                dragSqueeze = dragSqueeze.value,
                                liftX = liftX.value,
                            )
                            if (frame.lensMix > 0.005f) {
                                drawLayer(navContentLayer)
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun SidebarNavCell(
    item: TabItem,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val targetScale = if (active) 1f else 0.94f
    val iconScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reduceMotion) tween(100, easing = AbEasing.EaseOut) else spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "sidebarIconScale",
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        val glyphModifier = Modifier.size(22.dp).graphicsLayer {
            val s = if (reduceMotion) targetScale else iconScale
            scaleX = s
            scaleY = s
        }
        val glyph = item.glyph
        if (glyph != null) {
            TabGlyphIcon(
                glyph = glyph,
                active = active,
                tint = color,
                modifier = glyphModifier,
            )
        } else {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = color,
                modifier = glyphModifier,
            )
        }
        Text(
            text = item.label,
            style = AbType.subhead.copy(
                fontSize = 14.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 11.dp),
        )
    }
}
