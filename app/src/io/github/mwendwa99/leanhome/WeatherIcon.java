package io.github.mwendwa99.leanhome;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * Weather icons in the style of the TV's other symbols: simple shapes, a touch of colour. Drawn by the home screen's
 * status and the screensaver, into bitmaps or once a minute (never per frame: they make Paths).
 */
final class WeatherIcon {
    private static final int SUN_YELLOW = Color.rgb(0xFF, 0xD6, 0x0A), RAIN_BLUE = Color.rgb(0x64, 0xD2, 0xFF),
            MOON_WHITE = Color.rgb(0xF2, 0xF2, 0xF7);

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);

    WeatherIcon() {
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    /** `kind` is one of Weather's kinds, centred on (cx, cy); `u` is half the size. */
    void draw(Canvas c, int kind, float cx, float cy, float u) {
        switch (kind) {
            case Weather.SUN: sun(c, cx, cy, u); break;
            case Weather.MOON: moon(c, cx, cy, u); break;
            case Weather.PARTLY_DAY:
                sun(c, cx - 0.3f * u, cy - 0.3f * u, 0.7f * u);
                cloud(c, cx + 0.15f * u, cy + 0.2f * u, 0.8f * u);
                break;
            case Weather.PARTLY_NIGHT:
                moon(c, cx - 0.3f * u, cy - 0.3f * u, 0.7f * u);
                cloud(c, cx + 0.15f * u, cy + 0.2f * u, 0.8f * u);
                break;
            case Weather.FOG:
                line.setColor(Color.WHITE);
                line.setStrokeWidth(0.16f * u);
                for (int i = -1; i <= 1; i++) c.drawLine(cx - 0.85f * u, cy + i * 0.5f * u, cx + 0.85f * u, cy + i * 0.5f * u, line);
                break;
            case Weather.RAIN:
                cloud(c, cx, cy - 0.3f * u, 0.85f * u);
                line.setColor(RAIN_BLUE);
                line.setStrokeWidth(0.14f * u);
                for (int i = -1; i <= 1; i++) {
                    float x = cx + i * 0.42f * u;
                    c.drawLine(x, cy + 0.45f * u, x - 0.15f * u, cy + 0.9f * u, line);
                }
                break;
            case Weather.STORM: {
                cloud(c, cx, cy - 0.3f * u, 0.85f * u);
                Path bolt = new Path();
                bolt.moveTo(cx + 0.1f * u, cy + 0.15f * u);
                bolt.lineTo(cx - 0.3f * u, cy + 0.6f * u);
                bolt.lineTo(cx, cy + 0.6f * u);
                bolt.lineTo(cx - 0.15f * u, cy + 1.0f * u);
                bolt.lineTo(cx + 0.35f * u, cy + 0.45f * u);
                bolt.lineTo(cx + 0.05f * u, cy + 0.45f * u);
                bolt.close();
                fill.setColor(SUN_YELLOW);
                c.drawPath(bolt, fill);
                break;
            }
            case Weather.SNOW:
                cloud(c, cx, cy - 0.3f * u, 0.85f * u);
                fill.setColor(Color.WHITE);
                for (int i = -1; i <= 1; i++) c.drawCircle(cx + i * 0.42f * u, cy + 0.7f * u + (i == 0 ? 0.15f * u : 0), 0.1f * u, fill);
                break;
            default: cloud(c, cx, cy, u); break;
        }
    }

    private void sun(Canvas c, float cx, float cy, float u) {
        fill.setColor(SUN_YELLOW);
        c.drawCircle(cx, cy, 0.42f * u, fill);
        line.setColor(SUN_YELLOW);
        line.setStrokeWidth(0.13f * u);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            c.drawLine(cx + dx * 0.62f * u, cy + dy * 0.62f * u, cx + dx * 0.92f * u, cy + dy * 0.92f * u, line);
        }
    }

    private void moon(Canvas c, float cx, float cy, float u) {
        Path disc = new Path(), bite = new Path();
        disc.addCircle(cx, cy, 0.72f * u, Path.Direction.CW);
        bite.addCircle(cx + 0.42f * u, cy - 0.32f * u, 0.6f * u, Path.Direction.CW);
        disc.op(bite, Path.Op.DIFFERENCE);
        fill.setColor(MOON_WHITE);
        c.drawPath(disc, fill);
    }

    private void cloud(Canvas c, float cx, float cy, float u) {
        fill.setColor(Color.WHITE);
        c.drawCircle(cx - 0.4f * u, cy + 0.08f * u, 0.36f * u, fill);
        c.drawCircle(cx + 0.12f * u, cy - 0.12f * u, 0.5f * u, fill);
        c.drawRoundRect(cx - 0.85f * u, cy + 0.02f * u, cx + 0.85f * u, cy + 0.48f * u, 0.23f * u, 0.23f * u, fill);
    }
}
