package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class OrderingTest {
    private static Map<String, Long> times(Object... kv) {
        Map<String, Long> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], ((Number) kv[i + 1]).longValue());
        return m;
    }

    private static List<String> list(String... s) {
        return Arrays.asList(s);
    }

    private static final Set<String> NONE = Collections.emptySet();
    private static final Map<String, Long> NEVER = Collections.emptyMap();

    static void testRecentNewestFirst() {
        T.eq(list("b", "c", "a"), Ordering.recent(times("a", 100, "b", 300, "c", 200), NEVER, list("a", "b", "c"), NONE));
    }

    static void testOwnLaunchBeatsOlderUsage() {
        T.eq(list("a", "b"), Ordering.recent(times("a", 100, "b", 300), times("a", 400), list("a", "b"), NONE));
    }

    static void testRecentDropsHiddenUninstalledAndSelf() {
        T.eq(list("a"), Ordering.recent(times("a", 1, "gone", 5, "h", 4, Safety.PKG, 9), NEVER,
                list("a", "h", Safety.PKG), new HashSet<>(list("h"))));
    }

    static void testRecentEmptyWithoutHistory() {
        T.eq(new ArrayList<String>(), Ordering.recent(NEVER, NEVER, list("a", "b"), NONE));
    }

    static void testRecentCappedAtSix() {
        Map<String, Long> used = new HashMap<>();
        List<String> installed = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            used.put("p" + i, (long) i);
            installed.add("p" + i);
        }
        T.eq(list("p8", "p7", "p6", "p5", "p4", "p3"), Ordering.recent(used, NEVER, installed, NONE));
    }

    static void testRecentTiesKeepInstalledOrder() {
        T.eq(list("b", "a"), Ordering.recent(times("a", 5, "b", 5), NEVER, list("b", "a"), NONE));
    }

    static void testGridUserOrderThenRest() {
        T.eq(list("c", "a", "b", "d"), Ordering.grid(list("a", "b", "c", "d"), list("c", "gone", "a"), NONE));
    }

    static void testGridHides() {
        T.eq(list("a", "c"), Ordering.grid(list("a", "b", "c"), new ArrayList<String>(), new HashSet<>(list("b"))));
    }

    static void testGridKeepsSelf() {
        T.yes(Ordering.grid(list("a", Safety.PKG), new ArrayList<String>(), NONE).contains(Safety.PKG),
                "Lean Home's own tile stays in the grid");
    }

    static void testMoveClamps() {
        T.eq(list("a", "b", "c"), Ordering.move(list("a", "b", "c"), "a", -1));
        T.eq(list("b", "a", "c"), Ordering.move(list("a", "b", "c"), "a", 1));
        T.eq(list("a", "b", "c"), Ordering.move(list("a", "b", "c"), "c", 5));
    }

    static void testMoveUnknownLeavesOrder() {
        T.eq(list("a", "b"), Ordering.move(list("a", "b"), "zz", 1));
    }

    static void testGridNeverHidesSelf() {
        T.yes(Ordering.grid(list("a", Safety.PKG), new ArrayList<String>(), new HashSet<>(list(Safety.PKG))).contains(Safety.PKG),
                "Lean Home's tile is the way to Original: it can't be hidden");
    }

    static void testHomeRecentFirstNoDuplicates() {
        T.eq(list("b", "a", "c", Ordering.SETTINGS_TILE, Ordering.ADD_TILE, Ordering.TOP_TILE), Ordering.home(list("b", "a"), list("a", "b", "c")));
    }

    static void testHomeCapsRecentAtFive() {
        // Only 5 recent apps lead; r6 and r7 come later in the grid's own order.
        T.eq(list("r1", "r2", "r3", "r4", "r5", "r7", "r6", Ordering.SETTINGS_TILE, Ordering.ADD_TILE, Ordering.TOP_TILE),
                Ordering.home(list("r1", "r2", "r3", "r4", "r5", "r6", "r7"), list("r7", "r6", "r1")));
    }

    static void testHomeSpecialsLast() {
        T.eq(list("a", Ordering.SETTINGS_TILE, Ordering.ADD_TILE, Ordering.TOP_TILE), Ordering.home(new ArrayList<String>(), list("a")));
    }

    static void testHomeEmpty() {
        T.eq(list(Ordering.SETTINGS_TILE, Ordering.ADD_TILE, Ordering.TOP_TILE), Ordering.home(new ArrayList<String>(), new ArrayList<String>()));
    }


    static void testMoveToPlacesTheApp() {
        T.eq(list("b", "c", "a", "d"), Ordering.moveTo(list("a", "b", "c", "d"), "a", 2));
        T.eq(list("d", "a", "b", "c"), Ordering.moveTo(list("a", "b", "c", "d"), "d", 0));
    }

    static void testMoveToClamps() {
        T.eq(list("b", "c", "a"), Ordering.moveTo(list("a", "b", "c"), "a", 9));
        T.eq(list("c", "a", "b"), Ordering.moveTo(list("a", "b", "c"), "c", -4));
    }

    static void testMoveToUnknownLeavesOrder() {
        T.eq(list("a", "b"), Ordering.moveTo(list("a", "b"), "zz", 0));
    }

    static void testArrangedTakesTheAppsBetweenRecentAndSpecials() {
        // Home grid: 2 recent, 3 arranged, then the special tiles.
        List<String> home = list("r1", "r2", "a", "b", "c", Ordering.SETTINGS_TILE, Ordering.ADD_TILE, Ordering.TOP_TILE);
        T.eq(list("a", "b", "c"), Ordering.arranged(home, 2));
    }


    static void testMergeKeepsRecentAppsInTheirPlace() {
        // R is in the recent row (not arranged); the person moved c to the front of the arranged apps.
        T.eq(list("c", "R", "a", "b"), Ordering.merge(list("a", "R", "b", "c"), list("c", "a", "b")));
    }

    static void testMergeWithNothingSavedYet() {
        T.eq(list("b", "R1", "a", "R2"), Ordering.merge(list("a", "R1", "b", "R2"), list("b", "a")));
    }

    static void testMergeAddsNewAppsAtTheEnd() {
        T.eq(list("b", "a", "new"), Ordering.merge(list("a", "b"), list("b", "a", "new")));
    }

    static void testAddableAppsAreThePhoneOnlyOnes() {
        T.eq(list("clock", "mic"), Ordering.addable(list("clock", "netflix", "mic", "clock"), list("netflix", "youtube")));
    }

    static void testLeanHomeAndTheTvSetupAreNeverAddable() {
        T.eq(list("clock"), Ordering.addable(list(Safety.PKG, Ordering.TCL_SETUP, "clock"), list()));
    }
}
