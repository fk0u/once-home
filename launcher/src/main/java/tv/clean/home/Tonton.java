package tv.clean.home;

import android.app.SearchManager;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tech.kousozo.tahoetv.core.Discover;
import tech.kousozo.tahoetv.core.I18n;

/** "Where to watch": what is popular, and for one title the services that have it in the viewer's country. OK on a service opens
 *  this very title in its app, or the app store when it isn't installed. Data from JustWatch through the ONCE server. */
final class Tonton extends FrameLayout implements Sheet {
    private static Discover.Titles popular; private static String popularFor = ""; private static long popularAt;

    private final Home home;
    private final float S;
    private final String lang, from; // the search to go back to; null: this page's own list
    private final FrameLayout page;
    private View first;
    private Discover.Title shown;    // the title whose services are on screen
    private String lastId = "";      // where to put the focus when coming back to the list

    Tonton(Home h) { this(h, null, null); }

    /** Straight to one title, from the search page: Back returns to the search for [from]. */
    Tonton(Home h, Discover.Title t, String from) {
        super(h);
        home = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage(); this.from = from;
        setBackground(sheetBg(h));
        setClickable(true);
        page = new FrameLayout(h);
        addView(page, new LayoutParams(-1, -1));
        if (t != null) detail(t); else list();
    }

    static Drawable sheetBg(Home h) { return Look.page(h); }

    static String country(Home h) { String c = TvViewer.get(h).getCountry(); return c == null || c.isEmpty() ? tech.kousozo.tahoetv.core.Region.HOME : c; }

    // ------------------------------------------------------------------ what is popular

    private void list() {
        shown = null; first = null;
        page.removeAllViews();
        TextView title = tv(I18n.get(lang, "watch.title"), 46, 600, Ui.TEXT); title.setLetterSpacing(-0.02f);
        addAt(title, 112, 64, -2, -2);
        addAt(tv(I18n.get(lang, "watch.sub"), 19, 500, Ui.a(0x9E, Ui.TEXT)), 112, 128, 1200, -2);
        TextView find = pill(I18n.get(lang, "tv.cari_title"), R.drawable.ic_search_cari, () -> home.openSheet(new Cari(home)));
        LayoutParams fp = new LayoutParams(-2, px(76), Gravity.TOP | Gravity.END); fp.topMargin = px(64); fp.setMarginEnd(px(112)); page.addView(find, fp);
        LinearLayout body = new LinearLayout(home); body.setOrientation(LinearLayout.VERTICAL); body.setClipChildren(false);
        ScrollView sv = new ScrollView(home); sv.setVerticalScrollBarEnabled(false); sv.setClipToPadding(false); sv.setPadding(px(28), px(8), px(28), px(8));
        sv.addView(body, new ScrollView.LayoutParams(-1, -2));
        addAt(sv, 84, 176, 1752, 904);
        post(() -> { if (first == null) find.requestFocus(); });
        load(body);
    }

    private void load(LinearLayout body) {
        String key = country(home) + lang;
        if (popular != null && popularFor.equals(key) && System.currentTimeMillis() - popularAt < 3_600_000L) { fill(body, popular); return; }
        body.removeAllViews();
        body.addView(tv(I18n.get(lang, "common.loading"), 26, 500, Ui.a(0xCC, Ui.TEXT)));
        String c = country(home);
        Net.bg.execute(() -> {
            Discover.Titles got = null;
            try { got = Discover.titles("", c, lang); } catch (Exception ignored) {}
            final Discover.Titles t = got;
            home.ui.post(() -> {
                if (t != null) { popular = t; popularFor = key; popularAt = System.currentTimeMillis(); }
                if (!isAttachedToWindow() || body.getParent() == null || shown != null) return;
                if (t != null) fill(body, t); else say(body, "watch.err", () -> load(body));
            });
        });
    }

    private void say(LinearLayout body, String key, Runnable retry) {
        body.removeAllViews();
        TextView m = tv(I18n.get(lang, key), 30, 600, Ui.a(0xCC, Ui.TEXT)); m.setSingleLine(false); m.setPadding(0, px(24), 0, px(24));
        body.addView(m, new LinearLayout.LayoutParams(px(1400), -2));
        if (retry == null) return;
        TextView again = pill(I18n.get(lang, "watch.retry"), 0, retry);
        body.addView(again, new LinearLayout.LayoutParams(-2, px(76)));
        again.requestFocus();
    }

    private void fill(LinearLayout body, Discover.Titles t) {
        body.removeAllViews();
        if (t.getItems().isEmpty()) { say(body, t.getCovered() ? "watch.none" : "watch.uncovered", null); return; }
        row(body, I18n.get(lang, "watch.trending"), t.getItems());
        List<Discover.Title> free = new ArrayList<>();
        for (Discover.Title i : t.getItems()) if (i.getFree()) free.add(i);
        if (!free.isEmpty()) row(body, I18n.get(lang, "watch.free"), free);
        body.addView(tv(I18n.get(lang, "watch.credit"), 17, 500, Ui.a(0x80, Ui.TEXT)), top(4));
        View f = first;
        if (f != null) post(f::requestFocus);
    }

    private void row(LinearLayout body, String label, List<Discover.Title> titles) {
        body.addView(tv(label, 30, 600, Ui.TEXT));
        HorizontalScrollView hs = new HorizontalScrollView(home);
        hs.setHorizontalScrollBarEnabled(false); hs.setClipToPadding(false); hs.setPadding(px(20), px(16), px(20), px(16));
        LinearLayout r = new LinearLayout(home); r.setClipChildren(false);
        for (Discover.Title t : titles) {
            View c = card(t); r.addView(c);
            if (first == null || lastId.equals(t.getId())) { first = c; if (lastId.equals(t.getId())) lastId = ""; }
        }
        hs.addView(r);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(1720), -2); lp.setMarginStart(-px(20)); lp.bottomMargin = px(8);
        body.addView(hs, lp);
    }

    private View card(Discover.Title t) {
        int w = px(188);
        LinearLayout col = new LinearLayout(home); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(px(8), px(8), px(8), px(8));
        col.addView(poster(home, t, S, Flow.on(home) ? 28 : 18, false), new LinearLayout.LayoutParams(w, px(282)));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(w, -2); nl.topMargin = px(10);
        col.addView(tv(t.getTitle(), 20, 600, Ui.TEXT), nl);
        String on = t.getOffers().isEmpty() ? "" : t.getOffers().get(0).getName();
        col.addView(tv(on, 16, 500, Ui.a(0x99, Ui.TEXT)), new LinearLayout.LayoutParams(w, -2));
        col.setContentDescription(t.getTitle() + ". " + on);
        focusable(col, 24, 0);
        col.setOnClickListener(v -> detail(t));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2); cp.setMarginEnd(px(20)); col.setLayoutParams(cp);
        return col;
    }

    /** A title's poster, its name on its own colours until (or if never) the picture arrives. */
    static FrameLayout poster(Home h, Discover.Title t, float s, int radius, boolean large) {
        FrameLayout box = new FrameLayout(h);
        GradientDrawable ph = new GradientDrawable(GradientDrawable.Orientation.TL_BR, Flow.on(h) ? Identity.pair(t.getTitle()) : new int[]{0xFF22305A, 0xFF111628});
        ph.setCornerRadius(radius * s); box.setBackground(ph); Ui.clip(box, radius * s);
        TextView name = new TextView(h);
        name.setText(t.getTitle()); name.setTextColor(0xCCFFFFFF); name.setTypeface(Ui.font(h, 700)); name.setTextSize(TypedValue.COMPLEX_UNIT_PX, (large ? 40 : 24) * s);
        name.setGravity(Gravity.CENTER); name.setMaxLines(5); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        int pad = Math.round(12 * s); name.setPadding(pad, pad, pad, pad);
        box.addView(name, new LayoutParams(-1, -1));
        if (t.getPoster().isEmpty()) return box;
        ImageView img = new ImageView(h); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        box.addView(img, new LayoutParams(-1, -1));
        // small pictures for the cards: twenty of the large ones would push everything else out of a 1 GB stick's memory
        Logos.fetchAsync(large ? t.getPoster() : t.getPoster().replace("/s332/", "/s166/"), large ? 400 : 200, b -> { img.setImageBitmap(b); name.setVisibility(GONE); });
        return box;
    }

    // ------------------------------------------------------------------ one title

    private void detail(Discover.Title t) {
        shown = t; first = null;
        page.removeAllViews();
        addAt(poster(home, t, S, Flow.on(home) ? 40 : 28, true), 112, 150, 420, 630);
        LinearLayout col = new LinearLayout(home); col.setOrientation(LinearLayout.VERTICAL); col.setClipChildren(false);
        TextView title = tv(t.getTitle(), 56, 700, Ui.TEXT); title.setSingleLine(false); title.setMaxLines(2); title.setLetterSpacing(-0.02f);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));
        if (!t.getOriginal().isEmpty()) col.addView(tv(t.getOriginal(), 22, 500, Ui.a(0x99, Ui.TEXT)), top(8));
        col.addView(tv(meta(lang, t), 22, 600, Ui.a(0xCC, Ui.TEXT)), top(14));
        TextView about = tv(t.getOverview(), 22, 400, Ui.a(0xCC, Ui.TEXT)); about.setSingleLine(false); about.setMaxLines(4); about.setLineSpacing(0, 1.2f);
        if (!t.getOverview().isEmpty()) col.addView(about, top(18));
        LinearLayout list = new LinearLayout(home); list.setOrientation(LinearLayout.VERTICAL);
        Map<String, String> installed = installed(home);
        for (Discover.Offer o : t.getOffers()) { int gap = first == null ? 0 : 12; list.addView(offer(o, installed), top(gap)); }
        ScrollView sv = new ScrollView(home); sv.setVerticalScrollBarEnabled(false);
        if (t.getOffers().isEmpty()) { TextView no = tv(I18n.get(lang, "watch.no_offers"), 26, 600, Ui.TEXT); no.setSingleLine(false); list.addView(no);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, px(76)); rl.topMargin = px(24); first = remind(t); list.addView(first, rl); }
        sv.addView(list, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1); sl.topMargin = px(26); col.addView(sv, sl);
        addAt(col, 600, 146, 1208, 850);
        addAt(tv(I18n.get(lang, "watch.credit"), 17, 500, Ui.a(0x80, Ui.TEXT)), 112, 1026, 1500, -2);
        if (first == null) { first = col; col.setFocusable(true); col.setFocusableInTouchMode(true); } // nothing to press, but Back must still reach us
        View f = first;
        f.requestFocus(); post(f::requestFocus);
    }

    static String meta(String lang, Discover.Title t) {
        List<String> m = new ArrayList<>();
        m.add(I18n.get(lang, t.getSeries() ? "watch.series" : "watch.movie"));
        if (t.getYear() > 0) m.add(String.valueOf(t.getYear()));
        if (t.getSeries() && t.getSeasons() > 1) m.add(I18n.get(lang, "watch.seasons", String.valueOf(t.getSeasons())));
        if (t.getMinutes() > 0) m.add(I18n.get(lang, "watch.minutes", String.valueOf(t.getMinutes())));
        if (t.getImdb() > 0) m.add("IMDb " + String.format(Locale.forLanguageTag(lang), "%.1f", t.getImdb()));
        for (int i = 0; i < Math.min(2, t.getGenres().size()); i++) m.add(t.getGenres().get(i));
        return android.text.TextUtils.join("  ·  ", m);
    }

    private View offer(Discover.Offer o, Map<String, String> installed) {
        Discover.Launch l = Discover.appFor(o.getId(), o.getName(), o.getUrl(), installed);
        LinearLayout r = new LinearLayout(home); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(px(28), px(18), px(28), px(18));
        LinearLayout c = new LinearLayout(home); c.setOrientation(LinearLayout.VERTICAL);
        c.addView(tv(o.getName(), 28, 600, Ui.TEXT));
        String how = I18n.get(lang, l == null ? "watch.install" : l.getUrl().isEmpty() ? "watch.open_app" : "watch.open");
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2); hl.topMargin = px(6); c.addView(tv(how, 18, 500, l == null ? Ui.a(0x8C, Ui.TEXT) : Ui.a(0xCC, Ui.TEXT)), hl);
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        String pay = I18n.get(lang, "watch.k_" + o.getKind()) + (o.getPrice().isEmpty() ? "" : "  " + o.getPrice());
        r.addView(tv(pay, 22, 600, o.getKind().equals("free") ? 0xFF8BE0A4 : Ui.TEXT));
        r.setContentDescription(o.getName() + ", " + pay + ". " + how);
        focusable(r, 24, Ui.w(0x0DFFFFFF));
        r.setOnClickListener(v -> open(home, o));
        if (first == null) first = r;
        return r;
    }

    // ------------------------------------------------------------------ opening it

    static Map<String, String> installed(Home h) {
        Map<String, String> m = new HashMap<>();
        for (Home.App a : h.all) if (a.module == null && !a.builtin && !a.port) m.put(a.pkg, a.label);
        if (m.isEmpty()) for (String cat : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER}) // Home is still reading its apps
            for (android.content.pm.ResolveInfo r : h.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) m.put(r.activityInfo.packageName, String.valueOf(r.loadLabel(h.getPackageManager())));
        return m;
    }

    /** Opens the title in the service's own app; false when that app isn't on this TV. */
    static boolean openInApp(Home h, int id, String name, String url) {
        Discover.Launch l = Discover.appFor(id, name, url, installed(h));
        if (l == null) return false;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(l.getUrl())).setPackage(l.getPkg());
        if (l.getPkg().equals("com.netflix.ninja")) i.putExtra("source", "30"); // Netflix on TV ignores a link without it
        if (!l.getUrl().isEmpty() && h.getPackageManager().resolveActivity(i, 0) != null) { h.closeSheet(); h.start(i, l.getPkg()); return true; }
        for (Home.App a : h.all) if (a.pkg.equals(l.getPkg())) { h.closeSheet(); h.launch(a.launch, a, null); return true; }
        Intent own = h.getPackageManager().getLeanbackLaunchIntentForPackage(l.getPkg());
        if (own == null) own = h.getPackageManager().getLaunchIntentForPackage(l.getPkg());
        if (own != null) { h.closeSheet(); h.start(own, l.getPkg()); return true; }
        return false;
    }

    private static void open(Home h, Discover.Offer o) {
        if (openInApp(h, o.getId(), o.getName(), o.getUrl())) return;
        String pkg = Discover.storePkg(o.getId(), true);
        Intent store = new Intent(Intent.ACTION_VIEW, Uri.parse(pkg != null ? "market://details?id=" + pkg : "market://search?c=apps&q=" + Uri.encode(o.getName())));
        if (h.getPackageManager().resolveActivity(store, 0) != null) h.start(store); else h.toast(I18n.get(TvViewer.get(h).getLanguage(), "watch.not_on_tv"));
    }

    /** A song on the TV's YouTube; false when there is none. */
    static boolean youtube(Home h, String query) {
        Intent i = new Intent(Intent.ACTION_SEARCH).setPackage(Trending.YT).putExtra(SearchManager.QUERY, query);
        if (h.getPackageManager().resolveActivity(i, 0) == null) return false;
        h.closeSheet(); h.start(i, Trending.YT);
        return true;
    }

    // ------------------------------------------------------------------ Sheet

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) {
            if (shown == null) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                if (from != null) home.backSheet(); else { lastId = shown.getId(); list(); }
            }
            return true;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        View f = findFocus();
        if (f == null) { if (first != null) first.requestFocus(); return true; }
        int dir = k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : k == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : k == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : k == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        if (dir != 0) { View n = f.focusSearch(dir); if (n != null) n.requestFocus(); return true; }
        if ((k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) && e.getRepeatCount() == 0) f.performClick();
        return true;
    }

    @Override public void onClose() {}

    // ------------------------------------------------------------------ views

    private void focusable(View v, int radius, int idle) {
        v.setBackground(frame(false, radius, idle));
        v.setFocusable(true); v.setFocusableInTouchMode(true); v.setClickable(true);
        v.setOnFocusChangeListener((x, on) -> v.setBackground(frame(on, radius, idle)));
    }

    private GradientDrawable frame(boolean on, int radius, int idle) {
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(radius)); g.setColor(on ? Ui.w(0x26FFFFFF) : idle);
        if (on) g.setStroke(px(4), Ui.highContrast(home) ? tech.kousozo.tahoetv.core.Brand.HC_FOCUS : Flow.on(home) ? Flow.LILAC : Ui.ACCENT);
        return g;
    }

    private TextView pill(String label, int icon, Runnable go) {
        TextView t = tv(label, 24, 600, Ui.TEXT); t.setGravity(Gravity.CENTER); t.setPadding(px(36), 0, px(36), 0);
        if (icon != 0) t.setText(Ui.iconText(t, icon, Ui.TEXT, label));
        focusable(t, 38, Ui.w(0x1AFFFFFF));
        t.setOnClickListener(v -> go.run());
        return t;
    }

    /** Nobody streams it yet: look again every day and say so when a service has it. */
    private TextView remind(Discover.Title t) {
        boolean set = Reminder.has(home, "film|" + t.getId());
        TextView p = pill(I18n.get(lang, set ? "remind.on" : "remind.film"), R.drawable.ic_bell, () -> {});
        p.setOnClickListener(v -> {
            boolean on = Reminder.toggle(home, t);
            p.setText(Ui.iconText(p, R.drawable.ic_bell, Ui.TEXT, I18n.get(lang, on ? "remind.on" : "remind.film")));
            home.toast(I18n.get(lang, on ? "remind.film_set" : "tv.live_remind_removed", t.getTitle()));
        });
        return p;
    }

    private LinearLayout.LayoutParams top(int m) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = px(m); return lp; }

    private void addAt(View v, float x, float y, float w, float h) {
        LayoutParams lp = new LayoutParams(w < 0 ? -2 : px(w), h < 0 ? -2 : px(h), Gravity.TOP | Gravity.START); lp.setMarginStart(px(x)); lp.topMargin = px(y); page.addView(v, lp);
    }

    private int px(float v) { return Math.round(v * S); }

    private TextView tv(String s, float sizePx, int wght, int color) { return text(home, S, s, sizePx, wght, color); }

    static TextView text(Home h, float scale, String s, float sizePx, int wght, int color) {
        TextView t = new TextView(h);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx * scale * Ui.pageScale(h) * (sizePx >= 40 ? 1.08f : 1.15f));
        t.setTypeface(Ui.face(h, sizePx, wght)); t.setTextColor(color); t.setText(s);
        t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setIncludeFontPadding(false);
        return t;
    }
}
