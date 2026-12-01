package io.github.mymoney.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    Column(verticalArrangement = Arrangement.spacedBy(AbLayout.headingGap)) {
        GroupHeader(title)
        InsetGroup {
            InsetSelectionHost(
                selectedKey = links.firstOrNull { it.selected }?.title,
                modifier = Modifier.fillMaxWidth().padding(vertical = AbCardDensity.insetGroupVerticalPad),
            ) {
                links.forEach { link ->
                    ListRow(
                        title = link.title,
                        subtitle = link.subtitle,
                        leading = { SettingsIconBadge(link.title, link.icon) },
                        trailing = link.trailingText?.let { value ->
                            {
                                Text(
                                    value,
                                    style = AbType.footnote,
                                    color = if (link.selected) p.label else p.secondaryLabel,
                                )
                            }
                        },
                        chevron = !link.selected,
                        selected = link.selected,
                        selectionKey = link.title,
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
