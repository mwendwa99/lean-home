package io.github.mwendwa99.leanhome;

import java.util.Arrays;

final class MenusTest {
    static void testAnInstalledAppBelowTheFirstRow() {
        T.eq(Arrays.asList(Menus.MOVE, Menus.HIDE, Menus.UNINSTALL, Menus.INFO), Arrays.asList(Menus.forApp(false, true, true)));
    }

    static void testASystemAppCantBeUninstalled() {
        T.eq(Arrays.asList(Menus.MOVE, Menus.HIDE, Menus.INFO), Arrays.asList(Menus.forApp(false, false, true)));
    }

    static void testRecentAppsCantBeMoved() {
        T.eq(Arrays.asList(Menus.HIDE, Menus.UNINSTALL, Menus.INFO), Arrays.asList(Menus.forApp(false, true, false)));
    }

    static void testLeanHomeCantBeHiddenOrUninstalled() {
        // Its tile is the way to Original: even if asked, never Hide or Uninstall.
        T.eq(Arrays.asList(Menus.MOVE, Menus.INFO), Arrays.asList(Menus.forApp(true, true, true)));
    }
}
