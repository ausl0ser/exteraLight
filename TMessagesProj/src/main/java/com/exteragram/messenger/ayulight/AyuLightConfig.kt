package com.exteragram.messenger.ayulight

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig

object AyuLightConfig {
    private const val PREFS_NAME = "ayulight_config"

    const val NOTIFICATION_GHOST_MODE_CHANGED = 900101
    const val NOTIFICATION_AYU_MESSAGES_UPDATED = 900102

    private val prefs: SharedPreferences by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also {
            preloadFromPrefs(it)
        }
    }

    @Volatile private var loaded = false
    @Volatile private var cachedGhostModeEnabled = false
    @Volatile private var cachedGhostDontReadMessages = true
    @Volatile private var cachedGhostDontReadStories = true
    @Volatile private var cachedGhostDontSendOnline = true
    @Volatile private var cachedGhostDontSendTyping = true
    @Volatile private var cachedGhostMarkReadAfterSend = true
    @Volatile private var cachedSaveDeletedMessages = true
    @Volatile private var cachedSaveEditHistory = true
    @Volatile private var cachedShowDeletedMark = true
    @Volatile private var cachedDeletedMarkText = "удалено"
    @Volatile private var cachedTranslucentDeletedMessages = false
    @Volatile private var cachedAllowSaveProtected = true
    @Volatile private var cachedSaveTtlMedia = true
    @Volatile private var cachedGhostTimerExpiresAtMs = 0L
    @Volatile private var cachedExemptDialogs: Set<Long> = emptySet()
    @Volatile private var cachedExemptFolders: Set<Int> = emptySet()
    @Volatile private var cachedHistoryRetentionDays = 0
    @Volatile private var cachedHistoryMaxSizeMb = 0
    @Volatile private var cachedBotPrivacyUserId = 0L
    @Volatile private var cachedBotPrivacyAlwaysAsk = false
    @Volatile private var cachedShowOwnLastSeen = false
    @Volatile private var cachedLastSentOnlineAtSec = 0

    private val ghostTimerRunnable = Runnable {
        checkGhostTimerExpiry()
    }

    private fun ensureLoaded() {
        if (!loaded) {
            prefs
        }
    }

    @JvmStatic
    fun warmUp() {
        ensureLoaded()
    }

    private fun sanitizeDeletedMark(raw: String?): String =
        (raw ?: "удалено")
            .trim()
            .replace('\n', ' ')
            .replace('\r', ' ')
            .take(24)
            .ifBlank { "удалено" }

    private fun preloadFromPrefs(p: SharedPreferences) {
        cachedGhostModeEnabled = p.getBoolean("ghost_mode_enabled", false)
        cachedGhostDontReadMessages = p.getBoolean("ghost_dont_read_messages", true)
        cachedGhostDontReadStories = p.getBoolean("ghost_dont_read_stories", true)
        cachedGhostDontSendOnline = p.getBoolean("ghost_dont_send_online", true)
        cachedGhostDontSendTyping = p.getBoolean("ghost_dont_send_typing", true)
        cachedGhostMarkReadAfterSend = p.getBoolean("ghost_mark_read_after_send", true)
        cachedSaveDeletedMessages = p.getBoolean("save_deleted_messages", true)
        cachedSaveEditHistory = p.getBoolean("save_edit_history", true)
        cachedShowDeletedMark = p.getBoolean("show_deleted_mark", true)
        cachedDeletedMarkText = sanitizeDeletedMark(p.getString("deleted_mark_text", "удалено"))
        cachedTranslucentDeletedMessages = p.getBoolean("translucent_deleted_messages", false)
        cachedAllowSaveProtected = p.getBoolean("allow_save_protected", true)
        cachedSaveTtlMedia = p.getBoolean("save_ttl_media", true)
        cachedGhostTimerExpiresAtMs = p.getLong("ghost_timer_expires_at", 0L)
        cachedExemptDialogs = parseLongSet(p.getString("ghost_exempt_dialogs", null))
        cachedExemptFolders = parseIntSet(p.getString("ghost_exempt_folders", null))
        cachedHistoryRetentionDays = p.getInt("history_retention_days", 0).coerceIn(0, 365)
        cachedHistoryMaxSizeMb = p.getInt("history_max_size_mb", 0).coerceIn(0, 500)
        cachedBotPrivacyUserId = p.getLong("bot_privacy_user_id", 0L)
        cachedBotPrivacyAlwaysAsk = p.getBoolean("bot_privacy_always_ask", false)
        cachedShowOwnLastSeen = p.getBoolean("show_own_last_seen", false)
        cachedLastSentOnlineAtSec = p.getInt("last_sent_online_at_sec", 0).coerceAtLeast(0)
        loaded = true
        if (cachedGhostModeEnabled && cachedGhostTimerExpiresAtMs > 0L) {
            val now = System.currentTimeMillis()
            if (now >= cachedGhostTimerExpiresAtMs) {
                cachedGhostModeEnabled = false
                cachedGhostTimerExpiresAtMs = 0L
                p.edit()
                    .putBoolean("ghost_mode_enabled", false)
                    .putLong("ghost_timer_expires_at", 0L)
                    .apply()
            } else {
                scheduleGhostTimerCheck(cachedGhostTimerExpiresAtMs - now)
            }
        }
    }

    private fun parseLongSet(raw: String?): Set<Long> {
        if (raw.isNullOrBlank()) return emptySet()
        val out = HashSet<Long>()
        raw.split(',').forEach { token ->
            token.trim().toLongOrNull()?.let { out.add(it) }
        }
        return out
    }

    private fun parseIntSet(raw: String?): Set<Int> {
        if (raw.isNullOrBlank()) return emptySet()
        val out = HashSet<Int>()
        raw.split(',').forEach { token ->
            token.trim().toIntOrNull()?.let { out.add(it) }
        }
        return out
    }

    private fun scheduleGhostTimerCheck(delayMs: Long) {
        AndroidUtilities.cancelRunOnUIThread(ghostTimerRunnable)
        if (delayMs > 0L) {
            AndroidUtilities.runOnUIThread(ghostTimerRunnable, delayMs.coerceAtMost(24L * 60L * 60L * 1000L))
        }
    }

    private fun checkGhostTimerExpiry() {
        val exp = cachedGhostTimerExpiresAtMs
        if (exp > 0L && System.currentTimeMillis() >= exp) {
            cachedGhostTimerExpiresAtMs = 0L
            prefs.edit().putLong("ghost_timer_expires_at", 0L).apply()
            if (cachedGhostModeEnabled) {
                ghostModeEnabled = false
            }
        }
    }

    @JvmStatic
    var ghostModeEnabled: Boolean
        get() { ensureLoaded(); return cachedGhostModeEnabled }
        set(value) {
            ensureLoaded()
            if (cachedGhostModeEnabled == value) return
            cachedGhostModeEnabled = value
            if (!value && cachedGhostTimerExpiresAtMs != 0L) {
                cachedGhostTimerExpiresAtMs = 0L
                AndroidUtilities.cancelRunOnUIThread(ghostTimerRunnable)
                prefs.edit().putBoolean("ghost_mode_enabled", false).putLong("ghost_timer_expires_at", 0L).apply()
            } else {
                prefs.edit().putBoolean("ghost_mode_enabled", value).apply()
            }
            if (!value) {
                for (acc in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                    try {
                        if (UserConfig.getInstance(acc).isClientActivated) {
                            MessagesController.getInstance(acc).clearPendingGhostReads()
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                NotificationCenter.getGlobalInstance().postNotificationName(NOTIFICATION_GHOST_MODE_CHANGED, value)
            } else {
                AndroidUtilities.runOnUIThread {
                    NotificationCenter.getGlobalInstance().postNotificationName(NOTIFICATION_GHOST_MODE_CHANGED, value)
                }
            }
        }

    @JvmStatic
    var ghostDontReadMessages: Boolean
        get() { ensureLoaded(); return cachedGhostDontReadMessages }
        set(value) {
            ensureLoaded()
            if (cachedGhostDontReadMessages == value) return
            cachedGhostDontReadMessages = value
            prefs.edit().putBoolean("ghost_dont_read_messages", value).apply()
        }

    @JvmStatic
    var ghostDontReadStories: Boolean
        get() { ensureLoaded(); return cachedGhostDontReadStories }
        set(value) {
            ensureLoaded()
            if (cachedGhostDontReadStories == value) return
            cachedGhostDontReadStories = value
            prefs.edit().putBoolean("ghost_dont_read_stories", value).apply()
        }

    @JvmStatic
    var ghostDontSendOnline: Boolean
        get() { ensureLoaded(); return cachedGhostDontSendOnline }
        set(value) {
            ensureLoaded()
            if (cachedGhostDontSendOnline == value) return
            cachedGhostDontSendOnline = value
            prefs.edit().putBoolean("ghost_dont_send_online", value).apply()
        }

    @JvmStatic
    var ghostDontSendTyping: Boolean
        get() { ensureLoaded(); return cachedGhostDontSendTyping }
        set(value) {
            ensureLoaded()
            if (cachedGhostDontSendTyping == value) return
            cachedGhostDontSendTyping = value
            prefs.edit().putBoolean("ghost_dont_send_typing", value).apply()
        }

    @JvmStatic
    var ghostMarkReadAfterSend: Boolean
        get() { ensureLoaded(); return cachedGhostMarkReadAfterSend }
        set(value) {
            ensureLoaded()
            if (cachedGhostMarkReadAfterSend == value) return
            cachedGhostMarkReadAfterSend = value
            prefs.edit().putBoolean("ghost_mark_read_after_send", value).apply()
        }

    @JvmStatic
    var saveDeletedMessages: Boolean
        get() { ensureLoaded(); return cachedSaveDeletedMessages }
        set(value) {
            ensureLoaded()
            if (cachedSaveDeletedMessages == value) return
            cachedSaveDeletedMessages = value
            prefs.edit().putBoolean("save_deleted_messages", value).apply()
        }

    @JvmStatic
    var saveEditHistory: Boolean
        get() { ensureLoaded(); return cachedSaveEditHistory }
        set(value) {
            ensureLoaded()
            if (cachedSaveEditHistory == value) return
            cachedSaveEditHistory = value
            prefs.edit().putBoolean("save_edit_history", value).apply()
        }

    @JvmStatic
    var showDeletedMark: Boolean
        get() { ensureLoaded(); return cachedShowDeletedMark }
        set(value) {
            ensureLoaded()
            if (cachedShowDeletedMark == value) return
            cachedShowDeletedMark = value
            prefs.edit().putBoolean("show_deleted_mark", value).apply()
        }

    @JvmStatic
    var deletedMarkText: String
        get() { ensureLoaded(); return cachedDeletedMarkText }
        set(value) {
            ensureLoaded()
            val sanitized = sanitizeDeletedMark(value)
            if (cachedDeletedMarkText == sanitized) return
            cachedDeletedMarkText = sanitized
            prefs.edit().putString("deleted_mark_text", sanitized).apply()
        }

    @JvmStatic
    var translucentDeletedMessages: Boolean
        get() { ensureLoaded(); return cachedTranslucentDeletedMessages }
        set(value) {
            ensureLoaded()
            if (cachedTranslucentDeletedMessages == value) return
            cachedTranslucentDeletedMessages = value
            prefs.edit().putBoolean("translucent_deleted_messages", value).apply()
        }

    @JvmStatic
    var allowSaveProtected: Boolean
        get() { ensureLoaded(); return cachedAllowSaveProtected }
        set(value) {
            ensureLoaded()
            if (cachedAllowSaveProtected == value) return
            cachedAllowSaveProtected = value
            prefs.edit().putBoolean("allow_save_protected", value).apply()
        }

    @JvmStatic
    var saveTtlMedia: Boolean
        get() { ensureLoaded(); return cachedSaveTtlMedia }
        set(value) {
            ensureLoaded()
            if (cachedSaveTtlMedia == value) return
            cachedSaveTtlMedia = value
            prefs.edit().putBoolean("save_ttl_media", value).apply()
        }

    @JvmStatic
    var historyRetentionDays: Int
        get() { ensureLoaded(); return cachedHistoryRetentionDays }
        set(value) {
            ensureLoaded()
            val clamped = value.coerceIn(0, 365)
            if (cachedHistoryRetentionDays == clamped) return
            cachedHistoryRetentionDays = clamped
            prefs.edit().putInt("history_retention_days", clamped).apply()
        }

    @JvmStatic
    var historyMaxSizeMb: Int
        get() { ensureLoaded(); return cachedHistoryMaxSizeMb }
        set(value) {
            ensureLoaded()
            val clamped = value.coerceIn(0, 500)
            if (cachedHistoryMaxSizeMb == clamped) return
            cachedHistoryMaxSizeMb = clamped
            prefs.edit().putInt("history_max_size_mb", clamped).apply()
        }

    @JvmStatic
    var botPrivacyUserId: Long
        get() { ensureLoaded(); return cachedBotPrivacyUserId }
        set(value) {
            ensureLoaded()
            val clamped = if (value > 0L) value else 0L
            if (cachedBotPrivacyUserId == clamped) return
            cachedBotPrivacyUserId = clamped
            prefs.edit().putLong("bot_privacy_user_id", clamped).apply()
        }

    @JvmStatic
    var botPrivacyAlwaysAsk: Boolean
        get() { ensureLoaded(); return cachedBotPrivacyAlwaysAsk }
        set(value) {
            ensureLoaded()
            if (cachedBotPrivacyAlwaysAsk == value) return
            cachedBotPrivacyAlwaysAsk = value
            prefs.edit().putBoolean("bot_privacy_always_ask", value).apply()
        }

    @JvmStatic
    var showOwnLastSeen: Boolean
        get() { ensureLoaded(); return cachedShowOwnLastSeen }
        set(value) {
            ensureLoaded()
            if (cachedShowOwnLastSeen == value) return
            cachedShowOwnLastSeen = value
            prefs.edit().putBoolean("show_own_last_seen", value).apply()
        }

    @JvmStatic
    var lastSentOnlineAtSec: Int
        get() { ensureLoaded(); return cachedLastSentOnlineAtSec }
        set(value) {
            ensureLoaded()
            val clamped = value.coerceAtLeast(0)
            if (cachedLastSentOnlineAtSec == clamped) return
            cachedLastSentOnlineAtSec = clamped
            prefs.edit().putInt("last_sent_online_at_sec", clamped).apply()
        }

    @JvmStatic
    fun recordOnlineSent(serverTimeSec: Int) {
        if (serverTimeSec <= 0) return
        ensureLoaded()
        if (serverTimeSec == cachedLastSentOnlineAtSec) return
        cachedLastSentOnlineAtSec = serverTimeSec
        prefs.edit().putInt("last_sent_online_at_sec", serverTimeSec).apply()
    }

    @JvmStatic
    fun enableGhostModeForMinutes(minutes: Int) {
        ensureLoaded()
        if (minutes <= 0) {
            cachedGhostTimerExpiresAtMs = 0L
            AndroidUtilities.cancelRunOnUIThread(ghostTimerRunnable)
            prefs.edit().putLong("ghost_timer_expires_at", 0L).apply()
            ghostModeEnabled = true
            return
        }
        val delayMs = minutes * 60_000L
        val exp = System.currentTimeMillis() + delayMs
        cachedGhostTimerExpiresAtMs = exp
        prefs.edit().putLong("ghost_timer_expires_at", exp).apply()
        scheduleGhostTimerCheck(delayMs)
        if (!cachedGhostModeEnabled) {
            ghostModeEnabled = true
        } else {
            notifyGhostChanged()
        }
    }

    @JvmStatic
    fun clearGhostTimer() {
        ensureLoaded()
        cachedGhostTimerExpiresAtMs = 0L
        AndroidUtilities.cancelRunOnUIThread(ghostTimerRunnable)
        prefs.edit().putLong("ghost_timer_expires_at", 0L).apply()
        notifyGhostChanged()
    }

    @JvmStatic
    fun getGhostTimerRemainingMs(): Long {
        ensureLoaded()
        val exp = cachedGhostTimerExpiresAtMs
        if (!cachedGhostModeEnabled || exp <= 0L) return 0L
        val remain = exp - System.currentTimeMillis()
        if (remain <= 0L) {
            checkGhostTimerExpiry()
            return 0L
        }
        return remain
    }

    @JvmStatic
    fun getGhostTimerRemainingLabel(): String? {
        val remainMs = getGhostTimerRemainingMs()
        if (remainMs <= 0L) return null
        val mins = ((remainMs + 59_999L) / 60_000L).toInt()
        return if (mins <= 1) "<1 мин" else "$mins мин"
    }

    private fun notifyGhostChanged() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            NotificationCenter.getGlobalInstance().postNotificationName(NOTIFICATION_GHOST_MODE_CHANGED, cachedGhostModeEnabled)
        } else {
            AndroidUtilities.runOnUIThread {
                NotificationCenter.getGlobalInstance().postNotificationName(NOTIFICATION_GHOST_MODE_CHANGED, cachedGhostModeEnabled)
            }
        }
    }

    @JvmStatic
    fun getGhostExemptDialogs(): Set<Long> {
        ensureLoaded()
        return cachedExemptDialogs
    }

    @JvmStatic
    fun setGhostExemptDialogs(dialogs: Set<Long>) {
        ensureLoaded()
        val copy = HashSet(dialogs)
        cachedExemptDialogs = copy
        prefs.edit().putString("ghost_exempt_dialogs", copy.joinToString(",")).apply()
    }

    @JvmStatic
    fun toggleGhostExemptDialog(dialogId: Long): Boolean {
        ensureLoaded()
        val next = HashSet(cachedExemptDialogs)
        val added = if (next.contains(dialogId)) {
            next.remove(dialogId)
            false
        } else {
            next.add(dialogId)
            true
        }
        setGhostExemptDialogs(next)
        return added
    }

    @JvmStatic
    fun getGhostExemptFolders(): Set<Int> {
        ensureLoaded()
        return cachedExemptFolders
    }

    @JvmStatic
    fun setGhostExemptFolders(folders: Set<Int>) {
        ensureLoaded()
        val copy = HashSet(folders)
        cachedExemptFolders = copy
        prefs.edit().putString("ghost_exempt_folders", copy.joinToString(",")).apply()
    }

    @JvmStatic
    fun toggleGhostExemptFolder(folderId: Int): Boolean {
        ensureLoaded()
        val next = HashSet(cachedExemptFolders)
        val added = if (next.contains(folderId)) {
            next.remove(folderId)
            false
        } else {
            next.add(folderId)
            true
        }
        setGhostExemptFolders(next)
        return added
    }

    @JvmStatic
    fun isDialogExemptFromGhost(account: Int, dialogId: Long): Boolean {
        if (dialogId == 0L) return false
        ensureLoaded()
        val dialogs = cachedExemptDialogs
        val folders = cachedExemptFolders
        if (dialogs.isEmpty() && folders.isEmpty()) return false
        if (dialogs.contains(dialogId)) return true
        if (folders.isEmpty()) return false
        return try {
            val mc = MessagesController.getInstance(account)
            val inst = AccountInstance.getInstance(account)
            for (fid in folders) {
                val filter = mc.dialogFiltersById?.get(fid)
                if (filter != null && filter.includesDialog(inst, dialogId)) {
                    return true
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun isGhostModeActive(): Boolean {
        ensureLoaded()
        if (cachedGhostModeEnabled && cachedGhostTimerExpiresAtMs > 0L && System.currentTimeMillis() >= cachedGhostTimerExpiresAtMs) {
            checkGhostTimerExpiry()
        }
        return cachedGhostModeEnabled
    }

    @JvmStatic
    fun toggleGhostMode(): Boolean {
        val next = !isGhostModeActive()
        ghostModeEnabled = next
        return next
    }

    @JvmStatic
    fun shouldBlockReadMessages(): Boolean = isGhostModeActive() && ghostDontReadMessages

    @JvmStatic
    fun shouldBlockReadMessagesForDialog(account: Int, dialogId: Long): Boolean {
        if (!shouldBlockReadMessages()) return false
        return !isDialogExemptFromGhost(account, dialogId)
    }

    @JvmStatic
    fun shouldBlockReadStories(): Boolean = isGhostModeActive() && ghostDontReadStories

    @JvmStatic
    fun shouldBlockOnlineStatus(): Boolean = isGhostModeActive() && ghostDontSendOnline

    @JvmStatic
    fun shouldBlockTyping(): Boolean = isGhostModeActive() && ghostDontSendTyping

    @JvmStatic
    fun shouldBlockTypingForDialog(account: Int, dialogId: Long): Boolean {
        if (!shouldBlockTyping()) return false
        return !isDialogExemptFromGhost(account, dialogId)
    }

    @JvmStatic
    fun shouldMarkReadAfterSend(): Boolean = isGhostModeActive() && ghostMarkReadAfterSend

    fun exportToJson(): JSONObject {
        ensureLoaded()
        return JSONObject().apply {
            put("ghostModeEnabled", cachedGhostModeEnabled)
            put("ghostDontReadMessages", cachedGhostDontReadMessages)
            put("ghostDontReadStories", cachedGhostDontReadStories)
            put("ghostDontSendOnline", cachedGhostDontSendOnline)
            put("ghostDontSendTyping", cachedGhostDontSendTyping)
            put("ghostMarkReadAfterSend", cachedGhostMarkReadAfterSend)
            put("saveDeletedMessages", cachedSaveDeletedMessages)
            put("saveEditHistory", cachedSaveEditHistory)
            put("showDeletedMark", cachedShowDeletedMark)
            put("deletedMarkText", cachedDeletedMarkText)
            put("translucentDeletedMessages", cachedTranslucentDeletedMessages)
            put("allowSaveProtected", cachedAllowSaveProtected)
            put("saveTtlMedia", cachedSaveTtlMedia)
            put("historyRetentionDays", cachedHistoryRetentionDays)
            put("historyMaxSizeMb", cachedHistoryMaxSizeMb)
            put("botPrivacyUserId", cachedBotPrivacyUserId)
            put("botPrivacyAlwaysAsk", cachedBotPrivacyAlwaysAsk)
            put("showOwnLastSeen", cachedShowOwnLastSeen)
            put("exemptDialogs", JSONArray(cachedExemptDialogs.toList()))
            put("exemptFolders", JSONArray(cachedExemptFolders.toList()))
        }
    }

    fun importFromJson(obj: JSONObject?) {
        if (obj == null) return
        ensureLoaded()
        if (obj.has("ghostDontReadMessages")) ghostDontReadMessages = obj.optBoolean("ghostDontReadMessages", true)
        if (obj.has("ghostDontReadStories")) ghostDontReadStories = obj.optBoolean("ghostDontReadStories", true)
        if (obj.has("ghostDontSendOnline")) ghostDontSendOnline = obj.optBoolean("ghostDontSendOnline", true)
        if (obj.has("ghostDontSendTyping")) ghostDontSendTyping = obj.optBoolean("ghostDontSendTyping", true)
        if (obj.has("ghostMarkReadAfterSend")) ghostMarkReadAfterSend = obj.optBoolean("ghostMarkReadAfterSend", true)
        if (obj.has("saveDeletedMessages")) saveDeletedMessages = obj.optBoolean("saveDeletedMessages", true)
        if (obj.has("saveEditHistory")) saveEditHistory = obj.optBoolean("saveEditHistory", true)
        if (obj.has("showDeletedMark")) showDeletedMark = obj.optBoolean("showDeletedMark", true)
        if (obj.has("deletedMarkText")) deletedMarkText = obj.optString("deletedMarkText", "удалено")
        if (obj.has("translucentDeletedMessages")) translucentDeletedMessages = obj.optBoolean("translucentDeletedMessages", false)
        if (obj.has("allowSaveProtected")) allowSaveProtected = obj.optBoolean("allowSaveProtected", true)
        if (obj.has("saveTtlMedia")) saveTtlMedia = obj.optBoolean("saveTtlMedia", true)
        if (obj.has("historyRetentionDays")) historyRetentionDays = obj.optInt("historyRetentionDays", 0)
        if (obj.has("historyMaxSizeMb")) historyMaxSizeMb = obj.optInt("historyMaxSizeMb", 0)
        if (obj.has("botPrivacyUserId")) botPrivacyUserId = obj.optLong("botPrivacyUserId", 0L)
        if (obj.has("botPrivacyAlwaysAsk")) botPrivacyAlwaysAsk = obj.optBoolean("botPrivacyAlwaysAsk", false)
        if (obj.has("showOwnLastSeen")) showOwnLastSeen = obj.optBoolean("showOwnLastSeen", false)
        obj.optJSONArray("exemptDialogs")?.let { arr ->
            val s = HashSet<Long>()
            for (i in 0 until arr.length()) s.add(arr.optLong(i))
            setGhostExemptDialogs(s)
        }
        obj.optJSONArray("exemptFolders")?.let { arr ->
            val s = HashSet<Int>()
            for (i in 0 until arr.length()) s.add(arr.optInt(i))
            setGhostExemptFolders(s)
        }
        clearGhostTimer()
        if (obj.has("ghostModeEnabled")) ghostModeEnabled = obj.optBoolean("ghostModeEnabled", false)
    }
}
