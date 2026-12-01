package io.github.mwendwa99.leanhome;

final class WeatherTest {
    static void testClearSkyBySunOrMoon() {
        T.eq(Weather.SUN, Weather.kind(0, true));
        T.eq(Weather.MOON, Weather.kind(0, false));
        T.eq(Weather.SUN, Weather.kind(1, true));
    }

    static void testCloudsFogRainSnowStorm() {
        T.eq(Weather.PARTLY_DAY, Weather.kind(2, true));
        T.eq(Weather.PARTLY_NIGHT, Weather.kind(2, false));
        T.eq(Weather.CLOUD, Weather.kind(3, true));
        T.eq(Weather.FOG, Weather.kind(45, true));
        T.eq(Weather.RAIN, Weather.kind(61, true));
        T.eq(Weather.RAIN, Weather.kind(81, false));
        T.eq(Weather.SNOW, Weather.kind(73, true));
        T.eq(Weather.STORM, Weather.kind(95, true));
    }

    static void testUnknownCodeIsCloud() {
        T.eq(Weather.CLOUD, Weather.kind(42, true));
    }

    static void testFormatAndParseRoundTrip() {
        Weather.Now n = Weather.parse(Weather.format(new Weather.Now(-3, Weather.SNOW, 1234L)));
        T.eq(-3, n.temp);
        T.eq(Weather.SNOW, n.kind);
        T.eq(1234L, n.at);
    }

    static void testBrokenLinesGiveNull() {
        T.yes(Weather.parse(null) == null, "missing file");
        T.yes(Weather.parse("") == null, "empty");
        T.yes(Weather.parse("2|21|0|5") == null, "unknown version");
        T.yes(Weather.parse("1|x|0|5") == null, "not a number");
        T.yes(Weather.parse("1|21|99|5") == null, "unknown icon");
    }

    static void testOnlyRecentReadingsShow() {
        Weather.Now n = new Weather.Now(21, Weather.SUN, 1_000_000L);
        T.yes(Weather.showable(n, 1_000_000L + Weather.SHOW_FOR - 1), "recent shows");
        T.yes(!Weather.showable(n, 1_000_000L + Weather.SHOW_FOR), "old hides");
        T.yes(!Weather.showable(null, 0), "none hides");
        T.yes(!Weather.showable(n, 1_000_000L - 3_600_000L), "from the future (clock changed) hides");
    }

    static void testDegrees() {
        T.eq("21°", Weather.degrees(new Weather.Now(21, Weather.SUN, 0)));
    }
}
