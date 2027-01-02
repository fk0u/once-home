package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;
import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoWSD;
import java.io.*;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.Protocol;

/** Phone ↔ TV link on the LAN: serves the web client, pairs phones with a 6-digit code shown on the TV,
 *  and carries remote keys, app launches, session commands, uploads, phone notifications and now-playing over a WebSocket.
 *  Every request except the page itself, /info, and /pair needs a token. */
final class Companion extends NanoWSD {
    static final int PORT = 8765;
    static final long MAX_UPLOAD = 25L * 1024 * 1024;
    private static final long PING_INTERVAL_MS = 25_000L;
    private static final long SOCKET_TIMEOUT_MS = 75_000L;

    interface Listener {
        void onKey(String key);
        void onKeyAction(String key, String action); // down | hold | up, from a phone that knows held keys
        void onLaunch(String pkg);
        void onUrl(String url);
        boolean onOpen(JSONObject what); // a title in its own app, or a song on YouTube; false = that app is not here
        void onAsk(String text);
        void onVolume(int dir);
        void onPhoneNotification(String app, String title, String text);
        void onPhoneMedia(JSONObject media); // null = stopped
        void onUploaded(String kind);
        void onTheme(String css);     // the theme editor: wear this one, or "" for the look from before
        void onText(String text);     // typed on the phone → the focused text field on the TV
        void onVolumeSet(int percent);
        void onPower();               // standby ↔ wake
        void onSleep(int minutes);    // sleep timer, 0 = off
        void onKidsPin();             // a paired phone set a new PIN for the kids profile
        void onSessionLoad(String channelId, String url);
        void onSessionControl(String action);
        JSONObject state();           // volume, mute, channel: sent to phones on connect and on change
        JSONArray apps();
        JSONObject settings();        // full TV settings snapshot (no raw secret keys)
        JSONObject applySettings(JSONObject patch);
    }

    /** A screen that is not Home but owns a Companion (the ONCE Cast app): it shows the code a phone asked for, and takes it away again. */
    interface Host { void asked(String device, String code, String id); void answered(); }

    final Context ctx;
    /** The Home that owns us (ctx is the application context, which is never a Home). */
    private final java.lang.ref.WeakReference<Context> screen;
    final Listener l;
    final Handler ui = new Handler(Looper.getMainLooper());
    final SharedPreferences prefs;
    final Set<Socket> sockets = Collections.synchronizedSet(new HashSet<>());
    final SecureRandom rnd = new SecureRandom();
    /** Pairing code: expires, locks after repeated wrong guesses (see PairGuard). */
    final tech.kousozo.tahoetv.core.PairGuard guard = new tech.kousozo.tahoetv.core.PairGuard();
    /** Code-free pairing requests from phones on this Wi-Fi, approved on screen (#180). */
    final tech.kousozo.tahoetv.core.PairRequests requests = new tech.kousozo.tahoetv.core.PairRequests();
    NsdManager.RegistrationListener nsdReg;
    private java.util.concurrent.ScheduledExecutorService pingExec;
    private final java.util.concurrent.atomic.AtomicLong serverSeq = new java.util.concurrent.atomic.AtomicLong(0);

    Companion(Context c, Listener l) {
        super(PORT);
        setServerSocketFactory(tech.kousozo.tahoetv.core.PlainServerSocket::new);
        ctx = c.getApplicationContext(); this.l = l;
        screen = new java.lang.ref.WeakReference<>(c);
        prefs = c.getSharedPreferences("companion", Context.MODE_PRIVATE);
    }

    String deviceId() {
        String id = prefs.getString("device_id", null);
        if (id == null || id.isEmpty()) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString("device_id", id).apply();
        }
        return id;
    }

    String appVersion() {
        try {
            return String.valueOf(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName);
        } catch (Exception ignored) {
            return "";
        }
    }

    /** A fresh code (OK on the "Hubungkan HP" screen); also lifts a lockout, since only someone at the TV can do it. */
    void newCode() { guard.newCode(); }
    /** The code to show now (renewed after it expires). */
    String code() { return guard.current(); }

    /** The TV's name as set from the phone (Settings → TV name), "ONCE" by default. */
    String tvName() {
        String n = ctx.getSharedPreferences("home", Context.MODE_PRIVATE).getString("tv_name", "ONCE");
        return n == null || n.trim().isEmpty() ? "ONCE" : n.trim();
    }

    void startAll() {
        try { start((int) PING_INTERVAL_MS + 20_000, true); } // a quiet phone speaks only when pinged: NanoHTTPD's own 5 s would hang up on it before that
        catch (IOException e) { return; }
        registerNsd();
        CastIn.start(this);
        pingExec = java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
        syncTunnels();
        pingExec.scheduleAtFixedRate(this::heartbeat, PING_INTERVAL_MS, PING_INTERVAL_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /** Re-announce on the network under the new TV name (phone Settings → TV name). */
    void renameNsd() {
        try { if (nsdReg != null) ((NsdManager) ctx.getSystemService(Context.NSD_SERVICE)).unregisterService(nsdReg); } catch (Exception ignored) {}
        registerNsd();
    }

    private void registerNsd() {
        String id = deviceId();
        NsdServiceInfo si = new NsdServiceInfo();
        si.setServiceName(tvName() + " (" + id.substring(0, 4).toUpperCase(Locale.ROOT) + ")"); // the name chosen on the phone
        si.setServiceType("_tahoetv._tcp");
        si.setPort(PORT);
        si.setAttribute("id", id);
        si.setAttribute("proto", String.valueOf(Protocol.VERSION));
        si.setAttribute("ver", appVersion());
        si.setAttribute("roles", "receiver");
        si.setAttribute("caps", "hls,dash,ac3,hevc,input2,picture");
        nsdReg = new NsdManager.RegistrationListener() {
            public void onRegistrationFailed(NsdServiceInfo s, int e) {}
            public void onUnregistrationFailed(NsdServiceInfo s, int e) {}
            public void onServiceRegistered(NsdServiceInfo s) {}
            public void onServiceUnregistered(NsdServiceInfo s) {}
        };
        try { ((NsdManager) ctx.getSystemService(Context.NSD_SERVICE)).registerService(si, NsdManager.PROTOCOL_DNS_SD, nsdReg); } catch (Exception ignored) {}
    }

    private void heartbeat() {
        long now = System.currentTimeMillis();
        String ping = Protocol.encode(new Protocol.Ping(now), "s-" + serverSeq.incrementAndGet(), now, deviceId(), false).toString();
        List<Socket> snap;
        synchronized (sockets) { snap = new ArrayList<>(sockets); }
        for (Socket s : snap) {
            if (now - s.lastSeenMs > SOCKET_TIMEOUT_MS) {
                s.gone();
                try { s.close(WebSocketFrame.CloseCode.GoingAway, "timeout", false); } catch (Exception ignored) {}
                continue;
            }
            out.execute(() -> { try { s.send(ping); } catch (Exception ignored) {} });
        }
    }

    /** Home is going away (a new Companion comes with the next Home): every server, tunnel and thread of this one ends. */
    void stopAll() {
        if (pingExec != null) { pingExec.shutdownNow(); pingExec = null; }
        for (tech.kousozo.tahoetv.core.TunnelClient c : tunnels.values()) { try { c.close(); } catch (Exception ignored) {} }
        tunnels.clear();
        out.shutdownNow();
        CastIn.stop();
        stop();
        try { ((NsdManager) ctx.getSystemService(Context.NSD_SERVICE)).unregisterService(nsdReg); } catch (Exception ignored) {}
    }

    static String ip() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces()))
                for (InetAddress a : Collections.list(ni.getInetAddresses()))
                    if (!a.isLoopbackAddress() && a instanceof Inet4Address) return a.getHostAddress();
        } catch (Exception ignored) {}
        return "0.0.0.0";
    }

    String pairUrl() { return "http://" + ip() + ":" + PORT + "/?code=" + code(); }
    String setupUrl() { return "http://" + ip() + ":" + PORT + "/setup?code=" + code(); }

    Set<String> tokens() { return new HashSet<>(prefs.getStringSet("tokens", new HashSet<>())); }
    JSONObject tokenMeta() {
        try { return new JSONObject(prefs.getString("token_meta", "{}")); }
        catch (Exception ignored) { return new JSONObject(); }
    }
    boolean authed(IHTTPSession s) { return token(s) != null; }

    /** The phone this request comes from, null when it is not paired. */
    String token(IHTTPSession s) {
        String auth = s.getHeaders().get("authorization");
        String t = null;
        if (auth != null && auth.toLowerCase(Locale.ROOT).startsWith("bearer ")) {
            t = auth.substring(7).trim();
        }
        if (t == null) t = cookieToken(s.getHeaders().get("cookie"));
        return t != null && tokens().contains(t) ? t : null;
    }

    private static String cookieToken(String cookieHeader) {
        if (cookieHeader == null || cookieHeader.isEmpty()) return null;
        for (String part : cookieHeader.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0 && "tahoe_session".equals(part.substring(0, eq).trim())) {
                return part.substring(eq + 1).trim();
            }
        }
        return null;
    }
    int pairedCount() { return tokens().size(); }
    void revoke(String token) {
        Set<String> t = tokens();
        t.remove(token);
        JSONObject meta = tokenMeta();
        meta.remove(token);
        prefs.edit().putStringSet("tokens", t).putString("token_meta", meta.toString()).apply();
        syncTunnels();
        MirrorSession.forget(token);
        SendSession.forget(token);
    }
    void forgetAll() { MirrorSession.forget(null); SendSession.forget(null); prefs.edit().remove("tokens").remove("token_meta").apply(); syncTunnels(); synchronized (sockets) { for (Socket s : sockets) try { s.close(WebSocketFrame.CloseCode.NormalClosure, "unpaired", false); } catch (Exception ignored) {} } }

    /** Send to every connected phone (e.g. media controls back to the phone app). */
    /** Socket writes off the main thread (Android throws NetworkOnMainThreadException there). */
    final java.util.concurrent.ExecutorService out = Pools.single("companion-out");
    { ((java.util.concurrent.ThreadPoolExecutor) out).setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy()); } // after stopAll() a late answer has nowhere to go

    private final List<String> recentAlerts = Collections.synchronizedList(new ArrayList<>());

    /** Whether a phone is listening on this Wi-Fi right now. */
    boolean reaches() { return !sockets.isEmpty(); }

    void broadcast(JSONObject msg) {
        String m = msg.toString();
        out.execute(() -> { synchronized (sockets) { for (Socket s : sockets) try { s.send(m); } catch (Exception ignored) {} } });
        for (tech.kousozo.tahoetv.core.TunnelClient c : tunnels.values()) c.send(m);
    }

    /** Sends an event notification (e.g. TV show reminder / playback alert) to every paired phone (#52). */
    void pushTvNotification(String kind, String title, String body, String channelName) {
        try {
            JSONObject o = new JSONObject()
                    .put("t", "tv_notif")
                    .put("kind", kind)
                    .put("title", title == null ? "" : title)
                    .put("body", body == null ? "" : body)
                    .put("channel", channelName == null ? "" : channelName)
                    .put("at", System.currentTimeMillis());
            String payload = o.toString();
            synchronized (recentAlerts) {
                recentAlerts.add(payload);
                while (recentAlerts.size() > 5) recentAlerts.remove(0);
            }
            broadcast(o);
        } catch (Exception ignored) {}
    }

    @Override protected Response serveHttp(IHTTPSession s) {
        return CompanionHttp.serve(this, s);
    }

    Response asset(String path, String mime) throws IOException {
        return newChunkedResponse(Response.Status.OK, mime, ctx.getAssets().open(path));
    }

    static Response json(Response.Status st, JSONObject o) {
        Response r = newFixedLengthResponse(st, "application/json", o.toString());
        r.addHeader("Cache-Control", "no-store");
        return r;
    }

    Response pair(IHTTPSession s) throws Exception {
        String given;
        String deviceName = "HP";
        try {
            String b = body(s, 1024);
            if (b.isEmpty()) {
                return json(Response.Status.BAD_REQUEST, new JSONObject().put("error", "kode wajib dikirim lewat body JSON"));
            }
            JSONObject jb = new JSONObject(b);
            given = jb.optString("code");
            String dn = jb.optString("deviceName", "").trim();
            if (!dn.isEmpty()) deviceName = dn;
        } catch (TooLarge e) {
            Response r = json(Response.Status.BAD_REQUEST, new JSONObject().put("error", "permintaan terlalu besar"));
            r.closeConnection(true);
            return r;
        } catch (Exception e) {
            return json(Response.Status.BAD_REQUEST, new JSONObject().put("error", "format JSON tidak valid"));
        }
        tech.kousozo.tahoetv.core.PairGuard.Result r = guard.check(given);
        if (r instanceof tech.kousozo.tahoetv.core.PairGuard.Result.Locked) {
            long sec = ((tech.kousozo.tahoetv.core.PairGuard.Result.Locked) r).getSeconds();
            tech.kousozo.tahoetv.core.DiagLog.add("pair", "terlalu banyak kode salah, dikunci " + sec + " dtk");
            return json(Response.Status.TOO_MANY_REQUESTS, new JSONObject().put("error", "Terlalu banyak percobaan. Tunggu " + sec + " detik, atau tekan OK di layar Hubungkan HP untuk kode baru.").put("retry_after", sec));
        }
        if (!(r instanceof tech.kousozo.tahoetv.core.PairGuard.Result.Ok)) return json(Response.Status.FORBIDDEN, new JSONObject().put("error", "kode salah"));
        tech.kousozo.tahoetv.core.DiagLog.add("pair", "HP baru dipasangkan dari " + s.getRemoteIpAddress());
        String token = issueToken(deviceName, String.valueOf(s.getRemoteIpAddress()));
        Response resp = json(Response.Status.OK, new JSONObject()
                .put("token", token)
                .put("id", deviceId())
                .put("name", tvName())
                .put("role", "owner"));
        resp.addHeader("Set-Cookie", "tahoe_session=" + token + "; Path=/; HttpOnly; SameSite=Strict");
        return resp;
    }

    /** A new phone token, remembered with its name and address. */
    String issueToken(String deviceName, String ip) {
        byte[] b = new byte[24]; rnd.nextBytes(b);
        String token = android.util.Base64.encodeToString(b, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        Set<String> t = tokens(); t.add(token);
        JSONObject meta = tokenMeta();
        try {
            meta.put(token, new JSONObject()
                    .put("name", deviceName)
                    .put("role", "owner")
                    .put("ip", ip)
                    .put("pairedAt", System.currentTimeMillis()));
        } catch (Exception ignored) {}
        prefs.edit().putStringSet("tokens", t).putString("token_meta", meta.toString()).apply();
        syncTunnels();
        return token;
    }

    /** POST /pair/request {deviceName, code}: a phone on this Wi-Fi asks to connect (#180). With [code] it can type one that the TV
     *  shows: the "hex" of the TV's own remote service, which opens every app to ONCE's remotes too ({@link SystemRemote}), else
     *  ONCE's "digits". OK on the approval sheet does as well. From a phone that is in already it asks for those keys only, and
     *  the answer is "ready" or "none" when there is nothing to type. Local addresses only. */
    Response pairRequest(IHTTPSession s) throws Exception {
        String ip = String.valueOf(s.getRemoteIpAddress());
        if (!tech.kousozo.tahoetv.core.PairRequests.isLocal(ip)) return json(Response.Status.FORBIDDEN, new JSONObject().put("error", "hanya dari Wi-Fi yang sama"));
        String name = "HP";
        boolean types = false, in = authed(s);
        try { String b = body(s, 1024); if (!b.isEmpty()) { JSONObject o = new JSONObject(b); name = o.optString("deviceName", "HP"); types = o.optBoolean("code"); } } catch (Exception ignored) {}
        SystemRemote sys = SystemRemote.get(ctx);
        if (in && !sys.canAsk()) return json(Response.Status.OK, new JSONObject().put("state", sys.ready() ? "ready" : "none"));
        long wait = guard.locked();
        if (types && wait > 0) return json(Response.Status.TOO_MANY_REQUESTS, new JSONObject().put("error", "terlalu banyak kode salah").put("retry_after", wait));
        tech.kousozo.tahoetv.core.PairRequests.Request req = requests.request(ip, name, System.currentTimeMillis());
        if (req == null) return json(Response.Status.TOO_MANY_REQUESTS, new JSONObject().put("error", "permintaan lain masih menunggu"));
        boolean hex = types && sys.ask(req.getId());
        tech.kousozo.tahoetv.core.DiagLog.add("pair", "permintaan dari " + ip + " (" + req.getDeviceName() + "), " + (hex ? "kode TV" : types ? "kode ONCE" : "tanpa kode"));
        if (in && !hex) { requests.close(req.getId()); return json(Response.Status.OK, new JSONObject().put("state", "none")); }
        if (!hex) { asking = req; askingCode = types; home(h -> h.bring("pair")); String shown = types ? guard.current(150_000) : null; host(o -> o.asked(req.getDeviceName(), shown, req.getId())); }
        JSONObject o = new JSONObject().put("id", req.getId()).put("expiresIn", 120);
        if (types) o.put("kind", hex ? "hex" : "digits");
        return json(Response.Status.OK, o);
    }

    private volatile tech.kousozo.tahoetv.core.PairRequests.Request asking;
    private volatile boolean askingCode;

    /** The sheet for the phone that is waiting, or null when none is. */
    Sheets.PairApprove approval(Home h) {
        tech.kousozo.tahoetv.core.PairRequests.Request r = asking;
        return r == null || requests.pending(r.getId()) == null ? null : new Sheets.PairApprove(h, this, r.getId(), r.getDeviceName(), askingCode ? guard.current(150_000) : null);
    }

    /** The TV's own sockets, for a phone. [open]: go to this one. Main thread. */
    JSONObject inputs(String open) throws JSONException {
        List<CleanHome.Inputs.Input> l = CleanHome.Inputs.list(ctx);
        JSONArray a = new JSONArray();
        for (CleanHome.Inputs.Input in : l) {
            if (in.id.equals(open)) home(h -> CleanHome.Inputs.open(h, in.id));
            a.put(new JSONObject().put("id", in.id).put("name", in.title()).put("port", in.port).put("on", in.on()).put("kind", in.antenna ? "antenna" : tech.kousozo.tahoetv.core.HdmiPorts.kind(in.title())));
        }
        return new JSONObject().put("inputs", a);
    }

    private void host(Cb<Host> then) { Context o = screen.get(); if (o instanceof Host) ui.post(() -> then.accept((Host) o)); }
    private void home(Cb<Home> then) { Context o = screen.get(); if (o instanceof Home) { Home h = (Home) o; h.runOnUiThread(() -> then.accept(h)); } }

    /** POST /pair/code {id, code}: what was typed on the phone for that request. 403 = wrong, 410 = that code is no longer on the TV. */
    Response pairCode(IHTTPSession s) throws Exception {
        JSONObject o = CompanionHttp.small(s, 256);
        String ip = String.valueOf(s.getRemoteIpAddress());
        if (o == null) return CompanionHttp.badRequest();
        String id = o.optString("id"), code = o.optString("code").trim();
        tech.kousozo.tahoetv.core.PairRequests.Request req = requests.pending(id);
        if (req == null || !req.getIp().equals(ip)) return json(Response.Status.GONE, new JSONObject().put("error", "over"));
        tech.kousozo.tahoetv.core.TvRemote.Typed t = SystemRemote.get(ctx).type(id, code);
        boolean right = t == tech.kousozo.tahoetv.core.TvRemote.Typed.RIGHT, over = t == tech.kousozo.tahoetv.core.TvRemote.Typed.OVER;
        if (!right && (t == null || code.length() == 6)) { // ONCE's own code; a wrong one of the TV's counts here too
            tech.kousozo.tahoetv.core.PairGuard.Result r = guard.check(t == null ? code : null);
            right = r instanceof tech.kousozo.tahoetv.core.PairGuard.Result.Ok;
            over |= r instanceof tech.kousozo.tahoetv.core.PairGuard.Result.Locked;
        }
        if (over || right) { requests.close(id); home(h -> { if (h.sheet instanceof Sheets.PairApprove) h.closeSheet(); }); host(Host::answered); }
        if (!right) return json(over ? Response.Status.GONE : Response.Status.FORBIDDEN, new JSONObject().put("error", over ? "over" : "wrong"));
        String mine = token(s);
        tech.kousozo.tahoetv.core.DiagLog.add("pair", (mine == null ? "HP baru dipasangkan: " : "tombol di semua aplikasi dibuka oleh ") + req.getDeviceName());
        return json(Response.Status.OK, new JSONObject().put("token", mine != null ? mine : issueToken(req.getDeviceName(), ip)).put("id", deviceId()).put("name", tvName()).put("role", "owner"));
    }

    /** GET /pair/status?id=…: what the viewer decided (the token is delivered once). */
    Response pairStatus(IHTTPSession s) throws Exception {
        java.util.List<String> ids = s.getParameters().get("id");
        String id = ids == null || ids.isEmpty() ? "" : ids.get(0);
        tech.kousozo.tahoetv.core.PairRequests.Status st = requests.status(id, System.currentTimeMillis());
        JSONObject o = new JSONObject();
        if (st instanceof tech.kousozo.tahoetv.core.PairRequests.Status.Approved) {
            o.put("state", "approved").put("token", ((tech.kousozo.tahoetv.core.PairRequests.Status.Approved) st).getToken())
                    .put("id", deviceId()).put("name", tvName()).put("role", "owner");
        } else if (st == tech.kousozo.tahoetv.core.PairRequests.Status.Pending.INSTANCE) o.put("state", "pending");
        else if (st == tech.kousozo.tahoetv.core.PairRequests.Status.Denied.INSTANCE) o.put("state", "denied");
        else o.put("state", "expired");
        return json(Response.Status.OK, o);
    }

    /** The viewer pressed OK on the approval sheet. */
    void approvePair(String id) {
        tech.kousozo.tahoetv.core.PairRequests.Request req = requests.pending(id);
        if (req == null) return;
        requests.approve(id, issueToken(req.getDeviceName(), req.getIp()), System.currentTimeMillis());
        tech.kousozo.tahoetv.core.DiagLog.add("pair", "HP disetujui di layar: " + req.getDeviceName());
    }

    static final class TooLarge extends IOException {}

    /** A small request body as text: all of it (Content-Length bytes) or, past [max], TooLarge. No length = empty. */
    static String body(IHTTPSession s, int max) throws IOException {
        long declared;
        try { declared = Long.parseLong(s.getHeaders().getOrDefault("content-length", "0").trim()); } catch (NumberFormatException e) { declared = 0; }
        if (declared > max) throw new TooLarge();
        byte[] b = new byte[(int) Math.max(0, declared)]; int got = 0, n;
        InputStream in = s.getInputStream();
        while (got < b.length && (n = in.read(b, got, b.length - got)) > 0) got += n;
        return new String(b, 0, got, "UTF-8");
    }

    /** What the photo QR code on the TV opens: uploads only, for ten minutes (see PhotoTicket). */
    final tech.kousozo.tahoetv.core.PhotoTicket photoTicket = new tech.kousozo.tahoetv.core.PhotoTicket();
    /** The theme editor's key, an hour long: the sheet may close, so the viewer sees the Home change while they edit. */
    static final tech.kousozo.tahoetv.core.PhotoTicket themeTicket = tech.kousozo.tahoetv.core.PhotoTicket.forThemes();
    String themeUrl() { return "http://" + ip() + ":" + PORT + "/theme#t=" + themeTicket.current(); }
    /** What the "from an iPhone, iPad or Mac" screen gives out: the QR code's ticket, and a code that is exchanged for it (see SendSession). */
    final tech.kousozo.tahoetv.core.PhotoTicket sendTicket = new tech.kousozo.tahoetv.core.PhotoTicket();
    final tech.kousozo.tahoetv.core.PairGuard sendGuard = new tech.kousozo.tahoetv.core.PairGuard();
    String sendUrl() { return "http://" + ip() + ":" + PORT + "/send#t=" + sendTicket.issue(); }
    String photoUrl() { return "http://" + ip() + ":" + PORT + "/photo#t=" + photoTicket.issue(); }

    /** Reads and drops what the sender is still sending (a few MB, a few seconds): closing earlier resets the connection,
     *  and the phone would read "can't reach the TV" instead of the reason. */
    static void drain(IHTTPSession s) {
        try {
            long left = Math.min(DRAIN_MAX, Long.parseLong(s.getHeaders().getOrDefault("content-length", "0").trim())), until = android.os.SystemClock.elapsedRealtime() + 8000;
            InputStream in = s.getInputStream();
            byte[] b = new byte[16384]; int n;
            while (left > 0 && android.os.SystemClock.elapsedRealtime() < until && (n = in.read(b, 0, (int) Math.min(b.length, left))) > 0) left -= n;
        } catch (IOException | NumberFormatException ignored) {}
    }
    private static final long DRAIN_MAX = 16L * 1024 * 1024;

    private static Response refuse(Response.Status st, String code, String error) throws Exception {
        Response r = json(st, new JSONObject().put("code", code).put("error", error));
        r.closeConnection(true); // the body was not read to its end: this connection can't carry another request
        return r;
    }

    /** Raw body upload: /upload?kind=photo|wallpaper|avatar|adzan&name=file.jpg. Pictures are checked and re-encoded
     *  ([Pictures]) before anything on screen changes; a body that stops early is thrown away. */
    Response upload(IHTTPSession s) throws Exception {
        String kind = s.getParms().getOrDefault("kind", "photo");
        String dirName = kind.equals("wallpaper") ? "wallpapers" : kind.equals("adzan") ? "adzan" : "photos";
        boolean avatar = kind.equals("avatar"), picture = !kind.equals("adzan");
        String name = new File(s.getParms().getOrDefault("name", "upload")).getName().replaceAll("[^A-Za-z0-9._-]", "_");
        if (kind.equals("adzan")) name = name.toLowerCase(Locale.ROOT).contains("subuh") ? "adzan_subuh.mp3" : "adzan.mp3";
        if (avatar || kind.equals("wallpaper")) { // guest and kids Homes keep the theme's background and their own icon
            String prof = ctx.getSharedPreferences("home", android.content.Context.MODE_PRIVATE).getString("profile", "main");
            if ("guest".equals(prof) || Kids.PROFILE.equals(prof)) { drain(s); return refuse(Response.Status.FORBIDDEN, "profile", "profil anak dan tamu memakai latar tema"); }
        }
        long len = Long.parseLong(s.getHeaders().getOrDefault("content-length", "0"));
        if (len <= 0 || len > MAX_UPLOAD) return refuse(Response.Status.BAD_REQUEST, "size", "ukuran tidak valid");
        File dir = ctx.getExternalFilesDir(dirName);
        if (dir == null) throw new IOException("storage unavailable");
        if (dir.getUsableSpace() < len + 50L * 1024 * 1024) { drain(s); return refuse(Response.Status.BAD_REQUEST, "space", "ruang TV hampir penuh"); }
        File tmp = File.createTempFile("up_", ".part", ctx.getCacheDir());
        File out = avatar ? Avatar.file(ctx) : new File(dir, picture ? System.currentTimeMillis() + "_" + name.replaceAll("\\.[^.]*$", "") + ".jpg" : name);
        try {
            long left = len;
            try (OutputStream o = new FileOutputStream(tmp)) {
                InputStream in = s.getInputStream();
                byte[] buf = new byte[16384]; int n;
                while (left > 0 && (n = in.read(buf, 0, (int) Math.min(buf.length, left))) > 0) { o.write(buf, 0, n); left -= n; }
            } catch (java.net.SocketTimeoutException e) { left = Math.max(1, left); }
            if (left != 0) return refuse(Response.Status.BAD_REQUEST, "cut", "kiriman terputus");
            if (picture) { if (!Pictures.store(tmp, out, avatar)) return json(Response.Status.BAD_REQUEST, new JSONObject().put("code", "image").put("error", "gambar tidak bisa dibuka")); }
            else Pictures.move(tmp, out);
        } finally { tmp.delete(); }
        if (kind.equals("wallpaper")) Hero.choose(ctx, out);
        if (avatar) Avatar.received(ctx);
        ui.post(() -> l.onUploaded(kind));
        return json(Response.Status.OK, new JSONObject().put("saved", out.getName()));
    }

    @Override protected WebSocket openWebSocket(IHTTPSession s) {
        if (s.getUri().equals("/mirror")) { WebSocket m = MirrorSession.line(s, token(s)); return m != null ? m : new Socket(s, false); }
        if (s.getUri().equals("/send")) return SendSession.line(this, s);
        return new Socket(s, authed(s));
    }

    final class Socket extends WebSocket {
        final boolean ok;
        volatile long lastSeenMs = System.currentTimeMillis();
        volatile boolean points; // moves the cursor
        Socket(IHTTPSession s, boolean ok) { super(s); this.ok = ok; }

        private void sendAsync(String payload) {
            out.execute(() -> { try { send(payload); } catch (Exception ignored) {} });
        }

        @Override protected void onOpen() {
            if (!ok) { try { close(WebSocketFrame.CloseCode.PolicyViolation, "pair first", false); } catch (IOException ignored) {} return; }
            lastSeenMs = System.currentTimeMillis();
            sockets.add(this);
            SystemRemote.get(ctx).warm();
            sendAsync(welcomePayload());
            ui.post(() -> { String m = l.state().toString(); sendAsync(m); });
            long cutoff = System.currentTimeMillis() - 10 * 60_000L;
            synchronized (recentAlerts) {
                for (String a : recentAlerts) {
                    try {
                        if (new JSONObject(a).optLong("at", 0L) >= cutoff) sendAsync(a);
                    } catch (Exception ignored) {}
                }
            }
        }
        @Override protected void onClose(WebSocketFrame.CloseCode c, String r, boolean byRemote) { gone(); }
        @Override protected void onPong(WebSocketFrame f) { lastSeenMs = System.currentTimeMillis(); }
        @Override protected void onException(IOException e) { gone(); }
        private void gone() { sockets.remove(this); if (points) { points = false; point(new Protocol.Pointer(0, 0, 0, "bye", 0)); } } // lost in the middle of a drag: let go

        @Override protected void onMessage(WebSocketFrame f) {
            if (!ok) return;
            lastSeenMs = System.currentTimeMillis();
            if (!process(f.getTextPayload(), this::sendAsync, this)) {
                try { close(WebSocketFrame.CloseCode.PolicyViolation, "please update", false); } catch (Exception ignored) {}
            }
        }
    }

    private String welcomePayload() {
        Protocol.Welcome w = new Protocol.Welcome(
                Protocol.VERSION, deviceId(), "ONCE", appVersion(),
                Arrays.asList("hls", "dash", "ac3", "hevc", "input2", "picture"));
        return Protocol.encode(w, "s-" + serverSeq.incrementAndGet(), System.currentTimeMillis(), deviceId(), false).toString();
    }

    private void point(Protocol.Pointer p) { Keys k = Keys.inst; if (k == null || k.pointer == null) return; k.pointer.onText = typing; k.pointer.on(p); }
    /** For the phone that points: a text field got the focus, or 0, none has it any more. */
    private final Cb<Integer> typing = field -> {
        String m = "{\"t\":\"typing\",\"field\":" + field + "}";
        out.execute(() -> { synchronized (sockets) { for (Socket s : sockets) if (s.points) try { s.send(m); } catch (Exception ignored) {} } });
    };

    /** One message from a paired controller, from a [local] socket or (null) the tunnel. Answers go through [reply];
     *  false means the sender speaks a protocol we can't (a socket then closes). */
    boolean process(String text, Cb<String> reply, Socket local) {
            Protocol.Decoded dec = Protocol.decode(text);
            if (dec == null) {
                reply.accept(Protocol.error("", "bad_json", "unrecognized message", "s-" + serverSeq.incrementAndGet()).toString());
                return true;
            }
            Protocol.Envelope env = dec.getEnvelope();
            String msgId = env.getId();
            if (!Protocol.isVersionSupported(env.getV())) {
                reply.accept(Protocol.error(msgId, "unsupported_version", "please update", "s-" + serverSeq.incrementAndGet()).toString());
                return false;
            }
            Protocol.Message msg = dec.getMessage();
            if (msg instanceof Protocol.Hello) {
                Protocol.Hello hello = (Protocol.Hello) msg;
                if (!Protocol.isVersionSupported(hello.getProto())) {
                    reply.accept(Protocol.error(msgId, "unsupported_version", "please update", "s-" + serverSeq.incrementAndGet()).toString());
                    return false;
                }
                reply.accept(welcomePayload());
                if (!msgId.isEmpty()) reply.accept(Protocol.ack(msgId, 0L, "s-" + serverSeq.incrementAndGet()).toString());
                return true;
            }
            if (msg instanceof Protocol.Ping) {
                reply.accept(Protocol.encode(new Protocol.Pong(((Protocol.Ping) msg).getNonce()),
                        "s-" + serverSeq.incrementAndGet(), System.currentTimeMillis(), deviceId(), false).toString());
                return true;
            }
            if (msg instanceof Protocol.Pong || msg instanceof Protocol.Ack) return true;
            if (msg instanceof Protocol.Pointer) { // up to one a frame, so no answer
                if (local != null && !CompanionHttp.kids(this)) { local.points = true; point((Protocol.Pointer) msg); }
                return true;
            }
            Keys.used();
            if (msg instanceof Protocol.Unknown) {
                reply.accept(Protocol.error(msgId, "unknown_type", "unsupported type: " + ((Protocol.Unknown) msg).getRawType(),
                        "s-" + serverSeq.incrementAndGet()).toString());
                return true;
            }
            ui.post(() -> {
                if (msg instanceof Protocol.KeyAction) l.onKeyAction(((Protocol.KeyAction) msg).getKey(), ((Protocol.KeyAction) msg).getAction());
                else if (msg instanceof Protocol.Key) l.onKey(((Protocol.Key) msg).getKey());
                else if (msg instanceof Protocol.ViewerSync) Onboarding.fromPhone(ctx, ((Protocol.ViewerSync) msg).getJson());
                else if (msg instanceof Protocol.ViewerPatch) Onboarding.fromPhone(ctx, ((Protocol.ViewerPatch) msg).getPatch().toString());
                else if (msg instanceof Protocol.AccountLink) { Protocol.AccountLink al = (Protocol.AccountLink) msg; Acct.link(ctx, al.getUrl(), al.getToken(), al.getEmail()); }
                else if (msg instanceof Protocol.Launch) l.onLaunch(((Protocol.Launch) msg).getPkg());
                else if (msg instanceof Protocol.OpenUrl) l.onUrl(((Protocol.OpenUrl) msg).getUrl());
                else if (msg instanceof Protocol.Ask) l.onAsk(((Protocol.Ask) msg).getQuery());
                else if (msg instanceof Protocol.VolumeDelta) l.onVolume(((Protocol.VolumeDelta) msg).getDelta());
                else if (msg instanceof Protocol.VolumeSet) l.onVolumeSet(((Protocol.VolumeSet) msg).getPercent());
                else if (msg instanceof Protocol.TextInput) l.onText(((Protocol.TextInput) msg).getText());
                else if (msg == Protocol.Power.INSTANCE) l.onPower();
                else if (msg instanceof Protocol.Sleep) l.onSleep(((Protocol.Sleep) msg).getMinutes());
                else if (msg instanceof Protocol.PhoneNotification) {
                    Protocol.PhoneNotification n = (Protocol.PhoneNotification) msg;
                    l.onPhoneNotification(n.getApp(), n.getTitle(), n.getText());
                } else if (msg instanceof Protocol.PhoneMedia) {
                    Protocol.PhoneMedia pm = (Protocol.PhoneMedia) msg;
                    l.onPhoneMedia(pm.getStopped() ? null : pm.getRaw());
                } else if (msg instanceof Protocol.SessionLoad) {
                    Protocol.SessionLoad sl = (Protocol.SessionLoad) msg;
                    l.onSessionLoad(sl.getChannelId(), sl.getUrl());
                } else if (msg instanceof Protocol.SessionControl) {
                    l.onSessionControl(((Protocol.SessionControl) msg).getAction());
                }
                if (!msgId.isEmpty()) {
                    long rev = l.state().optLong("rev", 0L);
                    reply.accept(Protocol.ack(msgId, rev, "s-" + serverSeq.incrementAndGet()).toString());
                }
            });
            return true;
    }

    // ------------------------------------------------------------------ tunnel (controllers outside the local network)

    private final java.util.Map<String, tech.kousozo.tahoetv.core.TunnelClient> tunnels = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether paired controllers may also reach this TV through the encrypted relay (default on; the relay sees only opaque frames). */
    boolean tunnelOn() { return prefs.getBoolean("tunnel_on", true); }
    void setTunnelOn(boolean on) { prefs.edit().putBoolean("tunnel_on", on).apply(); syncTunnels(); }

    /** One relay connection per paired token; follows pairing and unpairing. */
    synchronized void syncTunnels() {
        Set<String> want = tunnelOn() ? tokens() : new HashSet<>();
        for (String t : new ArrayList<>(tunnels.keySet())) if (!want.contains(t)) { tech.kousozo.tahoetv.core.TunnelClient c = tunnels.remove(t); if (c != null) c.close(); }
        for (String t : want) {
            if (tunnels.containsKey(t) || tunnels.size() >= 8) continue;
            final tech.kousozo.tahoetv.core.TunnelClient[] self = new tech.kousozo.tahoetv.core.TunnelClient[1];
            self[0] = new tech.kousozo.tahoetv.core.TunnelClient(tech.kousozo.tahoetv.core.ControlPlane.INSTANCE.getBaseUrl(), t, "tv",
                    frame -> { process(frame, plain -> self[0].send(plain), null); return kotlin.Unit.INSTANCE; },
                    () -> { // a controller arrived: introduce ourselves and report the current state
                        self[0].send(welcomePayload());
                        ui.post(() -> { String m = l.state().toString(); self[0].send(m); });
                        return kotlin.Unit.INSTANCE;
                    },
                    online -> kotlin.Unit.INSTANCE);
            tunnels.put(t, self[0]);
            self[0].open();
        }
    }
}
