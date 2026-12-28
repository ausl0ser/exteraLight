/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import org.telegram.messenger.FileLog

/**
 * Local NotificationListenerService that grants access to active MediaSessions.
 *
 * Notifications themselves are deliberately filtered out in the manifest (disabled_filter_types), so
 * the service never sees other apps' notification content. Track changes are observed through
 * MediaController callbacks instead, which work in the background and on Android 12+.
 */
class ExteraLightMediaListenerService : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private val callbacks = HashMap<MediaController, MediaController.Callback>()
    private var manager: MediaSessionManager? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        rebind(controllers)
        notifyChanged()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val msm = getSystemService(MediaSessionManager::class.java) ?: return
            manager = msm
            val cn = ComponentName(this, ExteraLightMediaListenerService::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn, handler)
            rebind(msm.getActiveSessions(cn))
            notifyChanged()
        } catch (t: Throwable) {
            FileLog.e("ExteraLightMediaListener: connect failed", t)
        }
    }

    override fun onListenerDisconnected() {
        release()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun release() {
        try {
            manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Throwable) {
        }
        manager = null
        for ((controller, cb) in callbacks) {
            try {
                controller.unregisterCallback(cb)
            } catch (_: Throwable) {
            }
        }
        callbacks.clear()
    }

    private fun rebind(controllers: List<MediaController>?) {
        val current = controllers.orEmpty()
        val iterator = callbacks.entries.iterator()
        while (iterator.hasNext()) {
            val (controller, cb) = iterator.next()
            if (current.none { it.sessionToken == controller.sessionToken }) {
                try {
                    controller.unregisterCallback(cb)
                } catch (_: Throwable) {
                }
                iterator.remove()
            }
        }
        for (controller in current) {
            if (callbacks.keys.any { it.sessionToken == controller.sessionToken }) continue
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = notifyChanged()
                override fun onMetadataChanged(metadata: MediaMetadata?) = notifyChanged()
                override fun onSessionDestroyed() {
                    callbacks.remove(controller)
                    try {
                        controller.unregisterCallback(this)
                    } catch (_: Throwable) {
                    }
                    notifyChanged()
                }
            }
            try {
                controller.registerCallback(cb, handler)
                callbacks[controller] = cb
            } catch (_: Throwable) {
            }
        }
    }

    private fun notifyChanged() {
        if (NowPlayingManager.syncBioEnabled) {
            NowPlayingManager.syncCurrentTrackToBioIfEnabled(force = false)
        }
    }
}
