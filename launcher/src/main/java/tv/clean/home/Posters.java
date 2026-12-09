package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Compact's "For you" posters from the ONCE server (GET /api/public/posters): the server holds the TMDB / YouTube keys,
 *  so every build, store ones included, gets posters without keys of its own. Images are cached in cache/posters. */
final class Posters {
    static final long TTL = 6 * 60 * 60_000L;
    private static final java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean();
    private Posters() {}

    /** Cached posters whose image is on disk; [Trending.Video.channel] holds the source ("netflix" / "youtube"). */
    static List<Trending.Video> cached(Context c) {
        List<Trending.Video> out = new ArrayList<>();
        String js = c.getSharedPreferences("home", Context.MODE_PRIVATE).getString("posters", null);
        if (js == null) return out;
        try {
            JSONArray r = new JSONObject(js).getJSONArray("items");
            File dir = new File(c.getCacheDir(), "posters");
            for (int i = 0; i < r.length(); i++) {
                JSONObject m = r.getJSONObject(i);
                Trending.Video v = new Trending.Video();
                v.id = "youtube".equals(m.optString("source")) ? m.optString("video_id") : m.optString("id");
                v.title = m.optString("title"); v.channel = m.optString("source"); v.views = m.optString("subtitle");
                v.thumb = new File(dir, safe(m.optString("id")) + ".jpg");
                if (v.thumb.exists()) out.add(v);
            }
        } catch (Exception ignored) {}
        return out;
    }

    static void refresh(Context c, Runnable done, android.os.Handler ui) {
        SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - p.getLong("posters_at", 0) < TTL) return; // also after an empty answer (server without keys)
        if (!busy.compareAndSet(false, true)) return; // a refresh is already downloading into the same folder
        Net.bg.execute(() -> {
            try {
                String base = tech.kousozo.tahoetv.core.ControlPlane.INSTANCE.getBaseUrl().replaceAll("/+$", "");
                String js = Net.get(base + "/api/public/posters");
                JSONArray r = new JSONObject(js).getJSONArray("items");
                File dir = new File(c.getCacheDir(), "posters"); dir.mkdirs();
                File[] old = dir.listFiles(); if (old != null) for (File f : old) f.delete();
                for (int i = 0; i < Math.min(8, r.length()); i++) {
                    JSONObject m = r.getJSONObject(i);
                    String img = m.optString("image");
                    if (!img.startsWith("https://")) continue;
                    try { Net.download(img, new File(dir, safe(m.optString("id")) + ".jpg")); } catch (Exception ignored) {}
                }
                p.edit().putString("posters", js).putLong("posters_at", System.currentTimeMillis()).apply();
                ui.post(done);
            } catch (Exception ignored) { // offline: channel cards stay, try again on a later return to Home
            } finally { busy.set(false); }
        });
    }

    private static String safe(String id) { return id.replaceAll("[^A-Za-z0-9_-]", "_"); }
}
