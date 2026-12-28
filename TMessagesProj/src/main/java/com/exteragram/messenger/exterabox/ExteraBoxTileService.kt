/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exterabox

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import org.telegram.messenger.R

@RequiresApi(Build.VERSION_CODES.N)
class ExteraBoxTileService : TileService(), ExteraBoxController.StateListener {

    override fun onStartListening() {
        super.onStartListening()
        ExteraBoxController.getInstance().addListener(this)
        updateTile()
    }

    override fun onStopListening() {
        ExteraBoxController.getInstance().removeListener(this)
        super.onStopListening()
    }

    override fun onExteraBoxStateChanged() {
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        // The tile is reachable from the lock screen: switching the proxy off would expose the real IP.
        if (isLocked) {
            unlockAndRun { toggle() }
        } else {
            toggle()
        }
    }

    private fun toggle() {
        val ctrl = ExteraBoxController.getInstance()
        if (!ctrl.isLoaded()) {
            ctrl.preloadAsync()
            return
        }
        val enabled = ctrl.isEnabledFast()
        if (!enabled && !ctrl.hasNodesFast()) {
            updateTile()
            return
        }
        ctrl.setEnabled(!enabled)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val ctrl = ExteraBoxController.getInstance()
        tile.icon = Icon.createWithResource(this, R.drawable.ic_foreground_solid)
        tile.label = "Monarch"

        // Never touch disk / Keystore on the main thread from the shade: use cached flags only.
        if (!ctrl.isLoaded()) {
            ctrl.preloadAsync()
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "…"
            tile.updateTile()
            return
        }

        val hasNodes = ctrl.hasNodesFast()
        val isPaused = ctrl.isPausedBySystemVpn()
        val isRunning = ctrl.isRunningFast()
        val isConnecting = ctrl.isConnecting
        val enabled = ctrl.isEnabledFast()
        val name = ctrl.getSelectedNodeNameFast()
        val latency = ctrl.getSelectedNodeLatencyFast()

        tile.state = when {
            !hasNodes -> Tile.STATE_UNAVAILABLE
            isPaused -> Tile.STATE_INACTIVE
            isRunning || isConnecting || enabled -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !hasNodes -> "Нет серверов"
                isPaused -> "Пауза (VPN)"
                isConnecting -> "Подключение..."
                isRunning && name != null -> if (latency > 0) "$name · ${latency}ms" else name
                else -> "Выключен"
            }
        }
        tile.updateTile()
    }
}
