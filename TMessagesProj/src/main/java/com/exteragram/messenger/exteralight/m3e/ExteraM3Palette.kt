/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.m3e

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Build
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import com.exteragram.messenger.utils.ui.MonetUtils
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.SchemeTonalSpot
import org.telegram.ui.ActionBar.Theme

/**
 * Lightweight, zero-Compose-runtime resolver for Material 3 Expressive color roles
 * used from Java/View components (AlertDialog, BottomSheet, ActionBarPopupWindow,
 * Switch, CheckBoxSquare, RadioButton, RecyclerListView, SectionsScrollView).
 *
 * Keeps a single volatile O(1) snapshot keyed by the raw theme inputs so steady-state
 * calls inside onDraw() perform zero allocations.
 */
@SuppressLint("RestrictedApi")
object ExteraM3Palette {

    private const val AMOLED_LOW_FALLBACK = 0xFF09090B.toInt()
    private const val AMOLED_CARD_FALLBACK = 0xFF0E0E11.toInt()
    private const val AMOLED_BLOCK_FALLBACK = 0xFF161619.toInt()
    private const val AMOLED_HIGH_FALLBACK = 0xFF1E1E22.toInt()
    private const val AMOLED_STROKE_FALLBACK = 0xFF2A2A30.toInt()
    private const val DRAG_HANDLE_ALPHA = 102 // ~40%

    private class CachedPalette(
        val isDark: Boolean,
        val isAmoled: Boolean,
        val isMonet: Boolean,
        val seedAccent: Int,
        val windowBg: Int,
        val windowGray: Int,
        val rawAccent: Int,
        val themeDarkFlag: Boolean,
        val surfaceContainerLowest: Int,
        val surfaceContainerLow: Int,
        val surfaceContainer: Int,
        val surfaceContainerHigh: Int,
        val surfaceContainerHighest: Int,
        val primary: Int,
        val onPrimary: Int,
        val primaryContainer: Int,
        val onPrimaryContainer: Int,
        val secondaryContainer: Int,
        val onSecondaryContainer: Int,
        val outline: Int,
        val outlineVariant: Int,
        val dragHandleColor: Int,
        val error: Int,
        val errorContainer: Int,
        val onErrorContainer: Int,
    ) {
        fun matches(
            themeDarkFlag: Boolean,
            isMonet: Boolean,
            rawAccent: Int,
            windowBg: Int,
            windowGray: Int,
        ): Boolean =
            this.themeDarkFlag == themeDarkFlag &&
                this.isMonet == isMonet &&
                this.rawAccent == rawAccent &&
                this.windowBg == windowBg &&
                this.windowGray == windowGray
    }

    @Volatile
    private var cacheSlots: Array<CachedPalette?> = arrayOfNulls(4)

    @Volatile
    private var nextSlot: Int = 0

    @JvmStatic
    fun invalidate() {
        cacheSlots = arrayOfNulls(4)
        nextSlot = 0
    }

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun surfaceContainerLowest(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).surfaceContainerLowest

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun surfaceContainerLow(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).surfaceContainerLow

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun surfaceContainer(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).surfaceContainer

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun surfaceContainerHigh(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).surfaceContainerHigh

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun surfaceContainerHighest(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).surfaceContainerHighest

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun primary(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).primary

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun onPrimary(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).onPrimary

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun primaryContainer(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).primaryContainer

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun onPrimaryContainer(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).onPrimaryContainer

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun secondaryContainer(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).secondaryContainer

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun onSecondaryContainer(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).onSecondaryContainer

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun outline(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).outline

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun outlineVariant(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).outlineVariant

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun dragHandleColor(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).dragHandleColor

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun error(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).error

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun errorContainer(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).errorContainer

    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun onErrorContainer(resourcesProvider: Theme.ResourcesProvider? = null): Int =
        resolve(resourcesProvider).onErrorContainer

    private fun resolve(resourcesProvider: Theme.ResourcesProvider?): CachedPalette {
        val windowBg = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)
        val windowGray = Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider)
        val rawAccent = resolveRawAccent(resourcesProvider)
        val themeDarkFlag = Theme.isCurrentThemeDark()
        val isMonet = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (Theme.isCurrentThemeMonet() || Theme.isCurrentAccentMonet())

        val slots = cacheSlots
        for (i in slots.indices) {
            val slot = slots[i]
            if (slot != null && slot.matches(themeDarkFlag, isMonet, rawAccent, windowBg, windowGray)) {
                return slot
            }
        }

        val isDark = if (windowBg != 0) {
            Hct.fromInt(ColorUtils.setAlphaComponent(windowBg, 255)).tone < 50.0
        } else {
            themeDarkFlag
        }
        val isAmoled = computeIsAmoled(isDark, windowBg, windowGray)
        val seedAccent = resolveSeedAccent(rawAccent, isDark, isMonet)
        val tonal = SchemeTonalSpot(Hct.fromInt(seedAccent), isDark, 0.0)
        val suffix = if (isDark) "d" else "l"

        val primary = pickColor(isMonet, "m3_primary_$suffix", tonal.primary)
        val onPrimary = pickColor(isMonet, "m3_on_primary_$suffix", tonal.onPrimary)
        val primaryContainer = pickColor(isMonet, "m3_primary_container_$suffix", tonal.primaryContainer)
        val onPrimaryContainer = pickColor(isMonet, "m3_on_primary_container_$suffix", tonal.onPrimaryContainer)
        val secondaryContainer = pickColor(isMonet, "m3_secondary_container_$suffix", tonal.secondaryContainer)
        val onSecondaryContainer = pickColor(isMonet, "m3_on_secondary_container_$suffix", tonal.onSecondaryContainer)
        val outline = pickColor(isMonet, "m3_outline_$suffix", tonal.outline)
        val error = pickColor(isMonet, "m3_error_$suffix", tonal.error)
        val errorContainer = pickColor(isMonet, "m3_error_container_$suffix", tonal.errorContainer)
        val onErrorContainer = pickColor(isMonet, "m3_on_error_container_$suffix", tonal.onErrorContainer)

        val surfaceContainerLowest: Int
        val surfaceContainerLow: Int
        val surfaceContainer: Int
        val surfaceContainerHigh: Int
        val surfaceContainerHighest: Int
        val outlineVariant: Int

        if (isAmoled) {
            surfaceContainerLowest = Color.BLACK
            surfaceContainerLow = pickColor(isMonet, "m3_amoled_low", AMOLED_LOW_FALLBACK)
            surfaceContainer = pickColor(isMonet, "m3_amoled_card", AMOLED_CARD_FALLBACK)
            surfaceContainerHigh = pickColor(isMonet, "m3_amoled_block", AMOLED_BLOCK_FALLBACK)
            surfaceContainerHighest = pickColor(isMonet, "m3_amoled_high", AMOLED_HIGH_FALLBACK)
            outlineVariant = pickColor(isMonet, "m3_amoled_stroke", AMOLED_STROKE_FALLBACK)
        } else {
            surfaceContainerLowest = pickColor(isMonet, "m3_surface_container_lowest_$suffix", tonal.surfaceContainerLowest)
            surfaceContainerLow = pickColor(isMonet, "m3_surface_container_low_$suffix", tonal.surfaceContainerLow)
            surfaceContainer = pickColor(isMonet, "m3_surface_container_$suffix", tonal.surfaceContainer)
            surfaceContainerHigh = pickColor(isMonet, "m3_surface_container_high_$suffix", tonal.surfaceContainerHigh)
            surfaceContainerHighest = pickColor(isMonet, "m3_surface_container_highest_$suffix", tonal.surfaceContainerHighest)
            outlineVariant = pickColor(isMonet, "m3_outline_variant_$suffix", tonal.outlineVariant)
        }

        val dragHandleColor = ColorUtils.setAlphaComponent(outlineVariant, DRAG_HANDLE_ALPHA)

        val rebuilt = CachedPalette(
            isDark = isDark,
            isAmoled = isAmoled,
            isMonet = isMonet,
            seedAccent = seedAccent,
            windowBg = windowBg,
            windowGray = windowGray,
            rawAccent = rawAccent,
            themeDarkFlag = themeDarkFlag,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            outline = outline,
            outlineVariant = outlineVariant,
            dragHandleColor = dragHandleColor,
            error = error,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
        )
        val updated = slots.copyOf()
        val idx = nextSlot and 3
        updated[idx] = rebuilt
        nextSlot = (idx + 1) and 3
        cacheSlots = updated
        return rebuilt
    }

    private fun resolveRawAccent(resourcesProvider: Theme.ResourcesProvider?): Int {
        val primary = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider)
        if (primary != 0) return primary
        return Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)
    }

    private fun resolveSeedAccent(rawAccent: Int, isDark: Boolean, isMonet: Boolean): Int {
        if (isMonet) {
            val activeTheme = Theme.getActiveTheme()
            val custom = activeTheme?.let { MonetUtils.getCustomPalette(it.getKey()) }
            val customAccent = custom?.let { MonetUtils.getColor(it.accentToken) } ?: 0
            if (customAccent != 0) return ColorUtils.setAlphaComponent(customAccent, 255)
        }
        if (rawAccent != 0) return ColorUtils.setAlphaComponent(rawAccent, 255)
        if (isMonet && MonetUtils.isSupported()) {
            val sys = MonetUtils.getSystemAccentColor(0, isDark)
            if (sys != 0) return ColorUtils.setAlphaComponent(sys, 255)
        }
        return Hct.from(215.0, 48.0, if (isDark) 75.0 else 42.0).toInt()
    }

    private fun computeIsAmoled(isDark: Boolean, windowBg: Int, windowGray: Int): Boolean {
        if (!isDark) return false
        if (windowBg != 0 && Hct.fromInt(ColorUtils.setAlphaComponent(windowBg, 255)).tone <= 3.5) {
            return true
        }
        if (windowGray != 0 && Hct.fromInt(ColorUtils.setAlphaComponent(windowGray, 255)).tone <= 3.5) {
            return true
        }
        return false
    }

    @ColorInt
    private fun pickColor(useMonet: Boolean, monetToken: String, @ColorInt fallback: Int): Int {
        if (useMonet) {
            val monetColor = MonetUtils.getColor(monetToken)
            if (Color.alpha(monetColor) != 0) return monetColor
        }
        return fallback
    }
}
