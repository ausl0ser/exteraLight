/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.chipfolders

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.NotificationCenter

data class ChipFoldersState(
    val enabled: Boolean = true,
    val style: Int = ChipFoldersConfig.STYLE_FILLED,
    val shape: Int = ChipFoldersConfig.SHAPE_EXPRESSIVE,
    val size: Int = ChipFoldersConfig.SIZE_DEFAULT,
    val spacing: Int = ChipFoldersConfig.SPACING_DEFAULT,
    val radiusActive: Int = 20,
    val radiusOuter: Int = 20,
    val radiusInner: Int = 8,
    val radiusAltActive: Int = 20,
    val radiusAltOuter: Int = 20,
    val radiusCustomActive: Int = 11,
    val radiusInactive: Int = 20,
    val md3Colors: Boolean = true,
    val colorChipActive: Int = 0,
    val colorChipInactive: Int = 0,
    val colorTextActive: Int = 0,
    val colorTextInactive: Int = 0,
    val anim: Int = ChipFoldersConfig.ANIM_NONE,
    val animSpeed: Int = 100,
    val customHeight: Int = 48,
    val customSpacing: Int = 6,
    val barBottomPadding: Int = 0,
    val listTopPadding: Int = 5,
    val scrollDivider: Boolean = true,
)

object ChipFoldersConfig {
    private const val PREFS_NAME = "exteralight_chip_folders"

    const val STYLE_FILLED = 0
    const val STYLE_OUTLINED = 1
    const val STYLE_GHOST = 2

    const val SHAPE_CAPSULE = 0
    const val SHAPE_ROUNDED = 1
    const val SHAPE_SOFT = 2
    const val SHAPE_SQUARE = 3
    const val SHAPE_DYNAMIC = 4
    const val SHAPE_EXPRESSIVE = 5
    const val SHAPE_ALTERNATIVE = 6
    const val SHAPE_CUSTOM = 7

    const val SIZE_COMPACT = 0
    const val SIZE_DEFAULT = 1
    const val SIZE_LARGE = 2
    const val SIZE_CUSTOM = 3

    const val SPACING_TIGHT = 0
    const val SPACING_DEFAULT = 1
    const val SPACING_WIDE = 2
    const val SPACING_CUSTOM = 3

    const val ANIM_NONE = 0
    const val ANIM_JELLY = 1
    const val ANIM_SQUEEZE = 2
    const val ANIM_PRESS = 3
    const val ANIM_SPRING = 4

    const val EDGE_PADDING_DP = 12f
    @JvmField
    val SPACINGS = floatArrayOf(2f, 6f, 12f)

    data class SizePreset(
        val scale: Float,
        val height: Int,
        val textPadding: Float,
    )

    private val PRESET_COMPACT = SizePreset(0.92f, 44, 25f)
    private val PRESET_DEFAULT = SizePreset(1.0f, 48, 26f)
    private val PRESET_LARGE = SizePreset(1.08f, 52, 30f)

    private val stateLock = Any()

    private val prefs: SharedPreferences by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
            preloadFromPrefs(it)
        }
    }

    @Volatile
    private var loaded = false

    @Volatile
    private var snapshot: ChipFoldersState = ChipFoldersState()

    private fun ensureLoaded() {
        if (!loaded) {
            prefs
        }
    }

    @JvmStatic
    fun warmUp() {
        ensureLoaded()
    }

    @JvmStatic
    fun getState(): ChipFoldersState {
        ensureLoaded()
        return snapshot
    }

    private fun preloadFromPrefs(p: SharedPreferences) {
        synchronized(stateLock) {
            snapshot = ChipFoldersState(
                enabled = p.getBoolean("enabled", true),
                style = p.getInt("style", STYLE_FILLED).coerceIn(STYLE_FILLED, STYLE_GHOST),
                shape = p.getInt("shape", SHAPE_EXPRESSIVE).coerceIn(SHAPE_CAPSULE, SHAPE_CUSTOM),
                size = p.getInt("size", SIZE_DEFAULT).coerceIn(SIZE_COMPACT, SIZE_CUSTOM),
                spacing = p.getInt("spacing", SPACING_DEFAULT).coerceIn(SPACING_TIGHT, SPACING_CUSTOM),
                radiusActive = p.getInt("radius_active", 20).coerceIn(0, 24),
                radiusOuter = p.getInt("radius_outer", 20).coerceIn(0, 24),
                radiusInner = p.getInt("radius_inner", 8).coerceIn(0, 24),
                radiusAltActive = p.getInt("radius_alt_active", 20).coerceIn(0, 24),
                radiusAltOuter = p.getInt("radius_alt_outer", 20).coerceIn(0, 24),
                radiusCustomActive = p.getInt("radius_custom_active", 11).coerceIn(0, 24),
                radiusInactive = p.getInt("radius_inactive", 20).coerceIn(0, 24),
                md3Colors = p.getBoolean("md3_colors", true),
                colorChipActive = p.getInt("color_chip_active", 0),
                colorChipInactive = p.getInt("color_chip_inactive", 0),
                colorTextActive = p.getInt("color_text_active", 0),
                colorTextInactive = p.getInt("color_text_inactive", 0),
                anim = p.getInt("anim", ANIM_NONE).coerceIn(ANIM_NONE, ANIM_SPRING),
                animSpeed = p.getInt("anim_speed", 100).coerceIn(50, 200),
                customHeight = p.getInt("custom_height", 48).coerceIn(36, 64),
                customSpacing = p.getInt("custom_spacing", 6).coerceIn(0, 24),
                barBottomPadding = p.getInt("bar_bottom_padding", 0).coerceIn(0, 24),
                listTopPadding = p.getInt("list_top_padding", 5).coerceIn(0, 24),
                scrollDivider = p.getBoolean("scroll_divider", true),
            )
            loaded = true
        }
    }

    private inline fun updateState(
        crossinline transform: (ChipFoldersState) -> ChipFoldersState,
        crossinline persist: (SharedPreferences.Editor, ChipFoldersState) -> Unit,
    ) {
        ensureLoaded()
        val updated: ChipFoldersState
        synchronized(stateLock) {
            val prev = snapshot
            val next = transform(prev)
            if (next == prev) return
            snapshot = next
            updated = next
        }
        prefs.edit().also { persist(it, updated) }.apply()
        notifyChanged()
    }

    @JvmStatic
    var enabled: Boolean
        get() = getState().enabled
        set(value) = updateState({ it.copy(enabled = value) }, { e, s -> e.putBoolean("enabled", s.enabled) })

    @JvmStatic
    var style: Int
        get() = getState().style
        set(value) = updateState(
            { it.copy(style = value.coerceIn(STYLE_FILLED, STYLE_GHOST)) },
            { e, s -> e.putInt("style", s.style) },
        )

    @JvmStatic
    var shape: Int
        get() = getState().shape
        set(value) = updateState(
            { it.copy(shape = value.coerceIn(SHAPE_CAPSULE, SHAPE_CUSTOM)) },
            { e, s -> e.putInt("shape", s.shape) },
        )

    @JvmStatic
    var size: Int
        get() = getState().size
        set(value) = updateState(
            { it.copy(size = value.coerceIn(SIZE_COMPACT, SIZE_CUSTOM)) },
            { e, s -> e.putInt("size", s.size) },
        )

    @JvmStatic
    var spacing: Int
        get() = getState().spacing
        set(value) = updateState(
            { it.copy(spacing = value.coerceIn(SPACING_TIGHT, SPACING_CUSTOM)) },
            { e, s -> e.putInt("spacing", s.spacing) },
        )

    @JvmStatic
    var radiusActive: Int
        get() = getState().radiusActive
        set(value) = updateState(
            { it.copy(radiusActive = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("radius_active", s.radiusActive) },
        )

    @JvmStatic
    var radiusOuter: Int
        get() = getState().radiusOuter
        set(value) = updateState(
            { it.copy(radiusOuter = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("radius_outer", s.radiusOuter) },
        )

    @JvmStatic
    var radiusInner: Int
        get() = getState().radiusInner
        set(value) = updateState(
            { it.copy(radiusInner = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("radius_inner", s.radiusInner) },
        )

    @JvmStatic
    var radiusAltActive: Int
        get() = getState().radiusAltActive
        set(value) = updateState(
            { it.copy(radiusAltActive = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("radius_alt_active", s.radiusAltActive) },
        )

    @JvmStatic
    var radiusAltOuter: Int
        get() = getState().radiusAltOuter
        set(value) = updateState(
            { it.copy(radiusAltOuter = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("radius_alt_outer", s.radiusAltOuter) },
        )

    @JvmStatic
    var radiusCustomActive: Int
        get() = getState().radiusCustomActive
        set(value) = updateState(
            { it.copy(radiusCustomActive = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("radius_custom_active", s.radiusCustomActive) },
        )

    @JvmStatic
    var radiusInactive: Int
        get() = getState().radiusInactive
        set(value) = updateState(
            { it.copy(radiusInactive = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("radius_inactive", s.radiusInactive) },
        )

    @JvmStatic
    var md3Colors: Boolean
        get() = getState().md3Colors
        set(value) = updateState(
            { it.copy(md3Colors = value) },
            { e, s -> e.putBoolean("md3_colors", s.md3Colors) },
        )

    @JvmStatic
    var colorChipActive: Int
        get() = getState().colorChipActive
        set(value) = updateState(
            { it.copy(colorChipActive = value) },
            { e, s -> e.putInt("color_chip_active", s.colorChipActive) },
        )

    @JvmStatic
    var colorChipInactive: Int
        get() = getState().colorChipInactive
        set(value) = updateState(
            { it.copy(colorChipInactive = value) },
            { e, s -> e.putInt("color_chip_inactive", s.colorChipInactive) },
        )

    @JvmStatic
    var colorTextActive: Int
        get() = getState().colorTextActive
        set(value) = updateState(
            { it.copy(colorTextActive = value) },
            { e, s -> e.putInt("color_text_active", s.colorTextActive) },
        )

    @JvmStatic
    var colorTextInactive: Int
        get() = getState().colorTextInactive
        set(value) = updateState(
            { it.copy(colorTextInactive = value) },
            { e, s -> e.putInt("color_text_inactive", s.colorTextInactive) },
        )

    @JvmStatic
    var anim: Int
        get() = getState().anim
        set(value) = updateState(
            { it.copy(anim = value.coerceIn(ANIM_NONE, ANIM_SPRING)) },
            { e, s -> e.putInt("anim", s.anim) },
        )

    @JvmStatic
    var animSpeed: Int
        get() = getState().animSpeed
        set(value) = updateState(
            { it.copy(animSpeed = value.coerceIn(50, 200)) },
            { e, s -> e.putInt("anim_speed", s.animSpeed) },
        )

    @JvmStatic
    var customHeight: Int
        get() = getState().customHeight
        set(value) = updateState(
            { it.copy(customHeight = value.coerceIn(36, 64)) },
            { e, s -> e.putInt("custom_height", s.customHeight) },
        )

    @JvmStatic
    var customSpacing: Int
        get() = getState().customSpacing
        set(value) = updateState(
            { it.copy(customSpacing = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("custom_spacing", s.customSpacing) },
        )

    @JvmStatic
    var barBottomPadding: Int
        get() = getState().barBottomPadding
        set(value) = updateState(
            { it.copy(barBottomPadding = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("bar_bottom_padding", s.barBottomPadding) },
        )

    @JvmStatic
    var listTopPadding: Int
        get() = getState().listTopPadding
        set(value) = updateState(
            { it.copy(listTopPadding = value.coerceIn(0, 24)) },
            { e, s -> e.putInt("list_top_padding", s.listTopPadding) },
        )

    @JvmStatic
    var scrollDivider: Boolean
        get() = getState().scrollDivider
        set(value) = updateState(
            { it.copy(scrollDivider = value) },
            { e, s -> e.putBoolean("scroll_divider", s.scrollDivider) },
        )

    @JvmStatic
    fun preset(): SizePreset {
        val s = getState()
        return when (s.size) {
            SIZE_COMPACT -> PRESET_COMPACT
            SIZE_LARGE -> PRESET_LARGE
            SIZE_CUSTOM -> SizePreset(1.0f, s.customHeight.coerceIn(36, 64), 26f)
            else -> PRESET_DEFAULT
        }
    }

    @JvmStatic
    fun spacingDp(): Float {
        val s = getState()
        return when (s.spacing) {
            SPACING_TIGHT -> SPACINGS[0]
            SPACING_WIDE -> SPACINGS[2]
            SPACING_CUSTOM -> s.customSpacing.coerceIn(0, 24).toFloat()
            else -> SPACINGS[1]
        }
    }

    @JvmStatic
    fun chipHeightPx(): Int {
        return AndroidUtilities.dp((preset().height - 12).coerceAtLeast(18).toFloat())
    }

    @JvmStatic
    fun totalBarHeightDp(): Int {
        val s = getState()
        return preset().height + s.barBottomPadding.coerceIn(0, 24)
    }

    @JvmStatic
    fun styleLabel(value: Int = style): String = when (value) {
        STYLE_OUTLINED -> "Контур"
        STYLE_GHOST -> "Призрачный"
        else -> "Заливка"
    }

    @JvmStatic
    fun shapeLabel(value: Int = shape): String = when (value) {
        SHAPE_CAPSULE -> "Капсула"
        SHAPE_ROUNDED -> "Скруглённая"
        SHAPE_SOFT -> "Мягкая"
        SHAPE_SQUARE -> "Квадратная"
        SHAPE_DYNAMIC -> "Динамическая"
        SHAPE_EXPRESSIVE -> "Экспрессивная"
        SHAPE_ALTERNATIVE -> "Альтернативная"
        SHAPE_CUSTOM -> "Своя"
        else -> "Экспрессивная"
    }

    @JvmStatic
    fun sizeLabel(value: Int = size): String = when (value) {
        SIZE_COMPACT -> "Компактный"
        SIZE_LARGE -> "Крупный"
        SIZE_CUSTOM -> "Свой"
        else -> "Обычный"
    }

    @JvmStatic
    fun spacingLabel(value: Int = spacing): String = when (value) {
        SPACING_TIGHT -> "Плотно"
        SPACING_WIDE -> "Свободно"
        SPACING_CUSTOM -> "Свои"
        else -> "Обычно"
    }

    @JvmStatic
    fun animLabel(value: Int = anim): String = when (value) {
        ANIM_JELLY -> "Желе"
        ANIM_SQUEEZE -> "Сжатие"
        ANIM_PRESS -> "Прожатие"
        ANIM_SPRING -> "Пружина"
        else -> "Нет"
    }

    fun exportToJson(): JSONObject {
        val s = getState()
        return JSONObject().apply {
            put("enabled", s.enabled)
            put("style", s.style)
            put("shape", s.shape)
            put("size", s.size)
            put("spacing", s.spacing)
            put("radiusActive", s.radiusActive)
            put("radiusOuter", s.radiusOuter)
            put("radiusInner", s.radiusInner)
            put("radiusAltActive", s.radiusAltActive)
            put("radiusAltOuter", s.radiusAltOuter)
            put("radiusCustomActive", s.radiusCustomActive)
            put("radiusInactive", s.radiusInactive)
            put("md3Colors", s.md3Colors)
            put("colorChipActive", s.colorChipActive)
            put("colorChipInactive", s.colorChipInactive)
            put("colorTextActive", s.colorTextActive)
            put("colorTextInactive", s.colorTextInactive)
            put("anim", s.anim)
            put("animSpeed", s.animSpeed)
            put("customHeight", s.customHeight)
            put("customSpacing", s.customSpacing)
            put("barBottomPadding", s.barBottomPadding)
            put("listTopPadding", s.listTopPadding)
            put("scrollDivider", s.scrollDivider)
        }
    }

    fun importFromJson(obj: JSONObject?) {
        if (obj == null) return
        ensureLoaded()
        val next = ChipFoldersState(
            enabled = obj.optBoolean("enabled", true),
            style = obj.optInt("style", STYLE_FILLED).coerceIn(STYLE_FILLED, STYLE_GHOST),
            shape = obj.optInt("shape", SHAPE_EXPRESSIVE).coerceIn(SHAPE_CAPSULE, SHAPE_CUSTOM),
            size = obj.optInt("size", SIZE_DEFAULT).coerceIn(SIZE_COMPACT, SIZE_CUSTOM),
            spacing = obj.optInt("spacing", SPACING_DEFAULT).coerceIn(SPACING_TIGHT, SPACING_CUSTOM),
            radiusActive = obj.optInt("radiusActive", 20).coerceIn(0, 24),
            radiusOuter = obj.optInt("radiusOuter", 20).coerceIn(0, 24),
            radiusInner = obj.optInt("radiusInner", 8).coerceIn(0, 24),
            radiusAltActive = obj.optInt("radiusAltActive", 20).coerceIn(0, 24),
            radiusAltOuter = obj.optInt("radiusAltOuter", 20).coerceIn(0, 24),
            radiusCustomActive = obj.optInt("radiusCustomActive", 11).coerceIn(0, 24),
            radiusInactive = obj.optInt("radiusInactive", 20).coerceIn(0, 24),
            md3Colors = obj.optBoolean("md3Colors", true),
            colorChipActive = obj.optInt("colorChipActive", 0),
            colorChipInactive = obj.optInt("colorChipInactive", 0),
            colorTextActive = obj.optInt("colorTextActive", 0),
            colorTextInactive = obj.optInt("colorTextInactive", 0),
            anim = obj.optInt("anim", ANIM_NONE).coerceIn(ANIM_NONE, ANIM_SPRING),
            animSpeed = obj.optInt("animSpeed", 100).coerceIn(50, 200),
            customHeight = obj.optInt("customHeight", 48).coerceIn(36, 64),
            customSpacing = obj.optInt("customSpacing", 6).coerceIn(0, 24),
            barBottomPadding = obj.optInt("barBottomPadding", 0).coerceIn(0, 24),
            listTopPadding = obj.optInt("listTopPadding", 5).coerceIn(0, 24),
            scrollDivider = obj.optBoolean("scrollDivider", true),
        )
        synchronized(stateLock) {
            snapshot = next
        }
        persistAll(next)
        notifyChanged()
    }

    @JvmStatic
    fun resetDefaults() {
        ensureLoaded()
        val defaults = ChipFoldersState()
        synchronized(stateLock) {
            snapshot = defaults
        }
        persistAll(defaults)
        notifyChanged()
    }

    private fun persistAll(s: ChipFoldersState) {
        prefs.edit()
            .putBoolean("enabled", s.enabled)
            .putInt("style", s.style)
            .putInt("shape", s.shape)
            .putInt("size", s.size)
            .putInt("spacing", s.spacing)
            .putInt("radius_active", s.radiusActive)
            .putInt("radius_outer", s.radiusOuter)
            .putInt("radius_inner", s.radiusInner)
            .putInt("radius_alt_active", s.radiusAltActive)
            .putInt("radius_alt_outer", s.radiusAltOuter)
            .putInt("radius_custom_active", s.radiusCustomActive)
            .putInt("radius_inactive", s.radiusInactive)
            .putBoolean("md3_colors", s.md3Colors)
            .putInt("color_chip_active", s.colorChipActive)
            .putInt("color_chip_inactive", s.colorChipInactive)
            .putInt("color_text_active", s.colorTextActive)
            .putInt("color_text_inactive", s.colorTextInactive)
            .putInt("anim", s.anim)
            .putInt("anim_speed", s.animSpeed)
            .putInt("custom_height", s.customHeight)
            .putInt("custom_spacing", s.customSpacing)
            .putInt("bar_bottom_padding", s.barBottomPadding)
            .putInt("list_top_padding", s.listTopPadding)
            .putBoolean("scroll_divider", s.scrollDivider)
            .apply()
    }

    @JvmStatic
    fun notifyChanged() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            NotificationCenter.getGlobalInstance().postNotificationName(ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
        } else {
            AndroidUtilities.runOnUIThread {
                NotificationCenter.getGlobalInstance().postNotificationName(ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            }
        }
    }
}
