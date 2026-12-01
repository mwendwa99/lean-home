package io.github.mwendwa99.leanhome;

final class RemoteMapTest {
    static void testStreamingButtons() {
        T.eq("com.netflix.ninja", RemoteMap.appFor(4062));
        T.eq("com.google.android.youtube.tv", RemoteMap.appFor(190));
        T.eq("com.amazon.amazonvideo.livingroom", RemoteMap.appFor(4099));
    }

    static void testGuardOpensSpotify() {
        T.eq("com.spotify.tv.android", RemoteMap.appFor(RemoteMap.KEY_GUARD));
        T.eq(4140, RemoteMap.KEY_GUARD);
    }

    static void testOtherKeysAreLeftAlone() {
        T.eq(null, RemoteMap.appFor(23));    // OK
        T.eq(null, RemoteMap.appFor(4));     // Back
        T.eq(null, RemoteMap.appFor(3));     // Home
    }

    static void testThisTvsBluetoothRemoteIsNotAGameController() {
        // BT_RC813_MA reports keyboard | dpad | joystick (0x01000311), but it's the TV's remote.
        T.yes(!RemoteMap.fromGameController(0x01000311), "the TCL Bluetooth remote counts as a remote");
        T.yes(!RemoteMap.fromGameController(0x00000101), "a plain keyboard-type remote counts as a remote");
    }

    static void testARealGamepadIsLeftAlone() {
        // A gamepad: gamepad | joystick | keyboard.
        T.yes(RemoteMap.fromGameController(0x01000511), "a gamepad's buttons never open apps");
        T.yes(RemoteMap.fromGameController(0x00000401), "gamepad source alone");
    }

    static void testSettingsButtonOpensQuickSettings() {
        // BT_RC813_MA's gear sends TCL_SET (4077); other remotes send KEYCODE_SETTINGS (176). Google TV's panel for
        // them is in launcherx, which Lean Home turns off.
        T.eq(RemoteMap.QUICK_SETTINGS, RemoteMap.actionFor(4077));
        T.eq(RemoteMap.QUICK_SETTINGS, RemoteMap.actionFor(176));
        T.eq(null, RemoteMap.appFor(4077));
    }

    static void testAppsButtonGoesHome() {
        T.eq(RemoteMap.HOME, RemoteMap.actionFor(284));   // KEYCODE_ALL_APPS
    }

    static void testProfileButtonOpensSettings() {
        // Profiles and the Accounts page both live in launcherx, which Lean Home turns off.
        T.eq(RemoteMap.SETTINGS, RemoteMap.actionFor(288));   // KEYCODE_PROFILE_SWITCH
        T.eq("android.settings.SETTINGS", RemoteMap.SETTINGS);
    }

    static void testChannelButtonOnTheHomeScreenOpensLiveTv() {
        // The Channel button sends 4001; TCL's system turns it into GUIDE (172) and swallows that before any app sees it.
        T.eq(RemoteMap.AERIAL_TV, RemoteMap.onHomeScreen(4001));
        T.eq(RemoteMap.AERIAL_TV, RemoteMap.onHomeScreen(172));   // other remotes' Guide button
        T.eq(null, RemoteMap.onHomeScreen(23));            // OK
        T.eq(null, RemoteMap.actionFor(4001));             // inside live TV and other apps, the button stays theirs
        T.eq(null, RemoteMap.appFor(4001));
    }

    static void testOtherKeysHaveNoAction() {
        T.eq(null, RemoteMap.actionFor(23));    // OK
        T.eq(null, RemoteMap.actionFor(4));     // Back
        T.eq(null, RemoteMap.actionFor(3));     // Home: the system's own
        T.eq(null, RemoteMap.actionFor(4062));  // Netflix: an app, not an action
    }

    static void testTheBluetoothRemotesYouTubeButton() {
        // BT_RC813_MA sends TCL_YOUTUBE (4065), not BUTTON_3 (190).
        T.eq("com.google.android.youtube.tv", RemoteMap.appFor(4065));
    }
}
