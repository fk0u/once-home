package tv.clean.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import tech.kousozo.tahoetv.core.DeviceBook;
import tech.kousozo.tahoetv.core.I18n;

/** "Know your remote": the remote of this TV, drawn. Every key pressed lights up and says what it does in ONCE; one ONCE has
 *  never heard of is written down with its code for the TV log. OK held changes the picture, Back twice in a row closes. */
final class RemoteSheet extends FrameLayout implements Sheet {
    private static final int COLS = 3;
    private final Home h; private final float S; private final String lang;
    private final RemoteArt art; private final RemoteArt.Sign sign; private final TextView title, sub, count, foot; private final FrameLayout bar; private final android.view.View done;
    private final LinearLayout card, grid; private final List<TextView> picks = new ArrayList<>(); private final List<DeviceBook.Remote> all = DeviceBook.getRemotes();
    private boolean picking, leaving, held; private int sel;

    RemoteSheet(Home h) {
        super(h);
        this.h = h; lang = TvViewer.get(h).getLanguage(); S = getResources().getDisplayMetrics().widthPixels / 1920f;
        setBackground(Look.page(h, 0xF2080A10)); setFocusable(true);
        art = new RemoteArt(h, RemoteArt.mine(h));
        LayoutParams al = new LayoutParams(px(420), px(960), Gravity.CENTER_VERTICAL | Gravity.LEFT); al.leftMargin = px(130); addView(art, al);
        LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout dev = new LinearLayout(h); dev.setGravity(Gravity.CENTER_VERTICAL);
        DeviceBook.Device d = DeviceBook.find(Build.MANUFACTURER, Build.MODEL);
        RemoteArt.Sign form = new RemoteArt.Sign(h); form.set("form-" + (d == null ? "tv" : d.form), Ui.ACCENT); dev.addView(form, new LinearLayout.LayoutParams(px(44), px(44)));
        TextView dn = tv(DeviceBook.name(Build.MANUFACTURER, Build.MODEL), 26, 600, Ui.TEXT_2); LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2); dl.leftMargin = px(16); dev.addView(dn, dl); col.addView(dev);
        title = tv(t("rk.title"), 60, 700, Ui.TEXT); LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.topMargin = px(18); col.addView(title, tl);

        card = new LinearLayout(h); card.setGravity(Gravity.CENTER_VERTICAL); card.setPadding(px(44), px(36), px(48), px(36));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Ui.w(0x24FFFFFF), Ui.w(0x0FFFFFFF)}); g.setCornerRadius(px(40)); card.setBackground(g);
        sign = new RemoteArt.Sign(h); card.addView(sign, new LinearLayout.LayoutParams(px(150), px(150)));
        sub = tv(t("rk.sub"), 36, 500, Ui.TEXT); sub.setSingleLine(false); sub.setMaxLines(5); sub.setLineSpacing(0, 1.2f); sub.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1); sl.leftMargin = px(44); card.addView(sub, sl); sign.setVisibility(GONE); sl.leftMargin = 0;
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, px(290)); cl.topMargin = px(44); col.addView(card, cl);

        count = tv("", 26, 500, Ui.TEXT_2); LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2); nl.topMargin = px(40); col.addView(count, nl);
        bar = new FrameLayout(h); GradientDrawable track = new GradientDrawable(); track.setCornerRadius(px(6)); track.setColor(Ui.w(0x24FFFFFF)); bar.setBackground(track);
        done = new android.view.View(h); GradientDrawable fill = new GradientDrawable(); fill.setCornerRadius(px(6)); fill.setColor(Ui.ACCENT); done.setBackground(fill); bar.addView(done, new LayoutParams(0, -1));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(px(520), px(10)); bl.topMargin = px(16); col.addView(bar, bl);

        grid = new LinearLayout(h); grid.setOrientation(LinearLayout.VERTICAL); grid.setVisibility(GONE);
        LinearLayout row = null;
        for (int i = 0; i < all.size(); i++) {
            if (i % COLS == 0) { row = new LinearLayout(h); LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, px(84)); rl.bottomMargin = px(14); grid.addView(row, rl); }
            final int n = i; TextView v = tv(all.get(i).name, 24, 600, Ui.TEXT); v.setGravity(Gravity.CENTER); v.setPadding(px(18), 0, px(18), 0); v.setOnClickListener(x -> { sel = n; choose(); });
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(0, -1, 1); if (i % COLS > 0) vl.leftMargin = px(14); row.addView(v, vl); picks.add(v);
        }
        while (row != null && row.getChildCount() < COLS) { LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(0, -1, 1); vl.leftMargin = px(14); row.addView(new android.view.View(h), vl); }
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2); gl.topMargin = px(40); col.addView(grid, gl);
        LayoutParams ll = new LayoutParams(px(1130), -2, Gravity.CENTER_VERTICAL | Gravity.LEFT); ll.leftMargin = px(680); addView(col, ll);
        foot = tv(t("rk.foot"), 24, 500, Ui.TEXT_3); foot.setOnClickListener(v -> pick(true)); LayoutParams fl = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); fl.leftMargin = px(680); fl.bottomMargin = px(54); addView(foot, fl);
        tally();
        art.setAlpha(0f); art.setTranslationY(px(50)); art.animate().alpha(1f).translationY(0).setDuration(Ui.dur(h, 420)).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        post(this::requestFocus);
    }

    /** Android TV handles the volume keys before any app sees them: the volume that moves says which one it was. */
    private final BroadcastReceiver volume = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int now = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1), was = i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1);
            if (now < 0 || was < 0 || now == was || isInitialStickyBroadcast()) return;
            long at = android.os.SystemClock.uptimeMillis(); if (at - volumeAt < 150) return; volumeAt = at; // several streams move together
            seen(new KeyEvent(KeyEvent.ACTION_DOWN, now > was ? KeyEvent.KEYCODE_VOLUME_UP : KeyEvent.KEYCODE_VOLUME_DOWN), false);
        }
    };
    private long volumeAt;
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter f = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
        if (Build.VERSION.SDK_INT >= 33) h.registerReceiver(volume, f, Context.RECEIVER_NOT_EXPORTED); else h.registerReceiver(volume, f);
    }
    @Override protected void onDetachedFromWindow() { try { h.unregisterReceiver(volume); } catch (IllegalArgumentException ignored) { } super.onDetachedFromWindow(); }

    /** Every key that reaches this app. [real]: from the remote, not the phone. */
    void seen(KeyEvent e, boolean real) {
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0 || picking) return;
        int code = e.getKeyCode(); DeviceBook.Key k = art.light(code); DeviceBook.KeyKind kind = k != null ? k.kind : DeviceBook.kind(code);
        if (code != KeyEvent.KEYCODE_BACK) leaving = false;
        if (kind == null) {
            String odd = code + "/" + e.getScanCode();
            if (real) note(h, odd);
            sign.setVisibility(GONE); ((LinearLayout.LayoutParams) sub.getLayoutParams()).leftMargin = 0; say(t("rk.new", odd));
        } else {
            sign.set(kind, Ui.ON_ACCENT, Ui.ACCENT); sign.setVisibility(VISIBLE); ((LinearLayout.LayoutParams) sub.getLayoutParams()).leftMargin = px(44);
            say(t("rk." + kind.help) + (code == KeyEvent.KEYCODE_BACK ? "\n" + t("rk.close") + "." : ""));
            if (Ui.motion(h) > 0) { sign.setScaleX(0.8f); sign.setScaleY(0.8f); sign.animate().scaleX(1f).scaleY(1f).setDuration(Ui.dur(h, 200)).setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start(); }
        }
        tally();
    }

    private void say(String s) { sub.setText(s); }

    /** Keys Android gives to apps; the TV keeps the others (power, input, volume, the app buttons) to itself. */
    private void tally() {
        Set<String> can = new LinkedHashSet<>();
        for (DeviceBook.Key k : art.remote().keys) if (!k.kind.codes.isEmpty() && !k.kind.help.equals("tv") && !k.kind.help.equals("home") && !k.kind.help.equals("vol")) can.add(k.kind.name);
        int n = 0; for (String s : can) if (art.tried.contains(s)) n++;
        count.setText(n == can.size() ? t("rk.all") : t("rk.count", n, can.size()));
        done.getLayoutParams().width = Math.round(px(520) * n / (float) can.size()); done.requestLayout();
    }

    // ------------------------------------------------------------------ another picture

    private void pick(boolean on) {
        picking = on; leaving = false; title.setText(t(on ? "rk.pick" : "rk.title"));
        card.setVisibility(on ? GONE : VISIBLE); count.setVisibility(on ? GONE : VISIBLE); bar.setVisibility(on ? GONE : VISIBLE); foot.setVisibility(on ? GONE : VISIBLE); grid.setVisibility(on ? VISIBLE : GONE);
        if (on) { for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(art.remote().id)) sel = i; paint(); }
        else { art.show(RemoteArt.mine(h)); sign.setVisibility(GONE); ((LinearLayout.LayoutParams) sub.getLayoutParams()).leftMargin = 0; say(t("rk.sub")); tally(); }
    }
    private void choose() { Cfg.p(h).edit().putString("remote_look", all.get(sel).id).apply(); pick(false); }
    private void paint() {
        for (int i = 0; i < picks.size(); i++) {
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(26)); g.setColor(i == sel ? Ui.w(0xFFFFFFFF) : Ui.w(0x14FFFFFF));
            if (i == sel && Ui.highContrast(h)) g.setStroke(px(5), tech.kousozo.tahoetv.core.Brand.HC_FOCUS);
            picks.get(i).setBackground(g); picks.get(i).setTextColor(i == sel ? Ui.w(0xFF141416) : Ui.w(0xFFFFFFFF));
        }
        art.show(all.get(sel)); setContentDescription(all.get(sel).name); announceForAccessibility(all.get(sel).name);
    }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode(); boolean down = e.getAction() == KeyEvent.ACTION_DOWN, ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER;
        if (ok && !down) { held = false; return true; }
        if (!down) return true;
        if (picking) {
            if (k == KeyEvent.KEYCODE_BACK) { if (e.getRepeatCount() == 0) pick(false); }
            else if (ok) { if (e.getRepeatCount() == 0 && !held) choose(); }
            else {
                int to = k == KeyEvent.KEYCODE_DPAD_LEFT && sel % COLS > 0 ? sel - 1 : k == KeyEvent.KEYCODE_DPAD_RIGHT && sel % COLS < COLS - 1 ? sel + 1 : k == KeyEvent.KEYCODE_DPAD_UP ? sel - COLS : k == KeyEvent.KEYCODE_DPAD_DOWN ? sel + COLS : -1;
                if (k == KeyEvent.KEYCODE_DPAD_DOWN && to >= all.size() && sel / COLS < (all.size() - 1) / COLS) to = all.size() - 1;
                if (to >= 0 && to < all.size()) { sel = to; paint(); }
            }
            return true;
        }
        if (ok && e.getRepeatCount() > 0 && !held) { held = true; pick(true); }
        else if (k == KeyEvent.KEYCODE_BACK && e.getRepeatCount() == 0) { if (leaving) return false; leaving = true; }
        return true;
    }

    @Override public void onClose() { }

    // ------------------------------------------------------------------ keys nobody has told us about

    /** Kept for the TV log ([Diag]), so the next version knows this key. */
    private static void note(Context c, String key) {
        LinkedHashSet<String> s = new LinkedHashSet<>(java.util.Arrays.asList(Cfg.p(c).getString("remote_new", "").split(","))); s.remove("");
        if (s.size() < 40 && s.add(key)) Cfg.p(c).edit().putString("remote_new", TextUtils.join(",", s)).apply();
    }
    /** For the TV log: the picture in use and the keys (code/scan code) missing from the list. */
    static String log(Context c) { String n = Cfg.p(c).getString("remote_new", ""); return RemoteArt.mine(c).id + (n.isEmpty() ? "" : " · tombol baru " + n); }

    private String t(String key, Object... a) { return I18n.get(lang, key, a); }
    private int px(float v) { return Math.round(v * S); }
    private TextView tv(String s, float size, int wght, int color) {
        TextView t = new TextView(h); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * S * Math.min(1.15f, Ui.textScale(h))); t.setTypeface(Ui.font(h, wght)); t.setTextColor(color); t.setText(s);
        t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); return t;
    }
}
