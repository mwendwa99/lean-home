package io.github.mwendwa99.leanhome;

import java.util.Arrays;

final class AccentTest {
    private static int[] fill(int n, int color) {
        int[] p = new int[n];
        Arrays.fill(p, color);
        return p;
    }

    private static int red(int c) { return (c >> 16) & 0xFF; }
    private static int green(int c) { return (c >> 8) & 0xFF; }
    private static int blue(int c) { return c & 0xFF; }

    static void testASolidColourIsItself() {
        T.eq(0xFFE50914, Accent.pick(fill(100, 0xFFE50914)));
    }

    static void testGreyWhiteAndBlackGiveGraphite() {
        int[] p = fill(300, 0xFFFFFFFF);
        Arrays.fill(p, 100, 200, 0xFF000000);
        Arrays.fill(p, 200, 300, 0xFF808080);
        T.eq(Accent.GRAPHITE, Accent.pick(p));
    }

    static void testASmallLogoOnWhiteStillCounts() {
        // YouTube: mostly white, a red logo on a few percent of the tile.
        int[] p = fill(1000, 0xFFFFFFFF);
        Arrays.fill(p, 0, 50, 0xFFFF0000);
        T.eq(0xFFFF0000, Accent.pick(p));
    }

    static void testTheCommonestVividHueWins() {
        int[] p = fill(100, 0xFF1DB954);   // Spotify green
        Arrays.fill(p, 0, 20, 0xFF2040FF);
        T.yes(green(Accent.pick(p)) > red(Accent.pick(p)) && green(Accent.pick(p)) > blue(Accent.pick(p)), "green wins");
    }

    static void testTransparentPixelsDontCount() {
        T.eq(Accent.GRAPHITE, Accent.pick(fill(50, 0x00FF0000)));
        T.eq(Accent.GRAPHITE, Accent.pick(new int[0]));
    }

    static void testShadeKeepsTheHue() {
        int deep = Accent.shade(0xFFFF8000, 0.5f);
        T.eq(128, red(deep));
        T.eq(64, green(deep));
        T.eq(0, blue(deep));
        T.eq(0xFF000000, Accent.shade(0xFF000000, 0.5f));
    }

    static void testWithAlpha() {
        T.eq(0x80123456, Accent.withAlpha(0xFF123456, 0x80));
    }
}
