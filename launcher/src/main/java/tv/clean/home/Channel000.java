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

    private static JSONObject now() {
        JSONObject s = snap;
        if (s == null) return null;
        JSONObject n = s.optJSONObject("now");
        if (n == null || n.optString("url").isEmpty()) return null;
        return endsInMs(n) > 0 ? n : null; // an old copy past its programme: intro until the next refresh
    }

    private static long elapsedSinceFetch() { return SystemClock.elapsedRealtime() - fetchedAt; }

    private static long endsInMs(JSONObject n) {
        try {
            long end = java.time.Instant.parse(n.getString("end")).toEpochMilli();
            long server = java.time.Instant.parse(snap.getString("server_time")).toEpochMilli();
            return end - server - elapsedSinceFetch();
        } catch (Exception e) { return 0; }
    }

    /** The scheduled programme as a channel source, or null for the intro loop. */
    static M3u.Channel source() {
        JSONObject n = now();
        if (n == null) return null;
        return new M3u.Channel(name(), n.optString("url"), null, "ONCE", java.util.Collections.emptyMap(), false, "once.000", null, null, null, "ID", null, null);
    }

    /** Where [url] should start: the programme's offset now, or 0 when [url] is not the programme on air. */
    static long offsetMs(String url) {
        JSONObject n = now();
        if (n == null || !n.optString("url").equals(url)) return 0;
        return n.optLong("offset") * 1000 + elapsedSinceFetch();
    }

    /** Time until the programme on air ends (the player then switches to the next one), or -1. */
    static long remainingMs() { JSONObject n = now(); return n == null ? -1 : endsInMs(n); }

    static String name() { JSONObject s = snap; String v = s == null ? "" : s.optString("name"); return v.isEmpty() ? "ONCE" : v; }

    /** Title of the programme on air, or "" (the banner then shows only the channel name). */
    static String programTitle() { JSONObject n = now(); return n == null ? "" : n.optString("title"); }

    /** True when [url] is something channel 000 plays (the intro loop or a scheduled programme): loops / switches by schedule. */
    static boolean isOnce(String url) {
        if (LiveTv.ONCE_URL.equals(url)) return true;
        JSONObject n = now();
        return n != null && n.optString("url").equals(url);
    }
}
