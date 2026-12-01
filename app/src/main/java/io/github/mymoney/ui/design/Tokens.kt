package io.github.mymoney.ui.design

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 设计 Token。取值参照 iOS 26/27 的语义色与 8pt 网格。
 *
 * 约定：
 * - 颜色只从这里取，页面里不允许再出现硬编码 `Color(0xFF...)`。
 * - 圆角用 [AbRadius]，间距用 [AbSpacing]，不要写魔法数字。
 */
@Immutable
data class AbPalette(
    // 文字
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val quaternaryLabel: Color,
    // 背景
    val pageBg: Color,
    val cardBg: Color,
    val elevatedBg: Color,
    val fill: Color,
    val separator: Color,
    // 玻璃（拟态）：底色 + 上亮下暗的描边
    val glassTint: Color,
    val glassHighlight: Color,
    val glassStrokeTop: Color,
    val glassStrokeBottom: Color,
    val glassShadow: Color,
    /** Tab 选中块的灰色（比 fill 深一档，压在半透明玻璃上还能看见） */
    val tabIndicator: Color,
    // 品牌 & 语义
    val accent: Color,
    val onAccent: Color,
    val red: Color,
    val green: Color,
    val barTrack: Color,
    /**
     * 支出金额的饱和暖红，略偏橙。只用于金额与图表，不替换 [red]：
     * 删除、错误、失败提示仍走 [red]，两者语义不同，不能合并。
     */
    val expense: Color,
    /** 收入金额（比 [green] 压暗一档，浅色小字号也过 4.5:1）。 */
    val income: Color,
    /** 退款金额与退款图表，独立于动态 accent，避免随壁纸变色。 */
    val refund: Color,
    /** 转账使用中性灰，避免与正文黑白或收支混淆。 */
    val transfer: Color,
    /** 账单类型图标的明亮实底，与文字同色相。 */
    val expenseIcon: Color,
    val incomeIcon: Color,
    /** 首页本月支出主卡：上浅下深的两档珊瑚底，避免整块强色。 */
    val heroSurfaceTop: Color,
    val heroSurfaceBottom: Color,
    /** 主卡上的主数字：比正文更深一档的同色相墨色，不是纯黑。 */
    val heroAmount: Color,
    /** 主卡上的次级文字（收入/结余标签、今日辅助）。 */
    val heroSecondaryLabel: Color,
    /** 主卡描边：极淡的同色相，给浅底一点边缘。 */
    val heroStroke: Color,
)

/** 浅色：纯白页面 + #F2F2F7 卡片以外的浅灰分组底（iOS systemGroupedBackground 反过来用）。 */
val LightPalette = AbPalette(
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    quaternaryLabel = Color(0x2E3C3C43),
    pageBg = Color(0xFFF7F7F7),
    cardBg = Color(0xFFFFFFFF),
    elevatedBg = Color(0xFFFFFFFF),
    fill = Color(0x0F767680),
    separator = Color(0x2E3C3C43),
    glassTint = Color(0xB8FFFFFF),
    glassHighlight = Color(0xCCFFFFFF),
    glassStrokeTop = Color(0xE6FFFFFF),
    glassStrokeBottom = Color(0x33FFFFFF),
    glassShadow = Color(0x14000000),
    tabIndicator = Color(0x1C767680),
    // 品牌 iOS 27 蓝（对比度 >= 4.5:1）
    accent = Color(0xFF0070F5),
    onAccent = Color(0xFFFFFFFF),
    red = Color(0xFFFF3B30),
    green = Color(0xFF34C759),
    barTrack = Color(0x1F767680),
    // 更偏红的暖红色，金额在浅色页面上保持可读。
    expense = Color(0xFFD93632),
    // 清亮的正绿色相，文字保持可读；图标另用更浅亮的实底。
    income = Color(0xFF078642),
    // 青蓝：白底 5.36:1，与收入和支出都能区分，且不随系统强调色漂移。
    refund = Color(0xFF0E7490),
    transfer = Color(0xFF62676D),
    expenseIcon = Color(0xFFFA5B50),
    incomeIcon = Color(0xFF39B97E),
    heroSurfaceTop = Color(0xFFFFF3EC),
    heroSurfaceBottom = Color(0xFFFFE7E9),
    heroAmount = Color(0xFF5C2A2E),
    heroSecondaryLabel = Color(0xFF7A3B40),
    heroStroke = Color(0x1FC63A47),
)

/** 深色：真黑页面（iOS 深色是 #000，不是 #121212）。 */
val DarkPalette = AbPalette(
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    quaternaryLabel = Color(0x2EEBEBF5),
    pageBg = Color(0xFF0B0B0C),
    cardBg = Color(0xFF1C1C1E),
    elevatedBg = Color(0xFF2C2C2E),
    fill = Color(0x1F767680),
    separator = Color(0x4D545458),
    glassTint = Color(0xCC1C1C1E),
    glassHighlight = Color(0x26FFFFFF),
    glassStrokeTop = Color(0x3DFFFFFF),
    glassStrokeBottom = Color(0x0DFFFFFF),
    glassShadow = Color(0x66000000),
    tabIndicator = Color(0x2E767680),
    accent = Color(0xFF54AAFF),
    onAccent = Color(0xFF052242),
    red = Color(0xFFFF453A),
    green = Color(0xFF30D158),
    barTrack = Color(0x2E767680),
    // 深色同步使用偏红暖红与柔和绿。
    expense = Color(0xFFFF7166),
    income = Color(0xFF6AE1A9),
    refund = Color(0xFF4FC3E8),
    transfer = Color(0xFFA7ABB2),
    expenseIcon = Color(0xFFFF7166),
    incomeIcon = Color(0xFF6AE1A9),
    heroSurfaceTop = Color(0xFF2B161A),
    heroSurfaceBottom = Color(0xFF241014),
    heroAmount = Color(0xFFFFD9D6),
    heroSecondaryLabel = Color(0xFFE8B9B6),
    heroStroke = Color(0x33FF8A8F),
)

object AbSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    /** 页面左右留白（inset grouped 的外边距） */
    val page = 16.dp
}

/** Shared compact density; heights remain content driven and touch targets remain 48dp. */
object AbCardDensity {
    val content = 12.dp
    val gap = 10.dp
    val rowVertical = 8.dp
    val billRowMin = 64.dp
    val icon = 34.dp
    val settingsIcon = 36.dp
    val leadingInset = AbSpacing.l + settingsIcon + AbSpacing.m
    val headerVertical = 8.dp
    val insetGroupVerticalPad = 5.dp
    val insetRowHorizontal = 8.dp
    val insetRowVertical = 3.dp
    val insetRowCorner = 16.dp
    val insetModalVerticalPad = 4.dp
    val insetModalHorizontal = 6.dp
    val insetModalVertical = 2.dp
    val insetModalCorner = 10.dp
}

/** 卡片/列表/菜单内选项选中态的中性灰柔底，与侧栏及底栏指示器同色阶。 */
val AbPalette.selectedRowBg: Color get() = tabIndicator

object AbRadius {
    val chip = 12.dp
    val row = 14.dp
    val group = 24.dp
    val card = 24.dp
    val popover = 24.dp
    val sheet = 28.dp
    val dialog = 32.dp
    val sheetFloating = 32.dp
    val capsule = 100.dp
}

object AbSize {
    /** iOS 最小触控 44pt；Android 上 48dp 更稳妥 */
    val minTouch = 48.dp
    val rowHeight = 56.dp
    val tabBarHeight = 60.dp
    val tabBarSideMargin = 36.dp
    val navBarHeight = 52.dp
    /** 列表分隔线左侧缩进（对齐文字，不切图标） */
    val separatorInset = 16.dp
    val iconSm = 18.dp
    val iconMd = 22.dp
    val iconLg = 28.dp
}

object AbMotion {
    /** 按压与选中反馈保持短促；布局展开更从容。减少动效时调用方使用0ms。 */
    const val press = 120
    const val selection = 150
    const val detail = 200
    const val pressedScale = 0.98f
    const val fast = 120
    const val normal = 220
    const val slow = 320
}

/** 分类与账户色板（16 枚高饱和 iOS 语义色，兼顾浅/深双模式下的高对比度与辨识度）。 */
val AbAccentSwatches = listOf(
    Color(0xFFE67E22), // 0: 暖琥珀橙（餐饮）
    Color(0xFFE04F5F), // 1: 柔和珊瑚粉（购物/服饰/人情）
    Color(0xFF3B82F6), // 2: 矢车菊蓝（交通/旅行/数码）
    Color(0xFF0D9488), // 3: 青黛蓝绿（居住/水电/通讯/缴费）
    Color(0xFF8B5CF6), // 4: 鸢尾紫（娱乐/游戏/会员/学习）
    Color(0xFF10B981), // 5: 森林翡翠绿（医疗/运动/育儿/宠物）
    Color(0xFFD97706), // 6: 琥珀金棕（工资/奖金/理财）
    Color(0xFF6366F1), // 7: 靛青蓝
    Color(0xFF8D6E63), // 8: 暖咖棕（咖啡茶饮）
    Color(0xFF64748B), // 9: 高级石板蓝灰（其他/未分类）
    Color(0xFFEC4899), // 10: 玫瑰粉（美妆护肤）
    Color(0xFF0EA5E9), // 11: 天空蓝（航空/旅行）
    Color(0xFF06B6D4), // 12: 湖水青（饮品/退款）
    Color(0xFF65A30D), // 13: 草木绿（买菜/生鲜）
    Color(0xFFC2410C), // 14: 焦糖棕（火锅/烤肉/美食）
    Color(0xFFA855F7), // 15: 薰衣草紫（社交/演出）
)

fun parseColorHex(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    if (clean.length != 6 && clean.length != 8) return null
    val value = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or value) else value
    return Color(argb.toInt())
}

fun Color.toHexRgb(): String {
    val r = ((red * 255f).toInt()).coerceIn(0, 255)
    val g = ((green * 255f).toInt()).coerceIn(0, 255)
    val b = ((blue * 255f).toInt()).coerceIn(0, 255)
    return String.format(java.util.Locale.US, "#%02X%02X%02X", r, g, b)
}

private val swatchRules: List<Pair<Color, List<String>>> = listOf(
    Color(0xFF64748B) to listOf("其他", "其它", "未分类"),
    Color(0xFF8D6E63) to listOf("咖啡", "奶茶", "茶饮", "饮品"),
    Color(0xFFE67E22) to listOf("餐饮", "三餐", "早餐", "午餐", "晚餐", "夜宵", "外卖", "食", "零食", "饭", "饮料", "酒水", "买菜"),
    Color(0xFFEC4899) to listOf("美妆", "美容", "护肤", "彩妆", "理发"),
    Color(0xFFE04F5F) to listOf("购物", "日用", "超市", "百货", "网购", "电商", "商场", "逛街", "快递", "服饰", "衣", "鞋", "包", "人情", "礼物", "礼金", "红包"),
    Color(0xFF3B82F6) to listOf("交通", "公交", "地铁", "高铁", "火车", "通勤", "打车", "出租车", "网约", "滴滴", "加油", "停车", "油费", "充电桩", "保养", "洗车", "数码", "电子", "手机", "电脑", "电器"),
    Color(0xFF0EA5E9) to listOf("旅行", "机票", "酒店", "旅游", "门票"),
    Color(0xFF0D9488) to listOf("居住", "家", "装修", "房租", "房贷", "物业", "水电", "电费", "燃气", "暖", "通讯", "话费", "宽带", "流量", "缴费", "账单", "手续费"),
    Color(0xFF8B5CF6) to listOf("娱乐", "电影", "演出", "KTV", "游戏", "电竞", "会员", "订阅", "软件", "学习", "课程", "书", "教育", "培训"),
    Color(0xFF10B981) to listOf("医疗", "门诊", "药", "体检", "看病", "齿科", "健身", "运动", "体育", "育儿", "孩子", "母婴", "奶粉", "宠物", "猫", "狗"),
    Color(0xFFD97706) to listOf("工资", "薪", "兼职", "副业", "报酬", "奖金", "奖", "理财", "基金", "股票", "利息", "收益", "报销"),
    Color(0xFF0E7490) to listOf("退款", "返现"),
    Color(0xFF64748B) to listOf("转账"),
)

/** 按自定义配色或语义稳定取色，未命中预设语义的自定义分类在前 15 个彩色色板内哈希。 */
fun swatchFor(name: String, fallbackIndex: Int = 0): Color {
    if (name.isEmpty()) return AbAccentSwatches[fallbackIndex % AbAccentSwatches.size]
    parseColorHex(io.github.mymoney.data.LedgerConfig.customColorHex(name))?.let { return it }
    swatchRules.firstOrNull { (_, words) -> words.any { it in name } }?.let { return it.first }
    val customPalette = AbAccentSwatches.filterIndexed { index, _ -> index != 9 }
    var h = 0
    for (c in name) h = h * 31 + c.code
    return customPalette[((h % customPalette.size) + customPalette.size) % customPalette.size]
}

val LocalAbPalette = compositionLocalOf { LightPalette }

val LocalReduceTransparency = compositionLocalOf { false }

val LocalInModalSurface = compositionLocalOf { false }

val LocalSurfaceColor = compositionLocalOf { Color.Unspecified }

/**
 * 连续通透度映射到实时模糊半径（`0f` 厚雾磨砂 → `0.65f` 默认平衡 → `1f` 清亮透光），
 * 让高通透度在降低遮罩同时微收模糊厚度，避免前景把下方文字完全糊白。
 */
internal fun glassBlurRadiusDp(
    clarity: Float,
    baseDp: Float,
    minDp: Float,
    maxDp: Float,
): Float {
    val c = clarity.coerceIn(0f, 1f)
    return if (c <= 0.65f) {
        val t = c / 0.65f
        maxDp + (baseDp - maxDp) * t
    } else {
        val t = (c - 0.65f) / 0.35f
        baseDp + (minDp - baseDp) * t
    }
}

/**
 * 连续通透度映射到表面不透明度（`0f` 雾面高对比 → `1f` 清透），
 * 覆盖无模糊兜底与有背景模糊采样两类基线，保证任意调节下平滑单调且不反转。
 */
internal fun glassSurfaceAlpha(
    baseLight: Float,
    baseDark: Float,
    isDark: Boolean,
    clarity: Float,
): Float {
    val c = clarity.coerceIn(0f, 1f)
    val base = if (isDark) baseDark else baseLight
    val tinted = if (isDark) 0.94f else 0.96f
    val clear = if (base <= 0.65f) {
        (base * 0.45f).coerceAtLeast(if (isDark) 0.24f else 0.20f)
    } else {
        (base - 0.28f).coerceAtLeast(if (isDark) 0.46f else 0.50f)
    }.coerceAtMost(base)
    return if (c <= 0.65f) {
        val t = c / 0.65f
        tinted + (base - tinted) * t
    } else {
        val t = (c - 0.65f) / 0.35f
        base + (clear - base) * t
    }
}

/**
 * iOS 26/27 对角线镜面边缘高光画刷：左上角与右下角亮边微闪、中段清透过渡，
 * 避免使用深灰/黑实线边框造成的“色块包黑框”廉价感。
 */
internal fun liquidSpecularRimBrush(
    isDark: Boolean,
    alphaScale: Float = 1f,
): androidx.compose.ui.graphics.Brush {
    val s = alphaScale.coerceIn(0f, 1.5f)
    return androidx.compose.ui.graphics.Brush.linearGradient(
        0.0f to androidx.compose.ui.graphics.Color.White.copy(alpha = ((if (isDark) 0.36f else 0.88f) * s).coerceIn(0f, 1f)),
        0.48f to androidx.compose.ui.graphics.Color.White.copy(alpha = ((if (isDark) 0.06f else 0.18f) * s).coerceIn(0f, 1f)),
        1.0f to androidx.compose.ui.graphics.Color.White.copy(alpha = ((if (isDark) 0.20f else 0.54f) * s).coerceIn(0f, 1f)),
    )
}

/** Preserve the normal dock size while making room for enlarged labels. */
fun dockHeightForFontScale(fontScale: Float) =
    AbSize.tabBarHeight + ((fontScale - 1.3f).coerceAtLeast(0f) * 28f).dp

@androidx.compose.runtime.Composable
fun dockHeight() = dockHeightForFontScale(androidx.compose.ui.platform.LocalDensity.current.fontScale)

/** Semantic vertical rhythm. Container owns outer gaps; rows own their inner padding. */
object AbLayout {
    val pageTop = 12.dp
    val pageBottom = 16.dp
    val cardGap = AbCardDensity.gap
    val groupGap = 16.dp
    val headingGap = 8.dp
    val fieldGap = 8.dp
    val captionGap = 4.dp
    val actionGap = 16.dp
}
