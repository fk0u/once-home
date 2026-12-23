package tv.clean.home;

import fi.iki.elonen.NanoHTTPD;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.MyTheme;

/** The theme editor's side on the TV (assets/web/theme.html). The page sends CSS, the TV reads it and answers with what it
 *  understood, so the preview in the browser is always what the TV will draw. */
final class ThemeHttp {
    private ThemeHttp() {}
    /** Header with the QR code's key; a header, so no other web page can send it for the visitor. */
    private static final String TICKET = "x-once-theme";

    static NanoHTTPD.Response serve(Companion c, NanoHTTPD.IHTTPSession s) throws Exception {
        boolean ok = c.authed(s) || Companion.themeTicket.valid(s.getHeaders().get(TICKET));
        String uri = s.getUri(), lang = lang(s);
        if (uri.equals("/theme/info")) return info(c, ok, lang);
        if (!ok) { Companion.drain(s); return say(NanoHTTPD.Response.Status.UNAUTHORIZED, "expired", lang); }
        if (uri.equals("/theme/link") && c.authed(s)) return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("url", c.themeUrl())); // the phone app opens the editor in its browser
        if (s.getMethod() != NanoHTTPD.Method.POST) return CompanionHttp.badRequest();
        JSONObject o;
        try { o = CompanionHttp.small(s, 4 * MyTheme.MAX_CSS); } catch (Companion.TooLarge e) { return CompanionHttp.tooLargeResponse(); }
        if (o == null) return CompanionHttp.badRequest();
        String css = o.optString("css");
        if (uri.equals("/theme/check")) return Companion.json(NanoHTTPD.Response.Status.OK, model(css, lang));
        String prof = c.ctx.getSharedPreferences("home", android.content.Context.MODE_PRIVATE).getString("profile", "main");
        if ("guest".equals(prof) || Kids.PROFILE.equals(prof)) return say(NanoHTTPD.Response.Status.FORBIDDEN, "err_profile", lang);
        switch (uri) {
            case "/theme/save":
                if (css.trim().isEmpty() || css.length() > MyTheme.MAX_CSS) return CompanionHttp.badRequest();
                if (Skin.name(css).isEmpty()) return say(NanoHTTPD.Response.Status.BAD_REQUEST, "err_name", lang);
                if (!Skin.save(c.ctx, css)) return say(NanoHTTPD.Response.Status.CONFLICT, "err_full", lang);
                break;
            case "/theme/use":
                if (css.trim().isEmpty() || css.length() > MyTheme.MAX_CSS) return CompanionHttp.badRequest();
                c.ui.post(() -> c.l.onTheme(css));
                break;
            case "/theme/off": c.ui.post(() -> c.l.onTheme("")); break;
            case "/theme/delete": Skin.delete(c.ctx, o.optString("name")); break;
            default: return CompanionHttp.badRequest();
        }
        return Companion.json(NanoHTTPD.Response.Status.OK, new JSONObject().put("ok", true).put("saved", list(Skin.saved(c.ctx))));
    }

    private static String lang(NanoHTTPD.IHTTPSession s) {
        List<String> q = s.getParameters().get("lang");
        String l = q == null || q.isEmpty() ? "en" : q.get(0);
        return tech.kousozo.tahoetv.core.Region.INSTANCE.getLANGUAGES().contains(l) ? l : "en";
    }

    private static NanoHTTPD.Response say(NanoHTTPD.Response.Status st, String word, String lang) throws Exception {
        return Companion.json(st, new JSONObject().put("code", word).put("error", I18n.get(lang, "theme." + word)));
    }

    private static final String[] WORDS = {"title", "offline", "web_sub", "expired", "tab_templates", "tab_design", "tab_css", "saved", "templates", "name", "layout", "layout_dock", "layout_flow", "layout_clean",
            "accent", "focus", "button", "text", "background", "angle", "lights", "lights_hint", "light", "add_light", "size", "surface", "glass", "live", "corners", "corners_btn", "zoom", "font", "font_auto", "show",
            "p_greeting", "p_hero", "p_channels", "p_clock", "p_widgets", "use", "using", "used", "save", "was_saved", "download", "open", "off", "delete", "css_hint", "css_ok", "strength", "remove", "undo", "surprise"};

    private static NanoHTTPD.Response info(Companion c, boolean ok, String lang) throws Exception {
        JSONObject words = new JSONObject();
        for (String k : WORDS) words.put(k, I18n.get(lang, "theme." + k));
        words.put("play", I18n.get(lang, "home.watch"));
        for (String f : MyTheme.Companion.getFONTS()) words.put("font_" + f, I18n.get(lang, "tv.font_" + f));
        JSONObject o = new JSONObject().put("ok", ok).put("lang", lang).put("rtl", I18n.isRtl(lang)).put("words", words);
        if (!ok) return Companion.json(NanoHTTPD.Response.Status.OK, o);
        JSONArray t = new JSONArray();
        for (MyTheme m : MyTheme.getTEMPLATES()) t.put(m.css());
        String on = Cfg.p(c.ctx).getString("my_theme", "");
        return Companion.json(NanoHTTPD.Response.Status.OK, o.put("tv", c.tvName()).put("templates", t).put("saved", list(Skin.saved(c.ctx))).put("on", on).put("max", Skin.MAX));
    }

    private static JSONArray list(List<String> css) throws Exception { JSONArray a = new JSONArray(); for (String x : css) a.put(x); return a; }

    /** What the TV made of [css]: the numbers it will draw with, and what it could not use. */
    static JSONObject model(String css, String lang) throws Exception {
        MyTheme.Result r = MyTheme.parse(css); MyTheme t = r.getTheme();
        JSONArray base = new JSONArray(), glows = new JSONArray(), hidden = new JSONArray(), notes = new JSONArray();
        for (int b : t.getBase()) base.put(MyTheme.hex(b));
        for (MyTheme.Glow g : t.getGlows()) glows.put(new JSONObject().put("x", g.getX()).put("y", g.getY()).put("r", g.getR()).put("c", MyTheme.hex(g.getColor() | 0xFF000000)).put("a", (g.getColor() >>> 24) / 255.0));
        for (String h : t.getHidden()) hidden.put(h);
        for (MyTheme.Note n : r.getNotes()) notes.put(new JSONObject().put("line", n.getLine()).put("text", String.format(I18n.get(lang, n.getKey()), n.getArg())));
        String layout = "dock";
        for (java.util.Map.Entry<String, String> e : MyTheme.Companion.getLAYOUTS().entrySet()) if (e.getValue().equals(t.getLayout())) layout = e.getKey();
        return new JSONObject().put("name", t.getName()).put("layout", layout).put("accent", MyTheme.hex(t.getAccent())).put("accentText", MyTheme.hex(t.getOnAccent()))
                .put("focus", MyTheme.hex(t.getFocus())).put("scale", Math.round(t.getFocusScale() * 100) / 100.0).put("base", base).put("angle", Math.round(t.getAngle())).put("glows", glows)
                .put("surface", MyTheme.hex(t.getSurface())).put("glass", t.getGlass()).put("radius", t.getRadius()).put("btnRadius", t.getButtonRadius())
                .put("btn", MyTheme.hex(t.getButtonFill())).put("btnText", MyTheme.hex(t.getButtonInk())).put("text", MyTheme.hex(t.getText())).put("live", MyTheme.hex(t.getLive()))
                .put("font", t.getFont()).put("hidden", hidden).put("notes", notes);
    }
}
