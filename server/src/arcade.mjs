// Tahoe Arcade party rooms: a TV opens a room with a short code, phones join it with that code (or its QR) from any
// network, and this server relays messages between the TV ("host") and the phones ("players"). Nothing is stored:
// a room lives in memory while its TV is connected (and two minutes after, so a TV that reconnects keeps its room).
import { randomBytes, timingSafeEqual } from "node:crypto";

const CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"; // no 0/O, 1/I/L: easy to read off a TV
const CODE_RE = /^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$/;
const PID_RE = /^[A-Za-z0-9_-]{8,40}$/;
const MAX_ROOMS = 3000;
const MAX_PLAYERS = 8;
const MAX_FRAME = 4 * 1024;
const HOST_GRACE_MS = 2 * 60_000;
const PLAYER_RATE = 40; // messages per player per second (sticks send ~20/s)
const HOST_RATE = 200;  // messages per room per second

const sse = (res, cors) => res.writeHead(200, {
  "Content-Type": "text/event-stream; charset=utf-8",
  "Cache-Control": "no-cache, no-transform",
  Connection: "keep-alive",
  "X-Accel-Buffering": "no",
  ...cors,
});
const write = (res, event, data) => { try { res.write(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`); return true; } catch { return false; } };
const same = (a, b) => { const x = Buffer.from(String(a)), y = Buffer.from(String(b)); return x.length === y.length && timingSafeEqual(x, y); };
const cleanName = (s) => String(s || "").replace(/[\u0000-\u001f<>]/g, "").trim().slice(0, 16);

/** Counts per key within one second. */
function rate(limit) {
  let sec = 0; const n = new Map();
  return (key) => {
    const now = Math.floor(Date.now() / 1000);
    if (now !== sec) { sec = now; n.clear(); }
    const c = (n.get(key) || 0) + 1; n.set(key, c);
    return c <= limit;
  };
}

export function createArcade() {
  const rooms = new Map(); // code -> { key, host: res|null, hostGoneAt, players: Map<pid,{name,res,lastSeen}>, createdAt }
  const playerRate = rate(PLAYER_RATE), hostRate = rate(HOST_RATE);

  function newCode() {
    for (let i = 0; i < 50; i++) {
      const b = randomBytes(6);
      let c = "";
      for (const x of b) c += CODE_CHARS[x % CODE_CHARS.length];
      if (!rooms.has(c)) return c;
    }
    return null;
  }

  function roster(r) {
    return [...r.players.entries()].map(([pid, p]) => ({ pid, name: p.name, online: !!p.res }));
  }

  /** POST /api/arcade/rooms → { code, key }. The key lets only this TV act as the room's host. */
  function create() {
    if (rooms.size >= MAX_ROOMS) sweep();
    if (rooms.size >= MAX_ROOMS) return { status: 503, body: { error: "Arcade is full, try again shortly" } };
    const code = newCode();
    if (!code) return { status: 503, body: { error: "No free room code" } };
    const key = randomBytes(18).toString("base64url");
    rooms.set(code, { key, host: null, hostGoneAt: Date.now(), players: new Map(), createdAt: Date.now() });
    return { status: 201, body: { code, key, max_players: MAX_PLAYERS } };
  }

  /** GET /api/arcade/host?code&key: the TV's stream of joins, leaves and player messages. */
  function host(code, key, req, res, cors) {
    const r = rooms.get(code);
    if (!r || !same(r.key, key)) { res.writeHead(404, cors); res.end(); return; }
    if (r.host) { try { r.host.end(); } catch { /* old */ } }
    r.host = res; r.hostGoneAt = 0;
    sse(res, cors);
    write(res, "hello", { code, players: roster(r) });
    for (const p of r.players.values()) if (p.res) write(p.res, "host", { online: true });
    req.on("close", () => {
      if (r.host !== res) return;
      r.host = null; r.hostGoneAt = Date.now();
      for (const p of r.players.values()) if (p.res) write(p.res, "host", { online: false });
    });
  }

  /** GET /api/arcade/play?code&pid&name: a phone's stream of what the TV sends it. The same pid rejoins its seat. */
  function play(code, pid, name, req, res, cors) {
    const r = rooms.get(code);
    if (!r) { res.writeHead(404, cors); res.end(); return; }
    if (!PID_RE.test(pid || "")) { res.writeHead(400, cors); res.end(); return; }
    let p = r.players.get(pid);
    if (!p) {
      if (r.players.size >= MAX_PLAYERS) {
        // a full room makes room by forgetting a seat whose phone left long ago
        const stale = [...r.players.entries()].find(([, q]) => !q.res && Date.now() - q.lastSeen > 10 * 60_000);
        if (!stale) { res.writeHead(409, { "Content-Type": "application/json", ...cors }); res.end('{"error":"Room is full"}'); return; }
        r.players.delete(stale[0]);
      }
      p = { name: cleanName(name) || "Pemain", res: null, lastSeen: Date.now() };
      r.players.set(pid, p);
    } else if (name) p.name = cleanName(name) || p.name;
    if (p.res) { try { p.res.end(); } catch { /* replaced by the newer connection */ } }
    p.res = res; p.lastSeen = Date.now();
    sse(res, cors);
    write(res, "hello", { code, pid, host: !!r.host });
    if (r.host) write(r.host, "join", { pid, name: p.name });
    req.on("close", () => {
      if (p.res !== res) return;
      p.res = null; p.lastSeen = Date.now();
      if (r.host) write(r.host, "leave", { pid });
    });
  }

  /** Why a phone could not join: 404 no such room, 409 full, 200 it can. */
  function check(code, pid) {
    const r = rooms.get(code);
    if (!r) return 404;
    return r.players.has(pid) || r.players.size < MAX_PLAYERS ? 200 : 409;
  }

  function parse(body) {
    if (typeof body !== "string" || !body.length || Buffer.byteLength(body) > MAX_FRAME) return null;
    try { const o = JSON.parse(body); return o && typeof o === "object" ? o : null; } catch { return null; }
  }

  /** POST /api/arcade/play/send?code&pid: a phone's input to the TV. */
  function fromPlayer(code, pid, body) {
    const r = rooms.get(code);
    const p = r && r.players.get(pid);
    if (!p || !p.res) return { status: 404 };
    const data = parse(body);
    if (!data) return { status: 400 };
    if (!playerRate(code + pid)) return { status: 429 };
    p.lastSeen = Date.now();
    if (!r.host) return { status: 202 };
    write(r.host, "msg", { pid, data });
    return { status: 200 };
  }

  /** POST /api/arcade/host/send?code&key: the TV's message to one player ("to": pid) or all ("to": "*"). */
  function fromHost(code, key, body) {
    const r = rooms.get(code);
    if (!r || !same(r.key, key)) return { status: 404 };
    const o = parse(body);
    if (!o || typeof o.to !== "string" || o.data === undefined) return { status: 400 };
    if (!hostRate(code)) return { status: 429 };
    if (o.to === "*") {
      for (const p of r.players.values()) if (p.res) write(p.res, "msg", o.data);
    } else {
      const p = r.players.get(o.to);
      if (p && p.res) write(p.res, "msg", o.data);
      if (o.kick === true && p) { try { p.res && p.res.end(); } catch { /* gone */ } r.players.delete(o.to); }
    }
    return { status: 200 };
  }

  /** Forgets rooms whose TV left more than the grace period ago. */
  function sweep() {
    const now = Date.now();
    for (const [code, r] of rooms) {
      if (!r.host && r.hostGoneAt && now - r.hostGoneAt > HOST_GRACE_MS) {
        for (const p of r.players.values()) if (p.res) { write(p.res, "closed", {}); try { p.res.end(); } catch { /* gone */ } }
        rooms.delete(code);
      }
    }
  }

  function ping() {
    sweep();
    for (const r of rooms.values()) {
      if (r.host) { try { r.host.write(": ping\n\n"); } catch { /* close handler cleans up */ } }
      for (const p of r.players.values()) if (p.res) { try { p.res.write(": ping\n\n"); } catch { /* idem */ } }
    }
  }

  function closeAll() {
    for (const r of rooms.values()) {
      try { r.host && r.host.end(); } catch { /* ignore */ }
      for (const p of r.players.values()) { try { p.res && p.res.end(); } catch { /* ignore */ } }
    }
    rooms.clear();
  }

  const validCode = (c) => CODE_RE.test(String(c || "").toUpperCase());
  return { create, host, play, check, fromPlayer, fromHost, ping, sweep, closeAll, validCode, size: () => rooms.size, MAX_PLAYERS };
}
