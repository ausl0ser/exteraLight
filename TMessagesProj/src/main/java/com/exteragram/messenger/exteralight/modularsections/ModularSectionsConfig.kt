/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.modularsections

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import androidx.compose.runtime.Immutable
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.getSectionRadiusDp as getExteraSectionRadiusDp
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.NotificationCenter

@Immutable
data class ModularSectionsState(
    val applyDrawer: Boolean = true,
    val applyDialogs: Boolean = false,
    val separatePinned: Boolean = true,
    val marginMode: Int = ModularSectionsConfig.MARGIN_MEDIUM,
)

object ModularSectionsConfig {
    private const val PREFS_NAME = "exteralight_modular_sections"

    const val MARGIN_NONE = 0
    const val MARGIN_MEDIUM = 1
    const val MARGIN_LARGE = 2

    private val stateLock = Any()

    private val prefs: SharedPreferences by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
            preloadFromPrefs(it)
        }
    }

    @Volatile
    private var loaded = false

    @Volatile
    private var snapshot: ModularSectionsState = ModularSectionsState()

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
    fun getState(): ModularSectionsState {
        ensureLoaded()
        return snapshot
    }

    private fun preloadFromPrefs(p: SharedPreferences) {
        synchronized(stateLock) {
            snapshot = ModularSectionsState(
                applyDrawer = p.getBoolean("apply_drawer", true),
                applyDialogs = p.getBoolean("apply_dialogs", false),
                separatePinned = p.getBoolean("separate_pinned", true),
                marginMode = p.getInt("margin_mode", MARGIN_MEDIUM).coerceIn(MARGIN_NONE, MARGIN_LARGE),
            )
            loaded = true
        }
    }

    private inline fun updateState(
        crossinline transform: (ModularSectionsState) -> ModularSectionsState,
        crossinline persist: (SharedPreferences.Editor, ModularSectionsState) -> Unit,
    ) {
        ensureLoaded()
        synchronized(stateLock) {
            val prev = snapshot
            val next = transform(prev)
            if (next == prev) return
            snapshot = next
            prefs.edit().also { persist(it, next) }.apply()
        }
        notifyChanged()
    }

    @JvmStatic
    var applyDrawer: Boolean
        get() = getState().applyDrawer
        set(value) = updateState(
            { it.copy(applyDrawer = value) },
            { e, s -> e.putBoolean("apply_drawer", s.applyDrawer) },
        )

    @JvmStatic
    var applyDialogs: Boolean
        get() = getState().applyDialogs
        set(value) = updateState(
            { it.copy(applyDialogs = value) },
            { e, s -> e.putBoolean("apply_dialogs", s.applyDialogs) },
        )

    @JvmStatic
    var separatePinned: Boolean
        get() = getState().separatePinned
        set(value) = updateState(
            { it.copy(separatePinned = value) },
            { e, s -> e.putBoolean("separate_pinned", s.separatePinned) },
        )

    @JvmStatic
    var marginMode: Int
        get() = getState().marginMode
        set(value) = updateState(
            { it.copy(marginMode = value.coerceIn(MARGIN_NONE, MARGIN_LARGE)) },
            { e, s -> e.putInt("margin_mode", s.marginMode) },
        )

    @JvmStatic
    fun getSideMarginDp(): Int = getSideMarginDp(marginMode)

    @JvmStatic
    fun getSideMarginDp(mode: Int): Int = when (mode) {
        MARGIN_NONE -> 0
        MARGIN_LARGE -> 12
        else -> 8
    }

    @JvmStatic
    fun getSectionRadiusDp(): Int = getExteraSectionRadiusDp().coerceIn(0, 28)

    @JvmStatic
    fun marginModeLabel(mode: Int = marginMode): String = when (mode) {
        MARGIN_NONE -> "Нет · 0 dp"
        MARGIN_LARGE -> "Большие · 12 dp"
        else -> "Средние · 8 dp"
    }

    fun exportToJson(): JSONObject {
        val s = getState()
        return JSONObject().apply {
            put("applyDrawer", s.applyDrawer)
            put("applyDialogs", s.applyDialogs)
            put("separatePinned", s.separatePinned)
            put("marginMode", s.marginMode)
        }
    }

    fun importFromJson(obj: JSONObject?) {
        if (obj == null) return
        ensureLoaded()
        synchronized(stateLock) {
            val base = snapshot
            val next = ModularSectionsState(
                applyDrawer = if (obj.has("applyDrawer")) obj.optBoolean("applyDrawer", base.applyDrawer) else base.applyDrawer,
                applyDialogs = if (obj.has("applyDialogs")) obj.optBoolean("applyDialogs", base.applyDialogs) else base.applyDialogs,
                separatePinned = if (obj.has("separatePinned")) obj.optBoolean("separatePinned", base.separatePinned) else base.separatePinned,
                marginMode = if (obj.has("marginMode")) obj.optInt("marginMode", base.marginMode).coerceIn(MARGIN_NONE, MARGIN_LARGE) else base.marginMode,
            )
            snapshot = next
            persistAll(next)
        }
        notifyChanged()
    }

    @JvmStatic
    fun resetDefaults() {
        ensureLoaded()
        val defaults = ModularSectionsState()
        synchronized(stateLock) {
            snapshot = defaults
            persistAll(defaults)
        }
        notifyChanged()
    }

    private fun persistAll(s: ModularSectionsState) {
        prefs.edit()
            .putBoolean("apply_drawer", s.applyDrawer)
            .putBoolean("apply_dialogs", s.applyDialogs)
            .putBoolean("separate_pinned", s.separatePinned)
            .putInt("margin_mode", s.marginMode)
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
