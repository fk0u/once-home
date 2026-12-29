package tv.clean.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import tech.kousozo.tahoetv.core.I18n;

/** Privacy policy, terms of use or about, on the TV: the key points as text, plus a QR code to the full page on the
 *  website (reading long legal text with a remote is not fun). The full text lives in website/src/lib/legal.ts. */
final class LegalSheet extends FrameLayout implements Sheet {
    static final String SITE = "https://once.kousozo.tech/";

    /** [doc] is "privacy", "terms" or "about". */
    LegalSheet(Home h, String doc) {
        super(h);
        float d = Ui.dp(h, 1);
        setBackground(Look.page(getContext(), 0xFC080A10));
        String lang = TvViewer.get(h).getLanguage();
        Ui.crumb(this, R.drawable.ic_info, I18n.get(lang, "legal." + doc + "_title"));

        LinearLayout row = new LinearLayout(h);
        LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL);
        TextView ti = Ui.text(h, Ui.TITLE, 700, Ui.TEXT); ti.setText(I18n.get(lang, "legal." + doc + "_title"));
        TextView up = Ui.text(h, Ui.CAPTION, 500, Ui.TEXT_3); up.setText(I18n.get(lang, "legal.updated"));
        TextView body = Ui.text(h, Ui.BODY, 400, Ui.TEXT_2); body.setSingleLine(false); body.setLineSpacing(0, 1.35f);
        body.setText(I18n.get(lang, "legal." + doc + "_points"));
        ScrollView sv = new ScrollView(h); sv.addView(body); sv.setFocusable(true); sv.setFocusableInTouchMode(true);
        col.addView(ti);
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2); ul.topMargin = (int) (6 * d); col.addView(up, ul);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, (int) (300 * d)); bl.topMargin = (int) (20 * d); col.addView(sv, bl);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout qrCol = new LinearLayout(h); qrCol.setOrientation(LinearLayout.VERTICAL); qrCol.setGravity(Gravity.CENTER_HORIZONTAL);
        String url = SITE + doc;
        ImageView qr = new ImageView(h); qr.setImageBitmap(ConnectSheets.Pair.qr(url, 360));
        qrCol.addView(qr, new LinearLayout.LayoutParams((int) (180 * d), (int) (180 * d)));
        TextView scan = Ui.text(h, Ui.CAPTION, 600, Ui.TEXT); scan.setText(I18n.get(lang, "legal.scan")); scan.setGravity(Gravity.CENTER);
        TextView link = Ui.text(h, Ui.CAPTION, 500, Ui.TEXT_3); link.setText(url.replace("https://", "")); link.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.topMargin = (int) (12 * d);
        qrCol.addView(scan, sl); qrCol.addView(link);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-2, -2); ql.setMarginStart((int) (40 * d));
        row.addView(qrCol, ql);

        int widthPx = (int) Math.min(1000 * d, Math.max(280 * d, h.W - (h.W < 700 * d ? 48 : 128) * d));
        LayoutParams cl = new LayoutParams(widthPx, -2, Gravity.CENTER_VERTICAL); cl.leftMargin = h.W < 700 * d ? (int) (24 * d) : (int) (64 * d);
        addView(row, cl);
        post(sv::requestFocus);
    }

    @Override public boolean key(KeyEvent e) { return false; }
    @Override public void onClose() {}
}
