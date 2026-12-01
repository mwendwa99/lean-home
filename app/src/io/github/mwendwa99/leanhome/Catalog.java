package io.github.mwendwa99.leanhome;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The TV's apps, the Recent order, the tile pictures and the spotlight pictures (the shelf for apps without movie
 * artwork). Everything here reads disk or asks the system, so it runs off the UI thread; the home screen gets finished
 * bitmaps at their drawn size. Pictures are kept on disk too, so the next start decodes small files instead of drawing
 * the apps' banners again.
 */
final class Catalog {
    /** Tile size in px on a 1920×1080 screen (scaled by width / 1920 on others). */
    static final int TILE_W = 314, TILE_H = 177;
    /** Tile corner radius at TILE_W. */
    static final float RADIUS = 20;
    /** Spotlight pictures: the shelf's size class (shown scaled to cover the shelf). */
    static final int SPOT_W = 1280, SPOT_H = 720;
    private static final long MONTH = 30L * 24 * 3600_000;

    private final Context app;
    private final PackageManager pm;
    private final Prefs prefs;
    final float scale;
    private final File cacheFile, bannerDir;
    private final Map<String, Bitmap> bitmaps = new HashMap<>();

    Catalog(Context c) {
        app = c.getApplicationContext();
        pm = app.getPackageManager();
        prefs = new Prefs(app);
        scale = app.getResources().getDisplayMetrics().widthPixels / 1920f;
        cacheFile = new File(app.getFilesDir(), "home-cache.txt");
        bannerDir = new File(app.getCacheDir(), "banners");
    }

    /** The last saved screen (empty if none or unreadable). */
    HomeCache.Data loadCached() {
        try (FileInputStream in = new FileInputStream(cacheFile)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return HomeCache.parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new HomeCache.Data();
        }
    }

    /** Asks the system for the apps and their last use, saves it, and returns it. */
    HomeCache.Data refresh() {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<HomeCache.App> apps = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (seen.contains(pkg)) continue;
            seen.add(pkg);
            apps.add(new HomeCache.App(pkg, String.valueOf(ri.loadLabel(pm))));
        }
        // Phone-style apps the owner added to the grid (Lean Home's own screen, "Add apps").
        Set<String> added = prefs.added();
        for (HomeCache.App a : phoneApps(seen)) if (added.contains(a.pkg)) apps.add(a);
        Collections.sort(apps, (a, b) -> a.label.toLowerCase(Locale.ROOT).compareTo(b.label.toLowerCase(Locale.ROOT)));
        List<String> installed = new ArrayList<>();
        for (HomeCache.App a : apps) installed.add(a.pkg);

        HomeCache.Data d = new HomeCache.Data();
        d.apps.addAll(apps);
        d.recent.addAll(Ordering.recent(lastUsed(), prefs.launched(), installed, prefs.hidden()));
        save(d);
        return d;
    }

    /** The TV apps (those with a TV launcher). */
    List<String> tvApps() {
        List<String> out = new ArrayList<>();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            if (!out.contains(ri.activityInfo.packageName)) out.add(ri.activityInfo.packageName);
        }
        return out;
    }

    /** These apps with their names, A–Z (left out if no longer installed). */
    List<HomeCache.App> labelled(List<String> pkgs) {
        List<HomeCache.App> out = new ArrayList<>();
        for (String pkg : pkgs) {
            try {
                out.add(new HomeCache.App(pkg, String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)))));
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        Collections.sort(out, (x, y) -> x.label.toLowerCase(Locale.ROOT).compareTo(y.label.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** Apps with only a phone-style launcher that can go on the grid (Ordering.addable), A–Z. Slow: worker thread. */
    List<HomeCache.App> phoneApps(List<String> tvApps) {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<String> pkgs = new ArrayList<>();
        Map<String, String> labels = new HashMap<>();
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            String pkg = ri.activityInfo.packageName;
            pkgs.add(pkg);
            if (!labels.containsKey(pkg)) labels.put(pkg, String.valueOf(ri.loadLabel(pm)));
        }
        List<HomeCache.App> out = new ArrayList<>();
        for (String pkg : Ordering.addable(pkgs, tvApps)) out.add(new HomeCache.App(pkg, labels.get(pkg)));
        Collections.sort(out, (a, b) -> a.label.toLowerCase(Locale.ROOT).compareTo(b.label.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** Last time each app was on screen, from the system's usage stats (empty until the switch grants access). */
    private Map<String, Long> lastUsed() {
        Map<String, Long> out = new HashMap<>();
        UsageStatsManager usm = app.getSystemService(UsageStatsManager.class);
        if (usm == null) return out;
        long now = System.currentTimeMillis();
        try {
            List<UsageStats> stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - MONTH, now);
            if (stats == null) return out;
            for (UsageStats s : stats) {
                Long old = out.get(s.getPackageName());
                if (old == null || s.getLastTimeUsed() > old) out.put(s.getPackageName(), s.getLastTimeUsed());
            }
        } catch (SecurityException e) {
            AppLog.w("usage stats not allowed yet");
        }
        return out;
    }

    private void save(HomeCache.Data d) {
        File tmp = new File(cacheFile.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(HomeCache.format(d).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            AppLog.w("could not save the home cache: " + e.getMessage());
            return;
        }
        if (!tmp.renameTo(cacheFile)) AppLog.w("could not replace the home cache");
    }

    /**
     * The tile picture for an app (or a special tile, Ordering.SETTINGS_TILE / ADD_TILE), at its drawn size: from
     * memory, else from disk, else drawn now and saved.
     */
    Bitmap tile(String pkg, String label) {
        String key = pkg + "#t";
        synchronized (bitmaps) {
            Bitmap b = bitmaps.get(key);
            if (b != null) return b;
        }
        int w = Math.round(TILE_W * scale), h = Math.round(TILE_H * scale);
        File file = new File(bannerDir, fileName(pkg) + "-" + versionCode(pkg) + "-" + w + "-g.png");   // -g: the glossy tiles
        Bitmap b = BitmapFactory.decodeFile(file.getPath());
        if (b == null) {
            // One app's broken banner (or no memory left for it) gives a plain tile, not a crashed home screen.
            try {
                b = draw(pkg, label, w, h);
            } catch (Throwable t) {
                AppLog.w("tile picture for " + pkg + " failed: " + t);
                b = null;
            }
            if (b == null) return null;
            saveImage(b, file, Bitmap.CompressFormat.PNG, 100);
        }
        synchronized (bitmaps) {
            bitmaps.put(key, b);
        }
        return b;
    }

    /**
     * The shelf picture for an app without movie artwork: a crisp backdrop in the app's own colour (Accent), deep at
     * the bottom left with a soft glow at the top right, and the tile large and sharp in the upper middle. Nothing is
     * blurred. SPOT_W × SPOT_H, ARGB_8888 and dithered so the gradients stay smooth. Drawn fresh each time (a few
     * milliseconds, on the shelf's thread): a saved JPEG would put blocks into the gradients.
     */
    Bitmap spotlight(String pkg, String label) {
        // The tile at the size it's drawn here, so it's scaled once, from the app's own banner.
        int fw = Math.round(SPOT_W * 0.36f), fh = fw * 9 / 16;
        Bitmap face;
        try {
            face = draw(pkg, label, fw, fh);
        } catch (Throwable t) {
            AppLog.w("spotlight for " + pkg + " failed: " + t);
            face = null;
        }
        int accent = Accent.GRAPHITE;
        if (face != null) {
            Bitmap small = Bitmap.createScaledBitmap(face, 64, 36, true);
            int[] pixels = new int[64 * 36];
            small.getPixels(pixels, 0, 64, 0, 0, 64, 36);
            small.recycle();
            accent = Accent.pick(pixels);
        }
        Bitmap out = Bitmap.createBitmap(SPOT_W, SPOT_H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint bg = new Paint(Paint.DITHER_FLAG);
        bg.setShader(new LinearGradient(SPOT_W, 0, SPOT_W * 0.2f, SPOT_H, Accent.shade(accent, 0.34f),
                Color.rgb(0x07, 0x08, 0x0B), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, SPOT_W, SPOT_H, bg);
        Paint glow = new Paint(Paint.DITHER_FLAG);
        glow.setShader(new RadialGradient(SPOT_W * 0.78f, SPOT_H * 0.1f, SPOT_W * 0.6f,
                Accent.withAlpha(Accent.shade(accent, 0.9f), 120), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, SPOT_W, SPOT_H, glow);
        glow.setShader(new RadialGradient(SPOT_W * 0.12f, SPOT_H * 1.05f, SPOT_W * 0.45f,
                Accent.withAlpha(Accent.shade(accent, 0.6f), 60), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, SPOT_W, SPOT_H, glow);
        if (face != null) {
            float x = (SPOT_W - fw) / 2f, y = SPOT_H * 0.11f, r = RADIUS * fw / (float) TILE_W;
            Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
            shadow.setColor(Color.argb(150, 0, 0, 0));
            shadow.setMaskFilter(new android.graphics.BlurMaskFilter(28, android.graphics.BlurMaskFilter.Blur.NORMAL));
            c.drawRoundRect(new RectF(x, y + 18, x + fw, y + fh + 18), r, r, shadow);
            c.drawBitmap(face, x, y, null);
            face.recycle();
        }
        return out;
    }

    /** Writes to a .tmp file, then renames: a killed process never leaves half a picture. */
    private static void saveImage(Bitmap b, File file, Bitmap.CompressFormat format, int quality) {
        //noinspection ResultOfMethodCallIgnored
        file.getParentFile().mkdirs();
        File tmp = new File(file.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            b.compress(format, quality, out);
        } catch (IOException e) {
            AppLog.w("could not save a picture: " + e.getMessage());
            return;
        }
        if (!tmp.renameTo(file)) AppLog.w("could not replace a picture");
    }

    /** A file name for an app or a special tile ("#settings" → "_settings"). */
    private static String fileName(String pkg) {
        return pkg.replace('#', '_');
    }

    /** Drops pictures for apps not in `keep` (the system is short of memory). They come back from disk when needed. */
    void trim(Set<String> keep) {
        synchronized (bitmaps) {
            List<String> drop = new ArrayList<>();
            for (String key : bitmaps.keySet()) {
                if (!keep.contains(key.substring(0, key.indexOf('#')))) drop.add(key);
            }
            for (String key : drop) bitmaps.remove(key);
        }
    }

    private long versionCode(String pkg) {
        if (pkg.startsWith("#")) return 1;
        try {
            PackageInfo info = pm.getPackageInfo(pkg, 0);
            return info.getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    /** Settings, Add apps and To top: a symbol and a word on a graphite gradient. */
    private Bitmap special(String pkg, int w, int h) {
        boolean settings = pkg.equals(Ordering.SETTINGS_TILE), top = pkg.equals(Ordering.TOP_TILE);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float r = RADIUS * w / (float) TILE_W;
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, 0, 0, h, settings ? Color.rgb(0x8E, 0x8E, 0x93) : Color.rgb(0x3A, 0x3A, 0x3C),
                settings ? Color.rgb(0x5A, 0x5A, 0x5F) : Color.rgb(0x1C, 0x1C, 0x1E), Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, w, h), r, r, bg);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(h * 0.03f);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(Color.WHITE);
        float cx = w / 2f, cy = h * 0.40f, u = h * 0.14f;
        Path p = new Path();
        if (top) {
            // An arrow up to a bar: back to the first row.
            p.moveTo(cx - u * 1.1f, cy - u * 1.1f);
            p.lineTo(cx + u * 1.1f, cy - u * 1.1f);
            p.moveTo(cx, cy + u * 1.1f);
            p.lineTo(cx, cy - u * 0.6f);
            p.moveTo(cx - u * 0.7f, cy + u * 0.1f);
            p.lineTo(cx, cy - u * 0.6f);
            p.lineTo(cx + u * 0.7f, cy + u * 0.1f);
        } else if (settings) {
            p.addCircle(cx, cy, u * 0.45f, Path.Direction.CW);
            p.addCircle(cx, cy, u, Path.Direction.CW);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                p.moveTo(cx + (float) Math.cos(a) * u, cy + (float) Math.sin(a) * u);
                p.lineTo(cx + (float) Math.cos(a) * u * 1.4f, cy + (float) Math.sin(a) * u * 1.4f);
            }
        } else {
            // A plus in a circle: add apps.
            p.addCircle(cx, cy, u * 1.1f, Path.Direction.CW);
            p.moveTo(cx - u * 0.5f, cy);
            p.lineTo(cx + u * 0.5f, cy);
            p.moveTo(cx, cy - u * 0.5f);
            p.lineTo(cx, cy + u * 0.5f);
        }
        c.drawPath(p, line);
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTypeface(Fonts.semibold(app));
        text.setColor(Color.WHITE);
        text.setTextSize(h * 0.13f);
        text.setTextAlign(Paint.Align.CENTER);
        c.drawText(top ? "To top" : settings ? "Settings" : "Add apps", cx, h * 0.84f, text);
        gloss(c, w, h, r);
        return b;
    }

    /** The app's TV banner with rounded corners; without one, its icon and name on a dark card. */
    private Bitmap draw(String pkg, String label, int w, int h) {
        if (pkg.startsWith("#")) return special(pkg, w, h);
        Drawable banner = null;
        Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
        try {
            if (launch != null) banner = pm.getActivityBanner(launch);
            if (banner == null) banner = pm.getApplicationBanner(pkg);
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float r = RADIUS * w / (float) TILE_W;
        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
        c.clipPath(clip);
        if (banner != null) {
            banner.setBounds(0, 0, w, h);
            banner.draw(c);
            gloss(c, w, h, r);
            return b;
        }
        Paint card = new Paint();
        card.setShader(new LinearGradient(0, 0, 0, h, Color.rgb(0x2C, 0x33, 0x42), Color.rgb(0x15, 0x19, 0x22),
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, card);
        try {
            Drawable icon = pm.getApplicationIcon(pkg);
            int size = Math.round(h * 0.42f);
            int left = (w - size) / 2, top = Math.round(h * 0.16f);
            icon.setBounds(left, top, left + size, top + size);
            icon.draw(c);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTypeface(Fonts.semibold(app));
        text.setColor(Color.rgb(0xE6, 0xEA, 0xF0));
        text.setTextSize(h * 0.13f);
        text.setTextAlign(Paint.Align.CENTER);
        String shown = label;
        while (shown.length() > 1 && text.measureText(shown) > w * 0.9f) shown = shown.substring(0, shown.length() - 1);
        if (!shown.equals(label)) shown = shown.substring(0, Math.max(1, shown.length() - 1)) + "…";
        c.drawText(shown, w / 2f, h * 0.86f, text);
        gloss(c, w, h, r);
        return b;
    }

    /**
     * The glass finish on every tile, drawn in once: a soft light on the top half, a little shade at the bottom, and a
     * bright hairline edge.
     */
    private static void gloss(Canvas c, int w, int h, float r) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF all = new RectF(0, 0, w, h);
        p.setShader(new LinearGradient(0, 0, 0, h * 0.55f, Color.argb(46, 255, 255, 255), Color.TRANSPARENT,
                Shader.TileMode.CLAMP));
        c.drawRoundRect(all, r, r, p);
        p.setShader(new LinearGradient(0, h * 0.6f, 0, h, Color.TRANSPARENT, Color.argb(40, 0, 0, 0), Shader.TileMode.CLAMP));
        c.drawRoundRect(all, r, r, p);
        p.setShader(null);
        float line = Math.max(1.5f, w / 210f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(line);
        p.setColor(Color.argb(60, 255, 255, 255));
        RectF edge = new RectF(line / 2, line / 2, w - line / 2, h - line / 2);
        c.drawRoundRect(edge, r - line / 2, r - line / 2, p);
    }
}
