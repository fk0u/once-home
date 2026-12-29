#!/usr/bin/env bash
# Runs setup, backup and restore for real and checks the result. ONLY on a throw-away machine (.github/workflows/server-setup.yml).
set -euo pipefail
cd "$(dirname "$0")/../.."
[ "${CI-}" = true ] || { echo "This changes the firewall, SSH and nginx of the machine it runs on: CI only." >&2; exit 1; }
ok() { echo "ok: $*"; }; bad() { echo "FAILED: $*" >&2; exit 1; }
is() { [ "$2" = "$3" ] && ok "$1" || bad "$1: wanted '$3', got '$2'"; }
code() { curl -sk -o /dev/null -w '%{http_code}' --resolve once.test:443:127.0.0.1 --resolve old.test:443:127.0.0.1 --resolve once.test:80:127.0.0.1 "$@" || true; }
api=http://127.0.0.1:3140
login() { curl -s -o /dev/null -w '%{http_code}' -X POST $api/api/admin/login -H 'Content-Type: application/json' -H 'X-Forwarded-Proto: https' -H "X-Forwarded-For: 192.0.2.$((RANDOM % 250 + 1))" -d "{\"username\":\"$1\",\"password\":\"$2\"}"; }
sql() { runuser -u tahoe -- node --no-warnings -e 'const d = new (require("node:sqlite").DatabaseSync)("/var/lib/tahoe-server/tahoe.db"); const r = d.prepare(process.argv[1]); console.log(/^select/i.test(process.argv[1]) ? Object.values(r.get())[0] : r.run().changes)' "$1"; }

mkdir -p website/out/channel website/out/_next/static
echo home > website/out/index.html; echo lost > website/out/404.html; echo music > website/out/channel/music.html; echo 1 > website/out/_next/static/a.js

echo "--- setup, twice"
bash server/deploy/setup.sh --domain once.test --also old.test --no-cert
before=$(sha256sum < /etc/tahoe-server.env)
bash server/deploy/setup.sh --domain once.test --also old.test --no-cert > /dev/null
is "a second run keeps the secrets" "$(sha256sum < /etc/tahoe-server.env)" "$before"
is "settings readable by root only" "$(stat -c '%U %a' /etc/tahoe-server.env)" "root 600"
is "service user" "$(ps -o user= -p "$(systemctl show -p MainPID --value tahoe-server)")" tahoe
runuser -u tahoe -- sh -c 'echo x >> /opt/tahoe/server/src/index.mjs' 2>/dev/null && bad "the service can change its own code" || ok "the service cannot change its own code"
is "site over HTTP before there is a certificate" "$(code http://once.test/)" 200
ufw status | grep -q '^Status: active' && ok "firewall on" || bad "firewall off"
[ "$(ufw status | grep -cE '^[0-9]+/tcp +ALLOW')" = 3 ] && ok "three open ports" || bad "open ports: $(ufw status)"

echo "--- with a certificate"
mkdir -p /etc/letsencrypt/live/once
openssl req -x509 -newkey rsa:2048 -nodes -days 2 -subj /CN=once.test -keyout /etc/letsencrypt/live/once/privkey.pem -out /etc/letsencrypt/live/once/fullchain.pem 2>/dev/null
bash server/deploy/setup.sh --domain once.test --also old.test --no-cert > /dev/null
for _ in $(seq 20); do curl -sk -o /dev/null --resolve once.test:443:127.0.0.1 https://once.test/ && break; sleep 0.5; done # a reload returns before nginx listens on the new port
is "site" "$(code https://once.test/)" 200
is "API through nginx" "$(code https://once.test/api/health)" 200
is "admin API refuses strangers" "$(code https://once.test/api/admin/devices)" 401
is "missing page" "$(code https://once.test/nothing-here)" 404
is "HTTP moves to HTTPS" "$(code http://once.test/)" 301
is "the other name redirects" "$(curl -sk -o /dev/null -w '%{redirect_url}' --resolve old.test:443:127.0.0.1 'https://old.test/live?x=1')" "https://once.test/live?x=1"
is "an unknown host gets nothing" "$(curl -sk -o /dev/null -w '%{http_code}' https://127.0.0.1/ || true)" 000
head=$(curl -skI --resolve once.test:443:127.0.0.1 https://once.test/)
grep -qi '^strict-transport-security: max-age=15552000' <<< "$head" && ok HSTS || bad "no HSTS"
grep -qiE '^server: nginx\s*$' <<< "$head" && ok "nginx version hidden" || bad "$(grep -i ^server <<< "$head")"
stream=$(curl -skN -m 3 -o /dev/null -w '%{http_code}' --resolve once.test:443:127.0.0.1 'https://once.test/api/push/stream?device_id=selftest01' || true); is "push stream opens" "$stream" 200

echo "--- backup and restore"
password=$(sed -n 's/^TAHOE_ADMIN_PASSWORD=//p' /etc/tahoe-server.env)
is "admin signs in with the new password" "$(login admin "$password")" 200
sql "insert into devices (device_id, app_role, platform, first_seen_at, last_seen_at) values ('selftest', 'tv', 'android', 1, 1)" > /dev/null
sql "insert into admin_users select 'stranger', salt, password_hash, 1, 1, null from admin_users where username = 'admin'" > /dev/null
is "the stranger can sign in before the move" "$(login stranger "$password")" 200
systemctl start once-backup; journalctl -u once-backup -n 3 --no-pager -o cat
file=$(ls -1t /var/backups/once/once-*.tgz | head -1); is "backup private" "$(stat -c '%U %a' "$file")" "tahoe 600"
sql "delete from devices" > /dev/null
/usr/local/lib/once/once-restore.sh "$file" --new-server
is "the device is back" "$(sql "select count(*) from devices where device_id = 'selftest'")" 1
is "the stranger is gone" "$(login stranger "$password")" 401
is "this server's admin still signs in" "$(login admin "$password")" 200
head -c 400 "$file" > /tmp/broken.tgz
/usr/local/lib/once/once-restore.sh /tmp/broken.tgz 2>/dev/null && bad "a broken backup was accepted" || ok "a broken backup is refused"
is "ONCE still runs after that" "$(curl -s -o /dev/null -w '%{http_code}' $api/api/health)" 200
is "nothing left behind" "$(ls -d /var/lib/tahoe-restore.* /var/backups/once/.work.* 2>/dev/null | wc -l)" 0
echo "All good."
