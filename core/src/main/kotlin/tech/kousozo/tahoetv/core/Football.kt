package tech.kousozo.tahoetv.core

import java.net.URLEncoder
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** Football for those who want it first: which channels are about it, which matches are coming, and where each one airs. */
object Football {
    data class Air(val country: String, val channel: String)

    /** [at] = kick-off in epoch milliseconds. [tv]: broadcasters per country, where the source knows them. */
    data class Match(val id: String, val leagueId: String, val league: String, val home: String, val away: String,
        val homeBadge: String, val awayBadge: String, val at: Long, val tv: List<Air> = emptyList()) {
        val name: String get() = "$home – $away"
    }

    /** Where a match is on: a channel of this TV's own list ([entry]), or only a broadcaster's name. [sure] false: the guide names just the league. */
    data class Where(val name: String, val entry: LocalTv.Entry?, val sure: Boolean)

    /** TheSportsDB's ids, our names, and what guides call the league. */
    private val LEAGUES = linkedMapOf(
        "4790" to ("Liga 1" to listOf("liga 1", "super league")),
        "4328" to ("Premier League" to listOf("premier league", "liga inggris")),
        "4335" to ("La Liga" to listOf("la liga", "laliga", "liga spanyol")),
        "4332" to ("Serie A" to listOf("serie a", "liga italia")),
        "4331" to ("Bundesliga" to listOf("bundesliga", "liga jerman")),
        "4480" to ("Liga Champions" to listOf("champions league", "liga champions", "ucl")),
    )

    // ------------------------------------------------------------------ channels

    private val CHANNEL = Regex("bein|spotv|soccer|futbol|fútbol|football|futebol|champions|premier league|la ?liga|serie a|bundesliga|\\bliga\\b|\\bgoal?l?\\b|k-ball|mola|tnt sports|sky sports|supersport|sportstars|\\bdazn\\b|\\bespn|eurosport", RegexOption.IGNORE_CASE)
    private val OTHER_SPORT = Regex("golf|tennis|tenis|nba|basket|motogp|\\bf1\\b|racing|fight|ufc|wwe|cricket|kriket|hockey|poker|fishing|billiard|chess|nfl|rugby|badminton|bulu ?tangkis|volley|\\bvoli\\b", RegexOption.IGNORE_CASE)

    /** 0 = a football channel, 1 = other sports, 2 = the rest. Clubs' and leagues' names in a news or film channel don't count. */
    @JvmStatic fun rank(e: LocalTv.Entry): Int = when {
        e.category != LocalTv.Category.Sports -> 2
        OTHER_SPORT.containsMatchIn(e.name) -> 1
        CHANNEL.containsMatchIn(e.name) || e.channel.group?.contains(Regex("soccer|football", RegexOption.IGNORE_CASE)) == true -> 0
        else -> 1
    }

    // ------------------------------------------------------------------ matches

    private fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Words that many clubs share: never enough to tell which one is meant. */
    private val COMMON = setOf("united", "city", "club", "town", "real", "sporting", "athletic", "atletico", "hotspur", "wanderers", "albion", "rovers", "county",
        "palace", "forest", "villa", "football", "borussia", "inter", "union", "deportivo", "olympique", "racing", "persatuan", "presisi", "saint", "sankt", "west", "nova", "hove",
        "manchester", "madrid", "milan", "sheffield", "bristol", "paris") // a city with more than one club
    private val ALIAS = mapOf("manchester united" to listOf("man united", "man utd", "man u", "manchester utd", "mu"), "manchester city" to listOf("man city"), "paris saint germain" to listOf("psg"),
        "internazionale" to listOf("inter milan"), "inter milan" to listOf("inter"), "bayern munich" to listOf("bayern", "munchen"), "tottenham hotspur" to listOf("spurs"),
        "wolverhampton wanderers" to listOf("wolves"), "borussia monchengladbach" to listOf("gladbach"), "atletico madrid" to listOf("atletico"), "psm makassar" to listOf("psm"),
        "ac milan" to listOf("milan"))

    /** True when [title] (a guide's programme name) speaks of [team]. */
    internal fun mentions(title: String, team: String): Boolean {
        val t = " ${norm(title)} "; val n = norm(team)
        if (n.isEmpty()) return false
        if (" $n " in t || ALIAS[n].orEmpty().any { " $it " in if (n == "ac milan") t.replace(" inter milan ", " inter ") else t }) return true
        val own = n.split(' ').filter { it.length >= 4 && it !in COMMON }
        return own.isNotEmpty() && own.any { " $it " in t }
    }

    /** The programme that carries [m] among [list]: both teams named around kick-off; else the league named and [alone] (no other match then). */
    @JvmStatic fun programme(m: Match, list: List<Epg.Programme>, alone: Boolean): Pair<Epg.Programme, Boolean>? {
        val kick = Instant.ofEpochMilli(m.at)
        val from = kick.minusSeconds(100 * 60); val to = kick.plusSeconds(20 * 60); val end = kick.plusSeconds(10 * 60)
        // a guide is in order of time: stop at the first programme after kick-off, not at the end of the week
        val near = list.asSequence().takeWhile { it.start.isBefore(to) }.filter { it.start.isAfter(from) && it.stop.isAfter(end) }.toList()
        near.firstOrNull { p -> val text = p.title + " " + p.desc.orEmpty(); mentions(text, m.home) && mentions(text, m.away) }?.let { return it to true }
        if (!alone) return null
        val words = LEAGUES[m.leagueId]?.second.orEmpty()
        return near.firstOrNull { p -> val t = " ${norm(p.title)} "; words.any { " $it " in t } }?.let { it to false }
    }

    /** Where [m] airs for a viewer in [country]: this TV's own channels by their guide first, then the broadcasters the source names. */
    @JvmStatic fun where(m: Match, all: List<Match>, entries: List<LocalTv.Entry>, epg: Epg?, country: String): List<Where> {
        val out = ArrayList<Where>()
        val alone = all.none { it.id != m.id && it.leagueId == m.leagueId && kotlin.math.abs(it.at - m.at) < 2 * 3_600_000L }
        if (epg != null) for (e in entries) {
            val list = epg.schedule(e.name, Instant.ofEpochMilli(m.at).minusSeconds(100 * 60), e.channel.tvgId)
            if (list.isEmpty()) continue
            val p = programme(m, list, alone) ?: continue
            out += Where(e.name, e, p.second)
            if (out.size >= 4) break
        }
        for (a in m.tv) if (sameCountry(a.country, country) && out.none { Epg.norm(it.name) == Epg.norm(a.channel) }) {
            val key = Epg.norm(a.channel)
            out += Where(a.channel, entries.firstOrNull { Epg.norm(it.name) == key }, true)
        }
        return out.sortedBy { !it.sure }.take(4)
    }

    private fun sameCountry(name: String, code: String): Boolean {
        val n = name.trim().lowercase()
        return n == Region.name(code, "en").lowercase() || code.uppercase() == "US" && (n == "usa" || n == "united states") || code.uppercase() == "GB" && n in setOf("uk", "england", "united kingdom")
    }

    @JvmStatic fun parse(json: String): List<Match> {
        val a = JSONObject(json).optJSONArray("matches") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val tv = o.optJSONArray("tv") ?: JSONArray()
            Match(o.optString("id"), o.optString("league_id"), o.optString("league"), o.optString("home"), o.optString("away"), o.optString("home_badge"), o.optString("away_badge"), o.optLong("at"),
                (0 until tv.length()).mapNotNull { k -> tv.optJSONObject(k)?.let { Air(it.optString("country"), it.optString("channel")) } })
                .takeIf { it.id.isNotEmpty() && it.home.isNotEmpty() && it.away.isNotEmpty() && it.at > 0 }
        }.sortedBy { it.at }
    }

    @JvmStatic fun json(list: List<Match>): String = JSONObject().put("matches", JSONArray(list.map { m ->
        JSONObject().put("id", m.id).put("league_id", m.leagueId).put("league", m.league).put("home", m.home).put("away", m.away)
            .put("home_badge", m.homeBadge).put("away_badge", m.awayBadge).put("at", m.at)
            .put("tv", JSONArray(m.tv.map { JSONObject().put("country", it.country).put("channel", it.channel) }))
    })).toString()

    @JvmStatic fun load(some: (List<Match>) -> Unit): List<Match> = load(ControlPlane.baseUrl, some = some)

    /** The coming matches from ONCE's server, or straight from the source when the server has no answer. Blocking, and the
     *  source is slow (a league every few seconds): [some] gets what is there so far. Empty when neither answers. */
    fun load(base: String, pauseMs: Long = 2100, get: (String) -> String = { Web.get(it, 9000) }, some: (List<Match>) -> Unit = {}): List<Match> {
        runCatching { parse(get(base.trimEnd('/') + "/api/public/matches")) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it } // an older server answers 404 with a JSON error
        val out = ArrayList<Match>(); val api = "https://www.thesportsdb.com/api/v1/json/123/"
        fun ask(path: String): List<JSONObject> {
            val r = runCatching { JSONObject(get(api + path)) }.getOrNull()
            if (pauseMs > 0) Thread.sleep(pauseMs) // the free key allows about thirty calls a minute
            val a = r?.keys()?.asSequence()?.firstOrNull()?.let { r.optJSONArray(it) } ?: return emptyList()
            return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        }
        val now = System.currentTimeMillis()
        for ((id, names) in LEAGUES) {
            val next = ask("eventsnextleague.php?id=$id").firstOrNull() ?: continue
            val round = next.optString("intRound").toIntOrNull() ?: 0; val season = next.optString("strSeason")
            fun JSONObject.word(k: String) = if (isNull(k)) "" else optString(k)
            fun at(e: JSONObject) = runCatching { Instant.parse(e.word("strTimestamp").take(19) + "Z").toEpochMilli() }.getOrDefault(0L)
            fun round(n: Int) = ask("eventsround.php?id=$id&r=$n&s=${URLEncoder.encode(season, "UTF-8")}")
            fun coming(l: List<JSONObject>) = l.filter { at(it) >= now - 9_000_000L && it.word("strPostponed") != "yes" }
            var list = if (round > 0 && season.isNotEmpty()) coming(round(round)).ifEmpty { listOf(next) } else listOf(next)
            if (round > 0 && season.isNotEmpty() && list.size < 4) list = (list + coming(round(round + 1))).distinctBy { it.word("idEvent") } // the end of a round: the next one too, as the server does
            for (e in list) {
                val at = at(e)
                if (at < now - 9_000_000L || e.word("strPostponed") == "yes" || e.word("strHomeTeam").isEmpty() || e.word("strAwayTeam").isEmpty()) continue
                out += Match(e.word("idEvent"), id, names.first, e.word("strHomeTeam"), e.word("strAwayTeam"), e.word("strHomeTeamBadge"), e.word("strAwayTeamBadge"), at)
            }
            if (out.isNotEmpty()) some(out.sortedBy { it.at })
        }
        val soon = out.sortedBy { it.at }
        return soon.mapIndexed { i, m -> if (i >= 8) m else m.copy(tv = ask("lookuptv.php?id=${m.id}").map { Air(it.optString("strCountry"), it.optString("strChannel")) }) }
    }
}
