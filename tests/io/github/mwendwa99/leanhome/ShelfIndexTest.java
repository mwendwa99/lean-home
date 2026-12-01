package io.github.mwendwa99.leanhome;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class ShelfIndexTest {
    private static ShelfIndex.Title t(String pkg, String name, String file) {
        return new ShelfIndex.Title(pkg, name, "Netflix · Popular this week · 2026", file);
    }

    private static String describe(List<ShelfIndex.Title> list) {
        StringBuilder sb = new StringBuilder();
        for (ShelfIndex.Title x : list) sb.append(x.pkg).append('|').append(x.name).append('|').append(x.meta).append('|').append(x.file).append(';');
        return sb.toString();
    }

    static void testRoundTrip() {
        List<ShelfIndex.Title> list = Arrays.asList(t("n", "Film", "movie-1.jpg"), t("p", "Show", "tv-2.jpg"));
        T.eq(describe(list), describe(ShelfIndex.parse(ShelfIndex.format(list))));
    }

    static void testFieldsSanitized() {
        List<ShelfIndex.Title> list = Arrays.asList(t("n", "Two\tParts\nHere", "movie-1.jpg"));
        T.eq("Two Parts Here", ShelfIndex.parse(ShelfIndex.format(list)).get(0).name);
    }

    static void testBadHeaderEmpty() {
        T.eq(0, ShelfIndex.parse("lean-home-shelf 9\nt\tn\tA\tB\tm.jpg\n").size());
        T.eq(0, ShelfIndex.parse(null).size());
        T.eq(0, ShelfIndex.parse("").size());
    }

    static void testPathInFileRejected() {
        List<ShelfIndex.Title> got = ShelfIndex.parse("lean-home-shelf 1\nt\tn\tA\tB\t../x.jpg\nt\tn\tA\tB\ta/b.jpg\nt\tn\tA\tB\tok.jpg\n");
        T.eq(1, got.size());
        T.eq("ok.jpg", got.get(0).file);
    }

    static void testMalformedSkipped() {
        T.eq(1, ShelfIndex.parse("lean-home-shelf 1\nt\tn\tA\nt\tn\tA\tB\tok.jpg\nzz\n").size());
    }

    static void testForAppKeepsOrder() {
        List<ShelfIndex.Title> list = Arrays.asList(t("n", "A", "1.jpg"), t("p", "B", "2.jpg"), t("n", "C", "3.jpg"));
        List<String> names = new ArrayList<>();
        for (ShelfIndex.Title x : ShelfIndex.forApp(list, "n")) names.add(x.name);
        T.eq(Arrays.asList("A", "C"), names);
    }

    static void testForUnknownAppEmpty() {
        T.eq(0, ShelfIndex.forApp(Arrays.asList(t("n", "A", "1.jpg")), "zz").size());
    }
}
