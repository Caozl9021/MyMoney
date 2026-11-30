package io.github.mymoney.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.mymoney.data.Reimburse
import io.github.mymoney.data.ledgersync.ConflictResolutionChoice
import io.github.mymoney.data.ledgersync.LedgerConflictEntity
import io.github.mymoney.data.ledgersync.LedgerConflictReason
import io.github.mymoney.data.ledgersync.LedgerPayloadCodec
import io.github.mymoney.data.ledgersync.SharedLedgerBinding
import io.github.mymoney.data.ledgersync.SharedLedgerPeer
import io.github.mymoney.data.ledgersync.SharedLedgerSource
import io.github.mymoney.ui.design.AbSpacing
import io.github.mymoney.ui.design.AbTextButton
import io.github.mymoney.ui.design.AbType
import io.github.mymoney.ui.design.AppAlertDialog
import io.github.mymoney.ui.design.AppDialog
import io.github.mymoney.ui.design.InsetGroup
import io.github.mymoney.ui.design.ListRow
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.PrimaryButton
import io.github.mymoney.ui.design.SecondaryButton
import io.github.mymoney.ui.design.tabular
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SharedLedgerPickerDialog(
    sources: List<SharedLedgerSource>,
    sharedPeers: List<SharedLedgerPeer> = emptyList(),
    currentBinding: SharedLedgerBinding?,
    busy: Boolean,
    onSelectSource: (SharedLedgerSource) -> Unit,
    onLeaveShared: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalAbPalette.current
    var pendingSource by remember { mutableStateOf<SharedLedgerSource?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }

    pendingSource?.let { src ->
        val baseTip = src.latestBackup?.let {
            "将拉取「${src.deviceName}」的最近账本（${it.billCount} 笔）并接入自动双向同步。"
        } ?: "对方尚无全量备份，将接入其实时增量记录（当前 ${src.overlayItemCount} 条）并开始自动双向同步。"
        AppAlertDialog(
            title = "与「${src.deviceName}」共用同一本账？",
            message = "$baseTip\n\n切换前会自动将本机现有账本保存为私有恢复点（可在「本地备份文件」找回），此后手机与平板的记账、改账与删账会自动保持一致。",
            onDismiss = { if (!busy) pendingSource = null },
            confirmLabel = "确认共享",
            busy = busy,
            busyLabel = "正在切换…",
            onConfirm = {
                pendingSource = null
                onSelectSource(src)
            },
        )
        return
    }

    if (confirmLeave) {
        AppAlertDialog(
            title = "切回本机独立账本？",
            message = "将取消与「${currentBinding?.ownerName ?: "家庭设备"}」的共享关联，本机已有账单与资产记录全部保留，后续改动不再同步到对方。",
            onDismiss = { if (!busy) confirmLeave = false },
            confirmLabel = "切回本机",
            busy = busy,
            busyLabel = "正在切回…",
            onConfirm = {
                confirmLeave = false
                onLeaveShared()
            },
        )
        return
    }

    AppDialog(
        title = "共享账本",
        onDismiss = { if (!busy) onDismiss() },
        dismissible = !busy,
    ) {
        Text(
            "手机与平板接入同一个家庭服务后，选择任意一台作为主账本即可实现多端自动双向同步。",
            style = AbType.footnote,
            color = p.secondaryLabel,
        )
        if (currentBinding == null && sharedPeers.isNotEmpty()) {
            InsetGroup {
                ListRow(
                    title = "本机当前为主账本",
                    subtitle = "正与「${sharedPeers.joinToString("、") { it.deviceName }}」实时双向同步",
                )
            }
        }
        val peerIds = remember(sharedPeers) { sharedPeers.map { it.deviceId }.toSet() }
        InsetGroup {
            if (sources.isEmpty()) {
                ListRow(
                    title = "暂无可共享的其他设备",
                    subtitle = "请先让另一台手机或平板用连接码接入同一个家庭服务空间",
                )
            } else {
                sources.forEachIndexed { idx, src ->
                    val isCurrent = currentBinding?.ledgerId == src.ledgerId
                    val isPeer = currentBinding == null && src.deviceId in peerIds
                    val backupLine = src.latestBackup?.let {
                        "账单 ${it.billCount} 笔 · 备份于 ${formatDialogDate(it.uploadedAt)}"
                    } ?: "尚无全量备份 · 实时记录 ${src.overlayItemCount} 条"
                    val seenLine = src.lastSeenAt?.let { "\n最近在线：${formatDialogDate(it)}" }.orEmpty()
                    ListRow(
                        title = src.deviceName,
                        subtitle = backupLine + seenLine,
                        dividerAbove = idx > 0,
                        chevron = !isCurrent && !isPeer,
                        trailing = when {
                            isCurrent -> {
                                { Text("当前共用", style = AbType.footnote, color = p.accent) }
                            }
                            isPeer -> {
                                { Text("已接入本机", style = AbType.footnote, color = p.accent) }
                            }
                            else -> null
                        },
                        onClick = if (!isCurrent && !isPeer && !busy) {
                            { pendingSource = src }
                        } else null,
                    )
                }
            }
        }
        if (currentBinding != null) {
            SecondaryButton(
                text = "切回本机独立账本",
                enabled = !busy,
                onClick = { confirmLeave = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SecondaryButton(
            text = "关闭",
            enabled = !busy,
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun LedgerConflictDialog(
    conflicts: List<LedgerConflictEntity>,
    busy: Boolean,
    onResolve: (itemId: String, choice: ConflictResolutionChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val current = conflicts.firstOrNull()
    if (current == null) {
        onDismiss()
        return
    }
    val p = LocalAbPalette.current
    val localSummary = remember(current.localPayload) { parseConflictSideSummary(current.localPayload) }
    val remoteSummary = remember(current.remotePayload) { parseConflictSideSummary(current.remotePayload) }

    val reasonText = when (current.conflictReason) {
        LedgerConflictReason.LOCAL_DELETED_REMOTE_EDITED ->
            "本机删除了这笔账单，但另一台设备同时离线修改了它。请选择保留哪一端结果。"
        LedgerConflictReason.REMOTE_DELETED_LOCAL_EDITED ->
            "另一台设备已删除这笔账单，但本机同时离线修改了它。请选择保留哪一端结果。"
        else ->
            "手机与平板同时修改了这笔账单的关键信息（金额、账户、时间或报销状态），请选择处理方式。"
    }

    val titleSuffix = if (conflicts.size > 1) "（1/${conflicts.size}）" else ""
    AppDialog(
        title = "同步冲突$titleSuffix",
        onDismiss = { if (!busy) onDismiss() },
        dismissible = !busy,
    ) {
        Text(reasonText, style = AbType.footnote, color = p.secondaryLabel)

        InsetGroup {
            ListRow(
                title = "本机版本",
                subtitle = localSummary.description,
                trailing = {
                    Text(
                        localSummary.headline,
                        style = AbType.headline.tabular(),
                        color = if (localSummary.deleted) p.red else p.label,
                    )
                },
            )
            ListRow(
                title = "远端版本",
                subtitle = remoteSummary.description,
                dividerAbove = true,
                trailing = {
                    Text(
                        remoteSummary.headline,
                        style = AbType.headline.tabular(),
                        color = if (remoteSummary.deleted) p.red else p.accent,
                    )
                },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(AbSpacing.s), modifier = Modifier.fillMaxWidth()) {
            PrimaryButton(
                text = if (remoteSummary.deleted) "采用远端（删除此账单）" else "采用远端版本",
                enabled = !busy,
                busy = busy,
                onClick = { onResolve(current.itemId, ConflictResolutionChoice.USE_REMOTE) },
                modifier = Modifier.fillMaxWidth(),
            )
            SecondaryButton(
                text = if (localSummary.deleted) "保留本机（确认删除）" else "保留本机版本",
                enabled = !busy,
                onClick = { onResolve(current.itemId, ConflictResolutionChoice.KEEP_LOCAL) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (!localSummary.deleted && !remoteSummary.deleted) {
                SecondaryButton(
                    text = "保留为两笔账单",
                    enabled = !busy,
                    onClick = { onResolve(current.itemId, ConflictResolutionChoice.KEEP_BOTH) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                AbTextButton("稍后处理", enabled = !busy, onClick = onDismiss)
            }
        }
    }
}

private data class ConflictSideSummary(
    val deleted: Boolean,
    val headline: String,
    val description: String,
)

private fun parseConflictSideSummary(payloadJson: String): ConflictSideSummary {
    val map = LedgerPayloadCodec.decodePayloadMap(payloadJson)
    val deleted = payloadJson.isBlank() || map == null ||
        map["deleted"] == true || (map["deletedAt"] as? Number)?.toLong() != null
    if (deleted) {
        val ts = (map?.get("updatedAt") as? Number)?.toLong()
        val timeText = ts?.let { "操作于 ${formatShortMillis(it)}" } ?: "已删除记录"
        return ConflictSideSummary(deleted = true, headline = "已删除", description = timeText)
    }
    val bill = runCatching { LedgerPayloadCodec.decodeBill(map!!, 0L) }.getOrNull()
        ?: return ConflictSideSummary(deleted = true, headline = "未知", description = "无可用快照")
    val typeLabel = when (bill.type) {
        "INCOME" -> "收入"
        "TRANSFER" -> "转账"
        "REFUND" -> "退款"
        else -> "支出"
    }
    val amountText = String.format(Locale.US, "¥%.2f", bill.priceCents / 100.0)
    val categoryText = listOfNotNull(
        bill.category?.takeIf { it.isNotBlank() },
        bill.subCategory?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { typeLabel }
    val accountText = if (bill.type == "TRANSFER" && !bill.transferAccount.isNullOrBlank()) {
        "${bill.account.orEmpty()} → ${bill.transferAccount}"
    } else {
        bill.account?.takeIf { it.isNotBlank() } ?: "未选账户"
    }
    val reimburseText = when (bill.reimburseStatus) {
        Reimburse.PENDING -> " · 可报销"
        Reimburse.REIMBURSED -> " · 已报销"
        else -> ""
    }
    val noteText = bill.note?.takeIf { it.isNotBlank() } ?: bill.merchant?.takeIf { it.isNotBlank() }
    val desc = buildString {
        append("$categoryText · $accountText$reimburseText")
        append("\n${formatShortMillis(bill.timeMillis)}")
        if (!noteText.isNullOrBlank()) append(" · $noteText")
    }
    return ConflictSideSummary(deleted = false, headline = amountText, description = desc)
}

private fun formatShortMillis(millis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

private fun formatDialogDate(raw: String): String = runCatching {
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli()))
}.getOrDefault(raw)
