/**
 * Fixtures and results for the Clean look's Game Day panel (#272), from TheSportsDB's free API (key "123").
 * The free key allows about 30 calls a minute per address, and many homes in Indonesia share one address (CGNAT),
 * so the server asks once for everyone and the apps read the cached answer. A test keeps LEAGUES in step with Sports.java.
 */
export const SPORTS_LEAGUES = [
  ["4790", "Liga 1"], ["4328", "Premier League"], ["4335", "La Liga"], ["4332", "Serie A"],
  ["4331", "Bundesliga"], ["4480", "Liga Champions"], ["4387", "NBA"], ["5646", "BWF World Tour"],
  ["5756", "V-League Women"], ["4544", "SuperLega"], ["4584", "Serie A1 Women"],
];

const API = "https://www.thesportsdb.com/api/v1/json/123/";

function utc(ts) {
  if (typeof ts !== "string" || ts.length < 16) return 0;
  const t = Date.parse(ts.slice(0, 19) + "Z");
  return Number.isFinite(t) ? t : 0;
}

function clean(v) { return v === null || v === undefined || v === "null" ? "" : String(v); }

/** One game per league and kind (last result, next fixture), in the apps' cache shape. */
export async function defaultFetchSports(fetchImpl = fetch, pauseMs = 2200) {
  const games = [];
  let failures = 0;
  for (const [id, name] of SPORTS_LEAGUES) {
    for (const kind of ["eventspastleague", "eventsnextleague"]) {
      try {
        const r = await fetchImpl(`${API}${kind}.php?id=${id}`, { signal: AbortSignal.timeout(8000) });
        if (!r.ok) throw new Error(`HTTP ${r.status}`);
        const e = (await r.json())?.events?.[0];
        if (e) games.push({
          id, league: name,
          home: clean(e.strHomeTeam), away: clean(e.strAwayTeam),
          hs: clean(e.intHomeScore), as: clean(e.intAwayScore),
          event: clean(e.strEvent), at: utc(e.strTimestamp), done: kind === "eventspastleague",
        });
      } catch { failures++; }
      if (pauseMs) await new Promise((ok) => setTimeout(ok, pauseMs));
    }
  }
  if (games.length === 0 && failures > 0) throw new Error("sports source unavailable");
  return games;
}

/** The football leagues of the list above: their coming matches with who airs them. */
export const FOOTBALL_LEAGUES = ["4790", "4328", "4335", "4332", "4331", "4480"];

/**
 * The coming matches: for each league the round of its next match, and the round after when little of that one is left.
 * For the matches of the next days the source also knows, for some, the broadcaster per country. About 60 slow calls
 * for everyone together, a few times a day; `known` keeps broadcasters from one refresh to the next.
 * The scores share the source's limit: `turn` waits for them, and after a refusal (429) it asks again when the source says so.
 */
export async function defaultFetchMatches(fetchImpl = fetch, pauseMs = 2500, known = new Map(), now = Date.now(), turn = async () => {}, secondMs = 1000) {
  const names = new Map(SPORTS_LEAGUES);
  let waits = 30; // in all, so a source that keeps refusing can't hold this up for long
  const ask = async (path) => {
    try {
      const go = async () => { await turn(); return fetchImpl(API + path, { signal: AbortSignal.timeout(8000) }); };
      let r = await go();
      while (r.status === 429 && waits-- > 0) {
        const s = Number(r.headers?.get("retry-after")) || 15; // it names about 10 seconds
        await new Promise((ok) => setTimeout(ok, (Math.min(s, 60) + 1) * secondMs)); r = await go();
      }
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return Object.values(await r.json())[0] ?? [];
    } finally { if (pauseMs) await new Promise((ok) => setTimeout(ok, pauseMs)); }
  };
  const live = (e) => clean(e.strPostponed) !== "yes" && utc(e.strTimestamp) > now - 2.5 * 3_600_000;
  const matches = [];
  let failures = 0;
  for (const id of FOOTBALL_LEAGUES) {
    try {
      const next = (await ask(`eventsnextleague.php?id=${id}`))[0];
      if (!next) continue;
      let list = [next];
      const season = encodeURIComponent(clean(next.strSeason)), round = Number(next.intRound);
      if (season && round > 0) {
        try {
          const all = await ask(`eventsround.php?id=${id}&r=${round}&s=${season}`);
          if (all.length) list = all;
          if (list.filter(live).length < 4) list = list.concat(await ask(`eventsround.php?id=${id}&r=${round + 1}&s=${season}`));
        } catch { failures++; }
      }
      const seen = new Set();
      for (const e of [...list, next]) {
        if (!live(e) || !e.strHomeTeam || !e.strAwayTeam || seen.has(e.idEvent)) continue;
        seen.add(e.idEvent);
        matches.push({
          id: String(e.idEvent), league_id: id, league: names.get(id), home: clean(e.strHomeTeam), away: clean(e.strAwayTeam),
          home_badge: clean(e.strHomeTeamBadge), away_badge: clean(e.strAwayTeamBadge), at: utc(e.strTimestamp), tv: [],
        });
      }
    } catch { failures++; }
  }
  if (matches.length === 0 && failures > 0) throw new Error("sports source unavailable");
  matches.sort((a, b) => a.at - b.at);
  let asked = 0;
  for (const m of matches) {
    const had = known.get(m.id);
    if (had && now - had.at < 12 * 3_600_000) { m.tv = had.tv; continue; }
    if (m.at > now + 5 * 86_400_000 || asked >= 40) { m.tv = had?.tv ?? []; continue; }
    asked++;
    try {
      const list = await ask(`lookuptv.php?id=${m.id}`);
      m.tv = list.map((x) => ({ country: clean(x.strCountry), channel: clean(x.strChannel) })).filter((x) => x.country && x.channel).slice(0, 60);
      known.set(m.id, { at: now, tv: m.tv });
    } catch { m.tv = had?.tv ?? []; }
  }
  for (const k of known.keys()) if (!matches.some((m) => m.id === k)) known.delete(k);
  return matches;
}
