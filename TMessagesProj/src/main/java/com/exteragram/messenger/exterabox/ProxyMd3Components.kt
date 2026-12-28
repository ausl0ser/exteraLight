/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.exterabox

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.exteragram.messenger.exteralight.Md3MorphMath
import com.exteragram.messenger.utils.ui.MonetUtils
import com.exteragram.messenger.utils.ui.material.Material3Tokens
import com.google.android.material.color.utilities.Hct
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.CubicBezierInterpolator
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@SuppressLint("RestrictedApi")
object Md3Theme {
    @Volatile
    private var systemAnimatorScaleEnabled = true
    private val animObserverRegistered = AtomicBoolean(false)

    private fun readAnimatorScaleEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        } catch (_: Exception) {
            true
        }
    }

    private fun ensureAnimatorObserverRegistered(context: Context?) {
        if (animObserverRegistered.get()) return
        val appCtx = ApplicationLoader.applicationContext ?: context?.applicationContext ?: return
        if (!animObserverRegistered.compareAndSet(false, true)) return
        systemAnimatorScaleEnabled = readAnimatorScaleEnabled(appCtx)
        try {
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE) ?: return
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    systemAnimatorScaleEnabled = readAnimatorScaleEnabled(appCtx)
                }
            }
            appCtx.contentResolver.registerContentObserver(uri, false, observer)
        } catch (_: Exception) {
        }
    }

    fun areAnimationsEnabled(context: Context?): Boolean {
        if (!SharedConfig.animationsEnabled()) return false
        ensureAnimatorObserverRegistered(context)
        return systemAnimatorScaleEnabled
    }

    private data class CachedPalette(
        val cardColor: Int,
        val accentColor: Int,
        val rawError: Int,
        val monetFlags: Int,
        val darkSurface: Boolean,
        val surfaceLowest: Int,
        val surfaceLow: Int,
        val surface: Int,
        val surfaceHigh: Int,
        val surfaceHighest: Int,
        val primaryContainer: Int,
        val onPrimaryContainer: Int,
        val secondaryContainer: Int,
        val onSecondaryContainer: Int,
        val outlineVariant: Int,
        val error: Int,
        val errorContainer: Int,
        val onErrorContainer: Int
    )

    @Volatile
    private var cachedPalette: CachedPalette? = null
    private val paletteLock = Any()

    private fun resolveDarkSurface(cardColor: Int): Boolean {
        if (cardColor != 0) {
            return Hct.fromInt(ColorUtils.setAlphaComponent(cardColor, 255)).tone < 50.0
        }
        return Theme.isCurrentThemeDark()
    }

    private fun resolveAccent(rp: Theme.ResourcesProvider?, darkHint: Boolean): Int {
        val c = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, rp)
        if (c != 0) return c
        val fallback = Theme.getColor(Theme.key_featuredStickers_addButton, rp)
        if (fallback != 0) return fallback
        if (MonetUtils.isSupported()) {
            val sys = MonetUtils.getSystemAccentColor(0, darkHint)
            if (sys != 0) return sys
        }
        return Hct.from(215.0, 48.0, if (darkHint) 75.0 else 42.0).toInt()
    }

    private fun deriveToneFromHct(
        surfaceHct: Hct?,
        seedHct: Hct,
        dark: Boolean,
        darkDelta: Double,
        lightTone: Double
    ): Int {
        val baseHct = surfaceHct ?: seedHct
        val neutralChroma = min(8.0, max(baseHct.chroma, seedHct.chroma * 0.14))
        val hue = if (baseHct.chroma >= 2.0) baseHct.hue else seedHct.hue
        val targetTone = if (dark) {
            (baseHct.tone + darkDelta).coerceIn(0.0, 28.0)
        } else {
            lightTone
        }
        return Hct.from(hue, neutralChroma, targetTone).toInt()
    }

    private fun buildPalette(card: Int, acc: Int, rawErr: Int, monetFlags: Int, dark: Boolean): CachedPalette {
        val seedHct = Hct.fromInt(ColorUtils.setAlphaComponent(acc, 255))
        val surfaceHct = if (card != 0) Hct.fromInt(ColorUtils.setAlphaComponent(card, 255)) else null
        val isMonetThemeOrAccent = (monetFlags and 3) != 0

        val sLowest = deriveToneFromHct(surfaceHct, seedHct, dark, -4.0, 100.0)
        val sLow = deriveToneFromHct(surfaceHct, seedHct, dark, 2.0, 96.0)
        val sBase = deriveToneFromHct(surfaceHct, seedHct, dark, 5.0, 94.0)
        val sHigh = deriveToneFromHct(surfaceHct, seedHct, dark, 9.0, 92.0)
        val sHighest = deriveToneFromHct(surfaceHct, seedHct, dark, 13.0, 90.0)

        val pContainer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isMonetThemeOrAccent) {
            ApplicationLoader.applicationContext.getColor(
                if (dark) android.R.color.system_primary_container_dark else android.R.color.system_primary_container_light
            )
        } else {
            Hct.from(seedHct.hue, min(48.0, max(24.0, seedHct.chroma * 0.85)), if (dark) 30.0 else 90.0).toInt()
        }
        val onPContainer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isMonetThemeOrAccent) {
            ApplicationLoader.applicationContext.getColor(
                if (dark) android.R.color.system_on_primary_container_dark else android.R.color.system_on_primary_container_light
            )
        } else {
            Hct.from(seedHct.hue, min(48.0, max(16.0, seedHct.chroma * 0.7)), if (dark) 90.0 else 20.0).toInt()
        }

        val monetSec = if (MonetUtils.isSupported() && isMonetThemeOrAccent) MonetUtils.getSecondaryContainerColor(dark) else 0
        val sContainer = if (monetSec != 0) {
            monetSec
        } else {
            Hct.from(seedHct.hue, min(28.0, max(12.0, seedHct.chroma * 0.45)), if (dark) 30.0 else 90.0).toInt()
        }
        val monetOnSec = if (MonetUtils.isSupported() && isMonetThemeOrAccent) MonetUtils.getOnSecondaryContainerColor(dark) else 0
        val onSContainer = if (monetOnSec != 0) {
            monetOnSec
        } else {
            Hct.from(seedHct.hue, min(28.0, max(12.0, seedHct.chroma * 0.5)), if (dark) 90.0 else 20.0).toInt()
        }

        val outVariant = Hct.from(seedHct.hue, min(10.0, seedHct.chroma * 0.2), if (dark) 30.0 else 80.0).toInt()
        val err = if (rawErr != 0) MonetUtils.harmonize(rawErr) else Hct.from(25.0, 68.0, if (dark) 80.0 else 40.0).toInt()
        val errHct = Hct.fromInt(ColorUtils.setAlphaComponent(err, 255))
        val errContainer = Hct.from(errHct.hue, min(52.0, max(28.0, errHct.chroma * 0.75)), if (dark) 30.0 else 90.0).toInt()
        val onErrContainer = Hct.from(errHct.hue, min(56.0, max(24.0, errHct.chroma * 0.8)), if (dark) 90.0 else 20.0).toInt()

        return CachedPalette(
            cardColor = card,
            accentColor = acc,
            rawError = rawErr,
            monetFlags = monetFlags,
            darkSurface = dark,
            surfaceLowest = sLowest,
            surfaceLow = sLow,
            surface = sBase,
            surfaceHigh = sHigh,
            surfaceHighest = sHighest,
            primaryContainer = pContainer,
            onPrimaryContainer = onPContainer,
            secondaryContainer = sContainer,
            onSecondaryContainer = onSContainer,
            outlineVariant = outVariant,
            error = err,
            errorContainer = errContainer,
            onErrorContainer = onErrContainer
        )
    }

    private fun resolvePalette(rp: Theme.ResourcesProvider?): CachedPalette {
        val card = surfaceCard(rp)
        val existing = cachedPalette
        val dark = if (existing != null && existing.cardColor == card) {
            existing.darkSurface
        } else {
            resolveDarkSurface(card)
        }
        val acc = resolveAccent(rp, dark)
        val rawErr = Theme.getColor(Theme.key_text_RedRegular, rp)
        val monetFlags = (if (Theme.isCurrentThemeMonet()) 1 else 0) or
            (if (Theme.isCurrentAccentMonet()) 2 else 0) or
            (if (dark) 4 else 0)
        if (existing != null &&
            existing.cardColor == card &&
            existing.accentColor == acc &&
            existing.rawError == rawErr &&
            existing.monetFlags == monetFlags
        ) {
            return existing
        }
        synchronized(paletteLock) {
            val cur = cachedPalette
            val curDark = if (cur != null && cur.cardColor == card) cur.darkSurface else dark
            if (cur != null &&
                cur.cardColor == card &&
                cur.accentColor == acc &&
                cur.rawError == rawErr &&
                cur.monetFlags == monetFlags
            ) {
                return cur
            }
            val built = buildPalette(card, acc, rawErr, monetFlags, curDark)
            cachedPalette = built
            return built
        }
    }

    fun isDarkSurface(rp: Theme.ResourcesProvider?): Boolean =
        resolvePalette(rp).darkSurface

    fun accent(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).accentColor

    fun onAccent(rp: Theme.ResourcesProvider?): Int {
        val c = Theme.getColor(Theme.key_featuredStickers_buttonText, rp)
        return if (c != 0) c else onColor(accent(rp))
    }

    fun onColor(bgColor: Int): Int {
        val opaqueBg = ColorUtils.setAlphaComponent(bgColor, 255)
        val hct = Hct.fromInt(opaqueBg)
        val darkInk = Hct.from(hct.hue, min(8.0, hct.chroma * 0.2), 10.0).toInt()
        val lightInk = Hct.from(hct.hue, min(8.0, hct.chroma * 0.2), 99.0).toInt()
        return if (ColorUtils.calculateContrast(darkInk, opaqueBg) >= ColorUtils.calculateContrast(lightInk, opaqueBg)) {
            darkInk
        } else {
            lightInk
        }
    }

    fun surfaceCard(rp: Theme.ResourcesProvider?): Int =
        Theme.getColor(Theme.key_windowBackgroundWhite, rp)

    fun surfaceContainerLowest(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).surfaceLowest

    fun surfaceContainerLow(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).surfaceLow

    fun surfaceContainer(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).surface

    fun surfaceContainerHigh(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).surfaceHigh

    fun surfaceContainerHighest(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).surfaceHighest

    fun primaryContainer(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).primaryContainer

    fun onPrimaryContainer(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).onPrimaryContainer

    fun secondaryContainer(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).secondaryContainer

    fun onSecondaryContainer(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).onSecondaryContainer

    fun outlineVariant(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).outlineVariant

    fun error(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).error

    fun errorContainer(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).errorContainer

    fun onErrorContainer(rp: Theme.ResourcesProvider?): Int =
        resolvePalette(rp).onErrorContainer

    fun textPrimary(rp: Theme.ResourcesProvider?): Int =
        Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp)

    fun textSecondary(rp: Theme.ResourcesProvider?): Int =
        Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp)

    fun tonal(color: Int, alphaFrac: Float = 0.12f): Int =
        ColorUtils.setAlphaComponent(color, (alphaFrac * 255).toInt().coerceIn(0, 255))

    private class PressScaleHolder(
        val view: View,
        val springX: SpringAnimation,
        val springY: SpringAnimation
    ) : View.OnTouchListener, View.OnAttachStateChangeListener {
        private val touchSlop = AndroidUtilities.dp(12f).toFloat()
        private var pressedDown = false

        fun press() {
            if (!areAnimationsEnabled(view.context)) return
            springX.spring
                .setDampingRatio(Material3Tokens.FAST_SPATIAL_DAMPING)
                .setStiffness(Material3Tokens.FAST_SPATIAL_STIFFNESS)
            springY.spring
                .setDampingRatio(Material3Tokens.FAST_SPATIAL_DAMPING)
                .setStiffness(Material3Tokens.FAST_SPATIAL_STIFFNESS)
            springX.animateToFinalPosition(0.965f)
            springY.animateToFinalPosition(0.965f)
        }

        fun release() {
            if (!areAnimationsEnabled(view.context)) {
                resetImmediate()
                return
            }
            springX.spring
                .setDampingRatio(Material3Tokens.FAST_SPATIAL_DAMPING)
                .setStiffness(Material3Tokens.FAST_SPATIAL_STIFFNESS)
            springY.spring
                .setDampingRatio(Material3Tokens.FAST_SPATIAL_DAMPING)
                .setStiffness(Material3Tokens.FAST_SPATIAL_STIFFNESS)
            springX.animateToFinalPosition(1f)
            springY.animateToFinalPosition(1f)
        }

        fun resetImmediate() {
            pressedDown = false
            springX.cancel()
            springY.cancel()
            view.scaleX = 1f
            view.scaleY = 1f
        }

        override fun onViewAttachedToWindow(v: View) {}

        override fun onViewDetachedFromWindow(v: View) {
            resetImmediate()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pressedDown = true
                    press()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (pressedDown) {
                        val outOfBounds = ev.x < -touchSlop || ev.y < -touchSlop ||
                            ev.x > v.width + touchSlop || ev.y > v.height + touchSlop
                        if (outOfBounds) {
                            pressedDown = false
                            release()
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (pressedDown || v.scaleX != 1f || v.scaleY != 1f) {
                        pressedDown = false
                        release()
                    }
                }
            }
            return false
        }
    }

    private val pressHolders = java.util.WeakHashMap<View, java.lang.ref.WeakReference<PressScaleHolder>>()

    fun releasePressScale(view: View) {
        pressHolders[view]?.get()?.release()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun applyPressScale(view: View) {
        if (pressHolders[view]?.get() != null) return
        val springX = SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
            setMinimumVisibleChange(Material3Tokens.MIN_VISIBLE_CHANGE)
            spring = SpringForce(1f)
                .setDampingRatio(Material3Tokens.FAST_SPATIAL_DAMPING)
                .setStiffness(Material3Tokens.FAST_SPATIAL_STIFFNESS)
        }
        val springY = SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
            setMinimumVisibleChange(Material3Tokens.MIN_VISIBLE_CHANGE)
            spring = SpringForce(1f)
                .setDampingRatio(Material3Tokens.FAST_SPATIAL_DAMPING)
                .setStiffness(Material3Tokens.FAST_SPATIAL_STIFFNESS)
        }
        val holder = PressScaleHolder(view, springX, springY)
        pressHolders[view] = java.lang.ref.WeakReference(holder)
        view.addOnAttachStateChangeListener(holder)
        view.setOnTouchListener(holder)
    }

    fun makeSquircleBg(
        fillColor: Int,
        radiusDp: Float,
        strokeColor: Int = 0,
        strokeDp: Float = 0f
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = AndroidUtilities.dpf2(radiusDp)
            if (strokeColor != 0 && strokeDp > 0f) {
                setStroke(AndroidUtilities.dp(strokeDp), strokeColor)
            }
        }
    }

    fun makeRippleContainer(
        fill: Int,
        topRadiusDp: Float,
        bottomRadiusDp: Float = topRadiusDp,
        strokeColor: Int = 0,
        strokeDp: Float = 0f,
        rippleColor: Int
    ): RippleDrawable {
        val topPx = AndroidUtilities.dpf2(topRadiusDp)
        val bottomPx = AndroidUtilities.dpf2(bottomRadiusDp)
        val radii = floatArrayOf(topPx, topPx, topPx, topPx, bottomPx, bottomPx, bottomPx, bottomPx)
        val content = GradientDrawable().apply {
            setColor(fill)
            cornerRadii = radii
            if (strokeColor != 0 && strokeDp > 0f) {
                setStroke(AndroidUtilities.dp(strokeDp), strokeColor)
            }
        }
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadii = radii
        }
        val stateLayer = ColorUtils.setAlphaComponent(
            rippleColor,
            (Material3Tokens.PRESSED_STATE_LAYER_OPACITY * 255f).toInt().coerceIn(1, 255)
        )
        return RippleDrawable(ColorStateList.valueOf(stateLayer), content, mask)
    }
}

/**
 * Compact Material 3 Expressive Shape Morphing Indicator (used by Telegram's EmptyTextProgressView).
 */
class Md3ExpressiveShapeMorphView(
    context: Context,
    private val rp: Theme.ResourcesProvider? = null
) : View(context) {

    companion object {
        private val MORPH_CYCLE = intArrayOf(
            Md3MorphMath.SHAPE_CLOVER_4,
            Md3MorphMath.SHAPE_COOKIE_10,
            Md3MorphMath.SHAPE_SQUIRCLE,
            Md3MorphMath.SHAPE_BURST_8,
            Md3MorphMath.SHAPE_SUNNY,
            Md3MorphMath.SHAPE_PUFFY_DIAMOND,
            Md3MorphMath.SHAPE_FLOWER_6
        )
    }

    var customColor: Int = 0
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private var lastIdxA = -1
    private var lastIdxB = -1
    private var lastEasedT = Float.NaN
    private var lastMaxR = -1f
    private var lastCx = -1f
    private var lastCy = -1f

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isShown && alpha > 0.01f) invalidate()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isAttachedToWindow && alpha > 0.01f) {
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (!isAttachedToWindow || !isShown || alpha <= 0.01f || scaleX <= 0.01f || scaleY <= 0.01f) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val accent = if (customColor != 0) customColor else Md3Theme.accent(rp)
        fillPaint.color = accent

        val animEnabled = Md3Theme.areAnimationsEnabled(context)
        val cx = w / 2f
        val cy = h / 2f
        val maxR = min(w, h) / 2f - AndroidUtilities.dpf2(2f)

        if (!animEnabled) {
            if (lastIdxA != 0 || lastIdxB != 0 || lastEasedT != 1f || lastMaxR != maxR || lastCx != cx || lastCy != cy) {
                Md3MorphMath.buildMorphedPath(path, cx, cy, maxR, MORPH_CYCLE[0], MORPH_CYCLE[0], 0f, 0f)
                lastIdxA = 0
                lastIdxB = 0
                lastEasedT = 1f
                lastMaxR = maxR
                lastCx = cx
                lastCy = cy
            }
            canvas.drawPath(path, fillPaint)
            return
        }

        val now = SystemClock.uptimeMillis()
        val stepMs = 780L
        val count = MORPH_CYCLE.size
        val idxA = ((now / stepMs) % count.toLong()).toInt()
        val idxB = (idxA + 1) % count
        val rawT = (now % stepMs).toFloat() / stepMs.toFloat()
        val localT = (rawT / 0.72f).coerceIn(0f, 1f)
        val eased = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(localT)

        val rotMs = 3800L
        val rotDeg = ((now % rotMs).toFloat() / rotMs.toFloat()) * 360f

        if (lastIdxA != idxA || lastIdxB != idxB || lastEasedT.isNaN() || abs(lastEasedT - eased) > 0.0005f || lastMaxR != maxR || lastCx != cx || lastCy != cy) {
            Md3MorphMath.buildMorphedPath(
                path,
                cx,
                cy,
                maxR,
                MORPH_CYCLE[idxA],
                MORPH_CYCLE[idxB],
                eased,
                0f
            )
            lastIdxA = idxA
            lastIdxB = idxB
            lastEasedT = eased
            lastMaxR = maxR
            lastCx = cx
            lastCy = cy
        }

        val saveRot = canvas.save()
        canvas.rotate(rotDeg, cx, cy)
        canvas.drawPath(path, fillPaint)
        canvas.restoreToCount(saveRot)

        if (isAttachedToWindow && isShown && alpha > 0.01f) {
            postInvalidateOnAnimation()
        }
    }
}
