package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import tech.kousozo.tahoetv.core.Epg;
import tech.kousozo.tahoetv.core.Football;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.LocalTv;

/** Football: the coming matches with the channel each one airs on, and "remind me". The same page lists every reminder. */
final class Bola extends FrameLayout implements Sheet {
    // ------------------------------------------------------------------ what is known

    private static List<Football.Match> cached = new ArrayList<>();
    private static long at;
    private static boolean loading, triedGuide, guideDone;
    private static final List<Runnable> waiting = new ArrayList<>();

    static List<Football.Match> matches() {
        List<Football.Match> out = new ArrayList<>();
        for (Football.Match m : cached) if (m.getAt() > System.currentTimeMillis() - 2 * 3_600_000L) out.add(m); // two hours: still being played
        return out;
    }

    static boolean first(Context c) { return TvViewer.get(c).getFootball(); }

    /** The matches Home leads with: the next [max] within five days, for those who want football first. */
    static List<Football.Match> lead(Home h, int max) {
        List<Football.Match> out = new ArrayList<>();
        if (!first(h) || h.kids()) return out;
        for (Football.Match m : matches()) if (out.size() < max && m.getAt() < System.currentTimeMillis() + 5 * 86_400_000L) out.add(m);
        return out;
    }

    /** What Home's match cards show, to know when to draw them again. */
    static String sign(Home h, List<Football.Match> l) {
        StringBuilder b = new StringBuilder();
        for (Football.Match m : l) b.append(m).append(playing(m)).append(place(h, where(h, m))).append(Reminder.has(h, "match|" + m.getId()));
        return b.toString();
    }

    /** Matches from the last look at once, new ones when older than two hours (or [now]). [done] runs on the main thread, also when nothing came. */
    static void look(Context c, boolean now, Runnable done) {
        SharedPreferences p = c.getSharedPreferences("sports", Context.MODE_PRIVATE);
        if (cached.isEmpty() && p.contains("matches")) try { cached = Football.parse(p.getString("matches", "{}")); at = p.getLong("matches_at", 0); } catch (Exception ignored) {}
        long age = System.currentTimeMillis() - at;
        if (!cached.isEmpty() && age < (now ? 5 * 60_000L : 2 * 3_600_000L)) { done.run(); return; }
        waiting.add(done);
        if (loading) return;
        loading = true;
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        Net.bg.execute(() -> {
            List<Football.Match> got = null;
            try {
                got = Football.load(part -> {
                    ui.post(() -> { if (loading && part.size() > cached.size()) { cached = part; for (Runnable r : new ArrayList<>(waiting)) r.run(); } }); // show them as they come
                    return kotlin.Unit.INSTANCE;
                });
            } catch (RuntimeException ignored) {}
            final List<Football.Match> l = got;
            if (l != null && !l.isEmpty()) p.edit().putString("matches", Football.json(l)).putLong("matches_at", System.currentTimeMillis()).apply();
            ui.post(() -> {
                loading = false;
                if (l != null && !l.isEmpty()) { cached = l; at = System.currentTimeMillis(); }
                List<Runnable> w = new ArrayList<>(waiting); waiting.clear();
                for (Runnable r : w) r.run();
            });
        });
    }

    private static final java.util.Map<String, List<Football.Where>> found = new java.util.HashMap<>(); // going through every channel's guide is not free
    private static Object whereList, whereEpg, whereFor;

    /** What is known already, or null. */
    private static List<Football.Where> known(Football.Match m) {
        if (whereList != Live.cached || whereEpg != Live.epg || whereFor != cached) { found.clear(); whereList = Live.cached; whereEpg = Live.epg; whereFor = cached; }
        return found.get(m.getId());
    }

    private static String country(Context c) { String cc = TvViewer.get(c).getCountry(); return cc == null || cc.isEmpty() ? tech.kousozo.tahoetv.core.Region.HOME : cc; }

    /** One match, looked up at once. A page of them uses [search]. */
    static List<Football.Where> where(Context c, Football.Match m) {
        List<Football.Where> w = known(m);
        if (w != null) return w;
        w = Football.where(m, cached, Live.cached == null ? new ArrayList<>() : Live.cached, Live.epg, country(c));
        found.put(m.getId(), w);
        return w;
    }

    private static boolean searching;
    /** Many matches, each through every channel's guide, froze a TV with a long channel list: done in the background, and the page fills in. */
    private static void search(Context c, List<Football.Match> l) {
        if (searching) return;
        searching = true;
        final List<Football.Match> all = cached; final List<LocalTv.Entry> list = Live.cached; final tech.kousozo.tahoetv.core.Epg epg = Live.epg; final String cc = country(c);
        final List<Football.Match> todo = new ArrayList<>(l);
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        Net.bg.execute(() -> {
            java.util.Map<String, List<Football.Where>> got = new java.util.HashMap<>();
            for (Football.Match m : todo) {
                List<Football.Where> w = new ArrayList<>();
                try { w = Football.where(m, all, list == null ? new ArrayList<>() : list, epg, cc); } catch (RuntimeException e) { tech.kousozo.tahoetv.core.DiagLog.error("bola", "jadwal siaran", e); }
                got.put(m.getId(), w);
            }
            ui.post(() -> {
                searching = false;
                if (all == cached && list == Live.cached && epg == Live.epg) { if (!todo.isEmpty()) known(todo.get(0)); found.putAll(got); } // else the page asks again
                if (open != null && open.isAttachedToWindow()) open.draw();
            });
        });
    }

    /** "Airs on Indosiar", "Probably on SCTV" or that nobody knows yet. */
    static String place(Context c, List<Football.Where> w) {
        String lang = TvViewer.get(c).getLanguage();
        if (w.isEmpty()) return I18n.get(lang, "ball.unknown");
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < Math.min(2, w.size()); i++) if (w.get(i).getSure() == w.get(0).getSure()) names.append(i == 0 ? "" : ", ").append(w.get(i).getName());
        return I18n.get(lang, w.get(0).getSure() ? "ball.on" : "ball.maybe", names.toString());
    }

    static boolean playing(Football.Match m) { long d = System.currentTimeMillis() - m.getAt(); return d >= 0 && d < 2 * 3_600_000L; }

    static LocalTv.Entry channel(List<Football.Where> w) { for (Football.Where x : w) if (x.getEntry() != null) return x.getEntry(); return null; }

    static void watch(Home h, LocalTv.Entry e) { h.closeSheet(); h.start(new android.content.Intent(h, LiveTv.class).putExtra("url", e.getChannel().getUrl())); }

    /** OK on a match: the channel while it is being played, else the reminder on or off. True when a reminder is now set. */
    static void press(Home h, Football.Match m) {
        String lang = TvViewer.get(h).getLanguage();
        List<Football.Where> w = where(h, m); LocalTv.Entry e = channel(w);
        if (playing(m)) { if (e != null) watch(h, e); else h.toast(place(h, w)); return; }
        boolean on = Reminder.toggle(h, m, w.isEmpty() ? null : w.get(0));
        h.toast(I18n.get(lang, on ? "remind.match_set" : "tv.live_remind_removed", m.getName()));
    }

    /** A match as a card for Home: the two badges, the time, and where it airs. */
    static FrameLayout card(Home h, Football.Match m, float s, float w, float hgt, float r) {
        String lang = TvViewer.get(h).getLanguage();
        FrameLayout c = new FrameLayout(h);
        int[] p = Identity.pair(m.getHome()), q = Identity.pair(m.getAway());
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Tile.blend(p[0], 0xFF0B0F14, 0.45f), Tile.blend(q[0], 0xFF0B0F14, 0.45f)});
        bg.setCornerRadius(r * s); c.setBackground(bg); Ui.clip(c, r * s);
        if (w / hgt > 2.2f) { // the low cards of the tvOS strip: badges at the sides, the time between them, the place under it
            String[] dt = split(Sports.when(h, lang, m.getAt(), Prayer.tz(h)));
            float bs = hgt * 0.5f;
            c.addView(badge(h, m.getHomeBadge(), m.getHome(), s, bs), at(s, w * 0.06f, hgt * 0.14f, bs, bs));
            c.addView(badge(h, m.getAwayBadge(), m.getAway(), s, bs), at(s, w * 0.94f - bs, hgt * 0.14f, bs, bs));
            float cx = w * 0.06f + bs, cw = w - 2 * cx;
            TextView d = text(h, s, playing(m) ? I18n.get(lang, "tv.mh_live") : dt[0], hgt * 0.13f, 600, 0xD9FFFFFF); d.setGravity(Gravity.CENTER); c.addView(d, at(s, cx, hgt * 0.13f, cw, hgt * 0.19f));
            TextView t = text(h, s, dt[1], hgt * 0.25f, 800, 0xFFFFFFFF); t.setGravity(Gravity.CENTER); c.addView(t, at(s, cx, hgt * 0.31f, cw, hgt * 0.34f));
            TextView o = text(h, s, (Reminder.has(h, "match|" + m.getId()) ? "●  " : "") + place(h, where(h, m)), hgt * 0.14f, 700, 0xFFFFD27A); o.setGravity(Gravity.CENTER);
            c.addView(o, at(s, w * 0.04f, hgt * 0.72f, w * 0.92f, hgt * 0.2f));
            return c;
        }
        float b = hgt * 0.34f;
        c.addView(badge(h, m.getHomeBadge(), m.getHome(), s, b), at(s, w * 0.27f - b / 2, hgt * 0.13f, b, b));
        c.addView(badge(h, m.getAwayBadge(), m.getAway(), s, b), at(s, w * 0.73f - b / 2, hgt * 0.13f, b, b));
        TextView vs = text(h, s, playing(m) ? I18n.get(lang, "tv.mh_live") : "vs", hgt * 0.085f, 700, 0xCCFFFFFF); vs.setGravity(Gravity.CENTER);
        c.addView(vs, at(s, w * 0.4f, hgt * 0.24f, w * 0.2f, hgt * 0.14f));
        TextView n = text(h, s, m.getName(), hgt * 0.096f, 700, 0xFFFFFFFF); n.setGravity(Gravity.CENTER);
        c.addView(n, at(s, w * 0.05f, hgt * 0.53f, w * 0.9f, hgt * 0.15f));
        TextView when = text(h, s, Sports.when(h, lang, m.getAt(), Prayer.tz(h)) + "  ·  " + m.getLeague(), hgt * 0.078f, 500, 0xD9FFFFFF); when.setGravity(Gravity.CENTER);
        c.addView(when, at(s, w * 0.05f, hgt * 0.68f, w * 0.9f, hgt * 0.13f));
        String place = place(h, where(h, m));
        TextView on = text(h, s, (Reminder.has(h, "match|" + m.getId()) ? "●  " : "") + place, hgt * 0.078f, 700, 0xFFFFD27A); on.setGravity(Gravity.CENTER);
        c.addView(on, at(s, w * 0.05f, hgt * 0.81f, w * 0.9f, hgt * 0.13f));
        c.setContentDescription(m.getName() + ". " + Sports.when(h, lang, m.getAt(), Prayer.tz(h)) + ". " + place);
        return c;
    }

    /** "Hari ini 19.00" → the day and the time. */
    private static String[] split(String when) { int i = when.lastIndexOf(' '); return i < 0 ? new String[]{"", when} : new String[]{when.substring(0, i), when.substring(i + 1)}; }

    private static LayoutParams at(float s, float x, float y, float w, float h) {
        LayoutParams lp = new LayoutParams(Math.round(w * s), Math.round(h * s), Gravity.TOP | Gravity.LEFT); lp.leftMargin = Math.round(x * s); lp.topMargin = Math.round(y * s); return lp;
    }

    /** The club's badge, its first letters until (or if never) the picture arrives. */
    private static View badge(Home h, String url, String name, float s, float size) {
        FrameLayout f = new FrameLayout(h);
        TextView t = text(h, s, name.length() > 3 ? name.substring(0, 3).toUpperCase(java.util.Locale.ROOT) : name, size * 0.3f, 800, 0xFFFFFFFF); t.setGravity(Gravity.CENTER);
        GradientDrawable o = new GradientDrawable(); o.setShape(GradientDrawable.OVAL); o.setColor(Identity.pair(name)[0]); t.setBackground(o);
        f.addView(t, new LayoutParams(-1, -1));
        if (url.startsWith("https://")) {
            ImageView i = new ImageView(h); i.setScaleType(ImageView.ScaleType.FIT_CENTER); f.addView(i, new LayoutParams(-1, -1));
            Logos.fetchAsync(url + "/tiny", b -> { i.setImageBitmap(b); t.setVisibility(GONE); });
        }
        return f;
    }

    private static TextView text(Home h, float s, String v, float size, int wght, int color) {
        TextView t = Tonton.text(h, s, v, size, wght, color); t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END); return t;
    }

    // ------------------------------------------------------------------ the page

    private final Home home;
    private final float S;
    private final String lang;
    private boolean reminders; // showing the reminders instead of the matches
    private final LinearLayout body;
    private final TextView title, other, wish, state;
    private String keep = "";  // where to put the focus after a redraw

    Bola(Home h, boolean reminders) {
        super(h);
        home = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage(); this.reminders = reminders;
        setBackground(Tonton.sheetBg(h)); setClickable(true);
        title = text(h, S, "", 46, 600, Ui.TEXT); title.setLetterSpacing(-0.02f);
        put(title, 112, 84, 900, -1);
        state = text(h, S, "", 22, 500, Ui.a(0xCC, Ui.TEXT));
        put(state, 112, 150, 1080, -1);
        other = text(h, S, "", 24, 600, Ui.TEXT); other.setGravity(Gravity.CENTER); other.setPadding(px(36), 0, px(36), 0); other.setTag("other");
        focusable(other, 38, Ui.w(0x1AFFFFFF)); other.setOnClickListener(v -> { this.reminders = !this.reminders; keep = "other"; draw(); });
        wish = text(h, S, "", 24, 600, Ui.TEXT); wish.setGravity(Gravity.CENTER); wish.setPadding(px(36), 0, px(36), 0); wish.setTag("wish");
        focusable(wish, 38, Ui.w(0x1AFFFFFF)); wish.setOnClickListener(v -> { TvViewer.setFootball(h, !first(h)); h.render(false); keep = "wish"; draw(); });
        LinearLayout tops = new LinearLayout(h);
        tops.addView(wish, new LinearLayout.LayoutParams(-2, px(76)));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, px(76)); ol.setMarginStart(px(18)); tops.addView(other, ol);
        LayoutParams tl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END); tl.topMargin = px(88); tl.setMarginEnd(px(112)); addView(tops, tl);
        body = new LinearLayout(h); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(0, 0, 0, px(60));
        ScrollView sv = new ScrollView(h); sv.setVerticalScrollBarEnabled(false); sv.addView(body, new ScrollView.LayoutParams(-1, -2));
        put(sv, 104, 208, 1712, 800);
        put(text(h, S, I18n.get(lang, "ball.credit"), 17, 500, Ui.a(0x80, Ui.TEXT)), 112, 1026, 1500, -1);
        draw();
        open = this;
        look(h, false, () -> { Bola b = open; if (b != null) b.post(() -> { if (!b.isAttachedToWindow()) return; b.done = true; b.draw(); b.guide(); }); }); // the answer may be there before this page is
    }
    private static Bola open; // answers go to the page that is up, so a closed one is not kept in memory by a slow source
    private static void guideIn() { guideDone = true; if (open != null && open.isAttachedToWindow()) open.draw(); }
    private boolean done;

    /** The TV guide says which of this TV's channels has the match. Read once per run of the app; the page fills in when it arrives. */
    private void guide() {
        if (Live.epg != null || triedGuide) return;
        triedGuide = true;
        Live.fetch(home, l -> {}, e -> guideIn(), Bola::guideIn);
        draw();
    }

    private void draw() {
        boolean empty = firstRow() == null; // the focus only waits on a button until there are rows
        View f = findFocus(); if (f != null && f.getTag() != null && keep.isEmpty() && !empty) keep = String.valueOf(f.getTag());
        body.removeAllViews();
        List<Reminder.Item> set = Reminder.all(home);
        title.setText(I18n.get(lang, reminders ? "remind.title" : "ball.title"));
        other.setText(I18n.get(lang, reminders ? "ball.title" : "remind.title") + (reminders || set.isEmpty() ? "" : "  " + set.size()));
        wish.setText((first(home) ? "✓  " : "") + I18n.get(lang, "ball.first")); wish.setVisibility(reminders ? GONE : VISIBLE);
        state.setText(I18n.get(lang, reminders ? "remind.sub" : Live.epg == null && triedGuide && !guideDone ? "ball.looking" : "ball.sub"));
        if (reminders) {
            if (set.isEmpty()) say("remind.none");
            for (Reminder.Item it : set) body.addView(reminder(it), gap(12));
        } else {
            List<Football.Match> l = matches();
            if (l.isEmpty()) say(done ? "ball.none" : "common.loading");
            String day = "";
            List<Football.Match> unknown = new ArrayList<>();
            for (Football.Match m : l) if (known(m) == null) unknown.add(m);
            if (!unknown.isEmpty()) search(home, unknown);
            for (Football.Match m : l) {
                String[] dt = split(Sports.when(home, lang, m.getAt(), Prayer.tz(home))); String d = dt[0];
                if (!d.equals(day)) { body.addView(text(home, S, d, 26, 700, Ui.a(0xE6, Ui.TEXT)), gap(day.isEmpty() ? 4 : 30)); day = d; }
                body.addView(row(m, dt[1]), gap(12));
            }
        }
        View to = keep.isEmpty() ? null : findViewWithTag(keep);
        if (to == null) to = firstRow();
        keep = "";
        final View go = to == null ? other : to;
        if (isAttachedToWindow()) go.requestFocus(); else post(go::requestFocus);
    }

    private View firstRow() { for (int i = 0; i < body.getChildCount(); i++) if (body.getChildAt(i).isFocusable()) return body.getChildAt(i); return null; }

    private void say(String key) { TextView t = Tonton.text(home, S, I18n.get(lang, key), 28, 500, Ui.a(0xCC, Ui.TEXT)); t.setSingleLine(false); body.addView(t, gap(20)); }

    private View row(Football.Match m, String time) {
        List<Football.Where> have = known(m), w = have == null ? new ArrayList<>() : have; // null: still looking
        boolean live = playing(m), on = Reminder.has(home, "match|" + m.getId());
        LinearLayout r = new LinearLayout(home); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(px(28), px(16), px(28), px(16));
        r.addView(text(home, S, time, 30, 700, Ui.TEXT), new LinearLayout.LayoutParams(px(130), -2));
        r.addView(badge(home, m.getHomeBadge(), m.getHome(), S, 60), new LinearLayout.LayoutParams(px(60), px(60)));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(px(60), px(60)); bl.setMarginStart(px(12)); r.addView(badge(home, m.getAwayBadge(), m.getAway(), S, 60), bl);
        LinearLayout c = new LinearLayout(home); c.setOrientation(LinearLayout.VERTICAL);
        c.addView(text(home, S, m.getName(), 28, 600, Ui.TEXT));
        String place = have == null ? I18n.get(lang, "ball.looking") : place(home, w);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = px(4);
        c.addView(text(home, S, m.getLeague() + "  ·  " + place, 21, 600, w.isEmpty() ? Ui.a(0x99, Ui.TEXT) : 0xFFFFD27A), sl);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1); cl.setMarginStart(px(26)); cl.setMarginEnd(px(20)); r.addView(c, cl);
        String act = I18n.get(lang, live ? channel(w) != null ? "home.watch" : "tv.mh_live" : on ? "remind.on" : "remind.me");
        r.addView(chip(act, live || on));
        r.setTag("m" + m.getId()); r.setContentDescription(m.getName() + ". " + time + ". " + place + ". " + act);
        focusable(r, 24, Ui.w(0x0DFFFFFF));
        r.setOnClickListener(v -> { press(home, m); if (isAttachedToWindow()) draw(); });
        return r;
    }

    private View reminder(Reminder.Item it) {
        LinearLayout r = new LinearLayout(home); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(px(28), px(18), px(28), px(18));
        r.addView(Ui.icon(home, it.kind.equals("film") ? R.drawable.ic_film : it.kind.equals("match") ? R.drawable.ic_ball : R.drawable.ic_tv, 0, Ui.ACCENT), new LinearLayout.LayoutParams(px(44), px(44)));
        LinearLayout c = new LinearLayout(home); c.setOrientation(LinearLayout.VERTICAL);
        c.addView(text(home, S, it.title, 28, 600, Ui.TEXT));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = px(4); c.addView(text(home, S, Reminder.line(home, it), 21, 500, Ui.a(0xCC, Ui.TEXT)), sl);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1); cl.setMarginStart(px(26)); cl.setMarginEnd(px(20)); r.addView(c, cl);
        r.addView(chip(I18n.get(lang, "remind.cancel"), false));
        r.setTag("r" + it.key); r.setContentDescription(it.title + ". " + Reminder.line(home, it));
        focusable(r, 24, Ui.w(0x0DFFFFFF));
        r.setOnClickListener(v -> { Reminder.remove(home, it.key); home.toast(I18n.get(lang, "tv.live_remind_removed", it.title)); draw(); });
        return r;
    }

    private TextView chip(String s, boolean on) {
        TextView t = text(home, S, s, 21, 700, on ? Ui.ON_ACCENT : Ui.TEXT); t.setPadding(px(24), px(10), px(24), px(10));
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(40)); g.setColor(on ? Ui.ACCENT : Ui.w(0x1AFFFFFF)); t.setBackground(g);
        return t;
    }

    private void focusable(View v, int radius, int idle) {
        Runnable look = () -> { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(radius)); g.setColor(v.isFocused() ? Ui.w(0x26FFFFFF) : idle);
            if (v.isFocused()) g.setStroke(px(4), Ui.highContrast(home) ? tech.kousozo.tahoetv.core.Brand.HC_FOCUS : Ui.ACCENT); v.setBackground(g); };
        v.setFocusable(true); v.setFocusableInTouchMode(true); v.setClickable(true); look.run();
        v.setOnFocusChangeListener((x, on) -> look.run());
    }

    private LinearLayout.LayoutParams gap(int top) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = px(top); lp.leftMargin = lp.rightMargin = px(8); return lp; }
    private void put(View v, float x, float y, float w, float h) { LayoutParams lp = new LayoutParams(px(w), h < 0 ? -2 : px(h), Gravity.TOP | Gravity.START); lp.setMarginStart(px(x)); lp.topMargin = px(y); addView(v, lp); }
    private int px(float v) { return Math.round(v * S); }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        View f = findFocus();
        if (f == null) { View r = firstRow(); (r == null ? other : r).requestFocus(); return true; }
        int dir = k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : k == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN : k == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : k == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        if (dir != 0) {
            View n = f.focusSearch(dir);
            if (n == null && f != other && f != wish && (dir == View.FOCUS_RIGHT || dir == View.FOCUS_UP)) n = wish.getVisibility() == VISIBLE ? wish : other;
            if (n != null) n.requestFocus();
            return true;
        }
        if ((k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) && e.getRepeatCount() == 0) f.performClick();
        return true;
    }

    @Override public void onClose() { if (open == this) open = null; }

    @Override public void onBack() { open = this; }
}
