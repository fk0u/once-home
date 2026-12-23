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
import tech.kousozo.tahoetv.core.LocalTv;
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
import tech.kousozo.tahoetv.core.LocalTv;

/**
 * Clean (#272): a home in the manner of Gathin23's cleanyourtv launcher (MIT): a header with the greeting, a large clock,
 * the date and the Hijri date, frosted pills (Inputs, Wi-Fi, Control Center, profile, Settings) with drop-down menus,
 * the focused app's name above a dock band of four big banners, the rest of the home apps in rows of four under it, a
 * glass highlight, a soft glow in the focused app's colour, a Game Day panel and an App library.
 *
 * Every size is in "u", one 960th of the screen width: the dp values of the reference layout on a 1080p TV, so the
 * proportions are the same on every screen. Focus is our own model, like the rest of Home: the remote's keys come here
 * from Home while this look is on and no sheet, profile picker or ONCE Live screen is open.
 */
final class CleanHome extends FrameLayout {
    static final int COLS = 4;
    static final float FOCUS_SCALE = 1.10f;

    final Home h;
    final float u;
    final int W, H;
    final String lang;

    // header
    TextView greet, clock, ampm, date, hijri, stats;
    LinearLayout pills;
    final List<TextView> pillViews = new ArrayList<>();
    final List<Runnable> pillActions = new ArrayList<>();
    TextView wifiPill, inputsPill, settingsPill;
    // background, title, sports panel
    View ambient; TextView heroName;
    LinearLayout sportPanel; TextView sportKicker, sportWhen, sportHead, sportSub; LinearLayout sportDots; View sportBar;
    // grid
    FrameLayout gridFrame, gridContent;
    View band; Glass glass; TextView libPill, lastPill; LinearLayout foot; // under the dock: carry on with the last channel, App library
    LocalTv.Entry last; boolean onLast;
    final List<App> apps = new ArrayList<>();
    final List<FrameLayout> cards = new ArrayList<>();
    final List<TextView> names = new ArrayList<>();
    float gridTop, gridH, cell, tileW, tileH, itemH, dockRowH, padTop, scroll;
    // focus: TOP = the pills, GRID = a tile, LIB = the row under the dock (App library, or the last channel when onLast)
    static final int TOP = 0, GRID = 1, LIB = 2;
    int area = GRID, index = 0, pillIndex = 0, lastGrid = 0;
    boolean longFired;
    // drop-down menu and App library
    Menu menu; Library library;

    static final class App { Home.App a; int color; }

    CleanHome(Home h) {
        super(h);
        this.h = h;
        W = h.W; H = h.H;
        u = W / 960f;
        lang = TvViewer.get(h).getLanguage();
        setClipChildren(false);
        variant = tv.clean.home.theme.Variant.of(h, "minimal");
        light = "light".equals(variant); own = Skin.on(h);
        plain = Cfg.cleanWall(h) && !"kids".equals(variant);
        wall = plain && !light;
        if (!wall) setBackgroundColor(light ? 0xFFF3F2EF : "kids".equals(variant) ? 0xFF0D1A2E : Color.BLACK); // Light: paper white; Kids: night blue
        ambient = new View(h);
        ambient.setAlpha(0f);
        addView(ambient, new LayoutParams(-1, -1));
        buildHeader();
        buildSports();
        heroName = text(48, 300, 0xFFFFFFFF, -0.02f);
        heroName.setIncludeFontPadding(false); heroName.setSingleLine(true); heroName.setAlpha(0f);
        LayoutParams hl = new LayoutParams(-2, -2); hl.leftMargin = (int) (68 * u);
        addView(heroName, hl);
        buildGrid();
        refresh();
    }

    // ------------------------------------------------------------------ building

    float px(float v) { return v * u; }

    /** The Figma variation: "default", "gameoff" (no Game Day), "light" (paper white) or "kids". */
    String variant = "default";
    boolean light;
    tech.kousozo.tahoetv.core.MyTheme own; // the viewer's own theme, or null
    /** Nothing changes behind the dock when the focus moves: no glow in the app's colour and no big app name.
     *  wall: over the wallpaper; the paper-white variation keeps its own paper. */
    boolean plain, wall;

    /** White text and lines become near-black on the paper-white variation, keeping their alpha. */
    /** The panel behind Clean's menus and its library: smoked grey, or the surface of the viewer's own theme. */
    static GradientDrawable panelBack(CleanHome c) {
        int s = c.own == null ? 0 : c.own.getSurface();
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, c.own == null ? new int[]{0xFF2A2A2E, 0xFF161618} : new int[]{Tile.blend(s | 0xFF000000, 0xFFFFFFFF, 0.06f), s | 0xFF000000});
        bg.setCornerRadius((c.own == null ? 20 : Math.min(20, c.own.getRadius() / 2f + 4)) * c.u); bg.setStroke(Math.max(1, (int) c.u), 0x33FFFFFF);
        return bg;
    }

    int ink(int color) { return own != null && (color & 0xFFFFFF) == 0xFFFFFF ? (color & 0xFF000000) | (own.getText() & 0xFFFFFF) : light && (color & 0xFFFFFF) == 0xFFFFFF ? (color & 0xFF000000) | 0x15171C : color; }

    TextView text(float sp, int wght, int color, float spacing) { return rawText(sp, wght, ink(color), spacing); }

    /** Text as given, without ink(): for panels that stay dark in the light variation (the App library). */
    TextView rawText(float sp, int wght, int color, float spacing) {
        TextView t = new TextView(h);
        t.setTypeface(Ui.font(h, wght));
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * u * Ui.textScale(h));
        t.setTextColor(color);
        t.setLetterSpacing(spacing);
        if (wall) t.setShadowLayer(px(4), 0, 0, 0x73000000); // readable on a bright wallpaper
        return t;
    }

    void buildHeader() {
        LinearLayout header = new LinearLayout(h); header.setOrientation(LinearLayout.VERTICAL); header.setClipChildren(false); // a focused pill grows past the edge
        LinearLayout top = new LinearLayout(h); top.setOrientation(LinearLayout.HORIZONTAL); top.setClipChildren(false);
        LinearLayout left = new LinearLayout(h); left.setOrientation(LinearLayout.VERTICAL);
        greet = text(12, 500, 0x8CFFFFFF, 0.22f); greet.setSingleLine(true); greet.setAllCaps(true); greet.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2); gl.leftMargin = (int) px(4);
        left.addView(greet, gl);
        LinearLayout row = new LinearLayout(h); row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(true);
        clock = text(52, 300, 0xFFFFFFFF, -0.04f); clock.setIncludeFontPadding(false); clock.setFontFeatureSettings("tnum");
        row.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        ampm = text(15, 500, 0xB3FFFFFF, 0.08f); ampm.setAllCaps(true);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2); al.leftMargin = (int) px(6); al.gravity = Gravity.BOTTOM; al.bottomMargin = (int) px(8);
        row.addView(ampm, al);
        View div = new View(h); div.setBackgroundColor(ink(0x33FFFFFF));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Math.max(1, (int) px(1)), (int) px(26)); dl.gravity = Gravity.BOTTOM;
        dl.leftMargin = dl.rightMargin = (int) px(16); dl.bottomMargin = (int) px(8);
        row.addView(div, dl);
        LinearLayout dates = new LinearLayout(h); dates.setOrientation(LinearLayout.VERTICAL);
        date = text(14, 400, 0xA6FFFFFF, 0.14f); date.setSingleLine(true); date.setAllCaps(true); date.setEllipsize(TextUtils.TruncateAt.END);
        dates.addView(date, new LinearLayout.LayoutParams(-1, -2));
        hijri = text(14, 400, 0x80FFFFFF, 0.14f); hijri.setSingleLine(true); hijri.setAllCaps(true); hijri.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2); hl.topMargin = (int) px(4);
        dates.addView(hijri, hl);
        LinearLayout.LayoutParams dsl = new LinearLayout.LayoutParams(0, -2, 1); dsl.gravity = Gravity.BOTTOM; dsl.bottomMargin = (int) px(9);
        row.addView(dates, dsl);
        left.addView(row, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(0, -2, 1); ll.rightMargin = (int) px(16);
        top.addView(left, ll);

        pills = new LinearLayout(h); pills.setOrientation(LinearLayout.HORIZONTAL); pills.setClipChildren(false); pills.setClipToPadding(false);
        pills.setPadding((int) px(3), (int) px(3), (int) px(3), (int) px(3)); // one round pill for all of them: network, Control Center, profile, settings
        GradientDrawable one = new GradientDrawable(); one.setCornerRadius(own != null ? Math.min(px(24), px(own.getButtonRadius() / 2f) + px(3)) : px(24)); one.setColor(own != null ? Ui.a(own.getGlass() ? 0x99 : 0xE6, own.getSurface()) : light ? 0xFFFFFFFF : 0x8C141416); one.setStroke(Math.max(1, (int) px(1)), light ? 0x1A000000 : 0x2EFFFFFF);
        pills.setBackground(one);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2); pl.gravity = Gravity.BOTTOM; pl.bottomMargin = (int) px(6);
        top.addView(pills, pl);
        header.addView(top, new LinearLayout.LayoutParams(-1, -2));
        stats = text(14, 500, 0xD9FFFFFF, 0.04f); stats.setSingleLine(true); stats.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = (int) px(2); sl.leftMargin = (int) px(4); // under the greeting
        header.addView(stats, sl);
        buildPills();

        LayoutParams lp = new LayoutParams((int) (W - px(112)), -2);
        lp.leftMargin = (int) px(56); lp.topMargin = (int) px(26);
        addView(header, lp);
        header.measure(MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.AT_MOST));
        gridTop = lp.topMargin + header.getMeasuredHeight() + px(10);
        headerBottom = lp.topMargin + header.getMeasuredHeight();
    }
    float headerBottom;

    void buildPills() {
        pills.removeAllViews(); pillViews.clear(); pillActions.clear();
        inputsPill = Inputs.any(h) ? pill(R.drawable.clean_ic_input, I18n.get(lang, "tv.clean_inputs"), () -> openMenu(Menu.INPUTS)) : null;
        wifiPill = pill(ethernet(h) ? R.drawable.clean_ic_ethernet : R.drawable.ic_wifi, wifiLabel(), () -> h.openSheet(new Sheets.Popup(h, Sheets.Popup.WIFI)));
        wifiPill.setMaxWidth((int) px(180));
        pill(R.drawable.ic_toggles, null, h::openControl).setContentDescription(I18n.get(lang, "tv.control_center"));
        avatarPill();
        settingsPill = pill(R.drawable.ic_settings, I18n.get(lang, "tv.clean_settings"), () -> openMenu(Menu.SETTINGS));
        pillIndex = Math.min(pillIndex, pillViews.size() - 1);
    }

    static boolean ethernet(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected() && ni.getType() == android.net.ConnectivityManager.TYPE_ETHERNET;
        } catch (RuntimeException e) { return false; }
    }

    String wifiLabel() {
        String s = Sheets.Control.ssid(h);
        if (ethernet(h)) return "Ethernet";
        return s == null || s.isEmpty() ? "Wi-Fi" : s;
    }

    TextView pill(int icon, String label, Runnable action) {
        TextView t = text(15, 500, 0xFFFFFFFF, 0.01f);
        t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        Drawable d = h.getDrawable(icon).mutate();
        int s = (int) px(22); d.setBounds(0, 0, s, s);
        t.setCompoundDrawablesRelative(d, null, null, null);
        boolean iconOnly = label == null;
        if (iconOnly) t.setPadding((int) px(10), 0, (int) px(10), 0);
        else { t.setText(label); t.setCompoundDrawablePadding((int) px(9)); t.setPadding((int) px(16), 0, (int) px(20), 0); }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(iconOnly ? (int) px(42) : -2, (int) px(42));
        lp.leftMargin = pillViews.isEmpty() ? 0 : (int) px(2);
        pills.addView(t, lp);
        pillViews.add(t); pillActions.add(action);
        stylePill(t, false);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    ImageView avatar;
    void avatarPill() {
        TextView t = pill(R.drawable.ic_toggles, null, h::showProfiles); // a pill for focus; the photo sits on it
        t.setCompoundDrawablesRelative(null, null, null, null);
        t.setContentDescription(I18n.get(lang, "tv.cc_switch_profile"));
        FrameLayout wrap = new FrameLayout(h);
        ImageView av = avatar = Avatar.view(h, (int) (34 * u / h.getResources().getDisplayMetrics().density), !h.guest() && !h.kids());
        int idx = pills.indexOfChild(t);
        pills.removeView(t);
        wrap.addView(t, new FrameLayout.LayoutParams(-1, -1));
        wrap.addView(av, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) px(42), (int) px(42)); lp.leftMargin = (int) px(2);
        pills.addView(wrap, idx, lp);
    }

    /** pill_bg: frosted white glass, solid near-white when focused, with dark text and icon. */
    void stylePill(TextView t, boolean focused) {
        GradientDrawable g;
        if (!focused && t != libPill && t != lastPill) g = new GradientDrawable(); // the shared pill shows through
        else if (light) { g = new GradientDrawable(); g.setColor(focused ? 0xFF15171C : 0xFFFFFFFF); if (!focused) g.setStroke(Math.max(1, (int) px(1)), 0x1A000000); } // paper white: white pills, the focused one inked
        else if (focused) { g = new GradientDrawable(); g.setColor(own != null ? own.getButtonFill() : 0xF5FFFFFF); }
        else { g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x2EFFFFFF, 0x14FFFFFF}); g.setStroke(Math.max(1, (int) px(1)), 0x38FFFFFF); }
        g.setCornerRadius(own != null ? Math.min(px(21), px(own.getButtonRadius() / 2f)) : px(21));
        t.setBackground(g);
        int c = own != null ? (focused ? own.getButtonInk() : own.getText()) : light ? (focused ? 0xFFFFFFFF : 0xFF15171C) : focused ? 0xFF111111 : 0xFFFFFFFF;
        t.setTextColor(c);
        if (wall) t.setShadowLayer(focused ? 0 : px(4), 0, 0, 0x73000000);
        for (Drawable d : t.getCompoundDrawablesRelative()) if (d != null) d.setTint(c);
    }

    void buildSports() {
        sportPanel = new LinearLayout(h); sportPanel.setOrientation(LinearLayout.VERTICAL); sportPanel.setVisibility(GONE);
        LinearLayout top = new LinearLayout(h); top.setGravity(Gravity.CENTER_VERTICAL);
        sportBar = new View(h);
        GradientDrawable bar = new GradientDrawable(); bar.setColor(0xFFE10600); bar.setCornerRadius(px(1.5f)); sportBar.setBackground(bar);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams((int) px(3), (int) px(13)); bl.rightMargin = (int) px(10);
        top.addView(sportBar, bl);
        LinearLayout kw = new LinearLayout(h); kw.setOrientation(LinearLayout.VERTICAL);
        sportKicker = text(12, 500, 0xB3FFFFFF, 0.22f); sportKicker.setSingleLine(true); sportKicker.setAllCaps(true);
        kw.addView(sportKicker);
        sportWhen = text(12, 500, 0x99FFFFFF, 0.12f); sportWhen.setSingleLine(true);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2); wl.topMargin = (int) px(4);
        kw.addView(sportWhen, wl);
        top.addView(kw, new LinearLayout.LayoutParams(0, -2, 1));
        sportPanel.addView(top, new LinearLayout.LayoutParams(-1, -2)); // a wrap-width row clipped the caps kicker
        sportHead = text(34, 300, 0xFFFFFFFF, -0.01f); sportHead.setSingleLine(true); sportHead.setIncludeFontPadding(false);
        sportHead.setEllipsize(TextUtils.TruncateAt.END); sportHead.setMaxWidth((int) px(820));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2); hl.topMargin = (int) px(8);
        sportPanel.addView(sportHead, hl);
        sportSub = text(12, 500, 0x99FFFFFF, 0.12f); sportSub.setSingleLine(true);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.topMargin = (int) px(12);
        sportPanel.addView(sportSub, sl);
        sportDots = new LinearLayout(h);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2); dl.topMargin = (int) px(8);
        sportPanel.addView(sportDots, dl);
        LayoutParams lp = new LayoutParams((int) px(840), -2);
        lp.leftMargin = (int) px(60); lp.topMargin = (int) Math.max(px(150), headerBottom + px(14));
        addView(sportPanel, lp);
    }

    void buildGrid() {
        gridFrame = new FrameLayout(h); gridFrame.setClipChildren(true);
        gridH = H - gridTop;
        LayoutParams fl = new LayoutParams((int) (W - px(112)), (int) gridH); fl.leftMargin = (int) px(56); fl.topMargin = (int) gridTop;
        addView(gridFrame, fl);
        gridContent = new FrameLayout(h); gridContent.setClipChildren(false);
        gridFrame.addView(gridContent, new FrameLayout.LayoutParams(-1, -2));
        float inner = W - px(112) - px(20);
        cell = inner / COLS;
        tileW = Math.max(px(80), Math.min(px("kids".equals(variant) ? 216 : 180), (cell - px(12)) / FOCUS_SCALE)); // Kids: bigger tiles
        tileH = tileW * 101f / 180f;
        itemH = tileH + px(45);
        dockRowH = itemH + px(18);
        padTop = gridH - dockRowH - px(30);
        band = new View(h);
        glass = new Glass(h, u);
        glass.setAlpha(0f);
        libPill = text(15, 500, 0xFFFFFFFF, 0.01f);
        libPill.setText(I18n.get(lang, "tv.clean_library")); libPill.setGravity(Gravity.CENTER);
        Drawable d = h.getDrawable(R.drawable.clean_ic_apps).mutate(); int s = (int) px(20); d.setBounds(0, 0, s, s);
        libPill.setCompoundDrawablesRelative(d, null, null, null); libPill.setCompoundDrawablePadding((int) px(9));
        libPill.setPadding((int) px(16), 0, (int) px(20), 0);
        stylePill(libPill, false);
        lastPill = text(15, 500, 0xFFFFFFFF, 0.01f);
        lastPill.setGravity(Gravity.CENTER); lastPill.setSingleLine(true); lastPill.setEllipsize(TextUtils.TruncateAt.END); lastPill.setMaxWidth((int) px(320));
        Drawable pd = h.getDrawable(R.drawable.ic_play).mutate(); pd.setBounds(0, 0, s, s);
        lastPill.setCompoundDrawablesRelative(pd, null, null, null); lastPill.setCompoundDrawablePadding((int) px(9));
        lastPill.setPadding((int) px(16), 0, (int) px(20), 0); lastPill.setVisibility(GONE);
        lastPill.setOnClickListener(v -> openLast());
        libPill.setOnClickListener(v -> openLibrary());
        stylePill(lastPill, false);
        foot = new LinearLayout(h); foot.setClipChildren(false); foot.setClipToPadding(false);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(-2, (int) px(42)); a.rightMargin = (int) px(18);
        foot.addView(lastPill, a); foot.addView(libPill, new LinearLayout.LayoutParams(-2, (int) px(42)));
    }

    /** "Continue watching · channel": the channel watched last, one press away. */
    void showLast() {
        last = h.kids() || h.guest() ? null : LiveTv.lastWatched(h);
        if (last == null) { onLast = false; lastPill.setVisibility(GONE); return; }
        String s = I18n.get(lang, "tv.v2_continue") + "  ·  " + last.getName();
        if (!s.contentEquals(lastPill.getText())) lastPill.setText(s);
        lastPill.setVisibility(VISIBLE);
    }

    void openLast() { if (last != null) h.start(new android.content.Intent(h, LiveTv.class).putExtra("url", last.getChannel().getUrl())); }

    // ------------------------------------------------------------------ apps

    /** The home apps (Home's dock list) in their saved order. Called whenever Home reloads its apps. */
    void setApps(List<Home.App> dock) {
        String keep = index < apps.size() && area == GRID ? apps.get(index).a.pkg : null;
        apps.clear();
        for (Home.App a : dock) { App x = new App(); x.a = a; x.color = vivid(a); apps.add(x); }
        gridContent.removeAllViews(); cards.clear(); names.clear();
        gridContent.addView(band, new FrameLayout.LayoutParams(1, 1));
        padTop = gridH - dockRowH - px(plain && rows() <= 1 ? 72 : 30); // one row and no big name above it: room for the whole App library pill
        float bandL = Float.MAX_VALUE, bandR = 0, bandT = 0, bandB = 0;
        float radius = px(16) * Math.min(1f, tileW / px(180));
        for (int i = 0; i < apps.size(); i++) {
            App x = apps.get(i);
            FrameLayout card = new FrameLayout(h);
            GradientDrawable bg = new GradientDrawable(); bg.setColor(0xFF1C1C1E); bg.setCornerRadius(radius);
            card.setBackground(bg);
            ImageView img = new ImageView(h); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (x.a.banner != null) img.setImageDrawable(x.a.banner.getConstantState() == null ? x.a.banner : x.a.banner.getConstantState().newDrawable(h.getResources()));
            card.addView(img, new FrameLayout.LayoutParams(-1, -1));
            card.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius); } });
            card.setClipToOutline(true);
            if (x.a.module != null) card.addView(Ui.installBadge(h, lang, px(10)), new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END)); // not on the TV yet
            float cx = cellX(i), cy = cardY(i);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) tileW, (int) tileH);
            lp.leftMargin = (int) cx; lp.topMargin = (int) cy;
            final int idx = i;
            card.setOnClickListener(v -> { focusGrid(idx, true); launch(idx); });
            card.setOnLongClickListener(v -> { focusGrid(idx, true); appMenu(idx); return true; });
            gridContent.addView(card, lp);
            cards.add(card);
            TextView nm = text(14, 500, 0xF2FFFFFF, 0.02f);
            nm.setText(x.a.label); nm.setGravity(Gravity.CENTER); nm.setSingleLine(true); nm.setEllipsize(TextUtils.TruncateAt.END); nm.setIncludeFontPadding(false);
            nm.setAlpha(0f); nm.setTranslationY(-px(6));
            if (x.a.real == null || x.a.builtin) nm.setVisibility(View.GONE); // the drawn banner already carries the name
            FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams((int) (tileW * 1.2f), (int) px(22));
            nl.leftMargin = (int) (cx - tileW * 0.1f); nl.topMargin = (int) (cy + tileH + px(7) + tileH * (FOCUS_SCALE - 1) / 2);
            gridContent.addView(nm, nl);
            nm.setAlpha(0f); nm.setTranslationY(-px(6)); // shown when its tile is focused
            names.add(nm);
            if (i < COLS) { bandL = Math.min(bandL, cx); bandR = Math.max(bandR, cx + tileW); bandT = cy; bandB = cy + tileH; }
        }
        // the dock band: a dark rounded slab behind the first row (DockDecoration: 22 u at the sides, 14 u above and below)
        if (!apps.isEmpty()) {
            float side = Math.max(0f, Math.min(px(22), bandL - px(1)));
            GradientDrawable b = new GradientDrawable(); b.setColor(own != null ? Ui.a(own.getGlass() ? 0xB3 : 0xFF, own.getSurface()) : light ? 0xE6FFFFFF : 0xD9141416); b.setCornerRadius(own != null ? px(own.getRadius() / 2f + 8) : px(26)); b.setStroke(Math.max(1, (int) px(1)), light ? 0x14000000 : 0x1FFFFFFF);
            band.setBackground(b);
            FrameLayout.LayoutParams bl = (FrameLayout.LayoutParams) band.getLayoutParams();
            bl.width = (int) (bandR - bandL + 2 * side); bl.height = (int) (bandB - bandT + 2 * px(14));
            bl.leftMargin = (int) (bandL - side); bl.topMargin = (int) (bandT - px(14));
            band.setLayoutParams(bl);
            band.setVisibility(VISIBLE);
        } else band.setVisibility(GONE);
        // App library pill, centred in its own 84 u row after the last row
        int rows = rows();
        float libTop = padTop + dockRowH + Math.max(0, rows - 1) * itemH;
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, (int) px(42), Gravity.CENTER_HORIZONTAL);
        ll.topMargin = (int) (libTop + px(21));
        gridContent.addView(foot, ll);
        FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) gridContent.getLayoutParams();
        cl.height = (int) (libTop + px(84) + px(40));
        gridContent.setLayoutParams(cl);
        gridContent.addView(glass, new FrameLayout.LayoutParams((int) (tileW * FOCUS_SCALE + px(12)), (int) (tileH * FOCUS_SCALE + px(12))));
        glass.setRadius(radius * FOCUS_SCALE);
        if (keep != null) for (int i = 0; i < apps.size(); i++) if (apps.get(i).a.pkg.equals(keep)) { index = i; break; }
        if (apps.isEmpty() && area == GRID) area = LIB;
        index = Math.max(0, Math.min(index, apps.size() - 1));
        post(() -> render(false));
    }

    int rows() { return (apps.size() + COLS - 1) / COLS; }
    /** A single short row sits in the middle, over the App library pill. */
    float cellX(int i) { return px(10) + (i % COLS) * cell + (cell - tileW) / 2f + (apps.size() < COLS ? (COLS - apps.size()) * cell / 2f : 0); }
    float itemTop(int i) { int r = i / COLS; return r == 0 ? padTop + px(6) : padTop + dockRowH + (r - 1) * itemH; }
    float cardY(int i) { return itemTop(i) + px(8); }

    // ------------------------------------------------------------------ focus and drawing

    void render(boolean animate) {
        long d = animate && Ui.motion(h) > 0 ? 220 : 0;
        for (int i = 0; i < pillViews.size(); i++) stylePill(pillViews.get(i), area == TOP && pillIndex == i && menu == null);
        for (int i = 0; i < pillViews.size(); i++) {
            View p = pillViews.get(i).getParent() instanceof FrameLayout ? (View) pillViews.get(i).getParent() : pillViews.get(i);
            boolean f = area == TOP && pillIndex == i;
            if (p != pillViews.get(i) && avatar.getImageTintList() != null) avatar.setImageTintList(Ui.tint(pillViews.get(i).getCurrentTextColor())); // no photo: the drawn figure follows its pill
            if (turned(p, f)) p.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(d / 2).start();
        }
        for (TextView t : new TextView[]{libPill, lastPill}) {
            boolean f = area == LIB && (t == lastPill) == onLast;
            stylePill(t, f);
            if (turned(t, f)) t.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(d / 2).start();
        }
        for (int i = 0; i < cards.size(); i++) {
            boolean f = area == GRID && i == index;
            View c = cards.get(i);
            if (turned(c, f)) c.animate().scaleX(f ? FOCUS_SCALE : 1f).scaleY(f ? FOCUS_SCALE : 1f).translationZ(f ? px(6) : 0).setDuration(d == 0 ? 0 : 160).start();
            TextView n = names.get(i);
            boolean show = f && i >= COLS; // the dock's name is the big title above it, or only on its tile
            if (turned(n, show)) n.animate().alpha(show ? 1f : 0f).translationY(show ? 0 : -px(6)).setDuration(d == 0 ? 0 : 200).start();
        }
        // scroll: the dock parks on its line; a lower row (or the library pill) scrolls just into view with its glass
        float target = scroll;
        if (area == GRID && index < COLS) target = 0;
        else if (area == GRID || area == LIB) {
            float top = area == LIB ? padTop + dockRowH + Math.max(0, rows() - 1) * itemH : itemTop(index);
            float bottom = top + (area == LIB ? px(66) : itemH) + px(6);
            if (bottom - target > gridH) target = bottom - gridH;
            if (top - px(12) - target < 0) target = top - px(12);
            target = Math.max(0, target);
        }
        if (target != scroll) { scroll = target; gridContent.animate().translationY(-scroll).setDuration(d).setInterpolator(new DecelerateInterpolator()).start(); }
        // Game Day sits where the scrolled grid goes: out of the way while a lower row is up
        if (sportPanel != null) sportPanel.animate().alpha(scroll > 0 ? 0f : 1f).setDuration(d == 0 ? 0 : 180).start();
        // glass highlight
        if (area == GRID && index < cards.size()) {
            float gw = tileW * FOCUS_SCALE + px(12), gh = tileH * FOCUS_SCALE + px(12);
            float x = cellX(index) + tileW / 2 - gw / 2, y = cardY(index) + tileH / 2 - gh / 2;
            if (glass.getAlpha() == 0f || d == 0) { glass.animate().cancel(); glass.setTranslationX(x); glass.setTranslationY(y); glass.animate().alpha(1f).setDuration(d == 0 ? 0 : 180).start(); }
            else glass.animate().translationX(x).translationY(y).alpha(1f).setDuration(d).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        } else glass.animate().alpha(0f).setDuration(d == 0 ? 0 : 150).start();
        // the big title above the dock and the glow in the app's colour
        if (area == GRID && index < apps.size()) {
            App x = apps.get(index);
            if (!plain) glow(x.color, d);
            boolean dockApp = index < COLS && !plain;
            if (dockApp) {
                heroName.measure(0, 0);
                float y = gridTop + cardY(index) - scrollFor(index) - px(14) - px(26) - heroName.getMeasuredHeight();
                boolean changed = !x.a.label.contentEquals(heroName.getText());
                heroName.setText(x.a.label);
                heroName.setY(y);
                if (changed && d > 0) { heroName.setAlpha(0f); heroName.setTranslationX(px(12)); heroName.animate().alpha(1f).translationX(0).setDuration(260).start(); }
                else heroName.animate().alpha(1f).translationX(0).setDuration(d).start();
            } else heroName.animate().alpha(0f).setDuration(d == 0 ? 0 : 150).start();
        } else if (area != TOP) heroName.animate().alpha(0f).setDuration(d == 0 ? 0 : 150).start();
        if (area == GRID) lastGrid = index;
    }

    /** Views currently raised or shown. A move of the focus changes two tiles; animating all of them (a hundred on a full
     *  TV) cost most of the frame on slow boxes. */
    private final java.util.Set<View> raised = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private boolean turned(View v, boolean on) { return on ? raised.add(v) : raised.remove(v); }

    float scrollFor(int i) { return i < COLS ? 0 : scroll; }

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
        if (menu != null) return menu.key(k, e);
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: move(0, -1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: move(0, 1); return true;
            case KeyEvent.KEYCODE_DPAD_UP: move(-1, 0); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: move(1, 0); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() == 0) { longFired = false; e.startTracking(); }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (area != GRID || index >= COLS) { area = GRID; index = Math.min(lastGrid % COLS, Math.max(0, apps.size() - 1)); render(true); }
                else if (h.runsAsApp()) h.finish();
                return true;
            case KeyEvent.KEYCODE_ALL_APPS: openLibrary(); return true;
            case KeyEvent.KEYCODE_MENU: h.openControl(); return true;
        }
        return false;
    }

    boolean keyLong(int k) {
        if (k != KeyEvent.KEYCODE_DPAD_CENTER && k != KeyEvent.KEYCODE_ENTER) return false;
        longFired = true;
        if (library != null) { library.hold(); return true; }
        if (menu == null && area == GRID && index < apps.size()) appMenu(index);
        return true;
    }

    boolean keyUp(int k, KeyEvent e) {
        if (k != KeyEvent.KEYCODE_DPAD_CENTER && k != KeyEvent.KEYCODE_ENTER) return false;
        if (longFired || e.isCanceled()) { longFired = false; return true; }
        if (library != null) { library.press(); return true; }
        if (menu != null) { menu.press(); return true; }
        if (area == TOP && pillIndex < pillActions.size()) pillActions.get(pillIndex).run();
        else if (area == LIB) { if (onLast) openLast(); else openLibrary(); }
        else if (area == GRID && index < apps.size()) launch(index);
        return true;
    }

    void move(int dr, int dc) {
        if (area == TOP) {
            if (dr > 0) { area = apps.isEmpty() ? LIB : GRID; index = nearestDockTo(pillViews.get(pillIndex)); }
            else if (dc != 0) pillIndex = Math.max(0, Math.min(pillViews.size() - 1, pillIndex + dc));
            render(true); return;
        }
        if (area == LIB) {
            if (dc != 0) onLast = dc < 0 && last != null;
            if (dr < 0 && !apps.isEmpty()) { area = GRID; index = Math.min(apps.size() - 1, (rows() - 1) * COLS + Math.min(lastGrid % COLS, (apps.size() - 1) % COLS)); }
            render(true); return;
        }
        int r = index / COLS, c = index % COLS;
        if (dc != 0) {
            int nc = c + dc;
            if (nc >= 0 && nc < COLS && index + dc < apps.size()) index += dc;
        } else if (dr < 0) {
            if (r == 0) { area = TOP; pillIndex = nearestPillTo(index); }
            else index -= COLS;
        } else if (dr > 0) {
            if (r < rows() - 1) index = Math.min(apps.size() - 1, index + COLS);
            else { area = LIB; onLast = false; }
        }
        render(true);
    }

    int nearestPillTo(int tile) {
        float x = px(56) + cellX(tile) + tileW / 2;
        int best = pillViews.size() - 1; float bd = Float.MAX_VALUE;
        for (int i = 0; i < pillViews.size(); i++) {
            View p = pillViews.get(i).getParent() instanceof FrameLayout ? (View) pillViews.get(i).getParent() : pillViews.get(i);
            int[] loc = new int[2]; p.getLocationInWindow(loc);
            float dd = Math.abs(loc[0] + p.getWidth() / 2f - x);
            if (dd < bd) { bd = dd; best = i; }
        }
        return best;
    }

    int nearestDockTo(View pill) {
        View p = pill.getParent() instanceof FrameLayout ? (View) pill.getParent() : pill;
        int[] loc = new int[2]; p.getLocationInWindow(loc);
        float x = loc[0] + p.getWidth() / 2f - px(56);
        int best = 0; float bd = Float.MAX_VALUE;
        for (int i = 0; i < Math.min(COLS, apps.size()); i++) { float dd = Math.abs(cellX(i) + tileW / 2 - x); if (dd < bd) { bd = dd; best = i; } }
        return best;
    }

    void launch(int i) { App x = apps.get(i); h.launch(x.a.launch, x.a, null); }

    /** Home's app menu (move, remove from Home, app info) for this app. */
    void appMenu(int i) {
        int di = h.dock.indexOf(apps.get(i).a);
        if (di < 0) return;
        h.row = 0; h.col = di;
        h.openAppMenu();
    }

    /** Back to the Home screen (Home button, profile change): menus close, focus returns to the dock. */
    void home() {
        closeMenu(); closeLibrary();
        area = apps.isEmpty() ? LIB : GRID; index = Math.min(lastGrid % COLS, Math.max(0, apps.size() - 1));
        render(false);
    }

    // ------------------------------------------------------------------ clock, date, weather, prayer, sports

    void refresh() {
        android.content.SharedPreferences c = Cfg.p(h);
        TimeZone tz = Prayer.tz(h);
        Locale loc = Locale.forLanguageTag(lang);
        Calendar now = Calendar.getInstance(tz);
        boolean greetOn = c.getBoolean("min_greet", true);
        String name = h.guest() || h.kids() ? "" : Cfg.s(h, "user_name", R.string.user_name);
        String hello = "kids".equals(variant) ? I18n.get(lang, "tv.greet_kids") : I18n.greeting(lang, now.get(Calendar.HOUR_OF_DAY));
        greet.setText(name.isEmpty() || "kids".equals(variant) ? hello : hello + ", " + name);
        greet.setVisibility(greetOn ? VISIBLE : INVISIBLE);
        if (lastPill != null) showLast();
        String pat = Acct.clockPattern(h, false);
        boolean twelve = pat.contains("h") && !pat.contains("H");
        SimpleDateFormat cf = new SimpleDateFormat(pat.replace("a", "").trim(), loc); cf.setTimeZone(tz);
        clock.setText(cf.format(now.getTime()));
        if (twelve) { SimpleDateFormat af = new SimpleDateFormat("a", Locale.US); af.setTimeZone(tz); ampm.setText(af.format(now.getTime())); ampm.setVisibility(VISIBLE); }
        else ampm.setVisibility(GONE);
        SimpleDateFormat df = new SimpleDateFormat("EEEE  d MMMM", loc); df.setTimeZone(tz);
        date.setText(df.format(now.getTime()));
        String hj = c.getBoolean("min_hijri", true) ? Hijri.today(lang, tz) : "";
        hijri.setText(hj); hijri.setVisibility(hj.isEmpty() ? GONE : VISIBLE);
        JSONObject cur = h.weather == null || !c.getBoolean("min_weather", true) ? null : h.weather.optJSONObject("current");
        String w = cur == null ? "" : Math.round(cur.optDouble("temperature_2m")) + "°  " + Weather.text(h, cur.optInt("weather_code"));
        Object[] n = c.getBoolean("min_prayer", true) ? Prayer.next(h) : null;
        String p = n == null ? "" : h.prayerLine() + "  ·  " + Prayer.countdown(h, (Long) n[1]);
        stats.setText(w.isEmpty() ? p : p.isEmpty() ? w : w + "     " + p);
        stats.setVisibility(stats.getText().length() == 0 ? GONE : VISIBLE);
        if (wifiPill != null) wifiPill.setText(wifiLabel());
        sports();
    }

    List<Sports.Game> games = new ArrayList<>();
    int gameTurn;
    final Runnable gameTick = () -> { gameTurn++; showGame(); scheduleGame(); };

    /** Football first: the next matches lead, each with the channel it airs on; the other games follow. */
    private List<Sports.Game> gameList() {
        List<Sports.Game> out = new ArrayList<>();
        for (tech.kousozo.tahoetv.core.Football.Match m : Bola.lead(h, 4)) {
            Sports.Game g = new Sports.Game(); g.league = m.getLeague(); g.home = m.getHome(); g.away = m.getAway(); g.homeScore = g.awayScore = ""; g.event = m.getName(); g.at = m.getAt();
            g.place = Bola.place(h, Bola.where(h, m)); out.add(g);
        }
        for (Sports.Game g : Sports.cached(h)) if (g.done || out.isEmpty() || !out.get(0).league.equals(g.league)) out.add(g);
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
        if (!gameShown || was.size() != games.size()) { showGame(); scheduleGame(); }
    }
    boolean gameShown;

    void scheduleGame() { removeCallbacks(gameTick); if (games.size() > 1) postDelayed(gameTick, 12_000); }

    void showGame() {
        gameShown = !games.isEmpty();
        if (games.isEmpty()) { sportPanel.setVisibility(GONE); return; }
        Sports.Game g = games.get(gameTurn % games.size());
        sportKicker.setText(g.league + "  ·  " + I18n.get(lang, g.done ? "tv.sport_result" : g.at <= System.currentTimeMillis() ? "tv.mh_live" : "tv.sport_next")); // kicked off, no result yet
        String when = Sports.when(lang, g.at, Prayer.tz(h));
        sportWhen.setText(when); sportWhen.setVisibility(when.isEmpty() ? GONE : VISIBLE);
        boolean teams = !g.home.isEmpty() && !g.away.isEmpty();
        String head = !teams ? g.event : g.done && !g.homeScore.isEmpty() ? g.home + "  " + g.homeScore + " – " + g.awayScore + "  " + g.away : g.home + "  vs  " + g.away;
        sportHead.setText(head);
        sportSub.setText(g.place); sportSub.setVisibility(g.place.isEmpty() ? GONE : VISIBLE);
        sportBar.getLayoutParams().height = (int) px(when.isEmpty() ? 13 : 30); sportBar.requestLayout();
        sportDots.removeAllViews();
        int count = Math.min(games.size(), 8);
        for (int i = 0; i < count && games.size() > 1; i++) {
            View dot = new View(h);
            GradientDrawable g2 = new GradientDrawable(); g2.setShape(GradientDrawable.OVAL); g2.setColor(ink(i == gameTurn % games.size() ? 0xE6FFFFFF : 0x4DFFFFFF));
            dot.setBackground(g2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) px(6), (int) px(6)); lp.rightMargin = (int) px(6);
            sportDots.addView(dot, lp);
        }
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

    // ------------------------------------------------------------------ drop-down menus (Inputs, Settings)

    void openMenu(int kind) {
        closeMenu();
        View anchor = kind == Menu.INPUTS ? inputsPill : settingsPill;
        if (anchor == null) return;
        menu = new Menu(this, kind, anchor);
        render(true);
    }

    void closeMenu() {
        if (menu == null) return;
        removeView(menu.panel);
        menu = null;
        render(true);
    }

    static final class Menu {
        static final int INPUTS = 0, SETTINGS = 1;
        final CleanHome c; final LinearLayout panel; final List<LinearLayout> rows = new ArrayList<>(); final List<Runnable> acts = new ArrayList<>();
        int sel;

        Menu(CleanHome c, int kind, View anchor) {
            this.c = c;
            float u = c.u;
            panel = new LinearLayout(c.h); panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding((int) (6 * u), (int) (6 * u), (int) (6 * u), (int) (6 * u));
            GradientDrawable bg = panelBack(c);
            panel.setBackground(bg); panel.setElevation(12 * u);
            String lang = c.lang;
            if (kind == SETTINGS) {
                row(R.drawable.ic_settings, I18n.get(lang, "tv.clean_tv_settings"), "", () -> c.h.start(new Intent(android.provider.Settings.ACTION_SETTINGS)));
                row(R.drawable.clean_ic_picture, I18n.get(lang, "tv.clean_picture"), "", () -> c.h.start(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)));
                row(R.drawable.ic_wifi, I18n.get(lang, "tv.clean_network"), "", () -> c.h.openSheet(new Sheets.Popup(c.h, Sheets.Popup.WIFI)));
                row(R.drawable.clean_ic_apps, I18n.get(lang, "tv.clean_apps"), "", () -> c.h.start(new Intent(android.provider.Settings.ACTION_APPLICATION_SETTINGS)));
                row(R.drawable.clean_ic_home_settings, I18n.get(lang, "tv.clean_launcher"), "", () -> c.h.openSheet(new Pengaturan(c.h)));
            } else {
                for (Inputs.Input in : Inputs.list(c.h)) {
                    String st = in.state == TvInputManager.INPUT_STATE_CONNECTED ? I18n.get(lang, "tv.clean_connected") : "";
                    row(in.hdmi ? R.drawable.clean_ic_input : R.drawable.clean_ic_av, in.label, st, () -> Inputs.open(c.h, in.id));
                }
                if (rows.isEmpty()) row(R.drawable.clean_ic_input, I18n.get(lang, "tv.clean_no_inputs"), "", () -> {});
            }
            int w = (int) (220 * u);
            for (LinearLayout r : rows) { r.measure(0, 0); w = Math.max(w, r.getMeasuredWidth() + (int) (12 * u)); }
            int[] a = new int[2], me = new int[2];
            anchor.getLocationInWindow(a); c.getLocationInWindow(me);
            LayoutParams lp = new LayoutParams(w, -2);
            lp.leftMargin = Math.max((int) (12 * u), a[0] - me[0] + anchor.getWidth() - w);
            lp.topMargin = a[1] - me[1] + anchor.getHeight() + (int) (6 * u);
            c.addView(panel, lp);
            panel.setAlpha(0f); panel.setScaleY(0.92f); panel.setPivotY(0);
            panel.animate().alpha(1f).scaleY(1f).setDuration(Ui.motion(c.h) > 0 ? 160 : 0).start();
            paint();
        }

        void row(int icon, String title, String status, Runnable act) {
            float u = c.u;
            LinearLayout r = new LinearLayout(c.h); r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding((int) (12 * u), 0, (int) (12 * u), 0);
            ImageView i = new ImageView(c.h); i.setImageResource(icon);
            r.addView(i, new LinearLayout.LayoutParams((int) (20 * u), (int) (20 * u)));
            TextView t = c.text(15, 500, 0xFFFFFFFF, 0f); t.setText(title); t.setSingleLine(true); t.setTag("t");
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); tl.leftMargin = (int) (10 * u); tl.rightMargin = (int) (12 * u);
            r.addView(t, tl);
            if (!status.isEmpty()) {
                View dot = new View(c.h); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(0xFF34C759); dot.setBackground(g);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams((int) (7 * u), (int) (7 * u)); dl.rightMargin = (int) (8 * u);
                r.addView(dot, dl);
                TextView s = c.text(11, 400, 0x73FFFFFF, 0.04f); s.setText(status); s.setTag("s");
                r.addView(s);
            }
            panel.addView(r, new LinearLayout.LayoutParams(-1, (int) (42 * u)));
            rows.add(r); acts.add(act);
            final int idx = rows.size() - 1;
            r.setClickable(true);
            r.setOnClickListener(v -> { sel = idx; press(); });
        }

        void paint() {
            float u = c.u;
            for (int i = 0; i < rows.size(); i++) {
                boolean f = i == sel;
                LinearLayout r = rows.get(i);
                GradientDrawable g = new GradientDrawable(); g.setCornerRadius(13 * u); g.setColor(f ? 0xF5FFFFFF : 0);
                r.setBackground(g);
                int col = f ? 0xFF111111 : 0xFFFFFFFF;
                ((ImageView) r.getChildAt(0)).setImageTintList(Ui.tint(col));
                TextView t = r.findViewWithTag("t"); t.setTextColor(col); t.setShadowLayer(0, 0, 0, 0); // the menu has its own solid panel
                TextView s = r.findViewWithTag("s"); if (s != null) s.setTextColor(f ? 0xE6111111 : 0x73FFFFFF);
            }
        }

        boolean key(int k, KeyEvent e) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_UP: if (sel > 0) { sel--; paint(); } else c.closeMenu(); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (sel < rows.size() - 1) { sel++; paint(); } return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_BACK: c.closeMenu(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (e.getRepeatCount() == 0) e.startTracking(); return true;
            }
            return true;
        }

        void press() { Runnable r = acts.get(sel); c.closeMenu(); r.run(); }
    }

    // ------------------------------------------------------------------ App library

    void openLibrary() {
        closeMenu();
        if (library != null) return;
        library = new Library(this);
    }

    void closeLibrary() {
        if (library == null) return;
        removeView(library.panel);
        library = null;
        render(true);
    }

    /** Every app on the TV in one horizontal shelf: OK adds an app to Home or takes it off, holding OK opens it. */
    static final class Library {
        final CleanHome c; final LinearLayout panel; final FrameLayout shelf; final LinearLayout list;
        final List<Home.App> all = new ArrayList<>(); final List<LinearLayout> items = new ArrayList<>();
        final Glass hl; final TextView count;
        int sel; float shift;
        final float cw, ch;

        Library(CleanHome c) {
            this.c = c;
            float u = c.u;
            cw = 132 * u; ch = 170 * u;
            all.addAll(c.h.all);
            panel = new LinearLayout(c.h); panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding((int) (12 * u), (int) (8 * u), (int) (12 * u), (int) (12 * u));
            GradientDrawable bg = panelBack(c);
            panel.setBackground(bg); panel.setElevation(16 * u);
            LinearLayout head = new LinearLayout(c.h); head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding((int) (12 * u), (int) (4 * u), (int) (8 * u), (int) (4 * u));
            TextView title = c.rawText(22, 500, 0xFFFFFFFF, 0f); title.setText(I18n.get(c.lang, "tv.clean_library"));
            head.addView(title, new LinearLayout.LayoutParams(0, (int) (36 * u), 1));
            count = c.rawText(13, 400, 0xA6FFFFFF, 0f); count.setPadding(0, 0, (int) (12 * u), 0);
            head.addView(count);
            panel.addView(head, new LinearLayout.LayoutParams(-1, (int) (44 * u)));
            TextView hint = c.rawText(13, 400, 0xBBFFFFFF, 0f); hint.setText(I18n.get(c.lang, "tv.clean_lib_hint"));
            hint.setPadding((int) (12 * u), 0, (int) (12 * u), (int) (6 * u));
            panel.addView(hint, new LinearLayout.LayoutParams(-1, (int) (26 * u)));
            shelf = new FrameLayout(c.h); shelf.setClipChildren(true);
            list = new LinearLayout(c.h); list.setPadding((int) (10 * u), (int) (8 * u), (int) (10 * u), (int) (8 * u)); list.setClipChildren(false);
            shelf.addView(list, new FrameLayout.LayoutParams(-2, -1));
            hl = new Glass(c.h, u); hl.setRadius(20 * u);
            for (Home.App a : all) item(a);
            shelf.addView(hl, new FrameLayout.LayoutParams((int) (144 * u), (int) (180 * u)));
            panel.addView(shelf, new LinearLayout.LayoutParams(-1, 0, 1));
            int w = (int) Math.min(800 * u, c.W - 64 * u);
            LayoutParams lp = new LayoutParams(w, (int) (280 * u), Gravity.CENTER);
            c.addView(panel, lp);
            panel.setAlpha(0f); panel.setScaleX(0.96f); panel.setScaleY(0.96f);
            panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Ui.motion(c.h) > 0 ? 180 : 0).start();
            count.setText(I18n.get(c.lang, "tv.clean_lib_count", String.valueOf(all.size())));
            for (int i = 0; i < all.size(); i++) if (onHome(all.get(i))) continue; else { sel = i; break; }
            paint(false);
        }

        void item(Home.App a) {
            float u = c.u;
            LinearLayout it = new LinearLayout(c.h); it.setOrientation(LinearLayout.VERTICAL); it.setGravity(Gravity.CENTER_HORIZONTAL);
            it.setPadding((int) (10 * u), (int) (12 * u), (int) (10 * u), (int) (10 * u));
            ImageView icon = new ImageView(c.h);
            Drawable raw = HomeDock.rawIcon(c.h, c.h.getPackageManager(), a); icon.setImageDrawable(raw != null ? raw : a.banner);
            it.addView(icon, new LinearLayout.LayoutParams((int) (60 * u), (int) (60 * u)));
            TextView name = c.rawText(15, 500, 0xFFFFFFFF, 0f); name.setText(a.label); name.setGravity(Gravity.CENTER); name.setMaxLines(2); name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, (int) (44 * u)); nl.topMargin = (int) (10 * u);
            it.addView(name, nl);
            TextView st = c.rawText(11, 400, 0xBBFFFFFF, 0f); st.setGravity(Gravity.CENTER); st.setTag("st");
            it.addView(st, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) cw, (int) ch);
            lp.leftMargin = lp.rightMargin = (int) (6 * u); lp.topMargin = lp.bottomMargin = (int) (2 * u);
            list.addView(it, lp);
            items.add(it);
            final int idx = items.size() - 1;
            it.setClickable(true);
            it.setOnClickListener(v -> { sel = idx; press(); });
        }

        /** By package: populate() makes new App objects after every dock change. */
        boolean onHome(Home.App a) { for (Home.App d : c.h.dock) if (d.pkg.equals(a.pkg)) return true; return false; }

        void paint(boolean animate) {
            float u = c.u;
            for (int i = 0; i < items.size(); i++) {
                boolean home = onHome(all.get(i));
                LinearLayout it = items.get(i);
                GradientDrawable g = new GradientDrawable(); g.setColor(home ? 0x1475BBA4 : 0x0CFFFFFF); g.setCornerRadius(18 * u); g.setStroke(Math.max(1, (int) u), 0x18FFFFFF);
                it.setBackground(g);
                ((TextView) it.findViewWithTag("st")).setText(I18n.get(c.lang, home ? "tv.clean_on_home" : "tv.clean_add"));
                ((TextView) it.findViewWithTag("st")).setTextColor(home ? 0xFF70D9A0 : 0xBBFFFFFF);
            }
            if (items.isEmpty()) return;
            float step = cw + 12 * u;
            float viewW = shelf.getWidth() > 0 ? shelf.getWidth() : Math.min(800 * u, c.W - 64 * u) - 24 * u;
            float x = 10 * u + 6 * u + sel * step;
            if (x - shift + cw + 16 * u > viewW) shift = x + cw + 16 * u - viewW;
            if (x - shift < 16 * u) shift = Math.max(0, x - 16 * u);
            long d = animate && Ui.motion(c.h) > 0 ? 200 : 0;
            list.animate().translationX(-shift).setDuration(d).setInterpolator(new DecelerateInterpolator()).start();
            hl.animate().translationX(x - shift - 6 * u).translationY(8 * u + 2 * u - 5 * u).setDuration(d).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }

        boolean key(int k, KeyEvent e) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (sel > 0) { sel--; paint(true); } return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (sel < items.size() - 1) { sel++; paint(true); } return true;
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ALL_APPS: c.closeLibrary(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (e.getRepeatCount() == 0) { c.longFired = false; e.startTracking(); } return true;
            }
            return true;
        }

        /** OK: on Home or off it. The home list is Home's dock, saved the same way its own menu saves it. */
        void press() {
            if (sel >= all.size()) return;
            Home.App a = all.get(sel);
            List<String> pk = new ArrayList<>();
            for (Home.App d : c.h.dock) pk.add(d.pkg);
            if (pk.contains(a.pkg)) { if (pk.size() > 1) pk.remove(a.pkg); }
            else pk.add(a.pkg);
            HomeDock.saveDock(c.h, pk);
            c.h.ui.postDelayed(() -> paint(false), 400);
        }

        void hold() {
            if (sel >= all.size()) return;
            Home.App a = all.get(sel);
            c.closeLibrary();
            c.h.launch(a.launch, a, null);
        }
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
        static final class Input { String id, label; boolean hdmi; int state; }

        static boolean any(Context c) { return !list(c).isEmpty(); }

        static List<Input> list(Context c) {
            List<Input> out = new ArrayList<>();
            try {
                TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
                if (tim == null) return out;
                for (TvInputInfo info : tim.getTvInputList()) {
                    if (!info.isPassthroughInput() || info.isHidden(c) || info.getParentId() != null) continue;
                    Input in = new Input();
                    in.id = info.getId();
                    in.hdmi = info.getType() == TvInputInfo.TYPE_HDMI;
                    CharSequence l = info.loadLabel(c);
                    String label = l == null ? info.getId() : l.toString();
                    if (in.hdmi && !label.toUpperCase(Locale.ROOT).contains("HDMI")) label = "HDMI " + label;
                    CharSequence custom = info.loadCustomLabel(c);
                    if (custom != null && custom.length() > 0 && !"null".equals(custom.toString()) && !custom.toString().equals(label)) label = custom + " · " + label;
                    in.label = label;
                    in.state = in.hdmi ? tim.getInputState(in.id) : -1;
                    out.add(in);
                }
            } catch (RuntimeException ignored) {}
            return out;
        }

        static void open(Home h, String id) {
            android.net.Uri uri = TvContract.buildChannelUriForPassthroughInput(id);
            try { h.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (RuntimeException e) {
                try { h.startActivity(new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (RuntimeException e2) { h.toast(I18n.get(TvViewer.get(h).getLanguage(), "tv.home_cannot_open")); }
            }
        }
    }
}
