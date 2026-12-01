package io.github.mwendwa99.leanhome;

import android.util.Log;

/** The app's log (adb logcat -s LeanHome). */
final class AppLog {
    private AppLog() {}

    static void w(String message) {
        // Warning level: this TV's log hides apps' info messages.
        Log.w("LeanHome", message);
    }
}
