package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.PlayPrefs;
import tv.clean.home.theme.Part;
import tv.clean.home.theme.Theme;
import tv.clean.home.theme.Variant;

/** Settings → Look: a large live preview of each Home look, its neighbours at the sides and the ONCE Live layouts underneath.
 *  Nothing changes on the TV until Apply. The remote moves through one column: Exit and Apply, the previews, Customise,
 *  then the same for ONCE Live. Everything is painted by [LookStage]; the choices live in [draft] until they are saved. */
final class LookPicker extends FrameLayout implements Sheet, LookStage.Look {
    private static final int CW = 960, CH = 540, STEP = 1024, TOP = 214, NEXT = 780; // 1920 x 1080 design pixels

    private final Home h; private final float S; private final String lang;
    private final SharedPreferences cfg, home, live;
    private final Map<String, Object> draft = new HashMap<>(); // "home:" and "live:" keys belong to those prefs, the rest to cfg
    private final FrameLayout board;
    private final TextView exit, apply;
    private final Shelf[] shelves;
    private int shelf; // 0 Home, 1 ONCE Live
    private int zone = CARDS; // where the remote is
    private static final int BAR = 0, CARDS = 1, TUNE = 2, OPTIONS = 3;
    private boolean onApply = true; // which of the two in the bar

    /** One category: its cards side by side, the name over them and Customise under them. */
    private final class Shelf {
        final boolean isLive; final List<String> ids = new ArrayList<>(); final List<LookStage> cards = new ArrayList<>(); final List<FrameLayout> frames = new ArrayList<>();
        final FrameLayout box = new FrameLayout(h), lane = new FrameLayout(h); final TextView kind, name, tune; int sel;

        Shelf(boolean isLive, String[] all, String cur) {
            this.isLive = isLive; ids.addAll(Arrays.asList(all)); sel = Math.max(0, ids.indexOf(cur));
            box.setClipChildren(false); lane.setClipChildren(false);
            kind = tv(I18n.get(lang, isLive ? "tv.look_live" : "tv.look_home"), 22, 600, 0x99FFFFFF); kind.setGravity(Gravity.CENTER); at(box, kind, 360, 0, 1200, 34);
            name = tv("", 40, 600, 0xFFFFFFFF); name.setGravity(Gravity.CENTER); at(box, name, 260, 34, 1400, 60);
            at(box, lane, 0, 112, 1920, CH);
            for (int i = 0; i < ids.size(); i++) {
                final int n = i; LookStage st = new LookStage(h, ids.get(i), isLive, LookPicker.this); Ui.clip(st, px(34));
                FrameLayout f = new FrameLayout(h); f.setPadding(px(12), px(12), px(12), px(12)); f.addView(st, new LayoutParams(-1, -1));
                f.setContentDescription(label(ids.get(i))); f.setOnClickListener(v -> { zone = CARDS; shelf = isLive ? 1 : 0; if (sel == n) save(); else { sel = n; layout(true); } });
                at(lane, f, (1920 - CW) / 2f - 12, -12, CW + 24, CH + 24); cards.add(st); frames.add(f);
            }
            tune = tv(I18n.get(lang, "tv.look_tune"), 27, 600, 0xFFFFFFFF); tune.setGravity(Gravity.CENTER); tune.setPadding(px(40), 0, px(40), 0);
            LayoutParams tl = new LayoutParams(-2, px(72), Gravity.TOP | Gravity.CENTER_HORIZONTAL); tl.topMargin = px(112 + CH + 28); box.addView(tune, tl);
            tune.setOnClickListener(v -> { shelf = isLive ? 1 : 0; openOptions(); });
        }

        String id() { return ids.get(sel); }
        String label(String id) {
            if ("own".equals(id)) { String n = Skin.mine(h).getName(); return n.isEmpty() ? I18n.get(lang, "theme.title") : n; }
            return I18n.get(lang, (isLive ? "tv.live_layout_" : "tv.style_") + id);
        }

        void paint(boolean here, boolean animate) {
            boolean tuning = here && zone == OPTIONS; long d = animate ? Ui.dur(h, 260) : 0; DecelerateInterpolator ease = new DecelerateInterpolator(1.8f);
            String id = id(); boolean open = cards.get(sel).open;
            name.setText(label(id) + (open ? "" : "  ·  " + I18n.get(lang, "tv.style_locked")));
            for (int i = 0; i < frames.size(); i++) {
                FrameLayout f = frames.get(i); int off = i - sel;
                f.setVisibility(Math.abs(off) <= 1 ? VISIBLE : INVISIBLE); // the others are not drawn at all
                float k = tuning ? 1f : off == 0 ? 1f : 0.9f, x = tuning ? off == 0 ? px(-360) : off < 0 ? px(-1500) : px(1500) : px(off * STEP);
                f.animate().translationX(x).scaleX(k).scaleY(k).alpha(off == 0 ? 1f : 0.55f).setDuration(d).setInterpolator(ease).start();
                f.setBackground(off == 0 && here && (zone == CARDS || tuning) ? ring() : null);
            }
            tune.animate().alpha(tuning || !open ? 0f : 1f).setDuration(d).start();
            pill(tune, here && zone == TUNE, 0x29FFFFFF);
            for (View v : new View[]{kind, name}) v.animate().translationX(tuning ? px(-360) : 0).setDuration(d).setInterpolator(ease).start();
        }
    }

    LookPicker(Home h, boolean startLive) {
        super(h);
        this.h = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage();
        cfg = Cfg.p(h); home = h.getSharedPreferences("home", Context.MODE_PRIVATE); live = h.getSharedPreferences("live", Context.MODE_PRIVATE);
        setBackgroundColor(0xFF09090B); setClickable(true); setFocusable(true); setFocusableInTouchMode(true); setClipChildren(false);
        board = new FrameLayout(h); board.setClipChildren(false); addView(board, new LayoutParams(-1, px(2200)));
        List<String> looks = new ArrayList<>(Arrays.asList("tvos", "material", "minimal", "nothing", "classic", "compact", "mac"));
        String cur = cfg.getString("home_style", "tvos");
        if (Skin.mine(h) != null) { looks.add(0, "own"); cur = "own"; }
        shelves = new Shelf[]{new Shelf(false, looks.toArray(new String[0]), cur), new Shelf(true, Live.LAYOUTS, Live.layout(h))};
        for (int i = 0; i < 2; i++) { LayoutParams lp = new LayoutParams(-1, px(NEXT)); lp.topMargin = px(TOP - 100 + i * NEXT); board.addView(shelves[i].box, lp); }
        View fade = new View(h); fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF09090B, 0xE609090B, 0x0009090B})); addView(fade, new LayoutParams(-1, px(130)));
        exit = tv(I18n.get(lang, "tv.look_exit"), 27, 600, 0xFFFFFFFF); apply = tv(I18n.get(lang, "tv.look_apply"), 27, 600, 0xFFFFFFFF);
        for (TextView t : new TextView[]{exit, apply}) {
            t.setGravity(Gravity.CENTER); t.setPadding(px(44), 0, px(44), 0);
            LayoutParams lp = new LayoutParams(-2, px(72), Gravity.TOP | (t == exit ? Gravity.LEFT : Gravity.RIGHT)); lp.leftMargin = lp.rightMargin = px(72); lp.topMargin = px(36); addView(t, lp);
        }
        exit.setOnClickListener(v -> h.backSheet()); apply.setOnClickListener(v -> save());
        shelf = startLive ? 1 : 0;
        layout(false);
        post(this::requestFocus);
    }

    // ------------------------------------------------------------------ the choices

    private SharedPreferences prefs(String key) { return key.startsWith("home:") ? home : key.startsWith("live:") ? live : cfg; }
    private static String bare(String key) { return key.substring(key.indexOf(':') + 1); }
    @Override public String s(String key, String dflt) { Object v = draft.get(key); return v != null ? (String) v : prefs(key).getString(bare(key), dflt); }
    @Override public boolean b(String key, boolean dflt) { Object v = draft.get(key); return v != null ? (Boolean) v : prefs(key).getBoolean(bare(key), dflt); }
    private void set(String key, Object v) { draft.put(key, v); for (LookStage s : shelves[shelf].cards) s.refresh(); }

    /** Apply: saves the look in the middle of each shelf and what was customised; the TV is redrawn only when Home changed. */
    private void save() {
        Shelf hs = shelves[0], ls = shelves[1];
        if (!shelves[shelf].cards.get(shelves[shelf].sel).open) { android.widget.Toast.makeText(h, I18n.get(lang, "tv.style_locked"), android.widget.Toast.LENGTH_SHORT).show(); return; }
        if (hs.cards.get(hs.sel).open && !"own".equals(hs.id()) && (Skin.mine(h) != null || !hs.id().equals(cfg.getString("home_style", "tvos")))) { if (Skin.mine(h) != null) Skin.off(h); draft.put("home_style", hs.id()); }
        if (!ls.id().equals(Live.layout(h))) draft.put("live:live_layout", ls.id());
        boolean redraw = false;
        for (SharedPreferences sp : new SharedPreferences[]{cfg, home, live}) {
            SharedPreferences.Editor e = sp.edit();
            for (Map.Entry<String, Object> d : draft.entrySet()) if (prefs(d.getKey()) == sp) {
                if (d.getValue() instanceof Boolean) e.putBoolean(bare(d.getKey()), (Boolean) d.getValue()); else e.putString(bare(d.getKey()), (String) d.getValue());
                redraw |= sp != live && !d.getKey().equals("live_preview");
            }
            e.commit();
        }
        h.backSheet();
        if (!redraw) return;
        Hero.defaultWall = null; DeviceProfiler.refresh(h); h.recreate();
    }

    // ------------------------------------------------------------------ customise: a list beside the preview, seen at once

    /** One setting: its values in order and their names. */
    private static final class Option { String title, key; String[] values, names; String dflt; boolean toggle, on; }
    private final List<Option> options = new ArrayList<>(); private final List<TextView[]> rows = new ArrayList<>(); private final List<View> rowViews = new ArrayList<>();
    private ScrollView panel; private int opt;

    private void choice(String title, String key, String dflt, String[] values, String names) {
        if (values.length < 2) return;
        Option o = new Option(); o.title = I18n.get(lang, title); o.key = key; o.dflt = dflt; o.values = values; o.names = new String[values.length];
        for (int i = 0; i < values.length; i++) o.names[i] = I18n.get(lang, names + values[i]);
        options.add(o);
    }
    private void toggle(String title, String key, boolean on) { Option o = new Option(); o.title = I18n.get(lang, title); o.key = key; o.toggle = true; o.on = on; options.add(o); }

    private void openOptions() {
        Shelf s = shelves[shelf]; String id = s.id();
        if (!s.cards.get(s.sel).open) return;
        if ("own".equals(id)) { h.openSheet(new ThemeSheet(h)); return; } // one's own theme has its own editor
        options.clear();
        if (s.isLive) {
            toggle("tv.live_preview", "live_preview", LivePreview.defaultOn(h));
            PlayPrefs.SubtitleSize[] all = PlayPrefs.SubtitleSize.values(); Option o = new Option(); o.title = I18n.get(lang, "sub.size_label"); o.key = "live:sub_size"; o.dflt = PlayPrefs.SubtitleSize.of(null).getKey(); o.values = new String[all.length]; o.names = new String[all.length];
            for (int i = 0; i < all.length; i++) { o.values[i] = all[i].getKey(); o.names[i] = all[i].label(lang); }
            options.add(o);
        } else {
            choice("tv.variant_label", "variant_" + id, "default", Variant.ids(id), "tv.variant_" + id + "_");
            if ("minimal".equals(id)) choice("tv.clean_bg", "clean_bg", "wall", new String[]{"wall", "glow"}, "tv.clean_bg_");
            boolean dot = "nothing".equals(id);
            if (dot) toggle("tv.clean_mono", "clean_mono", true);
            if (!"classic".equals(id) && !dot && !h.guest() && !h.kids()) {
                List<String> w = new ArrayList<>(); w.add("theme"); if (Hero.chosen(h) != null) w.add("one"); if (Hero.hasMine(h)) w.add("mine"); w.add("daily");
                choice("tv.wall_pick", "home:wall_pick", "theme", w.toArray(new String[0]), "tv.wall_pick_");
            }
            choice("tv.font_label", "ui_font", "minimal".equals(id) || dot || "material".equals(id) ? "outfit" : "quicksand", new String[]{"quicksand", "outfit", "system", "serif"}, "tv.font_");
            choice("tv.text_size", "text_size", "normal", new String[]{"normal", "large", "xlarge"}, "tv.text_");
            Theme t = Theme.of(id);
            if (dot) { toggle("tv.min_greet", "min_greet", true); toggle("tv.min_hijri", "min_hijri", true); toggle("tv.min_weather", "min_weather", true); toggle("tv.min_prayer", "min_prayer", true); }
            if ("minimal".equals(id)) { toggle("tv.min_greet", "min_greet", true); toggle("tv.min_hijri", "min_hijri", true); toggle("tv.min_weather", "min_weather", true); toggle("tv.min_prayer", "min_prayer", true); toggle("tv.clean_sports", "clean_sports", true); }
            for (Part q : t.offered()) if (!"minimal".equals(id) || q == Part.WIDGETS) toggle("tv.part_" + q.key, "part_" + id + "_" + q.key, t.defaults().contains(q));
        }
        if (panel != null) removeView(panel);
        LinearLayout list = new LinearLayout(h); list.setOrientation(LinearLayout.VERTICAL); list.setPadding(px(10), px(10), px(10), px(60)); list.setClipToPadding(false); rows.clear(); rowViews.clear(); opt = 0;
        for (int i = 0; i < options.size(); i++) {
            final int n = i; LinearLayout row = new LinearLayout(h); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(px(30), 0, px(30), 0);
            LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL);
            TextView a = tv(options.get(i).title, 26, 600, 0xFFFFFFFF), b = tv("", 22, 500, 0xB3FFFFFF); col.addView(a); LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); bl.topMargin = px(4); col.addView(b, bl);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1)); TextView arrows = tv("‹  ›", 30, 400, 0x80FFFFFF); row.addView(arrows);
            row.setOnClickListener(v -> { opt = n; turn(1, true); });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, px(100)); rl.bottomMargin = px(12); list.addView(row, rl); rows.add(new TextView[]{a, b, arrows}); rowViews.add(row);
        }
        panel = new ScrollView(h); panel.setVerticalScrollBarEnabled(false); panel.addView(list, new LayoutParams(-1, -2)); panel.setFocusable(false); panel.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        LayoutParams pl = new LayoutParams(px(690), px(880), Gravity.TOP | Gravity.RIGHT); pl.topMargin = px(150); pl.rightMargin = px(62); addView(panel, pl);
        panel.setAlpha(0f); panel.setTranslationX(px(60)); panel.animate().alpha(1f).translationX(0).setDuration(Ui.dur(h, 240)).start();
        zone = OPTIONS; layout(true); paintOptions();
    }

    private void closeOptions() {
        if (panel != null) { View was = panel; panel = null; was.animate().alpha(0f).translationX(px(60)).setDuration(Ui.dur(h, 180)).withEndAction(() -> removeView(was)).start(); }
        zone = TUNE; layout(true);
    }

    private int at(Option o) { return Math.max(0, Arrays.asList(o.values).indexOf(s(o.key, o.dflt))); }

    private void turn(int by, boolean around) {
        Option o = options.get(opt);
        if (o.toggle) set(o.key, !b(o.key, o.on));
        else { int n = o.values.length, i = at(o) + by; if (!around && (i < 0 || i >= n)) return; set(o.key, o.values[(i + n) % n]); }
        paintOptions();
    }

    private void paintOptions() {
        for (int i = 0; i < rows.size(); i++) {
            Option o = options.get(i); boolean f = i == opt; TextView[] t = rows.get(i);
            t[1].setText(o.toggle ? I18n.get(lang, b(o.key, o.on) ? "tv.look_shown" : "tv.look_hidden") : o.names[at(o)]);
            t[0].setTextColor(f ? 0xFF141416 : 0xFFFFFFFF); t[1].setTextColor(f ? 0xCC141416 : 0xB3FFFFFF); t[2].setTextColor(f ? 0xFF141416 : 0x80FFFFFF);
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(30)); g.setColor(f ? 0xFFFFFFFF : 0x14FFFFFF); rowViews.get(i).setBackground(g);
            rowViews.get(i).setContentDescription(o.title + ", " + t[1].getText());
        }
        if (panel == null || rowViews.isEmpty()) return;
        int y = opt * px(112), room = px(880) - px(130); panel.post(() -> { if (panel != null) { int s = panel.getScrollY(); if (y < s) panel.smoothScrollTo(0, y); else if (y > s + room) panel.smoothScrollTo(0, y - room); } });
    }

    // ------------------------------------------------------------------ layout and keys

    private void layout(boolean animate) {
        board.animate().translationY(px(-shelf * NEXT)).setDuration(animate ? Ui.dur(h, 320) : 0).setInterpolator(new DecelerateInterpolator(1.8f)).start();
        for (int i = 0; i < 2; i++) {
            shelves[i].paint(i == shelf, animate);
            shelves[i].box.animate().alpha(i == shelf ? 1f : i > shelf && zone != OPTIONS ? 0.6f : 0f).setDuration(animate ? Ui.dur(h, 260) : 0).start();
        }
        pill(exit, zone == BAR && !onApply, 0x29FFFFFF);
        pill(apply, zone == BAR && onApply, 0xFF1F6FEB);
        Shelf s = shelves[shelf]; setContentDescription(s.kind.getText() + ", " + s.name.getText());
    }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK) {
            if (zone != OPTIONS) return false; // Home goes back to Settings
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) closeOptions();
            return true;
        }
        if (k == KeyEvent.KEYCODE_MENU) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER; if (ok && e.getRepeatCount() > 0) return true;
        Shelf s = shelves[shelf];
        if (zone == OPTIONS) {
            if (k == KeyEvent.KEYCODE_DPAD_UP) { if (opt > 0) opt--; } else if (k == KeyEvent.KEYCODE_DPAD_DOWN) { if (opt < options.size() - 1) opt++; }
            else if (k == KeyEvent.KEYCODE_DPAD_LEFT) turn(-1, false); else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) turn(1, false); else if (ok) turn(1, true);
            paintOptions(); return true;
        }
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (zone == BAR) onApply = false; else if (zone == CARDS && s.sel > 0) s.sel--; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (zone == BAR) onApply = true; else if (zone == CARDS && s.sel < s.ids.size() - 1) s.sel++; break;
            case KeyEvent.KEYCODE_DPAD_UP: if (zone == TUNE) zone = CARDS; else if (zone == CARDS) { if (shelf > 0) { shelf--; } else { zone = BAR; onApply = true; } } break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (zone == BAR) zone = CARDS; else if (zone == CARDS && s.cards.get(s.sel).open) zone = TUNE; else if (shelf < 1) { shelf++; zone = CARDS; } break;
            default: if (!ok) return true; if (zone == BAR) { if (onApply) save(); else h.backSheet(); } else if (zone == TUNE) openOptions(); else save(); return true;
        }
        layout(true);
        return true;
    }

    @Override public void onClose() {}
    @Override public void onBack() { requestFocus(); layout(false); }

    // ------------------------------------------------------------------ helpers

    private int px(float v) { return Math.round(v * S); }
    private void at(FrameLayout in, View v, float x, float y, float w, float hgt) { LayoutParams lp = new LayoutParams(px(w), px(hgt), Gravity.TOP | Gravity.LEFT); lp.leftMargin = px(x); lp.topMargin = px(y); in.addView(v, lp); }
    private GradientDrawable ring() { GradientDrawable g = new GradientDrawable(); g.setColor(Color.TRANSPARENT); g.setCornerRadius(px(46)); g.setStroke(px(5), 0xFFFFFFFF); return g; }
    private void pill(TextView t, boolean focused, int rest) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(36)); g.setColor(focused ? 0xFFFFFFFF : rest); t.setBackground(g); t.setTextColor(focused ? 0xFF141416 : 0xFFFFFFFF); }
    private TextView tv(String s, float size, int wght, int color) {
        TextView t = new TextView(h); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * S * Math.min(1.15f, Ui.textScale(h))); t.setTypeface(Ui.font(h, wght)); t.setTextColor(color); t.setText(s);
        t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); return t;
    }
}
