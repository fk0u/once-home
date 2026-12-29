package tv.clean.home;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.I18n;

/** ONCE Cast: the screen that waits for something to show. What this TV is called in other apps, the three ways in, and the code that opens
 *  the page for photos and videos. A page of Home behind its own tile, and the whole of the separate ONCE Cast app (src/cast). */
final class CastStage extends FrameLayout implements Sheet {
    /** The tile's pseudo package, like {@link LiveTv#PKG}. */
    static final String PKG = "tv.clean.home.cast";

    private final SendCode send;
    private final Runnable more; // OK, or null: a new code
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean down;

    CastStage(Activity a, Get<Companion> server, Runnable more) {
        super(a);
        this.more = more;
        String lang = TvViewer.get(a).getLanguage();
        float d = Ui.dp(a, 1);
        ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(1.5f * d);
        setBackground(Look.page(getContext(), 0xF2080A10));
        Ui.crumb(this, R.drawable.ic_screen_share, "ONCE Cast");

        LinearLayout left = new LinearLayout(a); left.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(a, Ui.TITLE, 600, Ui.TEXT); title.setSingleLine(false); title.setText(I18n.get(lang, "tv.oc_ready")); left.addView(title);
        Companion c = server.get();
        TextView name = Ui.text(a, Ui.BODY, 400, Ui.TEXT_2); name.setSingleLine(false); name.setText(I18n.get(lang, "tv.oc_name", c == null ? "ONCE" : CastIn.called(c)));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2); nl.topMargin = (int) (6 * d); left.addView(name, nl);
        way(left, R.drawable.ic_smartphone, I18n.get(lang, "tv.cast_web"), I18n.get(lang, "tv.cast_web_sub"));
        if (CastIn.on(a)) way(left, R.drawable.ic_play, I18n.get(lang, "tv.cast_apps"), I18n.get(lang, "tv.cast_apps_sub"));
        way(left, R.drawable.ic_screen_share, I18n.get(lang, "mirror.title"), I18n.get(lang, "tv.cast_mirror_sub"));
        LayoutParams ll = new LayoutParams((int) (470 * d), -2, Gravity.CENTER_VERTICAL | Gravity.START); ll.setMarginStart((int) (64 * d));
        addView(left, ll);

        LinearLayout right = new LinearLayout(a); right.setOrientation(LinearLayout.VERTICAL); right.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView qr = new ImageView(a); int p = (int) (16 * d);
        qr.setBackground(new GlassDrawable(Ui.dp(a, 26), Ui.paper(), d)); qr.setPadding(p, p, p, p); qr.setContentDescription(I18n.get(lang, "tv.send_title"));
        right.addView(qr, new LinearLayout.LayoutParams((int) (210 * d), (int) (210 * d)));
        TextView address = Ui.text(a, Ui.BODY, 600, Ui.ACCENT); address.setText(SendCode.address());
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2); al.topMargin = (int) (14 * d); right.addView(address, al);
        TextView code = Ui.text(a, 34, 300, Ui.TEXT); code.setLetterSpacing(0.2f); right.addView(code, new LinearLayout.LayoutParams(-2, -2));
        LayoutParams rl = new LayoutParams((int) (280 * d), -2, Gravity.CENTER_VERTICAL | Gravity.END); rl.setMarginEnd((int) (64 * d));
        addView(right, rl);

        TextView hint = Ui.text(a, Ui.CAPTION, 500, Ui.TEXT_3); hint.setText(I18n.get(lang, more != null ? "tv.oc_more" : "tv.photo_keys"));
        LayoutParams hl = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); hl.bottomMargin = (int) (18 * d);
        addView(hint, hl);
        send = new SendCode(this, server, qr, code);
        send.issue();
    }

    private void way(LinearLayout to, int icon, String title, String sub) {
        float d = Ui.dp(getContext(), 1);
        LinearLayout r = new LinearLayout(getContext()); r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Ui.icon(getContext(), icon, 22, Ui.ACCENT));
        LinearLayout t = new LinearLayout(getContext()); t.setOrientation(LinearLayout.VERTICAL);
        TextView a = Ui.text(getContext(), Ui.BODY, 600, Ui.TEXT); a.setText(title);
        TextView b = Ui.text(getContext(), Ui.CAPTION, 400, Ui.TEXT_2); b.setSingleLine(false); b.setText(sub);
        t.addView(a); t.addView(b);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); tl.setMarginStart((int) (16 * d)); r.addView(t, tl);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.topMargin = (int) (20 * d); to.addView(r, rl);
    }

    /** A signal arriving at the code: still, so a small TV has nothing to redraw. */
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float d = Ui.dp(getContext(), 1), x = rtl ? 204 * d : getWidth() - 204 * d, y = getHeight() / 2f;
        for (int i = 0; i < 4; i++) { ring.setColor(Ui.a(0x30 - i * 10, Ui.ACCENT)); c.drawCircle(x, y, (190 + i * 62) * d, ring); }
    }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK) return false;
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) { // only a press that began here: the one that opened this ends here
            if (e.getAction() == KeyEvent.ACTION_DOWN) { if (e.getRepeatCount() == 0) down = true; }
            else if (down) { down = false; if (!e.isCanceled()) { if (more != null) more.run(); else send.issue(); } }
        }
        return true;
    }

    @Override public void onBack() { send.issue(); } // the step-by-step page was over it: its codes ended then
    @Override public void onClose() { send.stop(); }
}
