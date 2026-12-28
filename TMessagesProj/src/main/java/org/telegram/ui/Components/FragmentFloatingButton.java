package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RawRes;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.utils.ViewOutlineProviderImpl;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig;
import com.exteragram.messenger.exteralight.Md3MorphMath;
import com.exteragram.messenger.utils.ui.FabUiHelper;
import com.exteragram.messenger.utils.ui.UIUtil;
import com.exteragram.messenger.utils.ui.material.Material3Tokens;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.utils.glass.source.GlassSourceColor;

import java.util.ArrayList;

import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;

@SuppressLint("ViewConstructor")
public class FragmentFloatingButton extends FrameLayout implements FactorAnimator.Target, Theme.Colorable {
    private final int ANIMATOR_ID_BUTTON_VISIBLE = 0;
    private final int ANIMATOR_ID_PROGRESS_VISIBLE = 1;

    private final BoolAnimator animatorButtonVisible = new BoolAnimator(ANIMATOR_ID_BUTTON_VISIBLE, this,
        CubicBezierInterpolator.EASE_OUT_QUINT, 380, true);

    private final BoolAnimator animatorProgressVisible = new BoolAnimator(ANIMATOR_ID_PROGRESS_VISIBLE, this,
        CubicBezierInterpolator.EASE_OUT_QUINT, 380);


    public final RLottieImageView imageView;
    public final RadialProgressView progressView;
    private final Theme.ResourcesProvider resourcesProvider;
    private ArrayList<View> additionalContentViews;
    private final boolean isSubButton;

    public FragmentFloatingButton(@NonNull Context context, Theme.ResourcesProvider resourcesProvider) {
        this(context, resourcesProvider, false);
    }

    public FragmentFloatingButton(@NonNull Context context, Theme.ResourcesProvider resourcesProvider, boolean isSubButton) {
        super(context);

        this.resourcesProvider = resourcesProvider;
        this.isSubButton = isSubButton;
        setWillNotDraw(!isSubButton && !ExteraLightStyleConfig.getMorphingFabEnabled());

        imageView = new RLottieImageView(context);
        imageView.setScaleType(ImageView.ScaleType.CENTER);
        addView(imageView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        progressView = new RadialProgressView(context);
        progressView.setSize(dp(18));
        progressView.setStrokeWidth(2);
        addView(progressView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        setAnimatedVisibility(progressView, 0);

        ScaleStateListAnimator.apply(this);
        if (!isSubButton) {
            setOutlineProvider(
                    ExteraConfig.getSquareFab()
                            ? ViewOutlineProviderImpl.boundsWithPaddingRoundRect(0, dp(FabUiHelper.getFabCornerRadiusDp()))
                            : ViewOutlineProviderImpl.BOUNDS_OVAL
            );
            setTranslationZ(dpf2(FabUiHelper.getFabElevationDp()));
        }

        if (isSubButton) {
            iBlur3SourceColor = new GlassSourceColor();
            iBlur3Background = new BlurredBackgroundDrawable(iBlur3SourceColor);
            iBlur3Background.setColorProvider(BlurredBackgroundProviderImpl.subFloatingButton(resourcesProvider));
            iBlur3Background.setRadius(dp(FabUiHelper.getSubFabBackgroundRadiusDp()));
            iBlur3Background.setPadding(dp(FabUiHelper.getSubFabPaddingDp()));
        }

        updateColors();
    }

    public void setProgressVisible(boolean visible, boolean animated) {
        boolean wasVisible = animatorProgressVisible.getValue();
        animatorProgressVisible.setValue(visible, animated);
        if (wasVisible != visible && !isSubButton && ExteraLightStyleConfig.getMorphingFabEnabled()) {
            fabLastSpinMs = android.os.SystemClock.uptimeMillis();
            syncMorphTarget(animated);
            invalidate();
        }
    }

    public void setButtonVisible(boolean visible, boolean animated) {
        animatorButtonVisible.setValue(visible, animated);
    }

    public boolean getButtonVisible() {
        return animatorButtonVisible.getValue();
    }

    public boolean getProgressVisible() {
        return animatorProgressVisible.getValue();
    }

    @Override
    public void onFactorChanged(int id, float factor, float fraction, FactorAnimator callee) {
        if (id == ANIMATOR_ID_BUTTON_VISIBLE) {
            setAnimatedVisibility(this, factor);
            setClickable(factor >= 0.99f);
            setAdditionalTranslationY(dp(isSubButton ? 64 : 40) * (1f - factor));
        } else if (id == ANIMATOR_ID_PROGRESS_VISIBLE) {
            setAnimatedVisibility(progressView, factor);
            setAnimatedVisibility(imageView, 1f - factor);
            if (additionalContentViews != null) {
                for (View v : additionalContentViews) {
                    setAnimatedVisibility(v, 1f - factor);
                }
            }
        }
    }

    public void setAnimation(@RawRes int animation, int size) {
        imageView.setAnimation(animation, size, size);
    }

    public void setImageResource(@DrawableRes int drawable) {
        imageView.setImageResource(drawable);
    }

    private GlassSourceColor iBlur3SourceColor;
    private BlurredBackgroundDrawable iBlur3Background;

    private Drawable themedBackground;
    private int themedIconColor;
    private boolean themedIconColorSet;
    private int themedBackgroundColor, themedBackgroundPressedColor;

    private android.graphics.Paint fabMorphPaint;
    private android.graphics.Paint fabShadowPaint;
    private android.graphics.Path fabBasePath;
    private int fabCacheFrom = -1, fabCacheTo = -1;
    private float fabCacheT = Float.NaN, fabCacheR;
    private float fabPressMix;
    private float fabSpinDeg;
    private long fabLastSpinMs;
    private boolean fabSpringsReady;
    private androidx.dynamicanimation.animation.SpringAnimation fabPressSpring;
    private androidx.dynamicanimation.animation.SpringAnimation fabMorphSpring;
    private float fabMorphSpringVal = 1f;
    private int fabLastShape = -1;
    private int fabFromShape = Md3MorphMath.SHAPE_SQUIRCLE;
    private int fabToShape = Md3MorphMath.SHAPE_SQUIRCLE;
    private final NotificationCenter.NotificationCenterDelegate styleObserver = (id, account, args) -> {
        if (id == ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED) {
            updateColors();
            syncMorphTarget(true);
            invalidate();
        }
    };

    private void ensureFabSprings() {
        if (fabSpringsReady || isSubButton) {
            return;
        }
        fabSpringsReady = true;
        fabMorphPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        fabShadowPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        fabShadowPaint.setStyle(android.graphics.Paint.Style.FILL);
        fabBasePath = new android.graphics.Path();

        fabPressSpring = new androidx.dynamicanimation.animation.SpringAnimation(
                new androidx.dynamicanimation.animation.FloatValueHolder(0f))
                .setMinimumVisibleChange(Material3Tokens.MIN_VISIBLE_CHANGE)
                .setSpring(new androidx.dynamicanimation.animation.SpringForce(0f)
                        .setDampingRatio(Material3Tokens.EFFECTS_DAMPING)
                        .setStiffness(Material3Tokens.EFFECTS_STIFFNESS));
        fabPressSpring.addUpdateListener((anim, value, velocity) -> {
            fabPressMix = Math.max(0f, Math.min(1f, value));
            invalidate();
        });

        fabMorphSpring = new androidx.dynamicanimation.animation.SpringAnimation(
                new androidx.dynamicanimation.animation.FloatValueHolder(1f))
                .setMinimumVisibleChange(Material3Tokens.MIN_VISIBLE_CHANGE)
                .setSpring(new androidx.dynamicanimation.animation.SpringForce(1f)
                        .setDampingRatio(Material3Tokens.FAST_SPATIAL_DAMPING)
                        .setStiffness(Material3Tokens.FAST_SPATIAL_STIFFNESS));
        fabMorphSpring.addUpdateListener((anim, value, velocity) -> {
            fabMorphSpringVal = value;
            invalidate();
        });
    }

    private int resolveDesiredFabShape() {
        int mode = ExteraLightStyleConfig.getFabShapeMode();
        int baseShape = ExteraLightStyleConfig.fabModeToMathShape(mode);
        if (animatorProgressVisible.getValue()) {
            return baseShape == Md3MorphMath.SHAPE_BURST_8
                    ? Md3MorphMath.SHAPE_COOKIE_12
                    : Md3MorphMath.SHAPE_BURST_8;
        } else if (isPressed()) {
            if (baseShape == Md3MorphMath.SHAPE_BURST_8) {
                return Md3MorphMath.SHAPE_SQUIRCLE;
            } else if (baseShape == Md3MorphMath.SHAPE_COOKIE_10) {
                return Md3MorphMath.SHAPE_BURST_8;
            } else {
                return Md3MorphMath.SHAPE_COOKIE_10;
            }
        }
        return baseShape;
    }

    private void syncMorphTarget(boolean animate) {
        if (isSubButton || !ExteraLightStyleConfig.getMorphingFabEnabled()) {
            return;
        }
        ensureFabSprings();
        int desired = resolveDesiredFabShape();
        boolean animEnabled = animate && SharedConfig.animationsEnabled();
        if (fabLastShape == -1 || !animEnabled) {
            fabLastShape = desired;
            fabFromShape = desired;
            fabToShape = desired;
            fabMorphSpringVal = 1f;
            if (fabMorphSpring != null) {
                fabMorphSpring.cancel();
            }
            return;
        }
        if (desired != fabToShape) {
            float startProgress;
            if (desired == fabFromShape && fabMorphSpringVal < 0.999f && fabMorphSpringVal > 0.001f) {
                // Smoothly reverse mid-flight instead of jumping.
                int prevTo = fabToShape;
                fabFromShape = prevTo;
                fabToShape = desired;
                startProgress = 1f - Math.max(0f, Math.min(1f, fabMorphSpringVal));
            } else {
                fabFromShape = fabMorphSpringVal >= 0.96f ? fabToShape : (fabMorphSpringVal <= 0.04f ? fabFromShape : fabToShape);
                fabToShape = desired;
                startProgress = 0f;
            }
            fabLastShape = desired;
            fabMorphSpringVal = startProgress;
            fabMorphSpring.cancel();
            fabMorphSpring.setStartValue(startProgress);
            fabMorphSpring.getSpring().setFinalPosition(1f);
            fabMorphSpring.start();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        NotificationCenter.getGlobalInstance().addObserver(styleObserver, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED);
        updateColors();
        syncMorphTarget(false);
    }

    @Override
    protected void onDetachedFromWindow() {
        NotificationCenter.getGlobalInstance().removeObserver(styleObserver, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED);
        if (fabPressSpring != null) {
            fabPressSpring.cancel();
        }
        if (fabMorphSpring != null) {
            fabMorphSpring.cancel();
        }
        fabPressMix = 0f;
        fabSpinDeg = 0f;
        fabLastSpinMs = 0L;
        super.onDetachedFromWindow();
    }

    @Override
    public void setPressed(boolean pressed) {
        boolean wasPressed = isPressed();
        super.setPressed(pressed);
        if (!isSubButton && wasPressed != pressed && ExteraLightStyleConfig.getMorphingFabEnabled()) {
            ensureFabSprings();
            if (SharedConfig.animationsEnabled()) {
                fabPressSpring.animateToFinalPosition(pressed ? 1f : 0f);
            } else {
                fabPressSpring.cancel();
                fabPressMix = pressed ? 1f : 0f;
                invalidate();
            }
            syncMorphTarget(true);
        }
    }

    @Override
    public void updateColors() {
        if (imageView == null || progressView == null) {
            return;
        }
        final boolean recolorBackground = themedBackground != null && getBackground() == themedBackground;
        if (isSubButton) {
            final int iconColor = Theme.getColor(Theme.key_actionBarDefaultIcon, resourcesProvider);
            if (iconColor != themedIconColor || !themedIconColorSet) {
                themedIconColor = iconColor;
                themedIconColorSet = true;
                imageView.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
            }
            progressView.setProgressColor(Theme.getColor(Theme.key_actionBarDefaultIcon, resourcesProvider));

            if (iBlur3SourceColor != null) {
                iBlur3SourceColor.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider));
            }
            if (iBlur3Background != null) {
                iBlur3Background.updateColors();
            }
            invalidate();

            int rad = dp(FabUiHelper.getSubFabBackgroundRadiusDp());
            int pressedColor = Theme.getColor(Theme.key_listSelector, resourcesProvider);
            if (recolorBackground) {
                if (pressedColor != themedBackgroundPressedColor) {
                    themedBackgroundPressedColor = pressedColor;
                    Theme.setSelectorDrawableColor(themedBackground, pressedColor, true);
                }
            } else {
                setBackground(themedBackground = Theme.createInsetRoundRectDrawable(themedBackgroundPressedColor = pressedColor, rad, dp(FabUiHelper.getSubFabPaddingDp())));
            }
        } else {
            final int iconColor = Theme.getColor(Theme.key_chats_actionIcon, resourcesProvider);
            if (iconColor != themedIconColor || !themedIconColorSet) {
                themedIconColor = iconColor;
                themedIconColorSet = true;
                imageView.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
            }
            progressView.setProgressColor(Theme.getColor(Theme.key_chats_actionIcon, resourcesProvider));
            final int color = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
            final int pressedColor = Theme.getColor(Theme.key_featuredStickers_addButtonPressed, resourcesProvider);
            final boolean morphFab = ExteraLightStyleConfig.getMorphingFabEnabled();
            setWillNotDraw(!morphFab && iBlur3Background == null);
            if (morphFab) {
                setOutlineProvider(null);
                themedBackgroundColor = color;
                themedBackgroundPressedColor = pressedColor;
                setBackground(null);
                themedBackground = null;
                if (fabMorphPaint != null) {
                    fabMorphPaint.clearShadowLayer();
                }
                invalidate();
            } else if (!recolorBackground || color != themedBackgroundColor || pressedColor != themedBackgroundPressedColor) {
                setOutlineProvider(
                        ExteraConfig.getSquareFab()
                                ? ViewOutlineProviderImpl.boundsWithPaddingRoundRect(0, dp(FabUiHelper.getFabCornerRadiusDp()))
                                : ViewOutlineProviderImpl.BOUNDS_OVAL
                );
                themedBackgroundColor = color;
                themedBackgroundPressedColor = pressedColor;
                setBackground(themedBackground = UIUtil.createFabBackground(FabUiHelper.getFabSizeDp(), color, pressedColor));
            }
        }
    }

    public static FrameLayout.LayoutParams createSubButtonLayoutParams() {
        return LayoutHelper.createFrame(FabUiHelper.getFabSizeDp(), FabUiHelper.getFabSizeDp(),
                (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.BOTTOM,
                20, 0, 20, FabUiHelper.getSubFabBottomMarginDp());
    }

    public static FrameLayout.LayoutParams createDefaultLayoutParams() {
        return LayoutHelper.createFrame(FabUiHelper.getFabSizeDp(), FabUiHelper.getFabSizeDp(),
                (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.BOTTOM,
                20, 0, 20, FabUiHelper.getFabBottomMarginDp());
    }


    public static FrameLayout.LayoutParams createDefaultLayoutParamsBig() {
        return LayoutHelper.createFrame(FabUiHelper.LARGE_FAB_SIZE_DP, FabUiHelper.LARGE_FAB_SIZE_DP,
                (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.BOTTOM,
                20, 0, 20, FabUiHelper.getFabBottomMarginDp());
    }

    private float additionalTranslationY;
    private float internalTranslationY;
    private boolean setTranslationInternal;

    private void setAdditionalTranslationY(float translationY) {
        if (additionalTranslationY != translationY) {
            setTranslationInternal = true;
            super.setTranslationY(internalTranslationY + translationY);
            setTranslationInternal = false;
            additionalTranslationY = translationY;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (iBlur3Background != null) {
            iBlur3Background.setBounds(0, 0, w, h);
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (iBlur3Background != null) {
            iBlur3Background.draw(canvas);
        }
        if (!isSubButton && ExteraLightStyleConfig.getMorphingFabEnabled()
                && getWidth() > 0 && getHeight() > 0
                && getVisibility() == VISIBLE && getAlpha() > 0.01f && getScaleX() > 0.01f && getScaleY() > 0.01f) {
            ensureFabSprings();
            if (fabLastShape == -1) {
                syncMorphTarget(false);
            }

            final boolean animEnabled = SharedConfig.animationsEnabled();
            final boolean loading = animatorProgressVisible.getValue() && animEnabled;
            boolean needsSpin = false;
            float renderRotation = animEnabled ? fabPressMix * 12f : 0f;

            if (loading) {
                long now = android.os.SystemClock.uptimeMillis();
                float dt = fabLastSpinMs == 0 ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - fabLastSpinMs) / 1000f));
                fabLastSpinMs = now;
                fabSpinDeg = (fabSpinDeg + dt * 95f) % 360f;
                renderRotation = fabSpinDeg;
                needsSpin = true;
            } else if (animEnabled && fabSpinDeg > 0.4f) {
                long now = android.os.SystemClock.uptimeMillis();
                float dt = fabLastSpinMs == 0 ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - fabLastSpinMs) / 1000f));
                fabLastSpinMs = now;
                float target = fabSpinDeg >= 180f ? 360f : 0f;
                float k = 1f - (float) Math.exp(-dt * 12f);
                fabSpinDeg += (target - fabSpinDeg) * k;
                if (Math.abs(target - fabSpinDeg) <= 0.4f) {
                    fabSpinDeg = 0f;
                } else {
                    needsSpin = true;
                }
                renderRotation = fabSpinDeg + fabPressMix * 12f;
            } else {
                fabSpinDeg = 0f;
                fabLastSpinMs = 0L;
            }

            float radius = Math.min(getWidth(), getHeight()) * 0.445f;
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            boolean baseDirty = fabCacheFrom != fabFromShape || fabCacheTo != fabToShape
                    || fabCacheT != fabMorphSpringVal || fabCacheR != radius;
            if (baseDirty) {
                Md3MorphMath.buildMorphedPath(
                        fabBasePath,
                        0f,
                        0f,
                        radius,
                        fabFromShape,
                        fabToShape,
                        fabMorphSpringVal,
                        0f
                );
                fabCacheFrom = fabFromShape;
                fabCacheTo = fabToShape;
                fabCacheT = fabMorphSpringVal;
                fabCacheR = radius;
            }

            // Soft MD3 two-layer ambient/key shadow without CPU path copy.
            canvas.save();
            canvas.translate(cx, cy + dpf2(2f));
            if (Math.abs(renderRotation) > 1e-4f) {
                canvas.rotate(renderRotation);
            }
            fabShadowPaint.setColor(0x16000000);
            canvas.drawPath(fabBasePath, fabShadowPaint);
            canvas.translate(0f, dpf2(1f));
            canvas.scale(1.03f, 1.03f);
            fabShadowPaint.setColor(0x0C000000);
            canvas.drawPath(fabBasePath, fabShadowPaint);
            canvas.restore();

            canvas.save();
            canvas.translate(cx, cy);
            if (Math.abs(renderRotation) > 1e-4f) {
                canvas.rotate(renderRotation);
            }
            fabMorphPaint.setColor(themedBackgroundColor);
            canvas.drawPath(fabBasePath, fabMorphPaint);
            if (fabPressMix > 0.002f) {
                int stateColor = themedIconColorSet ? themedIconColor : 0xFFFFFFFF;
                int stateAlpha = Math.round(255f * Material3Tokens.PRESSED_STATE_LAYER_OPACITY * fabPressMix);
                fabMorphPaint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(stateColor, stateAlpha));
                canvas.drawPath(fabBasePath, fabMorphPaint);
            }
            canvas.restore();

            if (needsSpin && isAttachedToWindow() && isShown()) {
                postInvalidateOnAnimation();
            }
        }
        super.draw(canvas);
    }

    @Override
    public void setTranslationY(float translationY) {
        if (internalTranslationY != translationY) {
            setTranslationInternal = true;
            super.setTranslationY(translationY + additionalTranslationY);
            setTranslationInternal = false;
            internalTranslationY = translationY;
        }
    }

    @Override
    public float getTranslationY() {
        if (setTranslationInternal) {
            return super.getTranslationY();
        }

        return internalTranslationY;
    }

    public void addAdditionalView(View view) {
        if (additionalContentViews == null) {
            additionalContentViews = new ArrayList<>();
        }
        additionalContentViews.add(view);
        setAnimatedVisibility(view, 1f - animatorProgressVisible.getFloatValue());
    }

    public static void setAnimatedVisibility(@Nullable View v, float f) {
        if (v == null) {
            return;
        }

        v.setAlpha(f);
        v.setScaleX(lerp(0.4f, 1f, f));
        v.setScaleY(lerp(0.4f, 1f, f));
        v.setVisibility(f > 0 ? VISIBLE : GONE);
    }
}
