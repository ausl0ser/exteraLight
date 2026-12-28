/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.modularsections

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import androidx.annotation.UiThread
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.exteragram.messenger.utils.ui.UIUtil
import com.google.android.material.color.utilities.Hct
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.DialogCell
import java.util.WeakHashMap

object ModularSectionsRenderer {
    const val POS_SINGLE = 0
    const val POS_TOP = 1
    const val POS_MIDDLE = 2
    const val POS_BOTTOM = 3

    const val SECTION_INVALID = -1
    const val SECTION_NORMAL = 0
    const val SECTION_PINNED = 1
    const val SECTION_ARCHIVE = 2

    const val INNER_RADIUS_DP = 4f
    const val DRAWER_SIDE_MARGIN_DP = 12f
    const val HEADER_GAP_DP = 2f

    private const val DARK_BG_LUMINANCE_THRESHOLD = 0.2
    private const val MIN_DARK_TONE_DELTA = 2.8
    private const val MAX_DARK_TONE_DELTA = 4.2
    private const val TARGET_DARK_TONE_BASE = 3.2
    private const val TARGET_DARK_TONE_LIFT = 3.4
    private const val DARK_TONE_OVERAGE_SCALE = 0.35

    private data class CardColorCache(
        val card: Int,
        val gray: Int,
        val accent: Int,
        val resolved: Int,
    )

    @Volatile
    private var cachedCardResolution: CardColorCache? = null

    private data class DialogBgKey(
        val pos: Int,
        val radiusDp: Int,
        val color: Int,
        val threeLines: Boolean,
    )

    private val radiiCache = HashMap<Long, FloatArray>()
    private var cachedDensity: Float = -1f

    private val dialogBgCache = WeakHashMap<View, DialogBgKey>()
    private val drawerBgCache = WeakHashMap<View, DialogBgKey>()

    private val clipRect = RectF()
    private val clipPath = Path()
    private val movingCardPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    @JvmStatic
    @JvmOverloads
    @SuppressLint("RestrictedApi")
    fun resolveCardBackgroundColor(resourcesProvider: Theme.ResourcesProvider? = null): Int {
        val card = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)
        val gray = Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider)
        val opaqueCard = ColorUtils.setAlphaComponent(card, 0xFF)
        val opaqueGray = ColorUtils.setAlphaComponent(gray, 0xFF)
        if (ColorUtils.calculateLuminance(opaqueGray) >= DARK_BG_LUMINANCE_THRESHOLD) {
            return card
        }
        val accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider)
        cachedCardResolution?.let { cached ->
            if (cached.card == opaqueCard && cached.gray == opaqueGray && cached.accent == accent) {
                return cached.resolved
            }
        }
        val cardHct = Hct.fromInt(opaqueCard)
        val grayHct = Hct.fromInt(opaqueGray)
        val delta = cardHct.tone - grayHct.tone
        val resolved = when {
            delta < MIN_DARK_TONE_DELTA -> {
                val hue: Double
                val chroma: Double
                if (cardHct.chroma < 1.5 && accent != 0) {
                    val accentHct = Hct.fromInt(ColorUtils.setAlphaComponent(accent, 0xFF))
                    hue = accentHct.hue
                    chroma = minOf(3.0, accentHct.chroma)
                } else {
                    hue = cardHct.hue
                    chroma = cardHct.chroma
                }
                Hct.from(hue, chroma, grayHct.tone + TARGET_DARK_TONE_LIFT).toInt()
            }
            delta > MAX_DARK_TONE_DELTA -> {
                val targetTone = grayHct.tone + TARGET_DARK_TONE_BASE + (delta - TARGET_DARK_TONE_BASE) * DARK_TONE_OVERAGE_SCALE
                Hct.from(cardHct.hue, cardHct.chroma, targetTone).toInt()
            }
            else -> card
        }
        cachedCardResolution = CardColorCache(opaqueCard, opaqueGray, accent, resolved)
        return resolved
    }

    @JvmStatic
    fun getRadii(pos: Int, outerRadiusDp: Int): FloatArray {
        val density = AndroidUtilities.density
        if (density != cachedDensity) {
            radiiCache.clear()
            cachedDensity = density
        }
        val clampedPos = pos.coerceIn(POS_SINGLE, POS_BOTTOM)
        val clampedOuter = outerRadiusDp.coerceIn(0, 28)
        val key = (clampedPos.toLong() shl 32) or (clampedOuter.toLong() and 0xFFFFFFFFL)
        radiiCache[key]?.let { return it }

        val o = dp(clampedOuter.toFloat()).toFloat()
        val i = dp(INNER_RADIUS_DP).toFloat()
        val result = when (clampedPos) {
            POS_SINGLE -> floatArrayOf(o, o, o, o, o, o, o, o)
            POS_TOP -> floatArrayOf(o, o, o, o, i, i, i, i)
            POS_BOTTOM -> floatArrayOf(i, i, i, i, o, o, o, o)
            else -> floatArrayOf(i, i, i, i, i, i, i, i)
        }
        radiiCache[key] = result
        return result
    }

    @JvmStatic
    @JvmOverloads
    @UiThread
    fun applyDrawerItemStyle(
        view: View,
        pos: Int,
        isFirstInMenu: Boolean,
        resourcesProvider: Theme.ResourcesProvider? = null,
    ) {
        UIUtil.clearScaleStateListAnimator(view)

        val radiusDp = ModularSectionsConfig.getSectionRadiusDp()
        val bgColor = resolveCardBackgroundColor(resourcesProvider)
        val key = DialogBgKey(pos, radiusDp, bgColor, isFirstInMenu)
        val prevKey = drawerBgCache[view]
        if (prevKey != key || view.background !is RippleDrawable) {
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(bgColor)
                cornerRadii = getRadii(pos, radiusDp)
            }
            val rippleColor = Theme.getColor(Theme.key_listSelector, resourcesProvider)
            view.background = RippleDrawable(ColorStateList.valueOf(rippleColor), bg, bg)
            drawerBgCache[view] = key
        }

        val lp = view.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            val side = dp(DRAWER_SIDE_MARGIN_DP)
            val top = when {
                isFirstInMenu -> dp(12f)
                pos == POS_SINGLE || pos == POS_TOP -> dp(4f)
                else -> dp(1f)
            }
            val bottom = if (pos == POS_SINGLE || pos == POS_BOTTOM) dp(4f) else dp(1f)
            if (lp.leftMargin != side || lp.rightMargin != side || lp.topMargin != top || lp.bottomMargin != bottom) {
                lp.leftMargin = side
                lp.rightMargin = side
                lp.topMargin = top
                lp.bottomMargin = bottom
                view.layoutParams = lp
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    @UiThread
    fun clearDrawerItemStyle(
        view: View,
        resourcesProvider: Theme.ResourcesProvider? = null,
    ) {
        drawerBgCache.remove(view)
        view.background = Theme.createRadSelectorDrawable(
            Theme.getColor(Theme.key_listSelector, resourcesProvider),
            12,
            12,
        )
        UIUtil.applyScaleStateListAnimator(view, 16f, false, false, 2, 0.04f, 1.5f)
        val lp = view.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            if (lp.leftMargin != 0 || lp.rightMargin != 0 || lp.topMargin != 0 || lp.bottomMargin != 0) {
                lp.leftMargin = 0
                lp.rightMargin = 0
                lp.topMargin = 0
                lp.bottomMargin = 0
                view.layoutParams = lp
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun createHeaderSplitDrawable(
        isLeftSideInLtr: Boolean,
        isRtl: Boolean,
        baseTintColor: Int,
        resourcesProvider: Theme.ResourcesProvider? = null,
    ): Drawable {
        val o = dp(16f).toFloat()
        val i = dp(INNER_RADIUS_DP).toFloat()
        val physicallyLeft = if (isRtl) !isLeftSideInLtr else isLeftSideInLtr
        val radii = if (physicallyLeft) {
            floatArrayOf(o, o, i, i, i, i, o, o)
        } else {
            floatArrayOf(i, i, o, o, o, o, i, i)
        }
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Theme.multAlpha(baseTintColor, 0.075f))
            cornerRadii = radii
        }
        val rippleColor = Theme.getColor(Theme.key_listSelector, resourcesProvider)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), bg, bg)
    }

    @JvmStatic
    fun getDialogInsetTopPx(pos: Int): Int {
        val threeLines = SharedConfig.useThreeLinesLayout
        val outer = dp(if (threeLines) 3f else 1.5f)
        val inner = dp(if (threeLines) 2f else 1f)
        return if (pos == POS_SINGLE || pos == POS_TOP) outer else inner
    }

    @JvmStatic
    fun getDialogInsetBottomPx(pos: Int): Int {
        val threeLines = SharedConfig.useThreeLinesLayout
        val outer = dp(if (threeLines) 3f else 1.5f)
        val inner = dp(if (threeLines) 2f else 1f)
        return if (pos == POS_SINGLE || pos == POS_BOTTOM) outer else inner
    }

    @JvmStatic
    fun getDialogAvatarStartOffset(): Int {
        return if (ModularSectionsConfig.marginMode == ModularSectionsConfig.MARGIN_NONE) 11 else 8
    }

    @JvmStatic
    fun getDialogMessagePaddingStart(): Int {
        return getDialogAvatarStartOffset() + 60
    }

    @JvmStatic
    @JvmOverloads
    @UiThread
    fun styleDialogCell(
        cell: DialogCell,
        pos: Int,
        resourcesProvider: Theme.ResourcesProvider? = null,
    ) {
        val clampedPos = pos.coerceIn(POS_SINGLE, POS_BOTTOM)
        cell.setModularPos(clampedPos)

        val radiusDp = ModularSectionsConfig.getSectionRadiusDp()
        val color = resolveCardBackgroundColor(resourcesProvider)
        val threeLines = SharedConfig.useThreeLinesLayout
        val key = DialogBgKey(clampedPos, radiusDp, color, threeLines)
        if (dialogBgCache[cell] == key && cell.background is InsetDrawable) {
            return
        }

        val shape = GradientDrawable().apply {
            this.shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadii = getRadii(clampedPos, radiusDp)
        }
        cell.background = InsetDrawable(
            shape,
            0,
            getDialogInsetTopPx(clampedPos),
            0,
            getDialogInsetBottomPx(clampedPos),
        )
        dialogBgCache[cell] = key
    }

    @JvmStatic
    @JvmOverloads
    fun styleFloatingCard(
        cell: DialogCell,
        resourcesProvider: Theme.ResourcesProvider? = null,
    ) {
        styleDialogCell(cell, POS_SINGLE, resourcesProvider)
    }

    @JvmStatic
    @UiThread
    fun clearDialogCellStyle(cell: DialogCell) {
        cell.setModularPos(-1)
        dialogBgCache.remove(cell)
        if (cell.background != null) {
            cell.background = null
        }
    }

    @JvmStatic
    @UiThread
    @JvmOverloads
    fun clipDialogSelectorCanvas(
        canvas: Canvas,
        cell: DialogCell,
        selectorBounds: Rect? = null,
    ): Int {
        val pos = cell.modularPos
        if (pos < 0) return -1
        val insetTop = getDialogInsetTopPx(pos)
        val insetBottom = getDialogInsetBottomPx(pos)
        val left = (selectorBounds?.left ?: cell.left).toFloat()
        val right = (selectorBounds?.right ?: cell.right).toFloat()
        val top = ((selectorBounds?.top ?: cell.top) + insetTop).toFloat()
        val bottom = ((selectorBounds?.bottom ?: cell.bottom) - insetBottom).toFloat()
        if (right <= left || bottom <= top) return -1

        clipRect.set(left, top, right, bottom)
        clipPath.rewind()
        clipPath.addRoundRect(clipRect, getRadii(pos, ModularSectionsConfig.getSectionRadiusDp()), Path.Direction.CW)
        val saveCount = canvas.save()
        canvas.clipPath(clipPath)
        return saveCount
    }

    @JvmStatic
    @UiThread
    @JvmOverloads
    fun clipDialogSwipeRect(
        canvas: Canvas,
        cell: DialogCell,
        translateY: Int = 0,
    ): Int {
        val pos = cell.modularPos
        if (pos < 0) return -1
        val insetTop = getDialogInsetTopPx(pos)
        val insetBottom = getDialogInsetBottomPx(pos)
        val width = cell.measuredWidth.toFloat()
        val height = cell.measuredHeight.toFloat()
        val top = (insetTop + translateY).toFloat()
        val bottom = height - insetBottom + translateY
        if (width <= 0f || bottom <= top) return -1

        clipRect.set(0f, top, width, bottom)
        clipPath.rewind()
        clipPath.addRoundRect(clipRect, getRadii(pos, ModularSectionsConfig.getSectionRadiusDp()), Path.Direction.CW)
        val saveCount = canvas.save()
        canvas.clipPath(clipPath)
        return saveCount
    }

    @JvmStatic
    @JvmOverloads
    @UiThread
    fun drawMovingCardBackground(
        canvas: Canvas,
        view: View,
        resourcesProvider: Theme.ResourcesProvider? = null,
    ) {
        if (view is DialogCell && view.modularPos >= 0) {
            val pos = view.modularPos
            val insetTop = getDialogInsetTopPx(pos)
            val insetBottom = getDialogInsetBottomPx(pos)
            val width = view.measuredWidth.toFloat()
            val bottom = (view.measuredHeight - insetBottom).toFloat()
            clipRect.set(0f, insetTop.toFloat(), width, bottom)
            clipPath.rewind()
            clipPath.addRoundRect(clipRect, getRadii(pos, ModularSectionsConfig.getSectionRadiusDp()), Path.Direction.CW)
            movingCardPaint.color = resolveCardBackgroundColor(resourcesProvider)
            canvas.drawPath(clipPath, movingCardPaint)
        } else {
            movingCardPaint.color = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)
            canvas.drawRect(0f, 0f, view.measuredWidth.toFloat(), view.measuredHeight.toFloat(), movingCardPaint)
        }
    }

    class ModularDialogsDecoration : RecyclerView.ItemDecoration() {
        override fun getItemOffsets(
            outRect: Rect,
            view: View,
            parent: RecyclerView,
            state: RecyclerView.State,
        ) {
            if (ModularSectionsConfig.applyDialogs && view is DialogCell) {
                val m = dp(ModularSectionsConfig.getSideMarginDp().toFloat())
                outRect.set(m, 0, m, 0)
            } else {
                outRect.set(0, 0, 0, 0)
            }
        }
    }
}
