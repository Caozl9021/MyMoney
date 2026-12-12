package io.github.mymoney.ui

import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.mymoney.R
import io.github.mymoney.capture.CaptureModeManager
import io.github.mymoney.data.AppDb
import io.github.mymoney.data.BillEntity
import io.github.mymoney.data.StatisticsDrilldown
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbSize
import io.github.mymoney.ui.design.LiquidGlassSidebar
import io.github.mymoney.ui.design.LiquidTabBar
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalAbWindowLayout
import io.github.mymoney.ui.design.LocalHasBottomDock
import io.github.mymoney.ui.design.LocalLiquidGlassEnabled
import io.github.mymoney.ui.design.LocalPredictiveBackEnabled
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.LocalReduceTransparency
import io.github.mymoney.ui.design.LocalTabletSearchFocusCallback
import io.github.mymoney.ui.design.LocalTabletShortcutSignals
import io.github.mymoney.ui.design.LocalTopNavCapsuleClearance
import io.github.mymoney.ui.design.SlideSubPage
import io.github.mymoney.ui.design.TabGlyph
import io.github.mymoney.ui.design.TabItem
import io.github.mymoney.ui.design.TabletShortcutSignals
import io.github.mymoney.ui.design.computeDockCapsuleWidthPx
import io.github.mymoney.ui.design.createLiquidGlassTabBar
import io.github.mymoney.ui.design.dockHeight
import kotlinx.coroutines.launch

/**
 * 主界面。
 *
 * 这里**刻意不用** `setContent` 单根 ComposeView，而是手搭一个 FrameLayout：
 *
 * ```
 * FrameLayout
 *  ├─ ComposeView A（整页内容，作为采样源）
 *  └─ LiquidGlassTabBar（真玻璃胶囊 + 只画图标的 ComposeView B）   ← Android 13+
 *     └─ 或 ComposeView C（Compose 假玻璃兜底）                    ← Android 12 及以下
 * ```
 *
 * 原因：`LiquidGlassView` 的折射是把采样源 ViewGroup 重新录进 RenderNode，再按胶囊
 * 形状做像素偏移 + 色散。采样源与玻璃必须是兄弟节点；玻璃长在采样源内部会自我反馈
 * （详见 `ui/design/LiquidGlassTabBar.kt` 的类注释）。
 */
class MainActivity : ComponentActivity() {

    private val foregroundRefreshRate by lazy { ForegroundRefreshRate(window) }

    override fun onResume() {
        super.onResume()
        foregroundRefreshRate.resume()
        // 用户经常是「去系统设置授权 → 返回应用」：回来时重算一次通道，别让授权前后的旧判定
        // 继续跑（真机上出现过授权后仍按无授权走 root 读通知）。reconcile 幂等，且读的是缓存。
        CaptureModeManager.reconcile(this)
    }

    override fun onPause() {
        foregroundRefreshRate.pause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        foregroundRefreshRate.focusChanged(hasFocus)
    }

    private var isTabletShell = false
    private var activeTabs: List<MainTab> = phoneMainTabs

    /** Tab 索引提到 Activity 层级：内容 ComposeView 与玻璃上的图标 ComposeView 共享它 */
    private val tabState = mutableIntStateOf(0)
    private val requestAdd = mutableIntStateOf(0)
    private val requestQuickAdd = mutableIntStateOf(0)
    private val requestPending = mutableIntStateOf(0)
    private val closeDetailsRequest = mutableIntStateOf(0)
    private val clearDrilldownRequest = mutableIntStateOf(0)
    private val editorVisible = mutableStateOf(false)
    private val isExpandedWindow = mutableStateOf(false)
    private val focusSearchSeq = mutableIntStateOf(0)
    private val escapeSeq = mutableIntStateOf(0)
    private val navStepSeq = mutableIntStateOf(0)
    private val navStepDelta = mutableIntStateOf(0)
    private val toggleSidebarSeq = mutableIntStateOf(0)
    private val billsSearchFocused = mutableStateOf(false)
    // One-shot UI intent: deliberately not saved/replayed across Activity recreation.
    private val settingsRootRequest = mutableStateOf<Long?>(null)
    private var settingsRootSequence = 0L

    private fun consumeWidgetRoute(intent: android.content.Intent?) {
        val action = intent?.action ?: return
        when (action) {
            io.github.mymoney.systems.SystemIntegration.ACTION_ADD_BILL -> {
                tabState.intValue = activeTabs.indexOf(MainTab.BILLS).takeIf { it >= 0 } ?: 0
                requestAdd.intValue++
                intent.action = null
            }
            io.github.mymoney.systems.SystemIntegration.ACTION_OPEN_STATS -> {
                tabState.intValue = activeTabs.indexOf(MainTab.STATS).coerceAtLeast(0)
                closeDetailsRequest.intValue++
                intent.action = null
            }
            io.github.mymoney.systems.SystemIntegration.ACTION_OPEN_ASSETS -> {
                tabState.intValue = activeTabs.indexOf(MainTab.ASSETS).coerceAtLeast(0)
                closeDetailsRequest.intValue++
                intent.action = null
            }
            io.github.mymoney.systems.SystemIntegration.ACTION_OPEN_PENDING -> {
                tabState.intValue = activeTabs.indexOf(MainTab.BILLS).takeIf { it >= 0 } ?: 0
                requestPending.intValue++
                intent.action = null
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeWidgetRoute(intent)
        consumeJoinLink(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val configured = CaptureModeManager.state.value.configured
            if (event.isCtrlPressed || event.isMetaPressed) {
                if (configured && !editorVisible.value) {
                    when (event.keyCode) {
                        KeyEvent.KEYCODE_N -> {
                            requestQuickAdd.intValue++
                            return true
                        }
                        KeyEvent.KEYCODE_F -> {
                            val billsIdx = activeTabs.indexOf(MainTab.BILLS)
                            if (billsIdx >= 0) {
                                if (tabState.intValue != billsIdx) tabState.intValue = billsIdx
                                focusSearchSeq.intValue++
                                return true
                            }
                        }
                        KeyEvent.KEYCODE_B -> {
                            if (isExpandedWindow.value) {
                                toggleSidebarSeq.intValue++
                                return true
                            }
                        }
                        KeyEvent.KEYCODE_1 -> return selectTabByShortcut(0)
                        KeyEvent.KEYCODE_2 -> return selectTabByShortcut(1)
                        KeyEvent.KEYCODE_3 -> return selectTabByShortcut(2)
                        KeyEvent.KEYCODE_4 -> return selectTabByShortcut(3)
                        KeyEvent.KEYCODE_5 -> return selectTabByShortcut(4)
                    }
                }
            } else if (configured && !editorVisible.value && isExpandedWindow.value) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_ESCAPE -> {
                        escapeSeq.intValue++
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (activeTabs.getOrNull(tabState.intValue) == MainTab.BILLS && !billsSearchFocused.value) {
                            navStepDelta.intValue = -1
                            navStepSeq.intValue++
                            return true
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (activeTabs.getOrNull(tabState.intValue) == MainTab.BILLS && !billsSearchFocused.value) {
                            navStepDelta.intValue = 1
                            navStepSeq.intValue++
                            return true
                        }
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun selectTabByShortcut(index: Int): Boolean {
        if (index !in activeTabs.indices) return false
        if (activeTabs[index] == MainTab.BILLS) clearDrilldownRequest.intValue++
        if (tabState.intValue != index) {
            tabState.intValue = index
        } else if (activeTabs[index] == MainTab.SETTINGS) {
            settingsRootRequest.value = ++settingsRootSequence
        }
        return true
    }

    /**
     * `mymoney://join?invite=…`：把整串邀请放进内存，等「家庭同步与备份」页取走。
     *
     * 走深链而不是让用户手打，是因为邀请串带一次性授权码，200 字符在手机上粘贴极易出错。
     */
    private fun consumeJoinLink(intent: android.content.Intent?) {
        if (intent == null || intent.action != android.content.Intent.ACTION_VIEW) return
        val data = intent.data ?: return
        if (!data.scheme.equals("mymoney", ignoreCase = true)) return
        if (!data.host.equals("join", ignoreCase = true)) return
        val invite = data.getQueryParameter("invite")?.trim().orEmpty()
        if (invite.isEmpty()) return
        io.github.mymoney.data.rulesync.PendingInviteText.put(invite)
        intent.action = null
        intent.data = null
        tabState.intValue = activeTabs.indexOf(MainTab.SETTINGS).coerceAtLeast(0)
        settingsRootRequest.value = ++settingsRootSequence
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 全屏到边：状态栏 / 导航栏都透明，页面自己用 insets 让位。
        // 不这么做（尤其 Android 15 强制 edge-to-edge 之后）系统会在底部导航栏位置
        // 画一层对比度 scrim，看起来就像一条旧版 NavigationBar 的底色。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        // ConfirmSheet handles IME insets inside the edge-to-edge viewport. Do not
        // let the platform also pan the entire window when an editor takes focus.
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        CaptureModeManager.init(this)

        isTabletShell = resources.configuration.smallestScreenWidthDp >= 600
        activeTabs = if (isTabletShell) tabletMainTabs else phoneMainTabs
        val dockItems = activeTabs.map { tabItemFor(it, isTabletShell) }
        isExpandedWindow.value = resources.configuration.screenWidthDp >= 840

        val savedTabName = savedInstanceState?.getString("selectedTabName")
        val restoredTab = savedTabName?.let { name -> runCatching { MainTab.valueOf(name) }.getOrNull() }
        tabState.intValue = restoredTab?.let { activeTabs.indexOf(it).takeIf { idx -> idx >= 0 } }
            ?: savedInstanceState?.getInt("selectedTab", 0)?.coerceIn(activeTabs.indices)
            ?: 0
        requestAdd.intValue = savedInstanceState?.getInt("requestAdd", 0) ?: 0
        requestPending.intValue = savedInstanceState?.getInt("requestPending", 0) ?: 0
        if (savedInstanceState == null) {
            consumeWidgetRoute(intent)
            consumeJoinLink(intent)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val select: (Int) -> Unit = { next ->
            val clamped = next.coerceIn(activeTabs.indices)
            if (activeTabs[clamped] == MainTab.BILLS) clearDrilldownRequest.intValue++
            if (clamped != tabState.intValue) tabState.intValue = clamped
            else if (activeTabs[clamped] == MainTab.SETTINGS) settingsRootRequest.value = ++settingsRootSequence
        }

        val root = FrameLayout(this)

        val contentView = ComposeView(this).apply {
            id = R.id.main_content
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent { MyMoneyTheme { AppContent(
                tabState = tabState,
                requestAdd = requestAdd.intValue,
                requestQuickAdd = requestQuickAdd.intValue,
                requestPending = requestPending.intValue,
                closeDetailsRequest = closeDetailsRequest.intValue,
                clearDrilldownRequest = clearDrilldownRequest.intValue,
                settingsRootRequest = settingsRootRequest.value,
                shortcutSignals = TabletShortcutSignals(
                    focusSearchSeq = focusSearchSeq.intValue,
                    escapeSeq = escapeSeq.intValue,
                    navStepSeq = navStepSeq.intValue,
                    navStepDelta = navStepDelta.intValue,
                ),
                toggleSidebarSeq = toggleSidebarSeq.intValue,
                onBillsSearchFocusChanged = { billsSearchFocused.value = it },
                onTriggerSettingsRoot = { settingsRootRequest.value = ++settingsRootSequence },
                onSettingsRootHandled = { handled ->
                    if (settingsRootRequest.value == handled) settingsRootRequest.value = null
                },
                onEditorVisibilityChanged = { editorVisible.value = it },
            ) } }
        }
        root.addView(
            contentView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val glassBar = createLiquidGlassTabBar(
            activity = this,
            source = contentView,
            tabState = tabState,
            items = dockItems,
            onSelect = select,
        )
        val dockView: View
        if (glassBar != null) {
            dockView = glassBar
            // 高度 / 左右留白共用 AbSize，底部 16dp + 导航条 inset 在构造函数里设好
            root.addView(glassBar)
        } else {
            // API < 33：库内部不建 impl（只剩透明壳），退回原来的 Compose 假玻璃。
            // 关键：这一层只能占胶囊那么大。若铺满全屏，ComposeView 会把整屏的触摸
            // 都吃掉，页面就点不动了。
            val density = resources.displayMetrics.density
            val barHeight = (AbSize.tabBarHeight.value * density).toInt()
            val side = (AbSize.tabBarSideMargin.value * density).toInt()
            val bottom = (16f * density).toInt()

            val fallbackBar = ComposeView(this).apply {
                id = R.id.dock_tabs
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
                )
                setContent {
                    MyMoneyTheme {
                        val adaptiveHeight = dockHeight()
                        val host = this@apply
                        androidx.compose.runtime.SideEffect {
                            val params = host.layoutParams
                            val target = (adaptiveHeight.value * density).toInt()
                            if (params != null && params.height != target) {
                                params.height = target
                                host.layoutParams = params
                            }
                        }
                        LiquidTabBar(
                            items = dockItems,
                            selected = tabState.intValue,
                            onSelect = select,
                        )
                    }
                }
            }
            dockView = fallbackBar
            // 假玻璃兜底的胶囊阴影：View 级 elevation（ComposeView 自己画的内容
            // 不会带投影，所以挂在外层 FrameLayout 上）。真玻璃则使用独立的位图阴影层。
            fallbackBar.elevation = 5f * density
            fallbackBar.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                    val radius = view.height / 2f
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
            fallbackBar.clipToOutline = false
            root.addView(
                fallbackBar,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    barHeight,
                    Gravity.BOTTOM,
                ).apply {
                    leftMargin = side
                    rightMargin = side
                    bottomMargin = bottom
                },
            )
            ViewCompat.setOnApplyWindowInsetsListener(fallbackBar) { v, insets ->
                val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                (v.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                    val target = bottom + navBottom
                    if (lp.bottomMargin != target) {
                        lp.bottomMargin = target
                        v.layoutParams = lp
                    }
                }
                insets
            }
        }

        val updateDockGeometry: (Int) -> Unit = { hostWidthPx ->
            if (hostWidthPx > 0) {
                val density = resources.displayMetrics.density
                val expanded = (hostWidthPx / density) >= 840f
                if (isExpandedWindow.value != expanded) {
                    isExpandedWindow.value = expanded
                }
                if (glassBar != null) {
                    glassBar.updateHostWidth(hostWidthPx)
                } else {
                    val side = (AbSize.tabBarSideMargin.value * density).toInt()
                    val maxCapsulePx = (450f * density).toInt()
                    val capped = (hostWidthPx - side * 2) > maxCapsulePx
                    val targetWidth = if (capped) {
                        computeDockCapsuleWidthPx(hostWidthPx, side, maxCapsulePx)
                    } else {
                        FrameLayout.LayoutParams.MATCH_PARENT
                    }
                    val targetMargin = if (capped) 0 else side
                    val targetGravity = if (capped) Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL else Gravity.BOTTOM
                    (dockView.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                        if (lp.width != targetWidth ||
                            lp.leftMargin != targetMargin ||
                            lp.rightMargin != targetMargin ||
                            lp.gravity != targetGravity
                        ) {
                            lp.width = targetWidth
                            lp.leftMargin = targetMargin
                            lp.rightMargin = targetMargin
                            lp.gravity = targetGravity
                            dockView.layoutParams = lp
                        }
                    }
                }
            }
        }
        var lastRootWidth = -1
        root.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            if (view.width > 0 && view.width != lastRootWidth) {
                lastRootWidth = view.width
                updateDockGeometry(view.width)
            }
        }
        root.post {
            if (root.width > 0) {
                lastRootWidth = root.width
                updateDockGeometry(root.width)
            }
        }

        val syncDockVisibility = {
            val mode = CaptureModeManager.state.value.mode
            dockView.visibility = if (isExpandedWindow.value || editorVisible.value || mode == null) {
                View.GONE
            } else {
                View.VISIBLE
            }
        }

        // The choice screen lives in the content source; hide the sibling native dock as well.
        // No extra full-screen overlay is retained after choosing a mode.
        syncDockVisibility()
        lifecycleScope.launch {
            snapshotFlow { editorVisible.value to isExpandedWindow.value }.collect { syncDockVisibility() }
        }
        setContentView(root)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                CaptureModeManager.state.collect { syncDockVisibility() }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("selectedTab", tabState.intValue)
        outState.putString("selectedTabName", activeTabs.getOrElse(tabState.intValue) { MainTab.HOME }.name)
        outState.putInt("requestAdd", requestAdd.intValue)
        outState.putInt("requestPending", requestPending.intValue)
        super.onSaveInstanceState(outState)
    }
}

private enum class MainTab { HOME, STATS, BILLS, ASSETS, SETTINGS }

private val phoneMainTabs = listOf(MainTab.HOME, MainTab.STATS, MainTab.ASSETS, MainTab.SETTINGS)
private val tabletMainTabs = listOf(MainTab.HOME, MainTab.STATS, MainTab.BILLS, MainTab.ASSETS, MainTab.SETTINGS)

private fun tabItemFor(tab: MainTab, isTablet: Boolean): TabItem = when (tab) {
    MainTab.HOME -> TabItem(if (isTablet) "总览" else "首页", AbIcons.Home, TabGlyph.HOME)
    MainTab.STATS -> TabItem(if (isTablet) "分析" else "统计", AbIcons.Chart, TabGlyph.PIE)
    MainTab.BILLS -> TabItem("明细", AbIcons.List, TabGlyph.LIST)
    MainTab.ASSETS -> TabItem("资产", AbIcons.Wallet, TabGlyph.CARD)
    MainTab.SETTINGS -> TabItem("设置", AbIcons.Settings, TabGlyph.SETTINGS)
}

@Composable
private fun AppContent(
    tabState: MutableIntState,
    requestAdd: Int,
    requestQuickAdd: Int,
    requestPending: Int,
    closeDetailsRequest: Int,
    clearDrilldownRequest: Int,
    settingsRootRequest: Long?,
    shortcutSignals: TabletShortcutSignals,
    toggleSidebarSeq: Int,
    onBillsSearchFocusChanged: (Boolean) -> Unit,
    onTriggerSettingsRoot: () -> Unit,
    onSettingsRootHandled: (Long) -> Unit,
    onEditorVisibilityChanged: (Boolean) -> Unit,
) {
    // Outgoing AnimatedContent pages may dispose after the incoming editor opens.
    // Track each page independently so an old page cannot unhide the sibling dock.
    val editors = remember { mutableStateMapOf<Int, Boolean>() }
    val editorChanged: (Int, Boolean) -> Unit = { page, visible ->
        editors[page] = visible
        onEditorVisibilityChanged(editors.values.any { it })
    }
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        io.github.mymoney.data.update.AppUpdateStore.init(context.applicationContext)
        io.github.mymoney.data.update.AppUpdateStore.silentCheckIfDue()
    }
    AppUpdateDialog()
    val p = LocalAbPalette.current
    val reduceMotion = LocalReduceMotion.current
    val windowLayout = LocalAbWindowLayout.current
    val activeTabs = remember(windowLayout.isTabletDevice) {
        if (windowLayout.isTabletDevice) tabletMainTabs else phoneMainTabs
    }
    val activeTabItems = remember(windowLayout.isTabletDevice) {
        activeTabs.map { tabItemFor(it, windowLayout.isTabletDevice) }
    }
    val hasBillsTab = MainTab.BILLS in activeTabs
    val billsTabIndex = activeTabs.indexOf(MainTab.BILLS)
    val homeTabIndex = activeTabs.indexOf(MainTab.HOME).coerceAtLeast(0)
    val statsTabIndex = activeTabs.indexOf(MainTab.STATS).coerceAtLeast(0)
    val assetsTabIndex = activeTabs.indexOf(MainTab.ASSETS).coerceAtLeast(0)
    val settingsTabIndex = activeTabs.indexOf(MainTab.SETTINGS).coerceAtLeast(0)

    val tab = tabState.intValue.coerceIn(activeTabs.indices)
    val currentTab = activeTabs[tab]
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    var detailScope by rememberSaveable { mutableStateOf<StatisticsDrilldown?>(null) }
    var detailAddRequest by rememberSaveable { mutableIntStateOf(0) }
    var pendingFilter by rememberSaveable { mutableStateOf(false) }
    var uncategorizedFilter by rememberSaveable { mutableStateOf(false) }
    var pendingDateStart by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDateEnd by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDateType by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRouteFilter by rememberSaveable { mutableStateOf<TabletBillRouteFilter?>(null) }
    var detailOriginTabName by rememberSaveable { mutableStateOf(MainTab.STATS.name) }
    val pendingDateFilter = remember(pendingDateStart, pendingDateEnd, pendingDateType) {
        val s = pendingDateStart
        val e = pendingDateEnd
        if (s != null && e != null) Triple(s, e, pendingDateType) else null
    }
    var consumedAddRequest by rememberSaveable { mutableIntStateOf(0) }
    var consumedQuickAddRequest by rememberSaveable { mutableIntStateOf(0) }
    var consumedPendingRequest by rememberSaveable { mutableIntStateOf(0) }
    var consumedCloseDetails by rememberSaveable { mutableIntStateOf(0) }
    var consumedClearDrilldown by rememberSaveable { mutableIntStateOf(0) }
    var quickEditorSource by rememberSaveable { mutableStateOf<String?>(null) }
    var quickEditorTime by rememberSaveable { mutableStateOf(0L) }
    var rootEditingBill by remember { mutableStateOf<BillEntity?>(null) }
    var rootTransferBill by remember { mutableStateOf<BillEntity?>(null) }
    var retainedRootTransferBill by remember { mutableStateOf<BillEntity?>(null) }
    if (rootTransferBill != null) retainedRootTransferBill = rootTransferBill
    var navDockedTop by rememberSaveable { mutableStateOf(false) }
    var handledToggleSidebarSeq by remember { mutableIntStateOf(toggleSidebarSeq) }
    LaunchedEffect(toggleSidebarSeq) {
        if (toggleSidebarSeq != handledToggleSidebarSeq) {
            handledToggleSidebarSeq = toggleSidebarSeq
            if (toggleSidebarSeq > 0) navDockedTop = !navDockedTop
        }
    }

    LaunchedEffect(quickEditorSource, rootEditingBill, rootTransferBill) {
        editorChanged(99, quickEditorSource != null || rootEditingBill != null || rootTransferBill != null)
    }

    LaunchedEffect(requestAdd, hasBillsTab) {
        if (requestAdd != 0 && requestAdd != consumedAddRequest) {
            consumedAddRequest = requestAdd
            detailAddRequest = requestAdd
            detailScope = null
            if (hasBillsTab) {
                tabState.intValue = billsTabIndex
            } else {
                detailsOpen = true
            }
        }
    }
    LaunchedEffect(requestQuickAdd, hasBillsTab) {
        if (requestQuickAdd != 0 && requestQuickAdd != consumedQuickAddRequest) {
            consumedQuickAddRequest = requestQuickAdd
            if (windowLayout.isTabletDevice) {
                quickEditorTime = System.currentTimeMillis()
                quickEditorSource = "io.github.mymoney.manual.${java.util.UUID.randomUUID()}"
            } else {
                detailAddRequest++
                detailScope = null
                detailsOpen = true
            }
        }
    }
    LaunchedEffect(requestPending, hasBillsTab) {
        if (requestPending != 0 && requestPending != consumedPendingRequest) {
            consumedPendingRequest = requestPending
            detailScope = null
            pendingFilter = true
            if (hasBillsTab) {
                tabState.intValue = billsTabIndex
            } else {
                detailsOpen = true
            }
        }
    }
    LaunchedEffect(closeDetailsRequest) {
        if (closeDetailsRequest != 0 && closeDetailsRequest != consumedCloseDetails) {
            consumedCloseDetails = closeDetailsRequest
            if (detailsOpen) detailsOpen = false
            detailScope = null
        }
    }
    LaunchedEffect(clearDrilldownRequest) {
        if (clearDrilldownRequest != 0 && clearDrilldownRequest != consumedClearDrilldown) {
            consumedClearDrilldown = clearDrilldownRequest
            detailScope = null
        }
    }

    // 明细是「压在 Tab 之上的整页」，但胶囊 Tab 栏仍然可见（iOS 的推入页观感），
    // 所以这里不再按 detailsOpen 直接隐藏 dock；只有明细内部的弹层/子页才隐藏，
    // 由 BillsScreen 的 onEditorVisibilityChanged 上报。
    var lastTab by remember { mutableIntStateOf(tab) }
    LaunchedEffect(tab) {
        if (tab != lastTab) {
            lastTab = tab
            // 切页时把明细收掉，否则它会继续压在新 Tab 上，看起来像「串页」。
            if (detailsOpen) detailsOpen = false
            if (activeTabs[tab] != MainTab.BILLS) detailScope = null
        }
    }
    val backPixels = RememberBackPixels()
    val predictiveBack = LocalPredictiveBackEnabled.current
    var detailPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    val navigationScope = rememberCoroutineScope()
    var openingDetails by remember { mutableStateOf(false) }
    fun openDetails(scope: StatisticsDrilldown? = null) {
        if (hasBillsTab) {
            detailScope = scope
            detailAddRequest = 0
            tabState.intValue = billsTabIndex
            return
        }
        if (openingDetails || detailsOpen) return
        if (!predictiveBack) {
            detailScope = scope
            detailAddRequest = 0
            detailsOpen = true
            return
        }
        openingDetails = true
        navigationScope.launch {
            try { detailPreview = backPixels.snapshot(); detailScope = scope; detailAddRequest = 0; detailsOpen = true }
            finally { openingDetails = false }
        }
    }
    val tabStates = rememberSaveableStateHolder()
    var captureSettingsDestination by rememberSaveable {
        mutableStateOf<CaptureSettingsDestination?>(null)
    }
    val captureState by CaptureModeManager.state.collectAsStateWithLifecycle()

    val bills by remember { AppDb.get(context).bills().observeRecent() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val drilldownReturnIndex = remember(detailOriginTabName, activeTabs) {
        val origin = runCatching { MainTab.valueOf(detailOriginTabName) }.getOrDefault(MainTab.STATS)
        activeTabs.indexOf(origin).takeIf { it >= 0 } ?: statsTabIndex
    }

    // 下钻进入明细 Tab 时，系统返回优先退回发起页（分析或总览）
    ActiveBackHandler(
        enabled = captureState.configured && hasBillsTab && currentTab == MainTab.BILLS && detailScope != null,
    ) {
        detailScope = null
        tabState.intValue = drilldownReturnIndex
    }
    // 返回 / 侧滑：非首页 → 回首页；已在首页 → 交给系统退出（符合 Android 惯例）
    ActiveBackHandler(
        enabled = captureState.configured &&
            !(hasBillsTab && currentTab == MainTab.BILLS && detailScope != null) &&
            tab != homeTabIndex,
    ) { tabState.intValue = homeTabIndex }

    val hasBottomDock = !windowLayout.useSidebarNavigation
    val morphProgress by animateFloatAsState(
        targetValue = if (windowLayout.useSidebarNavigation && navDockedTop) 1f else 0f,
        animationSpec = if (reduceMotion) tween(130, easing = AbEasing.EaseOut)
        else spring(dampingRatio = 0.86f, stiffness = 310f),
        label = "tablet-nav-morph",
    )
    val clampedMorph = morphProgress.coerceIn(0f, 1f)
    val sidebarInset = if (!windowLayout.useSidebarNavigation) 0.dp else 224.dp * (1f - clampedMorph)
    val topCapsuleClearance = if (!windowLayout.useSidebarNavigation) 0.dp else 54.dp * clampedMorph

    CompositionLocalProvider(
        LocalHasBottomDock provides hasBottomDock,
        LocalTopNavCapsuleClearance provides topCapsuleClearance,
        LocalTabletShortcutSignals provides shortcutSignals,
        LocalTabletSearchFocusCallback provides onBillsSearchFocusChanged,
    ) {
        AnimatedContent(
            targetState = captureState.configured,
            transitionSpec = {
                val ease = AbEasing.EaseOut
                fadeIn(tween(if (reduceMotion) 120 else 190, easing = ease)) togetherWith
                    fadeOut(tween(if (reduceMotion) 90 else 140, easing = ease))
            },
            label = "onboarding-gate",
            modifier = Modifier.fillMaxSize(),
        ) { configured ->
            if (!configured) {
                CaptureModeScreen(onOrdinarySetup = {
                    captureSettingsDestination = CaptureSettingsDestination.AUTOMATION
                    tabState.intValue = settingsTabIndex
                    CaptureModeManager.prepareOrdinarySetup(context)
                })
            } else {
                val sidebarBackdrop = rememberGraphicsLayer()
                val modalBackdrop = rememberGraphicsLayer()
                var rootOrigin by remember { mutableStateOf(Offset.Zero) }
                val density = LocalDensity.current
                val glassEnabled = LocalLiquidGlassEnabled.current && !LocalReduceTransparency.current
                val sampleSidebarBackdrop = windowLayout.useSidebarNavigation &&
                    Build.VERSION.SDK_INT >= 31 && glassEnabled
                val sampleModalBackdrop = Build.VERSION.SDK_INT >= 31 &&
                    glassEnabled && (quickEditorSource != null || rootEditingBill != null)
                val rootModalOpen = windowLayout.useCenteredConfirmCard &&
                    (quickEditorSource != null || rootEditingBill != null)
                val modalBgBlurDp by animateFloatAsState(
                    targetValue = if (rootModalOpen && glassEnabled && !reduceMotion && Build.VERSION.SDK_INT >= 31) 6f else 0f,
                    animationSpec = tween(if (rootModalOpen) 200 else 160, easing = AbEasing.EaseOut),
                    label = "root-modal-bg-blur",
                )
                val rootEditorHost = remember(windowLayout.useSidebarNavigation) {
                    if (!windowLayout.useSidebarNavigation) null
                    else RootBillEditorHost(
                        editBill = { bill ->
                            if (bill.type == "TRANSFER") rootTransferBill = bill
                            else rootEditingBill = bill
                        },
                        newBill = {
                            quickEditorTime = System.currentTimeMillis()
                            quickEditorSource = "io.github.mymoney.manual.${java.util.UUID.randomUUID()}"
                        },
                    )
                }

                CompositionLocalProvider(LocalRootBillEditorHost provides rootEditorHost) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) rootOrigin = coords.boundsInRoot().topLeft
                        },
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (Build.VERSION.SDK_INT >= 31 && modalBgBlurDp > 0.1f) {
                                    Modifier.graphicsLayer {
                                        val blurPx = modalBgBlurDp * density.density
                                        renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (sampleModalBackdrop) Modifier.drawWithContent {
                                    modalBackdrop.record { this@drawWithContent.drawContent() }
                                    drawLayer(modalBackdrop)
                                } else Modifier,
                            ),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (sampleSidebarBackdrop) Modifier.drawWithContent {
                                        sidebarBackdrop.record { this@drawWithContent.drawContent() }
                                        drawLayer(sidebarBackdrop)
                                    } else Modifier,
                                )
                                .background(p.pageBg)
                                .padding(start = sidebarInset),
                        ) {
                            BackSurface(
                                enabled = !hasBillsTab && detailsOpen,
                                onBack = { detailsOpen = false },
                                routeKey = detailsOpen,
                                preview = detailPreview,
                                pixels = backPixels,
                            ) {
                                Box(Modifier.fillMaxSize().background(p.pageBg)) {
                                    AnimatedContent(
                                        targetState = currentTab,
                                        transitionSpec = {
                                            val ease = AbEasing.EaseOut
                                            // Moving two full pages also invalidates the glass sampling source.
                                            // A brief fade keeps tab state/semantics without full-page translation.
                                            fadeIn(tween(if (reduceMotion) 120 else 180, easing = ease)) togetherWith
                                                fadeOut(tween(if (reduceMotion) 90 else 130, easing = ease))
                                        },
                                        label = "tabSwitch",
                                        modifier = Modifier.fillMaxSize(),
                                    ) { renderedTab ->
                                        CompositionLocalProvider(LocalBackActive provides (renderedTab == currentTab)) {
                                            tabStates.SaveableStateProvider(renderedTab.name) {
                                                when (renderedTab) {
                                                    MainTab.HOME -> HomeScreen(
                                                        bills = bills,
                                                        onEditorVisibilityChanged = { editorChanged(0, it) },
                                                        onOpenAssets = { tabState.intValue = assetsTabIndex },
                                                        onOpenSettings = { destination ->
                                                            captureSettingsDestination = destination
                                                            tabState.intValue = settingsTabIndex
                                                        },
                                                        onOpenPending = {
                                                            pendingFilter = true
                                                            detailScope = null
                                                            if (hasBillsTab) {
                                                                tabState.intValue = billsTabIndex
                                                            } else {
                                                                detailsOpen = true
                                                            }
                                                        },
                                                        onOpenBills = {
                                                            detailScope = null
                                                            if (hasBillsTab) {
                                                                tabState.intValue = billsTabIndex
                                                            } else {
                                                                detailsOpen = true
                                                            }
                                                        },
                                                        onOpenUncategorized = {
                                                            uncategorizedFilter = true
                                                            detailScope = null
                                                            if (hasBillsTab) {
                                                                tabState.intValue = billsTabIndex
                                                            } else {
                                                                detailsOpen = true
                                                            }
                                                        },
                                                        onOpenDrilldown = { scope ->
                                                            detailOriginTabName = MainTab.HOME.name
                                                            openDetails(scope)
                                                        },
                                                        onOpenDayRange = { s, e, t ->
                                                            detailScope = null
                                                            pendingDateStart = s
                                                            pendingDateEnd = e
                                                            pendingDateType = t
                                                            if (hasBillsTab) {
                                                                tabState.intValue = billsTabIndex
                                                            } else {
                                                                detailsOpen = true
                                                            }
                                                        },
                                                    )
                                                    MainTab.STATS -> StatsScreen(
                                                        onOpenDetails = { openDetails() },
                                                        onOpenGroup = {
                                                            detailOriginTabName = MainTab.STATS.name
                                                            openDetails(it)
                                                        },
                                                        onOpenBillFilter = { rf ->
                                                            detailScope = null
                                                            pendingFilter = false
                                                            uncategorizedFilter = false
                                                            pendingDateStart = null
                                                            pendingDateEnd = null
                                                            pendingDateType = null
                                                            pendingRouteFilter = rf
                                                            if (hasBillsTab) {
                                                                tabState.intValue = billsTabIndex
                                                            } else {
                                                                detailOriginTabName = MainTab.STATS.name
                                                                detailsOpen = true
                                                            }
                                                        },
                                                    )
                                                    MainTab.BILLS -> BillsScreen(
                                                        isTab = true,
                                                        requestAdd = detailAddRequest,
                                                        applyPendingFilter = pendingFilter,
                                                        onPendingFilterApplied = { pendingFilter = false },
                                                        applyUncategorizedFilter = uncategorizedFilter,
                                                        onUncategorizedFilterApplied = { uncategorizedFilter = false },
                                                        pendingDateRangeFilter = pendingDateFilter,
                                                        onDateRangeFilterApplied = {
                                                            pendingDateStart = null
                                                            pendingDateEnd = null
                                                            pendingDateType = null
                                                        },
                                                        pendingRouteFilter = pendingRouteFilter,
                                                        onRouteFilterApplied = { pendingRouteFilter = null },
                                                        onClearStatisticsScope = { detailScope = null },
                                                        onEditorVisibilityChanged = { editorChanged(1, it) },
                                                        onBack = if (detailScope != null) {
                                                            {
                                                                detailScope = null
                                                                tabState.intValue = drilldownReturnIndex
                                                            }
                                                        } else null,
                                                        statisticsScope = detailScope,
                                                    )
                                                    MainTab.ASSETS -> AssetsScreen(
                                                        onBack = { tabState.intValue = homeTabIndex },
                                                        isTab = true,
                                                        onSubpageVisibilityChanged = { editorChanged(2, it) },
                                                    )
                                                    MainTab.SETTINGS -> SettingsScreen(
                                                        rootRequest = settingsRootRequest.takeIf { renderedTab == currentTab },
                                                        onRootRequestHandled = onSettingsRootHandled,
                                                        destination = captureSettingsDestination,
                                                        onDestinationHandled = { captureSettingsDestination = null },
                                                        onEditorVisibilityChanged = { editorChanged(3, it) },
                                                        onReturnToOrigin = { tabState.intValue = homeTabIndex },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (!hasBillsTab) {
                                        SlideSubPage(visible = detailsOpen, modifier = Modifier.fillMaxSize()) {
                                            BillsScreen(
                                                requestAdd = detailAddRequest,
                                                applyPendingFilter = pendingFilter,
                                                onPendingFilterApplied = { pendingFilter = false },
                                                applyUncategorizedFilter = uncategorizedFilter,
                                                onUncategorizedFilterApplied = { uncategorizedFilter = false },
                                                pendingDateRangeFilter = pendingDateFilter,
                                                onDateRangeFilterApplied = {
                                                    pendingDateStart = null
                                                    pendingDateEnd = null
                                                    pendingDateType = null
                                                },
                                                pendingRouteFilter = pendingRouteFilter,
                                                onRouteFilterApplied = { pendingRouteFilter = null },
                                                onClearStatisticsScope = { detailScope = null },
                                                onBack = { detailsOpen = false },
                                                onEditorVisibilityChanged = { editorChanged(4, it) },
                                                statisticsScope = detailScope,
                                            )
                                        }
                                    }
                                    ReimburseNoticeBar(
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .widthIn(max = 560.dp)
                                            .navigationBarsPadding()
                                            .padding(
                                                start = 16.dp,
                                                end = 16.dp,
                                                bottom = if (hasBottomDock) 84.dp else 16.dp,
                                            ),
                                    )
                                }
                            }
                        }

                        if (windowLayout.useSidebarNavigation) {
                            LiquidGlassSidebar(
                                items = activeTabItems,
                                selected = tab,
                                dockedTop = navDockedTop,
                                morphProgress = clampedMorph,
                                onToggleMode = { navDockedTop = !navDockedTop },
                                onSelect = { next ->
                                    val clamped = next.coerceIn(activeTabs.indices)
                                    if (activeTabs[clamped] == MainTab.BILLS) detailScope = null
                                    if (clamped != tabState.intValue) {
                                        tabState.intValue = clamped
                                    } else if (activeTabs[clamped] == MainTab.SETTINGS) {
                                        onTriggerSettingsRoot()
                                    }
                                },
                                onAddBill = {
                                    quickEditorTime = System.currentTimeMillis()
                                    quickEditorSource = "io.github.mymoney.manual.${java.util.UUID.randomUUID()}"
                                },
                                backdrop = if (sampleSidebarBackdrop) sidebarBackdrop else null,
                                backdropOrigin = rootOrigin,
                                modifier = Modifier.fillMaxSize().zIndex(6f),
                            )
                        }
                    }

                    val editingModalBill = rootEditingBill
                    if (editingModalBill != null || quickEditorSource != null) {
                        Box(Modifier.fillMaxSize().zIndex(20f)) {
                            when {
                                editingModalBill != null -> {
                                    BillEditorDialog(
                                        original = editingModalBill,
                                        newSource = editingModalBill.sourcePkg,
                                        newTime = editingModalBill.timeMillis,
                                        backdrop = if (sampleModalBackdrop) modalBackdrop else null,
                                        backdropOrigin = rootOrigin,
                                        onClose = { rootEditingBill = null },
                                    )
                                }
                                quickEditorSource != null -> {
                                    BillEditorDialog(
                                        original = null,
                                        newSource = quickEditorSource!!,
                                        newTime = quickEditorTime,
                                        backdrop = if (sampleModalBackdrop) modalBackdrop else null,
                                        backdropOrigin = rootOrigin,
                                        onClose = { quickEditorSource = null },
                                    )
                                }
                            }
                        }
                    }

                    SlideSubPage(
                        visible = rootTransferBill != null,
                        modifier = Modifier.fillMaxSize().zIndex(8f),
                    ) {
                        retainedRootTransferBill?.let { originalBill ->
                            AssetTransferScreen(
                                original = originalBill,
                                onBack = { rootTransferBill = null },
                            )
                        }
                    }
                }
                }
            }
        }
    }
}
