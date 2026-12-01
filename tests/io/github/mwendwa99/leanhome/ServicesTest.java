package io.github.mwendwa99.leanhome;

final class ServicesTest {
    static void testNetflixVariants() {
        T.eq("com.netflix.ninja", Services.packageFor("Netflix"));
        T.eq("com.netflix.ninja", Services.packageFor("Netflix basic with Ads"));
    }

    static void testPrime() {
        T.eq("com.amazon.amazonvideo.livingroom", Services.packageFor("Amazon Prime Video"));
    }

    static void testMaxWholeWord() {
        T.eq("com.wbd.stream", Services.packageFor("Max"));
        T.eq(null, Services.packageFor("Maxdome"));
    }

    static void testShowmaxAndCrunchyroll() {
        T.eq("com.showmax.showmax.google", Services.packageFor("Showmax"));
        T.eq("com.crunchyroll.crunchyroid", Services.packageFor("Crunchyroll"));
    }

    static void testUnknown() {
        T.eq(null, Services.packageFor("Some Local Channel"));
    }

    static void testNameFor() {
        T.eq("Prime Video", Services.nameFor("com.amazon.amazonvideo.livingroom"));
        T.eq("Showmax", Services.nameFor("com.showmax.showmax.google"));
        T.eq(null, Services.nameFor("com.spotify.tv.android"));
    }
}
