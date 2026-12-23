// "Where to watch", songs, lyrics and exchange rates for the apps. One place for every outside source: the apps only know
// our own small answers, so a source that changes is mended here, without an update on anyone's TV, and many TVs asking for
// the same thing cost one call.
// JustWatch's and Google Finance's addresses are the ones their own pages use, not published APIs: they can change or stop
// at any time. Then the last good answer is served for a while, and after that 503, which the apps show as "not available now".
import { RateWindow } from "./net.mjs";

const MIN = 60_000, HOUR = 60 * MIN;
const UA = "Mozilla/5.0 (X11; Linux x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
const str = (v, max = 300) => (typeof v === "string" ? v.trim().slice(0, max) : "");
const num = (v) => (typeof v === "number" && Number.isFinite(v) ? v : null);
const https = (v) => (/^https:\/\//.test(v || "") ? String(v).slice(0, 500) : "");

// ------------------------------------------------------------------ JustWatch

const JW = "https://apis.justwatch.com/graphql", JW_IMG = "https://images.justwatch.com";
const FIELDS = `offers(country: $country, platform: WEB) { monetizationType retailPrice(language: $language) standardWebURL package { packageId clearName } }
  content(country: $country, language: $language) { title originalTitle originalReleaseYear runtime shortDescription posterUrl
    backdrops { backdropUrl } genres { translation(language: $language) } scoring { imdbScore } }`;
const TITLES = `query($country: Country!, $language: Language!, $filter: TitleFilter, $first: Int!, $sort: PopularTitlesSorting!) {
  popularTitles(country: $country, language: $language, filter: $filter, first: $first, sortBy: $sort, sortRandomSeed: 0) {
    edges { node { id objectType ... on Movie { ${FIELDS} } ... on Show { totalSeasonCount ${FIELDS} } } } } }`;
const KINDS = { FLATRATE: "sub", FREE: "free", ADS: "free", FAST: "free", RENT: "rent", BUY: "buy", CINEMA: "cinema" };
const ORDER = ["free", "sub", "cinema", "rent", "buy"];

const image = (path, profile) => (path && path.startsWith("/") ? JW_IMG + path.replace("{profile}", profile).replace("{format}", "jpg") : "");

/** One title in the apps' shape. The same service lists an offer per quality: it is kept once per way of paying. */
export function title(node) {
  const c = node?.content;
  if (!c?.title) return null;
  const offers = new Map();
  for (const o of node.offers || []) {
    const kind = KINDS[o.monetizationType], name = str(o.package?.clearName, 60), url = https(o.standardWebURL);
    if (!kind || !name || !url) continue;
    const key = `${o.package.packageId}|${kind}`;
    if (!offers.has(key)) offers.set(key, { id: o.package.packageId, name, kind, price: str(o.retailPrice, 30), url });
  }
  return {
    id: str(node.id, 24), kind: node.objectType === "SHOW" ? "series" : "movie", title: str(c.title, 160),
    original: c.originalTitle && c.originalTitle !== c.title ? str(c.originalTitle, 160) : "",
    year: num(c.originalReleaseYear), minutes: num(c.runtime), seasons: num(node.totalSeasonCount),
    overview: str(c.shortDescription, 700), imdb: num(c.scoring?.imdbScore),
    genres: (c.genres || []).map((g) => str(g.translation, 40)).filter(Boolean).slice(0, 4),
    poster: image(c.posterUrl, "s332"), backdrop: image(c.backdrops?.[0]?.backdropUrl, "s1440"),
    offers: [...offers.values()].sort((a, b) => ORDER.indexOf(a.kind) - ORDER.indexOf(b.kind)).slice(0, 12),
  };
}

async function fetchTitles(get, { q, country, lang }) {
  const j = await get(JW, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ query: TITLES,
    variables: { country, language: lang, first: q ? 12 : 20, sort: q ? "POPULAR" : "TRENDING", filter: q ? { searchQuery: q } : {} } }) });
  // a country it has no page for (China, for one) is an answer, not a fault: it must not stop the others
  if (/locale with country code/.test(j?.errors?.[0]?.message || "")) return null;
  const edges = j?.data?.popularTitles?.edges;
  if (!Array.isArray(edges)) throw new Error("JustWatch: " + str(j?.errors?.[0]?.message || "unexpected answer", 160));
  // a search also finds what can't be watched anywhere: still an answer. In "trending" it would be an empty promise.
  const all = edges.map((e) => title(e.node)).filter(Boolean);
  return q ? forQuery(all, q) : all.filter((t) => t.offers.length);
}

/** Under the name that was searched for ("Pengabdi Setan", not "Satan's Slaves"). Titles that really have it come before the
 *  look-alikes JustWatch adds, and among them what can be watched first. */
export function forQuery(titles, q) {
  const has = (s) => plain(s).includes(plain(q));
  const rank = (t) => (has(t.title) ? 2 : 0) + (t.offers.length ? 1 : 0);
  return titles.map((t) => (t.original && has(t.original) && !has(t.title) ? { ...t, title: t.original, original: t.title } : t))
    .sort((a, b) => rank(b) - rank(a));
}

// ------------------------------------------------------------------ songs and lyrics

/** Songs from Apple's search API. Their previews and covers are only for pointing at the song there, so [url] always goes along. */
async function fetchSongs(get, { q, country }) {
  const j = await get(`https://itunes.apple.com/search?${new URLSearchParams({ term: q, country, media: "music", entity: "song", limit: "20" })}`);
  return (j.results || []).filter((s) => s.trackName && s.artistName && https(s.trackViewUrl)).map((s) => ({
    id: String(s.trackId), title: str(s.trackName, 160), artist: str(s.artistName, 160), album: str(s.collectionName, 160),
    seconds: Math.round((s.trackTimeMillis || 0) / 1000), cover: https(s.artworkUrl100).replace(/\/\d+x\d+bb\./, "/300x300bb."), url: https(s.trackViewUrl) }));
}

const plain = (s) => String(s || "").normalize("NFKD").toLowerCase().replace(/\(.*?\)|\[.*?\]/g, "").replace(/[^\p{L}\p{N}]/gu, "");

/** The best of LRCLIB's answers: this song by this artist, timed before untimed, then the closest length. Null when none is it. */
export function pickLyrics(rows, { title: t, artist, seconds }) {
  const a = plain(artist);
  const far = (r) => (seconds && r.duration ? Math.abs(r.duration - seconds) : 0);
  return (Array.isArray(rows) ? rows : [])
    .filter((r) => (r.syncedLyrics || r.plainLyrics) && plain(r.trackName) === plain(t) && (!a || plain(r.artistName).includes(a) || a.includes(plain(r.artistName) || "\0")))
    .filter((r) => far(r) <= 15) // another cut of the song: its times would be wrong
    .sort((x, y) => !!y.syncedLyrics - !!x.syncedLyrics || far(x) - far(y))[0] || null;
}

async function fetchLyrics(get, song) {
  const rows = await get(`https://lrclib.net/api/search?${new URLSearchParams({ track_name: song.title, artist_name: song.artist })}`);
  const r = pickLyrics(rows, song);
  return { found: !!r, title: str(r?.trackName, 160), artist: str(r?.artistName, 160), synced: str(r?.syncedLyrics, 20_000), plain: str(r?.plainLyrics, 20_000) };
}

// ------------------------------------------------------------------ rates

const QUOTES = [["USD", "IDR"], ["SGD", "IDR"], ["MYR", "IDR"], ["SAR", "IDR"], ["COMPOSITE", "", "IDX"], ["BTC", "IDR"]];
const RPC = "xh8wxf";

/** Google Finance's answer: lines of JSON, each our request's number and its data. */
export function parseQuotes(text) {
  const out = [];
  for (const line of String(text).split("\n")) {
    if (!line.trim().startsWith("[")) continue;
    let rows; try { rows = JSON.parse(line); } catch { continue; }
    for (const r of rows) {
      if (!Array.isArray(r) || r[0] !== "wrb.fr" || !r[2]) continue;
      const q = QUOTES[Number(r[6]) - 1];
      let core; try { core = JSON.parse(r[2])?.[0]?.[0]?.[0]; } catch { continue; }
      const p = Array.isArray(core?.[5]) ? core[5] : [];
      if (!q || num(p[0]) === null) continue;
      out.push({ id: q[2] ? "IHSG" : `${q[0]}/${q[1]}`, price: num(p[0]), change: num(p[1]) ?? 0, percent: num(p[2]) ?? 0 });
    }
  }
  return out.sort((a, b) => order(a) - order(b));
}
const order = (x) => QUOTES.findIndex((q) => (q[2] ? "IHSG" : `${q[0]}/${q[1]}`) === x.id);

async function fetchQuotes(get) {
  // a currency pair and a listed index are asked for in two different places of the same tuple
  const calls = QUOTES.map(([a, b, market], i) => [RPC, JSON.stringify([[market ? [null, [a, market]] : [null, null, [a, b]]], 1]), null, String(i + 1)]);
  const text = await get(`https://www.google.com/finance/_/GoogleFinanceUi/data/batchexecute?rpcids=${RPC}&hl=en&gl=us&rt=c`,
    { method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" }, body: String(new URLSearchParams({ "f.req": JSON.stringify([calls]) })) }, true);
  const quotes = parseQuotes(text);
  if (!quotes.length) throw new Error("Google Finance: no quotes in the answer");
  return quotes;
}

// ------------------------------------------------------------------ the shared cache

export function createDiscover({ fetchImpl = fetch, now = Date.now, maxEntries = 600, log = console.error } = {}) {
  const cache = new Map(); // key → { at, ttl, value }, the least recently used first
  const running = new Map(), failed = new Map();
  // what one address may make us ask others for; answers from the cache are free. Homes can share an address, so it is roomy.
  const perIp = new RateWindow(150, 10 * MIN);
  // what we ask of each source altogether: Apple allows about 20 a minute
  const budget = { watch: new RateWindow(120, MIN), songs: new RateWindow(18, MIN), lyrics: new RateWindow(60, MIN), markets: new RateWindow(6, MIN) };

  const get = async (url, init = {}, text = false) => {
    const r = await fetchImpl(url, { ...init, headers: { "User-Agent": UA, Accept: "application/json", ...(init.headers || {}) }, signal: AbortSignal.timeout(9000) });
    if (!r.ok) throw new Error(`HTTP ${r.status} from ${new URL(url).hostname}`);
    return text ? r.text() : r.json();
  };

  /** [status, body]. A stale answer is better than none for a day; a source that just failed is left alone for a minute. */
  async function cached(what, key, ttl, ip, load) {
    const id = `${what}|${key}`, hit = cache.get(id);
    if (hit) { cache.delete(id); cache.set(id, hit); if (now() - hit.at < ttl) return [200, hit.value]; }
    const stale = () => (hit && now() - hit.at < 24 * HOUR ? [200, hit.value] : [503, { error: "Not available right now" }]);
    if (now() - (failed.get(what) ?? -Infinity) < MIN) return stale();
    if (!running.has(id)) {
      if (!perIp.hit(ip, now())) return hit ? stale() : [429, { error: "Too many requests" }];
      if (!budget[what].hit("all", now())) return stale();
      running.set(id, (async () => {
        try {
          const value = await load();
          cache.delete(id); cache.set(id, { at: now(), value });
          while (cache.size > maxEntries) cache.delete(cache.keys().next().value);
          return [200, value];
        } catch (e) { failed.set(what, now()); log(`discover ${what}:`, e.message); return null; } finally { running.delete(id); }
      })());
    }
    return (await running.get(id)) || stale();
  }

  /** GET /api/public/discover/<what>: answers [status, body, seconds to keep], or null when it is not one of ours. */
  async function handle(what, params, ip) {
    const q = str(params.get("q") || "", 80).replace(/\s+/g, " ").toLowerCase();
    const country = /^[A-Za-z]{2}$/.test(params.get("country") || "") ? params.get("country").toUpperCase() : "ID";
    if (what === "watch") {
      const lang = /^[a-z]{2}$/.test(params.get("lang") || "") ? params.get("lang") : "en";
      return [...await cached("watch", `${country}|${lang}|${q}`, q ? 12 * HOUR : 3 * HOUR, ip,
        async () => { const items = await fetchTitles(get, { q, country, lang }); return { source: "JustWatch", country, supported: !!items, items: items || [] }; }), 3600];
    }
    if (what === "songs") {
      if (q.length < 2) return [400, { error: "q is required" }, 0];
      return [...await cached("songs", `${country}|${q}`, 24 * HOUR, ip, async () => ({ source: "Apple Music", items: await fetchSongs(get, { q, country }) })), 3600];
    }
    if (what === "lyrics") {
      const song = { title: str(params.get("title") || "", 160), artist: str(params.get("artist") || "", 160), seconds: Math.min(3600, Math.max(0, Number(params.get("seconds")) || 0)) };
      if (!plain(song.title)) return [400, { error: "title is required" }, 0];
      return [...await cached("lyrics", `${plain(song.title)}|${plain(song.artist)}|${Math.round(song.seconds / 5)}`, 7 * 24 * HOUR, ip,
        async () => ({ source: "LRCLIB", ...(await fetchLyrics(get, song)) })), 3600];
    }
    if (what === "markets")
      return [...await cached("markets", "", 10 * MIN, ip, async () => ({ source: "Google Finance", at: now(), quotes: await fetchQuotes(get) })), 300];
    return null;
  }
  return { handle };
}
