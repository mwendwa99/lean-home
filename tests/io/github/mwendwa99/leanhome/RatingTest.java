package io.github.mwendwa99.leanhome;

import java.util.Arrays;
import java.util.Collections;

final class RatingTest {
    static void testKidsShowRatings() {
        T.yes(Rating.kidsShow("TV-Y"), "TV-Y");
        T.yes(Rating.kidsShow("TV-Y7"), "TV-Y7");
        T.yes(Rating.kidsShow(" tv-y7-fv "), "TV-Y7-FV, any case and spacing");
    }

    static void testOlderOrUnratedShowsAreOut() {
        T.yes(!Rating.kidsShow("TV-G"), "TV-G: general audience, not kids only");
        T.yes(!Rating.kidsShow("TV-PG"), "TV-PG");
        T.yes(!Rating.kidsShow("TV-14"), "TV-14");
        T.yes(!Rating.kidsShow("TV-MA"), "TV-MA");
        T.yes(!Rating.kidsShow("NR"), "not rated");
        T.yes(!Rating.kidsShow(""), "empty");
        T.yes(!Rating.kidsShow(null), "missing");
    }

    static void testKidsMovies() {
        T.yes(Rating.kidsMovie(Arrays.asList("G")), "G");
        T.yes(Rating.kidsMovie(Arrays.asList("", "g")), "G, blanks skipped");
    }

    static void testOlderOrUnratedMoviesAreOut() {
        T.yes(!Rating.kidsMovie(Arrays.asList("PG")), "PG");
        T.yes(!Rating.kidsMovie(Arrays.asList("NR")), "not rated (My Fault: 15-18 elsewhere)");
        T.yes(!Rating.kidsMovie(Arrays.asList("G", "PG-13")), "one release rated PG-13");
        T.yes(!Rating.kidsMovie(Arrays.asList("R")), "R");
        T.yes(!Rating.kidsMovie(Arrays.asList("", "")), "only blanks");
        T.yes(!Rating.kidsMovie(Collections.<String>emptyList()), "no US release");
    }

    static void testQueriesAskForKidsTitles() {
        T.yes(Rating.MOVIES.contains("certification_country=US"), "US ratings");
        T.yes(Rating.MOVIES.contains("certification=G&"), "exactly G");
        T.yes(!Rating.MOVIES.contains(".lte"), "lte lets NR through");
        T.yes(Rating.MOVIES.contains("with_genres=16%7C10751"), "animation or family");
        T.yes(!Rating.MOVIES.contains("include_adult"), "include_adult is already in the query: TMDB rejects it twice");
        T.yes(Rating.SHOWS.contains("with_genres=10762"), "the Kids genre");
    }
}
