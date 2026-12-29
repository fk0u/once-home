import { DatabaseSync } from "node:sqlite";
import { mkdirSync } from "node:fs";
import { dirname } from "node:path";

const DEFAULT_UPDATE_POLICY = {
  force_modal: false,
  min_version_code: 0,
  min_version: "",
  recommended_version: "",
  modal_title: "",
  modal_message: "",
};

const DEFAULT_CHANNEL_OVERRIDES = {
  blocked_urls: [],
  blocked_hosts: [],
  announcement: "",
  featured_notice: "",
};

// Per platform: the lowest supported app version, exact versions that are switched off, and the text shown with
// the "please update" screen. Empty min = no minimum.
export const VERSION_PLATFORMS = ["tv", "phone", "desktop", "webos"];
const DEFAULT_VERSION_POLICY = Object.fromEntries(VERSION_PLATFORMS.map((p) => [p, { min: "", blocked: [], message: "" }]));
// ONCE+ Hospitality: the separate apps the launcher installs on tap. Empty url = the app's built-in default.
export const HOSPITALITY_APPS = ["karkade", "onmusic"];
/** Rows saved before checksums were required: a pair TVs would refuse (non-https or no sha256) is served as unset. */
function safeHospitalityApp(v) {
  const url = String(v.url || ""), sha256 = String(v.sha256 || "").toLowerCase();
  return /^https:\/\/\S{4,500}$/.test(url) && /^[0-9a-f]{64}$/.test(sha256) ? { url, sha256 } : { url: "", sha256: "" };
}
const DEFAULT_HOSPITALITY_APPS = Object.fromEntries(HOSPITALITY_APPS.map((a) => [a, { url: "", sha256: "" }]));

/**
 * Embedded SQLite data store for ONCE devices, notifications, configs, and admin users.
 */
export function openDb(dbPath) {
  if (dbPath !== ":memory:") {
    mkdirSync(dirname(dbPath), { recursive: true });
  }
  const db = new DatabaseSync(dbPath);
  db.exec(`
    PRAGMA journal_mode = WAL;
    PRAGMA busy_timeout = 5000;
    PRAGMA foreign_keys = ON;

    CREATE TABLE IF NOT EXISTS devices (
      device_id TEXT PRIMARY KEY,
      app_role TEXT NOT NULL,
      platform TEXT NOT NULL,
      os_version TEXT NOT NULL DEFAULT '',
      device_model TEXT NOT NULL DEFAULT '',
      app_version TEXT NOT NULL DEFAULT '',
      version_code INTEGER NOT NULL DEFAULT 0,
      arch TEXT NOT NULL DEFAULT '',
      country TEXT NOT NULL DEFAULT '',
      lang TEXT NOT NULL DEFAULT '',
      first_seen_at INTEGER NOT NULL,
      last_seen_at INTEGER NOT NULL,
      heartbeats INTEGER NOT NULL DEFAULT 1,
      last_ip_hash TEXT NOT NULL DEFAULT ''
    );
    CREATE INDEX IF NOT EXISTS idx_devices_last_seen ON devices(last_seen_at DESC);
    CREATE INDEX IF NOT EXISTS idx_devices_platform ON devices(platform);
    CREATE INDEX IF NOT EXISTS idx_devices_role ON devices(app_role);

    CREATE TABLE IF NOT EXISTS notifications (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      title TEXT NOT NULL,
      body TEXT NOT NULL,
      kind TEXT NOT NULL DEFAULT 'info',
      target_platform TEXT,
      target_role TEXT,
      target_max_version_code INTEGER,
      target_country TEXT,
      action_url TEXT NOT NULL DEFAULT '',
      action_label TEXT NOT NULL DEFAULT '',
      force_modal INTEGER NOT NULL DEFAULT 0,
      created_by TEXT NOT NULL DEFAULT 'admin',
      created_at INTEGER NOT NULL,
      expires_at INTEGER
    );
    CREATE INDEX IF NOT EXISTS idx_notif_created ON notifications(created_at DESC);

    CREATE TABLE IF NOT EXISTS notification_deliveries (
      notification_id INTEGER NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
      device_id TEXT NOT NULL,
      status TEXT NOT NULL,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (notification_id, device_id)
    );

    CREATE TABLE IF NOT EXISTS admin_config (
      key TEXT PRIMARY KEY,
      value TEXT NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS admin_users (
      username TEXT PRIMARY KEY,
      salt TEXT NOT NULL,
      password_hash TEXT NOT NULL,
      token_version INTEGER NOT NULL DEFAULT 1,
      created_at INTEGER NOT NULL,
      last_login_at INTEGER
    );

    -- Time an app spends connected to the push stream (open = the app is running), summed per UTC day, platform
    -- and role. No device id is stored here: only totals.
    CREATE TABLE IF NOT EXISTS usage_daily (
      day TEXT NOT NULL,
      platform TEXT NOT NULL,
      app_role TEXT NOT NULL,
      seconds INTEGER NOT NULL DEFAULT 0,
      sessions INTEGER NOT NULL DEFAULT 0,
      PRIMARY KEY (day, platform, app_role)
    );

    -- What a device is doing right now, only from devices whose viewer switched sharing on. One row per device, overwritten:
    -- never a history. Switching it off deletes the row; purgeActivity forgets the rest by itself.
    CREATE TABLE IF NOT EXISTS device_activity (
      device_id TEXT PRIMARY KEY,
      kind TEXT NOT NULL,
      title TEXT NOT NULL DEFAULT '',
      ip TEXT NOT NULL DEFAULT '',
      city TEXT NOT NULL DEFAULT '',
      country TEXT NOT NULL DEFAULT '',
      at INTEGER NOT NULL
    );

    -- Crash reports and "send log" reports from apps. The log text is redacted on the device (no stream URLs,
    -- tokens or query strings). signature groups the same crash across devices.
    CREATE TABLE IF NOT EXISTS device_reports (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      device_id TEXT NOT NULL,
      kind TEXT NOT NULL,
      app_role TEXT NOT NULL DEFAULT '',
      platform TEXT NOT NULL DEFAULT '',
      app_version TEXT NOT NULL DEFAULT '',
      version_code INTEGER NOT NULL DEFAULT 0,
      device_model TEXT NOT NULL DEFAULT '',
      os_version TEXT NOT NULL DEFAULT '',
      message TEXT NOT NULL DEFAULT '',
      signature TEXT NOT NULL DEFAULT '',
      log TEXT NOT NULL DEFAULT '',
      status TEXT NOT NULL DEFAULT 'open',
      created_at INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS device_reports_created ON device_reports (created_at);
    CREATE INDEX IF NOT EXISTS device_reports_device ON device_reports (device_id, created_at);
    CREATE INDEX IF NOT EXISTS device_reports_sig ON device_reports (signature);

    CREATE TABLE IF NOT EXISTS audit_logs (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      actor TEXT NOT NULL,
      action TEXT NOT NULL,
      details TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL
    );
  `);

  const now = Date.now();
  const seedCfg = db.prepare(
    "INSERT OR IGNORE INTO admin_config (key, value, updated_at) VALUES (?, ?, ?)"
  );
  seedCfg.run("update_policy", JSON.stringify(DEFAULT_UPDATE_POLICY), now);
  seedCfg.run("channel_overrides", JSON.stringify(DEFAULT_CHANNEL_OVERRIDES), now);

  // one device only (channel alerts for the admin's phone); older databases get the column here
  if (!db.prepare("PRAGMA table_info(notifications)").all().some((c) => c.name === "target_device")) db.exec("ALTER TABLE notifications ADD COLUMN target_device TEXT");

  return db;
}

export function getConfig(db) {
  const rows = db.prepare("SELECT key, value FROM admin_config").all();
  const map = {};
  for (const r of rows) {
    try {
      map[r.key] = JSON.parse(r.value);
    } catch {
      map[r.key] = null;
    }
  }
  return {
    update_policy: { ...DEFAULT_UPDATE_POLICY, ...(map.update_policy || {}) },
    channel_overrides: { ...DEFAULT_CHANNEL_OVERRIDES, ...(map.channel_overrides || {}) },
    version_policy: Object.fromEntries(
      VERSION_PLATFORMS.map((p) => [p, { ...DEFAULT_VERSION_POLICY[p], ...((map.version_policy || {})[p] || {}) }])
    ),
    feature_flags: map.feature_flags && typeof map.feature_flags === "object" ? map.feature_flags : {},
    hospitality_apps: Object.fromEntries(
      HOSPITALITY_APPS.map((a) => [a, safeHospitalityApp({ ...DEFAULT_HOSPITALITY_APPS[a], ...((map.hospitality_apps || {})[a] || {}) })])
    ),
  };
}

export function setConfig(db, key, val) {
  const merged =
    key === "update_policy"
      ? { ...DEFAULT_UPDATE_POLICY, ...val }
      : key === "channel_overrides"
        ? { ...DEFAULT_CHANNEL_OVERRIDES, ...val }
        : val; // version_policy, feature_flags and hospitality_apps are validated whole by the caller
  db.prepare(
    `INSERT INTO admin_config (key, value, updated_at) VALUES (?, ?, ?)
     ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`
  ).run(key, JSON.stringify(merged), Date.now());
  return merged;
}

export function upsertDevice(db, d, ipHash = "") {
  const now = Date.now();
  db.prepare(
    `INSERT INTO devices (
      device_id, app_role, platform, os_version, device_model, app_version,
      version_code, arch, country, lang, first_seen_at, last_seen_at, heartbeats, last_ip_hash
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)
    ON CONFLICT(device_id) DO UPDATE SET
      app_role = excluded.app_role,
      platform = excluded.platform,
      os_version = excluded.os_version,
      device_model = excluded.device_model,
      app_version = excluded.app_version,
      version_code = excluded.version_code,
      arch = excluded.arch,
      country = excluded.country,
      lang = excluded.lang,
      last_seen_at = excluded.last_seen_at,
      heartbeats = devices.heartbeats + 1,
      last_ip_hash = excluded.last_ip_hash`
  ).run(
    d.device_id,
    d.app_role,
    d.platform,
    d.os_version || "",
    d.device_model || "",
    d.app_version || "",
    Number(d.version_code) || 0,
    d.arch || "",
    (d.country || "").toUpperCase(),
    (d.lang || "").toLowerCase(),
    now,
    now,
    ipHash
  );
  return db.prepare("SELECT * FROM devices WHERE device_id = ?").get(d.device_id);
}

export function getFleetOverview(db, onlineSseCount = 0) {
  const now = Date.now();
  const h1 = now - 3600_000;
  const h24 = now - 86_400_000;
  const d7 = now - 7 * 86_400_000;
  const d30 = now - 30 * 86_400_000;

  const totals = db
    .prepare(
      `SELECT
        COUNT(*) AS total_installed,
        SUM(CASE WHEN last_seen_at >= ? THEN 1 ELSE 0 END) AS active_1h,
        SUM(CASE WHEN last_seen_at >= ? THEN 1 ELSE 0 END) AS active_24h,
        SUM(CASE WHEN last_seen_at >= ? THEN 1 ELSE 0 END) AS active_7d,
        SUM(CASE WHEN last_seen_at >= ? THEN 1 ELSE 0 END) AS active_30d
      FROM devices`
    )
    .get(h1, h24, d7, d30);

  const byPlatform = db
    .prepare(
      `SELECT platform, COUNT(*) AS count,
        SUM(CASE WHEN last_seen_at >= ? THEN 1 ELSE 0 END) AS active_24h
       FROM devices GROUP BY platform ORDER BY count DESC`
    )
    .all(h24);

  const byRole = db
    .prepare(
      `SELECT app_role, COUNT(*) AS count,
        SUM(CASE WHEN last_seen_at >= ? THEN 1 ELSE 0 END) AS active_24h
       FROM devices GROUP BY app_role ORDER BY count DESC`
    )
    .all(h24);

  const byVersion = db
    .prepare(
      `SELECT app_version, version_code, COUNT(*) AS count
       FROM devices GROUP BY app_version, version_code ORDER BY version_code DESC, count DESC LIMIT 15`
    )
    .all();

  const byCountry = db
    .prepare(
      `SELECT COALESCE(NULLIF(country, ''), 'UNKNOWN') AS country, COUNT(*) AS count
       FROM devices GROUP BY COALESCE(NULLIF(country, ''), 'UNKNOWN') ORDER BY count DESC LIMIT 15`
    )
    .all();

  const topModels = db
    .prepare(
      `SELECT COALESCE(NULLIF(device_model, ''), platform) AS model, platform, COUNT(*) AS count
       FROM devices GROUP BY COALESCE(NULLIF(device_model, ''), platform), platform ORDER BY count DESC LIMIT 10`
    )
    .all();

  return {
    total_installed: Number(totals?.total_installed || 0),
    active_1h: Number(totals?.active_1h || 0),
    active_24h: Number(totals?.active_24h || 0),
    active_7d: Number(totals?.active_7d || 0),
    active_30d: Number(totals?.active_30d || 0),
    online_sse: onlineSseCount,
    by_platform: byPlatform,
    by_role: byRole,
    by_version: byVersion,
    by_country: byCountry,
    top_models: topModels,
  };
}

export const ACTIVITY_KINDS = ["live", "recording", "cast", "app", "away"];
const ACTIVITY_NOW_MS = 15 * 60_000; // apps repeat it every 5 minutes: older than this is no longer "now"
const ACTIVITY_KEEP_MS = 7 * 86_400_000;

/** The viewer's consent is the caller's to check: this only stores. */
export function setActivity(db, a, now = Date.now()) {
  db.prepare(`INSERT INTO device_activity (device_id, kind, title, ip, city, country, at) VALUES (?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(device_id) DO UPDATE SET kind = excluded.kind, title = excluded.title, ip = excluded.ip, city = excluded.city, country = excluded.country, at = excluded.at`)
    .run(a.device_id, a.kind, a.kind === "live" ? a.title || "" : "", a.ip || "", a.city || "", a.country || "", now);
}

export function clearActivity(db, id) { db.prepare("DELETE FROM device_activity WHERE device_id = ?").run(id); }

/** What was on is forgotten once it is no longer now; the address and city after 7 days without news. */
export function purgeActivity(db, now = Date.now()) {
  db.prepare("DELETE FROM device_activity WHERE at < ?").run(now - ACTIVITY_KEEP_MS);
  db.prepare("UPDATE device_activity SET kind = '', title = '' WHERE at < ? AND kind != ''").run(now - ACTIVITY_NOW_MS);
}

/** device_id → what it shares. Devices that share nothing are not in it. */
export function activityOf(db, ids) {
  purgeActivity(db);
  return new Map(db.prepare("SELECT * FROM device_activity WHERE device_id IN (SELECT value FROM json_each(?))").all(JSON.stringify(ids))
    .map(({ device_id, ...a }) => [device_id, a]));
}

/** What the admin sees of a device: everything but the hash of its address, which only serves the server itself. */
const DEVICE = "device_id, app_role, platform, os_version, device_model, app_version, version_code, arch, country, lang, first_seen_at, last_seen_at, heartbeats";

/** One device and its newest reports, or null. */
export function getDevice(db, id) {
  const device = db.prepare(`SELECT ${DEVICE} FROM devices WHERE device_id = ?`).get(id);
  if (!device) return null;
  const reports = db.prepare("SELECT id, kind, app_version, message, signature, status, created_at FROM device_reports WHERE device_id = ? ORDER BY created_at DESC LIMIT 50").all(id);
  return { device, reports };
}

export function listDevices(db, { platform = "", role = "", search = "", ids = null, limit = 100, offset = 0 } = {}) {
  const where = [];
  const args = [];
  if (ids) {
    where.push("device_id IN (SELECT value FROM json_each(?))");
    args.push(JSON.stringify(ids));
  }
  if (platform) {
    where.push("platform = ?");
    args.push(platform);
  }
  if (role) {
    where.push("app_role = ?");
    args.push(role);
  }
  if (search) {
    where.push("(device_id LIKE ? OR device_model LIKE ? OR app_version LIKE ? OR country LIKE ?)");
    const q = `%${search}%`;
    args.push(q, q, q, q);
  }
  const sqlWhere = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const totalRow = db.prepare(`SELECT COUNT(*) AS c FROM devices ${sqlWhere}`).get(...args);
  const rows = db
    .prepare(`SELECT ${DEVICE}, (SELECT COUNT(*) FROM device_reports r WHERE r.device_id = devices.device_id AND r.status = 'open') AS open_reports
              FROM devices ${sqlWhere} ORDER BY last_seen_at DESC LIMIT ? OFFSET ?`)
    .all(...args, Math.min(250, Math.max(1, Number(limit) || 100)), Math.max(0, Number(offset) || 0));
  return { total: Number(totalRow?.c || 0), devices: rows };
}

export function notificationMatchesDevice(notif, dev) {
  const now = Date.now();
  if (notif.expires_at && notif.expires_at < now) return false;
  if (notif.target_device && notif.target_device !== dev.device_id) return false;
  if (notif.target_platform && notif.target_platform !== dev.platform) return false;
  if (notif.target_role && notif.target_role !== dev.app_role) return false;
  if (
    notif.target_max_version_code != null &&
    Number(notif.target_max_version_code) > 0 &&
    Number(dev.version_code || 0) > Number(notif.target_max_version_code)
  ) {
    return false;
  }
  if (
    notif.target_country &&
    notif.target_country.toUpperCase() !== String(dev.country || "").toUpperCase()
  ) {
    return false;
  }
  return true;
}

export function createNotification(db, input, actor = "admin") {
  const now = Date.now();
  const res = db
    .prepare(
      `INSERT INTO notifications (
        title, body, kind, target_platform, target_role, target_max_version_code,
        target_country, action_url, action_label, force_modal, created_by, created_at, expires_at, target_device
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .run(
      input.title,
      input.body,
      input.kind || "info",
      input.target_platform || null,
      input.target_role || null,
      input.target_max_version_code ? Number(input.target_max_version_code) : null,
      input.target_country ? input.target_country.toUpperCase() : null,
      input.action_url || "",
      input.action_label || "",
      input.force_modal ? 1 : 0,
      actor,
      now,
      input.expires_at ? Number(input.expires_at) : null,
      input.target_device || null
    );
  return db.prepare("SELECT * FROM notifications WHERE id = ?").get(Number(res.lastInsertRowid));
}

export function listNotifications(db, limit = 50) {
  const rows = db
    .prepare(
      `SELECT n.*,
        (SELECT COUNT(*) FROM notification_deliveries d WHERE d.notification_id = n.id) AS delivered_count,
        (SELECT COUNT(*) FROM notification_deliveries d WHERE d.notification_id = n.id AND d.status = 'opened') AS opened_count
       FROM notifications n ORDER BY n.id DESC LIMIT ?`
    )
    .all(Math.min(100, Math.max(1, Number(limit) || 50)));
  return rows;
}

export function pendingNotificationsForDevice(db, dev, sinceId = 0) {
  const now = Date.now();
  const rows = db
    .prepare(
      `SELECT n.* FROM notifications n
       WHERE n.id > ?
         AND (n.expires_at IS NULL OR n.expires_at >= ?)
         AND NOT EXISTS (
           SELECT 1 FROM notification_deliveries d
           WHERE d.notification_id = n.id AND d.device_id = ? AND d.status IN ('opened', 'dismissed')
         )
       ORDER BY n.id ASC LIMIT 30`
    )
    .all(Math.max(0, Number(sinceId) || 0), now, dev.device_id || "");
  return rows.filter((n) => notificationMatchesDevice(n, dev));
}

export function ackNotification(db, notifId, deviceId, status = "delivered") {
  const safeStatus = ["delivered", "opened", "dismissed"].includes(status) ? status : "delivered";
  const exists = db.prepare("SELECT id FROM notifications WHERE id = ?").get(Number(notifId));
  if (!exists) return false;
  const now = Date.now();
  db.prepare(
    `INSERT INTO notification_deliveries (notification_id, device_id, status, updated_at)
     VALUES (?, ?, ?, ?)
     ON CONFLICT(notification_id, device_id) DO UPDATE SET
       status = CASE
         WHEN notification_deliveries.status IN ('opened', 'dismissed') AND excluded.status = 'delivered'
         THEN notification_deliveries.status
         ELSE excluded.status
       END,
       updated_at = excluded.updated_at`
  ).run(Number(notifId), deviceId, safeStatus, now);
  return true;
}

export function addAudit(db, actor, action, details = "") {
  db.prepare("INSERT INTO audit_logs (actor, action, details, created_at) VALUES (?, ?, ?, ?)").run(
    actor,
    action,
    details,
    Date.now()
  );
}

export function listAudit(db, limit = 50) {
  return db
    .prepare("SELECT * FROM audit_logs ORDER BY id DESC LIMIT ?")
    .all(Math.min(200, Math.max(1, Number(limit) || 50)));
}

/** Adds one closed push-stream session to the day's totals. Sessions longer than a day are capped. */
export function recordUsage(db, dev, ms, at = Date.now()) {
  const seconds = Math.min(86_400, Math.max(0, Math.round(ms / 1000)));
  if (!seconds) return;
  const day = new Date(at).toISOString().slice(0, 10);
  db.prepare(
    `INSERT INTO usage_daily (day, platform, app_role, seconds, sessions) VALUES (?, ?, ?, ?, 1)
     ON CONFLICT(day, platform, app_role) DO UPDATE SET
       seconds = usage_daily.seconds + excluded.seconds, sessions = usage_daily.sessions + 1`
  ).run(day, String(dev.platform || "unknown"), String(dev.app_role || "unknown"), seconds);
}

/** Usage, new installs and active devices for the admin dashboard, over the last `days` days. */
export function getAnalytics(db, days = 30) {
  // the window is today plus the `days - 1` UTC days before it, the same dates the dashboard draws
  const now = Date.now();
  const sinceDay = new Date(now - (days - 1) * 86_400_000).toISOString().slice(0, 10);
  const since = Date.parse(sinceDay + "T00:00:00Z");
  const since30 = now - 30 * 86_400_000;
  const usageByDay = db
    .prepare(
      `SELECT day, SUM(seconds) AS seconds, SUM(sessions) AS sessions FROM usage_daily
       WHERE day >= ? GROUP BY day ORDER BY day`
    )
    .all(sinceDay);
  const usageByPlatform = db
    .prepare(
      `SELECT platform, SUM(seconds) AS seconds, SUM(sessions) AS sessions FROM usage_daily
       WHERE day >= ? GROUP BY platform ORDER BY seconds DESC`
    )
    .all(sinceDay);
  const installsByDay = db
    .prepare(
      `SELECT strftime('%Y-%m-%d', first_seen_at / 1000, 'unixepoch') AS day, COUNT(*) AS count
       FROM devices WHERE first_seen_at >= ? GROUP BY day ORDER BY day`
    )
    .all(since);
  const activeByDay = db
    .prepare(
      `SELECT strftime('%Y-%m-%d', last_seen_at / 1000, 'unixepoch') AS day, COUNT(*) AS count
       FROM devices WHERE last_seen_at >= ? GROUP BY day ORDER BY day`
    )
    .all(since);
  const byCountry = db
    .prepare(
      `SELECT COALESCE(NULLIF(country, ''), 'UNKNOWN') AS country, COUNT(*) AS count,
        SUM(CASE WHEN last_seen_at >= ? THEN 1 ELSE 0 END) AS active_30d
       FROM devices GROUP BY 1 ORDER BY count DESC`
    )
    .all(since30);
  const byOs = db
    .prepare(
      `SELECT platform, COALESCE(NULLIF(os_version, ''), '?') AS os_version, COUNT(*) AS count
       FROM devices GROUP BY platform, 2 ORDER BY count DESC LIMIT 20`
    )
    .all();
  const totalSeconds = usageByDay.reduce((a, r) => a + Number(r.seconds || 0), 0);
  const totalSessions = usageByDay.reduce((a, r) => a + Number(r.sessions || 0), 0);
  return {
    days,
    usage_total_seconds: totalSeconds,
    usage_sessions: totalSessions,
    avg_session_seconds: totalSessions ? Math.round(totalSeconds / totalSessions) : 0,
    usage_by_day: usageByDay,
    usage_by_platform: usageByPlatform,
    installs_by_day: installsByDay,
    last_seen_by_day: activeByDay,
    by_country: byCountry,
    by_os: byOs,
  };
}

export const REPORT_KINDS = ["crash", "error", "user"];
const REPORT_MAX_PER_DEVICE_DAY = 20;
const REPORT_KEEP_DAYS = 90;

/** First exception line of a stack ("java.lang.NoSuchMethodError: …" + first app frame), so one crash on many
 *  devices is one issue. User reports have no signature. */
export function reportSignature(kind, message, log) {
  if (kind === "user") return "";
  const text = String(log || "");
  const ex = (text.match(/^\s*((?:[a-z][\w$]*\.)+[A-Z][\w$]*(?:Exception|Error)[^\n]{0,160})/m) || [])[1] || String(message || "").slice(0, 160);
  const frame = (text.match(/^\s*at\s+((?:tv\.clean|tech\.kousozo)[^\s(]+)/m) || [])[1] || "";
  return (ex.replace(/\d{3,}/g, "#").replace(/@[0-9a-f]+/gi, "@#").trim() + (frame ? " @ " + frame : "")).slice(0, 300);
}

/** Saves one report. Returns null when this device already sent its daily share. Old reports are trimmed. */
export function insertReport(db, r, at = Date.now()) {
  const dayAgo = at - 86_400_000;
  const n = db.prepare("SELECT COUNT(*) AS n FROM device_reports WHERE device_id = ? AND created_at >= ?").get(r.device_id, dayAgo).n;
  if (Number(n) >= REPORT_MAX_PER_DEVICE_DAY) return null;
  const sig = reportSignature(r.kind, r.message, r.log);
  const info = db.prepare(
    `INSERT INTO device_reports (device_id, kind, app_role, platform, app_version, version_code, device_model, os_version, message, signature, log, created_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
  ).run(r.device_id, r.kind, r.app_role || "", r.platform || "", r.app_version || "", r.version_code || 0, r.device_model || "", r.os_version || "", r.message || "", sig, r.log || "", at);
  db.prepare("DELETE FROM device_reports WHERE created_at < ?").run(at - REPORT_KEEP_DAYS * 86_400_000);
  return Number(info.lastInsertRowid);
}

export function listReports(db, { kind = "", status = "", search = "", limit = 50, offset = 0 } = {}) {
  const where = [], args = [];
  if (kind) { where.push("kind = ?"); args.push(kind); }
  if (status) { where.push("status = ?"); args.push(status); }
  if (search) { where.push("(message LIKE ? OR device_model LIKE ? OR device_id LIKE ? OR app_version LIKE ? OR signature LIKE ?)"); for (let i = 0; i < 5; i++) args.push(`%${search}%`); }
  const w = where.length ? "WHERE " + where.join(" AND ") : "";
  const lim = Math.max(1, Math.min(200, Number(limit) || 50)), off = Math.max(0, Number(offset) || 0);
  const items = db.prepare(
    `SELECT id, device_id, kind, app_role, platform, app_version, version_code, device_model, os_version, message, signature, status, created_at
     FROM device_reports ${w} ORDER BY created_at DESC LIMIT ? OFFSET ?`
  ).all(...args, lim, off);
  const total = Number(db.prepare(`SELECT COUNT(*) AS n FROM device_reports ${w}`).get(...args).n);
  return { items, total };
}

export function getReport(db, id) {
  return db.prepare("SELECT * FROM device_reports WHERE id = ?").get(Number(id)) || null;
}

export function setReportStatus(db, id, status) {
  if (!["open", "resolved", "ignored"].includes(status)) return false;
  const r = getReport(db, id);
  if (!r) return false;
  // resolving one crash resolves every report with the same signature
  if (r.signature) db.prepare("UPDATE device_reports SET status = ? WHERE signature = ?").run(status, r.signature);
  else db.prepare("UPDATE device_reports SET status = ? WHERE id = ?").run(status, r.id);
  return true;
}

export function deleteReport(db, id) {
  return Number(db.prepare("DELETE FROM device_reports WHERE id = ?").run(Number(id)).changes) > 0;
}

/** Report totals and the biggest open crashes, for /stats. */
export function getReportSummary(db, at = Date.now()) {
  const d1 = at - 86_400_000, d7 = at - 7 * 86_400_000;
  const t = db.prepare(
    `SELECT SUM(CASE WHEN created_at >= ? THEN 1 ELSE 0 END) AS last_24h,
            SUM(CASE WHEN created_at >= ? THEN 1 ELSE 0 END) AS last_7d,
            SUM(CASE WHEN status = 'open' THEN 1 ELSE 0 END) AS open,
            SUM(CASE WHEN kind = 'crash' AND created_at >= ? THEN 1 ELSE 0 END) AS crashes_7d,
            COUNT(DISTINCT CASE WHEN kind = 'crash' AND created_at >= ? THEN device_id END) AS crashed_devices_7d
     FROM device_reports`
  ).get(d1, d7, d7, d7);
  const topIssues = db.prepare(
    `SELECT signature, MAX(id) AS latest_id, kind, COUNT(*) AS count, COUNT(DISTINCT device_id) AS devices,
            MAX(created_at) AS last_at, MIN(created_at) AS first_at, GROUP_CONCAT(DISTINCT app_version) AS versions
     FROM device_reports WHERE status = 'open' AND signature != '' GROUP BY signature ORDER BY devices DESC, count DESC LIMIT 15`
  ).all();
  const byDay = db.prepare(
    `SELECT strftime('%Y-%m-%d', created_at / 1000, 'unixepoch') AS day, kind, COUNT(*) AS count
     FROM device_reports WHERE created_at >= ? GROUP BY day, kind ORDER BY day`
  ).all(at - 30 * 86_400_000);
  return {
    last_24h: Number(t.last_24h || 0), last_7d: Number(t.last_7d || 0), open: Number(t.open || 0),
    crashes_7d: Number(t.crashes_7d || 0), crashed_devices_7d: Number(t.crashed_devices_7d || 0),
    top_issues: topIssues, by_day: byDay,
  };
}
