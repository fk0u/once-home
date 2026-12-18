package tv.clean.home;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Pure data-layer channel logo cache & downloader (~200 px downscaled bitmaps). UI binding lives in [Ui.bindLogo]. */
final class Logos {
    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService pool = Pools.fixed(2, "logos"); // never queued behind Net.bg
    private static volatile tech.kousozo.tahoetv.core.DiskCache disk; // survives restarts: a cold start no longer re-downloads every logo
    private static final Handler main = new Handler(Looper.getMainLooper());

    static void init(java.io.File cacheDir) {
        if (disk == null) disk = new tech.kousozo.tahoetv.core.DiskCache(new java.io.File(cacheDir, "logos"), 24L * 1024 * 1024);
    }

    /** Memory pressure (Lean.trim): keep the most recent half, or drop everything; the disk cache refills it cheaply. */
    static void trim(boolean all) { if (all) cache.evictAll(); else cache.trimToSize(cache.maxSize() / 2); }

    static Bitmap cached(String url) {
        return url == null ? null : cache.get(url);
    }

    static void fetchAsync(String url, Cb<Bitmap> onLoaded) {
        if (url == null || url.isEmpty()) return;
        Bitmap hit = cache.get(url);
        if (hit != null) {
            onLoaded.accept(hit);
            return;
        }
        pool.execute(() -> { try { load(url, onLoaded); } catch (OutOfMemoryError e) { cache.evictAll(); } }); // a full heap (a 1.4 GB Toshiba, v4.0.7): skip this logo, free the others, never kill the app from this thread
    }

    private static void load(String url, Cb<Bitmap> onLoaded) {
        Bitmap b = null;
        tech.kousozo.tahoetv.core.DiskCache d = disk;
        byte[] stored = d == null ? null : d.get(url);
        if (stored != null) b = decode(stored);
        if (b == null) { byte[] raw = download(url); if (raw != null) { b = decode(raw); if (b != null && d != null) d.put(url, raw); } }
        if (b == null) return;
        final Bitmap done = b;
        cache.put(url, done);
        main.post(() -> onLoaded.accept(done));
    }

    private static byte[] download(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000); c.setReadTimeout(10000); c.setRequestProperty("User-Agent", "ONCE");
            try (InputStream in = c.getInputStream(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                byte[] buf = new byte[16384]; int n;                     // readAllBytes() needs Android 13; the stick is on 9
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toByteArray();
            } finally { c.disconnect(); }
        } catch (Exception e) { return null; }
    }

    private static Bitmap decode(byte[] data) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 200) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Exception e) { return null; }
    }
}
