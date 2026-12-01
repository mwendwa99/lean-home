package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The order of the Recent row and the Apps grid. No Android imports: unit-tested on the computer. */
final class Ordering {
    private Ordering() {}

    static final int MAX_RECENT = 6;
    /** The recent apps that lead the home grid: its first row. */
    static final int HOME_RECENT = 5;
    /** Tiles that aren't apps, always last: Android TV settings, adding apps to the grid, and back to the top. */
    static final String SETTINGS_TILE = "#settings", ADD_TILE = "#add", TOP_TILE = "#top";

    /** The home grid: up to HOME_RECENT recent apps first, then the grid without them, then the special tiles. */
    static List<String> home(List<String> recent, List<String> grid) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < recent.size() && out.size() < HOME_RECENT; i++) {
            if (!out.contains(recent.get(i))) out.add(recent.get(i));
        }
        for (String pkg : grid) if (!out.contains(pkg)) out.add(pkg);
        out.add(SETTINGS_TILE);
        out.add(ADD_TILE);
        out.add(TOP_TILE);
        return out;
    }

    /** Installed, visible apps that were used, newest first (ties keep `installed` order), at most MAX_RECENT. */
    static List<String> recent(Map<String, Long> lastUsed, Map<String, Long> launchedByUs, List<String> installed,
                               Set<String> hidden) {
        final List<String> out = new ArrayList<>();
        final List<Long> when = new ArrayList<>();
        for (String pkg : installed) {
            if (hidden.contains(pkg) || pkg.equals(Safety.PKG)) continue;
            long t = Math.max(time(lastUsed, pkg), time(launchedByUs, pkg));
            if (t <= 0) continue;
            // Insertion keeps ties in installed order (a stable sort by time, newest first).
            int i = 0;
            while (i < when.size() && when.get(i) >= t) i++;
            out.add(i, pkg);
            when.add(i, t);
        }
        return out.size() > MAX_RECENT ? new ArrayList<>(out.subList(0, MAX_RECENT)) : out;
    }

    private static long time(Map<String, Long> m, String pkg) {
        Long t = m.get(pkg);
        return t == null ? 0 : t;
    }

    /**
     * The person's order first (installed ones only), then the rest A–Z as given; hidden apps left out. Lean Home's own
     * tile is never hidden: it's the way to Original.
     */
    static List<String> grid(List<String> installedByLabel, List<String> userOrder, Set<String> hidden) {
        List<String> out = new ArrayList<>();
        for (String pkg : userOrder) {
            if (installedByLabel.contains(pkg) && !isHidden(hidden, pkg) && !out.contains(pkg)) out.add(pkg);
        }
        for (String pkg : installedByLabel) {
            if (!isHidden(hidden, pkg) && !out.contains(pkg)) out.add(pkg);
        }
        return out;
    }

    private static boolean isHidden(Set<String> hidden, String pkg) {
        return hidden.contains(pkg) && !pkg.equals(Safety.PKG);
    }

    /**
     * The order to save after a move: `arranged` fills, in its new order, the places the arranged apps had in the
     * `previous` full order, so the apps not arranged now (the recent row) keep their place for when they leave it.
     * Apps new to the order go at the end.
     */
    static List<String> merge(List<String> previous, List<String> arranged) {
        List<String> out = new ArrayList<>();
        int next = 0;
        for (String pkg : previous) {
            if (arranged.contains(pkg)) {
                if (next < arranged.size()) out.add(arranged.get(next++));
            } else {
                out.add(pkg);
            }
        }
        while (next < arranged.size()) {
            String pkg = arranged.get(next++);
            if (!out.contains(pkg)) out.add(pkg);
        }
        return out;
    }

    /** The order with `pkg` placed at `to` (clamped to the ends). */
    static List<String> moveTo(List<String> order, String pkg, int to) {
        List<String> out = new ArrayList<>(order);
        if (!out.remove(pkg)) return out;
        out.add(Math.max(0, Math.min(out.size(), to)), pkg);
        return out;
    }

    /** The apps the owner arranges: the home grid without its first `recent` tiles and the special tiles. */
    static List<String> arranged(List<String> home, int recent) {
        List<String> out = new ArrayList<>();
        for (int i = recent; i < home.size(); i++) {
            String pkg = home.get(i);
            if (!pkg.startsWith("#")) out.add(pkg);
        }
        return out;
    }

    /** The grid with `pkg` moved `delta` places, clamped to the ends: the new stored order. */
    static List<String> move(List<String> grid, String pkg, int delta) {
        List<String> out = new ArrayList<>(grid);
        int from = out.indexOf(pkg);
        if (from < 0) return out;
        int to = Math.max(0, Math.min(out.size() - 1, from + delta));
        out.remove(from);
        out.add(to, pkg);
        return out;
    }

    /** The TV's first-run setup: it has a phone-style launcher, but opening it could start the TV's setup again. */
    static final String TCL_SETUP = "com.tcl.initsetup";

    /**
     * Apps that can be added to the grid: those with only a phone-style launcher (`phoneApps`, not among `tvApps`),
     * in the given order. Never Lean Home itself or the TV's first-run setup.
     */
    static List<String> addable(List<String> phoneApps, List<String> tvApps) {
        List<String> out = new ArrayList<>();
        for (String pkg : phoneApps) {
            if (tvApps.contains(pkg) || pkg.equals(Safety.PKG) || pkg.equals(TCL_SETUP) || out.contains(pkg)) continue;
            out.add(pkg);
        }
        return out;
    }
}
