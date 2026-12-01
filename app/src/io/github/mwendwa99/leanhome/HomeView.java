package io.github.mwendwa99.leanhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.KeyEvent;
import android.view.SoundEffectConstants;
import android.view.View;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The home screen, Apple TV style, drawn by hand on one Canvas: a full-bleed top shelf of artwork for the focused app
 * (Shelf), and a 5-column grid of big tiles. At rest only the first row shows, low on the screen under the artwork;
 * Down scrolls the rest of the grid up. The focused tile lifts with a small overshoot, tilts toward each press and
 * springs back, bumps at the edges, and carries a soft glare that moves with its tilt, a glass edge, and a sheen that
 * sweeps across as it arrives. The artwork drifts against the focus (parallax); menus sit on frosted glass cut from
 * the artwork's blurred copy. Along the top, plain text: the date and weather on the left, the time on the right
 * (with a Wi-Fi warning while offline); it fades out with the artwork when the grid scrolls up. Up from the first row enters the shelf: Left/Right browse its titles, OK opens
 * the app. Moves click like Apple TV (the TV's own navigation sounds).
 * Everything it draws is prepared off the UI thread; onDraw allocates nothing and runs only while something moves.
 */
final class HomeView extends View {
    /** What to show, built off the UI thread. Tile bitmaps are already at their drawn size (null: not ready). */
    static final class Model {
        final List<String> grid = new ArrayList<>();
        Map<String, String> labels = Collections.emptyMap();
        Bitmap[] tiles = new Bitmap[0];
        /** How many of the first tiles are recent apps (ordered by use, not movable). */
        int recent;
        /** Apps the owner installed (system apps are never offered for uninstall). */
        Set<String> removable = Collections.emptySet();
    }

    /** What the screen asks of its activity. The rectangle is where the app's zoom-in starts (view coordinates). */
    interface Host {
        void openApp(String pkg, int x, int y, int w, int h);
        void openAndroidSettings();
        void openAddApps();
        void hide(String pkg);
        void uninstall(String pkg);
        /** The arranged apps (below the recent row) in their new order. */
        void reorder(List<String> arranged);
        void appInfo(String pkg);
    }

    private static final int COLUMNS = 5;
    private static final long NAME_MS = 250, ROTATE_MS = 12_000;
    /** The shelf asks for a new picture once the focus has rested this long (moving fast skips the ones in between). */
    private static final long SETTLE_MS = 180;
    /** Pushes from a press, per second: tilt (degrees) and the edge bump (px at 1920 wide). */
    private static final float TILT_KICK = 200, BUMP_KICK = 420;
    /**
     * Layout at 1920 × 1080. The grid is laid out from ROW1_TOP; on the first row it's scrolled down by ROW1_DROP so
     * that row sits at the bottom alone, and in the shelf by SHELF_DROP so it just peeks. TEXT_Y is the shelf title's
     * baseline. Everything stays inside the TV safe area (60 px top and bottom) and the side margins are equal.
     */
    private static final float ROW1_TOP = 560, ROW1_DROP = 230, SHELF_DROP = 370, TEXT_Y = 640;

    private final Host host;
    private Shelf shelf;
    private Model model = new Model();
    private final Focus focus = new Focus(1, 0, 0, COLUMNS);
    private final Press press = new Press();
    /** The grid tile whose app the shelf shows while the focus is in the shelf, and that app (the tile can move). */
    private int shelfTile;
    private String shelfPkg;
    /** The app the hold-OK menu was opened for: its choices act on that app only. */
    private String menuPkg;
    private boolean hadApps;

    // Animation: snappy focus with a small overshoot; tilt and bump spring back from a press.
    private final Spring lift = new Spring(0.22f, 0.68f, 1), prevLift = new Spring(0.22f, 1f, 0);
    private final Spring scrollY = new Spring(0.34f, 0.88f, 0), shelfShown = new Spring(0.35f, 1f, 1);
    /** The artwork's drift against the focused column (px at 1920 wide): slow, no bounce. */
    private final Spring parallax = new Spring(0.9f, 1f, 0);
    // The lean toward a press: about 8 degrees, and a slow, gentle settle (Apple TV's tilt).
    private final Spring tiltX = new Spring(0.5f, 0.55f, 0), tiltY = new Spring(0.5f, 0.55f, 0);
    /** Back from an app: the home screen zooms out of the focused tile (0 = zoomed in, 1 = at rest). */
    private final Spring entry = new Spring(0.5f, 1f, 1);
    private final Spring bumpX = new Spring(0.25f, 0.4f, 0), bumpY = new Spring(0.25f, 0.4f, 0);
    private final Spring inShelf = new Spring(0.3f, 0.9f, 0);
    private int prevIndex = -1;
    private long lastFrame, focusedAt;
    private boolean resumed;

    // Shelf pictures (UI thread)
    private Shelf.Picture picture, previous;
    private long pictureAt, previousAt;
    private boolean pictureSlides;

    // Layout (px), set in onSizeChanged
    private float s = 1, margin, tileW, tileH, stepX, stepY, row1Top, radius;
    private int width, height;
    private Bitmap shadow;
    private float shadowPad;
    private final RectF pill = new RectF();

    // Paints and scratch objects, made once
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint blurPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint glare = new Paint(Paint.ANTI_ALIAS_FLAG), sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Frosted glass: the shelf picture's blurred copy, darkened, mapped to the screen (shader made per picture). */
    private final Paint glassPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private BitmapShader glassShader;
    private final Matrix glassMatrix = new Matrix();
    private final RectF glassRect = new RectF();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG), metaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clockPaint = new Paint(Paint.ANTI_ALIAS_FLAG), namePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint menuText = new Paint(Paint.ANTI_ALIAS_FLAG), pillText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path clip = new Path();
    private final Camera camera = new Camera();
    private final Matrix matrix = new Matrix();
    /** "Open Netflix": made when the shelf's app changes, never per frame. */
    private String openLabel = "", openFor = "";

    // The status along the top: date and weather left, Wi-Fi warning (offline only) and time right, drawn into two
    // small bitmaps when something in them changes (once a minute at most), never per frame.
    private static final String[] DAYS = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};
    private static final int WARNING = Color.rgb(0xFF, 0x9F, 0x0A);
    private String clock = "", date = "";
    /** Top of the status bitmaps (px at 1080 high), and the room left around the text for its soft shadow. */
    private static final float STATUS_TOP = 42, STATUS_PAD = 12;
    private Weather.Now weather;
    private String tip = "";
    private boolean online = true;
    private Bitmap statusLeft, statusRight;
    private final Paint statusPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint statusDim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFill = new Paint(Paint.ANTI_ALIAS_FLAG), iconLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WeatherIcon weatherIcon = new WeatherIcon();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateClock();
            invalidate();
            long now = System.currentTimeMillis();
            postDelayed(this, 60_000 - now % 60_000 + 50);
        }
    };

    // The shelf moves to the same app's next title while the focus rests on its tile (only apps with 2+ titles).
    private final Runnable rotate = new Runnable() {
        @Override public void run() {
            if (shelf != null && resumed && focus.zone == Focus.GRID) {
                slideNext = false;   // rotation fades; only browsing slides
                shelf.next();
            }
        }
    };
    private boolean slideNext;

    private final Runnable settled = new Runnable() {
        @Override public void run() {
            String pkg = tilePkg();
            if (shelf != null && pkg != null) shelf.focus(pkg, labelOf(pkg));
        }
    };

    // Menus
    private boolean menuOpen;
    private String[] menuItems = new String[0];

    // Moving an app (Apple TV's jiggle mode): the tile follows the arrows until OK or Back sets it down.
    private boolean moving;
    private List<String> arranged = new ArrayList<>();
    private int moveAt, entryTile;
    private static final String MOVE_HINT = "Arrows to move  ·  OK when done  ·  Hold OK for more";
    private long moveStartedAt;
    private int menuIndex;

    HomeView(Context c, Host host) {
        super(c);
        this.host = host;
        setFocusable(true);
        setFocusableInTouchMode(true);
        setSoundEffectsEnabled(true);
        titlePaint.setTypeface(Fonts.semibold(c));
        titlePaint.setColor(Color.WHITE);
        metaPaint.setTypeface(Fonts.regular(c));
        metaPaint.setColor(Color.argb(190, 255, 255, 255));
        clockPaint.setTypeface(Fonts.semibold(c));
        clockPaint.setColor(Color.WHITE);
        statusDim.setTypeface(Fonts.regular(c));
        statusDim.setColor(Color.argb(200, 255, 255, 255));
        iconLine.setStyle(Paint.Style.STROKE);
        iconLine.setStrokeCap(Paint.Cap.ROUND);
        namePaint.setTypeface(Fonts.semibold(c));
        namePaint.setColor(Color.WHITE);
        namePaint.setTextAlign(Paint.Align.CENTER);
        menuText.setTypeface(Fonts.regular(c));
        menuText.setColor(Color.WHITE);
        pillText.setTypeface(Fonts.semibold(c));
        pillText.setTextAlign(Paint.Align.CENTER);
        ColorMatrix dim = new ColorMatrix();
        dim.setScale(0.8f, 0.8f, 0.8f, 1);
        dimPaint.setColorFilter(new ColorMatrixColorFilter(dim));
        ColorMatrix dark = new ColorMatrix();
        dark.setScale(0.5f, 0.5f, 0.5f, 1);
        blurPaint.setColorFilter(new ColorMatrixColorFilter(dark));
        ColorMatrix frosted = new ColorMatrix();
        frosted.setScale(0.62f, 0.62f, 0.62f, 1);
        glassPaint.setColorFilter(new ColorMatrixColorFilter(frosted));
        rim.setStyle(Paint.Style.STROKE);
        rim.setColor(Color.WHITE);
        focusedAt = SystemClock.uptimeMillis();
        updateClock();
    }

    void setShelf(Shelf shelf) {
        this.shelf = shelf;
    }

    // MARK: - Data and lifecycle

    void setModel(Model m) {
        // While an app is being moved, the screen keeps its own order; setting it down rebuilds from the saved one.
        if (moving) return;
        String focused = gridPkg();
        model = m;
        // Until the person moves, the focus stays on the first tile (the newest recent app); after that it follows the
        // same app if it's still there.
        focus.setCounts(1, 0, m.grid.size());
        if (focus.userMoved && focused != null && focus.zone == Focus.GRID) {
            int i = m.grid.indexOf(focused);
            if (i >= 0) focus.index = i;
        }
        if (shelfPkg != null) {
            int i = m.grid.indexOf(shelfPkg);
            shelfTile = i >= 0 ? i : Math.min(shelfTile, Math.max(0, m.grid.size() - 1));
            focus.returnTo(shelfTile);
        }
        // The menu belongs to one app: if the focus no longer holds it, the menu closes.
        if (menuOpen && (menuPkg == null || !menuPkg.equals(gridPkg()))) menuOpen = false;
        // Before the first apps arrive the focus sits in the top zone; with apps, start on the first tile.
        if (!focus.userMoved && focus.zone == Focus.TOP && !m.grid.isEmpty()) focus.home();
        boolean first = !hadApps && !m.grid.isEmpty();
        hadApps |= !m.grid.isEmpty();
        if (first) {
            // The very first apps appear in place: no glide in from the shelf position.
            retarget(true);
            if (tilePkg() != null) askShelf();
            invalidate();
            return;
        }
        retarget(false);
        String now = tilePkg();
        if (now != null && (picture == null || !now.equals(picture.pkg))) askShelf();
        invalidate();
    }

    /** A new shelf picture for the focused app: crossfade (or slide, when browsing) to it. */
    void onShelf(Shelf.Picture p) {
        long now = SystemClock.uptimeMillis();
        // A picture that had barely started to fade in doesn't become the background: the one under it stays.
        if (picture != null && !ShelfMath.keepPrevious(now - pictureAt)) {
            previous = picture;
            previousAt = pictureAt;
        }
        picture = p;
        pictureAt = now;
        glassShader = new BitmapShader(p.blur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        glassPaint.setShader(glassShader);
        pictureSlides = slideNext;
        slideNext = false;
        if (!p.pkg.equals(openFor)) {
            openFor = p.pkg;
            openLabel = "Open " + labelOf(p.pkg);
        }
        removeCallbacks(rotate);
        if (p.rotates && resumed && focus.zone == Focus.GRID) postDelayed(rotate, ROTATE_MS);
        animateNow();
    }

    void resume() {
        resumed = true;
        removeCallbacks(tick);
        tick.run();
        removeCallbacks(rotate);
        if (picture != null && picture.rotates && focus.zone == Focus.GRID) postDelayed(rotate, ROTATE_MS);
        focusedAt = SystemClock.uptimeMillis();
        animateNow();
    }

    void pause() {
        resumed = false;
        removeCallbacks(tick);
        removeCallbacks(rotate);
        removeCallbacks(settled);
    }

    /**
     * Home pressed: back to the first tile, menus closed. On the home screen already (`animate`), it glides up; coming
     * back from an app it's simply there.
     */
    void reset(boolean animate) {
        menuOpen = false;
        if (moving) dropMove();
        if (animate) {
            int oldZone = focus.zone, old = focus.index;
            focus.home();
            if (oldZone != focus.zone || old != focus.index) {
                playSoundEffect(SoundEffectConstants.NAVIGATION_UP);
                focusMoved(oldZone == Focus.GRID ? old : -1, Focus.UP);
            }
            invalidate();
            return;
        }
        focus.home();
        prevIndex = -1;
        lift.snap(1);
        prevLift.snap(0);
        tiltX.snap(0);
        tiltY.snap(0);
        bumpX.snap(0);
        bumpY.snap(0);
        focusedAt = SystemClock.uptimeMillis();
        retarget(true);
        removeCallbacks(settled);
        settled.run();
        invalidate();
    }

    /** The shelf follows the focus once it rests (SETTLE_MS). */
    private void askShelf() {
        removeCallbacks(rotate);
        removeCallbacks(settled);
        postDelayed(settled, SETTLE_MS);
        // Back on the tile whose picture is already showing: no new picture comes, so rotation restarts here.
        String pkg = tilePkg();
        if (picture != null && picture.rotates && resumed && pkg != null && pkg.equals(picture.pkg)) {
            postDelayed(rotate, ROTATE_MS);
        }
    }

    private String labelOf(String pkg) {
        String label = model.labels.get(pkg);
        return label != null ? label : pkg;
    }

    private void updateClock() {
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY), m = c.get(Calendar.MINUTE);
        boolean h24 = DateFormat.is24HourFormat(getContext());
        if (!h24) h = h % 12 == 0 ? 12 : h % 12;
        clock = (h < 10 && h24 ? "0" : "") + h + (m < 10 ? ":0" : ":") + m;
        date = DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)];
        rebuildStatus();
    }

    /** The latest weather reading (null: none yet); shown while it's recent (Weather.showable); and a tip, or "". */
    void setStatus(Weather.Now w, String newTip) {
        weather = w;
        tip = newTip;
        rebuildStatus();
        invalidate();
    }

    void setOnline(boolean on) {
        if (online == on) return;
        online = on;
        rebuildStatus();
        invalidate();
    }

    /**
     * Draws the status into two small bitmaps (not per frame): `statusLeft` holds the date and the weather, in line with
     * the title; `statusRight` the Wi-Fi warning (offline only) and the time, in line with the last tile. Plain text
     * on the picture, Apple style: glass is kept for things you can press.
     */
    private void rebuildStatus() {
        if (width == 0) return;
        float pad = STATUS_PAD * s, h = 64 * s + 2 * pad, base = pad + 46 * s, gap = 20 * s, size = 30 * s;
        float mid = base - statusDim.getTextSize() * 0.36f;
        boolean showWeather = Weather.showable(weather, System.currentTimeMillis());
        String temp = showWeather ? Weather.degrees(weather) : "";

        float lw = statusDim.measureText(date) + (showWeather ? gap + size + 8 * s + statusDim.measureText(temp) : 0);
        if (!tip.isEmpty()) lw += 2 * gap + statusDim.measureText(tip);
        Bitmap left = Bitmap.createBitmap((int) Math.ceil(lw + 2 * pad), Math.round(h), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(left);
        float x = pad;
        c.drawText(date, x, base, statusDim);
        x += statusDim.measureText(date);
        if (showWeather) {
            x += gap;
            weatherIcon.draw(c, weather.kind, x + size / 2, mid, size / 2);
            x += size + 8 * s;
            c.drawText(temp, x, base, statusDim);
            x += statusDim.measureText(temp);
        }
        if (!tip.isEmpty()) c.drawText(tip, x + 2 * gap, base, statusDim);

        float rw = clockPaint.measureText(clock) + (online ? 0 : size + 14 * s);
        Bitmap right = Bitmap.createBitmap((int) Math.ceil(rw + 2 * pad), Math.round(h), Bitmap.Config.ARGB_8888);
        c = new Canvas(right);
        x = pad;
        if (!online) {
            drawOffline(c, x + size / 2, base - clockPaint.getTextSize() * 0.36f, size / 2);
            x += size + 14 * s;
        }
        c.drawText(clock, x, base, clockPaint);
        statusLeft = left;
        statusRight = right;
    }

    /** Wi-Fi with a line through it, in amber: the TV is offline. */
    private void drawOffline(Canvas c, float cx, float cy, float u) {
        float by = cy + 0.55f * u;
        iconLine.setColor(Color.argb(200, 255, 255, 255));
        iconLine.setStrokeWidth(0.15f * u);
        for (float rad : new float[] {0.45f, 0.85f, 1.25f}) {
            c.drawArc(cx - rad * u, by - rad * u, cx + rad * u, by + rad * u, -135, 90, false, iconLine);
        }
        iconFill.setColor(Color.argb(200, 255, 255, 255));
        c.drawCircle(cx, by, 0.12f * u, iconFill);
        iconLine.setColor(WARNING);
        iconLine.setStrokeWidth(0.17f * u);
        c.drawLine(cx - 0.85f * u, cy - 0.8f * u, cx + 0.85f * u, cy + 0.8f * u, iconLine);
    }

    // MARK: - Layout

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        width = w;
        height = h;
        s = w / 1920f;
        margin = 96 * s;
        tileW = Catalog.TILE_W * s;
        tileH = Catalog.TILE_H * s;
        // Equal margins left and right: the five tiles and four gaps fill exactly the width between them.
        stepX = tileW + (w - 2 * margin - COLUMNS * tileW) / (COLUMNS - 1);
        stepY = tileH + 64 * s;
        row1Top = ROW1_TOP * s;
        radius = Catalog.RADIUS * s;
        titlePaint.setTextSize(64 * s);
        titlePaint.setShadowLayer(18 * s, 0, 2 * s, Color.argb(150, 0, 0, 0));
        metaPaint.setTextSize(26 * s);
        clockPaint.setTextSize(40 * s);
        statusDim.setTextSize(26 * s);
        // A faint shadow keeps the text readable on a bright picture (the top of each picture is also darkened).
        clockPaint.setShadowLayer(8 * s, 0, 1 * s, Color.argb(70, 0, 0, 0));
        statusDim.setShadowLayer(8 * s, 0, 1 * s, Color.argb(70, 0, 0, 0));
        namePaint.setTextSize(24 * s);
        menuText.setTextSize(26 * s);
        pillText.setTextSize(26 * s);
        // The glare: a soft light from above, moved over the focused tile by translating the canvas (no per-frame
        // shader changes).
        glare.setShader(new RadialGradient(0, 0, tileW * 0.8f, Color.argb(115, 255, 255, 255), Color.TRANSPARENT,
                Shader.TileMode.CLAMP));
        // The sheen: a slanted band of light, centred on 0, moved across the tile by translating the canvas.
        float band = tileW * 0.28f;
        sheen.setShader(new LinearGradient(-band, -band * 0.6f, band, band * 0.6f,
                new int[] {Color.TRANSPARENT, Color.argb(105, 255, 255, 255), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
        rim.setStrokeWidth(2.5f * s);
        rebuildStatus();
        shadowPad = 36 * s;
        shadow = makeShadow(tileW, tileH);
        retarget(true);
    }

    /** A soft shadow under a tile, blurred once here instead of every frame. */
    private Bitmap makeShadow(float w, float h) {
        Bitmap b = Bitmap.createBitmap(Math.round(w + 2 * shadowPad), Math.round(h + 2 * shadowPad), Bitmap.Config.ALPHA_8);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.argb(200, 0, 0, 0));
        p.setMaskFilter(new BlurMaskFilter(20 * s, BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(new RectF(shadowPad, shadowPad, shadowPad + w, shadowPad + h), radius, radius, p);
        return b;
    }

    private float tileX(int i) { return margin + (i % COLUMNS) * stepX; }
    private float tileY(int i) { return row1Top + (i / COLUMNS) * stepY; }

    /**
     * Row 1 shows the shelf; lower rows scroll up to a fixed place and the shelf turns into a blurred backdrop; in the
     * shelf, the grid slides down so the artwork has the screen, with the first row peeking at the bottom.
     */
    private void retarget(boolean snap) {
        boolean top = focus.zone == Focus.TOP;
        int row = top ? 0 : focus.index / COLUMNS;
        float ty = top ? -SHELF_DROP * s : row == 0 ? -ROW1_DROP * s : tileY(focus.index) - 380 * s;
        float shown = row == 0 ? 1 : 0;
        float shelfFocus = top ? 1 : 0;
        // In the shelf the artwork keeps the drift of the tile it came from.
        float drift = ShelfMath.parallax((top ? shelfTile : focus.index) % COLUMNS, COLUMNS);
        if (snap) {
            parallax.snap(drift);
            scrollY.snap(ty);
            shelfShown.snap(shown);
            inShelf.snap(shelfFocus);
        } else {
            parallax.target = drift;
            scrollY.target = ty;
            shelfShown.target = shown;
            inShelf.target = shelfFocus;
        }
    }

    // MARK: - Drawing

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 1 / 60f : Math.min((now - lastFrame) / 1000f, 1 / 20f);
        lastFrame = now;
        boolean springs = lift.step(dt) | prevLift.step(dt) | scrollY.step(dt) | shelfShown.step(dt)
                | tiltX.step(dt) | tiltY.step(dt) | bumpX.step(dt) | bumpY.step(dt) | inShelf.step(dt)
                | parallax.step(dt) | entry.step(dt);
        // Back from an app: everything starts zoomed into the focused tile and settles out of it.
        float e = Math.max(0, Math.min(1, entry.value));
        boolean zooming = e < 0.999f;
        if (zooming) {
            c.drawColor(Color.BLACK);
            float z = 1 + 0.5f * (1 - e) * (1 - e) + 0.15f * (1 - e);
            float px = tileX(entryTile) + tileW / 2, py = tileY(entryTile) + tileH / 2 - scrollY.value;
            c.save();
            c.scale(z, z, px, py);
        }

        float shown = Math.max(0, Math.min(1, shelfShown.value));
        long since = picture == null ? 0 : now - pictureAt;
        float fade = picture == null ? 0 : ShelfMath.fade(since);
        // The window has no background: paint black only when the shelf picture doesn't already cover every pixel.
        if (picture == null || shown < 0.999f || fade < 1) c.drawColor(Color.BLACK);
        // Below row 1: the artwork as a dark, soft backdrop.
        if (picture != null && shown < 1) {
            blurPaint.setAlpha(Math.round(255 * (1 - shown)));
            r.set(0, 0, width, height);
            c.drawBitmap(picture.blur, null, r, blurPaint);
        }
        if (shown > 0) drawShelf(c, now, shown, fade);
        if (picture != null && shown > 0.01f) drawShelfText(c, shown, fade);
        drawStatus(c, shown);

        float sy = scrollY.value;
        c.save();
        c.translate(0, -sy);
        boolean top = focus.zone == Focus.TOP;
        int focusedRow = top ? 0 : focus.index / COLUMNS;
        for (int i = 0; i < model.grid.size(); i++) {
            if ((!top && i == focus.index) || (i == prevIndex && !prevLift.settled())) continue;
            float y = tileY(i);
            if (y - sy > height || y + tileH - sy < 0) continue;
            float a = i < COLUMNS ? 1 : 1 - shown;
            if (a > 0.01f) drawTile(c, i, 0, i / COLUMNS != focusedRow, false, a);
        }
        if (prevIndex >= 0 && prevIndex < model.grid.size() && !prevLift.settled()) {
            drawTile(c, prevIndex, prevLift.value, false, false, prevIndex < COLUMNS ? 1 : 1 - shown);
        }
        if (!top && focus.index < model.grid.size()) {
            drawTile(c, focus.index, lift.value, false, true, 1);
            drawName(c, now);
        }
        if (menuOpen) drawMenu(c);
        c.restore();
        if (moving) drawMoveHint(c, now);
        if (zooming) {
            c.restore();
            fill.setColor(Color.BLACK);
            fill.setAlpha(Math.round(200 * (1 - e) * (1 - e)));
            c.drawRect(0, 0, width, height, fill);
            fill.setAlpha(255);
        }

        boolean animating = springs || moving || fade < 1 || since < ShelfMath.KEN_BURNS_MS
                || now - focusedAt < Math.max(NAME_MS, ShelfMath.SHEEN_MS);
        if (animating && isShown()) postInvalidateOnAnimation();
        else lastFrame = 0;
        if (fade >= 1) previous = null;
    }

    /** The artwork, edge to edge, slowly zooming out (Ken Burns); browsing slides it in from the side it came from. */
    private void drawShelf(Canvas c, long now, float shown, float fade) {
        // Each picture keeps its own zoom: the outgoing one goes on settling as the new one fades in over it.
        float drift = parallax.value * s;
        if (previous != null && fade < 1) drawArt(c, previous, ShelfMath.zoom(now - previousAt), shown, drift);
        if (picture != null) {
            float ease = 1 - (1 - fade) * (1 - fade);
            // In the shelf, the edge bump moves the artwork itself.
            float slide = (pictureSlides ? picture.step * 90 * s * (1 - ease) : 0) + (focus.zone == Focus.TOP ? bumpX.value * s : 0);
            drawArt(c, picture, ShelfMath.zoom(now - pictureAt), shown * fade, slide + drift);
        }
    }

    private void drawArt(Canvas c, Shelf.Picture p, float zoom, float alpha, float dx) {
        bitmapPaint.setAlpha(Math.round(255 * alpha));
        // Cover the screen at 16:9, anchored at the top centre.
        float w = width * zoom, h = w * p.image.getHeight() / (float) p.image.getWidth();
        float x = (width - w) / 2 + dx;
        r.set(x, 0, x + w, h);
        c.drawBitmap(p.image, null, r, bitmapPaint);
        bitmapPaint.setAlpha(255);
    }

    /** Title and its line; in the shelf, also the focused "Open …" button and page dots for the titles. */
    private void drawShelfText(Canvas c, float shown, float fade) {
        float a = shown * fade, sel = Math.max(0, Math.min(1, inShelf.value));
        // In the shelf the text rises a little, making room for the button; a new title glides up as it fades in.
        float lift = 70 * s * sel + 22 * s * (1 - fade) * (1 - fade);
        titlePaint.setAlpha(Math.round(255 * a));
        metaPaint.setAlpha(Math.round(190 * a));
        c.drawText(picture.title, margin, TEXT_Y * s - lift, titlePaint);
        if (!picture.meta.isEmpty()) c.drawText(picture.meta, margin, (TEXT_Y + 46) * s - lift, metaPaint);
        if (sel <= 0.01f || openLabel.isEmpty()) return;
        float pw = pillText.measureText(openLabel) + 64 * s, ph = 60 * s, px = margin, py = (TEXT_Y + 102) * s - lift;
        pill.set(px, py, px + pw, py + ph);
        fill.setColor(Color.WHITE);
        fill.setAlpha(Math.round(255 * sel * shown));
        c.drawRoundRect(pill, ph / 2, ph / 2, fill);
        pillText.setColor(Color.BLACK);
        pillText.setAlpha(Math.round(255 * sel * shown));
        c.drawText(openLabel, pill.centerX(), pill.centerY() + pillText.getTextSize() / 3, pillText);
        if (picture.count > 1) {
            float dot = 5 * s, gap = 18 * s, dx = margin + dot + 14 * s, dy = pill.bottom + 40 * s;
            glassRect.set(margin, dy - 14 * s, dx + (picture.count - 1) * gap + dot + 14 * s, dy + 14 * s);
            glass(c, glassRect, 14 * s, 0, sel * shown);
            for (int i = 0; i < picture.count; i++) {
                fill.setColor(Color.WHITE);
                fill.setAlpha(Math.round((i == picture.index ? 235 : 90) * sel * shown));
                c.drawCircle(dx + i * gap, dy, i == picture.index ? dot * 1.25f : dot, fill);
            }
        }
        fill.setAlpha(255);
    }

    private static Bitmap tileAt(Bitmap[] tiles, int i) {
        return i < tiles.length ? tiles[i] : null;
    }

    /**
     * One tile; `amount` (0..1) lifts it (bigger, raised, deeper shadow). The focused one also tilts and bumps with the
     * springs, its shadow shifts against the tilt (depth), and a glare moves with the tilt. `alpha` fades a hidden row.
     */
    private void drawTile(Canvas c, int i, float amount, boolean dim, boolean focused, float alpha) {
        float x = tileX(i), y = tileY(i);
        float grow = 1 + 0.17f * amount, lifted = -12 * s * amount;
        float bx = focused ? bumpX.value * s : 0, by = focused ? bumpY.value * s : 0;
        float cx = x + tileW / 2 + bx, cy = y + tileH / 2 + lifted + by, hw = tileW * grow / 2, hh = tileH * grow / 2;
        float ty = focused ? tiltY.value : 0, tx = focused ? tiltX.value : 0;
        c.save();
        if (focused && moving) {
            // The jiggle (Apple TV's): a quick, small wobble in place while the tile is being moved.
            long t = SystemClock.uptimeMillis() - moveStartedAt;
            c.rotate(1.8f * (float) Math.sin(t * 0.03), cx, cy);
            c.translate(0, 1.5f * s * (float) Math.sin(t * 0.045 + 1));
        }
        if (focused && (Math.abs(ty) > 0.01f || Math.abs(tx) > 0.01f)) {
            camera.save();
            camera.rotateY(ty);
            camera.rotateX(tx);
            camera.getMatrix(matrix);
            camera.restore();
            matrix.preTranslate(-cx, -cy);
            matrix.postTranslate(cx, cy);
            c.concat(matrix);
        }
        if (amount > 0.01f) {
            bitmapPaint.setAlpha(Math.round(255 * Math.min(1, amount)));
            float pad = shadowPad * grow, sx = -ty * 2 * s, sdy = tx * 2 * s;
            r.set(cx - hw - pad + sx, cy - hh - pad + 22 * s * amount + sdy, cx + hw + pad + sx, cy + hh + pad + 22 * s * amount + sdy);
            c.drawBitmap(shadow, null, r, bitmapPaint);
            bitmapPaint.setAlpha(255);
        }
        r.set(cx - hw, cy - hh, cx + hw, cy + hh);
        Bitmap b = tileAt(model.tiles, i);
        if (b != null) {
            Paint p = dim ? dimPaint : bitmapPaint;
            p.setAlpha(Math.round(255 * alpha));
            c.drawBitmap(b, null, r, p);
            p.setAlpha(255);
        } else {
            fill.setColor(Color.rgb(0x1C, 0x1C, 0x1E));
            c.drawRoundRect(r, radius * grow, radius * grow, fill);
            String label = model.labels.get(model.grid.get(i));
            if (label != null) {
                namePaint.setAlpha(220);
                c.drawText(label, cx, cy + namePaint.getTextSize() / 3, namePaint);
                namePaint.setAlpha(255);
            }
        }
        if (focused && amount > 0.01f) {
            float a = Math.min(1, amount);
            // The glass edge catches the light.
            rim.setAlpha(Math.round(120 * a));
            float in = rim.getStrokeWidth() / 2;
            c.drawRoundRect(r.left + in, r.top + in, r.right - in, r.bottom - in, radius * grow - in, radius * grow - in, rim);
            // Light from above-left; it slides across the glass as the tile tilts.
            float gx = r.left + r.width() * 0.3f + ty * r.width() * 0.08f, gy = r.top - r.height() * 0.2f - tx * r.height() * 0.08f;
            glare.setAlpha(Math.round(255 * a));
            clip.reset();
            clip.addRoundRect(r, radius * grow, radius * grow, Path.Direction.CW);
            c.clipPath(clip);
            c.translate(gx, gy);
            c.drawRect(r.left - gx, r.top - gy, r.right - gx, r.bottom - gy, glare);
            c.translate(-gx, -gy);
            // A band of light sweeps across once as the focus arrives.
            float at = moving ? Float.NaN : ShelfMath.sheen(SystemClock.uptimeMillis() - focusedAt);
            if (!Float.isNaN(at)) {
                float sx = r.left + r.width() * at, sy = r.centerY();
                c.translate(sx, sy);
                c.drawRect(r.left - sx, r.top - sy, r.right - sx, r.bottom - sy, sheen);
            }
        }
        c.restore();
    }

    /** The focused app's name under its tile, fading in. */
    private void drawName(Canvas c, long now) {
        String pkg = gridPkg();
        if (pkg == null) return;
        float a = Math.min(1, (now - focusedAt) / (float) NAME_MS) * Math.min(1, lift.value);
        if (a <= 0) return;
        namePaint.setAlpha(Math.round(255 * a));
        c.drawText(labelOf(pkg), tileX(focus.index) + tileW / 2 + bumpX.value * s, tileY(focus.index) + tileH * 1.085f + 24 * s, namePaint);   // just under the lifted tile
        namePaint.setAlpha(255);
    }

    private void drawMenu(Canvas c) {
        float w = 320 * s, row = 62 * s;
        float x = tileX(focus.index) + tileW * 1.1f + 28 * s, y = tileY(focus.index) - 20 * s;
        if (x + w > width - 24 * s) x = tileX(focus.index) - tileW * 0.1f - 28 * s - w;
        drawList(c, x, y, w, row, menuItems, null, menuIndex);
    }

    /** Menus sit on frosted glass; they're drawn inside the grid's scroll, so the glass moves with it. */
    private void panel(Canvas c, float x, float y, float w, float h) {
        glassRect.set(x, y, x + w, y + h);
        glass(c, glassRect, 24 * s, scrollY.value, 1);
    }

    /**
     * Frosted glass in `rect`: the artwork's blurred copy as it lies on the screen (the canvas is scrolled down by
     * `dy`), a milky tint and a bright edge. Without artwork, a dark panel. Allocates nothing.
     */
    private void glass(Canvas c, RectF rect, float radius, float dy, float alpha) {
        int a = Math.round(255 * Math.max(0, Math.min(1, alpha)));
        int tint;
        if (glassShader != null) {
            glassMatrix.setScale(width / (float) picture.blur.getWidth(), height / (float) picture.blur.getHeight());
            glassMatrix.postTranslate(0, dy);
            glassShader.setLocalMatrix(glassMatrix);
            glassPaint.setAlpha(a);
            c.drawRoundRect(rect, radius, radius, glassPaint);
            tint = Color.argb(Math.round(30 * a / 255f), 255, 255, 255);
        } else {
            tint = Color.argb(Math.round(235 * a / 255f), 0x1C, 0x1C, 0x1E);
        }
        fill.setColor(tint);
        c.drawRoundRect(rect, radius, radius, fill);
        float sw = rim.getStrokeWidth(), in = 0.75f * s;
        rim.setStrokeWidth(2 * in);
        rim.setAlpha(Math.round(55 * a / 255f));
        c.drawRoundRect(rect.left + in, rect.top + in, rect.right - in, rect.bottom - in, radius - in, radius - in, rim);
        rim.setStrokeWidth(sw);
    }

    /** The status along the top; `shown` fades it out with the artwork when the grid scrolls up. */
    private void drawStatus(Canvas c, float shown) {
        if (statusLeft == null || shown <= 0.01f) return;
        float pad = STATUS_PAD * s, top = STATUS_TOP * s - pad;
        statusPaint.setAlpha(Math.round(255 * shown));
        c.drawBitmap(statusLeft, margin - pad, top, statusPaint);
        c.drawBitmap(statusRight, width - margin + pad - statusRight.getWidth(), top, statusPaint);
    }

    /** A dark panel with rows; `items` or `list` gives the text. */
    private void drawList(Canvas c, float x, float y, float w, float row, String[] items, List<String> list, int selected) {
        int n = items != null ? items.length : list.size();
        panel(c, x, y, w, n * row + 16 * s);
        for (int i = 0; i < n; i++) {
            float top = y + 8 * s + i * row;
            if (i == selected) {
                fill.setColor(Color.WHITE);
                r.set(x + 8 * s, top, x + w - 8 * s, top + row);
                c.drawRoundRect(r, 16 * s, 16 * s, fill);
            }
            menuText.setColor(i == selected ? Color.BLACK : Color.WHITE);
            c.drawText(items != null ? items[i] : list.get(i), x + 26 * s, top + row / 2 + menuText.getTextSize() / 3, menuText);
        }
        menuText.setColor(Color.WHITE);
    }

    private void animateNow() {
        if (lastFrame == 0) lastFrame = SystemClock.uptimeMillis() - 16;
        invalidate();
    }

    // MARK: - Keys

    /** The app of the focused grid tile, or null (in the shelf, or no tiles). */
    private String gridPkg() {
        return focus.zone == Focus.GRID && focus.index < model.grid.size() ? model.grid.get(focus.index) : null;
    }

    /** The app the shelf is about: the focused tile's, or in the shelf the tile it came from. */
    private String tilePkg() {
        int i = focus.zone == Focus.GRID ? focus.index : shelfTile;
        return i < model.grid.size() ? model.grid.get(i) : null;
    }

    boolean onKey(KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        int dir = code == KeyEvent.KEYCODE_DPAD_UP ? Focus.UP : code == KeyEvent.KEYCODE_DPAD_DOWN ? Focus.DOWN
                : code == KeyEvent.KEYCODE_DPAD_LEFT ? Focus.LEFT : code == KeyEvent.KEYCODE_DPAD_RIGHT ? Focus.RIGHT : -1;

        if (code == KeyEvent.KEYCODE_BACK) {
            if (press.back(down, e.isCanceled())) back();
            return true;
        }
        if (ok) {
            String pkg = gridPkg();
            boolean canMenu = pkg != null && !pkg.startsWith("#");
            switch (press.ok(down, e.getRepeatCount(), e.isCanceled(), menuOpen, canMenu)) {
                case Press.OPEN_MENU:
                    // Holding OK on an app you can arrange starts the jiggle at once (Apple TV); holding it again,
                    // or on a first-row app (those order themselves by use), shows the menu.
                    if (moving) {
                        dropMove();
                    } else if (focus.index >= model.recent && Ordering.arranged(model.grid, model.recent).contains(pkg)) {
                        playSoundEffect(SoundEffectConstants.CLICK);
                        startMove();
                        break;
                    }
                    menuPkg = pkg;
                    menuItems = Menus.forApp(Safety.PKG.equals(pkg), model.removable.contains(pkg), false);
                    menuIndex = 0;
                    menuOpen = true;
                    invalidate();
                    break;
                case Press.CHOOSE:
                    playSoundEffect(SoundEffectConstants.CLICK);
                    chooseMenu();
                    break;
                case Press.ACTIVATE:
                    playSoundEffect(SoundEffectConstants.CLICK);
                    if (moving) dropMove(); else activate();
                    break;
                default:
                    break;
            }
            return true;
        }
        if (menuOpen) {
            if (down && (dir == Focus.UP || dir == Focus.DOWN)) {
                int was = menuIndex;
                menuIndex = Math.max(0, Math.min(menuItems.length - 1, menuIndex + (dir == Focus.UP ? -1 : 1)));
                if (menuIndex != was) playSoundEffect(sound(dir));
                invalidate();
            }
            return dir >= 0;
        }
        if (dir >= 0) {
            if (!down) return true;
            // Holding a direction: drop repeats while the page is still far behind, so nothing queues up.
            if (e.getRepeatCount() > 0 && Math.abs(scrollY.value - scrollY.target) > stepY) return true;
            if (moving) {
                moveBy(dir);
                return true;
            }
            if (focus.zone == Focus.TOP && (dir == Focus.LEFT || dir == Focus.RIGHT)) {
                browseShelf(dir);
                return true;
            }
            int oldZone = focus.zone, old = focus.index;
            String from = gridPkg();
            if (dir == Focus.UP && focus.zone == Focus.GRID && old < COLUMNS && (from == null || from.startsWith("#"))) {
                edgeBump(dir);   // Settings and Add apps have no shelf to go into
                return true;
            }
            if (focus.move(dir)) {
                playSoundEffect(sound(dir));
                if (focus.zone == Focus.TOP) {
                    shelfTile = old;
                    shelfPkg = from;
                } else {
                    shelfPkg = null;
                }
                focusMoved(oldZone == Focus.GRID ? old : -1, dir);
            } else if (e.getRepeatCount() == 0) {
                edgeBump(dir);
            }
            return true;
        }
        return false;
    }

    private static int sound(int dir) {
        switch (dir) {
            case Focus.UP: return SoundEffectConstants.NAVIGATION_UP;
            case Focus.DOWN: return SoundEffectConstants.NAVIGATION_DOWN;
            case Focus.LEFT: return SoundEffectConstants.NAVIGATION_LEFT;
            default: return SoundEffectConstants.NAVIGATION_RIGHT;
        }
    }

    /** The new tile leans toward the press and springs back; the old one settles down. */
    private void focusMoved(int old, int dir) {
        prevIndex = old;
        prevLift.snap(old >= 0 ? lift.value : 0);
        prevLift.target = 0;
        lift.snap(0);
        lift.target = 1;
        tiltY.snap(0);
        tiltX.snap(0);
        kickTilt(dir, 1);
        focusedAt = SystemClock.uptimeMillis();
        retarget(false);
        if (focus.zone == Focus.GRID) askShelf();
        else removeCallbacks(rotate);
        animateNow();
    }

    /** Nothing further that way: the tile nudges toward the edge and bounces back. */
    private void edgeBump(int dir) {
        if (focus.zone != Focus.GRID) return;
        // A held arrow keeps bumping; start each one from rest so they don't add up.
        bumpX.snap(0);
        bumpY.snap(0);
        float k = BUMP_KICK;
        if (dir == Focus.LEFT) bumpX.kick(-k);
        else if (dir == Focus.RIGHT) bumpX.kick(k);
        else if (dir == Focus.DOWN) bumpY.kick(k);
        else bumpY.kick(-k);
        kickTilt(dir, 0.6f);
        animateNow();
    }

    private void kickTilt(int dir, float strength) {
        float k = TILT_KICK * strength;
        if (dir == Focus.LEFT) tiltY.kick(-k);
        else if (dir == Focus.RIGHT) tiltY.kick(k);
        else if (dir == Focus.UP) tiltX.kick(k * 0.6f);
        else tiltX.kick(-k * 0.6f);
    }

    /** Left/Right in the shelf: the app's previous or next title, sliding in; a single picture just bumps. */
    private void browseShelf(int dir) {
        if (shelf == null || picture == null || picture.count < 2) {
            edgeShelf(dir);
            return;
        }
        slideNext = true;
        playSoundEffect(sound(dir));
        if (dir == Focus.LEFT) shelf.previous(); else shelf.next();
    }

    private void edgeShelf(int dir) {
        bumpX.snap(0);
        bumpX.kick(dir == Focus.LEFT ? -BUMP_KICK : BUMP_KICK);
        animateNow();
    }

    private void back() {
        if (menuOpen) {
            menuOpen = false;
        } else if (focus.zone == Focus.TOP) {
            int oldZone = focus.zone;
            focus.move(Focus.DOWN);
            playSoundEffect(SoundEffectConstants.NAVIGATION_DOWN);
            focusMoved(oldZone == Focus.GRID ? 0 : -1, Focus.DOWN);
        } else if (moving) {
            dropMove();
        } else {
            // Apple TV's Back: from a lower row, glide up to the first row (same column); from there, the first app.
            int old = focus.index;
            if (!focus.toTop()) focus.home();
            if (old != focus.index) {
                playSoundEffect(SoundEffectConstants.NAVIGATION_UP);
                focusMoved(old, Focus.UP);
            }
        }
        invalidate();
    }

    private void activate() {
        if (focus.zone == Focus.TOP) {
            String pkg = tilePkg();
            if (pkg == null || pkg.startsWith("#")) return;
            host.openApp(pkg, Math.round(pill.left), Math.round(pill.top), Math.round(pill.width()), Math.round(pill.height()));
            return;
        }
        String pkg = gridPkg();
        if (pkg == null) return;
        if (pkg.equals(Ordering.SETTINGS_TILE)) host.openAndroidSettings();
        else if (pkg.equals(Ordering.ADD_TILE)) host.openAddApps();
        else if (pkg.equals(Ordering.TOP_TILE)) {
            int old = focus.index;
            focus.home();
            if (old != focus.index) focusMoved(old, Focus.UP);
        }
        else {
            // The app grows out of its tile (as drawn now, lifted and scrolled).
            float grow = 1 + 0.17f * Math.min(1, lift.value);
            float cx = tileX(focus.index) + tileW / 2, cy = tileY(focus.index) + tileH / 2 - 12 * s - scrollY.value;
            host.openApp(pkg, Math.round(cx - tileW * grow / 2), Math.round(cy - tileH * grow / 2),
                    Math.round(tileW * grow), Math.round(tileH * grow));
        }
    }

    private void chooseMenu() {
        String pkg = menuPkg;
        String item = menuItems[menuIndex];
        menuOpen = false;
        invalidate();
        if (pkg == null || !pkg.equals(gridPkg())) return;
        switch (item) {
            case Menus.MOVE: startMove(); break;
            case Menus.HIDE: host.hide(pkg); break;
            case Menus.UNINSTALL: host.uninstall(pkg); break;
            case Menus.INFO: host.appInfo(pkg); break;
            default: break;
        }
    }

    // MARK: - Moving an app

    /** Home is back after an app: zoom out of the focused tile. */
    void zoomIn() {
        entryTile = focus.zone == Focus.GRID ? focus.index : shelfTile;
        entry.snap(0);
        entry.target = 1;
        animateNow();
    }

    /** While moving: a glass pill low in the middle saying what the keys do. */
    private void drawMoveHint(Canvas c, long now) {
        float a = Math.min(1, (now - moveStartedAt) / 300f);
        float tw = pillText.measureText(MOVE_HINT), ph = 60 * s, pw = tw + 64 * s;
        glassRect.set((width - pw) / 2, height - 60 * s - ph, (width + pw) / 2, height - 60 * s);
        glass(c, glassRect, ph / 2, 0, a);
        pillText.setColor(Color.WHITE);
        pillText.setAlpha(Math.round(235 * a));
        c.drawText(MOVE_HINT, glassRect.centerX(), glassRect.centerY() + pillText.getTextSize() / 3, pillText);
        pillText.setAlpha(255);
    }

    private void startMove() {
        arranged = Ordering.arranged(model.grid, model.recent);
        moveAt = arranged.indexOf(gridPkg());
        if (moveAt < 0) return;
        moving = true;
        moveStartedAt = SystemClock.uptimeMillis();
        animateNow();
    }

    /** The tile moves one place (Left/Right) or one row (Up/Down) among the arranged apps; the others make room. */
    private void moveBy(int dir) {
        int step = dir == Focus.LEFT ? -1 : dir == Focus.RIGHT ? 1 : dir == Focus.UP ? -COLUMNS : COLUMNS;
        int to = moveAt + step;
        if (to < 0 || to >= arranged.size()) {
            edgeBump(dir);
            return;
        }
        String pkg = arranged.get(moveAt);
        arranged = Ordering.moveTo(arranged, pkg, to);
        moveAt = to;
        // The screen shows the new order at once (built here, on a key press, never while drawing).
        Model m = new Model();
        m.labels = model.labels;
        m.recent = model.recent;
        m.removable = model.removable;
        Map<String, Bitmap> tiles = new HashMap<>();
        for (int i = 0; i < model.grid.size() && i < model.tiles.length; i++) tiles.put(model.grid.get(i), model.tiles[i]);
        for (int i = 0; i < model.recent && i < model.grid.size(); i++) m.grid.add(model.grid.get(i));
        m.grid.addAll(arranged);
        m.grid.add(Ordering.SETTINGS_TILE);
        m.grid.add(Ordering.ADD_TILE);
        m.grid.add(Ordering.TOP_TILE);
        m.tiles = new Bitmap[m.grid.size()];
        for (int i = 0; i < m.grid.size(); i++) m.tiles[i] = tiles.get(m.grid.get(i));
        int old = focus.index;
        model = m;
        focus.index = model.recent + moveAt;
        playSoundEffect(sound(dir));
        prevIndex = -1;
        tiltX.snap(0);
        tiltY.snap(0);
        kickTilt(dir, 1);
        retarget(false);
        if (old != focus.index) animateNow();
    }

    /** Sets the moved app down and keeps the new order. */
    private void dropMove() {
        moving = false;
        host.reorder(new ArrayList<>(arranged));
        animateNow();
    }
}
