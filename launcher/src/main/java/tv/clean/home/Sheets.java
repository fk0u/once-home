package tv.clean.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import tech.kousozo.tahoetv.core.DeviceProfile;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.PlayPrefs;
import tech.kousozo.tahoetv.core.Viewer;
import tech.kousozo.tahoetv.core.WallpaperProvider;
import tech.kousozo.tahoetv.core.WatchRecap;

/** Core Control Center grid, shared sheet base ([Grid]), slider, and focused-app menu ([AppMenu]). */
final class Sheets {
    private Sheets() {}

    interface Adjust { void by(int dir); }

    static final class Item {
        int icon; String title, sub; Runnable enter; Adjust adjust; boolean wide; float level = -1; boolean on;
        boolean pill, round, big; // tvOS 26 Control Center shapes: capsule, icon-only circle, large square-ish tile
        Item(int icon, String title, String sub, Runnable enter) { this.icon = icon; this.title = title; this.sub = sub; this.enter = enter; }
        Item wide() { wide = true; return this; }
        Item adjust(Adjust a) { adjust = a; return this; }
        Item level(float l) { level = l; return this; }
        Item on(boolean b) { on = b; return this; }
        Item pill() { pill = true; return this; }
        Item round() { round = true; return this; }
        Item big() { big = true; return this; }
    }

    /** Glass panel with rows of items (a row holds one wide item or up to two normal ones). */
    static abstract class Grid extends FrameLayout implements Sheet {
        final Home home;
        final LinearLayout panel;
        final ScrollView scroll;
        final List<List<Item>> rows = new ArrayList<>();
        final List<List<View>> views = new ArrayList<>();
        int r, c;
        int base = Ui.w(0x12FFFFFF); // unfocused tile fill
        int roundSize; // > 0: icon-only tiles are circles of this size
        final float d;
        final float S; // Figma 1920 grid
        final int look; // which theme draws it (Look)
        final boolean fromEnd; // docked right (Control Center): slides in from the edge instead of fading in

        Grid(Home h, int widthDp, int gravity) {
            super(h);
            home = h; d = Ui.dp(h, 1); S = h.W / 1920f; fromEnd = (gravity & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) == Gravity.END;
            look = Look.of(h);
            if (look == Look.TVOS) setBackgroundColor(Ui.a(0x99, Ui.SCRIM)); // 60 % ember scrim: flat, no live blur on 1 GB sticks (motion.html#control-center)
            else if (look == Look.FLOW) setBackgroundColor(Ui.a(0xB3, Flow.BG2));
            else setBackground(Look.page(h));
            panel = new LinearLayout(h); panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(Math.round(48 * S), Math.round(48 * S), Math.round(48 * S), Math.round(48 * S));
            setClickable(true);
            setOnClickListener(v -> h.closeSheet());
            scroll = new ScrollView(h);
            scroll.setClickable(true);
            scroll.setVerticalScrollBarEnabled(false); scroll.setFillViewport(false);
            if (look == Look.TVOS) scroll.setBackground(new GlassDrawable(44 * S, Ui.a(0xF0, Ui.PANEL), Math.max(1f, S)));
            else if (look == Look.FLOW) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(64 * S); g.setColor(Flow.BG); scroll.setBackground(g); }
            Ui.clip(scroll, look == Look.FLOW ? 64 * S : look == Look.TVOS ? 44 * S : 0);
            panel.setClipChildren(false); panel.setClipToPadding(false); // a focused control may grow past its row
            scroll.addView(panel, new ScrollView.LayoutParams(-1, -2));
            float want = (gravity & Gravity.END) != 0 ? Math.max(widthDp * d, 860 * S) : widthDp * d; // the Control Center is the Figma 860-wide sheet
            int responsiveW = (int) Math.min(want, Math.max(280 * d, h.W - 32 * d));
            LayoutParams lp = new LayoutParams(responsiveW, -2, gravity);
            lp.topMargin = lp.bottomMargin = lp.rightMargin = lp.leftMargin = Math.round(48 * S);
            addView(scroll, lp);
            if (look == Look.CLASSIC) classicFrame();
        }

        abstract void fill();

        /** The dim behind a small sheet. Clean and Classic have a page of their own there. */
        final void dim(int argb) { if (look == Look.TVOS || look == Look.FLOW) setBackgroundColor(argb); }

        void header(String eyebrow, String title) {
            TextView e = Ui.eyebrow(getContext(), Ui.TEXT_3); e.setText(eyebrow);
            TextView t = Ui.text(getContext(), Ui.HEADLINE, 600, Ui.TEXT); t.setText(title);
            e.setPadding((int) (6 * d), 0, 0, 0); t.setPadding((int) (6 * d), (int) (4 * d), 0, (int) (12 * d));
            panel.addView(e); panel.addView(t);
        }

        void add(Item... items) { rows.add(Arrays.asList(items)); }

        /** Classic is a list menu: one control to a row. Number pads keep their keys side by side. */
        private void menuRows() {
            if (look != Look.CLASSIC || rows.isEmpty() || rows.get(0).get(0).icon == 0) return;
            List<List<Item>> one = new ArrayList<>();
            for (List<Item> row : rows) for (Item it : row) one.add(java.util.Collections.singletonList(it));
            rows.clear(); rows.addAll(one);
        }

        void rebuild() {
            int keepR = r, keepC = c;
            panel.removeAllViews(); rows.clear(); views.clear();
            fill(); menuRows();
            for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
                List<Item> row = rows.get(rIdx);
                LinearLayout line = new LinearLayout(getContext()); line.setClipChildren(false);
                boolean rounds = roundSize > 0 && !row.isEmpty() && row.get(0).round && look != Look.CLASSIC;
                List<View> vs = new ArrayList<>();
                for (int i = 0; i < row.size(); i++) {
                    final Item it = row.get(i);
                    final int rr = rIdx, cc = i;
                    View v = tile(it);
                    v.setClickable(true);
                    v.setFocusable(false);
                    v.setFocusableInTouchMode(false);
                    v.setOnClickListener(clicked -> {
                        r = rr; c = cc;
                        render();
                        Item cur = rows.get(rr).get(cc); // the current item: refresh() swaps them without new views
                        if (cur.enter != null) { cur.enter.run(); if (cur.adjust != null && isAttachedToWindow()) refresh(); } // steppers: OK changes the value too
                        else if (cur.adjust != null) { cur.adjust.by(1); refresh(); }
                    });
                    LinearLayout.LayoutParams lp = rounds ? new LinearLayout.LayoutParams(roundSize, roundSize) : new LinearLayout.LayoutParams(0, -1, 1); // tiles beside each other are equally tall
                    if (i > 0) lp.setMarginStart(rounds ? 0 : (int) (10 * d));
                    if (rounds && i > 0) line.addView(new Space(getContext()), new LinearLayout.LayoutParams(0, 1, 1)); // circles spread across the row
                    line.addView(v, lp); vs.add(v);
                }
                LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2); ll.topMargin = look == Look.CLASSIC ? 0 : (int) ((roundSize > 0 ? 12 : 8) * d);
                panel.addView(line, ll);
                views.add(vs);
            }
            if (rows.isEmpty()) { r = 0; c = 0; return; }
            r = Math.min(keepR, rows.size() - 1); c = Math.min(keepC, rows.get(r).size() - 1);
            render();
        }

        static String cleanSub(String sub) { return sub.replace("  ·  ◀ ▶", "").replace("   ◀ ▶", "").replace("◀ ▶", "").trim(); }
        static String pct(String sub) { return sub == null ? "" : sub.replace("◀ ▶", "").replace("%", "").trim(); }

        /** ◀ ▶ on a slider or stepper: re-read the items and update the tiles' text and level in place, no relayout of
         *  the sheet. Falls back to a full rebuild only if the grid's shape changed. */
        void refresh() {
            List<List<Item>> old = new ArrayList<>(rows);
            int kids = panel.getChildCount();
            rows.clear();
            fill(); menuRows();
            while (panel.getChildCount() > kids) panel.removeViewAt(kids); // fill() may add a header again: drop it
            boolean same = rows.size() == old.size();
            for (int i = 0; same && i < rows.size(); i++) same = rows.get(i).size() == old.get(i).size();
            if (!same) { rows.clear(); rows.addAll(old); rebuild(); return; }
            for (int i = 0; i < rows.size(); i++) for (int j = 0; j < rows.get(i).size(); j++) {
                Item it = rows.get(i).get(j); View v = views.get(i).get(j);
                Slider sl = v.findViewWithTag("sl");
                TextView t = v.findViewWithTag("t"), sb = v.findViewWithTag("s");
                if (sl != null) { if (sl.level != it.level) { sl.level = it.level; sl.invalidate(); } setIf(t, pct(it.sub)); }
                else { setIf(t, it.title); if (sb != null && it.sub != null) setIf(sb, cleanSub(it.sub)); }
                ImageView g = v.findViewWithTag("g"); if (g != null && it.icon != old.get(i).get(j).icon) g.setImageResource(it.icon);
                v.setContentDescription(it.title + (it.sub != null && !it.sub.isEmpty() ? ", " + it.sub : ""));
            }
            render();
        }
        private static void setIf(TextView t, String s) { if (t != null && !s.contentEquals(t.getText())) t.setText(s); }

        TextView ptv(Context ctx, String text, float sizePx, int wght, int color) {
            TextView t = new TextView(ctx);
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sizePx * S * Ui.pageScale(ctx) * 1.15f); // a little larger than the design, for the sofa
            t.setTypeface(Ui.face(ctx, sizePx, wght)); t.setTextColor(color); t.setText(text);
            t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setIncludeFontPadding(false);
            return t;
        }

        /** Figma control tile: 28 radius, 24 padding; icon above title and caption, or (wide / slider) icon beside them. */
        View tile(Item it) {
            Context ctx = getContext();
            if (look == Look.CLASSIC && it.icon != 0) return menuRow(ctx, it);
            if (it.round || it.big) {
                LinearLayout t = new LinearLayout(ctx); t.setOrientation(LinearLayout.VERTICAL); t.setGravity(Gravity.CENTER);
                t.setContentDescription(it.title);
                ImageView g = Ui.icon(ctx, it.icon, 20, Ui.TEXT); g.setTag("g");
                int gs = Math.round((it.big ? 60 : 36) * S);
                t.addView(g, new LinearLayout.LayoutParams(gs, gs));
                if (it.big) {
                    TextView ti = ptv(ctx, it.title, 22, 500, Ui.TEXT); ti.setTag("t");
                    LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2); tl.topMargin = Math.round(10 * S);
                    t.addView(ti, tl);
                    if (it.sub != null && !cleanSub(it.sub).isEmpty()) { TextView sb = ptv(ctx, cleanSub(it.sub), 18, 500, Ui.TEXT_2); sb.setTag("s"); sb.setGravity(Gravity.CENTER); LinearLayout.LayoutParams sbl = new LinearLayout.LayoutParams(-2, -2); sbl.topMargin = Math.round(4 * S); t.addView(sb, sbl); }
                    t.setMinimumHeight(Math.round(170 * S));
                }
                return styled(t, it);
            }
            boolean horizontal = it.wide || it.level >= 0 || it.pill;
            LinearLayout t = new LinearLayout(ctx);
            t.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            if (horizontal) t.setGravity(Gravity.CENTER_VERTICAL);
            int pad = Math.round(24 * S);
            t.setPadding(horizontal ? Math.round(28 * S) : pad, pad, horizontal ? Math.round(28 * S) : pad, pad);
            t.setContentDescription(it.title + (it.sub != null && !it.sub.isEmpty() ? ", " + it.sub : ""));
            ImageView g = Ui.icon(ctx, it.icon, 20, Ui.TEXT); g.setTag("g");
            int gs = Math.round((horizontal ? 32 : 34) * S);
            t.addView(g, new LinearLayout.LayoutParams(gs, gs));
            if (it.level >= 0) {
                Slider sl = new Slider(ctx, it.level); sl.setTag("sl");
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, Math.max(6, Math.round(12 * S)), 1); sp.setMarginStart(Math.round(20 * S)); sp.setMarginEnd(Math.round(20 * S));
                t.addView(sl, sp);
                String pct = pct(it.sub);
                TextView num = ptv(ctx, pct, 30, 600, Ui.TEXT); num.setTag("t");
                t.addView(num);
                return styled(t, it);
            }
            LinearLayout col = new LinearLayout(ctx); col.setOrientation(LinearLayout.VERTICAL);
            TextView ti = ptv(ctx, it.title, 24, 400, Ui.TEXT); ti.setTag("t");
            col.addView(ti);
            if (it.sub != null && !it.sub.isEmpty()) {
                TextView sb = ptv(ctx, cleanSub(it.sub), 19, 500, Ui.TEXT_2); sb.setTag("s");
                LinearLayout.LayoutParams sl2 = new LinearLayout.LayoutParams(-2, -2); sl2.topMargin = Math.round(horizontal ? 4 * S : 14 * S);
                col.addView(sb, sl2);
            }
            LinearLayout.LayoutParams cl = horizontal ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2);
            if (horizontal) cl.setMarginStart(Math.round(20 * S)); else cl.topMargin = Math.round(14 * S);
            t.addView(col, cl);
            return styled(t, it);
        }

        /** Classic: a line of a list menu, the value in grey at the right. */
        private View menuRow(Context ctx, Item it) {
            LinearLayout t = new LinearLayout(ctx); t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(Math.round(28 * S), 0, Math.round(28 * S), 0); t.setMinimumHeight(Math.round(82 * S));
            t.setContentDescription(it.title + (it.sub != null && !it.sub.isEmpty() ? ", " + it.sub : ""));
            TextView ti = ptv(ctx, it.title, 30, 600, Ui.TEXT);
            if (it.level < 0) ti.setTag("t");
            t.addView(ti, new LinearLayout.LayoutParams(it.level >= 0 ? -2 : 0, -2, it.level >= 0 ? 0 : 1));
            if (it.level >= 0) {
                Slider sl = new Slider(ctx, it.level); sl.setTag("sl");
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, Math.max(6, Math.round(12 * S)), 1); sp.setMarginStart(Math.round(28 * S)); sp.setMarginEnd(Math.round(24 * S)); t.addView(sl, sp);
                TextView num = ptv(ctx, pct(it.sub), 26, 500, Ui.TEXT); num.setTag("t"); t.addView(num);
            } else if (it.sub != null && !cleanSub(it.sub).isEmpty()) {
                TextView sb = ptv(ctx, cleanSub(it.sub), 24, 500, Ui.TEXT_2); sb.setTag("s"); sb.setMaxWidth(Math.round(300 * S));
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.setMarginStart(Math.round(20 * S)); t.addView(sb, sl);
            }
            if (it.on) { ImageView ok = Ui.icon(ctx, R.drawable.ic_check, 20, Ui.TEXT); LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(Math.round(30 * S), Math.round(30 * S)); ol.setMarginStart(Math.round(16 * S)); t.addView(ok, ol); }
            return styled(t, it);
        }

        /** Classic: the picture and the name of the focused line at the left, as on the 2013 menus. */
        private void side(Item it) {
            if (look != Look.CLASSIC || it.icon == 0 || art == null) return;
            art.setImageResource(it.icon); artName.setText(it.title);
        }
        ImageView art; TextView artName;
        private void classicFrame() {
            LinearLayout left = new LinearLayout(getContext()); left.setOrientation(LinearLayout.VERTICAL); left.setGravity(Gravity.CENTER_HORIZONTAL);
            art = Ui.icon(getContext(), R.drawable.ic_settings, 20, Ui.w(0xE6FFFFFF));
            left.addView(art, new LinearLayout.LayoutParams(Math.round(300 * S), Math.round(300 * S)));
            artName = ptv(getContext(), "", 40, 600, Ui.TEXT); artName.setGravity(Gravity.CENTER); artName.setMaxWidth(Math.round(700 * S));
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2); al.topMargin = Math.round(48 * S); left.addView(artName, al);
            LayoutParams lp = new LayoutParams(Math.round(760 * S), -2, Gravity.CENTER_VERTICAL | Gravity.START); lp.setMarginStart(Math.round(112 * S)); addView(left, lp);
            LayoutParams sp = (LayoutParams) scroll.getLayoutParams();
            sp.width = Math.round(840 * S); sp.gravity = Gravity.CENTER_VERTICAL | Gravity.END; sp.setMarginEnd(Math.round(112 * S)); sp.topMargin = sp.bottomMargin = Math.round(72 * S);
            panel.setPadding(0, Math.round(8 * S), 0, Math.round(8 * S));
        }

        private View styled(LinearLayout t, Item it) {
            Context ctx = getContext();
            float rad = it.round ? roundSize / 2f : it.pill || it.level >= 0 ? 60 * S : it.big ? 44 * S : 28 * S;
            if (look == Look.FLOW && !it.round) rad = 36 * S; // a rounded tile, a pill once it is on or focused
            Look.Face f = Look.face(ctx, rad).base(base).set(false, it.on);
            if (it.round) f.shape(new int[]{1, 4, 2, 3}[it.icon % 4]);
            t.setBackground(f);
            return t;
        }

        private static final String[] TEXT_TAGS = {"t", "s"}; // allocated once, not per tile per focus move

        void render() {
            if (views.isEmpty() || r < 0 || r >= views.size() || c < 0 || c >= views.get(r).size()) return;
            for (int i = 0; i < views.size(); i++) for (int j = 0; j < views.get(i).size(); j++) {
                boolean f = i == r && j == c;
                View v = views.get(i).get(j);
                Item it = rows.get(i).get(j);
                ((Look.Face) v.getBackground()).set(f, it.on);
                int col = Look.ink(v.getContext(), f, it.on);
                ImageView ic = v.findViewWithTag("g");
                if (ic != null) ic.setImageTintList(Ui.tint(col));
                for (String tag : TEXT_TAGS) {
                    TextView tv = v.findViewWithTag(tag);
                    if (tv != null) { tv.setTextColor(tag.equals("s") ? Look.ink2(v.getContext(), f, it.on) : col); tv.setShadowLayer(0, 0, 0, 0); }
                }
                Slider sl = v.findViewWithTag("sl");
                if (sl != null) { sl.ink = col; sl.invalidate(); }
                if (f) side(it);
                float big = look == Look.CLASSIC || !f ? 1f : it.round ? 1.1f : 1.03f;
                v.animate().scaleX(big).scaleY(big).setDuration(Ui.dur(v.getContext(), Ui.FAST)).start();
            }
            View line = (View) views.get(r).get(c).getParent();
            scroll.post(() -> { // only as far as the line needs, with the next one showing
                int room = (int) (72 * d), top = line.getTop() - room, bottom = line.getBottom() + room - scroll.getHeight(), y = scroll.getScrollY();
                if (r == 0 || y > Math.max(0, top)) scroll.smoothScrollTo(0, r == 0 ? 0 : Math.max(0, top)); else if (y < bottom) scroll.smoothScrollTo(0, bottom);
            });
        }

        @Override public boolean key(KeyEvent e) {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (rows.isEmpty()) return false;
            Item it = rows.get(r).get(c);
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP: Ui.click(panel); if (r > 0) { r--; c = Math.min(c, rows.get(r).size() - 1); render(); } return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: Ui.click(panel); if (r < rows.size() - 1) { r++; c = Math.min(c, rows.get(r).size() - 1); render(); } return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: {
                    Ui.click(panel);
                    int dir = e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1;
                    if (panel.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) dir = -dir; // D-pad follows the mirrored grid
                    // a stepper (sleep timer, Move, Kids limits) takes ◀ ▶ itself; other tiles move focus along the row
                    boolean canMove = c + dir >= 0 && c + dir < rows.get(r).size();
                    if (it.adjust != null) { it.adjust.by(dir); refresh(); }
                    else if (canMove) { c += dir; render(); }
                    return true;
                }
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                    if (e.getRepeatCount() == 0) {
                        if (it.enter != null) { it.enter.run(); if (it.adjust != null && isAttachedToWindow()) refresh(); }
                        else if (it.adjust != null) { it.adjust.by(1); refresh(); }
                    }
                    return true;
            }
            return false;
        }

        @Override public void onClose() {}

        @Override public void onBack() { rebuild(); }
    }

    static final class Slider extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); float level; int ink = Ui.TEXT;
        Slider(Context c, float level) { super(c); this.level = level; }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth();
            p.setColor(Ui.a(0x38, ink)); c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
            p.setColor(ink); c.drawRoundRect(0, 0, Math.max(h, w * level), h, h / 2, h / 2, p);
        }
    }

    // ---------------------------------------------------------------- Control Center pop-ups

    /** tvOS-style pop-up from a Control Center tile: Wi-Fi networks, Bluetooth devices, or audio outputs. Back returns
     *  to Control Center. The lists come from [DeviceSettings], the same ones Settings shows. */
    static final class Popup extends Grid {
        static final int WIFI = 0, BT = 1, AUDIO = 2, INPUT = 3;
        private final int mode;
        private final DeviceSettings dev;

        Popup(Home h, int mode) {
            super(h, 440, Gravity.END | Gravity.TOP);
            this.mode = mode;
            final String lang = TvViewer.get(h).getLanguage();
            dev = new DeviceSettings(new DeviceSettings.Rows() {
                @Override public void link(String title, String sub, Runnable go) {
                    boolean active = sub != null && sub.equals(I18n.get(lang, "audio.active"));
                    add(new Item(icon(), title, sub, go).pill().on(active));
                }
                @Override public void refresh() { post(Popup.this::refresh); }
                @Override public Home home() { return h; }
                @Override public String lang() { return lang; }
            });
            Control.dock(this);
            rebuild();
        }

        private int icon() { return mode == WIFI ? R.drawable.ic_wifi : mode == BT ? R.drawable.ic_bluetooth : R.drawable.ic_volume_2; }

        @Override void fill() {
            String lang = TvViewer.get(home).getLanguage();
            TextView t = ptv(home, I18n.get(lang, mode == WIFI ? "tv.cc_wifi" : mode == BT ? "tv.cc_bluetooth" : mode == INPUT ? "tv.clean_inputs" : "audio.title"), 30, 600, Ui.TEXT);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.bottomMargin = Math.round(8 * S);
            panel.addView(t, tl);
            if (mode == WIFI) dev.wifi(); else if (mode == BT) dev.bluetooth(); else if (mode == AUDIO) dev.audioOutputs();
            else for (CleanHome.Inputs.Input in : CleanHome.Inputs.list(home)) {
                add(new Item(in.icon(), in.title(), in.device.isEmpty() && !in.on() ? null : in.sub(lang), () -> { home.closeSheet(); CleanHome.Inputs.open(home, in.id); }).pill().on(in.on()));
            }
            if (mode == INPUT && MyMedia.offered(home)) for (String drive : CleanHome.Inputs.drives(home))
                add(new Item(R.drawable.ic_usb, drive, I18n.get(lang, "media.title"), () -> { home.closeSheet(); home.openSheet(new MyMedia(home)); }).pill());
            if (mode == INPUT && rows.isEmpty()) {
                TextView none = ptv(home, I18n.get(lang, "tv.inputs_none"), 24, 400, Ui.TEXT_2); none.setSingleLine(false);
                panel.addView(none, new LinearLayout.LayoutParams(-1, -2));
            }
        }

        @Override public void onClose() { dev.stop(); }
    }

    // ---------------------------------------------------------------- Control Center

    static final class Control extends Grid {
        Control(Home h) {
            super(h, 440, Gravity.END | Gravity.TOP);
            dock(this);
            if (!h.kids()) r = look == Look.CLASSIC ? 2 : 1; // Wi-Fi: a second OK never turns the TV off
            rebuild();
        }

        /** tvOS 26: no sheet, just glass controls floating under the top bar on the right. */
        static void dock(Grid g) {
            float S = g.S;
            g.base = Ui.w(0x26FFFFFF);
            g.roundSize = Math.round(84 * S);
            if (g.look == Look.CLASSIC) return; // the list menu fills the page already
            // one solid card on the right, kept clear of the dock: it scrolls instead of running into the app row
            if (g.look == Look.TVOS) g.scroll.setBackground(new GlassDrawable(40 * S, Ui.a(0xEB, Ui.PANEL), Math.max(1f, S)));
            g.panel.setPadding(Math.round(24 * S), Math.round(24 * S), Math.round(24 * S), Math.round(24 * S));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) g.scroll.getLayoutParams();
            lp.gravity = Gravity.END | Gravity.TOP;
            lp.width = Math.round(670 * S); lp.topMargin = Math.round(120 * S); lp.bottomMargin = Math.round(56 * S); lp.rightMargin = Math.round(96 * S);
            if (g.look == Look.FLOW) { // a sheet along the whole right side
                g.panel.setPadding(Math.round(36 * S), Math.round(40 * S), Math.round(36 * S), Math.round(40 * S));
                lp.width = Math.round(720 * S); lp.height = -1; lp.topMargin = lp.bottomMargin = lp.rightMargin = Math.round(28 * S); g.roundSize = Math.round(112 * S);
                return;
            }
            if (g.look == Look.CLEAN) { lp.width = Math.round(700 * S); lp.topMargin = lp.bottomMargin = 0; lp.rightMargin = Math.round(80 * S); lp.gravity = Gravity.END | Gravity.CENTER_VERTICAL; return; } // capsules on the softened wallpaper, no panel
            g.setBackgroundColor(0xD90E0A08); // the Home behind is dimmed enough that the dock does not compete with the panel
        }

        @Override void fill() {
            Home h = home;
            final String lang = TvViewer.get(h).getLanguage();
            addProfileHeader(h, lang);
            int left = h.sleepLeft();
            Item sleep = new Item(R.drawable.ic_clock, I18n.get(lang, "tv.cc_sleep_timer"),
                    (left == 0 ? I18n.get(lang, "tv.cc_off") : I18n.get(lang, "tv.cc_min_left", String.valueOf(left))) + "  ·  ◀ ▶",
                    () -> h.stepSleep(1)).adjust(h::stepSleep).big().on(left > 0);
            Item power = new Item(R.drawable.ic_power, I18n.get(lang, "tv.cc_power_off"), "", () -> { h.closeSheet(); h.powerOff(); }).big();
            Item wifi = new Item(R.drawable.ic_wifi, I18n.get(lang, "tv.cc_wifi"), ssid(h), () -> { h.closeSheet(); h.openSheet(new Popup(h, Popup.WIFI)); }).pill();
            Item bt = new Item(R.drawable.ic_bluetooth, I18n.get(lang, "tv.cc_bluetooth"), remoteLine(h, lang), () -> { h.closeSheet(); h.openSheet(new Popup(h, Popup.BT)); }).pill();
            if (h.kids()) add(sleep.wide()); // kids keep the sleep timer, never power, Wi-Fi or Bluetooth
            else { add(power, sleep); add(wifi, bt); }
            addVolumeAndMediaRows(h, lang);
            Item prayer = round(R.drawable.ic_moon_star, Prayer.islam(h) ? I18n.get(lang, "tv.home_chip_prayer") : I18n.get(lang, "faith.schedule"), () -> { h.closeSheet(); h.openPrayer(); });
            Item guide = round(R.drawable.ic_tv, I18n.get(lang, "tv.home_chip_guide"), () -> { h.closeSheet(); h.start(new Intent(h, Live.class)); });
            Item arcade = round(R.drawable.ic_gamepad_2, "Arcade", () -> { h.closeSheet(); h.start(new Intent(h, ArcadeActivity.class)); });
            Item weather = round(R.drawable.ic_cloud_sun, I18n.get(lang, "tv.home_chip_weather"), () -> { if (h.weather != null) h.closeSheet(); h.openWeather(); });
            Item profiles = round(R.drawable.ic_users, I18n.get(lang, "tv.cc_switch_profile"), () -> { h.closeSheet(); h.showProfiles(); });
            if (h.kids()) { circles(prayer, guide, arcade, weather); circles(profiles); return; }
            circles(prayer, guide, arcade, weather);
            circles(round(R.drawable.ic_sparkles, I18n.get(lang, "tv.home_chip_ask"), () -> { h.closeSheet(); h.openAssistant(); }),
                round(R.drawable.ic_smartphone, I18n.get(lang, "tv.home_chip_connect_phone"), () -> { h.closeSheet(); h.openPair(); }),
                round(R.drawable.ic_search_cari, I18n.get(lang, "findremote.title"), h::openFindRemote),
                round(R.drawable.ic_settings, I18n.get(lang, look == Look.CLEAN ? "tv.st_title" : "tv.cc_all_settings"), () -> { h.closeSheet(); h.openSheet(new Pengaturan(h)); }));
            java.util.List<Item> more = new java.util.ArrayList<>(); // two to a row
            more.add(new Item(R.drawable.ic_layout_grid, I18n.get(lang, "mod.title"), null, () -> { h.closeSheet(); h.openSheet(new ModuleBoard(h)); }).pill());
            more.add(new Item(R.drawable.ic_film, I18n.get(lang, "watch.title"), null, () -> { h.closeSheet(); h.openSheet(new Tonton(h)); }).pill());
            if (MyMedia.offered(h)) more.add(new Item(R.drawable.ic_image, I18n.get(lang, "media.title"), null, () -> { h.closeSheet(); h.openSheet(new MyMedia(h)); }).pill());
            more.add(new Item(R.drawable.ic_ball, I18n.get(lang, "ball.title"), null, () -> { h.closeSheet(); h.openSheet(new Bola(h, false)); }).pill());
            if (tech.kousozo.tahoetv.core.Region.HOME.equals(Tonton.country(h))) // the rates are to the rupiah
                more.add(new Item(R.drawable.ic_trending, I18n.get(lang, "rate.title"), null, () -> { h.closeSheet(); h.openSheet(new Kurs(h)); }).pill());
            android.view.Display d = h.getWindowManager().getDefaultDisplay(); android.graphics.Point px = new android.graphics.Point(); d.getRealSize(px);
            more.add(new Item(R.drawable.ic_sun, I18n.get(lang, "tv.picture"), px.y + "p · " + Math.round(d.getRefreshRate()) + " Hz",
                () -> { h.closeSheet(); h.start(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)); }).pill());
            more.add(new Item(R.drawable.ic_moon, I18n.get(lang, "tv.calm"), null, () -> { h.closeSheet(); h.openSheet(new Calm.Page(h)); }).pill());
            pairs(more);
            addInputs(h, lang);
        }

        private java.util.List<CleanHome.Inputs.Input> inputs;

        /** The TV's own HDMI and AV ports, two to a row (a box or stick has none). */
        private void addInputs(Home h, String lang) {
            java.util.List<Item> ports = new java.util.ArrayList<>();
            if (inputs == null) inputs = CleanHome.Inputs.list(h); // once: this is filled again on every volume step
            for (CleanHome.Inputs.Input in : inputs) {
                ports.add(new Item(in.icon(), in.title(), in.sub(lang), () -> { h.closeSheet(); CleanHome.Inputs.open(h, in.id); }).pill().on(in.on()));
            }
            pairs(ports);
        }

        private void pairs(java.util.List<Item> l) { for (int i = 0; i < l.size(); i += 2) if (i + 1 < l.size()) add(l.get(i), l.get(i + 1)); else add(l.get(i)); }

        /** The icon-only buttons. Clean names them instead: two capsules to a row. */
        private void circles(Item... l) {
            if (look != Look.CLEAN) { add(l); return; }
            for (Item it : l) { it.round = false; it.pill = true; it.sub = null; }
            pairs(Arrays.asList(l));
        }

        private static Item round(int icon, String title, Runnable go) { return new Item(icon, title, "", go).round(); }

        /** The remote's name and battery (a warning when low), or the usual caption without a Bluetooth remote. */
        private static String remoteLine(Home h, String lang) {
            String r = FindRemote.summary(h, lang);
            return r != null ? r : I18n.get(lang, "tv.cc_bluetooth_sub");
        }

        private void addProfileHeader(Home h, String lang) {
            LinearLayout who = new LinearLayout(h); who.setGravity(Gravity.CENTER_VERTICAL);
            who.setContentDescription(I18n.get(lang, "tv.control_center")); // tvOS 26: no title, the controls speak for themselves
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(Acct.hm(h), java.util.Locale.US); f.setTimeZone(Prayer.tz(h));
            String prayer = h.prayerLine();
            if (look == Look.FLOW) { // a large clock heads the sheet
                String pat = Acct.clockPattern(h, false).replace("a", "").trim();
                TextClock t = new TextClock(h); t.setFormat12Hour(pat); t.setFormat24Hour(pat); t.setTimeZone(Prayer.tz(h).getID());
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 84 * S); t.setTypeface(Ui.font(h, 600)); t.setTextColor(Flow.TEXT); t.setIncludeFontPadding(false); t.setLetterSpacing(-0.03f);
                panel.addView(t);
                java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.forLanguageTag(lang)); df.setTimeZone(Prayer.tz(h));
                prayer = df.format(new java.util.Date()) + (prayer.isEmpty() ? "" : "  ·  " + prayer);
            }
            if (prayer.isEmpty() || look == Look.CLEAN) return;
            who.addView(ptv(h, prayer, 20, 400, Ui.a(0xCC, Ui.TEXT)));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2); wl.bottomMargin = Math.round(8 * S);
            panel.addView(who, wl);
        }

        private void addVolumeAndMediaRows(Home h, String lang) {
            AudioManager am = (AudioManager) h.getSystemService(Context.AUDIO_SERVICE);
            int v = am.getStreamVolume(AudioManager.STREAM_MUSIC), max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            Runnable outputs = h.kids() ? null : () -> { h.closeSheet(); h.openSheet(new Popup(h, Popup.AUDIO)); }; // OK: where the sound goes
            add(new Item(R.drawable.ic_volume_2, I18n.get(lang, "tv.cc_volume"), Math.round(100f * v / max) + "%   ◀ ▶", outputs).wide().level((float) v / max)
                    .adjust(dir -> am.adjustSuggestedStreamVolume(dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.STREAM_MUSIC, 0)));
            if (h.phoneMedia != null) {
                boolean playing = h.phoneMedia.optBoolean("playing");
                add(new Item(playing ? R.drawable.ic_pause : R.drawable.ic_play, h.phoneMedia.optString("title"),
                        I18n.get(lang, "tv.cc_on_phone", h.phoneMedia.optString("artist")), () -> {
                    h.phoneMediaCommand(playing ? "pause" : "play");
                }).wide().on(playing).adjust(dir -> h.phoneMediaCommand(dir > 0 ? "next" : "prev")));
                if (!h.kids()) add(new Item(R.drawable.ic_music, I18n.get(lang, "song.lyrics"), "", () -> { h.closeSheet(); h.openSheet(new Lirik(h)); }).wide());
            }
        }

        static String ssid(Context c) {
            android.net.wifi.WifiInfo info = ((WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).getConnectionInfo();
            String s = info == null ? null : info.getSSID();
            boolean hidden = s == null || s.contains("unknown ssid") || s.equals("0x");
            if (!hidden) return s.replace("\"", "");
            // Android 9 hides the SSID without location access; the link itself may still be up.
            String lang = TvViewer.get(c).getLanguage();
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo(); // not location-gated, unlike the SSID / network id
            boolean up = ni != null && ni.isConnected() && ni.getType() == android.net.ConnectivityManager.TYPE_WIFI;
            return I18n.get(lang, up ? "tv.cc_wifi_on" : "tv.cc_wifi_off");
        }
    }

    // ---------------------------------------------------------------- App menu (hold OK)

    /** Extra channel languages (#71): iptv-org per-language playlists loaded on top of the chosen countries. */
    static final class ChannelLanguages extends Grid {
        ChannelLanguages(Home h) { super(h, 560, Gravity.CENTER); rebuild(); }

        @Override void fill() {
            Home h = home;
            String lang = TvViewer.get(h).getLanguage();
            header(I18n.get(lang, "ui.channel_languages_sub"), I18n.get(lang, "ui.channel_languages"));
            List<String> codes = tech.kousozo.tahoetv.core.Region.channelLanguages();
            for (int i = 0; i < codes.size(); i += 2) {
                Item a = item(h, codes.get(i));
                if (i + 1 < codes.size()) add(a, item(h, codes.get(i + 1))); else add(a.wide());
            }
        }

        private Item item(Home h, String code) {
            Viewer v = TvViewer.get(h);
            boolean on = v.getChannelLanguages().contains(code);
            java.util.Locale loc = java.util.Locale.forLanguageTag(code);
            String name = loc.getDisplayLanguage(loc);
            return new Item(R.drawable.ic_tv, name.isEmpty() ? code : name, null, () -> {
                Viewer cur = TvViewer.get(h);
                List<String> next = new ArrayList<>(cur.getChannelLanguages());
                if (!next.remove(code)) next.add(code);
                TvViewer.save(h, cur.withChannelLanguages(next));
                Live.cached = null;
                rebuild();
            }).on(on);
        }
    }

    /** A phone on this Wi-Fi asks to connect without a code (#180): approve once with OK, or decline. */
    static final class PairApprove extends Grid {
        final Companion companion; final String id, device, code; boolean decided;

        /** [code]: to type on the phone; null for one that can't. */
        PairApprove(Home h, Companion c, String id, String device, String code) {
            super(h, 560, Gravity.CENTER);
            this.companion = c; this.id = id; this.device = device; this.code = code;
            rebuild();
        }

        @Override void fill() {
            Home h = home;
            String lang = TvViewer.get(h).getLanguage();
            if (code == null) header(I18n.get(lang, "tv.pair_request_eb"), I18n.get(lang, "tv.pair_request_title", device));
            else header(I18n.get(lang, "tv.pair_type_on", device), code.substring(0, 3) + " " + code.substring(3));
            add(new Item(R.drawable.ic_smartphone, I18n.get(lang, "tv.pair_allow"), I18n.get(lang, code == null ? "tv.pair_allow_sub" : "tv.pair_allow_nocode"),
                    () -> { decided = true; companion.approvePair(id); h.closeSheet(); }).wide().on(true));
            add(new Item(R.drawable.ic_lock, I18n.get(lang, "tv.pair_deny"), null,
                    () -> { decided = true; companion.requests.deny(id); h.closeSheet(); }).wide());
        }

        @Override public void onClose() { if (!decided) companion.requests.deny(id); super.onClose(); }
        @Override public boolean stays() { return false; }
    }

    static final class AppMenu extends Grid {
        final Home.App app; final boolean tile;

        /** [anchor]: the dock tile it was opened from, or null (Material Flow and Clean draw their own). */
        AppMenu(Home h, Home.App app, Tile anchor) {
            super(h, 340, Gravity.CENTER);
            this.app = app; tile = anchor != null;
            dim(0x66000000);
            rebuild();
        }

        @Override void fill() {
            Home h = home;
            String lang = TvViewer.get(h).getLanguage();
            header(I18n.get(lang, app.port && !HomeDock.cast(app) ? "tv.clean_inputs" : app.system ? "tv.home_sys_app" : "tv.app_label"), app.label);
            add(new Item(app.module != null ? R.drawable.ic_download : R.drawable.ic_play, I18n.get(lang, app.module != null ? "common.install" : "tv.open"), null, () -> { h.closeSheet(); h.launch(app.launch, app, tile ? h.focusedTile() : null); }).wide());
            if (h.kids()) return;
            if (LiveTv.PKG.equals(app.pkg) && h.mediaHome != null) // opening ONCE Live goes straight to the TV; its page with films and recordings is here
                add(new Item(R.drawable.ic_layout_grid, I18n.get(lang, "tv.mh_tab_film") + " · " + I18n.get(lang, "tv.mh_tab_rec") + " · " + I18n.get(lang, "tv.mh_tab_schedule"), null, () -> { h.closeSheet(); h.openMediaCenter(); }).wide());
            if (app.pkg.equals(Trending.YT) && !h.trending.isEmpty()) {
                Trending.Video v = h.trending.get(h.trendIndex % h.trending.size());
                add(new Item(R.drawable.ic_tv, I18n.get(lang, "tv.play_trending"), v.title, () -> { h.closeSheet(); h.start(Trending.watch(v.id)); }).wide());
            }
            List<String> pins = HomeDock.dockPackages(h);
            for (Iterator<String> it = pins.iterator(); it.hasNext(); ) { // apps no longer on the TV hold no place: Move goes one visible step
                String p = it.next(); boolean here = p.equals(app.pkg);
                for (Home.App x : h.all) if (x.pkg.equals(p)) { here = true; break; }
                if (!here) it.remove();
            }
            final int shown = HomeDock.fit(h, pins), at = pins.indexOf(app.pkg);
            if (at >= 0) {
                add(new Item(R.drawable.ic_pin_off, I18n.get(lang, "tv.unpin_dock"), null, () -> { pins.remove(app.pkg); h.closeSheet(); HomeDock.saveDock(h, pins); }),
                    new Item(R.drawable.ic_arrow_left_right, I18n.get(lang, "tv.move"), (at < shown ? (at + 1) + " / " + shown : "") + "  ·  ◀ ▶", null).adjust(dir -> {
                        int i = pins.indexOf(app.pkg), j = i + dir;
                        if (j >= 0 && j < shown) { Collections.swap(pins, i, j); HomeDock.saveDock(h, pins); }
                    }));
            } else if (pins.size() < HomeDock.dockSlotCap(h)) // the pinned ones: Classic's row also lists every other app
                add(new Item(R.drawable.ic_pin, I18n.get(lang, "tv.pin_dock"), null, () -> { pins.add(app.pkg); h.closeSheet(); HomeDock.saveDock(h, pins); }).wide());
            else add(new Item(R.drawable.ic_pin, I18n.get(lang, "tv.dock_full"), I18n.get(lang, "tv.dock_remove_one", String.valueOf(HomeDock.dockSlotCap(h))), null).wide());
            if (!h.guest()) add(new Item(R.drawable.ic_image, I18n.get(lang, "tv.pack_title"), null, () -> { h.closeSheet(); h.openSheet(new PackSheet(h, app)); }).wide());
            Item info = new Item(R.drawable.ic_info, I18n.get(lang, "tv.info"), null, () -> { h.closeSheet(); h.start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg))); });
            if (app.module != null || app.port) { /* not installed yet, or not an app at all: no app info or uninstall */ }
            else if (app.system) add(info.wide());
            else add(info, new Item(R.drawable.ic_trash_2, I18n.get(lang, "tv.uninstall"), null, () -> { h.closeSheet(); h.start(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg))); }));
        }

        @Override public boolean stays() { return false; }

        @Override public boolean key(KeyEvent e) {
            if ((e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || e.getKeyCode() == KeyEvent.KEYCODE_ENTER) && e.getRepeatCount() > 0) return true;
            return super.key(e);
        }
    }
}
