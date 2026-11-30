package io.github.mymoney.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.mymoney.ui.design.*

/** Navigation rows share the same neutral cards and spacing as the statistics screen. */
internal data class SettingsLink(
    val title: String,
    val icon: ImageVector,
    val subtitle: String? = null,
    val trailingText: String? = null,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
internal fun SettingsNavigationGroup(title: String, links: List<SettingsLink>) {
    val p = LocalAbPalette.current
    val isDark = p.pageBg.luminance() < 0.1f
    val reduceMotion = LocalReduceMotion.current
    Column(verticalArrangement = Arrangement.spacedBy(AbLayout.headingGap)) {
        GroupHeader(title)
        InsetGroup {
            links.forEach { link ->
                val rowBg by animateColorAsState(
                    targetValue = if (link.selected) p.accent.copy(alpha = if (isDark) 0.22f else 0.12f) else Color.Transparent,
                    animationSpec = tween(if (reduceMotion) 90 else AbMotion.selection, easing = AbEasing.EaseOut),
                    label = "settings-link-bg",
                )
                Box(Modifier.fillMaxWidth().insetSelectedRowBackground(rowBg)) {
                    ListRow(
                        title = link.title,
                        subtitle = link.subtitle,
                        leading = { SettingsIconBadge(link.title, link.icon) },
                        trailing = link.trailingText?.let { value ->
                            {
                                Text(
                                    value,
                                    style = AbType.footnote,
                                    color = if (link.selected) p.accent else p.secondaryLabel,
                                )
                            }
                        },
                        chevron = !link.selected,
                        onClick = link.onClick,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsMenuPage(
    title: String,
    onBack: () -> Unit,
    groups: List<Pair<String, List<SettingsLink>>>,
    header: (@Composable () -> Unit)? = null,
) {
    SubPageScaffold(title = title, onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AbSpacing.page,
                end = AbSpacing.page,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(AbLayout.groupGap),
        ) {
            if (header != null) item { Column(verticalArrangement = Arrangement.spacedBy(AbCardDensity.gap)) { header() } }
            groups.forEach { (label, links) ->
                item { SettingsNavigationGroup(label, links) }
            }
        }
    }
}

@Composable
internal fun SettingsContentPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    SubPageScaffold(title = title, onBack = onBack) { padding ->
        io.github.mymoney.ui.design.SectionColumn(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = AbSpacing.page)
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            content = content,
        )
    }
}
