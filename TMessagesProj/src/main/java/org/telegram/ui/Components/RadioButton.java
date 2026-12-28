/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Keep;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.SpringAnimation;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig;
import com.exteragram.messenger.utils.ui.material.Material3Tokens;

import org.telegram.messenger.Utilities;

public class RadioButton extends View {

    private static Paint paint;
    private static Paint checkedPaint;
    private static Paint stateLayerPaint;

    private int checkedColor;
    private int color;

    private float progress;
    private ObjectAnimator checkAnimator;
    private SpringAnimation checkSpringAnimator;

    private boolean attachedToWindow;
    private boolean isChecked;
    private boolean drawRipple;
    private int size = dp(16);

    public RadioButton(Context context) {
        super(context);
        if (paint == null) {
            paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setStrokeWidth(dp(2));
            paint.setStyle(Paint.Style.STROKE);
            checkedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            stateLayerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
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

    public void setSize(int value) {
        if (size == value) {
            return;
        }
        size = value;
    }

    private int iconColor;
    private Drawable icon;
    public void setIcon(Drawable drawable) {
        iconColor = 0;
        icon = drawable;
        invalidate();
    }

    public int getColor() {
        return color;
    }

    public int getCheckedColor() {
        return checkedColor;
    }

    public void setColor(int color1, int color2) {
        color = color1;
        checkedColor = color2;
        invalidate();
    }

    public void setBackgroundColor(int color1) {
        color = color1;
        invalidate();
    }

    public void setCheckedColor(int color2) {
        checkedColor = color2;
        invalidate();
    }

    public void setDrawRipple(boolean value) {
        if (drawRipple == value) {
            return;
        }
        drawRipple = value;
        invalidate();
    }

    @Override
    public void setPressed(boolean pressed) {
        boolean changed = pressed != isPressed();
        super.setPressed(pressed);
        if (changed) {
            invalidate();
        }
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
        if (ExteraConfig.getNewSwitchStyle() && ExteraLightStyleConfig.getM3ExpressiveSystemUiEnabled()) {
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
        checkAnimator.setDuration(200);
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

    public boolean isChecked() {
        return isChecked;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float cx = getMeasuredWidth() / 2f;
        final float cy = getMeasuredHeight() / 2f;
        final float clampedProgress = Utilities.clamp01(progress);
        final int blendedColor = ColorUtils.blendARGB(color, checkedColor, clampedProgress);

        if ((drawRipple || isPressed()) && ExteraLightStyleConfig.getM3ExpressiveSystemUiEnabled()) {
            final int stateBase = isChecked ? checkedColor : color;
            stateLayerPaint.setColor(ColorUtils.setAlphaComponent(stateBase, (int) (255 * Material3Tokens.PRESSED_STATE_LAYER_OPACITY)));
            final float stateRad = (getParent() instanceof ViewGroup && !((ViewGroup) getParent()).getClipChildren())
                    ? dp(18)
                    : Math.min(getMeasuredWidth(), getMeasuredHeight()) / 2f;
            canvas.drawCircle(cx, cy, stateRad, stateLayerPaint);
        }

        final float outerRad = size / 2f - dp(1);
        paint.setStrokeWidth(dp(2));
        paint.setColor(blendedColor);
        canvas.drawCircle(cx, cy, outerRad, paint);

        if (icon == null) {
            final float dotScale = Math.max(0f, Math.min(progress, 1.25f));
            if (dotScale > 0.001f) {
                final float innerRad = size / 4f;
                checkedPaint.setColor(blendedColor);
                canvas.drawCircle(cx, cy, innerRad * dotScale, checkedPaint);
            }
        } else {
            if (iconColor != blendedColor) {
                icon.setColorFilter(new PorterDuffColorFilter(iconColor = blendedColor, PorterDuff.Mode.SRC_IN));
            }
            icon.setBounds(
                    (int) (getWidth() / 2f - icon.getIntrinsicWidth() / 2f),
                    (int) (getHeight() / 2f - icon.getIntrinsicHeight() / 2f),
                    (int) (getWidth() / 2f + icon.getIntrinsicWidth() / 2f),
                    (int) (getHeight() / 2f + icon.getIntrinsicHeight() / 2f)
            );
            icon.draw(canvas);
        }
    }
}
