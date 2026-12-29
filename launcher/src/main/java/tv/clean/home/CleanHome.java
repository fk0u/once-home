package tv.clean.home;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.I18n;

/**
 * Clean: the wallpaper, a large clock in the middle and one dock of app icons. Everything else is one step away: Control
 * Center behind the single button at the top right, ONCE's settings and the App library at the end of the dock, and, when
 * Game Day is on, one line with the next match above it.
 *
 * Every size is in "u", one 960th of the screen width, so the proportions are the same on every screen. Focus is our own
 * model, like the rest of Home: the remote's keys come here from Home while this look is on and no sheet, profile picker
 * or ONCE Live screen is open.
 */
class CleanHome extends FrameLayout {
    static final int MAX = 10; // apps in the dock; the App library has them all
    float grow() { return own != null ? own.getFocusScale() : 1.2f; } // of the focused icon

    final Home h;
    final float u;
    final int W, H;
    final String lang;

    TextView greet, clock, ampm, date, stats;
    LinearLayout pills, mid, clockRow;
    final List<TextView> pillViews = new ArrayList<>();
    final List<Runnable> pillActions = new ArrayList<>();
    View ambient;
    LinearLayout sportPanel; TextView sportHead, sportSub;
    // dock
    FrameLayout dock; View band; Glass glass; TextView label; // the focused app's name, over its icon
    final List<App> apps = new ArrayList<>();
    final List<FrameLayout> cards = new ArrayList<>();
    float tile, dockTop;
    // focus: TOP = the buttons at the top right, GRID = the dock
    static final int TOP = 0, GRID = 1;
    int area = GRID, index = 0, pillIndex = 0;
    boolean longFired, okDown; // okDown: this OK was pressed here, not in a sheet that closed under it
    Library library;

    /** One place in the dock: an app, or (a == null) ONCE's settings or the App library. */
    static final class App { Home.App a; int color; String name; int icon; Runnable act; }

    CleanHome(Home h) {
        super(h);
        this.h = h;
        W = h.W; H = h.H;
        u = W / 960f;
        lang = TvViewer.get(h).getLanguage();
        setClipChildren(false);
        boolean dot = this instanceof NothingHome;
        variant = tv.clean.home.theme.Variant.of(h, dot ? "nothing" : "minimal");
        light = "light".equals(variant) && !dot; own = Skin.on(h);
        plain = dot || Cfg.cleanWall(h) && !"kids".equals(variant);
        wall = plain && !light && !dot;
        if (!wall) setBackgroundColor(dot ? own.getBase().get(0) : light ? 0xFFF3F2EF : "kids".equals(variant) ? 0xFF0D1A2E : Color.BLACK); // Light: paper white; Kids: night blue
        ambient = new View(h);
        ambient.setAlpha(0f);
        if (wall) { // an even, light shade: enough for the clock and the dock on a bright picture
            ambient.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x66000000, 0x26000000, 0x1A000000, 0x73000000})); ambient.setAlpha(1f);
        }
        addView(ambient, new LayoutParams(-1, -1));
        buildClock();
        buildTop();
        buildSports();
        buildDock();
        refresh();
    }

    // ------------------------------------------------------------------ building

    float px(float v) { return v * u; }

    /** The Figma variation: "default", "gameoff" (no Game Day), "light" (paper white) or "kids". */
    String variant = "default";
    boolean light;
    tech.kousozo.tahoetv.core.MyTheme own; // the viewer's own theme, or null
    /** Nothing changes behind the dock when the focus moves: no glow in the app's colour.
     *  wall: over the wallpaper; the paper-white variation keeps its own paper. */
    boolean plain, wall;

    int ink(int color) { return own != null && (color & 0xFFFFFF) == 0xFFFFFF ? (color & 0xFF000000) | (own.getText() & 0xFFFFFF) : light && (color & 0xFFFFFF) == 0xFFFFFF ? (color & 0xFF000000) | 0x15171C : color; }

    TextView text(float sp, int wght, int color, float spacing) {
        TextView t = new TextView(h);
        t.setTypeface(Ui.face(h, sp * 2, wght));
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * u * Ui.textScale(h));
        t.setTextColor(ink(color));
        t.setLetterSpacing(spacing);
        if (wall) t.setShadowLayer(px(4), 0, 0, 0x73000000); // readable on a bright wallpaper
        return t;
    }
    // ------------------------------------------------------------------ the clock

    void buildClock() {
        mid = new LinearLayout(h); mid.setOrientation(LinearLayout.VERTICAL); mid.setGravity(Gravity.CENTER_HORIZONTAL); mid.setClipChildren(false);
        greet = text(16, 500, 0xE6FFFFFF, 0.01f); greet.setSingleLine(true); greet.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(greet, new LinearLayout.LayoutParams(-2, -2));
        clockRow = new LinearLayout(h); clockRow.setBaselineAligned(true); clockRow.setClipChildren(false);
        clock = text(132 * Acct.clockScale(h), 300, 0xFFFFFFFF, -0.05f); clock.setIncludeFontPadding(false); clock.setFontFeatureSettings("tnum"); clock.setMaxLines(1);
        clockRow.addView(clock);
        ampm = text(18, 500, 0xB3FFFFFF, 0.04f); ampm.setAllCaps(true);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2); al.leftMargin = (int) px(10); clockRow.addView(ampm, al);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2); rl.topMargin = (int) px(2); mid.addView(clockRow, rl);
        date = text(16, 500, 0xE6FFFFFF, 0.01f); date.setSingleLine(true); date.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2); dl.topMargin = (int) px(4); mid.addView(date, dl);
        stats = text(14, 500, 0xB3FFFFFF, 0.01f); stats.setSingleLine(true); stats.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.topMargin = (int) px(6); mid.addView(stats, sl);
        LayoutParams lp = new LayoutParams((int) (W - px(260)), -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); lp.topMargin = (int) px(34); // clear of the buttons at the right
        addView(mid, lp);
    }

    /** The time fades from solid at the top to see-through at the bottom: the wallpaper shows in it. */
    private void shadeClock() {
        float s = clock.getTextSize(); int c = clock.getCurrentTextColor();
        clock.getPaint().setShader(light ? null : new LinearGradient(0, s * 0.2f, 0, s, c, Ui.a(0x8C, c), Shader.TileMode.CLAMP));
        clock.invalidate();
    }

    // ------------------------------------------------------------------ top right

    void buildTop() {
        pills = new LinearLayout(h); pills.setClipChildren(false); pills.setClipToPadding(false);
        LayoutParams lp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT); lp.topMargin = (int) px(28); lp.rightMargin = (int) px(40);
        addView(pills, lp);
        buildPills();
    }

    /** Control Center; the profile photo only where there is someone to switch to; an update when one is waiting. */
    void buildPills() {
        pills.removeAllViews(); pillViews.clear(); pillActions.clear();
        if (!h.kids() && h.updateAvailable()) pill(R.drawable.ic_download, () -> h.openSheet(new About(h))).setContentDescription(I18n.get(lang, "tv.home_chip_update"));
        if (Lock.Profiles.enabled(h).length > 1 || h.kids() || h.guest()) avatarPill();
        pill(R.drawable.ic_toggles, h::openControl).setContentDescription(I18n.get(lang, "tv.control_center"));
        pillIndex = Math.min(pillIndex, pillViews.size() - 1);
        for (TextView t : pillViews) stylePill(t, false);
    }

    TextView pill(int icon, Runnable action) {
        TextView t = text(15, 500, 0xFFFFFFFF, 0f);
        if (icon != 0) {
            Drawable d = h.getDrawable(icon).mutate(); int s = (int) px(19); d.setBounds(0, 0, s, s);
            t.setCompoundDrawablesRelative(d, null, null, null);
        }
        t.setPadding((int) px(10.5f), 0, 0, 0); t.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) px(40), (int) px(40));
        if (pills.getChildCount() > 0) lp.leftMargin = (int) px(10);
        FrameLayout wrap = new FrameLayout(h); wrap.setClipChildren(false); wrap.addView(t, new FrameLayout.LayoutParams(-1, -1));
        pills.addView(wrap, lp);
        pillViews.add(t); pillActions.add(action);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    ImageView avatar;
    void avatarPill() {
        TextView t = pill(0, h::showProfiles); // a button for focus; the photo sits on it
        t.setContentDescription(I18n.get(lang, "tv.cc_switch_profile"));
        avatar = Avatar.view(h, (int) (34 * u / h.getResources().getDisplayMetrics().density), !h.guest() && !h.kids());
        ((FrameLayout) t.getParent()).addView(avatar, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    }

    /** A round frosted button, solid when focused. */
    void stylePill(TextView t, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        int c = own != null ? (focused ? own.getButtonInk() : own.getText()) : light ? (focused ? 0xFFFFFFFF : 0xFF15171C) : focused ? 0xFF111111 : 0xFFFFFFFF;
        g.setColor(focused ? (own != null ? own.getButtonFill() : light ? 0xFF15171C : 0xF5FFFFFF) : light ? 0xCCFFFFFF : own != null ? Ui.a(own.getGlass() ? 0x99 : 0xFF, own.getSurface()) : 0x4D1C1C20);
        if (!focused) g.setStroke(Math.max(1, (int) px(0.75f)), light ? 0x1A000000 : 0x33FFFFFF);
        g.setCornerRadius(own != null ? Math.min(px(20), px(own.getButtonRadius() / 2f)) : px(20));
        t.setBackground(g);
        for (Drawable d : t.getCompoundDrawablesRelative()) if (d != null) d.setTint(c);
        if (avatar != null && avatar.getParent() == t.getParent() && avatar.getImageTintList() != null) avatar.setImageTintList(Ui.tint(c)); // no photo: the drawn figure follows its button
    }

    // ------------------------------------------------------------------ Game Day: one line over the dock

    void buildSports() {
        sportPanel = new LinearLayout(h); sportPanel.setGravity(Gravity.CENTER_VERTICAL); sportPanel.setVisibility(GONE);
        sportPanel.setPadding((int) px(14), (int) px(7), (int) px(18), (int) px(7));
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(18)); g.setColor(light ? 0xB3FFFFFF : 0x40101014); sportPanel.setBackground(g);
        sportPanel.addView(Ui.icon(h, R.drawable.ic_ball, 0, ink(0xE6FFFFFF)), new LinearLayout.LayoutParams((int) px(16), (int) px(16)));
        sportHead = text(14, 600, 0xFFFFFFFF, 0f); sportHead.setSingleLine(true); sportHead.setEllipsize(TextUtils.TruncateAt.END); sportHead.setMaxWidth((int) px(400));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2); hl.leftMargin = (int) px(9); sportPanel.addView(sportHead, hl);
        sportSub = text(13, 500, 0xCCFFFFFF, 0f); sportSub.setSingleLine(true); sportSub.setEllipsize(TextUtils.TruncateAt.END); sportSub.setMaxWidth((int) px(330));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.leftMargin = (int) px(10); sportPanel.addView(sportSub, sl);
        sportPanel.setOnClickListener(v -> h.openSheet(new Bola(h, false)));
        addView(sportPanel, new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    }

    // ------------------------------------------------------------------ the dock

    void buildDock() {
        dock = new FrameLayout(h); dock.setClipChildren(false);
        addView(dock, new LayoutParams(-1, -1));
        band = new View(h);
        glass = new Glass(h, u); glass.setAlpha(0f);
        label = text(14, 600, 0xFFFFFFFF, 0f); label.setSingleLine(true); label.setAlpha(0f); label.setIncludeFontPadding(false);
        dockTop = H - px(110);
    }

    App extra(String key, int icon, Runnable act) { App x = new App(); x.name = I18n.get(lang, key); x.icon = icon; x.act = act; x.color = 0xFF6E7781; return x; }

    /** Reads the places of the dock from [list]; returns the package that had the focus. */
    String read(List<Home.App> list) {
        String keep = index < apps.size() && apps.get(index).a != null ? apps.get(index).a.pkg : null;
        apps.clear();
        for (Home.App a : list) {
            if (apps.size() == most()) break;
            App x = new App(); x.a = a; x.color = vivid(a); x.name = a.module == null ? a.label : a.label + "  ·  " + I18n.get(lang, "common.install"); apps.add(x);
        }
        if (this instanceof NothingHome && MyMedia.offered(h)) apps.add(extra("media.title", R.drawable.ic_image, () -> h.openSheet(new MyMedia(h))));
        if (!h.kids()) apps.add(extra("tv.clean_settings", R.drawable.ic_settings, () -> h.openSheet(new Pengaturan(h))));
        apps.add(extra("tv.clean_library", R.drawable.ic_layout_grid, this::openLibrary));
        return keep;
    }

    /** The home apps (Home's dock list) in their saved order, then Settings and the App library. Called whenever Home reloads its apps. */
    void setApps(List<Home.App> list) {
        String keep = read(list);
        dock.removeAllViews(); cards.clear(); raised.clear();
        int n = apps.size();
        float pad = px(13), gap = px(13);
        tile = Math.min(px("kids".equals(variant) ? 78 : 60) * Math.min(1.15f, Ui.textScale(h)), (W - px(72) - 2 * pad - (n - 1) * gap) / n);
        float w = n * tile + (n - 1) * gap + 2 * pad, x0 = (W - w) / 2f, radius = own != null ? Math.min(tile / 2f, px(own.getRadius() / 2f)) : tile * 0.25f;
        dockTop = H - px(26) - tile - 2 * pad;
        GradientDrawable b = new GradientDrawable(); b.setCornerRadius(own != null ? px(own.getRadius() / 2f + 8) : radius + pad);
        b.setColor(own != null ? Ui.a(own.getGlass() ? 0x99 : 0xFF, own.getSurface()) : light ? 0xB3FFFFFF : 0x661A1A1E); b.setStroke(Math.max(1, (int) px(0.75f)), light ? 0x14000000 : 0x26FFFFFF);
        band.setBackground(b);
        put(band, x0, dockTop, w, tile + 2 * pad);
        for (int i = 0; i < n; i++) {
            App x = apps.get(i);
            FrameLayout card = new FrameLayout(h); ImageView img = new ImageView(h);
            GradientDrawable bg = new GradientDrawable(); bg.setCornerRadius(radius);
            if (x.a == null) { bg.setColor(light ? 0x1415171C : 0x2EFFFFFF); img.setImageResource(x.icon); img.setColorFilter(ink(0xFFFFFFFF)); card.addView(img, new FrameLayout.LayoutParams((int) (tile * 0.44f), (int) (tile * 0.44f), Gravity.CENTER)); }
            else {
                bg.setColor(Tile.blend(x.color | 0xFF000000, 0xFF1C1C1E, 0.4f)); // the app's own colour until its icon is drawn
                card.addView(img, new FrameLayout.LayoutParams(-1, -1)); img.setScaleType(ImageView.ScaleType.FIT_XY);
                if (x.a.module != null) card.setAlpha(0.7f); // not on the TV yet
                square(x.a, img);
            }
            card.setBackground(bg); Ui.clip(card, radius);
            card.setContentDescription(x.name);
            final int idx = i;
            card.setOnClickListener(v -> { focusGrid(idx, true); launch(idx); });
            card.setOnLongClickListener(v -> { focusGrid(idx, true); appMenu(idx); return true; });
            put(card, x0 + pad + i * (tile + gap), dockTop + pad, tile, tile);
            cards.add(card);
        }
        put(glass, 0, 0, tile * grow() + px(12), tile * grow() + px(12));
        glass.setRadius(radius * grow());
        dock.addView(label, new FrameLayout.LayoutParams(-2, -2));
        ((LayoutParams) sportPanel.getLayoutParams()).topMargin = (int) (dockTop - px(76)); sportPanel.requestLayout();
        if (keep != null) for (int i = 0; i < n; i++) if (apps.get(i).a != null && apps.get(i).a.pkg.equals(keep)) { index = i; break; }
        index = Math.max(0, Math.min(index, n - 1));
        if (library != null) library.load();
        post(() -> render(false));
    }

    void put(View v, float x, float y, float w, float hgt) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(w), Math.round(hgt), Gravity.TOP | Gravity.LEFT); lp.leftMargin = Math.round(x); lp.topMargin = Math.round(y); dock.addView(v, lp);
    }

    private static final Map<String, Drawable> SQUARES = new HashMap<>();
    /** The app's own icon filling a square, drawn off the main thread and kept. */
    void square(Home.App a, ImageView into) {
        String key = a.pkg + ' ' + Pack.style(h, a.pkg); Drawable d = SQUARES.get(key);
        if (d != null) { into.setImageDrawable(d); return; }
        Net.local.execute(() -> {
            Drawable raw = HomeDock.rawIcon(h, h.getPackageManager(), a), s = Tile.square(h, raw == null ? a.banner : raw);
            h.ui.post(() -> { SQUARES.put(key, s); into.setImageDrawable(s); });
        });
    }

    // ------------------------------------------------------------------ focus and drawing

    void render(boolean animate) {
        long d = animate && Ui.motion(h) > 0 ? 200 : 0;
        for (int i = 0; i < pillViews.size(); i++) {
            boolean f = area == TOP && pillIndex == i; View p = (View) pillViews.get(i).getParent();
            if (turned(p, f)) { stylePill(pillViews.get(i), f); p.animate().scaleX(f ? 1.1f : 1f).scaleY(f ? 1.1f : 1f).setDuration(d / 2).start(); }
        }
        for (int i = 0; i < cards.size(); i++) {
            boolean f = area == GRID && i == index; View c = cards.get(i);
            if (turned(c, f)) c.animate().scaleX(f ? grow() : 1f).scaleY(f ? grow() : 1f).translationY(f ? -px(7) : 0).setDuration(d).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
        if (area != GRID || index >= cards.size()) { glass.animate().alpha(0f).setDuration(d / 2).start(); label.animate().alpha(0f).setDuration(d / 2).start(); return; }
        View c = cards.get(index);
        float cx = c.getLeft() + tile / 2f, cy = c.getTop() + tile / 2f - px(7), x = cx - (tile * grow() + px(12)) / 2f, y = cy - (tile * grow() + px(12)) / 2f;
        if (glass.getAlpha() == 0f || d == 0) { glass.animate().cancel(); glass.setTranslationX(x); glass.setTranslationY(y); glass.setAlpha(1f); }
        else glass.animate().translationX(x).translationY(y).alpha(1f).setDuration(d).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        App a = apps.get(index);
        label.setText(a.name); label.measure(0, 0);
        label.setTranslationX(Math.max(px(20), Math.min(W - px(20) - label.getMeasuredWidth(), cx - label.getMeasuredWidth() / 2f)));
        label.setTranslationY(dockTop - px(12) - label.getMeasuredHeight());
        label.animate().alpha(1f).setDuration(d).start();
        if (!plain) glow(a.color, d);
    }

    /** Views currently raised. A move of the focus changes two of them; animating all would cost most of the frame on slow boxes. */
    final java.util.Set<View> raised = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    boolean turned(View v, boolean on) { return on ? raised.add(v) : raised.remove(v); }

    int glowColor = 0; ValueAnimator glowAnim;
    /** A 480 x 270 white radial mask stretched over the screen and tinted, like the reference: one texture, recoloured. */
    void glow(int color, long d) {
        BitmapDrawable g = (BitmapDrawable) ambient.getBackground();
        if (g == null) {
            int w = 480, hh = 270;
            Bitmap bmp = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(w * 0.32f, hh * 0.42f, w * 0.62f, new int[]{0x5CFFFFFF, 0x26FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            new Canvas(bmp).drawRect(0, 0, w, hh, p);
            g = new BitmapDrawable(h.getResources(), bmp); g.setGravity(Gravity.FILL);
            ambient.setBackground(g);
            g.setTint(0xFF000000 | color); glowColor = color;
        }
        if (ambient.getAlpha() < 1f) ambient.animate().alpha(1f).setDuration(d == 0 ? 0 : 600).start();
        if (color == glowColor) return;
        if (glowAnim != null) glowAnim.cancel();
        final BitmapDrawable gd = g;
        if (d == 0) { gd.setTint(0xFF000000 | color); glowColor = color; return; }
        glowAnim = ValueAnimator.ofObject(new ArgbEvaluator(), 0xFF000000 | glowColor, 0xFF000000 | color);
        glowAnim.setDuration(360);
        glowAnim.addUpdateListener(a -> gd.setTint((int) a.getAnimatedValue()));
        glowAnim.start();
        glowColor = color;
    }


    void focusGrid(int i, boolean animate) { area = GRID; index = i; render(animate); }

    // ------------------------------------------------------------------ keys (from Home)

    boolean keyDown(int k, KeyEvent e) {
        if (library != null) return library.key(k, e);
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: move(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: move(1); return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (area == GRID) { area = TOP; pillIndex = pillViews.size() - 1; render(true); } return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (area == TOP) { area = GRID; render(true); } return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() == 0) { longFired = false; okDown = true; e.startTracking(); }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (area != GRID) { area = GRID; render(true); } else if (h.runsAsApp()) h.finish();
                return true;
            case KeyEvent.KEYCODE_ALL_APPS: openLibrary(); return true;
            case KeyEvent.KEYCODE_MENU: h.openControl(); return true;
        }
        return false;
    }

    boolean keyLong(int k) {
        if (k != KeyEvent.KEYCODE_DPAD_CENTER && k != KeyEvent.KEYCODE_ENTER) return false;
        longFired = true; okDown = false;
        if (library != null) { library.hold(); return true; }
        if (area == GRID && index < apps.size()) appMenu(index);
        return true;
    }

    boolean keyUp(int k, KeyEvent e) {
        if (k != KeyEvent.KEYCODE_DPAD_CENTER && k != KeyEvent.KEYCODE_ENTER) return false;
        boolean here = okDown;
        okDown = false;
        if (longFired || !here || e.isCanceled()) { longFired = false; return true; }
        if (library != null) { library.press(); return true; }
        if (area == TOP && pillIndex < pillActions.size()) pillActions.get(pillIndex).run();
        else if (area == GRID && index < apps.size()) launch(index);
        return true;
    }

    private void move(int dc) {
        if (area == TOP) pillIndex = Math.max(0, Math.min(pillViews.size() - 1, pillIndex + dc));
        else index = Math.max(0, Math.min(apps.size() - 1, index + dc));
        render(true);
    }

    void launch(int i) { App x = apps.get(i); if (x.act != null) x.act.run(); else h.launch(x.a.launch, x.a, null); }

    /** Home's app menu (move, remove from Home, app info) for this app. */
    void appMenu(int i) {
        int di = apps.get(i).a == null ? -1 : h.dock.indexOf(apps.get(i).a);
        if (di < 0) return;
        h.row = 0; h.col = di;
        h.openAppMenu();
    }

    /** Back to the Home screen (Home button, profile change): the library closes, focus returns to the dock. */
    void home() { closeLibrary(); area = GRID; render(false); }

    // ------------------------------------------------------------------ clock, date, weather, prayer, sports

    /** Only the time: this runs every second while the clock shows seconds. */
    void drawTime() {
        if (clock == null) return;
        TimeZone tz = Prayer.tz(h); Locale loc = Locale.forLanguageTag(lang); java.util.Date now = new java.util.Date();
        String pat = Acct.clockPattern(h, !Cfg.lite(h));
        boolean twelve = pat.contains("h") && !pat.contains("H");
        SimpleDateFormat cf = new SimpleDateFormat(pat.replace("a", "").trim(), loc); cf.setTimeZone(tz);
        String t = cf.format(now);
        if (!t.contentEquals(clock.getText())) { clock.setText(t); shadeClock(); }
        if (twelve) { SimpleDateFormat af = new SimpleDateFormat("a", Locale.US); af.setTimeZone(tz); ampm.setText(af.format(now)); }
        ampm.setVisibility(twelve ? VISIBLE : GONE);
        if (twelve) ampm.measure(0, 0);
        clockRow.setPadding(twelve ? ampm.getMeasuredWidth() + (int) px(10) : 0, 0, 0, 0); // the digits stay in the middle, AM/PM beside them
    }

    void refresh() {
        android.content.SharedPreferences c = Cfg.p(h);
        TimeZone tz = Prayer.tz(h);
        Locale loc = Locale.forLanguageTag(lang);
        Calendar now = Calendar.getInstance(tz);
        String name = h.guest() || h.kids() ? "" : Cfg.s(h, "user_name", R.string.user_name);
        String hello = "kids".equals(variant) ? I18n.get(lang, "tv.greet_kids") : I18n.greeting(lang, now.get(Calendar.HOUR_OF_DAY), name);
        greet.setText(hello);
        greet.setVisibility(Acct.greeting(h) && c.getBoolean("min_greet", true) ? VISIBLE : INVISIBLE);
        drawTime();
        SimpleDateFormat df = new SimpleDateFormat("EEEE, d MMMM", loc); df.setTimeZone(tz);
        String hj = c.getBoolean("min_hijri", true) ? Hijri.today(lang, tz) : "";
        date.setText(df.format(now.getTime()) + (hj.isEmpty() ? "" : "  ·  " + hj));
        JSONObject cur = h.weather == null || !c.getBoolean("min_weather", true) ? null : h.weather.optJSONObject("current");
        String w = cur == null ? "" : Math.round(cur.optDouble("temperature_2m")) + "°  " + Weather.text(h, cur.optInt("weather_code"));
        Object[] n = c.getBoolean("min_prayer", true) ? Prayer.next(h) : null;
        String p = n == null ? "" : h.prayerLine() + "  ·  " + Prayer.countdown(h, (Long) n[1]);
        stats.setText(w.isEmpty() ? p : p.isEmpty() ? w : w + "  ·  " + p);
        stats.setVisibility(stats.getText().length() == 0 ? GONE : VISIBLE);
        sports();
    }

    List<Sports.Game> games = new ArrayList<>();
    int gameTurn;
    final Runnable gameTick = () -> { gameTurn++; showGame(); scheduleGame(); };

    /** Football first: the next matches lead, each with the channel it airs on; the other games follow. */
    private List<Sports.Game> gameList() {
        List<Sports.Game> out = new ArrayList<>(); java.util.Set<String> leads = new java.util.HashSet<>();
        for (tech.kousozo.tahoetv.core.Football.Match m : Bola.lead(h, 4)) {
            Sports.Game g = new Sports.Game(); g.league = m.getLeague(); g.home = m.getHome(); g.away = m.getAway(); g.homeScore = g.awayScore = ""; g.event = m.getName(); g.at = m.getAt();
            g.place = Bola.place(h, Bola.where(h, m)); out.add(g); leads.add(g.league);
        }
        for (Sports.Game g : Sports.cached(h)) if (g.done || out.isEmpty() || !leads.contains(g.league)) out.add(g);
        return out;
    }

    void sports() {
        boolean on = Cfg.p(h).getBoolean("clean_sports", true) && !h.kids() && !"gameoff".equals(variant) && !"kids".equals(variant); // the Game Day off and Kids variations hide it
        if (!on) { sportPanel.setVisibility(GONE); removeCallbacks(gameTick); gameShown = false; return; }
        List<Sports.Game> was = games;
        games = gameList();
        Sports.refresh(h, false, () -> { // the answer may land after Game Day was switched off or Home went away
            if (h.isDestroyed() || h.clean != this || !Cfg.p(h).getBoolean("clean_sports", true) || h.kids()) return;
            games = gameList(); showGame(); scheduleGame();
        }, h.ui);
        // refresh() runs on every clock tick (each second with seconds on): keep the rotation going, don't restart it
        int going = 0; for (Sports.Game g : games) if (!g.done && g.at <= System.currentTimeMillis()) going++;
        if (!gameShown || was.size() != games.size() || going != gamesGoing) { gamesGoing = going; showGame(); scheduleGame(); } // also when a match kicks off
    }
    boolean gameShown; private int gamesGoing;

    void scheduleGame() { removeCallbacks(gameTick); if (games.size() > 1) postDelayed(gameTick, 12_000); }

    private void showGame() {
        gameShown = !games.isEmpty();
        if (games.isEmpty()) { sportPanel.setVisibility(GONE); return; }
        Sports.Game g = games.get(gameTurn % games.size());
        boolean teams = !g.home.isEmpty() && !g.away.isEmpty(), live = !g.done && g.at <= System.currentTimeMillis();
        sportHead.setText(!teams ? g.event : g.done && !g.homeScore.isEmpty() ? g.home + "  " + g.homeScore + " – " + g.awayScore + "  " + g.away : g.home + " – " + g.away);
        String when = g.done ? I18n.get(lang, "tv.sport_result") : live ? I18n.get(lang, "tv.mh_live") : Sports.when(h, lang, g.at, Prayer.tz(h));
        sportSub.setText(when + "  ·  " + (g.place.isEmpty() ? g.league : g.place));
        sportPanel.setVisibility(VISIBLE);
    }

    // ------------------------------------------------------------------ colours

    static final Map<String, Integer> COLORS = new HashMap<>();

    /** The banner's most vivid colour (a white banner: its average, lifted), cached per app. */
    static int vivid(Home.App a) {
        Integer c = COLORS.get(a.pkg);
        if (c != null) return c;
        int out = 0xFF444444;
        Drawable live = a.banner;
        if (live != null) try {
            Drawable d = live.getConstantState() != null ? live.getConstantState().newDrawable().mutate() : live;
            Rect saved = new Rect(d.getBounds());
            int n = 32;
            Bitmap bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, n, n); d.draw(new Canvas(bmp)); d.setBounds(saved);
            int[] px = new int[n * n]; bmp.getPixels(px, 0, n, 0, 0, n, n); bmp.recycle();
            float[] hsv = new float[3]; float bestScore = -1f; int best = out; long r = 0, g = 0, b = 0;
            for (int p : px) {
                int pr = (p >> 16) & 0xFF, pg = (p >> 8) & 0xFF, pb = p & 0xFF;
                r += pr; g += pg; b += pb;
                Color.colorToHSV(p, hsv);
                float alpha = ((p >>> 24) & 0xFF) / 255f;
                float score = hsv[1] * (0.35f + 0.65f * hsv[2]) * alpha;
                if (score > bestScore) { bestScore = score; best = p; }
            }
            if (bestScore < 0.25f) {
                int avg = Color.rgb((int) (r / (n * n)), (int) (g / (n * n)), (int) (b / (n * n)));
                Color.colorToHSV(avg, hsv); hsv[2] = Math.max(hsv[2], 0.55f);
                out = Color.HSVToColor(hsv);
            } else {
                Color.colorToHSV(best, hsv); hsv[1] = Math.min(1f, hsv[1] * 1.1f); hsv[2] = Math.max(0.5f, hsv[2]);
                out = Color.HSVToColor(hsv);
            }
        } catch (RuntimeException ignored) {}
        COLORS.put(a.pkg, out);
        return out;
    }

    // ------------------------------------------------------------------ App library

    void openLibrary() {
        if (library != null) return;
        rest(0f);
        library = new Library(this);
        h.themeShow(false);
    }

    View[] parts() { return new View[]{mid, pills, sportPanel, dock}; }
    /** The colour of the App library's page. */
    int paper() { return light ? 0xF7F3F2EF : own != null ? Ui.a(0xF2, own.getSurface()) : 0xE00B0B0E; }
    /** The most apps that fit beside the pages of its own. */
    int most() { return MAX; }
    /** The corner of an icon [size] wide. */
    float corner(float size) { return size * 0.25f; }

    /** The Home steps aside while the library is open. */
    private void rest(float a) { for (View v : parts()) v.animate().alpha(a).setDuration(Ui.motion(h) > 0 ? 180 : 0).start(); }

    void closeLibrary() {
        if (library == null) return;
        removeView(library.panel);
        library = null;
        rest(1f);
        h.themeShow(true);
        render(true);
    }

    /** Every app on the TV as a page of icons, six to a row: OK opens the app, holding OK opens its menu (put on Home, move, info).
     *  It stays open under that menu and under the app itself: Back returns here, and from here to the dock. */
    static final class Library {
        static final int COLS = 6;
        final CleanHome c; final FrameLayout panel, view, grid; final TextView count, empty;
        final List<Home.App> all = new ArrayList<>(); final List<FrameLayout> icons = new ArrayList<>(); final List<TextView> names = new ArrayList<>();
        final Glass hl;
        int sel; float scroll;
        final float cw, ch, icon, top, left;

        Library(CleanHome c) {
            this.c = c;
            float u = c.u, big = Math.min(1.25f, Ui.textScale(c.h));
            left = 56 * u; top = 88 * u; cw = (c.W - 2 * left) / COLS; icon = 68 * u; ch = icon + (26 + 34 * big) * u;
            panel = new FrameLayout(c.h);
            panel.setBackgroundColor(c.paper());
            panel.setClickable(true); // a click between the icons never reaches the dock underneath
            TextView title = c.text(26, 600, 0xFFFFFFFF, -0.01f); title.setText(I18n.get(c.lang, "tv.clean_library"));
            FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2); tl.leftMargin = (int) (left + 12 * u); tl.topMargin = (int) (28 * u); panel.addView(title, tl);
            TextView hint = c.text(13, 400, 0x99FFFFFF, 0f); hint.setText(I18n.get(c.lang, "tv.clean_lib_hint"));
            FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-2, -2); nl.leftMargin = tl.leftMargin; nl.topMargin = (int) ((Ui.DOTS ? 64 : 60) * u); panel.addView(hint, nl);
            count = c.text(14, 500, 0xB3FFFFFF, 0f);
            FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT); ol.rightMargin = (int) (left + 12 * u); ol.topMargin = (int) (38 * u); panel.addView(count, ol);
            view = new FrameLayout(c.h); // what is off the page is cut under the title
            FrameLayout.LayoutParams vl = new FrameLayout.LayoutParams(-1, -1); vl.topMargin = (int) top; panel.addView(view, vl);
            grid = new FrameLayout(c.h); grid.setClipChildren(false);
            hl = new Glass(c.h, u); hl.setRadius(c.corner(icon) * 1.12f);
            empty = c.text(16, 500, 0xB3FFFFFF, 0f); empty.setText(I18n.get(c.lang, "tv.clean_lib_empty")); empty.setVisibility(GONE);
            panel.addView(empty, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            c.addView(panel, new LayoutParams(-1, -1));
            load();
            panel.setAlpha(0f); panel.animate().alpha(1f).setDuration(Ui.motion(c.h) > 0 ? 180 : 0).start();
        }

        /** Home read its apps again (one was installed, removed or moved): the same icon stays chosen. */
        void load() {
            List<Home.App> now = c.h.all;
            boolean same = now.size() == all.size() && !icons.isEmpty();
            for (int i = 0; same && i < now.size(); i++) same = now.get(i).pkg.equals(all.get(i).pkg) && String.valueOf(now.get(i).label).equals(all.get(i).label);
            String keep = sel < all.size() ? all.get(sel).pkg : null;
            all.clear(); all.addAll(now);
            if (!same) {
                grid.removeAllViews(); view.removeAllViews(); icons.clear(); names.clear();
                for (int i = 0; i < all.size(); i++) { item(i); if (all.get(i).pkg.equals(keep)) sel = i; }
                grid.addView(hl, new FrameLayout.LayoutParams((int) (icon * 1.12f + 12 * c.u), (int) (icon * 1.12f + 12 * c.u), Gravity.TOP | Gravity.LEFT));
                view.addView(grid, new FrameLayout.LayoutParams(-1, (int) (((all.size() + COLS - 1) / COLS) * ch + 40 * c.u)));
            }
            sel = Math.max(0, Math.min(sel, all.size() - 1));
            empty.setVisibility(all.isEmpty() ? VISIBLE : GONE); hl.setVisibility(all.isEmpty() ? GONE : VISIBLE);
            paint(false);
        }

        private void item(int i) {
            Home.App a = all.get(i); float u = c.u, x = left + (i % COLS) * cw, y = (i / COLS) * ch + 14 * u;
            FrameLayout card = new FrameLayout(c.h); ImageView img = new ImageView(c.h); img.setScaleType(ImageView.ScaleType.FIT_XY);
            card.addView(img, new FrameLayout.LayoutParams(-1, -1)); card.setBackgroundColor(c.ink(0x1FFFFFFF)); Ui.clip(card, c.corner(icon));
            if (a.module != null) card.setAlpha(0.6f); // not on the TV yet
            c.square(a, img); // drawn off the main thread, kept for the dock too
            card.setContentDescription(a.label);
            card.setOnClickListener(v -> { sel = i; paint(false); press(); });
            card.setOnLongClickListener(v -> { sel = i; paint(false); hold(); return true; });
            at(card, x + (cw - icon) / 2f, y, icon, icon); icons.add(card);
            TextView name = c.text(13, 500, 0xD9FFFFFF, 0f); name.setText(a.label); name.setGravity(Gravity.CENTER_HORIZONTAL); name.setMaxLines(2); name.setEllipsize(TextUtils.TruncateAt.END);
            at(name, x + 6 * u, y + icon + 9 * u, cw - 12 * u, ch - icon - 14 * u); names.add(name);
        }

        private void at(View v, float x, float y, float w, float hgt) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(w), Math.round(hgt), Gravity.TOP | Gravity.LEFT); lp.leftMargin = Math.round(x); lp.topMargin = Math.round(y); grid.addView(v, lp);
        }

        /** By package: populate() makes new App objects after every dock change. */
        boolean onHome(Home.App a) { for (Home.App d : c.h.dock) if (d.pkg.equals(a.pkg)) return true; return false; }

        void paint(boolean animate) {
            String n = I18n.get(c.lang, "tv.clean_lib_count", String.valueOf(all.size()));
            if (all.isEmpty()) { count.setText(n); return; }
            count.setText(onHome(all.get(sel)) ? I18n.get(c.lang, "tv.clean_on_home") + "  ·  " + n : n);
            float u = c.u, y = (sel / COLS) * ch, room = c.H - top;
            if (y < scroll) scroll = y; else if (y + ch + 28 * u > scroll + room) scroll = y + ch + 28 * u - room;
            long d = animate && Ui.motion(c.h) > 0 ? 180 : 0; DecelerateInterpolator ease = new DecelerateInterpolator(1.6f);
            grid.animate().translationY(-scroll).setDuration(d).setInterpolator(ease).start();
            for (int i = 0; i < icons.size(); i++) {
                boolean f = i == sel; View v = icons.get(i);
                if (c.turned(v, f)) { v.animate().scaleX(f ? 1.12f : 1f).scaleY(f ? 1.12f : 1f).setDuration(d).setInterpolator(ease).start(); names.get(i).setTextColor(c.ink(f ? 0xFFFFFFFF : 0xD9FFFFFF)); }
            }
            float size = icon * 1.12f + 12 * u;
            hl.animate().translationX(left + (sel % COLS) * cw + cw / 2f - size / 2f).translationY(y + 14 * u + icon / 2f - size / 2f).setDuration(d).setInterpolator(ease).start();
        }

        boolean key(int k, KeyEvent e) {
            int n = all.size(), was = sel;
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (sel % COLS > 0) sel--; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (sel % COLS < COLS - 1 && sel < n - 1) sel++; break;
                case KeyEvent.KEYCODE_DPAD_UP: if (sel >= COLS) sel -= COLS; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (sel + COLS < n) sel += COLS; else if (n > 0 && sel / COLS < (n - 1) / COLS) sel = n - 1; break; // a short last row
                case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ALL_APPS: if (e.getRepeatCount() == 0) c.closeLibrary(); return true;
                case KeyEvent.KEYCODE_MENU: c.h.openControl(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (e.getRepeatCount() == 0) { c.longFired = false; c.okDown = true; e.startTracking(); } return true;
                default: return false;
            }
            if (sel != was) paint(true);
            return true;
        }

        /** OK: the app opens (one not on the TV yet is installed), over the library. */
        void press() { if (sel < all.size()) { Home.App a = all.get(sel); c.h.launch(a.launch, a, null); } }

        /** Held OK: the same menu as on the dock. A child's profile only has "Open" there. */
        void hold() { if (sel < all.size()) c.h.openSheet(new Sheets.AppMenu(c.h, all.get(sel), null)); }
    }

    // ------------------------------------------------------------------ glass highlight

    /** The floating glass over the focused tile: a faint outer glow, a soft fill, a bright top sheen and a crisp rim. */
    static final class Glass extends View {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), spec = new Paint(Paint.ANTI_ALIAS_FLAG),
                rim = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF(); final float u; float radius; final int tint; // white, or the focus colour of the viewer's own theme

        Glass(Context c, float u) {
            super(c);
            this.u = u; radius = 20 * u; tint = Skin.on(c) == null ? 0xFFFFFF : Skin.on(c).getFocus() & 0xFFFFFF;
            rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(1.5f * u); rim.setColor(0xCC000000 | tint);
            glow.setStyle(Paint.Style.STROKE);
            setLayerType(LAYER_TYPE_HARDWARE, null);
            setFocusable(false); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setRadius(float px) { radius = px; invalidate(); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            fill.setShader(new LinearGradient(0, 0, 0, h, 0x3DFFFFFF, 0x12FFFFFF, Shader.TileMode.CLAMP));
            spec.setShader(new LinearGradient(0, 0, 0, h * 0.45f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            float inset = 6 * u;
            r.set(inset, inset, getWidth() - inset, getHeight() - inset);
            int rings = 12; float step = inset / rings;
            glow.setStrokeWidth(step + 0.5f);
            for (int i = 0; i < rings; i++) {
                float o = step * (i + 0.5f), t = 1f - (float) i / rings;
                glow.setColor(Math.round(0x30 * t) << 24 | tint);
                c.drawRoundRect(r.left - o, r.top - o, r.right + o, r.bottom + o, radius + o, radius + o, glow);
            }
            c.drawRoundRect(r, radius, radius, fill);
            c.save(); c.clipRect(r.left, r.top, r.right, r.top + r.height() * 0.45f); c.drawRoundRect(r, radius, radius, spec); c.restore();
            c.drawRoundRect(r, radius, radius, rim);
        }
    }

    // ------------------------------------------------------------------ TV inputs

    /** The TV's own inputs (HDMI, AV) from the TV input framework; opening one goes through the TV app. */
    static final class Inputs {
        /** [device]: what is plugged in, as it calls itself or as the viewer named the port; "" when nobody knows. [port]: the socket. */
        static final class Input { String id, label, port, device = ""; boolean hdmi, antenna; int state;
            boolean on() { return state == TvInputManager.INPUT_STATE_CONNECTED; }
            String title() { return device.isEmpty() ? port : device; }
            /** Under the title: the socket, when the title is what is plugged into it, and whether it is on. */
            String sub(String lang) {
                String s = on() ? I18n.get(lang, "tv.clean_connected") : device.isEmpty() ? I18n.get(lang, "tv.clean_inputs") : "";
                return device.isEmpty() ? s : s.isEmpty() ? port : port + " · " + s;
            }
            int icon() {
                switch (tech.kousozo.tahoetv.core.HdmiPorts.kind(device.isEmpty() ? port : device)) {
                    case "console": return R.drawable.ic_gamepad_2;
                    case "sound": return R.drawable.ic_volume_2;
                    case "computer": return R.drawable.ic_monitor;
                    default: return antenna ? R.drawable.ic_tv : hdmi ? R.drawable.clean_ic_input : R.drawable.clean_ic_av;
                }
            }
        }

        static boolean any(Context c) { return !list(c).isEmpty(); }

        private static List<Input> last; private static long lastAt;
        /** Something was plugged in, switched on or renamed. */
        static void stale() { last = null; }

        /** The sockets with something on, first; the others keep the TV's order. Main thread. */
        static List<Input> list(Context c) {
            long now = android.os.SystemClock.elapsedRealtime();
            if (last != null && now - lastAt < 3000) return new ArrayList<>(last); // one drawing of Home asks several times
            last = read(c); lastAt = now;
            return new ArrayList<>(last);
        }

        private static List<Input> read(Context c) {
            List<Input> out = new ArrayList<>();
            try {
                TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
                if (tim == null) return out;
                boolean named = android.os.Build.VERSION.SDK_INT >= 24; // Android 6 has no names or hiding of the viewer's own
                List<TvInputInfo> all = tim.getTvInputList();
                for (TvInputInfo info : all) {
                    // a tuner that is hardware (the TV's aerial socket) has /HW and a number in its id; an app with channels of its own has not
                    boolean antenna = info.getType() == TvInputInfo.TYPE_TUNER && info.getId().matches(".*/HW\\d+");
                    if (!info.isPassthroughInput() && !antenna || info.getParentId() != null || named && info.isHidden(c)) continue;
                    Input in = new Input();
                    in.id = info.getId(); in.antenna = antenna;
                    in.hdmi = info.getType() == TvInputInfo.TYPE_HDMI;
                    CharSequence l = info.loadLabel(c);
                    in.port = l == null ? info.getId() : l.toString();
                    if (in.hdmi && !in.port.toUpperCase(Locale.ROOT).contains("HDMI")) in.port = "HDMI " + in.port;
                    CharSequence custom = named ? info.loadCustomLabel(c) : null;
                    if (custom != null && custom.length() > 0 && !"null".equals(custom.toString()) && !custom.toString().equals(in.port)) in.device = custom.toString();
                    // over CEC the device behind the socket is an input of its own, with the name it gives itself
                    else for (TvInputInfo d : all) if (info.getId().equals(d.getParentId())) { CharSequence n = d.loadLabel(c); if (n != null && n.length() > 0 && !in.port.contentEquals(n)) { in.device = n.toString().trim(); break; } }
                    in.label = in.device.isEmpty() ? in.port : in.device + " · " + in.port;
                    in.state = antenna ? -1 : tim.getInputState(in.id);
                    out.add(in);
                }
            } catch (RuntimeException ignored) {}
            java.util.Collections.sort(out, (x, y) -> Boolean.compare(y.on(), x.on())); // stable
            return out;
        }

        /** Those with something on: what Home offers by itself. */
        static List<Input> live(Context c) { List<Input> l = list(c); for (java.util.Iterator<Input> i = l.iterator(); i.hasNext(); ) if (!i.next().on()) i.remove(); return l; }

        /** USB drives and cards that can be read now. */
        static List<String> drives(Context c) {
            List<String> out = new ArrayList<>();
            if (android.os.Build.VERSION.SDK_INT < 24) return out;
            android.os.storage.StorageManager sm = (android.os.storage.StorageManager) c.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null) try {
                for (android.os.storage.StorageVolume v : sm.getStorageVolumes()) if (v.isRemovable() && !v.isPrimary() && v.getState().startsWith("mounted")) out.add(String.valueOf(v.getDescription(c)));
            } catch (RuntimeException ignored) {}
            return out;
        }

        /** The one source that is on, or the list of them all. */
        static void pick(Home h) {
            List<Input> on = live(h);
            if (on.size() == 1 && drives(h).isEmpty()) open(h, on.get(0).id); else h.openSheet(new Sheets.Popup(h, Sheets.Popup.INPUT));
        }

        private static boolean passthrough(Context c, String id) {
            TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
            TvInputInfo in = tim == null ? null : tim.getTvInputInfo(id);
            return in == null || in.isPassthroughInput();
        }

        static void open(Home h, String id) {
            boolean antenna = id.matches(".*/HW\\d+") && !passthrough(h, id);
            android.net.Uri uri = antenna ? TvContract.buildChannelsUriForInput(id) : TvContract.buildChannelUriForPassthroughInput(id);
            if (antenna) { // the TV's own app shows it, on the channel it was on
                try { h.startActivity(new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (RuntimeException ignored) {}
            }
            try { h.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (RuntimeException e) {
                try { h.startActivity(new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (RuntimeException e2) { h.toast(I18n.get(TvViewer.get(h).getLanguage(), "tv.home_cannot_open")); }
            }
        }
    }
}
