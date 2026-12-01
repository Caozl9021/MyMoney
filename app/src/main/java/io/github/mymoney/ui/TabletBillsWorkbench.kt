package io.github.mymoney.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.billkit.BillType
import io.github.mymoney.data.AssetAccount
import io.github.mymoney.data.BillEntity
import io.github.mymoney.data.BillWriter
import io.github.mymoney.data.LedgerConfig
import io.github.mymoney.data.Reimburse
import io.github.mymoney.data.StatisticsDrilldown
import io.github.mymoney.data.TabletBillFilter
import io.github.mymoney.data.TabletBillSort
import io.github.mymoney.data.TabletFilteredBillsResult
import io.github.mymoney.ui.design.AbCardDensity
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbMotion
import io.github.mymoney.ui.design.AbRadius
import io.github.mymoney.ui.design.AbSpacing
import io.github.mymoney.ui.design.AbTextButton
import io.github.mymoney.ui.design.AbType
import io.github.mymoney.ui.design.AppChoiceDialog
import io.github.mymoney.ui.design.AppDialogChoice
import io.github.mymoney.ui.design.CategoryBadge
import io.github.mymoney.ui.design.EmptyState
import io.github.mymoney.ui.design.InsetDivider
import io.github.mymoney.ui.design.InsetGroup
import io.github.mymoney.ui.design.ListRow
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalGlassContextMenu
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.LocalTabletSearchFocusCallback
import io.github.mymoney.ui.design.LocalTabletShortcutSignals
import io.github.mymoney.ui.design.abHoverHighlight
import io.github.mymoney.ui.design.abPressFeedback
import io.github.mymoney.ui.design.abSecondaryClick
import io.github.mymoney.ui.design.amountTint
import io.github.mymoney.ui.design.billIconTint
import io.github.mymoney.ui.design.billRowTitle
import io.github.mymoney.ui.design.formatAmount
import io.github.mymoney.ui.design.insetSelectedRowBackground
import io.github.mymoney.ui.design.rememberAbHaptic
import io.github.mymoney.ui.design.selectedRowBg
import io.github.mymoney.ui.design.tabular
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val AMOUNT_PRESET_OPTIONS = listOf(
    Triple("__ALL__", "不限金额", null to null),
    Triple("0_20", "<¥20", 0L to 2_000L),
    Triple("20_50", "¥20–50", 2_000L to 5_000L),
    Triple("50_100", "¥50–100", 5_000L to 10_000L),
    Triple("100_300", "¥100–300", 10_000L to 30_000L),
    Triple("300_1000", "¥300–1k", 30_000L to 100_000L),
    Triple("GE_1000", "≥¥1,000", 100_000L to null),
    Triple("GE_100", "≥¥100", 10_000L to null),
)

private fun amountFilterLabel(minCents: Long?, maxCents: Long?): String {
    val matched = AMOUNT_PRESET_OPTIONS.firstOrNull { it.third.first == minCents && it.third.second == maxCents }
    if (matched != null) return matched.second
    return when {
        minCents != null && maxCents != null -> "¥${minCents / 100}–¥${maxCents / 100}"
        minCents != null -> "≥¥${minCents / 100}"
        maxCents != null -> "<¥${maxCents / 100}"
        else -> "不限金额"
    }
}

private fun billSourceTag(bill: BillEntity): String = when {
    bill.type == "TRANSFER" -> "转账"
    bill.sourcePkg.contains("mm", ignoreCase = true) || bill.sourcePkg.contains("wechat", ignoreCase = true) -> "微信"
    bill.sourcePkg.contains("alipay", ignoreCase = true) -> "支付宝"
    bill.sourcePkg.startsWith("io.github.mymoney.manual") -> "手动"
    bill.strategy.contains("IMPORT", ignoreCase = true) || bill.sourcePkg.contains("import", ignoreCase = true) -> "导入"
    bill.strategy.isNotBlank() -> bill.strategy
    else -> "记录"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TabletBillsWorkbench(
    result: TabletFilteredBillsResult?,
    loading: Boolean,
    error: String?,
    filter: TabletBillFilter,
    dateMode: String,
    startDateStr: String,
    endDateStr: String,
    today: LocalDate,
    monthStartDay: Int,
    zone: ZoneId,
    accounts: List<AssetAccount>,
    selectedId: Long?,
    listState: LazyListState,
    topPadding: Dp,
    bottomPadding: Dp,
    statisticsScope: StatisticsDrilldown?,
    onKeywordChange: (String) -> Unit,
    onDateChange: (String, String, String) -> Unit,
    onTypeChange: (String?) -> Unit,
    onCategoryChange: (String?) -> Unit,
    onSubCategoryChange: (String?) -> Unit,
    onAccountChange: (String?) -> Unit,
    onReimburseChange: (String?) -> Unit,
    onAmountRangeChange: (Long?, Long?) -> Unit,
    onSortChange: (TabletBillSort) -> Unit,
    onClearAll: () -> Unit,
    onClearScope: () -> Unit,
    onSelectBill: (Long?) -> Unit,
    onEditBill: (BillEntity) -> Unit,
    onDeleteBill: (Long) -> Unit,
    onRetry: () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val app = LocalContext.current.applicationContext
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()
    val contextMenu = LocalGlassContextMenu.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val focusRequester = remember { FocusRequester() }
    var searchFocused by remember { mutableStateOf(false) }
    val searchFocusCallback = LocalTabletSearchFocusCallback.current
    DisposableEffect(Unit) { onDispose { searchFocusCallback(false) } }

    val shortcuts = LocalTabletShortcutSignals.current
    var handledFocusSeq by remember { mutableIntStateOf(shortcuts.focusSearchSeq) }
    LaunchedEffect(shortcuts.focusSearchSeq) {
        if (shortcuts.focusSearchSeq != handledFocusSeq) {
            handledFocusSeq = shortcuts.focusSearchSeq
            if (shortcuts.focusSearchSeq > 0) {
                runCatching { focusRequester.requestFocus() }
            }
        }
    }

    var handledEscapeSeq by remember { mutableIntStateOf(shortcuts.escapeSeq) }
    LaunchedEffect(shortcuts.escapeSeq) {
        if (shortcuts.escapeSeq != handledEscapeSeq) {
            handledEscapeSeq = shortcuts.escapeSeq
            if (shortcuts.escapeSeq > 0 && contextMenu?.open != true) {
                if (selectedId == null && filter.keyword.isNotEmpty()) {
                    onKeywordChange("")
                }
            }
        }
    }

    var handledNavSeq by remember { mutableIntStateOf(shortcuts.navStepSeq) }
    LaunchedEffect(shortcuts.navStepSeq) {
        if (shortcuts.navStepSeq != handledNavSeq) {
            handledNavSeq = shortcuts.navStepSeq
            val items = result?.items.orEmpty()
            if (shortcuts.navStepSeq > 0 && items.isNotEmpty()) {
                val curIdx = selectedId?.let { id -> items.indexOfFirst { it.id == id } } ?: -1
                val nextIdx = if (curIdx < 0) {
                    if (shortcuts.navStepDelta < 0) items.lastIndex else 0
                } else {
                    (curIdx + shortcuts.navStepDelta).coerceIn(0, items.lastIndex)
                }
                val target = items[nextIdx]
                haptic.tick()
                onSelectBill(target.id)
                scope.launch { listState.animateScrollToItem((nextIdx + 2).coerceAtLeast(0)) }
            }
        }
    }

    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var returnPickerBill by remember { mutableStateOf<BillEntity?>(null) }
    var categoryPickerBill by remember { mutableStateOf<BillEntity?>(null) }
    var dateAnchor by remember { mutableStateOf<Rect?>(null) }
    var typeAnchor by remember { mutableStateOf<Rect?>(null) }
    var catAnchor by remember { mutableStateOf<Rect?>(null) }
    var subCatAnchor by remember { mutableStateOf<Rect?>(null) }
    var accountAnchor by remember { mutableStateOf<Rect?>(null) }
    var reimburseAnchor by remember { mutableStateOf<Rect?>(null) }
    var amountAnchor by remember { mutableStateOf<Rect?>(null) }

    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    val facets = result?.facets
    val hasActiveFilter = statisticsScope != null ||
        filter.keyword.isNotBlank() ||
        dateMode != "ALL" ||
        filter.type != null ||
        filter.category != null ||
        filter.subCategory != null ||
        filter.accountName != null ||
        filter.reimburseStatus != null ||
        filter.minCents != null ||
        filter.maxCents != null

    val pendingAmber = if (isDark) Color(0xFFFFD60A) else Color(0xFFD98200)

    fun saveQuickCategory(bill: BillEntity, chosenCategory: String) {
        val draft = BillWriter.toDraft(bill).copy(category = chosenCategory, subCategory = null)
        BillWriter.saveFromEditor(app, draft, bill) { res ->
            res.onFailure { ReimburseFeedback.show(it.message ?: "更新分类失败", null) }
        }
    }

    fun openQuickCategoryMenu(bill: BillEntity, anchor: Rect?) {
        val billType = runCatching { BillType.valueOf(bill.type) }.getOrDefault(BillType.EXPENSE)
        val groups = LedgerConfig.groupsFor(billType)
        val options = groups.map { AppDialogChoice(it.name, it.name) }
        if (options.isEmpty()) return
        if (contextMenu != null && anchor != null) {
            contextMenu.show("选择分类", options, bill.category, anchor) { chosen ->
                saveQuickCategory(bill, chosen)
            }
        } else {
            categoryPickerBill = bill
        }
    }

    fun openBillContextMenu(bill: BillEntity, anchor: Rect) {
        val cm = contextMenu ?: return
        val options = buildList {
            add(AppDialogChoice("inspect", "查看详情"))
            if (bill.feeParentKey == null) {
                add(AppDialogChoice("edit", "编辑账单"))
                if (bill.type != "TRANSFER") {
                    add(AppDialogChoice("category", if (bill.category.isNullOrBlank()) "补全分类" else "修改分类"))
                }
            }
            if (Reimburse.eligible(bill)) {
                when (bill.reimburseStatus) {
                    Reimburse.PENDING -> {
                        add(AppDialogChoice("mark_reimbursed", "标记已报销"))
                        add(AppDialogChoice("clear_reimburse", "取消可报销"))
                    }
                    Reimburse.REIMBURSED -> add(AppDialogChoice("undo_reimburse", "撤销报销"))
                    else -> add(AppDialogChoice("mark_pending", "标为可报销"))
                }
            }
            add(AppDialogChoice("delete", "删除账单", destructive = true))
        }
        cm.show(billRowTitle(bill.category, bill.subCategory, bill.type), options, null, anchor) { key ->
            when (key) {
                "inspect" -> onSelectBill(bill.id)
                "edit" -> onEditBill(bill)
                "category" -> openQuickCategoryMenu(bill, anchor)
                "mark_reimbursed" -> markReimbursed(app, bill, accounts) { returnPickerBill = bill }
                "clear_reimburse" -> requestReimbursement(app, bill, Reimburse.NONE)
                "undo_reimburse" -> requestReimbursement(app, bill, Reimburse.PENDING)
                "mark_pending" -> requestReimbursement(app, bill, Reimburse.PENDING)
                "delete" -> onDeleteBill(bill.id)
            }
        }
    }

    val dateOptions = listOf(
        AppDialogChoice("ALL", "全部日期"),
        AppDialogChoice("TODAY", "今天"),
        AppDialogChoice("MONTH", if (monthStartDay == 1) "本月" else "本期"),
        AppDialogChoice("LAST_MONTH", if (monthStartDay == 1) "上月" else "上期"),
        AppDialogChoice(
            "CUSTOM",
            "自选起止日期",
            if (dateMode == "CUSTOM" && startDateStr.isNotEmpty() && endDateStr.isNotEmpty()) "$startDateStr 至 $endDateStr" else null,
        ),
    )
    val typeOptions = listOf(null, "EXPENSE", "INCOME", "REFUND", "TRANSFER").map {
        AppDialogChoice(it ?: "__ALL__", ledgerTypeLabel(it))
    }
    val categoryOptions = buildList {
        add(AppDialogChoice("__ALL__", "全部分类"))
        add(AppDialogChoice("__UNCATEGORIZED__", "未分类"))
        facets?.categories?.forEach { c -> add(AppDialogChoice(c, c)) }
    }
    val subCatList = filter.category?.takeIf { it.isNotEmpty() }?.let { facets?.subCategoriesByCategory?.get(it) }.orEmpty()
    val subCategoryOptions = buildList {
        add(AppDialogChoice("__ALL__", "全部二级分类"))
        subCatList.forEach { sc -> add(AppDialogChoice(sc, sc)) }
    }
    val accountOptions = buildList {
        add(AppDialogChoice("__ALL__", "全部账户"))
        facets?.accounts?.forEach { a -> add(AppDialogChoice(a, a)) }
    }
    val reimburseOptions = listOf(
        AppDialogChoice("__ALL__", "全部报销状态"),
        AppDialogChoice(Reimburse.PENDING, "待报销"),
        AppDialogChoice(Reimburse.REIMBURSED, "已报销"),
        AppDialogChoice(Reimburse.NONE, "普通不报销"),
    )
    val amountOptions = AMOUNT_PRESET_OPTIONS.map { (k, title, _) -> AppDialogChoice(k, title) }
    val selectedAmountKey = AMOUNT_PRESET_OPTIONS.firstOrNull {
        it.third.first == filter.minCents && it.third.second == filter.maxCents
    }?.first ?: "__CUSTOM__"

    val dateFmt = remember(zone) { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding().clipToBounds(),
        contentPadding = PaddingValues(
            start = AbSpacing.page,
            end = AbSpacing.page,
            top = topPadding,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // 1) Multi-dimensional Filter Card
        item(key = "bills-filter-card") {
            InsetGroup(Modifier.padding(bottom = AbCardDensity.gap)) {
                Column(
                    Modifier.fillMaxWidth().padding(AbCardDensity.content),
                    verticalArrangement = Arrangement.spacedBy(AbSpacing.m),
                ) {
                    if (statisticsScope != null) {
                        val scopeTypeLabel = when (statisticsScope.type) {
                            "INCOME" -> "收入"
                            "REFUND" -> "退款"
                            else -> "支出"
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AbRadius.row))
                                .background(p.accent.copy(alpha = if (isDark) 0.16f else 0.08f))
                                .padding(horizontal = AbSpacing.m, vertical = AbSpacing.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "统计下钻 · ${statisticsScope.periodLabel} · $scopeTypeLabel · ${statisticsScope.groupName}",
                                style = AbType.footnote.copy(fontWeight = FontWeight.Medium),
                                color = p.accent,
                            )
                            AbTextButton("退出下钻", onClick = onClearScope)
                        }
                    }

                    // Search + Quick Todo Pills Row
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        val shape = RoundedCornerShape(AbRadius.capsule)
                        val searchBg by animateColorAsState(
                            if (searchFocused) p.accent.copy(alpha = if (isDark) 0.16f else 0.08f) else p.fill,
                            tween(if (reduceMotion) 100 else 150, easing = AbEasing.EaseOut),
                            label = "tablet-search-bg",
                        )
                        Row(
                            Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(shape)
                                .background(searchBg)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { focusRequester.requestFocus() }
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Icon(
                                AbIcons.Search,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (searchFocused) p.accent else p.secondaryLabel,
                            )
                            BasicTextField(
                                value = filter.keyword,
                                onValueChange = onKeywordChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequester)
                                    .onFocusChanged {
                                        searchFocused = it.isFocused
                                        searchFocusCallback(it.isFocused)
                                    }
                                    .semantics { contentDescription = "搜索商户、商品、备注或尾号" },
                                singleLine = true,
                                textStyle = AbType.subhead.copy(color = p.label),
                                cursorBrush = SolidColor(p.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (filter.keyword.isEmpty()) {
                                            Text(
                                                "搜商户 / 商品 / 备注 / 尾号 / 分类…（Ctrl+F 聚焦）",
                                                style = AbType.footnote,
                                                color = p.secondaryLabel,
                                                maxLines = 1,
                                            )
                                        }
                                        inner()
                                    }
                                },
                            )
                            AnimatedVisibility(
                                visible = filter.keyword.isNotEmpty(),
                                enter = fadeIn(tween(110)) + scaleIn(tween(110), initialScale = 0.9f),
                                exit = fadeOut(tween(90)) + scaleOut(tween(90), targetScale = 0.9f),
                            ) {
                                val clearInteraction = remember { MutableInteractionSource() }
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .abPressFeedback(clearInteraction, pressedScale = 0.90f)
                                        .clickable(interactionSource = clearInteraction, indication = null, role = Role.Button) {
                                            onKeywordChange("")
                                        }
                                        .semantics { contentDescription = "清除搜索" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(AbIcons.Close, contentDescription = null, modifier = Modifier.size(15.dp), tint = p.secondaryLabel)
                                }
                            }
                        }

                        val pendingCount = result?.pendingReimburseCount ?: 0
                        WorkbenchQuickPill(
                            text = "待报销 ($pendingCount)",
                            selected = filter.reimburseStatus == Reimburse.PENDING,
                            accent = pendingAmber,
                            onClick = {
                                haptic.tick()
                                onReimburseChange(if (filter.reimburseStatus == Reimburse.PENDING) null else Reimburse.PENDING)
                            },
                        )

                        val uncatCount = result?.uncategorizedCount ?: 0
                        WorkbenchQuickPill(
                            text = "未分类 ($uncatCount)",
                            selected = filter.category == "",
                            accent = p.accent,
                            onClick = {
                                haptic.tick()
                                onCategoryChange(if (filter.category == "") null else "")
                            },
                        )

                        if (hasActiveFilter) {
                            WorkbenchQuickPill(
                                text = "重置",
                                selected = false,
                                accent = p.red,
                                onClick = {
                                    haptic.tick()
                                    onClearAll()
                                },
                            )
                        }
                    }

                    // Filter Pills Row
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WorkbenchFilterPill(
                            text = ledgerDateFilterLabel(dateMode, startDateStr, endDateStr, monthStartDay),
                            selected = dateMode != "ALL",
                            enabled = statisticsScope == null,
                            modifier = Modifier.onGloballyPositioned { dateAnchor = it.boundsInRoot() },
                            onClick = {
                                val anchor = dateAnchor
                                if (contextMenu != null && anchor != null) {
                                    contextMenu.show("日期范围", dateOptions, dateMode, anchor) { key ->
                                        if (key == "CUSTOM") picker = "CUSTOM" else onDateChange(key, startDateStr, endDateStr)
                                    }
                                } else picker = "DATE"
                            },
                        )

                        WorkbenchFilterPill(
                            text = ledgerTypeLabel(filter.type),
                            selected = filter.type != null,
                            enabled = statisticsScope == null,
                            modifier = Modifier.onGloballyPositioned { typeAnchor = it.boundsInRoot() },
                            onClick = {
                                val anchor = typeAnchor
                                if (contextMenu != null && anchor != null) {
                                    contextMenu.show("账单类型", typeOptions, filter.type ?: "__ALL__", anchor) { key ->
                                        onTypeChange(if (key == "__ALL__") null else key)
                                    }
                                } else picker = "TYPE"
                            },
                        )

                        val selectedCatKey = when (filter.category) {
                            null -> "__ALL__"
                            "" -> "__UNCATEGORIZED__"
                            else -> filter.category
                        }
                        WorkbenchFilterPill(
                            text = filter.category?.ifEmpty { "未分类" } ?: "全部分类",
                            selected = filter.category != null,
                            enabled = statisticsScope == null,
                            modifier = Modifier.onGloballyPositioned { catAnchor = it.boundsInRoot() },
                            onClick = {
                                val anchor = catAnchor
                                if (contextMenu != null && anchor != null) {
                                    contextMenu.show("一级分类", categoryOptions, selectedCatKey, anchor) { key ->
                                        val nextCat = when (key) {
                                            "__ALL__" -> null
                                            "__UNCATEGORIZED__" -> ""
                                            else -> key
                                        }
                                        onCategoryChange(nextCat)
                                    }
                                } else picker = "CATEGORY"
                            },
                        )

                        if (subCatList.isNotEmpty()) {
                            WorkbenchFilterPill(
                                text = filter.subCategory ?: "全部二级",
                                selected = filter.subCategory != null,
                                enabled = statisticsScope == null,
                                modifier = Modifier.onGloballyPositioned { subCatAnchor = it.boundsInRoot() },
                                onClick = {
                                    val anchor = subCatAnchor
                                    if (contextMenu != null && anchor != null) {
                                        contextMenu.show("二级分类", subCategoryOptions, filter.subCategory ?: "__ALL__", anchor) { key ->
                                            onSubCategoryChange(if (key == "__ALL__") null else key)
                                        }
                                    } else picker = "SUB_CATEGORY"
                                },
                            )
                        }

                        WorkbenchFilterPill(
                            text = filter.accountName ?: "全部账户",
                            selected = filter.accountName != null,
                            enabled = statisticsScope == null,
                            modifier = Modifier.onGloballyPositioned { accountAnchor = it.boundsInRoot() },
                            onClick = {
                                val anchor = accountAnchor
                                if (contextMenu != null && anchor != null) {
                                    contextMenu.show("所属账户", accountOptions, filter.accountName ?: "__ALL__", anchor) { key ->
                                        onAccountChange(if (key == "__ALL__") null else key)
                                    }
                                } else picker = "ACCOUNT"
                            },
                        )

                        WorkbenchFilterPill(
                            text = when (filter.reimburseStatus) {
                                Reimburse.PENDING -> "待报销"
                                Reimburse.REIMBURSED -> "已报销"
                                Reimburse.NONE -> "普通不报销"
                                else -> "报销状态"
                            },
                            selected = filter.reimburseStatus != null,
                            enabled = statisticsScope == null,
                            modifier = Modifier.onGloballyPositioned { reimburseAnchor = it.boundsInRoot() },
                            onClick = {
                                val anchor = reimburseAnchor
                                if (contextMenu != null && anchor != null) {
                                    contextMenu.show("报销状态", reimburseOptions, filter.reimburseStatus ?: "__ALL__", anchor) { key ->
                                        onReimburseChange(if (key == "__ALL__") null else key)
                                    }
                                } else picker = "REIMBURSE"
                            },
                        )

                        WorkbenchFilterPill(
                            text = amountFilterLabel(filter.minCents, filter.maxCents),
                            selected = filter.minCents != null || filter.maxCents != null,
                            enabled = statisticsScope == null,
                            modifier = Modifier.onGloballyPositioned { amountAnchor = it.boundsInRoot() },
                            onClick = {
                                val anchor = amountAnchor
                                if (contextMenu != null && anchor != null) {
                                    contextMenu.show("金额区间", amountOptions, selectedAmountKey, anchor) { key ->
                                        val matched = AMOUNT_PRESET_OPTIONS.firstOrNull { it.first == key }?.third
                                        onAmountRangeChange(matched?.first, matched?.second)
                                    }
                                } else picker = "AMOUNT"
                            },
                        )
                    }

                    // Dynamic Summary Bar
                    if (result != null) {
                        InsetDivider(inset = 0.dp)
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.l),
                        ) {
                            Text(
                                "命中 ${result.totalCount} 笔",
                                style = AbType.caption1.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = p.label,
                            )
                            Text(
                                "净支出 ${formatAmount(result.expenseCents)}",
                                style = AbType.caption1.tabular(),
                                color = p.expense,
                            )
                            Text(
                                "收入 ${formatAmount(result.incomeCents)}",
                                style = AbType.caption1.tabular(),
                                color = p.income,
                            )
                            if (result.refundCents > 0L) {
                                Text(
                                    "退款 ${formatAmount(result.refundCents)}",
                                    style = AbType.caption1.tabular(),
                                    color = p.refund,
                                )
                            }
                            Text(
                                "净额 ${(if (result.balanceCents < 0) "−" else "") + formatAmount(kotlin.math.abs(result.balanceCents))}",
                                style = AbType.caption1.copy(fontWeight = FontWeight.Medium).tabular(),
                                color = p.label,
                            )
                            Text(
                                "支出笔均 ${formatAmount(result.avgExpenseCents)}",
                                style = AbType.caption1.tabular(),
                                color = p.secondaryLabel,
                            )
                        }
                    }
                }
            }
        }

        if (error != null && result == null) {
            item(key = "bills-table-error") {
                InsetGroup {
                    ListRow(title = "读取失败，点此重试", subtitle = error, onClick = onRetry)
                }
            }
            return@LazyColumn
        }

        if (result == null && loading) {
            item(key = "bills-table-loading") {
                InsetGroup {
                    ListRow(title = "正在加载账单工作台…")
                }
            }
            return@LazyColumn
        }

        val itemsList = result?.items.orEmpty()
        if (itemsList.isEmpty()) {
            item(key = "bills-table-empty") {
                InsetGroup {
                    EmptyState(
                        icon = AbIcons.Note,
                        title = "当前筛选条件下没有匹配账单",
                        message = if (hasActiveFilter) "可尝试放宽筛选条件，或点右上角「+」记一笔。" else "点右上角「+」记一笔，或开启识别后确认保存。",
                        actionLabel = if (hasActiveFilter) "清除筛选" else null,
                        onAction = if (hasActiveFilter) onClearAll else null,
                    )
                }
            }
            return@LazyColumn
        }

        // 2) Table Header
        item(key = "bills-table-header") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = AbRadius.group, topEnd = AbRadius.group))
                    .background(p.cardBg),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val wideCols = maxWidth >= 680.dp
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AbSpacing.l, vertical = AbSpacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        SortableColumnHeader(
                            title = "时间",
                            activeAsc = if (filter.sort == TabletBillSort.TIME_ASC) true else if (filter.sort == TabletBillSort.TIME_DESC) false else null,
                            modifier = Modifier.weight(1.18f),
                            onClick = {
                                haptic.tick()
                                onSortChange(if (filter.sort == TabletBillSort.TIME_DESC) TabletBillSort.TIME_ASC else TabletBillSort.TIME_DESC)
                            },
                        )
                        SortableColumnHeader(
                            title = "分类",
                            activeAsc = if (filter.sort == TabletBillSort.CATEGORY_ASC) true else null,
                            modifier = Modifier.weight(1.22f),
                            onClick = {
                                haptic.tick()
                                onSortChange(TabletBillSort.CATEGORY_ASC)
                            },
                        )
                        Text(
                            "商户 / 备注",
                            style = AbType.caption1,
                            color = p.secondaryLabel,
                            modifier = Modifier.weight(1.65f),
                        )
                        if (wideCols) {
                            SortableColumnHeader(
                                title = "账户",
                                activeAsc = if (filter.sort == TabletBillSort.ACCOUNT_ASC) true else null,
                                modifier = Modifier.weight(0.95f),
                                onClick = {
                                    haptic.tick()
                                    onSortChange(TabletBillSort.ACCOUNT_ASC)
                                },
                            )
                        }
                        Text(
                            "状态 / 快捷",
                            style = AbType.caption1,
                            color = p.secondaryLabel,
                            modifier = Modifier.weight(1.10f),
                        )
                        SortableColumnHeader(
                            title = "金额",
                            activeAsc = if (filter.sort == TabletBillSort.PRICE_ASC) true else if (filter.sort == TabletBillSort.PRICE_DESC) false else null,
                            alignEnd = true,
                            modifier = Modifier.weight(1.05f),
                            onClick = {
                                haptic.tick()
                                onSortChange(if (filter.sort == TabletBillSort.PRICE_DESC) TabletBillSort.PRICE_ASC else TabletBillSort.PRICE_DESC)
                            },
                        )
                    }
                }
                InsetDivider(inset = AbSpacing.l, endInset = AbSpacing.l)
            }
        }

        // 3) Sortable Interactive Rows
        itemsIndexed(itemsList, key = { _, b -> b.id }, contentType = { _, _ -> "tablet-bill-table-row" }) { idx, bill ->
            val last = idx == itemsList.lastIndex
            val rowCorner = RoundedCornerShape(
                bottomStart = if (last) AbRadius.group else 0.dp,
                bottomEnd = if (last) AbRadius.group else 0.dp,
            )
            val isRowSelected = selectedId == bill.id
            val boundsHolder = remember(bill.id) { arrayOfNulls<Rect>(1) }
            val actionBoundsHolder = remember(bill.id) { arrayOfNulls<Rect>(1) }
            val interaction = remember(bill.id) { MutableInteractionSource() }
            val selectedRowBg by animateColorAsState(
                if (isRowSelected) p.selectedRowBg else Color.Transparent,
                tween(if (reduceMotion) 90 else 200, easing = AbEasing.SmoothFade),
                label = "bill-table-row-bg",
            )
            val hideDividerBelow = isRowSelected || itemsList.getOrNull(idx + 1)?.id == selectedId
            val dividerAlpha by animateFloatAsState(
                targetValue = if (hideDividerBelow) 0f else 1f,
                animationSpec = tween(if (reduceMotion) 90 else 200, easing = AbEasing.SmoothFade),
                label = "bill-table-divider-alpha",
            )
            val accName = remember(bill.accountId, bill.account, accountsById) {
                bill.accountId?.let { accountsById[it]?.name }?.takeIf { it.isNotBlank() }
                    ?: bill.account?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "—"
            }
            val timeStr = remember(bill.timeMillis, dateFmt) {
                dateFmt.format(Instant.ofEpochMilli(bill.timeMillis).atZone(zone))
            }
            val descStr = remember(bill.merchant, bill.productName, bill.note) {
                bill.note?.takeIf { it.isNotBlank() }
                    ?: bill.merchant?.takeIf { it.isNotBlank() }
                    ?: bill.productName?.takeIf { it.isNotBlank() }
                    ?: "—"
            }
            val catTitle = billRowTitle(bill.category, bill.subCategory, bill.type)
            val catSub = if (!bill.category.isNullOrBlank() && !bill.subCategory.isNullOrBlank() && bill.category != bill.subCategory) {
                bill.category
            } else {
                null
            }
            val badgeTint = billIconTint(p, bill.type, bill.category, bill.subCategory)

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(rowCorner)
                    .background(p.cardBg)
                    .padding(
                        top = if (idx == 0) AbCardDensity.insetGroupVerticalPad else 0.dp,
                        bottom = if (last) AbCardDensity.insetGroupVerticalPad else 0.dp,
                    ),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val wideCols = maxWidth >= 680.dp
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .insetSelectedRowBackground(selectedRowBg)
                            .onGloballyPositioned { boundsHolder[0] = it.boundsInRoot() }
                            .abHoverHighlight(
                                interactionSource = interaction,
                                enabled = !isRowSelected,
                                horizontalInset = AbCardDensity.insetRowHorizontal,
                                verticalInset = AbCardDensity.insetRowVertical,
                                cornerRadius = AbCardDensity.insetRowCorner,
                            )
                            .abPressFeedback(interaction, pressedScale = 0.994f)
                            .abSecondaryClick(key = bill.id) { localOffset ->
                                val b = boundsHolder[0]
                                val rootPt = b?.topLeft?.plus(localOffset)
                                val anchor = if (rootPt != null) {
                                    Rect(rootPt.x - 2f, rootPt.y - 2f, rootPt.x + 2f, rootPt.y + 2f)
                                } else {
                                    b ?: Rect.Zero
                                }
                                openBillContextMenu(bill, anchor)
                            }
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = {
                                    haptic.tick()
                                    onSelectBill(bill.id)
                                },
                                onLongClick = {
                                    boundsHolder[0]?.let { anchor -> openBillContextMenu(bill, anchor) }
                                },
                            )
                            .semantics { selected = isRowSelected },
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = AbSpacing.l, vertical = AbSpacing.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Text(
                                text = timeStr,
                                style = AbType.caption1.tabular(),
                                color = p.secondaryLabel,
                                maxLines = 1,
                                modifier = Modifier.weight(1.18f),
                            )

                            Row(
                                Modifier.weight(1.22f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                            ) {
                                CategoryBadge(category = bill.category, tint = badgeTint, size = 28.dp)
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = catTitle,
                                        style = AbType.footnote.copy(fontWeight = FontWeight.Medium),
                                        color = if (bill.category.isNullOrBlank() && bill.type != "TRANSFER") p.accent else p.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (catSub != null) {
                                        Text(
                                            text = catSub,
                                            style = AbType.caption2,
                                            color = p.secondaryLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = descStr,
                                style = AbType.footnote,
                                color = p.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1.65f),
                            )

                            if (wideCols) {
                                Text(
                                    text = accName,
                                    style = AbType.caption1,
                                    color = p.secondaryLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.95f),
                                )
                            }

                            Box(
                                Modifier
                                    .weight(1.10f)
                                    .onGloballyPositioned { actionBoundsHolder[0] = it.boundsInRoot() },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                when {
                                    bill.reimburseStatus == Reimburse.PENDING -> {
                                        InlineRowActionPill(
                                            text = "核销",
                                            tint = pendingAmber,
                                            onClick = {
                                                haptic.select()
                                                markReimbursed(app, bill, accounts) { returnPickerBill = bill }
                                            },
                                        )
                                    }
                                    bill.reimburseStatus == Reimburse.REIMBURSED -> {
                                        InlineRowStatusBadge(text = "已报销", tint = p.income)
                                    }
                                    bill.category.isNullOrBlank() && bill.type != "TRANSFER" && bill.feeParentKey == null -> {
                                        InlineRowActionPill(
                                            text = "补分类",
                                            tint = p.accent,
                                            onClick = {
                                                haptic.select()
                                                openQuickCategoryMenu(bill, actionBoundsHolder[0])
                                            },
                                        )
                                    }
                                    else -> {
                                        Text(
                                            text = billSourceTag(bill),
                                            style = AbType.caption2,
                                            color = p.tertiaryLabel,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            Column(
                                Modifier.weight(1.05f),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = formatAmount(bill.priceCents, signed = true, type = bill.type),
                                    style = AbType.amountRow.copy(fontWeight = FontWeight.SemiBold),
                                    color = when (bill.reimburseStatus) {
                                        Reimburse.REIMBURSED -> p.secondaryLabel
                                        Reimburse.PENDING -> pendingAmber
                                        else -> amountTint(p, bill.type)
                                    },
                                    maxLines = 1,
                                )
                                if (!wideCols && accName != "—") {
                                    Text(
                                        text = accName,
                                        style = AbType.caption2,
                                        color = p.secondaryLabel,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                if (!last) InsetDivider(inset = AbSpacing.l, endInset = AbSpacing.l, alpha = dividerAlpha)
            }
        }
    }

    returnPickerBill?.let { b ->
        ReturnAccountDialog(b, accounts) { returnPickerBill = null }
    }

    categoryPickerBill?.let { target ->
        val billType = runCatching { BillType.valueOf(target.type) }.getOrDefault(BillType.EXPENSE)
        val options = LedgerConfig.groupsFor(billType).map { AppDialogChoice(it.name, it.name) }
        if (options.isNotEmpty()) {
            AppChoiceDialog(
                title = "选择分类",
                options = options,
                selectedKey = target.category,
                onChoose = { chosen ->
                    saveQuickCategory(target, chosen)
                    categoryPickerBill = null
                },
                onDismiss = { categoryPickerBill = null },
            )
        }
    }

    when (picker) {
        "DATE" -> AppChoiceDialog("日期范围", dateOptions, dateMode, onChoose = { key ->
            if (key == "CUSTOM") picker = "CUSTOM"
            else {
                onDateChange(key, startDateStr, endDateStr)
                picker = null
            }
        }) { picker = null }
        "TYPE" -> AppChoiceDialog("账单类型", typeOptions, filter.type ?: "__ALL__", onChoose = { key ->
            onTypeChange(if (key == "__ALL__") null else key)
            picker = null
        }) { picker = null }
        "CATEGORY" -> AppChoiceDialog(
            "一级分类",
            categoryOptions,
            when (filter.category) { null -> "__ALL__"; "" -> "__UNCATEGORIZED__"; else -> filter.category },
            onChoose = { key ->
                val next = when (key) { "__ALL__" -> null; "__UNCATEGORIZED__" -> ""; else -> key }
                onCategoryChange(next)
                picker = null
            },
        ) { picker = null }
        "SUB_CATEGORY" -> AppChoiceDialog("二级分类", subCategoryOptions, filter.subCategory ?: "__ALL__", onChoose = { key ->
            onSubCategoryChange(if (key == "__ALL__") null else key)
            picker = null
        }) { picker = null }
        "ACCOUNT" -> AppChoiceDialog("所属账户", accountOptions, filter.accountName ?: "__ALL__", onChoose = { key ->
            onAccountChange(if (key == "__ALL__") null else key)
            picker = null
        }) { picker = null }
        "REIMBURSE" -> AppChoiceDialog("报销状态", reimburseOptions, filter.reimburseStatus ?: "__ALL__", onChoose = { key ->
            onReimburseChange(if (key == "__ALL__") null else key)
            picker = null
        }) { picker = null }
        "AMOUNT" -> AppChoiceDialog("金额区间", amountOptions, selectedAmountKey, onChoose = { key ->
            val matched = AMOUNT_PRESET_OPTIONS.firstOrNull { it.first == key }?.third
            onAmountRangeChange(matched?.first, matched?.second)
            picker = null
        }) { picker = null }
        "CUSTOM" -> LedgerRangePickerDialog(startDateStr, endDateStr, today, onDismiss = { picker = null }) { from, to ->
            onDateChange("CUSTOM", from, to)
            picker = null
        }
    }
}

@Composable
private fun WorkbenchFilterPill(
    text: String,
    selected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        if (selected) p.accent.copy(alpha = if (isDark) 0.28f else 0.15f) else p.fill,
        tween(if (reduceMotion) 100 else AbMotion.selection, easing = AbEasing.EaseOut),
        label = "wb-pill-bg",
    )
    val fg by animateColorAsState(
        if (!enabled) p.tertiaryLabel else if (selected) p.accent else p.label,
        tween(if (reduceMotion) 100 else AbMotion.selection, easing = AbEasing.EaseOut),
        label = "wb-pill-fg",
    )
    val shape = RoundedCornerShape(AbRadius.capsule)
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(bg)
            .abHoverHighlight(interaction, shape = shape, enabled = enabled && !selected)
            .abPressFeedback(interaction, enabled = enabled, pressedScale = 0.96f)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(start = 12.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = text,
            style = AbType.footnote.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = fg,
            maxLines = 1,
        )
        Icon(AbIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(13.dp), tint = fg.copy(alpha = 0.8f))
    }
}

@Composable
private fun WorkbenchQuickPill(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    val shape = RoundedCornerShape(AbRadius.capsule)
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = if (isDark) 0.24f else 0.14f) else p.fill,
        animationSpec = tween(if (reduceMotion) 90 else AbMotion.selection, easing = AbEasing.EaseOut),
        label = "quick-pill-bg",
    )
    val fg = if (selected) accent else p.secondaryLabel
    Row(
        Modifier
            .height(36.dp)
            .clip(shape)
            .background(bg)
            .abHoverHighlight(interaction, shape = shape, enabled = !selected)
            .abPressFeedback(interaction, pressedScale = 0.95f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (selected) {
            Icon(
                imageVector = AbIcons.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(text, style = AbType.caption1.copy(fontWeight = FontWeight.Medium).tabular(), color = fg, maxLines = 1)
    }
}

@Composable
private fun SortableColumnHeader(
    title: String,
    activeAsc: Boolean?,
    alignEnd: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalAbPalette.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(AbRadius.chip)
    Row(
        modifier
            .clip(shape)
            .abHoverHighlight(interaction, shape = shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
    ) {
        Text(
            text = title,
            style = AbType.caption1.copy(fontWeight = if (activeAsc != null) FontWeight.SemiBold else FontWeight.Normal),
            color = if (activeAsc != null) p.accent else p.secondaryLabel,
        )
        if (activeAsc != null) {
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = if (activeAsc) AbIcons.ChevronUp else AbIcons.ChevronDown,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = p.accent,
            )
        }
    }
}

@Composable
private fun InlineRowActionPill(
    text: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val shape = RoundedCornerShape(AbRadius.capsule)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .clip(shape)
            .background(tint.copy(alpha = if (isDark) 0.22f else 0.12f))
            .abHoverHighlight(interaction, shape = shape)
            .abPressFeedback(interaction, pressedScale = 0.94f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = AbType.caption2.copy(fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1)
    }
}

@Composable
private fun InlineRowStatusBadge(
    text: String,
    tint: Color,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val shape = RoundedCornerShape(AbRadius.capsule)
    Box(
        Modifier
            .clip(shape)
            .background(tint.copy(alpha = if (isDark) 0.18f else 0.10f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = AbType.caption2.copy(fontWeight = FontWeight.Medium), color = tint, maxLines = 1)
    }
}
