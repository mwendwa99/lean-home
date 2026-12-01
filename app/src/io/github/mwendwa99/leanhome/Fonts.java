package io.github.mwendwa99.leanhome;

import android.content.Context;
import android.graphics.Typeface;

/** Inter (bundled, OFL), loaded once per process. */
final class Fonts {
    private Fonts() {}

    private static Typeface regular, semibold;

    static synchronized Typeface regular(Context c) {
        if (regular == null) regular = load(c, 400);
        return regular;
    }

    static synchronized Typeface semibold(Context c) {
        if (semibold == null) semibold = load(c, 600);
        return semibold;
    }

    private static Typeface load(Context c, int weight) {
        try {
            return new Typeface.Builder(c.getAssets(), "fonts/InterVariable.ttf")
                    .setFontVariationSettings("'wght' " + weight).build();
        } catch (RuntimeException e) {
            return Typeface.DEFAULT;
        }
    }
}
