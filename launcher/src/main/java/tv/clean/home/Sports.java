package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/** Sports fixtures and results for the Clean look's Game Day panel (#272), from TheSportsDB's free API (no account,
 *  the public key "123"), read through the ONCE server's shared cache (/api/public/sports); straight from the source
 *  only when the server can't answer. At most every 30 minutes; the answer is cached, so the panel shows at once. */
final class Sports {
    private Sports() {}

    static final long TTL = 30 * 60_000L;
    static final String API = "https://www.thesportsdb.com/api/v1/json/123/";

    /** Leagues the free API answers for (checked 24 Dec 2026). Volleyball: the Korean and Italian leagues; Proliga is not there. */
    static final String[][] LEAGUES = {
            {"4790", "Liga 1", "soccer"}, {"4328", "Premier League", "soccer"}, {"4335", "La Liga", "soccer"},
            {"4332", "Serie A", "soccer"}, {"4331", "Bundesliga", "soccer"}, {"4480", "Liga Champions", "soccer"},
            {"4387", "NBA", "basketball"}, {"5646", "BWF World Tour", "badminton"},
            {"5756", "V-League Women", "volleyball"}, {"4544", "SuperLega", "volleyball"}, {"4584", "Serie A1 Women", "volleyball"},
    };
    /** On until switched off: the home league, the most watched one abroad, basketball, badminton and one volleyball league. */
    static boolean on(Context c, String id) {
        boolean dflt = "4790".equals(id) || "4328".equals(id) || "4387".equals(id) || "5646".equals(id) || "5756".equals(id);
        return Cfg.p(c).getBoolean("sport_" + id, dflt);
    }

    static final class Game {
        String league, home, away, homeScore, awayScore, event, place = ""; long at; boolean done;
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sports", Context.MODE_PRIVATE); }
    private static final java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean();

    /** The cached games, newest results and nearest fixtures first, at most one of each per league. */
    static List<Game> cached(Context c) {
        List<Game> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("games", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (!on(c, o.optString("id"))) continue; // switched off since it was fetched
                Game g = new Game();
                g.league = o.optString("league"); g.home = o.optString("home"); g.away = o.optString("away");
                g.homeScore = o.optString("hs"); g.awayScore = o.optString("as"); g.event = o.optString("event");
                g.at = o.optLong("at"); g.done = o.optBoolean("done");
                if (g.done && !g.home.isEmpty() && g.homeScore.isEmpty()) continue; // over, but the source has no score (yet): nothing to tell
                if (!g.done && g.at < System.currentTimeMillis() - 3 * 3_600_000L) continue; // "next" from an old answer is long over; one with no time cannot be told apart
                out.add(g);
            }
        } catch (Exception ignored) {}
        return out;
    }

    static void refresh(Context c, boolean force, Runnable done, android.os.Handler ui) {
        SharedPreferences p = prefs(c);
        StringBuilder want = new StringBuilder();
        for (String[] l : LEAGUES) if (on(c, l[0])) want.append(l[0]).append(',');
        boolean sameLeagues = want.toString().equals(p.getString("leagues", ""));
        if (!force && sameLeagues && System.currentTimeMillis() - p.getLong("at", 0) < TTL) return;
        if (!busy.compareAndSet(false, true)) return; // one refresh at a time: ticks and settings must not stack calls
        Net.bg.execute(() -> { try {
            JSONArray out = new JSONArray();
            boolean viaServer = false, ok = false;
            String base = tech.kousozo.tahoetv.core.ControlPlane.INSTANCE.getBaseUrl().replaceAll("/+$", "");
            // The ONCE server asks once for every TV (homes behind one shared address would hit the free key's limit).
            // A cold server answers 503 while its first refresh (~35 s) runs: wait for it rather than go upstream.
            for (int tryNo = 0; tryNo < 8 && !viaServer; tryNo++) {
                try {
                    JSONArray all = new JSONObject(Net.get(base + "/api/public/sports")).getJSONArray("games");
                    for (int i = 0; i < all.length(); i++) { JSONObject g = all.getJSONObject(i); if (on(c, g.optString("id"))) out.put(g); }
                    viaServer = ok = true;
                } catch (Exception e) {
                    String m = String.valueOf(e.getMessage());
                    if (!m.startsWith("HTTP 503")) break; // offline, or an older server without this route
                    try { Thread.sleep(6000); } catch (InterruptedException ie) { return; }
                }
            }
            if (!viaServer) for (String[] l : LEAGUES) {
                if (!on(c, l[0])) continue;
                for (String kind : new String[]{"eventspastleague", "eventsnextleague"}) {
                    try {
                        JSONArray ev = new JSONObject(Net.get(API + kind + ".php?id=" + l[0])).optJSONArray("events");
                        ok = true; // the source answered, even if this league has nothing now
                        if (ev == null || ev.length() == 0) continue;
                        JSONObject e = ev.getJSONObject(0);
                        JSONObject g = new JSONObject();
                        g.put("id", l[0]); g.put("league", l[1]);
                        g.put("home", e.optString("strHomeTeam", "null").equals("null") ? "" : e.optString("strHomeTeam"));
                        g.put("away", e.optString("strAwayTeam", "null").equals("null") ? "" : e.optString("strAwayTeam"));
                        g.put("hs", e.isNull("intHomeScore") ? "" : e.optString("intHomeScore"));
                        g.put("as", e.isNull("intAwayScore") ? "" : e.optString("intAwayScore"));
                        g.put("event", e.optString("strEvent"));
                        g.put("at", utc(e.optString("strTimestamp")));
                        g.put("done", kind.startsWith("eventspast"));
                        out.put(g);
                    } catch (Exception ignored) {}
                    try { Thread.sleep(1500); } catch (InterruptedException ie) { return; } // the free key allows about 30 calls a minute
                }
            }
            if (!ok) return; // offline: keep what we had (an answer with no games is kept, so old ones don't linger)
            p.edit().putString("games", out.toString()).putString("leagues", want.toString()).putLong("at", System.currentTimeMillis()).apply();
            if (done != null) ui.post(done);
        } finally { busy.set(false); } });
    }

    static long utc(String ts) {
        if (ts == null || ts.length() < 16) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(ts.length() > 19 ? ts.substring(0, 19) : ts).getTime();
        } catch (Exception e) { return 0; }
    }

    private static long midnight(Calendar src) {
        Calendar d = (Calendar) src.clone();
        d.set(Calendar.HOUR_OF_DAY, 0); d.set(Calendar.MINUTE, 0); d.set(Calendar.SECOND, 0); d.set(Calendar.MILLISECOND, 0);
        return d.getTimeInMillis();
    }

    /** "Hari ini 15.30", "Besok 02.00", "Sab 20 Des 19.45" in the viewer's time zone. */
    static String when(Context ctx, String lang, long at, TimeZone tz) {
        if (at <= 0) return "";
        Locale loc = Locale.forLanguageTag(lang);
        Calendar now = Calendar.getInstance(tz), c = Calendar.getInstance(tz); c.setTimeInMillis(at);
        SimpleDateFormat t = new SimpleDateFormat(Acct.hm(ctx), loc); t.setTimeZone(tz);
        int dd = (int) Math.round((midnight(c) - midnight(now)) / 86_400_000.0); // calendar days, across year ends and DST
        String day;
        if (dd == 0) day = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.sport_today");
        else if (dd == 1) day = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.sport_tomorrow");
        else if (dd == -1) day = tech.kousozo.tahoetv.core.I18n.get(lang, "tv.sport_yesterday");
        else { SimpleDateFormat d = new SimpleDateFormat("EEE d MMM", loc); d.setTimeZone(tz); day = d.format(new Date(at)); }
        return day + " " + t.format(new Date(at));
    }
}
