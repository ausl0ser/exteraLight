/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.Keep;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.SpringAnimation;

import com.exteragram.messenger.exteralight.ExteraLightStyleConfig;
import com.exteragram.messenger.utils.ui.material.Material3Tokens;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

public class CheckBoxSquare extends View {

    private final RectF rectF;
    private final Path checkPath;
    private final Paint fillPaint;
    private final Paint borderPaint;
    private final Paint checkPaint;
    private final Paint stateLayerPaint;

    private float progress;
    private ObjectAnimator checkAnimator;
    private SpringAnimation checkSpringAnimator;

    private boolean attachedToWindow;
    private boolean isChecked;
    private boolean isDisabled;
    private boolean isAlert;

    private int key1;
    private int key2;
    private int key3;
    private final Theme.ResourcesProvider resourcesProvider;

    public CheckBoxSquare(Context context, boolean alert) {
        this(context, alert, null);
    }

    public CheckBoxSquare(Context context, boolean alert, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        if (Theme.checkboxSquare_backgroundPaint == null) {
            Theme.createCommonResources(context);
        }

        isAlert = alert;
        key1 = isAlert ? Theme.key_dialogCheckboxSquareUnchecked : Theme.key_checkboxSquareUnchecked;
        key2 = isAlert ? Theme.key_dialogCheckboxSquareBackground : Theme.key_checkboxSquareBackground;
        key3 = isAlert ? Theme.key_dialogCheckboxSquareCheck : Theme.key_checkboxSquareCheck;

        rectF = new RectF();
        checkPath = new Path();
        fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(2));
        checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        checkPaint.setStyle(Paint.Style.STROKE);
        checkPaint.setStrokeWidth(dp(2));
        checkPaint.setStrokeCap(Paint.Cap.ROUND);
        checkPaint.setStrokeJoin(Paint.Join.ROUND);
        stateLayerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    public void setColors(int unchecked, int checked, int check) {
        key1 = unchecked;
        key2 = checked;
        key3 = check;
        invalidate();
    }

    @Keep
    public void setProgress(float value) {
        if (progress == value) {
            return;
        }
        progress = value;
        invalidate();
    }

    @Keep
    public float getProgress() {
        return progress;
    }

    private void cancelCheckAnimator() {
        if (checkAnimator != null) {
            checkAnimator.cancel();
            checkAnimator = null;
        }
        if (checkSpringAnimator != null) {
            checkSpringAnimator.cancel();
        }
    }

    private boolean isCheckAnimating() {
        return checkAnimator != null || (checkSpringAnimator != null && checkSpringAnimator.isRunning());
    }

    private void animateToCheckedState(boolean newCheckedState) {
        cancelCheckAnimator();
        if (ExteraLightStyleConfig.getM3ExpressiveSystemUiEnabled()) {
            if (checkSpringAnimator == null) {
                checkSpringAnimator = Material3Tokens.createSpring(
                        Material3Tokens.FAST_SPATIAL_DAMPING,
                        Material3Tokens.FAST_SPATIAL_STIFFNESS,
                        Material3Tokens.MIN_VISIBLE_CHANGE,
                        this::setProgress
                );
            }
            Material3Tokens.animate(checkSpringAnimator, progress, newCheckedState ? 1f : 0f);
            return;
        }
        checkAnimator = ObjectAnimator.ofFloat(this, "progress", newCheckedState ? 1 : 0);
        checkAnimator.setDuration(300);
        checkAnimator.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attachedToWindow = true;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attachedToWindow = false;
        boolean wasAnimating = isCheckAnimating();
        cancelCheckAnimator();
        if (wasAnimating) {
            setProgress(isChecked ? 1.0f : 0.0f);
        }
    }

    @Override
    public void setPressed(boolean pressed) {
        boolean changed = pressed != isPressed();
        super.setPressed(pressed);
        if (changed) {
            invalidate();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
    }

    public void setChecked(boolean checked, boolean animated) {
        if (checked == isChecked) {
            return;
        }
        isChecked = checked;
        if (attachedToWindow && animated) {
            animateToCheckedState(checked);
        } else {
            cancelCheckAnimator();
            setProgress(checked ? 1.0f : 0.0f);
        }
    }

    public void setDisabled(boolean disabled) {
        isDisabled = disabled;
        invalidate();
    }

    public boolean isChecked() {
        return isChecked;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getVisibility() != VISIBLE) {
            return;
        }

        final float size = dp(18);
        final float left = getWidth() > 0 ? (getWidth() - size) * 0.5f : 0f;
        final float top = getHeight() > 0 ? (getHeight() - size) * 0.5f : 0f;
        final float cx = left + size * 0.5f;
        final float cy = top + size * 0.5f;

        final float checkProgress;
        final float bounceProgress;
        if (progress <= 0.5f) {
            checkProgress = Utilities.clamp01(progress / 0.5f);
            bounceProgress = checkProgress;
        } else {
            checkProgress = 1.0f;
            bounceProgress = Math.max(0f, 2.0f - progress / 0.5f);
        }
        final float overshoot = progress > 1f ? Math.min(progress - 1f, 0.25f) : 0f;

        final int uncheckedColor = getThemedColor(key1);
        final int checkedColor = getThemedColor(key2);
        final int boxColor = isDisabled
                ? getThemedColor(isAlert ? Theme.key_dialogCheckboxSquareDisabled : Theme.key_checkboxSquareDisabled)
                : ColorUtils.blendARGB(uncheckedColor, checkedColor, checkProgress);

        final float outerRadius = dp(4);
        final float borderWidth = dp(2);

        if (isPressed() && !isDisabled && ExteraLightStyleConfig.getM3ExpressiveSystemUiEnabled()) {
            final int stateBase = isChecked ? checkedColor : uncheckedColor;
            stateLayerPaint.setColor(ColorUtils.setAlphaComponent(stateBase, (int) (255 * Material3Tokens.PRESSED_STATE_LAYER_OPACITY)));
            canvas.drawRoundRect(left, top, left + size, top + size, outerRadius, outerRadius, stateLayerPaint);
        }

        if (overshoot > 0f) {
            canvas.save();
            final float scale = 1f + overshoot * 0.25f;
            canvas.scale(scale, scale, cx, cy);
        }

        final float bounce = dp(1) * bounceProgress;
        rectF.set(left + bounce, top + bounce, left + size - bounce, top + size - bounce);

        if (checkProgress >= 0.999f) {
            fillPaint.setColor(boxColor);
            canvas.drawRoundRect(rectF, outerRadius, outerRadius, fillPaint);
        } else {
            final float half = rectF.width() * 0.5f;
            final float stroke = lerp(borderWidth, half, checkProgress);
            final float inset = stroke * 0.5f;
            rectF.inset(inset, inset);
            final float midRadius = lerp(outerRadius - borderWidth * 0.5f, Math.max(0f, rectF.width() * 0.5f), checkProgress);
            borderPaint.setStrokeWidth(stroke);
            borderPaint.setColor(boxColor);
            canvas.drawRoundRect(rectF, midRadius, midRadius, borderPaint);
        }

        if (progress > 0.5f) {
            final float tickProgress = Utilities.clamp01((progress - 0.5f) / 0.5f);
            final float x1 = left + dpf2(4.2f);
            final float y1 = top + dpf2(9.2f);
            final float x2 = left + dpf2(7.4f);
            final float y2 = top + dpf2(12.6f);
            final float x3 = left + dpf2(13.8f);
            final float y3 = top + dpf2(5.8f);
            final float seg1 = Utilities.clamp01(tickProgress / 0.35f);
            final float seg2 = Utilities.clamp01((tickProgress - 0.35f) / 0.65f);

            checkPath.reset();
            checkPath.moveTo(x1, y1);
            checkPath.lineTo(lerp(x1, x2, seg1), lerp(y1, y2, seg1));
            if (seg2 > 0f) {
                checkPath.lineTo(lerp(x2, x3, seg2), lerp(y2, y3, seg2));
            }
            checkPaint.setColor(getThemedColor(key3));
            canvas.drawPath(checkPath, checkPaint);
        }

        if (overshoot > 0f) {
            canvas.restore();
        }
    }

    protected int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }
}
