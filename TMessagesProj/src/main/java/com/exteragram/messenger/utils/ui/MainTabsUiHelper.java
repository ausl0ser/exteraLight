/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.utils.ui;

import android.graphics.drawable.Drawable;
import android.widget.TextView;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.MainTabsLayout;

/**
 * Compatibility shim for plugins (e.g. CompactBottomNav) referencing the pre-refactor
 * package {@code com.exteragram.messenger.utils.ui.MainTabsUiHelper}.
 */
public final class MainTabsUiHelper {

    private MainTabsUiHelper() {
    }

    public static boolean isMaterial3NavigationBar() {
        return com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper.isMaterial3NavigationBar();
    }

    public static int getTabsViewHeightDp() {
        return com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper.getTabsViewHeightDp();
    }

    public static int getTabsFabOffsetDp() {
        return com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper.getTabsFabOffsetDp();
    }

    public static int getBackgroundInset() {
        return com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper.getBackgroundInset();
    }

    public static void applyTabsLayoutStyle(MainTabsLayout tabsView) {
        com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper.applyTabsLayoutStyle(tabsView);
    }

    public static void applyMaterial3MainTabStyle(TextView label) {
        com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper.applyMaterial3MainTabStyle(label);
    }

    public static Drawable createMainTabsScrimBackground(Theme.ResourcesProvider resourcesProvider, boolean circle) {
        return com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper.createMainTabsScrimBackground(resourcesProvider, circle);
    }
}
