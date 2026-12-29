// Two parts of the app's engine (core/, Kotlin), line for line in TypeScript, so /engine and /try run the real rules:
// StreamSelector.fuzzyScore ranks a channel's servers, SmoothPlay keeps a live channel going on a poor connection.
// Change them there first; scripts/engine-check.mjs compares this file with values the Kotlin code printed.

const down = (x: number, lo: number, hi: number) => (x <= lo ? 1 : x >= hi ? 0 : (hi - x) / (hi - lo));
const up = (x: number, lo: number, hi: number) => (x <= lo ? 0 : x >= hi ? 1 : (x - lo) / (hi - lo));
const clamp = (x: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, x));

export function fuzzyScore(latencyMs: number, height: number, bps: number, abr: boolean, stability = 0.75) {
  const ms = Math.max(1, latencyMs);
  const fast = down(ms, 200, 900), medium = Math.min(up(ms, 200, 700), down(ms, 900, 2200)), slow = up(ms, 1500, 3500);
  const latency = (fast + medium * 0.58 + slow * 0.12) / Math.max(1e-6, fast + medium + slow);
  const quality = height >= 1080 ? 1 : height >= 720 ? 0.82 + 0.18 * up(height, 720, 1080) : height >= 480 ? 0.52 + 0.3 * up(height, 480, 720)
    : height > 0 ? 0.25 + 0.27 * up(height, 240, 480) : bps > 0 ? 0.35 + 0.55 * up(bps, 400_000, 5_000_000) : 0.5;
  const format = (bps > 0 ? up(bps, 300_000, 6_000_000) : 0.45) * 0.65 + (abr ? 1 : 0.35) * 0.35;
  return clamp((quality * 0.4 + latency * 0.35 + clamp(stability, 0, 1) * 0.15 + format * 0.1) * 100, 0, 100);
}

export type Probe = { state: "live" | "replay" | "dead" | "blocked"; ms: number; height: number; bps: number; abr: boolean; score: number };
/** The first 256 KB of an answer; the rest is not downloaded. */
async function head(r: Response) {
  const rd = r.body!.getReader(), dec = new TextDecoder(); let s = "";
  for (;;) { const { done, value } = await rd.read(); if (done) return s; s += dec.decode(value, { stream: true }); if (s.length > 262_144) { rd.cancel().catch(() => {}); return s; } }
}
/** A finished video, or a broadcast whose newest stamped segment is over 15 minutes old (HlsProbe in the app). */
function over(m: string) {
  if (m.includes("#EXT-X-ENDLIST") || /#EXT-X-PLAYLIST-TYPE:\s*VOD/i.test(m)) return true;
  const last = m.lastIndexOf("#EXT-X-PROGRAM-DATE-TIME:"); if (last < 0) return false;
  const after = m.slice(last), at = Date.parse(after.slice(25).split("\n")[0].trim()); let more = 0; for (const x of after.matchAll(/#EXTINF:([\d.]+)/g)) more += Number(x[1]) * 1000;
  return Number.isFinite(at) && Date.now() - (at + more) > 15 * 60_000;
}
/** Asks a server for its playlist from this browser and judges it as the app does. "blocked": the server answers apps only. */
export async function probe(url: string, signal?: AbortSignal, timeout = 5000): Promise<Probe> {
  const t0 = performance.now(), none = { height: 0, bps: 0, abr: false, score: 0 };
  const ms = () => Math.round(performance.now() - t0);
  const limit = signal ? AbortSignal.any([signal, AbortSignal.timeout(timeout)]) : AbortSignal.timeout(timeout);
  const opts = (): RequestInit => ({ signal: limit, cache: "no-store", credentials: "omit", referrerPolicy: "no-referrer" });
  try {
    const r = await fetch(url, opts());
    if (!r.ok) return { state: "dead", ms: ms(), ...none };
    const text = await head(r), took = ms();
    if (!text.trimStart().startsWith("#EXTM3U")) return { state: "dead", ms: took, ...none };
    if (over(text)) return { state: "replay", ms: took, ...none };
    // a list of qualities says nothing about being live: ask one of them, as the app does
    const variant = text.match(/#EXT-X-STREAM-INF[^\n]*\n\s*([^#\s][^\n]*)/)?.[1]?.trim();
    if (variant) {
      const v = await fetch(new URL(variant, r.url), opts()), media = v.ok ? await head(v) : "";
      if (!media.trimStart().startsWith("#EXTM3U")) return { state: "dead", ms: took, ...none };
      if (over(media)) return { state: "replay", ms: took, ...none };
    }
    const all = (re: RegExp) => [...text.matchAll(re)].map((m) => Number(m[1]));
    const height = Math.max(0, ...all(/RESOLUTION=\d+x(\d+)/gi)), bps = Math.max(0, ...all(/[:,]BANDWIDTH=(\d+)/gi)), abr = (text.match(/#EXT-X-STREAM-INF/g)?.length ?? 0) > 1;
    return { state: "live", ms: took, height, bps, abr, score: fuzzyScore(took, height, bps, abr) };
  } catch { return { state: "blocked", ms: ms(), ...none }; }
}

const MAX_LEVEL = 3, STEP = 10_000, STALL_WINDOW = 180_000, FORGET = 6 * 3_600_000, RELAX = 1_800_000, RAISE_AFTER = 180_000, RAISE_MAX = 1_800_000, SLOW_FOR = 90_000, SLOW_REST = 180_000, MIN_BITRATE = 300_000;
export const STALL_MS = 1500, AGAIN_MS = 4000;
export type Step = "none" | "lighter" | "next";

export class SmoothPlay {
  private hosts = new Map<string, { level: number; at: number; window: number }>();
  private stalls: number[] = []; private host = ""; private lastStall = 0; private calm = 0; private capAt = 0; private raiseAfter = RAISE_AFTER; private slowAt = 0; private moved = false;
  cap = 0; speed = 1;
  get level() { return this.hosts.get(this.host)?.level ?? 0; }

  begin(host: string, now: number, newChannel: boolean) {
    this.host = host; const h = this.hosts.get(host);
    if (h) { const drop = Math.max(0, Math.trunc((now - h.at) / FORGET)); if (drop > 0) { h.level = Math.max(0, h.level - drop); h.at = now; } }
    this.stalls = []; this.speed = 1; this.slowAt = 0; this.calm = now; this.lastStall = 0;
    if (newChannel) { this.moved = false; this.cap = 0; this.capAt = 0; this.raiseAfter = RAISE_AFTER; }
  }
  /** Extra distance behind live for the source that starts, on top of the target. */
  extra(target: number) {
    const h = this.hosts.get(this.host); if (!h || target <= 0 || !h.level) return 0;
    return Math.max(0, Math.min(h.level * STEP, h.window > 0 ? h.window - 12_000 - target : STEP));
  }
  window(ms: number) { const h = this.hosts.get(this.host); if (h) h.window = ms; else this.hosts.set(this.host, { level: 0, at: 0, window: ms }); }
  stalled(now: number, bitrate: number, bandwidth: number, canLower: boolean, hasNext: boolean): Step {
    this.stalls.push(now); this.lastStall = now; this.calm = now;
    while (now - this.stalls[0] > STALL_WINDOW) this.stalls.shift();
    if (this.stalls.length < 2) return "none";
    const h = this.hosts.get(this.host) ?? { level: 0, at: now, window: 0 }; h.level = Math.min(MAX_LEVEL, h.level + 1); h.at = now; this.hosts.set(this.host, h);
    const known = [bitrate, bandwidth].filter((x) => x > 0), base = known.length ? Math.min(...known) : 0;
    if (canLower && base > 0) {
      const cap = Math.max(MIN_BITRATE, Math.trunc(base * 0.7));
      if (!this.cap || cap < this.cap) {
        if (this.cap > 0 || this.capAt > 0) this.raiseAfter = Math.min(RAISE_MAX, this.raiseAfter * 2);
        this.cap = cap; this.capAt = now; this.stalls = []; return "lighter";
      }
    }
    if (this.stalls.length >= 4 && hasNext && !this.moved) { this.moved = true; this.stalls = []; return "next"; }
    return "none";
  }
  tick(now: number, buffer: number, bandwidth: number, top: number, tight = false) {
    if (tight) this.speed = 1;
    else if (this.speed < 1) { if (buffer >= 10_000 || now - this.slowAt > SLOW_FOR) this.speed = 1; }
    else if (buffer < 4000 && (!this.slowAt || now - this.slowAt > SLOW_FOR + SLOW_REST)) { this.slowAt = now; this.speed = this.lastStall > 0 || this.level > 0 ? 0.95 : 0.97; }
    if (now - this.calm > RELAX) { this.calm = now; const h = this.hosts.get(this.host); if (h && h.level > 0) { h.level--; h.at = now; } }
    if (this.cap > 0 && now - Math.max(this.capAt, this.lastStall) > this.raiseAfter && buffer >= 8000 && bandwidth > this.cap * 1.6) {
      const next = this.cap * 1.5; this.cap = next >= (top > 0 ? top : 20_000_000) ? 0 : Math.trunc(next); this.capAt = now; return true;
    }
    return false;
  }
  jump(now: number, offset: number, target: number, buffer: number) {
    const behind = offset - target; if (behind > 90_000) return behind;
    if (this.lastStall && now - this.lastStall < 600_000) return 0;
    const j = Math.min(behind, buffer - clamp(target, 10_000, 25_000)); return j >= 5000 ? j : 0;
  }
  static believed(estimate: number, cap: number) { return cap > 0 ? Math.min(estimate, Math.trunc(cap / 0.7) + 1) : estimate; }
}

/** A player on a pretend network, stepped in pretend time. With `smooth` it follows SmoothPlay, without it it is a plain
 *  player: the same quality rule, a jump back to the live edge after every stall. Everything else is the same for both. */
export const LADDER = [600_000, 1_200_000, 2_500_000, 5_000_000];
const TARGET = 12_000;
export type Note = "stall" | "lighter" | "next" | "slow" | "raise" | "deeper";
export class SimPlayer {
  buffer = 8000; behind = TARGET; est = 4_000_000; q = 2; stalling = false; stallMs = 0; stallCount = 0; private inStall = 0; private told = 0; private lastQ = 0; private lastTick = 0;
  smooth: SmoothPlay | null; private note: (kind: Note, value?: number) => void;
  constructor(smooth: SmoothPlay | null, note: (kind: Note, value?: number) => void = () => {}) { this.smooth = smooth; this.note = note; smooth?.begin("a", 1, true); smooth?.window(90_000); }
  /** The channel is opened again, now: what was learned about the server decides how far behind live it starts. */
  reopen(now: number) { this.smooth?.begin("a", now, true); const extra = this.smooth?.extra(TARGET) ?? 0; this.behind = TARGET + extra; this.buffer = 2500; this.stalling = false; this.inStall = 0; if (extra) this.note("deeper", extra); }
  step(now: number, dt: number, bps: number) {
    const s = this.smooth, speed = s?.speed ?? 1, rate = LADDER[this.q];
    const room = Math.max(0, this.behind - this.buffer), got = Math.min((bps / rate) * dt, room);
    if (got > 0) this.est += ((room > 1000 ? bps : Math.max(bps, this.est)) - this.est) * Math.min(1, dt / 6000);
    this.buffer += got;
    if (this.stalling) {
      this.behind += dt; this.stallMs += dt; this.inStall += dt;
      const due = this.told === 0 ? STALL_MS : STALL_MS + this.told * AGAIN_MS;
      if (s && this.inStall >= due) { this.told++; const r = s.stalled(now, rate, this.est, this.q > 0, true); if (r === "lighter") { this.note("lighter", s.cap); this.pick(now, true); } else if (r === "next") this.note("next"); }
      if (this.buffer >= 2500) { this.stalling = false; if (!s) { const cut = Math.max(0, this.behind - TARGET); this.behind -= cut; this.buffer = Math.max(1500, this.buffer - cut); } }
    } else {
      const use = speed * dt; this.behind += dt - use;
      if (this.buffer <= use) { this.buffer = 0; this.stalling = true; this.stallCount++; this.inStall = 0; this.told = 0; this.note("stall"); } else this.buffer -= use;
    }
    if (now - this.lastQ > 4000) this.pick(now, false);
    if (s && now - this.lastTick > 2000) {
      this.lastTick = now; const was = s.speed; if (s.tick(now, this.buffer, this.est, LADDER[LADDER.length - 1])) this.note("raise", s.cap);
      if (s.speed < 1 && was === 1) this.note("slow", s.speed);
      if (!this.stalling) { const j = s.jump(now, this.behind, TARGET, this.buffer); this.behind -= j; this.buffer = Math.max(1000, this.buffer - j); }
    }
  }
  private pick(now: number, force: boolean) {
    this.lastQ = now; const can = SmoothPlay.believed(this.est, this.smooth?.cap ?? 0) * 0.7; let q = 0; LADDER.forEach((r, i) => { if (r <= can) q = i; });
    if (force || q < this.q || this.buffer > 5000) this.q = q;
  }
}
