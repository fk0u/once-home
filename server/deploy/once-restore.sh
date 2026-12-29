#!/usr/bin/env bash
# Puts a backup made by once-backup.sh back. The data it replaces is kept next to it.
#   sudo /usr/local/lib/once/once-restore.sh /var/backups/once/once-….tgz [--new-server]
#   --new-server  for data from another server: forgets its admin accounts and sign-ins, so only this server's own
#                 /etc/tahoe-server.env decides who gets in, and lists every link the data could send to the apps
set -euo pipefail
file=${1:?which backup file?}; fresh=0; [ "${2-}" != --new-server ] || fresh=1
[ "$(id -u)" = 0 ] || { echo "Run it with sudo." >&2; exit 1; }
data=/var/lib/tahoe-server; new=$(mktemp -d /var/lib/tahoe-restore.XXXXXX); trap 'rm -rf "$new"' EXIT
tar xzf "$file" -C "$new" --no-same-owner --no-same-permissions
[ -z "$(find "$new" ! -type f ! -type d)" ] || { echo "The backup holds links or devices: refused" >&2; exit 1; }
# Read as the service user, not as root: the file may come from somewhere else.
chown -R tahoe:tahoe "$new"
runuser -u tahoe -- node --no-warnings - "$new/tahoe.db" $fresh <<'JS'
const { DatabaseSync } = require("node:sqlite"); const [, , path, fresh] = process.argv;
const d = new DatabaseSync(path), all = (q) => d.prepare(q).all();
if (all("pragma integrity_check")[0].integrity_check !== "ok") { console.error("The database is damaged"); process.exit(1); }
if (all("select 1 from sqlite_master where type in ('trigger', 'view')").length) { console.error("The database holds triggers or views ONCE never makes: refused"); process.exit(1); }
if (fresh === "1") {
  d.exec("delete from admin_users; delete from user_sessions; delete from user_handoff");
  const text = all("select value v from admin_config").concat(all("select action_url v from notifications"), all("select config v from hosp_clients")).map((r) => String(r.v ?? "")).join("\n");
  const hosts = [...new Set([...text.matchAll(/https?:(?:\\?\/){2}([^/\\"'\s]+)/g)].map((m) => m[1]))].sort();
  console.log("Links in settings, notifications and hotel screens go to:", hosts.join(", ") || "nowhere");
}
console.log("devices:", all("select count(*) c from devices")[0].c);
d.exec("pragma wal_checkpoint(truncate)"); d.close();
JS
rm -f "$new"/tahoe.db-wal "$new"/tahoe.db-shm
systemctl stop tahoe-server
old="$data.before-$(date -u +%Y%m%d-%H%M%S)"; mv "$data" "$old"; mv "$new" "$data"
mkdir -p "$data/accounts"; [ ! -d "$data/stream" ] || mkdir -p "$data/stream/live"
chown -R tahoe:tahoe "$data"; chmod -R u=rwX,go= "$data"
systemctl start tahoe-server
for i in $(seq 1 20); do curl -fsS -m 3 http://127.0.0.1:3140/api/health >/dev/null 2>&1 && break
  [ "$i" -lt 20 ] || { echo "ONCE does not start with this data: putting the old data back" >&2; systemctl stop tahoe-server; rm -rf "$data"; mv "$old" "$data"; systemctl start tahoe-server; exit 1; }; sleep 0.5; done
echo "Restored. The data from before is in $old"
