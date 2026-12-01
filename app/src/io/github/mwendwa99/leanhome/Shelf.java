package io.github.mwendwa99.leanhome;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * The top shelf's picture for the focused app (:home process). Streaming apps get the popular titles the background job
 * left on disk (ShelfJob), one at a time; every other app, or any title whose file is missing or broken, gets the
 * app's spotlight picture. Decoding runs on its own thread and only the newest request counts, so moving fast never
 * queues up work.
 */
final class Shelf {
    /**
     * A finished shelf picture. `blur` is a tiny copy for the dimmed backdrop (drawn scaled up, it's a soft blur);
     * `index` of `count` titles for the page dots (count 0: a spotlight picture); `step`: how it was reached (-1, 0, +1),
     * so it slides in from that side.
     */
    static final class Picture {
        final String pkg, title, meta, key;
        final Bitmap image, blur;
        final int index, count, step;
        final boolean rotates;

        Picture(String pkg, String title, String meta, String key, Bitmap image, int index, int count, int step) {
            this.pkg = pkg;
            this.title = title;
            this.meta = meta;
            this.key = key;
            this.blur = Bitmap.createScaledBitmap(image, 64, 36, true);
            this.image = shaded(image);
            // The decoded original is never drawn (only the shaded copy is): free it now rather than at the next GC,
            // which keeps memory flat while browsing the shelf.
            image.recycle();
            this.index = index;
            this.count = count;
            this.step = step;
            this.rotates = ShelfMath.rotates(count);
        }
    }

    /**
     * The picture at SPOT_W × SPOT_H with the shelf's shading drawn in: a soft dark fade along the top behind the date
     * and time, a faint frost behind the first row, darker on the left behind the title, fading to black at the bottom. Done once here so
     * each frame draws the shelf in a single pass (this TV's GPU, a Mali-G31, can't afford several full-screen layers
     * at 60 fps).
     */
    static Bitmap shaded(Bitmap image) {
        int w = Catalog.SPOT_W, h = Catalog.SPOT_H;
        // Full colour: in RGB_565 (32 shades per channel) the gradients show steps on this TV.
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        // Dithered: the shading's gradients stay smooth in dark areas.
        Paint filter = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        c.drawBitmap(image, null, new RectF(0, 0, w, h), filter);
        Bitmap glass = frost(image, w, h);
        c.drawBitmap(glass, 0, 0, null);
        glass.recycle();   // freed now, not at the next GC: memory stays flat while browsing
        Paint left = new Paint(Paint.DITHER_FLAG);
        left.setShader(new LinearGradient(0, 0, w * 0.55f, 0, Color.argb(140, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, left);
        Paint top = new Paint(Paint.DITHER_FLAG);
        // Screen y 0 → 220 of 1080: the date and time stay readable on a bright sky.
        top.setShader(new LinearGradient(0, 0, 0, h * 220 / 1080f, Color.argb(115, 0, 0, 0), Color.TRANSPARENT,
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, top);
        Paint bottom = new Paint(Paint.DITHER_FLAG);
        // Screen y 520 → 1080 of 1080, in picture coordinates: the title and the first row stay readable.
        bottom.setShader(new LinearGradient(0, h * 520 / 1080f, 0, h, Color.TRANSPARENT, Color.BLACK,
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bottom);
        return out;
    }

    /**
     * A faint frost: the picture blurred (down to a few dozen pixels and back up, twice), at most a third strong, faded
     * in from screen y 620 to 860 so everything above the first row stays sharp.
     */
    private static Bitmap frost(Bitmap image, int w, int h) {
        Paint filter = new Paint(Paint.FILTER_BITMAP_FLAG);
        Bitmap tiny = Bitmap.createScaledBitmap(image, 32, 18, true);
        Bitmap mid = Bitmap.createScaledBitmap(tiny, 160, 90, true);
        tiny.recycle();
        Bitmap frost = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(frost);
        c.drawBitmap(mid, null, new RectF(-w * 0.03f, -h * 0.03f, w * 1.03f, h * 1.03f), filter);
        mid.recycle();
        c.drawColor(Color.argb(10, 255, 255, 255));
        Paint mask = new Paint();
        mask.setShader(new LinearGradient(0, h * 620 / 1080f, 0, h * 860 / 1080f, Color.TRANSPARENT, Color.argb(85, 0, 0, 0),
                Shader.TileMode.CLAMP));
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        c.drawRect(0, 0, w, h, mask);
        return frost;
    }

    interface Listener {
        void onShelf(Picture p);
    }

    private static final long INDEX_EVERY = 60_000;

    private static final class Request {
        final String pkg, label;
        final int step;

        Request(String pkg, String label, int step) {
            this.pkg = pkg;
            this.label = label;
            this.step = step;
        }
    }

    private final Catalog catalog;
    private final File dir;
    private final android.content.Context app;
    private final Handler main;
    private final Listener listener;
    private final Latest<Request> latest = new Latest<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lean-home-shelf");
        t.setDaemon(true);
        return t;
    });

    // Worker thread only (except indexReadAt)
    private List<ShelfIndex.Title> index = new ArrayList<>();
    private volatile long indexReadAt;   // reset from the UI thread by reload()
    private final Map<String, Integer> position = new HashMap<>();
    private String indexStamp = "";

    // UI thread only
    private String currentPkg, currentLabel;
    /** What the screen shows now ("pkg|title file"), so the same picture is never loaded and faded in again. */
    private volatile String showing = "";

    Shelf(android.content.Context c, Catalog catalog, Handler main, Listener listener) {
        this.catalog = catalog;
        this.app = c.getApplicationContext();
        this.dir = ShelfJob.dir(app);
        this.main = main;
        this.listener = listener;
    }

    /** UI thread: the focus moved to this app. */
    void focus(String pkg, String label) {
        currentPkg = pkg;
        currentLabel = label;
        request(new Request(pkg, label, 0));
    }

    /** UI thread: the same app's next title (rotation, or Right in the shelf). */
    void next() {
        if (currentPkg != null) request(new Request(currentPkg, currentLabel, 1));
    }

    /** UI thread: the same app's previous title (Left in the shelf). */
    void previous() {
        if (currentPkg != null) request(new Request(currentPkg, currentLabel, -1));
    }

    /** UI thread: back on the home screen; the background job may have left a new list. */
    void reload() {
        indexReadAt = 0;
    }

    /**
     * UI thread, every so often while the home screen shows: if the background job has left a new list (or the setting
     * changed), the focused app's picture updates without waiting for the focus to move. The file check runs on the
     * worker; the same picture is never faded in again.
     */
    void checkForNewList() {
        if (currentPkg == null) return;
        try {
            worker.execute(() -> {
                if (stamp(ShelfJob.index(app)).equals(indexStamp)) return;
                indexReadAt = 0;
                // Back on the UI thread, so a newer focus request is never replaced by this one.
                main.post(() -> {
                    if (currentPkg != null) request(new Request(currentPkg, currentLabel, 0));
                });
            });
        } catch (RejectedExecutionException ignored) {
            // Closing.
        }
    }

    void close() {
        worker.shutdownNow();
    }

    private void request(Request r) {
        latest.offer(r);
        try {
            worker.execute(this::drain);
        } catch (RejectedExecutionException ignored) {
            // Closing.
        }
    }

    /** Worker: the newest request only; a failure becomes a log line, never a crash of :home. */
    private void drain() {
        Request r = latest.take();
        if (r == null) return;
        try {
            final Picture p = load(r);
            if (p != null) main.post(() -> {
                if (!p.pkg.equals(currentPkg)) return;
                showing = p.key;
                listener.onShelf(p);
            });
        } catch (Throwable t) {
            AppLog.w("shelf picture failed: " + t);
        }
    }

    private Picture load(Request r) {
        long now = System.currentTimeMillis();
        if (now - indexReadAt > INDEX_EVERY) {
            index = ShelfIndex.parse(readIndex());
            indexReadAt = now;
        }
        List<ShelfIndex.Title> titles = ShelfIndex.forApp(index, r.pkg);
        for (int tries = 0; tries < titles.size(); tries++) {
            int i = ShelfMath.position(position.get(r.pkg), titles.size(), tries > 0 ? (r.step < 0 ? -1 : 1) : r.step);
            position.put(r.pkg, i);
            ShelfIndex.Title t = titles.get(i);
            String key = r.pkg + "|" + t.file;
            if (key.equals(showing)) return null;   // already on screen
            Bitmap image = decode(new File(dir, t.file));
            if (image != null) return new Picture(r.pkg, t.name, t.meta, key, image, i, titles.size(), r.step);
        }
        String key = r.pkg + "|spotlight";
        if (key.equals(showing)) return null;
        String label = r.label == null ? "" : r.label;
        return new Picture(r.pkg, label, "", key, catalog.spotlight(r.pkg, label), 0, 0, r.step);
    }

    /** RGB_565 (half the memory), at least 1280 wide. Null if the file is missing or broken. */
    private static Bitmap decode(File f) {
        if (!f.exists()) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), bounds);
        if (bounds.outWidth <= 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        o.inSampleSize = 1;
        while (bounds.outWidth / (o.inSampleSize * 2) >= Catalog.SPOT_W) o.inSampleSize *= 2;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    /** Worker: which list file, and its time, so a new one can be noticed (checkForNewList). */
    private static String stamp(File f) {
        return f.getName() + "@" + f.lastModified();
    }

    private String readIndex() {
        File f = ShelfJob.index(app);
        indexStamp = stamp(f);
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
