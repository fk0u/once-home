package tv.clean.home;

import android.content.Intent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.I18n;

/** What Android's accessibility permission is for, before the system's own screen opens: the phone remote in other apps, or the Home button. */
final class AppKeysSheet extends FrameLayout implements Sheet {
    private static final Intent PAGE = new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    private final Home home;
    private boolean down; // the OK that opened this sheet is released here: only a press that began here counts

    private final boolean homeKey, on = Keys.inst != null, self; // on: the permission is there already; self: ONCE may switch it on itself

    AppKeysSheet(Home h) { this(h, false); }
    AppKeysSheet(Home h, boolean homeKey) {
        super(h);
        home = h; this.homeKey = homeKey; self = homeKey && !on && DefaultHome.canAllow(h);
        String lang = TvViewer.get(h).getLanguage();
        float d = Ui.dp(h, 1);
        setBackground(Look.page(getContext(), 0xF2080A10));
        String title = I18n.get(lang, homeKey ? "tv.default_home" : "tv.remote_apps");
        Ui.crumb(this, homeKey ? R.drawable.ic_house : R.drawable.ic_smartphone, title);
        LinearLayout col = new LinearLayout(h); col.setOrientation(LinearLayout.VERTICAL);
        TextView ti = Ui.text(h, Ui.TITLE, 600, Ui.TEXT); ti.setText(title); ti.setSingleLine(false);
        TextView body = Ui.text(h, Ui.BODY, 400, Ui.TEXT_2); body.setSingleLine(false); body.setLineSpacing(0, 1.3f);
        body.setText(I18n.get(lang, homeKey ? "tv.home_key_why" : "tv.remote_apps_why"));
        if (homeKey && !on && !self) body.append("\n\n" + I18n.get(lang, "tv.home_key_how"));
        if (!(homeKey && on) && !self && !h.opens(PAGE)) body.append("\n\n" + I18n.get(lang, "tv.remote_apps_path")); // the general settings open instead
        TextView go = Ui.text(h, Ui.BODY, 600, 0xFF1C1613); go.setText(I18n.get(lang, homeKey && on || self ? "tv.home_key_do" : "tv.remote_apps_open"));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(); bg.setCornerRadius(24 * d); bg.setColor(Ui.TEXT);
        go.setBackground(bg); go.setPadding((int) (24 * d), (int) (12 * d), (int) (24 * d), (int) (12 * d));
        go.setOnClickListener(v -> open());
        col.addView(ti);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); bl.topMargin = (int) (14 * d); col.addView(body, bl);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2); gl.topMargin = (int) (26 * d); col.addView(go, gl);
        LayoutParams ll = new LayoutParams((int) (680 * d), -2, Gravity.CENTER_VERTICAL | Gravity.START); ll.setMarginStart((int) (64 * d));
        addView(col, ll);
        go.setFocusable(true);
        post(() -> { announceForAccessibility(ti.getText() + ". " + body.getText()); go.requestFocus(); }); // once attached
    }

    private void open() {
        home.closeSheet();
        if (homeKey) DefaultHome.want(home, true); // counts from the moment the permission is on
        String done = I18n.get(TvViewer.get(home).getLanguage(), "tv.default_home_sub");
        if (homeKey && on) home.toast(done);
        else if (self && DefaultHome.allow(home)) home.ui.postDelayed(() -> { if (Keys.inst != null) home.toast(done); else home.start(new Intent(PAGE)); }, 2500);
        else home.start(new Intent(PAGE));
    }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) { if (e.getRepeatCount() == 0) down = true; }
            else if (down) { down = false; if (!e.isCanceled()) open(); }
        }
        return true;
    }

    @Override public void onClose() {}
}
