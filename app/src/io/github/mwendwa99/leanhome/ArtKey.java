package io.github.mwendwa99.leanhome;

import java.util.Locale;

/**
 * The TMDB key and country for the artwork: typed in Lean Home's settings, else the ones the app was built with.
 * No Android imports: unit-tested on the computer.
 */
final class ArtKey {
    /** "" without a key. */
    final String key;
    /** Two capital letters. */
    final String region;

    ArtKey(String key, String region) {
        this.key = key;
        this.region = region;
    }

    /** A TMDB API key (32 hex characters) or a read access token (three dotted parts starting with eyJ). */
    static boolean validKey(String s) {
        return s.matches("[0-9a-f]{32}") || s.matches("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");
    }

    static boolean validRegion(String s) {
        return s.matches("[A-Z]{2}");
    }

    /** What was typed or pasted: no spaces or line breaks; an API key in small letters. */
    static String cleanKey(String typed) {
        String s = typed.replaceAll("\\s", "");
        return s.startsWith("eyJ") ? s : s.toLowerCase(Locale.ROOT);
    }

    static String cleanRegion(String typed) {
        return typed.trim().toUpperCase(Locale.ROOT);
    }

    String format() {
        return key + "\n" + region + "\n";
    }

    /** The saved text over the built-in values; anything missing or broken falls back to the built-in. */
    static ArtKey read(String saved, String builtInKey, String builtInRegion) {
        String[] lines = saved == null ? new String[0] : saved.split("\n", -1);
        String key = lines.length > 0 ? lines[0].trim() : "", region = lines.length > 1 ? lines[1].trim() : "";
        return new ArtKey(validKey(key) ? key : builtInKey.trim(), validRegion(region) ? region : builtInRegion);
    }
}
