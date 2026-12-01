package io.github.mwendwa99.leanhome;

final class PressTest {
    static void testShortPressActivatesOnRelease() {
        Press p = new Press();
        T.eq(Press.NONE, p.ok(true, 0, false, false, true));
        T.eq(Press.ACTIVATE, p.ok(false, 0, false, false, true));
    }

    static void testHoldOpensMenuAndReleaseKeepsItOpen() {
        Press p = new Press();
        p.ok(true, 0, false, false, true);
        T.eq(Press.OPEN_MENU, p.ok(true, 1, false, false, true));
        T.eq(Press.NONE, p.ok(true, 2, false, true, true));
        T.eq(Press.NONE, p.ok(false, 0, false, true, true));
    }

    static void testPressInsideMenuChooses() {
        Press p = new Press();
        p.ok(true, 0, false, false, true);
        p.ok(true, 1, false, false, true);
        p.ok(false, 0, false, true, true);
        T.eq(Press.NONE, p.ok(true, 0, false, true, true));
        T.eq(Press.CHOOSE, p.ok(false, 0, false, true, true));
    }

    static void testShortPressAfterLongPressWorks() {
        Press p = new Press();
        p.ok(true, 0, false, false, true);
        p.ok(true, 1, false, false, true);
        p.ok(false, 0, false, true, true);
        // The menu was closed with Back; the next short press opens the app.
        p.ok(true, 0, false, false, true);
        T.eq(Press.ACTIVATE, p.ok(false, 0, false, false, true));
    }

    static void testReleaseWithoutPressDoesNothing() {
        Press p = new Press();
        T.eq(Press.NONE, p.ok(false, 0, false, false, true));
    }

    static void testCanceledReleaseDoesNothing() {
        Press p = new Press();
        p.ok(true, 0, false, false, true);
        T.eq(Press.NONE, p.ok(false, 0, true, false, true));
    }

    static void testHoldWithoutMenuStillActivatesOnce() {
        Press p = new Press();
        p.ok(true, 0, false, false, false);
        T.eq(Press.NONE, p.ok(true, 1, false, false, false));
        T.eq(Press.ACTIVATE, p.ok(false, 0, false, false, false));
    }

    static void testBackActsOnlyOnMatchedRelease() {
        Press p = new Press();
        T.yes(!p.back(false, false), "a Back release with no press here does nothing");
        p.back(true, false);
        T.yes(p.back(false, false), "press then release acts");
        p.back(true, false);
        T.yes(!p.back(false, true), "a canceled release does nothing");
    }
}
