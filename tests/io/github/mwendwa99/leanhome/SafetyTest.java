package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class SafetyTest {
    private static Set<String> set(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    static void testTargetsOrder() {
        List<String> t = Safety.targets(Safety.GOOGLE_HOME, "com.google.android.apps.tv.dreamx/.Dream");
        T.eq(Arrays.asList("com.google.android.apps.tv.launcherx", Safety.GOOGLE_SETUP, "com.google.android.apps.tv.dreamx"),
                t.subList(0, 3));
        T.eq(Arrays.asList(Safety.DEBLOAT), t.subList(3, t.size()));
    }

    static void testTargetsSkipsOurOwnAndDuplicates() {
        T.yes(!Safety.targets(Safety.PKG + "/.HomeActivity", Safety.PKG + "/.Screensaver").contains(Safety.PKG),
                "our own package is never a target");
        List<String> t = Safety.targets("a.b/.H", "a.b/.D");
        T.eq(1, Collections.frequency(t, "a.b"));
    }

    static void testProtectedNeverDisabled() {
        List<String> targets = Arrays.asList("com.tcl.tv", "com.google.android.gms", "com.tcl.gallery");
        T.eq(Collections.singletonList("com.tcl.gallery"),
                Safety.toDisable(targets, new HashSet<>(targets), Collections.<String>emptySet()));
    }

    static void testWifiOwnerNeverDisabled() {
        List<String> targets = Arrays.asList(Safety.GOOGLE_SETUP, "com.tcl.gallery");
        T.eq(Collections.singletonList("com.tcl.gallery"),
                Safety.toDisable(targets, new HashSet<>(targets), set(Safety.GOOGLE_SETUP)));
    }

    static void testMissingSkipped() {
        T.eq(Collections.singletonList("com.tcl.gallery"),
                Safety.toDisable(Arrays.asList("com.tcl.keyhelp", "com.tcl.gallery"), set("com.tcl.gallery"),
                        Collections.<String>emptySet()));
    }

    static void testOwnPackageNeverDisabled() {
        T.eq(new ArrayList<String>(), Safety.toDisable(Collections.singletonList(Safety.PKG), set(Safety.PKG),
                Collections.<String>emptySet()));
    }

    static void testListsDontOverlap() {
        for (String pkg : Safety.DEBLOAT) T.yes(!Safety.PROTECTED.contains(pkg), pkg + " is both turned off and protected");
        T.eq(23, Safety.DEBLOAT.length);
        List<String> d = Arrays.asList(Safety.DEBLOAT);
        for (String pkg : new String[] {"com.tcl.tv.tclhome_passive", "com.tcl.ui_mediaCenter", "com.tcl.gallery",
                "com.tcl.keyhelp", "com.tcl.assistant", "com.tcl.MultiScreenInteraction_TV",
                "com.google.android.apps.nbu.smartconnect.tv", "com.google.android.feedback", "com.android.printspooler"}) {
            T.yes(d.contains(pkg), pkg + " missing from DEBLOAT");
        }
    }

    static void testVoiceAndTvProtected() {
        for (String pkg : new String[] {"com.google.android.katniss", "com.tcl.tv", "com.tcl.tvinput", "com.tcl.ttvs",
                "com.google.android.apps.mediashell", "com.android.providers.tv", Safety.PKG}) {
            T.yes(Safety.PROTECTED.contains(pkg), pkg + " should be protected");
        }
    }

    static void testRealHome() {
        T.eq(Safety.GOOGLE_HOME, Safety.realHome(Safety.GOOGLE_SETUP + "/.RecoveryActivity"));
        T.eq("x/.Y", Safety.realHome("x/.Y"));
    }

    static void testPackageOf() {
        T.eq(null, Safety.packageOf(""));
        T.eq(null, Safety.packageOf(null));
        T.eq("a.b", Safety.packageOf("a.b/.C"));
        T.eq("a.b", Safety.packageOf("a.b"));
    }
}
