package io.github.mymoney.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import io.github.mymoney.ui.design.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalContext
import io.github.mymoney.ui.design.AbPalette
import io.github.mymoney.ui.design.DarkPalette
import io.github.mymoney.ui.design.LightPalette
import io.github.mymoney.ui.design.LocalAbPalette
import io.github.mymoney.ui.design.LocalReduceTransparency

/**
 * @param reduceTransparency 强制关闭玻璃（null = 跟随系统无障碍偏好）
 */
@Composable
fun MyMoneyTheme(
    darkTheme: Boolean? = null,
    reduceTransparency: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val revision = appearanceRevision()
    val prefs = remember(context, revision) { Appearance.prefs(context) }
    val dark = darkTheme ?: when (prefs.getString("theme", "SYSTEM")) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
    }
    val textScale = remember(prefs, revision) {
        runCatching { Appearance.TextSize.valueOf(prefs.getString("text_size", "STANDARD")!!).multiplier }.getOrDefault(1f)
    }
    // appearanceRevision observes this system setting as well as preferences.
    // Avoid a ContentResolver/Binder read on unrelated UI recompositions.
    val reduceMotion = remember(context, prefs, revision) {
        prefs.getBoolean("reduce_motion", false) || android.provider.Settings.Global.getFloat(
            context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) == 0f
    }
    val density = LocalDensity.current
    val brandTheme = remember(prefs, revision) { Appearance.readBrandTheme(prefs) }
    val roles = animatedBrandRoles(brandTheme, dark, reduceMotion)
    val basePalette = if (dark) DarkPalette else LightPalette
    val palette = remember(basePalette, roles) { BrandColors.apply(basePalette, roles) }

    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(context, view, dark) {
        var owner: android.content.Context? = context
        while (owner is android.content.ContextWrapper && owner !is android.app.Activity) owner = owner.baseContext
        (owner as? android.app.Activity)?.let { activity ->
            androidx.core.view.WindowInsetsControllerCompat(activity.window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        onDispose { }
    }
    val reduce = reduceTransparency ?: false
    val liquidGlassEnabled = prefs.getBoolean(Appearance.LIQUID_GLASS, Appearance.DEFAULT_LIQUID_GLASS)
    val liquidGlassClarity = prefs.getFloat(Appearance.LIQUID_GLASS_CLARITY, Appearance.DEFAULT_LIQUID_GLASS_CLARITY)
        .coerceIn(0f, 1f)
    val claritySpec = Appearance.readClaritySpec(prefs)
    val scaledDensity = remember(density.density, density.fontScale, textScale) {
        Density(density.density, density.fontScale * textScale)
    }
    val configuration = LocalConfiguration.current
    val windowLayout = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        configuration.smallestScreenWidthDp,
    ) {
        computeWindowLayout(
            widthDp = configuration.screenWidthDp,
            heightDp = configuration.screenHeightDp,
            smallestWidthDp = configuration.smallestScreenWidthDp,
        )
    }
    val colorScheme = remember(palette, roles, dark) {
        palette.materialScheme(roles, dark)
    }

    CompositionLocalProvider(
        LocalAbPalette provides palette,
        LocalAbWindowLayout provides windowLayout,
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = roles.primary, backgroundColor = roles.primary.copy(alpha = .25f)),
        LocalReduceMotion provides reduceMotion,
        LocalPredictiveBackEnabled provides prefs.getBoolean(Appearance.PREDICTIVE_BACK, Appearance.DEFAULT_PREDICTIVE_BACK),
        LocalLiquidGlassEnabled provides liquidGlassEnabled,
        LocalLiquidGlassClarity provides liquidGlassClarity,
        LocalLiquidGlassClaritySpec provides claritySpec,
        LocalDensity provides scaledDensity,
        LocalReduceTransparency provides reduce,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AbMaterialTypography,
        ) {
            CompositionLocalProvider(
                LocalIndication provides NoIndication,
                content = content,
            )
        }
    }
}

private object NoIndication : IndicationNodeFactory {
    private class Node : androidx.compose.ui.Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() {
            drawContent()
        }
    }

    override fun create(interactionSource: InteractionSource): DelegatableNode = Node()
    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}
