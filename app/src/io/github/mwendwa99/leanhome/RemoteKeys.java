// Adapted from Free My TV (MIT, Copyright (c) 2026 Free My TV contributors).
package io.github.mwendwa99.leanhome;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.view.KeyEvent;

/**
 * The remote's app buttons on TCL TVs (which app each opens: RemoteMap). The stock home screen opens Netflix, YouTube
 * and Prime for them; with it off, the keys still arrive, so we open those apps. The Guard button opens Spotify: the
 * accessibility key filter sees it before TCL's system would start TCL Guard, and consuming it stops that. The YouTube
 * button (BUTTON_3) never reaches an app's window either; only the accessibility service's key filter
 * (RemoteKeyService) sees it. The gear, All apps and Profile buttons open parts of Google TV's home (launcherx), which
 * Lean Home turns off: they open TCL's quick-settings bar, Lean Home and the TV's Settings instead.
 */
final class RemoteKeys {
    private RemoteKeys() {}

    /** The Channel-type key pressed while Lean Home was in front, until it's released; 0 when none. */
    private static int homeKey;

    /** The key codes are TCL's: on other brands they can be other buttons, so nothing here runs there. */
    static boolean supported() {
        return "TCL".equalsIgnoreCase(Build.MANUFACTURER) || "TCL".equalsIgnoreCase(Build.BRAND);
    }

    /** Opens the app for this key on its first press. True if the key is ours (it is then consumed). */
    static boolean onKey(Context c, KeyEvent e) {
        if (!supported()) return false;
        // BUTTON_3 is also a game controller's button: keys from a gamepad are left alone (RemoteMap).
        if (RemoteMap.fromGameController(e.getSource())) return false;
        String pkg = RemoteMap.appFor(e.getKeyCode());
        String action = RemoteMap.actionFor(e.getKeyCode());
        if (pkg == null && action == null && RemoteMap.onHomeScreen(e.getKeyCode()) != null) {
            // Pressed on Lean Home: the rest of that press (repeats, release) is ours too, though live TV is in front
            // by then. TCL's service acts on the release and would open the channel guide over live TV.
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                homeKey = HomeActivity.inFront ? e.getKeyCode() : 0;
            }
            if (homeKey == e.getKeyCode()) {
                action = RemoteMap.onHomeScreen(e.getKeyCode());
                if (e.getAction() == KeyEvent.ACTION_UP) homeKey = 0;
            }
        }
        Intent app = pkg == null ? null : launchIntent(c.getPackageManager(), pkg);
        // An app that isn't installed leaves its button to the TV (Guard without Spotify still opens TCL Guard).
        if (app == null && action == null) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            if (app != null) {
                AppLog.w("remote key " + e.getKeyCode() + " -> " + pkg);
                c.startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else {
                AppLog.w("remote key " + e.getKeyCode() + " -> " + action);
                runAction(c, action);
            }
        }
        return true;
    }

    /** Opens what RemoteMap.actionFor or onHomeScreen names, falling back to the TV's Settings or live TV app. */
    private static void runAction(Context c, String action) {
        if (RemoteMap.HOME.equals(action)) {
            start(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        } else if (RemoteMap.QUICK_SETTINGS.equals(action)) {
            if (!start(c, new Intent(RemoteMap.QUICK_SETTINGS))) start(c, new Intent(Settings.ACTION_SETTINGS));
        } else if (RemoteMap.SETTINGS.equals(action)) {
            start(c, new Intent(Settings.ACTION_SETTINGS));
        } else if (RemoteMap.AERIAL_TV.equals(action)) {
            // CLEAR_TOP: live TV is usually already running, and without it Android only brings it forward unchanged.
            Intent aerial = new Intent("tcl.sys.intent.action.TV").setPackage("com.tcl.tv")
                    .putExtra("targetSource", "DTV").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (!start(c, aerial)) {
                Intent tv = launchIntent(c.getPackageManager(), "com.tcl.tv");
                if (tv != null) start(c, tv);
            }
        }
    }

    private static boolean start(Context c, Intent intent) {
        try {
            c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException e) {
            AppLog.w("no screen for " + intent.getAction());
            return false;
        }
    }

    /** The app's TV launch intent, else its phone one, else null. */
    static Intent launchIntent(PackageManager pm, String pkg) {
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        return intent != null ? intent : pm.getLaunchIntentForPackage(pkg);
    }
}
