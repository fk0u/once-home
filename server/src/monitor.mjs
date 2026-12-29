// Which channels work: the health check on GitHub (tools/health_sentinel.py) writes data/health/channels.json every half
// hour; this reads it, remembers every change and tells the admin's own devices when a national channel dies or returns.
// States: up · limited (answers, but only inside Indonesia, where the check does not run) · down · unknown.

const STATES = ["up", "limited", "down", "unknown"];

export function createMonitor({ db, fetchChannels, notify }) {
  db.exec(`
    CREATE TABLE IF NOT EXISTS channel_state (
      id TEXT PRIMARY KEY, name TEXT NOT NULL, national INTEGER NOT NULL DEFAULT 0, state TEXT NOT NULL, since INTEGER NOT NULL,
      up INTEGER NOT NULL DEFAULT 0, limited INTEGER NOT NULL DEFAULT 0, down INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE IF NOT EXISTS channel_events (
      id INTEGER PRIMARY KEY AUTOINCREMENT, channel_id TEXT NOT NULL, name TEXT NOT NULL, national INTEGER NOT NULL,
      was TEXT NOT NULL, now TEXT NOT NULL, at INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS channel_events_at ON channel_events (at);`);
  const get = (k, d) => { const r = db.prepare("SELECT value FROM admin_config WHERE key = ?").get(k); try { return r ? JSON.parse(r.value) : d; } catch { return d; } };
  const set = (k, v) => db.prepare("INSERT INTO admin_config (key, value, updated_at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at").run(k, JSON.stringify(v), Date.now());
  let error = "", busy = false;

  function apply(doc, now = Date.now()) {
    const at = Date.parse(doc?.checked_at_utc || "");
    const list = (Array.isArray(doc?.channels) ? doc.channels : []).filter((c) => c && typeof c.id === "string" && c.id && STATES.includes(c.state)).slice(0, 5000);
    if (!at || !list.length) throw new Error("unreadable channel report");
    if (at <= get("channels_checked", 0)) return null; // nothing new
    const old = new Map(db.prepare("SELECT * FROM channel_state").all().map((r) => [r.id, r]));
    const first = old.size === 0;
    for (const c of list) if (c.state === "unknown" && old.has(c.id)) c.state = old.get(c.id).state; // one failed look is not news yet
    const died = [], back = [], events = [];
    for (const c of list) {
      const o = old.get(c.id);
      if (!o || o.state === c.state) continue;
      events.push([c.id, String(c.name).slice(0, 120), c.national ? 1 : 0, o.state, c.state, at]);
      if (c.national && c.state === "down") died.push(c);
      if (c.national && o.state === "down" && (c.state === "up" || c.state === "limited")) back.push(c);
    }
    // Half of the national channels gone at once is the checker's network, not the channels: wait for the next check
    const alive = [...old.values()].filter((o) => o.national && (o.state === "up" || o.state === "limited")).length;
    if (alive >= 4 && died.length * 2 >= alive) throw new Error(`${died.length} of ${alive} national channels failed at once: check skipped`);
    db.exec("BEGIN");
    try {
      const put = db.prepare(`INSERT INTO channel_state (id, name, national, state, since, up, limited, down) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(id) DO UPDATE SET name = excluded.name, national = excluded.national, up = excluded.up, limited = excluded.limited, down = excluded.down,
        since = CASE WHEN state = excluded.state THEN since ELSE excluded.since END, state = excluded.state`);
      for (const c of list) put.run(c.id, String(c.name).slice(0, 120), c.national ? 1 : 0, c.state, at, Number(c.up) || 0, Number(c.limited) || 0, Number(c.down) || 0);
      const ids = new Set(list.map((c) => c.id)), del = db.prepare("DELETE FROM channel_state WHERE id = ?");
      for (const id of old.keys()) if (!ids.has(id)) del.run(id); // no longer in any list
      const ev = db.prepare("INSERT INTO channel_events (channel_id, name, national, was, now, at) VALUES (?, ?, ?, ?, ?, ?)");
      for (const e of events) ev.run(...e);
      db.prepare("DELETE FROM channel_events WHERE at < ?").run(now - 30 * 86400_000);
      set("channels_checked", at);
      db.exec("COMMIT");
    } catch (e) { db.exec("ROLLBACK"); throw e; }
    if (!first) for (const [cs, title] of [[died, "Saluran mati"], [back, "Saluran hidup lagi"]]) {
      if (cs.length) for (const device of get("alert_devices", [])) notify(device, title, cs.map((c) => c.name).join(", ").slice(0, 700));
    }
    return { died: died.length, back: back.length, events: events.length };
  }

  return {
    apply,
    async sync() {
      if (busy) return null;
      busy = true;
      try { const r = apply(await fetchChannels()); error = ""; return r; } catch (e) { error = String(e.message || e); return null; } finally { busy = false; }
    },
    report() {
      const rank = { down: 0, limited: 1, unknown: 2, up: 3 };
      const channels = db.prepare("SELECT * FROM channel_state").all().map((r) => ({ ...r, national: !!r.national }))
        .sort((a, b) => b.national - a.national || rank[a.state] - rank[b.state] || a.name.localeCompare(b.name));
      return { checked_at: get("channels_checked", 0), error, channels, events: db.prepare("SELECT * FROM channel_events ORDER BY id DESC LIMIT 60").all() };
    },
    alertsOn: (id) => get("alert_devices", []).includes(id),
    setAlerts(id, on) { const l = get("alert_devices", []).filter((x) => x !== id); if (on) l.push(id); set("alert_devices", l.slice(-10)); },
  };
}
