// Channel 000's music: what people in a country listen to today (Apple Music's public chart), each song matched to its
// official video on YouTube. Only titles, lengths and video ids are kept: the apps play the video in YouTube's own player
// (website/public/channel/music.html), nothing is downloaded or re-streamed. Needs YOUTUBE_API_KEY; without it, no songs.
// A search costs 100 of the key's 10,000 daily units, so what was found is remembered (28 days) and new songs are capped.
export const CHARTS = { id: "Indonesia", kr: "K-Pop" };
const DAY = 86_400_000, SONGS = 25, SEARCHES = 60;
export const isYouTube = (url) => /^https:\/\/www\.youtube\.com\/watch\?v=[\w-]{11}$/.test(url || "");

const plain = (s) => String(s || "").normalize("NFKD").toLowerCase().replace(/\(.*?\)|\[.*?\]/g, "").replace(/[^\p{L}\p{N}]/gu, "");
const unescape = (s) => String(s || "").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&amp;/g, "&");
export function seconds(iso) { // PT3M41S
  const m = /^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(iso || "");
  return m ? (m[1] || 0) * 3600 + (m[2] || 0) * 60 + +(m[3] || 0) : 0;
}

/** The video may play in our page, in Indonesia, for everyone, and is as long as a song. */
function playable(v) {
  const r = v.contentDetails?.regionRestriction, d = seconds(v.contentDetails?.duration);
  return v.status?.embeddable !== false && v.status?.privacyStatus !== "private" && d >= 90 && d <= 600
    && !(r?.blocked || []).includes("ID") && (!r?.allowed || r.allowed.includes("ID")) && v.contentDetails?.contentRating?.ytRating !== "ytAgeRestricted";
}

/** [state]: { at, songs: {id: [], kr: []}, found: {"artist|song": {v, at}} }, as it was saved. Returns the new one. */
export async function fetchMusic(charts, state, { key, fetchImpl = fetch, now = Date.now() } = {}) {
  const get = async (url) => {
    const r = await fetchImpl(url, { signal: AbortSignal.timeout(10_000) });
    if (!r.ok) throw new Error(`HTTP ${r.status} from ${new URL(url).hostname}`); // never the address: it holds the key
    return r.json();
  };
  const yt = (what, q) => get(`https://www.googleapis.com/youtube/v3/${what}?${new URLSearchParams({ ...q, key })}`);
  const found = {};
  for (const [k, f] of Object.entries(state.found || {})) if (now - f.at < (f.v ? 28 : 7) * DAY) found[k] = f;
  const songs = { ...state.songs };
  let searches = 0;
  for (const chart of charts) {
    if (!CHARTS[chart]) continue;
    let rows = (await get(`https://rss.applemarketingtools.com/api/v2/${chart}/music/most-played/50/songs.json`)).feed?.results || [];
    if (chart === "kr") rows = rows.filter((r) => (r.genres || []).some((g) => g.name === "K-Pop"));
    rows = rows.slice(0, SONGS);
    const latin = new Map(); // Korean titles as the rest of the world writes them
    if (chart === "kr" && rows.length) {
      try {
        const l = await get(`https://itunes.apple.com/lookup?country=us&id=${rows.map((r) => r.id).join(",")}`);
        for (const x of l.results || []) latin.set(String(x.trackId), x);
      } catch { /* Korean titles then */ }
    }
    const picks = [];
    for (const r of rows) {
      const l = latin.get(String(r.id)), artist = l?.artistName || r.artistName, name = l?.trackName || r.name, k = `${artist}|${name}`;
      if (!found[k]) {
        if (searches >= SEARCHES) continue;
        searches++;
        const s = await yt("search", { part: "snippet", type: "video", videoEmbeddable: "true", videoCategoryId: "10", regionCode: "ID", maxResults: "5", q: `${artist} ${name} official mv` });
        const names = [plain(name), plain(r.name)].filter(Boolean);
        const hit = (s.items || []).find((v) => v.id?.videoId && names.some((n) => plain(unescape(v.snippet?.title)).includes(n)));
        found[k] = { v: hit?.id.videoId || "", at: now };
      }
      if (found[k].v) picks.push({ v: found[k].v, title: `${artist} – ${name}` });
    }
    const info = new Map();
    for (let i = 0; i < picks.length; i += 50) {
      const j = await yt("videos", { part: "snippet,contentDetails,status", id: picks.slice(i, i + 50).map((p) => p.v).join(",") });
      for (const v of j.items || []) info.set(v.id, v);
    }
    const list = picks.filter((p, i) => info.has(p.v) && playable(info.get(p.v)) && picks.findIndex((x) => x.v === p.v) === i).map((p) => {
      const v = info.get(p.v);
      return { id: `yt-${p.v}`, title: p.title.slice(0, 120), description: "", category: CHARTS[chart], url: `https://www.youtube.com/watch?v=${p.v}`,
        duration: seconds(v.contentDetails.duration), poster: `https://i.ytimg.com/vi/${p.v}/hqdefault.jpg`, live: false, source: `YouTube · ${String(v.snippet?.channelTitle || "").slice(0, 60)}` };
    });
    if (list.length >= 5) songs[chart] = list; // a bad day keeps yesterday's songs
  }
  return { at: now, songs, found };
}
