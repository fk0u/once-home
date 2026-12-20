// Channel 000: the ONCE channel's own broadcast, programmed from the private ONCE Studio app (macOS).
//  - TVs (public, read only): GET /api/public/channel000          name, logo, what is on now (with offset) and next
//                             GET /api/public/channel000/epg.xml  XMLTV guide for the next 48 h
//                             GET /api/public/channel000/logo     the channel logo
//                             GET /api/public/channel000.m3u      the channel for any player, …/live.m3u8 its stream (stream000.mjs)
//  - ONCE Studio (Bearer CHANNEL000_TOKEN): GET/PUT /api/studio/channel000, PUT /api/studio/channel000/logo
//  - the web admin (its own sign-in, checked in app.mjs): the same under /api/admin/channel000, plus DELETE …/logo
// TVs play the scheduled file themselves from the right second, so every TV shows the same moment and the server
// never re-encodes video. Nothing scheduled: the filler loop; no filler either: TVs fall back to the ONCE intro loop.
// Hospitality's own Channel 0 is separate (hospitality.mjs).
import { createHash, timingSafeEqual } from "node:crypto";
import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { autoAt, grouped, kindOf, partsOf } from "./auto000.mjs";
import { CHARTS, fetchMusic, isYouTube } from "./music000.mjs";
import { running } from "./pace000.mjs";
import { createStream, isStream, playlist } from "./stream000.mjs";
import { clientIp, RateWindow } from "./net.mjs";

const str = (v, max = 160) => String(v ?? "").replace(/[\u0000-\u001f\u007f]/g, " ").trim().slice(0, max);
const longStr = (v, max = 2000) => String(v ?? "").replace(/[\u0000-\u0009\u000b-\u001f\u007f]/g, " ").trim().slice(0, max);
const httpUrl = (v) => {
  const s = str(v, 1000);
  return /^https?:\/\/[^\s]+$/i.test(s) ? s : "";
};
const ID = /^[A-Za-z0-9_-]{1,40}$/;
const HHMM = /^([01]\d|2[0-3]):[0-5]\d$/;
const DAY = 86_400_000;

export const DEFAULT_CHANNEL = {
  name: "ONCE",
  tagline: "",
  tz_offset_min: 480, // WITA (Samarinda); Studio sets it
  programs: [], // {id, title, description, category, url, duration (s), poster, live: a channel to relay, not a file, source: who it is courtesy of}
  slots: [], // one-off: {start (ISO), program}
  daily: [], // recurring: {time "HH:MM", days [0..6, 0 = Sunday], program}
  auto: { on: false, blocks: [] }, // the automatic line-up (auto000.mjs)
  filler: [], // program ids that loop whenever nothing is scheduled
  has_logo: false,
  updated_at: null,
};

/** Validates a config from Studio; returns { cfg } or { error }. */
/**
 * Browsers need CORS, which many video hosts don't send on playlists. The server passes channel 000's playlists on:
 * nested playlists go back through [proxy], segments and keys become absolute and load straight from their host.
 */
export function rewritePlaylist(text, url, proxy) {
  const abs = (x) => { try { return new URL(x, url).href; } catch { return x; } };
  const isList = (x) => /\.m3u8?(\?|$)/i.test(x);
  let variant = false;
  return text.split(/\r?\n/).map((line) => {
    const t = line.trim();
    if (!t) return line;
    if (t.startsWith("#")) {
      variant = t.startsWith("#EXT-X-STREAM-INF");
      return t.replace(/URI="([^"]+)"/g, (_m, x) => { const a = abs(x); return `URI="${t.startsWith("#EXT-X-MEDIA") || t.startsWith("#EXT-X-I-FRAME") || isList(a) ? proxy(a) : a}"`; });
    }
    const a = abs(t), list = variant || isList(a);
    variant = false;
    return list ? proxy(a) : a;
  }).join("\n");
}

export function sanitizeChannel(input, prev = DEFAULT_CHANNEL) {
  if (!input || typeof input !== "object") return { error: "Body must be an object" };
  const programs = [];
  const ids = new Set();
  const was = new Map((prev.programs || []).map((p) => [p.id, p])); // ONCE Studio doesn't know "live" or "auto": leaving them out keeps them
  for (const p of Array.isArray(input.programs) ? input.programs.slice(0, 8000) : []) {
    const id = str(p?.id, 40);
    const url = httpUrl(p?.parts?.[0]?.url) || httpUrl(p?.url);
    const duration = Array.isArray(p?.parts) && p.parts.length ? p.parts.slice(0, 20).reduce((s, x) => s + Math.round(Number(x?.duration)), 0) : Math.round(Number(p?.duration));
    if (!ID.test(id) || ids.has(id)) return { error: `Program id "${id}" is missing, invalid or used twice` };
    if (!url) return { error: `Program "${id}" needs an http(s) video link` };
    if (!(duration >= 5 && duration <= 24 * 3600)) return { error: `Program "${id}" needs a duration between 5 s and 24 h` };
    const parts = [];
    for (const x of Array.isArray(p.parts) ? p.parts.slice(0, 20) : []) {
      const link = httpUrl(x?.url), d = Math.round(Number(x?.duration));
      if (!link || !(d >= 5 && d <= 24 * 3600)) return { error: `Program "${id}" has a part without a link or a duration` };
      parts.push({ url: link, duration: d });
    }
    ids.add(id);
    programs.push({ id, title: str(p.title, 120) || id, description: longStr(p.description, 1000), category: str(p.category, 40),
      url, duration, ...(parts.length ? { parts } : {}), poster: httpUrl(p.poster), live: p.live === undefined ? !!was.get(id)?.live && was.get(id).url === url : !!p.live,
      source: p.source === undefined ? was.get(id)?.source || "" : str(p.source, 80) });
  }
  const known = (id) => ids.has(str(id, 40));
  const slots = [];
  for (const s of Array.isArray(input.slots) ? input.slots.slice(0, 5000) : []) {
    const t = Date.parse(s?.start);
    if (!Number.isFinite(t)) return { error: "A slot has an invalid start time" };
    if (!known(s?.program)) return { error: `A slot points to an unknown program "${str(s?.program, 40)}"` };
    slots.push({ start: new Date(t).toISOString(), program: str(s.program, 40) });
  }
  slots.sort((a, b) => Date.parse(a.start) - Date.parse(b.start));
  const daily = [];
  for (const d of Array.isArray(input.daily) ? input.daily.slice(0, 500) : []) {
    if (!HHMM.test(String(d?.time || ""))) return { error: "A daily rule needs a time as HH:MM" };
    if (!known(d?.program)) return { error: `A daily rule points to an unknown program "${str(d?.program, 40)}"` };
    const days = [...new Set((Array.isArray(d.days) ? d.days : [0, 1, 2, 3, 4, 5, 6]).map(Number).filter((n) => n >= 0 && n <= 6))].sort();
    if (!days.length) return { error: "A daily rule needs at least one day" };
    daily.push({ time: d.time, days, program: str(d.program, 40) });
  }
  let auto = prev.auto || DEFAULT_CHANNEL.auto;
  if (input.auto !== undefined) {
    const blocks = [];
    for (const b of Array.isArray(input.auto?.blocks) ? input.auto.blocks.slice(0, 48) : []) {
      const name = str(b?.name, 60), id = str(b?.id, 40);
      if (!name) return { error: "Every block needs a name" };
      if (!ID.test(id) || blocks.some((x) => x.id === id)) return { error: `Block "${name}" has a missing, invalid or repeated id` };
      if (!HHMM.test(String(b.from || "")) || !HHMM.test(String(b.to || ""))) return { error: `Block "${name}" needs its times as HH:MM` };
      const days = [...new Set((Array.isArray(b.days) ? b.days : [0, 1, 2, 3, 4, 5, 6]).map(Number).filter((n) => n >= 0 && n <= 6))].sort();
      const categories = [...new Set((Array.isArray(b.categories) ? b.categories : []).map((c) => str(c, 40)).filter(Boolean))].slice(0, 20);
      if (!days.length) return { error: `Block "${name}" needs at least one day` };
      const chart = CHARTS[b.chart] ? b.chart : ""; // today's songs of that chart, the categories only until there are any
      if (!categories.length && !chart) return { error: `Block "${name}" needs at least one category` };
      blocks.push({ id, name, description: str(b.description, 300), from: String(b.from), to: String(b.to), days, categories, chart,
        rest: chart || !b.whole ? [] : [...new Set((Array.isArray(b.rest) ? b.rest : []).map((c) => str(c, 40)).filter(Boolean))].slice(0, 20), whole: !chart && !!b.whole, serial: !chart && !!b.whole && !!b.serial, open: !chart && !!b.whole && !!b.open, // songs fill their whole block
        max: chart ? 0 : Math.min(12, Math.max(0, Math.round(Number(b.max)) || 0)) });
    }
    auto = { on: !!input.auto?.on, blocks };
  }
  const filler = (Array.isArray(input.filler) ? input.filler : []).map((x) => str(x, 40)).filter(known).slice(0, 200);
  const tz = Math.round(Number(input.tz_offset_min ?? prev.tz_offset_min));
  return {
    cfg: {
      name: str(input.name, 40) || "ONCE",
      tagline: str(input.tagline, 120),
      tz_offset_min: tz >= -720 && tz <= 840 ? tz : 480,
      programs, slots, daily, auto, filler,
      has_logo: !!prev.has_logo,
      updated_at: new Date().toISOString(),
    },
  };
}

/** Daily-rule occurrences that may cover [t] (yesterday's and today's local dates). */
function dailyAt(cfg, t, byId) {
  const off = cfg.tz_offset_min * 60_000;
  const out = [];
  const localMidnight = Math.floor((t + off) / DAY) * DAY - off;
  for (const mid of [localMidnight - DAY, localMidnight, localMidnight + DAY]) {
    const dow = new Date(mid + off).getUTCDay();
    for (const r of cfg.daily) {
      if (!r.days.includes(dow)) continue;
      const [h, m] = r.time.split(":").map(Number);
      const start = mid + (h * 60 + m) * 60_000;
      const p = byId.get(r.program);
      if (p) out.push({ start, program: p });
    }
  }
  return out;
}

const idMaps = new WeakMap(); // programmes -> by id, for the thousands of them a guide goes through
function byIdOf(cfg) {
  let m = idMaps.get(cfg.programs);
  if (!m) idMaps.set(cfg.programs, m = new Map(cfg.programs.map((p) => [p.id, p])));
  return m;
}

/** What plays at [t] (ms): { program, start, end } or null (TVs then show the ONCE intro loop).
 *  One-off slots win over daily rules, those over the automatic line-up, and that over the filler loop. */
export function onAir(cfg, t) {
  const byId = byIdOf(cfg);
  const cands = [];
  for (const s of cfg.slots) { const p = byId.get(s.program); if (p) cands.push({ start: Date.parse(s.start), program: p, rank: 2 }); }
  for (const d of dailyAt(cfg, t, byId)) cands.push({ ...d, rank: 1 });
  let best = null;
  for (const c of cands) {
    const end = c.start + c.program.duration * 1000;
    if (c.start <= t && t < end && (!best || c.rank > best.rank || (c.rank === best.rank && c.start > best.start))) best = { ...c, end };
  }
  if (best) return partsOf(best.program, best.start).find((r) => t < r.end) || { program: best.program, start: best.start, end: best.end };
  const a = autoAt(cfg, t);
  if (a) {
    const nextScheduled = cands.reduce((m, c) => (c.start > t && c.start < m ? c.start : m), Infinity);
    return { ...a, end: Math.min(a.end, nextScheduled) };
  }
  const loop = cfg.filler.map((id) => byId.get(id)).filter(Boolean);
  const total = loop.reduce((s, p) => s + p.duration * 1000, 0);
  if (!total) return null;
  let pos = ((t % total) + total) % total;
  for (const p of loop) {
    const d = p.duration * 1000;
    if (pos < d) {
      const start = t - pos;
      // a filler item ends early when a scheduled programme starts
      const nextScheduled = cands.map((c) => c.start).filter((s) => s > t).sort((a, b) => a - b)[0];
      return { program: p, start, end: Math.min(start + d, nextScheduled ?? Infinity), filler: true };
    }
    pos -= d;
  }
  return null;
}

/** The guide from [from] for [hours]: consecutive entries, gaps shown as the ONCE intro. */
export function guide(cfg, from, hours = 24, max = 300) {
  const out = [];
  let t = from;
  const until = from + hours * 3_600_000;
  while (t < until && out.length < max) {
    const a = onAir(cfg, t);
    if (a) {
      out.push({ program: a.program, start: a.start, end: a.end, block: a.block });
      t = Math.max(a.end, t + 1000);
    } else {
      // nothing until the next scheduled start
      const next = guideNextStart(cfg, t, until);
      out.push({ program: null, start: t, end: next });
      t = next;
    }
  }
  return out;
}

/** What really plays (pace000.mjs): the line-up with every video to its end. Without the automatic line-up, the plan as it is. */
export function paced(cfg, from, hours = 24, max = 300) {
  if (!cfg.auto?.on) return guide(cfg, from, hours, max);
  return running(cfg, from, hours, (mid) => guide(cfg, mid, 24, 40_000), (row) => kindOf(cfg, row), cfg.music?.id || []).slice(0, max);
}
export function playing(cfg, t) {
  if (!cfg.auto?.on) return onAir(cfg, t);
  const r = paced(cfg, t, 1 / 3600)[0];
  return r?.program && r.start <= t ? r : null;
}

function guideNextStart(cfg, t, until) {
  const byId = byIdOf(cfg);
  let next = until;
  for (const s of cfg.slots) { const st = Date.parse(s.start); if (st > t && st < next && byId.has(s.program)) next = st; }
  for (let d = t; d < until; d += DAY) for (const o of dailyAt(cfg, d, byId)) if (o.start > t && o.start < next) next = o.start;
  return next;
}

const xml = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
const xmltvTime = (ms, offMin) => {
  const d = new Date(ms + offMin * 60_000);
  const p = (n) => String(n).padStart(2, "0");
  const sign = offMin >= 0 ? "+" : "-", a = Math.abs(offMin);
  return `${d.getUTCFullYear()}${p(d.getUTCMonth() + 1)}${p(d.getUTCDate())}${p(d.getUTCHours())}${p(d.getUTCMinutes())}${p(d.getUTCSeconds())} ${sign}${p(Math.floor(a / 60))}${p(a % 60)}`;
};

export function toXmltv(cfg, entries, logoUrl) {
  const id = "once.000";
  let s = `<?xml version="1.0" encoding="UTF-8"?>\n<tv generator-info-name="ONCE">\n  <channel id="${id}"><display-name>${xml(cfg.name)}</display-name>`;
  if (logoUrl) s += `<icon src="${xml(logoUrl)}"/>`;
  s += "</channel>\n";
  for (const e of grouped(entries)) {
    const title = e.title || cfg.name;
    s += `  <programme start="${xmltvTime(e.start, cfg.tz_offset_min)}" stop="${xmltvTime(e.end, cfg.tz_offset_min)}" channel="${id}"><title>${xml(title)}</title>`;
    if (e.description) s += `<desc>${xml(e.description)}</desc>`;
    if (e.category) s += `<category>${xml(e.category)}</category>`;
    s += "</programme>\n";
  }
  return s + "</tv>\n";
}

/** A programme for the apps. A relayed channel goes by its block's name ("K-Pop ON"), with its own name in the description. */
const publicItem = (p, block) => p && ({ id: p.id, title: (p.live && block?.name) || p.title, description: p.description || (p.live && block?.name ? p.title : ""), category: p.category, poster: p.poster, source: p.source || (p.live ? p.title : ""), ...(p.live ? { live: true } : {}), ...(p.promo ? { promo: true, ...(p.part ? { part: p.part } : {}) } : {}) });

export function createChannel000({ dataDir, token = "", now = () => Date.now(), youtubeKey = "", fetchImpl = fetch } = {}) {
  const enabled = !!dataDir;
  const tokenHash = token ? createHash("sha256").update(token).digest() : null;
  const failures = new RateWindow(10, 15 * 60_000); // wrong keys per address
  const blocked = new Map(); // address -> blocked until (ms)
  const file = enabled ? join(dataDir, "channel000.json") : "";
  const logoFile = enabled ? join(dataDir, "channel000-logo") : "";
  if (enabled && !existsSync(dataDir)) mkdirSync(dataDir, { recursive: true });

  let cfg = { ...DEFAULT_CHANNEL };
  if (enabled && existsSync(file)) {
    try { cfg = { ...DEFAULT_CHANNEL, ...JSON.parse(readFileSync(file, "utf8")) }; } catch { /* keep the default */ }
  }
  // Playlists ONCE Studio fetched on the studio Mac, for hosts that refuse this server (datacenter blocks)
  const hlsFile = enabled ? join(dataDir, "channel000-hls.json") : "";
  let hlsCache = {};
  if (enabled && existsSync(hlsFile)) { try { hlsCache = JSON.parse(readFileSync(hlsFile, "utf8")); } catch { /* none */ } }
  // Today's songs for the blocks that follow a chart (music000.mjs)
  const musicFile = enabled ? join(dataDir, "channel000-music.json") : "";
  let music = { at: 0, songs: {}, found: {} }, musicTried = 0, musicBusy = false;
  if (enabled && existsSync(musicFile)) { try { music = { ...music, ...JSON.parse(readFileSync(musicFile, "utf8")) }; } catch { /* asked for again */ } }
  let view = { cfg: null, songs: null, all: null };
  /** The programming with today's songs in it: the same object until either changes. */
  const air = () => {
    if (view.cfg !== cfg || view.songs !== music.songs) view = { cfg, songs: music.songs, all: { ...cfg, music: music.songs } };
    return view.all;
  };
  /** New songs once a day, never in the middle of a block that is playing them (every TV is at the same second of a song). */
  async function refreshMusic(force = false) {
    const t = now(), charts = cfg.auto?.on ? [...new Set(cfg.auto.blocks.map((b) => b.chart).filter(Boolean))] : [];
    if (!enabled || !youtubeKey || !charts.length || musicBusy) return false;
    const missing = charts.some((c) => !music.songs[c]?.length), on = playing(air(), t), chart = on?.block?.chart;
    // new songs move the rest of that day's running order: while the test card is on, or else when they are very old
    if (!force && (t - musicTried < 3_600_000 || music.songs[chart]?.length || (!missing && t - music.at < (on?.program.live ? 12 : 34) * 3_600_000))) return false;
    musicBusy = true; musicTried = t;
    try {
      const { error, ...fresh } = await fetchMusic(charts, music, { key: youtubeKey, fetchImpl, now: t });
      music = fresh;
      writeFileSync(musicFile, JSON.stringify(music), { mode: 0o600 });
      if (error) throw new Error(error);
      return true;
    } catch (e) { console.warn(`[channel000] music: ${e.message}`); return false; } finally { musicBusy = false; }
  }

  const save = () => {
    const tmp = file + ".tmp";
    writeFileSync(tmp, JSON.stringify(cfg), { mode: 0o600 });
    renameSync(tmp, file);
  };

  function authorized(req) {
    if (!tokenHash) return false;
    const m = /^Bearer\s+(.+)$/.exec(String(req.headers.authorization || ""));
    if (!m) return false;
    return timingSafeEqual(createHash("sha256").update(m[1].trim()).digest(), tokenHash);
  }

  function readBody(req, limit) {
    return new Promise((resolve, reject) => {
      const chunks = []; let n = 0;
      req.on("data", (c) => { n += c.length; if (n <= limit) return chunks.push(c);
        chunks.length = 0; reject(new Error("too large")); if (n > limit * 4) req.destroy(); }); // the rest is read and dropped, so the 413 reaches the sender
      req.on("end", () => resolve(Buffer.concat(chunks)));
      req.on("error", reject);
    });
  }

  function send(res, code, body, headers = {}) {
    const json = typeof body === "string" ? body : JSON.stringify(body);
    res.writeHead(code, { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", ...headers });
    res.end(json);
  }

  /** The coming day as people read it: blocks and films, not every song. Worked out at most once a minute. */
  let day = { cfg: null, at: 0, rows: [] };
  function schedule(t) {
    const cfg = air();
    if (day.cfg !== cfg || t - day.at > 60_000 || t < day.at) {
      day = { cfg, at: t, rows: grouped(paced(cfg, t, 24, 20_000)).map((e) => ({ title: e.title || cfg.name, gap: !e.title, description: e.description, category: e.category,
        poster: e.poster, program: e.program?.id ?? null, start: new Date(e.start).toISOString(), end: new Date(e.end).toISOString() })) };
    }
    return day.rows;
  }

  function snapshot(base) {
    const t = now(), cfg = air();
    const a = playing(cfg, t);
    const next = paced(cfg, a ? a.end : t, 12, 12);
    return {
      name: cfg.name,
      number: "000",
      tagline: cfg.tagline,
      logo_url: cfg.has_logo ? `${base}/api/public/channel000/logo?v=${encodeURIComponent(cfg.updated_at || "")}` : "",
      server_time: new Date(t).toISOString(),
      now: a ? { ...publicItem(a.program, a.block), url: a.program.url, start: new Date(a.start).toISOString(), end: new Date(a.end).toISOString(),
        offset: a.program.live ? 0 : Math.max(0, Math.floor((t - a.start) / 1000)), block: a.block?.name || "" } : null,
      // promos stay in: an app that cannot reach us follows this list by the clock
      next: next.filter((e) => e.program).slice(0, 8).map((e) => ({ ...publicItem(e.program, e.block), ...(e.program.promo ? { title: e.program.title.replace(/^(Segera|Lanjut): /, "") } : {}), url: e.program.url,
        start: new Date(e.start).toISOString(), end: new Date(e.end).toISOString() })),
      schedule: schedule(t).filter((e) => !e.gap && Date.parse(e.end) > t).slice(0, 16),
      updated_at: cfg.updated_at,
    };
  }

  /** A playlist may pass through only if it sits under a scheduled programme's folder (no open proxy). */
  function allowed(u) {
    const href = (x, base) => { try { return new URL(x, base).href; } catch { return null; } }; // parsed: the host always counts, and ".." is resolved
    const asked = /^https?:\/\//i.test(u) && href(u);
    return !!asked && cfg.programs.some((p) => [p, ...(p.parts || [])].some(({ url }) => { const folder = url && !isYouTube(url) && href(".", url); return folder && asked.startsWith(folder); }));
  }

  /** What the stream writes in its picture. */
  function caption() {
    const t = now(), rows = schedule(t).filter((e) => Date.parse(e.end) > t), on = rows[0], a = playing(air(), t);
    const next = rows.find((e) => !e.gap && Date.parse(e.start) > t);
    const at = (iso) => new Date(Date.parse(iso) + cfg.tz_offset_min * 60_000).toISOString().slice(11, 16).replace(":", ".");
    return { title: on && !on.gap && Date.parse(on.start) <= t ? on.title : cfg.name, next: next ? `${at(next.start)} ${next.title}` : "", test: !a || isStream(a.program.url), tz: cfg.tz_offset_min };
  }
  const stream = enabled ? createStream({ dataDir, what: caption }) : null;

  /** Returns true when it answered the request. */
  async function handle(req, res, path, method, cors, base) {
    if (path === "/api/public/channel000/hls" && method === "GET") {
      const u = new URL(req.url, "http://x").searchParams.get("u") || "";
      if (!allowed(u)) { send(res, 403, { error: "Not a channel 000 programme" }, cors); return true; }
      let text = null, at = u;
      try {
        const r = await fetchImpl(u, { signal: AbortSignal.timeout(8000), redirect: "follow" });
        const t = await r.text();
        if (r.ok && t.length <= 2_000_000 && t.startsWith("#EXTM3U")) { text = t; at = r.url || u; }
      } catch { /* the studio's copy below */ }
      if (text == null && typeof hlsCache[u] === "string") text = hlsCache[u];
      if (text == null) { send(res, 502, { error: "Programme playlist unavailable" }, cors); return true; }
      res.writeHead(200, { "Content-Type": "application/vnd.apple.mpegurl", "Cache-Control": "public, max-age=5", ...cors });
      res.end(rewritePlaylist(text, at, (x) => `${base}/api/public/channel000/hls?u=${encodeURIComponent(x)}`));
      return true;
    }
    if (path === "/api/public/channel000" && method === "GET") {
      send(res, 200, snapshot(base), { ...cors, "Cache-Control": "public, max-age=15" });
      return true;
    }
    if (path === "/api/public/channel000.m3u" && method === "GET") {
      if (!stream?.running) { send(res, 404, { error: "The stream is off" }, cors); return true; }
      res.writeHead(200, { "Content-Type": "audio/x-mpegurl; charset=utf-8", "Cache-Control": "public, max-age=300", ...cors });
      res.end(playlist(base, cfg.name, cfg.has_logo ? `${base}/api/public/channel000/logo` : ""));
      return true;
    }
    const part = /^\/api\/public\/channel000\/(?:live\/)?(live\.m3u8|s\d+\.ts)$/.exec(path);
    if (part && method === "GET") {
      const f = stream?.file(part[1]);
      if (!f) { send(res, 404, { error: "Not on air" }, cors); return true; }
      res.writeHead(200, { "Content-Type": f.type, "Cache-Control": f.cache, ...cors });
      res.end(f.body);
      return true;
    }
    if (path === "/api/public/channel000/epg.xml" && method === "GET") {
      const logo = cfg.has_logo ? `${base}/api/public/channel000/logo` : "";
      res.writeHead(200, { "Content-Type": "application/xml; charset=utf-8", "Cache-Control": "public, max-age=300", ...cors });
      res.end(toXmltv(cfg, paced(air(), now() - 3_600_000, 49, 40_000), logo));
      return true;
    }
    if (path === "/api/public/channel000/logo" && method === "GET") {
      if (!cfg.has_logo || !existsSync(logoFile)) { send(res, 404, { error: "No logo" }, cors); return true; }
      const b = readFileSync(logoFile);
      const type = b[0] === 0x89 ? "image/png" : b[0] === 0xff ? "image/jpeg" : "image/webp";
      res.writeHead(200, { "Content-Type": type, "Cache-Control": "public, max-age=3600", ...cors });
      res.end(b);
      return true;
    }
    if (!path.startsWith("/api/studio/channel000")) return false;

    // ONCE Studio: the key or nothing
    const ip = clientIp(req);
    if (!tokenHash || !enabled) { send(res, 404, { error: "Not found" }); return true; }
    if ((blocked.get(ip) || 0) > Date.now()) { send(res, 429, { error: "Too many wrong keys, try again later" }); return true; }
    if (!authorized(req)) {
      if (!failures.hit(ip)) { blocked.set(ip, Date.now() + 15 * 60_000); failures.clear(ip); }
      send(res, 401, { error: "Wrong or missing studio key" });
      return true;
    }

    return edit(req, res, path.slice("/api/studio/channel000".length), method, {}, base);
  }

  /** The web admin's way in: app.mjs has already checked the admin session. [audit] notes who changed what. */
  async function admin(req, res, rest, method, cors, base, audit = () => {}) {
    if (!enabled) { send(res, 503, { error: "Channel 000 has no data folder on this server" }, cors); return true; }
    return edit(req, res, rest, method, cors, base, audit);
  }

  /** Reading and changing the programming, the same for ONCE Studio and the web admin. Always answers. */
  async function edit(req, res, rest, method, cors, base, audit = () => {}) {
    const reply = (code, body) => { send(res, code, body, cors); return true; };
    if (rest === "" && method === "GET") {
      return reply(200, { ...cfg, preview: snapshot(base), guide: schedule(now()),
        music: { ready: !!youtubeKey, at: music.at ? new Date(music.at).toISOString() : null, songs: Object.fromEntries(Object.keys(CHARTS).map((c) => [c, (music.songs[c] || []).map((s) => ({ id: s.id, title: s.title, url: s.url }))])) } });
    }
    if (rest === "" && method === "PUT") {
      let input, body;
      try { body = await readBody(req, 8_000_000); } catch { return reply(413, { error: "The channel is larger than 8 MB" }); }
      try { input = JSON.parse(body.toString("utf8")); } catch { return reply(400, { error: "Invalid JSON" }); }
      // the web admin and ONCE Studio may both be open: an editor that says which version it started from never undoes the other's work
      if (input && input.base_updated_at !== undefined && (input.base_updated_at || null) !== (cfg.updated_at || null)) {
        return reply(409, { error: "The channel was changed somewhere else since you opened it", updated_at: cfg.updated_at });
      }
      const r = sanitizeChannel(input, cfg);
      if (r.error) return reply(400, { error: r.error });
      cfg = r.cfg; save(); refreshMusic();
      audit("channel000_updated", `${cfg.programs.length} programmes, ${cfg.daily.length} weekly, ${cfg.slots.length} one-off, ${cfg.filler.length} filler, automatic ${cfg.auto.on ? `on with ${cfg.auto.blocks.length} blocks` : "off"}`);
      return reply(200, { ok: true, updated_at: cfg.updated_at, preview: snapshot(base) });
    }
    if (rest === "/hls" && method === "PUT") {
      let lists;
      try { lists = JSON.parse((await readBody(req, 5_000_000)).toString("utf8")).lists || {}; } catch { return reply(400, { error: "Invalid JSON" }); }
      const keep = {};
      for (const [u, t] of Object.entries(lists)) if (allowed(u) && typeof t === "string" && t.startsWith("#EXTM3U") && t.length <= 2_000_000) keep[u] = t;
      hlsCache = keep;
      writeFileSync(hlsFile, JSON.stringify(hlsCache), { mode: 0o600 });
      return reply(200, { ok: true, lists: Object.keys(keep).length });
    }
    if (rest === "/logo" && method === "PUT") {
      let b;
      try { b = await readBody(req, 512 * 1024); } catch { return reply(413, { error: "Logo must be 512 KB or less" }); }
      const png = b[0] === 0x89 && b[1] === 0x50, jpg = b[0] === 0xff && b[1] === 0xd8, webp = b.slice(8, 12).toString() === "WEBP";
      if (!png && !jpg && !webp) return reply(400, { error: "Logo must be PNG, JPEG or WebP" });
      writeFileSync(logoFile, b, { mode: 0o600 });
      cfg = { ...cfg, has_logo: true, updated_at: new Date().toISOString() }; save();
      audit("channel000_logo", `${b.length} bytes`);
      return reply(200, { ok: true, updated_at: cfg.updated_at });
    }
    if (rest === "/logo" && method === "DELETE") {
      cfg = { ...cfg, has_logo: false, updated_at: new Date().toISOString() }; save();
      audit("channel000_logo", "removed");
      return reply(200, { ok: true, updated_at: cfg.updated_at });
    }
    return reply(404, { error: "Not found" });
  }

  return { handle, admin, enabled, refreshMusic, stream, get config() { return cfg; } };
}
