package io.github.mwendwa99.leanhome;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The weather for the status capsule: the current temperature and sky where the TV is. Runs as a background job in the
 * main process (ModeJob "weather"), at most every 30 minutes; the home screen only reads weather.txt (Weather). Where
 * the TV is comes from its network's public address (ipapi.co, about the city), looked up once a day; the weather from
 * Open-Meteo. Neither needs a key or an account.
 */
final class WeatherJob {
    private WeatherJob() {}

    /** After a failed run (no network, a service down), the next try waits this long. */
    private static final long RETRY = 15 * 60_000L, PLACE_EVERY = 24 * 3600_000L;
    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    static File file(Context c) {
        return new File(c.getFilesDir(), "weather.txt");
    }

    private static File place(Context c) {
        return new File(c.getFilesDir(), "place.txt");
    }

    private static File attempt(Context c) {
        return new File(c.getFilesDir(), "weather-attempt");
    }

    /** Any process, off the UI thread: asks for a refresh if the reading is missing or older than 30 minutes. */
    static void requestIfStale(Context c) {
        if (RUNNING.get() || ModeJob.pending(c, ModeJob.WEATHER)) return;
        long now = System.currentTimeMillis();
        File tried = attempt(c), f = file(c);
        if (tried.exists() && now - tried.lastModified() < RETRY) return;
        if (!f.exists() || now - f.lastModified() > Weather.EVERY) ModeJob.schedule(c, ModeJob.WEATHER, null, 0);
    }

    /** Main process, background thread. */
    static void runNow(Context c) {
        File f = file(c);
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < Weather.EVERY / 2) return;   // ran recently
        if (!RUNNING.compareAndSet(false, true)) return;
        try {
            write(attempt(c), "1");
            double[] at = where(c);
            JSONObject current = get("https://api.open-meteo.com/v1/forecast?latitude=" + at[0] + "&longitude=" + at[1]
                    + "&current=temperature_2m,weather_code,is_day").getJSONObject("current");
            int temp = (int) Math.round(current.getDouble("temperature_2m"));
            int kind = Weather.kind(current.getInt("weather_code"), current.optInt("is_day", 1) == 1);
            write(f, Weather.format(new Weather.Now(temp, kind, System.currentTimeMillis())));
            AppLog.w("weather: " + temp + "° (" + kind + ")");
        } catch (Exception e) {
            AppLog.w("weather failed (keeping the last reading): " + e.getMessage());
        } finally {
            RUNNING.set(false);
        }
    }

    /** Latitude and longitude, from place.txt while it's under a day old; a failed lookup keeps the old place. */
    private static double[] where(Context c) throws Exception {
        File f = place(c);
        double[] saved = null;
        try {
            String[] p = read(new FileInputStream(f)).trim().split(",");
            saved = new double[] {Double.parseDouble(p[0]), Double.parseDouble(p[1])};
        } catch (Exception ignored) {
            // no saved place yet
        }
        if (saved != null && System.currentTimeMillis() - f.lastModified() < PLACE_EVERY) return saved;
        try {
            JSONObject o = get("https://ipapi.co/json/");
            double[] at = {o.getDouble("latitude"), o.getDouble("longitude")};
            write(f, at[0] + "," + at[1]);
            return at;
        } catch (Exception e) {
            if (saved != null) return saved;
            throw e;
        }
    }

    private static JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "LeanHome");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException(new URL(url).getHost() + " returned HTTP " + code);
            return new JSONObject(read(c.getInputStream()));
        } finally {
            c.disconnect();
        }
    }

    /** Writes to a .tmp file, then renames: the home screen never reads half a line. */
    private static void write(File f, String text) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        if (!tmp.renameTo(f)) throw new IOException("couldn't save " + f.getName());
    }

    static String read(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
