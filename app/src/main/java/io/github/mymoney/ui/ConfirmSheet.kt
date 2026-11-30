package io.github.mymoney.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.rememberTextMeasurer
import io.github.mymoney.R
import io.github.mymoney.data.LedgerConfig
import io.github.mymoney.data.NoteTemplate
import io.github.mymoney.data.NoteSuggester
import io.github.mymoney.ui.design.CompactAbSwitch
import io.github.mymoney.ui.design.AbWindowWidthClass
import io.github.mymoney.ui.design.AppDialog
import io.github.mymoney.ui.design.AppDialogActions
import io.github.mymoney.ui.design.CategoryBadge
import io.github.mymoney.ui.design.GlassBottomSheetBox
import io.github.mymoney.ui.design.LocalAbWindowLayout
import io.github.mymoney.ui.design.LocalInModalSurface
import io.github.mymoney.ui.design.abHoverHighlight
import io.github.mymoney.ui.design.floatingSheetViewportPadding
import io.github.mymoney.ui.design.amountTint
import io.github.mymoney.ui.design.AbEasing
import androidx.compose.ui.graphics.luminance
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbMotion
import io.github.mymoney.ui.design.AbRadius
import io.github.mymoney.ui.design.AbSize
import io.github.mymoney.ui.design.AbSpacing
import io.github.mymoney.ui.design.AbSpring
import io.github.mymoney.ui.design.AbTextButton
import io.github.mymoney.ui.design.AbType
import io.github.mymoney.ui.design.GlassCircleIconButton
import io.github.mymoney.ui.design.abPressFeedback
import io.github.mymoney.ui.design.displayTracking
import io.github.mymoney.ui.design.tabular
import io.github.mymoney.ui.design.LocalAbPalette
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import io.github.mymoney.ui.design.LocalLiquidGlassEnabled
import io.github.mymoney.ui.design.LocalReduceTransparency
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.PrimaryButton
import io.github.mymoney.ui.design.Segmented
import io.github.mymoney.ui.design.rememberAbHaptic
import io.github.mymoney.ui.design.swatchFor
import com.example.billkit.BillDraft
import com.example.billkit.BillType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 确认卡本体（紧凑底部 Sheet，plan1.0 批次1）。
 *
 * 金额、分类、账户与可选备注直接可编辑，来源信息折叠。
 * 手动新建/编辑支持账本时间；宿主仅在真实保存成功后收起。
 *
 * **两种关闭要分开**（用户确认的规则）：
 *  - [onIgnore]：右上角「忽略」，宿主保存 IGNORED，仍可在识别历史重新打开；
 *  - [onDismiss]：下滑、点空白、返回键 —— 只是"先不处理"，宿主把草稿放回待确认。
 *
 * 三个宿主共用这张卡：[io.github.mymoney.overlay.ConfirmOverlay]、[ConfirmActivity]、
 * [BillEditorDialog]。这里不碰窗口、不碰落库。
 */
@Composable
fun ConfirmSheet(
    draft: BillDraft,
    onSave: (BillDraft) -> Unit,
    // Kept for existing capture hosts; external export belongs to Settings.
    onImport: (BillDraft) -> Unit,
    onIgnore: () -> Unit,
    onDismiss: (BillDraft) -> Unit = { onIgnore() },
    onDraftChange: (BillDraft) -> Unit = {},
    editableDetails: Boolean = false,
    saveLabel: String = "记一笔",
    ignoreLabel: String = "忽略",
    showImport: Boolean = true,
    saving: Boolean = false,
    busyLabel: String = "保存中…",
    errorMessage: String? = null,
    assetHint: String? = null,
    reviewNotice: String? = null,
    amountVisibility: Boolean = true,
    sharedAmountProgress: Float? = null,
    managedEditorExit: Boolean = false,
    editorExiting: Boolean = false,
    onAmountFontSize: ((androidx.compose.ui.unit.TextUnit) -> Unit)? = null,
    onAmountBounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    onPickerBackHandler: (((() -> Boolean)?) -> Unit)? = null,
    backdrop: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    backdropOrigin: Offset = Offset.Zero,
    noteSuggestions: (current: BillDraft) -> List<NoteSuggester.Suggestion> = { emptyList() },
) {
    // 所有宿主统一在卡片中查账本；重开卡片重新对照，不在采集事务里重复查询。
    val context = androidx.compose.ui.platform.LocalContext.current
    var effectiveDuplicates by remember(draft.historyId, draft.priceCents, draft.timeMillis, draft.account) {
        mutableStateOf<List<io.github.mymoney.data.DuplicateProbe.Hit>>(emptyList())
    }
    LaunchedEffect(draft.historyId, draft.priceCents, draft.timeMillis, draft.type, draft.account) {
        effectiveDuplicates = runCatching {
            val db = io.github.mymoney.data.AppDb.get(context.applicationContext)
            io.github.mymoney.data.DuplicateProbe.findSuspects(db, draft)
        }.getOrDefault(emptyList())
    }
    val p = LocalAbPalette.current
    DisposableEffect(draft.historyId) {
        val id = draft.historyId
        if (id != null) io.github.mymoney.data.CaptureEditLocks.acquire(id)
        onDispose { if (id != null) io.github.mymoney.data.CaptureEditLocks.release(id) }
    }
    val reduceMotion = LocalReduceMotion.current
    val haptic = rememberAbHaptic()

    var type by rememberSaveable { mutableStateOf(draft.type) }
    var reimbursable by rememberSaveable { mutableStateOf(draft.reimbursable && draft.type == BillType.EXPENSE) }
    var pendingType by remember { mutableStateOf<BillType?>(null) }
    val historyRecords by io.github.mymoney.data.RecognitionStore.records.collectAsStateWithLifecycle()
    val liveRow = historyRecords.firstOrNull { it.id == draft.historyId &&
        it.status == io.github.mymoney.data.RecognitionStatus.PENDING }
    var evidence by remember(draft.historyId) { mutableStateOf(draft) }
    var evidenceVersion by remember(draft.historyId) { mutableStateOf<String?>(null) }
    var touched by rememberSaveable(draft.historyId) { mutableStateOf(draft.captureTouchedFields) }
    SideEffect { draft.historyId?.let { io.github.mymoney.data.CaptureEditLocks.touch(it, touched) } }
    fun touch(fields: Long) {
        touched = touched or fields
        draft.historyId?.let { io.github.mymoney.data.CaptureEditLocks.touch(it, fields) }
    }
    val visualNotices by io.github.mymoney.ocr.OcrReviewNotices.messages.collectAsStateWithLifecycle()
    val displayedReviewNotice = reviewNotice ?: draft.historyId?.let { visualNotices[it] }
    val visualEditable = editableDetails && draft.historyId == null && draft.sourcePkg.startsWith("io.github.mymoney.manual.ocr.")
    var visualMerchant by rememberSaveable(draft.sourcePkg) { mutableStateOf<String?>(null) }
    var visualMethod by rememberSaveable(draft.sourcePkg) { mutableStateOf<String?>(null) }
    val merchant = (if (visualEditable) visualMerchant else null) ?: evidence.merchant.orEmpty()
    var timeMillis by rememberSaveable { mutableStateOf(draft.timeMillis) }
    var timeOpen by remember { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf(draft.category) }
    var subCategory by rememberSaveable { mutableStateOf(draft.subCategory) }
    var account by rememberSaveable { mutableStateOf(draft.account) }
    var transferAccountId by rememberSaveable { mutableStateOf(draft.transferAccountId) }
    var note by rememberSaveable { mutableStateOf(draft.note.orEmpty()) }
    var noteOrigin by rememberSaveable { mutableStateOf(draft.noteOrigin) }
    val templateSnapshot = rememberSaveable { draft.noteTemplateSnapshot ?: LedgerConfig.noteTemplate }
    var noteFillOpen by rememberSaveable { mutableStateOf(false) }
    var discardPrompt by remember { mutableStateOf(false) }
    var discardAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    // 仅挡住宿主saving重组前的连续点按，不能在失败后留下永久锁。
    var dispatching by remember { mutableStateOf(false) }
    LaunchedEffect(dispatching) {
        if (dispatching) {
            withFrameNanos { }
            dispatching = false
        }
    }
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    var categoryOpen by rememberSaveable { mutableStateOf(false) }
    var accountOpen by rememberSaveable { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    /** 点气泡前的字段；非空时显示「撤销」 */
    var undo by remember { mutableStateOf<String?>(null) }

    var configVersion by remember { mutableStateOf(0) }
    val groups = remember(type, configVersion) { LedgerConfig.groupsFor(type) }
    val assetAccounts by io.github.mymoney.data.AssetStore.accounts.collectAsStateWithLifecycle()
    // 确认卡只列已设余额且开启「在确认卡显示」的账户 + 当前已选/兜底「钱包」，保持单行横滑轻巧克制。
    val accounts = remember(assetAccounts, configVersion, account) {
        val visible = assetAccounts
            .filter { !it.archived && (it.initialized || it.name == "钱包") && (it.quickSelect || it.name == account) }
            .sortedWith(compareBy({ it.sortOrder }, { it.createdAt }, { it.id }))
            .map { it.name }
            .distinct()
        visible.ifEmpty { listOf("钱包") }
    }
    val subs = remember(category, groups) { groups.firstOrNull { it.name == category }?.subs.orEmpty() }

    // ---- 金额：新建为空（0.00 只是占位）；已有金额首次点入全选，直接键入即替换 ----
    val isNew = draft.priceCents <= 0L
    LaunchedEffect(accounts) {
        if (isNew && editableDetails && account == null && (touched and io.github.mymoney.data.CaptureFields.ACCOUNT == 0L)) {
            account = accounts.firstOrNull()
        }
    }
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initialAmountText(draft.priceCents))) }
    var selectAllOnFocus by remember { mutableStateOf(!isNew) }
    var forceSelectAll by remember { mutableStateOf(false) }
    val amountFocus = remember { FocusRequester() }
    var amountWidth by remember { mutableIntStateOf(0) }
    val amountMeasurer = rememberTextMeasurer()
    LaunchedEffect(Unit) { if (isNew && editableDetails) runCatching { amountFocus.requestFocus() } }
    val validAmount = parseAmountCents(amount.text)
    val amountInvalid = amount.text.isNotBlank() && validAmount == null

    fun current(): BillDraft = evidence.copy(
        priceCents = validAmount ?: draft.priceCents,
        type = type,
        merchant = if (visualEditable && visualMerchant != null) visualMerchant?.trim()?.ifBlank { null } else evidence.merchant,
        method = if (visualEditable && visualMethod != null) visualMethod?.trim()?.ifBlank { null } else evidence.method,
        timeMillis = timeMillis,
        category = category.takeUnless { type == BillType.TRANSFER },
        subCategory = subCategory.takeUnless { type == BillType.TRANSFER },
        transferAccountId = transferAccountId.takeIf { type == BillType.TRANSFER },
        account = account,
        note = note.trim().ifBlank { null },
        noteOrigin = noteOrigin, noteTemplateSnapshot = templateSnapshot,
        captureVersion = evidenceVersion, captureTouchedFields = touched,
        reimbursable = reimbursable && type == BillType.EXPENSE,
    )
    LaunchedEffect(liveRow) {
        liveRow?.let { row ->
            val next = row.toDraft()
            val blocked = touched or row.protectedFields
            fun untouched(flag: Long) = blocked and flag == 0L
            if (untouched(io.github.mymoney.data.CaptureFields.TIME)) timeMillis = next.timeMillis
            if (untouched(io.github.mymoney.data.CaptureFields.CATEGORY)) category = next.category
            if (untouched(io.github.mymoney.data.CaptureFields.SUBCATEGORY)) subCategory = next.subCategory
            if (untouched(io.github.mymoney.data.CaptureFields.ACCOUNT)) { account = next.account; transferAccountId = next.transferAccountId }
            if (untouched(io.github.mymoney.data.CaptureFields.NOTE)) { note = next.note.orEmpty(); noteOrigin = next.noteOrigin }
            evidence = next
            evidenceVersion = io.github.mymoney.data.CaptureMergePolicy.version(row)
        }
    }
    LaunchedEffect(type, category, subCategory, account, transferAccountId, timeMillis) {
        if (noteOrigin == NoteTemplate.TEMPLATE) note = NoteTemplate.render(current(), templateSnapshot)
    }
    val editedDraft = current()
    val latestDraftChange by rememberUpdatedState(onDraftChange)
    LaunchedEffect(editedDraft) { latestDraftChange(editedDraft) }
    // noteSuggestions 本身也是 key：最近账单是异步读的，读完换了一个新的 lambda，要重算
    val suggestions = remember(noteSuggestions, editedDraft) { noteSuggestions(current()) }
    var closing by remember { mutableStateOf(false) }
    val locked = (draft.historyId != null && !editableDetails && evidenceVersion == null) ||
        (liveRow != null && evidenceVersion != io.github.mymoney.data.CaptureMergePolicy.version(liveRow)) || saving || dispatching || closing || editorExiting || (sharedAmountProgress != null && sharedAmountProgress < 1f)
    val picker = remember { CategoryPickerState() }
    var categoryViewport by remember { mutableStateOf(Rect.Zero) }
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    val currentLocked by rememberUpdatedState(locked)
    fun selectSub(group: String, sub: String, pulse: Boolean = true) {
        if (locked || groups.none { it.name == group && sub in it.subs }) return
        if (pulse) haptic.tick()
        touch(io.github.mymoney.data.CaptureFields.CATEGORY or io.github.mymoney.data.CaptureFields.SUBCATEGORY)
        category = group
        subCategory = sub
        undo = null
    }
    val currentSelectSub by rememberUpdatedState<(String, String) -> Unit>({ group, sub -> selectSub(group, sub, false) })
    val currentOpenPicker by rememberUpdatedState<(String, Rect, Boolean) -> Unit>({ group, anchor, sliding ->
        if (!locked) groups.firstOrNull { it.name == group }?.takeIf { it.subs.isNotEmpty() }?.let {
            haptic.select()
            picker.show(CategoryPickerRequest(group, it.subs, anchor,
                subCategory.takeIf { category == group }, sliding, categoryViewport))
        }
    })
    LaunchedEffect(locked) { if (locked) picker.cancel() }
    DisposableEffect(onPickerBackHandler) {
        onPickerBackHandler?.invoke { when { timeOpen -> { timeOpen = false; true }; picker.open -> { picker.cancel(); true }; noteFillOpen -> { noteFillOpen=false; true }; detailsOpen -> { detailsOpen=false; true }; else -> false } }
        onDispose { onPickerBackHandler?.invoke(null) }
    }

    // ---- 进出场与下滑关闭 ----
    val windowLayout = LocalAbWindowLayout.current
    val isDualColumn = windowLayout.useDualColumnConfirmSheet
    val isCentered = isDualColumn || (windowLayout.useCenteredConfirmCard && windowLayout.widthClass == AbWindowWidthClass.EXPANDED)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val centeredDriftPx = with(density) { 180.dp.toPx() }
    val offsetY = remember(isCentered, sharedAmountProgress) {
        Animatable(
            when {
                reduceMotion || sharedAmountProgress != null -> 0f
                isCentered -> centeredDriftPx
                else -> screenHeightPx
            },
        )
    }
    val animAlpha = remember(isCentered, sharedAmountProgress) {
        Animatable(
            if (sharedAmountProgress != null) 1f
            else if (reduceMotion || isCentered) 0f
            else 1f,
        )
    }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableStateOf(0f) }
    LaunchedEffect(reduceMotion, sharedAmountProgress == null, isCentered) {
        if (reduceMotion && sharedAmountProgress == null) {
            offsetY.snapTo(0f)
            animAlpha.animateTo(1f, tween(140, easing = AbEasing.EaseOut))
        } else if (sharedAmountProgress != null) {
            animAlpha.snapTo(1f)
            offsetY.snapTo(0f)
        } else if (isCentered) {
            launch { animAlpha.animateTo(1f, tween(180, easing = AbEasing.EaseOut)) }
            launch { offsetY.animateTo(0f, AbSpring.modalFloat(false)) }
        } else {
            animAlpha.snapTo(1f)
            offsetY.animateTo(0f, AbSpring.sheetFloat(false))
        }
    }
    LaunchedEffect(editorExiting, sharedAmountProgress == null, reduceMotion, isCentered) {
        if (editorExiting && sharedAmountProgress == null) {
            if (reduceMotion) animAlpha.animateTo(0f, tween(110, easing = AbEasing.EaseOut))
            else if (isCentered) {
                launch { animAlpha.animateTo(0f, tween(130, easing = AbEasing.EaseOut)) }
                launch { offsetY.animateTo(centeredDriftPx, tween(150, easing = AbEasing.EaseOut)) }
            } else offsetY.animateTo(screenHeightPx, tween(180, easing = AbEasing.EaseOut))
        }
    }

    var closeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // A failed asynchronous dismiss/ignore keeps the host alive; bring its editor back.
    // Include saving so another attempt reporting the same error also unlocks the card.
    LaunchedEffect(errorMessage, saving) {
        if (!saving && errorMessage != null) {
            closeJob?.cancel()
            closeJob = null
            dragging = false
            dragOffset = 0f
            offsetY.snapTo(0f)
            animAlpha.snapTo(1f)
            closing = false
        }
    }

    fun closeAnimated(dragVelocity: Float? = null, then: () -> Unit) {
        if (locked || closing) return
        closing = true
        if (managedEditorExit) { then(); return }
        closeJob = scope.launch {
            var delivered = false
            try {
                if (reduceMotion) {
                    animAlpha.animateTo(0f, tween(110, easing = AbEasing.EaseOut))
                } else if (isCentered && dragVelocity == null) {
                    coroutineScope {
                        launch { animAlpha.animateTo(0f, tween(130, easing = AbEasing.EaseOut)) }
                        launch { offsetY.animateTo(centeredDriftPx, tween(150, easing = AbEasing.EaseOut)) }
                    }
                } else if (dragVelocity != null) {
                    offsetY.animateTo(screenHeightPx, AbSpring.sheetFloat(false), initialVelocity = dragVelocity)
                } else {
                    offsetY.animateTo(screenHeightPx, tween(180, easing = AbEasing.EaseOut))
                }
                delivered = true
                then()
            } finally {
                if (!delivered) closing = false
            }
        }
    }
    fun requestClose(dragVelocity: Float? = null, action: () -> Unit) {
        if (locked) return
        if (editableDetails && editorFieldsChanged(draft, current(), amount.text)) {
            discardAction = action
            discardPrompt = true
        } else closeAnimated(dragVelocity, action)
    }
    fun dismiss(dragVelocity: Float? = null) {
        if (locked) return
        if (timeOpen) { timeOpen = false; return }
        if (noteFillOpen) { noteFillOpen = false; return }
        if (detailsOpen) { detailsOpen = false; return }
        if (picker.open) picker.cancel()
        else { haptic.select(); requestClose(dragVelocity) { onDismiss(current()) } }
    }
    fun ignore() { if (!locked) { haptic.warn(); requestClose(action = onIgnore) } }
    LaunchedEffect(discardPrompt) {
        if (discardPrompt && offsetY.value > 0f) {
            if (reduceMotion) offsetY.animateTo(0f, tween(110, easing = AbEasing.EaseOut))
            else offsetY.animateTo(0f, AbSpring.sheetFloat(false))
        }
    }
    if (discardPrompt) DiscardChangesDialog(onContinue = { discardPrompt = false; discardAction = null },
        onDiscard = { val action = discardAction; discardPrompt = false; discardAction = null; if (action != null) closeAnimated(then = action) })
    // 悬浮窗没有 OnBackPressedDispatcher（宿主在 View 层自己接返回键），只在 Activity 宿主里注册
    if (androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current != null) {
        ActiveBackHandler { if (!locked) dismiss() }
    }

    val pickerBackdrop = rememberGraphicsLayer()
    val usePickerGlass = android.os.Build.VERSION.SDK_INT >= 31 &&
        LocalLiquidGlassEnabled.current && !LocalReduceTransparency.current && !reduceMotion

    val sheetAlignment = if (isCentered) Alignment.Center else Alignment.BottomCenter
    Box(Modifier.fillMaxSize().onGloballyPositioned { hostOrigin = it.boundsInRoot().topLeft }, contentAlignment = sheetAlignment) {
        Box(
            Modifier.fillMaxSize().then(
                if (usePickerGlass && picker.open) Modifier.drawWithContent {
                    pickerBackdrop.record { this@drawWithContent.drawContent() }
                    drawLayer(pickerBackdrop)
                } else Modifier,
            ),
            contentAlignment = sheetAlignment,
        ) {
        // 压暗层：识别草稿回待确认；编辑器由宿主处理取消。
        val maxDimAlpha = if (isCentered) (if (p.pageBg.luminance() < 0.1f) 0.46f else 0.36f) else 0.32f
        Box(
            Modifier.fillMaxSize()
                .drawBehind {
                    val y = if (dragging) dragOffset else offsetY.value
                    val base = (maxDimAlpha * (1f - (y / (screenHeightPx * 0.7f).coerceAtLeast(1f)))).coerceIn(0f, maxDimAlpha)
                    drawRect(Color.Black.copy(alpha = base * animAlpha.value * (sharedAmountProgress ?: 1f)))
                }
                .clickable(remember { MutableInteractionSource() }, indication = null, enabled = !locked) { dismiss() }
                .semantics { contentDescription = if (editableDetails) "取消编辑" else "关闭，稍后在待处理里查看" },
        )

        // Insets belong to the viewport, not the painted card. The padding modifiers
        // consume ancestor insets and share consumption, so IME/navigation avoidance
        // uses the remaining obstruction rather than adding two bottom gaps.
        BoxWithConstraints(
            Modifier.fillMaxSize().statusBarsPadding().padding(floatingSheetViewportPadding()),
            contentAlignment = sheetAlignment,
        ) {
            val sheetMaxWidth = when {
                isDualColumn -> 680.dp
                windowLayout.useCenteredConfirmCard -> 520.dp
                else -> 560.dp
            }
            val modalScale = if (isCentered && sharedAmountProgress == null) {
                0.95f + 0.05f * animAlpha.value
            } else {
                1f
            }
            GlassBottomSheetBox(
                backdrop = backdrop,
                backdropOrigin = backdropOrigin,
                modifier = Modifier
                    .widthIn(max = sheetMaxWidth)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = if (dragging) dragOffset else if (isCentered) offsetY.value * 0.08f else offsetY.value
                        scaleX = modalScale
                        scaleY = modalScale
                        alpha = animAlpha.value * (sharedAmountProgress ?: 1f)
                    }
                    .heightIn(max = maxHeight * if (isDualColumn) 0.88f else 0.92f)
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .testTag("confirm-sheet"),
            ) {
                val assetAccount = assetAccounts.firstOrNull { it.name == account }
                val transferEligible = assetAccounts.filter { !it.archived && it.initialized }
                val fromTransfer = transferEligible.firstOrNull { it.name == account }
                val toTransfer = transferEligible.firstOrNull { it.id == transferAccountId }
                val transferValid = type != BillType.TRANSFER || fromTransfer != null && toTransfer != null && fromTransfer.id != toTransfer.id
                val reimburseSwitch: (@Composable () -> Unit)? = if (type == BillType.EXPENSE) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = AbSpacing.s, end = AbSpacing.s)) {
                            Text("可报销", style = AbType.caption1, color = p.secondaryLabel)
                            CompactAbSwitch(checked = reimbursable, contentDescription = "可报销", onCheckedChange = { if (!locked) reimbursable = it })
                        }
                    }
                } else null

                val switchToType: (BillType) -> Unit = { next ->
                    if (!locked) {
                        touch(io.github.mymoney.data.CaptureFields.TYPE or io.github.mymoney.data.CaptureFields.CATEGORY or io.github.mymoney.data.CaptureFields.SUBCATEGORY)
                        if (type != next) {
                            haptic.tick(); picker.cancel()
                            if (reimbursable && type == BillType.EXPENSE) pendingType = next
                            else {
                                type = next
                                val nextGroups = LedgerConfig.groupsFor(next)
                                val nextCategory = if (isNew && editableDetails && next != BillType.TRANSFER)
                                    nextGroups.firstOrNull()?.name else null
                                category = nextCategory
                                subCategory = if (next == BillType.EXPENSE && nextCategory == "餐饮")
                                    io.github.mymoney.data.MealRules.defaultSubCategoryForFood(timeMillis, nextGroups)
                                else null
                            }
                        }
                        importError = null
                    }
                }

                pendingType?.let { next ->
                    AppDialog(title = "改为${typeLabel(next)}", onDismiss = { pendingType = null }) {
                        Text("这笔将不再可报销，已有的报销退回会在保存时撤销。", style = AbType.footnote, color = p.secondaryLabel)
                        AppDialogActions(
                            confirmLabel = "继续",
                            onConfirm = {
                                reimbursable = false
                                type = next
                                val nextGroups = LedgerConfig.groupsFor(next)
                                val nextCategory = if (isNew && editableDetails && next != BillType.TRANSFER)
                                    nextGroups.firstOrNull()?.name else null
                                category = nextCategory
                                subCategory = if (next == BillType.EXPENSE && nextCategory == "餐饮")
                                    io.github.mymoney.data.MealRules.defaultSubCategoryForFood(timeMillis, nextGroups)
                                else null
                                pendingType = null
                            },
                            onDismiss = { pendingType = null },
                        )
                    }
                }

                @Composable
                fun AmountHeroBlock(showIgnoreButton: Boolean, horizontalPad: androidx.compose.ui.unit.Dp) {
                    Column(
                        Modifier.padding(bottom = if (effectiveDuplicates.isNotEmpty()) AbSpacing.xs else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(if (effectiveDuplicates.isNotEmpty()) 0.dp else AbSpacing.s),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = horizontalPad)
                                .onGloballyPositioned { onAmountBounds?.invoke(it.boundsInRoot()) }
                                .graphicsLayer { alpha = if (amountVisibility) 1f else 0f },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("¥", style = AbType.amountTitle, color = amountTint(p, type.name), modifier = Modifier.padding(end = 6.dp))
                            val preferredAmountStyle = AbType.amountEntry.copy(
                                color = amountTint(p, type.name),
                                fontSize = AbType.amountEntry.fontSize / density.fontScale.coerceAtLeast(1f),
                            )
                            val naturalWidth = amountMeasurer.measure(amount.text.ifBlank { "0.00" }, preferredAmountStyle, maxLines = 1, softWrap = false).size.width
                            val fit = if (amountWidth > 0) ((amountWidth - 2f) / naturalWidth.coerceAtLeast(1)).coerceIn(0.1f, 1f) else 1f
                            val amountStyle = preferredAmountStyle.displayTracking(preferredAmountStyle.fontSize.value * fit)
                            SideEffect { if (amountWidth > 0) onAmountFontSize?.invoke(amountStyle.fontSize) }
                            BasicTextField(
                                value = amount,
                                onValueChange = { next ->
                                    if (next.text != amount.text) touch(io.github.mymoney.data.CaptureFields.AMOUNT)
                                    undo = null
                                    amount = if (forceSelectAll) {
                                        forceSelectAll = false
                                        next.copy(selection = TextRange(0, next.text.length))
                                    } else next
                                    importError = null
                                },
                                singleLine = true,
                                enabled = !locked,
                                textStyle = amountStyle,
                                cursorBrush = SolidColor(p.accent),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).onSizeChanged { amountWidth = it.width }.focusRequester(amountFocus)
                                    .onFocusChanged { state ->
                                        // 只在第一次获得焦点时全选；之后再点保留光标位置，不丢已输入内容
                                        if (state.isFocused && selectAllOnFocus) {
                                            selectAllOnFocus = false
                                            forceSelectAll = true
                                            amount = amount.copy(selection = TextRange(0, amount.text.length))
                                        }
                                    }
                                    .semantics { contentDescription = "${typeLabel(type)}金额"; if (amountInvalid) error("请输入大于0且不超过一百万元的金额") },
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (amount.text.isEmpty()) Text("0.00", style = amountStyle.copy(color = p.tertiaryLabel))
                                        inner()
                                    }
                                },
                            )
                            if (showIgnoreButton) {
                                val ignoreInteraction = remember { MutableInteractionSource() }
                                Box(
                                    Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                                        .abPressFeedback(ignoreInteraction, enabled = !locked, pressedScale = 0.95f, pressedAlpha = 0.65f)
                                        .clickable(interactionSource = ignoreInteraction, indication = null, enabled = !locked) { ignore() }
                                        .semantics { role = Role.Button; contentDescription = if (editableDetails) "取消编辑" else "忽略，可在记录历史重新打开" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(ignoreLabel, style = AbType.footnote, color = p.secondaryLabel)
                                }
                            }
                        }
                        if (amountInvalid) Text(
                            "请输入有效金额",
                            color = p.red,
                            style = AbType.caption1,
                            modifier = Modifier.padding(horizontal = horizontalPad)
                                .semantics { liveRegion = LiveRegionMode.Polite; error("金额无效") },
                        )
                        if (effectiveDuplicates.isNotEmpty()) DuplicateSuspectedNotice()
                    }
                }

                @Composable
                fun NoteAndSuggestionsBlock(horizontalPad: androidx.compose.ui.unit.Dp) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = horizontalPad)) {
                        CompactNoteField(note, !locked) { touch(io.github.mymoney.data.CaptureFields.NOTE); note = it; noteOrigin = NoteTemplate.USER; undo = null }
                    }
                    if (suggestions.isNotEmpty() || undo != null) LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "备注建议" },
                    ) {
                        undo?.let { previous ->
                            item(key = "undo") {
                                SuggestionBubble("撤销", accent = true, enabled = !locked) {
                                    touch(io.github.mymoney.data.CaptureFields.NOTE); haptic.tick(); note = previous; noteOrigin = NoteTemplate.USER; undo = null
                                }
                            }
                        }
                        itemsIndexed(suggestions, key = { _, suggestion -> "s:" + suggestion.label }) { _, suggestion ->
                            SuggestionBubble(suggestion.label, enabled = !locked) {
                                touch(io.github.mymoney.data.CaptureFields.NOTE); haptic.tick(); undo = note; note = suggestion.note; noteOrigin = NoteTemplate.SUGGESTION
                            }
                        }
                    }
                }

                @Composable
                fun TimeAndDetailsBlock(horizontalPad: androidx.compose.ui.unit.Dp) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = horizontalPad), verticalAlignment = Alignment.CenterVertically) {
                        val timeInteraction = remember { MutableInteractionSource() }
                        val canPickTime = editableDetails || type == BillType.TRANSFER
                        Row(
                            Modifier.weight(1f).heightIn(min = 48.dp)
                                .then(
                                    if (canPickTime) {
                                        Modifier
                                            .abPressFeedback(timeInteraction, enabled = !locked, pressedScale = 0.985f, pressedAlpha = 0.72f)
                                            .clickable(interactionSource = timeInteraction, indication = null, enabled = !locked) { picker.cancel(); timeOpen = true }
                                            .semantics { role = Role.Button; contentDescription = "选择记账日期和时间" }
                                    } else Modifier,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            Text("时间", style = AbType.caption1, color = p.secondaryLabel)
                            Text(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timeMillis)), style = AbType.footnote.tabular(), color = p.label)
                        }
                        AbTextButton(
                            text = if (detailsOpen) "收起" else "更多",
                            enabled = !locked,
                            onClick = { picker.cancel(); detailsOpen = !detailsOpen; if (!detailsOpen) noteFillOpen = false },
                        )
                    }
                    if (editableDetails && timeMillis > System.currentTimeMillis() && assetAccount?.initialized == true)
                        Text("保存即更新当前余额", style = AbType.caption1, color = p.secondaryLabel, modifier = Modifier.padding(horizontal = horizontalPad))
                    AnimatedVisibility(
                        visible = detailsOpen,
                        enter = if (reduceMotion) fadeIn(tween(140, easing = AbEasing.EaseOut))
                        else expandVertically(tween(220, easing = AbEasing.EaseOut)) + fadeIn(tween(180, easing = AbEasing.EaseOut)),
                        exit = if (reduceMotion) fadeOut(tween(110, easing = AbEasing.EaseOut))
                        else shrinkVertically(tween(180, easing = AbEasing.EaseOut)) + fadeOut(tween(130, easing = AbEasing.EaseOut)),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = horizontalPad), verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
                            Text("来源信息", style = AbType.caption1, color = p.secondaryLabel)
                            if (visualEditable) {
                                OcrCorrectionField("商户", merchant, !locked) {
                                    touch(io.github.mymoney.data.CaptureFields.MERCHANT); visualMerchant = it.take(80)
                                }
                                OcrCorrectionField("支付方式", visualMethod ?: evidence.method.orEmpty(), !locked) {
                                    touch(io.github.mymoney.data.CaptureFields.METHOD); visualMethod = it.take(80)
                                }
                            } else {
                                if (merchant.isNotBlank()) DetailLine("商户", merchant)
                                evidence.method?.let { DetailLine("支付方式", it) }
                            }
                            evidence.orderTail?.let { DetailLine("单号尾号", it) }
                            evidence.productName?.takeIf(String::isNotBlank)?.let { product ->
                                DetailLine("商品说明", product)
                                AbTextButton(
                                    text = "用作备注",
                                    enabled = !locked,
                                    onClick = {
                                        touch(io.github.mymoney.data.CaptureFields.NOTE)
                                        note = product; noteOrigin = NoteTemplate.USER; undo = null
                                    },
                                )
                            }
                            sourceLabel(draft)?.let { DetailLine("来源", it) }
                            assetHint?.let { Text(it, style = AbType.caption1, color = p.secondaryLabel) }
                            if (draft.sourcePkg in setOf("com.tencent.mm", "com.eg.android.AlipayGphone") && merchant.isNotBlank() && type != BillType.TRANSFER) {
                                AbTextButton(
                                    text = if (noteFillOpen) "收起备注设置" else "设置此商家的备注",
                                    enabled = !locked,
                                    onClick = { noteFillOpen = !noteFillOpen },
                                )
                                if (noteFillOpen && !locked) InlineMerchantNoteEditor(current(), templateSnapshot, onClose = { noteFillOpen = false }, onSaved = { updated ->
                                    touch(io.github.mymoney.data.CaptureFields.NOTE); note = updated.note.orEmpty(); noteOrigin = updated.noteOrigin; undo = null; noteFillOpen = false
                                })
                            }
                        }
                    }
                }

                @Composable
                fun PrimarySaveFooter(horizontalPad: androidx.compose.ui.unit.Dp, bottomPad: androidx.compose.ui.unit.Dp) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad)
                            .padding(top = AbSpacing.xs, bottom = bottomPad),
                        verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        (errorMessage ?: importError)?.let {
                            Text(
                                "操作未完成：$it",
                                color = p.red,
                                style = AbType.footnote,
                                modifier = Modifier.semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    error(it)
                                },
                            )
                        }
                        displayedReviewNotice?.let {
                            Text(
                                it,
                                style = AbType.footnote,
                                color = p.secondaryLabel,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AbSpacing.m)) {
                            PrimaryButton(
                                text = saveLabel,
                                busy = saving,
                                busyLabel = busyLabel,
                                enabled = validAmount != null && transferValid && !locked,
                                onClick = {
                                    if (validAmount != null && !saving && !dispatching) {
                                        dispatching = true
                                        try { onSave(current()) }
                                        catch (error: IllegalArgumentException) {
                                            dispatching = false
                                            importError = error.message ?: "无法保存，请检查账单"
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                CompositionLocalProvider(LocalInModalSurface provides true) {
                if (!isDualColumn) {
                    Column(Modifier.fillMaxWidth()) {
                        io.github.mymoney.ui.design.SheetDragGrabber(
                            enabled = !locked,
                            offsetY = offsetY,
                            onDragOffsetChange = { isDrag, nextOffset ->
                                dragging = isDrag
                                dragOffset = nextOffset
                            },
                            onDismiss = { if (!locked) dismiss() },
                            onDragDismiss = { v -> if (!locked) dismiss(v) },
                        )

                        Column(
                            Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = AbSpacing.s),
                            verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
                        ) {
                            AmountHeroBlock(showIgnoreButton = true, horizontalPad = AbSpacing.xl)
                            Segmented(
                                options = BillType.entries.map(::typeLabel),
                                selected = BillType.entries.indexOf(type),
                                enabled = !locked,
                                onSelect = { index -> switchToType(BillType.entries[index]) },
                                modifier = Modifier.padding(horizontal = AbSpacing.xl),
                            )
                            if (type == BillType.TRANSFER) {
                                ChipRow(label = "转出账户", items = transferEligible.map { it.name }, selected = account, enabled = !locked,
                                    onToggle = { name -> touch(io.github.mymoney.data.CaptureFields.ACCOUNT); haptic.tick(); account = name })
                                ChipRow(label = "转入账户", items = transferEligible.map { it.name }, selected = toTransfer?.name, enabled = !locked,
                                    onToggle = { name -> touch(io.github.mymoney.data.CaptureFields.ACCOUNT); haptic.tick(); transferAccountId = transferEligible.firstOrNull { it.name == name }?.id })
                                if (transferEligible.size < 2) Text("请先在设置→资产为至少两个账户设置余额", style = AbType.caption1, color = p.secondaryLabel,
                                    modifier = Modifier.padding(horizontal = AbSpacing.xl))
                                else if (fromTransfer != null && fromTransfer.id == toTransfer?.id) Text("转出和转入账户不能相同", style = AbType.caption1, color = p.red,
                                    modifier = Modifier.padding(horizontal = AbSpacing.xl))
                            } else {
                                if (groups.isEmpty()) EmptyLedgerPickerActions("分类", !locked,
                                    onAdd = { LedgerConfig.addGroup(type, it); configVersion++ }, onRestored = { configVersion++ })
                                ChipRow(
                                    label = "分类", items = groups.map { it.name }, selected = category, enabled = !locked,
                                    displayName = { name -> if (category == name && subCategory != null) "$name · $subCategory" else name },
                                    onViewport = { categoryViewport = it },
                                    slideFor = { name -> groups.firstOrNull { it.name == name }?.subs?.isNotEmpty() == true },
                                    onSlideStart = { name, anchor -> currentOpenPicker(name, anchor, true) }, onSlideMove = picker::move,
                                    onSlideRelease = { picker.release()?.let { (group, sub) -> currentSelectSub(group, sub) } }, onSlideCancel = picker::cancel,
                                    onOpenSub = { name, anchor -> currentOpenPicker(name, anchor, false) },
                                    onToggle = { name ->
                                        if (!currentLocked) {
                                            touch(io.github.mymoney.data.CaptureFields.CATEGORY or io.github.mymoney.data.CaptureFields.SUBCATEGORY)
                                            haptic.tick()
                                            val nextCategory = if (category == name) null else name
                                            category = nextCategory
                                            subCategory = if (nextCategory == "餐饮")
                                                io.github.mymoney.data.MealRules.defaultSubCategoryForFood(timeMillis, groups)
                                            else null
                                        }
                                    },
                                    trailing = reimburseSwitch,
                                )
                                if (accounts.isEmpty()) Text(
                                    "请先在资产中添加账户",
                                    style = AbType.caption1,
                                    color = p.secondaryLabel,
                                    modifier = Modifier.padding(horizontal = AbSpacing.xl),
                                )
                                ChipRow(label = "账户", items = accounts, selected = account, enabled = !locked,
                                    onToggle = { name -> touch(io.github.mymoney.data.CaptureFields.ACCOUNT); haptic.tick(); account = if (account == name) null else name })
                            }
                            NoteAndSuggestionsBlock(horizontalPad = AbSpacing.xl)
                            TimeAndDetailsBlock(horizontalPad = AbSpacing.xl)
                        }

                        // ---- 动作（固定在卡片底部，键盘弹出或展开建议时不顶出视口） ----
                        PrimarySaveFooter(horizontalPad = AbSpacing.xl, bottomPad = AbSpacing.l)
                    }
                } else {
                    val isDark = p.pageBg.luminance() < 0.1f
                    Column(Modifier.fillMaxWidth()) {
                        // Top bar: Type selector + Close/Ignore action
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = AbSpacing.xl, end = AbSpacing.l, top = AbSpacing.l, bottom = AbSpacing.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.m),
                        ) {
                            Segmented(
                                options = BillType.entries.map(::typeLabel),
                                selected = BillType.entries.indexOf(type),
                                enabled = !locked,
                                onSelect = { index -> switchToType(BillType.entries[index]) },
                                modifier = Modifier.weight(1f),
                            )
                            val ignoreInteraction = remember { MutableInteractionSource() }
                            Row(
                                Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(AbRadius.capsule))
                                    .background(p.fill)
                                    .abHoverHighlight(ignoreInteraction, shape = RoundedCornerShape(AbRadius.capsule), enabled = !locked)
                                    .abPressFeedback(ignoreInteraction, enabled = !locked, pressedScale = 0.94f, pressedAlpha = 0.72f)
                                    .clickable(interactionSource = ignoreInteraction, indication = null, enabled = !locked) { ignore() }
                                    .padding(horizontal = 12.dp)
                                    .semantics { role = Role.Button; contentDescription = if (editableDetails) "取消编辑" else "忽略，可在记录历史重新打开" },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(ignoreLabel, style = AbType.footnote, color = p.secondaryLabel)
                                Icon(AbIcons.Close, contentDescription = null, tint = p.secondaryLabel, modifier = Modifier.size(14.dp))
                            }
                        }

                        // Dual-Column Body (No IntrinsicSize.Min around verticalScroll)
                        Row(
                            Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .padding(horizontal = AbSpacing.xl)
                                .padding(bottom = AbSpacing.l),
                            horizontalArrangement = Arrangement.spacedBy(AbSpacing.l),
                        ) {
                            // Left Column: Hero Amount + Category Visual 4-col Grid (or Transfer From/To)
                            Column(
                                Modifier
                                    .weight(1.05f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(AbSpacing.m),
                            ) {
                                AmountHeroBlock(showIgnoreButton = false, horizontalPad = 0.dp)
                                if (type == BillType.TRANSFER) {
                                    ChipRow(
                                        label = "转出账户",
                                        items = transferEligible.map { it.name },
                                        selected = account,
                                        enabled = !locked,
                                        onToggle = { name -> touch(io.github.mymoney.data.CaptureFields.ACCOUNT); haptic.tick(); account = name },
                                    )
                                    ChipRow(
                                        label = "转入账户",
                                        items = transferEligible.map { it.name },
                                        selected = toTransfer?.name,
                                        enabled = !locked,
                                        onToggle = { name -> touch(io.github.mymoney.data.CaptureFields.ACCOUNT); haptic.tick(); transferAccountId = transferEligible.firstOrNull { it.name == name }?.id },
                                    )
                                    if (transferEligible.size < 2) {
                                        Text("请先在设置→资产为至少两个账户设置余额", style = AbType.caption1, color = p.secondaryLabel)
                                    } else if (fromTransfer != null && fromTransfer.id == toTransfer?.id) {
                                        Text("转出和转入账户不能相同", style = AbType.caption1, color = p.red)
                                    }
                                } else {
                                    DualColumnCategoryGrid(
                                        groups = groups,
                                        selectedCategory = category,
                                        selectedSubCategory = subCategory,
                                        enabled = !locked,
                                        isDark = isDark,
                                        onViewport = { categoryViewport = it },
                                        onToggleGroup = { groupName ->
                                            if (!currentLocked) {
                                                touch(io.github.mymoney.data.CaptureFields.CATEGORY or io.github.mymoney.data.CaptureFields.SUBCATEGORY)
                                                haptic.tick()
                                                val nextCategory = if (category == groupName) null else groupName
                                                category = nextCategory
                                                subCategory = if (nextCategory == "餐饮")
                                                    io.github.mymoney.data.MealRules.defaultSubCategoryForFood(timeMillis, groups)
                                                else null
                                            }
                                        },
                                        onSelectSub = { groupName, sub -> selectSub(groupName, sub, true) },
                                        onOpenSubPicker = { groupName, anchor -> currentOpenPicker(groupName, anchor, false) },
                                        onAddGroup = { LedgerConfig.addGroup(type, it); configVersion++ },
                                        onRestored = { configVersion++ },
                                    )
                                }
                            }

                            // Right Column: Account, Reimbursable, Note/Suggestions, Time, Details, Fixed Save CTA
                            val rightPaneShape = RoundedCornerShape(20.dp)
                            Column(
                                Modifier
                                    .weight(0.95f)
                                    .clip(rightPaneShape)
                                    .background(if (isDark) Color(0x14FFFFFF) else Color(0x0B767680)),
                            ) {
                                Column(
                                    Modifier
                                        .weight(1f, fill = false)
                                        .verticalScroll(rememberScrollState())
                                        .padding(top = AbSpacing.m, bottom = AbSpacing.s),
                                    verticalArrangement = Arrangement.spacedBy(AbSpacing.m),
                                ) {
                                    if (type != BillType.TRANSFER) {
                                        Column(
                                            Modifier.fillMaxWidth().padding(horizontal = AbSpacing.m),
                                            verticalArrangement = Arrangement.spacedBy(AbSpacing.xs),
                                        ) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text("账户", style = AbType.caption1, color = p.secondaryLabel, modifier = Modifier.weight(1f))
                                                reimburseSwitch?.invoke()
                                            }
                                            if (accounts.isEmpty()) {
                                                Text("请先在资产中添加账户", style = AbType.caption1, color = p.secondaryLabel)
                                            } else {
                                                FlowWrapAccountChips(
                                                    items = accounts,
                                                    selected = account,
                                                    enabled = !locked,
                                                    onToggle = { name ->
                                                        touch(io.github.mymoney.data.CaptureFields.ACCOUNT)
                                                        haptic.tick()
                                                        account = if (account == name) null else name
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    NoteAndSuggestionsBlock(horizontalPad = AbSpacing.m)
                                    TimeAndDetailsBlock(horizontalPad = AbSpacing.m)
                                }
                                PrimarySaveFooter(horizontalPad = AbSpacing.m, bottomPad = AbSpacing.m)
                            }
                        }
                    }
                }
                }
            }
        }
        }
        if (timeOpen) LedgerDateTimeDialog(timeMillis, onDismiss = { timeOpen = false }, onConfirm = {
            touch(io.github.mymoney.data.CaptureFields.TIME)
            timeMillis = it
            if (category == "餐饮") {
                val snapshot = io.github.mymoney.data.LocalRuleStore.snapshot()
                val mealNames = io.github.mymoney.data.MealRules.windowNames(snapshot.mealWindows)
                if (subCategory == null || subCategory in mealNames) {
                    subCategory = io.github.mymoney.data.MealRules.defaultSubCategoryForFood(it, groups, snapshot)
                }
            }
            timeOpen = false
        })
        CategoryPicker(picker, hostOrigin, backdrop = if (usePickerGlass) pickerBackdrop else null) { group, sub -> selectSub(group, sub) }
    }
}

/** 摘要本身就是修改入口，长文本换行且保持48dp触控。 */
@Composable
private fun ReceiptSummaryRow(label: String, value: String, expanded: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalAbPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .abPressFeedback(interaction, enabled = enabled, pressedScale = 0.99f, tintOverlay = true)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = AbSpacing.l, vertical = AbSpacing.s)
            .semantics { role = Role.Button; contentDescription = "$label：$value，点击修改"; stateDescription = if (expanded) "已展开" else "已收起" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AbSpacing.m),
    ) {
        Text(label, style = AbType.footnote, color = p.secondaryLabel)
        Text(value, style = AbType.body.copy(fontWeight = FontWeight.Medium), color = p.label, modifier = Modifier.weight(1f))
        Text(if (expanded) "收起" else "修改", style = AbType.caption1, color = p.accent)
    }
}

/**
 * 一行横滑的胶囊：左侧固定小标签，右侧可以左右滑动。
 * 打开时和选中项变化时自动把选中项滚进可视区（N1.3：当前项可见）。
 */
@Composable
private fun CategoryChoiceChip(
    name: String,
    selected: String?,
    enabled: Boolean,
    displayName: (String) -> String,
    slideFor: (String) -> Boolean,
    tintFor: ((String) -> Color)?,
    onStart: (String, Rect) -> Unit,
    onMove: (Offset) -> Unit,
    onRelease: () -> Unit,
    onCancel: () -> Unit,
    onOpen: (String, Rect) -> Unit,
    onToggle: (String) -> Unit,
) {
    var suppressHeldClick by remember { mutableStateOf(false) }
    val gestureScope = rememberCoroutineScope()
    fun endHeldClick() { gestureScope.launch { withFrameNanos { }; suppressHeldClick = false } }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val hasSubs = slideFor(name)
    SheetChip(
        displayName(name), selected == name, tintFor?.invoke(name), enabled = enabled,
        modifier = Modifier.onGloballyPositioned { coordinates = it }
            .categorySlide(
                name, enabled && hasSubs, { coordinates },
                onStart = { suppressHeldClick = true; onStart(name, it) },
                onMove = onMove,
                onRelease = { onRelease(); endHeldClick() },
                onCancel = { onCancel(); endHeldClick() },
                onPress = { suppressHeldClick = false },
            )
            .semantics {
                if (hasSubs && enabled) customActions = listOf(
                    androidx.compose.ui.semantics.CustomAccessibilityAction("选择${name}二级分类") {
                        coordinates?.takeIf { it.isAttached }?.let { onOpen(name, it.boundsInRoot()) }
                        true
                    },
                )
            },
    ) {
        if (suppressHeldClick) return@SheetChip
        if (hasSubs && selected == name) coordinates?.takeIf { it.isAttached }?.let { onOpen(name, it.boundsInRoot()) }
        else onToggle(name)
    }
}

@Composable
private fun ChipRow(
    label: String,
    items: List<String>,
    selected: String?,
    onToggle: (String) -> Unit,
    tintFor: ((String) -> Color)? = null,
    key: Any? = null,
    enabled: Boolean = true,
    slideFor: (String) -> Boolean = { false },
    onSlideStart: (String, Rect) -> Unit = { _, _ -> },
    onSlideMove: (Offset) -> Unit = {},
    onSlideRelease: () -> Unit = {},
    onSlideCancel: () -> Unit = {},
    onOpenSub: (String, Rect) -> Unit = { _, _ -> },
    onLabelClick: ((Rect) -> Unit)? = null,
    displayName: (String) -> String = { it },
    onViewport: (Rect) -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalAbPalette.current
    val reduceMotion = LocalReduceMotion.current
    // Empty category/account lists already expose their local add/reset actions above.
    if (items.isEmpty() && trailing == null) return
    val state = remember(key) { androidx.compose.foundation.lazy.LazyListState() }
    LaunchedEffect(key, selected, items) {
        val index = items.indexOf(selected)
        if (index >= 0) {
            val visible = state.layoutInfo.visibleItemsInfo
            val fully = visible.any { it.index == index && it.offset >= 0 &&
                it.offset + it.size <= state.layoutInfo.viewportEndOffset }
            if (!fully) {
                if (reduceMotion || visible.isEmpty()) state.scrollToItem(index, -24)
                else state.animateScrollToItem(index, -24)
            }
        }
    }
    var labelCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentStart by rememberUpdatedState(onSlideStart)
    val currentMove by rememberUpdatedState(onSlideMove)
    val currentRelease by rememberUpdatedState(onSlideRelease)
    val currentCancel by rememberUpdatedState(onSlideCancel)
    val currentOpen by rememberUpdatedState(onOpenSub)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (onLabelClick != null) "二级 ›" else label,
            style = AbType.caption1.copy(fontWeight = FontWeight.SemiBold),
            color = p.secondaryLabel,
            modifier = Modifier.onGloballyPositioned { labelCoordinates = it }
                .then(if (onLabelClick != null) Modifier.heightIn(min = 48.dp).clickable(enabled = enabled) {
                    labelCoordinates?.takeIf { it.isAttached }?.let { onLabelClick(it.boundsInRoot()) }
                }.semantics { contentDescription = "选择二级分类"; role = Role.Button } else Modifier)
                .padding(start = AbSpacing.xl).widthIn(min = 30.dp).wrapContentHeight(),
        )
        if (items.isNotEmpty()) LazyRow(
            state = state,
            contentPadding = PaddingValues(start = AbSpacing.s, end = if (trailing == null) AbSpacing.xl else AbSpacing.s),
            horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
            modifier = Modifier.weight(1f).onGloballyPositioned { onViewport(it.boundsInRoot()) },
        ) {
            itemsIndexed(items, key = { _, name -> name }) { _, name ->
                CategoryChoiceChip(name, selected, enabled, displayName, slideFor, tintFor,
                    currentStart, currentMove, currentRelease, currentCancel, currentOpen, onToggle)
            }
        } else Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** 紧凑胶囊：视觉 36dp、触控 48dp；选中时用分类色（没有就用强调色）。 */
@Composable
private fun SheetChip(text: String, selected: Boolean, tint: Color?, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val duration = if (LocalReduceMotion.current) 120 else AbMotion.selection
    val c = tint ?: p.accent
    val bg by androidx.compose.animation.animateColorAsState(
        if (selected) c.copy(alpha = if (isDark) 0.30f else 0.16f) else p.fill,
        tween(duration, easing = AbEasing.EaseOut),
        label = "chip-bg",
    )
    val fg by androidx.compose.animation.animateColorAsState(
        when {
            !enabled -> p.secondaryLabel
            selected && tint == null -> c
            else -> p.label
        },
        tween(duration, easing = AbEasing.EaseOut),
        label = "chip-fg",
    )
    val shape = RoundedCornerShape(AbRadius.capsule)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier.heightIn(min = 48.dp)
            .abPressFeedback(interaction, enabled = enabled, pressedScale = 0.955f, pressedAlpha = 0.82f)
            .clickable(interaction, indication = null, enabled = enabled, onClick = onClick)
            .semantics { this.selected = selected; role = Role.Tab; stateDescription = if (selected) "已选中" else "未选中" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(min = 36.dp).clip(shape).background(bg)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = AbType.footnote.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

/** 备注建议气泡：无框柔胶囊填充，避免和"选中态"混淆。 */
@Composable
private fun SuggestionBubble(text: String, accent: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val shape = RoundedCornerShape(AbRadius.capsule)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.heightIn(min = 48.dp)
            .abPressFeedback(interaction, enabled = enabled, pressedScale = 0.955f, pressedAlpha = 0.82f)
            .clickable(interaction, indication = null, enabled = enabled, onClick = onClick)
            .semantics { role = Role.Button; contentDescription = if (accent) "撤销建议" else "用作备注：$text" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(shape)
                .background(if (accent) p.accent.copy(alpha = if (isDark) 0.24f else 0.14f) else p.fill)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text, style = AbType.footnote, color = if (!enabled) p.secondaryLabel else if (accent) p.accent else p.label, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
        }
    }
}

/** Uses the same simple input surface as notes, including inside the animated sheet. */
@Composable
private fun OcrCorrectionField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val p = LocalAbPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = AbType.caption1, color = p.secondaryLabel)
        BasicTextField(value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
            textStyle = AbType.body.copy(color = p.label), cursorBrush = SolidColor(p.accent),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(AbRadius.row)).background(p.fill)
                .heightIn(min = 44.dp).padding(horizontal = AbSpacing.l, vertical = 10.dp)
                .semantics { contentDescription = label })
    }
}

/** No label icon or reserved multiline space; content grows to three lines. */
@Composable
private fun CompactNoteField(value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val p = LocalAbPalette.current
    BasicTextField(value = value, onValueChange = onChange, enabled = enabled,
        minLines = 1, maxLines = 3, textStyle = AbType.body.copy(color = p.label), cursorBrush = SolidColor(p.accent),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(AbRadius.row)).background(p.fill)
            .heightIn(min = 44.dp).padding(horizontal = AbSpacing.l, vertical = 10.dp)
            .semantics { contentDescription = "备注（可选）" },
        decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("备注（可选）", style = AbType.body, color = p.tertiaryLabel)
            inner()
        } },
    )
}

@Composable
private fun DuplicateSuspectedNotice() {
    val p = LocalAbPalette.current
    Text(
        "（可能重复）",
        Modifier.fillMaxWidth().padding(horizontal = AbSpacing.xl)
            .semantics { liveRegion = LiveRegionMode.Polite },
        style = AbType.footnote,
        color = p.red,
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    val p = LocalAbPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AbSpacing.m)) {
        Text(label, style = AbType.footnote, color = p.secondaryLabel, modifier = Modifier.widthIn(min = 64.dp))
        Text(value, style = AbType.footnote, color = p.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun sourceLabel(draft: BillDraft): String? = when {
    draft.sourcePkg.isBlank() || draft.sourcePkg.startsWith("io.github.mymoney.manual") -> null
    else -> when (draft.sourcePkg) {
        com.example.billkit.Packages.WECHAT -> "微信"
        com.example.billkit.Packages.ALIPAY -> "支付宝"
        com.example.billkit.Packages.UNIONPAY -> "云闪付"
        com.example.billkit.Packages.PDD -> "拼多多"
        in com.example.billkit.Packages.jdGroup -> "京东"
        in com.example.billkit.Packages.meituanGroup -> "美团"
        in com.example.billkit.Packages.taobaoGroup -> "淘宝"
        in com.example.billkit.Packages.douyinGroup -> "抖音"
        else -> draft.sourcePkg
    }
}

private fun typeLabel(type: BillType): String = when (type) {
    BillType.EXPENSE -> "支出"
    BillType.INCOME -> "收入"
    BillType.TRANSFER -> "转账"
    BillType.REFUND -> "退款"
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun DualColumnCategoryGrid(
    groups: List<io.github.mymoney.data.CategoryGroup>,
    selectedCategory: String?,
    selectedSubCategory: String?,
    enabled: Boolean,
    isDark: Boolean,
    onViewport: (Rect) -> Unit,
    onToggleGroup: (String) -> Unit,
    onSelectSub: (String, String) -> Unit,
    onOpenSubPicker: (String, Rect) -> Unit,
    onAddGroup: (String) -> Unit,
    onRestored: () -> Unit,
) {
    val p = LocalAbPalette.current
    val animDuration = if (LocalReduceMotion.current) 100 else AbMotion.selection
    val activeGroup = remember(groups, selectedCategory) {
        groups.firstOrNull { it.name == selectedCategory }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords -> if (coords.isAttached) onViewport(coords.boundsInRoot()) },
        verticalArrangement = Arrangement.spacedBy(AbSpacing.s),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("分类", style = AbType.caption1, color = p.secondaryLabel)
            if (selectedCategory != null) {
                Text(
                    text = if (selectedSubCategory != null) "$selectedCategory · $selectedSubCategory" else selectedCategory,
                    style = AbType.caption1.copy(fontWeight = FontWeight.Medium),
                    color = swatchFor(selectedCategory),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (groups.isEmpty()) {
            EmptyLedgerPickerActions("分类", enabled, onAdd = onAddGroup, onRestored = onRestored)
        } else {
            val rows = remember(groups) { groups.chunked(4) }
            val tileShape = RoundedCornerShape(14.dp)
            Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
                rows.forEachIndexed { rowIdx, rowGroups ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                    ) {
                        rowGroups.forEachIndexed { colIdx, group ->
                            val index = rowIdx * 4 + colIdx
                            val isSelected = selectedCategory == group.name
                            val tint = swatchFor(group.name, index)
                            val tileInteraction = remember(group.name) { MutableInteractionSource() }
                            var tileBounds by remember { mutableStateOf(Rect.Zero) }
                            val bgColor by androidx.compose.animation.animateColorAsState(
                                targetValue = if (isSelected) {
                                    tint.copy(alpha = if (isDark) 0.28f else 0.16f)
                                } else {
                                    if (isDark) Color(0x14FFFFFF) else p.fill
                                },
                                animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                                label = "dual-cat-bg",
                            )
                            Column(
                                Modifier
                                    .weight(1f)
                                    .onGloballyPositioned { coords -> if (coords.isAttached) tileBounds = coords.boundsInRoot() }
                                    .clip(tileShape)
                                    .background(bgColor)
                                    .abHoverHighlight(tileInteraction, shape = tileShape, enabled = enabled && !isSelected)
                                    .abPressFeedback(tileInteraction, enabled = enabled, pressedScale = 0.94f, pressedAlpha = 0.80f)
                                    .combinedClickable(
                                        interactionSource = tileInteraction,
                                        indication = null,
                                        enabled = enabled,
                                        onClick = { onToggleGroup(group.name) },
                                        onLongClick = {
                                            if (group.subs.isNotEmpty() && tileBounds != Rect.Zero) {
                                                onOpenSubPicker(group.name, tileBounds)
                                            }
                                        },
                                    )
                                    .padding(vertical = 8.dp, horizontal = 4.dp)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.RadioButton
                                        selected = isSelected
                                        contentDescription = group.name
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                CategoryBadge(category = group.name, tint = tint, size = 34.dp)
                                Text(
                                    text = group.name,
                                    style = AbType.caption1.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = if (isSelected) p.label else p.secondaryLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(4 - rowGroups.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        val subs = activeGroup?.subs.orEmpty()
        if (activeGroup != null && subs.isNotEmpty()) {
            val activeTint = swatchFor(activeGroup.name)
            FlowRow(
                Modifier.fillMaxWidth().padding(top = AbSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(AbSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AbSpacing.xs),
            ) {
                subs.forEach { sub ->
                    val subSelected = selectedSubCategory == sub
                    val chipInteraction = remember(sub) { MutableInteractionSource() }
                    val chipShape = RoundedCornerShape(AbRadius.capsule)
                    val subBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (subSelected) activeTint.copy(alpha = if (isDark) 0.28f else 0.16f) else p.fill,
                        animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                        label = "dual-sub-bg",
                    )
                    Box(
                        Modifier
                            .clip(chipShape)
                            .background(subBg)
                            .abHoverHighlight(chipInteraction, shape = chipShape, enabled = enabled && !subSelected)
                            .abPressFeedback(chipInteraction, enabled = enabled, pressedScale = 0.95f)
                            .clickable(interactionSource = chipInteraction, indication = null, enabled = enabled) {
                                onSelectSub(activeGroup.name, sub)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = sub,
                            style = AbType.caption1.copy(
                                fontWeight = if (subSelected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (subSelected) p.label else p.secondaryLabel,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowWrapAccountChips(
    items: List<String>,
    selected: String?,
    enabled: Boolean,
    onToggle: (String) -> Unit,
) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val animDuration = if (LocalReduceMotion.current) 100 else AbMotion.selection
    val chipShape = RoundedCornerShape(AbRadius.capsule)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AbSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AbSpacing.xs),
    ) {
        items.forEach { name ->
            val isSelected = selected == name
            val chipInteraction = remember(name) { MutableInteractionSource() }
            val bg by androidx.compose.animation.animateColorAsState(
                targetValue = if (isSelected) {
                    p.accent.copy(alpha = if (isDark) 0.28f else 0.16f)
                } else {
                    if (isDark) Color(0x1FFFFFFF) else p.cardBg.copy(alpha = 0.88f)
                },
                animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                label = "account-chip-bg",
            )
            val fg by androidx.compose.animation.animateColorAsState(
                targetValue = if (isSelected) p.accent else p.label,
                animationSpec = tween(animDuration, easing = AbEasing.EaseOut),
                label = "account-chip-fg",
            )
            Box(
                Modifier
                    .clip(chipShape)
                    .background(bg)
                    .abHoverHighlight(chipInteraction, shape = chipShape, enabled = enabled && !isSelected)
                    .abPressFeedback(chipInteraction, enabled = enabled, pressedScale = 0.95f)
                    .clickable(interactionSource = chipInteraction, indication = null, enabled = enabled) { onToggle(name) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .semantics {
                        role = Role.RadioButton
                        this.selected = isSelected
                    },
            ) {
                Text(
                    text = name,
                    style = AbType.footnote.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
