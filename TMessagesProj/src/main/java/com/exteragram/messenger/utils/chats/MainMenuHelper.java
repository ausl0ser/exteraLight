/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.utils.chats;

import org.telegram.ui.ActionBar.BaseFragment;

import java.util.List;
import java.util.Map;

/**
 * Compatibility shim for plugins (e.g. Expressive FAB) referencing the pre-refactor
 * MainMenuHelper package {@code com.exteragram.messenger.utils.chats.MainMenuHelper}.
 */
public final class MainMenuHelper {

    private MainMenuHelper() {
    }

    public static com.exteragram.messenger.drawer.MainMenuHelper.MenuContext createMenuContext(int currentAccount, BaseFragment fragment) {
        return com.exteragram.messenger.drawer.MainMenuHelper.createMenuContext(currentAccount, fragment);
    }

    public static com.exteragram.messenger.drawer.MainMenuHelper.MenuContext createMenuContext(
            int currentAccount, BaseFragment fragment, Runnable archiveClick, Map<String, Object> pluginContextData) {
        return com.exteragram.messenger.drawer.MainMenuHelper.createMenuContext(currentAccount, fragment, archiveClick, pluginContextData);
    }

    public static List<com.exteragram.messenger.drawer.MainMenuHelper.MenuItemInfo> resolveDrawerMenuItems(
            int itemId, com.exteragram.messenger.drawer.MainMenuHelper.MenuContext menuContext) {
        return com.exteragram.messenger.drawer.MainMenuHelper.resolveDrawerMenuItems(itemId, menuContext);
    }

    public static com.exteragram.messenger.drawer.MainMenuHelper.MenuItemInfo resolveMenuItem(
            int itemId, int currentAccount, BaseFragment fragment) {
        return com.exteragram.messenger.drawer.MainMenuHelper.resolveMenuItem(itemId, currentAccount, fragment);
    }

    public static com.exteragram.messenger.drawer.MainMenuHelper.MenuItemInfo resolveMenuItem(
            int itemId, com.exteragram.messenger.drawer.MainMenuHelper.MenuContext menuContext) {
        return com.exteragram.messenger.drawer.MainMenuHelper.resolveMenuItem(itemId, menuContext);
    }
}
