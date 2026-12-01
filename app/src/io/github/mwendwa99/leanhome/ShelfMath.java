package io.github.mwendwa99.leanhome;

/** The shelf's timing, parallax and title positions, and the focus sheen. No Android imports: unit-tested on the computer. */
final class ShelfMath {
    private ShelfMath() {}

    static final long FADE_MS = 500, KEN_BURNS_MS = 8000, SHEEN_MS = 750;
    /** At rest a picture stays this much wider than the screen, so the parallax never shows its edges. */
    static final float REST_ZOOM = 1.04f;
    /** How far the artwork drifts per column away from the middle one (px at 1920 wide). */
    static final float PARALLAX = 16;

    /** Ken Burns: a picture starts 6% above REST_ZOOM and settles to it over KEN_BURNS_MS, by its own age. */
    static float zoom(long age) {
        return REST_ZOOM + 0.06f - 0.06f * Math.min(1, Math.max(0, age) / (float) KEN_BURNS_MS);
    }

    /** The artwork drifts against the focus: column `col` of `columns` moves it the other way (px at 1920 wide). */
    static float parallax(int col, int columns) {
        return -(col - (columns - 1) / 2f) * PARALLAX;
    }

    /**
     * The light that sweeps across a newly focused tile: where its middle is, as a fraction of the tile's width
     * (-0.5 to 1.5, eased), or NaN once it has passed.
     */
    static float sheen(long age) {
        if (age < 0 || age >= SHEEN_MS) return Float.NaN;
        float t = age / (float) SHEEN_MS, ease = 1 - (1 - t) * (1 - t) * (1 - t);
        return -0.5f + 2 * ease;
    }

    /** How far a new picture has faded in (0..1). */
    static float fade(long age) {
        return Math.min(1, Math.max(0, age) / (float) FADE_MS);
    }

    /**
     * When the next picture arrives: true keeps the current background (the picture before) and drops the barely shown
     * one, so moving fast never makes a half-faded picture jump to full.
     */
    static boolean keepPrevious(long currentAge) {
        return currentAge < FADE_MS / 2;
    }

    /**
     * Which of an app's `size` titles to show, `step` (-1, 0, +1) from the stored one; it wraps both ways, and a stored
     * position from a longer list wraps into this one.
     */
    static int position(Integer at, int size, int step) {
        int i = at == null ? 0 : at % size;
        return ((i + step) % size + size) % size;
    }

    /** Only an app with two or more titles has something to rotate to. */
    static boolean rotates(int titles) {
        return titles >= 2;
    }
}
