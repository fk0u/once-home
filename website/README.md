# ONCE website

The site at **[once.kousozo.tech](https://once.kousozo.tech)** and the admin dashboard at `/admin`: a Next.js app
(App Router, TypeScript) exported as static files. nginx serves `out/` and proxies `/api/` to the control plane in
[`../server`](../server). What each page and dashboard tab does: [docs/ADMIN.md](../docs/ADMIN.md).

| Path | What |
|---|---|
| `src/app/(site)/page.tsx`, `home-script.tsx` | Landing page markup (server-rendered) and its behaviour |
| `src/app/(site)/watch/`, `src/components/WatchPlayer.tsx` | Browser player for open HLS channels (also used by the admin's Live tab) |
| `src/app/(site)/admin/` | Admin dashboard |
| `src/app/play/`, `public/assets/play.js` | ONCE Arcade phone controller (its own root layout and stylesheet) |
| `src/app/sitemap.ts`, `src/app/robots.ts`, `public/llms.txt` | SEO files |
| `src/lib/i18n.ts` | Indonesian, Chinese and Arabic text (English is in the pages) |
| `src/lib/site.ts` | Site URL, release file names (`ONCE-*`, plus the older names still matched), JSON-LD |
| `scripts/copy-assets.mjs` | Copies screenshots, hero art and logo from `docs/` into `public/assets` before each build |
| `nginx.conf`, `Dockerfile` | Serving: the site, `/api/` proxy, and the `tahoe.kousozo.tech` → `once.kousozo.tech` redirect |
| [`../.github/workflows/website.yml`](../.github/workflows/website.yml) | Builds and deploys on every push to `main` that touches the site |

## Develop

```bash
cd website
npm install
npm run dev          # http://localhost:3000, /api/* forwarded to http://127.0.0.1:3140 (ONCE_API to change)
npm run build        # static export into out/
npm run typecheck
```

Run the control plane too (`cd server && npm start`, see [docs/ADMIN.md](../docs/ADMIN.md#running-it-locally)) for live
stats, the channel directory, the player and the admin pages.

## Deploy

### A. nginx on the server + GitHub Actions (rsync)

1. DNS: `A` records for `once.kousozo.tech` and `tahoe.kousozo.tech` → the server.
2. Copy [`nginx.conf`](nginx.conf) into `/etc/nginx/sites-available/once.kousozo.tech`, set `root` to
   `/var/www/once.kousozo.tech`, link it into `sites-enabled`, then:
   ```bash
   sudo nginx -t && sudo systemctl reload nginx
   sudo certbot --nginx -d once.kousozo.tech -d tahoe.kousozo.tech
   ```
   The first `server` block answers `tahoe.kousozo.tech` with `301 https://once.kousozo.tech$request_uri`.
3. Add the repository secrets `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_KEY`, `DEPLOY_KNOWN_HOSTS` (optional
   `DEPLOY_PATH`, `DEPLOY_PORT`) and run the **Website** workflow. It runs `npm ci && npm run build` and rsyncs `out/`.

### B. Docker

```bash
docker build -f website/Dockerfile -t once-site .
docker run -d --name once-site --restart unless-stopped --network host once-site
```

The image serves the export with the same `nginx.conf` (redirect included) on port 80 and proxies `/api/` to
`127.0.0.1:3140`, which is why it runs with `--network host` next to the control plane. It has no TLS and
listens on :80, so don't run it beside the host nginx of option A: either use it as the only web server and put a
TLS proxy on another port in front (change `listen 80` to e.g. `listen 8081` and use
`once.kousozo.tech, tahoe.kousozo.tech { reverse_proxy localhost:8081 }` in Caddy, so the tahoe redirect still reaches nginx), or add certificates to the image's nginx yourself.

## Add a language

Copy the `id` block in `src/lib/i18n.ts`, translate it, and add a `data-lang` button to the `.lang` groups in
`src/app/(site)/page.tsx` and `src/app/(site)/watch/page.tsx`. Right-to-left languages go in `I18N_RTL`.

---

# Situs web ONCE (Bahasa Indonesia)

Situs [once.kousozo.tech](https://once.kousozo.tech/?lang=id) dan dasbor admin `/admin`: aplikasi Next.js (TypeScript) yang
diekspor menjadi file statis. nginx menyajikan `out/` dan meneruskan `/api/` ke control plane di `server/`.

- **Coba lokal:** `cd website && npm install && npm run dev`, lalu buka http://localhost:3000/?lang=id (jalankan `server/` juga untuk data live).
- **Deploy:** arahkan DNS `once.kousozo.tech` dan `tahoe.kousozo.tech` ke server, pasang `nginx.conf` + `certbot`, isi secret
  `DEPLOY_*`, lalu jalankan workflow **Website**. `tahoe.kousozo.tech` otomatis dialihkan (301) ke `once.kousozo.tech`.
- **Tambah bahasa:** salin blok `id` di `src/lib/i18n.ts` dan tambahkan tombolnya di `.lang`.
