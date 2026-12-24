# Deploying the ONCE server

One command sets up a fresh Ubuntu 26.04 server, and the same command updates it. The server needs no npm install.

## New server

1. Create the server with your SSH key. Open only ports 22, 80 and 443 in the provider's firewall.
2. Point your domain's DNS at it. To prepare a server before DNS moves, add `--no-cert` below and run the command again without it later.
3. On your own computer:

   ```bash
   (cd website && npm ci && npm run build)
   bash server/deploy/push.sh ubuntu@203.0.113.7 --domain once.example --email you@example
   ```

   `--also old.example` adds a name that only redirects to `--domain`.
4. Read the admin password on the server: `sudo grep ADMIN /etc/tahoe-server.env`.
5. Optional keys (`TMDB_API_KEY`, `YOUTUBE_API_KEY`) go into the same file; then `sudo systemctl restart tahoe-server`.

What [`setup.sh`](setup.sh) does: installs nginx, certbot, Node and ffmpeg; allows SSH keys only; opens three ports; makes new
secrets once; runs ONCE as the user `tahoe`, which cannot change its own code; adds HTTPS with HSTS; turns on nightly backups.

| What | Where |
|---|---|
| Code | `/opt/tahoe/server` (the version before the last update: `/opt/tahoe/server.old`) |
| Settings and secrets | `/etc/tahoe-server.env`, root only. Keep a copy of `TAHOE_DATA_KEY` elsewhere: without it, account data cannot be read |
| Data | `/var/lib/tahoe-server` |
| Website | `/var/www/once` (before the last update: `/var/www/once.old`) |
| Backups | `/var/backups/once`, 14 days |

## Check

```bash
systemctl status tahoe-server once-backup.timer
curl https://your-domain/api/account/me    # 401 is right, 503 means accounts are off
```

## Undo a bad update

```bash
sudo sh -c 'cd /opt/tahoe && mv server server.bad && mv server.old server && systemctl restart tahoe-server'
```

## Backup and restore

A backup is made every night and opened again to check it. Start one now with `sudo systemctl start once-backup`.
The files stay on the same server, so copy them somewhere else too.

```bash
sudo /usr/local/lib/once/once-restore.sh /var/backups/once/once-20261224-194000.tgz
```

For data that comes from another server, add `--new-server`: it drops that server's admin accounts and sign-ins and lists every link the data could send to the apps.

[`selftest.sh`](selftest.sh) runs all of this on a throw-away machine for every change (workflow `Server setup`).

Other setups: [`Caddyfile.example`](Caddyfile.example) for Caddy instead of nginx.
Phone build: `account.url=https://your-server` in `secrets.properties`, then rebuild. Public builds: type it in the Account screen.
