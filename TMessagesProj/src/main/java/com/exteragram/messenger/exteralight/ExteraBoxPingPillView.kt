/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.exteragram.messenger.exterabox.ExteraBoxController
import com.exteragram.messenger.exterabox.Md3Theme
import com.exteragram.messenger.exterabox.ServerNode
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.LayoutHelper

class ExteraBoxPingPillView(
    context: Context,
    private val resourceProvider: Theme.ResourcesProvider?
) : LinearLayout(context) {

    private val dotView: View
    private val labelView: TextView
    private var dotColor: Int = 0xFF8E918F.toInt()
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var lastText: String? = null
    private var lastDotColor: Int = 0
    private var lastBgColor: Int = 0
    private var lastTextColor: Int = 0
    private var lastStrokeColor: Int = 0

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(AndroidUtilities.dp(9f), AndroidUtilities.dp(4f), AndroidUtilities.dp(9f), AndroidUtilities.dp(4f))

        dotView = object : View(context) {
            override fun onDraw(canvas: Canvas) {
                dotPaint.color = dotColor
                val r = Math.min(width, height) / 2f
                canvas.drawCircle(width / 2f, height / 2f, r, dotPaint)
            }
        }
        labelView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
            typeface = AndroidUtilities.bold()
            maxLines = 1
            includeFontPadding = false
        }

        addView(dotView, LayoutHelper.createLinear(7, 7, 0f, 0f, 5f, 0f))
        addView(labelView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
        Md3Theme.applyPressScale(this)
    }

    fun updateState(): Boolean {
        val ctrl = ExteraBoxController.getInstance()
        if (!ctrl.isLoaded()) {
            ctrl.preloadAsync()
        }
        if (!ctrl.hasNodesFast()) {
            if (visibility != GONE) visibility = GONE
            return false
        }
        if (visibility != VISIBLE) visibility = VISIBLE

        val isRunning = ctrl.isRunning()
        val isConnecting = ctrl.isConnecting
        val isPausedByVpn = ctrl.isPausedBySystemVpn()
        val latency = ctrl.getSelectedNodeLatencyFast()

        val accent = Md3Theme.accent(resourceProvider)
        val newDotColor: Int
        val newText: String
        val containerBg: Int
        val textColor: Int

        when {
            isPausedByVpn -> {
                newDotColor = 0xFF29B6F6.toInt()
                newText = "VPN"
                containerBg = Md3Theme.surfaceContainerHigh(resourceProvider)
                textColor = Md3Theme.textSecondary(resourceProvider)
            }
            isConnecting -> {
                newDotColor = 0xFFFFB74D.toInt()
                newText = "..."
                containerBg = Md3Theme.secondaryContainer(resourceProvider)
                textColor = Md3Theme.onSecondaryContainer(resourceProvider)
            }
            isRunning -> {
                val errorLabel = ServerNode.pingErrorLabel(latency)
                newDotColor = when {
                    latency in 1..149 -> 0xFF4CAF50.toInt()
                    latency in 150..349 -> 0xFFFFB74D.toInt()
                    latency >= 350 -> 0xFFEF5350.toInt()
                    errorLabel != null -> 0xFFEF5350.toInt()
                    else -> 0xFF4CAF50.toInt()
                }
                newText = when {
                    latency > 0 -> "${latency}ms"
                    latency == ServerNode.LATENCY_TESTING -> "..."
                    errorLabel != null -> errorLabel
                    else -> "ON"
                }
                containerBg = Md3Theme.secondaryContainer(resourceProvider)
                textColor = Md3Theme.onSecondaryContainer(resourceProvider)
            }
            else -> {
                newDotColor = 0xFF9E9E9E.toInt()
                newText = if (latency > 0) "${latency}ms" else "OFF"
                containerBg = Md3Theme.surfaceContainerHigh(resourceProvider)
                textColor = Md3Theme.textSecondary(resourceProvider)
            }
        }

        val strokeColor = Md3Theme.tonal(Md3Theme.outlineVariant(resourceProvider), 0.45f)

        if (lastText != newText) {
            lastText = newText
            labelView.text = newText
        }
        if (lastTextColor != textColor) {
            lastTextColor = textColor
            labelView.setTextColor(textColor)
        }
        if (lastBgColor != containerBg || lastStrokeColor != strokeColor) {
            lastBgColor = containerBg
            lastStrokeColor = strokeColor
            background = Md3Theme.makeRippleContainer(
                fill = containerBg,
                topRadiusDp = 14f,
                bottomRadiusDp = 14f,
                strokeColor = strokeColor,
                strokeDp = 1f,
                rippleColor = accent
            )
        }
        if (lastDotColor != newDotColor) {
            lastDotColor = newDotColor
            dotColor = newDotColor
            dotView.invalidate()
        }
        return true
    }
}
