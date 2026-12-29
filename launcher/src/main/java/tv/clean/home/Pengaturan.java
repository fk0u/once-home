package tv.clean.home;

import tech.kousozo.tahoetv.core.AccountText;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.PlayPrefs;

/** The Figma "TV / Pengaturan" screen: section list on the left, the section's panel on the right.
 *  Native D-pad focus inside the sheet (key() forwards the arrows to focusSearch). Display & text is the full design;
 *  the other sections list the existing screens and switches for that area. */
final class Pengaturan extends FrameLayout implements Sheet {
    private final Home home;
    private final float S;
    private final String lang;
    private final SharedPreferences cfg;
    private final LinearLayout nav, panel;
    private final TextView[] navItems = new TextView[KEYS.length];
    private static final String[] KEYS = {"tv.st_display", "tv.st_sound", "tv.st_channels", "tv.st_profiles", "tv.st_network", "tv.st_wifi", "tv.st_bluetooth", "tv.st_device", "tv.st_about"};
    static final int WIFI = 5, BLUETOOTH = 6, DEVICE = 7;
    private final DeviceSettings dev;
    private int section = 0;
    private final int look;
    private static final int[] GLYPHS = {R.drawable.ic_tv, R.drawable.ic_volume_2, R.drawable.ic_film, R.drawable.ic_users, R.drawable.ic_globe, R.drawable.ic_wifi, R.drawable.ic_bluetooth, R.drawable.ic_settings, R.drawable.ic_info};

    Pengaturan(Home h) { this(h, 0); }

    static LinearLayout.LayoutParams lpTop(int top) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = top; return l; }

    /** [start]: the section that opens first (the Control Center's Wi-Fi and Bluetooth tiles land on theirs). */
    Pengaturan(Home h, int start) {
        super(h);
        home = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage(); cfg = Cfg.p(h);
        look = Look.of(h);
        setBackground(Look.page(h));
        setClickable(true);

        panel = new LinearLayout(h); panel.setOrientation(LinearLayout.VERTICAL); // before the nav: its click handlers reach for it
        nav = new LinearLayout(h); nav.setOrientation(LinearLayout.VERTICAL);
        TextView title = tv(I18n.get(lang, "tv.st_title"), 46, 600, Ui.TEXT); title.setLetterSpacing(-0.02f);
        nav.addView(title);
        String[] keys = KEYS;
        for (int i = 0; i < keys.length; i++) {
            final int idx = i;
            TextView t = tv(I18n.get(lang, keys[i]), 30, 600, Ui.a(0xCC, Ui.TEXT));
            boolean blob = look == Look.FLOW;
            t.setPadding(px(blob ? 18 : 28), px(blob ? 12 : look == Look.CLASSIC ? 22 : 20), px(28), px(blob ? 12 : look == Look.CLASSIC ? 22 : 20)); t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            if (look != Look.CLASSIC) { // Classic is words only; the others have an icon, Material Flow on a blob
                android.graphics.drawable.Drawable g = blob ? Flow.badge(h, GLYPHS[i], i, px(64)) : h.getDrawable(GLYPHS[i]).mutate();
                if (!blob) g.setBounds(0, 0, px(34), px(34));
                t.setCompoundDrawablesRelative(g, null, null, null); t.setCompoundDrawablePadding(px(22));
            }
            t.setBackground(Look.face(h, px(look == Look.CLEAN ? 40 : look == Look.FLOW ? 44 : 24)).base(0x00FFFFFF));
            if (look == Look.CLEAN || look == Look.TVOS) ((Look.Face) t.getBackground()).bare();
            t.setFocusable(true); t.setFocusableInTouchMode(true); t.setClickable(true);
            t.setOnFocusChangeListener((v, f) -> { if (f) show(idx); styleNav(); });
            t.setOnClickListener(v -> { if (panel.getChildCount() > 1) panel.getChildAt(1).requestFocus(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = px(i == 0 ? 30 : look == Look.CLASSIC ? 0 : 6);
            nav.addView(t, lp); navItems[i] = t;
        }
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(px(520), -2); nl.leftMargin = px(112); nl.topMargin = px(80);
        addView(nav, nl);

        boolean boxed = look == Look.TVOS || look == Look.CLEAN; // Material Flow's rows and Classic's lines stand on the page itself
        panel.setPadding(px(44), px(boxed ? 44 : 6), px(44), px(44)); panel.setClipChildren(false);
        ScrollView sv = new ScrollView(h); sv.setVerticalScrollBarEnabled(false);
        if (boxed) {
            GradientDrawable pb = new GradientDrawable(); pb.setColor(Look.dot(h) ? 0 : look == Look.CLEAN ? 0x33000000 : Ui.w(0x0FFFFFFF)); pb.setCornerRadius(px(40));
            if (look == Look.TVOS) pb.setStroke(Math.max(1, px(1)), Ui.w(0x1AFFFFFF));
            sv.setBackground(pb); Ui.clip(sv, px(40));
        }
        sv.addView(panel, new ScrollView.LayoutParams(-1, -2));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(px(1088), px(920)); pl.leftMargin = px(720); pl.topMargin = px(80);
        addView(sv, pl);

        dev = new DeviceSettings(new DeviceSettings.Rows() {
            @Override public void link(String title, String sub, Runnable go) { linkRow(title, sub, go); }
            @Override public void refresh() { if (section == WIFI || section == BLUETOOTH) refill(); } // live lists only
            @Override public Home home() { return home; }
            @Override public String lang() { return lang; }
        });
        show(start);
        post(() -> navItems[start].requestFocus());
    }

    // ------------------------------------------------------------------ sections

    private void show(int i) {
        if (i == section && panel.getChildCount() > 0) return;
        section = i; fill();
    }

    /** The section on screen keeps a quiet highlight while the focus is on its rows. */
    private void styleNav() {
        for (int i = 0; i < navItems.length; i++) {
            TextView t = navItems[i]; boolean f = t.isFocused(), sel = i == section;
            Look.Face face = (Look.Face) t.getBackground();
            if (look == Look.TVOS) face.base(sel ? Ui.w(0x24FFFFFF) : 0); // tvOS: a quiet grey, no tint
            face.set(f, sel && look != Look.CLASSIC && look != Look.TVOS);
            int ink = f ? Look.ink(home, true, false) : Ui.a(sel ? 0xFF : 0xC4, Ui.TEXT);
            t.setTextColor(ink);
            if (look != Look.FLOW) for (android.graphics.drawable.Drawable d : t.getCompoundDrawablesRelative()) if (d != null) d.setTint(ink);
        }
    }

    /** Neighbouring rows read as one list: Material Flow rounds the outer corners of each group, Classic draws lines between. */
    private void joinRows() {
        for (int i = 0; i < panel.getChildCount(); i++) {
            View v = panel.getChildAt(i);
            if (!(v.getBackground() instanceof Look.Face)) continue;
            boolean up = i > 0 && panel.getChildAt(i - 1).getBackground() instanceof Look.Face, down = i + 1 < panel.getChildCount() && panel.getChildAt(i + 1).getBackground() instanceof Look.Face;
            ((Look.Face) v.getBackground()).joined(!up, !down);
        }
    }

    private void fill() {
        View keep = null;
        panel.removeAllViews();
        TextView head = tv(I18n.get(lang, KEYS[section]), 46, 600, Ui.TEXT); head.setLetterSpacing(-0.02f);
        panel.addView(head);
        switch (section) {
            case 0: display(); break;
            case 1: dev.sound(); toggleRow(I18n.get(lang, "tv.click_sound"), I18n.get(lang, "tv.st_click_sub"), "click_sound", false); break;
            case 2:
                toggleRow(I18n.get(lang, "ball.first"), I18n.get(lang, "ball.first_sub"), "@football", false);
                linkRow(I18n.get(lang, "ball.title"), I18n.get(lang, "ball.row_sub"), () -> { home.closeSheet(); home.openSheet(new Bola(home, false)); });
                linkRow(I18n.get(lang, "ui.channel_languages"), "", () -> { home.closeSheet(); home.openSheet(new Sheets.ChannelLanguages(home)); });
                lookCard(I18n.get(lang, "tv.look_live"), Live.layout(home), true, 1);
                playbackRows();
                linkRow(I18n.get(lang, "tv.region_language"), "", () -> { home.closeSheet(); home.startActivity(new Intent(home, Onboarding.class)); });
                break;
            case 3:
                accountRow();
                profileRows();
                linkRow(I18n.get(lang, "tv.cc_kids_profile"), "", () -> { home.closeSheet(); home.openSheet(new ParentalSheets.KidsSetup(home)); });
                linkRow(I18n.get(lang, "recap.title"), "", () -> { home.closeSheet(); home.openSheet(new ParentalSheets.Recap(home)); });
                break;
            case 4:
                linkRow(I18n.get(lang, "tv.home_chip_connect_phone"), "", () -> { home.closeSheet(); home.openPair(); });
                otherAppsRow();
                linkRow(I18n.get(lang, "tv.cast_row"), I18n.get(lang, "tv.cast_row_sub"), () -> { home.closeSheet(); home.openSheet(new CastSheet(home)); });
                linkRow(AccountText.get(lang, "phones"), home.companion == null ? "" : String.valueOf(home.companion.pairedCount()), () -> { home.closeSheet(); home.openSheet(new ConnectSheets.Phones(home)); });
                toggleRow(I18n.get(lang, "tv.st_tunnel"), I18n.get(lang, "tv.st_tunnel_sub"), "@tunnel", true);
                linkRow(I18n.get(lang, "tv.cc_assistant"), Assistant.enabled() ? "Gemini" : I18n.get(lang, "tv.experimental_off"), () -> { home.closeSheet(); home.openAssistant(); });
                linkRow(I18n.get(lang, "tv.cc_smart_home"), HomeControl.enabled() ? "Home Assistant" : I18n.get(lang, "tv.experimental_off"), () -> { home.closeSheet(); home.openSheet(new ConnectSheets.Devices(home)); });
                break;
            case WIFI: dev.wifi(); break;
            case BLUETOOTH: dev.bluetooth(); break;
            case DEVICE: dev.device(); break;
            default:
                linkRow(I18n.get(lang, "tv.cc_about"), About.version(home), () -> { home.closeSheet(); home.openSheet(new About(home)); });
                linkRow(I18n.get(lang, "device.title"), "", () -> { home.closeSheet(); home.openSheet(new ConnectSheets.DeviceInfo(home)); });
                for (String doc : new String[]{"privacy", "terms", "about"})
                    linkRow(I18n.get(lang, "legal." + doc + "_title"), "", () -> { home.closeSheet(); home.openSheet(new LegalSheet(home, doc)); });
                linkRow(I18n.get(lang, "tv.cc_send_log"), I18n.get(lang, "tv.cc_send_log_sub"), () -> { home.closeSheet(); home.sendLog(); });
                linkRow(I18n.get(lang, "tv.st_system"), I18n.get(lang, "tv.st_system_sub"), () -> home.start(new Intent(android.provider.Settings.ACTION_SETTINGS)));
        }
        joinRows();
        styleNav();
    }

    private static final java.util.Set<String> SYNCED = new java.util.HashSet<>(java.util.Arrays.asList("clock24", "clock_seconds", "greeting_on", "reduce_motion", "handoff_on"));

    private void display() {
        LinearLayout cards = new LinearLayout(home);
        String cur = cfg.getString("text_size", "normal");
        String[] ids = {"normal", "large", "xlarge"}, names = {"tv.text_normal", "tv.text_large", "tv.text_xlarge"};
        float[] aa = {38, 48, 61};
        for (int i = 0; i < 3; i++) {
            final String id = ids[i];
            boolean sel = id.equals(cur);
            LinearLayout c = new LinearLayout(home); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER);
            c.setPadding(px(8), px(28), px(8), px(28));
            TextView a = tv("Aa", aa[i], 600, sel ? Ui.w(0xFF1C1613) : Ui.TEXT);
            TextView n = tv(I18n.get(lang, names[i]), 24, 400, sel ? Ui.w(0xFF1C1613) : Ui.TEXT);
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2); c.addView(a, al); LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2); nl.topMargin = px(12); c.addView(n, nl);
            c.setBackground(card(sel, false));
            c.setFocusable(true); c.setFocusableInTouchMode(true); c.setClickable(true);
            c.setOnFocusChangeListener((v, f) -> c.setBackground(card(sel, f)));
            c.setOnClickListener(v -> { cfg.edit().putString("text_size", id).apply(); home.closeSheet(); home.recreate(); }); // text scale is read when screens are rebuilt
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(190), 1); if (i > 0) lp.setMarginStart(px(16)); // same height for all three
            cards.addView(c, lp);
        }
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2); cl.topMargin = px(20); panel.addView(cards, cl);
        lookCards();
        themeRow(); // the viewer's own theme, over any of the looks
        if (!Home.minimal(home)) dockRow(); // Clean shows every Home app in its grid: no dock size to pick
        if (Look.dot(home)) toggleRow(I18n.get(lang, "tv.clean_mono"), I18n.get(lang, "tv.clean_mono_sub"), "clean_mono", true);
        if (!"material".equals(cfg.getString("home_style", "tvos")) && !Look.dot(home)) toggleRow(I18n.get(lang, "tv.content_first"), I18n.get(lang, "tv.content_first_sub"), "content_first", false); // v2 Home: what's on first (Material Flow has one Home)
        photoRow();
        appArtRow(); // app icons drawn in the look's style, or the apps' own banners
        if (Home.minimal(home) && !Look.dot(home)) minimalRows(); // Minimal's own options, only while that look is on
        if (!home.kids()) linkRow(I18n.get(lang, "mod.title"), I18n.get(lang, "mod.row_sub"), () -> { home.closeSheet(); home.openSheet(new ModuleBoard(home)); });
        widgetRows(); // which side, what size: only while the theme shows widgets
        // simple mode lives in the viewer settings, the rest in the shared prefs
        toggleRow(I18n.get(lang, "tv.cc_simple_mode"), I18n.get(lang, "tv.st_simple_sub"), null, false);
        toggleRow(I18n.get(lang, "ui.high_contrast"), I18n.get(lang, "tv.st_contrast_sub"), "high_contrast", false);
        if (HdmiWatch.hasHdmi(home)) toggleRow(I18n.get(lang, "tv.hdmi_auto"), I18n.get(lang, "tv.hdmi_auto_sub"), "hdmi_auto", true);
        toggleRow(I18n.get(lang, "tv.cast_in"), I18n.get(lang, "tv.cast_in_sub"), "cast_in", true);
        boolean isHome = DefaultHome.isDefault(home), byKey = !isHome && DefaultHome.works(home);
        linkRow(I18n.get(lang, isHome || byKey ? "tv.default_home_on" : "tv.default_home"), I18n.get(lang, byKey ? "tv.home_key_off" : "tv.default_home_sub"), () -> {
            if (byKey) { DefaultHome.want(home, false); refill(); } else if (!isHome) DefaultHome.ask(home); });
        toggleRow(I18n.get(lang, "tv.lite_mode"), I18n.get(lang, "tv.lite_mode_sub"), "lite_mode", false);
        toggleRow(I18n.get(lang, "ui.reduce_motion"), I18n.get(lang, "tv.reduce_motion_sub"), "reduce_motion", false);
        toggleRow(I18n.get(lang, "diag.crash_reports"), I18n.get(lang, "diag.crash_reports_sub"), "crash_reports", true);
        toggleRow(I18n.get(lang, "priv.share"), I18n.get(lang, "priv.share_sub"), tech.kousozo.tahoetv.core.ActivityShare.PREF, false);
        toggleRow(AccountText.get(lang, "clock24"), "", "clock24", true);
        if (!Cfg.lite(home)) toggleRow(AccountText.get(lang, "seconds"), "", "clock_seconds", false); // a light device draws its clock once a minute
        toggleRow(AccountText.get(lang, "greeting"), "", "greeting_on", true);
        toggleRow(AccountText.get(lang, "handoff_on"), AccountText.get(lang, "handoff_sub"), "handoff_on", true);
        String size = Acct.clockSize(home);
        linkRow(AccountText.get(lang, "clock_size"), AccountText.get(lang, size), () -> {
            cfg.edit().putString("clock_size", size.equals("s") ? "m" : size.equals("m") ? "l" : "s").apply();
            Acct.push(home); home.recreate();
        });
        saverRows();
        dev.display();
    }

    /** The screensaver: the theme's own, the quiet clock ({@link Calm}) or none, and the quiet clock now. */
    private void saverRows() {
        android.content.SharedPreferences p = home.getSharedPreferences("home", android.content.Context.MODE_PRIVATE);
        boolean on = p.getBoolean("dream_enabled", true), calm = Calm.chosen(home);
        linkRow(I18n.get(lang, "tv.saver"), I18n.get(lang, !on ? "common.off" : calm ? "tv.calm" : "tv.saver_theme") + "  ·  " + I18n.get(lang, "tv.saver_sub"), () -> {
            p.edit().putBoolean("dream_enabled", !on || !calm).putString("dream_style", on && !calm ? "calm" : "theme").apply(); // theme → calm → off
            refill();
        });
        linkRow(I18n.get(lang, "tv.calm"), I18n.get(lang, "tv.calm_sub"), () -> { home.closeSheet(); home.openSheet(new Calm.Page(home)); });
    }

    /** Account status: signed in (OK signs out) or how to sign in. Signing in happens on the phone. */
    /** Profiles: switch now, rename the main one, and choose which profiles exist and whether to ask at start-up. */
    private void profileRows() {
        linkRow(I18n.get(lang, "tv.cc_switch_profile"), "", () -> { home.closeSheet(); home.showProfiles(); });
        String name = Cfg.s(home, "user_name", R.string.user_name);
        linkRow(I18n.get(lang, "tv.prof_name"), name, this::renameProfile);
        photoRow();
        if (home.kids()) return; // a child can't add or remove profiles
        toggleRow(I18n.get(lang, "tv.prof_kids"), I18n.get(lang, "tv.prof_kids_sub"), "profile_kids", Lock.Profiles.kidsOn(home));
        toggleRow(I18n.get(lang, "tv.prof_guest"), I18n.get(lang, "tv.prof_guest_sub"), "profile_guest", false);
        if (Lock.Profiles.kidsOn(home) || Lock.Profiles.guestOn(home))
            toggleRow(I18n.get(lang, "tv.prof_picker"), I18n.get(lang, "tv.prof_picker_sub"), "profile_picker", true);
    }

    private void renameProfile() {
        android.widget.EditText e = new android.widget.EditText(home);
        e.setSingleLine(); e.setText(Cfg.s(home, "user_name", R.string.user_name)); e.setSelectAllOnFocus(true);
        new android.app.AlertDialog.Builder(home)
                .setTitle(I18n.get(lang, "tv.prof_name"))
                .setView(e)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    cfg.edit().putString("user_name", e.getText().toString().trim()).apply();
                    Acct.push(home); // signed-in accounts keep the name in sync
                    home.buildChips(); home.render(false); refill();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void accountRow() {
        if (Acct.linked(home)) linkRow(AccountText.get(lang, "title"), AccountText.get(lang, "signed_as", Acct.email(home)) + " · " + AccountText.get(lang, "signout"), () -> { Acct.unlink(home, true); refill(); });
        else linkRow(AccountText.get(lang, "title"), AccountText.get(lang, "to_tv"), () -> { home.closeSheet(); home.openPair(); });
    }

    private GradientDrawable card(boolean selected, boolean focused) {
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(px(28));
        g.setColor(selected ? look == Look.FLOW ? Flow.LILAC : Ui.w(0xFFFFFFFF) : look == Look.FLOW ? Flow.SURFACE : Ui.w(0x14FFFFFF)); if (look == Look.CLASSIC) g.setCornerRadius(px(6));
        if (focused) g.setStroke(px(5), look == Look.FLOW ? selected ? Ui.w(0xFFFFFFFF) : Flow.LILAC : look == Look.CLASSIC ? 0xFF3E8BE4 : selected ? Ui.ACCENT : Ui.w(0xFFFFFFFF));
        return g;
    }

    /** One row: title + caption on the left, a pill switch on the right. [key] null = simple mode. */
    private void toggleRow(String title, String sub, String key, boolean dflt) {
        final boolean tunnel = "@tunnel".equals(key); // lives in the companion's own prefs, not the launcher's
        final boolean ball = "@football".equals(key); // part of the viewer, like simple mode
        boolean on = ball ? TvViewer.get(home).getFootball() : key == null ? TvViewer.simpleMode(home) : tunnel ? (home.companion == null || home.companion.tunnelOn()) : "clock24".equals(key) ? Acct.clock24(home) : "lite_mode".equals(key) ? Cfg.lite(home) : cfg.getBoolean(key, dflt);
        LinearLayout row = rowBase();
        LinearLayout text = new LinearLayout(home); text.setOrientation(LinearLayout.VERTICAL);
        text.addView(tv(title, 30, 600, Ui.TEXT));
        if (!sub.isEmpty()) { TextView sb = tv(sub, 21, 500, Ui.a(0xCC, Ui.TEXT)); sb.setTag("2"); LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.topMargin = px(4); text.addView(sb, sl); }
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(sw(on), new LinearLayout.LayoutParams(px(96), px(56)));
        row.setOnClickListener(v -> {
            if (key == null) { TvViewer.setSimpleMode(home, !on); home.applySimpleMode(); }
            else if (ball) { TvViewer.setFootball(home, !on); home.render(false); }
            else if (tunnel) { if (home.companion != null) home.companion.setTunnelOn(!on); }
            else if ("content_first".equals(key)) { cfg.edit().putBoolean(key, !on).apply(); home.closeSheet(); home.recreate(); return; } // a different Home layout: rebuild it
            else if ("lite_mode".equals(key) || "high_contrast".equals(key)) { cfg.edit().putBoolean(key, !on).apply(); home.closeSheet(); home.recreate(); return; } // the recreated Home refreshes the profiler
            else if ("cast_in".equals(key)) { cfg.edit().putBoolean(key, !on).apply(); if (home.companion != null) CastIn.start(home.companion); }
            else if (tech.kousozo.tahoetv.core.ActivityShare.PREF.equals(key)) { cfg.edit().putBoolean(key, !on).apply(); tech.kousozo.tahoetv.core.ActivityShare.changed(); }
            else if (key.startsWith("w_")) { cfg.edit().putBoolean(key, !on).apply(); home.themeSync(); }
            else if (key.startsWith("part_")) { cfg.edit().putBoolean(key, !on).apply(); home.render(false); home.themeSync(); } // the Home behind follows at once
            else { cfg.edit().putBoolean(key, !on).apply(); if (SYNCED.contains(key)) { Acct.push(home); if (!"reduce_motion".equals(key)) home.recreate(); } }
            if (key != null && (key.startsWith("min_") || key.startsWith("clean_") || key.startsWith("sport_"))) home.minimalChrome(); // Clean behind the panel follows at once
            int keepFocus = indexOfFocus();
            fill();
            if (keepFocus >= 0 && keepFocus < panel.getChildCount()) panel.getChildAt(keepFocus).requestFocus();
        });
    }

    /** How many apps the dock holds: Auto (fits the screen) or 4 up to the screen's maximum. Steps on OK. */
    private void dockRow() {
        int max = HomeDock.screenMax(home);
        int cur = home.prefs.contains("dock_slots") ? Math.min(max, home.prefs.getInt("dock_slots", max)) : 0;
        linkRow(I18n.get(lang, "tv.dock_count"), cur == 0 ? I18n.get(lang, "tv.dock_auto", String.valueOf(Math.min(home.dockSize, max))) : String.valueOf(cur), () -> {
            int next = cur == 0 ? 4 : cur + 1;
            if (next > max) home.prefs.edit().remove("dock_slots").apply(); else home.prefs.edit().putInt("dock_slots", next).apply();
            home.loadApps(); refill();
        });
    }

    /** The look of Home and of ONCE Live, as they are now: OK opens the picker with large previews. */
    private void lookCards() {
        LinearLayout both = new LinearLayout(home);
        both.addView(lookCard(I18n.get(lang, "tv.look_home"), Skin.mine(home) != null ? "own" : cfg.getString("home_style", "tvos"), false), new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams r = new LinearLayout.LayoutParams(0, -2, 1); r.setMarginStart(px(16)); both.addView(lookCard(I18n.get(lang, "tv.look_live"), Live.layout(home), true), r);
        panel.addView(both, lpTop(px(20)));
    }

    private void lookCard(String title, String id, boolean live, int alone) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(492), -2); l.topMargin = px(20); panel.addView(lookCard(title, id, live), l); }

    private View lookCard(String title, String id, boolean live) {
        LinearLayout c = new LinearLayout(home); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(px(16), px(16), px(16), px(22));
        LookStage pv = new LookStage(home, id, live, new LookStage.Look() {
            private SharedPreferences of(String k) { return k.startsWith("home:") ? home.prefs : k.startsWith("live:") ? home.getSharedPreferences("live", Context.MODE_PRIVATE) : cfg; }
            @Override public String s(String k, String d) { return of(k).getString(k.substring(k.indexOf(':') + 1), d); }
            @Override public boolean b(String k, boolean d) { return of(k).getBoolean(k.substring(k.indexOf(':') + 1), d); }
        });
        Ui.clip(pv, px(18)); c.addView(pv, new LinearLayout.LayoutParams(-1, px(259)));
        c.addView(tv(title, 28, 600, Ui.TEXT), lpTop(px(16)));
        c.addView(tv(I18n.get(lang, "own".equals(id) ? "theme.title" : (live ? "tv.live_layout_" : "tv.style_") + id), 21, 500, Ui.a(0xCC, Ui.TEXT)), lpTop(px(4)));
        c.setBackground(card(false, false));
        c.setFocusable(true); c.setFocusableInTouchMode(true); c.setClickable(true);
        c.setOnFocusChangeListener((v, f) -> c.setBackground(card(false, f)));
        c.setOnClickListener(v -> home.openSheet(new LookPicker(home, live)));
        return c;
    }

    private void themeRow() {
        if (home.guest() || home.kids()) return;
        tech.kousozo.tahoetv.core.MyTheme t = Skin.mine(home);
        linkRow(I18n.get(lang, "theme.title"), t == null ? I18n.get(lang, "theme.row_sub") : String.format(I18n.get(lang, "theme.on"), t.getName().isEmpty() ? "CSS" : t.getName()), () -> { home.closeSheet(); home.openSheet(new ThemeSheet(home)); });
    }

    /** The QR code that takes a profile photo or a wallpaper from any phone on this Wi-Fi. */
    private void photoRow() {
        if (home.guest() || home.kids() || home.companion == null) return;
        linkRow(I18n.get(lang, "tv.photo_row"), I18n.get(lang, "tv.photo_row_sub"), () -> { home.closeSheet(); home.openSheet(new PhotoSheet(home)); });
    }

    /** The phone remote inside other apps needs Android's accessibility permission: say what it does, then open the system's own screen. */
    private void otherAppsRow() {
        if (home.guest() || home.kids()) return;
        boolean on = Keys.inst != null || SystemRemote.get(home).ready();
        linkRow(I18n.get(lang, "tv.remote_apps"), I18n.get(lang, on ? "tv.remote_apps_on" : "tv.remote_apps_off"), () -> { home.closeSheet(); home.openSheet(new AppKeysSheet(home)); });
    }

    /** Icons and banners: the theme's own, one of the pack's styles, or the apps' own banners. */
    private void appArtRow() {
        if (home.guest() || home.kids()) return;
        String v = Pack.choice(home, null);
        linkRow(I18n.get(lang, "tv.pack_title"), I18n.get(lang, "own".equals(v) ? "tv.app_art_own" : "tv.pack_" + v), () -> { mark(); home.openSheet(new PackSheet(home, null)); });
    }

    /** Widget options, shared by every theme with widgets. Side and size step on OK; each widget has a switch. */
    private void widgetRows() {
        tv.clean.home.theme.Theme t = tv.clean.home.theme.Theme.of(home);
        if (!t.offered().contains(tv.clean.home.theme.Part.WIDGETS) || !t.on(home, tv.clean.home.theme.Part.WIDGETS)) return;
        String side = tv.clean.home.theme.Widgets.side(home), size = tv.clean.home.theme.Widgets.size(home);
        linkRow(I18n.get(lang, "tv.w_side"), I18n.get(lang, "tv.w_side_" + side), () -> wstep("w_side", new String[]{"right", "left"}, side));
        linkRow(I18n.get(lang, "tv.w_size"), I18n.get(lang, "tv.min_size_" + size), () -> wstep("w_size", new String[]{"s", "m", "l"}, size));
    }

    private void wstep(String key, String[] values, String cur) {
        int i = java.util.Arrays.asList(values).indexOf(cur);
        cfg.edit().putString(key, values[(i + 1) % values.length]).apply();
        home.themeReset(); // side and size are read when the widgets are built
        int keepFocus = indexOfFocus();
        fill();
        if (keepFocus >= 0 && keepFocus < panel.getChildCount()) panel.getChildAt(keepFocus).requestFocus();
    }

    /** Clean (#272): the background, which header lines show, and the Game Day panel with its leagues. */
    private void minimalRows() {
        toggleRow(I18n.get(lang, "tv.clean_sports"), I18n.get(lang, "tv.clean_sports_sub"), "clean_sports", true);
        if (cfg.getBoolean("clean_sports", true))
            for (String[] l : Sports.LEAGUES) toggleRow(l[1], I18n.get(lang, "tv.sport_" + l[2]), "sport_" + l[0], Sports.on(home, l[0]));
    }

    private void step(String key, String[] values, String cur) {
        int i = java.util.Arrays.asList(values).indexOf(cur);
        cfg.edit().putString(key, values[(i + 1) % values.length]).apply();
        home.minimalChrome(); // the Home behind the panel follows at once
        refill();
    }

    /** Video quality, stream latency and subtitle size: a row that steps to the next value on OK and shows the current one. */
    private void playbackRows() {
        SharedPreferences lp = home.getSharedPreferences("live", Context.MODE_PRIVATE);
        PlayPrefs.Quality q = PlayPrefs.Quality.of(lp.getString("quality", null));
        PlayPrefs.Latency lat = PlayPrefs.Latency.of(lp.getString("latency", null));
        PlayPrefs.SubtitleSize sz = PlayPrefs.SubtitleSize.of(lp.getString("sub_size", null));
        linkRow(I18n.get(lang, "tv.cc_video_quality"), q.label(lang), () -> { lp.edit().putString("quality", PlayPrefs.next(q, 1).getKey()).apply(); refill(); });
        linkRow(I18n.get(lang, "tv.cc_stream_latency"), lat.label(lang), () -> { lp.edit().putString("latency", PlayPrefs.next(lat, 1).getKey()).apply(); refill(); });
        linkRow(I18n.get(lang, "sub.size_label"), sz.label(lang), () -> { lp.edit().putString("sub_size", PlayPrefs.SubtitleSize.next(sz, 1).getKey()).apply(); refill(); });
    }

    private void refill() {
        int keepFocus = indexOfFocus();
        fill();
        if (keepFocus >= 0 && keepFocus < panel.getChildCount()) panel.getChildAt(keepFocus).requestFocus();
    }

    private void linkRow(String title, String sub, Runnable go) {
        LinearLayout row = rowBase();
        LinearLayout text = new LinearLayout(home); text.setOrientation(LinearLayout.VERTICAL);
        text.addView(tv(title, 30, 600, Ui.TEXT));
        if (!sub.isEmpty()) { TextView sb = tv(sub, 21, 500, Ui.a(0xCC, Ui.TEXT)); sb.setTag("2"); LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2); sl.topMargin = px(4); text.addView(sb, sl); }
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(tv("›", 40, 400, Ui.a(0xCC, Ui.TEXT)));
        row.setOnClickListener(v -> go.run());
    }

    private LinearLayout rowBase() {
        LinearLayout row = new LinearLayout(home); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(28), px(look == Look.CLASSIC ? 20 : 24), px(28), px(look == Look.CLASSIC ? 20 : 24));
        Look.Face face = Look.face(home, px(look == Look.CLEAN ? 32 : look == Look.FLOW ? 40 : 24)).base(Ui.w(0x0DFFFFFF)); row.setBackground(face);
        row.setFocusable(true); row.setFocusableInTouchMode(true); row.setClickable(true);
        row.setOnFocusChangeListener((v, f) -> { face.set(f, false); Look.repaint(row, Look.ink(home, f, false), Look.ink2(home, f, false)); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); View above = panel.getChildAt(panel.getChildCount() - 1);
        lp.topMargin = px(!(above.getBackground() instanceof Look.Face) ? 24 : look == Look.CLASSIC ? 0 : look == Look.TVOS ? 12 : 6);
        panel.addView(row, lp);
        return row;
    }

    private View sw(boolean on) {
        FrameLayout f = new FrameLayout(home);
        GradientDrawable track = new GradientDrawable(); track.setCornerRadius(px(28)); track.setColor(on ? Look.dot(home) ? Ui.ACCENT : look == Look.CLEAN ? 0xFF34C759 : look == Look.CLASSIC ? 0xFF3E8BE4 : Ui.ACCENT : 0xFF6A6D77);
        f.setBackground(track);
        View knob = new View(home);
        GradientDrawable kd = new GradientDrawable(); kd.setShape(GradientDrawable.OVAL); kd.setColor(on && (look == Look.TVOS || look == Look.FLOW) ? 0xFF1C1613 : 0xFFFFFFFF);
        knob.setBackground(kd);
        FrameLayout.LayoutParams kl = new FrameLayout.LayoutParams(px(44), px(44), on ? Gravity.END | Gravity.CENTER_VERTICAL : Gravity.START | Gravity.CENTER_VERTICAL);
        kl.setMargins(px(6), 0, px(6), 0);
        f.addView(knob, kl);
        return f;
    }

    private int indexOfFocus() {
        View f = panel.findFocus();
        for (int i = 0; i < panel.getChildCount(); i++) { View c = panel.getChildAt(i); if (c == f || f != null && f.getParent() == c) return i; }
        return -1;
    }

    // ------------------------------------------------------------------ Sheet

    @Override public boolean key(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK && panel.findFocus() != null) { // from a section's rows to the list of sections, then out
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) navItems[section].requestFocus();
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_MENU) return false; // Home goes back
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        View f = findFocus();
        if (f == null) { navItems[section].requestFocus(); return true; } // focus was lost (a row rebuilt): take it back
        int dir = code == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : code == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : code == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : code == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        if (dir != 0) { // up and down never leave the list they are in; sideways goes to the section's first row, or back to its name
            boolean rows = panel.findFocus() != null; View n = f.focusSearch(dir);
            if (!rows && dir == View.FOCUS_RIGHT) { for (int i = 1; i < panel.getChildCount(); i++) if (panel.getChildAt(i).requestFocus()) break; }
            else if (n != null && inside(panel, n) == rows) n.requestFocus();
            else if (rows && dir == View.FOCUS_LEFT) navItems[section].requestFocus();
            return true;
        }
        if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) && f != null) { if (e.getRepeatCount() == 0) { mark(); f.performClick(); } return true; }
        return true;
    }

    private static boolean inside(View group, View v) { for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == group) return true; return false; }

    private int rowAt = -1, colAt; // the row (and the card in it) that opened the next screen: Back returns to it
    private void mark() { rowAt = indexOfFocus(); View f = findFocus(); colAt = f != null && rowAt >= 0 && panel.getChildAt(rowAt) != f ? ((LinearLayout) panel.getChildAt(rowAt)).indexOfChild(f) : 0; }

    @Override public void onClose() { dev.stop(); }

    /** Home is redrawn after a change of look or text size: Settings comes back where it was. */
    private static int againSection = -1, againRow, againCol; private static long againAt;
    void again() { againSection = section; againRow = rowAt; againCol = colAt; againAt = android.os.SystemClock.elapsedRealtime(); }
    static void comeBack(Home h) {
        if (againSection < 0 || android.os.SystemClock.elapsedRealtime() - againAt > 15_000) { againSection = -1; return; }
        Pengaturan p = new Pengaturan(h, againSection); againSection = -1; p.rowAt = againRow; p.colAt = againCol; h.openSheet(p); p.post(p::toRow);
    }

    @Override public void onBack() { fill(); toRow(); }

    private void toRow() {
        View r = rowAt >= 0 ? panel.getChildAt(Math.min(rowAt, panel.getChildCount() - 1)) : null;
        if (r instanceof LinearLayout && !r.isFocusable()) r = ((LinearLayout) r).getChildAt(colAt); // one of the cards side by side
        if (r == null || !r.requestFocus()) navItems[section].requestFocus();
    }

    // ------------------------------------------------------------------ helpers

    private int px(float v) { return Math.round(v * S); }

    /** A card label: centred in the card's full width. */
    private TextView ctv(String s, float sizePx, int wght, int color) { TextView t = tv(s, sizePx, wght, color); t.setGravity(Gravity.CENTER); return t; }

    private TextView tv(String s, float sizePx, int wght, int color) {
        TextView t = new TextView(home);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx * S * Ui.pageScale(home) * (sizePx >= 40 ? 1.08f : 1.15f));
        t.setTypeface(Ui.face(home, sizePx, wght)); t.setTextColor(color); t.setText(s);
        t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setIncludeFontPadding(false);
        return t;
    }
}
