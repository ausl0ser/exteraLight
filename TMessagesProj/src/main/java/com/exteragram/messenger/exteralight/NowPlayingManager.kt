/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.tl.TL_account

data class NowPlayingTrack(
    val title: String,
    val artist: String,
    val album: String,
    val packageName: String,
    val isPlaying: Boolean,
    val artwork: Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
) {
    fun formattedText(): String {
        return if (artist.isNotBlank() && title.isNotBlank()) {
            "🎵 $artist — $title"
        } else if (title.isNotBlank()) {
            "🎵 $title"
        } else {
            "🎵 $artist"
        }
    }
}

object NowPlayingManager {

    private const val PREFS_NAME = "exteralight_now_playing"
    private const val KEY_SYNC_BIO = "sync_bio_enabled"
    private const val KEY_ORIGINAL_BIO_LEGACY = "original_bio"
    private const val KEY_HAS_SAVED_BIO_LEGACY = "has_saved_bio"
    private const val KEY_ORIGINAL_BIO = "original_bio_"
    private const val KEY_HAS_SAVED_BIO = "has_saved_bio_"

    private val prefs by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private const val SYNC_RATE_LIMIT_MS = 8_000L
    private const val MAX_LOAD_FULL_USER_ATTEMPTS = 5

    /** Bio text last written by this manager, per account. */
    private val lastSyncedBioTextByAccount = java.util.concurrent.ConcurrentHashMap<Int, String>()

    /** Last updateProfile timestamp per account (rate-limit 8s). */
    private val lastBioSyncAtMsByAccount = java.util.concurrent.ConcurrentHashMap<Int, Long>()

    /** Sync generation counter per account to discard stale network callbacks. */
    private val bioSyncGenByAccount = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.atomic.AtomicInteger>()

    /** Prevents parallel duplicate restore requests per account. */
    private val inFlightRestoreByAccount = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.atomic.AtomicBoolean>()

    /** Retries counter for loadFullUser per account, reset when track changes. */
    private val loadFullUserAttemptsByAccount = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    /** Last seen formatted track per account to reset loadFullUser retry budget. */
    private val lastTrackKeyByAccount = java.util.concurrent.ConcurrentHashMap<Int, String>()

    @Volatile
    private var lastActiveAccount: Int = -1

    private val pendingSync = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun nextSyncGen(account: Int): Int {
        var counter = bioSyncGenByAccount[account]
        if (counter == null) {
            val created = java.util.concurrent.atomic.AtomicInteger(0)
            counter = bioSyncGenByAccount.putIfAbsent(account, created) ?: created
        }
        return counter.incrementAndGet()
    }

    private fun currentSyncGen(account: Int): Int =
        bioSyncGenByAccount[account]?.get() ?: 0

    private fun getInFlightRestore(account: Int): java.util.concurrent.atomic.AtomicBoolean {
        var flag = inFlightRestoreByAccount[account]
        if (flag == null) {
            val created = java.util.concurrent.atomic.AtomicBoolean(false)
            flag = inFlightRestoreByAccount.putIfAbsent(account, created) ?: created
        }
        return flag
    }

    private fun updateCachedUserAboutOnUi(account: Int, about: String) {
        AndroidUtilities.runOnUIThread {
            try {
                val selfId = UserConfig.getInstance(account).getClientUserId()
                if (selfId == 0L) return@runOnUIThread
                AccountInstance.getInstance(account).messagesController.getUserFull(selfId)?.about = about
            } catch (_: Throwable) {
            }
        }
    }

    private fun originalBioKey(account: Int): String = KEY_ORIGINAL_BIO + account

    private fun hasSavedBioKey(account: Int): String = KEY_HAS_SAVED_BIO + account

    /** Moves the pre-multi-account value to the account that is active right now. */
    private fun migrateLegacyBio(account: Int) {
        try {
            if (!prefs.getBoolean(KEY_HAS_SAVED_BIO_LEGACY, false)) return
            if (!prefs.contains(hasSavedBioKey(account))) {
                prefs.edit()
                    .putString(originalBioKey(account), prefs.getString(KEY_ORIGINAL_BIO_LEGACY, "") ?: "")
                    .putBoolean(hasSavedBioKey(account), true)
                    .apply()
            }
            prefs.edit().remove(KEY_HAS_SAVED_BIO_LEGACY).remove(KEY_ORIGINAL_BIO_LEGACY).apply()
        } catch (_: Throwable) {
        }
    }

    private fun hasSavedBio(account: Int): Boolean {
        migrateLegacyBio(account)
        return prefs.getBoolean(hasSavedBioKey(account), false)
    }

    private fun clearSavedBio(account: Int) {
        prefs.edit().remove(hasSavedBioKey(account)).remove(originalBioKey(account)).apply()
    }

    var syncBioEnabled: Boolean
        get() = prefs.getBoolean(KEY_SYNC_BIO, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SYNC_BIO, value).apply()
            if (!value) {
                restoreOriginalBioIfNeeded()
            } else {
                syncCurrentTrackToBioIfEnabled(force = true)
            }
        }

    fun isNotificationAccessGranted(context: Context = ApplicationLoader.applicationContext): Boolean {
        return try {
            androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        } catch (_: Throwable) {
            false
        }
    }

    fun openNotificationAccessSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (t: Throwable) {
            FileLog.e("NowPlayingManager: cannot open notification listener settings", t)
        }
    }

    private fun getActiveController(context: Context = ApplicationLoader.applicationContext): MediaController? {
        if (!isNotificationAccessGranted(context)) return null
        return try {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
            val cn = ComponentName(context, ExteraLightMediaListenerService::class.java)
            val controllers = msm.getActiveSessions(cn)
            if (controllers.isNullOrEmpty()) return null
            controllers.firstOrNull {
                val st = it.playbackState?.state
                st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
            } ?: controllers.firstOrNull { it.metadata != null }
        } catch (t: Throwable) {
            FileLog.e("NowPlayingManager: getActiveController failed", t)
            null
        }
    }

    fun getCurrentTrack(includeArtwork: Boolean = false): NowPlayingTrack? {
        val ctrl = getActiveController() ?: return null
        val meta = ctrl.metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val album = meta.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        if (title.isBlank() && artist.isBlank()) return null
        val state = ctrl.playbackState?.state
        val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        val art = if (includeArtwork) {
            meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        } else null
        val durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)
        val positionMs = computePositionMs(ctrl.playbackState, durationMs)
        return NowPlayingTrack(
            title = title.trim(),
            artist = artist.trim(),
            album = album.trim(),
            packageName = ctrl.packageName ?: "",
            isPlaying = playing,
            artwork = art,
            durationMs = durationMs,
            positionMs = positionMs,
        )
    }

    fun getCurrentPositionMs(): Long {
        val ctrl = getActiveController() ?: return 0L
        val durationMs = ctrl.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        return computePositionMs(ctrl.playbackState, durationMs)
    }

    private fun computePositionMs(playbackState: PlaybackState?, durationMs: Long): Long {
        if (playbackState == null) return 0L
        val base = playbackState.position.coerceAtLeast(0L)
        val computed = if (playbackState.state == PlaybackState.STATE_PLAYING && playbackState.lastPositionUpdateTime > 0L) {
            val elapsed = (SystemClock.elapsedRealtime() - playbackState.lastPositionUpdateTime).coerceAtLeast(0L)
            base + (elapsed * playbackState.playbackSpeed.coerceAtLeast(0f)).toLong()
        } else {
            base
        }
        return if (durationMs > 0L) computed.coerceAtMost(durationMs) else computed
    }

    fun togglePlayPause(): Boolean {
        val ctrl = getActiveController() ?: return false
        return try {
            val state = ctrl.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) {
                ctrl.transportControls.pause()
            } else {
                ctrl.transportControls.play()
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun skipNext(): Boolean {
        val ctrl = getActiveController() ?: return false
        return try {
            ctrl.transportControls.skipToNext()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun skipPrevious(): Boolean {
        val ctrl = getActiveController() ?: return false
        return try {
            ctrl.transportControls.skipToPrevious()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun sendCurrentTrackToDialog(account: Int, dialogId: Long): NowPlayingTrack? {
        val track = getCurrentTrack(includeArtwork = false) ?: return null
        val text = track.formattedText()
        AndroidUtilities.runOnUIThread {
            val params = SendMessagesHelper.SendMessageParams.of(text, dialogId, null, null, null, true, null, null, null, true, 0, 0, null, false)
            SendMessagesHelper.getInstance(account).sendMessage(params)
        }
        return track
    }

    fun sendCurrentTrackToSavedMessages(account: Int = UserConfig.selectedAccount): NowPlayingTrack? {
        val selfId = UserConfig.getInstance(account).getClientUserId()
        if (selfId == 0L) return null
        return sendCurrentTrackToDialog(account, selfId)
    }

    fun syncCurrentTrackToBioIfEnabled(force: Boolean = false) {
        if (!syncBioEnabled) return
        val account = UserConfig.selectedAccount
        val prevAccount = lastActiveAccount
        if (prevAccount != -1 && prevAccount != account) {
            restoreOriginalBioForAccount(prevAccount, force = false)
        }
        lastActiveAccount = account
        if (!UserConfig.getInstance(account).isClientActivated) return

        val track = getCurrentTrack(includeArtwork = false)
        if (track == null || !track.isPlaying) {
            loadFullUserAttemptsByAccount.remove(account)
            lastTrackKeyByAccount.remove(account)
            restoreOriginalBioIfNeeded()
            return
        }

        val maxLen = if (UserConfig.getInstance(account).isPremium) 140 else 70
        val newBio = track.formattedText().take(maxLen)
        if (lastTrackKeyByAccount[account] != newBio) {
            lastTrackKeyByAccount[account] = newBio
            loadFullUserAttemptsByAccount.remove(account)
        }
        if (!force && newBio == lastSyncedBioTextByAccount[account]) return

        val now = System.currentTimeMillis()
        val lastAt = lastBioSyncAtMsByAccount[account] ?: 0L
        if (!force && now - lastAt < SYNC_RATE_LIMIT_MS) {
            // The limit is shared with the restore below: retry after it expires, otherwise a track that
            // stops shortly after it started would leave its text in the bio.
            schedulePendingSync((SYNC_RATE_LIMIT_MS - (now - lastAt)) + 500L)
            return
        }

        val mc = AccountInstance.getInstance(account).messagesController
        val selfId = UserConfig.getInstance(account).getClientUserId()
        val full = mc.getUserFull(selfId)
        if (full == null) {
            // Profile is not in memory yet: never guess an empty bio, it would be written back later.
            val attempts = loadFullUserAttemptsByAccount[account] ?: 0
            if (attempts < MAX_LOAD_FULL_USER_ATTEMPTS) {
                loadFullUserAttemptsByAccount[account] = attempts + 1
                AndroidUtilities.runOnUIThread {
                    try {
                        val user = AccountInstance.getInstance(account).messagesController.getUser(selfId)
                        if (user != null) {
                            AccountInstance.getInstance(account).messagesController.loadFullUser(user, 0, false)
                        }
                    } catch (_: Throwable) {
                    }
                }
                schedulePendingSync()
            }
            return
        }
        loadFullUserAttemptsByAccount.remove(account)
        val curAbout = full.about ?: ""
        if (!curAbout.startsWith("🎵 ")) {
            val saved = prefs.getString(originalBioKey(account), null)
            if (!hasSavedBio(account) || saved == null ||
                (curAbout != saved && curAbout != lastSyncedBioTextByAccount[account])
            ) {
                // First sync, or the user edited the bio by hand while sync was on: keep the latest text.
                prefs.edit()
                    .putString(originalBioKey(account), curAbout)
                    .putBoolean(hasSavedBioKey(account), true)
                    .apply()
            }
        } else if (!hasSavedBio(account)) {
            // The bio already holds a track text from an earlier run but nothing was saved: do not
            // treat it as the original and do not touch it until a real bio can be restored.
            return
        }

        lastBioSyncAtMsByAccount[account] = now
        val gen = nextSyncGen(account)
        updateAccountAbout(account, newBio) { ok ->
            if (currentSyncGen(account) != gen) return@updateAccountAbout
            if (ok) {
                lastSyncedBioTextByAccount[account] = newBio
                updateCachedUserAboutOnUi(account, newBio)
            }
        }
    }

    private fun schedulePendingSync(delayMs: Long = 8_500L) {
        if (!pendingSync.compareAndSet(false, true)) return
        AndroidUtilities.runOnUIThread({
            pendingSync.set(false)
            if (syncBioEnabled) {
                val active = UserConfig.selectedAccount
                for (acc in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                    if (acc != active && hasSavedBio(acc)) {
                        restoreOriginalBioForAccount(acc, force = false)
                    }
                }
                syncCurrentTrackToBioIfEnabled(force = false)
            } else {
                restoreOriginalBioIfNeeded()
            }
        }, delayMs.coerceAtLeast(1_000L))
    }

    fun restoreOriginalBioIfNeeded() {
        for (acc in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            restoreOriginalBioForAccount(acc, force = false)
        }
    }

    private fun restoreOriginalBioForAccount(acc: Int, force: Boolean) {
        if (!UserConfig.getInstance(acc).isClientActivated) return
        if (!hasSavedBio(acc)) return
        val orig = prefs.getString(originalBioKey(acc), null)
        if (orig == null) {
            // Clear stale has_saved_bio_<acc> flag if the saved original text is missing.
            clearSavedBio(acc)
            lastSyncedBioTextByAccount.remove(acc)
            return
        }
        val inFlight = getInFlightRestore(acc)
        if (inFlight.get()) return
        val now = System.currentTimeMillis()
        val lastAt = lastBioSyncAtMsByAccount[acc] ?: 0L
        if (!force && now - lastAt < SYNC_RATE_LIMIT_MS) {
            schedulePendingSync((SYNC_RATE_LIMIT_MS - (now - lastAt)) + 500L)
            return
        }
        if (!inFlight.compareAndSet(false, true)) return
        lastBioSyncAtMsByAccount[acc] = now
        lastSyncedBioTextByAccount.remove(acc)
        val gen = nextSyncGen(acc)
        // The saved bio is dropped only after Telegram confirmed the request; on a network error it
        // stays, so the next attempt can restore it again.
        updateAccountAbout(acc, orig) { ok ->
            inFlight.set(false)
            if (currentSyncGen(acc) != gen) return@updateAccountAbout
            if (ok) {
                clearSavedBio(acc)
                updateCachedUserAboutOnUi(acc, orig)
            }
        }
    }

    private fun updateAccountAbout(account: Int, about: String, onDone: ((Boolean) -> Unit)? = null) {
        try {
            val req = TL_account.updateProfile().apply {
                flags = 4
                this.about = about
            }
            ConnectionsManager.getInstance(account).sendRequest(req) { _, error ->
                onDone?.invoke(error == null)
            }
        } catch (t: Throwable) {
            FileLog.e("NowPlayingManager: updateAccountAbout failed", t)
            onDone?.invoke(false)
        }
    }
}
