package tv.clean.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.Discover;
import tech.kousozo.tahoetv.core.Football;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.LocalTv;

/** "Remind me", always with the place. A programme: a banner when it starts, and an open Live TV switches to it. A football
 *  match: ten minutes before kick-off, with the channel looked up again. A film nobody streams yet: a look every day, and
 *  word when a service has it. Kept as whole entries, so they survive a restart of the TV. */
public final class Reminder extends BroadcastReceiver {
    static final long EARLY = 10 * 60_000L; // a match is announced this long before kick-off

    /** kind: tv, match or film. [at] = the start; 0 for a film. [place]: channel or broadcaster, empty while nobody knows. */
    static final class Item {
        String key, kind, title, place = "", url = "", extra = ""; long at;
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("reminders", 0); }

    static synchronized List<Item> all(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.key = o.getString("key"); it.kind = o.optString("kind", "tv"); it.title = o.optString("title"); it.place = o.optString("place");
                it.url = o.optString("url"); it.extra = o.optString("extra"); it.at = o.optLong("at");
                if (it.at == 0 || it.at > System.currentTimeMillis() - 3_600_000L) out.add(it);
            }
        } catch (Exception ignored) {}
        java.util.Collections.sort(out, (x, y) -> Long.compare(x.at == 0 ? Long.MAX_VALUE : x.at, y.at == 0 ? Long.MAX_VALUE : y.at));
        return out;
    }

    private static void store(Context c, List<Item> l) {
        JSONArray a = new JSONArray();
        for (Item it : l) try {
            a.put(new JSONObject().put("key", it.key).put("kind", it.kind).put("title", it.title).put("place", it.place).put("url", it.url).put("extra", it.extra).put("at", it.at));
        } catch (org.json.JSONException ignored) {}
        prefs(c).edit().putString("list", a.toString()).apply();
    }

    static boolean has(Context c, String key) { for (Item it : all(c)) if (it.key.equals(key)) return true; return false; }
    static boolean isSet(Context c, String url, long start) { return has(c, url + "|" + start) || old(c).contains(url + "|" + start); }

    /** Reminders set before 4.1: only their keys were kept, the alarm carries the rest. They stay visible in the guide and can be switched off there. */
    private static java.util.Set<String> old(Context c) { return prefs(c).getStringSet("keys", new java.util.HashSet<>()); }

    private static boolean dropOld(Context c, String key) {
        java.util.Set<String> l = new java.util.HashSet<>(old(c)); // a copy: the stored set must not be changed
        if (!l.remove(key)) return false;
        prefs(c).edit().putStringSet("keys", l).apply();
        return true;
    }

    /** Sets or cancels; returns true when the reminder is now on. */
    static boolean toggle(Context c, String url, String channel, String title, long start) {
        Item it = new Item(); it.key = url + "|" + start; it.kind = "tv"; it.title = title; it.place = channel; it.url = url; it.at = start;
        if (dropOld(c, it.key)) { alarm(c, it, false); return false; }
        return toggle(c, it);
    }

    static boolean toggle(Context c, Football.Match m, Football.Where w) {
        Item it = new Item(); it.key = "match|" + m.getId(); it.kind = "match"; it.title = m.getName(); it.at = m.getAt();
        if (w != null) { it.place = w.getName(); it.url = w.getEntry() == null ? "" : w.getEntry().getChannel().getUrl(); }
        it.extra = Football.json(java.util.Collections.singletonList(m));
        return toggle(c, it);
    }

    static boolean toggle(Context c, Discover.Title t) {
        Item it = new Item(); it.key = "film|" + t.getId(); it.kind = "film"; it.title = t.getTitle(); it.extra = t.getId();
        return toggle(c, it);
    }

    private static synchronized boolean toggle(Context c, Item it) {
        List<Item> l = all(c);
        for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(it.key)) { alarm(c, l.remove(i), false); store(c, l); return false; }
        l.add(it); store(c, l);
        alarm(c, it, true);
        return true;
    }

    static synchronized void remove(Context c, String key) {
        List<Item> l = all(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).key.equals(key)) alarm(c, l.remove(i), false);
        store(c, l);
    }

    private static void alarm(Context c, Item it, boolean on) {
        if (it.at == 0) return; // films are looked up once a day instead
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, it.key.hashCode(), new Intent(c, Reminder.class).putExtra("key", it.key), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (!on) { am.cancel(pi); return; }
        long when = it.kind.equals("match") ? Math.max(System.currentTimeMillis() + 1000, it.at - EARLY) : it.at;
        // exact, like the adzan alarm (an inexact one fired up to ~50 min late on the Mi TV)
        if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
    }

    /** Alarms do not survive a restart or an update of the app: set the ones still to come again. */
    static void rearm(Context c) { for (Item it : all(c)) if (it.at > System.currentTimeMillis()) alarm(c, it, true); }

    @Override public void onReceive(Context c, Intent i) {
        Item it = null;
        for (Item x : all(c)) if (x.key.equals(i.getStringExtra("key"))) it = x;
        if (it == null) { // set by ONCE before 4.1: the alarm itself carries everything
            if (i.getStringExtra("title") == null) return;
            it = new Item(); it.key = i.getStringExtra("key"); dropOld(c, it.key); it.kind = "tv"; it.title = i.getStringExtra("title"); it.place = i.getStringExtra("channel"); it.url = i.getStringExtra("url");
        } else remove(c, it.key);
        if (it.kind.equals("match")) { match(c, it, goAsync()); return; }
        String url = it.url, lang = TvViewer.get(c).getLanguage(), channel = it.place == null ? "ONCE Live" : it.place;
        LiveTv tv = LiveTv.live;
        if (tv != null) tv.ui.post(() -> { for (int k = 0; k < tv.list.size(); k++) if (tv.list.get(k).getChannel().getUrl().equals(url)) { tv.tune(k); return; } });
        tell(c, it.key, I18n.get(lang, "tv.reminder_starts", it.title), I18n.get(lang, tv != null ? "tv.reminder_now_on" : "tv.reminder_open_tv", channel), channel, it.title);
    }

    private static void tell(Context c, String key, String title, String sub, String channel, String what) {
        String lang = TvViewer.get(c).getLanguage();
        Notif.banner(c, null, I18n.get(lang, "tv.reminder_title"), title, sub);
        if (!android.provider.Settings.canDrawOverlays(c)) { // inside ONCE when one of its screens is up, and always in the TV's own notifications
            android.app.Activity a = LiveTv.live != null ? LiveTv.live : Home.live;
            if (a != null && !a.isFinishing()) a.runOnUiThread(() -> PushHelper.inApp(a, a.findViewById(android.R.id.content), I18n.get(lang, "tv.reminder_title"), title, sub));
            PushHelper.reminder(c, key == null ? title : key, title, sub);
        }
        if (Home.live != null && Home.live.companion != null) Home.live.companion.pushTvNotification("reminder", title, sub, channel == null ? "" : channel);
    }

    /** Ten minutes before kick-off. Guides and broadcasters are often filled in late, so the place is looked up again; no longer than 20 s. */
    private static void match(Context c, Item it, PendingResult r) {
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        final boolean[] said = {false};
        final Runnable say = () -> {
            if (said[0]) return; said[0] = true;
            String lang = TvViewer.get(c).getLanguage(), at = Sports.when(c, lang, it.at, Prayer.tz(c));
            String where = it.place.isEmpty() ? I18n.get(lang, "ball.unknown") : I18n.get(lang, "ball.on", it.place);
            tell(c, it.key, it.title, at + "  ·  " + where, it.place, it.title);
            r.finish();
        };
        ui.postDelayed(say, 20_000);
        List<Football.Match> mine = Football.parse(it.extra);
        if (mine.isEmpty()) { say.run(); return; }
        Bola.look(c, true, () -> {
            Football.Match m = mine.get(0);
            for (Football.Match x : Bola.matches()) if (x.getId().equals(m.getId())) m = x;
            List<Football.Where> w = Bola.where(c, m);
            if (!w.isEmpty()) { it.place = w.get(0).getName(); }
            say.run();
        });
    }

    /** Films waiting for a service: one look a day, a few at most, off the main thread. */
    static void checkFilms(Context c) {
        if (System.currentTimeMillis() - prefs(c).getLong("films_at", 0) < 20 * 3_600_000L) return;
        List<Item> films = new ArrayList<>();
        for (Item it : all(c)) if (it.kind.equals("film") && films.size() < 10) films.add(it);
        if (films.isEmpty()) return;
        prefs(c).edit().putLong("films_at", System.currentTimeMillis()).apply();
        String lang = TvViewer.get(c).getLanguage(), cc = TvViewer.get(c).getCountry(), country = cc == null || cc.isEmpty() ? tech.kousozo.tahoetv.core.Region.HOME : cc;
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        Net.bg.execute(() -> {
            for (Item it : films) try {
                for (Discover.Title t : Discover.titles(it.title, country, lang).getItems()) {
                    if (!t.getId().equals(it.extra) || t.getOffers().isEmpty()) continue;
                    String on = t.getOffers().get(0).getName();
                    ui.post(() -> { if (!has(c, it.key)) return; remove(c, it.key); tell(c, it.key, it.title, I18n.get(lang, "remind.film_now", on), on, it.title); });
                }
            } catch (Exception ignored) {} // no answer today: tomorrow again
        });
    }

    /** What a list shows under the title: when and where. */
    static String line(Context c, Item it) {
        String lang = TvViewer.get(c).getLanguage();
        if (it.kind.equals("film")) return I18n.get(lang, "remind.film_wait");
        if (it.kind.equals("match")) { // the guide may know more now than when it was set
            List<Football.Match> m = Football.parse(it.extra);
            List<Football.Where> w = m.isEmpty() ? new ArrayList<>() : Bola.where(c, m.get(0));
            if (!w.isEmpty()) return Sports.when(c, lang, it.at, Prayer.tz(c)) + "  ·  " + Bola.place(c, w);
        }
        return Sports.when(c, lang, it.at, Prayer.tz(c)) + "  ·  " + (it.place.isEmpty() ? I18n.get(lang, "ball.unknown") : I18n.get(lang, "ball.on", it.place));
    }

    static LocalTv.Entry channel(Item it) {
        if (Live.cached != null && !it.url.isEmpty()) for (LocalTv.Entry e : Live.cached) if (e.getChannel().getUrl().equals(it.url)) return e;
        return null;
    }
}
