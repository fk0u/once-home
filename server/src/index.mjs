import { randomBytes } from "node:crypto";
import { openDb } from "./db.mjs";
import { ensureBootstrapAdmin, resetAdminPassword } from "./auth.mjs";
import { createTahoeServer } from "./app.mjs";
import { createAccounts } from "./accounts.mjs";
import { createChannel000 } from "./channel000.mjs";
import { openGeo } from "./geo.mjs";
import { dirname } from "node:path";

const HOST = process.env.HOST || "127.0.0.1";
const PORT = Number(process.env.PORT || 3140);
const DB_PATH = process.env.TAHOE_DB_PATH || "/var/lib/tahoe-server/tahoe.db";
const SESSION_SECRET =
  process.env.TAHOE_SESSION_SECRET || randomBytes(32).toString("hex");
const ADMIN_USER = process.env.TAHOE_ADMIN_USER || "";
const ADMIN_PASSWORD = process.env.TAHOE_ADMIN_PASSWORD || "";
const FORCE_SYNC_PASSWORD = process.env.TAHOE_ADMIN_SYNC === "1";

const db = openDb(DB_PATH);

if (ADMIN_USER && ADMIN_PASSWORD) {
  if (FORCE_SYNC_PASSWORD) {
    resetAdminPassword(db, ADMIN_USER, ADMIN_PASSWORD);
    console.log(`[tahoe-server] synced admin user: ${ADMIN_USER}`);
  } else {
    const created = ensureBootstrapAdmin(db, ADMIN_USER, ADMIN_PASSWORD);
    if (created) console.log(`[tahoe-server] bootstrapped admin user: ${ADMIN_USER}`);
  }
}

// Accounts stay off unless TAHOE_DATA_KEY (64 hex chars) is set. Registration is closed unless TAHOE_INVITE_CODE is set.
const accounts = createAccounts({
  db,
  dataDir: process.env.TAHOE_DATA_DIR || dirname(DB_PATH),
  dataKey: process.env.TAHOE_DATA_KEY || "",
  inviteCode: process.env.TAHOE_INVITE_CODE || "",
  registration: process.env.TAHOE_REGISTRATION || undefined,
});
console.log(`[tahoe-server] accounts: ${accounts.enabled ? accounts.mode : "off (no TAHOE_DATA_KEY)"}`);

// Channel 000 (ONCE Studio): editing stays off unless CHANNEL000_TOKEN is set.
const channel000 = createChannel000({ dataDir: process.env.TAHOE_DATA_DIR || dirname(DB_PATH), token: process.env.CHANNEL000_TOKEN || "", youtubeKey: process.env.YOUTUBE_API_KEY || "" });
channel000.refreshMusic(); setInterval(() => channel000.refreshMusic(), 10 * 60_000).unref();
console.log(`[tahoe-server] channel 000 stream: ${channel000.stream?.start() ? "on" : "off (no stream/music.m4a in the data folder)"}`);
process.on("exit", () => channel000.stream?.stop());
console.log(`[tahoe-server] channel 000 studio: ${process.env.CHANNEL000_TOKEN ? "on" : "off (no CHANNEL000_TOKEN)"}`);

// City and country of devices that share what they are doing: off without a file.
let geo = null;
try { geo = openGeo(process.env.ONCE_GEO_DB || ""); } catch (e) { console.warn(`[tahoe-server] ${e.message}`); }
console.log(`[tahoe-server] city lookup: ${geo ? "on" : "off (no ONCE_GEO_DB)"}`);

const server = createTahoeServer({
  db,
  geo,
  watchChannels: process.env.ONCE_WATCH_CHANNELS !== "0",
  announceReleases: process.env.ONCE_ANNOUNCE_RELEASES !== "0",
  accounts,
  channel000,
  sessionSecret: SESSION_SECRET,
  secureCookies: process.env.TAHOE_INSECURE_COOKIES !== "1",
  // Device tokens (4.0.7+): off | soft (default, count only) | enforce (401 without a valid token)
  deviceAuthMode: process.env.ONCE_DEVICE_AUTH || "soft",
  deviceSecret: process.env.ONCE_DEVICE_SECRET || "",
});
const deviceSecretSource = process.env.ONCE_DEVICE_SECRET ? "ONCE_DEVICE_SECRET"
  : process.env.TAHOE_SESSION_SECRET ? "derived from TAHOE_SESSION_SECRET"
  : "random at every start: tokens stop verifying after a restart, set ONCE_DEVICE_SECRET";
console.log(`[tahoe-server] device auth: ${process.env.ONCE_DEVICE_AUTH || "soft"} (secret: ${deviceSecretSource})`);

server.listen(PORT, HOST, () => {
  console.log(`[tahoe-server] listening on http://${HOST}:${PORT} (db=${DB_PATH})`);
});

for (const sig of ["SIGTERM", "SIGINT"]) {
  process.on(sig, () => {
    server.closeAll();
    server.close(() => {
      db.close();
      process.exit(0);
    });
  });
}
