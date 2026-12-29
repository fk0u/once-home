// Channel 000's music: what people in a country listen to today (Apple Music's public chart) or one of Apple Music's own
// playlists, as its public page lists it, each song matched to its
// official video on YouTube. Only titles, lengths and video ids are kept: the apps play the video in YouTube's own player
// (website/public/channel/music.html), nothing is downloaded or re-streamed. Needs YOUTUBE_API_KEY; without it, no songs.
// A search costs 100 of the key's 10,000 daily units, so what was found is remembered (28 days) and new songs are capped.
export const CHARTS = { id: "Indonesia", kr: "K-Pop", viral: "Viral Hits", viralk: "Viral K-Pop", kpopwrld: "KPOPWRLD" };
const PLAYLISTS = { viral: "viral-hits/pl.3de89e62aa3340038e08fa325c3f3f01", viralk: "viral-k-pop/pl.5b7698bbcd01407a92b8457f650bebaf", kpopwrld: "kpopwrld/pl.48229b41bbfc47d7af39dae8e8b5276e" };
const KOREAN = ["kr", "viralk", "kpopwrld"];
const DAY = 86_400_000, SONGS = 25, SEARCHES = 60;
export const isYouTube = (url) => /^https:\/\/www\.youtube\.com\/watch\?v=[\w-]{11}$/.test(url || "");

const plain = (s) => String(s || "").normalize("NFKD").toLowerCase().replace(/[^\p{L}\p{N}]/gu, "");
const bare = (s) => plain(String(s || "").replace(/\(.*?\)|\[.*?\]/g, "")) || plain(s); // "Song (feat. X)" is "Song"
const decode = (s) => String(s || "").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&amp;/g, "&");
export function seconds(iso) { // PT3M41S
  const m = /^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(iso || "");
  return m ? (m[1] || 0) * 3600 + (m[2] || 0) * 60 + +(m[3] || 0) : 0;
}

/** The songs on an Apple Music playlist's page, in its order, in the chart's own shape. */
export function playlistSongs(html) {
  const data = JSON.parse(/<script[^>]*id="serialized-server-data"[^>]*>([^]*?)<\/script>/.exec(html)?.[1] || "{}");
  const rows = (data.data || []).flatMap((d) => d?.data?.sections || []).flatMap((s) => s?.items || [])
    .filter((x) => x?.title && x.artistName && x.contentDescriptor?.identifiers?.storeAdamID)
    .map((x) => ({ id: String(x.contentDescriptor.identifiers.storeAdamID), name: String(x.title), artistName: String(x.artistName) }));
  if (!rows.length) throw new Error("no songs on the Apple Music playlist page");
  return rows;
}

const OTHER = /\b(cover(ed)?|karaoke|reaction|instrumental|sped ?up|slowed|nightcore|8d|tutorial|dance practice|teaser|short(s)?|parody|remix)\b/i;
/** Is this video the song itself? Its title names the song, and its title or channel the artist. What the screen says is
 *  playing must be what plays: no match, no song. [names], [artists]: as the chart writes them, and in Latin letters.
 *  0 = another video; higher = closer to the artist's own official one. */
export function match(names, artists, title, channel) {
  const t = plain(title), c = plain(channel);
  const who = artists.flatMap((a) => [bare(a), ...String(a || "").split(/,|&| x | feat\.? | ft\.? /i).slice(0, 1).map(bare)]).filter(Boolean);
  const own = who.some((w) => c.includes(w));
  if (!names.map(bare).some((n) => n && t.includes(n)) || !(own || who.some((w) => t.includes(w)))) return 0;
  if (OTHER.test(title) && !names.some((n) => OTHER.test(n))) return 0;
  return 1 + (own ? 2 : 0) + (/official|m\/?v|music video|video klip/i.test(title) ? 2 : 0) + (/\bm\/?v\b|music video|video klip/i.test(title) ? 1 : 0)
    - (/lyric|lirik|\blive\b|audio/i.test(title) ? 2 : 0);
}

/** The video may play in our page, in Indonesia, for everyone, and is as long as a song. */
function playable(v) {
  const r = v.contentDetails?.regionRestriction, d = seconds(v.contentDetails?.duration);
  return v.status?.embeddable !== false && v.status?.privacyStatus !== "private" && d >= 90 && d <= 600
    && !(r?.blocked || []).includes("ID") && (!r?.allowed || r.allowed.includes("ID")) && v.contentDetails?.contentRating?.ytRating !== "ytAgeRestricted";
}

/** [state]: { at, songs: {id: [], viral: [], …}, found: {"artist|song": {v, at}} }, as it was saved. Returns the new one. A chart that
 *  went wrong keeps its songs, and the searches already paid for are kept: [error] says so, and [at] stays. */
export async function fetchMusic(charts, state, { key, fetchImpl = fetch, now = Date.now() } = {}) {
  const get = async (url, text) => {
    const r = await fetchImpl(url, { signal: AbortSignal.timeout(10_000) });
    if (!r.ok) throw new Error(`HTTP ${r.status} from ${new URL(url).hostname}`); // never the address: it holds the key
    return text ? r.text() : r.json();
  };
  const yt = (what, q) => get(`https://www.googleapis.com/youtube/v3/${what}?${new URLSearchParams({ ...q, key })}`);
  const found = {};
  for (const [k, f] of Object.entries(state.found || {})) if (now - f.at < (f.v ? 28 : 7) * DAY) found[k] = f;
  const songs = { ...state.songs };
  let searches = 0, error = "";
  for (const chart of charts) try {
    if (!CHARTS[chart]) continue;
    let rows = PLAYLISTS[chart] ? playlistSongs(await get(`https://music.apple.com/id/playlist/${PLAYLISTS[chart]}`, true)) : (await get(`https://rss.applemarketingtools.com/api/v2/${chart}/music/most-played/50/songs.json`)).feed?.results || [];
    if (chart === "kr") rows = rows.filter((r) => (r.genres || []).some((g) => g.name === "K-Pop"));
    rows = rows.slice(0, PLAYLISTS[chart] ? 35 : SONGS); // a playlist has to fill up to 90 minutes
    const latin = new Map(); // Korean titles as the rest of the world writes them
    if (KOREAN.includes(chart) && rows.length) {
      try {
        const l = await get(`https://itunes.apple.com/lookup?country=us&id=${rows.map((r) => r.id).join(",")}`);
        for (const x of l.results || []) latin.set(String(x.trackId), x);
      } catch { /* Korean titles then */ }
    }
    const picks = [];
    for (const r of rows) {
      const l = latin.get(String(r.id)), artist = l?.artistName || r.artistName, name = l?.trackName || r.name, k = `${artist}|${name}`, names = [name, r.name], artists = [artist, r.artistName];
      if (!found[k]) {
        if (searches >= SEARCHES) continue;
        searches++;
        const s = await yt("search", { part: "snippet", type: "video", videoEmbeddable: "true", videoCategoryId: "10", regionCode: "ID", maxResults: "10", q: `${artist} ${name} official mv` });
        const best = (s.items || []).filter((v) => v.id?.videoId).map((v) => [match(names, artists, decode(v.snippet?.title), decode(v.snippet?.channelTitle)), v.id.videoId])
          .reduce((a, b) => (b[0] > a[0] ? b : a), [0, ""]); // the first of the closest: YouTube's own order
        found[k] = { v: best[1], at: now };
      }
      if (found[k].v) picks.push({ v: found[k].v, title: `${artist} – ${name}`, names, artists });
    }
    const info = new Map();
    for (let i = 0; i < picks.length; i += 50) {
      const j = await yt("videos", { part: "snippet,contentDetails,status", id: picks.slice(i, i + 50).map((p) => p.v).join(",") });
      for (const v of j.items || []) info.set(v.id, v);
    }
    const list = picks.filter((p, i) => info.has(p.v) && playable(info.get(p.v)) && match(p.names, p.artists, decode(info.get(p.v).snippet?.title), decode(info.get(p.v).snippet?.channelTitle)) > 0 && picks.findIndex((x) => x.v === p.v) === i).map((p) => {
      const v = info.get(p.v);
      return { id: `yt-${p.v}`, title: p.title.slice(0, 120), description: "", category: CHARTS[chart], url: `https://www.youtube.com/watch?v=${p.v}`,
        duration: seconds(v.contentDetails.duration), poster: `https://i.ytimg.com/vi/${p.v}/hqdefault.jpg`, live: false, source: `YouTube · ${String(v.snippet?.channelTitle || "").slice(0, 60)}` };
    });
    if (list.length >= 5) songs[chart] = list; // a bad day keeps yesterday's songs
  } catch (e) { error = e.message; }
  return { at: error ? state.at || 0 : now, songs, found, error };
}
