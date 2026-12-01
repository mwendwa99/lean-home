package io.github.mwendwa99.leanhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Random;

/**
 * The screensaver: the artwork the shelf job already saved (kids only, or all ages: ShelfJob.kidsOnly), full screen, slowly drifting (Ken Burns) and
 * crossfading to another every 20 s, with a large clock, the date and the weather in the lower left, and the title and
 * its app in the lower right (OK opens that app: Screensaver). Both corners move a little each minute against burn-in,
 * and everything dims at night (Slides.brightness). No downloads; pictures and the weather load on their own threads.
 * Without artwork (no TMDB key yet), it's a dim clock on black. Drawn at 30 fps: plenty for slow motion, half the work.
 */
final class SlideshowView extends View {
    private static final long SLIDE_MS = 20_000, FADE_MS = 1_500, FRAME_MS = 33;
    /** In 1080p pixels: the distance from the screen's edges, and from one line's baseline to the line above. */
    private static final float MARGIN = 96, LINE = 48;
    /** Room around the date line's bitmap for the text shadow. */
    private static final float LINE_PAD = 16;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final File dir;
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint time = new Paint(Paint.ANTI_ALIAS_FLAG), date = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG), meta = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final WeatherIcon weatherIcon = new WeatherIcon();
    private final RectF r = new RectF();

    // UI thread
    private List<ShelfIndex.Title> titles = new ArrayList<>();
    private int at = -1;
    private Bitmap current, previous;
    private String currentTitle = "", currentMeta = "", currentPkg = "";
    private long shownAt;
    private boolean running;
    private String timeText = "", dateText = "";
    /** The date and the weather, drawn once a minute (the icon makes Paths: never in onDraw). */
    private Bitmap dateLine;
    private Weather.Now weather;
    private float bright = 1;
    private float driftX, driftY;
    private float s = 1;

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            invalidate();
            if (running && current != null) main.postDelayed(this, FRAME_MS);
        }
    };

    private final Runnable advance = new Runnable() {
        @Override public void run() {
            showNext();
            if (running) main.postDelayed(this, SLIDE_MS);
        }
    };

    private final Runnable minute = new Runnable() {
        @Override public void run() {
            updateClock(true);
            loadWeather();
            invalidate();
            long now = System.currentTimeMillis();
            if (running) main.postDelayed(this, 60_000 - now % 60_000 + 50);
        }
    };

    SlideshowView(Context c) {
        super(c);
        dir = ShelfJob.dir(c.getApplicationContext());
        setBackgroundColor(Color.BLACK);
        time.setTypeface(Fonts.semibold(c));
        time.setColor(Color.WHITE);
        time.setShadowLayer(16, 0, 2, Color.argb(160, 0, 0, 0));
        date.setTypeface(Fonts.regular(c));
        date.setColor(Color.argb(220, 255, 255, 255));
        date.setShadowLayer(12, 0, 1, Color.argb(160, 0, 0, 0));
        title.setTypeface(Fonts.semibold(c));
        title.setColor(Color.WHITE);
        title.setTextAlign(Paint.Align.RIGHT);
        title.setShadowLayer(12, 0, 1, Color.argb(160, 0, 0, 0));
        meta.setTypeface(Fonts.regular(c));
        meta.setColor(Color.argb(200, 255, 255, 255));
        meta.setTextAlign(Paint.Align.RIGHT);
        meta.setShadowLayer(10, 0, 1, Color.argb(160, 0, 0, 0));
    }

    void start() {
        running = true;
        updateClock(false);
        main.post(minute);
        new Thread(() -> {
            List<ShelfIndex.Title> parsed;
            try {
                parsed = ShelfIndex.parse(read(ShelfJob.index(getContext().getApplicationContext())));
            } catch (Throwable t) {
                AppLog.w("screensaver list failed: " + t);
                parsed = new ArrayList<>();
            }
            final List<ShelfIndex.Title> list = parsed;
            main.post(() -> {
                titles = list;
                if (running) main.post(advance);
            });
        }, "lean-home-slides").start();
    }

    /** The app of the title on screen ("" when none): OK opens it. */
    String currentPkg() {
        return current == null ? "" : currentPkg;
    }

    /** Reads weather.txt (WeatherJob, same process) off the UI thread; the line under the clock is redrawn with it. */
    private void loadWeather() {
        final Context app = getContext().getApplicationContext();
        new Thread(() -> {
            Weather.Now w = null;
            try {
                WeatherJob.requestIfStale(app);
                w = Weather.parse(WeatherJob.read(new FileInputStream(WeatherJob.file(app))));
            } catch (Throwable t) {
                // no reading yet: the date alone
            }
            final Weather.Now now = w;
            main.post(() -> {
                weather = now;
                buildDateLine();
                invalidate();
            });
        }, "lean-home-slide-weather").start();
    }

    void stop() {
        running = false;
        main.removeCallbacks(frame);
        main.removeCallbacks(advance);
        main.removeCallbacks(minute);
    }

    /** Another picture, decoded off the UI thread; a missing or broken file is skipped. */
    private void showNext() {
        if (titles.isEmpty()) {
            invalidate();
            return;
        }
        final int next = Slides.next(titles.size(), at, random);
        final ShelfIndex.Title t = titles.get(next);
        new Thread(() -> {
            // A failure here (a broken file, no memory) skips this picture; it must never crash the main process,
            // where the switch runs too.
            Bitmap shadedOrNull = null;
            try {
                Bitmap b = decode(new File(dir, t.file));
                if (b != null) {
                    shadedOrNull = Shelf.shaded(b);
                    b.recycle();
                }
            } catch (Throwable e) {
                AppLog.w("screensaver picture failed: " + e);
            }
            final Bitmap shaded = shadedOrNull;
            main.post(() -> {
                if (!running || shaded == null) return;
                at = next;
                previous = current;
                current = shaded;
                currentTitle = t.name;
                currentMeta = service(t.meta);
                currentPkg = t.pkg;
                shownAt = SystemClock.uptimeMillis();
                main.removeCallbacks(frame);
                main.post(frame);
            });
        }, "lean-home-slide").start();
    }

    /** "Netflix · Popular now · 2025" → "On Netflix  ·  OK to watch". */
    private static String service(String meta) {
        int dot = meta.indexOf(" · ");
        return dot > 0 ? "On " + meta.substring(0, dot) + "  ·  OK to watch" : "";
    }

    private void updateClock(boolean move) {
        Date now = new Date();
        timeText = DateFormat.getTimeFormat(getContext()).format(now);
        dateText = DateFormat.format("EEEE d MMMM", now).toString();
        Calendar cal = Calendar.getInstance();
        float b = Slides.brightness(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
        if (b != bright) {
            bright = b;
            int g = Math.round(255 * b);
            image.setColorFilter(b >= 1 ? null : new LightingColorFilter(Color.rgb(g, g, g), 0));
        }
        buildDateLine();
        if (move) {
            float[] p = Slides.drift(random);
            driftX = p[0];
            driftY = p[1];
        }
    }

    /** The date, then the weather icon and temperature while the reading is recent, with room for the text shadow. */
    private void buildDateLine() {
        if (getWidth() == 0) return;
        boolean showWeather = Weather.showable(weather, System.currentTimeMillis());
        String temp = showWeather ? Weather.degrees(weather) : "";
        float gap = 22 * s, size = 32 * s, ascent = -date.ascent(), descent = date.descent();
        float w = date.measureText(dateText) + (showWeather ? gap + size + 8 * s + date.measureText(temp) : 0);
        Bitmap b = Bitmap.createBitmap((int) Math.ceil(w + 2 * LINE_PAD * s), (int) Math.ceil(ascent + descent + 2 * LINE_PAD * s),
                Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float base = LINE_PAD * s + ascent, x = LINE_PAD * s;
        date.setAlpha(220);
        date.setTextAlign(Paint.Align.LEFT);
        c.drawText(dateText, x, base, date);
        if (showWeather) {
            x += date.measureText(dateText) + gap;
            weatherIcon.draw(c, weather.kind, x + size / 2, base - date.getTextSize() * 0.36f, size / 2);
            x += size + 8 * s;
            c.drawText(temp, x, base, date);
        }
        dateLine = b;
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        s = w / 1920f;
        time.setTextSize(120 * s);
        date.setTextSize(34 * s);
        title.setTextSize(34 * s);
        meta.setTextSize(24 * s);
        buildDateLine();
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (current == null) {
            // No artwork yet: the old dim clock, centred.
            time.setAlpha(110);
            date.setAlpha(80);
            time.setTextAlign(Paint.Align.CENTER);
            date.setTextAlign(Paint.Align.CENTER);
            c.drawText(timeText, w / 2f, h / 2f, time);
            c.drawText(dateText, w / 2f, h / 2f + 64 * s, date);
            return;
        }
        long age = SystemClock.uptimeMillis() - shownAt;
        float fade = Math.min(1, age / (float) FADE_MS);
        if (previous != null && fade < 1) drawPicture(c, previous, age + SLIDE_MS, 255, w, h);
        drawPicture(c, current, age, Math.round(255 * fade), w, h);
        if (fade >= 1) previous = null;

        // Text dims at night too, but less than the pictures: still readable across the room.
        float text = 0.5f + 0.5f * bright;
        time.setAlpha(Math.round(255 * text));
        line.setAlpha(Math.round(255 * text));
        time.setTextAlign(Paint.Align.LEFT);
        // Clock (lower left) and title (lower right): the same margin from each side and the same bottom line, so the
        // date and the service sit level, and the time and the title sit level above them.
        float margin = MARGIN * s, bottom = h - margin + driftY * s;
        float lx = margin + driftX * s, rx = w - margin + driftX * s;
        if (dateLine != null) {
            // The date's baseline on `bottom`: the bitmap has LINE_PAD around the text.
            c.drawBitmap(dateLine, lx - LINE_PAD * s, bottom - LINE_PAD * s + date.ascent(), line);
        }
        c.drawText(timeText, lx - 6 * s, bottom - LINE * s, time);   // big digits carry more side space: pulled in to line up
        title.setAlpha(Math.round(255 * fade * text));
        meta.setAlpha(Math.round(200 * fade * text));
        boolean hasMeta = !currentMeta.isEmpty();
        if (hasMeta) c.drawText(currentMeta, rx, bottom, meta);
        c.drawText(currentTitle, rx, hasMeta ? bottom - LINE * s : bottom, title);
    }

    /** Ken Burns: 1.10 → 1.0 over the slide, drifting a little to the side. */
    private void drawPicture(Canvas c, Bitmap b, long age, int alpha, int w, int h) {
        float k = Math.min(1, age / (float) (SLIDE_MS + FADE_MS));
        float zoom = 1.10f - 0.10f * k;
        float iw = w * zoom, ih = iw * b.getHeight() / (float) b.getWidth();
        float x = (w - iw) * (0.3f + 0.4f * k), y = (h - ih) / 2;
        r.set(x, y, x + iw, y + ih);
        image.setAlpha(alpha);
        c.drawBitmap(b, null, r, image);
    }

    private static Bitmap decode(File f) {
        if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private static String read(File f) {
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
