package io.github.mwendwa99.leanhome;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * The Lean Home home screen (Android's Home in Lean Home mode). It runs in the :home process: if it crashes, the switch
 * in the main process keeps working, and on the 3rd crash within 5 min the Watchdog gives the home screen back to the
 * TV's original one. All loading happens on one background thread; the view only gets finished models.
 */
public class HomeActivity extends Activity implements HomeView.Host {
    /** Recent must be right when you come back from an app, so every return asks again (cheap: no pictures redrawn). */
    private static final long REFRESH_EVERY = 2_000;

    private HomeView view;
    private Shelf shelf;
    private Catalog catalog;
    private Prefs prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lean-home-loader");
        t.setDaemon(true);
        return t;
    });
    private volatile HomeCache.Data data = new HomeCache.Data();
    private String shownCache = "";
    private long lastRefresh;
    private boolean receiverOn, resumed, stale;
    /** In front (resumed): RemoteKeys (in this process) opens live TV for the Channel button only then. */
    static volatile boolean inFront;
    /** Visible (between onStart and onStop): Home pressed on Home arrives while paused but still on screen. */
    private boolean started;
    /** Grid rows drawn before the rest of the pictures are ready (the first screen). */
    private static final int FIRST_ROWS = 3;

    /** Beside the weather until there's a TMDB key, or tips are hidden in Settings. */
    private static final String TIP = "Add movie posters: open the Lean Home tile";
    /** The weather reading is read again (and refreshed when old) every 10 minutes while the home screen shows. */
    private static final long WEATHER_EVERY = 10 * 60_000L;
    /** An app was opened from here: coming back zooms out of its tile. */
    private boolean openedApp;
    /** New pictures from the background job show up without the focus having to move. */
    private final Runnable shelfCheck = new Runnable() {
        @Override public void run() {
            if (shelf != null) shelf.checkForNewList();
            main.postDelayed(this, 30_000);
        }
    };
    private final Runnable weatherCheck = new Runnable() {
        @Override public void run() {
            loadWeather();
            main.postDelayed(this, WEATHER_EVERY);
        }
    };
    /** Online means a network Android has checked reaches the internet (VALIDATED). */
    private ConnectivityManager.NetworkCallback network;

    /** A burst of package changes (the switch turns off 20+ apps) becomes one refresh; while away, just mark stale. */
    private final Runnable refreshAfterChanges = () -> refresh(true);
    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // An app update removes and adds it back: wait for the add instead of dropping it from the screen.
            if (Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction()) && i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            if (!resumed) {
                stale = true;
                return;
            }
            main.removeCallbacks(refreshAfterChanges);
            main.postDelayed(refreshAfterChanges, 800);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Watchdog.install(this);
        if (Watchdog.crashedTooOften(this)) {
            // Don't try to draw again: only show a notice while the main process restores the original home screen.
            HomeMode.requestRevertHome(this);
            TextView t = new TextView(this);
            t.setText("Lean Home ran into a problem.\nGoing back to the TV's original home screen…");
            t.setTextColor(Color.WHITE);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            t.setGravity(Gravity.CENTER);
            t.setBackgroundColor(Color.rgb(0x0B, 0x0D, 0x12));
            setContentView(t);
            return;
        }
        // On this TV the system records the home screen as not covering what's behind it (occludesParent=false), so
        // the last app stays visible and, Home being stacked under apps on Android 11, is drawn over it: a black
        // screen after leaving an app. Tell the window manager outright that this screen is opaque.
        boolean opaque = setTranslucent(false);
        AppLog.w("home screen opaque: " + opaque);
        catalog = new Catalog(this);
        prefs = new Prefs(this);
        view = new HomeView(this, this);
        shelf = new Shelf(this, catalog, main, p -> {
            if (view != null) view.onShelf(p);
        });
        view.setShelf(shelf);
        setContentView(view);
        view.requestFocus();
        getWindow().setBackgroundDrawable(null);   // the view paints every pixel

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        receiverOn = true;
        watchNetwork();

        // The last saved screen first (complete at once), then what the system says now.
        work(() -> {
            HomeCache.Data cached = catalog.loadCached();
            show(cached, HomeCache.format(cached));
        });
        refresh(true);
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
    }

    @Override protected void onStop() {
        started = false;
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        inFront = true;
        if (view == null) return;
        view.resume();
        refresh(stale);
        stale = false;
        shelf.reload();
        ShelfJob.requestIfStale(this);
        main.removeCallbacks(weatherCheck);
        weatherCheck.run();
        main.removeCallbacks(shelfCheck);
        main.postDelayed(shelfCheck, 30_000);
        if (openedApp) {
            openedApp = false;
            view.zoomIn();   // back from the app: zoom out of its tile, like Apple TV
        }
    }

    @Override protected void onPause() {
        resumed = false;
        inFront = false;
        main.removeCallbacks(refreshAfterChanges);
        main.removeCallbacks(weatherCheck);
        main.removeCallbacks(shelfCheck);
        if (view != null) view.pause();
        super.onPause();
    }

    /** Home pressed while on the home screen. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Android pauses Home before delivering the intent, so `resumed` is already false: still on screen (started)
        // means Home was pressed on Home and the screen glides up; back from an app, it's simply there.
        if (view != null) view.reset(started);
    }

    @Override protected void onDestroy() {
        if (receiverOn) unregisterReceiver(packages);
        if (network != null) getSystemService(ConnectivityManager.class).unregisterNetworkCallback(network);
        worker.shutdownNow();
        if (shelf != null) shelf.close();
        super.onDestroy();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        // Only pictures of apps no longer shown go: the home screen must come back complete, without loading.
        if (catalog != null && level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            final HomeCache.Data d = data;
            work(() -> {
                Set<String> keep = new HashSet<>();
                for (HomeCache.App a : d.apps) keep.add(a.pkg);
                keep.add(Ordering.SETTINGS_TILE);
                keep.add(Ordering.ADD_TILE);
                keep.add(Ordering.TOP_TILE);
                catalog.trim(keep);
            });
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (RemoteKeys.onKey(this, event)) return true;
        if (view != null && view.onKey(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    // MARK: - Status: weather and network

    /** Reads weather.txt (the main process's WeatherJob writes it) off the UI thread, and asks for a new one when old. */
    private void loadWeather() {
        work(() -> {
            WeatherJob.requestIfStale(this);
            final Weather.Now now = WeatherJob.now(this);
            final boolean wanted = WeatherJob.options(this).weather;
            final String tip = !prefs.tipsHidden() && ShelfJob.art(this).key.isEmpty() ? TIP : "";
            main.post(() -> {
                if (view != null) view.setStatus(now, tip);
                // No recent reading yet (the job is fetching one): look again soon rather than in 10 minutes.
                if (wanted && resumed && !Weather.showable(now, System.currentTimeMillis())) {
                    main.removeCallbacks(weatherCheck);
                    main.postDelayed(weatherCheck, 30_000);
                }
            });
        });
    }

    private void watchNetwork() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm == null) return;
        Network active = cm.getActiveNetwork();
        NetworkCapabilities caps = active == null ? null : cm.getNetworkCapabilities(active);
        view.setOnline(caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        network = new ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) {
                boolean online = c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                if (view != null) view.setOnline(online);
                if (online) loadWeather();   // back online: a stale reading gets refreshed now
            }

            @Override public void onLost(Network n) {
                if (view != null) view.setOnline(false);
            }
        };
        cm.registerDefaultNetworkCallback(network, main);
    }

    // MARK: - Loading (background thread)

    /** Asks the system again: always after a package change, otherwise at most every REFRESH_EVERY. */
    private void refresh(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastRefresh < REFRESH_EVERY) return;
        lastRefresh = now;
        work(() -> {
            HomeCache.Data fresh = catalog.refresh();
            show(fresh, HomeCache.format(fresh));
        });
    }

    /** Builds the view's model (pictures included) and hands it over, unless nothing changed. Worker thread. */
    private void show(HomeCache.Data d, String formatted) {
        String key = formatted + prefs.hidden() + prefs.userOrder();
        if (key.equals(shownCache)) return;
        shownCache = key;
        data = d;
        Set<String> hidden = prefs.hidden();
        List<String> installed = new ArrayList<>();
        Map<String, String> labels = new HashMap<>();
        for (HomeCache.App a : d.apps) {
            installed.add(a.pkg);
            labels.put(a.pkg, a.label);
        }
        labels.put(Ordering.SETTINGS_TILE, "Settings");
        labels.put(Ordering.ADD_TILE, "Add apps");
        labels.put(Ordering.TOP_TILE, "To top");
        List<String> recent = new ArrayList<>();
        for (String pkg : d.recent) if (!hidden.contains(pkg) && installed.contains(pkg)) recent.add(pkg);
        final HomeView.Model m = new HomeView.Model();
        m.labels = labels;
        m.grid.addAll(Ordering.home(recent, Ordering.grid(installed, prefs.userOrder(), hidden)));
        m.recent = 0;
        while (m.recent < m.grid.size() && m.recent < Ordering.HOME_RECENT && recent.contains(m.grid.get(m.recent))) m.recent++;
        m.removable = removable(installed);
        m.tiles = new Bitmap[m.grid.size()];
        // What's on the first screen goes up first; the rows below follow (they're off screen until you scroll).
        int first = Math.min(m.grid.size(), FIRST_ROWS * 5);
        for (int i = 0; i < first; i++) m.tiles[i] = catalog.tile(m.grid.get(i), labels.get(m.grid.get(i)));
        post(m);
        if (first == m.grid.size()) return;
        final HomeView.Model full = new HomeView.Model();
        full.labels = m.labels;
        full.recent = m.recent;
        full.removable = m.removable;
        full.grid.addAll(m.grid);
        full.tiles = m.tiles.clone();
        for (int i = first; i < full.grid.size(); i++) full.tiles[i] = catalog.tile(full.grid.get(i), labels.get(full.grid.get(i)));
        post(full);
    }

    private void post(final HomeView.Model m) {
        main.post(() -> {
            if (view != null) view.setModel(m);
        });
    }

    /**
     * Runs on the worker. A failure here must not reach Watchdog's crash handler (3 crashes give Home back to Google TV):
     * it's logged and the screen keeps what it has.
     */
    private void work(Runnable task) {
        try {
            worker.execute(() -> {
                try {
                    task.run();
                } catch (Throwable t) {
                    AppLog.w("home screen loading failed: " + t);
                }
            });
        } catch (RejectedExecutionException ignored) {
            // The activity is closing.
        }
    }

    private void rebuild() {
        final HomeCache.Data d = data;
        work(() -> show(d, HomeCache.format(d)));
    }

    // MARK: - HomeView.Host

    /** Opens the app growing out of its tile (x, y, w, h in the home view), like Apple TV. */
    @Override public void openApp(String pkg, int x, int y, int w, int h) {
        Intent intent = RemoteKeys.launchIntent(getPackageManager(), pkg);
        if (intent == null) {
            AppLog.w("no launch intent for " + pkg);
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(intent, ActivityOptions.makeScaleUpAnimation(view, x, y, Math.max(1, w), Math.max(1, h)).toBundle());
        } catch (ActivityNotFoundException | SecurityException e) {
            AppLog.w("couldn't open " + pkg + ": " + e.getMessage());
        }
        openedApp = true;
        final long now = System.currentTimeMillis();
        work(() -> prefs.recordLaunch(pkg, now));
    }

    @Override public void openAndroidSettings() {
        start(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override public void openAddApps() {
        start(new Intent(this, AddAppsActivity.class));
    }

    @Override public void hide(String pkg) {
        work(() -> {
            prefs.setHidden(pkg, true);
            rebuild();
        });
    }

    /** The new order of the arranged apps; apps now in the recent row keep their earlier place for later. */
    @Override public void reorder(List<String> arranged) {
        work(() -> {
            // The full order as it stood (recent-row apps included), with the arranged apps in their new order in
            // their own places: the recent-row apps keep their spot for when they leave that row.
            List<String> installed = new ArrayList<>();
            for (HomeCache.App a : data.apps) installed.add(a.pkg);
            List<String> previous = Ordering.grid(installed, prefs.userOrder(), prefs.hidden());
            prefs.setUserOrder(Ordering.merge(previous, arranged));
            rebuild();
        });
    }

    /** Android's own uninstall screen asks first; only apps the owner installed are ever offered (Menus). */
    @Override public void uninstall(String pkg) {
        if (Safety.PKG.equals(pkg)) return;
        start(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Apps the owner installed: not part of the TV's system (nor an update of a system app), and not Lean Home. */
    private Set<String> removable(List<String> installed) {
        Set<String> out = new HashSet<>();
        PackageManager pm = getPackageManager();
        for (String pkg : installed) {
            if (pkg.startsWith("#") || pkg.equals(Safety.PKG)) continue;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if ((ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0) out.add(pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return out;
    }

    @Override public void appInfo(String pkg) {
        start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void start(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            AppLog.w("couldn't open " + intent + ": " + e.getMessage());
        }
    }
}
