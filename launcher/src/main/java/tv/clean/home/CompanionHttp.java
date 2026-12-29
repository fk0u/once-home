package tv.clean.home;

import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoWSD;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.Protocol;

/** Modular HTTP REST route handler extracted from [Companion] to reduce god-class coupling (#95). */
final class CompanionHttp {
    private CompanionHttp() {}

    static NanoHTTPD.Response serve(Companion c, NanoHTTPD.IHTTPSession s) {
        String uri = s.getUri();
        try {
            if (uri.equals("/") || uri.equals("/index.html")) return c.asset("web/index.html", "text/html; charset=utf-8");
            if (uri.equals("/setup") || uri.equals("/setup.html")) return c.asset("web/setup.html", "text/html; charset=utf-8");
            if (uri.equals("/photo")) return c.asset("web/photo.html", "text/html; charset=utf-8");
            if (uri.equals("/photo/info")) return photoInfo(c, s);
            if (uri.equals("/send")) return c.asset("web/send.html", "text/html; charset=utf-8");
            if (uri.equals("/send/info")) return sendInfo(c, s);
            if (uri.equals("/send/code") && s.getMethod() == NanoHTTPD.Method.POST) return sendCode(c, s);
            if (uri.equals("/theme")) return c.asset("web/theme.html", "text/html; charset=utf-8");
            if (uri.equals("/font/quicksand.ttf")) return c.asset("Quicksand.ttf", "font/ttf");
            if (uri.equals("/font/outfit.ttf")) return c.asset("Outfit.ttf", "font/ttf");
            if (uri.startsWith("/theme/")) return ThemeHttp.serve(c, s);
            if (uri.equals("/upload") && s.getMethod() == NanoHTTPD.Method.POST && s.getHeaders().containsKey(TICKET)) return photoUpload(c, s);
            if (uri.equals("/manifest.webmanifest")) return c.asset("web/manifest.webmanifest", "application/manifest+json");
            if (uri.equals("/pair") && s.getMethod() == NanoHTTPD.Method.POST) return c.pair(s);
            if (uri.equals("/pair/request") && s.getMethod() == NanoHTTPD.Method.POST) return c.pairRequest(s);
            if (uri.equals("/pair/code") && s.getMethod() == NanoHTTPD.Method.POST) return c.pairCode(s);
            if (uri.equals("/pair/status") && s.getMethod() == NanoHTTPD.Method.GET) return c.pairStatus(s);
            if (uri.equals("/info")) {
                return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject()
                        .put("app", "tahoe")
                        .put("model", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
                        .put("version", c.appVersion())
                        .put("id", c.deviceId())
                        .put("proto", Protocol.VERSION)
                        .put("roles", "receiver"));
            }
            if (!c.authed(s) && uri.equals("/upload")) Companion.drain(s);
            if (!c.authed(s)) return Companion.json(NanoHTTPD.Response.Status.UNAUTHORIZED, new JSONObject().put("error", "pair first"));
            if (uri.equals("/settings")) return handleSettings(c, s);
            if (uri.equals("/viewer") && s.getMethod() == NanoHTTPD.Method.POST) return handleViewer(c, s);
            if (uri.equals("/kids/report") && s.getMethod() == NanoHTTPD.Method.GET) return Companion.json(NanoHTTPD.Response.Status.OK, Kids.reportJson(c.ctx));
            if (uri.equals("/apps")) return handleApps(c);
            if (uri.equals("/upload") && s.getMethod() == NanoHTTPD.Method.POST) return c.upload(s);
            if (uri.equals("/show") && s.getMethod() == NanoHTTPD.Method.POST) return handleShow(c, s);
            if (uri.equals("/mirror") && s.getMethod() == NanoHTTPD.Method.POST) return kids(c) ? kidsOn() : MirrorSession.ask(c, s, c.token(s));
            if (uri.equals("/open") && s.getMethod() == NanoHTTPD.Method.POST) return handleOpen(c, s);
            if (uri.equals("/show/link") && s.getMethod() == NanoHTTPD.Method.POST) {
                JSONObject o;
                try { o = small(s, 8192); } catch (Companion.TooLarge e) { return tooLargeResponse(); }
                if (o == null) return badRequest();
                if (kids(c)) return kidsOn();
                JSONObject how = ask(c, () -> new JSONObject().put("how", CastIn.link(c, o.optString("url"), "link_" + System.nanoTime())));
                return how == null ? busy() : Companion.json(how.optString("how").isEmpty() ? NanoHTTPD.Response.Status.CONFLICT : NanoHTTPD.Response.Status.OK, how);
            }
            if (uri.equals("/inputs")) { // what is plugged into the TV; POST {id} goes there
                if (kids(c)) return kidsOn();
                JSONObject o = s.getMethod() == NanoHTTPD.Method.POST ? small(s, 1024) : new JSONObject();
                if (o == null) return badRequest();
                JSONObject a = ask(c, () -> c.inputs(o.optString("id")));
                return a == null ? busy() : Companion.json(NanoHTTPD.Response.Status.OK, a);
            }
            if (uri.equals("/show")) return onUi(c, () -> { });
            if (uri.equals("/pad")) { // may the phone be a mouse or gamepad now? touch: ONCE's own cursor works, or would once allowed
                if (kids(c)) return kidsOn();
                SystemRemote sys = SystemRemote.get(c.ctx);
                JSONObject o = new JSONObject().put("ok", true).put("keys", sys.ready() || Keys.inst != null).put("code", sys.canAsk()); // in every app; a code would open them
                if (android.os.Build.VERSION.SDK_INT >= 24) o.put("touch", Keys.inst != null);
                return Companion.json(NanoHTTPD.Response.Status.OK, o);
            }
            if (uri.equals("/show/control") && s.getMethod() == NanoHTTPD.Method.POST) {
                JSONObject o;
                try { o = small(s, 1024); } catch (Companion.TooLarge e) { return tooLargeResponse(); }
                if (o == null || !java.util.Arrays.asList("toggle", "next", "prev", "seek", "stop").contains(o.optString("a"))) return badRequest();
                return onUi(c, () -> ShowActivity.control(o.optString("a"), o.optLong("pos")));
            }
            if (uri.equals("/log")) {
                NanoHTTPD.Response r = NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/plain; charset=utf-8", Diag.report(c.ctx));
                r.addHeader("Cache-Control", "no-store");
                return r;
            }
            if (uri.equals("/kids_pin") && s.getMethod() == NanoHTTPD.Method.POST) return handleKidsPin(c, s);
            if (uri.equals("/devices") && s.getMethod() == NanoHTTPD.Method.GET) return handleDevices(c);
            if (uri.equals("/devices/revoke") && s.getMethod() == NanoHTTPD.Method.POST) return handleRevokeDevice(c, s);
        } catch (Exception e) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.INTERNAL_ERROR, "text/plain", String.valueOf(e.getMessage()));
        }
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, "text/plain", "not found");
    }

    /** Header with the photo QR's ticket; a header, so no other web page can send it for the visitor. */
    private static final String TICKET = "x-once-photo";

    /** The photo page's words in the visitor's language, and whether its ticket (or the paired session) still works. */
    private static NanoHTTPD.Response photoInfo(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        String lang = lang(s);
        JSONObject words = new JSONObject();
        for (String k : PHOTO_WORDS) words.put(k, tech.kousozo.tahoetv.core.I18n.get(lang, "photo." + k));
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject()
                .put("ok", c.authed(s) || c.photoTicket.valid(s.getHeaders().get(TICKET)))
                .put("tv", c.tvName())
                .put("classic", Cfg.plain(c.ctx))
                .put("rtl", tech.kousozo.tahoetv.core.I18n.isRtl(lang)).put("lang", lang)
                .put("words", words));
    }

    /** The language a page asks for, if ONCE speaks it. */
    private static String lang(NanoHTTPD.IHTTPSession s) {
        java.util.List<String> q = s.getParameters().get("lang");
        String l = q == null || q.isEmpty() ? "" : q.get(0);
        return tech.kousozo.tahoetv.core.Region.INSTANCE.getLANGUAGES().contains(l) ? l : "en";
    }

    /** The /send page's words, and whether it may come in without the code on the TV. */
    private static NanoHTTPD.Response sendInfo(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        String lang = lang(s);
        JSONObject words = new JSONObject();
        for (String k : SEND_WORDS) words.put(k, tech.kousozo.tahoetv.core.I18n.get(lang, k));
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject()
                .put("ok", c.authed(s) || c.sendTicket.valid(s.getHeaders().get("x-once-send")) || SendSession.known(s.getHeaders().get("x-once-key")))
                .put("tv", c.tvName()).put("rtl", tech.kousozo.tahoetv.core.I18n.isRtl(lang)).put("lang", lang).put("words", words));
    }

    private static final String[] SEND_WORDS = {"send.title", "send.sub", "send.drop", "send.code", "send.code_go", "send.code_bad", "send.code_many", "send.expired", "send.keep", "send.closed",
            "send.lost", "show.pick", "show.more", "show.now", "show.starting", "show.prev", "show.next", "show.play", "show.pause", "show.stop", "show.count", "show.seek",
            "show.ended", "send.link", "send.link_go", "send.link_app", "send.link_bad", "show.err_format", "show.err_reach", "show.err_kids", "show.err_open", "mirror.hidden", "photo.err_failed"};

    /** POST /send/code {code}: the short code on the TV for the ticket in its QR code. */
    private static NanoHTTPD.Response sendCode(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        JSONObject o;
        try { o = small(s, 256); } catch (Companion.TooLarge e) { return tooLargeResponse(); }
        if (o == null || !tech.kousozo.tahoetv.core.PairRequests.isLocal(String.valueOf(s.getRemoteIpAddress()))) return badRequest();
        String t = c.sendTicket.shown();
        if (t == null) return Companion.json(NanoHTTPD.Response.Status.UNAUTHORIZED, new JSONObject().put("error", "expired")); // the TV shows no code now
        tech.kousozo.tahoetv.core.PairGuard.Result r = c.sendGuard.check(o.optString("code"));
        if (r instanceof tech.kousozo.tahoetv.core.PairGuard.Result.Locked) return Companion.json(NanoHTTPD.Response.Status.TOO_MANY_REQUESTS, new JSONObject().put("error", "locked"));
        if (!(r instanceof tech.kousozo.tahoetv.core.PairGuard.Result.Ok)) return Companion.json(NanoHTTPD.Response.Status.FORBIDDEN, new JSONObject().put("error", "wrong"));
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("ticket", t));
    }

    private static final String[] PHOTO_WORDS = {"title", "sub", "avatar", "avatar_sub", "wall", "wall_sub", "pick", "send", "sending", "done", "again",
            "zoom", "crop_hint", "expired", "err_failed", "err_profile", "err_space", "err_open", "classic"};

    private static NanoHTTPD.Response photoUpload(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        String t = s.getHeaders().get(TICKET);
        String kind = s.getParms().getOrDefault("kind", "");
        if (!kind.equals("avatar") && !kind.equals("wallpaper") || !c.photoTicket.use(t)) {
            Companion.drain(s);
            NanoHTTPD.Response r = Companion.json(NanoHTTPD.Response.Status.UNAUTHORIZED, new JSONObject().put("code", "expired").put("error", "kode foto sudah tidak berlaku"));
            r.closeConnection(true);
            return r;
        }
        NanoHTTPD.Response r = null;
        try { r = c.upload(s); return r; }
        finally { if (r == null || r.getStatus() != NanoHTTPD.Response.Status.OK) c.photoTicket.giveBack(t); }
    }

    static NanoHTTPD.Response tooLargeResponse() throws Exception {
        NanoHTTPD.Response r = Companion.json(NanoHTTPD.Response.Status.BAD_REQUEST, new JSONObject().put("error", "permintaan terlalu besar"));
        r.closeConnection(true);
        return r;
    }

    private static NanoHTTPD.Response handleSettings(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        if (s.getMethod() == NanoHTTPD.Method.GET) {
            JSONObject[] out = new JSONObject[1];
            CountDownLatch done = new CountDownLatch(1);
            c.ui.post(() -> { out[0] = c.l.settings(); done.countDown(); });
            if (!done.await(2, TimeUnit.SECONDS) || out[0] == null) {
                return Companion.json(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE, new JSONObject().put("error", "TV busy"));
            }
            return Companion.json(NanoHTTPD.Response.Status.OK, out[0]);
        }
        if (s.getMethod() != NanoHTTPD.Method.POST) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.METHOD_NOT_ALLOWED, "text/plain", "method not allowed");
        }
        String raw;
        try { raw = Companion.body(s, 16384); } catch (Companion.TooLarge e) { return tooLargeResponse(); }
        JSONObject patch;
        try { patch = raw.isEmpty() ? new JSONObject() : new JSONObject(raw); }
        catch (Exception e) { return Companion.json(NanoHTTPD.Response.Status.BAD_REQUEST, new JSONObject().put("error", "format JSON tidak valid")); }
        JSONObject[] out = new JSONObject[1];
        CountDownLatch done = new CountDownLatch(1);
        c.ui.post(() -> { out[0] = c.l.applySettings(patch); done.countDown(); });
        if (!done.await(3, TimeUnit.SECONDS) || out[0] == null) {
            return Companion.json(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE, new JSONObject().put("error", "TV busy"));
        }
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("ok", true).put("settings", out[0]));
    }

    /** The body as JSON, null when it is not. */
    static JSONObject small(NanoHTTPD.IHTTPSession s, int max) throws IOException {
        try { return new JSONObject(Companion.body(s, max)); } catch (org.json.JSONException e) { return null; }
    }

    static NanoHTTPD.Response badRequest() throws Exception {
        return Companion.json(NanoHTTPD.Response.Status.BAD_REQUEST, new JSONObject().put("error", "permintaan tidak valid"));
    }

    /** An answer that only the main thread knows; null when it has no time or can't say. */
    private static JSONObject ask(Companion c, java.util.concurrent.Callable<JSONObject> what) throws InterruptedException {
        JSONObject[] out = new JSONObject[1];
        CountDownLatch done = new CountDownLatch(1);
        c.ui.post(() -> { try { out[0] = what.call(); } catch (Exception e) { DiagLog.add("http", e.getClass().getSimpleName()); } finally { done.countDown(); } });
        return done.await(3, TimeUnit.SECONDS) ? out[0] : null;
    }

    private static NanoHTTPD.Response busy() throws org.json.JSONException { return Companion.json(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE, new JSONObject().put("error", "TV busy")); }

    /** Runs [what] on the main thread and answers with what the TV is showing after it. */
    private static NanoHTTPD.Response onUi(Companion c, Runnable what) throws Exception {
        JSONObject[] out = new JSONObject[1];
        CountDownLatch done = new CountDownLatch(1);
        c.ui.post(() -> { try { what.run(); out[0] = ShowActivity.state(); } finally { done.countDown(); } });
        if (!done.await(3, TimeUnit.SECONDS) || out[0] == null) return Companion.json(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE, new JSONObject().put("error", "TV busy"));
        return Companion.json(NanoHTTPD.Response.Status.OK, out[0]);
    }

    /** POST /show {port, key, index, videos:[bool]}: show the files this phone offers (see TvShow and ShareServer in core). */
    private static NanoHTTPD.Response handleShow(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        JSONObject o;
        try { o = small(s, 8192); } catch (Companion.TooLarge e) { return tooLargeResponse(); }
        if (o == null) return badRequest();
        JSONArray v = o.optJSONArray("videos");
        String key = o.optString("key"), base = tech.kousozo.tahoetv.core.TvShow.base(String.valueOf(s.getRemoteIpAddress()), o.optInt("port"), key);
        if (base == null || v == null || v.length() == 0 || v.length() > tech.kousozo.tahoetv.core.TvShow.MAX) return badRequest();
        if (kids(c)) return kidsOn();
        boolean[] videos = new boolean[v.length()];
        for (int i = 0; i < videos.length; i++) videos[i] = v.optBoolean(i);
        DiagLog.add("show", videos.length + " berkas dari HP");
        return onUi(c, () -> c.ctx.startActivity(ShowActivity.intent(c.ctx, base, key, videos, o.optInt("index"))));
    }

    static boolean kids(Companion c) { return Kids.PROFILE.equals(c.ctx.getSharedPreferences("home", android.content.Context.MODE_PRIVATE).getString("profile", "main")); }

    private static NanoHTTPD.Response kidsOn() throws org.json.JSONException {
        return Companion.json(NanoHTTPD.Response.Status.FORBIDDEN, new JSONObject().put("code", "kids").put("error", "profil Anak sedang aktif"));
    }

    /** POST /open {id, name, url} or {youtube}: see TvOpen in core. 409 when the app for it isn't on this TV. */
    private static NanoHTTPD.Response handleOpen(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        JSONObject o;
        try { o = small(s, 4096); } catch (Companion.TooLarge e) { return tooLargeResponse(); }
        if (o == null || o.optString("youtube").trim().isEmpty() && o.optString("name").trim().isEmpty()) return badRequest();
        Boolean[] ok = new Boolean[1]; boolean[] kids = new boolean[1];
        CountDownLatch done = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean taken = new java.util.concurrent.atomic.AtomicBoolean(); // by the main thread, or by the time-out: a request answered "busy" must not open anything later
        c.ui.post(() -> {
            if (!taken.compareAndSet(false, true)) return;
            try { kids[0] = kids(c); if (!kids[0]) ok[0] = c.l.onOpen(o); } finally { done.countDown(); } // the profile as it is now, not when the request came
        });
        if (!done.await(3, TimeUnit.SECONDS) && (taken.compareAndSet(false, true) || !done.await(3, TimeUnit.SECONDS)) || ok[0] == null && !kids[0])
            return Companion.json(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE, new JSONObject().put("error", "TV busy"));
        if (kids[0]) return kidsOn();
        return Companion.json(ok[0] ? NanoHTTPD.Response.Status.OK : NanoHTTPD.Response.Status.CONFLICT, new JSONObject().put("ok", ok[0]));
    }

    private static NanoHTTPD.Response handleViewer(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        String raw;
        try { raw = Companion.body(s, 16384); } catch (Companion.TooLarge e) { return tooLargeResponse(); }
        if (raw.isEmpty()) return Companion.json(NanoHTTPD.Response.Status.BAD_REQUEST, new JSONObject().put("error", "data kosong"));
        CountDownLatch done = new CountDownLatch(1);
        c.ui.post(() -> { Onboarding.fromPhone(c.ctx, raw); done.countDown(); });
        done.await(2, TimeUnit.SECONDS);
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("ok", true));
    }

    private static NanoHTTPD.Response handleApps(Companion c) throws Exception {
        JSONArray[] out = new JSONArray[1];
        CountDownLatch done = new CountDownLatch(1);
        c.ui.post(() -> { out[0] = c.l.apps(); done.countDown(); });
        if (!done.await(2, TimeUnit.SECONDS) || out[0] == null) {
            return Companion.json(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE, new JSONObject().put("error", "TV busy"));
        }
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("apps", out[0]));
    }

    private static NanoHTTPD.Response handleKidsPin(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        String pin;
        try { pin = new JSONObject(Companion.body(s, 1024)).optString("pin"); }
        catch (Companion.TooLarge e) { return tooLargeResponse(); }
        catch (Exception e) { pin = ""; }
        if (!pin.matches("\\d{4}")) return Companion.json(NanoHTTPD.Response.Status.BAD_REQUEST, new JSONObject().put("error", "PIN harus 4 angka"));
        Kids.setPin(c.ctx, pin);
        DiagLog.add("kids", "PIN Anak diatur ulang dari HP");
        c.ui.post(c.l::onKidsPin);
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("ok", true));
    }

    private static NanoHTTPD.Response handleDevices(Companion c) throws Exception {
        JSONArray list = new JSONArray();
        JSONObject meta = c.tokenMeta();
        for (String tk : c.tokens()) {
            JSONObject m = meta.optJSONObject(tk);
            list.put(new JSONObject()
                    .put("prefix", tk.substring(0, Math.min(6, tk.length())))
                    .put("name", m != null ? m.optString("name", "HP") : "HP")
                    .put("role", m != null ? m.optString("role", "owner") : "owner")
                    .put("ip", m != null ? m.optString("ip", "") : "")
                    .put("pairedAt", m != null ? m.optLong("pairedAt", 0L) : 0L));
        }
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("devices", list));
    }

    private static NanoHTTPD.Response handleRevokeDevice(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        String prefix;
        try { prefix = new JSONObject(Companion.body(s, 1024)).optString("prefix", "").trim(); }
        catch (Companion.TooLarge e) { return tooLargeResponse(); }
        catch (Exception e) { prefix = ""; }
        if (prefix.isEmpty()) return Companion.json(NanoHTTPD.Response.Status.BAD_REQUEST, new JSONObject().put("error", "prefix wajib"));
        String target = null;
        for (String tk : c.tokens()) {
            if (tk.startsWith(prefix)) { target = tk; break; }
        }
        if (target != null) c.revoke(target);
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("ok", target != null));
    }
}
