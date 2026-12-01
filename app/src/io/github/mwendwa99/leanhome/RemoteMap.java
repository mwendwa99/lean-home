package io.github.mwendwa99.leanhome;

/**
 * Which app each of the remote's app buttons opens (TCL key codes). Any other key returns null and goes on as if Lean
 * Home weren't there. No Android imports: unit-tested on the computer.
 */
final class RemoteMap {
    private RemoteMap() {}

    static final int KEY_NETFLIX = 4062, KEY_YOUTUBE = 190, KEY_PRIME = 4099;
    /** TCL_YOUTUBE: what this TV's Bluetooth remote sends for YouTube (TCL's own handler only broadcasts to the stock home). */
    static final int KEY_TCL_YOUTUBE = 4065;
    /** TCL's Guard button (scan code 0x0c003f): the system would open TCL Guard; here it opens Spotify. */
    static final int KEY_GUARD = 4140;

    /** InputDevice.SOURCE_GAMEPAD (button class bit included). */
    private static final int SOURCE_GAMEPAD = 0x00000401;

    /**
     * A real gamepad (BUTTON_3 is also a gamepad button, so its keys must never open apps). Only the gamepad bit counts:
     * this TV's Bluetooth remote also reports the joystick bit (source 0x01000311) and is still the remote.
     */
    static boolean fromGameController(int source) {
        return (source & SOURCE_GAMEPAD) == SOURCE_GAMEPAD;
    }

    /** KEYCODE_SETTINGS, and TCL_SET: what this TV's Bluetooth remote sends for its gear button. */
    static final int KEY_SETTINGS = 176, KEY_TCL_SET = 4077;
    /** KEYCODE_ALL_APPS. */
    static final int KEY_ALL_APPS = 284;
    /** KEYCODE_PROFILE_SWITCH: the Profile button. */
    static final int KEY_PROFILE = 288;

    /** TCL's quick-settings bar (com.tcl.settings): Google TV's panel for the gear is in launcherx, which is off. */
    static final String QUICK_SETTINGS = "com.tcl.settings.action.QUICKSETTINGS";
    /** The home screen (Lean Home in Lean Home mode): Google TV's all-apps screen is in launcherx too. */
    static final String HOME = "home";
    /**
     * The TV's Settings (android.settings.SETTINGS). Google TV's "Who's watching?" picker is in launcherx, and so is the
     * Accounts & profiles page (it loads forever without it): the owner chose Settings over turning launcherx on.
     */
    static final String SETTINGS = "android.settings.SETTINGS";

    /** What a system button opens now that launcherx is off (QUICK_SETTINGS, HOME or SETTINGS), else null. */
    static String actionFor(int keyCode) {
        switch (keyCode) {
            case KEY_SETTINGS:
            case KEY_TCL_SET: return QUICK_SETTINGS;
            case KEY_ALL_APPS: return HOME;
            case KEY_PROFILE: return SETTINGS;
            default: return null;
        }
    }

    /**
     * The Channel button (TCL 4001), and KEYCODE_GUIDE. TCL's system turns 4001 into GUIDE for the app on screen, and
     * swallows GUIDE before any app sees it: only the accessibility key filter sees these.
     */
    static final int KEY_TCL_CHANNEL = 4001, KEY_GUIDE = 172;
    /**
     * TCL's live TV on the aerial: what its Source menu's "TV" sends (tcl.sys.intent.action.TV, targetSource DTV).
     * Opening com.tcl.tv plainly goes back to the last input, often an HDMI one.
     */
    static final String AERIAL_TV = "aerial-tv";

    /**
     * What a key opens while Lean Home is on screen (AERIAL_TV), else null. Only there: in live TV and other apps the
     * button is theirs (the channel guide), as on the stock home.
     */
    static String onHomeScreen(int keyCode) {
        return keyCode == KEY_TCL_CHANNEL || keyCode == KEY_GUIDE ? AERIAL_TV : null;
    }

    static String appFor(int keyCode) {
        switch (keyCode) {
            case KEY_NETFLIX: return "com.netflix.ninja";
            case KEY_YOUTUBE:
            case KEY_TCL_YOUTUBE: return "com.google.android.youtube.tv";
            case KEY_PRIME: return "com.amazon.amazonvideo.livingroom";
            case KEY_GUARD: return "com.spotify.tv.android";
            default: return null;
        }
    }
}
