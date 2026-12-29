# Runbook: deploy the website and control plane

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u)

[← Docs](../README.md)

## Summary

Use this runbook to put a new website build or control-plane version live on `once.kousozo.tech`.

| Part | Lives at | Runs as |
|---|---|---|
| Website (static files) | `/var/www/once.kousozo.tech` | nginx vhost in `/etc/nginx/sites-available/kousozo` |
| Control plane code | `/opt/tahoe-server/src` | pm2 process `tahoe-server` (started by `run.sh`), port 3140, env in `/opt/tahoe-server/.env` |
| Control plane data | `/var/lib/tahoe-server` (`tahoe.db` with WAL, sealed files) | `TAHOE_DB_PATH`, `TAHOE_DATA_DIR` |
| Old domain redirect | `/etc/nginx/sites-available/tahoe.kousozo.tech` | nginx, `301` to `once.kousozo.tech` |

> **Shared server.** The VPS also hosts other sites. Touch only the paths above.
>
> This production server uses pm2, with a memory limit of 200 MB for `tahoe-server` (normal use is about 110 MB; 120 MB restarted it many times a day). [`server/deploy/`](../../server/deploy/README.md) describes an alternative systemd
> layout (`/opt/tahoe/server`, `/etc/tahoe-server.env`) for new installs.

Automatic deploys (`website.yml`) run only when the `DEPLOY_*` repository secrets exist.
[TODO: create a restricted deploy user and key, then add `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_KEY`, `DEPLOY_PATH`, `DEPLOY_PORT`, `DEPLOY_KNOWN_HOSTS`.]
Until then, deploy by hand with the steps below.

## Prerequisites

- SSH access to the VPS with sudo. Set `HOST` to `user@address` before you start:

  ```bash
  HOST=ubuntu@<vps-address>
  KEY=~/.ssh/<your-key>.pem
  ```

- Node 22 and a clean checkout of `main`. Set `REPO` to its path; every command below uses absolute paths:

  ```bash
  REPO=~/src/once-home
  ```
- CI on `main` is green.

## Steps

### Website

1. Build from `main`:

   ```bash
   git -C "$REPO" switch main && git -C "$REPO" pull
   (cd "$REPO/website" && npm ci && npm run build)
   ```

2. Back up the live site:

   ```bash
   ssh -i "$KEY" "$HOST" 'sudo tar czf /var/backups/once-site-$(date +%F-%H%M).tgz -C /var/www once.kousozo.tech'
   ```

3. Upload the build:

   ```bash
   rsync -az --delete --rsync-path="sudo rsync" -e "ssh -i $KEY" "$REPO/website/out/" "$HOST":/var/www/once.kousozo.tech/
   ```

4. Verify:

   ```bash
   curl -sI https://once.kousozo.tech/ | head -1
   curl -sI https://once.kousozo.tech/ | grep -i content-security-policy
   ```

   - The first line must be `HTTP/2 200`.
   - Every CSP keyword must keep its quotes: `'self'`, `'unsafe-inline'`, `'none'`. A bare `self` blocks the site's
     own CSS and JavaScript, and the page shows unstyled text.

5. Open the site in a private browser window and check `/`, `/watch` and `/admin`.

### Control plane

1. Run the tests locally first. Stop here if they fail:

   ```bash
   (cd "$REPO/server" && npm test)
   ```

2. Back up the code and the data directory. The server stops briefly so the SQLite WAL is consistent, and restarts
   even if the backup fails. A non-zero exit means no usable backup: stop and don't upload:

   ```bash
   ssh -i "$KEY" "$HOST" 'S=$(date +%F-%H%M); pm2 stop tahoe-server && sudo tar czf /var/backups/tahoe-server-$S.tgz -C /opt tahoe-server && sudo tar czf /var/backups/tahoe-data-$S.tgz -C /var/lib tahoe-server; rc=$?; pm2 restart tahoe-server; exit $rc'
   ```

3. Upload and restart:

   ```bash
   rsync -az --delete --rsync-path="sudo rsync" -e "ssh -i $KEY" "$REPO/server/src/" "$HOST":/opt/tahoe-server/src/
   rsync -az --delete --rsync-path="sudo rsync" -e "ssh -i $KEY" "$REPO/server/assets/" "$HOST":/opt/tahoe-server/assets/
   ssh -i "$KEY" "$HOST" 'pm2 restart tahoe-server'
   ```

   Channel 000's running order (`server/src/pace000.mjs`) plays every video to its end, with a 45 s break between programmes (ending in the bumper for what comes next)
   and a 52 s one between the parts of an episode; the player page fills them with ONCE's own advertisements and the schedule.
   The advertisements are `website/public/channel/ads.js` (one entry each) with their sound in `website/public/channel/ads/`
   (our own music, from `website/scripts/ad-music.mjs`; voices from ElevenLabs). They reach the live site with a normal website deploy (the Website steps above).
   Saving the channel's settings recalculates the day's running order, so the programme on air can move by a few minutes.
   Channel 000's stream for any player (`/api/public/channel000.m3u`, `server/src/stream000.mjs`) runs while `ffmpeg` is
   installed and `/var/lib/tahoe-server/stream/` holds `music.m4a` and `tracks.json` (`[{ "title", "duration" }]`, seconds, in the
   order they play; the picture credits every track to Kevin MacLeod, CC BY 4.0, so use only his). It takes about 13% of a core and 100 MB. Moving `music.m4a` away and restarting turns it off.

4. Verify:

   ```bash
   curl -s https://once.kousozo.tech/api/health
   curl -s https://once.kousozo.tech/api/public/version-policy
   ```

   `/api/health` must return `{"ok":true,…}`.

### nginx changes

1. Copy the vhost first: `sudo cp <file> <file>.bak-$(date +%F-%H%M)`.
2. Edit with a file upload or `sudoedit`, not with `sed` through nested SSH quotes. Nested quoting strips the single
   quotes in CSP headers.
3. Run `sudo nginx -t`, then `sudo systemctl reload nginx`.
4. Run the website verification above.

## Rollback

| Part | Command |
|---|---|
| Website | `ssh -i "$KEY" "$HOST" 'T=$(mktemp -d) && sudo tar xzf /var/backups/once-site-<stamp>.tgz -C $T && sudo rsync -a --delete $T/once.kousozo.tech/ /var/www/once.kousozo.tech/ && sudo rm -r -- "$T"'` |
| Control plane | `ssh -i "$KEY" "$HOST" 'pm2 stop tahoe-server; C=$(mktemp -d); D=$(mktemp -d); sudo tar xzf /var/backups/tahoe-server-<stamp>.tgz -C $C && sudo tar xzf /var/backups/tahoe-data-<stamp>.tgz -C $D && sudo rsync -a --delete $C/tahoe-server/ /opt/tahoe-server/ && sudo rsync -a --delete $D/tahoe-server/ /var/lib/tahoe-server/; pm2 restart tahoe-server'` (drops data changes made since the backup) |
| nginx | `sudo cp <file>.bak-<stamp> <file> && sudo nginx -t && sudo systemctl reload nginx` |

List backups with `ls -lt /var/backups | head`.

## Secrets

- Admin credentials live in `TAHOE_ADMIN_USER` and `TAHOE_ADMIN_PASSWORD` in `/opt/tahoe-server/.env` (mode 600).
- Change the password from the dashboard (or `POST /api/admin/password`). Editing `.env` only creates missing admins;
  to overwrite an existing password from `.env`, set `TAHOE_ADMIN_SYNC=1`, restart once, then remove the flag and restart again.
- Never paste passwords into chat, issues, commits or CI logs. If one leaks, change it right away.

## Escalation

| Situation | Contact |
|---|---|
| Site or API down after a deploy | Roll back first, then open an issue tagged `ops` |
| Server unreachable over SSH | VPS provider console. [TODO: name the provider and console URL] |
| Security incident | Follow [SECURITY.md](../../SECURITY.md) |
| Owner | [@fk0u](https://github.com/fk0u) |
