# Website, admin dashboard and API

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u) · **Audience:** operators and contributors

[← Docs](README.md)

**TL;DR:** [once.kousozo.tech](https://once.kousozo.tech) is a static Next.js site served by nginx. Everything under
`/api/` goes to the control plane in `server/` (Node 22 + SQLite, port 3140). `/admin` is a static page that reads
`/api/admin/*` with a session cookie. Apps send anonymous check-ins; no names, e-mail addresses, locations or raw app
IP addresses are stored.

## Contents

- [Website pages](#website-pages)
- [Admin dashboard](#admin-dashboard)
- [Control plane API](#control-plane-api)
- [Version policy](#version-policy)
- [Privacy](#privacy)
- [Run it locally](#run-it-locally)

## Website pages

| Path | What |
|---|---|
| `/` | Landing page: features, screenshots, channel directory, downloads, checksums, M3U checker, contributors, FAQ. Languages via `?lang=en\|id\|zh\|ar` |
| `/watch` | Browser player for open HLS channels. `?ch=<name>` opens one channel |
| `/play` | ONCE Arcade phone controller (opened from the code on the TV) |
| `/admin` | Admin dashboard, behind a login |
| `/robots.txt`, `/sitemap.xml`, `/llms.txt` | For search and answer engines |

The old address `tahoe.kousozo.tech` answers every request with a `301` to the same path on `once.kousozo.tech`.

![Landing page](screenshots/web/home.jpg)

## Admin dashboard

### Sign in

1. Open [once.kousozo.tech/admin](https://once.kousozo.tech/admin).
2. Sign in with the admin account. The first admin is created from `TAHOE_ADMIN_USER` and `TAHOE_ADMIN_PASSWORD`
   when the server starts.
3. After 6 wrong passwords, sign-in from that address is locked for 15 minutes.

> **Change the admin password** from the dashboard, or with `POST /api/admin/password`
> (`{"current_password": "…", "new_password": "…"}`, at least 12 characters). Never share admin passwords in chat,
> issues or commits.

![Admin sign-in](screenshots/web/admin.jpg)

### Tabs

| Tab | Shows | Source |
|---|---|---|
| Overview | Installed devices; active in the last 1 h, 24 h, 7 and 30 days; online now; active time | `/api/admin/overview`, `/api/admin/analytics` |
| Downloads | Downloads per product, release and file | GitHub `download_count` (public API, read in the browser). Counts repeats |
| Usage | Active time per day and platform, sessions, new installs per day | `/api/admin/analytics` |
| Devices | Platforms, models, OS and app versions; searchable device list, who is online now, and one page per device with its reports and logs | `/api/admin/overview`, `/api/admin/devices`, `/api/admin/devices/<id>` |
| Countries | Countries and world regions, from the country chosen in each app | `/api/admin/overview` |
| Health | Control plane latency, push connections, catalogue, stream servers | `/api/health`, `/api/public/catalog`, `data/health/status.json` |
| Live | The `/watch` player | `/api/public/channels/preview` |
| Push & config | App versions (minimum, blocked, message), feature flags, push notifications, update policy, announcement, blocked hosts and URLs, audit log | `/api/admin/notifications`, `/api/admin/config`, `/api/admin/audit` |

When a source has no data yet, the tab says so. Nothing is estimated.

## Control plane API

Base URL: `https://once.kousozo.tech`. Bodies are JSON, except the tunnel and Arcade `send` endpoints, which take
raw text frames. Errors return `{"error": "<message>"}` with a 4xx or
5xx status.

### Public

| Method and path | Purpose | Notes |
|---|---|---|
| `GET /api/health` | Liveness | `{"ok": true, "time": <ms>, "online_sse": <n>}` |
| `GET /api/public/version-policy` | Minimum and blocked versions per platform | Cached 60 s. See [Version policy](#version-policy) |
| `GET /api/public/stats` | Fleet totals, latest release, update policy, announcement | Totals only, no device data |
| `GET /api/public/catalog` | Channel catalogue | `503` while it loads |
| `GET /api/public/channels/preview?q=&group=` | Channels the browser player can play | Filter by name or group |
| `GET /api/public/discover/watch?q=&country=&lang=` | Where a title can be watched; popular titles without `q` | From JustWatch, cached. When the source is down: the last answer for up to a day, then `503` |
| `GET /api/public/discover/songs?q=` · `/api/public/discover/lyrics?title=&artist=&seconds=` · `/api/public/discover/markets` | Song search, lyrics, exchange rates | From Apple, LRCLIB and Google Finance, cached |
| `GET /api/releases/latest` | Latest GitHub release and update policy | `503` if GitHub is unreachable |

### Devices (called by the apps)

| Method and path | Purpose | Notes |
|---|---|---|
| `POST /api/devices/heartbeat` | Check-in | Body below. Rate-limited per IP (`429` + `Retry-After`) |
| `GET /api/push/stream?device_id=` | Push events (Server-Sent Events) | Open while the app runs; its duration counts as active time |
| `GET /api/push/pending?device_id=` | Polled push, for apps that can't hold a stream | |
| `POST /api/push/ack` | Mark a notification delivered | `{"device_id", "notification_id", "status"}` |
| `GET /api/tunnel/stream`, `POST /api/tunnel/send` | Relay between a phone and a TV in a room | `?room=&role=`, raw text frames up to 16 KiB |
| `POST /api/arcade/rooms`, `/api/arcade/host…`, `/api/arcade/play…` | ONCE Arcade rooms | Rate-limited room creation |

Heartbeat request:

```json
{
  "device_id": "random-id-at-least-8-chars",
  "app_role": "tv_home",
  "platform": "android_tv",
  "app_version": "4.0.1",
  "version_code": 53,
  "os_version": "9",
  "device_model": "MiTV-AESP0",
  "arch": "armeabi-v7a",
  "country": "ID",
  "lang": "id",
  "last_notification_id": 0
}
```

Response (abridged):

```json
{ "ok": true, "server_time": 1764830000000, "update_policy": { }, "channel_overrides": { }, "latest_release": { }, "notifications": [ ] }
```

Accepted values (anything else falls back to the default):

| Field | Values | Default |
|---|---|---|
| `app_role` | `tv_home`, `phone_remote`, `desktop` | `desktop` |
| `platform` | `android_tv`, `android_phone`, `macos_intel`, `macos_arm64`, `windows`, `linux` | `linux` |
| `device_id` | 8–80 chars of `a-z A-Z 0-9 . _ : -` | required (`400` otherwise) |

### Admin endpoints

`POST /api/admin/login` takes `{"username", "password"}` and needs no session. Every other admin route needs either the `tahoe_admin` session cookie from `/api/admin/login` or an `Authorization: Bearer <token>` header.

| Method and path | Purpose |
|---|---|
| `POST /api/admin/login`, `POST /api/admin/logout`, `GET /api/admin/me` | Session |
| `POST /api/admin/password` | Change your password (min. 12 characters) |
| `GET /api/admin/overview`, `GET /api/admin/analytics` | Fleet numbers |
| `GET /api/admin/devices` (`?online=1`: connected now), `GET /api/admin/devices/<id>`, `DELETE /api/admin/devices/<id>` | Device list; one device with its newest 50 reports; remove a device |
| `POST /api/devices/activity` (from the apps) | What a device is doing now, only while its viewer has "Share what's on" switched on; `{ "share": false }` deletes it. One row per device: what is on is forgotten after 15 minutes, address and city after 7 days. City and country need an `.mmdb` city file on the server (`ONCE_GEO_DB=/path/to/file`, e.g. DB-IP City Lite, CC BY 4.0); without it they stay empty |
| `GET`/`POST /api/admin/notifications`, `DELETE /api/admin/notifications/<id>` | Push notifications |
| `GET`/`PUT /api/admin/config` | Version policy, feature flags, update policy, overrides. Saving pushes a `config` event to online apps |
| `GET /api/admin/audit` | Last 100 audit entries |

Optional account endpoints (`/api/account/*`) are described in [ACCOUNTS.md](ACCOUNTS.md).

## Version policy

Try it:

```bash
curl -s https://once.kousozo.tech/api/public/version-policy
```

Shape:

```json
{
  "tv":      { "min": "4.0.1", "blocked": ["3.9.0"], "message": "Please update ONCE" },
  "phone":   { "min": "", "blocked": [], "message": "" },
  "desktop": { "min": "", "blocked": [], "message": "" },
  "webos":   { "min": "", "blocked": [], "message": "" }
}
```

- An app shows a locked update screen when its version is below `min` (empty = no minimum) or listed in `blocked`.
- Versions are dotted numbers (`4.0.1`).
- Set it in **Push & config → App versions**.
- The TV app checks it today. Phone, desktop and webOS are planned for 4.0.2 ([plan](ROADMAP-4.0.2.md)).

## Privacy

**Stored per device:** a random device ID, app role, platform, OS version, device model, app version, CPU
architecture, the country and language chosen in the app, first and last seen times, check-in count, and the first
16 hex digits of an unsalted SHA-256 of the last IP address. An IPv4 address could be recovered from that hash by
trying every address.

**Active time:** when a push stream closes, its duration (at most 24 h) is added to a per-day, per-platform total in
`usage_daily`. That table has no device ID.

**Admin audit log:** admin sign-in attempts store the raw IP address of the request, to trace brute-force attempts.

**Not collected:** names, e-mail addresses (unless someone signs in to the optional [account](ACCOUNTS.md) service),
location lookups, raw app IP addresses, what anyone watches.

An admin can remove a device with `DELETE /api/admin/devices/<id>`.

## Run it locally

1. Start the control plane:

   ```bash
   cd server
   TAHOE_DB_PATH=/tmp/once.db TAHOE_ADMIN_USER=admin TAHOE_ADMIN_PASSWORD='choose-a-long-password' TAHOE_INSECURE_COOKIES=1 npm start
   ```

2. In another terminal, start the website:

   ```bash
   cd website && npm install && npm run dev
   ```

3. Open http://localhost:3000/admin. `npm run dev` forwards `/api/*` to `http://127.0.0.1:3140` (set `ONCE_API` to
   change it). A fresh database has no devices, so fleet tabs start empty.

Run the server tests with `cd server && npm test`.

Production deployment: [runbooks/DEPLOY.md](runbooks/DEPLOY.md).

## Channel monitor

**Health → Channels** lists every channel in the playlists the apps use, with one state over all its sources: *Live*, *Indonesia only*
(a source answers but refuses other countries; the check runs abroad), *Down* (every source failed twice in a row, or is gone) or *Not checked yet*.
The check runs on GitHub every half hour ([`health_sentinel.py`](../tools/health_sentinel.py)): national channels every time, the others in turn, about three hours
for the whole list. A channel is not called *Down* because one source or one check failed.

To be told, open **Devices → Details** of your own phone or TV and press **Send channel alerts here**. That device, and no other, gets a push when a national
channel goes down or comes back. When half of the national channels fail at once, the check itself is taken to be the problem and nothing is sent.
`ONCE_WATCH_CHANNELS=0` turns the reading off.
