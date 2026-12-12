/**
 * Fixtures and results for the Clean look's Game Day panel (#272), from TheSportsDB's free API (key "123").
 * The free key allows about 30 calls a minute per address, and many homes in Indonesia share one address (CGNAT),
 * so the server asks once for everyone and the apps read the cached answer. A test keeps LEAGUES in step with Sports.java.
 */
export const SPORTS_LEAGUES = [
  ["4790", "Liga 1"], ["4328", "Premier League"], ["4335", "La Liga"], ["4332", "Serie A"],
  ["4331", "Bundesliga"], ["4480", "Liga Champions"], ["4387", "NBA"], ["5646", "BWF World Tour"],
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
