/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.compose

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.utils.ui.MonetUtils
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.SchemeTonalSpot
import org.telegram.messenger.NotificationCenter
import org.telegram.ui.ActionBar.Theme
import kotlin.math.max
import kotlin.math.min

@Immutable
data class ExteraStatusColors(
    val good: Color,
    val goodContainer: Color,
    val onGoodContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val onWarnContainer: Color,
    val bad: Color,
    val badContainer: Color,
    val onBadContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
)

@Immutable
data class ExteraSurfaceTokens(
    val screenBackground: Color,
    val cardContainer: Color,
    val cardContainerVariant: Color,
    val topBarContainer: Color,
    val topBarScrolledContainer: Color,
    val isDark: Boolean,
    val isAmoled: Boolean,
)

val LocalExteraStatusColors = staticCompositionLocalOf {
    ExteraThemeBridge.buildStatusColors(lightColorScheme(), darkTheme = false)
}

val LocalExteraSurfaceTokens = staticCompositionLocalOf {
    ExteraThemeBridge.buildSurfaceTokens(lightColorScheme(), darkTheme = false, amoledDark = false)
}

val LocalExteraResourceProvider = staticCompositionLocalOf<Theme.ResourcesProvider?> { null }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val ExteraShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val ExteraTypography = Typography()

object ExteraMetricTextStyles {
    val heroValue: TextStyle = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    )
    val badge: TextStyle = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
    val ping: TextStyle = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    )
    val metricLabel: TextStyle = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
}

@SuppressLint("RestrictedApi")
object ExteraThemeBridge {

    fun isDarkTheme(rp: Theme.ResourcesProvider?): Boolean {
        val card = Theme.getColor(Theme.key_windowBackgroundWhite, rp)
        if (card != 0) {
            return Hct.fromInt(ColorUtils.setAlphaComponent(card, 255)).tone < 50.0
        }
        return Theme.isCurrentThemeDark()
    }

    fun isAmoledDark(rp: Theme.ResourcesProvider?, dark: Boolean): Boolean {
        if (!dark) return false
        val bg = Theme.getColor(Theme.key_windowBackgroundGray, rp)
        val card = Theme.getColor(Theme.key_windowBackgroundWhite, rp)
        val check = if (card != 0) card else bg
        if (check == 0) return false
        return Hct.fromInt(ColorUtils.setAlphaComponent(check, 255)).tone <= 3.5
    }

    private fun resolveSeedAccent(rp: Theme.ResourcesProvider?, dark: Boolean): Int {
        val c = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, rp)
        if (c != 0) return ColorUtils.setAlphaComponent(c, 255)
        val fallback = Theme.getColor(Theme.key_featuredStickers_addButton, rp)
        if (fallback != 0) return ColorUtils.setAlphaComponent(fallback, 255)
        if (MonetUtils.isSupported()) {
            val sys = MonetUtils.getSystemAccentColor(0, dark)
            if (sys != 0) return ColorUtils.setAlphaComponent(sys, 255)
        }
        return Hct.from(215.0, 48.0, if (dark) 75.0 else 42.0).toInt()
    }

    fun resolveColorScheme(context: Context, rp: Theme.ResourcesProvider?): ColorScheme {
        val dark = isDarkTheme(rp)
        val amoled = isAmoledDark(rp, dark)
        val isMonet = Theme.isCurrentThemeMonet() || Theme.isCurrentAccentMonet()
        val seedAccent = resolveSeedAccent(rp, dark)

        var scheme: ColorScheme = if (isMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val baseDynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            applyCustomMonetOverridesIfAny(baseDynamic, dark)
        } else {
            buildSchemeFromSeed(seedAccent, dark)
        }

        if (amoled) {
            val useMonetAmoled = isMonet && MonetUtils.isSupported()
            val low = if (useMonetAmoled) MonetUtils.getColor("m3_amoled_low").takeIf { it != 0 } else null
            val card = if (useMonetAmoled) MonetUtils.getColor("m3_amoled_card").takeIf { it != 0 } else null
            val block = if (useMonetAmoled) MonetUtils.getColor("m3_amoled_block").takeIf { it != 0 } else null
            val high = if (useMonetAmoled) MonetUtils.getColor("m3_amoled_high").takeIf { it != 0 } else null
            scheme = scheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(low ?: 0xFF09090B.toInt()),
                surfaceContainer = Color(card ?: 0xFF0E0E11.toInt()),
                surfaceContainerHigh = Color(block ?: 0xFF161619.toInt()),
                surfaceContainerHighest = Color(high ?: 0xFF1E1E22.toInt()),
            )
        }
        return scheme
    }

    private fun applyCustomMonetOverridesIfAny(base: ColorScheme, dark: Boolean): ColorScheme {
        val activeTheme = Theme.getActiveTheme() ?: return base
        val custom = MonetUtils.getCustomPalette(activeTheme.getKey()) ?: return base
        val accentArgb = MonetUtils.getColor(custom.accentToken)
        if (accentArgb == 0) return base

        val rebuilt = buildSchemeFromSeed(ColorUtils.setAlphaComponent(accentArgb, 255), dark)
        val surfaceOverride = custom.surfaceToken?.let { MonetUtils.getColor(it) }?.takeIf { it != 0 }
        return if (surfaceOverride != null && dark && Hct.fromInt(surfaceOverride).tone <= 4.0) {
            rebuilt.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
            )
        } else {
            rebuilt
        }
    }

    private fun buildSchemeFromSeed(seedArgb: Int, dark: Boolean): ColorScheme {
        val tonal = SchemeTonalSpot(Hct.fromInt(seedArgb), dark, 0.0)
        return if (dark) {
            darkColorScheme(
                primary = Color(tonal.primary),
                onPrimary = Color(tonal.onPrimary),
                primaryContainer = Color(tonal.primaryContainer),
                onPrimaryContainer = Color(tonal.onPrimaryContainer),
                inversePrimary = Color(tonal.inversePrimary),
                secondary = Color(tonal.secondary),
                onSecondary = Color(tonal.onSecondary),
                secondaryContainer = Color(tonal.secondaryContainer),
                onSecondaryContainer = Color(tonal.onSecondaryContainer),
                tertiary = Color(tonal.tertiary),
                onTertiary = Color(tonal.onTertiary),
                tertiaryContainer = Color(tonal.tertiaryContainer),
                onTertiaryContainer = Color(tonal.onTertiaryContainer),
                background = Color(tonal.background),
                onBackground = Color(tonal.onBackground),
                surface = Color(tonal.surface),
                onSurface = Color(tonal.onSurface),
                surfaceVariant = Color(tonal.surfaceVariant),
                onSurfaceVariant = Color(tonal.onSurfaceVariant),
                surfaceTint = Color(tonal.surfaceTint),
                inverseSurface = Color(tonal.inverseSurface),
                inverseOnSurface = Color(tonal.inverseOnSurface),
                error = Color(tonal.error),
                onError = Color(tonal.onError),
                errorContainer = Color(tonal.errorContainer),
                onErrorContainer = Color(tonal.onErrorContainer),
                outline = Color(tonal.outline),
                outlineVariant = Color(tonal.outlineVariant),
                scrim = Color(tonal.scrim),
                surfaceBright = Color(tonal.surfaceBright),
                surfaceDim = Color(tonal.surfaceDim),
                surfaceContainerLowest = Color(tonal.surfaceContainerLowest),
                surfaceContainerLow = Color(tonal.surfaceContainerLow),
                surfaceContainer = Color(tonal.surfaceContainer),
                surfaceContainerHigh = Color(tonal.surfaceContainerHigh),
                surfaceContainerHighest = Color(tonal.surfaceContainerHighest),
            )
        } else {
            lightColorScheme(
                primary = Color(tonal.primary),
                onPrimary = Color(tonal.onPrimary),
                primaryContainer = Color(tonal.primaryContainer),
                onPrimaryContainer = Color(tonal.onPrimaryContainer),
                inversePrimary = Color(tonal.inversePrimary),
                secondary = Color(tonal.secondary),
                onSecondary = Color(tonal.onSecondary),
                secondaryContainer = Color(tonal.secondaryContainer),
                onSecondaryContainer = Color(tonal.onSecondaryContainer),
                tertiary = Color(tonal.tertiary),
                onTertiary = Color(tonal.onTertiary),
                tertiaryContainer = Color(tonal.tertiaryContainer),
                onTertiaryContainer = Color(tonal.onTertiaryContainer),
                background = Color(tonal.background),
                onBackground = Color(tonal.onBackground),
                surface = Color(tonal.surface),
                onSurface = Color(tonal.onSurface),
                surfaceVariant = Color(tonal.surfaceVariant),
                onSurfaceVariant = Color(tonal.onSurfaceVariant),
                surfaceTint = Color(tonal.surfaceTint),
                inverseSurface = Color(tonal.inverseSurface),
                inverseOnSurface = Color(tonal.inverseOnSurface),
                error = Color(tonal.error),
                onError = Color(tonal.onError),
                errorContainer = Color(tonal.errorContainer),
                onErrorContainer = Color(tonal.onErrorContainer),
                outline = Color(tonal.outline),
                outlineVariant = Color(tonal.outlineVariant),
                scrim = Color(tonal.scrim),
                surfaceBright = Color(tonal.surfaceBright),
                surfaceDim = Color(tonal.surfaceDim),
                surfaceContainerLowest = Color(tonal.surfaceContainerLowest),
                surfaceContainerLow = Color(tonal.surfaceContainerLow),
                surfaceContainer = Color(tonal.surfaceContainer),
                surfaceContainerHigh = Color(tonal.surfaceContainerHigh),
                surfaceContainerHighest = Color(tonal.surfaceContainerHighest),
            )
        }
    }

    fun buildSurfaceTokens(
        colorScheme: ColorScheme,
        darkTheme: Boolean,
        amoledDark: Boolean,
    ): ExteraSurfaceTokens = when {
        darkTheme && amoledDark -> ExteraSurfaceTokens(
            screenBackground = Color.Black,
            cardContainer = colorScheme.surfaceContainer,
            cardContainerVariant = colorScheme.surfaceContainerLow,
            topBarContainer = Color.Black,
            topBarScrolledContainer = colorScheme.surfaceContainer,
            isDark = true,
            isAmoled = true,
        )
        darkTheme -> ExteraSurfaceTokens(
            screenBackground = colorScheme.surface,
            cardContainer = colorScheme.surfaceContainerHigh,
            cardContainerVariant = colorScheme.surfaceContainer,
            topBarContainer = colorScheme.surface,
            topBarScrolledContainer = colorScheme.surfaceContainerHigh,
            isDark = true,
            isAmoled = false,
        )
        else -> ExteraSurfaceTokens(
            screenBackground = colorScheme.surfaceContainer,
            cardContainer = colorScheme.surfaceContainerLowest,
            cardContainerVariant = colorScheme.surfaceContainerLow,
            topBarContainer = colorScheme.surfaceContainer,
            topBarScrolledContainer = colorScheme.surfaceContainerHigh,
            isDark = false,
            isAmoled = false,
        )
    }

    private fun harmonize(color: Color, primary: Color, factor: Float = 0.2f): Color {
        val h = MonetUtils.harmonize(color.toArgb())
        return lerp(Color(h), primary, factor.coerceIn(0f, 1f))
    }

    fun buildStatusColors(colorScheme: ColorScheme, darkTheme: Boolean): ExteraStatusColors {
        val primary = colorScheme.primary
        return if (darkTheme) {
            ExteraStatusColors(
                good = harmonize(Color(0xFF81D89F), primary, 0.16f),
                goodContainer = harmonize(Color(0xFF134B2B), primary, 0.18f),
                onGoodContainer = harmonize(Color(0xFFBDF5CF), primary, 0.12f),
                warn = harmonize(Color(0xFFFFC16B), primary, 0.16f),
                warnContainer = harmonize(Color(0xFF5A3900), primary, 0.18f),
                onWarnContainer = harmonize(Color(0xFFFFE0B2), primary, 0.12f),
                bad = colorScheme.error,
                badContainer = colorScheme.errorContainer,
                onBadContainer = colorScheme.onErrorContainer,
                info = colorScheme.tertiary,
                infoContainer = colorScheme.tertiaryContainer,
                onInfoContainer = colorScheme.onTertiaryContainer,
            )
        } else {
            ExteraStatusColors(
                good = harmonize(Color(0xFF0E6B3B), primary, 0.16f),
                goodContainer = harmonize(Color(0xFFC5F4D6), primary, 0.18f),
                onGoodContainer = harmonize(Color(0xFF052E17), primary, 0.12f),
                warn = harmonize(Color(0xFF8A5200), primary, 0.16f),
                warnContainer = harmonize(Color(0xFFFFE0B2), primary, 0.18f),
                onWarnContainer = harmonize(Color(0xFF2D1800), primary, 0.12f),
                bad = colorScheme.error,
                badContainer = colorScheme.errorContainer,
                onBadContainer = colorScheme.onErrorContainer,
                info = colorScheme.tertiary,
                infoContainer = colorScheme.tertiaryContainer,
                onInfoContainer = colorScheme.onTertiaryContainer,
            )
        }
    }

    fun contrastOnColor(bg: Color): Color {
        val opaque = ColorUtils.setAlphaComponent(bg.toArgb(), 255)
        val hct = Hct.fromInt(opaque)
        val darkInk = Hct.from(hct.hue, min(8.0, max(2.0, hct.chroma * 0.2)), 10.0).toInt()
        val lightInk = Hct.from(hct.hue, min(8.0, max(2.0, hct.chroma * 0.2)), 99.0).toInt()
        return if (ColorUtils.calculateContrast(darkInk, opaque) >= ColorUtils.calculateContrast(lightInk, opaque)) {
            Color(darkInk)
        } else {
            Color(lightInk)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraComposeTheme(
    resourceProvider: Theme.ResourcesProvider? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var themeVersion by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        val delegate = NotificationCenter.NotificationCenterDelegate { id, _, _ ->
            if (id == NotificationCenter.didSetNewTheme || id == ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED) {
                themeVersion++
            }
        }
        val nc = NotificationCenter.getGlobalInstance()
        nc.addObserver(delegate, NotificationCenter.didSetNewTheme)
        nc.addObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
        onDispose {
            nc.removeObserver(delegate, NotificationCenter.didSetNewTheme)
            nc.removeObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
        }
    }

    val dark = remember(themeVersion, resourceProvider) {
        ExteraThemeBridge.isDarkTheme(resourceProvider)
    }
    val amoled = remember(themeVersion, resourceProvider, dark) {
        ExteraThemeBridge.isAmoledDark(resourceProvider, dark)
    }
    val colorScheme = remember(themeVersion, resourceProvider, context) {
        ExteraThemeBridge.resolveColorScheme(context, resourceProvider)
    }
    val surfaceTokens = remember(colorScheme, dark, amoled) {
        ExteraThemeBridge.buildSurfaceTokens(colorScheme, dark, amoled)
    }
    val statusColors = remember(colorScheme, dark) {
        ExteraThemeBridge.buildStatusColors(colorScheme, dark)
    }

    CompositionLocalProvider(
        LocalExteraStatusColors provides statusColors,
        LocalExteraSurfaceTokens provides surfaceTokens,
        LocalExteraResourceProvider provides resourceProvider,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = ExteraTypography,
            shapes = ExteraShapes,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}

val MaterialTheme.exteraStatus: ExteraStatusColors
    @Composable get() = LocalExteraStatusColors.current

val MaterialTheme.exteraSurface: ExteraSurfaceTokens
    @Composable get() = LocalExteraSurfaceTokens.current
