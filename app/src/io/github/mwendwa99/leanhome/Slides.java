package io.github.mwendwa99.leanhome;

import java.util.Random;

/** The screensaver's choices: which picture comes next, and where the clock sits. No Android imports: unit-tested. */
final class Slides {
    private Slides() {}

    /** A random picture other than the current one (-1 when there are none). */
    static int next(int count, int current, Random r) {
        if (count <= 0) return -1;
        if (count == 1) return 0;
        int n = r.nextInt(count - 1);
        return n >= current ? n + 1 : n;
    }

    /** How far the text may drift from its place, in 1080p pixels each way. */
    static final float DRIFT = 12;

    /**
     * A new nudge for the clock and the title (x and y, in 1080p pixels), picked each minute so nothing stays burnt
     * into the same pixels. Both move together, so they stay lined up.
     */
    static float[] drift(Random r) {
        return new float[] {DRIFT * (2 * r.nextFloat() - 1), DRIFT * (2 * r.nextFloat() - 1)};
    }

    /** How bright the pictures are at night (1 by day), and when night starts and ends, in minutes after midnight. */
    static final float NIGHT = 0.4f;
    static final int DUSK = 22 * 60, DAWN = 6 * 60, FADE = 30;

    /**
     * Night mode: full brightness by day, NIGHT from 22:00 to 06:00, easing over the half hour before 22:00 and after
     * 06:00 so it never jumps.
     */
    static float brightness(int hour, int minute) {
        int m = hour * 60 + minute;
        if (m >= DUSK || m < DAWN) return NIGHT;
        if (m >= DUSK - FADE) return 1 - (1 - NIGHT) * (m - (DUSK - FADE)) / (float) FADE;
        if (m < DAWN + FADE) return NIGHT + (1 - NIGHT) * (m - DAWN) / (float) FADE;
        return 1;
    }
}
