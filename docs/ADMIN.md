# Website & admin dashboard

The site at [once.kousozo.tech](https://once.kousozo.tech) is a Next.js app in [`website/`](../website/README.md),
exported as static files and served by nginx. `/api/` goes to the control plane in [`server/`](../server/).
The old address, `tahoe.kousozo.tech`, answers every request with a `301` to the same path on `once.kousozo.tech`
([`website/nginx.conf`](../website/nginx.conf)).

## Pages

| Path | What |
|---|---|
| `/` | Landing page: features, screenshots, channel directory, downloads, release checksums, M3U checker, contributors, FAQ. English, Bahasa Indonesia, 中文, العربية (`?lang=`) |
| `/watch` | Browser player for open HLS channels (`?ch=<name>` opens one) |
| `/play` | ONCE Arcade phone controller (opened from the code on the TV) |
| `/admin` | Admin dashboard, behind a login |
| `/robots.txt`, `/sitemap.xml`, `/llms.txt` | For search and answer engines |

## Signing in

`/admin` is a static page; every number on it comes from `/api/admin/*`, which checks the session cookie the control
plane sets at `POST /api/admin/login`. The first admin is created from `TAHOE_ADMIN_USER` / `TAHOE_ADMIN_PASSWORD`
when the server starts (see [`server/deploy`](../server/deploy/)). After 6 wrong passwords, sign-in from that address is locked for 15 minutes.

## What the dashboard shows, and where it comes from

| Tab | Numbers | Source |
|---|---|---|
| Overview | Installed devices, active in the last 1 h / 24 h / 7 / 30 days, online now, active time | `GET /api/admin/overview`, `GET /api/admin/analytics` |
| Downloads | Downloads per product, per release and per file | GitHub's `download_count` for every release asset (public GitHub API, read from the browser). It counts every download, repeats included |
| Usage | Active time per day and platform, sessions, average session, new installs per day | `GET /api/admin/analytics` |
| Devices | Platforms, apps, device models, OS versions, app versions; a searchable device list | `overview`, `analytics`, `GET /api/admin/devices` |
| Countries | Countries and world regions | The country each app is set to, grouped into regions in the browser |
| Health | Control plane up/latency, push connections, channel catalogue, stream servers and probed channels | `GET /api/health`, `GET /api/public/catalog`, [`data/health/status.json`](../data/health/status.json) (written by the scheduled health check) |
| Live | The `/watch` player | `GET /api/public/channels/preview` |
| Push & config | App versions per platform (minimum, blocked versions, message), feature flags, push notifications, update policy, announcement and featured notice, blocked hosts and channel URLs, audit log | `/api/admin/notifications`, `PUT /api/admin/config` (admin only), `/audit` |

### Version policy (public)

`GET /api/public/version-policy` (no login, cached 60 s) returns, for `tv`, `phone`, `desktop` and `webos`:

```json
{ "tv": { "min": "4.0.1", "blocked": ["3.9.0"], "message": "Please update ONCE" }, "phone": { "min": "", "blocked": [], "message": "" } }
```

An app shows its "please update" screen when its version is below `min` (empty = no minimum) or listed in
`blocked`. Versions are dotted numbers (`4.0.1`). The admin sets it in **Push & config → App versions**; saving also
pushes the full config (including `version_policy` and `feature_flags`) to online apps as a `config` push event.

When a source has no data yet, the tab says so. Nothing is estimated or filled in.

## Telemetry, and what is not collected

Apps (TV, phone, desktop, through [`ControlPlane.kt`](../core/src/main/kotlin/tech/kousozo/tahoetv/core/ControlPlane.kt))
send a check-in to `POST /api/devices/heartbeat` and keep a push stream open at `GET /api/push/stream`:

- **Stored per device:** a random device ID, app role, platform, OS version, device model, app version, CPU
  architecture, the country and language chosen in the app, first/last seen times, check-in count, and the first 16
  hex digits of an unsalted SHA-256 of the last IP address (not the address itself, but an IPv4 address could be
  recovered from it by trying every address).
- **Admin audit log:** admin sign-in attempts (successful and failed) are logged with the raw IP address of the
  request, so brute-force attempts can be traced.
- **Active time:** when a push stream closes, the server adds its duration to a per-day total for that platform and
  app (`usage_daily`). There is no device ID in that table and no per-device history; a stream counts at most 24 h.
  No new app ping was needed: apps hold the stream while they run.
- **Not collected:** names, e-mail addresses, accounts (unless the user signs in to the optional [account](ACCOUNTS.md)
  service), location lookups, raw IP addresses, what anyone watches.

An admin can remove a device from the list (`DELETE /api/admin/devices/<id>`).

## Running it locally

```bash
cd server && TAHOE_DB_PATH=/tmp/once.db TAHOE_ADMIN_USER=admin TAHOE_ADMIN_PASSWORD=<pick one> TAHOE_INSECURE_COOKIES=1 npm start
```

```bash
cd website && npm install && npm run dev
```

Open http://localhost:3000/admin. `npm run dev` forwards `/api/*` to `http://127.0.0.1:3140` (set `ONCE_API` for another
address). A fresh database has no devices, so the fleet tabs start empty.
