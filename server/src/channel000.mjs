// Channel 000: the ONCE channel's own broadcast, programmed from the private ONCE Studio app (macOS).
//  - TVs (public, read only): GET /api/public/channel000          name, logo, what is on now (with offset) and next
//                             GET /api/public/channel000/epg.xml  XMLTV guide for the next 48 h
//                             GET /api/public/channel000/logo     the channel logo
//  - ONCE Studio (Bearer CHANNEL000_TOKEN): GET/PUT /api/studio/channel000, PUT /api/studio/channel000/logo
// TVs play the scheduled file themselves from the right second, so every TV shows the same moment and the server
// never re-encodes video. Nothing scheduled: the filler loop; no filler either: TVs fall back to the ONCE intro loop.
// Hospitality's own Channel 0 is separate (hospitality.mjs).
import { createHash, timingSafeEqual } from "node:crypto";
import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { join } from "node:path";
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
  programs: [], // {id, title, description, category, url, duration (s), poster}
  slots: [], // one-off: {start (ISO), program}
  daily: [], // recurring: {time "HH:MM", days [0..6, 0 = Sunday], program}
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
  for (const p of Array.isArray(input.programs) ? input.programs.slice(0, 500) : []) {
    const id = str(p?.id, 40);
    const url = httpUrl(p?.url);
    const duration = Math.round(Number(p?.duration));
    if (!ID.test(id) || ids.has(id)) return { error: `Program id "${id}" is missing, invalid or used twice` };
    if (!url) return { error: `Program "${id}" needs an http(s) video link` };
    if (!(duration >= 5 && duration <= 24 * 3600)) return { error: `Program "${id}" needs a duration between 5 s and 24 h` };
    ids.add(id);
    programs.push({ id, title: str(p.title, 120) || id, description: longStr(p.description, 1000), category: str(p.category, 40),
      url, duration, poster: httpUrl(p.poster) });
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
  const filler = (Array.isArray(input.filler) ? input.filler : []).map((x) => str(x, 40)).filter(known).slice(0, 200);
  const tz = Math.round(Number(input.tz_offset_min ?? prev.tz_offset_min));
  return {
    cfg: {
      name: str(input.name, 40) || "ONCE",
      tagline: str(input.tagline, 120),
      tz_offset_min: tz >= -720 && tz <= 840 ? tz : 480,
      programs, slots, daily, filler,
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

/** What plays at [t] (ms): { program, start, end } or null (TVs then show the ONCE intro loop).
 *  One-off slots win over daily rules; either wins over the filler loop. */
export function onAir(cfg, t) {
  const byId = new Map(cfg.programs.map((p) => [p.id, p]));
  const cands = [];
  for (const s of cfg.slots) { const p = byId.get(s.program); if (p) cands.push({ start: Date.parse(s.start), program: p, rank: 2 }); }
  for (const d of dailyAt(cfg, t, byId)) cands.push({ ...d, rank: 1 });
  let best = null;
  for (const c of cands) {
    const end = c.start + c.program.duration * 1000;
    if (c.start <= t && t < end && (!best || c.rank > best.rank || (c.rank === best.rank && c.start > best.start))) best = { ...c, end };
  }
  if (best) return { program: best.program, start: best.start, end: best.end };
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
      out.push({ program: a.program, start: a.start, end: a.end });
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

function guideNextStart(cfg, t, until) {
  const byId = new Map(cfg.programs.map((p) => [p.id, p]));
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
  for (const e of entries) {
    const title = e.program ? e.program.title : cfg.name;
    s += `  <programme start="${xmltvTime(e.start, cfg.tz_offset_min)}" stop="${xmltvTime(e.end, cfg.tz_offset_min)}" channel="${id}"><title>${xml(title)}</title>`;
    if (e.program?.description) s += `<desc>${xml(e.program.description)}</desc>`;
    if (e.program?.category) s += `<category>${xml(e.program.category)}</category>`;
    s += "</programme>\n";
  }
  return s + "</tv>\n";
}

const publicItem = (p) => p && ({ id: p.id, title: p.title, description: p.description, category: p.category, poster: p.poster });

export function createChannel000({ dataDir, token = "", now = () => Date.now() } = {}) {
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
      req.on("data", (c) => { n += c.length; if (n > limit) { reject(new Error("too large")); req.destroy(); } else chunks.push(c); });
      req.on("end", () => resolve(Buffer.concat(chunks)));
      req.on("error", reject);
    });
  }

  function send(res, code, body, headers = {}) {
    const json = typeof body === "string" ? body : JSON.stringify(body);
    res.writeHead(code, { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", ...headers });
    res.end(json);
  }

  function snapshot(base) {
    const t = now();
    const a = onAir(cfg, t);
    const next = guide(cfg, a ? a.end : t, 12, 8);
    return {
      name: cfg.name,
      number: "000",
      tagline: cfg.tagline,
      logo_url: cfg.has_logo ? `${base}/api/public/channel000/logo?v=${encodeURIComponent(cfg.updated_at || "")}` : "",
      server_time: new Date(t).toISOString(),
      now: a ? { ...publicItem(a.program), url: a.program.url, start: new Date(a.start).toISOString(), end: new Date(a.end).toISOString(),
        offset: Math.max(0, Math.floor((t - a.start) / 1000)) } : null,
      next: next.filter((e) => e.program).slice(0, 6).map((e) => ({ ...publicItem(e.program), url: e.program.url,
        start: new Date(e.start).toISOString(), end: new Date(e.end).toISOString() })),
      updated_at: cfg.updated_at,
    };
  }

  /** A playlist may pass through only if it sits under a scheduled programme's folder (no open proxy). */
  function allowed(u) {
    if (!/^https?:\/\//i.test(u)) return false;
    return cfg.programs.some((p) => p.url && u.startsWith(p.url.slice(0, p.url.lastIndexOf("/") + 1)));
  }

  /** Returns true when it answered the request. */
  async function handle(req, res, path, method, cors, base) {
    if (path === "/api/public/channel000/hls" && method === "GET") {
      const u = new URL(req.url, "http://x").searchParams.get("u") || "";
      if (!allowed(u)) { send(res, 403, { error: "Not a channel 000 programme" }, cors); return true; }
      let text = null, at = u;
      try {
        const r = await fetch(u, { signal: AbortSignal.timeout(8000), redirect: "follow" });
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
    if (path === "/api/public/channel000/epg.xml" && method === "GET") {
      const logo = cfg.has_logo ? `${base}/api/public/channel000/logo` : "";
      res.writeHead(200, { "Content-Type": "application/xml; charset=utf-8", "Cache-Control": "public, max-age=300", ...cors });
      res.end(toXmltv(cfg, guide(cfg, now() - 3_600_000, 49), logo));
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

    if (path === "/api/studio/channel000" && method === "GET") {
      send(res, 200, { ...cfg, preview: snapshot(base), guide: guide(cfg, now(), 24, 100).map((e) => ({
        program: e.program?.id ?? null, title: e.program?.title ?? cfg.name, start: new Date(e.start).toISOString(), end: new Date(e.end).toISOString() })) });
      return true;
    }
    if (path === "/api/studio/channel000" && method === "PUT") {
      let input;
      try { input = JSON.parse((await readBody(req, 2_000_000)).toString("utf8")); } catch { send(res, 400, { error: "Invalid JSON" }); return true; }
      const r = sanitizeChannel(input, cfg);
      if (r.error) { send(res, 400, { error: r.error }); return true; }
      cfg = r.cfg; save();
      send(res, 200, { ok: true, updated_at: cfg.updated_at, preview: snapshot(base) });
      return true;
    }
    if (path === "/api/studio/channel000/hls" && method === "PUT") {
      let lists;
      try { lists = JSON.parse((await readBody(req, 5_000_000)).toString("utf8")).lists || {}; } catch { send(res, 400, { error: "Invalid JSON" }); return true; }
      const keep = {};
      for (const [u, t] of Object.entries(lists)) if (allowed(u) && typeof t === "string" && t.startsWith("#EXTM3U") && t.length <= 2_000_000) keep[u] = t;
      hlsCache = keep;
      writeFileSync(hlsFile, JSON.stringify(hlsCache), { mode: 0o600 });
      send(res, 200, { ok: true, lists: Object.keys(keep).length });
      return true;
    }
    if (path === "/api/studio/channel000/logo" && method === "PUT") {
      let b;
      try { b = await readBody(req, 512 * 1024); } catch { send(res, 413, { error: "Logo must be 512 KB or less" }); return true; }
      const png = b[0] === 0x89 && b[1] === 0x50, jpg = b[0] === 0xff && b[1] === 0xd8, webp = b.slice(8, 12).toString() === "WEBP";
      if (!png && !jpg && !webp) { send(res, 400, { error: "Logo must be PNG, JPEG or WebP" }); return true; }
      writeFileSync(logoFile, b, { mode: 0o600 });
      cfg = { ...cfg, has_logo: true, updated_at: new Date().toISOString() }; save();
      send(res, 200, { ok: true });
      return true;
    }
    send(res, 404, { error: "Not found" });
    return true;
  }

  return { handle, enabled, get config() { return cfg; } };
}
