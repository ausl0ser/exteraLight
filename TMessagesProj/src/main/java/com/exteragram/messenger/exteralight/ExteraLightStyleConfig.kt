package com.exteragram.messenger.exteralight

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.NotificationCenter

object ExteraLightStyleConfig {
    private const val PREFS_NAME = "exteralight_style"
    const val NOTIFICATION_STYLE_CHANGED = 900201

    const val FAB_MODE_AUTO = 0
    const val FAB_MODE_SQUIRCLE = 1
    const val FAB_MODE_COOKIE = 2
    const val FAB_MODE_BURST = 3
    const val FAB_MODE_CLOVER = 4
    const val FAB_MODE_FLOWER = 5
    const val FAB_MODE_COOKIE_4 = 6
    const val FAB_MODE_COOKIE_6 = 7
    const val FAB_MODE_COOKIE_7 = 8
    const val FAB_MODE_COOKIE_12 = 9
    const val FAB_MODE_CLOVER_8 = 10
    const val FAB_MODE_SUNNY = 11
    const val FAB_MODE_PUFFY_DIAMOND = 12
    const val FAB_MODE_GEM = 13
    const val FAB_MODE_HEART = 14
    const val FAB_MODE_MAX = FAB_MODE_HEART

    const val AVATAR_SHAPE_DEFAULT = 0
    const val AVATAR_SHAPE_SQUIRCLE = 1
    const val AVATAR_SHAPE_COOKIE = 2
    const val AVATAR_SHAPE_BURST = 3
    const val AVATAR_SHAPE_CLOVER = 4
    const val AVATAR_SHAPE_FLOWER = 5
    const val AVATAR_SHAPE_COOKIE_4 = 6
    const val AVATAR_SHAPE_COOKIE_6 = 7
    const val AVATAR_SHAPE_COOKIE_7 = 8
    const val AVATAR_SHAPE_COOKIE_12 = 9
    const val AVATAR_SHAPE_CLOVER_8 = 10
    const val AVATAR_SHAPE_SUNNY = 11
    const val AVATAR_SHAPE_VERY_SUNNY = 12
    const val AVATAR_SHAPE_PUFFY_DIAMOND = 13
    const val AVATAR_SHAPE_PIXEL_CIRCLE = 14
    const val AVATAR_SHAPE_DIAMOND = 15
    const val AVATAR_SHAPE_GEM = 16
    const val AVATAR_SHAPE_PENTAGON = 17
    const val AVATAR_SHAPE_SLANTED_SQUARE = 18
    const val AVATAR_SHAPE_ARCH = 19
    const val AVATAR_SHAPE_GHOSTISH = 20
    const val AVATAR_SHAPE_HEART = 21
    const val AVATAR_SHAPE_MAX = AVATAR_SHAPE_HEART

    const val EMOJI_COLUMNS_MIN = 4
    const val EMOJI_COLUMNS_MAX = 12
    const val STICKERS_COLUMNS_MIN = 3
    const val STICKERS_COLUMNS_MAX = 8

    const val DOC_MONO_AUTO = 0
    const val DOC_MONO_ALWAYS = 1
    const val DOC_MONO_NEVER = 2
    const val DOC_FONT_SIZE_MIN = 10f
    const val DOC_FONT_SIZE_MAX = 24f

    private val prefs: SharedPreferences by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
            preloadFromPrefs(it)
        }
    }

    @Volatile
    private var loaded = false

    @Volatile
    private var cachedMorphingFab: Boolean = true

    @Volatile
    private var cachedFabShapeMode: Int = FAB_MODE_AUTO

    @Volatile
    private var cachedMorphingCheckboxes: Boolean = true

    @Volatile
    private var cachedExpressiveNavIndicator: Boolean = true

    @Volatile
    private var cachedMorphingLoaders: Boolean = true

    @Volatile
    private var cachedAvatarShapeMode: Int = AVATAR_SHAPE_DEFAULT

    @Volatile
    private var cachedWavySeekbar: Boolean = true

    @Volatile
    private var cachedMediaGridPinch: Boolean = true

    @Volatile
    private var cachedEmojiColumnsOverride: Int = 0

    @Volatile
    private var cachedStickersColumnsOverride: Int = 0

    @Volatile
    private var cachedInlineHighlights: Boolean = true

    @Volatile
    private var cachedInlineCalculator: Boolean = true

    @Volatile
    private var cachedCustomFontId: String = ""

    @Volatile
    private var cachedM3ExpressiveSystemUi: Boolean = true

    @Volatile
    private var cachedTactilePress: Boolean = true

    @Volatile
    private var cachedNativeDocumentViewer: Boolean = true

    @Volatile
    private var cachedDocViewerFontSizeSp: Float = 14f

    @Volatile
    private var cachedDocViewerWordWrap: Boolean = true

    @Volatile
    private var cachedDocViewerLineNumbers: Boolean = true

    @Volatile
    private var cachedDocViewerMonoMode: Int = DOC_MONO_AUTO

    private fun normalizeEmojiColumns(value: Int): Int =
        if (value == 0) 0 else value.coerceIn(EMOJI_COLUMNS_MIN, EMOJI_COLUMNS_MAX)

    private fun normalizeStickersColumns(value: Int): Int =
        if (value == 0) 0 else value.coerceIn(STICKERS_COLUMNS_MIN, STICKERS_COLUMNS_MAX)

    private fun ensureLoaded() {
        if (!loaded) {
            prefs
        }
    }

    @JvmStatic
    fun warmUp() {
        ensureLoaded()
    }

    private fun preloadFromPrefs(p: SharedPreferences) {
        cachedMorphingFab = p.getBoolean("morphing_fab", true)
        cachedFabShapeMode = p.getInt("fab_shape_mode", FAB_MODE_AUTO).coerceIn(FAB_MODE_AUTO, FAB_MODE_MAX)
        cachedMorphingCheckboxes = p.getBoolean("morphing_checkboxes", true)
        cachedExpressiveNavIndicator = p.getBoolean("expressive_nav_indicator", true)
        cachedMorphingLoaders = p.getBoolean("morphing_loaders", true)
        cachedAvatarShapeMode = p.getInt("avatar_shape_mode", AVATAR_SHAPE_DEFAULT).coerceIn(AVATAR_SHAPE_DEFAULT, AVATAR_SHAPE_MAX)
        cachedWavySeekbar = p.getBoolean("wavy_seekbar", true)
        cachedMediaGridPinch = p.getBoolean("media_grid_pinch", true)
        cachedEmojiColumnsOverride = normalizeEmojiColumns(p.getInt("emoji_columns_override", 0))
        cachedStickersColumnsOverride = normalizeStickersColumns(p.getInt("stickers_columns_override", 0))
        cachedInlineHighlights = p.getBoolean("inline_highlights", true)
        cachedInlineCalculator = p.getBoolean("inline_calculator", true)
        cachedCustomFontId = p.getString("custom_font_id", "")?.trim().orEmpty()
        cachedM3ExpressiveSystemUi = p.getBoolean("m3e_system_ui", true)
        cachedTactilePress = p.getBoolean("tactile_press_enabled", true)
        cachedNativeDocumentViewer = p.getBoolean("native_document_viewer", true)
        cachedDocViewerFontSizeSp = p.getFloat("doc_viewer_font_size", 14f).coerceIn(DOC_FONT_SIZE_MIN, DOC_FONT_SIZE_MAX)
        cachedDocViewerWordWrap = p.getBoolean("doc_viewer_word_wrap", true)
        cachedDocViewerLineNumbers = p.getBoolean("doc_viewer_line_numbers", true)
        cachedDocViewerMonoMode = p.getInt("doc_viewer_mono_mode", DOC_MONO_AUTO).coerceIn(DOC_MONO_AUTO, DOC_MONO_NEVER)
        loaded = true
    }

    @JvmStatic
    var morphingFabEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedMorphingFab
        }
        set(value) {
            ensureLoaded()
            if (cachedMorphingFab == value) return
            cachedMorphingFab = value
            prefs.edit().putBoolean("morphing_fab", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var fabShapeMode: Int
        get() {
            ensureLoaded()
            return cachedFabShapeMode
        }
        set(value) {
            ensureLoaded()
            val clamped = value.coerceIn(FAB_MODE_AUTO, FAB_MODE_MAX)
            if (cachedFabShapeMode == clamped) return
            cachedFabShapeMode = clamped
            prefs.edit().putInt("fab_shape_mode", clamped).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var morphingCheckboxesEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedMorphingCheckboxes
        }
        set(value) {
            ensureLoaded()
            if (cachedMorphingCheckboxes == value) return
            cachedMorphingCheckboxes = value
            prefs.edit().putBoolean("morphing_checkboxes", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var expressiveNavIndicatorEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedExpressiveNavIndicator
        }
        set(value) {
            ensureLoaded()
            if (cachedExpressiveNavIndicator == value) return
            cachedExpressiveNavIndicator = value
            prefs.edit().putBoolean("expressive_nav_indicator", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var morphingLoadersEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedMorphingLoaders
        }
        set(value) {
            ensureLoaded()
            if (cachedMorphingLoaders == value) return
            cachedMorphingLoaders = value
            prefs.edit().putBoolean("morphing_loaders", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var avatarShapeMode: Int
        get() {
            ensureLoaded()
            return cachedAvatarShapeMode
        }
        set(value) {
            ensureLoaded()
            val clamped = value.coerceIn(AVATAR_SHAPE_DEFAULT, AVATAR_SHAPE_MAX)
            if (cachedAvatarShapeMode == clamped) return
            cachedAvatarShapeMode = clamped
            prefs.edit().putInt("avatar_shape_mode", clamped).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    fun avatarShapeLabel(mode: Int = avatarShapeMode): String = when (mode) {
        AVATAR_SHAPE_SQUIRCLE -> "Свиркл"
        AVATAR_SHAPE_COOKIE -> "Печенье-9"
        AVATAR_SHAPE_BURST -> "Плавные лучи"
        AVATAR_SHAPE_CLOVER -> "Клевер-4"
        AVATAR_SHAPE_FLOWER -> "Цветок"
        AVATAR_SHAPE_COOKIE_4 -> "Печенье-4"
        AVATAR_SHAPE_COOKIE_6 -> "Печенье-6"
        AVATAR_SHAPE_COOKIE_7 -> "Печенье-7"
        AVATAR_SHAPE_COOKIE_12 -> "Печенье-12"
        AVATAR_SHAPE_CLOVER_8 -> "Клевер-8"
        AVATAR_SHAPE_SUNNY -> "Звезда"
        AVATAR_SHAPE_VERY_SUNNY -> "Сверхновая"
        AVATAR_SHAPE_PUFFY_DIAMOND -> "Мягкий алмаз"
        AVATAR_SHAPE_PIXEL_CIRCLE -> "Пикс. круг"
        AVATAR_SHAPE_DIAMOND -> "Кристалл"
        AVATAR_SHAPE_GEM -> "Гем"
        AVATAR_SHAPE_PENTAGON -> "Пентагон"
        AVATAR_SHAPE_SLANTED_SQUARE -> "Изогнутая"
        AVATAR_SHAPE_ARCH -> "Арка"
        AVATAR_SHAPE_GHOSTISH -> "Призрак"
        AVATAR_SHAPE_HEART -> "Сердечко"
        else -> "Круг"
    }

    @JvmStatic
    fun fabModeToMathShape(mode: Int = fabShapeMode): Int = when (mode) {
        FAB_MODE_COOKIE -> Md3MorphMath.SHAPE_COOKIE_10
        FAB_MODE_BURST -> Md3MorphMath.SHAPE_BURST_8
        FAB_MODE_CLOVER -> Md3MorphMath.SHAPE_CLOVER_4
        FAB_MODE_FLOWER -> Md3MorphMath.SHAPE_FLOWER_6
        FAB_MODE_COOKIE_4 -> Md3MorphMath.SHAPE_COOKIE_4
        FAB_MODE_COOKIE_6 -> Md3MorphMath.SHAPE_COOKIE_6
        FAB_MODE_COOKIE_7 -> Md3MorphMath.SHAPE_COOKIE_7
        FAB_MODE_COOKIE_12 -> Md3MorphMath.SHAPE_COOKIE_12
        FAB_MODE_CLOVER_8 -> Md3MorphMath.SHAPE_CLOVER_8
        FAB_MODE_SUNNY -> Md3MorphMath.SHAPE_SUNNY
        FAB_MODE_PUFFY_DIAMOND -> Md3MorphMath.SHAPE_PUFFY_DIAMOND
        FAB_MODE_GEM -> Md3MorphMath.SHAPE_GEM
        FAB_MODE_HEART -> Md3MorphMath.SHAPE_HEART
        else -> Md3MorphMath.SHAPE_SQUIRCLE
    }

    @JvmStatic
    fun fabModeLabel(mode: Int = fabShapeMode): String = when (mode) {
        FAB_MODE_SQUIRCLE -> "Свиркл"
        FAB_MODE_COOKIE -> "Печенье-9"
        FAB_MODE_BURST -> "Плавные лучи"
        FAB_MODE_CLOVER -> "Клевер-4"
        FAB_MODE_FLOWER -> "Цветок"
        FAB_MODE_COOKIE_4 -> "Печенье-4"
        FAB_MODE_COOKIE_6 -> "Печенье-6"
        FAB_MODE_COOKIE_7 -> "Печенье-7"
        FAB_MODE_COOKIE_12 -> "Печенье-12"
        FAB_MODE_CLOVER_8 -> "Клевер-8"
        FAB_MODE_SUNNY -> "Звезда"
        FAB_MODE_PUFFY_DIAMOND -> "Мягкий алмаз"
        FAB_MODE_GEM -> "Гем"
        FAB_MODE_HEART -> "Сердечко"
        else -> "Авто-морфинг"
    }

    @JvmStatic
    var wavySeekbarEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedWavySeekbar
        }
        set(value) {
            ensureLoaded()
            if (cachedWavySeekbar == value) return
            cachedWavySeekbar = value
            prefs.edit().putBoolean("wavy_seekbar", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var mediaGridPinchEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedMediaGridPinch
        }
        set(value) {
            ensureLoaded()
            if (cachedMediaGridPinch == value) return
            cachedMediaGridPinch = value
            prefs.edit().putBoolean("media_grid_pinch", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var emojiColumnsOverride: Int
        get() {
            ensureLoaded()
            return cachedEmojiColumnsOverride
        }
        set(value) {
            ensureLoaded()
            val clamped = normalizeEmojiColumns(value)
            if (cachedEmojiColumnsOverride == clamped) return
            cachedEmojiColumnsOverride = clamped
            prefs.edit().putInt("emoji_columns_override", clamped).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var stickersColumnsOverride: Int
        get() {
            ensureLoaded()
            return cachedStickersColumnsOverride
        }
        set(value) {
            ensureLoaded()
            val clamped = normalizeStickersColumns(value)
            if (cachedStickersColumnsOverride == clamped) return
            cachedStickersColumnsOverride = clamped
            prefs.edit().putInt("stickers_columns_override", clamped).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var inlineHighlightsEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedInlineHighlights
        }
        set(value) {
            ensureLoaded()
            if (cachedInlineHighlights == value) return
            cachedInlineHighlights = value
            prefs.edit().putBoolean("inline_highlights", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var inlineCalculatorEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedInlineCalculator
        }
        set(value) {
            ensureLoaded()
            if (cachedInlineCalculator == value) return
            cachedInlineCalculator = value
            prefs.edit().putBoolean("inline_calculator", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var customFontId: String
        get() {
            ensureLoaded()
            return cachedCustomFontId
        }
        set(value) {
            ensureLoaded()
            val cleaned = value.trim()
            if (cachedCustomFontId == cleaned) return
            cachedCustomFontId = cleaned
            prefs.edit().putString("custom_font_id", cleaned).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var m3ExpressiveSystemUiEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedM3ExpressiveSystemUi
        }
        set(value) {
            ensureLoaded()
            if (cachedM3ExpressiveSystemUi == value) return
            cachedM3ExpressiveSystemUi = value
            prefs.edit().putBoolean("m3e_system_ui", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var tactilePressEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedTactilePress
        }
        set(value) {
            ensureLoaded()
            if (cachedTactilePress == value) return
            cachedTactilePress = value
            prefs.edit().putBoolean("tactile_press_enabled", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var nativeDocumentViewerEnabled: Boolean
        get() {
            ensureLoaded()
            return cachedNativeDocumentViewer
        }
        set(value) {
            ensureLoaded()
            if (cachedNativeDocumentViewer == value) return
            cachedNativeDocumentViewer = value
            prefs.edit().putBoolean("native_document_viewer", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var docViewerFontSizeSp: Float
        get() {
            ensureLoaded()
            return cachedDocViewerFontSizeSp
        }
        set(value) {
            ensureLoaded()
            val clamped = value.coerceIn(DOC_FONT_SIZE_MIN, DOC_FONT_SIZE_MAX)
            if (cachedDocViewerFontSizeSp == clamped) return
            cachedDocViewerFontSizeSp = clamped
            prefs.edit().putFloat("doc_viewer_font_size", clamped).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var docViewerWordWrap: Boolean
        get() {
            ensureLoaded()
            return cachedDocViewerWordWrap
        }
        set(value) {
            ensureLoaded()
            if (cachedDocViewerWordWrap == value) return
            cachedDocViewerWordWrap = value
            prefs.edit().putBoolean("doc_viewer_word_wrap", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var docViewerLineNumbers: Boolean
        get() {
            ensureLoaded()
            return cachedDocViewerLineNumbers
        }
        set(value) {
            ensureLoaded()
            if (cachedDocViewerLineNumbers == value) return
            cachedDocViewerLineNumbers = value
            prefs.edit().putBoolean("doc_viewer_line_numbers", value).apply()
            notifyStyleChanged()
        }

    @JvmStatic
    var docViewerMonoMode: Int
        get() {
            ensureLoaded()
            return cachedDocViewerMonoMode
        }
        set(value) {
            ensureLoaded()
            val clamped = value.coerceIn(DOC_MONO_AUTO, DOC_MONO_NEVER)
            if (cachedDocViewerMonoMode == clamped) return
            cachedDocViewerMonoMode = clamped
            prefs.edit().putInt("doc_viewer_mono_mode", clamped).apply()
            notifyStyleChanged()
        }

    fun exportToJson(): org.json.JSONObject {
        ensureLoaded()
        return org.json.JSONObject().apply {
            put("morphingFabEnabled", cachedMorphingFab)
            put("fabShapeMode", cachedFabShapeMode)
            put("morphingCheckboxesEnabled", cachedMorphingCheckboxes)
            put("expressiveNavIndicatorEnabled", cachedExpressiveNavIndicator)
            put("morphingLoadersEnabled", cachedMorphingLoaders)
            put("avatarShapeMode", cachedAvatarShapeMode)
            put("wavySeekbarEnabled", cachedWavySeekbar)
            put("mediaGridPinchEnabled", cachedMediaGridPinch)
            put("emojiColumnsOverride", cachedEmojiColumnsOverride)
            put("stickersColumnsOverride", cachedStickersColumnsOverride)
            put("inlineHighlightsEnabled", cachedInlineHighlights)
            put("inlineCalculatorEnabled", cachedInlineCalculator)
            put("customFontId", cachedCustomFontId)
            put("m3ExpressiveSystemUiEnabled", cachedM3ExpressiveSystemUi)
            put("tactilePressEnabled", cachedTactilePress)
            put("nativeDocumentViewerEnabled", cachedNativeDocumentViewer)
            put("docViewerFontSizeSp", cachedDocViewerFontSizeSp.toDouble())
            put("docViewerWordWrap", cachedDocViewerWordWrap)
            put("docViewerLineNumbers", cachedDocViewerLineNumbers)
            put("docViewerMonoMode", cachedDocViewerMonoMode)
        }
    }

    fun importFromJson(obj: org.json.JSONObject?) {
        if (obj == null) return
        ensureLoaded()
        if (obj.has("morphingFabEnabled")) morphingFabEnabled = obj.optBoolean("morphingFabEnabled", true)
        if (obj.has("fabShapeMode")) fabShapeMode = obj.optInt("fabShapeMode", FAB_MODE_AUTO)
        if (obj.has("morphingCheckboxesEnabled")) morphingCheckboxesEnabled = obj.optBoolean("morphingCheckboxesEnabled", true)
        if (obj.has("expressiveNavIndicatorEnabled")) expressiveNavIndicatorEnabled = obj.optBoolean("expressiveNavIndicatorEnabled", true)
        if (obj.has("morphingLoadersEnabled")) morphingLoadersEnabled = obj.optBoolean("morphingLoadersEnabled", true)
        if (obj.has("avatarShapeMode")) avatarShapeMode = obj.optInt("avatarShapeMode", AVATAR_SHAPE_DEFAULT)
        if (obj.has("wavySeekbarEnabled")) wavySeekbarEnabled = obj.optBoolean("wavySeekbarEnabled", true)
        if (obj.has("mediaGridPinchEnabled")) mediaGridPinchEnabled = obj.optBoolean("mediaGridPinchEnabled", true)
        if (obj.has("emojiColumnsOverride")) emojiColumnsOverride = obj.optInt("emojiColumnsOverride", 0)
        if (obj.has("stickersColumnsOverride")) stickersColumnsOverride = obj.optInt("stickersColumnsOverride", 0)
        if (obj.has("inlineHighlightsEnabled")) inlineHighlightsEnabled = obj.optBoolean("inlineHighlightsEnabled", true)
        if (obj.has("inlineCalculatorEnabled")) inlineCalculatorEnabled = obj.optBoolean("inlineCalculatorEnabled", true)
        if (obj.has("customFontId")) customFontId = obj.optString("customFontId", "")
        if (obj.has("m3ExpressiveSystemUiEnabled")) m3ExpressiveSystemUiEnabled = obj.optBoolean("m3ExpressiveSystemUiEnabled", true)
        if (obj.has("tactilePressEnabled")) tactilePressEnabled = obj.optBoolean("tactilePressEnabled", true)
        if (obj.has("nativeDocumentViewerEnabled")) nativeDocumentViewerEnabled = obj.optBoolean("nativeDocumentViewerEnabled", true)
        if (obj.has("docViewerFontSizeSp")) docViewerFontSizeSp = obj.optDouble("docViewerFontSizeSp", 14.0).toFloat()
        if (obj.has("docViewerWordWrap")) docViewerWordWrap = obj.optBoolean("docViewerWordWrap", true)
        if (obj.has("docViewerLineNumbers")) docViewerLineNumbers = obj.optBoolean("docViewerLineNumbers", true)
        if (obj.has("docViewerMonoMode")) docViewerMonoMode = obj.optInt("docViewerMonoMode", DOC_MONO_AUTO)
    }

    private fun notifyStyleChanged() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            NotificationCenter.getGlobalInstance().postNotificationName(NOTIFICATION_STYLE_CHANGED)
        } else {
            AndroidUtilities.runOnUIThread {
                NotificationCenter.getGlobalInstance().postNotificationName(NOTIFICATION_STYLE_CHANGED)
            }
        }
    }
}
