package io.github.mymoney.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mymoney.data.*
import io.github.mymoney.ui.design.*
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun AccountBalanceCard(account: AssetAccount, balance: Long, hidden: Boolean,
    onMore: () -> Unit, onEditBalance: () -> Unit) {
    val p = LocalAbPalette.current
    val clock = rememberLedgerClock()
    val availableCredit = remember(account, balance) { AssetMath.availableCreditCents(account, balance) }
    val creditSchedule = remember(account.kind, account.billingDay, account.repaymentDay, clock.date) {
        if (account.kind != "CREDIT") null else buildList {
            account.billingDay?.let { add("账单日 每月${it}日") }
            account.repaymentDay?.let { day ->
                val days = AssetMath.daysUntilDayOfMonth(day, clock.date)
                val countdown = if (days == 0) "今日还款" else "还有 ${days} 天"
                add("还款日 每月${day}日（$countdown）")
            }
        }.joinToString(" · ").ifEmpty { null }
    }
    InsetGroup {
        Column(Modifier.fillMaxWidth().padding(AbCardDensity.content), verticalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AbSpacing.s)) {
                AccountAvatar(account, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(account.name, style = AbType.title2, color = p.label)
                    account.cardTail?.takeIf { it.isNotBlank() }?.let { tail ->
                        Text("尾号 $tail", style = AbType.caption1, color = p.secondaryLabel)
                    }
                }
                val moreInteraction = remember { MutableInteractionSource() }
                Box(Modifier.heightIn(min = 48.dp).widthIn(min = 60.dp)
                    .abPressFeedback(moreInteraction, pressedScale = 0.94f, pressedAlpha = 0.72f)
                    .clickable(interactionSource = moreInteraction, indication = null, onClick = onMore)
                    .semantics { contentDescription = "更多账户操作" }, contentAlignment = Alignment.Center) {
                    Text("更多", style = AbType.footnote, color = p.secondaryLabel,
                        modifier = Modifier.clip(RoundedCornerShape(AbRadius.capsule)).background(p.fill)
                            .padding(horizontal = AbSpacing.m, vertical = AbSpacing.xs))
                }
            }
            Text(
                if (AssetMath.isDebt(account.kind)) "当前头寸（CNY）" else "账户余额（CNY）",
                style = AbType.footnote,
                color = p.secondaryLabel,
            )
            val balanceInteraction = remember { MutableInteractionSource() }
            Row(
                Modifier.fillMaxWidth()
                    .abPressFeedback(balanceInteraction, pressedScale = 0.985f, pressedAlpha = 0.76f)
                    .clickable(interactionSource = balanceInteraction, indication = null, onClick = onEditBalance)
                    .semantics {
                        contentDescription = if (account.initialized) "调整余额" else "设置当前余额"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AmountText(if (!account.initialized) "未设置" else if (hidden) "••••" else assetMoney(balance),
                    AbType.amountHero, p.label, Modifier.weight(1f))
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(AbIcons.Pencil, null, Modifier.size(20.dp), tint = p.secondaryLabel)
                }
            }
            if (availableCredit != null || creditSchedule != null) {
                InsetDivider(inset = 0.dp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (availableCredit != null && account.creditLimitCents != null) {
                        val limitLabel = if (hidden) "••••" else assetMoney(account.creditLimitCents)
                        val availLabel = if (hidden) "••••" else assetMoney(availableCredit)
                        Text(
                            "可用额度 $availLabel · 总额度 $limitLabel",
                            style = AbType.footnote.tabular(),
                            color = if (!hidden && availableCredit < 0) p.expense else p.secondaryLabel,
                        )
                    }
                    if (creditSchedule != null) {
                        Text(creditSchedule, style = AbType.caption1, color = p.secondaryLabel)
                    }
                }
            }
        }
    }
}

/** Header and every row are separate lazy items, painted as a single continuous period card. */
internal fun LazyListScope.accountPeriodCards(periods: List<AccountHistoryPeriod>, expanded: List<String>,
    hidden: Boolean, zone: ZoneId, currentMonth: YearMonth, onToggle: (String) -> Unit,
    reversedIds: Set<String>, onBill: (Long) -> Unit, onReverse: (AssetEntry) -> Unit,
    showAllRunningBalance: Boolean = false) {
    periods.forEach { group ->
        val period = group.period
        val key = period.month.toString()
        val open = key in expanded
        item("account-period-$key") {
            val p = LocalAbPalette.current
            val reduceMotion = LocalReduceMotion.current
            val endMonth = if (period.day == 1) period.month else YearMonth.from(period.endDate)
            val title = "${endMonth.year}年${endMonth.monthValue}月"
            val headerInteraction = remember(key) { MutableInteractionSource() }
            val arrowRotation by animateFloatAsState(
                targetValue = if (open) 90f else 0f,
                animationSpec = tween(if (reduceMotion) 110 else 180, easing = AbEasing.EaseOut),
                label = "period-arrow",
            )
            Column(Modifier.fillMaxWidth().padding(top = AbCardDensity.gap)
                .clip(RoundedCornerShape(topStart = AbRadius.group, topEnd = AbRadius.group,
                    bottomStart = if (open) 0.dp else AbRadius.group, bottomEnd = if (open) 0.dp else AbRadius.group))
                .background(p.cardBg)) {
                Row(
                    Modifier.fillMaxWidth()
                        .abPressFeedback(headerInteraction, pressedScale = 0.99f, tintOverlay = true)
                        .clickable(interactionSource = headerInteraction, indication = null) { onToggle(key) }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${if (period.month == currentMonth) "本期" else "历史账期"} $title ${period.label()}"
                            stateDescription = if (open) "已展开" else "已收起"
                        }.heightIn(min = 64.dp).padding(AbCardDensity.content),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AbSpacing.s),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AbSpacing.xs)) {
                        Text(if (period.month == currentMonth) "本期 · $title" else title, style = AbType.headline, color = p.label)
                        Text(period.shortLabel(), style = AbType.caption1, color = p.secondaryLabel)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("流出 ${if (hidden) "••••" else assetMoney(group.outflow)}", style = AbType.footnote.tabular(), color = p.expense)
                        Text("流入 ${if (hidden) "••••" else assetMoney(group.inflow)}", style = AbType.footnote.tabular(), color = p.income)
                    }
                    Icon(
                        AbIcons.ChevronRight,
                        null,
                        Modifier.size(18.dp).graphicsLayer { rotationZ = arrowRotation },
                        tint = p.secondaryLabel,
                    )
                }
                if (open) InsetDivider(inset = AbCardDensity.content)
            }
        }
        if (open && group.rows.isEmpty()) item("account-empty-$key") {
            Text("暂无账单", style = AbType.footnote, color = LocalAbPalette.current.secondaryLabel,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = AbRadius.group, bottomEnd = AbRadius.group))
                    .background(LocalAbPalette.current.cardBg).padding(AbCardDensity.content))
        }
        if (open) itemsIndexed(group.rows, key = { _, row -> "account-history-${row.key}" }) { index, row ->
            val p = LocalAbPalette.current
            val date = Instant.ofEpochMilli(row.at).atZone(zone).toLocalDate()
            val previousDate = group.rows.getOrNull(index - 1)?.let { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
            val last = index == group.rows.lastIndex
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = if (last) AbRadius.group else 0.dp,
                bottomEnd = if (last) AbRadius.group else 0.dp)).background(p.cardBg)) {
                if (previousDate != date) {
                    Text(date.format(DateTimeFormatter.ofPattern("M月d日 EEEE", java.util.Locale.CHINA)),
                        style = AbType.caption1, color = p.secondaryLabel,
                        modifier = Modifier.padding(horizontal = AbCardDensity.content, vertical = AbSpacing.s))
                    InsetDivider(inset = AbCardDensity.content)
                }
                val bill = row.bill
                val entry = row.entry
                val manual = bill == null
                val title = bill?.let { it.subCategory ?: it.category ?: "未分类" }
                    ?: when (entry?.kind) { "OPENING" -> "余额起点"; "REIMBURSE" -> "报销退回"; "REVERSAL" -> "调整撤销"; else -> "余额调整" }
                val tint = when (bill?.type) { "EXPENSE" -> p.expense; "INCOME", "REFUND" -> p.income; else -> p.accent }
                val badgeTint = if (bill != null) billIconTint(p, bill.type, bill.category, bill.subCategory) else p.accent
                ListRow(title = title, subtitle = buildString {
                    append(Instant.ofEpochMilli(row.at).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm")))
                    val note = bill?.note?.takeIf { it.isNotBlank() } ?: bill?.merchant ?: entry?.note
                    if (!note.isNullOrBlank()) append(" · ").append(note)
                    if (bill != null && !bill.assetLinked) append(" · 未计入余额")
                }, leading = { CategoryBadge(if (manual) null else bill?.category, badgeTint, size = 34.dp) }, trailing = {
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 150.dp)) {
                        val delta = bill?.let { AssetMath.delta(it.type, it.priceCents) } ?: entry!!.deltaCents
                        Text(if (hidden) "••••" else (if (delta > 0) "+" else "") + assetMoney(delta), style = AbType.amountRow, color = tint)
                        row.balanceAfter?.takeIf { showAllRunningBalance || manual }?.let {
                            val prefix = if (showAllRunningBalance) "结后" else "余额"
                            Text("$prefix ${if (hidden) "••••" else assetMoney(it)}", style = AbType.caption1.tabular(), color = p.secondaryLabel)
                        }
                    }
                }, onClick = when {
                    bill != null -> ({ onBill(bill.id) })
                    entry?.kind == "ADJUSTMENT" && entry.id !in reversedIds -> ({ onReverse(entry) })
                    else -> null
                })
                if (!last) InsetDivider(inset = AbCardDensity.content)
            }
        }
    }
}
