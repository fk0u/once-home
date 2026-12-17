package tv.clean.home;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import tech.kousozo.tahoetv.core.Epg;
import tech.kousozo.tahoetv.core.FilmLibrary;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.LocalTv;
import tech.kousozo.tahoetv.core.MediaScraper;
import tech.kousozo.tahoetv.core.OnboardingText;

/** Material Flow's detail page, after the series draft: the picture large on the right fading into plum with a
 *  pink wave, a chip, the title, a meta line, a short description, Watch / Favourite / More, then one row below.
 *  For a channel: what's on, how long is left, and the schedule (or similar channels when the guide has none).
 *  For a library title: film or series, its year and episodes, and the episodes to start from (or more titles). */
final class FlowDetail extends FrameLayout implements Sheet {
    private final Home h;
    private final float S;
    private final String lang;
    private final LocalTv.Entry ch;
    private final FilmLibrary.Title film;
    private final boolean fromLibrary;
    private TextView watch, fav;
    private LinearLayout col; // title, meta, description, actions: one column under the chip

    static FlowDetail channel(Home h, LocalTv.Entry e) { return new FlowDetail(h, e, null, false); }
    static FlowDetail title(Home h, FilmLibrary.Title t) { return new FlowDetail(h, null, t, true); }

    private FlowDetail(Home h, LocalTv.Entry e, FilmLibrary.Title t, boolean fromLibrary) {
        super(h);
        this.h = h; this.ch = e; this.film = t; this.fromLibrary = fromLibrary;
        S = h.W / 1920f; lang = TvViewer.get(h).getLanguage();
        setBackground(Flow.sheet());
        setClickable(true); setClipChildren(false);
        art();
        top();
        if (ch != null) channelText(); else filmText();
        post(() -> { if (watch != null) watch.requestFocus(); });
    }

    // ------------------------------------------------------------------ the picture on the right

    private void art() {
        FrameLayout art = new FrameLayout(h);
        add(this, art, 640, 0, 1280, 800);
        if (ch != null) { // the channel's last frame, else its logo on a soft blob
            art.setBackground(Flow.hero(ch.getName().hashCode()));
            ImageView logo = new ImageView(h); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            TextView fb = text("", 96, 800, 0x8CFFFFFF); fb.setGravity(Gravity.CENTER);
            add(art, fb, 520, 220, 560, 300);
            add(art, logo, 600, 250, 400, 240);
            Ui.bindLogo(ch.getChannel().getLogo(), logo, fb, ch.getName());
            ImageView snap = new ImageView(h); snap.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.addView(snap, new LayoutParams(-1, -1));
            String url = ch.getChannel().getUrl(); int w = px(1280);
            Net.local.execute(() -> { Bitmap b = snapshot(url, w); if (b != null) snap.post(() -> snap.setImageBitmap(b)); });
        } else { // a library title: its poster standing on the blob
            art.setBackground(Flow.hero(film.getKey().hashCode()));
            FrameLayout card = new FrameLayout(h);
            GradientDrawable ph = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF7C45D6, 0xFF4A2470}); ph.setCornerRadius(px(40));
            card.setBackground(ph); Ui.clip(card, px(40)); card.setElevation(px(24));
            TextView fb = text(film.getTitle(), 40, 800, 0xE6FFFFFF); fb.setSingleLine(false); fb.setMaxLines(4); fb.setGravity(Gravity.CENTER); fb.setPadding(px(30), 0, px(30), 0);
            card.addView(fb, new LayoutParams(-1, -1));
            ImageView img = new ImageView(h); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(img, new LayoutParams(-1, -1));
            add(art, card, 700, 70, 420, 630);
            boolean series = film.getKind() == FilmLibrary.Kind.Series;
            MediaScraper.prefetchPoster(film.getTitle(), film.getYear(), series, url -> { img.post(() -> Logos.fetchAsync(url, (Bitmap b) -> { img.setImageBitmap(b); fb.setVisibility(GONE); })); return kotlin.Unit.INSTANCE; });
        }
        View left = new View(h); // the picture melts into the page on the left and at the bottom
        left.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Flow.BG, 0xCC221627, 0x00221627}));
        add(art, left, 0, 0, 560, 800);
        View bottom = new View(h);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x001C1121, 0xF21C1121}));
        add(art, bottom, 0, 520, 1280, 280);
        View wave = new View(h); wave.setBackground(wave());
        add(art, wave, 360, 560, 920, 240);
    }

    /** The pink-to-violet wave along the bottom of the picture (the draft's petals). */
    private static Drawable wave() {
        return new Flow.Layers() {
            @Override void build(Rect b) {
                float w = b.width(), hh = b.height(), l = b.left, t = b.top;
                Path back = new Path();
                back.moveTo(l, t + hh); back.cubicTo(l + w * 0.30f, t + hh * 0.55f, l + w * 0.55f, t + hh * 0.20f, l + w, t + hh * 0.05f);
                back.lineTo(l + w, t + hh); back.close();
                add(back, grad(l, t, l + w, t + hh, 0x997C45D6, 0xCCE47CB8));
                Path front = new Path();
                front.moveTo(l + w * 0.35f, t + hh); front.cubicTo(l + w * 0.55f, t + hh * 0.55f, l + w * 0.78f, t + hh * 0.42f, l + w, t + hh * 0.30f);
                front.lineTo(l + w, t + hh); front.close();
                add(front, grad(l + w * 0.4f, t, l + w, t + hh, Flow.PINK, Flow.ORANGE));
            }
        };
    }

    // ------------------------------------------------------------------ back button

    private void top() {
        FrameLayout back = new FrameLayout(h);
        back.setBackground(round(0x33FFFFFF, 999));
        ImageView ic = Ui.icon(h, R.drawable.ic_arrow_left, 0, Flow.TEXT);
        back.addView(ic, new LayoutParams(px(36), px(36), Gravity.CENTER));
        back.setContentDescription(I18n.get(lang, "tv.flow_back"));
        focusable(back, 999, this::leave, false);
        add(this, back, 96, 56, 76, 76);
    }

    private void leave() {
        if (fromLibrary) h.openSheet(new Film(h)); else h.closeSheet();
    }

    // ------------------------------------------------------------------ a channel

    private void channelText() {
        Epg.Programme p = onAir();
        boolean known = p != null && !p.getTitle().isEmpty();
        chip(R.drawable.ic_tv, I18n.get(lang, "tv.mh_live") + "  ·  " + OnboardingText.INSTANCE.category(lang, ch.getCategory()), Flow.LIVE);
        TextView title = text(known ? p.getTitle() : ch.getName(), 84, 800, 0xFFFFFFFF);
        title.setSingleLine(false); title.setMaxLines(2); title.setLineSpacing(0, 0.92f);
        column().addView(title, new LinearLayout.LayoutParams(px(980), -2));
        List<String> meta = new ArrayList<>();
        if (known) {
            meta.add(ch.getName());
            meta.add(hm(p.getStart()) + " – " + hm(p.getStop()));
            meta.add(I18n.get(lang, "tv.mh_left_min", Math.max(1, (p.getStop().getEpochSecond() - Instant.now().getEpochSecond()) / 60)));
        } // no guide: the chip already says the category, so no meta line
        LinearLayout line = metaLine(meta);
        String desc = known && p.getDesc() != null && !p.getDesc().trim().isEmpty() ? p.getDesc().trim() : I18n.get(lang, "tv.flow_d_live_desc", ch.getName());
        textBlock(line, desc);

        watch = button(I18n.get(lang, "home.watch"), R.drawable.ic_play, true, this::playChannel);
        fav = button("", R.drawable.ic_star, false, () -> { toggleFav(); paintFav(); });
        paintFav();
        TextView more = button(I18n.get(lang, "tv.flow_d_all_channels"), R.drawable.ic_layout_grid, false, () -> { h.closeSheet(); h.start(new Intent(h, Live.class)); });
        actions(watch, fav, more);

        List<Epg.Programme> sched = Live.epg == null ? null : Live.epg.schedule(ch.getName(), Instant.now(), ch.getChannel().getTvgId());
        if (sched != null && !sched.isEmpty()) {
            LinearLayout row = row(I18n.get(lang, "tv.flow_d_schedule"));
            for (int i = 0; i < Math.min(10, sched.size()); i++) row.addView(slot(sched.get(i), i == 0 && !sched.get(0).getStart().isAfter(Instant.now())));
        } else {
            List<LocalTv.Entry> like = similar();
            if (!like.isEmpty()) {
                LinearLayout row = row(I18n.get(lang, "tv.flow_d_similar"));
                for (int i = 0; i < like.size(); i++) row.addView(channelCard(like.get(i), i));
            }
        }
    }

    private Epg.Programme onAir() {
        if (Live.epg == null) return null;
        Instant now = Instant.now();
        List<Epg.Programme> s = Live.epg.schedule(ch.getName(), now, ch.getChannel().getTvgId());
        return s != null && !s.isEmpty() && !s.get(0).getStart().isAfter(now) ? s.get(0) : null;
    }

    /** Up to eight other channels of the same kind (then any), in the guide's order. */
    private List<LocalTv.Entry> similar() {
        List<LocalTv.Entry> out = new ArrayList<>(), all = Live.cached;
        if (all == null) return out;
        for (LocalTv.Entry e : all) if (out.size() < 8 && e != ch && e.getCategory() == ch.getCategory() && !e.getChannel().getUrl().equals(ch.getChannel().getUrl())) out.add(e);
        for (LocalTv.Entry e : all) if (out.size() < 8 && !out.contains(e) && !e.getChannel().getUrl().equals(ch.getChannel().getUrl())) out.add(e);
        return out;
    }

    private void playChannel() { playChannel(ch); }
    private void playChannel(LocalTv.Entry e) {
        h.closeSheet();
        h.start(new Intent(h, LiveTv.class).putExtra("url", e.getChannel().getUrl()));
    }

    private Set<String> favs() { return h.getSharedPreferences("live", android.content.Context.MODE_PRIVATE).getStringSet("fav", new HashSet<>()); }

    private void toggleFav() {
        Set<String> f = new HashSet<>(favs());
        String u = ch.getChannel().getUrl();
        if (!f.remove(u)) f.add(u);
        h.getSharedPreferences("live", android.content.Context.MODE_PRIVATE).edit().putStringSet("fav", f).apply();
        TvViewer.favoritesChanged(h, f); // the same list Live TV keeps (order, phone sync)
    }

    private void paintFav() {
        boolean on = favs().contains(ch.getChannel().getUrl());
        fav.setText(I18n.get(lang, on ? "tv.flow_d_fav_on" : "tv.flow_d_fav_add"));
        fav.setCompoundDrawablesRelative(iconFor(on ? R.drawable.ic_star_filled : R.drawable.ic_star, fav.isFocused() ? Flow.ON_LILAC : on ? Flow.PEACH : Flow.TEXT), null, null, null);
        fav.setTag(R.id.film_poster, on ? R.drawable.ic_star_filled : R.drawable.ic_star);
    }

    /** One programme: its time, its title, and for the one on now a chip and how far along it is. */
    private View slot(Epg.Programme p, boolean now) {
        FrameLayout c = new FrameLayout(h);
        c.setBackground(round(now ? 0xFF3E2A55 : 0xFF2D2133, 30)); // solid: the blobs behind must not show through
        LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(px(26), px(22), px(26), px(20));
        LinearLayout head = new LinearLayout(h); head.setGravity(Gravity.CENTER_VERTICAL);
        if (now) {
            TextView n = text(I18n.get(lang, "tv.flow_d_now"), 20, 700, 0xFFFFFFFF); n.setPadding(px(14), px(4), px(14), px(4)); n.setBackground(round(Flow.LIVE, 999));
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2); nl.setMarginEnd(px(14)); head.addView(n, nl);
        }
        head.addView(text(hm(p.getStart()) + " – " + hm(p.getStop()), 24, 600, Flow.LILAC));
        col.addView(head);
        TextView t = text(p.getTitle().isEmpty() ? ch.getName() : p.getTitle(), 30, 700, 0xFFFFFFFF); t.setSingleLine(false); t.setMaxLines(2);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.topMargin = px(12); col.addView(t, tl);
        c.addView(col, new LayoutParams(-1, -1));
        if (now) {
            long total = Math.max(1, p.getStop().getEpochSecond() - p.getStart().getEpochSecond());
            float f = Math.min(1f, Math.max(0f, (Instant.now().getEpochSecond() - p.getStart().getEpochSecond()) / (float) total));
            View track = new View(h); track.setBackgroundColor(0x33FFFFFF);
            c.addView(track, new LayoutParams(-1, px(6), Gravity.BOTTOM));
            View fill = new View(h); fill.setBackgroundColor(Flow.LILAC);
            c.addView(fill, new LayoutParams(Math.max(px(12), Math.round(px(420) * f)), px(6), Gravity.BOTTOM));
            Ui.clip(c, px(30));
        }
        focusable(c, 30, this::playChannel, true);
        c.setLayoutParams(card(420));
        return c;
    }

    private View channelCard(LocalTv.Entry e, int i) {
        FrameLayout c = new FrameLayout(h);
        c.setBackground(Flow.waves(i, px(30))); Ui.clip(c, px(30));
        ImageView logo = new ImageView(h); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        TextView fb = text("", 48, 800, 0x8CFFFFFF); fb.setGravity(Gravity.CENTER);
        c.addView(fb, new LayoutParams(-1, -1));
        c.addView(logo, new LayoutParams(px(150), px(80), Gravity.CENTER));
        Ui.bindLogo(e.getChannel().getLogo(), logo, fb, e.getName());
        ImageView snap = new ImageView(h); snap.setScaleType(ImageView.ScaleType.CENTER_CROP);
        c.addView(snap, new LayoutParams(-1, -1));
        String url = e.getChannel().getUrl(); int w = px(360);
        Net.local.execute(() -> { Bitmap b = snapshot(url, w); if (b != null) snap.post(() -> snap.setImageBitmap(b)); });
        TextView nm = text(e.getName(), 22, 700, 0xFFFFFFFF); nm.setPadding(px(14), px(5), px(14), px(5)); nm.setBackground(round(0xB31E1424, 999));
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-2, -2); nl.leftMargin = px(16); nl.topMargin = px(14); c.addView(nm, nl);
        c.setContentDescription(e.getName());
        focusable(c, 30, () -> h.openSheet(channel(h, e)), true);
        c.setLayoutParams(card(360));
        return c;
    }

    // ------------------------------------------------------------------ a film or a series

    private void filmText() {
        boolean series = film.getKind() == FilmLibrary.Kind.Series;
        chip(series ? R.drawable.ic_tv : R.drawable.ic_film, I18n.get(lang, series ? "tv.flow_d_series" : "tv.flow_d_film"), Flow.VIOLET);
        TextView title = text(film.getTitle(), 84, 800, 0xFFFFFFFF);
        title.setSingleLine(false); title.setMaxLines(2); title.setLineSpacing(0, 0.92f);
        column().addView(title, new LinearLayout.LayoutParams(px(980), -2));
        List<String> meta = new ArrayList<>();
        if (film.getYear() != null) meta.add(String.valueOf(film.getYear()));
        if (series) meta.add(I18n.get(lang, "tv.film_episodes", String.valueOf(film.getItems().size())));
        meta.add(I18n.get(lang, "tv.flow_d_in_library"));
        textBlock(metaLine(meta), I18n.get(lang, series ? "tv.flow_d_series_desc" : "tv.flow_d_film_desc"));

        watch = button(I18n.get(lang, "home.watch"), R.drawable.ic_play, true, () -> playFilm(0));
        TextView lib = button(I18n.get(lang, "tv.v2_library"), R.drawable.ic_film, false, () -> h.openSheet(new Film(h)));
        actions(watch, lib);

        if (series && !film.getItems().isEmpty()) {
            LinearLayout row = row(I18n.get(lang, "tv.flow_d_episodes"));
            for (int i = 0; i < Math.min(30, film.getItems().size()); i++) row.addView(episode(i));
        } else {
            List<FilmLibrary.Title> more = new ArrayList<>();
            for (FilmLibrary.Title t : Live.library) if (more.size() < 8 && t != film && t.getKind() == film.getKind()) more.add(t);
            if (!more.isEmpty()) {
                LinearLayout row = row(I18n.get(lang, "tv.flow_d_more_titles"));
                for (int i = 0; i < more.size(); i++) row.addView(titleCard(more.get(i), i));
            }
        }
    }

    private void playFilm(int from) {
        List<String> urls = new ArrayList<>();
        List<FilmLibrary.Item> items = film.getItems();
        for (int i = from; i < items.size(); i++) urls.add(items.get(i).getChannel().getUrl());
        h.closeSheet();
        h.start(new Intent(h, RecordingPlayer.class).putExtra("urls", urls.toArray(new String[0])).putExtra("title", film.getTitle()));
    }

    private View episode(int i) {
        FilmLibrary.Item it = film.getItems().get(i);
        FrameLayout c = new FrameLayout(h);
        c.setBackground(Flow.waves(i, px(30))); Ui.clip(c, px(30));
        c.addView(shade(), new LayoutParams(-1, -1));
        FrameLayout play = new FrameLayout(h); play.setBackground(round(0xCC1E1424, 999));
        play.addView(Ui.icon(h, R.drawable.ic_play, 0, 0xFFFFFFFF), new LayoutParams(px(26), px(26), Gravity.CENTER));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(px(56), px(56), Gravity.BOTTOM); pl.leftMargin = px(20); pl.bottomMargin = px(22); c.addView(play, pl);
        int n = it.getEpisode() != null ? it.getEpisode() : i + 1;
        String label = (it.getSeason() != null && it.getSeason() > 1 ? "S" + it.getSeason() + " · " : "") + I18n.get(lang, "tv.flow_d_episode", String.valueOf(n));
        TextView t = text(label, 28, 700, 0xFFFFFFFF);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM); tl.leftMargin = px(92); tl.bottomMargin = px(36); c.addView(t, tl);
        c.setContentDescription(film.getTitle() + ", " + label);
        focusable(c, 30, () -> playFilm(i), true);
        c.setLayoutParams(card(360));
        return c;
    }

    private View titleCard(FilmLibrary.Title t, int i) {
        FrameLayout c = new FrameLayout(h);
        c.setBackground(Flow.waves(i, px(30))); Ui.clip(c, px(30));
        ImageView img = new ImageView(h); img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        c.addView(img, new LayoutParams(-1, -1));
        c.addView(shade(), new LayoutParams(-1, -1));
        TextView name = text(t.getTitle(), 26, 700, 0xFFFFFFFF);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(px(320), -2, Gravity.BOTTOM); nl.leftMargin = px(20); nl.bottomMargin = px(46); c.addView(name, nl);
        TextView year = text(t.getYear() == null ? "" : String.valueOf(t.getYear()), 20, 500, Flow.TEXT2);
        FrameLayout.LayoutParams yl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM); yl.leftMargin = px(20); yl.bottomMargin = px(18); c.addView(year, yl);
        MediaScraper.prefetchPoster(t.getTitle(), t.getYear(), t.getKind() == FilmLibrary.Kind.Series, url -> { img.post(() -> Logos.fetchAsync(url, (Bitmap b) -> img.setImageBitmap(b))); return kotlin.Unit.INSTANCE; });
        c.setContentDescription(t.getTitle());
        focusable(c, 30, () -> h.openSheet(title(h, t)), true);
        c.setLayoutParams(card(360));
        return c;
    }

    private View shade() {
        View v = new View(h);
        v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00140C18, 0x33140C18, 0xD9140C18}));
        return v;
    }

    // ------------------------------------------------------------------ shared pieces

    private void chip(int icon, String label, int color) {
        LinearLayout c = new LinearLayout(h); c.setGravity(Gravity.CENTER_VERTICAL); c.setPadding(px(18), px(9), px(22), px(9));
        c.setBackground(round(color, 999));
        c.addView(Ui.icon(h, icon, 0, 0xFFFFFFFF), new LinearLayout.LayoutParams(px(26), px(26)));
        TextView t = text(label, 24, 700, 0xFFFFFFFF); t.setPadding(px(10), 0, 0, 0); c.addView(t);
        add(this, c, 96, 180, -1, -1);
    }

    private LinearLayout column() {
        if (col == null) { col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL); col.setClipChildren(false); col.setClipToPadding(false); add(this, col, 96, 248, 1100, -1); }
        return col;
    }

    private LinearLayout metaLine(List<String> parts) {
        LinearLayout line = new LinearLayout(h); line.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) { View dot = new View(h); dot.setBackground(round(Flow.TEXT2, 999)); LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(px(7), px(7)); dl.setMargins(px(16), 0, px(16), 0); line.addView(dot, dl); }
            line.addView(text(parts.get(i), 28, 500, Flow.TEXT2));
        }
        return line;
    }

    /** The meta line and the description, placed under the title whatever its height. */
    private void textBlock(LinearLayout meta, String desc) {
        if (meta.getChildCount() > 0) { LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2); ml.topMargin = px(22); col.addView(meta, ml); }
        TextView d = text(desc, 28, 400, 0xD9FFFFFF); d.setSingleLine(false); d.setMaxLines(2); d.setLineSpacing(px(6), 1f);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(px(900), -2); dl.topMargin = px(18); col.addView(d, dl);
    }

    private void actions(TextView... b) {
        LinearLayout row = new LinearLayout(h); row.setGravity(Gravity.CENTER_VERTICAL); row.setClipChildren(false); row.setClipToPadding(false);
        for (int i = 0; i < b.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(i == 0 ? 92 : 84)); if (i > 0) lp.setMarginStart(px(20));
            row.addView(b[i], lp);
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, px(92)); rl.topMargin = px(40); col.addView(row, rl);
    }

    private TextView button(String label, int icon, boolean primary, Runnable click) {
        TextView b = text(label, primary ? 32 : 28, 700, primary ? Flow.ON_LILAC : 0xFFFFFFFF);
        b.setGravity(Gravity.CENTER); b.setPadding(px(primary ? 40 : 32), 0, px(primary ? 44 : 34), 0);
        b.setCompoundDrawablePadding(px(14));
        b.setTag(R.id.film_poster, icon);
        b.setCompoundDrawablesRelative(iconFor(icon, primary ? Flow.ON_LILAC : Flow.TEXT), null, null, null);
        b.setBackground(round(primary ? Flow.LILAC : 0x33FFFFFF, 999));
        b.setFocusable(true); b.setClickable(true);
        b.setOnClickListener(v -> click.run());
        b.setOnFocusChangeListener((v, f) -> {
            if (primary) b.setForeground(f ? ring(0xFFFFFFFF) : null);
            else {
                b.setBackground(round(f ? 0xFFFFFFFF : 0x33FFFFFF, 999)); b.setTextColor(f ? Flow.ON_LILAC : 0xFFFFFFFF); // focused: white, so it never looks like Watch
                if (b == fav) paintFav(); else b.setCompoundDrawablesRelative(iconFor((Integer) b.getTag(R.id.film_poster), f ? Flow.ON_LILAC : Flow.TEXT), null, null, null);
            }
            spring(b, f, 1.06f);
        });
        return b;
    }

    private Drawable iconFor(int res, int tint) {
        Drawable d = h.getDrawable(res).mutate(); d.setTint(tint); d.setBounds(0, 0, px(34), px(34));
        return d;
    }

    /** A titled row that scrolls sideways under the actions. */
    private LinearLayout row(String label) {
        add(this, text(label, 34, 700, 0xFFFFFFFF), 96, 790, -1, -1);
        HorizontalScrollView hs = new HorizontalScrollView(h);
        hs.setHorizontalScrollBarEnabled(false); hs.setClipChildren(false); hs.setClipToPadding(false); hs.setPadding(px(96), px(14), px(96), px(14));
        LinearLayout row = new LinearLayout(h); row.setClipChildren(false);
        hs.addView(row);
        add(this, hs, 0, 836, 1920, 230);
        return row;
    }

    private LinearLayout.LayoutParams card(float w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(w), px(196)); lp.setMarginEnd(px(24));
        return lp;
    }

    private void focusable(View v, float r, Runnable click, boolean lift) {
        v.setFocusable(true); v.setClickable(true);
        v.setOnClickListener(x -> click.run());
        v.setOnFocusChangeListener((x, f) -> { v.setForeground(f ? ring(Flow.LILAC, r) : null); if (lift) spring(v, f, 1.05f); else { v.setBackground(round(f ? 0xFFFFFFFF : 0x33FFFFFF, 999)); if (v instanceof FrameLayout && ((FrameLayout) v).getChildAt(0) instanceof ImageView) ((ImageView) ((FrameLayout) v).getChildAt(0)).setImageTintList(android.content.res.ColorStateList.valueOf(f ? Flow.ON_LILAC : Flow.TEXT)); } });
    }

    private void spring(View v, boolean f, float to) {
        if (Ui.motion(h) <= 0) { v.setScaleX(f ? to : 1f); v.setScaleY(f ? to : 1f); return; }
        v.animate().scaleX(f ? to : 1f).scaleY(f ? to : 1f).setDuration(Ui.dur(h, Ui.MED)).setInterpolator(new OvershootInterpolator(2.2f)).start();
    }

    private GradientDrawable ring(int color) { return ring(color, 999); }
    private GradientDrawable ring(int color, float r) {
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(r)); g.setStroke(px(5), color); g.setColor(0);
        return g;
    }

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(r)); g.setColor(color);
        return g;
    }

    private String hm(Instant t) {
        SimpleDateFormat f = new SimpleDateFormat("HH.mm", Locale.ROOT); f.setTimeZone(Prayer.tz(h));
        return f.format(new Date(t.toEpochMilli()));
    }

    private Bitmap snapshot(String url, int width) {
        java.io.File file = LivePreview.snapshot(h, url);
        if (file == null) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), o);
            int sample = 1; while (o.outWidth / (sample * 2) >= width) sample *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = sample; o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(file.getPath(), o);
        } catch (OutOfMemoryError | RuntimeException ex) { return null; }
    }

    private TextView text(String s, float size, int wght, int color) {
        TextView t = new TextView(h);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * S * Ui.textScale(h));
        t.setTypeface(Ui.font(h, wght)); t.setTextColor(color); t.setText(s);
        t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setIncludeFontPadding(false);
        return t;
    }

    private void add(FrameLayout into, View v, float x, float y, float w, float hh) {
        LayoutParams lp = new LayoutParams(w < 0 ? -2 : px(w), hh < 0 ? -2 : px(hh)); lp.leftMargin = px(x); lp.topMargin = px(y);
        into.addView(v, lp);
    }

    private int px(float v) { return Math.round(v * S); }

    @Override public boolean key(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK) {
            if (!fromLibrary) return false; // Home closes the sheet
            if (e.getAction() == KeyEvent.ACTION_UP) leave();
            return true;
        }
        if (code == KeyEvent.KEYCODE_MENU) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        View f = findFocus();
        if (f == null) { if (watch != null) watch.requestFocus(); return true; }
        int dir = code == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : code == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : code == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : code == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        if (dir != 0) {
            View n = f.focusSearch(dir);
            if (n != null && isAncestor(n)) n.requestFocus();
            return true;
        }
        if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) && e.getRepeatCount() == 0) { f.performClick(); return true; }
        return true;
    }

    private boolean isAncestor(View v) {
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == this) return true;
        return false;
    }

    @Override public void onClose() {}

}
