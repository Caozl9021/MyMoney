package io.github.mymoney.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 窗口宽度分级（参考 Material 3 / iPadOS 自适应断点）：
 * - [COMPACT] (< 600dp)：手机竖屏、窄分屏
 * - [MEDIUM] (600..839dp)：小米 Pad 8 Pro 竖屏（~748dp）或 1:1 半屏分屏
 * - [EXPANDED] (>= 840dp)：小米 Pad 8 Pro 横屏（~1120dp）或宽屏模式
 */
enum class AbWindowWidthClass { COMPACT, MEDIUM, EXPANDED }

enum class AbWindowHeightClass { COMPACT, MEDIUM, EXPANDED }

@Immutable
data class AbWindowLayout(
    val widthDp: Int,
    val heightDp: Int,
    val smallestWidthDp: Int,
    val widthClass: AbWindowWidthClass,
    val heightClass: AbWindowHeightClass,
) {
    val isTabletDevice: Boolean get() = smallestWidthDp >= 600
    val useSidebarNavigation: Boolean get() = widthClass == AbWindowWidthClass.EXPANDED
    val useDualPane: Boolean get() = widthClass == AbWindowWidthClass.EXPANDED
    val useCappedBottomDock: Boolean get() = widthClass == AbWindowWidthClass.MEDIUM
    val useCenteredConfirmCard: Boolean get() = widthClass != AbWindowWidthClass.COMPACT
    val useDualColumnConfirmSheet: Boolean get() = widthClass == AbWindowWidthClass.EXPANDED && heightDp >= 520

    val singleColumnMaxWidth: Dp
        get() = when (widthClass) {
            AbWindowWidthClass.COMPACT -> 560.dp
            AbWindowWidthClass.MEDIUM -> 660.dp
            AbWindowWidthClass.EXPANDED -> 760.dp
        }

    val wideContentMaxWidth: Dp
        get() = when (widthClass) {
            AbWindowWidthClass.COMPACT -> 560.dp
            AbWindowWidthClass.MEDIUM -> 680.dp
            AbWindowWidthClass.EXPANDED -> 1180.dp
        }
}

fun computeWindowLayout(
    widthDp: Int,
    heightDp: Int,
    smallestWidthDp: Int = minOf(widthDp, heightDp),
): AbWindowLayout {
    val w = widthDp.coerceAtLeast(1)
    val h = heightDp.coerceAtLeast(1)
    val sw = smallestWidthDp.coerceAtLeast(1)
    val widthClass = when {
        w >= 840 -> AbWindowWidthClass.EXPANDED
        w >= 600 -> AbWindowWidthClass.MEDIUM
        else -> AbWindowWidthClass.COMPACT
    }
    val heightClass = when {
        h >= 900 -> AbWindowHeightClass.EXPANDED
        h >= 480 -> AbWindowHeightClass.MEDIUM
        else -> AbWindowHeightClass.COMPACT
    }
    return AbWindowLayout(
        widthDp = w,
        heightDp = h,
        smallestWidthDp = sw,
        widthClass = widthClass,
        heightClass = heightClass,
    )
}

/**
 * 底部胶囊宽度上限计算：窄屏保持左右各 [sideMarginPx] 留白；平板竖屏封顶 [maxCapsuleWidthPx] 并居中，
 * 避免 11.2 寸宽屏下拉成超长胶囊。
 */
fun computeDockCapsuleWidthPx(
    hostWidthPx: Int,
    sideMarginPx: Int,
    maxCapsuleWidthPx: Int,
): Int {
    val marginWidth = (hostWidthPx - sideMarginPx * 2).coerceAtLeast(1)
    return minOf(marginWidth, maxCapsuleWidthPx.coerceAtLeast(1))
}

val LocalAbWindowLayout = compositionLocalOf { computeWindowLayout(412, 915, 412) }

/** 当左侧悬浮玻璃侧栏启用时为 false，页面底部无需再为底栏胶囊额外留出 ~100dp 空白。 */
val LocalHasBottomDock = compositionLocalOf { true }

@Immutable
data class TabletShortcutSignals(
    val focusSearchSeq: Int = 0,
    val escapeSeq: Int = 0,
    val navStepSeq: Int = 0,
    val navStepDelta: Int = 0,
)

val LocalTabletShortcutSignals = compositionLocalOf { TabletShortcutSignals() }

val LocalTabletSearchFocusCallback = compositionLocalOf<(Boolean) -> Unit> { {} }
