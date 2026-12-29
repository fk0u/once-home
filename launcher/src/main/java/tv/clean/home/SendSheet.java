package tv.clean.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.I18n;

/** "From an iPhone, iPad or Mac": a QR code for a phone, and an address with a short code for a computer. Both open the page
 *  that shows photos and videos here ({@link SendSession}) and stop working when this sheet closes; a page that is open stays. */
final class SendSheet extends FrameLayout implements Sheet {
    private final Home home;
    private final ImageView qr;
    private final TextView code;
    private long made;
    private final Runnable watch = this::refresh;

    SendSheet(Home h) {
        super(h);
        home = h;
        String lang = TvViewer.get(h).getLanguage();
        float d = Ui.dp(h, 1);
        setBackground(Look.page(getContext(), 0xF2080A10));
        Ui.crumb(this, R.drawable.ic_smartphone, I18n.get(lang, "tv.cast_row"));
        LinearLayout left = new LinearLayout(h); left.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(h, Ui.TITLE, 600, Ui.TEXT); title.setText(I18n.get(lang, "tv.send_title")); title.setSingleLine(false);
        left.addView(title);
        add(left, Ui.BODY, 400, Ui.TEXT_2, 14, I18n.get(lang, "tv.send_body"));
        add(left, Ui.BODY, 500, Ui.TEXT_2, 24, I18n.get(lang, "tv.send_mac"));
        add(left, Ui.BODY, 600, Ui.ACCENT, 6, Companion.ip() + ":" + Companion.PORT + "/send");
        code = Ui.text(h, 40, 300, Ui.TEXT); code.setLetterSpacing(0.2f); left.addView(code);
        LayoutParams ll = new LayoutParams((int) (500 * d), -2, Gravity.CENTER_VERTICAL | Gravity.START); ll.setMarginStart((int) (64 * d));
        addView(left, ll);
        qr = new ImageView(h);
        qr.setBackground(new GlassDrawable(Ui.dp(h, 28), Ui.paper(), d));
        int p = (int) (18 * d); qr.setPadding(p, p, p, p);
        qr.setContentDescription(I18n.get(lang, "tv.send_title"));
        LayoutParams ql = new LayoutParams((int) (260 * d), (int) (260 * d), Gravity.END | Gravity.CENTER_VERTICAL); ql.setMarginEnd((int) (72 * d));
        addView(qr, ql);
        TextView hint = Ui.text(h, Ui.CAPTION, 500, Ui.TEXT_3); hint.setText(I18n.get(lang, "tv.photo_keys"));
        LayoutParams hl = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); hl.bottomMargin = (int) (18 * d);
        addView(hint, hl);
        issue();
    }

    private static void add(LinearLayout to, float size, int weight, int color, int top, String text) {
        TextView t = Ui.text(to.getContext(), size, weight, color); t.setSingleLine(false); t.setLineSpacing(0, 1.3f); t.setText(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = (int) Ui.dp(to.getContext(), top); to.addView(t, lp);
    }

    private void issue() {
        if (home.companion == null) return;
        made = android.os.SystemClock.elapsedRealtime();
        home.companion.sendGuard.newCode();
        qr.setImageBitmap(ConnectSheets.Pair.qr(home.companion.sendUrl(), 512));
        refresh();
    }

    /** The code changes when it is used, guessed at too often, or old. */
    private void refresh() {
        removeCallbacks(watch);
        if (home.companion == null) return;
        if (android.os.SystemClock.elapsedRealtime() - made > tech.kousozo.tahoetv.core.PhotoTicket.TTL_MS - 5000) { issue(); return; }
        String c = home.companion.sendGuard.current();
        if (!c.contentEquals(code.getText())) code.setText(c);
        postDelayed(watch, 1000);
    }

    @Override public boolean key(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) issue();
        return true;
    }

    @Override public void onClose() { removeCallbacks(watch); if (home.companion != null) home.companion.sendTicket.revoke(); }
}
