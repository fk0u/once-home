package tv.clean.home;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoWSD;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import org.json.JSONException;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.Mirror;
import tech.kousozo.tahoetv.core.PairRequests;

/** A paired phone's screen on this TV (Mirror in core), from its request to the end. One at a time, only from this network and
 *  not in the kids profile; {@link MirrorActivity} is what the viewer sees. */
final class MirrorSession {
    /** What the session tells the screen, on the main thread. */
    interface Screen { void shape(int w, int h); void first(); void over(); }

    static final int WAITING = 0, LIVE = 1, OVER = 2;
    private static final long QUIET_MS = 8000;
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final ExecutorService io = Pools.single("mirror");
    private static volatile MirrorSession now;

    final String phone;
    /** The phone's screen as it said when it asked, for the outline on the TV before there is a picture. */
    volatile int w, h;
    volatile int stage;
    /** Why it is over: what follows "mirror." in I18n, empty when someone chose to stop. */
    volatile String why = "";
    final MirrorPlayer player = new MirrorPlayer(this);
    private final Companion c;
    private final String token, id = java.util.UUID.randomUUID().toString();
    private final Mirror.Box box;
    private volatile Line line;
    private volatile Screen screen;
    private volatile long heard = SystemClock.elapsedRealtime(), told, asked;
    private boolean ready;
    private volatile boolean first;

    private MirrorSession(Companion c, String token, String phone, Mirror.Box box, int w, int h) { this.c = c; this.token = token; this.phone = phone; this.box = box; this.w = w; this.h = h; }

    static MirrorSession now() { return now; }

    /** POST /mirror {pub, name, w, h}: agrees on a key and opens the screen. Answers {id, pub, fps}. */
    static NanoHTTPD.Response ask(Companion c, NanoHTTPD.IHTTPSession s, String token) throws Exception {
        JSONObject o = CompanionHttp.small(s, 4096);
        if (o == null || !PairRequests.isLocal(s.getRemoteIpAddress())) return CompanionHttp.badRequest();
        MirrorSession old = now;
        if (old != null && !old.token.equals(token)) return Companion.json(NanoHTTPD.Response.Status.CONFLICT, new JSONObject().put("error", "busy"));
        Mirror.Key key = new Mirror.Key();
        Mirror.Box box = key.box(o.optString("pub"), token, false);
        if (box == null) return CompanionHttp.badRequest();
        if (old != null) old.end("");
        MirrorSession m = new MirrorSession(c, token, name(c, token, o.optString("name")), box, side(o, "w"), side(o, "h"));
        now = m;
        DiagLog.add("mirror", "mulai");
        ui.post(() -> c.ctx.startActivity(MirrorActivity.intent(c.ctx)));
        ui.postDelayed(() -> { if (m.screen == null) m.end("hidden"); }, 5000); // some TVs don't let an app in the background open a screen
        ui.postDelayed(m::watch, 1000);
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("id", m.id).put("pub", key.offer).put("fps", MirrorPlayer.fps()));
    }

    private static int side(JSONObject o, String k) { return Math.max(1, Math.min(10_000, o.optInt(k, 1))); }

    private static String name(Companion c, String token, String said) {
        JSONObject meta = c.tokenMeta().optJSONObject(token);
        String n = meta == null ? "" : meta.optString("name").trim();
        if (n.isEmpty() || n.equals("HP")) n = said.trim();
        n = n.replaceAll("\\p{C}", "");
        return n.isEmpty() ? "HP" : n.substring(0, Math.min(40, n.length()));
    }

    /** The phone's socket. Not for this session: null. */
    static NanoWSD.WebSocket line(NanoHTTPD.IHTTPSession s, String token) {
        MirrorSession m = now;
        java.util.List<String> ids = s.getParameters().get("id");
        return m == null || token == null || !m.token.equals(token) || ids == null || !ids.contains(m.id) ? null : m.new Line(s);
    }

    /** This phone is not paired any more. */
    static void forget(String token) { MirrorSession m = now; if (m != null && (token == null || m.token.equals(token))) m.end("tv_stopped"); }

    // ---- the viewer (main thread)

    /** The screen is there and can take pictures (or, with null, no longer). */
    void screen(Screen s) { screen = s; }

    /** Tells the phone to start, once it is connected and there is a surface to draw on. */
    void begin() {
        if (line == null || stage != WAITING || !player.ready()) return;
        synchronized (this) { if (ready) return; ready = true; }
        say(Mirror.READY, 0, "");
    }

    /** Over, for everyone. */
    void end(String because) {
        synchronized (this) { if (stage == OVER) return; stage = OVER; why = because; }
        if (now == this) now = null;
        DiagLog.add("mirror", "selesai" + (because.isEmpty() ? "" : ": " + because));
        io.execute(() -> {
            player.release();
            Line l = line;
            if (l == null) return;
            send(l, Mirror.BYE, 0, because);
            try { l.close(NanoWSD.WebSocketFrame.CloseCode.NormalClosure, "", false); } catch (IOException ignored) {}
        });
        ui.post(() -> { Screen s = screen; if (s != null) s.over(); });
    }

    private void watch() {
        if (stage == OVER) return;
        long t = SystemClock.elapsedRealtime();
        if (t - heard > QUIET_MS) { end("lost"); return; }
        ui.postDelayed(this::watch, 1000);
    }

    // ---- the player (any thread)

    /** The decoder needs a whole picture to go on from. */
    void wantKey() {
        long t = SystemClock.elapsedRealtime();
        if (t - asked < 300) return;
        asked = t; say(Mirror.WANT_KEY, 0, "");
    }

    /** The picture with this time is on the screen, since [late] µs: tells the phone twice a second, which works out the delay. */
    void shown(long time, long late) {
        if (first) { first = false; ui.post(() -> { Screen s = screen; if (s != null) s.first(); }); }
        long t = SystemClock.elapsedRealtime();
        if (t - told < 500) return;
        told = t; say(Mirror.SHOWN, time + late, "");
    }

    private void say(char type, long time, String text) { Line l = line; if (l != null) io.execute(() -> send(l, type, time, text)); }

    private void send(Line l, char type, long time, String text) {
        synchronized (box) { try { l.send(box.seal(type, time, text.getBytes("UTF-8"))); } catch (IOException ignored) {} } // the socket's own thread notices when it is gone
    }

    // ---- the phone (its socket's thread)

    private void on(Line l, Mirror.Message m) {
        switch (m.type) {
            case Mirror.PING: send(l, Mirror.PONG, m.time, ""); break;
            case Mirror.BYE: end(""); break;
            case Mirror.SHAPE: shape(m.text()); break;
            case Mirror.KEY: case Mirror.PICTURE: if (stage == LIVE) player.picture(m.type == Mirror.KEY, m.time, m.frame, Mirror.Message.START); break;
            case Mirror.SOUND: if (stage == LIVE) player.sound(m.frame, Mirror.Message.START); break;
        }
    }

    /** Pictures of this size follow: at the start, and each time the phone is turned. */
    private void shape(String text) {
        try {
            JSONObject o = new JSONObject(text);
            int pw = o.getInt("w"), ph = o.getInt("h");
            if (pw < 16 || ph < 16 || pw > 4096 || ph > 4096) throw new JSONException("size");
            w = pw; h = ph; first = true; stage = LIVE;
            ui.post(() -> { Screen s = screen; if (s != null) s.shape(pw, ph); });
            player.shape(pw, ph, Mirror.unhex(o.getString("config")), o.optInt("rate"));
        } catch (JSONException | IllegalArgumentException e) { end("tv_codec"); }
    }

    private final class Line extends NanoWSD.WebSocket {
        Line(NanoHTTPD.IHTTPSession s) { super(s); }
        @Override protected void onOpen() { heard = SystemClock.elapsedRealtime(); line = this; begin(); }
        @Override protected void onClose(NanoWSD.WebSocketFrame.CloseCode code, String reason, boolean byRemote) { if (line == this) end("lost"); }
        @Override protected void onException(IOException e) { if (line == this) end("lost"); }
        @Override protected void onPong(NanoWSD.WebSocketFrame f) {}
        @Override protected void onMessage(NanoWSD.WebSocketFrame f) {
            if (line != this || stage == OVER) return;
            Mirror.Message m = box.open(f.getBinaryPayload());
            if (m == null) { end("lost"); return; }
            heard = SystemClock.elapsedRealtime();
            on(this, m);
        }
    }
}
