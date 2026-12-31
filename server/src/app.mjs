import { createTunnel } from "./tunnel.mjs";
import { createArcade } from "./arcade.mjs";
import { createMonitor } from "./monitor.mjs";
import { createHospitality } from "./hospitality.mjs";
import { createChannel000 } from "./channel000.mjs";
import { defaultFetchMatches, defaultFetchSports } from "./sports.mjs";
import { createDiscover } from "./discover.mjs";
import { clientIp, RateWindow } from "./net.mjs";
import { createDeviceAuth } from "./device-auth.mjs";
import { fetchProject as defaultFetchProject } from "./project.mjs";
import http from "node:http";
import { createHash, createHmac } from "node:crypto";
import { URL } from "node:url";
import {
  ackNotification,
  addAudit,
  createNotification,
  getConfig,
  getAnalytics,
  getFleetOverview,
  listAudit,
  listDevices,
  getDevice,
  ACTIVITY_KINDS,
  setActivity,
  clearActivity,
  purgeActivity,
  activityOf,
  listNotifications,
  notificationMatchesDevice,
  pendingNotificationsForDevice,
  recordUsage,
  setConfig,
  upsertDevice,
  VERSION_PLATFORMS,
  HOSPITALITY_APPS,
  REPORT_KINDS,
  insertReport,
  listReports,
  getReport,
  setReportStatus,
  deleteReport,
  getReportSummary,
} from "./db.mjs";
import {
  extractBearerOrCookie,
  issueAdminSession,
  LoginLimiter,
  resetAdminPassword,
  verifyAdminToken,
  verifyPassword,
} from "./auth.mjs";


/** The release page opens with a "which file do I download?" guide for people; the apps only want what changed,
 *  which follows the "## Apa yang baru" heading. Bodies without that heading (older releases) are kept whole. */
export function appNotes(body) {
  const text = String(body || "");
  const m = /^## Apa yang baru[^\n]*\n/m.exec(text);
  return m ? text.slice(m.index + m[0].length).trim() : text;
}
/** What the push about a new release says: the changelog's first line without its "**ONCE v4.1.0** ·" part. */
export function releaseHeadline(notes) {
  const line = String(notes || "").split("\n").map((l) => l.trim()).find((l) => /^\*\*ONCE v?[\d.]+\*\*/.test(l)) || "";
  return line.replace(/^\*\*ONCE v?[\d.]+\*\*\s*·?\s*/, "").replace(/\*\*/g, "").trim();
}

/** Build number of a released tag, so devices that already have it aren't told about it. 0 when unknown. */
async function defaultFetchVersionCode(tag) {
  const r = await fetch(`https://raw.githubusercontent.com/${GITHUB_REPO}/${encodeURIComponent(tag)}/gradle.properties`, { signal: AbortSignal.timeout(8000) });
  return r.ok ? Number(/^tahoe\.versionCode=(\d+)/m.exec(await r.text())?.[1] || 0) : 0;
}

async function defaultFetchChannels() {
  const r = await fetch(`https://raw.githubusercontent.com/${GITHUB_REPO}/main/data/health/channels.json`, { signal: AbortSignal.timeout(15_000) });
  if (!r.ok) throw new Error(`channel report HTTP ${r.status}`);
  return r.json();
}

const ALLOWED_ROLES = new Set(["tv_home", "phone_remote", "desktop"]);
const ALLOWED_PLATFORMS = new Set([
  "android_tv",
  "android_phone",
  "macos_intel",
  "macos_arm64",
  "windows",
  "linux",
  "webos",
  "tizen",
]);
const ALLOWED_KINDS = new Set(["info", "update", "warning", "urgent"]);
const GITHUB_REPO = "fk0u/once-home";
const MAX_BODY_BYTES = 64 * 1024;
const DEFAULT_PLAYLIST_URL = "https://iptv-org.github.io/iptv/countries/id.m3u";
const DHANY_PLAYLIST_URL = "https://raw.githubusercontent.com/dhasap/dhanytv/main/dhanytv.m3u";

/** Download counts of every GitHub release: total, per release and per file kind (TV, phone, desktop…). */
export async function defaultFetchDownloads() {
  const releases = [];
  for (let page = 1; page <= 5; page++) {
    const r = await fetch(`https://api.github.com/repos/${GITHUB_REPO}/releases?per_page=100&page=${page}`, {
      headers: { Accept: "application/vnd.github+json", "User-Agent": "ONCE-ControlPlane" },
      signal: AbortSignal.timeout(15_000),
    });
    if (!r.ok) throw new Error(`GitHub ${r.status}`);
    const list = await r.json();
    releases.push(...list);
    if (list.length < 100) break;
  }
  return summarizeDownloads(releases);
}

/** Groups a release file into what people would call it. */
export function assetKind(name) {
  const n = String(name).toLowerCase();
  if (n.endsWith(".sha256") || n === "sha256sums" || n.endsWith(".txt")) return "Checksum"; // counted, so the total equals GitHub's own
  if (n.includes("live") && n.endsWith(".apk")) return "Live TV (APK)";
  if (n.includes("hospitality")) return "Hospitality (APK)";
  if (n.includes("phone") || n.includes("companion") || n.includes("mobile")) return "Phone (APK)";
  if (n.endsWith(".apk")) return "Android TV (APK)";
  if (n.endsWith(".ipk")) return "LG webOS";
  if (n.endsWith(".dmg")) return "macOS";
  if (n.endsWith(".msi") || n.endsWith(".exe")) return "Windows";
  if (n.endsWith(".deb") || n.endsWith(".appimage") || n.endsWith(".rpm")) return "Linux";
  if (n.endsWith(".zip")) return "TV Suite (zip)";
  return "Other";
}

export function summarizeDownloads(releases) {
  let total = 0;
  const byKind = {}, byRelease = [];
  for (const rel of releases || []) {
    if (rel.draft) continue;
    let relTotal = 0;
    for (const a of rel.assets || []) {
      const kind = assetKind(a.name);
      const c = Number(a.download_count) || 0;
      relTotal += c; byKind[kind] = (byKind[kind] || 0) + c;
    }
    total += relTotal;
    byRelease.push({ tag: String(rel.tag_name || ""), date: String(rel.published_at || "").slice(0, 10), downloads: relTotal });
  }
  return {
    total,
    by_kind: Object.entries(byKind).map(([kind, downloads]) => ({ kind, downloads })).sort((a, b) => (a.kind === "Checksum") - (b.kind === "Checksum") || b.downloads - a.downloads), // apps first
    by_release: byRelease.slice(0, 30),
  };
}

function sanitizeStr(v, max = 160) {
  return String(v ?? "").replace(/[\u0000-\u001F\u007F]/g, " ").trim().slice(0, max);
}

function safeActionUrl(v) {
  const s = String(v ?? "").trim();
  if (!s) return "";
  try {
    const u = new URL(s);
    return u.protocol === "https:" || u.protocol === "http:" ? u.toString().slice(0, 500) : "";
  } catch {
    return "";
  }
}

/** Keeps `stream` only when it is a plain https URL whose host the admin has not blocked. */
/** Trans TV and Trans7 at this address are only a 160x90 picture. The TV and phone apps 4.1.0 and 4.1.1 play it before the
 *  station's own 720p player; without it they open that player. Older versions and the desktop have no such player and keep it. */
const THUMBNAILS = ["transtv", "trans7"].map((c) => `https://dsgtq5sngxkde.cloudfront.net/${c}/index.m3u8`);
export function overridesFor(overrides, dev) {
  if (!["tv_home", "phone_remote"].includes(dev?.app_role) || !/^4\.1\.[01](-|$)/.test(dev.app_version || "")) return overrides;
  return { ...overrides, blocked_urls: [...new Set([...(overrides.blocked_urls || []), ...THUMBNAILS])] };
}

export function withPlayableStream(c, blockedHosts = []) {
  const stream = typeof c.stream === "string" ? c.stream : "";
  let host = "";
  try {
    host = stream ? new URL(stream).hostname.toLowerCase() : "";
  } catch {
    host = "";
  }
  const blocked = (blockedHosts || []).some((b) => host === b || host.endsWith("." + b));
  return { ...c, stream: host && stream.startsWith("https://") && !c.drm && !blocked ? stream : "" };
}

function parseChecksums(text) {
  const map = {};
  for (const raw of String(text || "").split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith("#")) continue;
    const m = line.match(/^([a-fA-F0-9]{64})\s+\*?(.+)$/);
    if (m) map[m[2].trim()] = m[1].toLowerCase();
  }
  return map;
}

export function parseM3uSummary(text, sourceName, maxItems = 250) {
  const out = [];
  let pendingName = "";
  let pendingGroup = "Lainnya";
  let pendingLogo = "";
  let pendingDrm = false;
  for (const raw of String(text || "").split(/\r?\n/)) {
    const line = raw.trim();
    if (!line) continue;
    if (line.startsWith("#EXTINF:")) {
      pendingName = sanitizeStr(line.substring(line.lastIndexOf(",") + 1), 80);
      const gm = line.match(/group-title="([^"]*)"/i);
      pendingGroup = gm ? sanitizeStr(gm[1], 48) || "Umum" : "Umum";
      const lm = line.match(/tvg-logo="([^"]*)"/i);
      pendingLogo = lm ? safeActionUrl(lm[1]) : "";
      pendingDrm = false;
    } else if (line.startsWith("#KODIPROP:") && /license_type|license_key/i.test(line)) {
      pendingDrm = true;
    } else if (line.startsWith("#EXTGRP:")) {
      pendingGroup = sanitizeStr(line.slice(8), 48) || pendingGroup;
    } else if (!line.startsWith("#")) {
      const url = safeActionUrl(line);
      if (url && pendingName) {
        const format = /\.mpd(\?|$)/i.test(url) ? "DASH" : "HLS";
        out.push({
          name: pendingName,
          group: pendingGroup,
          logo: pendingLogo,
          format,
          drm: pendingDrm,
          source: sourceName,
          // the web player (/watch) can only play plain HLS over https (no DRM, no mixed content)
          stream: format === "HLS" && !pendingDrm && url.startsWith("https://") ? url : "",
        });
        if (out.length >= maxItems) break;
      }
      pendingName = "";
      pendingGroup = "Umum";
      pendingLogo = "";
      pendingDrm = false;
    }
  }
  return out;
}

async function defaultFetchRelease() {
  const relRes = await fetch(`https://api.github.com/repos/${GITHUB_REPO}/releases/latest`, {
    headers: { Accept: "application/vnd.github+json", "User-Agent": "TahoeTV-ControlPlane" },
    signal: AbortSignal.timeout(8000),
  });
  if (!relRes.ok) throw new Error(`GitHub HTTP ${relRes.status}`);
  const rel = await relRes.json();
  const rawAssets = Array.isArray(rel.assets) ? rel.assets : [];
  let checksums = {};
  const sumsAsset = rawAssets.find((a) => a.name === "SHA256SUMS");
  if (sumsAsset?.browser_download_url) {
    try {
      const sumRes = await fetch(sumsAsset.browser_download_url, {
        headers: { "User-Agent": "TahoeTV-ControlPlane" },
        signal: AbortSignal.timeout(8000),
      });
      if (sumRes.ok) checksums = parseChecksums(await sumRes.text());
    } catch {
      /* optional checksum fetch */
    }
  }
  const assets = rawAssets.map((a) => ({
    name: a.name,
    url: a.browser_download_url,
    size: Number(a.size || 0),
    sha256: checksums[a.name] || null,
  }));
  return {
    version: String(rel.tag_name || "").replace(/^v/, ""),
    tag_name: rel.tag_name || "",
    notes: appNotes(rel.body),
    page: String(rel.html_url || `https://github.com/${GITHUB_REPO}/releases`),
    date: String(rel.published_at || "").slice(0, 10),
    assets,
  };
}

async function defaultFetchChannelPreview() {
  const results = [];
  for (const [label, u] of [
    ["iptv-org Indonesia", DEFAULT_PLAYLIST_URL],
    ["dhanytv", DHANY_PLAYLIST_URL],
  ]) {
    try {
      const r = await fetch(u, {
        headers: { "User-Agent": "TahoeTV-Directory" },
        signal: AbortSignal.timeout(10_000),
      });
      if (r.ok) {
        const text = await r.text();
        results.push(...parseM3uSummary(text, label, 200));
      }
    } catch {
      /* tolerate partial upstream unavailability */
    }
  }
  const seen = new Set();
  const deduped = [];
  for (const item of results) {
    const k = item.name.toLowerCase();
    if (seen.has(k)) continue;
    seen.add(k);
    deduped.push(item);
  }
  return deduped;
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (c) => {
      total += c.length;
      if (total > MAX_BODY_BYTES) {
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(c);
    });
    req.on("end", () => {
      const raw = Buffer.concat(chunks).toString("utf8").trim();
      if (!raw) return resolve({});
      try {
        const parsed = JSON.parse(raw);
        if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
          reject(Object.assign(new Error("Expected JSON object"), { statusCode: 400 }));
          return;
        }
        resolve(parsed);
      } catch {
        reject(Object.assign(new Error("Invalid JSON"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}


function sendJson(res, status, data, extraHeaders = {}) {
  const body = Buffer.from(JSON.stringify(data));
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": body.length,
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    ...extraHeaders,
  });
  res.end(body);
}

/**
 * Creates the ONCE Control Plane HTTP + SSE server.
 */
/** Counts the real catalogue from iptv-org's stream index: a channel id looks like "RCTI.id", the suffix is its country. */
export function summarizeCatalog(streams) {
  const channels = new Set();
  const countries = new Set();
  for (const st of Array.isArray(streams) ? streams : []) {
    const id = typeof st?.channel === "string" ? st.channel : "";
    if (!id) continue;
    channels.add(id.split("@")[0]);
    const cc = id.split("@")[0].split(".").pop();
    if (/^[a-z]{2}$/i.test(cc)) countries.add(cc.toLowerCase());
  }
  return { channels: channels.size, countries: countries.size };
}

async function defaultFetchCatalog() {
  const res = await fetch("https://iptv-org.github.io/api/streams.json", { headers: { "User-Agent": "TahoeTV-ControlPlane" }, signal: AbortSignal.timeout(30_000) });
  if (!res.ok) throw new Error("streams index " + res.status);
  return summarizeCatalog(await res.json());
}

/** Popular on Netflix in Indonesia (TMDB, provider 8) and trending YouTube videos, interleaved; each source needs its key
 *  in the environment (TMDB_API_KEY, YOUTUBE_API_KEY) and is skipped without it. Images are public CDN URLs. */
export async function defaultFetchPosters(env = process.env, fetchImpl = fetch) {
  // Each source on its own, with a time limit: one slow or broken provider never hides the other
  const get = async (url) => {
    const r = await fetchImpl(url, { signal: AbortSignal.timeout(8000) });
    if (!r.ok) throw new Error(`HTTP ${r.status}`);
    return r.json();
  };
  const tmdb = async () => {
    if (!env.TMDB_API_KEY) return [];
    const j = await get(`https://api.themoviedb.org/3/discover/movie?api_key=${encodeURIComponent(env.TMDB_API_KEY)}&with_watch_providers=8&watch_region=ID&sort_by=popularity.desc&language=id-ID&page=1`);
    return (j.results || []).filter((m) => m.backdrop_path).map((m) => ({ id: `nf-${m.id}`, source: "netflix", title: String(m.title || m.name || ""),
      subtitle: String(m.release_date || "").slice(0, 4), image: `https://image.tmdb.org/t/p/w780${m.backdrop_path}` }));
  };
  const youtube = async () => {
    if (!env.YOUTUBE_API_KEY) return [];
    const j = await get(`https://www.googleapis.com/youtube/v3/videos?part=snippet&chart=mostPopular&regionCode=ID&maxResults=12&key=${encodeURIComponent(env.YOUTUBE_API_KEY)}`);
    const out = [];
    for (const v of j.items || []) {
      const t = v.snippet?.thumbnails || {};
      const img = (t.maxres || t.high || t.medium || {}).url;
      if (img) out.push({ id: `yt-${v.id}`, source: "youtube", video_id: v.id, title: String(v.snippet.title || ""), subtitle: String(v.snippet.channelTitle || ""), image: img });
    }
    return out;
  };
  const [a, b] = await Promise.allSettled([tmdb(), youtube()]);
  if (a.status === "rejected" && b.status === "rejected") throw a.reason;
  const nf = a.status === "fulfilled" ? a.value : [], yt = b.status === "fulfilled" ? b.value : [];
  const out = [];
  for (let i = 0; out.length < 12 && (i < nf.length || i < yt.length); i++) {
    if (i < nf.length) out.push(nf[i]);
    if (i < yt.length && out.length < 12) out.push(yt[i]);
  }
  return out;
}

export function createTahoeServer({
  db,
  sessionSecret,
  fetchRelease = defaultFetchRelease,
  fetchVersionCode = defaultFetchVersionCode,
  fetchChannels = defaultFetchChannels,
  watchChannels = false, // read the channel health report every 10 minutes (index.mjs turns it on)
  fetchChannelPreview = defaultFetchChannelPreview,
  fetchCatalog = defaultFetchCatalog,
  releaseTtlMs = 5 * 60_000,
  channelsTtlMs = 15 * 60_000,
  secureCookies = true,
  announceReleases = false, // push once about each new release (index.mjs turns it on)
  accounts = null,
  geo = null, // address → { city, country } (geo.mjs)
  fetchPosters = defaultFetchPosters,
  channel000 = createChannel000(), // index.mjs passes the data folder and CHANNEL000_TOKEN
  postersTtlMs = 6 * 60 * 60_000,
  fetchDownloads = defaultFetchDownloads,
  fetchProject = (prev) => defaultFetchProject(GITHUB_REPO, process.env.GITHUB_TOKEN || "", prev),
  downloadsTtlMs = 60 * 60_000,
  fetchSports = () => defaultFetchSports(),
  fetchMatches = null, // tests pass their own
  sportsTtlMs = 30 * 60_000,
  discover = createDiscover(),
  deviceAuthMode = "soft",
  deviceSecret = "",
}) {
  // Device tokens: a dedicated secret when given, otherwise one derived from the session secret (stable while that is).
  const deviceAuth = createDeviceAuth({
    db,
    secret: deviceSecret || createHmac("sha256", String(sessionSecret)).update("once-device-secret").digest("hex"),
    mode: deviceAuthMode,
  });
  /** Device registrations per address: a home registers a handful; a script inventing ids is stopped here. */
  const registerIp = new RateWindow(30, 60 * 60_000);
  /** Device calls per verified device id, on top of the per-address limits. Only calls with a valid token count, so
   *  nobody can spend another device's budget by sending its id without the token. */
  const perDevice = new RateWindow(240, 10 * 60_000);
  /** Runs the device check for a device route; sends the refusal and returns null when the call must stop. */
  function deviceGate(req, res, cors, claimedId) {
    const r = deviceAuth.check(req, claimedId);
    if (!r.allow) {
      sendJson(res, r.status, { error: r.error, reason: r.reason || "" }, cors);
      return null;
    }
    if (r.verified && !perDevice.hit(r.deviceId)) {
      sendJson(res, 429, { error: "Too many requests" }, { ...cors, "Retry-After": "600" });
      return null;
    }
    return r;
  }
  const limiter = new LoginLimiter();
  const sseClients = new Set();
  /** Devices with an open push connection, and since when. */
  const online = () => new Map([...sseClients].map((c) => [c.device?.device_id, c.since]));
  /** One push stream per device (a reconnect replaces the old one), and a ceiling for all of them. */
  const MAX_SSE = 5000;
  /** Heartbeats per address: a home with a few TVs and phones stays far below; a script inventing device ids does not. */
  const heartbeatIp = new RateWindow(120, 10 * 60_000);
  const activityIp = new RateWindow(300, 10 * 60_000);
  /** Crash and log reports per address (the per-device daily cap is in insertReport). */
  const reportIp = new RateWindow(30, 60 * 60_000);
  let projectCache = { at: 0, value: null };
  let projectInFlight = null;
  let projectRetryAt = 0;
  async function getCachedProject() {
    if (projectCache.value && Date.now() - projectCache.at < downloadsTtlMs) return projectCache.value;
    if (Date.now() < projectRetryAt) return projectCache.value;
    if (!projectInFlight) projectInFlight = (async () => {
      try { projectCache = { at: Date.now(), value: { ...(await fetchProject(projectCache.value)), updated_at: new Date().toISOString() } }; }
      catch (e) { console.error("GitHub project facts:", e.message); projectRetryAt = Date.now() + 10 * 60_000; /* keep the stale numbers */ } finally { projectInFlight = null; }
    })();
    await projectInFlight;
    return projectCache.value;
  }
  let downloadsCache = { at: 0, value: null };
  let downloadsRetryAt = 0;
  async function getCachedDownloads() {
    if (downloadsCache.value && Date.now() - downloadsCache.at < downloadsTtlMs) return downloadsCache.value;
    if (Date.now() < downloadsRetryAt) return downloadsCache.value; // GitHub failed lately: don't spend the rate limit
    try { downloadsCache = { at: Date.now(), value: { ...(await fetchDownloads()), updated_at: new Date().toISOString() } }; }
    catch { downloadsRetryAt = Date.now() + 10 * 60_000; /* keep the stale numbers */ }
    return downloadsCache.value;
  }
  function adminCookie(token) {
    const flags = [`tahoe_admin=${encodeURIComponent(token)}`, "Path=/", "HttpOnly", "SameSite=Strict", `Max-Age=${7 * 24 * 3600}`];
    if (secureCookies) flags.push("Secure");
    return flags.join("; ");
  }
  let releaseCache = { at: 0, value: null };
  let postersCache = { at: 0, value: null };
  let postersInFlight = null; // many TVs on a cold cache share one upstream refresh
  async function getCachedPosters() {
    const now = Date.now();
    if (postersCache.value && now - postersCache.at < postersTtlMs) return postersCache.value;
    if (!postersInFlight) {
      postersInFlight = (async () => {
        try {
          postersCache = { at: now, value: { items: await fetchPosters(), updated_at: new Date(now).toISOString() } };
        } catch {
          // keep the stale list
        } finally {
          postersInFlight = null;
        }
      })();
    }
    await postersInFlight;
    return postersCache.value;
  }
  let channelsCache = { at: 0, value: null };
  let sportsCache = { at: 0, value: null };
  let sportsInFlight = null; // the free source allows ~30 calls a minute: one refresh for every TV
  let sportsRetryAt = 0;
  const broadcasters = new Map(); // match id → who airs it, kept between refreshes
  const askMatches = fetchMatches ?? (() => defaultFetchMatches(fetch, 2500, broadcasters, Date.now(), () => sportsInFlight));
  let matchesCache = { at: 0, value: null }, matchesInFlight = null, matchesRetryAt = 0;
  /** Coming football matches and who airs them: refreshed every three hours, after the scores (both share the source's limit). */
  async function getCachedMatches() {
    const now = Date.now();
    if ((!matchesCache.value || now - matchesCache.at > 3 * 3_600_000) && now >= matchesRetryAt && !matchesInFlight) matchesInFlight = (async () => {
      try { await sportsInFlight; matchesCache = { at: Date.now(), value: { matches: await askMatches(), updated_at: new Date().toISOString() } }; }
      catch { matchesRetryAt = Date.now() + 10 * 60_000; /* keep what we had */ } finally { matchesInFlight = null; }
    })();
    if (!matchesCache.value && matchesInFlight) await Promise.race([matchesInFlight, new Promise((ok) => setTimeout(ok, 1500))]);
    return matchesCache.value;
  }
  async function getCachedSports() {
    const now = Date.now();
    if (sportsCache.value && now - sportsCache.at < sportsTtlMs) return sportsCache.value;
    if (now < sportsRetryAt) return sportsCache.value;
    if (!sportsInFlight) sportsInFlight = (async () => {
      try { sportsCache = { at: Date.now(), value: { games: await fetchSports(), updated_at: new Date().toISOString() } }; }
      catch { sportsRetryAt = Date.now() + 5 * 60_000; /* keep the stale games */ } finally { sportsInFlight = null; }
    })();
    // a cold cache takes ~35 s upstream: answer with what we have (or 503) instead of holding the TV that long
    if (!sportsCache.value) await Promise.race([sportsInFlight, new Promise((ok) => setTimeout(ok, 1500))]);
    return sportsCache.value;
  }

  function corsHeaders(req) {
    const origin = req.headers.origin;
    if (!origin) return {};
    if (
      origin === "https://once.kousozo.tech" ||
      origin.startsWith("http://localhost:") ||
      origin.startsWith("http://127.0.0.1:")
    ) {
      return {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Credentials": "true",
        "Access-Control-Allow-Headers": "Content-Type, Authorization, X-Hotel-Token, X-Once-Device, X-Once-Token, X-Once-App",
        "Access-Control-Allow-Methods": "GET, POST, PUT, PATCH, DELETE, OPTIONS",
        Vary: "Origin",
      };
    }
    return { Vary: "Origin" };
  }

  async function getCachedRelease() {
    const now = Date.now();
    if (releaseCache.value && now - releaseCache.at < releaseTtlMs) {
      return releaseCache.value;
    }
    try {
      const fresh = await fetchRelease();
      releaseCache = { at: now, value: fresh };
      return fresh;
    } catch {
      return releaseCache.value || null;
    }
  }

  let catalogCache = { at: 0, value: null };
  const catalogTtlMs = 6 * 3600_000;
  async function getCachedCatalog() {
    const now = Date.now();
    if (catalogCache.value && now - catalogCache.at < catalogTtlMs) return catalogCache.value;
    try {
      const fresh = await fetchCatalog();
      catalogCache = { at: now, value: { ...fresh, updated_at: new Date(now).toISOString() } };
      return catalogCache.value;
    } catch {
      return catalogCache.value; // stale numbers beat none; null when never fetched
    }
  }

  async function getCachedChannels() {
    const now = Date.now();
    if (channelsCache.value && now - channelsCache.at < channelsTtlMs) {
      return channelsCache.value;
    }
    try {
      const fresh = await fetchChannelPreview();
      channelsCache = { at: now, value: fresh };
      return fresh;
    } catch {
      return channelsCache.value || [];
    }
  }

  function broadcastSseEvent(eventName, payload, matcher = null) {
    const serialized = `event: ${eventName}\ndata: ${JSON.stringify(payload)}\n\n`;
    for (const client of sseClients) {
      if (matcher && !matcher(client.device)) continue;
      try {
        if (payload?.id) client.res.write(`id: ${payload.id}\n${serialized}`);
        else client.res.write(serialized);
      } catch {
        sseClients.delete(client);
      }
    }
  }

  function requireAdmin(req, res, cors) {
    const token = extractBearerOrCookie(req);
    const admin = verifyAdminToken(token, sessionSecret, db);
    if (!admin) {
      sendJson(res, 401, { error: "Admin authentication required" }, cors);
      return null;
    }
    return admin;
  }

  const keepalive = setInterval(() => {
    for (const c of sseClients) {
      try {
        c.res.write(": ping\n\n");
      } catch {
        sseClients.delete(c);
      }
    }
  }, 25_000);
  keepalive.unref();

  const hospitality = createHospitality({ db, sendJson, readJsonBody, requireAdmin, addAudit });
  const tunnel = createTunnel();
  const activityPurge = setInterval(() => { try { purgeActivity(db); } catch { /* next time */ } }, 10 * 60_000);
  activityPurge.unref?.();

  /** One push per new release, to devices on an older version. The first look only remembers what is out now, so starting
   *  the server never announces an old release. Waits until the APKs, their checksums and the notes are up. */
  let announcing = false;
  async function announceRelease() {
    if (announcing) return null;
    announcing = true;
    try {
      const rel = await getCachedRelease();
      if (!rel || !/^\d+(\.\d+)+$/.test(rel.version)) return null;
      const row = db.prepare("SELECT value FROM admin_config WHERE key = 'release_announced'").get();
      const last = row ? JSON.parse(row.value) : null;
      if (!last) { setConfig(db, "release_announced", rel.version); return null; }
      if (rel.version.localeCompare(last, "en", { numeric: true }) <= 0) return null;
      const body = releaseHeadline(rel.notes);
      const names = rel.assets.map((a) => a.name);
      if (!body || !["ONCE-Android-TV.apk", "ONCE-Phone-and-Tablet.apk", "SHA256SUMS"].every((n) => names.includes(n))) return null;
      const code = await fetchVersionCode(rel.tag_name);
      if (!code) return null; // next time
      setConfig(db, "release_announced", rel.version); // before sending: a crash must not send it twice
      const created = createNotification(db, { title: `ONCE ${rel.version.replace(/\.0$/, "")} sudah tersedia`, body: sanitizeStr(body, 800), kind: "update",
        target_max_version_code: code - 1, action_url: safeActionUrl(rel.page), action_label: "Perbarui", expires_at: Date.now() + 14 * 86400_000 }, "auto");
      let live = 0;
      broadcastSseEvent("push", created, (dev) => { const ok = notificationMatchesDevice(created, dev); if (ok) live++; return ok; });
      addAudit(db, "auto", "notification_sent", `id=${created.id} kind=update live_sse=${live} title=${created.title}`);
      return created;
    } catch { return null; /* next time */ } finally { announcing = false; }
  }
  const monitor = createMonitor({ db, fetchChannels, notify: (device, title, body) => {
    const created = createNotification(db, { title, body, kind: "warning", target_device: device, expires_at: Date.now() + 86400_000 }, "auto");
    broadcastSseEvent("push", created, (dev) => notificationMatchesDevice(created, dev));
  } });
  const channelWatch = watchChannels ? setInterval(() => monitor.sync(), 10 * 60_000) : null;
  channelWatch?.unref();
  if (watchChannels) monitor.sync();
  const releaseWatch = announceReleases ? setInterval(announceRelease, 10 * 60_000) : null;
  releaseWatch?.unref();
  if (announceReleases) announceRelease();
  const tunnelPing = setInterval(() => tunnel.ping(), 25_000);
  tunnelPing.unref();
  const arcade = createArcade();
  const arcadeRooms = new RateWindow(20, 600_000);
  const arcadePing = setInterval(() => arcade.ping(), 25_000);
  arcadePing.unref();

  const server = http.createServer(async (req, res) => {
    const cors = corsHeaders(req);
    if (req.method === "OPTIONS") {
      res.writeHead(204, cors);
      res.end();
      return;
    }

    const u = new URL(req.url || "/", "http://localhost");
    const path = u.pathname;
    const method = req.method || "GET";

    try {
      if (accounts && path.startsWith("/api/account") && (await accounts.handle(req, res, path, method, u))) return;
      const manage000 = /^\/api\/admin\/channel000(\/logo)?$/.exec(path);
      if (manage000 || path.startsWith("/api/public/channel000") || path.startsWith("/api/studio/channel000")) {
        const proto = String(req.headers["x-forwarded-proto"] || (secureCookies ? "https" : "http")).split(",")[0].trim();
        const base = `${proto}://${req.headers["x-forwarded-host"] || req.headers.host || "localhost"}`;
        if (manage000) {
          const who = requireAdmin(req, res, cors);
          if (!who) return;
          await channel000.admin(req, res, manage000[1] || "", method, cors, base, (action, details) => addAudit(db, who.username, action, details));
          return;
        }
        if (await channel000.handle(req, res, path, method, cors, base)) return;
      }
      if ((path.startsWith("/api/hospitality") || path.startsWith("/api/admin/hospitality")) && (await hospitality.handle(req, res, path, method, u, cors))) return;
      // ------------------------------------------------------------- Health & Public
      if (method === "GET" && path === "/api/health") {
        return sendJson(res, 200, { ok: true, time: Date.now(), online_sse: sseClients.size }, cors);
      }

      if (method === "GET" && path === "/api/releases/latest") {
        const rel = await getCachedRelease();
        const cfg = getConfig(db);
        if (!rel) return sendJson(res, 503, { error: "Release metadata unavailable", update_policy: cfg.update_policy }, cors);
        return sendJson(res, 200, { ...rel, update_policy: cfg.update_policy }, cors);
      }

      if (method === "GET" && path === "/api/public/stats") {
        const overview = getFleetOverview(db, sseClients.size);
        const cfg = getConfig(db);
        const rel = await getCachedRelease();
        return sendJson(
          res,
          200,
          {
            total_installed: overview.total_installed,
            active_24h: overview.active_24h,
            active_7d: overview.active_7d,
            active_30d: overview.active_30d,
            countries: overview.by_country.filter((c) => c.country !== "UNKNOWN").length,
            downloads: await getCachedDownloads(),
            online_now: overview.online_sse,
            platforms: overview.by_platform,
            roles: overview.by_role,
            latest_release: rel
              ? {
                  version: rel.version,
                  date: rel.date,
                  notes: rel.notes,
                  page: rel.page,
                  assets: rel.assets,
                }
              : null,
            update_policy: cfg.update_policy,
            announcement: cfg.channel_overrides.announcement || "",
            featured_notice: cfg.channel_overrides.featured_notice || "",
          },
          cors
        );
      }

      if (method === "GET" && path === "/api/public/project") {
        const p = await getCachedProject();
        return p ? sendJson(res, 200, p, { ...cors, "Cache-Control": "public, max-age=600" }) : sendJson(res, 503, { error: "GitHub unavailable" }, cors);
      }

      if (method === "GET" && path === "/api/public/version-policy") {
        // Apps compare their own version with this and show a "please update" screen when below min or blocked.
        return sendJson(res, 200, getConfig(db).version_policy, { ...cors, "Cache-Control": "public, max-age=60" });
      }

      if (method === "GET" && path === "/api/public/hospitality-apps") {
        // ONCE+ Hospitality launchers read the Karkade / OnMusic APK URLs from here.
        return sendJson(res, 200, getConfig(db).hospitality_apps, { ...cors, "Cache-Control": "public, max-age=300" });
      }

      if (method === "GET" && path === "/api/public/posters") {
        // The Compact home's "For you" row: the server holds the TMDB / YouTube keys, so apps (store builds too) need none.
        const p = await getCachedPosters();
        if (!p) return sendJson(res, 503, { error: "Posters unavailable" }, cors);
        return sendJson(res, 200, p, { ...cors, "Cache-Control": "public, max-age=1800" });
      }

      if (method === "GET" && path === "/api/public/matches") {
        const m = await getCachedMatches();
        if (!m) return sendJson(res, 503, { error: "Matches unavailable" }, cors); // the first refresh takes a minute or two
        return sendJson(res, 200, m, { ...cors, "Cache-Control": "public, max-age=900" });
      }

      if (method === "GET" && path === "/api/public/sports") {
        // Clean look's Game Day panel: last result and next fixture per league, refreshed every 30 minutes.
        const s = await getCachedSports();
        if (!s) return sendJson(res, 503, { error: "Sports unavailable" }, cors);
        return sendJson(res, 200, s, { ...cors, "Cache-Control": "public, max-age=900" });
      }

      if (method === "GET" && path.startsWith("/api/public/discover/")) {
        // Where to watch, songs, lyrics and rates: other people's sources, asked once for every TV (discover.mjs).
        const r = await discover.handle(path.slice("/api/public/discover/".length), u.searchParams, clientIp(req));
        if (r) return sendJson(res, r[0], r[1], { ...cors, "Cache-Control": r[0] === 200 ? `public, max-age=${r[2]}` : "no-store" });
      }

      if (method === "GET" && path === "/api/public/catalog") {
        const c = await getCachedCatalog();
        if (!c) return sendJson(res, 503, { error: "Catalogue unavailable" }, cors);
        return sendJson(res, 200, c, cors);
      }

      if (method === "GET" && path === "/api/public/channels/preview") {
        const channels = await getCachedChannels();
        const cfg = getConfig(db);
        const q = sanitizeStr(u.searchParams.get("q") || "", 60).toLowerCase();
        const group = sanitizeStr(u.searchParams.get("group") || "", 48);
        const filtered = channels.filter((c) => {
          if (q && !c.name.toLowerCase().includes(q) && !c.group.toLowerCase().includes(q)) return false;
          if (group && c.group !== group) return false;
          return true;
        });
        return sendJson(
          res,
          200,
          {
            total: channels.length,
            filtered: filtered.length,
            groups: [...new Set(channels.map((c) => c.group))].sort(),
            items: filtered.slice(0, 120).map((c) => withPlayableStream(c, cfg.channel_overrides.blocked_hosts)),
            featured_notice: cfg.channel_overrides.featured_notice || "",
            blocked_hosts: cfg.channel_overrides.blocked_hosts, // /watch builds its list itself and leaves these out
          },
          cors
        );
      }

      // ------------------------------------------------------------- Device Heartbeat & Push
      if (method === "POST" && path === "/api/devices/register") {
        if (!registerIp.hit(clientIp(req))) return sendJson(res, 429, { error: "Too many requests" }, { ...cors, "Retry-After": "3600" });
        const body = await readJsonBody(req);
        const r = deviceAuth.register(body.device_id);
        return sendJson(res, r.status, r.body, cors);
      }

      if (method === "POST" && path === "/api/devices/heartbeat") {
        const body = await readJsonBody(req);
        const deviceId = sanitizeStr(body.device_id, 80).replace(/[^a-zA-Z0-9._:-]/g, "");
        if (deviceId.length < 8) {
          return sendJson(res, 400, { error: "Valid device_id required" }, cors);
        }
        if (!deviceGate(req, res, cors, deviceId)) return;
        const role = ALLOWED_ROLES.has(body.app_role) ? body.app_role : "desktop";
        const platform = ALLOWED_PLATFORMS.has(body.platform) ? body.platform : "linux";
        const ip = clientIp(req);
        if (!heartbeatIp.hit(ip)) return sendJson(res, 429, { error: "Too many requests" }, { ...cors, "Retry-After": "600" });
        const ipHash = createHash("sha256").update(ip).digest("hex").slice(0, 16);

        const dev = upsertDevice(
          db,
          {
            device_id: deviceId,
            app_role: role,
            platform,
            os_version: sanitizeStr(body.os_version, 64),
            device_model: sanitizeStr(body.device_model, 80),
            app_version: sanitizeStr(body.app_version, 32),
            version_code: Math.max(0, Math.min(999_999, Number(body.version_code) || 0)),
            arch: sanitizeStr(body.arch, 24),
            country: sanitizeStr(body.country, 8),
            lang: sanitizeStr(body.lang, 12),
          },
          ipHash
        );

        const sinceId = Number(body.last_notification_id || 0);
        const notifications = pendingNotificationsForDevice(db, dev, sinceId);
        const cfg = getConfig(db);
        const rel = await getCachedRelease();

        return sendJson(
          res,
          200,
          {
            ok: true,
            server_time: Date.now(),
            update_policy: cfg.update_policy,
            channel_overrides: overridesFor(cfg.channel_overrides, dev),
            latest_release: rel
              ? {
                  version: rel.version,
                  date: rel.date,
                  notes: rel.notes,
                  page: rel.page,
                  assets: rel.assets,
                }
              : null,
            notifications,
          },
          cors
        );
      }

      // What this device is doing now. Sent only while the viewer has switched it on; { share: false } deletes what was kept.
      if (method === "POST" && path === "/api/devices/activity") {
        const body = await readJsonBody(req);
        const deviceId = sanitizeStr(body.device_id, 80).replace(/[^a-zA-Z0-9._:-]/g, "");
        if (deviceId.length < 8) return sendJson(res, 400, { error: "Valid device_id required" }, cors);
        if (!deviceGate(req, res, cors, deviceId)) return;
        const ip = clientIp(req);
        if (!activityIp.hit(ip)) return sendJson(res, 429, { error: "Too many requests" }, { ...cors, "Retry-After": "600" });
        if (body.share !== true) { clearActivity(db, deviceId); return sendJson(res, 200, { ok: true }, cors); }
        if (!ACTIVITY_KINDS.includes(body.kind)) return sendJson(res, 400, { error: "Bad kind" }, cors);
        if (!getDevice(db, deviceId)) return sendJson(res, 404, { error: "Unknown device" }, cors);
        setActivity(db, { device_id: deviceId, kind: body.kind, title: sanitizeStr(body.title, 80), ip, ...(geo?.(ip) || {}) });
        return sendJson(res, 200, { ok: true }, cors);
      }

      if (method === "POST" && path === "/api/devices/report") {
        const body = await readJsonBody(req);
        const deviceId = sanitizeStr(body.device_id, 80).replace(/[^a-zA-Z0-9._:-]/g, "");
        if (deviceId.length < 8) return sendJson(res, 400, { error: "Valid device_id required" }, cors);
        if (!deviceGate(req, res, cors, deviceId)) return;
        const kind = REPORT_KINDS.includes(body.kind) ? body.kind : "error";
        if (!reportIp.hit(clientIp(req))) return sendJson(res, 429, { error: "Too many requests" }, { ...cors, "Retry-After": "3600" });
        const id = insertReport(db, {
          device_id: deviceId,
          kind,
          app_role: ALLOWED_ROLES.has(body.app_role) ? body.app_role : "",
          platform: ALLOWED_PLATFORMS.has(body.platform) ? body.platform : "",
          app_version: sanitizeStr(body.app_version, 32),
          version_code: Math.max(0, Math.min(999_999, Number(body.version_code) || 0)),
          device_model: sanitizeStr(body.device_model, 80),
          os_version: sanitizeStr(body.os_version, 64),
          message: sanitizeStr(body.message, 500),
          log: typeof body.log === "string" ? body.log.slice(-48_000) : "",
        });
        if (id == null) return sendJson(res, 429, { error: "Daily report limit reached" }, cors);
        return sendJson(res, 200, { ok: true, id }, cors);
      }

      if (method === "GET" && path === "/api/push/pending") {
        const deviceId = sanitizeStr(u.searchParams.get("device_id"), 80);
        if (deviceId.length < 8) return sendJson(res, 400, { error: "device_id required" }, cors);
        if (!deviceGate(req, res, cors, deviceId)) return;
        const existing = db.prepare("SELECT * FROM devices WHERE device_id = ?").get(deviceId);
        const dev = existing || {
          device_id: deviceId,
          platform: sanitizeStr(u.searchParams.get("platform"), 32),
          app_role: sanitizeStr(u.searchParams.get("app_role"), 32),
          version_code: Number(u.searchParams.get("version_code") || 0),
          country: sanitizeStr(u.searchParams.get("country"), 8),
        };
        const since = Number(u.searchParams.get("since") || 0);
        const notifications = pendingNotificationsForDevice(db, dev, since);
        const cfg = getConfig(db);
        return sendJson(
          res,
          200,
          { ok: true, notifications, update_policy: cfg.update_policy, channel_overrides: overridesFor(cfg.channel_overrides, dev) },
          cors
        );
      }

      if (method === "POST" && path === "/api/push/ack") {
        const body = await readJsonBody(req);
        const deviceId = sanitizeStr(body.device_id, 80);
        const notifId = Number(body.notification_id || 0);
        const status = sanitizeStr(body.status || "delivered", 16);
        if (!deviceId || notifId <= 0) return sendJson(res, 400, { error: "device_id and notification_id required" }, cors);
        if (!deviceGate(req, res, cors, deviceId)) return;
        const ok = ackNotification(db, notifId, deviceId, status);
        return sendJson(res, 200, { ok }, cors);
      }

      if (method === "GET" && path === "/api/push/stream") {
        const deviceId = sanitizeStr(u.searchParams.get("device_id"), 80);
        if (deviceId.length < 8) return sendJson(res, 400, { error: "device_id required" }, cors);
        if (!deviceGate(req, res, cors, deviceId)) return;
        const stored = db.prepare("SELECT * FROM devices WHERE device_id = ?").get(deviceId);
        const dev = stored || {
          device_id: deviceId,
          platform: sanitizeStr(u.searchParams.get("platform"), 32),
          app_role: sanitizeStr(u.searchParams.get("app_role"), 32),
          version_code: Number(u.searchParams.get("version_code") || 0),
          country: sanitizeStr(u.searchParams.get("country"), 8),
        };
        const lastEventId = Number(req.headers["last-event-id"] || u.searchParams.get("since") || 0);

        res.writeHead(200, {
          "Content-Type": "text/event-stream; charset=utf-8",
          "Cache-Control": "no-cache, no-transform",
          Connection: "keep-alive",
          "X-Accel-Buffering": "no",
          ...cors,
        });

        const client = { res, device: dev, since: Date.now() };
        for (const old of sseClients) { // the same device reconnecting: drop the stream it left behind
          if (old.device?.device_id !== deviceId) continue;
          sseClients.delete(old);
          try { old.res.end(); } catch { /* already gone */ }
        }
        if (sseClients.size >= MAX_SSE) { // full: the longest-open stream makes room (clients reconnect on their own)
          const oldest = sseClients.values().next().value;
          sseClients.delete(oldest);
          try { oldest.res.end(); } catch { /* already gone */ }
        }
        sseClients.add(client);
        res.write(`event: hello\ndata: ${JSON.stringify({ ok: true, server_time: Date.now() })}\n\n`);

        const catchup = pendingNotificationsForDevice(db, dev, lastEventId);
        for (const n of catchup) {
          res.write(`id: ${n.id}\nevent: push\ndata: ${JSON.stringify(n)}\n\n`);
        }

        const openedAt = Date.now();
        req.on("close", () => {
          sseClients.delete(client);
          // only devices that checked in (validated platform/role) count, so a stray stream can't add arbitrary rows
          if (stored) try { recordUsage(db, stored, Date.now() - openedAt); } catch { /* usage totals are best effort */ }
        });
        return;
      }

      // ------------------------------------------------------------- Tunnel relay (opaque, end-to-end encrypted frames)
      if (method === "GET" && path === "/api/tunnel/stream") {
        return tunnel.attach(u.searchParams.get("room"), u.searchParams.get("role"), req, res, cors);
      }
      if (method === "POST" && path === "/api/tunnel/send") {
        const chunks = []; let size = 0;
        for await (const c of req) { size += c.length; if (size > 32 * 1024) return sendJson(res, 413, { error: "too large" }, cors); chunks.push(c); }
        const r = tunnel.send(u.searchParams.get("room"), u.searchParams.get("role"), Buffer.concat(chunks).toString("utf8"));
        return sendJson(res, r.status, { delivered: r.delivered || 0 }, cors);
      }

      // ------------------------------------------------------------- ONCE Arcade party rooms
      if (path.startsWith("/api/arcade/")) {
        const q = (k) => u.searchParams.get(k) || "";
        const code = q("code").toUpperCase();
        const body = async () => { const ch = []; let n = 0; for await (const c of req) { n += c.length; if (n > 4096) return null; ch.push(c); } return Buffer.concat(ch).toString("utf8"); };
        if (method === "POST" && path === "/api/arcade/rooms") {
          if (!arcadeRooms.hit(clientIp(req))) return sendJson(res, 429, { error: "Too many rooms" }, cors);
          const r = arcade.create(); return sendJson(res, r.status, r.body, cors);
        }
        if (!arcade.validCode(code)) return sendJson(res, 404, { error: "Unknown room" }, cors);
        if (method === "GET" && path === "/api/arcade/host") return arcade.host(code, q("key"), req, res, cors);
        if (method === "HEAD" && path === "/api/arcade/play") { res.writeHead(arcade.check(code, q("pid")), cors); return res.end(); }
        if (method === "GET" && path === "/api/arcade/play") return arcade.play(code, q("pid"), q("name"), req, res, cors);
        if (method === "POST" && path === "/api/arcade/host/send") {
          const b = await body(); if (b === null) return sendJson(res, 413, { error: "too large" }, cors);
          return sendJson(res, arcade.fromHost(code, q("key"), b).status, {}, cors);
        }
        if (method === "POST" && path === "/api/arcade/play/send") {
          const b = await body(); if (b === null) return sendJson(res, 413, { error: "too large" }, cors);
          return sendJson(res, arcade.fromPlayer(code, q("pid"), b).status, {}, cors);
        }
      }

      // ------------------------------------------------------------- Admin Authentication
      if (method === "POST" && path === "/api/admin/login") {
        const ip = clientIp(req);
        const lockSec = limiter.check(ip);
        if (lockSec > 0) {
          return sendJson(res, 429, { error: `Too many failed attempts. Retry in ${lockSec}s` }, cors);
        }
        const body = await readJsonBody(req);
        const username = sanitizeStr(body.username, 64);
        const password = String(body.password || "");
        const row = db.prepare("SELECT * FROM admin_users WHERE username = ?").get(username);
        if (!row || !verifyPassword(password, row.salt, row.password_hash)) {
          const newLock = limiter.fail(ip);
          addAudit(db, username || "unknown", "login_failed", `ip=${ip}`);
          return sendJson(
            res,
            newLock > 0 ? 429 : 401,
            { error: newLock > 0 ? `Locked for ${newLock}s` : "Invalid credentials" },
            cors
          );
        }
        limiter.reset(ip);
        const sess = issueAdminSession(db, row.username, sessionSecret);
        addAudit(db, row.username, "login_success", `ip=${ip}`);
        return sendJson(res, 200, sess, { ...cors, "Set-Cookie": adminCookie(sess.token) });
      }

      if (method === "POST" && path === "/api/admin/logout") {
        const cookieFlags = ["tahoe_admin=", "Path=/", "HttpOnly", "SameSite=Strict", "Max-Age=0"];
        if (secureCookies) cookieFlags.push("Secure");
        return sendJson(res, 200, { ok: true }, { ...cors, "Set-Cookie": cookieFlags.join("; ") });
      }

      if (method === "GET" && path === "/api/admin/me") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        return sendJson(res, 200, { ok: true, username: admin.username, expires_at: admin.exp }, cors);
      }

      if (method === "POST" && path === "/api/admin/password") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const body = await readJsonBody(req);
        const cur = String(body.current_password || "");
        const next = String(body.new_password || "");
        if (next.length < 12) return sendJson(res, 400, { error: "New password must be at least 12 characters" }, cors);
        const row = db.prepare("SELECT * FROM admin_users WHERE username = ?").get(admin.username);
        if (!row || !verifyPassword(cur, row.salt, row.password_hash)) {
          return sendJson(res, 401, { error: "Current password incorrect" }, cors);
        }
        resetAdminPassword(db, admin.username, next);
        const sess = issueAdminSession(db, admin.username, sessionSecret);
        addAudit(db, admin.username, "password_changed", "Rotated admin credentials");
        // the change ends every old session, this one included: the browser gets the new session's cookie
        return sendJson(res, 200, { ok: true, ...sess }, { ...cors, "Set-Cookie": adminCookie(sess.token) });
      }

      // ------------------------------------------------------------- Admin Fleet, Push & Config
      if (method === "GET" && path === "/api/admin/overview") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const overview = getFleetOverview(db, sseClients.size);
        const cfg = getConfig(db);
        const rel = await getCachedRelease();
        const notifs = listNotifications(db, 10);
        return sendJson(
          res,
          200,
          {
            overview,
            config: cfg,
            latest_release: rel,
            recent_notifications: notifs,
            online_devices: [...sseClients].map((c) => ({
              device_id: c.device.device_id,
              platform: c.device.platform,
              app_role: c.device.app_role,
              country: c.device.country || "",
            })),
          },
          cors
        );
      }

      if (method === "GET" && path === "/api/admin/analytics") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const days = Math.max(1, Math.min(365, Number(u.searchParams.get("days")) || 30));
        return sendJson(res, 200, getAnalytics(db, days), cors);
      }

      if (method === "GET" && path === "/api/admin/stats") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const days = Math.max(1, Math.min(365, Number(u.searchParams.get("days")) || 30));
        return sendJson(res, 200, {
          overview: getFleetOverview(db, sseClients.size),
          analytics: getAnalytics(db, days),
          downloads: await getCachedDownloads(),
          reports: getReportSummary(db),
          latest_release: await getCachedRelease(),
        }, cors);
      }

      if (method === "GET" && path === "/api/admin/reports") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const p = (k) => sanitizeStr(u.searchParams.get(k), 80);
        return sendJson(res, 200, listReports(db, { kind: p("kind"), status: p("status"), search: p("q"), limit: Number(p("limit")) || 50, offset: Number(p("offset")) || 0 }), cors);
      }

      if (path.startsWith("/api/admin/reports/")) {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const id = Number(path.slice("/api/admin/reports/".length));
        if (!Number.isInteger(id) || id < 1) return sendJson(res, 400, { error: "Bad id" }, cors);
        if (method === "GET") {
          const r = getReport(db, id);
          return r ? sendJson(res, 200, r, cors) : sendJson(res, 404, { error: "Not found" }, cors);
        }
        if (method === "PUT" || method === "PATCH") {
          const body = await readJsonBody(req);
          if (!setReportStatus(db, id, String(body.status || ""))) return sendJson(res, 400, { error: "Bad status or id" }, cors);
          addAudit(db, admin.username, "report.status", `${id} → ${body.status}`);
          return sendJson(res, 200, { ok: true }, cors);
        }
        if (method === "DELETE") {
          if (!deleteReport(db, id)) return sendJson(res, 404, { error: "Not found" }, cors);
          addAudit(db, admin.username, "report.delete", String(id));
          return sendJson(res, 200, { ok: true }, cors);
        }
      }

      if (method === "GET" && path === "/api/admin/devices") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const result = listDevices(db, {
          platform: sanitizeStr(u.searchParams.get("platform"), 32),
          role: sanitizeStr(u.searchParams.get("role"), 32),
          search: sanitizeStr(u.searchParams.get("q"), 80),
          limit: Number(u.searchParams.get("limit") || 100),
          offset: Number(u.searchParams.get("offset") || 0),
          ids: u.searchParams.get("online") === "1" ? [...online().keys()] : null,
        });
        const on = online(), act = activityOf(db, result.devices.map((d) => d.device_id));
        return sendJson(res, 200, { ...result, devices: result.devices.map((d) => ({ ...d, online_since: on.get(d.device_id) || 0, activity: act.get(d.device_id) || null })) }, cors);
      }

      // One device: what it told us about itself, whether its push connection is open now, and its reports (the log: /reports/:id).
      if (method === "GET" && /^\/api\/admin\/devices\/[^/]+$/.test(path)) {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const d = getDevice(db, decodeURIComponent(path.slice("/api/admin/devices/".length)));
        if (!d) return sendJson(res, 404, { error: "Not found" }, cors);
        return sendJson(res, 200, { ...d, channel_alerts: monitor.alertsOn(d.device.device_id), device: { ...d.device, online_since: online().get(d.device.device_id) || 0, activity: activityOf(db, [d.device.device_id]).get(d.device.device_id) || null } }, cors);
      }

      if (method === "GET" && path === "/api/admin/channels") {
        if (!requireAdmin(req, res, cors)) return;
        return sendJson(res, 200, monitor.report(), cors);
      }

      if (method === "PUT" && /^\/api\/admin\/devices\/[^/]+\/channel-alerts$/.test(path)) {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const id = decodeURIComponent(path.split("/")[4]);
        if (!getDevice(db, id)) return sendJson(res, 404, { error: "Not found" }, cors);
        const on = (await readJsonBody(req)).on === true;
        monitor.setAlerts(id, on);
        addAudit(db, admin.username, "channel_alerts", `device_id=${id} on=${on}`);
        return sendJson(res, 200, { ok: true, on }, cors);
      }

      if (method === "GET" && path === "/api/admin/device-auth") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        return sendJson(res, 200, { ...deviceAuth.stats(), blocked: deviceAuth.listBlocked() }, cors);
      }

      if (method === "POST" && /^\/api\/admin\/devices\/[^/]+\/(block|unblock)$/.test(path)) {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const parts = path.split("/");
        const targetId = decodeURIComponent(parts[4]);
        const action = parts[5];
        const body = action === "block" ? await readJsonBody(req) : {};
        const ok = action === "block" ? deviceAuth.block(targetId, sanitizeStr(body.reason, 200)) : deviceAuth.unblock(targetId);
        if (ok && action === "block") {
          for (const c of sseClients) if (c.device?.device_id === targetId) { try { c.res.end(); } catch {} sseClients.delete(c); }
        }
        addAudit(db, admin.username, `device_${action}`, `device_id=${targetId}`);
        return sendJson(res, ok ? 200 : 404, { ok }, cors);
      }

      if (method === "DELETE" && path.startsWith("/api/admin/devices/")) {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const targetId = decodeURIComponent(path.slice("/api/admin/devices/".length));
        const info = db.prepare("DELETE FROM devices WHERE device_id = ?").run(targetId);
        clearActivity(db, targetId);
        monitor.setAlerts(targetId, false);
        addAudit(db, admin.username, "device_deleted", `device_id=${targetId}`);
        return sendJson(res, 200, { ok: true, deleted: Number(info.changes || 0) }, cors);
      }

      if (method === "GET" && path === "/api/admin/notifications") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        return sendJson(res, 200, { notifications: listNotifications(db, 50) }, cors);
      }

      if (method === "POST" && path === "/api/admin/notifications") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const body = await readJsonBody(req);
        const title = sanitizeStr(body.title, 120);
        const msg = sanitizeStr(body.body, 800);
        if (!title || !msg) return sendJson(res, 400, { error: "title and body required" }, cors);
        const kind = ALLOWED_KINDS.has(body.kind) ? body.kind : "info";
        const targetPlatform = body.target_platform && ALLOWED_PLATFORMS.has(body.target_platform) ? body.target_platform : null;
        const targetRole = body.target_role && ALLOWED_ROLES.has(body.target_role) ? body.target_role : null;
        const targetCountry = body.target_country ? sanitizeStr(body.target_country, 8).toUpperCase() : null;
        const maxVc = Number(body.target_max_version_code || 0) || null;
        const expiresHours = Number(body.expires_hours || 0);
        const expiresAt = expiresHours > 0 ? Date.now() + expiresHours * 3600_000 : null;

        const created = createNotification(
          db,
          {
            title,
            body: msg,
            kind,
            target_platform: targetPlatform,
            target_role: targetRole,
            target_max_version_code: maxVc,
            target_country: targetCountry,
            action_url: safeActionUrl(body.action_url),
            action_label: sanitizeStr(body.action_label, 48),
            force_modal: Boolean(body.force_modal),
            expires_at: expiresAt,
          },
          admin.username
        );

        let pushedLive = 0;
        broadcastSseEvent("push", created, (dev) => {
          const ok = notificationMatchesDevice(created, dev);
          if (ok) pushedLive++;
          return ok;
        });

        addAudit(
          db,
          admin.username,
          "notification_sent",
          `id=${created.id} kind=${kind} live_sse=${pushedLive} title=${title}`
        );
        return sendJson(res, 201, { ok: true, notification: created, live_sse_delivered: pushedLive }, cors);
      }

      if (method === "DELETE" && path.startsWith("/api/admin/notifications/")) {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const id = Number(path.slice("/api/admin/notifications/".length));
        const info = db.prepare("DELETE FROM notifications WHERE id = ?").run(id);
        addAudit(db, admin.username, "notification_deleted", `id=${id}`);
        return sendJson(res, 200, { ok: true, deleted: Number(info.changes || 0) }, cors);
      }

      if (method === "GET" && path === "/api/admin/config") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        return sendJson(res, 200, getConfig(db), cors);
      }

      if (method === "PUT" && path === "/api/admin/config") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        const body = await readJsonBody(req);
        // Only the fields that were sent change: the web form doesn't send every field (blocked_urls, featured_notice,
        // min_version), and those must keep what the desktop admin set.
        const cur = getConfig(db);
        const has = (o, k) => o[k] !== undefined;
        // reject a bad version before anything is saved, so a typo never silently clears an update floor
        const VER = /^\d{1,5}(\.\d{1,5}){0,3}$/;
        if (body.version_policy && typeof body.version_policy === "object") {
          for (const p of VERSION_PLATFORMS) {
            const v = body.version_policy[p];
            if (!v || typeof v !== "object") continue;
            const bad = [...(has(v, "min") && String(v.min ?? "").trim() !== "" ? [v.min] : []), ...(Array.isArray(v.blocked) ? v.blocked : [])]
              .filter((x) => typeof x !== "string" || !VER.test(x.trim()));
            if (bad.length) return sendJson(res, 400, { error: `invalid version for ${p}: ${String(bad[0]).slice(0, 24)} (use numbers like 4.0.1)` }, cors);
          }
        }
        let hospNext = null;
        if (body.hospitality_apps && typeof body.hospitality_apps === "object") {
          const next = {};
          for (const a of HOSPITALITY_APPS) {
            const v = body.hospitality_apps[a], old = cur.hospitality_apps[a];
            if (!v || typeof v !== "object") { next[a] = old; continue; }
            const url = has(v, "url") ? String(v.url ?? "").trim() : old.url;
            // a new URL never inherits the old URL's hash
            const sha = has(v, "sha256") ? String(v.sha256 ?? "").trim().toLowerCase() : url === old.url ? old.sha256 : "";
            if (url && (!/^https:\/\/[^\s]{4,500}$/.test(url))) return sendJson(res, 400, { error: `invalid url for ${a} (https only)` }, cors);
            if (sha && !/^[0-9a-f]{64}$/.test(sha)) return sendJson(res, 400, { error: `invalid sha256 for ${a}` }, cors);
            if (url && !sha) return sendJson(res, 400, { error: `sha256 required for ${a} (TVs install it silently)` }, cors);
            next[a] = { url, sha256: sha };
          }
          hospNext = next;
        }
        if (body.update_policy && typeof body.update_policy === "object") {
          const up = body.update_policy, old = cur.update_policy;
          setConfig(db, "update_policy", {
            force_modal: has(up, "force_modal") ? Boolean(up.force_modal) : old.force_modal,
            min_version_code: has(up, "min_version_code") ? Math.max(0, Number(up.min_version_code || 0)) : old.min_version_code,
            min_version: has(up, "min_version") ? sanitizeStr(up.min_version, 24) : old.min_version,
            recommended_version: has(up, "recommended_version") ? sanitizeStr(up.recommended_version, 24) : old.recommended_version,
            modal_title: has(up, "modal_title") ? sanitizeStr(up.modal_title, 120) : old.modal_title,
            modal_message: has(up, "modal_message") ? sanitizeStr(up.modal_message, 600) : old.modal_message,
          });
        }
        if (body.channel_overrides && typeof body.channel_overrides === "object") {
          const co = body.channel_overrides, old = cur.channel_overrides;
          const blockedUrls = Array.isArray(co.blocked_urls)
            ? co.blocked_urls.map((x) => safeActionUrl(x)).filter(Boolean).slice(0, 100)
            : old.blocked_urls;
          const blockedHosts = Array.isArray(co.blocked_hosts)
            ? co.blocked_hosts.map((x) => sanitizeStr(x, 120).toLowerCase()).filter(Boolean).slice(0, 100)
            : old.blocked_hosts;
          setConfig(db, "channel_overrides", {
            blocked_urls: blockedUrls,
            blocked_hosts: blockedHosts,
            announcement: has(co, "announcement") ? sanitizeStr(co.announcement, 300) : old.announcement,
            featured_notice: has(co, "featured_notice") ? sanitizeStr(co.featured_notice, 300) : old.featured_notice,
          });
        }
        if (body.version_policy && typeof body.version_policy === "object") {
          const ver = (x) => (typeof x === "string" && /^\d{1,5}(\.\d{1,5}){0,3}$/.test(x.trim()) ? x.trim() : "");
          const next = {};
          for (const p of VERSION_PLATFORMS) {
            const v = body.version_policy[p], old = cur.version_policy[p];
            if (!v || typeof v !== "object") { next[p] = old; continue; }
            next[p] = {
              min: has(v, "min") ? ver(v.min) : old.min,
              blocked: Array.isArray(v.blocked) ? [...new Set(v.blocked.map(ver).filter(Boolean))].slice(0, 50) : old.blocked,
              message: has(v, "message") ? sanitizeStr(v.message, 300) : old.message,
            };
          }
          setConfig(db, "version_policy", next);
        }
        if (hospNext) setConfig(db, "hospitality_apps", hospNext);
        if (body.feature_flags && typeof body.feature_flags === "object" && !Array.isArray(body.feature_flags)) {
          const flags = {};
          for (const [k, v] of Object.entries(body.feature_flags).slice(0, 50))
            if (/^[a-z0-9_]{1,40}$/.test(k)) flags[k] = Boolean(v);
          setConfig(db, "feature_flags", flags);
        }
        const cfg = getConfig(db);
        broadcastSseEvent("config", cfg);
        addAudit(db, admin.username, "config_updated", JSON.stringify(cfg).slice(0, 300));
        return sendJson(res, 200, { ok: true, ...cfg }, cors);
      }

      if (method === "GET" && path === "/api/admin/audit") {
        const admin = requireAdmin(req, res, cors);
        if (!admin) return;
        return sendJson(res, 200, { logs: listAudit(db, 100) }, cors);
      }

      return sendJson(res, 404, { error: "Not found" }, cors);
    } catch (err) {
      const code = Number(err?.statusCode || 500);
      return sendJson(res, code, { error: err?.message || "Internal error" }, cors);
    }
  });

  server.announceRelease = announceRelease;
  server.monitor = monitor;
  server.closeAll = () => {
    clearInterval(releaseWatch); clearInterval(channelWatch);
    tunnel.closeAll(); clearInterval(activityPurge); clearInterval(tunnelPing);
    arcade.closeAll(); clearInterval(arcadePing);
    clearInterval(keepalive);
    hospitality.close();
    for (const c of sseClients) {
      try {
        c.res.end();
      } catch {
        /* ignore */
      }
    }
    sseClients.clear();
  };

  return server;
}
