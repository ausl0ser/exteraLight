/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.badges

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import com.exteragram.messenger.api.dto.BadgeDTO
import com.exteragram.messenger.badges.BadgesController
import com.exteragram.messenger.exterabox.ExteraBoxController
import com.exteragram.messenger.exteralight.ExteraCryptoHelper
import com.exteragram.messenger.utils.network.ExteraHttpClient
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.Emoji
import org.telegram.messenger.FileLog
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AnimatedEmojiDrawable
import org.telegram.ui.Components.Bulletin
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ForegroundDetector
import java.net.Proxy
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

data class ExtraBadgeRecord(
    val id: Long,
    val documentId: Long = 0L,
    val emoji: String? = null,
    val text: String? = null,
    val buttonText: String? = null,
    val buttonUrl: String? = null
) {
    @Transient
    var isRemote: Boolean = false

    @Transient
    private var cachedDto: BadgeDTO? = null

    fun hasVisual(): Boolean = documentId != 0L || !emoji.isNullOrBlank()

    fun toBadgeDto(): BadgeDTO = cachedDto ?: BadgeDTO(
        documentId = documentId,
        text = text,
        emoji = emoji
    ).also { cachedDto = it }
}

data class ExtraBadgesPersistedState(
    var enabled: Boolean = true,
    var overrideNative: Boolean = true,
    var apiUrl: String = ExteraLightBadgesController.DEFAULT_API_URL,
    var apiToken: String = "",
    var lastSyncMs: Long = 0L,
    var lastSyncError: String? = null,
    var etag: String? = null,
    var remoteBadges: MutableList<ExtraBadgeRecord> = mutableListOf(),
    var localBadges: MutableList<ExtraBadgeRecord> = mutableListOf()
)

object ExteraLightBadgesController {

    interface StateListener {
        fun onExtraBadgesUpdated()
    }

    val DEFAULT_API_URL: String = BuildConfig.EXTERA_BADGES_API_URL
    val BADGES_ADMIN_USER_ID: Long = BuildConfig.EXTERA_BADGES_ADMIN_ID

    @JvmStatic
    fun isBadgesAdmin(account: Int): Boolean {
        if (BADGES_ADMIN_USER_ID <= 0L) return false
        return try {
            UserConfig.getInstance(account).clientUserId == BADGES_ADMIN_USER_ID
        } catch (_: Throwable) {
            false
        }
    }

    private const val PREFS_NAME = "exteralight_badges_prefs"
    private const val KEY_STATE = "state_json"
    private const val MAX_RESPONSE_BYTES = 1 * 1024 * 1024
    private const val MAX_REMOTE_BADGES = 5000
    private const val AUTO_REFRESH_INTERVAL_MS = 30 * 60_000L

    private val gson = Gson()
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ExteraBadges").apply { isDaemon = true }
    }
    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ExteraBadgesIo").apply { isDaemon = true }
    }
    private val savePending = AtomicBoolean(false)
    private val listeners = CopyOnWriteArraySet<StateListener>()
    private val stateLock = Any()
    private val ioWriteLock = Any()
    private var stateRevision: Long = 0L
    private var lastWrittenRevision: Long = -1L
    private val lifecycleRegistered = AtomicBoolean(false)

    private val remoteMap = ConcurrentHashMap<Long, ExtraBadgeRecord>()
    private val localMap = ConcurrentHashMap<Long, ExtraBadgeRecord>()

    private var state = ExtraBadgesPersistedState()
    @Volatile
    private var loaded = false
    @Volatile
    private var loadFailed = false

    @Volatile
    private var enabledCached: Boolean = true

    @Volatile
    private var overrideNativeCached: Boolean = true

    @Volatile
    var isSyncing: Boolean = false
        private set

    private val syncInProgress = AtomicBoolean(false)

    @Volatile
    private var lastSyncAttemptElapsedMs: Long = 0L

    @Volatile
    private var consecutiveFailures: Int = 0

    @Volatile
    private var lastBodySha256: String? = null

    private val syncTicker: Runnable = object : Runnable {
        override fun run() {
            val detector = ForegroundDetector.getInstance()
            if (detector != null && detector.isBackground) {
                return
            }
            val self = this
            executor.execute {
                ensureLoaded()
                val shouldSync = synchronized(stateLock) { state.enabled && state.apiUrl.isNotBlank() }
                if (shouldSync) {
                    syncFromServerAsync(silentIfUnchanged = true)
                    AndroidUtilities.runOnUIThread {
                        val det = ForegroundDetector.getInstance()
                        if (det == null || !det.isBackground) {
                            AndroidUtilities.cancelRunOnUIThread(self)
                            AndroidUtilities.runOnUIThread(self, nextRefreshDelayMs())
                        }
                    }
                }
            }
        }
    }

    private fun nextRefreshDelayMs(): Long {
        if (consecutiveFailures <= 0) return AUTO_REFRESH_INTERVAL_MS
        val backoff = 30_000L shl min(consecutiveFailures - 1, 6)
        return backoff.coerceAtMost(AUTO_REFRESH_INTERVAL_MS)
    }

    private fun startSyncTicker() {
        AndroidUtilities.cancelRunOnUIThread(syncTicker)
        AndroidUtilities.runOnUIThread(syncTicker, nextRefreshDelayMs())
    }

    private fun stopSyncTicker() {
        AndroidUtilities.cancelRunOnUIThread(syncTicker)
    }

    private fun isValidPublicHttpsUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase()?.trimEnd('.')?.trim('[', ']') ?: return false
        if (host.isBlank()) return false
        return !ExteraBoxController.isBlockedOrLocalHost(host)
    }

    private val httpClient: OkHttpClient by lazy {
        ExteraHttpClient.client.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .proxyAuthenticator(okhttp3.Authenticator.NONE)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .dns { hostname ->
                val addrs = okhttp3.Dns.SYSTEM.lookup(hostname)
                val safe = addrs.filter { !ExteraBoxController.isBlockedAddress(it) }
                if (safe.isEmpty()) {
                    throw java.net.UnknownHostException("Blocked local/private address for $hostname")
                }
                safe
            }
            .build()
    }

    private val foregroundListener = object : ForegroundDetector.Listener {
        override fun onBecameForeground() {
            executor.execute {
                ensureLoaded()
                val url = synchronized(stateLock) {
                    if (state.enabled && state.apiUrl.isNotBlank()) state.apiUrl else ""
                }
                if (url.isNotBlank()) {
                    val last = synchronized(stateLock) { state.lastSyncMs }
                    if (System.currentTimeMillis() - last >= AUTO_REFRESH_INTERVAL_MS) {
                        syncFromServerAsync(silentIfUnchanged = true)
                    }
                    AndroidUtilities.runOnUIThread { startSyncTicker() }
                }
            }
        }

        override fun onBecameBackground() {
            stopSyncTicker()
        }
    }

    fun addListener(listener: StateListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: StateListener) {
        listeners.remove(listener)
    }

    fun init() {
        ensureLifecycleRegistered()
        executor.execute {
            ensureLoaded()
            val shouldSync = synchronized(stateLock) { state.enabled && state.apiUrl.isNotBlank() }
            if (shouldSync) {
                syncFromServerAsync(silentIfUnchanged = true)
                startSyncTicker()
            }
        }
    }

    private fun ensureLifecycleRegistered() {
        if (lifecycleRegistered.get()) return
        val detector = ForegroundDetector.getInstance() ?: return
        if (lifecycleRegistered.compareAndSet(false, true)) {
            detector.addListener(foregroundListener)
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        var needsMigrationSave = false
        synchronized(stateLock) {
            if (loaded) return
            try {
                val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val raw = prefs.getString(KEY_STATE, null)
                when (val res = ExteraCryptoHelper.decryptStrict(raw)) {
                    is ExteraCryptoHelper.DecryptResult.Ok -> {
                        val parsed = gson.fromJson(res.value, ExtraBadgesPersistedState::class.java)
                        if (parsed != null) {
                            val safeApiUrl: String? = parsed.apiUrl
                            val safeToken: String? = parsed.apiToken
                            if (safeApiUrl.isNullOrBlank() && DEFAULT_API_URL.isNotBlank()) {
                                parsed.apiUrl = DEFAULT_API_URL
                                parsed.etag = null
                                parsed.lastSyncError = null
                                needsMigrationSave = true
                            }
                            if (safeToken == null) parsed.apiToken = ""
                            if (parsed.remoteBadges == null) parsed.remoteBadges = mutableListOf()
                            if (parsed.localBadges == null) parsed.localBadges = mutableListOf()
                            parsed.remoteBadges.forEach { it.isRemote = true }
                            state = parsed
                        }
                    }
                    is ExteraCryptoHelper.DecryptResult.Empty -> {
                        state = ExtraBadgesPersistedState()
                    }
                    is ExteraCryptoHelper.DecryptResult.Error -> {
                        FileLog.e("ExteraLightBadges: decrypt failed, preserving existing prefs", res.cause)
                        loadFailed = true
                        state = ExtraBadgesPersistedState()
                    }
                }
            } catch (e: Exception) {
                FileLog.e("ExteraLightBadges: failed to load state", e)
                loadFailed = true
                state = ExtraBadgesPersistedState()
            }
            rebuildMapsLocked()
            if (needsMigrationSave) {
                stateRevision++
            }
            loaded = true
        }
        if (needsMigrationSave) {
            saveState()
        }
    }

    private fun tryRecoverLoadFailedLocked() {
        if (!loadFailed) return
        try {
            val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_STATE, null)
            if (raw.isNullOrBlank()) {
                loadFailed = false
            } else if (ExteraCryptoHelper.decryptStrict(raw) is ExteraCryptoHelper.DecryptResult.Ok) {
                loadFailed = false
            } else {
                // The stored state can no longer be decrypted (keystore key is gone). Keep a copy and
                // start fresh, otherwise every later change would be dropped by saveStateSync().
                prefs.edit().putString("state_json_corrupt", raw).remove(KEY_STATE).commit()
                loadFailed = false
            }
        } catch (_: Throwable) {
        }
    }

    private fun rebuildMapsLocked() {
        enabledCached = state.enabled
        overrideNativeCached = state.overrideNative
        remoteMap.clear()
        localMap.clear()
        state.remoteBadges.forEach { rec ->
            rec.isRemote = true
            if (rec.id != 0L && rec.hasVisual()) {
                remoteMap[rec.id] = rec
            }
        }
        state.localBadges.forEach { rec ->
            rec.isRemote = false
            if (rec.id != 0L && rec.hasVisual()) {
                localMap[rec.id] = rec
            }
        }
    }

    private fun saveState() {
        if (savePending.compareAndSet(false, true)) {
            ioExecutor.execute {
                savePending.set(false)
                saveStateSync()
            }
        }
    }

    private fun saveStateSync() {
        val json: String
        val revision: Long
        synchronized(stateLock) {
            if (loadFailed) return
            revision = stateRevision
            json = gson.toJson(state)
        }
        synchronized(ioWriteLock) {
            if (revision < lastWrittenRevision) return
            try {
                val encrypted = ExteraCryptoHelper.encryptStrict(json) ?: return
                val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putString(KEY_STATE, encrypted).apply()
                lastWrittenRevision = revision
            } catch (e: Exception) {
                FileLog.e("ExteraLightBadges: failed to save state", e)
            }
        }
    }

    private fun notifyAllChanged() {
        AndroidUtilities.runOnUIThread {
            BadgesController.notifyBadgesChanged()
            listeners.forEach { it.onExtraBadgesUpdated() }
        }
    }

    fun isEnabled(): Boolean {
        if (!loaded && Looper.myLooper() != Looper.getMainLooper()) {
            ensureLoaded()
        }
        return enabledCached
    }

    fun isOverrideNative(): Boolean {
        if (!loaded && Looper.myLooper() != Looper.getMainLooper()) {
            ensureLoaded()
        }
        return overrideNativeCached
    }

    fun getSnapshot(): ExtraBadgesPersistedState {
        ensureLoaded()
        synchronized(stateLock) {
            return ExtraBadgesPersistedState(
                enabled = state.enabled,
                overrideNative = state.overrideNative,
                apiUrl = state.apiUrl,
                apiToken = state.apiToken,
                lastSyncMs = state.lastSyncMs,
                lastSyncError = state.lastSyncError,
                remoteBadges = state.remoteBadges.map { it.copy() }.toMutableList(),
                localBadges = state.localBadges.map { it.copy() }.toMutableList()
            )
        }
    }

    fun setEnabled(enabled: Boolean) {
        ensureLoaded()
        synchronized(stateLock) {
            tryRecoverLoadFailedLocked()
            state.enabled = enabled
            enabledCached = enabled
            stateRevision++
        }
        saveState()
        notifyAllChanged()
        if (enabled && synchronized(stateLock) { state.apiUrl.isNotBlank() }) {
            syncFromServerAsync()
        }
    }

    fun setOverrideNative(overrideNative: Boolean) {
        ensureLoaded()
        synchronized(stateLock) {
            tryRecoverLoadFailedLocked()
            state.overrideNative = overrideNative
            overrideNativeCached = overrideNative
            stateRevision++
        }
        saveState()
        notifyAllChanged()
    }

    fun setServerConfig(apiUrl: String, apiToken: String) {
        ensureLoaded()
        synchronized(stateLock) {
            tryRecoverLoadFailedLocked()
            val newUrl = apiUrl.trim().take(512)
            if (state.apiUrl != newUrl) {
                state.etag = null
                lastBodySha256 = null
            }
            state.apiUrl = newUrl
            state.apiToken = apiToken.trim().take(512)
            state.lastSyncError = null
            stateRevision++
        }
        consecutiveFailures = 0
        saveState()
        notifyAllChanged()
    }

    @JvmOverloads
    fun upsertLocalBadge(record: ExtraBadgeRecord, replaceId: Long? = null) {
        ensureLoaded()
        if (record.id == 0L || !record.hasVisual()) return
        val sanitized = record.copy(
            buttonUrl = record.buttonUrl?.trim()?.take(512)?.takeIf { isSafeBadgeUrl(it) }
        ).apply { isRemote = false }
        synchronized(stateLock) {
            tryRecoverLoadFailedLocked()
            state.localBadges.removeAll { it.id == sanitized.id || (replaceId != null && it.id == replaceId) }
            state.localBadges.add(0, sanitized)
            rebuildMapsLocked()
            stateRevision++
        }
        saveState()
        notifyAllChanged()
    }

    fun removeLocalBadge(id: Long) {
        ensureLoaded()
        synchronized(stateLock) {
            tryRecoverLoadFailedLocked()
            state.localBadges.removeAll { it.id == id }
            rebuildMapsLocked()
            stateRevision++
        }
        saveState()
        notifyAllChanged()
    }

    fun getEntry(id: Long, isUser: Boolean = true): ExtraBadgeRecord? {
        if (!loaded) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                executor.execute { ensureLoaded() }
                return null
            }
            ensureLoaded()
        }
        if (!enabledCached || id == 0L) return null
        localMap[id]?.let { return it }
        remoteMap[id]?.let { return it }
        if (!isUser && id > 0L) {
            localMap[-id]?.let { return it }
            remoteMap[-id]?.let { return it }
        }
        return null
    }

    fun getBadge(id: Long, isUser: Boolean): BadgeDTO? {
        return getEntry(id, isUser)?.toBadgeDto()
    }

    fun hasBadge(id: Long, isUser: Boolean = true): Boolean {
        return getEntry(id, isUser) != null
    }

    fun syncFromServerAsync(silentIfUnchanged: Boolean = false, onDone: ((Int, String?) -> Unit)? = null) {
        ensureLoaded()
        val url: String
        val token: String
        val prevEtag: String?
        synchronized(stateLock) {
            url = state.apiUrl.trim()
            token = state.apiToken.trim()
            prevEtag = state.etag
        }
        if (url.isEmpty()) {
            if (!silentIfUnchanged) {
                AndroidUtilities.runOnUIThread { onDone?.invoke(0, "Укажите URL сервера") }
            }
            return
        }
        if (!isValidPublicHttpsUrl(url)) {
            val err = "Разрешён только защищённый публичный HTTPS URL"
            synchronized(stateLock) {
                state.lastSyncError = err
                stateRevision++
            }
            saveState()
            notifyAllChanged()
            AndroidUtilities.runOnUIThread { onDone?.invoke(0, err) }
            return
        }

        if (!syncInProgress.compareAndSet(false, true)) {
            AndroidUtilities.runOnUIThread { onDone?.invoke(remoteMap.size, null) }
            return
        }
        lastSyncAttemptElapsedMs = SystemClock.elapsedRealtime()
        isSyncing = true
        if (!silentIfUnchanged) {
            notifyAllChanged()
        }

        executor.execute {
            try {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", "exteraLight/1.0 (Android)")
                    .header("Accept", "application/json")
                if (!prevEtag.isNullOrBlank()) {
                    reqBuilder.header("If-None-Match", prevEtag)
                }
                if (token.isNotEmpty()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }

                var newEtag: String? = null
                var notModified = false
                val body = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 304) {
                        notModified = true
                        ""
                    } else if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    } else {
                        newEtag = resp.header("ETag")
                        val respBody = resp.body ?: throw IllegalStateException("Пустой ответ")
                        readBoundedBody(respBody, MAX_RESPONSE_BYTES)
                    }
                }

                consecutiveFailures = 0
                if (notModified) {
                    synchronized(stateLock) {
                        state.lastSyncMs = System.currentTimeMillis()
                        state.lastSyncError = null
                        stateRevision++
                    }
                    isSyncing = false
                    syncInProgress.set(false)
                    saveState()
                    if (!silentIfUnchanged) {
                        notifyAllChanged()
                    }
                    AndroidUtilities.runOnUIThread { onDone?.invoke(remoteMap.size, null) }
                    return@execute
                }

                val bodySha = sha256Hex(body)
                val hadError = synchronized(stateLock) { state.lastSyncError != null }
                if (silentIfUnchanged && bodySha == lastBodySha256 && !hadError && lastBodySha256 != null) {
                    synchronized(stateLock) {
                        state.lastSyncMs = System.currentTimeMillis()
                        stateRevision++
                    }
                    isSyncing = false
                    syncInProgress.set(false)
                    saveState()
                    AndroidUtilities.runOnUIThread { onDone?.invoke(remoteMap.size, null) }
                    return@execute
                }
                lastBodySha256 = bodySha

                val parsedRecords = parseRemoteJson(body)
                synchronized(stateLock) {
                    tryRecoverLoadFailedLocked()
                    state.remoteBadges = parsedRecords.toMutableList()
                    state.lastSyncMs = System.currentTimeMillis()
                    state.lastSyncError = null
                    state.etag = newEtag
                    rebuildMapsLocked()
                    stateRevision++
                }
                isSyncing = false
                syncInProgress.set(false)
                saveState()
                notifyAllChanged()
                AndroidUtilities.runOnUIThread { onDone?.invoke(parsedRecords.size, null) }
            } catch (e: Throwable) {
                FileLog.e("ExteraLightBadges: sync failed", e)
                consecutiveFailures++
                val errMsg = e.message ?: "Ошибка синхронизации"
                val prevError = synchronized(stateLock) {
                    val prev = state.lastSyncError
                    state.lastSyncError = errMsg
                    stateRevision++
                    prev
                }
                isSyncing = false
                syncInProgress.set(false)
                if (prevError != errMsg || !silentIfUnchanged) {
                    saveState()
                    notifyAllChanged()
                }
                AndroidUtilities.runOnUIThread { onDone?.invoke(0, errMsg) }
            } finally {
                if (syncInProgress.get()) {
                    isSyncing = false
                    syncInProgress.set(false)
                }
            }
        }
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val hex = CharArray(digest.size * 2)
        val chars = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            hex[i * 2] = chars[v ushr 4]
            hex[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(hex)
    }

    private fun readBoundedBody(body: okhttp3.ResponseBody, maxBytes: Int): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("Ответ превышает ${maxBytes / (1024 * 1024)} МБ")
                }
                out.write(buf, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun parseRemoteJson(rawJson: String): List<ExtraBadgeRecord> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = JsonParser.parseString(trimmed)
        val result = mutableListOf<ExtraBadgeRecord>()

        when {
            root.isJsonArray -> {
                for (el in root.asJsonArray) {
                    if (result.size >= MAX_REMOTE_BADGES) break
                    if (el.isJsonObject) {
                        parseBadgeObject(el.asJsonObject, fallbackId = null)?.let { result.add(it) }
                    }
                }
            }
            root.isJsonObject -> {
                val obj = root.asJsonObject
                val listEl = obj.get("badges") ?: obj.get("data") ?: obj.get("items")
                if (listEl != null && listEl.isJsonArray) {
                    for (el in listEl.asJsonArray) {
                        if (result.size >= MAX_REMOTE_BADGES) break
                        if (el.isJsonObject) {
                            parseBadgeObject(el.asJsonObject, fallbackId = null)?.let { result.add(it) }
                        }
                    }
                } else if (listEl != null && listEl.isJsonObject) {
                    for ((k, v) in listEl.asJsonObject.entrySet()) {
                        if (result.size >= MAX_REMOTE_BADGES) break
                        val keyId = k.toLongOrNull()
                        if (keyId != null && v.isJsonObject) {
                            parseBadgeObject(v.asJsonObject, fallbackId = keyId)?.let { result.add(it) }
                        }
                    }
                } else {
                    // Direct map { "123456": { ... } }
                    for ((k, v) in obj.entrySet()) {
                        if (result.size >= MAX_REMOTE_BADGES) break
                        val keyId = k.toLongOrNull()
                        if (keyId != null && v.isJsonObject) {
                            parseBadgeObject(v.asJsonObject, fallbackId = keyId)?.let { result.add(it) }
                        }
                    }
                }
            }
        }
        return result
    }

    private fun isSafeBadgeUrl(url: String): Boolean {
        if (url.startsWith("https://", ignoreCase = true)) return true
        if (url.startsWith("tg://", ignoreCase = true)) {
            val lower = url.lowercase()
            return lower.startsWith("tg://resolve") ||
                lower.startsWith("tg://join") ||
                lower.startsWith("tg://addstickers") ||
                lower.startsWith("tg://addemoji") ||
                lower.startsWith("tg://user")
        }
        return false
    }

    private fun parseBadgeObject(obj: JsonObject, fallbackId: Long?): ExtraBadgeRecord? {
        val id = extractLong(obj, "id", "userId", "user_id", "peerId", "peer_id") ?: fallbackId ?: return null
        if (id == 0L) return null
        val docId = extractLong(obj, "documentId", "document_id", "emojiId", "emoji_id") ?: 0L
        val emoji = extractString(obj, "emoji", "icon")?.trim()?.take(16)?.takeIf { it.isNotEmpty() }
        if (docId == 0L && emoji == null) return null

        val text = extractString(obj, "text", "caption", "description")?.trim()?.take(500)
        val buttonText = extractString(obj, "buttonText", "button_text")?.trim()?.take(48)
        val buttonUrl = extractString(obj, "buttonUrl", "button_url", "url")?.trim()?.take(512)
            ?.takeIf { isSafeBadgeUrl(it) }

        return ExtraBadgeRecord(
            id = id,
            documentId = docId,
            emoji = emoji,
            text = text,
            buttonText = buttonText,
            buttonUrl = buttonUrl
        ).apply { isRemote = true }
    }

    private fun extractLong(obj: JsonObject, vararg keys: String): Long? {
        for (k in keys) {
            val el: JsonElement = obj.get(k) ?: continue
            if (el.isJsonPrimitive) {
                val p = el.asJsonPrimitive
                if (p.isNumber) {
                    val raw = runCatching { p.asString.trim() }.getOrNull().orEmpty()
                    raw.toLongOrNull()?.let { return it }
                    if (raw.length <= 20 && '.' in raw && 'e' !in raw && 'E' !in raw) {
                        runCatching { p.asLong }.getOrNull()?.let { return it }
                    }
                }
                if (p.isString) p.asString.trim().toLongOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun extractString(obj: JsonObject, vararg keys: String): String? {
        for (k in keys) {
            val el: JsonElement = obj.get(k) ?: continue
            if (el.isJsonPrimitive && el.asJsonPrimitive.isString) {
                return el.asString
            }
        }
        return null
    }

    @JvmStatic
    @JvmOverloads
    fun showExtraBadgeBulletin(
        fragment: BaseFragment,
        entry: ExtraBadgeRecord,
        displayName: String?,
        resourcesProvider: Theme.ResourcesProvider? = fragment.getResourceProvider(),
        account: Int = fragment.getCurrentAccount(),
        containerLayout: FrameLayout? = null
    ) {
        val rawText = entry.text?.takeIf { it.isNotBlank() } ?: (displayName ?: "exteraLight")
        val formattedText: CharSequence = if (entry.isRemote) {
            rawText.replace("{name}", displayName ?: "exteraLight")
        } else {
            BadgesController.formatBadgeCaption(rawText, displayName, fragment)
        }
        val bulletinFactory = if (containerLayout != null) {
            BulletinFactory.of(containerLayout, resourcesProvider)
        } else {
            BulletinFactory.of(fragment)
        }

        val safeUrl = entry.buttonUrl?.trim()?.takeIf { isSafeBadgeUrl(it) }
        val btnText = entry.buttonText?.takeIf { it.isNotBlank() && safeUrl != null }
        val onButton = if (btnText != null && safeUrl != null) {
            Runnable {
                val ctx = fragment.context ?: return@Runnable
                if (isSafeBadgeUrl(safeUrl)) {
                    Browser.openUrl(ctx, safeUrl)
                }
            }
        } else {
            null
        }

        val bulletin: Bulletin = when {
            entry.documentId != 0L -> {
                bulletinFactory.createEmojiBulletin(
                    AnimatedEmojiDrawable.findDocument(account, entry.documentId),
                    formattedText,
                    btnText,
                    onButton
                )
            }
            !entry.emoji.isNullOrBlank() -> {
                val emojiDrawable = Emoji.getEmojiDrawable(entry.emoji)
                if (emojiDrawable != null) {
                    if (btnText != null && onButton != null) {
                        bulletinFactory.createSimpleBulletin(emojiDrawable, formattedText, btnText, onButton)
                    } else {
                        bulletinFactory.createSimpleBulletin(emojiDrawable, formattedText)
                    }
                } else {
                    if (btnText != null && onButton != null) {
                        bulletinFactory.createSimpleBulletin(R.raw.info, formattedText, btnText, onButton)
                    } else {
                        bulletinFactory.createSimpleBulletin(R.raw.info, formattedText)
                    }
                }
            }
            else -> {
                if (btnText != null && onButton != null) {
                    bulletinFactory.createSimpleBulletin(R.raw.info, formattedText, btnText, onButton)
                } else {
                    bulletinFactory.createSimpleBulletin(R.raw.info, formattedText)
                }
            }
        }
        if (onButton == null) {
            bulletin.wrapContent()
        }
        bulletin.show()
    }

    fun exportStateJsonForBackup(): String {
        ensureLoaded()
        // The server token is a credential and must not travel inside shareable backups.
        return synchronized(stateLock) { gson.toJson(state.copy(apiToken = "", remoteBadges = mutableListOf())) }
    }

    fun importStateJsonFromBackup(json: String): Boolean {
        ensureLoaded()
        return try {
            val parsed = gson.fromJson(json, ExtraBadgesPersistedState::class.java) ?: return false
            val rawLocal: List<ExtraBadgeRecord?>? = parsed.localBadges
            val locals = rawLocal.orEmpty().filterNotNull().filter { it.id != 0L && it.hasVisual() }.take(500).map {
                val btn: String? = it.buttonUrl
                val rawEmoji: String? = it.emoji
                val rawBtnText: String? = it.buttonText
                it.copy(
                    emoji = rawEmoji?.trim()?.take(16)?.takeIf { e -> e.isNotEmpty() },
                    buttonText = rawBtnText?.trim()?.take(48),
                    buttonUrl = btn?.trim()?.take(512)?.takeIf { u -> isSafeBadgeUrl(u) },
                    text = it.text?.take(500)
                )
            }
            val rawUrl: String? = parsed.apiUrl
            val url = rawUrl?.trim()?.take(512)?.takeIf { isValidPublicHttpsUrl(it) } ?: DEFAULT_API_URL
            synchronized(stateLock) {
                tryRecoverLoadFailedLocked()
                val keepToken = state.apiToken
                lastBodySha256 = null
                state = ExtraBadgesPersistedState(
                    enabled = parsed.enabled,
                    overrideNative = parsed.overrideNative,
                    apiUrl = url,
                    apiToken = if (url == state.apiUrl) keepToken else "",
                    remoteBadges = state.remoteBadges,
                    localBadges = locals.toMutableList()
                )
                rebuildMapsLocked()
                stateRevision++
            }
            saveStateSync()
            notifyAllChanged()
            true
        } catch (e: Throwable) {
            FileLog.e("ExteraLightBadges: importStateJsonFromBackup failed", e)
            false
        }
    }
}
