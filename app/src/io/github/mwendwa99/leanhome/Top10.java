package io.github.mwendwa99.leanhome;

import java.io.BufferedReader;
import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Netflix's weekly Top 10 for one country, from Netflix's own file (all-weeks-countries.tsv: every country, every week,
 * the newest week first within each country). Used when the TV shows all ages instead of kids only. No Android imports:
 * unit-tested on the computer.
 */
final class Top10 {
    private Top10() {}

    static final String URL = "https://www.netflix.com/tudum/top10/data/all-weeks-countries.tsv";
    static final String HEADER = "country_name\tcountry_iso2\tweek\tcategory\tweekly_rank\tshow_title";
    private static final long DAY = 24 * 3600_000L;

    static final class Entry {
        final boolean film;
        final int rank;
        final String title, country, week;

        Entry(boolean film, int rank, String title, String country, String week) {
            this.film = film;
            this.rank = rank;
            this.title = title;
            this.country = country;
            this.week = week;
        }

        /** The same row as in Netflix's file (enough columns for read()). */
        String line(String iso2) {
            return country + "\t" + iso2 + "\t" + week + "\t" + (film ? "Films" : "TV") + "\t" + rank + "\t" + title;
        }
    }

    /**
     * The newest week's rows for a country (two-letter code), reading only as far as needed: it stops at the first row
     * after them, so the rest of the file is never downloaded. Empty if the file isn't Netflix's or the country is missing.
     */
    static List<Entry> read(BufferedReader in, String iso2) throws IOException {
        List<Entry> out = new ArrayList<>();
        String header = in.readLine();
        if (header == null || !header.startsWith(HEADER)) return out;
        String week = null, line;
        while ((line = in.readLine()) != null) {
            String[] f = line.split("\t", -1);
            if (f.length < 6) continue;
            boolean mine = f[1].equalsIgnoreCase(iso2);
            if (week == null) {
                if (!mine) continue;
                week = f[2];
            }
            if (!mine || !f[2].equals(week)) break;   // past this country's newest week
            int rank;
            try {
                rank = Integer.parseInt(f[4].trim());
            } catch (NumberFormatException e) {
                continue;
            }
            String title = f[5].trim();
            if (!title.isEmpty()) out.add(new Entry(f[3].trim().equalsIgnoreCase("Films"), rank, title, f[0].trim(), week));
        }
        return out;
    }

    /** A copy to keep on the TV: the header and these rows, readable again with read(). */
    static String format(List<Entry> entries, String iso2) {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        for (Entry e : entries) sb.append(e.line(iso2)).append('\n');
        return sb.toString();
    }

    /**
     * Films and shows in turn, each by rank, and each title once (a show can be in the Top 10 with several seasons):
     * film 1, show 1, film 2, show 2…
     */
    static List<Entry> order(List<Entry> entries) {
        List<Entry> films = new ArrayList<>(), shows = new ArrayList<>();
        for (Entry e : entries) (e.film ? films : shows).add(e);
        Comparator<Entry> byRank = (a, b) -> Integer.compare(a.rank, b.rank);
        films.sort(byRank);
        shows.sort(byRank);
        List<Entry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < films.size() || i < shows.size(); i++) {
            if (i < films.size() && seen.add(norm(films.get(i).title))) out.add(films.get(i));
            if (i < shows.size() && seen.add(norm(shows.get(i).title))) out.add(shows.get(i));
        }
        return out;
    }

    /**
     * Whether to download the file again. Netflix publishes each week (ending Sunday) on the Tuesday after, so the next
     * list is due 9 days after the week we have; until it shows up, try at most twice a day. A copy over 8 days old, or
     * none, is always due.
     */
    static boolean due(String week, long fetchedAt, long now) {
        if (week == null || now - fetchedAt > 8 * DAY || now < fetchedAt) return true;
        long weekEnd = day(week);
        if (weekEnd < 0) return true;
        return now >= weekEnd + 9 * DAY && now - fetchedAt > DAY / 2;
    }

    /** "Netflix · #2 film in Kenya this week". */
    static String meta(String service, Entry e) {
        return service + " · #" + e.rank + (e.film ? " film" : " show") + (e.country.isEmpty() ? "" : " in " + e.country)
                + " this week";
    }

    /** The position of the name that matches the title (ignoring case, spaces and punctuation), else the first; -1 if none. */
    static int bestMatch(String title, List<String> names) {
        if (names.isEmpty()) return -1;
        String want = norm(title);
        for (int i = 0; i < names.size(); i++) if (norm(names.get(i)).equals(want)) return i;
        return 0;
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** Midnight UTC of a "2026-11-01" date, or -1. */
    private static long day(String date) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        f.setLenient(false);
        try {
            return f.parse(date).getTime();
        } catch (ParseException e) {
            return -1;
        }
    }
}
