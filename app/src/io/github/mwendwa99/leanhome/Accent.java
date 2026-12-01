package io.github.mwendwa99.leanhome;

/**
 * The colour an app's spotlight background is painted in: the main vivid colour of its tile. No Android imports:
 * unit-tested on the computer. Colours are packed ARGB ints, like android.graphics.Color.
 */
final class Accent {
    private Accent() {}

    /** For tiles with no vivid colour (white, black, grey): a cool graphite. */
    static final int GRAPHITE = 0xFF3A4150;
    private static final int HUES = 12;

    /**
     * The most common vivid hue among the pixels (weighted by saturation × brightness), as the average colour of those
     * pixels. Transparent, greyish and dark pixels don't count; a tile with almost no colour gives GRAPHITE.
     */
    static int pick(int[] argb) {
        float[] weight = new float[HUES], rs = new float[HUES], gs = new float[HUES], bs = new float[HUES];
        int counted = 0;
        for (int p : argb) {
            if ((p >>> 24) < 128) continue;
            counted++;
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
            float v = max / 255f, s = max == 0 ? 0 : (max - min) / (float) max;
            if (s < 0.3f || v < 0.2f) continue;
            float hue;
            float d = max - min;
            if (max == r) hue = ((g - b) / d + 6) % 6;
            else if (max == g) hue = (b - r) / d + 2;
            else hue = (r - g) / d + 4;
            int k = Math.min(HUES - 1, (int) (hue / 6 * HUES));
            float w = s * v;
            weight[k] += w;
            rs[k] += r * w;
            gs[k] += g * w;
            bs[k] += b * w;
        }
        int best = 0;
        for (int k = 1; k < HUES; k++) if (weight[k] > weight[best]) best = k;
        // A few coloured pixels (a small logo on white) still count; a stray handful doesn't.
        if (counted == 0 || weight[best] < counted * 0.01f) return GRAPHITE;
        return rgb(rs[best] / weight[best], gs[best] / weight[best], bs[best] / weight[best]);
    }

    /** The same hue with its brightest channel at `value` (0..1): deep shades for the background, light for the glow. */
    static int shade(int color, float value) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        int max = Math.max(1, Math.max(r, Math.max(g, b)));
        float k = value * 255 / max;
        return rgb(r * k, g * k, b * k);
    }

    /** The colour with a new alpha (0..255). */
    static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    private static int rgb(float r, float g, float b) {
        return 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    private static int clamp(float c) {
        return Math.max(0, Math.min(255, Math.round(c)));
    }
}
