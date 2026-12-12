package io.github.mymoney.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mymoney.data.update.AppUpdateManifest
import io.github.mymoney.data.update.AppUpdateStore
import io.github.mymoney.data.update.GitHubAppUpdates
import io.github.mymoney.ui.design.AbEasing
import io.github.mymoney.ui.design.AbIcons
import io.github.mymoney.ui.design.AbTextButton
import io.github.mymoney.ui.design.AppDialog
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalReduceMotion
import io.github.mymoney.ui.design.MarkdownNotesText
import io.github.mymoney.ui.design.PrimaryButton
import io.github.mymoney.ui.design.SecondaryButton
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 全局版本更新弹窗：展示版本跃迁、Markdown 更新日志、实时下载进度/速率与校验状态。 */
@Composable
fun AppUpdateDialog() {
    val state by AppUpdateStore.state.collectAsStateWithLifecycle()
    if (!state.dialogVisible) return

    val manifest = state.candidate?.manifest ?: state.downloaded?.manifest ?: return
    val releaseUrl = GitHubAppUpdates.RELEASES_URL
    val context = LocalContext.current
    val palette = LocalAbPalette.current
    val info = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0) }
    val currentVersionName = info.versionName ?: "?"
    val currentVersionCode = PackageInfoCompat.getLongVersionCode(info)

    AppDialog(
        title = "发现新版本",
        onDismiss = { AppUpdateStore.dismissDialog() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VersionHeaderCard(
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode,
                manifest = manifest,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp, max = 264.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.cardBg.copy(alpha = 0.75f))
                    .border(0.5.dp, palette.separator.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                val notesText = manifest.notes.ifBlank { "本次发布暂未附带详细更新说明。" }
                MarkdownNotesText(markdown = notesText)
            }

            UpdateDialogFooter(
                state = state,
                manifest = manifest,
                releaseUrl = releaseUrl,
                context = context,
            )
        }
    }
}

@Composable
private fun VersionHeaderCard(
    currentVersionName: String,
    currentVersionCode: Long,
    manifest: AppUpdateManifest,
) {
    val palette = LocalAbPalette.current
    val publishedLabel = remember(manifest.publishedAt) { formatPublishedAt(manifest.publishedAt) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.fill)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "$currentVersionName ($currentVersionCode)",
                    fontSize = 12.sp,
                    color = palette.secondaryLabel,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            Icon(
                imageVector = AbIcons.ChevronRight,
                contentDescription = null,
                tint = palette.tertiaryLabel,
                modifier = Modifier.size(14.dp),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${manifest.versionName} (${manifest.versionCode})",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accent,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        val metaParts = buildList {
            if (publishedLabel != null) add("发布于 $publishedLabel")
            add(formatBytes(manifest.sizeBytes))
            add("Android ${androidMinVersionLabel(manifest.minSdk)}+")
        }
        Text(
            text = metaParts.joinToString(" · "),
            fontSize = 12.sp,
            color = palette.tertiaryLabel,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun UpdateDialogFooter(
    state: AppUpdateStore.State,
    manifest: AppUpdateManifest,
    releaseUrl: String,
    context: Context,
) {
    val palette = LocalAbPalette.current
    when (state.status) {
        AppUpdateStore.Status.DOWNLOADING -> {
            val targetProgress = state.progress.coerceIn(0, 100) / 100f
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = if (LocalReduceMotion.current) tween(90, easing = AbEasing.EaseOut)
                else tween(180, easing = AbEasing.EaseOut),
                label = "dialog-download-progress",
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(palette.fill),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .background(palette.accent, RoundedCornerShape(100.dp)),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val detailParts = buildList {
                        add("${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes.coerceAtLeast(manifest.sizeBytes))}")
                        if (state.speedBytesPerSec > 0L) add("${formatBytes(state.speedBytesPerSec)}/s")
                        state.etaSeconds?.takeIf { it > 0L }?.let { add("剩余约 ${formatDuration(it)}") }
                    }
                    Text(
                        text = detailParts.joinToString(" · "),
                        fontSize = 12.sp,
                        color = palette.secondaryLabel,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${state.progress}%",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton(
                        text = "取消下载",
                        onClick = { AppUpdateStore.cancelDownload() },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "后台下载",
                        onClick = { AppUpdateStore.dismissDialog() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        AppUpdateStore.Status.VERIFYING -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(palette.accent),
                )
                Text(
                    text = state.message ?: "正在校验 SHA-256 与签名证书…",
                    fontSize = 12.5.sp,
                    color = palette.secondaryLabel,
                )
            }
        }
        AppUpdateStore.Status.READY -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "✓ 已完成 SHA-256 与同签名校验，可直接覆盖安装",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.green,
                )
                PrimaryButton(
                    text = "立即安装",
                    onClick = { AppUpdateStore.install(context) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AbTextButton(
                        text = "删除安装包",
                        onClick = { AppUpdateStore.clearDownload() },
                    )
                    AbTextButton(
                        text = "稍后安装",
                        onClick = { AppUpdateStore.dismissDialog() },
                    )
                }
            }
        }
        AppUpdateStore.Status.NEED_PERMISSION -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.message ?: "请允许麦米安装应用后返回继续",
                    fontSize = 12.5.sp,
                    color = palette.secondaryLabel,
                )
                PrimaryButton(
                    text = "前往允许安装",
                    onClick = { AppUpdateStore.openInstallPermissionSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = "稍后再说",
                    onClick = { AppUpdateStore.dismissDialog() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        AppUpdateStore.Status.INSTALL_LAUNCHED -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.message ?: "已打开系统安装器，请确认安装",
                    fontSize = 12.5.sp,
                    color = palette.secondaryLabel,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton(
                        text = "关闭",
                        onClick = { AppUpdateStore.dismissDialog() },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "重新打开安装器",
                        onClick = { AppUpdateStore.install(context) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        AppUpdateStore.Status.ERROR -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.message ?: "下载失败，请稍后重试",
                    fontSize = 12.5.sp,
                    color = palette.red,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton(
                        text = "浏览器下载",
                        onClick = { openExternalUrl(context, releaseUrl) },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "重试下载",
                        onClick = { AppUpdateStore.startDownload() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    text = "立即更新（${formatBytes(manifest.sizeBytes)}）",
                    onClick = { AppUpdateStore.startDownload() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AbTextButton(
                        text = "忽略此版本",
                        color = palette.secondaryLabel,
                        onClick = { AppUpdateStore.ignoreCandidate() },
                    )
                    Spacer(Modifier.weight(1f))
                    AbTextButton(
                        text = "GitHub",
                        onClick = { openExternalUrl(context, releaseUrl) },
                    )
                    AbTextButton(
                        text = "稍后再说",
                        onClick = { AppUpdateStore.dismissDialog() },
                    )
                }
            }
        }
    }
}

internal fun formatBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
    }
}

internal fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    return when {
        s < 60L -> "${s} 秒"
        s < 3600L -> "${s / 60} 分 ${s % 60} 秒"
        else -> "${s / 3600} 小时 ${(s % 3600) / 60} 分"
    }
}

internal fun formatPublishedAt(raw: String): String? {
    if (raw.isBlank()) return null
    return runCatching {
        val instant = Instant.parse(raw.trim())
        val local = instant.atZone(ZoneId.systemDefault()).toLocalDateTime()
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault()).format(local)
    }.getOrNull()
}

internal fun androidMinVersionLabel(minSdk: Int): String = when (minSdk) {
    26 -> "8.0"
    27 -> "8.1"
    28 -> "9"
    29 -> "10"
    30 -> "11"
    31 -> "12"
    33 -> "13"
    34 -> "14"
    35 -> "15"
    else -> "SDK $minSdk"
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
