// Adapted from Free My TV (MIT, Copyright (c) 2026 Free My TV contributors).
package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the switch turns off, and what it must never touch. No Android imports: unit-tested on the computer. */
final class Safety {
    private Safety() {}

    static final String PKG = "io.github.mwendwa99.leanhome";
    /** Google TV's home screen: the fallback when the TV's own one wasn't recorded. */
    static final String GOOGLE_HOME = "com.google.android.apps.tv.launcherx/.home.HomeActivity";
    /** Google TV has a RecoveryActivity that would take over the home screen without its launcher. */
    static final String GOOGLE_SETUP = "com.google.android.tungsten.setupwraith";

    /** Turned off in Lean Home mode, when the TV has them. The TV's own home screen and screensaver are added at switch time. */
    static final String[] DEBLOAT = {
        "com.google.android.play.games", "com.google.android.youtube.tvmusic",        // Play Games, YouTube Music
        // TCL
        "com.tcl.magiconnectfree", "com.tcl.miracast",                                // screen mirroring apps
        "com.tcl.waterfall.overseas", "com.tcl.channelplus",                          // TCL Channel and its Live TV
        "com.tcl.messagebox", "com.tcl.usercenter",                                   // TCL messages and account
        "com.tcl.exhibit", "com.tcl.esticker", "com.tcl.hotelmenu",                   // store demo, hotel menu
        "com.tcl.repairguide", "com.tcl.ocean.instructions", "com.tcl.logkit",        // repair guide, manual, logs
        // Lean Home's additions
        "com.tcl.tv.tclhome_passive",                                                 // TCL's background home helper
        "com.tcl.ui_mediaCenter",                                                     // TCL media player for USB
        "com.tcl.gallery",                                                            // TCL photo gallery
        "com.tcl.keyhelp",                                                            // remote-button help overlay
        "com.tcl.assistant",                                                          // TCL's own assistant
        "com.tcl.MultiScreenInteraction_TV",                                          // TCL phone-to-TV app link
        "com.google.android.apps.nbu.smartconnect.tv",                                // Google "smart connect" helper
        "com.google.android.feedback",                                                // Google feedback reporter
        "com.android.printspooler",                                                   // printing
    };

    /** Never turned off, not even by mistake (picture, sound, inputs, remote, voice, store). Checked before every disable. */
    static final Set<String> PROTECTED = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "com.tcl.ttvs", "com.tvos", "com.tcl.systemserver", "com.tcl.systemui.plugin", "com.tcl.tv", "com.tcl.tvinput",
        "com.tcl.hearaid", "com.dolby.android.audio.service", "com.tcl.globalkeyoverlay", "com.tcl.autopair",
        "com.tcl.UpdatePeripheral", "com.tcl.dashboard", "com.tcl.suspension", "com.tcl.providers.config",
        "com.tcl.gamebar", "com.tcl.airplay2", "com.mirakulo.astrotv.service", "com.tcl.initsetup",
        "com.tcl.useragreement", "com.tcl.factory.view", "com.tcl.guard", "com.tcl.t_solo",
        "com.google.android.gms", "com.google.android.gsf", "com.android.vending", "com.google.android.apps.mediashell",
        "com.google.android.tv.remote.service", "com.google.android.inputmethod.latin", "com.google.android.webview",
        "com.android.tv.settings", "com.android.systemui", "android", PKG,
        // Lean Home's additions
        "com.tcl.partnercustomizer", "com.tcl.settings", "com.tcl.system.server", "com.tcl.inputmethod.international",
        "com.google.android.katniss", "com.android.providers.tv", "com.android.bluetooth")));

    /** "package/activity" → "package"; the whole string without a slash; null for null or "". */
    static String packageOf(String component) {
        if (component == null || component.isEmpty()) return null;
        int slash = component.indexOf('/');
        return slash > 0 ? component.substring(0, slash) : component;
    }

    /**
     * Some TCL TVs leave the HOME role with Google TV's recovery home, while launcherx is the one that answers the Home
     * button. Treat that as launcherx, or it stays on and "original" restores the recovery screen.
     */
    static String realHome(String home) {
        return home.startsWith(GOOGLE_SETUP + "/") ? GOOGLE_HOME : home;
    }

    /** What to turn off: the TV's own home screen, Google TV's recovery home, the TV's screensaver, then DEBLOAT. */
    static List<String> targets(String homeComponent, String dreamComponent) {
        List<String> out = new ArrayList<>();
        add(out, packageOf(homeComponent));
        add(out, GOOGLE_SETUP);
        add(out, packageOf(dreamComponent));
        for (String pkg : DEBLOAT) add(out, pkg);
        return out;
    }

    private static void add(List<String> out, String pkg) {
        if (pkg != null && !pkg.equals(PKG) && !out.contains(pkg)) out.add(pkg);
    }

    /** The targets that may really be turned off: installed, not protected, not ours, and not owners of a Wi-Fi network. */
    static List<String> toDisable(List<String> targets, Set<String> present, Set<String> wifiOwners) {
        List<String> out = new ArrayList<>();
        for (String pkg : targets) {
            if (PROTECTED.contains(pkg) || !present.contains(pkg) || wifiOwners.contains(pkg) || pkg.equals(PKG)) continue;
            out.add(pkg);
        }
        return out;
    }
}
