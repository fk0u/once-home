package tv.clean.home;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.I18n;

/** "Photo & wallpaper": a QR code that lets any phone on this Wi-Fi send a profile photo or a background, and nothing
 *  else. The code stops working when this sheet closes. */
final class PhotoSheet extends FrameLayout implements Sheet {
    private final Home home;
    private final ImageView qr, got;
    private final TextView status;
    private final String lang;
    private final Runnable renew = this::issue;

    PhotoSheet(Home h) {
        super(h);
        home = h;
        lang = TvViewer.get(h).getLanguage();
        float d = Ui.dp(h, 1);
        setBackground(Look.page(getContext(), 0xF2080A10));
        Ui.crumb(this, R.drawable.ic_smartphone, I18n.get(lang, "tv.photo_row"));
        LinearLayout left = new LinearLayout(h); left.setOrientation(LinearLayout.VERTICAL);
        TextView ti = Ui.text(h, Ui.TITLE, 600, Ui.TEXT); ti.setText(I18n.get(lang, "tv.photo_title")); ti.setSingleLine(false);
        TextView body = Ui.text(h, Ui.BODY, 400, Ui.TEXT_2); body.setSingleLine(false); body.setLineSpacing(0, 1.3f);
        body.setText(I18n.get(lang, "tv.photo_body"));
        status = Ui.text(h, Ui.BODY, 600, Ui.ACCENT); status.setSingleLine(false);
        got = new ImageView(h); got.setScaleType(ImageView.ScaleType.CENTER_CROP); got.setVisibility(GONE);
        left.addView(ti);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); bl.topMargin = (int) (14 * d); left.addView(body, bl);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.topMargin = (int) (20 * d); left.addView(status, sl);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams((int) (160 * d), (int) (90 * d)); gl.topMargin = (int) (12 * d); left.addView(got, gl);
        LayoutParams ll = new LayoutParams((int) (500 * d), -2, Gravity.CENTER_VERTICAL | Gravity.START); ll.setMarginStart((int) (64 * d));
        addView(left, ll);
        qr = new ImageView(h);
        qr.setBackground(new GlassDrawable(Ui.dp(h, 28), Ui.paper(), d));
        int p = (int) (18 * d); qr.setPadding(p, p, p, p);
        qr.setContentDescription(I18n.get(lang, "tv.photo_title"));
        LayoutParams ql = new LayoutParams((int) (260 * d), (int) (260 * d), Gravity.END | Gravity.CENTER_VERTICAL); ql.setMarginEnd((int) (72 * d));
        addView(qr, ql);
        TextView hint = Ui.text(h, Ui.CAPTION, 500, Ui.TEXT_3); hint.setText(I18n.get(lang, "tv.photo_keys"));
        LayoutParams hl = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); hl.bottomMargin = (int) (18 * d);
        addView(hint, hl);
        issue();
    }

    private void issue() {
        removeCallbacks(renew);
        if (home.companion == null) return;
        qr.setImageBitmap(ConnectSheets.Pair.qr(home.companion.photoUrl(), 512));
        postDelayed(renew, tech.kousozo.tahoetv.core.PhotoTicket.TTL_MS - 5000);
    }

    /** A picture arrived: say so and show it (the Home behind this sheet has changed too). */
    void received(String kind) {
        boolean avatar = kind.equals("avatar");
        if (!avatar && !kind.equals("wallpaper")) return;
        status.setText(I18n.get(lang, avatar ? "tv.photo_got_avatar" : "tv.wall_received"));
        java.io.File f = avatar ? Avatar.file(home) : Hero.chosen(home);
        if (f == null) return;
        android.view.ViewGroup.LayoutParams lp = got.getLayoutParams();
        lp.width = avatar ? lp.height : lp.height * 16 / 9; got.setLayoutParams(lp);
        Hero.decoder.execute(() -> { Bitmap b = Pictures.forView(f.getPath(), 320, 180); post(() -> { got.setImageBitmap(b); got.setVisibility(b == null ? GONE : VISIBLE); }); });
    }

    @Override public boolean key(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) issue();
        return true;
    }

    @Override public void onClose() { removeCallbacks(renew); if (home.companion != null) home.companion.photoTicket.revoke(); }
}
