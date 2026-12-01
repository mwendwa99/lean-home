// Adapted from Free My TV (MIT, Copyright (c) 2026 Free My TV contributors).
package io.github.mwendwa99.leanhome;

import java.util.Locale;

/** Streaming services TMDB knows, matched to their TV apps. No Android imports: unit-tested on the computer. */
final class Services {
    private Services() {}

    /** {what the TMDB provider name contains, display name, TV app package}. */
    static final String[][] ALL = {
        {"netflix", "Netflix", "com.netflix.ninja"},
        {"prime video", "Prime Video", "com.amazon.amazonvideo.livingroom"},
        {"showmax", "Showmax", "com.showmax.showmax.google"},
        {"crunchyroll", "Crunchyroll", "com.crunchyroll.crunchyroid"},
        {"disney", "Disney+", "com.disney.disneyplus"},
        {"hulu", "Hulu", "com.hulu.livingroomplus"},
        {"paramount", "Paramount+", "com.cbs.ott"},
        {"peacock", "Peacock", "com.peacocktv.peacockandroid"},
        {"globoplay", "Globoplay", "com.globo.globotv"},
        {"max", "Max", "com.wbd.stream"},
        {"apple tv", "Apple TV+", "com.apple.atve.androidtv.appletv"},
    };

    /** The TV app for a TMDB provider name ("Netflix basic with Ads" → Netflix), or null. */
    static String packageFor(String providerName) {
        if (providerName == null) return null;
        String n = providerName.toLowerCase(Locale.ROOT);
        for (String[] s : ALL) {
            // "max" only as a whole word: "Maxdome" and the like are other services.
            if (s[0].equals("max") ? n.matches(".*\\bmax\\b.*") : n.contains(s[0])) return s[2];
        }
        return null;
    }

    /** The service's display name for its TV app, or null if it isn't a streaming service we know. */
    static String nameFor(String pkg) {
        for (String[] s : ALL) if (s[2].equals(pkg)) return s[1];
        return null;
    }
}
