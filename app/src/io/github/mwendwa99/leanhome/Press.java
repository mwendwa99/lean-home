package io.github.mwendwa99.leanhome;

/**
 * What an OK or Back key event means on the home screen. A release counts only after a press seen here (the release of
 * an OK pressed inside another app, or one that woke the screensaver, opens nothing), and holding OK opens the menu
 * without the release then choosing in it. No Android imports: unit-tested on the computer.
 */
final class Press {
    static final int NONE = 0, ACTIVATE = 1, OPEN_MENU = 2, CHOOSE = 3;

    private boolean okDown, held, backDown;

    /** `repeat` is the key's repeat count; `canMenu`: the focused tile has a menu. */
    int ok(boolean down, int repeat, boolean canceled, boolean menuOpen, boolean canMenu) {
        if (down) {
            if (repeat == 0) {
                okDown = true;
                held = false;
            } else if (okDown && !held && !menuOpen && canMenu) {
                held = true;
                return OPEN_MENU;
            }
            return NONE;
        }
        boolean pressed = okDown && !canceled && !held;
        okDown = held = false;
        if (!pressed) return NONE;
        return menuOpen ? CHOOSE : ACTIVATE;
    }

    /** True when Back should act (on a release matching a press seen here). */
    boolean back(boolean down, boolean canceled) {
        if (down) {
            backDown = true;
            return false;
        }
        boolean act = backDown && !canceled;
        backDown = false;
        return act;
    }
}
