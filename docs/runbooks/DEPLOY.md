# Runbook: deploy the website and control plane

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u)

[← Docs](../README.md)

## Summary

Use this runbook to put a new website build or control-plane version live on `once.kousozo.tech`.

| Part | Lives at | Runs as |
|---|---|---|
| Website (static files) | `/var/www/once.kousozo.tech` | nginx vhost in `/etc/nginx/sites-available/kousozo` |
| Control plane | `/opt/tahoe-server/src` | pm2 process `tahoe-server`, port 3140, env in `/opt/tahoe-server/.env` |
| Old domain redirect | `/etc/nginx/sites-available/tahoe.kousozo.tech` | nginx, `301` to `once.kousozo.tech` |

> **Shared server.** The VPS also hosts other sites. Touch only the paths above.

Automatic deploys (`website.yml`) run only when the `DEPLOY_*` repository secrets exist.
[TODO: create a restricted deploy user and key, then add `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_KEY`, `DEPLOY_PATH`, `DEPLOY_PORT`, `DEPLOY_KNOWN_HOSTS`.]
Until then, deploy by hand with the steps below.

## Prerequisites

- SSH access to the VPS with sudo. Set `HOST` to `user@address` before you start:

  ```bash
  HOST=ubuntu@<vps-address>
  KEY=~/.ssh/<your-key>.pem
  ```

- Node 22 and a clean checkout of `main`.
- CI on `main` is green.

## Steps

### Website

1. Build from `main`:

   ```bash
   git switch main && git pull
   cd website && npm ci && npm run build
   ```

2. Back up the live site:

   ```bash
   ssh -i "$KEY" "$HOST" 'sudo tar czf /var/backups/once-site-$(date +%F-%H%M).tgz -C /var/www once.kousozo.tech'
   ```

3. Upload the build:

   ```bash
   rsync -az --delete --rsync-path="sudo rsync" -e "ssh -i $KEY" out/ "$HOST":/var/www/once.kousozo.tech/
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

1. Back up the code and database:

   ```bash
   ssh -i "$KEY" "$HOST" 'sudo tar czf /var/backups/tahoe-server-$(date +%F-%H%M).tgz -C /opt tahoe-server'
   ```

2. Run the tests locally:

   ```bash
   cd server && npm test
   ```

3. Upload and restart:

   ```bash
   rsync -az --delete --rsync-path="sudo rsync" -e "ssh -i $KEY" server/src/ "$HOST":/opt/tahoe-server/src/
   ssh -i "$KEY" "$HOST" 'pm2 restart tahoe-server'
   ```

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
| Website | `ssh -i "$KEY" "$HOST" 'sudo tar xzf /var/backups/once-site-<stamp>.tgz -C /var/www'` |
| Control plane | `ssh -i "$KEY" "$HOST" 'sudo tar xzf /var/backups/tahoe-server-<stamp>.tgz -C /opt && pm2 restart tahoe-server'` |
| nginx | `sudo cp <file>.bak-<stamp> <file> && sudo nginx -t && sudo systemctl reload nginx` |

List backups with `ls -lt /var/backups | head`.

## Secrets

- Admin credentials live in `TAHOE_ADMIN_USER` and `TAHOE_ADMIN_PASSWORD` in `/opt/tahoe-server/.env` (mode 600).
- Change them by editing that file on the server and restarting `tahoe-server`, or from the dashboard.
- Never paste passwords into chat, issues, commits or CI logs. If one leaks, change it right away.

## Escalation

| Situation | Contact |
|---|---|
| Site or API down after a deploy | Roll back first, then open an issue tagged `ops` |
| Server unreachable over SSH | VPS provider console. [TODO: name the provider and console URL] |
| Security incident | Follow [SECURITY.md](../../SECURITY.md) |
| Owner | [@fk0u](https://github.com/fk0u) |
