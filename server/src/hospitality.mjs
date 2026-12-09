// ONCE+ Hospitality (Enterprise plan): hotels and guest houses, each a "client" with its own TVs, content and staff
// dashboard.
//  - owner (ONCE admin cookie):       /api/admin/hospitality/*   create clients, issue / rotate tokens
//  - hotel management (manage token): /api/hospitality/manage/*  branding, Channel 0, VOD, info, facilities, menu,
//                                                                 guests per room, live orders and help requests
//  - TVs in rooms (tv token):         /api/hospitality/tv*       one bundle per room + posting orders / help
// Tokens are random, shown once, and only their SHA-256 is stored. The manage token is sent in the X-Hotel-Token
// header (the dashboard reads it from ?t= once, then drops it from the address bar).
import { createHash, randomBytes, randomUUID } from "node:crypto";
import { clientIp, RateWindow } from "./net.mjs";

const sha = (s) => createHash("sha256").update(String(s)).digest("hex");
const newToken = (prefix) => prefix + randomBytes(24).toString("base64url");
const str = (v, max = 160) => String(v ?? "").replace(/[\u0000-\u001f\u007f]/g, " ").trim().slice(0, max);
const longStr = (v, max = 1000) => String(v ?? "").replace(/[\u0000-\u0009\u000b-\u001f\u007f]/g, " ").trim().slice(0, max);
const url = (v) => {
  const s = str(v, 600);
  return /^https?:\/\/[^\s]+$/i.test(s) ? s : "";
};
const color = (v, d) => (/^#[0-9a-fA-F]{6}$/.test(String(v || "")) ? String(v) : d);
const KINDS = ["hotel", "guesthouse"];
const STATUSES = ["new", "in_progress", "done", "cancelled"];
const ROOM = /^[A-Za-z0-9-]{1,12}$/;

export const DEFAULT_HOSP_CONFIG = {
  branding: { name: "", subtitle: "", accent: "#FF8A5C", logo_url: "", wallpaper_url: "" },
  greeting: "Selamat datang, {title} {name}",
  greeting_empty: "Selamat datang",
  wifi: "",
  channel0: [], // {title, url, kind: video|image|stream, seconds}
  vod: [], // {title, url, poster, category}
  promos: [], // {title, body, image}
  info: [], // {title, body}
  facilities: [], // {title, body, hours, status: open|closed|booking, image}
  menu: [], // {category, name, desc, price, image, available}
  help: [
    { id: "reception", title: "Resepsionis", desc: "Hubungi meja depan" },
    { id: "housekeeping", title: "Housekeeping", desc: "Handuk, bantal, bersih-bersih" },
    { id: "maintenance", title: "Teknisi", desc: "AC, lampu, air panas" },
    { id: "transport", title: "Antar jemput", desc: "Bandara & kota" },
  ],
};

/** Cleans a config sent by a hotel: only known fields, capped lists and strings, http(s) URLs only. */
export function cleanConfig(c) {
  const d = DEFAULT_HOSP_CONFIG;
  const list = (v, max, f) => (Array.isArray(v) ? v.slice(0, max).map(f).filter(Boolean) : []);
  const b = c?.branding || {};
  return {
    branding: {
      name: str(b.name, 80), subtitle: str(b.subtitle, 120), accent: color(b.accent, d.branding.accent),
      logo_url: url(b.logo_url), wallpaper_url: url(b.wallpaper_url),
    },
    greeting: str(c?.greeting, 120) || d.greeting,
    greeting_empty: str(c?.greeting_empty, 120) || d.greeting_empty,
    wifi: str(c?.wifi, 120),
    channel0: list(c?.channel0, 50, (x) => {
      const u = url(x?.url);
      if (!u) return null;
      const kind = ["video", "image", "stream"].includes(x?.kind) ? x.kind : "video";
      return { title: str(x?.title, 120), url: u, kind, seconds: Math.max(3, Math.min(3600, Number(x?.seconds) || 10)) };
    }),
    vod: list(c?.vod, 200, (x) => (url(x?.url) ? { title: str(x?.title, 120), url: url(x.url), poster: url(x?.poster), category: str(x?.category, 40) } : null)),
    promos: list(c?.promos, 30, (x) => (str(x?.title) ? { title: str(x.title, 120), body: longStr(x?.body, 600), image: url(x?.image) } : null)),
    info: list(c?.info, 30, (x) => (str(x?.title) ? { title: str(x.title, 120), body: longStr(x?.body, 1500) } : null)),
    facilities: list(c?.facilities, 40, (x) =>
      str(x?.title)
        ? { title: str(x.title, 120), body: longStr(x?.body, 600), hours: str(x?.hours, 80), status: ["open", "closed", "booking"].includes(x?.status) ? x.status : "open", image: url(x?.image) }
        : null),
    menu: list(c?.menu, 300, (x) =>
      str(x?.name)
        ? { category: str(x?.category, 40) || "Menu", name: str(x.name, 120), desc: str(x?.desc, 300), price: Math.max(0, Math.min(1e9, Math.round(Number(x?.price) || 0))), image: url(x?.image), available: x?.available !== false }
        : null),
    help: Array.isArray(c?.help) ? list(c.help, 12, (x) => (str(x?.title) ? { id: str(x?.id, 32).replace(/[^a-z0-9_-]/gi, "") || randomUUID().slice(0, 8), title: str(x.title, 60), desc: str(x?.desc, 120) } : null)) : d.help,
  };
}

export function migrateHospitality(db) {
  db.exec(`
    CREATE TABLE IF NOT EXISTS hosp_clients (
      id TEXT PRIMARY KEY,
      name TEXT NOT NULL,
      kind TEXT NOT NULL DEFAULT 'hotel',
      plan TEXT NOT NULL DEFAULT 'enterprise',
      status TEXT NOT NULL DEFAULT 'active',
      manage_hash TEXT NOT NULL UNIQUE,
      tv_hash TEXT NOT NULL UNIQUE,
      config TEXT NOT NULL,
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS hosp_rooms (
      client_id TEXT NOT NULL REFERENCES hosp_clients(id) ON DELETE CASCADE,
      room TEXT NOT NULL,
      guest_name TEXT NOT NULL DEFAULT '',
      guest_title TEXT NOT NULL DEFAULT '',
      checkout TEXT NOT NULL DEFAULT '',
      last_seen_at INTEGER,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (client_id, room)
    );
    CREATE TABLE IF NOT EXISTS hosp_requests (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      client_id TEXT NOT NULL REFERENCES hosp_clients(id) ON DELETE CASCADE,
      room TEXT NOT NULL,
      kind TEXT NOT NULL,
      payload TEXT NOT NULL,
      status TEXT NOT NULL DEFAULT 'new',
      staff TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS idx_hosp_req_client ON hosp_requests(client_id, created_at DESC);
  `);
}

const parse = (s, d) => { try { return JSON.parse(s); } catch { return d; } };

export function createHospitality({ db, sendJson, readJsonBody, requireAdmin, addAudit }) {
  migrateHospitality(db);
  const tvPosts = new RateWindow(30, 600_000); // per TV address: 30 orders / help calls per 10 minutes
  const bundleHits = new RateWindow(240, 600_000);

  // Instant updates: each TV keeps one event stream open; any change for its hotel (or its room) sends "changed",
  // and the TV re-fetches its bundle. Tiny payload, no data in the stream itself.
  const streams = new Map(); // client id -> Set<{ room, res }>
  const MAX_STREAMS_PER_CLIENT = 2000;
  const notify = (clientId, room = null, what = "changed") => {
    for (const s of streams.get(clientId) || []) {
      if (room !== null && s.room !== room) continue;
      try { s.res.write(`event: ${what}\ndata: {}\n\n`); } catch { /* closed; cleaned up on 'close' */ }
    }
  };
  // Staff alerts: every open hotel dashboard holds one stream; new orders / help calls and status changes are pushed
  // the moment they happen, with the request itself, so the dashboard can ring and update without polling.
  const staff = new Map(); // client id -> Set<res>
  const MAX_STAFF_STREAMS = 50;
  const staffNotify = (clientId, ev, data) => {
    for (const r of staff.get(clientId) || []) { try { r.write(`event: ${ev}\ndata: ${JSON.stringify(data)}\n\n`); } catch { /* gone */ } }
  };
  // Streams authenticate once at connect: when a token is rotated or the hotel disabled/deleted, end them so the old
  // token stops receiving anything at once (they reconnect and get 401).
  const closeStreams = (clientId, { staffToo = true, tvToo = true } = {}) => {
    if (staffToo) { for (const r of staff.get(clientId) || []) { try { r.end(); } catch { /* gone */ } } staff.delete(clientId); }
    if (tvToo) { for (const s of streams.get(clientId) || []) { try { s.res.end(); } catch { /* gone */ } } streams.delete(clientId); }
  };
  const requestById = (id) => {
    const r = db.prepare("SELECT * FROM hosp_requests WHERE id = ?").get(id);
    return r ? { ...r, payload: parse(r.payload, {}) } : null;
  };
  const ping = setInterval(() => {
    for (const set of staff.values()) for (const r of set) { try { r.write(": ping\n\n"); } catch { /* gone */ } }
    for (const set of streams.values()) for (const s of set) { try { s.res.write(": ping\n\n"); } catch { /* gone */ } }
  }, 25_000);
  ping.unref?.();

  const clientBy = (col, token) => (token ? db.prepare(`SELECT * FROM hosp_clients WHERE ${col} = ? AND status != 'disabled'`).get(sha(token)) : null);
  const config = (c) => ({ ...DEFAULT_HOSP_CONFIG, ...parse(c.config, {}) });
  const publicClient = (c) => ({ id: c.id, name: c.name, kind: c.kind, plan: c.plan, status: c.status, created_at: c.created_at, updated_at: c.updated_at });
  const requests = (clientId, where = "", args = []) =>
    db.prepare(`SELECT * FROM hosp_requests WHERE client_id = ? ${where} ORDER BY created_at DESC LIMIT 100`).all(clientId, ...args)
      .map((r) => ({ ...r, payload: parse(r.payload, {}) }));
  const greetingFor = (cfg, room) => {
    if (!room?.guest_name) return cfg.greeting_empty;
    return cfg.greeting.replace("{title}", room.guest_title || "").replace("{name}", room.guest_name).replace(/\s+/g, " ").trim();
  };

  async function handle(req, res, path, method, u, cors) {
    // ------------------------------------------------------------------ owner
    if (path.startsWith("/api/admin/hospitality")) {
      const admin = requireAdmin(req, res, cors);
      if (!admin) return true;
      if (method === "GET" && path === "/api/admin/hospitality/clients") {
        const rows = db.prepare(`SELECT c.*,
            (SELECT COUNT(*) FROM hosp_rooms r WHERE r.client_id = c.id) AS rooms,
            (SELECT COUNT(*) FROM hosp_rooms r WHERE r.client_id = c.id AND r.last_seen_at > ?) AS tvs_online,
            (SELECT COUNT(*) FROM hosp_requests q WHERE q.client_id = c.id AND q.status IN ('new','in_progress')) AS open_requests
          FROM hosp_clients c ORDER BY c.created_at DESC`).all(Date.now() - 15 * 60_000);
        return sendJson(res, 200, { clients: rows.map((r) => ({ ...publicClient(r), rooms: r.rooms, tvs_online: r.tvs_online, open_requests: r.open_requests })) }, cors), true;
      }
      if (method === "POST" && path === "/api/admin/hospitality/clients") {
        const body = await readJsonBody(req);
        const name = str(body.name, 80);
        if (!name) return sendJson(res, 400, { error: "name required" }, cors), true;
        const kind = KINDS.includes(body.kind) ? body.kind : "hotel";
        const id = randomUUID(), manage = newToken("hm_"), tv = newToken("ht_"), now = Date.now();
        const cfg = cleanConfig({ ...DEFAULT_HOSP_CONFIG, branding: { ...DEFAULT_HOSP_CONFIG.branding, name } });
        db.prepare("INSERT INTO hosp_clients (id, name, kind, manage_hash, tv_hash, config, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
          .run(id, name, kind, sha(manage), sha(tv), JSON.stringify(cfg), now, now);
        addAudit(db, admin.username, "hospitality_client_created", `${id} ${name}`);
        return sendJson(res, 201, { client: publicClient(db.prepare("SELECT * FROM hosp_clients WHERE id = ?").get(id)), manage_token: manage, tv_token: tv }, cors), true;
      }
      const m = path.match(/^\/api\/admin\/hospitality\/clients\/([0-9a-f-]{36})(\/rotate)?$/);
      if (m) {
        const c = db.prepare("SELECT * FROM hosp_clients WHERE id = ?").get(m[1]);
        if (!c) return sendJson(res, 404, { error: "Unknown client" }, cors), true;
        if (method === "POST" && m[2]) {
          const body = await readJsonBody(req);
          const which = body.which === "tv" ? "tv" : "manage";
          const t = newToken(which === "tv" ? "ht_" : "hm_");
          db.prepare(`UPDATE hosp_clients SET ${which === "tv" ? "tv_hash" : "manage_hash"} = ?, updated_at = ? WHERE id = ?`).run(sha(t), Date.now(), c.id);
          addAudit(db, admin.username, "hospitality_token_rotated", `${c.id} ${which}`);
          closeStreams(c.id, { staffToo: which === "manage", tvToo: which === "tv" });
          return sendJson(res, 200, { [which === "tv" ? "tv_token" : "manage_token"]: t }, cors), true;
        }
        if (method === "PATCH" && !m[2]) {
          const body = await readJsonBody(req);
          const status = ["active", "trial", "disabled"].includes(body.status) ? body.status : c.status;
          db.prepare("UPDATE hosp_clients SET status = ?, name = ?, updated_at = ? WHERE id = ?").run(status, str(body.name, 80) || c.name, Date.now(), c.id);
          notify(c.id);
          if (status === "disabled") closeStreams(c.id);
          addAudit(db, admin.username, "hospitality_client_updated", `${c.id} ${status}`);
          return sendJson(res, 200, { client: publicClient(db.prepare("SELECT * FROM hosp_clients WHERE id = ?").get(c.id)) }, cors), true;
        }
        if (method === "DELETE" && !m[2]) {
          db.prepare("DELETE FROM hosp_clients WHERE id = ?").run(c.id);
          closeStreams(c.id);
          addAudit(db, admin.username, "hospitality_client_deleted", `${c.id} ${c.name}`);
          return sendJson(res, 200, { ok: true }, cors), true;
        }
      }
      return sendJson(res, 404, { error: "Not found" }, cors), true;
    }

    // ------------------------------------------------------------------ hotel management
    if (path.startsWith("/api/hospitality/manage")) {
      const c = clientBy("manage_hash", req.headers["x-hotel-token"]);
      if (!c) return sendJson(res, 401, { error: "Invalid or revoked dashboard link" }, { ...cors, "Cache-Control": "no-store" }), true;
      const h = { ...cors, "Cache-Control": "no-store" };
      if (method === "GET" && path === "/api/hospitality/manage") {
        const rooms = db.prepare("SELECT room, guest_name, guest_title, checkout, last_seen_at, updated_at FROM hosp_rooms WHERE client_id = ? ORDER BY room").all(c.id);
        return sendJson(res, 200, { client: publicClient(c), config: config(c), rooms, requests: requests(c.id) }, h), true;
      }
      if (method === "GET" && path === "/api/hospitality/manage/requests") {
        return sendJson(res, 200, { requests: requests(c.id) }, h), true;
      }
      if (method === "PUT" && path === "/api/hospitality/manage/config") {
        const body = await readJsonBody(req);
        const cfg = cleanConfig(body.config || {});
        db.prepare("UPDATE hosp_clients SET config = ?, updated_at = ? WHERE id = ?").run(JSON.stringify(cfg), Date.now(), c.id);
        notify(c.id);
        return sendJson(res, 200, { config: cfg }, h), true;
      }
      const rm = path.match(/^\/api\/hospitality\/manage\/rooms\/([^/]+)$/);
      if (rm) {
        const room = decodeURIComponent(rm[1]);
        if (!ROOM.test(room)) return sendJson(res, 400, { error: "Room: letters, numbers, dash (max 12)" }, h), true;
        if (method === "PUT") {
          const body = await readJsonBody(req);
          db.prepare(`INSERT INTO hosp_rooms (client_id, room, guest_name, guest_title, checkout, updated_at) VALUES (?,?,?,?,?,?)
            ON CONFLICT(client_id, room) DO UPDATE SET guest_name = excluded.guest_name, guest_title = excluded.guest_title,
            checkout = excluded.checkout, updated_at = excluded.updated_at`)
            .run(c.id, room, str(body.guest_name, 80), str(body.guest_title, 20), str(body.checkout, 40), Date.now());
          notify(c.id, room);
          return sendJson(res, 200, { ok: true }, h), true;
        }
        if (method === "DELETE") {
          db.prepare("DELETE FROM hosp_rooms WHERE client_id = ? AND room = ?").run(c.id, room);
          notify(c.id, room);
          return sendJson(res, 200, { ok: true }, h), true;
        }
      }
      const qm = path.match(/^\/api\/hospitality\/manage\/requests\/(\d+)$/);
      if (qm && method === "PATCH") {
        const body = await readJsonBody(req);
        const r = db.prepare("SELECT * FROM hosp_requests WHERE id = ? AND client_id = ?").get(Number(qm[1]), c.id);
        if (!r) return sendJson(res, 404, { error: "Unknown request" }, h), true;
        const status = STATUSES.includes(body.status) ? body.status : r.status;
        db.prepare("UPDATE hosp_requests SET status = ?, staff = ?, updated_at = ? WHERE id = ?").run(status, body.staff !== undefined ? str(body.staff, 60) : r.staff, Date.now(), r.id);
        notify(c.id, r.room, "request");
        staffNotify(c.id, "updated", requestById(r.id));
        return sendJson(res, 200, { ok: true }, h), true;
      }
      if (method === "GET" && path === "/api/hospitality/manage/events") {
        let set = staff.get(c.id);
        if (!set) staff.set(c.id, (set = new Set()));
        if (set.size >= MAX_STAFF_STREAMS) return sendJson(res, 429, { error: "Too many dashboards open" }, h), true;
        res.writeHead(200, { "Content-Type": "text/event-stream; charset=utf-8", "Cache-Control": "no-cache, no-transform",
          Connection: "keep-alive", "X-Accel-Buffering": "no", ...cors });
        res.write("retry: 3000\nevent: hello\ndata: {}\n\n");
        set.add(res);
        req.on("close", () => { set.delete(res); if (!set.size && staff.get(c.id) === set) staff.delete(c.id); });
        return true;
      }
      return sendJson(res, 404, { error: "Not found" }, h), true;
    }

    // ------------------------------------------------------------------ TVs
    if (path === "/api/hospitality/tv/events" && method === "GET") {
      const h = { ...cors, "Cache-Control": "no-store" };
      const c = clientBy("tv_hash", req.headers["x-hotel-token"]);
      if (!c) return sendJson(res, 401, { error: "Unknown TV token" }, h), true;
      const room = str(u.searchParams.get("room"), 12);
      if (!ROOM.test(room)) return sendJson(res, 400, { error: "room required" }, h), true;
      let set = streams.get(c.id);
      if (!set) streams.set(c.id, (set = new Set()));
      for (const old of set) if (old.room === room && old.ip === clientIp(req)) { set.delete(old); try { old.res.end(); } catch { /* gone */ } }
      if (set.size >= MAX_STREAMS_PER_CLIENT) return sendJson(res, 429, { error: "Too many TVs connected" }, h), true;
      res.writeHead(200, { "Content-Type": "text/event-stream; charset=utf-8", "Cache-Control": "no-cache, no-transform",
        Connection: "keep-alive", "X-Accel-Buffering": "no", ...cors });
      res.write("retry: 5000\nevent: hello\ndata: {}\n\n");
      const s = { room, res, ip: clientIp(req) };
      set.add(s);
      req.on("close", () => { set.delete(s); if (!set.size && streams.get(c.id) === set) streams.delete(c.id); });
      return true;
    }
    if (path === "/api/hospitality/tv" || path === "/api/hospitality/tv/requests") {
      const h = { ...cors, "Cache-Control": "no-store" };
      const c = clientBy("tv_hash", req.headers["x-hotel-token"]);
      if (!c) return sendJson(res, 401, { error: "Unknown TV token" }, h), true;
      const room = str(u.searchParams.get("room"), 12);
      if (!ROOM.test(room)) return sendJson(res, 400, { error: "room required" }, h), true;
      const ip = clientIp(req);
      if (method === "GET" && path === "/api/hospitality/tv") {
        if (!bundleHits.hit(ip)) return sendJson(res, 429, { error: "Too many requests" }, h), true;
        db.prepare(`INSERT INTO hosp_rooms (client_id, room, last_seen_at, updated_at) VALUES (?,?,?,?)
          ON CONFLICT(client_id, room) DO UPDATE SET last_seen_at = excluded.last_seen_at`).run(c.id, room, Date.now(), Date.now());
        const r = db.prepare("SELECT * FROM hosp_rooms WHERE client_id = ? AND room = ?").get(c.id, room);
        const cfg = config(c);
        return sendJson(res, 200, {
          client: { name: c.name, kind: c.kind }, room, guest: { name: r?.guest_name || "", title: r?.guest_title || "", checkout: r?.checkout || "" },
          ...cfg, greeting: greetingFor(cfg, r),
          requests: requests(c.id, "AND room = ? AND created_at > ?", [room, Date.now() - 24 * 3600_000]).slice(0, 10),
        }, h), true;
      }
      if (method === "GET" && path === "/api/hospitality/tv/requests") {
        return sendJson(res, 200, { requests: requests(c.id, "AND room = ? AND created_at > ?", [room, Date.now() - 24 * 3600_000]).slice(0, 10) }, h), true;
      }
      if (method === "POST" && path === "/api/hospitality/tv/requests") {
        if (!tvPosts.hit(ip)) return sendJson(res, 429, { error: "Too many requests" }, h), true;
        const body = await readJsonBody(req);
        const cfg = config(c);
        let kind, payload;
        if (body.kind === "order") {
          const byName = new Map(cfg.menu.filter((m) => m.available).map((m) => [m.name, m]));
          const items = (Array.isArray(body.items) ? body.items : []).slice(0, 30)
            .map((i) => ({ m: byName.get(str(i?.name, 120)), qty: Math.max(1, Math.min(20, Math.round(Number(i?.qty) || 1))) }))
            .filter((i) => i.m).map((i) => ({ name: i.m.name, qty: i.qty, price: i.m.price }));
          if (!items.length) return sendJson(res, 400, { error: "empty order" }, h), true;
          kind = "order";
          payload = { items, total: items.reduce((s, i) => s + i.price * i.qty, 0), note: str(body.note, 200) };
        } else if (body.kind === "help") {
          const opt = cfg.help.find((x) => x.id === str(body.id, 32));
          const emergency = body.id === "emergency", booking = body.id === "booking"; // built in: SOS and facility bookings
          if (!opt && !emergency && !booking) return sendJson(res, 400, { error: "unknown help option" }, h), true;
          kind = "help";
          payload = { id: opt ? opt.id : body.id, title: emergency ? "DARURAT" : booking ? str(body.note, 120) || "Reservasi fasilitas" : opt.title, note: booking ? "" : str(body.note, 200), urgent: emergency };
        } else return sendJson(res, 400, { error: "kind must be order or help" }, h), true;
        const now = Date.now();
        const id = db.prepare("INSERT INTO hosp_requests (client_id, room, kind, payload, created_at, updated_at) VALUES (?,?,?,?,?,?)")
          .run(c.id, room, kind, JSON.stringify(payload), now, now).lastInsertRowid;
        staffNotify(c.id, "new", requestById(Number(id)));
        return sendJson(res, 201, { id: Number(id), status: "new" }, h), true;
      }
      if (method === "POST" && path === "/api/hospitality/tv") return sendJson(res, 405, { error: "Method not allowed" }, h), true;
    }
    return false;
  }

  return { handle, notify, close: () => {
    clearInterval(ping);
    for (const set of streams.values()) for (const st of set) { try { st.res.end(); } catch { /* gone */ } }
    for (const set of staff.values()) for (const r of set) { try { r.end(); } catch { /* gone */ } }
    streams.clear(); staff.clear();
  } };
}
