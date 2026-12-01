// Adapted from Free My TV (MIT, Copyright (c) 2026 Free My TV contributors).
package io.github.mwendwa99.leanhome;

import android.content.Context;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The shelf's artwork: titles on each installed streaming app, with their backdrops (from TMDB, an open movie database)
 * saved in filesDir/shelf/ and listed in ShelfIndex.file(). Kids only (the default): popular kids' titles (Rating). All
 * ages (Settings): Netflix's Top 10 for the country this week (Top10), and what's popular on the other apps. Runs as a background job in the main
 * process (ModeJob "shelf"), at most every 6 hours; the home screen only reads the files. Uses your own key
 * (Settings, or config.properties); without one it does nothing and the home screen shows spotlight pictures. The key never goes
 * to the log.
 */
final class ShelfJob {
    private ShelfJob() {}

    private static final String API = "https://api.themoviedb.org/3";
    private static final String IMAGES = "https://image.tmdb.org/t/p/w1280";
    static final long EVERY = 6 * 3600_000L;
    private static final int PER_APP = 12, MAX_FILES = 60;
    /** After a failed run (no network, a rejected key), the next try waits this long. */
    private static final long RETRY = 3600_000L;
    private static final AtomicBoolean RUNNING = new AtomicBoolean();

    /** The key and country of the run in progress (one run at a time). */
    private static volatile ArtKey art = new ArtKey("", "US");

    static File dir(Context c) {
        return new File(c.getFilesDir(), "shelf");
    }

    /** The list for the current setting (any process; a quick file check, so not on the UI thread). */
    static File index(Context c) {
        return new File(dir(c), ShelfIndex.file(kidsOnly(c)));
    }

    /** Present when the TV shows all ages: the setting lives in a file because both processes read it. */
    private static File allAges(Context c) {
        return new File(c.getFilesDir(), "all-ages");
    }

    /** Kids only (the default) or all ages. Any process, off the UI thread. */
    static boolean kidsOnly(Context c) {
        return !allAges(c).exists();
    }

    /** Any process, off the UI thread: changes the setting and fetches the matching titles. */
    static void setKidsOnly(Context c, boolean kids) throws IOException {
        File f = allAges(c);
        if (kids) {
            if (f.exists() && !f.delete()) throw new IOException("couldn't change the setting");
        } else if (!f.exists()) {
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write('1');
            }
        }
        //noinspection ResultOfMethodCallIgnored
        attempt(c).delete();   // a failure under the other setting shouldn't hold this one back
        ModeJob.schedule(c, ModeJob.SHELF, null, 0);
    }

    private static File artFile(Context c) {
        return new File(c.getFilesDir(), "artwork.txt");
    }

    /** Present after the key or country was changed, until the next run. */
    private static File asked(Context c) {
        return new File(c.getFilesDir(), "artwork-asked");
    }

    /** The key and country in use. Any process, off the UI thread. */
    static ArtKey art(Context c) {
        File f = artFile(c);
        String saved = null;
        if (f.exists()) {
            try (FileInputStream in = new FileInputStream(f)) {
                saved = new String(read(in), StandardCharsets.UTF_8);
            } catch (IOException e) {
                AppLog.w("artwork settings unreadable: using the built-in ones");
            }
        }
        return ArtKey.read(saved, Config.TMDB_KEY, Config.REGION);
    }

    /** The key typed in Settings, or "" (never the built-in one). */
    static String savedKey(Context c) {
        try (FileInputStream in = new FileInputStream(artFile(c))) {
            return ArtKey.read(new String(read(in), StandardCharsets.UTF_8), "", "US").key;
        } catch (IOException e) {
            return "";
        }
    }

    /** Any process, off the UI thread: saves the key and country (null: back to the built-in ones) and fetches again. */
    static void setArt(Context c, ArtKey a) throws IOException {
        File f = artFile(c);
        if (a == null) {
            if (f.exists() && !f.delete()) throw new IOException("couldn't remove the key");
        } else {
            File tmp = new File(f.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(a.format().getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            if (!tmp.renameTo(f)) throw new IOException("couldn't save the key");
        }
        //noinspection ResultOfMethodCallIgnored
        attempt(c).delete();
        //noinspection ResultOfMethodCallIgnored
        new File(dir(c), "top10.tsv").delete();   // it may be another country's
        //noinspection ResultOfMethodCallIgnored
        index(c).setLastModified(1);   // stale: the next run doesn't count it as recent
        if (art(c).key.isEmpty()) return;
        try (FileOutputStream out = new FileOutputStream(asked(c))) {
            out.write('1');
        }
        ModeJob.schedule(c, ModeJob.SHELF, null, 0);
    }

    /** Any process: asks for a refresh if the list is missing or older than 6 hours (and there's a key). */
    static void requestIfStale(Context c) {
        if (RUNNING.get() || ModeJob.pending(c, ModeJob.SHELF)) return;
        if (art(c).key.isEmpty()) return;
        long now = System.currentTimeMillis();
        File f = index(c), tried = attempt(c);
        if (tried.exists() && now - tried.lastModified() < RETRY) return;
        if (!f.exists() || now - f.lastModified() > EVERY) ModeJob.schedule(c, ModeJob.SHELF, null, 0);
    }

    /** Touched at the start of every run and removed when it succeeds: failures retry at most every RETRY. */
    private static File attempt(Context c) {
        return new File(dir(c), "tried");
    }

    /** Main process, background thread. */
    static void runNow(Context c) {
        if (art(c).key.isEmpty()) {
            AppLog.w("no TMDB key: spotlight pictures only");
            return;
        }
        boolean kids = kidsOnly(c);   // read once: the whole run follows one setting
        File f = new File(dir(c), ShelfIndex.file(kids));
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < EVERY / 2) return;   // ran recently
        if (!RUNNING.compareAndSet(false, true)) return;   // one run at a time
        boolean asked = asked(c).delete();   // the key or country was just changed in Settings: say how it went
        try {
            art = art(c);
            //noinspection ResultOfMethodCallIgnored
            dir(c).mkdirs();
            try (FileOutputStream touch = new FileOutputStream(attempt(c))) {
                touch.write('1');
            }
            List<Fetched> titles = fetch(c, kids);
            File dir = dir(c);
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            List<ShelfIndex.Title> kept = new ArrayList<>();
            for (Fetched t : titles) {
                File img = new File(dir, t.file);
                try {
                    if (!img.exists()) download(IMAGES + t.backdrop, img);
                    kept.add(t.title);
                } catch (IOException e) {
                    AppLog.w("shelf picture skipped: " + hideKey(String.valueOf(e.getMessage())));
                }
            }
            writeIndex(f, kept);
            File[] oldLists = dir.listFiles((d, name) -> name.endsWith(".txt") && !name.equals(f.getName()));
            if (oldLists != null) for (File old : oldLists) //noinspection ResultOfMethodCallIgnored
                old.delete();   // lists made under older rules
            //noinspection ResultOfMethodCallIgnored
            new File(dir, "attempt").delete();   // the retry marker's old name
            //noinspection ResultOfMethodCallIgnored
            attempt(c).delete();
            prune(dir, kept);
            if (asked) HomeMode.noticeBetweenSwitches(c, "Artwork: " + kept.size() + " titles ready.");
            AppLog.w("shelf: " + kept.size() + " titles (" + (kids ? "kids only" : "all ages") + ")");
        } catch (Exception e) {
            if (asked) HomeMode.noticeBetweenSwitches(c, "Artwork didn't arrive: " + hideKey(String.valueOf(e.getMessage())) + ".");
            AppLog.w("shelf refresh failed (keeping the old list): " + hideKey(String.valueOf(e.getMessage())));
        } finally {
            RUNNING.set(false);
        }
    }

    /** A title plus the image path to fetch (the index only keeps the file name). */
    private static final class Fetched {
        final ShelfIndex.Title title;
        final String backdrop, file;

        Fetched(ShelfIndex.Title title, String backdrop) {
            this.title = title;
            this.backdrop = backdrop;
            this.file = title.file;
        }
    }

    private static List<Fetched> fetchedFor(String pkg, int providerId, String region, String service, boolean kids)
            throws Exception {
        List<Fetched> movies = new ArrayList<>(), shows = new ArrayList<>();
        String common = "&watch_region=" + region + "&with_watch_providers=" + providerId
                + "&with_watch_monetization_types=flatrate&include_adult=false&sort_by=popularity.desc";
        for (String kind : new String[] {"movie", "tv"}) {
            boolean movie = kind.equals("movie");
            String rules = kids ? (movie ? Rating.MOVIES : Rating.SHOWS) : "";
            JSONArray results = get("/discover/" + kind + "?page=1" + common + rules).optJSONArray("results");
            if (results == null) continue;
            for (int i = 0; i < results.length() && (movie ? movies : shows).size() < PER_APP; i++) {
                JSONObject o = results.getJSONObject(i);
                String backdrop = o.optString("backdrop_path", "");
                if (backdrop.isEmpty() || backdrop.equals("null")) continue;
                String name = o.optString(movie ? "title" : "name", "");
                if (name.isEmpty()) continue;
                int tmdbId = o.getInt("id");
                if (kids && (movie ? !Rating.kidsMovie(usCerts(tmdbId)) : !Rating.kidsShow(usRating(tmdbId)))) continue;
                String date = o.optString(kind.equals("movie") ? "release_date" : "first_air_date", "");
                String meta = service + " · Popular now" + (date.length() >= 4 ? " · " + date.substring(0, 4) : "");
                String file = kind + "-" + o.getInt("id") + ".jpg";
                (kind.equals("movie") ? movies : shows).add(new Fetched(new ShelfIndex.Title(pkg, name, meta, file), backdrop));
            }
        }
        // Movies and shows taken in turn, the most popular first.
        List<Fetched> out = new ArrayList<>();
        for (int i = 0; out.size() < PER_APP && (i < movies.size() || i < shows.size()); i++) {
            if (i < movies.size()) out.add(movies.get(i));
            if (i < shows.size() && out.size() < PER_APP) out.add(shows.get(i));
        }
        return out;
    }

    /** A show's US rating ("TV-PG"), or "" when it has none. */
    private static String usRating(int id) throws Exception {
        JSONArray list = get("/tv/" + id + "/content_ratings").optJSONArray("results");
        if (list == null) return "";
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.getJSONObject(i);
            if ("US".equals(o.optString("iso_3166_1"))) return o.optString("rating", "");
        }
        return "";
    }

    /** A movie's US certifications, one per release ("PG", or "" for a release without one). */
    private static List<String> usCerts(int id) throws Exception {
        List<String> out = new ArrayList<>();
        JSONArray list = get("/movie/" + id + "/release_dates").optJSONArray("results");
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.getJSONObject(i);
            if (!"US".equals(o.optString("iso_3166_1"))) continue;
            JSONArray dates = o.optJSONArray("release_dates");
            if (dates == null) break;
            for (int j = 0; j < dates.length(); j++) out.add(dates.getJSONObject(j).optString("certification", ""));
        }
        return out;
    }

    private static List<Fetched> fetch(Context c, boolean kids) throws Exception {
        PackageManager pm = c.getPackageManager();
        Map<String, Integer> local = providers(art.region), us = art.region.equals("US") ? local : null;
        List<Fetched> out = new ArrayList<>();
        for (String[] s : Services.ALL) {
            String pkg = s[2];
            if (RemoteKeys.launchIntent(pm, pkg) == null) continue;   // only the apps on this TV
            List<Fetched> got = new ArrayList<>();
            if (!kids && pkg.equals(NETFLIX)) got = top10(c, pkg, s[1]);
            Integer id = local.get(pkg);
            if (got.isEmpty() && id != null) got = fetchedFor(pkg, id, art.region, s[1], kids);
            if (got.isEmpty()) {
                // Nothing listed for this service here: what's popular on it in the US.
                if (us == null) us = providers("US");
                Integer usId = us.get(pkg);
                if (usId != null) got = fetchedFor(pkg, usId, "US", s[1], kids);
            }
            out.addAll(got);
        }
        return out;
    }

    private static final String NETFLIX = "com.netflix.ninja";
    private static final int TOP10_MAX = 20;

    /**
     * Netflix's Top 10 for the country this week, each title matched to TMDB for its picture. Netflix's file covers
     * every country (about 33 MB) and can't be fetched in part, so it's read only up to this country's rows, at most
     * once per new week (Top10.due), and those rows are kept in shelf/top10.tsv. Empty if it can't be had.
     */
    private static List<Fetched> top10(Context c, String pkg, String service) {
        File kept = new File(dir(c), "top10.tsv");
        List<Top10.Entry> rows = new ArrayList<>();
        if (kept.exists()) {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(kept), StandardCharsets.UTF_8))) {
                rows = Top10.read(in, art.region);
            } catch (IOException e) {
                rows = new ArrayList<>();
            }
        }
        String week = rows.isEmpty() ? null : rows.get(0).week;
        if (Top10.due(week, kept.lastModified(), System.currentTimeMillis())) {
            try {
                List<Top10.Entry> fresh = downloadTop10(art.region);
                if (!fresh.isEmpty()) {
                    rows = fresh;
                    File tmp = new File(kept.getPath() + ".part");
                    try (FileOutputStream out = new FileOutputStream(tmp)) {
                        out.write(Top10.format(fresh, art.region).getBytes(StandardCharsets.UTF_8));
                    }
                    if (!tmp.renameTo(kept)) throw new IOException("couldn't save the Top 10");
                } else {
                    AppLog.w("top 10: nothing for " + art.region);
                }
            } catch (IOException e) {
                AppLog.w("top 10 download failed (keeping the old one): " + e.getMessage());
            }
            // Marks the try, so an unchanged list waits half a day before the next 15 MB read.
            //noinspection ResultOfMethodCallIgnored
            kept.setLastModified(System.currentTimeMillis());
        }
        List<Fetched> out = new ArrayList<>();
        for (Top10.Entry e : Top10.order(rows)) {
            if (out.size() >= TOP10_MAX) break;
            try {
                Fetched f = matchTop10(pkg, service, e);
                if (f != null) out.add(f);
            } catch (Exception ex) {
                AppLog.w("top 10 title skipped: " + hideKey(String.valueOf(ex.getMessage())));
            }
        }
        AppLog.w("top 10: " + rows.size() + " rows, " + out.size() + " pictures");
        return out;
    }

    private static List<Top10.Entry> downloadTop10(String region) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(Top10.URL).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("Netflix Top 10 HTTP " + c.getResponseCode());
            try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8),
                    65536)) {
                return Top10.read(in, region);   // stops after this country: the rest is never downloaded
            }
        } finally {
            c.disconnect();
        }
    }

    /** The TMDB title for a Top 10 entry (a film or a show of that name), or null without a match or a picture. */
    private static Fetched matchTop10(String pkg, String service, Top10.Entry e) throws Exception {
        String kind = e.film ? "movie" : "tv";
        JSONArray results = get("/search/" + kind + "?include_adult=false&query=" + URLEncoder.encode(e.title, "UTF-8"))
                .optJSONArray("results");
        if (results == null || results.length() == 0) return null;
        List<String> names = new ArrayList<>();
        for (int i = 0; i < results.length(); i++) names.add(results.getJSONObject(i).optString(e.film ? "title" : "name", ""));
        int best = Top10.bestMatch(e.title, names);
        if (best < 0) return null;
        JSONObject o = results.getJSONObject(best);
        if (o.optBoolean("adult", false)) return null;
        String backdrop = o.optString("backdrop_path", "");
        if (backdrop.isEmpty() || backdrop.equals("null")) return null;
        String file = kind + "-" + o.getInt("id") + ".jpg";
        return new Fetched(new ShelfIndex.Title(pkg, e.title, Top10.meta(service, e), file), backdrop);
    }

    /** TMDB's provider ids in a region, by the TV app they belong to. */
    private static Map<String, Integer> providers(String region) throws Exception {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String kind : new String[] {"movie", "tv"}) {
            JSONArray list = get("/watch/providers/" + kind + "?watch_region=" + region).optJSONArray("results");
            if (list == null) continue;
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                String pkg = Services.packageFor(o.optString("provider_name"));
                if (pkg != null && !out.containsKey(pkg)) out.put(pkg, o.getInt("provider_id"));
            }
        }
        return out;
    }

    private static JSONObject get(String path) throws Exception {
        String key = art.key;
        boolean bearer = key.startsWith("eyJ");   // read access token (v4) or API key (v3)
        String url = API + path + (bearer ? "" : (path.contains("?") ? "&" : "?") + "api_key=" + URLEncoder.encode(key, "UTF-8"));
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/json");
        if (bearer) c.setRequestProperty("Authorization", "Bearer " + key);
        try {
            int code = c.getResponseCode();
            if (code == 401) throw new IOException("TMDB rejected the key");
            if (code != 200) throw new IOException("TMDB returned HTTP " + code);
            return new JSONObject(new String(read(c.getInputStream()), StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
    }

    /** Downloads to a .tmp file, then renames: a killed process never leaves half a picture. */
    private static void download(String url, File to) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        File tmp = new File(to.getPath() + ".tmp");
        try {
            if (c.getResponseCode() != 200) throw new IOException("image HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.getFD().sync();   // on disk before the rename: a power cut never leaves half a picture
            }
            if (!tmp.renameTo(to)) throw new IOException("couldn't save " + to.getName());
        } finally {
            c.disconnect();
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    private static void writeIndex(File f, List<ShelfIndex.Title> titles) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(ShelfIndex.format(titles).getBytes(StandardCharsets.UTF_8));
        }
        if (!tmp.renameTo(f)) throw new IOException("couldn't save the shelf list");
    }

    /** Pictures not in the list go, and at most MAX_FILES stay (the oldest go first). */
    private static void prune(File dir, List<ShelfIndex.Title> kept) {
        Set<String> wanted = new HashSet<>();
        for (ShelfIndex.Title t : kept) wanted.add(t.file);
        File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg") || name.endsWith(".tmp"));
        if (files == null) return;
        List<File> keep = new ArrayList<>();
        for (File f : files) {
            if (wanted.contains(f.getName())) keep.add(f);
            else //noinspection ResultOfMethodCallIgnored
                f.delete();
        }
        if (keep.size() <= MAX_FILES) return;
        File[] sorted = keep.toArray(new File[0]);
        Arrays.sort(sorted, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (int i = 0; i < sorted.length - MAX_FILES; i++) //noinspection ResultOfMethodCallIgnored
            sorted[i].delete();
    }

    /** Error messages can carry a URL: the key never reaches the log. */
    private static String hideKey(String message) {
        String key = art.key;
        return key.isEmpty() ? message : message.replace(key, "…");
    }

    private static byte[] read(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }
}
