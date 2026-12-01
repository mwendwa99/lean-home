package io.github.mwendwa99.leanhome;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Children are around: the shelf and the screensaver only show kids' titles. Movies rated G in the US and listed as
 * animation or family; shows in TMDB's Kids genre and rated TV-Y or TV-Y7 in the US; each rating checked one by one.
 * Unrated titles ("NR", or no US rating) are left out. No Android imports: unit-tested.
 */
final class Rating {
    private Rating() {}

    /** Raise when these rules change: the shelf list's file is named after it, so the old list is dropped and refetched. */
    static final int VERSION = 3;

    /**
     * Added to TMDB's /discover/movie query: exactly G ("certification.lte" also lets unrated "NR" titles through), and
     * animation (16) or family (10751), which leaves out G-rated grown-up classics. The query already has
     * include_adult=false: TMDB rejects it twice.
     */
    static final String MOVIES = "&certification_country=US&certification=G&with_genres=16%7C10751";

    /** Added to TMDB's /discover/tv query: the Kids genre (10762). */
    static final String SHOWS = "&with_genres=10762";

    private static final Set<String> MOVIE_OK = new HashSet<>(Arrays.asList("G"));
    private static final Set<String> SHOW_OK = new HashSet<>(Arrays.asList("TV-Y", "TV-Y7", "TV-Y7-FV"));

    /** A show's US rating (from /tv/{id}/content_ratings): true for TV-Y and TV-Y7 only. */
    static boolean kidsShow(String usRating) {
        return usRating != null && SHOW_OK.contains(norm(usRating));
    }

    /**
     * A movie's US certifications (from /movie/{id}/release_dates, one per release, blanks allowed): true when it has
     * at least one and every one is G.
     */
    static boolean kidsMovie(List<String> usCerts) {
        boolean any = false;
        for (String c : usCerts) {
            if (c == null || c.trim().isEmpty()) continue;
            if (!MOVIE_OK.contains(norm(c))) return false;
            any = true;
        }
        return any;
    }

    private static String norm(String rating) {
        return rating.trim().toUpperCase(Locale.ROOT);
    }
}
