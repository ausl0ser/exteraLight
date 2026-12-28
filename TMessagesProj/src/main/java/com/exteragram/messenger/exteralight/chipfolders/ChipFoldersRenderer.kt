/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.chipfolders

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import androidx.annotation.UiThread
import androidx.core.graphics.ColorUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object ChipFoldersRenderer {

    private const val ANIM_AMPLITUDE = 0.13f

    // Переиспользуемые буферы только для UI-потока (drawChip помечен @UiThread).
    private val rect = RectF()
    private val path = Path()
    private val radii = FloatArray(8)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    @JvmStatic
    fun animWave(progress: Float): Float {
        val speed = ChipFoldersConfig.animSpeed.coerceIn(50, 200) / 100f
        val t = min(1f, max(0f, progress) * speed)
        return if (ChipFoldersConfig.anim == ChipFoldersConfig.ANIM_SPRING) {
            (sin(t * Math.PI * 3.0) * (1f - t)).toFloat()
        } else {
            sin(t * Math.PI).toFloat()
        }
    }

    @JvmStatic
    fun animScaleX(progress: Float): Float {
        val anim = ChipFoldersConfig.anim
        if (anim == ChipFoldersConfig.ANIM_NONE || progress <= 0f || progress >= 1f) return 1f
        val d = animWave(progress) * ANIM_AMPLITUDE
        return when (anim) {
            ChipFoldersConfig.ANIM_JELLY -> 1f + d
            ChipFoldersConfig.ANIM_SQUEEZE -> 1f - d
            ChipFoldersConfig.ANIM_PRESS -> 1f - d
            ChipFoldersConfig.ANIM_SPRING -> 1f + d
            else -> 1f
        }
    }

    @JvmStatic
    fun animScaleY(progress: Float): Float {
        val anim = ChipFoldersConfig.anim
        if (anim == ChipFoldersConfig.ANIM_NONE || progress <= 0f || progress >= 1f) return 1f
        val d = animWave(progress) * ANIM_AMPLITUDE
        return when (anim) {
            ChipFoldersConfig.ANIM_JELLY -> 1f - d * 0.6f
            ChipFoldersConfig.ANIM_SQUEEZE -> 1f + d * 0.6f
            ChipFoldersConfig.ANIM_PRESS -> 1f - d
            ChipFoldersConfig.ANIM_SPRING -> 1f + d
            else -> 1f
        }
    }

    @JvmStatic
    fun cornerRadius(progress: Float, chipHeightPx: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val half = chipHeightPx / 2f
        return when (ChipFoldersConfig.shape) {
            ChipFoldersConfig.SHAPE_CAPSULE -> half
            ChipFoldersConfig.SHAPE_ROUNDED -> min(AndroidUtilities.dpf2(14f), half)
            ChipFoldersConfig.SHAPE_SOFT -> min(AndroidUtilities.dpf2(10f), half)
            ChipFoldersConfig.SHAPE_SQUARE -> min(AndroidUtilities.dpf2(6f), half)
            ChipFoldersConfig.SHAPE_DYNAMIC -> AndroidUtilities.lerp(half, min(AndroidUtilities.dpf2(11f), half), p)
            ChipFoldersConfig.SHAPE_CUSTOM -> {
                val rIn = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusInactive.toFloat()), half)
                val rAct = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusCustomActive.toFloat()), half)
                AndroidUtilities.lerp(rIn, rAct, p)
            }
            else -> half
        }
    }

    @JvmStatic
    fun alphaColor(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun isColorLight(color: Int): Boolean {
        return ColorUtils.calculateLuminance(color or 0xFF000000.toInt()) > 0.5
    }

    private fun getMd3Accent(tabLineColor: Int, resourcesProvider: Theme.ResourcesProvider?): Int {
        val c = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)
        return if (c != 0) c else tabLineColor
    }

    private fun resolveActiveFill(
        state: ChipFoldersState,
        tabLineColor: Int,
        resourcesProvider: Theme.ResourcesProvider?,
    ): Int {
        if (state.md3Colors) {
            return getMd3Accent(tabLineColor, resourcesProvider)
        }
        if (state.colorChipActive != 0) {
            return state.colorChipActive
        }
        val fallbackAlpha = when (state.style) {
            ChipFoldersConfig.STYLE_OUTLINED -> 0.20f
            ChipFoldersConfig.STYLE_GHOST -> 0.13f
            else -> 0.24f
        }
        return alphaColor(tabLineColor, fallbackAlpha)
    }

    private fun resolveCompositedActiveFill(
        state: ChipFoldersState,
        tabLineColor: Int,
        resourcesProvider: Theme.ResourcesProvider?,
    ): Int {
        val activeFill = resolveActiveFill(state, tabLineColor, resourcesProvider)
        var barBg = Theme.getColor(Theme.key_actionBarDefault, resourcesProvider)
        if (Color.alpha(barBg) < 255 || barBg == 0) {
            barBg = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)
        }
        barBg = barBg or 0xFF000000.toInt()
        return ColorUtils.compositeColors(activeFill, barBg)
    }

    private fun resolveActiveTextColor(
        state: ChipFoldersState,
        originalActiveColor: Int,
        tabLineColor: Int,
        resourcesProvider: Theme.ResourcesProvider?,
    ): Int {
        var activeTarget = if (state.md3Colors) {
            val btnText = Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider)
            if (btnText != 0) btnText else Color.WHITE
        } else {
            if (state.colorTextActive != 0) state.colorTextActive else originalActiveColor
        }
        val composited = resolveCompositedActiveFill(state, tabLineColor, resourcesProvider)
        val bgLight = isColorLight(composited)
        val fgLight = isColorLight(activeTarget)
        val fgOpaque = activeTarget or 0xFF000000.toInt()

        if (bgLight && fgLight) {
            activeTarget = when {
                state.colorTextActive != 0 && !isColorLight(state.colorTextActive) -> state.colorTextActive
                tabLineColor != 0 && !isColorLight(tabLineColor) -> tabLineColor or 0xFF000000.toInt()
                originalActiveColor != 0 && !isColorLight(originalActiveColor) -> originalActiveColor
                else -> {
                    val darkText = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider)
                    if (darkText != 0 && !isColorLight(darkText)) darkText else 0xDE000000.toInt()
                }
            }
        } else if (!bgLight && !fgLight && ColorUtils.calculateContrast(fgOpaque, composited) < 3.0) {
            val btnText = Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider)
            activeTarget = when {
                state.colorTextActive != 0 && isColorLight(state.colorTextActive) -> state.colorTextActive
                btnText != 0 && isColorLight(btnText) -> btnText or 0xFF000000.toInt()
                originalActiveColor != 0 && isColorLight(originalActiveColor) -> originalActiveColor
                else -> Color.WHITE
            }
        }
        return activeTarget
    }

    private fun fillRadii(rL: Float, rR: Float) {
        radii[0] = rL
        radii[1] = rL
        radii[2] = rR
        radii[3] = rR
        radii[4] = rR
        radii[5] = rR
        radii[6] = rL
        radii[7] = rL
    }

    @JvmStatic
    fun computeChipTabWidth(
        baseTabWidth: Int,
        counter: Int,
        additionalTabWidth: Int,
    ): Int {
        val preset = ChipFoldersConfig.preset()
        val counterExtra = if (counter > 0) AndroidUtilities.dp(6f) else 0
        val w1 = ((baseTabWidth + AndroidUtilities.dp(preset.textPadding)) * preset.scale).toInt() +
            AndroidUtilities.dp(ChipFoldersConfig.spacingDp()) +
            additionalTabWidth +
            counterExtra
        val w2 = baseTabWidth + AndroidUtilities.dp(14f) + additionalTabWidth + counterExtra
        return max(w1, w2)
    }

    @UiThread
    @JvmStatic
    fun drawChip(
        canvas: Canvas,
        viewWidth: Float,
        viewHeight: Float,
        progress: Float,
        tabIndex: Int,
        tabCount: Int,
        prevProgress: Float,
        nextProgress: Float,
        tabLineColor: Int,
        unactiveColor: Int,
        resourcesProvider: Theme.ResourcesProvider?,
    ) {
        if (viewWidth <= 0f || viewHeight <= 0f) return
        val p = progress.coerceIn(0f, 1f)
        val pp = prevProgress.coerceIn(0f, 1f)
        val np = nextProgress.coerceIn(0f, 1f)

        val chipH = min(ChipFoldersConfig.chipHeightPx().toFloat(), viewHeight)
        val top = (viewHeight - chipH) / 2f
        val bottom = top + chipH
        val halfH = chipH / 2f
        val halfGap = AndroidUtilities.dpf2(ChipFoldersConfig.spacingDp()) / 2f

        val state = ChipFoldersConfig.getState()
        val style = state.style
        val shape = state.shape
        val md3 = state.md3Colors

        val customInactive = state.colorChipInactive
        val activeFill = resolveActiveFill(state, tabLineColor, resourcesProvider)
        val inactiveFill: Int
        val strokeAlpha: Float
        if (md3) {
            when (style) {
                ChipFoldersConfig.STYLE_OUTLINED -> {
                    inactiveFill = alphaColor(tabLineColor, 0f)
                    strokeAlpha = 0.30f
                }
                ChipFoldersConfig.STYLE_GHOST -> {
                    inactiveFill = alphaColor(tabLineColor, 0f)
                    strokeAlpha = 0f
                }
                else -> {
                    inactiveFill = alphaColor(unactiveColor, 0.11f)
                    strokeAlpha = 0f
                }
            }
        } else {
            when (style) {
                ChipFoldersConfig.STYLE_OUTLINED -> {
                    inactiveFill = alphaColor(tabLineColor, 0f)
                    strokeAlpha = 0.30f
                }
                ChipFoldersConfig.STYLE_GHOST -> {
                    inactiveFill = if (customInactive != 0) customInactive else alphaColor(tabLineColor, 0f)
                    strokeAlpha = 0f
                }
                else -> {
                    inactiveFill = if (customInactive != 0) customInactive else alphaColor(unactiveColor, 0.11f)
                    strokeAlpha = 0f
                }
            }
        }

        val currentFill = ColorUtils.blendARGB(inactiveFill, activeFill, p)
        fillPaint.color = currentFill

        val drawStroke = strokeAlpha > 0f && p < 1f
        val strokeW = AndroidUtilities.dpf2(1f)
        if (drawStroke) {
            strokePaint.strokeWidth = strokeW
            val baseStrokeColor = if (md3) unactiveColor else (if (customInactive != 0) customInactive else unactiveColor)
            strokePaint.color = alphaColor(baseStrokeColor, strokeAlpha * (1f - p))
        }

        when (shape) {
            ChipFoldersConfig.SHAPE_EXPRESSIVE -> {
                val rAct = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusActive.toFloat()), halfH)
                val rOut = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusOuter.toFloat()), halfH)
                val rIn = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusInner.toFloat()), halfH)
                val leftBase = if (tabIndex <= 0) rOut else rIn
                val rightBase = if (tabIndex >= tabCount - 1) rOut else rIn
                val rL = AndroidUtilities.lerp(leftBase, rAct, p)
                val rR = AndroidUtilities.lerp(rightBase, rAct, p)

                rect.set(halfGap, top, viewWidth - halfGap, bottom)
                if (rect.width() <= 0f) return
                fillRadii(rL, rR)
                path.rewind()
                path.addRoundRect(rect, radii, Path.Direction.CW)
                if (Color.alpha(currentFill) > 0) {
                    canvas.drawPath(path, fillPaint)
                }
                if (drawStroke) {
                    rect.inset(strokeW / 2f, strokeW / 2f)
                    fillRadii(max(0f, rL - strokeW / 2f), max(0f, rR - strokeW / 2f))
                    path.rewind()
                    path.addRoundRect(rect, radii, Path.Direction.CW)
                    canvas.drawPath(path, strokePaint)
                }
            }
            ChipFoldersConfig.SHAPE_ALTERNATIVE -> {
                val rAct = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusAltActive.toFloat()), halfH)
                val rOut = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusAltOuter.toFloat()), halfH)
                val leftJoin = if (tabIndex > 0) (1f - p) * (1f - pp) else 0f
                val rightJoin = if (tabIndex < tabCount - 1) (1f - p) * (1f - np) else 0f
                val left = halfGap * (1f - leftJoin)
                val right = viewWidth - halfGap * (1f - rightJoin)
                val rL = AndroidUtilities.lerp(AndroidUtilities.lerp(rOut, 0f, leftJoin), rAct, p)
                val rR = AndroidUtilities.lerp(AndroidUtilities.lerp(rOut, 0f, rightJoin), rAct, p)

                rect.set(left, top, right, bottom)
                if (rect.width() <= 0f) return
                fillRadii(rL, rR)
                path.rewind()
                path.addRoundRect(rect, radii, Path.Direction.CW)
                if (Color.alpha(currentFill) > 0) {
                    canvas.drawPath(path, fillPaint)
                }
                if (drawStroke) {
                    rect.inset(strokeW / 2f, strokeW / 2f)
                    fillRadii(max(0f, rL - strokeW / 2f), max(0f, rR - strokeW / 2f))
                    path.rewind()
                    path.addRoundRect(rect, radii, Path.Direction.CW)
                    canvas.drawPath(path, strokePaint)
                }
                if (rightJoin > 0.01f && style != ChipFoldersConfig.STYLE_OUTLINED) {
                    dividerPaint.strokeWidth = AndroidUtilities.dpf2(1f)
                    dividerPaint.color = alphaColor(unactiveColor, 0.16f * rightJoin)
                    val divX = right - dividerPaint.strokeWidth / 2f
                    val divY1 = top + 0.22f * chipH
                    val divY2 = top + 0.78f * chipH
                    canvas.drawLine(divX, divY1, divX, divY2, dividerPaint)
                }
            }
            else -> {
                val r = cornerRadius(p, chipH)
                rect.set(halfGap, top, viewWidth - halfGap, bottom)
                if (rect.width() <= 0f) return
                if (Color.alpha(currentFill) > 0) {
                    canvas.drawRoundRect(rect, r, r, fillPaint)
                }
                if (drawStroke) {
                    rect.inset(strokeW / 2f, strokeW / 2f)
                    val sr = max(0f, r - strokeW / 2f)
                    canvas.drawRoundRect(rect, sr, sr, strokePaint)
                }
            }
        }
    }

    @JvmStatic
    fun overrideTextColor(
        originalActiveColor: Int,
        originalInactiveColor: Int,
        progress: Float,
        tabLineColor: Int,
        resourcesProvider: Theme.ResourcesProvider?,
    ): Int {
        val state = ChipFoldersConfig.getState()
        val activeTarget = resolveActiveTextColor(state, originalActiveColor, tabLineColor, resourcesProvider)
        val inactiveTarget = if (state.md3Colors) {
            originalInactiveColor
        } else {
            if (state.colorTextInactive != 0) state.colorTextInactive else originalInactiveColor
        }
        return ColorUtils.blendARGB(inactiveTarget, activeTarget, progress.coerceIn(0f, 1f))
    }

    @JvmStatic
    fun overrideCounterColor(
        originalColor: Int,
        progress: Float,
        originalActiveColor: Int,
        tabLineColor: Int,
        resourcesProvider: Theme.ResourcesProvider?,
    ): Int {
        val state = ChipFoldersConfig.getState()
        val activeBg = resolveActiveTextColor(state, originalActiveColor, tabLineColor, resourcesProvider)
        if (activeBg == 0) return originalColor
        return ColorUtils.blendARGB(originalColor, activeBg, progress.coerceIn(0f, 1f))
    }

    @JvmStatic
    fun overrideCounterTextColor(
        originalColor: Int,
        progress: Float,
        originalActiveColor: Int,
        tabLineColor: Int,
        resourcesProvider: Theme.ResourcesProvider?,
    ): Int {
        val state = ChipFoldersConfig.getState()
        val badgeBg = resolveActiveTextColor(state, originalActiveColor, tabLineColor, resourcesProvider) or 0xFF000000.toInt()
        var digitColor = resolveCompositedActiveFill(state, tabLineColor, resourcesProvider) or 0xFF000000.toInt()
        if (ColorUtils.calculateContrast(digitColor, badgeBg) < 3.0) {
            digitColor = if (isColorLight(badgeBg)) 0xDE000000.toInt() else Color.WHITE
        }
        return ColorUtils.blendARGB(originalColor, digitColor, progress.coerceIn(0f, 1f))
    }

    @JvmStatic
    fun resolveRadiiForChip(
        chipHeightPx: Float,
        progress: Float,
        tabIndex: Int,
        tabCount: Int,
        prevProgress: Float,
        nextProgress: Float,
        outRadii: FloatArray,
    ) {
        val p = progress.coerceIn(0f, 1f)
        val pp = prevProgress.coerceIn(0f, 1f)
        val np = nextProgress.coerceIn(0f, 1f)
        val half = chipHeightPx / 2f
        val rL: Float
        val rR: Float
        when (ChipFoldersConfig.shape) {
            ChipFoldersConfig.SHAPE_EXPRESSIVE -> {
                val rAct = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusActive.toFloat()), half)
                val rOut = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusOuter.toFloat()), half)
                val rIn = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusInner.toFloat()), half)
                rL = AndroidUtilities.lerp(if (tabIndex <= 0) rOut else rIn, rAct, p)
                rR = AndroidUtilities.lerp(if (tabIndex >= tabCount - 1) rOut else rIn, rAct, p)
            }
            ChipFoldersConfig.SHAPE_ALTERNATIVE -> {
                val rAct = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusAltActive.toFloat()), half)
                val rOut = min(AndroidUtilities.dpf2(ChipFoldersConfig.radiusAltOuter.toFloat()), half)
                val leftJoin = if (tabIndex > 0) (1f - p) * (1f - pp) else 0f
                val rightJoin = if (tabIndex < tabCount - 1) (1f - p) * (1f - np) else 0f
                rL = AndroidUtilities.lerp(AndroidUtilities.lerp(rOut, 0f, leftJoin), rAct, p)
                rR = AndroidUtilities.lerp(AndroidUtilities.lerp(rOut, 0f, rightJoin), rAct, p)
            }
            else -> {
                val r = cornerRadius(p, chipHeightPx)
                rL = r
                rR = r
            }
        }
        outRadii[0] = rL
        outRadii[1] = rL
        outRadii[2] = rR
        outRadii[3] = rR
        outRadii[4] = rR
        outRadii[5] = rR
        outRadii[6] = rL
        outRadii[7] = rL
    }

    /**
     * Скруглённый RippleDrawable, повторяющий форму и вертикальное положение чипа.
     */
    class ChipRippleDrawable(
        private val rippleColorProvider: () -> Int,
        private val geometryProvider: (outRect: Rect, outRadii: FloatArray) -> Boolean,
    ) : DrawableWrapper(createInnerRipple(rippleColorProvider())) {

        private val mask: GradientDrawable = ((drawable as RippleDrawable).findDrawableByLayerId(android.R.id.mask) as GradientDrawable)
        private val tempRect = Rect()
        private val tempRadii = FloatArray(8)
        private var appliedColor: Int = rippleColorProvider()

        override fun draw(canvas: Canvas) {
            val inner = drawable ?: return
            val desiredColor = rippleColorProvider()
            if (desiredColor != appliedColor) {
                appliedColor = desiredColor
                (inner as? RippleDrawable)?.setColor(ColorStateList.valueOf(desiredColor))
            }
            val bounds = bounds
            if (bounds.isEmpty) return

            if (geometryProvider(tempRect, tempRadii)) {
                mask.setCornerRadii(tempRadii)
                mask.bounds = tempRect
                inner.bounds = tempRect
            } else {
                val chipH = min(ChipFoldersConfig.chipHeightPx(), bounds.height())
                val padBottom = AndroidUtilities.dp(ChipFoldersConfig.barBottomPadding.toFloat())
                val top = bounds.top + (bounds.height() - padBottom - chipH) / 2
                val halfGap = (AndroidUtilities.dpf2(ChipFoldersConfig.spacingDp()) / 2f).toInt()
                tempRect.set(bounds.left + halfGap, top, bounds.right - halfGap, top + chipH)
                mask.cornerRadius = cornerRadius(0f, chipH.toFloat())
                mask.bounds = tempRect
                inner.bounds = tempRect
            }
            inner.draw(canvas)
        }

        override fun setHotspot(x: Float, y: Float) {
            drawable?.setHotspot(x, y)
        }

        override fun setHotspotBounds(left: Int, top: Int, right: Int, bottom: Int) {
            drawable?.setHotspotBounds(left, top, right, bottom)
        }

        companion object {
            private fun createInnerRipple(color: Int): RippleDrawable {
                val maskDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.WHITE)
                }
                return RippleDrawable(ColorStateList.valueOf(color), null, maskDrawable)
            }
        }
    }
}
