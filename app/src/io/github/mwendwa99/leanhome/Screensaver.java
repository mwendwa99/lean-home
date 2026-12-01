// Adapted from Free My TV (MIT, Copyright (c) 2026 Free My TV contributors).
package io.github.mwendwa99.leanhome;

import android.content.Intent;
import android.service.dreams.DreamService;
import android.view.KeyEvent;

/**
 * The Lean Home screensaver (set in Lean Home mode via `settings put secure screensaver_components`): a slideshow of the
 * kids' artwork with the time (SlideshowView), or a dim clock until there is artwork. The system still decides when it
 * starts and when the TV turns off. OK opens the app of the title on screen; any other key just wakes the TV.
 */
public class Screensaver extends DreamService {
    private SlideshowView view;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        Watchdog.install(this);
        setInteractive(true);   // to see OK; every other key still ends the screensaver (dispatchKeyEvent)
        setFullscreen(true);
        setScreenBright(true);   // the pictures change and the clock moves: no burn-in
        view = new SlideshowView(this);
        setContentView(view);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        boolean ok = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                || key == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (ok && event.getAction() == KeyEvent.ACTION_DOWN) return true;   // acted on when released
        if (ok) open(view == null ? "" : view.currentPkg());
        finish();
        return true;
    }

    /** Opens the title's app ("" or an app that isn't there: nothing, the screensaver just ends). */
    private void open(String pkg) {
        if (pkg.isEmpty()) return;
        try {
            Intent intent = RemoteKeys.launchIntent(getPackageManager(), pkg);
            if (intent == null) return;
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            AppLog.w("screensaver couldn't open " + pkg + ": " + t);
        }
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        if (view != null) view.start();
    }

    @Override public void onDreamingStopped() {
        if (view != null) view.stop();
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        if (view != null) view.stop();
        super.onDetachedFromWindow();
    }
}
