package io.github.mwendwa99.leanhome;

import java.util.Arrays;
import java.util.Collections;

final class HomeCacheTest {
    private static HomeCache.Data sample() {
        HomeCache.Data d = new HomeCache.Data();
        d.apps.add(new HomeCache.App("com.netflix.ninja", "Netflix"));
        d.apps.add(new HomeCache.App("com.google.android.youtube.tv", "YouTube"));
        d.recent.add("com.netflix.ninja");
        return d;
    }

    private static String describe(HomeCache.Data d) {
        StringBuilder sb = new StringBuilder();
        for (HomeCache.App a : d.apps) sb.append(a.pkg).append('=').append(a.label).append(';');
        return sb.append(d.recent).toString();
    }

    static void testRoundTrip() {
        HomeCache.Data d = sample();
        T.eq(describe(d), describe(HomeCache.parse(HomeCache.format(d))));
    }

    static void testLabelTabsAndNewlinesBecomeSpaces() {
        HomeCache.Data d = new HomeCache.Data();
        d.apps.add(new HomeCache.App("a.b", "Odd\tname\nhere\r"));
        T.eq("Odd name here ", HomeCache.parse(HomeCache.format(d)).apps.get(0).label);
    }

    static void testWrongVersionIsEmpty() {
        HomeCache.Data d = HomeCache.parse("lean-home-cache 2\na\tx.y\tX\n");
        T.eq(0, d.apps.size());
        T.eq(0, d.recent.size());
    }

    static void testGarbageIsEmpty() {
        HomeCache.Data d = HomeCache.parse("\u0000xyz");
        T.eq(0, d.apps.size());
        T.eq(0, d.recent.size());
    }

    static void testMalformedLinesSkipped() {
        HomeCache.Data d = HomeCache.parse("lean-home-cache 1\na\tonlypkg\nr\t\nzz\tq\na\tx.y\tX\nr\tx.y\n");
        T.eq(1, d.apps.size());
        T.eq("x.y", d.apps.get(0).pkg);
        T.eq(Collections.singletonList("x.y"), d.recent);
    }

    static void testNeverNull() {
        HomeCache.Data d = HomeCache.parse("");
        T.yes(d.apps != null && d.recent != null, "lists are never null");
        HomeCache.Data n = HomeCache.parse(null);
        T.yes(n.apps != null && n.recent != null, "null input gives empty lists");
    }

    static void testRecentOrderKept() {
        HomeCache.Data d = new HomeCache.Data();
        d.recent.addAll(Arrays.asList("c", "a", "b"));
        T.eq(Arrays.asList("c", "a", "b"), HomeCache.parse(HomeCache.format(d)).recent);
    }
}
