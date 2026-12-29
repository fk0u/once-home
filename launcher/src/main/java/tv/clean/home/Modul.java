package tv.clean.home;

import android.content.Context;
import android.content.Intent;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import tech.kousozo.tahoetv.core.*;

/** What each module shows and opens. The board, the widgets beside Home and the phone all use the list kept here. */
final class Modul {
    private Modul() {}

    /** One card: a small heading, one large line, and the lines under it. */
    static final class Card { int icon; String head = "", big = "", sub = ""; final List<String> lines = new ArrayList<>(); Runnable open;
        boolean none() { return big.isEmpty() && lines.isEmpty(); } }

    static int icon(String type) {
        switch (type) {
            case "weather": return R.drawable.ic_cloud_sun; case "calendar": return R.drawable.ic_calendar; case "prayer": return R.drawable.ic_moon_star;
            case "media": return R.drawable.ic_music; case "football": return R.drawable.ic_ball; case "rates": return R.drawable.ic_trending;
            case "onnow": return R.drawable.ic_tv; case "sources": return R.drawable.clean_ic_input; case "countdown": return R.drawable.ic_clock; case "note": return R.drawable.ic_note; default: return R.drawable.ic_globe;
        }
    }

    // ------------------------------------------------------------------ the list

    /** Everything on the board. Before it was ever changed: the old widget switches. */
    static List<Modules.Item> all(Context c) {
        String s = Cfg.p(c).getString("modules", null);
        List<Modules.Item> l = Modules.parse(s);
        if (s != null) return l;
        List<Modules.Item> out = new ArrayList<>();
        for (Modules.Item i : l) if (Cfg.p(c).getBoolean("w_" + i.getType(), true)) out.add(i);
        if (CleanHome.Inputs.any(c)) out.add(CleanHome.Inputs.live(c).isEmpty() ? out.size() : 0, new Modules.Item("sources", "", "", "sources")); // a TV with sockets, not a stick
        return out;
    }

    /** What the person in front of the TV sees: a child no news or notes, a guest not the family's notes. */
    static List<Modules.Item> shown(Home h) {
        List<Modules.Item> out = new ArrayList<>();
        for (Modules.Item i : all(h)) if (!hidden(h, i.getType())) out.add(i);
        return out;
    }

    private static boolean hidden(Home h, String type) {
        if ("rates".equals(type) && !Region.HOME.equals(Tonton.country(h))) return true; // they are to the rupiah
        if (h.kids()) return !("weather".equals(type) || "calendar".equals(type) || "prayer".equals(type) || "countdown".equals(type));
        return h.guest() && ("note".equals(type) || "countdown".equals(type));
    }

    static List<String> addable(Home h) { List<String> out = new ArrayList<>(); for (String t : Modules.addable(all(h))) if (!hidden(h, t)) out.add(t); return out; }

    static void save(Home h, List<Modules.Item> l) {
        Cfg.p(h).edit().putString("modules", Modules.json(l).toString()).apply();
        h.themeReset(); // the widgets beside Home are the same list
    }

    // ------------------------------------------------------------------ what comes from the internet

    private static final class Feed { List<Modules.Story> stories; long at; boolean loading; }
    private static final Map<String, Feed> FEEDS = new HashMap<>();
    private static final long FRESH = 20 * 60_000L;

    /** The stories read last, or null; asks again when they are old. */
    static List<Modules.Story> stories(Home h, String url) {
        Feed f = FEEDS.get(url);
        if (f == null) { if (FEEDS.size() > Modules.MAX) FEEDS.clear(); FEEDS.put(url, f = new Feed()); }
        final Feed feed = f;
        if (!f.loading && System.currentTimeMillis() - f.at > FRESH) {
            f.loading = true;
            Net.bg.execute(() -> {
                List<Modules.Story> got = null;
                try { got = Modules.load(url); } catch (Exception | OutOfMemoryError ignored) { }
                final List<Modules.Story> l = got;
                h.ui.post(() -> {
                    feed.loading = false;
                    feed.at = l == null ? System.currentTimeMillis() - FRESH + 2 * 60_000L : System.currentTimeMillis(); // could not be read: again in two minutes
                    if (l != null) feed.stories = l; else if (feed.stories == null) feed.stories = new ArrayList<>();
                    h.modulesChanged();
                });
            });
        }
        return f.stories;
    }

    /** Matches and rates that are old are asked for again; [Home#modulesChanged] draws them when they come. */
    static void ask(Home h) {
        for (Modules.Item i : shown(h)) {
            if ("football".equals(i.getType())) { String was = Bola.sign(h, Bola.lead(h, 3)); Bola.look(h, false, () -> { if (!was.equals(Bola.sign(h, Bola.lead(h, 3)))) h.modulesChanged(); }); }
            else if ("rates".equals(i.getType())) Kurs.look(h, h::modulesChanged);
        }
    }

    // ------------------------------------------------------------------ the cards

    static Card card(Home h, Modules.Item it) {
        final String lang = TvViewer.get(h).getLanguage(), type = it.getType();
        Card c = new Card(); c.icon = icon(type); c.head = I18n.get(lang, "mod." + type);
        Locale loc = Locale.forLanguageTag(lang);
        switch (type) {
            case "weather": {
                JSONObject cur = h.weatherNow(), d = h.weatherDaily();
                if (cur == null) { c.sub = I18n.get(lang, "mod.nothing"); break; }
                c.big = Math.round(cur.optDouble("temperature_2m")) + "°"; c.sub = h.weatherText(cur.optInt("weather_code")); c.icon = Weather.icon(cur.optInt("weather_code"), cur.optInt("is_day", 1) == 1);
                JSONArray hi = d == null ? null : d.optJSONArray("temperature_2m_max"), lo = d == null ? null : d.optJSONArray("temperature_2m_min");
                if (hi != null && lo != null) c.lines.add("↑ " + Math.round(hi.optDouble(0)) + "°   ↓ " + Math.round(lo.optDouble(0)) + "°");
                c.open = h::openWeather; break;
            }
            case "calendar": {
                Date now = new Date();
                c.head = fmt(h, "EEEE", loc).format(now); c.big = fmt(h, "d", loc).format(now); c.sub = fmt(h, "MMMM yyyy", loc).format(now);
                String hj = Hijri.today(lang, h.zone()); if (!hj.isEmpty() && Prayer.islam(h)) c.lines.add(hj);
                break;
            }
            case "prayer": c.big = h.nextPrayerLine().replaceAll("\\s+", " ").trim(); c.sub = h.nextPrayerCountdown(); if (c.big.isEmpty()) c.sub = I18n.get(lang, "mod.nothing"); c.open = h::openPrayer; break;
            case "media": {
                JSONObject m = h.phoneMedia(); boolean on = m != null && !m.optString("title").isEmpty();
                c.big = on ? m.optString("title") : ""; c.sub = on ? m.optString("artist") : I18n.get(lang, "mod.nothing"); c.open = h::openControl; break;
            }
            case "football": {
                List<Football.Match> l = Bola.lead(h, 3); c.open = () -> h.openSheet(new Bola(h, false));
                if (l.isEmpty()) { c.sub = I18n.get(lang, "mod.nothing"); break; }
                Football.Match m = l.get(0); String place = Bola.place(h, Bola.where(h, m));
                c.head = m.getLeague(); c.big = m.getName(); c.sub = fmt(h, "EEE " + Acct.clockPattern(h, false), loc).format(new Date(m.getAt())) + (place.isEmpty() ? "" : " · " + place);
                for (int i = 1; i < l.size(); i++) c.lines.add(l.get(i).getName() + " · " + fmt(h, "EEE HH:mm", loc).format(new Date(l.get(i).getAt())));
                break;
            }
            case "rates": {
                c.open = () -> h.openSheet(new Kurs(h));
                List<Discover.Quote> q = Kurs.last();
                if (q == null || q.isEmpty()) { c.sub = I18n.get(lang, "mod.nothing"); break; }
                c.head = Money.name(q.get(0).getId()); c.big = Money.price(q.get(0), lang); c.sub = Money.percent(q.get(0), lang);
                for (int i = 1; i < Math.min(4, q.size()); i++) c.lines.add(Money.name(q.get(i).getId()) + "  " + Money.price(q.get(i), lang) + "  " + Money.percent(q.get(i), lang));
                break;
            }
            case "onnow": onNow(h, c, lang); break;
            case "sources": {
                List<CleanHome.Inputs.Input> l = CleanHome.Inputs.list(h); List<String> usb = MyMedia.offered(h) ? CleanHome.Inputs.drives(h) : new ArrayList<>();
                if (l.isEmpty() && usb.isEmpty()) { c.sub = I18n.get(lang, "mod.nothing"); break; }
                c.open = () -> CleanHome.Inputs.pick(h);
                if (!l.isEmpty()) { c.icon = l.get(0).icon(); c.big = l.get(0).title(); c.sub = l.get(0).sub(lang); } else { c.icon = R.drawable.ic_usb; c.big = usb.remove(0); }
                for (int i = 1; i < l.size() && i < 4; i++) c.lines.add(l.get(i).device.isEmpty() ? l.get(i).port : l.get(i).device + "  ·  " + l.get(i).port);
                c.lines.addAll(usb);
                break;
            }
            case "countdown": {
                Long left = Modules.daysLeft(it.getValue(), LocalDate.now(ZoneId.of(h.zone().getID())));
                if (!it.getText().isEmpty()) c.head = it.getText();
                if (left == null) break;
                c.big = left == 0 ? I18n.get(lang, "mod.today") : left == 1 ? I18n.get(lang, "mod.tomorrow") : left > 0 ? I18n.get(lang, "mod.days", left.intValue()) : I18n.get(lang, "mod.ago", (int) -left);
                LocalDate d = Modules.date(it.getValue()); java.util.Calendar k = java.util.Calendar.getInstance(); k.clear(); k.set(d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth());
                c.sub = new SimpleDateFormat("EEEE, d MMMM yyyy", loc).format(k.getTime()); // a date has no time zone
                break;
            }
            case "note": c.lines.add(it.getText()); break;
            default: {
                c.head = it.getText().isEmpty() ? Modules.feedName(it.getValue()) : it.getText();
                List<Modules.Story> l = stories(h, it.getValue()); c.open = () -> h.openSheet(new ModulSheets.Reader(h, it));
                if (l == null) c.sub = I18n.get(lang, "common.loading"); else if (l.isEmpty()) c.sub = I18n.get(lang, "mod.offline");
                else for (int i = 0; i < Math.min(3, l.size()); i++) c.lines.add(l.get(i).getTitle() + (l.get(i).getAt() == 0 && !l.get(i).getText().isEmpty() ? "  " + l.get(i).getText() : ""));
            }
        }
        return c;
    }

    /** The favourite channels (or the first ones) and the programme each is showing. */
    private static void onNow(Home h, Card c, String lang) {
        c.open = () -> { h.closeSheet(); h.start(new Intent(h, Live.class)); };
        List<LocalTv.Entry> all = Live.cached;
        if (all == null || all.isEmpty()) { c.sub = I18n.get(lang, "mod.nothing"); return; }
        List<LocalTv.Entry> pick = new ArrayList<>();
        for (String u : TvViewer.get(h).getFavorites()) for (LocalTv.Entry e : all) if (e.getChannel().getUrl().equals(u)) { pick.add(e); break; }
        for (int i = 0; pick.size() < 3 && i < all.size(); i++) if (!pick.contains(all.get(i))) pick.add(all.get(i));
        java.time.Instant now = java.time.Instant.now();
        for (LocalTv.Entry e : pick.subList(0, Math.min(3, pick.size()))) {
            String t = "";
            if (Live.epg != null) { List<Epg.Programme> s = Live.epg.schedule(e.getChannel(), now); if (!s.isEmpty() && !s.get(0).getStart().isAfter(now)) t = s.get(0).getTitle(); }
            c.lines.add(e.getName() + (t.isEmpty() ? "" : "  ·  " + t));
        }
    }

    private static SimpleDateFormat fmt(Home h, String p, Locale l) { SimpleDateFormat f = new SimpleDateFormat(p, l); f.setTimeZone(h.zone()); return f; }
}
