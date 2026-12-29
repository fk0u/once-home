package tv.clean.home;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSourceException;
import androidx.media3.datasource.DataSpec;
import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoWSD;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.FilePull;
import tech.kousozo.tahoetv.core.TvShow;

/** The /send page in a browser on this Wi-Fi: an iPhone, iPad or Mac shows its photos and videos here without an app. The files
 *  stay in the page and {@link ShowActivity} reads them through its socket ({@link FilePull}). The page is let in by the ticket
 *  in the TV's QR code, by the code under it, or because it is paired; after that by its session's key, so that a phone that was
 *  locked can come back. It can show files and steer them, nothing else. */
final class SendSession {
    static final String SCHEME = "once-send";
    private static final long FORGET_MS = 30 * 60_000L; // without its page
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final Map<String, SendSession> all = new LinkedHashMap<>();

    private final String key, token; // token: the paired phone this page belongs to, null when it came in by the code
    private volatile Line line; // null while the page is away
    private volatile FilePull files;
    private volatile int show; // the page numbers what it shows, from 1; part of the show's name
    private volatile long left = SystemClock.elapsedRealtime(); // when the page was last here
    private boolean told; // the page knows that its show is over; main thread

    private SendSession(String key, String token) { this.key = key; this.token = token; }

    static NanoWSD.WebSocket line(Companion c, NanoHTTPD.IHTTPSession s) { return new Line(c, s); }

    /** This phone was unpaired (null: all of them were, and the pages let in by the code go too). */
    static void forget(String token) {
        java.util.List<SendSession> gone = new java.util.ArrayList<>();
        synchronized (all) {
            for (SendSession s : all.values()) if (token == null || token.equals(s.token)) gone.add(s);
            all.values().removeAll(gone);
        }
        for (SendSession s : gone) {
            Line l = s.line; s.line = null;
            if (s.files != null) s.files.close();
            if (l != null) l.later(l::bye);
            ui.post(() -> { if (s.mine()) ShowActivity.control("stop", 0); });
        }
    }

    private static SendSession find(String key) { synchronized (all) { return all.get(key); } }
    static boolean known(String key) { return key != null && !key.isEmpty() && find(key) != null; }

    private static SendSession open(Companion c, String key, String token) {
        synchronized (all) {
            long now = SystemClock.elapsedRealtime();
            for (java.util.Iterator<SendSession> i = all.values().iterator(); i.hasNext(); ) { SendSession o = i.next(); if (o.line == null && now - o.left > FORGET_MS) i.remove(); }
            SendSession s = key.isEmpty() ? null : all.get(key);
            if (s != null) return s;
            byte[] b = new byte[16]; c.rnd.nextBytes(b);
            StringBuilder k = new StringBuilder(); for (byte x : b) k.append(String.format(java.util.Locale.ROOT, "%02x", x));
            s = new SendSession(k.toString(), token);
            all.put(s.key, s);
            return s;
        }
    }

    // ---- for ShowActivity

    /** The files of the show with this address (once-send://key/show/), null when it is over. */
    private static FilePull files(Uri u) {
        SendSession s = u.getHost() == null ? null : find(u.getHost());
        return s == null || u.getPathSegments().isEmpty() || !u.getPathSegments().get(0).equals(String.valueOf(s.show)) ? null : s.files;
    }

    static byte[] picture(String url, int max) throws IOException {
        Uri u = Uri.parse(url);
        FilePull f = files(u);
        if (f == null) throw new FilePull.Gone("over");
        return f.picture(Integer.parseInt(u.getLastPathSegment()), max);
    }

    /** Is the page asleep or closed, so that the TV waits for nothing? */
    static boolean away(String base) {
        Uri u = Uri.parse(base);
        FilePull f = files(u);
        return f == null || find(u.getHost()).line == null || f.quietMs() > 4000;
    }

    static final class Source extends BaseDataSource {
        private Uri uri; private FilePull.Reader reader; private long left; private boolean open;
        Source() { super(true); }

        @Override public long open(DataSpec d) throws IOException {
            uri = d.uri;
            transferInitializing(d);
            FilePull f = files(uri);
            if (f == null) throw new FilePull.Gone("over");
            int i = Integer.parseInt(uri.getLastPathSegment());
            left = f.size(i) - d.position;
            if (left < 0) throw new DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE);
            if (d.length != C.LENGTH_UNSET) left = Math.min(left, d.length);
            reader = f.reader(i, d.position);
            open = true;
            transferStarted(d);
            return left;
        }

        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            int n = left == 0 ? -1 : reader.read(b, off, (int) Math.min(len, left));
            if (n < 0) return C.RESULT_END_OF_INPUT;
            left -= n;
            bytesTransferred(n);
            return n;
        }

        @Override public Uri getUri() { return uri; }
        @Override public void close() { uri = null; if (reader != null) { reader.close(); reader = null; } if (open) { open = false; transferEnded(); } }
    }

    // ---- the page

    private boolean mine() { return ShowActivity.showing(name()); }
    private String name() { return key + "_" + show; }

    /** {n, videos:[bool], sizes:[bytes], index}: show these files. */
    private void show(Companion c, JSONObject o) throws JSONException {
        JSONArray v = o.optJSONArray("videos"), z = o.optJSONArray("sizes");
        int n = o.optInt("n");
        if (n < 1 || v == null || z == null || v.length() == 0 || v.length() > TvShow.MAX || z.length() != v.length()) { say(no("bad")); return; }
        boolean[] videos = new boolean[v.length()]; long[] sizes = new long[v.length()];
        for (int i = 0; i < videos.length; i++) { videos[i] = v.optBoolean(i); sizes[i] = Math.max(0, z.optLong(i)); }
        if (CompanionHttp.kids(c)) { say(no("kids")); return; }
        FilePull old = files;
        files = new FilePull(sizes, 12_000, (id, file, from, length) -> {
            say("{\"t\":\"read\",\"n\":" + n + ",\"id\":" + id + ",\"i\":" + file + ",\"from\":" + from + ",\"len\":" + length + "}");
            return kotlin.Unit.INSTANCE;
        });
        show = n;
        if (old != null) old.close();
        DiagLog.add("send", videos.length + " berkas dari browser");
        String name = name(), base = SCHEME + "://" + key + "/" + n + "/";
        ui.post(() -> { told = false; seen = 0; c.ctx.startActivity(ShowActivity.intent(c.ctx, base, name, videos, o.optInt("index"))); });
        ui.postDelayed(() -> { if (n == show && !told && !mine()) { told = true; say(no("hidden")); } }, 5000); // some TVs don't let an app in the background open a screen
        ui.removeCallbacks(tell);
        ui.postDelayed(tell, 1000);
    }

    /** {n, url}: a link. What the TV can play itself is a show like any other, the rest opens in its app. */
    private void link(Companion c, JSONObject o) {
        int n = o.optInt("n");
        if (n < 1) { say(no("bad")); return; }
        if (CompanionHttp.kids(c)) { say(no("kids")); return; }
        FilePull old = files; files = null; show = n;
        if (old != null) old.close();
        ui.post(() -> {
            told = false; seen = 0;
            String how = CastIn.link(c, o.optString("url"), name());
            if (!how.equals("show")) { told = true; say(how.isEmpty() ? no("link") : "{\"t\":\"app\"}"); return; }
            ui.removeCallbacks(tell); ui.postDelayed(tell, 1000);
        });
        ui.postDelayed(() -> { if (n == show && !told && !mine()) { told = true; say(no("hidden")); } }, 5000);
    }

    /** Once a second while the show is on, and once when it is over. */
    private final Runnable tell = new Runnable() {
        @Override public void run() {
            if (told || line == null) return;
            boolean on = mine();
            if (on) { seen = show; say(state()); }
            else if (seen == show) { told = true; say("{\"t\":\"state\",\"n\":" + show + ",\"active\":false}"); return; }
            ui.postDelayed(this, 1000);
        }
    };
    private int seen; // the show that was on the screen; main thread

    private String state() {
        JSONObject o = ShowActivity.state();
        try { o.put("t", "state").put("n", show); } catch (JSONException ignored) {}
        o.remove("key");
        return o.toString();
    }

    private void control(String a, long pos) {
        if (!java.util.Arrays.asList("toggle", "next", "prev", "seek", "stop").contains(a)) return;
        ui.post(() -> { if (!mine()) return; ShowActivity.control(a, pos); if (mine()) say(state()); });
    }

    private static String no(String why) { return "{\"t\":\"no\",\"why\":\"" + why + "\"}"; }

    private void say(String m) {
        Line l = line;
        if (l == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) l.later(() -> l.say(m)); else l.say(m);
    }

    private static final class Line extends NanoWSD.WebSocket {
        private final Companion c;
        private final String token; private final boolean near;
        private volatile SendSession s;
        Line(Companion c, NanoHTTPD.IHTTPSession q) { super(q); this.c = c; token = c.token(q); near = tech.kousozo.tahoetv.core.PairRequests.isLocal(String.valueOf(q.getRemoteIpAddress())); }

        void say(String m) { try { send(m); } catch (IOException ignored) {} } // the socket's own thread notices when it is gone
        void later(Runnable r) { try { c.out.execute(r); } catch (java.util.concurrent.RejectedExecutionException ignored) {} } // Home, and the server with it, is gone
        void bye() { try { close(NanoWSD.WebSocketFrame.CloseCode.NormalClosure, "bye", false); } catch (IOException ignored) {} }

        @Override protected void onOpen() { ui.postDelayed(() -> { if (s == null) later(this::bye); }, 10_000); } // says nothing, or knows no ticket
        @Override protected void onClose(NanoWSD.WebSocketFrame.CloseCode code, String reason, boolean byRemote) { gone(); }
        @Override protected void onException(IOException e) { gone(); }
        @Override protected void onPong(NanoWSD.WebSocketFrame f) {}
        private void gone() { SendSession x = s; if (x != null && x.line == this) { x.line = null; x.left = SystemClock.elapsedRealtime(); } }

        @Override protected void onMessage(NanoWSD.WebSocketFrame f) {
            SendSession x = s;
            if (f.getOpCode() == NanoWSD.WebSocketFrame.OpCode.Binary) { FilePull p = x == null ? null : x.files; if (p != null) p.piece(f.getBinaryPayload()); return; }
            try {
                JSONObject o = new JSONObject(f.getTextPayload());
                String t = o.optString("t");
                if (t.equals("hi")) hi(o);
                else if (x == null) return;
                else if (t.equals("show")) x.show(c, o);
                else if (t.equals("link")) x.link(c, o);
                else if (t.equals("ctl")) x.control(o.optString("a"), o.optLong("pos"));
            } catch (JSONException ignored) {}
        }

        /** {ticket, key from before, fresh}. Answers {key}, which lets the page back in after a break. */
        private void hi(JSONObject o) {
            String k = o.optString("key");
            boolean back = known(k), fresh = o.optBoolean("fresh"); // fresh: the page was loaded anew and has no files any more
            if (!near || !back && token == null && !c.sendTicket.valid(o.optString("ticket"))) { say(no("expired")); bye(); return; }
            SendSession x = open(c, k, token);
            Line before = x.line;
            x.line = this; s = x;
            if (before != null && before != this) before.bye();
            say("{\"t\":\"hi\",\"key\":\"" + x.key + "\"}");
            FilePull p = x.files;
            if (back && fresh) { x.files = null; if (p != null) p.close(); }
            else if (back && p != null) p.again();
            ui.removeCallbacks(x.tell);
            ui.post(() -> {
                if (back && fresh) { if (x.mine()) ShowActivity.control("stop", 0); x.told = true; return; }
                if (back) x.told = false;
                x.tell.run();
                if (back && x.mine()) ShowActivity.retry();
            }); // a page that slept through the end of its show hears of it now
        }
    }
}
