package tv.clean.home;

import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormatSymbols;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.Modules;

/** The small screens around the module board: adding, moving and changing a card, and reading a feed. */
final class ModulSheets {
    private ModulSheets() {}

    /** What can be added: the ready-made cards go on the board at once, the others ask for their words first. */
    static final class Add extends Sheets.Grid {
        Add(Home h) { super(h, 560, Gravity.CENTER); rebuild(); }
        @Override void fill() {
            String lang = TvViewer.get(home).getLanguage();
            header(I18n.get(lang, "mod.title"), I18n.get(lang, "mod.add"));
            for (String t : Modul.addable(home)) add(new Sheets.Item(Modul.icon(t), I18n.get(lang, "mod." + t), I18n.get(lang, "mod.d_" + t), () -> {
                if (Modules.MANY.contains(t)) { home.openSheet(new Form(home, new Modules.Item(t, "", "feed".equals(t) ? Modules.FEEDS.get(0).getSecond() : "countdown".equals(t) ? LocalDate.now().plusDays(7).toString() : "", ""), true)); return; }
                Modul.save(home, Modules.with(Modul.all(home), new Modules.Item(t, "", "", t)));
                home.backSheet();
            }).wide());
        }
    }

    /** Holding OK on a card. */
    static final class Menu extends Sheets.Grid {
        private final Modules.Item it; private final Runnable open;
        Menu(Home h, Modules.Item it, Runnable open) { super(h, 480, Gravity.CENTER); this.it = it; this.open = open; rebuild(); }
        @Override public boolean stays() { return false; }
        @Override void fill() {
            String lang = TvViewer.get(home).getLanguage(); List<Modules.Item> l = Modul.all(home);
            int at = 0; for (int i = 0; i < l.size(); i++) if (l.get(i).getId().equals(it.getId())) at = i;
            header(I18n.get(lang, "mod.title"), it.getText().isEmpty() ? "feed".equals(it.getType()) ? Modules.feedName(it.getValue()) : I18n.get(lang, "mod." + it.getType()) : it.getText());
            if (open != null) add(new Sheets.Item(Modul.icon(it.getType()), I18n.get(lang, "common.open"), "", () -> { home.backSheet(); open.run(); }).wide());
            if (Modules.MANY.contains(it.getType())) add(new Sheets.Item(R.drawable.ic_settings, I18n.get(lang, "mod.edit"), "", () -> { home.backSheet(); home.openSheet(new Form(home, it, false)); }).wide());
            if (at > 0) add(new Sheets.Item(R.drawable.ic_skip_back, I18n.get(lang, "mod.up"), "", () -> move(-1)).wide());
            if (at < l.size() - 1) add(new Sheets.Item(R.drawable.ic_skip_forward, I18n.get(lang, "mod.down"), "", () -> move(1)).wide());
            add(new Sheets.Item(R.drawable.ic_trash_2, I18n.get(lang, "mod.remove"), "", () -> { Modul.save(home, Modules.without(Modul.all(home), it.getId())); home.backSheet(); }).wide());
        }
        private void move(int by) { Modul.save(home, Modules.move(Modul.all(home), it.getId(), by)); home.backSheet(); }
    }

    /** A countdown, a note or a feed. ◀ ▶ steps a value, OK types one. */
    static final class Form extends Sheets.Grid {
        private Modules.Item it; private final boolean fresh; private LocalDate day; private int source = -1;
        Form(Home h, Modules.Item it, boolean fresh) {
            super(h, 560, Gravity.CENTER); this.it = it; this.fresh = fresh;
            if ("countdown".equals(it.getType())) { day = Modules.date(it.getValue()); if (day == null) day = LocalDate.now().plusDays(7); }
            if ("feed".equals(it.getType())) { source = Modules.FEEDS.size(); for (int i = 0; i < Modules.FEEDS.size(); i++) if (Modules.FEEDS.get(i).getSecond().equals(it.getValue())) source = i; }
            rebuild();
        }
        @Override public boolean stays() { return false; }

        @Override void fill() {
            String lang = TvViewer.get(home).getLanguage(), type = it.getType();
            header(I18n.get(lang, "mod.phone"), I18n.get(lang, "mod." + type));
            if ("countdown".equals(type)) {
                add(text(lang, "mod.name", it.getText(), false, s -> it = item(s, it.getValue())));
                add(new Sheets.Item(R.drawable.ic_calendar, step(day.getDayOfMonth() + ""), I18n.get(lang, "mod.day"), null).wide().adjust(d -> day = day.plusDays(d)));
                add(new Sheets.Item(R.drawable.ic_calendar, step(new DateFormatSymbols(Locale.forLanguageTag(lang)).getMonths()[day.getMonthValue() - 1]), I18n.get(lang, "mod.month"), null).wide().adjust(d -> day = day.plusMonths(d)));
                add(new Sheets.Item(R.drawable.ic_calendar, step(day.getYear() + ""), I18n.get(lang, "mod.year"), null).wide().adjust(d -> day = day.plusYears(d)));
            } else if ("feed".equals(type)) {
                int own = Modules.FEEDS.size();
                add(new Sheets.Item(R.drawable.ic_globe, step(source == own ? I18n.get(lang, "mod.own") : Modules.FEEDS.get(source).getFirst()), I18n.get(lang, "mod.source"), null).wide().adjust(d -> {
                    source = (source + d + own + 1) % (own + 1); it = item("", source == own ? "" : Modules.FEEDS.get(source).getSecond()); post(this::rebuild);
                }));
                if (source == own) { add(text(lang, "mod.address", it.getValue(), true, s -> it = item(it.getText(), s))); add(text(lang, "mod.name", it.getText(), false, s -> it = item(s, it.getValue()))); }
            } else add(text(lang, "mod.words", it.getText(), false, s -> it = item(s, "")));
            add(new Sheets.Item(R.drawable.ic_check, I18n.get(lang, "common.save"), "", this::save).wide());
        }

        private Modules.Item item(String text, String value) { return new Modules.Item(it.getType(), text.trim(), value.trim(), it.getId()); }
        private static String step(String s) { return "‹  " + s + "  ›"; } // ◀ ▶ change it
        private interface Got { void is(String s); }
        private Sheets.Item text(String lang, String label, String now, boolean url, Got got) {
            return new Sheets.Item(R.drawable.ic_note, now.isEmpty() ? "…" : now, I18n.get(lang, label), () -> {
                EditText e = new EditText(home); e.setText(now); e.setSelection(now.length());
                e.setInputType(InputType.TYPE_CLASS_TEXT | (url ? InputType.TYPE_TEXT_VARIATION_URI : InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)); e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(url ? 500 : 280)});
                new android.app.AlertDialog.Builder(home).setTitle(I18n.get(lang, label)).setView(e)
                        .setPositiveButton(android.R.string.ok, (d, w) -> { got.is(e.getText().toString()); rebuild(); }).setNegativeButton(android.R.string.cancel, null).show();
            }).wide();
        }

        private void save() {
            if (day != null) it = item(it.getText(), day.toString());
            if ("feed".equals(it.getType()) && Modules.address(it.getValue()) != null) it = item(it.getText(), Modules.address(it.getValue()));
            if (!Modules.valid(it)) { home.toast(I18n.get(TvViewer.get(home).getLanguage(), "mod.bad")); return; }
            Modul.save(home, Modules.with(Modul.all(home), it));
            home.backSheet(); // to the list of what can be added,
            if (fresh && home.sheetView instanceof Add) home.backSheet(); // and past it to the board
        }
    }

    /** The headlines of one feed; the one in focus shows the words the site sent along. */
    static final class Reader extends FrameLayout implements Sheet {
        private final Home h; private final float S; private final String lang; private final Modules.Item it;
        private final ScrollView scroll; private final LinearLayout list; private List<Modules.Story> stories; private int sel;
        private final Runnable poll = new Runnable() { @Override public void run() { fill(); postDelayed(this, stories == null ? 700 : 60_000); } };

        Reader(Home h, Modules.Item it) {
            super(h); this.h = h; this.it = it; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage();
            setBackground(Look.page(h)); setClickable(true); setFocusable(true); setFocusableInTouchMode(true);
            TextView t = Tonton.text(h, S, it.getText().isEmpty() ? Modules.feedName(it.getValue()) : it.getText(), 46, 600, Ui.TEXT); LayoutParams tl = new LayoutParams(px(1600), -2); tl.leftMargin = px(160); tl.topMargin = px(64); addView(t, tl);
            TextView s = Tonton.text(h, S, hostOf(), 21, 500, Ui.a(0xB8, Ui.TEXT)); LayoutParams ul = new LayoutParams(px(1600), -2); ul.leftMargin = px(160); ul.topMargin = px(128); addView(s, ul);
            list = new LinearLayout(h); list.setOrientation(LinearLayout.VERTICAL); list.setPadding(px(160), px(16), px(160), px(60));
            scroll = new ScrollView(h); scroll.setVerticalScrollBarEnabled(false); scroll.setFocusable(false); scroll.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS); scroll.addView(list, new LayoutParams(-1, -2));
            LayoutParams sl = new LayoutParams(-1, -1); sl.topMargin = px(172); addView(scroll, sl);
            post(this::requestFocus);
        }
        private String hostOf() { try { return new java.net.URI(it.getValue()).getHost(); } catch (Exception e) { return ""; } }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); removeCallbacks(poll); post(poll); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(poll); super.onDetachedFromWindow(); }
        @Override public void onClose() {}

        private void fill() {
            List<Modules.Story> l = Modul.stories(h, it.getValue());
            if (l != null && l == stories && list.getChildCount() > 0) return;
            stories = l; list.removeAllViews(); sel = 0;
            if (l == null || l.isEmpty()) { list.addView(Tonton.text(h, S, I18n.get(lang, l == null ? "common.loading" : "mod.offline"), 28, 500, Ui.TEXT)); return; }
            for (int i = 0; i < l.size(); i++) {
                Modules.Story s = l.get(i); final int at = i;
                LinearLayout r = new LinearLayout(h); r.setOrientation(LinearLayout.VERTICAL); r.setPadding(px(34), px(22), px(34), px(22)); r.setBackground(Look.face(h, px(30)).base(Ui.w(0x14FFFFFF)));
                TextView t = Tonton.text(h, S, s.getTitle(), 28, 600, Ui.TEXT); t.setSingleLine(false); t.setMaxLines(2); t.setEllipsize(TextUtils.TruncateAt.END); r.addView(t);
                if (s.getAt() > 0) { TextView w = Tonton.text(h, S, android.text.format.DateUtils.getRelativeTimeSpanString(s.getAt()).toString(), 20, 500, Ui.TEXT); w.setTag("2"); r.addView(w, gap(6)); }
                if (!s.getText().isEmpty() && !s.getText().equals(s.getTitle())) { TextView x = Tonton.text(h, S, s.getText(), 23, 400, Ui.TEXT); x.setSingleLine(false); x.setMaxLines(5); x.setEllipsize(TextUtils.TruncateAt.END); x.setLineSpacing(0, 1.15f); x.setVisibility(GONE); x.setTag("body"); r.addView(x, gap(12)); }
                r.setContentDescription(s.getTitle() + ". " + s.getText()); r.setOnClickListener(v -> { sel = at; paint(); });
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.bottomMargin = px(12); list.addView(r, rl);
            }
            paint();
        }

        private void paint() {
            for (int i = 0; i < list.getChildCount(); i++) {
                View r = list.getChildAt(i); if (!(r.getBackground() instanceof Look.Face)) continue;
                boolean on = i == sel; ((Look.Face) r.getBackground()).set(on, false); Look.repaint(r, Look.ink(h, on, false), Look.ink2(h, on, false));
                View b = r.findViewWithTag("body"); if (b != null) b.setVisibility(on ? VISIBLE : GONE);
            }
            if (sel >= list.getChildCount()) return;
            View f = list.getChildAt(sel); setContentDescription(f.getContentDescription());
            scroll.post(() -> { int top = f.getTop() - px(16), low = f.getBottom() + px(60) - scroll.getHeight(), s = scroll.getScrollY(); if (top < s) scroll.smoothScrollTo(0, top); else if (low > s) scroll.smoothScrollTo(0, low); });
        }

        @Override public boolean key(KeyEvent e) {
            int k = e.getKeyCode(); if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
            if (e.getAction() != KeyEvent.ACTION_DOWN || stories == null || stories.isEmpty()) return true;
            if (k == KeyEvent.KEYCODE_DPAD_UP && sel > 0) { sel--; paint(); } else if (k == KeyEvent.KEYCODE_DPAD_DOWN && sel < stories.size() - 1) { sel++; paint(); }
            return true;
        }
        private int px(float v) { return Math.round(v * S); }
        private LinearLayout.LayoutParams gap(int top) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = px(top); return l; }
    }
}
