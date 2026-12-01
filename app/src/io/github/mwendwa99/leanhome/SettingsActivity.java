package io.github.mwendwa99.leanhome;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/** Lean Home's own screen (its tile in Apps): Lean Home ⇄ Original, the switch's messages, the pictures, and hidden apps. */
public class SettingsActivity extends Activity {
    private static final int BG = Color.rgb(0x0B, 0x0D, 0x12), CARD = Color.rgb(0x1E, 0x24, 0x31);
    private static final int TEXT = Color.rgb(0xE6, 0xEA, 0xF0), DIM = Color.rgb(0x8A, 0x94, 0xA3);

    private final Handler main = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private Button leanButton, originalButton, kidsButton, allButton, saveArt, clearArt;
    private EditText keyField, regionField;
    private TextView status, picturesNote, artNote;
    private LinearLayout messages, hiddenList;
    private String lastState = "";

    /** The attribution the data services and licenses ask for. */
    private static final String[] CREDITS = {
        "This product uses the TMDB API but is not endorsed or certified by TMDB. Streaming availability by JustWatch.",
        "Weather by Open-Meteo.com (CC BY 4.0). Location by ipapi.co. Top 10 lists by Netflix.",
        "Includes code from Free My TV (MIT) and the Inter typeface (SIL Open Font License).",
    };

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            showState();
            main.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(48);
        col.setPadding(pad, dp(36), pad, dp(36));
        scroll.addView(col);

        col.addView(text("Lean Home", 34, TEXT, true));
        col.addView(text("Home screen", 18, DIM, true), spaced(dp(24)));
        LinearLayout row = new LinearLayout(this);
        leanButton = button("Lean Home", v -> HomeMode.request(this, HomeMode.LEAN));
        originalButton = button("Original", v -> HomeMode.request(this, HomeMode.ORIGINAL));
        row.addView(leanButton);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = dp(16);
        row.addView(originalButton, gap);
        col.addView(row, spaced(dp(8)));
        status = text("", 16, TEXT, false);
        col.addView(status, spaced(dp(12)));
        col.addView(text("The first time, the TV asks to allow debugging: choose Always allow.", 14, DIM, false), spaced(dp(4)));

        col.addView(text("Pictures on the home screen and screensaver", 18, DIM, true), spaced(dp(28)));
        LinearLayout pictures = new LinearLayout(this);
        kidsButton = button("Kids only", v -> setKidsOnly(true));
        allButton = button("All ages", v -> setKidsOnly(false));
        pictures.addView(kidsButton);
        LinearLayout.LayoutParams gap2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap2.leftMargin = dp(16);
        pictures.addView(allButton, gap2);
        col.addView(pictures, spaced(dp(8)));
        picturesNote = text("", 14, DIM, false);
        col.addView(picturesNote, spaced(dp(8)));

        col.addView(text("Movie artwork", 18, DIM, true), spaced(dp(28)));
        col.addView(text("Your own free TMDB key (themoviedb.org, Settings, API) and your country's two letters.", 14, DIM,
                false), spaced(dp(4)));
        LinearLayout art = new LinearLayout(this);
        keyField = field("TMDB key", dp(460));
        regionField = field("US", dp(100));
        saveArt = button("Save", v -> saveArt());
        clearArt = button("Remove", v -> setArt(null, "Removed."));
        View[] parts = {keyField, regionField, saveArt, clearArt};
        for (int i = 0; i < parts.length; i++) {
            int width = parts[i] == keyField ? dp(460) : parts[i] == regionField ? dp(100)
                    : ViewGroup.LayoutParams.WRAP_CONTENT;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) p.leftMargin = dp(16);
            art.addView(parts[i], p);
        }
        col.addView(art, spaced(dp(8)));
        artNote = text("", 14, DIM, false);
        col.addView(artNote, spaced(dp(8)));

        col.addView(text("Messages", 18, DIM, true), spaced(dp(28)));
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        col.addView(messages);

        col.addView(text("Hidden apps", 18, DIM, true), spaced(dp(28)));
        hiddenList = new LinearLayout(this);
        hiddenList.setOrientation(LinearLayout.VERTICAL);
        col.addView(hiddenList);

        col.addView(text("Credits", 18, DIM, true), spaced(dp(28)));
        for (String line : CREDITS) col.addView(text(line, 14, DIM, false), spaced(dp(6)));

        setContentView(scroll);
        leanButton.requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        lastState = "";
        main.post(poll);
        showHidden();
        new Thread(() -> {
            boolean kids = ShelfJob.kidsOnly(this);
            ArtKey art = ShelfJob.art(this);
            main.post(() -> {
                showPictures(kids, false);
                showArt(art, "");
            });
        }, "lean-home-pictures").start();
    }

    /** Kids only or all ages: a file both processes read, so it's changed off the UI thread. */
    private void setKidsOnly(boolean kids) {
        kidsButton.setEnabled(false);
        allButton.setEnabled(false);
        new Thread(() -> {
            boolean ok = true;
            try {
                ShelfJob.setKidsOnly(this, kids);
            } catch (Exception e) {
                ok = false;
                AppLog.w("pictures setting failed: " + e);
            }
            boolean now = ShelfJob.kidsOnly(this), changed = ok;
            main.post(() -> {
                kidsButton.setEnabled(true);
                allButton.setEnabled(true);
                showPictures(now, changed);
            });
        }, "lean-home-pictures").start();
    }

    private void saveArt() {
        String key = ArtKey.cleanKey(keyField.getText().toString());
        String region = ArtKey.cleanRegion(regionField.getText().toString());
        if (!key.isEmpty() && !ArtKey.validKey(key)) {
            artNote.setText("That isn't a TMDB key: the API Key has 32 letters and numbers.");
        } else if (!ArtKey.validRegion(region)) {
            artNote.setText("The country is two letters, for example US, GB or KE.");
        } else {
            setArt(new ArtKey(key, region), "Saved.");
        }
    }

    /** Off the UI thread: saves the key and country (null removes them). An empty key keeps the saved one. */
    private void setArt(ArtKey typed, String done) {
        saveArt.setEnabled(false);
        clearArt.setEnabled(false);
        new Thread(() -> {
            String note = done;
            try {
                // Not the built-in key: that one is never copied to the file.
                ShelfJob.setArt(this, typed == null || !typed.key.isEmpty() ? typed
                        : new ArtKey(ShelfJob.savedKey(this), typed.region));
            } catch (Exception e) {
                note = "Couldn't save it.";
                AppLog.w("artwork setting failed");
            }
            ArtKey now = ShelfJob.art(this);
            String shown = note;
            main.post(() -> {
                saveArt.setEnabled(true);
                clearArt.setEnabled(true);
                showArt(now, shown);
            });
        }, "lean-home-artwork").start();
    }

    /** The key itself is never shown again. */
    private void showArt(ArtKey art, String note) {
        keyField.setText("");
        keyField.setHint(art.key.isEmpty() ? "TMDB key" : "A key is saved");
        regionField.setText(art.region);
        String what = art.key.isEmpty() ? "No key: each app shows a picture in its own colours."
                : note.isEmpty() ? "" : "Pictures arrive within a few minutes; Messages says how it went.";
        artNote.setText((note + " " + what).trim());
    }

    private void showPictures(boolean kids, boolean justChanged) {
        kidsButton.setText(kids ? "✓ Kids only" : "Kids only");
        allButton.setText(kids ? "All ages" : "✓ All ages");
        String what = kids ? "Kids only: G-rated films and shows made for children."
                : "All ages: Netflix's Top 10 this week, and what's popular on your other apps.";
        picturesNote.setText(justChanged ? what + " New pictures arrive within a few minutes." : what);
    }

    @Override protected void onPause() {
        main.removeCallbacks(poll);
        super.onPause();
    }

    private void showState() {
        JSONObject s = HomeMode.state(this);
        String key = s.toString();
        if (key.equals(lastState)) return;
        lastState = key;
        boolean lean = HomeMode.LEAN.equals(s.optString("mode"));
        leanButton.setText(lean ? "✓ Lean Home" : "Lean Home");
        originalButton.setText(lean ? "Original" : "✓ Original");
        String busy = s.optString("busy", ""), error = s.optString("error", "");
        boolean working = !busy.isEmpty();
        leanButton.setEnabled(!working);
        originalButton.setEnabled(!working);
        status.setText(working ? busy : error);
        status.setTextColor(working ? TEXT : Color.rgb(0xFF, 0x9C, 0x8A));

        messages.removeAllViews();
        JSONArray list = s.optJSONArray("notices");
        int n = list == null ? 0 : Math.min(5, list.length());
        if (n == 0) messages.addView(text("None yet.", 16, DIM, false));
        for (int i = 0; i < n; i++) {
            JSONObject m = list.optJSONObject(i);
            if (m == null) continue;
            String when = DateFormat.getDateFormat(this).format(new Date(m.optLong("at")))
                    + " " + DateFormat.getTimeFormat(this).format(new Date(m.optLong("at")));
            messages.addView(text(when + "  ·  " + m.optString("text"), 16, TEXT, false), spaced(dp(6)));
        }
    }

    private void showHidden() {
        hiddenList.removeAllViews();
        List<String> hidden = new ArrayList<>(prefs.hidden());
        Collections.sort(hidden);
        if (hidden.isEmpty()) hiddenList.addView(text("None. Hold OK on an app's tile to hide it.", 16, DIM, false));
        PackageManager pm = getPackageManager();
        for (String pkg : hidden) {
            String label;
            try {
                label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
            } catch (PackageManager.NameNotFoundException e) {
                label = pkg;
            }
            LinearLayout row = new LinearLayout(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView name = text(label, 18, TEXT, false);
            row.addView(name, new LinearLayout.LayoutParams(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(button("Show", v -> {
                prefs.setHidden(pkg, false);
                showHidden();
            }));
            hiddenList.addView(row, spaced(dp(8)));
        }
    }

    // MARK: - Views

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Fonts.semibold(this) : Fonts.regular(this));
        return t;
    }

    /** A rounded button: dark at rest, white with dark text when the remote's focus is on it. */
    private Button button(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTypeface(Fonts.semibold(this));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setPadding(dp(28), dp(12), dp(28), dp(12));
        b.setMinWidth(dp(180));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, round(Color.WHITE));
        bg.addState(new int[] {}, round(CARD));
        b.setBackground(bg);
        b.setTextColor(new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {-android.R.attr.state_enabled}, {}},
                new int[] {BG, DIM, TEXT}));
        b.setOnClickListener(click);
        b.setFocusable(true);
        return b;
    }

    /** A one-line text box: OK opens the keyboard (the Google TV phone app can paste into it). */
    private EditText field(String hint, int minWidth) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTypeface(Fonts.regular(this));
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        e.setPadding(dp(20), dp(12), dp(20), dp(12));
        e.setMinWidth(minWidth);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, round(Color.WHITE));
        bg.addState(new int[] {}, round(CARD));
        e.setBackground(bg);
        e.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {BG, TEXT}));
        e.setHintTextColor(DIM);
        return e;
    }

    private GradientDrawable round(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(14));
        return d;
    }

    private LinearLayout.LayoutParams spaced(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = top;
        return p;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
