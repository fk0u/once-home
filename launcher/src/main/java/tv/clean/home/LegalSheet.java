package tv.clean.home;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.Supporters;

/** Privacy policy, terms of use or about, on the TV: the key points as text, plus a QR code to the full page on the
 *  website (reading long legal text with a remote is not fun). The full text lives in website/src/lib/legal.ts.
 *  About also lists the supporters, with a second code to support ONCE. */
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
        boolean about = doc.equals("about");
        LinearLayout text = new LinearLayout(h); text.setOrientation(LinearLayout.VERTICAL); text.addView(body);
        if (about) supporters(h, text, lang);
        ScrollView sv = new ScrollView(h); sv.addView(text); sv.setFocusable(true); sv.setFocusableInTouchMode(true);
        col.addView(ti);
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2); ul.topMargin = (int) (6 * d); col.addView(up, ul);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, (int) (300 * d)); bl.topMargin = (int) (20 * d); col.addView(sv, bl);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout qrCol = new LinearLayout(h); qrCol.setOrientation(LinearLayout.VERTICAL); qrCol.setGravity(Gravity.CENTER_HORIZONTAL);
        int size = (int) ((about ? 130 : 180) * d);
        code(h, qrCol, SITE + doc, I18n.get(lang, "legal.scan"), size, 0);
        if (about) code(h, qrCol, Supporters.TRAKTEER, I18n.get(lang, "sup.button"), size, (int) (20 * d));
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-2, -2); ql.setMarginStart((int) (40 * d));
        row.addView(qrCol, ql);

        int widthPx = (int) Math.min(1000 * d, Math.max(280 * d, h.W - (h.W < 700 * d ? 48 : 128) * d));
        LayoutParams cl = new LayoutParams(widthPx, -2, Gravity.CENTER_VERTICAL); cl.leftMargin = h.W < 700 * d ? (int) (24 * d) : (int) (64 * d);
        addView(row, cl);
        post(sv::requestFocus);
    }

    /** A QR code with what it is for and its address. */
    private static void code(Home h, LinearLayout col, String url, String label, int size, int top) {
        ImageView qr = new ImageView(h); qr.setImageBitmap(ConnectSheets.Pair.qr(url, 360));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(size, size); l.topMargin = top;
        col.addView(qr, l);
        TextView scan = Ui.text(h, Ui.CAPTION, 600, Ui.TEXT); scan.setText(label); scan.setGravity(Gravity.CENTER);
        TextView link = Ui.text(h, Ui.CAPTION, 500, Ui.TEXT_3); link.setText(url.replace("https://", "")); link.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.topMargin = (int) Ui.dp(h, 12);
        col.addView(scan, sl); col.addView(link);
    }

    private static void supporters(Home h, LinearLayout col, String lang) {
        line(h, col, I18n.get(lang, "sup.title"), 700, Ui.TEXT, 24);
        line(h, col, I18n.get(lang, "sup.sub"), 400, Ui.TEXT_2, 6);
        line(h, col, (Supporters.TRAKTEER + "  ·  " + Supporters.GITHUB).replace("https://", ""), 500, Ui.TEXT_3, 6);
        if (Supporters.ALL.isEmpty()) line(h, col, I18n.get(lang, "sup.empty"), 500, Ui.TEXT_2, 12);
        for (Supporters.Supporter s : Supporters.sponsors(Supporters.ALL)) {
            byte[] png = Supporters.logo(s);
            Bitmap logo = png == null ? null : BitmapFactory.decodeByteArray(png, 0, png.length);
            if (logo != null) {
                ImageView iv = new ImageView(h); iv.setImageBitmap(logo); iv.setScaleType(ImageView.ScaleType.FIT_START);
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams((int) Ui.dp(h, 160), (int) Ui.dp(h, 40)); l.topMargin = (int) Ui.dp(h, 12);
                col.addView(iv, l);
            }
            line(h, col, s.getLink().isEmpty() ? s.getName() : s.getName() + "  ·  " + s.getLink().replace("https://", ""), 600, Ui.TEXT, logo == null ? 12 : 4);
        }
        String names = Supporters.names(Supporters.ALL);
        if (!names.isEmpty()) line(h, col, names, 500, Ui.TEXT_2, 12);
    }

    private static void line(Home h, LinearLayout col, String text, int weight, int color, int top) {
        TextView t = Ui.text(h, Ui.BODY, weight, color); t.setSingleLine(false); t.setLineSpacing(0, 1.35f); t.setText(text);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = (int) Ui.dp(h, top);
        col.addView(t, l);
    }

    @Override public boolean key(KeyEvent e) { return false; }
    @Override public void onClose() {}
}
