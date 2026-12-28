/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.ayulight

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R

@RequiresApi(Build.VERSION_CODES.N)
class AyuGhostTileService : TileService(), NotificationCenter.NotificationCenterDelegate {

    override fun onStartListening() {
        super.onStartListening()
        NotificationCenter.getGlobalInstance().addObserver(this, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
        updateTile()
    }

    override fun onStopListening() {
        NotificationCenter.getGlobalInstance().removeObserver(this, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
        super.onStopListening()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id == AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED) {
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        // Reachable from the lock screen: require unlock before changing privacy mode.
        if (isLocked) {
            unlockAndRun { toggleGhost() }
        } else {
            toggleGhost()
        }
    }

    private fun toggleGhost() {
        AyuLightConfig.toggleGhostMode()
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val active = AyuLightConfig.isGhostModeActive()
        tile.icon = Icon.createWithResource(this, R.drawable.msg_secret)
        tile.label = "Призрак"
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val remain = AyuLightConfig.getGhostTimerRemainingLabel()
            tile.subtitle = when {
                active && remain != null -> "Активен · $remain"
                active -> "Активен"
                else -> "Выключен"
            }
        }
        tile.updateTile()
    }
}
