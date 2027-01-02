package tv.clean.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.*;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.ToneGenerator;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONObject;

/** Prayer times (Aladhan, Kemenag RI method), adzan alarms that survive process death and reboots,
 *  and the full-screen prayer sheet with per-prayer adzan toggles. */
final class Prayer {
    /** Display name, Aladhan key, whether it can carry an adzan. */
    static final String[][] TIMES = {
            {"Imsak", "Imsak", "0"}, {"Subuh", "Fajr", "1"}, {"Syuruq", "Sunrise", "0"},
            {"Dzuhur", "Dhuhr", "1"}, {"Ashar", "Asr", "1"}, {"Maghrib", "Maghrib", "1"}, {"Isya", "Isha", "1"}};

    /** What the viewer reads: names are stored in Indonesian and shown in the TV's language. */
    static String label(Context c, Object name) {
        for (String[] x : TIMES) if (x[0].equals(name)) return tech.kousozo.tahoetv.core.I18n.get(TvViewer.get(c).getLanguage(), "prayer." + x[1].toLowerCase(Locale.ROOT));
        return String.valueOf(name); // other faiths: already in the TV's language
    }

    static final String ACTION_ALARM = "tv.clean.home.PRAYER_ALARM";
    static final String ACTION_REFRESH = "tv.clean.home.PRAYER_REFRESH";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }
    static java.util.TimeZone tz(Context c) { return java.util.TimeZone.getTimeZone(TvViewer.get(c).getZone()); }
    static String dateKey(java.util.TimeZone zone, Date d) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(zone);
        return f.format(d);
    }
    static String today(Context c) { return dateKey(tz(c), new Date()); }
    static String tomorrow(Context c) {
        Calendar cal = Calendar.getInstance(tz(c));
        cal.add(Calendar.DAY_OF_YEAR, 1);
        return dateKey(cal.getTimeZone(), cal.getTime());
    }

    /** The place's coordinates when they make sense (numbers, on Earth, not the 0,0 of an unset place), else null. */
    static double[] coords(Context c) {
        try {
            double lat = Double.parseDouble(Cfg.s(c, "latitude", R.string.latitude).trim().replace(',', '.'));
            double lon = Double.parseDouble(Cfg.s(c, "longitude", R.string.longitude).trim().replace(',', '.'));
            if (Double.isNaN(lat) || Double.isNaN(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180 || (lat == 0 && lon == 0)) return null;
            return new double[]{lat, lon};
        } catch (RuntimeException e) { return null; }
    }

    static void fetchIfStale(Context c, Runnable done, android.os.Handler ui) {
        SharedPreferences p = prefs(c);
        java.util.TimeZone zone = tz(c);
        Date now = new Date();
        Calendar cal = Calendar.getInstance(zone);
        cal.setTime(now);
        cal.add(Calendar.DAY_OF_YEAR, 1);
        Date nextDay = cal.getTime();
        String td = dateKey(zone, now), tm = dateKey(zone, nextDay);
        if (!TvViewer.prayer(c)) {
            p.edit().remove("prayer2").remove("prayer2_date")
                    .remove("prayer2_tomorrow").remove("prayer2_tomorrow_date").remove("prayer2_retry").remove("prayer2_next_try").apply();
            cancelAll(c);
            ui.post(done);
            return; // turned off in onboarding
        }
        // Promote yesterday's pre-fetched tomorrow timings immediately on rollover so Subuh still fires offline.
        if (!td.equals(p.getString("prayer2_date", "")) && td.equals(p.getString("prayer2_tomorrow_date", ""))) {
            String cached = p.getString("prayer2_tomorrow", "");
            if (!cached.isEmpty()) p.edit().putString("prayer2", cached).putString("prayer2_date", td).putString("hijri", p.getString("hijri_tomorrow", "")).apply();
        }
        if (td.equals(p.getString("prayer2_date", "")) && tm.equals(p.getString("prayer2_tomorrow_date", ""))) {
            ui.post(done);
            return;
        }
        // No usable place yet, or the last attempt failed a moment ago: don't ask Aladhan again on every clock tick
        // (v4.0.6 logs: HTTP 400 "coordinates are invalid" once a minute, all day).
        if (coords(c) == null || System.currentTimeMillis() < p.getLong("prayer2_next_try", 0)) { ui.post(done); return; }
        final boolean missing = !td.equals(p.getString("prayer2_date", ""));
        if (missing) p.edit().putString("prayer2", ownDay(c, zone, now)).putString("prayer2_date", td).putString("hijri", "").apply(); // at once, without waiting for the internet
        Net.bg.execute(() -> {
            try {
                SharedPreferences.Editor ed = p.edit();
                if (missing) {
                    String[] todayData = fetchDay(c, zone, now);
                    if (!TvViewer.prayer(c)) { ui.post(done); return; }
                    ed.putString("prayer2", todayData[0]).putString("prayer2_date", td).putString("hijri", todayData[1]);
                }
                if (!tm.equals(p.getString("prayer2_tomorrow_date", ""))) {
                    String[] tomorrowData = fetchDay(c, zone, nextDay);
                    if (!TvViewer.prayer(c)) { ui.post(done); return; }
                    ed.putString("prayer2_tomorrow", tomorrowData[0]).putString("prayer2_tomorrow_date", tm).putString("hijri_tomorrow", tomorrowData[1]);
                }
                ed.remove("prayer2_retry").remove("prayer2_next_try").apply();
                cancelRetry(c);
                schedule(c);
            } catch (Exception e) {
                tech.kousozo.tahoetv.core.DiagLog.error("prayer", "gagal memuat jadwal shalat", e);
                scheduleRetry(c);
                int attempt = p.getInt("prayer2_retry", 1);
                p.edit().putLong("prayer2_next_try", System.currentTimeMillis() + (attempt <= 1 ? 5 : attempt == 2 ? 15 : 60) * 60_000L).apply(); // the same back-off as the alarm
            } finally {
                ui.post(done);
            }
        });
    }

    /** The day's times and its Hijri date: from Aladhan, or worked out here when it cannot be reached. */
    private static String[] fetchDay(Context c, java.util.TimeZone zone, Date day) {
        try { return askDay(c, zone, day); }
        catch (Exception e) {
            tech.kousozo.tahoetv.core.DiagLog.error("prayer", "jadwal shalat dihitung sendiri", e);
            return new String[]{ownDay(c, zone, day), ""};
        }
    }

    /** The same times without internet, from the place and the date alone. */
    private static String ownDay(Context c, java.util.TimeZone zone, Date day) {
        double[] at = coords(c); String[] ymd = dateKey(zone, day).split("-");
        Map<String, String> t = tech.kousozo.tahoetv.core.PrayerMath.day(at[0], at[1], java.time.LocalDate.of(Integer.parseInt(ymd[0]), Integer.parseInt(ymd[1]), Integer.parseInt(ymd[2])),
                TvViewer.get(c).getZone(), TvViewer.prayerMethod(c));
        StringBuilder sb = new StringBuilder();
        for (String[] x : TIMES) sb.append(x[0]).append('=').append(t.get(x[1])).append(';');
        return sb.toString();
    }

    private static String[] askDay(Context c, java.util.TimeZone zone, Date day) throws Exception {
        SimpleDateFormat df = new SimpleDateFormat("dd-MM-yyyy", Locale.US);
        df.setTimeZone(zone);
        double[] at = coords(c);
        if (at == null) throw new IllegalStateException("no place set");
        String js = Net.get("https://api.aladhan.com/v1/timings/" + df.format(day)
                + "?latitude=" + at[0] + "&longitude=" + at[1]
                + "&method=" + TvViewer.prayerMethod(c) + "&timezonestring=" + java.net.URLEncoder.encode(zone.getID(), "UTF-8"));
        JSONObject data = new JSONObject(js).getJSONObject("data");
        JSONObject t = data.getJSONObject("timings");
        StringBuilder sb = new StringBuilder();
        for (String[] x : TIMES) sb.append(x[0]).append('=').append(t.getString(x[1]).substring(0, 5)).append(';');
        JSONObject h = data.getJSONObject("date").getJSONObject("hijri");
        return new String[]{sb.toString(), h.getString("day") + " " + h.getJSONObject("month").getString("en") + " " + h.getString("year") + " H"};
    }

    private static LinkedHashMap<String, Long> parseTimes(String raw, java.util.TimeZone zone, int dayOffset) {
        LinkedHashMap<String, Long> out = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(";")) {
            String[] kv = part.split("=");
            if (kv.length != 2) continue;
            Calendar cal = Calendar.getInstance(zone);
            if (dayOffset != 0) cal.add(Calendar.DAY_OF_YEAR, dayOffset);
            cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(kv[1].substring(0, 2)));
            cal.set(Calendar.MINUTE, Integer.parseInt(kv[1].substring(3, 5)));
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
            out.put(kv[0], cal.getTimeInMillis());
        }
        return out;
    }

    /** The worship tradition the reminders follow ([tech.kousozo.tahoetv.core.Faith]); Islam uses the fetched prayer times. */
    static String faith(Context c) { return tech.kousozo.tahoetv.core.Faith.normalize(prefs(c).getString("faith", null)); }
    static boolean islam(Context c) { return tech.kousozo.tahoetv.core.Faith.ISLAM.equals(faith(c)); }

    /** Fixed-hour reminders for the other faiths, today (+0) or tomorrow (+1), keyed by a readable unique name. */
    static LinkedHashMap<String, Long> faithTimes(Context c, int dayOffset) {
        LinkedHashMap<String, Long> out = new LinkedHashMap<>();
        java.util.TimeZone zone = tz(c);
        String lang = TvViewer.get(c).getLanguage();
        Calendar day = Calendar.getInstance(zone);
        if (dayOffset != 0) day.add(Calendar.DAY_OF_YEAR, dayOffset);
        boolean sunday = day.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY;
        for (tech.kousozo.tahoetv.core.Faith.Event ev : tech.kousozo.tahoetv.core.Faith.events(faith(c), sunday)) {
            Calendar cal = (Calendar) day.clone();
            cal.set(Calendar.HOUR_OF_DAY, ev.getMinuteOfDay() / 60); cal.set(Calendar.MINUTE, ev.getMinuteOfDay() % 60);
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
            String name = tech.kousozo.tahoetv.core.I18n.get(lang, "faith.ev_" + ev.getKey());
            if (out.containsKey(name)) name = name + " " + String.format(Locale.US, "%02d.%02d", ev.getMinuteOfDay() / 60, ev.getMinuteOfDay() % 60);
            out.put(name, cal.getTimeInMillis());
        }
        return out;
    }

    static LinkedHashMap<String, Long> times(Context c) {
        if (!islam(c)) return faithTimes(c, 0);
        SharedPreferences p = prefs(c);
        String td = today(c);
        String raw = td.equals(p.getString("prayer2_date", "")) ? p.getString("prayer2", "")
                : td.equals(p.getString("prayer2_tomorrow_date", "")) ? p.getString("prayer2_tomorrow", "") : "";
        return parseTimes(raw, tz(c), 0);
    }

    static LinkedHashMap<String, Long> tomorrowTimes(Context c) {
        if (!islam(c)) return faithTimes(c, 1);
        SharedPreferences p = prefs(c);
        if (!tomorrow(c).equals(p.getString("prayer2_tomorrow_date", ""))) return new LinkedHashMap<>();
        return parseTimes(p.getString("prayer2_tomorrow", ""), tz(c), 1);
    }

    static boolean adzanCapable(String name) { for (String[] x : TIMES) if (x[0].equals(name)) return x[2].equals("1"); return false; }
    static boolean adzanOn(Context c, String name) { return adzanCapable(name) && prefs(c).getBoolean("adzan_" + name, true); }

    /** Next of the five daily prayers after now: {name, epochMs} or null. Rolls over to tomorrow's Subuh after Isya. */
    static Object[] next(Context c) { return next(c, System.currentTimeMillis()); }

    static Object[] next(Context c, long afterMs) {
        boolean islam = islam(c);
        for (Map.Entry<String, Long> e : times(c).entrySet())
            if ((!islam || adzanCapable(e.getKey())) && e.getValue() > afterMs) return new Object[]{e.getKey(), e.getValue()};
        for (Map.Entry<String, Long> e : tomorrowTimes(c).entrySet())
            if ((!islam || adzanCapable(e.getKey())) && e.getValue() > afterMs) return new Object[]{e.getKey(), e.getValue()};
        return null;
    }

    static String countdown(long at) { return countdown("id", at); }

    static String countdown(Context c, long at) {
        return countdown(TvViewer.get(c).getLanguage(), at);
    }

    static String countdown(String lang, long at) {
        long m = (at - System.currentTimeMillis()) / 60_000 + 1;
        return m >= 60 ? tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_countdown_hm", String.valueOf(m / 60), String.valueOf(m % 60))
                : tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_countdown_m", String.valueOf(m));
    }

    private static PendingIntent alarmPi(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, Alarm.class).setAction(ACTION_ALARM),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent refreshPi(Context c) {
        return PendingIntent.getBroadcast(c, 1, new Intent(c, Alarm.class).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent retryPi(Context c) {
        return PendingIntent.getBroadcast(c, 2, new Intent(c, Alarm.class).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void cancelRetry(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) try { am.cancel(retryPi(c)); } catch (RuntimeException ignored) {}
    }

    private static void setExactOrIdle(AlarmManager am, long atMs, PendingIntent pi) {
        // Android 12+ needs the "Alarms & reminders" grant for exact alarms; without it, a slightly inexact
        // alarm (usually within a minute) beats crashing the launcher.
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
        } catch (RuntimeException e) { // the alarm service itself threw (NPE from system_server on some Xiaomi TVs, v4.0.6): no reminder beats a crash
            tech.kousozo.tahoetv.core.DiagLog.error("prayer", "alarm", e);
        }
    }

    static void cancelAll(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        try { am.cancel(alarmPi(c)); am.cancel(refreshPi(c)); am.cancel(retryPi(c)); } catch (RuntimeException ignored) {}
    }

    private static void scheduleRetry(Context c) {
        if (!TvViewer.prayer(c)) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        SharedPreferences p = prefs(c);
        int attempt = p.getInt("prayer2_retry", 0);
        long[] delaysMs = {5 * 60_000L, 15 * 60_000L, 60 * 60_000L};
        long delay = delaysMs[Math.min(attempt, delaysMs.length - 1)];
        p.edit().putInt("prayer2_retry", attempt + 1).apply();
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + delay, retryPi(c)); } catch (RuntimeException ignored) {}
    }

    /** Schedules an alarm just after midnight (00:05) to promote/prefetch tomorrow's prayer schedule. */
    private static void scheduleMidnightRefresh(Context c, AlarmManager am) {
        Calendar cal = Calendar.getInstance(tz(c));
        cal.add(Calendar.DAY_OF_YEAR, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 5);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), refreshPi(c)); }
        catch (RuntimeException e) { tech.kousozo.tahoetv.core.DiagLog.error("prayer", "alarm 00:05", e); }
    }

    /** One alarm for the next prayer (including tomorrow's Subuh after Isya) plus a 00:05 refresh alarm. */
    static void schedule(Context c) { scheduleAfter(c, System.currentTimeMillis()); }

    private static void scheduleAfter(Context c, long afterMs) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = alarmPi(c);
        try { am.cancel(pi); } catch (RuntimeException ignored) {} // the alarm service itself can throw (see setExactOrIdle)
        if (!TvViewer.prayer(c)) {
            cancelAll(c);
            return;
        }
        Object[] n = next(c, afterMs);
        if (n != null) {
            prefs(c).edit().putString("alarm_for", (String) n[0]).apply();
            setExactOrIdle(am, (Long) n[1], pi);
        }
        scheduleMidnightRefresh(c, am);
    }

    /** Fires at prayer time (or 00:05 / retry refresh): banner over any app, adzan if enabled, then arms the next one. */
    public static class Alarm extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (!TvViewer.prayer(c)) { cancelAll(c); return; } // turned off since this alarm was set
            android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
            PendingResult pending = goAsync();
            if (ACTION_REFRESH.equals(i.getAction())) {
                fetchIfStale(c, () -> { schedule(c); pending.finish(); }, main);
                return;
            }
            String name = prefs(c).getString("alarm_for", "");
            String lang = TvViewer.get(c).getLanguage();
            wakeScreen(c, name, lang);
            boolean isl = islam(c);
            Notif.banner(c, null, tech.kousozo.tahoetv.core.I18n.get(lang, isl ? "tv.prayer_alarm_title" : "faith.alarm_title"),
                    isl ? tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_alarm_body", label(c, name)) : name,
                    tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_alarm_area", Cfg.s(c, "city", R.string.city)));
            if (isl && adzanOn(c, name)) play(c, name);
            // Re-arm immediately via AlarmManager (without Handler.postDelayed) so standby cannot drop the chain.
            long firedCutoff = System.currentTimeMillis() + 65_000L;
            scheduleAfter(c, firedCutoff);
            fetchIfStale(c, () -> {
                scheduleAfter(c, Math.max(System.currentTimeMillis(), firedCutoff));
                pending.finish();
            }, main);
        }
    }

    static void wakeScreen(Context c, String prayerName, String lang) {
        if (!Cfg.p(c).getBoolean("prayer_wake_screen", true)) return;
        try {
            android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) {
                @SuppressWarnings("deprecation")
                android.os.PowerManager.WakeLock wl = pm.newWakeLock(
                        android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK | android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP,
                        "tahoetv:adzan_wake");
                wl.acquire(45_000L);
            }
            Intent act = new Intent(c, WakeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("prayer", prayerName)
                    .putExtra("city", Cfg.s(c, "city", R.string.city))
                    .putExtra("lang", lang);
            c.startActivity(act);
        } catch (Exception e) {
            tech.kousozo.tahoetv.core.DiagLog.error("prayer", "gagal membangunkan layar standby", e);
        }
    }

    /** Calm full-screen overlay activity that wakes the screen briefly during standby for Adhan (#48). */
    public static final class WakeActivity extends android.app.Activity {
        private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        @Override protected void onCreate(android.os.Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            if (android.os.Build.VERSION.SDK_INT >= 27) {
                setShowWhenLocked(true);
                setTurnScreenOn(true);
            }
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
            String pName = getIntent().getStringExtra("prayer");
            String city = getIntent().getStringExtra("city");
            String lang = getIntent().getStringExtra("lang");
            if (lang == null) lang = TvViewer.get(this).getLanguage();
            FrameLayout root = new FrameLayout(this);
            root.setBackgroundColor(0xF2060810);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            int pad = (int) Ui.dp(this, 36);
            card.setPadding(pad, pad, pad, pad);
            card.setBackground(new GlassDrawable(Ui.dp(this, 24), 0x33FFFFFF, Ui.dp(this, 1)));
            TextView eb = Ui.eyebrow(this, Ui.ACCENT);
            eb.setText(tech.kousozo.tahoetv.core.I18n.get(lang, islam(this) ? "tv.prayer_alarm_title" : "faith.alarm_title"));
            TextView ti = Ui.text(this, Ui.DISPLAY, 600, Ui.TEXT);
            ti.setText(pName == null || pName.isEmpty() ? "Adzan" : label(this, pName));
            TextView sub = Ui.text(this, Ui.BODY, 400, Ui.TEXT_2);
            sub.setText(city == null ? "" : city);
            card.addView(eb);
            card.addView(ti);
            card.addView(sub);
            root.addView(card, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            root.setOnClickListener(v -> finish());
            setContentView(root);
            h.postDelayed(this::finish, 45_000L);
        }
        @Override public boolean onKeyDown(int code, KeyEvent event) {
            finish();
            return true;
        }
        @Override protected void onDestroy() {
            h.removeCallbacksAndMessages(null);
            super.onDestroy();
        }
    }

    /** Re-arm after reboot (alarms do not survive one); fetch today's and tomorrow's times if needed. */
    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            Reminder.rearm(c);
            if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) DefaultHome.started(c);
            PendingResult r = goAsync();
            fetchIfStale(c, () -> { schedule(c); r.finish(); }, new android.os.Handler(android.os.Looper.getMainLooper()));
        }
    }

    static MediaPlayer player;

    /** The adzan plays at 60 % of the alarm volume the TV is set to: loud enough to hear across the house, not blasting. */
    static final float ADHAN_VOLUME = 0.6f;

    /** Adzan, then the du'a after adzan. Subuh uses the Subuh adzan (with "ash-shalātu khairum minan-naum"), every other
     *  prayer the Masjid Mesir adzan. A file uploaded from the phone (files/adzan/adzan_subuh.mp3 or adzan.mp3) replaces
     *  the built-in one. */
    static void play(Context c, String name) {
        boolean subuh = name.equals("Subuh");
        File dir = c.getExternalFilesDir("adzan");
        File own = dir == null ? null : new File(dir, subuh ? "adzan_subuh.mp3" : "adzan.mp3");
        stop();
        focus(c, true); // Live TV, YouTube, music… pause while the adzan and du'a play, and resume after
        if (start(c, own != null && own.exists() ? own : null, subuh ? R.raw.adzan_subuh : R.raw.adzan,
                () -> { if (!start(c, null, R.raw.doa_adzan, Prayer::stop)) stop(); })) return;
        ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_ALARM, Math.round(ADHAN_VOLUME * 100));
        tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 600);
    }

    /** Plays [file], or the raw resource when null, as an alarm (heard even when media is muted); then [next]. */
    private static boolean start(Context c, File file, int raw, Runnable next) {
        try {
            MediaPlayer p = new MediaPlayer();
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            p.setVolume(ADHAN_VOLUME, ADHAN_VOLUME);
            p.setWakeMode(c.getApplicationContext(), android.os.PowerManager.PARTIAL_WAKE_LOCK);
            if (file != null) p.setDataSource(file.getPath());
            else try (android.content.res.AssetFileDescriptor fd = c.getResources().openRawResourceFd(raw)) { p.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength()); }
            p.setOnCompletionListener(mp -> { mp.release(); if (player == mp) player = null; next.run(); });
            p.prepare(); p.start();
            if (player != null) try { player.release(); } catch (Exception ignored) {}
            player = p;
            return true;
        } catch (Exception e) { return false; }
    }

    static Object focusRequest; // AudioFocusRequest on Android 8+, the legacy listener below on 6–7
    static AudioManager focusAm;
    private static final AudioManager.OnAudioFocusChangeListener LEGACY_FOCUS = f -> {};

    static void focus(Context c, boolean take) {
        AudioManager am = focusAm = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        if (android.os.Build.VERSION.SDK_INT < 26) {
            if (take) { am.requestAudioFocus(LEGACY_FOCUS, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT); focusRequest = LEGACY_FOCUS; }
            else if (focusRequest != null) { am.abandonAudioFocus(LEGACY_FOCUS); focusRequest = null; }
            return;
        }
        if (take) {
            android.media.AudioFocusRequest r = new android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).build();
            focusRequest = r;
            am.requestAudioFocus(r);
        } else if (focusRequest != null) { abandon(am); }
    }

    private static void abandon(AudioManager am) {
        if (android.os.Build.VERSION.SDK_INT >= 26 && focusRequest != LEGACY_FOCUS) am.abandonAudioFocusRequest((android.media.AudioFocusRequest) focusRequest);
        else am.abandonAudioFocus(LEGACY_FOCUS);
        focusRequest = null;
    }

    static void stop() {
        if (player != null) { try { player.release(); } catch (Exception ignored) {} player = null; }
        if (focusRequest != null && focusAm != null) abandon(focusAm); // others resume
    }

    // ---- sheet: editorial detail on the left, timeline list on the right ----

    /** "Prayer times" for Islam, "Worship" for the other faiths. */
    static String title(Context c) {
        String lang = TvViewer.get(c).getLanguage();
        return tech.kousozo.tahoetv.core.I18n.get(lang, islam(c) ? "tv.prayer_title" : "faith.schedule");
    }

    static final class Panel extends FrameLayout implements tv.clean.home.Sheet {
        final LinearLayout list;
        final List<String> names = new ArrayList<>();
        final List<Long> at = new ArrayList<>();
        int sel;
        boolean previewing;

        Panel(Context c) {
            super(c);
            String lang = TvViewer.get(c).getLanguage();
            Locale loc = Locale.forLanguageTag(lang);
            float d = Ui.dp(c, 1);
            setBackground(Look.page(getContext(), 0xF517110E));
            Ui.crumb(this, R.drawable.ic_moon_star, title(c));
            boolean islam = islam(c);

            Object[] n = next(c);
            LinearLayout left = new LinearLayout(c); left.setOrientation(LinearLayout.VERTICAL);
            TextView eb = Ui.eyebrow(c, Ui.TEXT_3);
            SimpleDateFormat ebFmt = new SimpleDateFormat("EEE d", loc);
            ebFmt.setTimeZone(tz(c));
            String hijri = islam ? Hijri.today(lang, tz(c)) : ""; // the same date Home shows; before Android 7 the one that came with the times
            if (islam && hijri.isEmpty()) hijri = prefs(c).getString("hijri", "");
            eb.setText(ebFmt.format(new Date()) + (hijri.isEmpty() ? "" : "  ·  " + hijri));
            TextView title = Ui.text(c, Ui.TITLE, 600, Ui.TEXT);
            boolean noFaith = tech.kousozo.tahoetv.core.Faith.NONE.equals(faith(c));
            title.setText(noFaith ? tech.kousozo.tahoetv.core.I18n.get(lang, "faith.none_state")
                    : n == null ? tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_until_tomorrow") : label(c, n[0]));
            TextView big = Ui.text(c, Ui.DISPLAY, 200, Ui.TEXT); big.setEllipsize(null);
            SimpleDateFormat hmFmt = new SimpleDateFormat(Acct.hm(c), loc);
            hmFmt.setTimeZone(tz(c));
            big.setText(n == null ? "" : hmFmt.format(new Date((Long) n[1])));
            TextView meta = Ui.text(c, Ui.BODY, 400, Ui.TEXT_2);
            meta.setText((n == null ? "" : tech.kousozo.tahoetv.core.I18n.get(lang, "tv.home_prayer_in", label(c, n[0]), countdown(c, (Long) n[1])) + "  ·  ")
                    + Cfg.s(c, "city", R.string.city) + (islam ? "  ·  " + tech.kousozo.tahoetv.core.Prayer.name(TvViewer.prayerMethod(c)) : ""));
            left.addView(eb);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.topMargin = (int) (10 * d);
            left.addView(title, tl); left.addView(big, new LinearLayout.LayoutParams(-1, -2)); left.addView(meta);
            LayoutParams ll = new LayoutParams((int) (400 * d), -2, Gravity.CENTER_VERTICAL); ll.leftMargin = (int) (Ui.SAFE_SIDE * d);
            addView(left, ll);

            list = new LinearLayout(c); list.setOrientation(LinearLayout.VERTICAL);
            list.setBackground(Look.panel(c, Ui.dp(c, Ui.R_LARGE), Ui.w(0x29FFFFFF)));
            list.setPadding((int) (14 * d), (int) (14 * d), (int) (14 * d), (int) (12 * d));
            TextView head = Ui.text(c, 13, 500, Ui.TEXT_2);
            head.setText(tech.kousozo.tahoetv.core.I18n.get(lang, islam ? "tv.prayer_times_hint" : "faith.times_hint", String.valueOf(times(c).size())));
            head.setPadding((int) (8 * d), 0, 0, (int) (8 * d));
            list.addView(head);
            String nextName = n == null ? "" : (String) n[0];
            for (Map.Entry<String, Long> e : times(c).entrySet()) {
                final int rowIdx = names.size();
                names.add(e.getKey()); at.add(e.getValue());
                View r = row(c, e.getKey(), e.getValue(), e.getKey().equals(nextName));
                r.setClickable(true); r.setFocusable(false); r.setFocusableInTouchMode(false);
                r.setOnClickListener(v -> activateRow(rowIdx));
                list.addView(r);
            }
            String[][] extra = islam ? new String[][]{{"Tes", tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_test")},
                    {"Tes Subuh", tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_test_subuh")}, {"@faith", ""}} : new String[][]{{"@faith", ""}};
            for (String[] t : extra) {
                if (t[0].equals("@faith")) t[1] = tech.kousozo.tahoetv.core.I18n.get(lang, "faith.label") + ":  ‹ " + tech.kousozo.tahoetv.core.I18n.get(lang, "faith." + faith(c)) + " ›";
                final int rowIdx = names.size();
                names.add(t[0]); at.add(0L);
                LinearLayout test = new LinearLayout(c); test.setGravity(Gravity.CENTER_VERTICAL);
                test.setPadding((int) (44 * d), (int) (8 * d), (int) (12 * d), (int) (6 * d));
                test.setClickable(true); test.setFocusable(false); test.setFocusableInTouchMode(false);
                test.setOnClickListener(v -> activateRow(rowIdx));
                ImageView pi = Ui.icon(c, t[0].equals("@faith") ? R.drawable.ic_moon_star : R.drawable.ic_play, 16, Ui.TEXT); if (!t[0].equals("@faith")) pi.setTag("i");
                TextView pt = Ui.text(c, 15, 500, Ui.TEXT); pt.setText(t[1]); pt.setPadding((int) (10 * d), 0, 0, 0); pt.setTag("n");
                test.addView(pi); test.addView(pt);
                list.addView(test);
            }
            LayoutParams rl = new LayoutParams((int) (440 * d), -2, Gravity.END | Gravity.TOP); rl.rightMargin = (int) (Ui.SAFE_SIDE * d); rl.topMargin = (int) (80 * d); // below the clock pill
            addView(list, rl);
            sel = focusFaith ? names.indexOf("@faith") : Math.max(0, names.indexOf(nextName));
            focusFaith = false;
            render();
        }

        View row(Context c, String name, long time, boolean next) {
            String lang = TvViewer.get(c).getLanguage();
            float d = Ui.dp(c, 1);
            LinearLayout r = new LinearLayout(c); r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding((int) (8 * d), (int) (2 * d), (int) (12 * d), (int) (2 * d));
            boolean past = time < System.currentTimeMillis();
            Dot dot = new Dot(c, next, past);
            r.addView(dot, new LinearLayout.LayoutParams((int) (28 * d), (int) (37 * d)));
            LinearLayout txt = new LinearLayout(c); txt.setOrientation(LinearLayout.VERTICAL); txt.setPadding((int) (8 * d), 0, 0, 0);
            TextView nm = Ui.text(c, 15, next ? 700 : 500, past ? Ui.TEXT_3 : Ui.TEXT); nm.setText(label(c, name)); nm.setTag("n");
            TextView sub = Ui.text(c, 12.5f, 400, Ui.TEXT_3); sub.setTag("s");
            SimpleDateFormat rowFmt = new SimpleDateFormat(Acct.hm(c), Locale.forLanguageTag(lang));
            rowFmt.setTimeZone(tz(c));
            sub.setText(rowFmt.format(new Date(time)) + (next ? "  ·  " + tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_next")
                    : past ? "  ·  " + tech.kousozo.tahoetv.core.I18n.get(lang, "tv.prayer_past") : ""));
            txt.addView(nm); txt.addView(sub);
            r.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
            if (adzanCapable(name)) {
                ImageView bell = Ui.icon(c, R.drawable.ic_bell, 18, Ui.TEXT_2); bell.setTag("i");
                r.addView(bell);
            }
            return r;
        }

        /** Timeline segment: vertical rule with a dot (filled = next, hollow = upcoming, dim = past). */
        static final class Dot extends View {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final boolean next, past;
            Dot(Context c, boolean next, boolean past) { super(c); this.next = next; this.past = past; }
            @Override protected void onDraw(android.graphics.Canvas cv) {
                float cx = getWidth() / 2f, cy = getHeight() / 2f, d = getResources().getDisplayMetrics().density;
                p.setStyle(Paint.Style.FILL); p.setColor(Ui.w(0x33FFFFFF));
                cv.drawRect(cx - d / 2, -d * 6, cx + d / 2, getHeight() + d * 6, p);
                p.setColor(0xFF17110E); cv.drawCircle(cx, cy, 7 * d, p);
                if (next) { p.setColor(Color.WHITE); cv.drawCircle(cx, cy, 6 * d, p); p.setColor(0xFF17110E); cv.drawCircle(cx, cy, 2.5f * d, p); }
                else { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f * d); p.setColor(past ? Ui.w(0x4DFFFFFF) : Ui.w(0xB3FFFFFF)); cv.drawCircle(cx, cy, 5 * d, p); }
            }
        }

        void render() {
            Context c = getContext();
            for (int i = 0; i < names.size(); i++) {
                View row = list.getChildAt(i + 1);
                boolean f = i == sel;
                if (Look.of(c) == Look.CLASSIC) row.setBackground(f ? Look.face(c, 0).set(true, false) : null); // the blue bar
                else if (Look.of(c) == Look.TVOS) row.setBackground(f ? new GlassDrawable(Ui.dp(c, Ui.R_MED), Ui.w(0x33FFFFFF), Ui.dp(c, 1)) : null);
                else row.setBackground(f ? Look.face(c, Ui.dp(c, Ui.R_MED)).set(true, false) : null);
                boolean own = f && Look.of(c) != Look.TVOS; // a filled row carries the theme's ink
                TextView name = row.findViewWithTag("n"), second = row.findViewWithTag("s");
                if (name != null) name.setTextColor(own ? Look.ink(c, true, false) : i < at.size() && at.get(i) > 0 && at.get(i) < System.currentTimeMillis() ? Ui.TEXT_3 : Ui.TEXT);
                if (second != null) second.setTextColor(own ? Look.ink2(c, true, false) : f ? Ui.TEXT_2 : Ui.TEXT_3);
                for (TextView t : new TextView[]{name, second}) // no shadow behind dark ink on a light row
                    if (t != null) t.setShadowLayer(own || Ui.DOT ? 0 : Ui.dp(c, 10), 0, own || Ui.DOT ? 0 : Ui.dp(c, 1), 0x66000000);
                String n = names.get(i);
                ImageView ic = row.findViewWithTag("i");
                if (ic != null && adzanCapable(n)) {
                    boolean on = adzanOn(c, n);
                    ic.setImageResource(on ? R.drawable.ic_bell : R.drawable.ic_bell_off);
                    ic.setImageTintList(android.content.res.ColorStateList.valueOf(own ? Look.ink(c, true, false) : on ? Ui.TEXT : Ui.TEXT_3));
                }
                if (ic != null && n.startsWith("Tes")) { ic.setImageResource(player != null ? R.drawable.ic_pause : R.drawable.ic_play); ic.setImageTintList(android.content.res.ColorStateList.valueOf(own ? Look.ink(c, true, false) : Ui.TEXT)); }
            }
        }

        /** Step the faith choice and rebuild the panel and alarms around it. */
        static boolean focusFaith; // reopen with the choice row still focused

        void cycleFaith(int dir) {
            Context c = getContext();
            java.util.List<String> all = tech.kousozo.tahoetv.core.Faith.ALL;
            int i = (all.indexOf(faith(c)) + dir + all.size()) % all.size();
            prefs(c).edit().putString("faith", all.get(i)).apply();
            if (previewing) { previewing = false; stop(); }
            schedule(c);
            focusFaith = true;
            if (c instanceof Home) { Home h = (Home) c; h.closeSheet(); h.openPrayer(); h.prayerLoaded(); }
        }

        void activateRow(int idx) {
            if (idx < 0 || idx >= names.size()) return;
            sel = idx;
            String n = names.get(sel);
            if (n.equals("@faith")) { cycleFaith(1); return; }
            if (n.startsWith("Tes")) {
                if (player != null) { previewing = false; stop(); }
                else { previewing = true; play(getContext(), n.equals("Tes Subuh") ? "Subuh" : "Dzuhur"); }
            } else if (adzanCapable(n)) {
                prefs(getContext()).edit().putBoolean("adzan_" + n, !adzanOn(getContext(), n)).apply();
                schedule(getContext());
            }
            render();
        }

        @Override public boolean key(KeyEvent e) {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP: sel = Math.max(0, sel - 1); render(); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: sel = Math.min(names.size() - 1, sel + 1); render(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BUTTON_A:
                    if (e.getRepeatCount() == 0) activateRow(sel);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (e.getRepeatCount() == 0 && sel < names.size() && names.get(sel).equals("@faith")) cycleFaith(e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                    return true;
            }
            return false;
        }

        @Override public void onClose() {
            if (previewing) { previewing = false; stop(); }
        }
    }
}
