package tv.clean.home;

import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.Discover;
import tech.kousozo.tahoetv.core.I18n;

/** The words of the song playing on the paired phone, following it line by line when the lyrics have times and the phone says
 *  where the song is. Words from LRCLIB through the ONCE server. */
final class Lirik extends FrameLayout implements Sheet {
    private final Home home;
    private final float S;
    private final String lang;
    private final TextView title, artist, note;
    private final LinearLayout lines;
    private final ScrollView scroll;
    private final List<TextView> rows = new ArrayList<>();
    private Discover.Lyrics words;
    private String song = "";
    private int at = -2;
    private final Runnable tick = new Runnable() { @Override public void run() { follow(); postDelayed(this, 200); } };

    Lirik(Home h) {
        super(h);
        home = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage();
        setBackground(Tonton.sheetBg(h));
        setClickable(true); setFocusable(true); setFocusableInTouchMode(true);
        LinearLayout left = new LinearLayout(h); left.setOrientation(LinearLayout.VERTICAL);
        left.addView(tv(I18n.get(lang, "song.now"), 21, 600, Ui.a(0x9E, Ui.TEXT)));
        title = tv("", 52, 700, Ui.TEXT); title.setSingleLine(false); title.setMaxLines(4); left.addView(title, top(18));
        artist = tv("", 28, 500, Ui.a(0xCC, Ui.TEXT)); artist.setSingleLine(false); artist.setMaxLines(2); left.addView(artist, top(14));
        LayoutParams ll = new LayoutParams(px(560), -2, Gravity.CENTER_VERTICAL | Gravity.START); ll.setMarginStart(px(112)); addView(left, ll);
        note = tv(I18n.get(lang, "song.credit"), 16, 500, Ui.a(0x80, Ui.TEXT)); note.setSingleLine(false); note.setMaxLines(3);
        LayoutParams nl = new LayoutParams(px(560), -2, Gravity.BOTTOM | Gravity.START); nl.setMarginStart(px(112)); nl.bottomMargin = px(56); addView(note, nl);
        lines = new LinearLayout(h); lines.setOrientation(LinearLayout.VERTICAL);
        lines.setPadding(0, px(440), 0, px(540)); // the first and last line can stand in the middle too
        scroll = new ScrollView(h); scroll.setVerticalScrollBarEnabled(false); scroll.setFocusable(false); scroll.setVerticalFadingEdgeEnabled(true); scroll.setFadingEdgeLength(px(160));
        scroll.addView(lines, new ScrollView.LayoutParams(-1, -2));
        LayoutParams sl = new LayoutParams(px(1000), -1, Gravity.END); sl.setMarginEnd(px(112)); addView(scroll, sl);
        post(this::requestFocus);
        refresh();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); removeCallbacks(tick); post(tick); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }

    /** The phone sent news: another song, or this one paused, moved or went on. */
    void refresh() {
        JSONObject m = home.phoneMedia;
        if (m == null) { home.closeSheet(); return; }
        String t = m.optString("title"), a = m.optString("artist"), key = t + "\n" + a + "\n" + m.optLong("dur") / 1000; // another cut of the song has other times
        if (key.equals(song)) return;
        song = key; words = null; at = -2;
        title.setText(t); artist.setText(a);
        say(I18n.get(lang, "common.loading"));
        int seconds = (int) (m.optLong("dur") / 1000);
        Net.bg.execute(() -> {
            Discover.Lyrics got = null;
            try { got = Discover.lyrics(t, a, seconds); } catch (Exception ignored) {}
            final Discover.Lyrics w = got;
            home.ui.post(() -> {
                if (!key.equals(song)) return; // the next song already began
                if (w == null) say(I18n.get(lang, "watch.err"));
                else if (w.getLines().isEmpty()) say(I18n.get(lang, "song.no_lyrics"));
                else show(w);
            });
        });
    }

    private void say(String s) {
        lines.removeAllViews(); rows.clear();
        TextView t = tv(s, 34, 600, Ui.a(0xCC, Ui.TEXT)); t.setSingleLine(false); lines.addView(t);
        scroll.scrollTo(0, 0);
    }

    private void show(Discover.Lyrics w) {
        words = w; lines.removeAllViews(); rows.clear(); at = -2;
        boolean live = timed();
        for (Discover.Line l : w.getLines()) {
            TextView t = tv(l.getText().isEmpty() ? (w.getTimed() ? "♪" : " ") : l.getText(), live ? 40 : 32, live ? 700 : 500, live ? Ui.a(0x59, Ui.TEXT) : Ui.TEXT);
            t.setSingleLine(false); t.setLineSpacing(0, 1.1f);
            lines.addView(t, top(live ? 26 : 12)); rows.add(t);
        }
        scroll.post(() -> scroll.scrollTo(0, live ? 0 : px(300)));
    }

    /** An older phone app doesn't say where the song is: then the words stand still and Up / Down moves them. */
    private boolean timed() { return words != null && words.getTimed() && home.phoneMedia != null && home.phoneMedia.has("pos"); }

    private void follow() {
        if (!timed()) return;
        JSONObject m = home.phoneMedia;
        long pos = m.optLong("pos") + (m.optBoolean("playing") ? (long) ((SystemClock.elapsedRealtime() - home.phoneMediaAt) * m.optDouble("speed", 1)) : 0);
        int now = Discover.lineAt(words.getLines(), pos);
        if (now == at) return;
        if (at >= 0 && at < rows.size()) rows.get(at).setTextColor(Ui.a(0x59, Ui.TEXT));
        at = now;
        if (now < 0 || now >= rows.size()) return;
        TextView t = rows.get(now); t.setTextColor(Ui.TEXT);
        int y = t.getTop() + t.getHeight() / 2 - scroll.getHeight() / 2;
        if (Ui.dur(home, Ui.MED) > 0) scroll.smoothScrollTo(0, y); else scroll.scrollTo(0, y);
    }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        if ((k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) && !timed()) scroll.smoothScrollBy(0, px(k == KeyEvent.KEYCODE_DPAD_DOWN ? 260 : -260));
        else if (e.getRepeatCount() == 0 && home.phoneMedia != null) {
            if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) home.phoneMediaCommand(home.phoneMedia.optBoolean("playing") ? "pause" : "play");
            else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) home.phoneMediaCommand("next");
            else if (k == KeyEvent.KEYCODE_DPAD_LEFT) home.phoneMediaCommand("prev");
        }
        return true;
    }

    @Override public void onClose() {}

    private LinearLayout.LayoutParams top(int m) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = px(m); return lp; }
    private int px(float v) { return Math.round(v * S); }
    private TextView tv(String s, float size, int w, int color) { return Tonton.text(home, S, s, size, w, color); }
}
