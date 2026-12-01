package io.github.mwendwa99.leanhome;

final class OptionsTest {
    static void testDefaultsFollowTheCountry() {
        T.yes(Options.read(null, "US").fahrenheit, "Fahrenheit in the US");
        T.yes(!Options.read(null, "KE").fahrenheit, "Celsius elsewhere");
        T.yes(Options.read("junk", "KE").weather, "weather on by default");
    }

    static void testSavedChoiceWins() {
        Options o = Options.read(new Options(false, false).format(), "US");
        T.yes(!o.weather, "weather off");
        T.yes(!o.fahrenheit, "Celsius chosen in the US");
        T.yes(Options.read(new Options(true, true).format(), "KE").fahrenheit, "Fahrenheit chosen elsewhere");
    }

    static void testShownInTheUnit() {
        Weather.Now n = new Weather.Now(-3, Weather.SNOW, 7);
        T.yes(new Options(true, false).shown(n).temp == -3, "Celsius as it is");
        T.yes(new Options(true, true).shown(n).temp == 27, "-3 C is 27 F");
        T.yes(new Options(false, true).shown(n) == null, "off: nothing to show");
        T.yes(new Options(true, true).shown(null) == null, "no reading");
    }
}
