package tv.clean.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import tech.kousozo.tahoetv.core.Epg;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.LocalTv;
import tech.kousozo.tahoetv.core.OnboardingText;

/** ONCE Live "Grid" layout: the classic programme guide. A preview and the focused programme on top, and below it one row per
 *  channel with its programmes laid out on a time ruler. ◀ ▶ move through programmes (past the edge the window shifts an hour),
 *  ▲ ▼ change channel, OK watches. Built inside {@link Live}, which still loads the channels and guide. */
final class LiveGrid {
    static final long SLOT = 30 * 60_000L, SPAN = 2 * 60 * 60_000L; // 30-min ruler marks, two hours on screen

    final Live a;
    final String lang;
    TextView clock, iChan, iTitle, iTime, iDesc, iNext;
    LinearLayout rows, ruler;
    FrameLayout area;
    View nowLine;
    List<LocalTv.Entry> chans = new ArrayList<>();
    long offset = 0;           // window shift in ms, in whole hours
    int chanW, gridW, rowH;

    LiveGrid(Live a) { this.a = a; this.lang = TvViewer.get(a).getLanguage(); }

    int px(float v) { return a.px(v); }

    View build() {
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(Ui.DEEP);
        a.root = root;
        LinearLayout page = new LinearLayout(a); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(px(64), px(48), px(64), px(32));

        // ---- top: preview + focused programme
        LinearLayout top = new LinearLayout(a);
        FrameLayout pv = new FrameLayout(a);
        pv.setBackground(a.box(0xFF000000, 16, 0, 0)); Ui.clip(pv, px(16));
        android.view.TextureView tex = new android.view.TextureView(a);
        pv.addView(tex, new FrameLayout.LayoutParams(-1, -1));
        TextView badge = a.t(I18n.get(lang, "tv.mh_live"), 14.3f, 600, 0xFFFFFFFF); badge.setLetterSpacing(0.12f);
        badge.setPadding(px(13), px(5), px(13), px(5)); badge.setBackground(a.box(Ui.LIVE_BADGE, Ui.R_BTN, 0, 0));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); bl.setMarginStart(px(14)); bl.topMargin = px(14);
        pv.addView(badge, bl);
        a.preview = new LivePreview(a, tex, badge);
        if (LivePreview.enabled(a)) top.addView(pv, new LinearLayout.LayoutParams(px(560), px(315)));
        LinearLayout info = new LinearLayout(a); info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(a); head.setGravity(Gravity.CENTER_VERTICAL);
        iChan = a.t("", 22, 600, 0x99FFFFFF); iChan.setLetterSpacing(0.08f);
        head.addView(iChan, new LinearLayout.LayoutParams(0, -2, 1));
        clock = a.t("", 30, 500, 0xFFFFFFFF);
        head.addView(clock);
        info.addView(head);
        iTitle = a.t("", 44, 600, 0xFFFFFFFF); iTitle.setLetterSpacing(-0.02f);
        iTime = a.t("", 24, 600, Ui.ACCENT);
        iDesc = a.t("", 22, 400, 0xB3FFFFFF); iDesc.setSingleLine(false); iDesc.setMaxLines(3);
        iNext = a.t("", 21, 500, 0x80FFFFFF);
        info.addView(iTitle, a.lp(10)); info.addView(iTime, a.lp(8)); info.addView(iDesc, a.lp(10)); info.addView(iNext, a.lp(10));
        a.sub = iNext; // Live writes "loading…" / the region line here until a programme is focused
        a.sub.setText(I18n.get(lang, "tv.guide_loading"));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, px(315), 1); il.setMarginStart(px(36));
        top.addView(info, il);
        page.addView(top);

        // ---- grid: ruler + rows, with a line at "now"
        int W = a.getResources().getDisplayMetrics().widthPixels;
        chanW = px(340); gridW = W - px(128) - chanW; rowH = px(76);
        ruler = new LinearLayout(a);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, px(44)); rl.topMargin = px(24);
        page.addView(ruler, rl);
        area = new FrameLayout(a);
        rows = new LinearLayout(a); rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(a); sv.setVerticalScrollBarEnabled(false); sv.addView(rows);
        sv.setSmoothScrollingEnabled(true);
        area.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        nowLine = new View(a); nowLine.setBackgroundColor(Ui.ACCENT); nowLine.setAlpha(0.55f);
        area.addView(nowLine, new FrameLayout.LayoutParams(px(3), -1));
        page.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        Ui.direction(root);
        tick();
        return root;
    }

    long start() { long now = System.currentTimeMillis(); return now - now % SLOT + offset; }
    int x(long t) { return (int) ((t - start()) * (double) gridW / SPAN); }

    void tick() {
        clock.setText(java.time.format.DateTimeFormatter.ofPattern(Acct.clockPattern(a, false)).withZone(TvViewer.get(a).getZone()).format(Instant.now()));
        if (nowLine != null) {
            int nx = x(System.currentTimeMillis());
            nowLine.setVisibility(nx >= 0 && nx <= gridW ? View.VISIBLE : View.GONE);
            nowLine.setTranslationX(chanW + nx);
        }
        a.ui.removeCallbacks(ticker); a.ui.postDelayed(ticker, 30_000);
    }
    final Runnable ticker = this::tick;

    void show(List<LocalTv.Entry> list) {
        if (list != chans) chanCells.clear(); // a new list: old cells (and their logos) can go
        chans = list;
        View f = a.getCurrentFocus();
        Object[] on = f != null && f.getTag() instanceof Object[] ? (Object[]) f.getTag() : null;
        int row = on != null ? list.indexOf(on[0]) : 0; // the list may come back in another order
        if (row < 0) redraw(Math.min((int) on[2], Math.max(0, list.size() - 1)), null); // that channel is gone
        else redraw(row, on != null ? (Epg.Programme) on[1] : null);
    }

    private Epg.Programme keep; // found again by itself where it still exists: narrow cells are drawn wider than their time
    /** Channel 000 (the first row) changed: redraw around the programme the viewer is on. False when they are far down the list; ask again later. */
    boolean onceChanged() {
        if (chans.isEmpty() || chans.get(0) != LiveTv.ONCE_CHANNEL) return true;
        View f = a.getCurrentFocus();
        Object[] on = f != null && f.getTag() instanceof Object[] ? (Object[]) f.getTag() : null;
        int row = on != null ? (int) on[2] : f == null ? 0 : -1; // focus outside the grid stays there
        if (row >= BATCH) return false;
        redraw(row, on != null ? (Epg.Programme) on[1] : null);
        return true;
    }

    /** New data under the viewer: every row again, with focus on the programme [p] they were on. */
    private void redraw(int row, Epg.Programme p) {
        keep = p;
        rebuild(row, p != null ? Math.max(0, x(p.getStart().toEpochMilli())) : -1);
        keep = null;
    }

    /** Draw the ruler and every row for the current window; focus [row], at the cell under [atX] (or the one on air). */
    void rebuild(int row, int atX) {
        ruler.removeAllViews();
        ruler.addView(new View(a), new LinearLayout.LayoutParams(chanW, 1));
        java.time.format.DateTimeFormatter hm = java.time.format.DateTimeFormatter.ofPattern(Acct.hm(a)).withZone(TvViewer.get(a).getZone());
        for (long t = start(); t < start() + SPAN; t += SLOT) {
            TextView m = a.t(hm.format(Instant.ofEpochMilli(t)), 21, 500, 0x99FFFFFF);
            m.setPadding(px(10), 0, 0, 0); m.setGravity(Gravity.CENTER_VERTICAL);
            ruler.addView(m, new LinearLayout.LayoutParams(gridW * (int) (SLOT / 60_000) / (int) (SPAN / 60_000), -1));
        }
        rows.removeAllViews();
        int gen = ++generation;
        Instant now = Instant.now(), from = Instant.ofEpochMilli(start()), to = Instant.ofEpochMilli(start() + SPAN);
        View[] want = {null};
        // only the rows up to just past the focus exist; more are added as focus nears the end (extend()). Building all
        // 2,600 channels made ~65k views and ~700 MB on a 1 GB stick.
        built = Math.min(chans.size(), Math.max(BATCH, row + BATCH));
        for (int i = 0; i < built; i++) addRow(i, row, atX, now, from, to, want);
        tick();
        if (want[0] != null) { View w = want[0]; w.post(w::requestFocus); }
    }

    static final int BATCH = 20;
    int generation, built;

    /** Focus reached row [row]: make sure a screenful of rows exists below it. */
    void extend(int row) {
        if (row < built - 8 || built >= chans.size()) return;
        Instant now = Instant.now(), from = Instant.ofEpochMilli(start()), to = Instant.ofEpochMilli(start() + SPAN);
        int end = Math.min(chans.size(), built + BATCH);
        for (int i = built; i < end; i++) addRow(i, -1, -1, now, from, to, new View[1]);
        built = end;
    }

    void addRow(int i, int row, int atX, Instant now, Instant from, Instant to, View[] want) {
        {
            LocalTv.Entry e = chans.get(i);
            LinearLayout r = new LinearLayout(a);
            // channel cell: number, logo, name; kept across rebuilds so the logos don't download again
            View c = chanCells.get(e);
            if (c != null && c.getParent() != null) ((android.view.ViewGroup) c.getParent()).removeView(c);
            if (c == null) { c = chanCell(e, i); chanCells.put(e, c); }
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(chanW - px(6), -1); cl.setMarginEnd(px(6));
            r.addView(c, cl);
            // programmes inside the window; one "no schedule" block when the guide has none
            List<Epg.Programme> s = Epg.of(Live.epg).schedule(e.getName(), from, e.getChannel().getTvgId());
            List<Epg.Programme> in = new ArrayList<>();
            for (Epg.Programme p : s) if (p.getStart().isBefore(to)) in.add(p);
            int used = 0;
            if (in.isEmpty()) {
                View b = cell(e, null, i, gridW, now);
                r.addView(b, new LinearLayout.LayoutParams(gridW, -1));
                if (i == row) want[0] = b;
            } else for (int k = 0; k < in.size(); k++) {
                Epg.Programme p = in.get(k);
                int x0 = Math.max(0, x(p.getStart().toEpochMilli())), x1 = Math.min(gridW, x(p.getStop().toEpochMilli()));
                if (k == 0 && x0 > 0) { r.addView(new View(a), new LinearLayout.LayoutParams(x0, 1)); used = x0; }
                int w = Math.max(px(8), x1 - used);
                View b = cell(e, p, i, w, now);
                r.addView(b, new LinearLayout.LayoutParams(w, -1));
                if (i == row && (want[0] == null || p.equals(keep) || (!in.contains(keep) && (atX >= 0 ? used <= atX : !p.getStart().isAfter(now))))) want[0] = b;
                used += w;
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, rowH); rp.bottomMargin = px(6);
            rows.addView(r, rp);
        }
    }

    final java.util.Map<LocalTv.Entry, View> chanCells = new java.util.IdentityHashMap<>();

    View chanCell(LocalTv.Entry e, int i) {
            LinearLayout c = new LinearLayout(a); c.setGravity(Gravity.CENTER_VERTICAL);
            c.setPadding(px(14), 0, px(14), 0); c.setBackground(a.box(0x0FFFFFFF, 10, 0, 0));
            TextView num = a.t(String.valueOf(chans.get(0) == LiveTv.ONCE_CHANNEL ? i : i + 1), 21, 500, 0x80FFFFFF);
            c.addView(num, new LinearLayout.LayoutParams(px(46), -2));
            FrameLayout lb = new FrameLayout(a);
            android.widget.ImageView lg = new android.widget.ImageView(a); lg.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            TextView lf = a.t("", 18, 700, 0xCCFFFFFF); lf.setGravity(Gravity.CENTER);
            lb.addView(lf, new FrameLayout.LayoutParams(-1, -1)); lb.addView(lg, new FrameLayout.LayoutParams(-1, -1));
            Ui.bindLogo(e.getChannel().getLogo(), lg, lf, e.getName());
            c.addView(lb, new LinearLayout.LayoutParams(px(64), px(40)));
            TextView nm = a.t(e.getName(), 23, 500, 0xFFFFFFFF);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1); nl.setMarginStart(px(14)); c.addView(nm, nl);
            return c;
    }

    /** One programme block. Tag: {entry, programme, row}. */
    java.time.format.DateTimeFormatter hmFmt;
    View cell(LocalTv.Entry e, Epg.Programme p, int row, int w, Instant now) {
        boolean onAir = p != null && !p.getStart().isAfter(now) && p.getStop().isAfter(now);
        if (hmFmt == null) hmFmt = java.time.format.DateTimeFormatter.ofPattern(Acct.hm(a)).withZone(TvViewer.get(a).getZone());
        java.time.format.DateTimeFormatter hm = hmFmt;
        LinearLayout b = new LinearLayout(a); b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(px(14), 0, px(10), 0);
        int bg = onAir ? 0x1FFFFFFF : 0x0DFFFFFF;
        b.setBackground(a.box(bg, 8, 0x14FFFFFF, 1));
        TextView t1 = a.t(p != null ? p.getTitle() : I18n.get(lang, Live.epg == null ? "tv.guide_loading_sched" : "tv.guide_no_sched"), 22, onAir ? 600 : 500, 0xFFFFFFFF);
        TextView t2 = a.t(p != null ? hm.format(p.getStart()) + " – " + hm.format(p.getStop()) : "", 18, 500, 0x80FFFFFF);
        b.addView(t1);
        if (p != null && w > px(140)) b.addView(t2);
        b.setFocusable(true); b.setFocusableInTouchMode(true);
        b.setTag(new Object[]{e, p, row});
        b.setOnFocusChangeListener((v, f) -> {
            b.setBackground(f ? a.box(Ui.PRIMARY, Ui.R_SMALL, 0, 0) : a.box(bg, Ui.R_SMALL, 0x14FFFFFF, 1));
            t1.setTextColor(f ? Ui.ON_PRIMARY : 0xFFFFFFFF); t2.setTextColor(f ? Ui.a(0x99, Ui.ON_PRIMARY) : 0x80FFFFFF);
            if (f) { focus(e, p); extend(row); }
        });
        b.setOnClickListener(v -> a.watch(e));
        b.setOnLongClickListener(v -> { a.channelDetail(e); return true; });
        b.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            ViewGroupHelper g = new ViewGroupHelper(v);
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT && g.last()) { offset += 60 * 60_000L; rebuild(row, 0); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && g.first()) {
                if (offset > 0) { offset -= 60 * 60_000L; rebuild(row, gridW - 1); }
                return true; // the channel column is not focusable
            }
            return false;
        });
        return b;
    }

    /** Is this the first / last programme of its row? */
    static final class ViewGroupHelper {
        final android.view.ViewGroup p; final int i;
        ViewGroupHelper(View v) { p = (android.view.ViewGroup) v.getParent(); i = p.indexOfChild(v); }
        boolean first() { for (int k = i - 1; k >= 0; k--) if (p.getChildAt(k).isFocusable()) return false; return true; }
        boolean last() { for (int k = i + 1; k < p.getChildCount(); k++) if (p.getChildAt(k).isFocusable()) return false; return true; }
    }

    void focus(LocalTv.Entry e, Epg.Programme p) {
        java.time.format.DateTimeFormatter hm = java.time.format.DateTimeFormatter.ofPattern(Acct.hm(a)).withZone(TvViewer.get(a).getZone());
        iChan.setText(e.getName().toUpperCase(java.util.Locale.ROOT) + "  ·  " + OnboardingText.INSTANCE.category(lang, e.getCategory()));
        iTitle.setText(p != null ? p.getTitle() : e.getName());
        iTime.setText(p != null ? hm.format(p.getStart()) + " – " + hm.format(p.getStop()) : I18n.get(lang, Live.epg == null ? "tv.guide_loading_sched" : "tv.guide_no_sched"));
        iDesc.setText(p != null && p.getDesc() != null ? p.getDesc() : "");
        iDesc.setVisibility(iDesc.getText().length() == 0 ? View.GONE : View.VISIBLE);
        Epg.Programme n = null;
        if (p != null) for (Epg.Programme q : Epg.of(Live.epg).schedule(e.getName(), p.getStop(), e.getChannel().getTvgId()))
            if (!q.getStart().isBefore(p.getStop())) { n = q; break; }
        iNext.setText(n != null ? I18n.get(lang, "tv.guide_next_lbl") + "  " + hm.format(n.getStart()) + "  " + n.getTitle() : "");
        a.cur = e;
        if (a.preview != null) a.preview.focus(a.previewSources(e));
    }

    void stop() { generation++; a.ui.removeCallbacks(ticker); }
}
