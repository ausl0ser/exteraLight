/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.drawer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.exteralight.modularsections.ModularSectionsConfig;
import com.exteragram.messenger.exteralight.modularsections.ModularSectionsRenderer;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import static org.telegram.messenger.AndroidUtilities.dp;

import androidx.annotation.NonNull;

public class DrawerMenuView extends ScrollView {
    private static final int CONTAINER_VERTICAL_PADDING_DP = 8;
    private static final float DIVIDER_HEIGHT_DP = 1f / AndroidUtilities.density;
    private static final int DIVIDER_HORIZONTAL_MARGIN_DP = 12;
    private static final int DIVIDER_VERTICAL_MARGIN_DP = 8;

    private static final int COLOR_KEY_BACKGROUND = Theme.key_windowBackgroundWhite;

    private final LinearLayout container;
    private Runnable onItemClick;

    private final Paint topGradientPaint = new Paint();
    private LinearGradient topGradient;
    private int lastGradientColor;
    private boolean lastModularApplied;

    public DrawerMenuView(Context context) {
        super(context);
        setVerticalScrollBarEnabled(false);

        container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, dp(CONTAINER_VERTICAL_PADDING_DP), 0, dp(CONTAINER_VERTICAL_PADDING_DP) + AndroidUtilities.navigationBarHeight);
        addView(container, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        applyBackgroundColors();
        updateGradient();
    }

    public void setOnItemClick(Runnable onItemClick) {
        this.onItemClick = onItemClick;
    }

    public void clearMenu() {
        container.removeAllViews();
    }

    public void rebuildMenu(int currentAccount, BaseFragment fragment) {
        clearMenu();
        var menuContext = MainMenuHelper.createMenuContext(currentAccount, fragment);
        boolean hasVisibleItems = false;
        boolean pendingDivider = false;

        for (int i = 0; i < MainMenuLayout.getMainMenuLayout().size(); i++) {
            int id = MainMenuLayout.getMainMenuLayout().get(i);

            if (id == MainMenuItem.DIVIDER.getId()) {
                if (hasVisibleItems) {
                    pendingDivider = true;
                }
                continue;
            }

            var items = MainMenuHelper.resolveDrawerMenuItems(id, menuContext);
            if (items.isEmpty()) {
                continue;
            }

            if (pendingDivider) {
                var divider = new View(getContext());
                divider.setBackgroundColor(Theme.getDividerColor(null));
                container.addView(divider, createDividerLayoutParams());
                pendingDivider = false;
            }

            for (var info : items) {
                var itemView = new DrawerMenuItemView(getContext());
                itemView.setMenuItem(id, currentAccount, info.iconRes(), info.text());
                itemView.setOnClickListener(v -> {
                    if (onItemClick != null) {
                        onItemClick.run();
                    }
                    if (info.onClick() != null) {
                        info.onClick().run();
                    }
                });
                if (info.onLongClick() != null) {
                    itemView.setOnLongClickListener(v -> {
                        if (onItemClick != null) {
                            onItemClick.run();
                        }
                        info.onLongClick().run();
                        return true;
                    });
                }
                container.addView(itemView);
            }
            hasVisibleItems = true;
        }
        applyModularStyling(false);
    }

    public void updateUnreadCounters(int currentAccount) {
        for (int i = 0; i < container.getChildCount(); i++) {
            var child = container.getChildAt(i);
            if (child instanceof DrawerMenuItemView itemView) {
                itemView.updateUnreadCounter(currentAccount);
            }
        }
    }

    public void updateColors() {
        applyBackgroundColors();
        applyModularStyling(true);
        updateGradient();
    }

    private void applyBackgroundColors() {
        int bgColor = Theme.getColor(ModularSectionsConfig.getApplyDrawer()
                ? Theme.key_windowBackgroundGray
                : COLOR_KEY_BACKGROUND);
        setBackgroundColor(bgColor);
        container.setBackgroundColor(bgColor);
    }

    private void applyModularStyling(boolean fromUpdateColors) {
        boolean modular = ModularSectionsConfig.getApplyDrawer();
        boolean modeChanged = modular != lastModularApplied;
        lastModularApplied = modular;
        int count = container.getChildCount();

        if (!modular) {
            for (int i = 0; i < count; i++) {
                View child = container.getChildAt(i);
                if (child instanceof DrawerMenuItemView itemView) {
                    if (modeChanged || !fromUpdateColors) {
                        itemView.clearModularStyle();
                    } else {
                        itemView.updateColors();
                    }
                } else {
                    child.setBackgroundColor(Theme.getDividerColor(null));
                    if (child.getLayoutParams() instanceof LinearLayout.LayoutParams lp) {
                        int h = Math.max(1, dp(DIVIDER_HEIGHT_DP));
                        int v = dp(DIVIDER_VERTICAL_MARGIN_DP);
                        if (lp.height != h || lp.topMargin != v || lp.bottomMargin != v) {
                            lp.height = h;
                            lp.topMargin = v;
                            lp.bottomMargin = v;
                            child.setLayoutParams(lp);
                        }
                    }
                }
            }
            return;
        }

        boolean firstItemHandled = false;
        int i = 0;
        while (i < count) {
            View child = container.getChildAt(i);
            if (!(child instanceof DrawerMenuItemView)) {
                child.setBackgroundColor(0);
                if (child.getLayoutParams() instanceof LinearLayout.LayoutParams lp) {
                    int spacerH = dp(6f);
                    if (lp.height != spacerH || lp.topMargin != 0 || lp.bottomMargin != 0) {
                        lp.height = spacerH;
                        lp.topMargin = 0;
                        lp.bottomMargin = 0;
                        child.setLayoutParams(lp);
                    }
                }
                i++;
                continue;
            }

            int groupStart = i;
            while (i < count && container.getChildAt(i) instanceof DrawerMenuItemView) {
                i++;
            }
            int groupSize = i - groupStart;
            for (int j = 0; j < groupSize; j++) {
                DrawerMenuItemView itemView = (DrawerMenuItemView) container.getChildAt(groupStart + j);
                int pos;
                if (groupSize == 1) {
                    pos = ModularSectionsRenderer.POS_SINGLE;
                } else if (j == 0) {
                    pos = ModularSectionsRenderer.POS_TOP;
                } else if (j == groupSize - 1) {
                    pos = ModularSectionsRenderer.POS_BOTTOM;
                } else {
                    pos = ModularSectionsRenderer.POS_MIDDLE;
                }
                itemView.applyModularStyle(pos, !firstItemHandled);
                firstItemHandled = true;
            }
        }
    }

    private void updateGradient() {
        int color = Theme.getColor(ModularSectionsConfig.getApplyDrawer()
                ? Theme.key_windowBackgroundGray
                : COLOR_KEY_BACKGROUND);
        if (topGradient == null || color != lastGradientColor) {
            lastGradientColor = color;
            topGradient = new LinearGradient(0, 0, 0, dp(16), new int[]{color, 0x00ffffff & color}, null, Shader.TileMode.CLAMP);
            topGradientPaint.setShader(topGradient);
            invalidate();
        }
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
        if (getScrollY() > 0) {
            canvas.save();
            canvas.translate(0, getScrollY());
            canvas.drawRect(0, 0, getWidth(), dp(16), topGradientPaint);
            canvas.restore();
        }
    }

    private static LinearLayout.LayoutParams createDividerLayoutParams() {
        return LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT,
                DIVIDER_HEIGHT_DP,
                Gravity.BOTTOM | Gravity.FILL_HORIZONTAL,
                DIVIDER_HORIZONTAL_MARGIN_DP,
                DIVIDER_VERTICAL_MARGIN_DP,
                DIVIDER_HORIZONTAL_MARGIN_DP,
                DIVIDER_VERTICAL_MARGIN_DP
        );
    }
}
