package io.github.mwendwa99.leanhome;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class Top10Test {
    private static final String FILE = "country_name\tcountry_iso2\tweek\tcategory\tweekly_rank\tshow_title\tseason_title\tcumulative_weeks_in_top_10\n"
            + "Japan\tJP\t2026-11-01\tFilms\t1\tTokyo Film\tN/A\t1\n"
            + "Kenya\tKE\t2026-11-01\tFilms\t1\tCollision Course\tN/A\t1\n"
            + "Kenya\tKE\t2026-11-01\tFilms\t2\tBlackout\tN/A\t4\n"
            + "Kenya\tKE\t2026-11-01\tTV\t1\tLupin\tLupin: Part 4\t2\n"
            + "Kenya\tKE\t2026-11-01\tTV\t2\tHow to Ruin Diwali\tHow to Ruin Diwali: Meet the Parents\t1\n"
            + "Kenya\tKE\t2026-11-01\tTV\t3\tLupin\tLupin: Part 1\t5\n"
            + "Kenya\tKE\t2026-10-25\tFilms\t1\tLast Week\tN/A\t1\n"
            + "Korea\tKR\t2026-11-01\tFilms\t1\tSeoul Film\tN/A\t1\n";

    private static List<Top10.Entry> kenya() throws Exception {
        return Top10.read(new BufferedReader(new StringReader(FILE)), "KE");
    }

    static void testReadsOnlyTheNewestWeek() throws Exception {
        List<Top10.Entry> e = kenya();
        T.eq(5, e.size());
        T.eq("Collision Course", e.get(0).title);
        T.yes(e.get(0).film, "Films is a film");
        T.yes(!e.get(2).film, "TV is a show");
        T.eq("Kenya", e.get(0).country);
        T.eq("2026-11-01", e.get(4).week);
    }

    static void testStopsAfterTheCountry() throws Exception {
        // Anything after Kenya's newest week is never read (so it's never downloaded).
        String broken = FILE.replace("Korea\tKR", "this line would fail\nKorea\tKR");
        T.eq(5, Top10.read(new BufferedReader(new StringReader(broken)), "KE").size());
    }

    static void testNotNetflixOrMissingCountry() throws Exception {
        T.eq(0, Top10.read(new BufferedReader(new StringReader("<html>blocked</html>\n")), "KE").size());
        T.eq(0, Top10.read(new BufferedReader(new StringReader(FILE)), "ZZ").size());
        T.eq(0, Top10.read(new BufferedReader(new StringReader("")), "KE").size());
    }

    static void testKeptCopyReadsBack() throws Exception {
        List<Top10.Entry> e = kenya();
        List<Top10.Entry> again = Top10.read(new BufferedReader(new StringReader(Top10.format(e, "KE"))), "KE");
        T.eq(e.size(), again.size());
        T.eq("How to Ruin Diwali", again.get(3).title);
        T.eq(2, again.get(3).rank);
    }

    static void testFilmsAndShowsInTurnEachOnce() throws Exception {
        List<Top10.Entry> o = Top10.order(kenya());
        T.eq(4, o.size());
        T.eq("Collision Course", o.get(0).title);
        T.eq("Lupin", o.get(1).title);
        T.eq("Blackout", o.get(2).title);
        T.eq("How to Ruin Diwali", o.get(3).title);
    }

    static void testDue() {
        long day = 24 * 3600_000L;
        long week = 1793491200000L;   // 2026-11-01 00:00 UTC
        T.yes(Top10.due(null, 0, week), "no copy yet");
        T.yes(!Top10.due("2026-11-01", week + 3 * day, week + 4 * day), "this week's list, next not out yet");
        T.yes(Top10.due("2026-11-01", week + 3 * day, week + 9 * day), "Tuesday after: the next list is out");
        T.yes(!Top10.due("2026-11-01", week + 9 * day, week + 9 * day + 3600_000L), "tried an hour ago");
        T.yes(Top10.due("2026-11-01", week + 3 * day, week + 12 * day), "copy over 8 days old");
        T.yes(Top10.due("nonsense", week, week + 1), "unreadable week");
    }

    static void testMeta() throws Exception {
        List<Top10.Entry> e = kenya();
        T.eq("Netflix · #2 film in Kenya this week", Top10.meta("Netflix", e.get(1)));
        T.eq("Netflix · #1 show in Kenya this week", Top10.meta("Netflix", e.get(2)));
    }

    static void testBestMatch() {
        T.eq(1, Top10.bestMatch("Lupin", Arrays.asList("Lupin the Third", "LUPIN")));
        T.eq(0, Top10.bestMatch("Final Destination: Bloodlines", Arrays.asList("Final Destination Bloodlines!", "x")));
        T.eq(0, Top10.bestMatch("Gajab Raat", Arrays.asList("Something else")));
        T.eq(-1, Top10.bestMatch("Gajab Raat", Collections.<String>emptyList()));
    }
}
