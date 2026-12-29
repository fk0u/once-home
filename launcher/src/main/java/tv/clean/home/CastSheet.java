package tv.clean.home;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import tech.kousozo.tahoetv.core.I18n;

/** "Cast to this TV": the receivers this TV really has, and how to reach each from a phone or laptop. ONCE is not a Cast,
 *  AirPlay or Miracast receiver itself (docs/ROADMAP-4.1.md says why); it opens the one that is. Photos and
 *  videos need none: ONCE's own page in a browser shows them here ({@link SendSheet}), and apps that can play to a
 *  TV over DLNA find ONCE by themselves ({@link CastIn}). */
final class CastSheet extends FrameLayout implements Sheet {
    private static final class Way {
        final int icon; final String title, sub, how; final Runnable go;
        Way(int icon, String title, String sub, String how, Runnable go) { this.icon = icon; this.title = title; this.sub = sub; this.how = how; this.go = go; }
    }

    private final Home home;
    private final List<Way> ways = new ArrayList<>();
    private final List<LinearLayout> rows = new ArrayList<>();
    private final TextView how;
    private int at;
    private boolean down; // the OK that opened this sheet is released here: only a press that began here counts

    CastSheet(Home h) {
        super(h);
        home = h;
        String lang = TvViewer.get(h).getLanguage();
        float d = Ui.dp(h, 1);
        setBackground(Look.page(getContext(), 0xF2080A10));
        Ui.crumb(this, R.drawable.ic_tv, I18n.get(lang, "tv.cast_row"));
        find(lang);
        LinearLayout list = new LinearLayout(h); list.setOrientation(LinearLayout.VERTICAL);
        for (Way w : ways) {
            LinearLayout r = new LinearLayout(h); r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPaddingRelative((int) (18 * d), (int) (13 * d), (int) (18 * d), (int) (13 * d));
            r.addView(Ui.icon(h, w.icon, 22, Ui.TEXT));
            LinearLayout t = new LinearLayout(h); t.setOrientation(LinearLayout.VERTICAL);
            TextView a = Ui.text(h, Ui.BODY, 600, Ui.TEXT); a.setText(w.title);
            TextView b = Ui.text(h, Ui.CAPTION, 400, Ui.TEXT_2); b.setText(w.sub); b.setSingleLine(false);
            t.addView(a); t.addView(b);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); tl.setMarginStart((int) (16 * d)); r.addView(t, tl);
            r.setContentDescription(w.title + ". " + w.sub);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.topMargin = (int) (8 * d); list.addView(r, rl);
            rows.add(r);
        }
        LayoutParams ll = new LayoutParams((int) (380 * d), -2, Gravity.CENTER_VERTICAL | Gravity.START); ll.setMarginStart((int) (56 * d));
        addView(list, ll);
        how = Ui.text(h, Ui.BODY, 400, Ui.TEXT); how.setSingleLine(false); how.setLineSpacing(0, 1.35f);
        LayoutParams hl = new LayoutParams((int) (400 * d), -2, Gravity.CENTER_VERTICAL | Gravity.END); hl.setMarginEnd((int) (56 * d));
        addView(how, hl);
        pick(0);
    }

    private void find(String lang) {
        PackageManager pm = home.getPackageManager();
        ways.add(new Way(R.drawable.ic_smartphone, I18n.get(lang, "tv.cast_web"), I18n.get(lang, "tv.cast_web_sub"), I18n.get(lang, "tv.cast_web_how"), () -> { home.closeSheet(); home.openSheet(new SendSheet(home)); }));
        ways.add(new Way(R.drawable.ic_image, I18n.get(lang, "tv.cast_once"), I18n.get(lang, "tv.cast_once_sub"), I18n.get(lang, "tv.cast_once_how"), () -> { home.closeSheet(); home.openPair(); }));
        ways.add(new Way(R.drawable.ic_screen_share, I18n.get(lang, "mirror.title"), I18n.get(lang, "tv.cast_mirror_sub"), I18n.get(lang, "tv.cast_mirror_how"), () -> { home.closeSheet(); home.openPair(); }));
        if (CastIn.running()) ways.add(new Way(R.drawable.ic_play, I18n.get(lang, "tv.cast_apps"), I18n.get(lang, "tv.cast_apps_sub"), I18n.get(lang, "tv.cast_apps_how", CastIn.name()), null));
        String title = I18n.get(lang, "tv.cast_airplay");
        ApplicationInfo air = airplay(pm);
        if (air != null) {
            String name = String.valueOf(pm.getApplicationLabel(air)).trim();
            Intent open = pm.getLeanbackLaunchIntentForPackage(air.packageName);
            Intent i = open != null ? open : pm.getLaunchIntentForPackage(air.packageName);
            ways.add(new Way(R.drawable.ic_tv, title, I18n.get(lang, "tv.cast_airplay_sub", name), I18n.get(lang, "tv.cast_airplay_how", name, name),
                    i == null ? null : () -> { home.closeSheet(); home.start(i, air.packageName); }));
        } else ways.add(new Way(R.drawable.ic_tv, title, I18n.get(lang, "tv.cast_airplay_none"), I18n.get(lang, "tv.cast_airplay_none_how"), null));
        if (has(pm, "com.google.android.apps.mediashell"))
            ways.add(new Way(R.drawable.ic_wifi, I18n.get(lang, "tv.cast_google"), I18n.get(lang, "tv.cast_google_sub"), I18n.get(lang, "tv.cast_google_how"), null));
        Intent wfd = new Intent("android.settings.WIFI_DISPLAY_SETTINGS");
        ResolveInfo r = pm.resolveActivity(wfd, PackageManager.MATCH_DEFAULT_ONLY);
        if (r != null && r.activityInfo != null && !r.activityInfo.name.contains("Stub"))
            ways.add(new Way(R.drawable.ic_tv, I18n.get(lang, "tv.cast_mira"), I18n.get(lang, "tv.cast_mira_sub"), I18n.get(lang, "tv.cast_mira_how"), () -> { home.closeSheet(); home.start(wfd); }));
    }

    private static boolean has(PackageManager pm, String pkg) {
        try { return pm.getApplicationInfo(pkg, 0).enabled; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    /** An installed app that receives AirPlay, told by its name or package: there is no list to ask Android for. */
    private static ApplicationInfo airplay(PackageManager pm) {
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String s = (r.activityInfo.packageName + " " + r.loadLabel(pm)).toLowerCase(Locale.ROOT).replace(" ", "");
                for (String k : new String[]{"airplay", "aircast", "airscreen", "airreceiver", "softmedia.receiver"})
                    if (s.contains(k)) return r.activityInfo.applicationInfo;
            }
        return null;
    }

    private void pick(int i) {
        at = i;
        for (int n = 0; n < rows.size(); n++) {
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(Ui.dp(home, 18)); g.setColor(n == i ? Ui.w(0x26FFFFFF) : Ui.w(0x0DFFFFFF));
            if (n == i) g.setStroke((int) Ui.dp(home, 1.5f), Ui.ACCENT);
            rows.get(n).setBackground(g);
        }
        how.setText(ways.get(i).how);
        announceForAccessibility(rows.get(i).getContentDescription() + ". " + how.getText());
    }

    @Override public boolean key(KeyEvent e) {
        int k = e.getKeyCode(); boolean press = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) return false;
        if (press && k == KeyEvent.KEYCODE_DPAD_DOWN && at + 1 < rows.size()) pick(at + 1);
        else if (press && k == KeyEvent.KEYCODE_DPAD_UP && at > 0) pick(at - 1);
        else if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (press) { if (e.getRepeatCount() == 0) down = true; }
            else if (down) { down = false; Runnable go = ways.get(at).go; if (go != null && !e.isCanceled()) go.run(); }
        }
        return true;
    }

    @Override public void onClose() {}
}
