/**
 * Device identity for the apps (ONCE 4.0.7+).
 *
 * Every install already has a random UUID (`ControlPlane.deviceId`). The server signs it once at registration and the app
 * sends both on every device call:
 *
 *   X-Once-Device: <uuid>
 *   X-Once-Token:  <HMAC-SHA256(secret, "once-device:v1:" + uuid), base64url>
 *   X-Once-App:    tv_home/4.0.7 (59)        (informational)
 *
 * The token is derived, not stored, so the server keeps no token table and can verify without a database read. It proves
 * the id was issued by this server (ids cannot be invented after enforcement starts); it is not an attestation of the app,
 * since the code is open and registration is open too. Registration is rate-limited per IP, and an admin can block an id.
 *
 * Modes (ONCE_DEVICE_AUTH): "off" ignores the headers, "soft" (default) counts missing or wrong ones but serves the call,
 * "enforce" answers 401 to calls without a valid token. Blocked ids get 403 in every mode except "off".
 */
import { createHmac, timingSafeEqual } from "node:crypto";

export const DEVICE_AUTH_MODES = new Set(["off", "soft", "enforce"]);
const ID_RE = /^[A-Za-z0-9._:-]{8,80}$/;

export function cleanDeviceId(v) {
  const s = String(v ?? "").trim();
  return ID_RE.test(s) ? s : "";
}

export function deviceToken(secret, deviceId) {
  return createHmac("sha256", String(secret)).update(`once-device:v1:${deviceId}`).digest("base64url");
}

export function verifyDeviceToken(secret, deviceId, token) {
  if (!deviceId || typeof token !== "string" || !token) return false;
  const want = Buffer.from(deviceToken(secret, deviceId));
  const got = Buffer.from(token.trim());
  return want.length === got.length && timingSafeEqual(want, got);
}

export function createDeviceAuth({ db, secret, mode = "soft" }) {
  const m = DEVICE_AUTH_MODES.has(mode) ? mode : "soft";
  db.exec(`
    CREATE TABLE IF NOT EXISTS blocked_devices (
      device_id TEXT PRIMARY KEY,
      reason TEXT NOT NULL DEFAULT '',
      blocked_at INTEGER NOT NULL
    );
  `);
  const blockedStmt = db.prepare("SELECT 1 FROM blocked_devices WHERE device_id = ?");
  const stats = { since: Date.now(), ok: 0, missing: 0, invalid: 0, mismatch: 0, blocked: 0, registered: 0 };

  function isBlocked(id) {
    return !!id && !!blockedStmt.get(id);
  }

  /**
   * Checks a device call. `claimedId` is the device_id the request carries in its body or query (older apps send only
   * that). Returns { allow, status, error, deviceId } where deviceId is the id the server should use.
   */
  function check(req, claimedId = "") {
    const claimed = cleanDeviceId(claimedId);
    if (m === "off") return { allow: true, deviceId: claimed };
    const hdrId = cleanDeviceId(req.headers["x-once-device"]);
    const token = String(req.headers["x-once-token"] || "");
    const id = hdrId || claimed;
    if (isBlocked(id)) {
      stats.blocked++;
      return { allow: false, status: 403, error: "device_blocked", deviceId: id };
    }
    let problem = "";
    if (!hdrId || !token) problem = "missing";
    else if (!verifyDeviceToken(secret, hdrId, token)) problem = "invalid";
    else if (claimed && claimed !== hdrId) problem = "mismatch";
    if (!problem) {
      stats.ok++;
      return { allow: true, deviceId: hdrId };
    }
    stats[problem]++;
    if (m === "enforce") return { allow: false, status: 401, error: "device_auth_required", reason: problem, deviceId: id };
    return { allow: true, deviceId: id };
  }

  function register(deviceId) {
    const id = cleanDeviceId(deviceId);
    if (!id) return { status: 400, body: { error: "Valid device_id required" } };
    if (m !== "off" && isBlocked(id)) return { status: 403, body: { error: "device_blocked" } };
    stats.registered++;
    return { status: 200, body: { ok: true, device_id: id, device_token: deviceToken(secret, id), mode: m } };
  }

  function block(deviceId, reason = "") {
    const id = cleanDeviceId(deviceId);
    if (!id) return false;
    db.prepare(
      "INSERT INTO blocked_devices (device_id, reason, blocked_at) VALUES (?, ?, ?) ON CONFLICT(device_id) DO UPDATE SET reason = excluded.reason"
    ).run(id, String(reason).slice(0, 200), Date.now());
    return true;
  }

  function unblock(deviceId) {
    return Number(db.prepare("DELETE FROM blocked_devices WHERE device_id = ?").run(String(deviceId)).changes || 0) > 0;
  }

  function listBlocked(limit = 200) {
    return db.prepare("SELECT device_id, reason, blocked_at FROM blocked_devices ORDER BY blocked_at DESC LIMIT ?").all(limit);
  }

  return { mode: m, check, register, block, unblock, listBlocked, isBlocked, stats: () => ({ mode: m, ...stats }) };
}
