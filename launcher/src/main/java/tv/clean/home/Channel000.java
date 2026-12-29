package tv.clean.home;

import android.content.Context;
import android.os.SystemClock;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.M3u;

/** Channel 000's own broadcast, programmed in ONCE Studio: what is on air now (GET /api/public/channel000).
 *  The TV plays the scheduled file from the right second, so every TV shows the same moment. Nothing scheduled,
 *  or the server unreachable: the ONCE intro loop (LiveTv.ONCE_URL), as before. */
final class Channel000 {
    private Channel000() {}

    private static volatile JSONObject snap;
    private static volatile long fetchedAt; // elapsedRealtime of the snapshot
    private static volatile boolean busy;

    /** Fetches the schedule when the copy is older than 15 s; [done] runs on the main thread after a fresh copy. */
    static void refresh(Context c, Runnable done) { refresh(c, done, false); }

    /** [force]: a programme just ended, fetch now even if the copy is fresh. */
    static void refresh(Context c, Runnable done, boolean force) {
        if (busy || (!force && snap != null && SystemClock.elapsedRealtime() - fetchedAt < 15_000)) return;
        busy = true;
        Net.bg.execute(() -> {
            try {
                String base = tech.kousozo.tahoetv.core.ControlPlane.INSTANCE.getBaseUrl().replaceAll("/+$", "");
                JSONObject o = new JSONObject(Net.get(base + "/api/public/channel000"));
                snap = o; fetchedAt = SystemClock.elapsedRealtime();
                if (done != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(done);
            } catch (Exception ignored) { // offline: the ONCE intro loop
            } finally { busy = false; }
        });
    }

    /** Channel 000's rows for the programme guide (10 minutes fresh); [changed] runs on the main thread when they are new. */
    static void guide(Runnable changed) {
        if (!tech.kousozo.tahoetv.core.OnceGuide.stale()) return;
        Net.bg.execute(() -> {
            if (tech.kousozo.tahoetv.core.OnceGuide.refresh() && changed != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(changed);
        });
    }

    /** The programme on air by this copy of the schedule: the one it named, or one of those after it once that has ended,
     *  so programmes follow each other even while a fresh copy is on its way. */
    private static JSONObject now() {
        JSONObject s = snap;
        if (s == null) return null;
        JSONObject n = s.optJSONObject("now");
        if (on(s, n)) return n;
        org.json.JSONArray next = s.optJSONArray("next");
        for (int i = 0; next != null && i < next.length(); i++) if (on(s, next.optJSONObject(i))) return next.optJSONObject(i);
        return null;
    }

    private static boolean on(JSONObject s, JSONObject n) {
        return n != null && !n.optString("url").isEmpty() && until(s, n, "start") <= 0 && until(s, n, "end") > 0;
    }

    private static long elapsedSinceFetch() { return SystemClock.elapsedRealtime() - fetchedAt; }

    /** Milliseconds until the programme's "start" or "end", by the server's clock. */
    private static long until(JSONObject s, JSONObject n, String when) {
        try {
            long at = java.time.Instant.parse(n.getString(when)).toEpochMilli();
            return at - java.time.Instant.parse(s.getString("server_time")).toEpochMilli() - elapsedSinceFetch();
        } catch (Exception e) { return 0; }
    }

    private static long endsInMs(JSONObject n) { JSONObject s = snap; return s == null ? 0 : until(s, n, "end"); }

    /** A song: it plays in YouTube's own player (LiveTv.songs), never as a file. */
    static boolean isSong(String url) { return url != null && url.startsWith("https://www.youtube.com/watch"); }

    /** For previews, which only play files: the scheduled programme, or null for the intro loop. */
    static M3u.Channel source() { M3u.Channel c = program(); return c == null || isSong(c.getUrl()) ? null : c; }

    /** The scheduled programme as a channel source, or null for the intro loop. */
    static M3u.Channel program() {
        JSONObject n = now();
        if (n == null) return null;
        return new M3u.Channel(name(), n.optString("url"), null, "ONCE", java.util.Collections.emptyMap(), false, "once.000", null, null, null, "ID", null, null);
    }

    /** Where [url] should start: the programme's offset now, or 0 when [url] is not the programme on air. */
    static long offsetMs(String url) {
        JSONObject n = now();
        if (n == null || !n.optString("url").equals(url)) return 0;
        return n.optBoolean("live") ? 0 : Math.max(0, -until(snap, n, "start")); // a relayed channel is joined live
    }

    /** Time until the programme on air ends (the player then switches to the next one), or -1. */
    static long remainingMs() { JSONObject n = now(); return n == null ? -1 : endsInMs(n); }

    static String name() { JSONObject s = snap; String v = s == null ? "" : s.optString("name"); return v.isEmpty() ? "ONCE" : v; }

    /** The channel's own logo from the admin page, or "". */
    static String logo() { JSONObject s = snap; return s == null ? "" : s.optString("logo_url"); }

    /** Title of the programme on air, or "" (the banner then shows only the channel name; a song names itself under its picture). */
    static String programTitle() { JSONObject n = now(); return n == null || isSong(n.optString("url")) ? "" : n.optString("title"); }

    /** Who the programme on air is courtesy of ("Arirang TV"), or "". */
    static String programSource() { JSONObject n = now(); return n == null ? "" : n.optString("source"); }

    /** True when the programme on air is a relayed live channel, not a file. */
    static boolean programLive() { JSONObject n = now(); return n != null && n.optBoolean("live"); }

    /** True when [url] is something channel 000 plays (the intro loop or a scheduled programme): loops / switches by schedule. */
    static boolean isOnce(String url) {
        if (LiveTv.ONCE_URL.equals(url)) return true;
        JSONObject n = now();
        return n != null && n.optString("url").equals(url);
    }
}
