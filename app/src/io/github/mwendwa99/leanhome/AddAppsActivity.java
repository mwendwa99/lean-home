package io.github.mwendwa99.leanhome;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The home screen's Add apps tile: apps that aren't on the grid (hidden ones, and apps made for phones, which have no
 * TV tile of their own), each with Add. Added ones show "✓ Added"; pressing again takes them off. Below them, APK
 * files downloaded to the TV (or on a USB drive), each with Install: Lean Home copies the file into its own storage
 * (through its ADB connection: ApkFiles), so what Android checks is what gets installed, and hands the copy to
 * Android's installer, which shows the app and asks before installing. A new app made for phones goes on the grid too.
 * Back returns home, which then shows the change.
 */
public class AddAppsActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private LinearLayout list, apkList;
    private TextView apkStatus;
    private static final String INSTALLED = "io.github.mwendwa99.leanhome.INSTALLED";
    private boolean installing;
    /** The install in progress: its button, file name, private copy, and the apps there were before it. */
    private Button installButton;
    private String installName;
    private File installCopy;
    private Set<String> installBefore;
    /** The installer session in progress (-1: none). Reports for any other session are ignored. */
    private volatile int installSession = -1;
    /** Only Lean Home holds it (signature level): no other app can send install reports to the receiver. */
    private static final String REPORT_PERMISSION = "io.github.mwendwa99.leanhome.INSTALL_REPORT";

    /** Android's installer reports here: asks the owner first, then success or why not. */
    private final BroadcastReceiver installed = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            int session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -2);
            if (!installing || session != installSession) return;
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null && isSystemInstaller(confirm)) {
                    confirm.setFlags((confirm.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)) | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(confirm);
                } else {
                    finishInstall(false, "Couldn't install " + installName + ": Android's installer didn't answer.");
                }
                return;
            }
            installSession = -1;
            String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            AppLog.w("install " + installName + ": status " + status + " " + message);
            if (status == PackageInstaller.STATUS_SUCCESS) {
                Set<String> before = installBefore;
                new Thread(() -> {
                    Catalog catalog = new Catalog(AddAppsActivity.this);
                    for (HomeCache.App a : catalog.phoneApps(catalog.tvApps())) {
                        if (before != null && !before.contains(a.pkg)) prefs.setAdded(a.pkg, true);
                    }
                }, "lean-home-installed").start();
                finishInstall(true, "Installed " + installName + ". It's on the home screen.");
            } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
                finishInstall(false, "Didn't install " + installName + ".");
            } else {
                finishInstall(false, "Couldn't install " + installName + ": "
                        + ApkFiles.failure(message == null ? "" : message) + ".");
            }
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 48);
        col.setPadding(pad, Ui.dp(this, 36), pad, Ui.dp(this, 36));
        scroll.addView(col);
        col.addView(Ui.text(this, "Add apps", 34, Ui.TEXT, true));
        col.addView(Ui.text(this, "Apps that aren't on the home screen: ones you hid, and apps made for phones. "
                + "Press Back when you're done.", 16, Ui.DIM, false), Ui.spaced(Ui.dp(this, 8)));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list, Ui.spaced(Ui.dp(this, 16)));
        list.addView(Ui.text(this, "Looking for apps…", 16, Ui.DIM, false));

        col.addView(Ui.text(this, "Install from Downloads", 24, Ui.TEXT, true), Ui.spaced(Ui.dp(this, 32)));
        col.addView(Ui.text(this, "APK files in the TV's Download folder or on a USB drive.", 16, Ui.DIM, false),
                Ui.spaced(Ui.dp(this, 8)));
        apkStatus = Ui.text(this, "", 16, Ui.TEXT, false);
        col.addView(apkStatus, Ui.spaced(Ui.dp(this, 8)));
        apkList = new LinearLayout(this);
        apkList.setOrientation(LinearLayout.VERTICAL);
        col.addView(apkList, Ui.spaced(Ui.dp(this, 8)));
        apkList.addView(Ui.text(this, "Looking for APK files…", 16, Ui.DIM, false));
        setContentView(scroll);
        registerReceiver(installed, new IntentFilter(INSTALLED), REPORT_PERMISSION, null);
        load();
        loadApks();
    }

    @Override protected void onDestroy() {
        unregisterReceiver(installed);
        super.onDestroy();
    }

    /** The APK files, listed through the TV's own ADB (Lean Home can't read Downloads itself). */
    private void loadApks() {
        new Thread(() -> {
            List<String> apks;
            String error = null;
            try (Adb adb = Adb.connect(this, 10_000, null)) {
                apks = ApkFiles.parse(adb.shell(ApkFiles.LIST));
            } catch (IOException e) {
                apks = new ArrayList<>();
                error = "Couldn't look for APK files: " + e.getMessage();
                AppLog.w("apk list failed: " + e);
            }
            List<String> found = apks;
            String problem = error;
            main.post(() -> showApks(found, problem));
        }, "lean-home-apks").start();
    }

    private void showApks(List<String> apks, String error) {
        apkList.removeAllViews();
        if (error != null) {
            apkList.addView(Ui.text(this, error, 16, Ui.DIM, false));
            return;
        }
        if (apks.isEmpty()) apkList.addView(Ui.text(this, "None found.", 16, Ui.DIM, false));
        for (String path : apks) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(Ui.text(this, ApkFiles.name(path), 18, Ui.TEXT, false),
                    new LinearLayout.LayoutParams(Ui.dp(this, 560), ViewGroup.LayoutParams.WRAP_CONTENT));
            Button b = Ui.button(this, "Install", null);
            b.setOnClickListener(v -> install(path, b));
            row.addView(b);
            apkList.addView(row, Ui.spaced(Ui.dp(this, 10)));
        }
    }

    /**
     * Copies the APK into Lean Home's storage and hands that copy to Android's installer (one at a time). Android then
     * shows the app's name and asks; the answer comes to `installed`.
     */
    private void install(String path, Button b) {
        if (installing) return;
        installing = true;
        installButton = b;
        installName = ApkFiles.name(path);
        b.setText("Preparing…");
        apkStatus.setText("Getting " + installName + " ready… Android will ask you to confirm.");
        new Thread(() -> {
            Catalog catalog = new Catalog(this);
            installBefore = launchable(catalog);
            File copy = new File(getCacheDir(), "install.apk");
            installCopy = copy;
            try {
                try (Adb adb = Adb.connect(this, 10_000, null); OutputStream out = new FileOutputStream(copy)) {
                    adb.shell(ApkFiles.ALLOW_INSTALL);
                    adb.timeout(120_000);
                    adb.copy(ApkFiles.copyCommand(path), out);
                }
                PackageInfo info = getPackageManager().getPackageArchiveInfo(copy.getPath(), 0);
                if (info == null) throw new IOException("the file is damaged or incomplete");
                AppLog.w("installing " + installName + " = " + info.packageName + " " + info.versionName);
                PackageInstaller installer = getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(info.packageName);
                params.setSize(copy.length());
                int id = installer.createSession(params);
                installSession = id;
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    try (InputStream in = new FileInputStream(copy);
                         OutputStream out = session.openWrite("app.apk", 0, copy.length())) {
                        byte[] buf = new byte[256 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        session.fsync(out);
                    }
                    Intent result = new Intent(INSTALLED).setPackage(getPackageName());
                    // FLAG_MUTABLE (API 31): the installer fills in the result. Ignored on older Android.
                    PendingIntent pi = PendingIntent.getBroadcast(this, id, result,
                            PendingIntent.FLAG_UPDATE_CURRENT | 0x02000000);
                    session.commit(pi.getIntentSender());
                }
            } catch (IOException | RuntimeException e) {
                AppLog.w("install failed: " + e);
                String why = e.getMessage() == null ? e.toString() : e.getMessage();
                main.post(() -> finishInstall(false, "Couldn't install " + installName + ": " + why + "."));
            }
        }, "lean-home-install").start();
    }

    /** True if the intent opens a screen of a system app (Android's package installer), nothing else. */
    private boolean isSystemInstaller(Intent confirm) {
        android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(confirm, 0);
        return ri != null && ri.activityInfo != null && ri.activityInfo.applicationInfo != null
                && (ri.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                && ri.activityInfo.packageName.contains("packageinstaller");
    }

    private void finishInstall(boolean ok, String message) {
        installing = false;
        installSession = -1;
        if (installButton != null) installButton.setText(ok ? "✓ Installed" : "Install");
        apkStatus.setText(message);
        File copy = installCopy;
        if (copy != null && !copy.delete() && copy.exists()) AppLog.w("couldn't delete the install copy");
    }

    /** The apps with a TV or phone launcher now. */
    private static Set<String> launchable(Catalog catalog) {
        List<String> tv = catalog.tvApps();
        Set<String> out = new HashSet<>(tv);
        for (HomeCache.App a : catalog.phoneApps(tv)) out.add(a.pkg);
        return out;
    }

    /** Asks the system for the apps off the UI thread. */
    private void load() {
        new Thread(() -> {
            Catalog catalog = new Catalog(this);
            List<String> tv = catalog.tvApps();
            List<String> hiddenTv = new ArrayList<>();
            for (String pkg : tv) if (prefs.hidden().contains(pkg) && !pkg.equals(Safety.PKG)) hiddenTv.add(pkg);
            List<HomeCache.App> hidden = catalog.labelled(hiddenTv);
            List<HomeCache.App> phone = catalog.phoneApps(tv);
            main.post(() -> show(hidden, phone));
        }, "lean-home-add-apps").start();
    }

    private void show(List<HomeCache.App> hidden, List<HomeCache.App> phone) {
        list.removeAllViews();
        if (hidden.isEmpty() && phone.isEmpty()) {
            list.addView(Ui.text(this, "Every app is already on the home screen.", 18, Ui.TEXT, false));
            return;
        }
        Button first = null;
        for (HomeCache.App a : hidden) {
            Button b = row(a, () -> !prefs.hidden().contains(a.pkg), on -> prefs.setHidden(a.pkg, !on));
            if (first == null) first = b;
        }
        for (HomeCache.App a : phone) {
            Button b = row(a, () -> prefs.added().contains(a.pkg), on -> {
                prefs.setAdded(a.pkg, on);
                if (on) prefs.setHidden(a.pkg, false);
            });
            if (first == null) first = b;
        }
        if (first != null) first.requestFocus();
    }

    private interface IsOn { boolean get(); }
    private interface SetOn { void set(boolean on); }

    /** One app: its name and an Add / ✓ Added button. */
    private Button row(HomeCache.App a, IsOn isOn, SetOn setOn) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(this, a.label, 20, Ui.TEXT, false),
                new LinearLayout.LayoutParams(Ui.dp(this, 420), ViewGroup.LayoutParams.WRAP_CONTENT));
        Button b = Ui.button(this, isOn.get() ? "✓ Added" : "Add", null);
        b.setOnClickListener(v -> {
            boolean on = !isOn.get();
            setOn.set(on);
            b.setText(on ? "✓ Added" : "Add");
        });
        row.addView(b);
        list.addView(row, Ui.spaced(Ui.dp(this, 10)));
        return b;
    }
}
