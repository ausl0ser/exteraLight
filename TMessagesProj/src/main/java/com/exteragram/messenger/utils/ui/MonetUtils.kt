/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.utils.ui

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.PatternMatcher
import androidx.annotation.ColorInt
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import com.google.android.material.color.utilities.Hct
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

object MonetUtils {

    data class CustomMonetPalette(
        val accentToken: String,
        val gradientToken: String?,
        val wallpaperToken: String?,
        val surfaceToken: String? = null
    )

    @JvmField
    val MONET_TONES = intArrayOf(10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900)
    @JvmField
    val MONET_FAMILIES = arrayOf("a1", "a2", "a3", "n1", "n2")

    private const val CUSTOM_MONET_PREFS = "exteralight_monet_palette"

    private data class PaletteCacheEntry(val palette: CustomMonetPalette?)
    private data class ParsedColorSpec(
        val colorKey: String,
        val alpha: Int,
        val saturation: Int,
        val lightness: Int
    )

    private val COLOR_MAP = hashMapOf<String, Int>()
    private val FALLBACK_TOKEN_MAP = hashMapOf<String, String>()
    private val COMPUTED_TOKENS = setOf(
        "m3_amoled_low",
        "m3_amoled_card",
        "m3_amoled_block",
        "m3_amoled_high",
        "m3_amoled_stroke",
        "m3_amoled_selected",
        "m3_amoled_tint",
        "m3_ns_emerald",
        "m3_ns_amber",
        "m3_ns_rose",
        "m3_ns_cyan",
    )
    private val COLOR_CACHE = ConcurrentHashMap<String, Int>()
    private val CUSTOM_PALETTE_CACHE = ConcurrentHashMap<String, PaletteCacheEntry>()
    private val ACCENT_PREFIXES = arrayOf("a1_", "a2_", "a3_")

    private val PARAM_PATTERN = Pattern.compile("^([^(]+)\\(([^)]+)\\)?$")

    private const val ACTION_OVERLAY_CHANGED = "android.intent.action.OVERLAY_CHANGED"
    private val overlayChangeReceiver = OverlayChangeReceiver()

    private const val KEY_ALPHA = "a"
    private const val KEY_SATURATION = "s"
    private const val KEY_LIGHTNESS = "l"

    @Volatile
    private var harmonizeContextColor = 0

    init {
        COLOR_MAP["mBlack"] = R.color.black
        COLOR_MAP["mWhite"] = R.color.white

        COLOR_MAP["mRed200"] = R.color.mRed200
        COLOR_MAP["mRed500"] = R.color.mRed500
        COLOR_MAP["mRed800"] = R.color.mRed800
        COLOR_MAP["mGreen200"] = R.color.mGreen200
        COLOR_MAP["mGreen500"] = R.color.mGreen500
        COLOR_MAP["mGreen800"] = R.color.mGreen800

        if (isSupported()) {
            initSystemColors()
        }
        if (isM3SemanticSupported()) {
            initM3SemanticColors()
        } else {
            initM3FallbackTokens()
        }
        if (isErrorPaletteSupported()) {
            initErrorPaletteColors()
        } else {
            initErrorFallbackTokens()
        }
    }

    private fun parseColorSpec(colorString: String): ParsedColorSpec {
        var colorKey = colorString
        var alpha = 100
        var saturation = 100
        var lightness = 100

        if (colorString.indexOf('(') >= 0) {
            val matcher = PARAM_PATTERN.matcher(colorString)
            if (matcher.find()) {
                colorKey = matcher.group(1)?.trim() ?: colorString
                val params = matcher.group(2)

                if (params != null) {
                    val pairs = params.split(",")
                    for (pair in pairs) {
                        val kv = pair.split("=")
                        if (kv.size == 2) {
                            try {
                                val key = kv[0].trim()
                                val value = kv[1].trim().toInt()

                                when (key) {
                                    KEY_ALPHA -> alpha = value
                                    KEY_SATURATION -> saturation = value
                                    KEY_LIGHTNESS -> lightness = value
                                }
                            } catch (_: NumberFormatException) {
                            }
                        }
                    }
                }
            }
        }
        return ParsedColorSpec(colorKey.trim(), alpha, saturation, lightness)
    }

    @ColorInt
    private fun applyColorModifiers(@ColorInt baseColor: Int, saturation: Int, lightness: Int, alpha: Int): Int {
        var colorValue = baseColor
        if (saturation != 100) {
            colorValue = ColorUtils.blendARGB(Color.WHITE, colorValue, saturation / 100f)
        }
        if (lightness != 100) {
            colorValue = ColorUtils.blendARGB(Color.BLACK, colorValue, lightness / 100f)
        }
        if (alpha != 100) {
            colorValue = ColorUtils.setAlphaComponent(colorValue, (alpha * 2.55f).toInt())
        }
        return colorValue
    }

    @ColorInt
    private fun resolveBaseColor(fallbackSpec: String): Int {
        val parsed = parseColorSpec(fallbackSpec)
        val resId = COLOR_MAP[parsed.colorKey]
        if (resId == null || resId == 0) {
            return 0
        }
        var colorValue = ApplicationLoader.applicationContext.getColor(resId)
        colorValue = applyColorModifiers(colorValue, parsed.saturation, parsed.lightness, parsed.alpha)
        if (parsed.colorKey.startsWith("mR") || parsed.colorKey.startsWith("mG")) {
            colorValue = harmonize(colorValue)
        }
        return colorValue
    }

    @ColorInt
    private fun resolveRawColor(token: String): Int {
        val resId = COLOR_MAP[token]
        if (resId != null && resId != 0) {
            var colorValue = ApplicationLoader.applicationContext.getColor(resId)
            if (token.startsWith("mR") || token.startsWith("mG")) {
                colorValue = harmonize(colorValue)
            }
            return colorValue
        }
        val fallbackSpec = FALLBACK_TOKEN_MAP[token] ?: return 0
        return resolveBaseColor(fallbackSpec)
    }

    @ColorInt
    private fun getPrimaryForCompute(): Int {
        val primary = resolveRawColor("m3_primary_d")
        return if (primary != 0) primary else 0xFFBCC2FF.toInt()
    }

    @SuppressLint("RestrictedApi")
    @ColorInt
    private fun resolveComputedToken(token: String): Int {
        return when (token) {
            "m3_amoled_low",
            "m3_amoled_card",
            "m3_amoled_block",
            "m3_amoled_high",
            "m3_amoled_stroke" -> {
                val baseSurface = resolveRawColor("m3_surface_container_d")
                val hue: Double
                val chroma: Double
                if (baseSurface != 0) {
                    val hct = Hct.fromInt(ColorUtils.setAlphaComponent(baseSurface, 255))
                    hue = hct.hue
                    chroma = minOf(4.0, hct.chroma)
                } else {
                    hue = 265.0
                    chroma = 2.0
                }
                val tone = when (token) {
                    "m3_amoled_low" -> 2.6
                    "m3_amoled_card" -> 4.2
                    "m3_amoled_block" -> 7.2
                    "m3_amoled_high" -> 11.0
                    else -> 18.0
                }
                Hct.from(hue, chroma, tone).toInt()
            }
            "m3_amoled_selected" -> ColorUtils.blendARGB(resolveComputedToken("m3_amoled_card"), getPrimaryForCompute(), 0.14f)
            "m3_amoled_tint" -> ColorUtils.blendARGB(resolveComputedToken("m3_amoled_card"), getPrimaryForCompute(), 0.18f)
            "m3_ns_emerald" -> ColorUtils.blendARGB(0xFF7ADFB8.toInt(), getPrimaryForCompute(), 0.25f)
            "m3_ns_amber" -> ColorUtils.blendARGB(0xFFFFC16B.toInt(), getPrimaryForCompute(), 0.22f)
            "m3_ns_rose" -> ColorUtils.blendARGB(0xFFFFB2C8.toInt(), getPrimaryForCompute(), 0.22f)
            "m3_ns_cyan" -> ColorUtils.blendARGB(0xFF7AD7F0.toInt(), getPrimaryForCompute(), 0.22f)
            else -> 0
        }
    }

    @JvmStatic
    @ColorInt
    fun getColor(colorString: String): Int {
        if (colorString.isEmpty()) return 0
        COLOR_CACHE[colorString]?.let { return it }

        try {
            val parsed = parseColorSpec(colorString)
            val resId = COLOR_MAP[parsed.colorKey]
            var colorValue: Int

            if (resId != null && resId != 0) {
                colorValue = ApplicationLoader.applicationContext.getColor(resId)
                colorValue = applyColorModifiers(colorValue, parsed.saturation, parsed.lightness, parsed.alpha)
                if (parsed.colorKey.startsWith("mR") || parsed.colorKey.startsWith("mG")) {
                    colorValue = harmonize(colorValue)
                }
            } else if (COMPUTED_TOKENS.contains(parsed.colorKey)) {
                colorValue = resolveComputedToken(parsed.colorKey)
                if (colorValue == 0) {
                    return 0
                }
                colorValue = applyColorModifiers(colorValue, parsed.saturation, parsed.lightness, parsed.alpha)
            } else {
                val fallbackSpec = FALLBACK_TOKEN_MAP[parsed.colorKey] ?: return 0
                colorValue = resolveBaseColor(fallbackSpec)
                if (colorValue == 0) {
                    return 0
                }
                colorValue = applyColorModifiers(colorValue, parsed.saturation, parsed.lightness, parsed.alpha)
            }

            if (COLOR_CACHE.size < 1024) {
                COLOR_CACHE[colorString] = colorValue
            }
            return colorValue

        } catch (e: Exception) {
            FileLog.e(e)
            return 0
        }
    }

    @JvmStatic
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    @JvmStatic
    fun isM3SemanticSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    @JvmStatic
    fun isErrorPaletteSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    @JvmStatic
    fun isKnownToken(rawParam: String): Boolean {
        if (rawParam.isEmpty()) return false
        val parenIdx = rawParam.indexOf('(')
        val key = (if (parenIdx >= 0) rawParam.substring(0, parenIdx) else rawParam).trim()
        return key.isNotEmpty() && (COLOR_MAP.containsKey(key) || FALLBACK_TOKEN_MAP.containsKey(key) || COMPUTED_TOKENS.contains(key))
    }

    @JvmStatic
    @ColorInt
    fun getSystemAccentColor(index: Int, isDark: Boolean): Int {
        if (!isSupported() || index !in ACCENT_PREFIXES.indices) {
            return 0
        }
        if (isM3SemanticSupported()) {
            val suffix = if (isDark) "d" else "l"
            val token = when (index) {
                0 -> "m3_primary_$suffix"
                1 -> "m3_secondary_$suffix"
                else -> "m3_tertiary_$suffix"
            }
            return getColor(token)
        }
        val tone = if (isDark) 200 else 600
        return getColor(ACCENT_PREFIXES[index] + tone)
    }

    @JvmStatic
    @JvmOverloads
    fun saveCustomPalette(
        themeKey: String,
        accentToken: String,
        gradientToken: String?,
        wallpaperToken: String?,
        surfaceToken: String? = null
    ) {
        val prefs = ApplicationLoader.applicationContext.getSharedPreferences(CUSTOM_MONET_PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("accent_$themeKey", accentToken)
            .putString("grad_$themeKey", gradientToken ?: "")
            .putString("wall_$themeKey", wallpaperToken ?: "")
            .putString("surf_$themeKey", surfaceToken ?: "")
            .apply()
        CUSTOM_PALETTE_CACHE[themeKey] = PaletteCacheEntry(
            CustomMonetPalette(accentToken, gradientToken?.takeIf { it.isNotEmpty() }, wallpaperToken?.takeIf { it.isNotEmpty() }, surfaceToken?.takeIf { it.isNotEmpty() })
        )
    }

    @JvmStatic
    fun getCustomPalette(themeKey: String): CustomMonetPalette? {
        if (themeKey.isEmpty()) return null
        CUSTOM_PALETTE_CACHE[themeKey]?.let { return it.palette }
        val prefs = ApplicationLoader.applicationContext.getSharedPreferences(CUSTOM_MONET_PREFS, Context.MODE_PRIVATE)
        val accent = prefs.getString("accent_$themeKey", null)
        val palette = if (accent.isNullOrEmpty()) {
            null
        } else {
            val grad = prefs.getString("grad_$themeKey", null)?.takeIf { it.isNotEmpty() }
            val wall = prefs.getString("wall_$themeKey", null)?.takeIf { it.isNotEmpty() }
            val surf = prefs.getString("surf_$themeKey", null)?.takeIf { it.isNotEmpty() }
            CustomMonetPalette(accent, grad, wall, surf)
        }
        CUSTOM_PALETTE_CACHE[themeKey] = PaletteCacheEntry(palette)
        return palette
    }

    @JvmStatic
    fun clearCustomPalette(themeKey: String) {
        CUSTOM_PALETTE_CACHE.remove(themeKey)
        val prefs = ApplicationLoader.applicationContext.getSharedPreferences(CUSTOM_MONET_PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("accent_$themeKey")
            .remove("grad_$themeKey")
            .remove("wall_$themeKey")
            .remove("surf_$themeKey")
            .apply()
    }

    @JvmStatic
    @ColorInt
    fun getSecondaryContainerColor(isDark: Boolean): Int =
        getColor(if (isDark) "m3_secondary_container_d" else "m3_secondary_container_l")

    @JvmStatic
    @ColorInt
    fun getOnSecondaryContainerColor(isDark: Boolean): Int =
        getColor(if (isDark) "m3_on_secondary_container_d" else "m3_on_secondary_container_l")

    @JvmStatic
    @ColorInt
    fun harmonize(@ColorInt color: Int): Int {
        val contextColor = getHarmonizeContextColor()
        if (contextColor == 0) {
            return color
        }
        return MaterialColors.harmonize(color, contextColor)
    }

    @JvmStatic
    @ColorInt
    fun getHarmonizeContextColor(): Int {
        if (!isSupported()) {
            return 0
        }
        var color = harmonizeContextColor
        if (color == 0) {
            color = ApplicationLoader.applicationContext.getColor(
                if (isM3SemanticSupported()) android.R.color.system_primary_light else android.R.color.system_accent1_600
            )
            harmonizeContextColor = color
        }
        return color
    }

    @JvmStatic
    fun clearCache() {
        COLOR_CACHE.clear()
        CUSTOM_PALETTE_CACHE.clear()
        harmonizeContextColor = 0
        com.exteragram.messenger.exteralight.m3e.ExteraM3Palette.invalidate()
    }

    @JvmStatic
    fun registerReceiver(context: Context) {
        try {
            clearCache()
            overlayChangeReceiver.register(context)
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    @JvmStatic
    fun unregisterReceiver(context: Context) {
        try {
            overlayChangeReceiver.unregister(context)
        } catch (_: Exception) {
        }
    }

    private class OverlayChangeReceiver : BroadcastReceiver() {
        private var isRegistered = false

        fun register(context: Context) {
            if (isRegistered) return
            val packageFilter = IntentFilter(ACTION_OVERLAY_CHANGED)
            packageFilter.addDataScheme("package")
            packageFilter.addDataSchemeSpecificPart("android", PatternMatcher.PATTERN_LITERAL)
            context.registerReceiver(this, packageFilter)
            isRegistered = true
        }

        fun unregister(context: Context) {
            if (!isRegistered) return
            context.unregisterReceiver(this)
            isRegistered = false
        }

        override fun onReceive(context: Context, intent: Intent) {
            if (ACTION_OVERLAY_CHANGED == intent.action) {
                clearCache()
                Theme.refreshMonetColors()
                if (Theme.isCurrentThemeMonet() || Theme.isCurrentAccentMonet()) {
                    Theme.applyTheme(Theme.getActiveTheme(), Theme.isCurrentThemeNight())
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun initSystemColors() {
        COLOR_MAP["a1_0"] = android.R.color.system_accent1_0
        COLOR_MAP["a1_10"] = android.R.color.system_accent1_10
        COLOR_MAP["a1_50"] = android.R.color.system_accent1_50
        COLOR_MAP["a1_100"] = android.R.color.system_accent1_100
        COLOR_MAP["a1_200"] = android.R.color.system_accent1_200
        COLOR_MAP["a1_300"] = android.R.color.system_accent1_300
        COLOR_MAP["a1_400"] = android.R.color.system_accent1_400
        COLOR_MAP["a1_500"] = android.R.color.system_accent1_500
        COLOR_MAP["a1_600"] = android.R.color.system_accent1_600
        COLOR_MAP["a1_700"] = android.R.color.system_accent1_700
        COLOR_MAP["a1_800"] = android.R.color.system_accent1_800
        COLOR_MAP["a1_900"] = android.R.color.system_accent1_900
        COLOR_MAP["a1_1000"] = android.R.color.system_accent1_1000

        COLOR_MAP["a2_0"] = android.R.color.system_accent2_0
        COLOR_MAP["a2_10"] = android.R.color.system_accent2_10
        COLOR_MAP["a2_50"] = android.R.color.system_accent2_50
        COLOR_MAP["a2_100"] = android.R.color.system_accent2_100
        COLOR_MAP["a2_200"] = android.R.color.system_accent2_200
        COLOR_MAP["a2_300"] = android.R.color.system_accent2_300
        COLOR_MAP["a2_400"] = android.R.color.system_accent2_400
        COLOR_MAP["a2_500"] = android.R.color.system_accent2_500
        COLOR_MAP["a2_600"] = android.R.color.system_accent2_600
        COLOR_MAP["a2_700"] = android.R.color.system_accent2_700
        COLOR_MAP["a2_800"] = android.R.color.system_accent2_800
        COLOR_MAP["a2_900"] = android.R.color.system_accent2_900
        COLOR_MAP["a2_1000"] = android.R.color.system_accent2_1000

        COLOR_MAP["a3_0"] = android.R.color.system_accent3_0
        COLOR_MAP["a3_10"] = android.R.color.system_accent3_10
        COLOR_MAP["a3_50"] = android.R.color.system_accent3_50
        COLOR_MAP["a3_100"] = android.R.color.system_accent3_100
        COLOR_MAP["a3_200"] = android.R.color.system_accent3_200
        COLOR_MAP["a3_300"] = android.R.color.system_accent3_300
        COLOR_MAP["a3_400"] = android.R.color.system_accent3_400
        COLOR_MAP["a3_500"] = android.R.color.system_accent3_500
        COLOR_MAP["a3_600"] = android.R.color.system_accent3_600
        COLOR_MAP["a3_700"] = android.R.color.system_accent3_700
        COLOR_MAP["a3_800"] = android.R.color.system_accent3_800
        COLOR_MAP["a3_900"] = android.R.color.system_accent3_900
        COLOR_MAP["a3_1000"] = android.R.color.system_accent3_1000

        COLOR_MAP["n1_0"] = android.R.color.system_neutral1_0
        COLOR_MAP["n1_10"] = android.R.color.system_neutral1_10
        COLOR_MAP["n1_50"] = android.R.color.system_neutral1_50
        COLOR_MAP["n1_100"] = android.R.color.system_neutral1_100
        COLOR_MAP["n1_200"] = android.R.color.system_neutral1_200
        COLOR_MAP["n1_300"] = android.R.color.system_neutral1_300
        COLOR_MAP["n1_400"] = android.R.color.system_neutral1_400
        COLOR_MAP["n1_500"] = android.R.color.system_neutral1_500
        COLOR_MAP["n1_600"] = android.R.color.system_neutral1_600
        COLOR_MAP["n1_700"] = android.R.color.system_neutral1_700
        COLOR_MAP["n1_800"] = android.R.color.system_neutral1_800
        COLOR_MAP["n1_900"] = android.R.color.system_neutral1_900
        COLOR_MAP["n1_1000"] = android.R.color.system_neutral1_1000

        COLOR_MAP["n2_0"] = android.R.color.system_neutral2_0
        COLOR_MAP["n2_10"] = android.R.color.system_neutral2_10
        COLOR_MAP["n2_50"] = android.R.color.system_neutral2_50
        COLOR_MAP["n2_100"] = android.R.color.system_neutral2_100
        COLOR_MAP["n2_200"] = android.R.color.system_neutral2_200
        COLOR_MAP["n2_300"] = android.R.color.system_neutral2_300
        COLOR_MAP["n2_400"] = android.R.color.system_neutral2_400
        COLOR_MAP["n2_500"] = android.R.color.system_neutral2_500
        COLOR_MAP["n2_600"] = android.R.color.system_neutral2_600
        COLOR_MAP["n2_700"] = android.R.color.system_neutral2_700
        COLOR_MAP["n2_800"] = android.R.color.system_neutral2_800
        COLOR_MAP["n2_900"] = android.R.color.system_neutral2_900
        COLOR_MAP["n2_1000"] = android.R.color.system_neutral2_1000
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun initM3SemanticColors() {
        // Primary
        COLOR_MAP["m3_primary_d"] = android.R.color.system_primary_dark
        COLOR_MAP["m3_primary_l"] = android.R.color.system_primary_light
        COLOR_MAP["m3_on_primary_d"] = android.R.color.system_on_primary_dark
        COLOR_MAP["m3_on_primary_l"] = android.R.color.system_on_primary_light
        COLOR_MAP["m3_primary_container_d"] = android.R.color.system_primary_container_dark
        COLOR_MAP["m3_primary_container_l"] = android.R.color.system_primary_container_light
        COLOR_MAP["m3_on_primary_container_d"] = android.R.color.system_on_primary_container_dark
        COLOR_MAP["m3_on_primary_container_l"] = android.R.color.system_on_primary_container_light
        COLOR_MAP["m3_primary_fixed"] = android.R.color.system_primary_fixed
        COLOR_MAP["m3_primary_fixed_dim"] = android.R.color.system_primary_fixed_dim
        COLOR_MAP["m3_on_primary_fixed"] = android.R.color.system_on_primary_fixed
        COLOR_MAP["m3_on_primary_fixed_variant"] = android.R.color.system_on_primary_fixed_variant

        // Secondary
        COLOR_MAP["m3_secondary_d"] = android.R.color.system_secondary_dark
        COLOR_MAP["m3_secondary_l"] = android.R.color.system_secondary_light
        COLOR_MAP["m3_on_secondary_d"] = android.R.color.system_on_secondary_dark
        COLOR_MAP["m3_on_secondary_l"] = android.R.color.system_on_secondary_light
        COLOR_MAP["m3_secondary_container_d"] = android.R.color.system_secondary_container_dark
        COLOR_MAP["m3_secondary_container_l"] = android.R.color.system_secondary_container_light
        COLOR_MAP["m3_on_secondary_container_d"] = android.R.color.system_on_secondary_container_dark
        COLOR_MAP["m3_on_secondary_container_l"] = android.R.color.system_on_secondary_container_light
        COLOR_MAP["m3_secondary_fixed"] = android.R.color.system_secondary_fixed
        COLOR_MAP["m3_secondary_fixed_dim"] = android.R.color.system_secondary_fixed_dim
        COLOR_MAP["m3_on_secondary_fixed"] = android.R.color.system_on_secondary_fixed
        COLOR_MAP["m3_on_secondary_fixed_variant"] = android.R.color.system_on_secondary_fixed_variant

        // Tertiary
        COLOR_MAP["m3_tertiary_d"] = android.R.color.system_tertiary_dark
        COLOR_MAP["m3_tertiary_l"] = android.R.color.system_tertiary_light
        COLOR_MAP["m3_on_tertiary_d"] = android.R.color.system_on_tertiary_dark
        COLOR_MAP["m3_on_tertiary_l"] = android.R.color.system_on_tertiary_light
        COLOR_MAP["m3_tertiary_container_d"] = android.R.color.system_tertiary_container_dark
        COLOR_MAP["m3_tertiary_container_l"] = android.R.color.system_tertiary_container_light
        COLOR_MAP["m3_on_tertiary_container_d"] = android.R.color.system_on_tertiary_container_dark
        COLOR_MAP["m3_on_tertiary_container_l"] = android.R.color.system_on_tertiary_container_light
        COLOR_MAP["m3_tertiary_fixed"] = android.R.color.system_tertiary_fixed
        COLOR_MAP["m3_tertiary_fixed_dim"] = android.R.color.system_tertiary_fixed_dim
        COLOR_MAP["m3_on_tertiary_fixed"] = android.R.color.system_on_tertiary_fixed
        COLOR_MAP["m3_on_tertiary_fixed_variant"] = android.R.color.system_on_tertiary_fixed_variant

        // Surfaces & Containers
        COLOR_MAP["m3_background_d"] = android.R.color.system_background_dark
        COLOR_MAP["m3_background_l"] = android.R.color.system_background_light
        COLOR_MAP["m3_on_background_d"] = android.R.color.system_on_background_dark
        COLOR_MAP["m3_on_background_l"] = android.R.color.system_on_background_light
        COLOR_MAP["m3_surface_d"] = android.R.color.system_surface_dark
        COLOR_MAP["m3_surface_l"] = android.R.color.system_surface_light
        COLOR_MAP["m3_surface_dim_d"] = android.R.color.system_surface_dim_dark
        COLOR_MAP["m3_surface_dim_l"] = android.R.color.system_surface_dim_light
        COLOR_MAP["m3_surface_bright_d"] = android.R.color.system_surface_bright_dark
        COLOR_MAP["m3_surface_bright_l"] = android.R.color.system_surface_bright_light
        COLOR_MAP["m3_surface_lowest_d"] = android.R.color.system_surface_container_lowest_dark
        COLOR_MAP["m3_surface_lowest_l"] = android.R.color.system_surface_container_lowest_light
        COLOR_MAP["m3_surface_container_lowest_d"] = android.R.color.system_surface_container_lowest_dark
        COLOR_MAP["m3_surface_container_lowest_l"] = android.R.color.system_surface_container_lowest_light
        COLOR_MAP["m3_surface_low_d"] = android.R.color.system_surface_container_low_dark
        COLOR_MAP["m3_surface_low_l"] = android.R.color.system_surface_container_low_light
        COLOR_MAP["m3_surface_container_low_d"] = android.R.color.system_surface_container_low_dark
        COLOR_MAP["m3_surface_container_low_l"] = android.R.color.system_surface_container_low_light
        COLOR_MAP["m3_surface_container_d"] = android.R.color.system_surface_container_dark
        COLOR_MAP["m3_surface_container_l"] = android.R.color.system_surface_container_light
        COLOR_MAP["m3_surface_high_d"] = android.R.color.system_surface_container_high_dark
        COLOR_MAP["m3_surface_high_l"] = android.R.color.system_surface_container_high_light
        COLOR_MAP["m3_surface_container_high_d"] = android.R.color.system_surface_container_high_dark
        COLOR_MAP["m3_surface_container_high_l"] = android.R.color.system_surface_container_high_light
        COLOR_MAP["m3_surface_highest_d"] = android.R.color.system_surface_container_highest_dark
        COLOR_MAP["m3_surface_highest_l"] = android.R.color.system_surface_container_highest_light
        COLOR_MAP["m3_surface_container_highest_d"] = android.R.color.system_surface_container_highest_dark
        COLOR_MAP["m3_surface_container_highest_l"] = android.R.color.system_surface_container_highest_light
        COLOR_MAP["m3_surface_variant_d"] = android.R.color.system_surface_variant_dark
        COLOR_MAP["m3_surface_variant_l"] = android.R.color.system_surface_variant_light
        COLOR_MAP["m3_on_surface_d"] = android.R.color.system_on_surface_dark
        COLOR_MAP["m3_on_surface_l"] = android.R.color.system_on_surface_light
        COLOR_MAP["m3_on_surface_variant_d"] = android.R.color.system_on_surface_variant_dark
        COLOR_MAP["m3_on_surface_variant_l"] = android.R.color.system_on_surface_variant_light

        // Outlines
        COLOR_MAP["m3_outline_d"] = android.R.color.system_outline_dark
        COLOR_MAP["m3_outline_l"] = android.R.color.system_outline_light
        COLOR_MAP["m3_outline_variant_d"] = android.R.color.system_outline_variant_dark
        COLOR_MAP["m3_outline_variant_l"] = android.R.color.system_outline_variant_light

        // Error
        COLOR_MAP["m3_error_d"] = android.R.color.system_error_dark
        COLOR_MAP["m3_error_l"] = android.R.color.system_error_light
        COLOR_MAP["m3_on_error_d"] = android.R.color.system_on_error_dark
        COLOR_MAP["m3_on_error_l"] = android.R.color.system_on_error_light
        COLOR_MAP["m3_error_container_d"] = android.R.color.system_error_container_dark
        COLOR_MAP["m3_error_container_l"] = android.R.color.system_error_container_light
        COLOR_MAP["m3_on_error_container_d"] = android.R.color.system_on_error_container_dark
        COLOR_MAP["m3_on_error_container_l"] = android.R.color.system_on_error_container_light

        // Controls & Palette Key Colors
        COLOR_MAP["m3_control_activated_d"] = android.R.color.system_control_activated_dark
        COLOR_MAP["m3_control_activated_l"] = android.R.color.system_control_activated_light
        COLOR_MAP["m3_control_normal_d"] = android.R.color.system_control_normal_dark
        COLOR_MAP["m3_control_normal_l"] = android.R.color.system_control_normal_light
        COLOR_MAP["m3_control_highlight_d"] = android.R.color.system_control_highlight_dark
        COLOR_MAP["m3_control_highlight_l"] = android.R.color.system_control_highlight_light
        COLOR_MAP["m3_key_primary_d"] = android.R.color.system_palette_key_color_primary_dark
        COLOR_MAP["m3_key_primary_l"] = android.R.color.system_palette_key_color_primary_light
        COLOR_MAP["m3_key_secondary_d"] = android.R.color.system_palette_key_color_secondary_dark
        COLOR_MAP["m3_key_secondary_l"] = android.R.color.system_palette_key_color_secondary_light
        COLOR_MAP["m3_key_tertiary_d"] = android.R.color.system_palette_key_color_tertiary_dark
        COLOR_MAP["m3_key_tertiary_l"] = android.R.color.system_palette_key_color_tertiary_light
        COLOR_MAP["m3_key_neutral_d"] = android.R.color.system_palette_key_color_neutral_dark
        COLOR_MAP["m3_key_neutral_l"] = android.R.color.system_palette_key_color_neutral_light
        COLOR_MAP["m3_key_neutral_variant_d"] = android.R.color.system_palette_key_color_neutral_variant_dark
        COLOR_MAP["m3_key_neutral_variant_l"] = android.R.color.system_palette_key_color_neutral_variant_light
    }

    private fun initM3FallbackTokens() {
        // Primary
        FALLBACK_TOKEN_MAP["m3_primary_d"] = "a1_200"
        FALLBACK_TOKEN_MAP["m3_primary_l"] = "a1_600"
        FALLBACK_TOKEN_MAP["m3_on_primary_d"] = "a1_800"
        FALLBACK_TOKEN_MAP["m3_on_primary_l"] = "a1_0"
        FALLBACK_TOKEN_MAP["m3_primary_container_d"] = "a1_700"
        FALLBACK_TOKEN_MAP["m3_primary_container_l"] = "a1_100"
        FALLBACK_TOKEN_MAP["m3_on_primary_container_d"] = "a1_100"
        FALLBACK_TOKEN_MAP["m3_on_primary_container_l"] = "a1_900"
        FALLBACK_TOKEN_MAP["m3_primary_fixed"] = "a1_100"
        FALLBACK_TOKEN_MAP["m3_primary_fixed_dim"] = "a1_200"
        FALLBACK_TOKEN_MAP["m3_on_primary_fixed"] = "a1_900"
        FALLBACK_TOKEN_MAP["m3_on_primary_fixed_variant"] = "a1_700"

        // Secondary
        FALLBACK_TOKEN_MAP["m3_secondary_d"] = "a2_200"
        FALLBACK_TOKEN_MAP["m3_secondary_l"] = "a2_600"
        FALLBACK_TOKEN_MAP["m3_on_secondary_d"] = "a2_800"
        FALLBACK_TOKEN_MAP["m3_on_secondary_l"] = "a2_0"
        FALLBACK_TOKEN_MAP["m3_secondary_container_d"] = "a2_700"
        FALLBACK_TOKEN_MAP["m3_secondary_container_l"] = "a2_100"
        FALLBACK_TOKEN_MAP["m3_on_secondary_container_d"] = "a2_100"
        FALLBACK_TOKEN_MAP["m3_on_secondary_container_l"] = "a2_900"
        FALLBACK_TOKEN_MAP["m3_secondary_fixed"] = "a2_100"
        FALLBACK_TOKEN_MAP["m3_secondary_fixed_dim"] = "a2_200"
        FALLBACK_TOKEN_MAP["m3_on_secondary_fixed"] = "a2_900"
        FALLBACK_TOKEN_MAP["m3_on_secondary_fixed_variant"] = "a2_700"

        // Tertiary
        FALLBACK_TOKEN_MAP["m3_tertiary_d"] = "a3_200"
        FALLBACK_TOKEN_MAP["m3_tertiary_l"] = "a3_600"
        FALLBACK_TOKEN_MAP["m3_on_tertiary_d"] = "a3_800"
        FALLBACK_TOKEN_MAP["m3_on_tertiary_l"] = "a3_0"
        FALLBACK_TOKEN_MAP["m3_tertiary_container_d"] = "a3_700"
        FALLBACK_TOKEN_MAP["m3_tertiary_container_l"] = "a3_100"
        FALLBACK_TOKEN_MAP["m3_on_tertiary_container_d"] = "a3_100"
        FALLBACK_TOKEN_MAP["m3_on_tertiary_container_l"] = "a3_900"
        FALLBACK_TOKEN_MAP["m3_tertiary_fixed"] = "a3_100"
        FALLBACK_TOKEN_MAP["m3_tertiary_fixed_dim"] = "a3_200"
        FALLBACK_TOKEN_MAP["m3_on_tertiary_fixed"] = "a3_900"
        FALLBACK_TOKEN_MAP["m3_on_tertiary_fixed_variant"] = "a3_700"

        // Surfaces & Containers
        FALLBACK_TOKEN_MAP["m3_background_d"] = "n1_900"
        FALLBACK_TOKEN_MAP["m3_background_l"] = "n1_10"
        FALLBACK_TOKEN_MAP["m3_on_background_d"] = "n1_50"
        FALLBACK_TOKEN_MAP["m3_on_background_l"] = "n1_900"
        FALLBACK_TOKEN_MAP["m3_surface_d"] = "n1_900(l=80)"
        FALLBACK_TOKEN_MAP["m3_surface_l"] = "n1_10"
        FALLBACK_TOKEN_MAP["m3_surface_dim_d"] = "n1_900(l=70)"
        FALLBACK_TOKEN_MAP["m3_surface_dim_l"] = "n1_100"
        FALLBACK_TOKEN_MAP["m3_surface_bright_d"] = "n1_700"
        FALLBACK_TOKEN_MAP["m3_surface_bright_l"] = "n1_0"
        FALLBACK_TOKEN_MAP["m3_surface_lowest_d"] = "n1_900(l=55)"
        FALLBACK_TOKEN_MAP["m3_surface_lowest_l"] = "n1_0"
        FALLBACK_TOKEN_MAP["m3_surface_container_lowest_d"] = "n1_900(l=55)"
        FALLBACK_TOKEN_MAP["m3_surface_container_lowest_l"] = "n1_0"
        FALLBACK_TOKEN_MAP["m3_surface_low_d"] = "n1_900"
        FALLBACK_TOKEN_MAP["m3_surface_low_l"] = "n1_10"
        FALLBACK_TOKEN_MAP["m3_surface_container_low_d"] = "n1_900"
        FALLBACK_TOKEN_MAP["m3_surface_container_low_l"] = "n1_10"
        FALLBACK_TOKEN_MAP["m3_surface_container_d"] = "n1_800(l=70)"
        FALLBACK_TOKEN_MAP["m3_surface_container_l"] = "n1_50"
        FALLBACK_TOKEN_MAP["m3_surface_high_d"] = "n1_800"
        FALLBACK_TOKEN_MAP["m3_surface_high_l"] = "n1_50(l=96)"
        FALLBACK_TOKEN_MAP["m3_surface_container_high_d"] = "n1_800"
        FALLBACK_TOKEN_MAP["m3_surface_container_high_l"] = "n1_50(l=96)"
        FALLBACK_TOKEN_MAP["m3_surface_highest_d"] = "n2_800"
        FALLBACK_TOKEN_MAP["m3_surface_highest_l"] = "n1_100"
        FALLBACK_TOKEN_MAP["m3_surface_container_highest_d"] = "n2_800"
        FALLBACK_TOKEN_MAP["m3_surface_container_highest_l"] = "n1_100"
        FALLBACK_TOKEN_MAP["m3_surface_variant_d"] = "n2_700"
        FALLBACK_TOKEN_MAP["m3_surface_variant_l"] = "n2_100"
        FALLBACK_TOKEN_MAP["m3_on_surface_d"] = "n1_50"
        FALLBACK_TOKEN_MAP["m3_on_surface_l"] = "n1_900"
        FALLBACK_TOKEN_MAP["m3_on_surface_variant_d"] = "n2_300"
        FALLBACK_TOKEN_MAP["m3_on_surface_variant_l"] = "n2_700"

        // Outlines
        FALLBACK_TOKEN_MAP["m3_outline_d"] = "n2_400"
        FALLBACK_TOKEN_MAP["m3_outline_l"] = "n2_500"
        FALLBACK_TOKEN_MAP["m3_outline_variant_d"] = "n2_700"
        FALLBACK_TOKEN_MAP["m3_outline_variant_l"] = "n2_200"

        // Error
        FALLBACK_TOKEN_MAP["m3_error_d"] = "mRed200"
        FALLBACK_TOKEN_MAP["m3_error_l"] = "mRed500"
        FALLBACK_TOKEN_MAP["m3_on_error_d"] = "mRed800"
        FALLBACK_TOKEN_MAP["m3_on_error_l"] = "mWhite"
        FALLBACK_TOKEN_MAP["m3_error_container_d"] = "mRed800"
        FALLBACK_TOKEN_MAP["m3_error_container_l"] = "mRed200"
        FALLBACK_TOKEN_MAP["m3_on_error_container_d"] = "mRed200"
        FALLBACK_TOKEN_MAP["m3_on_error_container_l"] = "mRed800"

        // Controls & Palette Key Colors
        FALLBACK_TOKEN_MAP["m3_control_activated_d"] = "a1_200"
        FALLBACK_TOKEN_MAP["m3_control_activated_l"] = "a1_600"
        FALLBACK_TOKEN_MAP["m3_control_normal_d"] = "n2_300"
        FALLBACK_TOKEN_MAP["m3_control_normal_l"] = "n2_700"
        FALLBACK_TOKEN_MAP["m3_control_highlight_d"] = "n1_50(a=20)"
        FALLBACK_TOKEN_MAP["m3_control_highlight_l"] = "n1_900(a=12)"
        FALLBACK_TOKEN_MAP["m3_key_primary_d"] = "a1_500"
        FALLBACK_TOKEN_MAP["m3_key_primary_l"] = "a1_500"
        FALLBACK_TOKEN_MAP["m3_key_secondary_d"] = "a2_500"
        FALLBACK_TOKEN_MAP["m3_key_secondary_l"] = "a2_500"
        FALLBACK_TOKEN_MAP["m3_key_tertiary_d"] = "a3_500"
        FALLBACK_TOKEN_MAP["m3_key_tertiary_l"] = "a3_500"
        FALLBACK_TOKEN_MAP["m3_key_neutral_d"] = "n1_500"
        FALLBACK_TOKEN_MAP["m3_key_neutral_l"] = "n1_500"
        FALLBACK_TOKEN_MAP["m3_key_neutral_variant_d"] = "n2_500"
        FALLBACK_TOKEN_MAP["m3_key_neutral_variant_l"] = "n2_500"
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun initErrorPaletteColors() {
        COLOR_MAP["e_0"] = android.R.color.system_error_0
        COLOR_MAP["e_10"] = android.R.color.system_error_10
        COLOR_MAP["e_50"] = android.R.color.system_error_50
        COLOR_MAP["e_100"] = android.R.color.system_error_100
        COLOR_MAP["e_200"] = android.R.color.system_error_200
        COLOR_MAP["e_300"] = android.R.color.system_error_300
        COLOR_MAP["e_400"] = android.R.color.system_error_400
        COLOR_MAP["e_500"] = android.R.color.system_error_500
        COLOR_MAP["e_600"] = android.R.color.system_error_600
        COLOR_MAP["e_700"] = android.R.color.system_error_700
        COLOR_MAP["e_800"] = android.R.color.system_error_800
        COLOR_MAP["e_900"] = android.R.color.system_error_900
        COLOR_MAP["e_1000"] = android.R.color.system_error_1000
    }

    private fun initErrorFallbackTokens() {
        FALLBACK_TOKEN_MAP["e_0"] = "mWhite"
        FALLBACK_TOKEN_MAP["e_10"] = "mRed200"
        FALLBACK_TOKEN_MAP["e_50"] = "mRed200"
        FALLBACK_TOKEN_MAP["e_100"] = "mRed200"
        FALLBACK_TOKEN_MAP["e_200"] = "mRed200"
        FALLBACK_TOKEN_MAP["e_300"] = "mRed200"
        FALLBACK_TOKEN_MAP["e_400"] = "mRed500"
        FALLBACK_TOKEN_MAP["e_500"] = "mRed500"
        FALLBACK_TOKEN_MAP["e_600"] = "mRed500"
        FALLBACK_TOKEN_MAP["e_700"] = "mRed800"
        FALLBACK_TOKEN_MAP["e_800"] = "mRed800"
        FALLBACK_TOKEN_MAP["e_900"] = "mRed800"
        FALLBACK_TOKEN_MAP["e_1000"] = "mBlack"
    }
}
