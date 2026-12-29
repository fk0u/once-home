#!/usr/bin/env bash
# Sets up a server for ONCE on a fresh Ubuntu 26.04, or updates one that this script set up. Safe to run again.
# Usually started by push.sh from your own computer. On the server itself:
#   sudo bash server/deploy/setup.sh --domain once.example --email you@example [--also old.example] [--no-cert]
#   --also     another name that only redirects to --domain (repeatable)
#   --no-cert  skip Let's Encrypt, for a server that DNS does not point to yet
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); src=$(cd "$here/../.." && pwd)
domain="" email="" cert=1; also=()
while [ $# -gt 0 ]; do case "$1" in
  --domain) domain=$2; shift 2;; --email) email=$2; shift 2;; --also) also+=("$2"); shift 2;; --no-cert) cert=0; shift;;
  *) echo "Unknown option: $1" >&2; exit 2;; esac; done
[ "$(id -u)" = 0 ] || { echo "Run it with sudo." >&2; exit 1; }
name='^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$'
for d in "$domain" ${also[@]+"${also[@]}"}; do [[ $d =~ $name ]] || { echo "Not a host name: '$d' (use --domain once.example)" >&2; exit 2; }; done
[ $cert = 0 ] || [ -n "$email" ] || { echo "--email is needed for the certificate (or pass --no-cert)" >&2; exit 2; }
[ -f "$src/server/src/index.mjs" ] || { echo "server/src is missing next to this script" >&2; exit 1; }
say() { printf '\n== %s\n' "$*"; }

say "Packages"
export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get install -qy nginx certbot nodejs ffmpeg ufw fail2ban unattended-upgrades openssl curl >/dev/null
/usr/bin/node -e 'if (+process.versions.node.split(".")[0] < 22) { console.error("Node 22 or newer is needed, this is " + process.version); process.exit(1) }'
printf 'APT::Periodic::Update-Package-Lists "1";\nAPT::Periodic::Unattended-Upgrade "1";\n' > /etc/apt/apt.conf.d/20auto-upgrades

say "Swap (only on a small server without any)"
if [ -z "$(swapon --noheadings --show)" ] && [ "$(awk '/MemTotal/{print $2}' /proc/meminfo)" -lt 4000000 ]; then
  [ -f /swapfile ] || { fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile >/dev/null; }
  swapon /swapfile; grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

say "Firewall: only SSH, HTTP and HTTPS"
ufw allow 22/tcp >/dev/null; ufw allow 80/tcp >/dev/null; ufw allow 443/tcp >/dev/null
ufw default deny incoming >/dev/null; ufw --force enable >/dev/null

say "SSH: keys only"
# Without a key on some account this would lock everyone out, so then it is left as it is.
if { cat /root/.ssh/authorized_keys /home/*/.ssh/authorized_keys 2>/dev/null || true; } | grep -E '(^| )(ssh-|ecdsa-|sk-)[a-z0-9@.-]+ AAAA' >/dev/null; then
  printf 'PasswordAuthentication no\nKbdInteractiveAuthentication no\nPermitRootLogin no\nX11Forwarding no\n' > /etc/ssh/sshd_config.d/10-once.conf
  mkdir -p /run/sshd; sshd -t; systemctl try-reload-or-restart ssh
else echo "No login key found: password settings left as they were."; fi

say "Code: owned by root, so the service cannot change itself"
id tahoe >/dev/null 2>&1 || useradd --system --home-dir /var/lib/tahoe-server --shell /usr/sbin/nologin tahoe
install -d -m 755 /opt/tahoe /usr/local/lib/once; install -d -o tahoe -g tahoe -m 750 /var/lib/tahoe-server; install -d -o tahoe -g tahoe -m 700 /var/backups/once
rm -rf /opt/tahoe/server.new; mkdir /opt/tahoe/server.new
cp -r "$src/server/src" "$src/server/assets" "$src/server/package.json" /opt/tahoe/server.new/
chown -R root:root /opt/tahoe/server.new; chmod -R u=rwX,go=rX /opt/tahoe/server.new
rm -rf /opt/tahoe/server.old; [ ! -d /opt/tahoe/server ] || mv /opt/tahoe/server /opt/tahoe/server.old   # the way back after a bad update
mv /opt/tahoe/server.new /opt/tahoe/server
install -m 755 "$here/once-backup.sh" "$here/once-restore.sh" /usr/local/lib/once/

say "Settings: /etc/tahoe-server.env"
if [ ! -f /etc/tahoe-server.env ]; then
  umask 077; cp "$here/tahoe-server.env.example" /etc/tahoe-server.env.new
  put() { sed -i "s|^$1=.*|$1=$2|" /etc/tahoe-server.env.new; }
  for k in TAHOE_DATA_KEY TAHOE_SESSION_SECRET CHANNEL000_TOKEN ONCE_DEVICE_SECRET; do put $k "$(openssl rand -hex 32)"; done
  put TAHOE_INVITE_CODE "$(openssl rand -hex 9)"; put TAHOE_ADMIN_USER admin; put TAHOE_ADMIN_PASSWORD "$(openssl rand -hex 16)"
  mv /etc/tahoe-server.env.new /etc/tahoe-server.env; umask 022
  echo "New secrets made. Read the admin password with: sudo grep ADMIN /etc/tahoe-server.env"
else echo "Kept as it is."; fi
chown root:root /etc/tahoe-server.env; chmod 600 /etc/tahoe-server.env

say "Service and daily backup"
install -m 644 "$here/tahoe-server.service" "$here/once-backup.service" "$here/once-backup.timer" /etc/systemd/system/
systemctl daemon-reload; systemctl enable -q tahoe-server once-backup.timer; systemctl restart tahoe-server; systemctl start once-backup.timer

say "Website"
install -d -m 755 /var/www/once /var/www/acme
if [ -d "$src/website/out" ]; then
  rm -rf /var/www/once.new; cp -r "$src/website/out" /var/www/once.new; chown -R root:root /var/www/once.new; chmod -R u=rwX,go=rX /var/www/once.new
  rm -rf /var/www/once.old; mv /var/www/once /var/www/once.old; mv /var/www/once.new /var/www/once
fi
install -m 644 "$here/nginx-once-site.conf" "$here/nginx-once-proxy.conf" /etc/nginx/snippets/
live=/etc/letsencrypt/live/once
https_open() { [ -n "$(ss -ltnH 'sport = :443')" ]; }
write_site() {
  local names="$domain ${also[*]-}" tls=0; [ ! -f $live/fullchain.pem ] || tls=1
  {
    echo "# Written by server/deploy/setup.sh; the site itself is in snippets/nginx-once-site.conf"
    echo "server { listen 80 default_server; listen [::]:80 default_server; server_name _; server_tokens off; return 444; }"
    echo "server { listen 80; listen [::]:80; server_name $names; server_tokens off; location /.well-known/acme-challenge/ { root /var/www/acme; }"
    if [ $tls = 1 ]; then echo "  location / { return 301 https://$domain\$request_uri; } }"; else echo "  include snippets/nginx-once-site.conf; }"; fi
    if [ $tls = 1 ]; then
      echo "server { listen 443 ssl default_server; listen [::]:443 ssl default_server; server_name _; ssl_reject_handshake on; }"
      echo "server { listen 443 ssl; listen [::]:443 ssl; http2 on; server_name $domain; server_tokens off; ssl_certificate $live/fullchain.pem; ssl_certificate_key $live/privkey.pem; include snippets/nginx-once-site.conf; }"
      [ ${#also[@]} = 0 ] || echo "server { listen 443 ssl; listen [::]:443 ssl; http2 on; server_name ${also[*]}; server_tokens off; ssl_certificate $live/fullchain.pem; ssl_certificate_key $live/privkey.pem; return 301 https://$domain\$request_uri; }"
    fi
  } > /etc/nginx/sites-available/once
  ln -sf /etc/nginx/sites-available/once /etc/nginx/sites-enabled/once; rm -f /etc/nginx/sites-enabled/default
  nginx -t -q; systemctl reload-or-restart nginx
  [ $tls = 1 ] || return 0
  # a reload returns before nginx listens, and now and then it never opens the new port: then start it afresh
  for _ in $(seq 10); do https_open && return 0; sleep 0.5; done
  echo "nginx did not open port 443 after a reload: restarting it" >&2; tail -n 5 /var/log/nginx/error.log >&2 || true
  systemctl restart nginx; https_open || { echo "nginx does not listen on port 443" >&2; return 1; }
}
write_site
if [ $cert = 1 ]; then
  say "Certificate"
  names=(-d "$domain"); for d in ${also[@]+"${also[@]}"}; do names+=(-d "$d"); done
  certbot certonly -n --webroot -w /var/www/acme --cert-name once --agree-tos -m "$email" --keep-until-expiring --expand --deploy-hook "systemctl reload nginx" "${names[@]}"
  write_site
fi

say "Check"
for i in $(seq 1 20); do curl -fsS -m 3 http://127.0.0.1:3140/api/health && break; [ "$i" -lt 20 ] || { journalctl -u tahoe-server -n 20 --no-pager; exit 1; }; sleep 0.5; done; echo
echo "Ready. ONCE runs as the user tahoe; backups go to /var/backups/once every night."
