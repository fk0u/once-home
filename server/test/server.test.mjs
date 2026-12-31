import test from "node:test";
import assert from "node:assert/strict";
import { openDb, getConfig, reportSignature, insertReport, setActivity, purgeActivity, activityOf, notificationMatchesDevice, recordUsage, getAnalytics, upsertDevice } from "../src/db.mjs";
import { ensureBootstrapAdmin, LoginLimiter, parseCookies } from "../src/auth.mjs";
import { clientIp, RateWindow } from "../src/net.mjs";
import { openGeo } from "../src/geo.mjs";
import { mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createTahoeServer, releaseHeadline, parseM3uSummary, withPlayableStream, summarizeCatalog, appNotes, summarizeDownloads } from "../src/app.mjs";

async function startTestServer(opts = {}) {
  const db = openDb(":memory:");
  ensureBootstrapAdmin(db, "admin", "SuperSecretPass123!");
  const server = createTahoeServer({
    db,
    sessionSecret: "test-secret-0123456789abcdef0123456789abcdef",
    secureCookies: false,
    fetchRelease: async () => ({
      version: "3.4.0",
      tag_name: "v3.4.0",
      notes: "Test notes",
      page: "https://github.com/fk0u/once-home/releases/tag/v3.4.0",
      date: "2026-11-15",
      assets: [
        {
          name: "TahoeTV-Android-TV.apk",
          url: "https://example.com/tv.apk",
          size: 12345,
          sha256: "a".repeat(64),
        },
      ],
    }),
    fetchCatalog: async () => ({ channels: 3, countries: 2 }),
    fetchProject: async () => ({ repo: "fk0u/once-home", stars: 189, forks: 3, contributors: [{ login: "fk0u", contributions: 10 }], reporters: [], weeks: null }),
    fetchDownloads: async () => summarizeDownloads([
      { tag_name: "v4.0.5", published_at: "2026-12-10T00:00:00Z", assets: [
        { name: "ONCE-Android-TV.apk", download_count: 10 }, { name: "ONCE-Phone-and-Tablet.apk", download_count: 4 },
        { name: "ONCE-windows.msi", download_count: 2 }, { name: "SHA256SUMS", download_count: 99 }] },
    ]),
    fetchChannelPreview: async () => [
      { name: "TVRI Nasional", group: "Nasional", logo: "", format: "HLS", drm: false, source: "test", stream: "https://tvri.example/live.m3u8" },
      { name: "RCTI", group: "Entertainment", logo: "", format: "DASH", drm: true, source: "test" },
    ],
    ...opts,
  });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const { port } = server.address();
  return {
    base: `http://127.0.0.1:${port}`,
    close: () =>
      new Promise((r) => {
        server.closeAll();
        server.close(() => {
          db.close();
          r();
        });
      }),
  };
}

test("heartbeat registers device, counts fleet, and admin broadcasts live push over SSE", async () => {
  const srv = await startTestServer();
  try {
    // 1. Heartbeats from two distinct devices
    const r1 = await fetch(`${srv.base}/api/devices/heartbeat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        device_id: "tv-stick-11111111",
        app_role: "tv_home",
        platform: "android_tv",
        app_version: "3.4.0",
        version_code: 28,
        device_model: "MiTV_AESP0",
        country: "ID",
        lang: "id",
      }),
    });
    assert.equal(r1.status, 200);
    const j1 = await r1.json();
    assert.equal(j1.ok, true);
    assert.equal(j1.latest_release.version, "3.4.0");

    const r2 = await fetch(`${srv.base}/api/devices/heartbeat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        device_id: "mac-intel-22222222",
        app_role: "desktop",
        platform: "macos_intel",
        app_version: "3.3.1",
        version_code: 27,
        device_model: "MacBookPro15,2",
        country: "ID",
        lang: "en",
      }),
    });
    assert.equal(r2.status, 200);

    // 2. Public stats reflect installed count without admin auth
    const pub = await (await fetch(`${srv.base}/api/public/stats`)).json();
    assert.equal(pub.total_installed, 2);
    assert.equal(pub.active_24h, 2);

    // 3. Unauthorized admin call rejected
    const unauth = await fetch(`${srv.base}/api/admin/overview`);
    assert.equal(unauth.status, 401);

    // 4. Admin login + overview check
    const loginRes = await fetch(`${srv.base}/api/admin/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username: "admin", password: "SuperSecretPass123!" }),
    });
    assert.equal(loginRes.status, 200);
    const { token } = await loginRes.json();
    assert.ok(token);

    const ov = await (
      await fetch(`${srv.base}/api/admin/overview`, {
        headers: { Authorization: `Bearer ${token}` },
      })
    ).json();
    assert.equal(ov.overview.total_installed, 2);
    assert.equal(ov.overview.by_platform.length, 2);

    // 5. SSE stream receives live notification immediately when admin posts
    const ac = new AbortController();
    const sseRes = await fetch(
      `${srv.base}/api/push/stream?device_id=tv-stick-11111111&platform=android_tv&app_role=tv_home`,
      { signal: ac.signal }
    );
    assert.equal(sseRes.status, 200);
    const reader = sseRes.body.getReader();
    const dec = new TextDecoder();

    // Read initial hello
    const firstChunk = dec.decode((await reader.read()).value);
    assert.ok(firstChunk.includes("event: hello"));

    // Broadcast targeted push for android_tv
    const pushRes = await fetch(`${srv.base}/api/admin/notifications`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({
        title: "Pembaruan Siap",
        body: "Versi 3.4.0 membawa kontrol modal & channel baru.",
        kind: "update",
        target_platform: "android_tv",
        force_modal: true,
      }),
    });
    assert.equal(pushRes.status, 201);
    const pushJson = await pushRes.json();
    assert.equal(pushJson.live_sse_delivered, 1);

    const nextChunk = dec.decode((await reader.read()).value);
    assert.ok(nextChunk.includes("event: push"));
    assert.ok(nextChunk.includes("Pembaruan Siap"));
    ac.abort();

    // 6. Pending poll + ack
    const pendingBefore = await (
      await fetch(`${srv.base}/api/push/pending?device_id=tv-stick-11111111`)
    ).json();
    assert.equal(pendingBefore.notifications.length, 1);

    await fetch(`${srv.base}/api/push/ack`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        device_id: "tv-stick-11111111",
        notification_id: pushJson.notification.id,
        status: "opened",
      }),
    });

    const pendingAfter = await (
      await fetch(`${srv.base}/api/push/pending?device_id=tv-stick-11111111`)
    ).json();
    assert.equal(pendingAfter.notifications.length, 0);

    // 7. Config update policy
    const cfgRes = await fetch(`${srv.base}/api/admin/config`, {
      method: "PUT",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({
        update_policy: { force_modal: true, min_version_code: 28, recommended_version: "3.4.0" },
        channel_overrides: { blocked_hosts: ["bad.example"], announcement: "Maintenance selesai" },
      }),
    });
    assert.equal(cfgRes.status, 200);
    const chPreview = await (await fetch(`${srv.base}/api/public/channels/preview?q=rcti`)).json();
    assert.equal(chPreview.filtered, 1);
    assert.equal(chPreview.items[0].stream, "");
    const tvri = await (await fetch(`${srv.base}/api/public/channels/preview?q=tvri`)).json();
    assert.equal(tvri.items[0].stream, "https://tvri.example/live.m3u8");
  } finally {
    await srv.close();
  }
});

test("web player only gets plain https HLS streams, never DRM, DASH, http or blocked hosts", () => {
  const items = parseM3uSummary(
    [
      "#EXTM3U",
      '#EXTINF:-1 group-title="News",Open HLS',
      "https://cdn.example/open/index.m3u8",
      '#EXTINF:-1 group-title="News",Plain HTTP',
      "http://cdn.example/plain/index.m3u8",
      '#EXTINF:-1 group-title="Movies",Dash',
      "https://cdn.example/dash/manifest.mpd",
      '#EXTINF:-1 group-title="Sports",Locked',
      "#KODIPROP:inputstream.adaptive.license_type=clearkey",
      "https://cdn.example/locked/index.m3u8",
    ].join("\n"),
    "test"
  );
  const byName = Object.fromEntries(items.map((c) => [c.name, c.stream]));
  assert.equal(byName["Open HLS"], "https://cdn.example/open/index.m3u8");
  assert.equal(byName["Plain HTTP"], "");
  assert.equal(byName["Dash"], "");
  assert.equal(byName["Locked"], "");
  assert.equal(withPlayableStream(items[0], ["example"]).stream, "");
  assert.equal(withPlayableStream(items[0], ["other.org"]).stream, "https://cdn.example/open/index.m3u8");
  assert.equal(withPlayableStream({ name: "x", drm: true, stream: "https://a.example/x.m3u8" }).stream, "");
});

test("tunnel relays opaque frames between a tv and its controller, rejects bad rooms, never stores", async () => {
  const srv = await startTestServer();
  const room = "a".repeat(64);
  const ac = new AbortController();
  try {
    const got = [];
    const res = await fetch(`${srv.base}/api/tunnel/stream?room=${room}&role=ctl`, { signal: ac.signal });
    assert.equal(res.status, 200);
    const reader = res.body.getReader();
    const dec = new TextDecoder();
    let buf = "";
    const pump = (async () => { try { for (;;) { const { value, done } = await reader.read(); if (done) break; buf += dec.decode(value); } } catch {} })();
    await new Promise((r) => setTimeout(r, 100));
    const ok = await fetch(`${srv.base}/api/tunnel/send?room=${room}&role=tv`, { method: "POST", body: "ciphertext-1" });
    assert.equal(ok.status, 200);
    assert.equal((await ok.json()).delivered, 1);
    await new Promise((r) => setTimeout(r, 100));
    assert.match(buf, /data: ciphertext-1/);
    // nobody on the tv side: accepted but not delivered
    const none = await fetch(`${srv.base}/api/tunnel/send?room=${room}&role=ctl`, { method: "POST", body: "x" });
    assert.equal(none.status, 202);
    // bad room id and oversize frames are refused
    assert.equal((await fetch(`${srv.base}/api/tunnel/stream?room=nope&role=tv`)).status, 400);
    assert.equal((await fetch(`${srv.base}/api/tunnel/send?room=${room}&role=tv`, { method: "POST", body: "z".repeat(20000) })).status, 413);
    void got; void pump;
  } finally {
    ac.abort();
    await srv.close();
  }
});

test("arcade rooms relay between a tv and phones by a 6-letter code, keyed host, full rooms refused", async () => {
  const srv = await startTestServer();
  const ac = new AbortController();
  const stream = async (url) => {
    const res = await fetch(url, { signal: ac.signal });
    const o = { status: res.status, buf: "" };
    if (res.status === 200) { const rd = res.body.getReader(), dec = new TextDecoder(); (async () => { try { for (;;) { const { value, done } = await rd.read(); if (done) break; o.buf += dec.decode(value); } } catch {} })(); }
    return o;
  };
  const wait = () => new Promise((r) => setTimeout(r, 80));
  try {
    const mk = await fetch(`${srv.base}/api/arcade/rooms`, { method: "POST" });
    assert.equal(mk.status, 201);
    const { code, key } = await mk.json();
    assert.match(code, /^[A-Z2-9]{6}$/);
    assert.equal((await fetch(`${srv.base}/api/arcade/host?code=${code}&key=wrong`)).status, 404);
    const tv = await stream(`${srv.base}/api/arcade/host?code=${code}&key=${key}`);
    assert.equal(tv.status, 200);
    const ph = await stream(`${srv.base}/api/arcade/play?code=${code.toLowerCase()}&pid=phone-aaaa1&name=Budi`);
    assert.equal(ph.status, 200);
    await wait();
    assert.match(tv.buf, /event: join\ndata: \{"pid":"phone-aaaa1","name":"Budi"\}/);
    assert.equal((await fetch(`${srv.base}/api/arcade/play/send?code=${code}&pid=phone-aaaa1`, { method: "POST", body: '{"t":"tap"}' })).status, 200);
    assert.equal((await fetch(`${srv.base}/api/arcade/host/send?code=${code}&key=${key}`, { method: "POST", body: '{"to":"*","data":{"v":"tap"}}' })).status, 200);
    assert.equal((await fetch(`${srv.base}/api/arcade/host/send?code=${code}&key=bad`, { method: "POST", body: '{"to":"*","data":1}' })).status, 404);
    await wait();
    assert.match(tv.buf, /event: msg\ndata: \{"pid":"phone-aaaa1","data":\{"t":"tap"\}\}/);
    assert.match(ph.buf, /event: msg\ndata: \{"v":"tap"\}/);
    for (let i = 2; i <= 8; i++) assert.equal((await stream(`${srv.base}/api/arcade/play?code=${code}&pid=phone-aaaa${i}&name=P${i}`)).status, 200);
    assert.equal((await stream(`${srv.base}/api/arcade/play?code=${code}&pid=phone-aaaa9&name=X`)).status, 409);
    assert.equal((await fetch(`${srv.base}/api/arcade/play?code=ZZZZZZ&pid=phone-aaaa1`)).status, 404);
    assert.equal((await fetch(`${srv.base}/api/arcade/play/send?code=${code}&pid=phone-aaaa1`, { method: "POST", body: "x".repeat(5000) })).status, 413);
  } finally {
    ac.abort();
    await srv.close();
  }
});

test("catalogue counts are real: unique channels and the countries in their ids, served from the fetched index", async () => {
  assert.deepEqual(summarizeCatalog([{ channel: "RCTI.id" }, { channel: "RCTI.id@HD" }, { channel: "BBCOne.uk" }, { channel: null }, {}]), { channels: 2, countries: 2 });
  assert.deepEqual(summarizeCatalog(null), { channels: 0, countries: 0 });
  const srv = await startTestServer();
  try {
    const r = await fetch(`${srv.base}/api/public/catalog`);
    assert.equal(r.status, 200);
    const j = await r.json();
    assert.equal(j.channels, 3);
    assert.equal(j.countries, 2);
    assert.ok(j.updated_at);
  } finally { await srv.close(); }
});

// ------------------------------------------------------------------------------------------------ accounts
import { createAccounts, sniffImage, seal, open as unseal } from "../src/accounts.mjs";

async function startAccountServer(extra = {}) {
  const db = openDb(":memory:");
  const accounts = createAccounts({ db, dataDir: mkdtempSync(join(tmpdir(), "tahoe-acc-")), dataKey: "ab".repeat(32), inviteCode: "let-me-in-please", allowHttp: true, ...extra });
  const server = createTahoeServer({ db, sessionSecret: "s".repeat(40), secureCookies: false, accounts, fetchCatalog: async () => ({}) });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const base = `http://127.0.0.1:${server.address().port}`;
  const call = async (path, { method = "GET", body, token, raw, headers = {} } = {}) => {
    const r = await fetch(base + path, { method, headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(body && !raw ? { "Content-Type": "application/json" } : {}), ...headers }, body: raw ?? (body ? JSON.stringify(body) : undefined) });
    const buf = Buffer.from(await r.arrayBuffer());
    let json = null; try { json = JSON.parse(buf.toString()); } catch { /* binary */ }
    return { status: r.status, json, buf, headers: r.headers };
  };
  return { call, db, close: () => new Promise((r) => { server.closeAll(); server.close(() => { db.close(); r(); }); }) };
}
const PNG = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.alloc(64, 7)]);

test("accounts: register needs the invite, login is generic, tokens are stored hashed", async () => {
  const s = await startAccountServer();
  try {
    const cred = { email: "Tester@Example.com", password: "correct horse battery" };
    assert.equal((await s.call("/api/account/register", { method: "POST", body: cred })).status, 403);
    const ok = await s.call("/api/account/register", { method: "POST", body: { ...cred, invite: "let-me-in-please" } });
    assert.equal(ok.status, 201);
    assert.equal(ok.json.user.email, "tester@example.com");
    assert.equal((await s.call("/api/account/register", { method: "POST", body: { ...cred, invite: "let-me-in-please" } })).status, 409);
    assert.equal((await s.call("/api/account/register", { method: "POST", body: { email: "x@y.zz", password: "short", invite: "let-me-in-please" } })).status, 400);
    const bad = await s.call("/api/account/login", { method: "POST", body: { email: cred.email, password: "nope-nope-nope" } });
    const ghost = await s.call("/api/account/login", { method: "POST", body: { email: "ghost@example.com", password: "nope-nope-nope" } });
    assert.equal(bad.status, 401); assert.deepEqual(bad.json, ghost.json);
    const login = await s.call("/api/account/login", { method: "POST", body: cred });
    assert.equal(login.status, 200);
    assert.match(login.json.token, /^tt_/);
    assert.equal((await s.call("/api/account/me", { token: login.json.token })).json.user.email, "tester@example.com");
    assert.equal((await s.call("/api/account/me")).status, 401);
    assert.equal(s.db.prepare("SELECT COUNT(*) n FROM user_sessions WHERE token_hash = ?").get(login.json.token).n, 0, "raw token never stored");
    assert.match(s.db.prepare("SELECT password FROM users").get().password, /^scrypt\$/);
    assert.equal((await s.call("/api/account/logout", { method: "POST", token: login.json.token })).status, 200);
    assert.equal((await s.call("/api/account/me", { token: login.json.token })).status, 401);
  } finally { await s.close(); }
});

test("accounts: closed registration, HTTPS rule and missing key fail closed", async () => {
  const closed = await startAccountServer({ inviteCode: "" });
  try { assert.equal((await closed.call("/api/account/register", { method: "POST", body: { email: "a@b.cc", password: "long enough pw" } })).status, 403); } finally { await closed.close(); }
  const nokey = await startAccountServer({ dataKey: "" });
  try { assert.equal((await nokey.call("/api/account/login", { method: "POST", body: {} })).status, 503); } finally { await nokey.close(); }
  const https = await startAccountServer({ allowHttp: false });
  try {
    assert.equal((await https.call("/api/account/login", { method: "POST", body: {}, headers: { "x-forwarded-proto": "http" } })).status, 403);
    assert.notEqual((await https.call("/api/account/login", { method: "POST", body: {}, headers: { "x-forwarded-proto": "https" } })).status, 403);
    // no header at all = straight to the port, not through the TLS proxy
    assert.equal((await https.call("/api/account/login", { method: "POST", body: {} })).status, 403);
  } finally { await https.close(); }
});

test("accounts: login locks after repeated failures", async () => {
  const s = await startAccountServer();
  try {
    await s.call("/api/account/register", { method: "POST", body: { email: "lock@example.com", password: "long enough pw", invite: "let-me-in-please" } });
    let last = 0;
    for (let i = 0; i < 10; i++) last = (await s.call("/api/account/login", { method: "POST", body: { email: "lock@example.com", password: "wrong-wrong" } })).status;
    assert.equal(last, 429);
  } finally { await s.close(); }
});

test("accounts: profile syncs with revisions, is sealed at rest, and files are private", async () => {
  const s = await startAccountServer();
  try {
    const reg = async (email) => (await s.call("/api/account/register", { method: "POST", body: { email, password: "long enough pw", invite: "let-me-in-please" } })).json.token;
    const a = await reg("a@example.com"); const b = await reg("b@example.com");
    assert.deepEqual((await s.call("/api/account/profile", { token: a })).json, { rev: 0, settings: {} });
    const put = await s.call("/api/account/profile", { method: "PUT", token: a, body: { settings: { theme: "dark", clock: 24 }, base_rev: 0 } });
    assert.equal(put.json.rev, 1);
    assert.equal((await s.call("/api/account/profile", { method: "PUT", token: a, body: { settings: { theme: "x" }, base_rev: 0 } })).status, 409);
    assert.equal((await s.call("/api/account/profile", { token: a })).json.settings.theme, "dark");
    assert.equal(Buffer.from(s.db.prepare("SELECT blob FROM user_profiles").get().blob).includes("dark"), false, "profile is encrypted at rest");
    assert.equal((await s.call("/api/account/profile", { token: b })).json.rev, 0, "profiles are per user");

    assert.equal((await s.call("/api/account/files?kind=avatar", { method: "POST", token: a, raw: Buffer.from("<script>alert(1)</script>") })).status, 415);
    assert.equal((await s.call("/api/account/files?kind=banner", { method: "POST", token: a, raw: PNG })).status, 400);
    const up = await s.call("/api/account/files?kind=avatar&name=me.png", { method: "POST", token: a, raw: PNG });
    assert.equal(up.status, 201); assert.equal(up.json.mime, "image/png");
    const got = await s.call(`/api/account/files/${up.json.id}`, { token: a });
    assert.equal(got.status, 200); assert.ok(got.buf.equals(PNG)); assert.equal(got.headers.get("content-type"), "image/png");
    assert.equal((await s.call(`/api/account/files/${up.json.id}`, { token: b })).status, 404, "someone else's file");
    assert.equal((await s.call(`/api/account/files/${up.json.id}`)).status, 401);
    assert.equal((await s.call("/api/account/files", { token: a })).json.files.length, 1);
    assert.equal((await s.call(`/api/account/files/${up.json.id}`, { method: "DELETE", token: a })).status, 200);
    assert.equal((await s.call(`/api/account/files/${up.json.id}`, { token: a })).status, 404);
  } finally { await s.close(); }
});

test("accounts: password change signs out other devices; delete wipes everything", async () => {
  const s = await startAccountServer();
  try {
    const cred = { email: "pw@example.com", password: "long enough pw" };
    await s.call("/api/account/register", { method: "POST", body: { ...cred, invite: "let-me-in-please" } });
    const t1 = (await s.call("/api/account/login", { method: "POST", body: cred })).json.token;
    const t2 = (await s.call("/api/account/login", { method: "POST", body: cred })).json.token;
    assert.equal((await s.call("/api/account/password", { method: "POST", token: t1, body: { old: "wrong wrong wrong", new: "another long pass" } })).status, 401);
    assert.equal((await s.call("/api/account/password", { method: "POST", token: t1, body: { old: cred.password, new: "another long pass" } })).status, 200);
    assert.equal((await s.call("/api/account/me", { token: t2 })).status, 401);
    assert.equal((await s.call("/api/account/me", { token: t1 })).status, 200);
    await s.call("/api/account/files?kind=avatar", { method: "POST", token: t1, raw: PNG });
    assert.equal((await s.call("/api/account/delete", { method: "POST", token: t1, body: { password: "another long pass" } })).status, 200);
    assert.equal(s.db.prepare("SELECT COUNT(*) n FROM users").get().n, 0);
    assert.equal(s.db.prepare("SELECT COUNT(*) n FROM user_files").get().n, 0);
  } finally { await s.close(); }
});

test("accounts: sealing detects tampering and wrong owner; images are sniffed", () => {
  const key = Buffer.alloc(32, 9);
  const blob = seal(key, Buffer.from("hello"), "file:u:1");
  assert.equal(unseal(key, blob, "file:u:1").toString(), "hello");
  assert.throws(() => unseal(key, blob, "file:other:1"));
  blob[blob.length - 1] ^= 1;
  assert.throws(() => unseal(key, blob, "file:u:1"));
  assert.equal(sniffImage(PNG), "image/png");
  assert.equal(sniffImage(Buffer.from("GIF89a-not-allowed-here")), null);
});

test("accounts: handoff passes what you watch to your other devices, sealed, private and short-lived", async () => {
  const s = await startAccountServer();
  try {
    const reg = async (email) => (await s.call("/api/account/register", { method: "POST", body: { email, password: "long enough pw", invite: "let-me-in-please" } })).json.token;
    const a = await reg("h1@example.com"); const b = await reg("h2@example.com");
    assert.equal((await s.call("/api/account/handoff", { token: a })).json.handoff, null);
    assert.equal((await s.call("/api/account/handoff", { method: "PUT", token: a, body: {} })).status, 400);
    assert.equal((await s.call("/api/account/handoff", { method: "PUT", token: a, body: { url: "javascript:alert(1)" } })).status, 400);
    const put = await s.call("/api/account/handoff", { method: "PUT", token: a, body: { channelId: "rcti.id", name: "RCTI", device: "Pixel", kind: "phone", posMs: 1234 } });
    assert.equal(put.status, 200);
    const got = (await s.call("/api/account/handoff", { token: a })).json.handoff;
    assert.equal(got.name, "RCTI"); assert.equal(got.kind, "phone"); assert.equal(got.channelId, "rcti.id");
    assert.equal((await s.call("/api/account/handoff", { token: b })).json.handoff, null, "someone else's account");
    assert.equal(Buffer.from(s.db.prepare("SELECT blob FROM user_handoff").get().blob).includes("RCTI"), false, "sealed at rest");
    s.db.prepare("UPDATE user_handoff SET updated_at = ?").run(Date.now() - 7 * 3600_000);
    assert.equal((await s.call("/api/account/handoff", { token: a })).json.handoff, null, "stale after six hours");
    await s.call("/api/account/handoff", { method: "PUT", token: a, body: { url: "https://x.example/live.m3u8" } });
    assert.equal((await s.call("/api/account/handoff", { method: "DELETE", token: a })).status, 200);
    assert.equal((await s.call("/api/account/handoff", { token: a })).json.handoff, null);
  } finally { await s.close(); }
});

// ------------------------------------------------------------------------------------------------ audit 2026-12

const adminLogin = async (base) => {
  const r = await fetch(`${base}/api/admin/login`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ username: "admin", password: "SuperSecretPass123!" }) });
  return (await r.json()).token;
};

test("client address: forwarding headers count only from the local proxy, and only the entry it added", () => {
  const req = (peer, headers = {}) => ({ socket: { remoteAddress: peer }, headers });
  assert.equal(clientIp(req("198.51.100.7", { "x-forwarded-for": "1.1.1.1" })), "198.51.100.7");
  assert.equal(clientIp(req("127.0.0.1", { "x-forwarded-for": "6.6.6.6, 203.0.113.5" })), "203.0.113.5");
  assert.equal(clientIp(req("::ffff:127.0.0.1", { "x-real-ip": "203.0.113.9" })), "203.0.113.9");
  assert.equal(clientIp(req("::1")), "::1");
});

test("admin login lockout cannot be dodged with made-up X-Forwarded-For entries", async () => {
  const srv = await startTestServer();
  try {
    let last = 0;
    for (let i = 0; i < 8; i++) {
      last = (await fetch(`${srv.base}/api/admin/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Forwarded-For": `10.0.${i}.${i}, 203.0.113.5` },
        body: JSON.stringify({ username: "admin", password: "wrong-password-" + i }),
      })).status;
    }
    assert.equal(last, 429);
  } finally { await srv.close(); }
});

test("limiters stay bounded under a flood of addresses", () => {
  const l = new LoginLimiter(100);
  for (let i = 0; i < 5000; i++) l.fail("ip-" + i);
  assert.ok(l.map.size <= 100, `LoginLimiter grew to ${l.map.size}`);
  const w = new RateWindow(3, 60_000, 100);
  for (let i = 0; i < 5000; i++) w.hit("k-" + i);
  assert.ok(w.m.size <= 100);
  assert.equal([1, 2, 3, 4].map(() => w.hit("same")).join(), "true,true,true,false");
});

test("a malformed cookie is ignored, not a server error", async () => {
  assert.deepEqual(parseCookies("a=%E0; tahoe_admin=ok%20x"), { tahoe_admin: "ok x" });
  const srv = await startTestServer();
  try {
    const r = await fetch(`${srv.base}/api/admin/me`, { headers: { Cookie: "tahoe_admin=%E0%A4" } });
    assert.equal(r.status, 401);
  } finally { await srv.close(); }
});

test("changing the admin password keeps the browser signed in with a new cookie", async () => {
  const srv = await startTestServer();
  try {
    const token = await adminLogin(srv.base);
    const r = await fetch(`${srv.base}/api/admin/password`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({ current_password: "SuperSecretPass123!", new_password: "AnotherLongPass456!" }),
    });
    assert.equal(r.status, 200);
    const cookie = r.headers.get("set-cookie") || "";
    assert.match(cookie, /^tahoe_admin=[^;]+;/);
    const me = await fetch(`${srv.base}/api/admin/me`, { headers: { Cookie: cookie.split(";")[0] } });
    assert.equal(me.status, 200);
    assert.equal((await fetch(`${srv.base}/api/admin/me`, { headers: { Authorization: `Bearer ${token}` } })).status, 401, "the old session ends");
  } finally { await srv.close(); }
});

test("saving config from the web form keeps the fields it does not send", async () => {
  const srv = await startTestServer();
  try {
    const token = await adminLogin(srv.base);
    const put = (body) => fetch(`${srv.base}/api/admin/config`, { method: "PUT", headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` }, body: JSON.stringify(body) }).then((r) => r.json());
    // what the desktop admin sets
    await put({
      update_policy: { min_version: "3.8.0", min_version_code: 40, force_modal: false },
      channel_overrides: { blocked_urls: ["https://bad.example.com/a.m3u8"], blocked_hosts: ["bad.example.com"], featured_notice: "Final malam ini", announcement: "Halo" },
    });
    // what the admin dashboard (website/src/app/(site)/admin) sends
    const after = await put({
      update_policy: { force_modal: true, min_version_code: 41, recommended_version: "3.8.12", modal_title: "Update", modal_message: "Silakan perbarui" },
      channel_overrides: { announcement: "Baru", blocked_hosts: ["other.example.com"] },
    });
    assert.equal(after.update_policy.min_version, "3.8.0");
    assert.equal(after.update_policy.min_version_code, 41);
    assert.equal(after.update_policy.force_modal, true);
    assert.deepEqual(after.channel_overrides.blocked_urls, ["https://bad.example.com/a.m3u8"]);
    assert.equal(after.channel_overrides.featured_notice, "Final malam ini");
    assert.equal(after.channel_overrides.announcement, "Baru");
    assert.deepEqual(after.channel_overrides.blocked_hosts, ["other.example.com"]);
  } finally { await srv.close(); }
});

test("version policy: admin sets it, public endpoint serves it, writes need admin", async () => {
  const srv = await startTestServer();
  try {
    const empty = await (await fetch(`${srv.base}/api/public/version-policy`)).json();
    assert.deepEqual(empty.tv, { min: "", blocked: [], message: "" });
    const body = JSON.stringify({ version_policy: { tv: { min: "4.0.1", blocked: ["3.9.0", " 3.9.0"], message: "Please update" } }, feature_flags: { arcade: true, "Bad Key": true } });
    assert.equal((await fetch(`${srv.base}/api/admin/config`, { method: "PUT", headers: { "Content-Type": "application/json" }, body })).status, 401);
    const token = await adminLogin(srv.base);
    const after = await (await fetch(`${srv.base}/api/admin/config`, { method: "PUT", headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` }, body })).json();
    assert.deepEqual(after.feature_flags, { arcade: true });
    const bad = await fetch(`${srv.base}/api/admin/config`, { method: "PUT", headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` }, body: JSON.stringify({ version_policy: { tv: { min: "v4.0.1" } } }) });
    assert.equal(bad.status, 400, "a typo is rejected, not saved as no minimum");
    const badBlocked = await fetch(`${srv.base}/api/admin/config`, { method: "PUT", headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` }, body: JSON.stringify({ version_policy: { tv: { min: "5.0.0", blocked: ["v3.9"] } } }) });
    assert.equal(badBlocked.status, 400, "a bad blocked entry is rejected");
    const pol = await (await fetch(`${srv.base}/api/public/version-policy`)).json();
    assert.deepEqual(pol.tv, { min: "4.0.1", blocked: ["3.9.0"], message: "Please update" }, "rejected writes saved nothing");
    assert.deepEqual(pol.phone, { min: "", blocked: [], message: "" });
  } finally { await srv.close(); }
});

test("heartbeats are rate-limited per address", async () => {
  const srv = await startTestServer();
  try {
    let last = 0;
    for (let i = 0; i < 125; i++) {
      last = (await fetch(`${srv.base}/api/devices/heartbeat`, {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ device_id: "spam-device-" + String(i).padStart(4, "0"), app_role: "tv_home", platform: "android_tv" }),
      })).status;
    }
    assert.equal(last, 429);
  } finally { await srv.close(); }
});

test("a device reconnecting its push stream replaces the old stream", async () => {
  const srv = await startTestServer();
  const url = `${srv.base}/api/push/stream?device_id=tv-stick-33333333&platform=android_tv&app_role=tv_home`;
  try {
    const a = await fetch(url);
    const ra = a.body.getReader();
    await ra.read(); // hello
    const b = await fetch(url);
    const rb = b.body.getReader();
    await rb.read();
    let ended = false;
    for (let i = 0; i < 5 && !ended; i++) ended = (await ra.read()).done;
    assert.ok(ended, "the old stream was closed");
    assert.equal((await (await fetch(`${srv.base}/api/health`)).json()).online_sse, 1);
    await rb.cancel(); await ra.cancel().catch(() => {});
  } finally { await srv.close(); }
});

test("country-targeted notifications skip devices with an unknown country", () => {
  const n = { target_country: "id" };
  assert.equal(notificationMatchesDevice(n, { country: "ID" }), true);
  assert.equal(notificationMatchesDevice(n, { country: "US" }), false);
  assert.equal(notificationMatchesDevice(n, { country: "" }), false);
  assert.equal(notificationMatchesDevice(n, {}), false);
  assert.equal(notificationMatchesDevice({}, { country: "" }), true);
});

test("usage totals: push-stream time sums per day without device ids, analytics reports it", () => {
  const db = openDb(":memory:");
  upsertDevice(db, { device_id: "dev-usage-0001", app_role: "tv_home", platform: "android_tv", country: "id" });
  recordUsage(db, { platform: "android_tv", app_role: "tv_home" }, 90_000);
  recordUsage(db, { platform: "android_tv", app_role: "tv_home" }, 30_000);
  recordUsage(db, { platform: "android_tv", app_role: "tv_home" }, 0); // empty sessions are not counted
  const a = getAnalytics(db, 30);
  assert.equal(a.usage_total_seconds, 120);
  assert.equal(a.usage_sessions, 2);
  assert.equal(a.avg_session_seconds, 60);
  assert.equal(a.by_country[0].country, "ID");
  assert.equal(a.installs_by_day.length, 1);
  const cols = db.prepare("PRAGMA table_info(usage_daily)").all().map((c) => c.name);
  assert.ok(!cols.includes("device_id"));
});

test("hospitality apps: admin sets APK URLs, public endpoint serves them, bad values rejected", async () => {
  const srv = await startTestServer();
  try {
    const empty = await (await fetch(`${srv.base}/api/public/hospitality-apps`)).json();
    assert.deepEqual(empty.karkade, { url: "", sha256: "" });
    const token = await adminLogin(srv.base);
    const put = (b) => fetch(`${srv.base}/api/admin/config`, { method: "PUT", headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` }, body: JSON.stringify(b) });
    assert.equal((await put({ hospitality_apps: { onmusic: { url: "http://x.test/a.apk" } } })).status, 400, "http rejected");
    assert.equal((await put({ hospitality_apps: { onmusic: { url: "https://x.test/a.apk", sha256: "nothex" } } })).status, 400);
    assert.equal((await put({ hospitality_apps: { onmusic: { url: "https://x.test/a.apk" } } })).status, 400, "url without sha256 rejected");
    assert.equal((await put({ hospitality_apps: { onmusic: { url: "https://x.test/OnMusic.apk", sha256: "A".repeat(64) } } })).status, 200);
    assert.equal((await put({ hospitality_apps: { onmusic: { url: "https://x.test/Other.apk" } } })).status, 400, "new url does not inherit the old hash");
    const pol = await (await fetch(`${srv.base}/api/public/hospitality-apps`)).json();
    assert.deepEqual(pol.onmusic, { url: "https://x.test/OnMusic.apk", sha256: "a".repeat(64) });
    assert.deepEqual(pol.karkade, { url: "", sha256: "" });
  } finally { await srv.close(); }
});

test("hospitality apps: legacy pairs without sha256 or https are served as unset", () => {
  const db = openDb(":memory:");
  db.prepare("INSERT OR REPLACE INTO admin_config (key, value, updated_at) VALUES (?, ?, ?)").run("hospitality_apps", JSON.stringify({
    karkade: { url: "https://x.test/K.apk", sha256: "" },
    onmusic: { url: "http://x.test/O.apk", sha256: "b".repeat(64) },
  }), Date.now());
  const cfg = getConfig(db);
  assert.deepEqual(cfg.hospitality_apps.karkade, { url: "", sha256: "" });
  assert.deepEqual(cfg.hospitality_apps.onmusic, { url: "", sha256: "" });
});

test("public posters: served from the injected source and cached", async () => {
  let calls = 0;
  const items = [{ id: "nf-1", source: "netflix", title: "A", subtitle: "2026", image: "https://image.tmdb.org/t/p/w780/a.jpg" }];
  const db = openDb(":memory:");
  const srv = createTahoeServer({ db, sessionSecret: "x".repeat(32), secureCookies: false, fetchPosters: async () => { calls++; return items; } });
  await new Promise((r) => srv.listen(0, "127.0.0.1", r));
  try {
    const base = `http://127.0.0.1:${srv.address().port}`;
    const [a] = await Promise.all([fetch(base + "/api/public/posters").then((r) => r.json()), fetch(base + "/api/public/posters")]);
    await fetch(base + "/api/public/posters");
    assert.deepEqual(a.items, items);
    assert.equal(calls, 1); // concurrent and later requests share one fetch
  } finally {
    srv.closeAllConnections?.();
    await new Promise((r) => srv.close(r));
    db.close();
  }
});

test("public sports: one upstream refresh for every TV, cached", async () => {
  let calls = 0;
  const games = [{ id: "4790", league: "Liga 1", home: "Persija", away: "Bali United", hs: "3", as: "0", event: "Persija vs Bali United", at: 1, done: true }];
  const db = openDb(":memory:");
  const srv = createTahoeServer({ db, sessionSecret: "x".repeat(32), secureCookies: false, fetchSports: async () => { calls++; return games; } });
  await new Promise((r) => srv.listen(0, "127.0.0.1", r));
  try {
    const base = `http://127.0.0.1:${srv.address().port}`;
    const get = () => fetch(base + "/api/public/sports").then(async (r) => ({ status: r.status, body: await r.json() }));
    const [a, b] = await Promise.all([get(), get()]);
    const later = await get();
    for (const r of [a, b, later]) { assert.equal(r.status, 200); assert.deepEqual(r.body.games, games); }
    assert.equal(calls, 1);
  } finally {
    srv.closeAllConnections?.();
    await new Promise((r) => srv.close(r));
    db.close();
  }
});

test("sports: parses the free API, skips empty leagues, fails only when every call failed", async () => {
  const { defaultFetchSports } = await import("../src/sports.mjs");
  const fake = async (url) => url.includes("id=4790") && url.includes("past")
    ? { ok: true, json: async () => ({ events: [{ strHomeTeam: "Persija Jakarta", strAwayTeam: "Bali United", intHomeScore: "3", intAwayScore: "0", strEvent: "Persija Jakarta vs Bali United", strTimestamp: "2026-12-12T12:00:00" }] }) }
    : { ok: true, json: async () => ({ events: null }) };
  const out = await defaultFetchSports(fake, 0);
  assert.equal(out.length, 1);
  assert.deepEqual([out[0].league, out[0].hs, out[0].as, out[0].done, out[0].at], ["Liga 1", "3", "0", true, Date.parse("2026-12-12T12:00:00Z")]);
  await assert.rejects(defaultFetchSports(async () => ({ ok: false, status: 429 }), 0), /unavailable/);
});

test("matches: the whole round, the next one when little is left, and who airs each", async () => {
  const { defaultFetchMatches } = await import("../src/sports.mjs");
  const now = Date.parse("2026-12-26T10:00:00Z"), asked = [], known = new Map();
  const ev = (id, h, a, ts, extra = {}) => ({ idEvent: id, strHomeTeam: h, strAwayTeam: a, strTimestamp: ts, strSeason: "2026-2027", intRound: "17", ...extra });
  const fake = async (url) => {
    const p = url.split("/123/")[1]; asked.push(p);
    const body = p === "eventsnextleague.php?id=4328" ? [ev("1", "Aston Villa", "Leeds United", "2026-12-26T12:30:00")]
      : p.startsWith("eventsround.php?id=4328&r=17&s=2026-2027") ? [ev("1", "Aston Villa", "Leeds United", "2026-12-26T12:30:00"), ev("0", "Over", "Already", "2026-12-25T12:30:00"), ev("2", "Chelsea", "Fulham", "2026-12-26T15:00:00", { strPostponed: "yes" })]
      : p.startsWith("eventsround.php?id=4328&r=18") ? [ev("3", "Everton", "Manchester City", "2026-12-29T20:15:00")]
      : p === "lookuptv.php?id=1" ? [{ strCountry: "Indonesia", strChannel: "Vidio" }, { strCountry: "", strChannel: "?" }] : null;
    return { ok: true, json: async () => ({ any: body }) };
  };
  const out = await defaultFetchMatches(fake, 0, known, now);
  assert.deepEqual(out.map((m) => [m.id, m.league, m.home, m.away]), [["1", "Premier League", "Aston Villa", "Leeds United"], ["3", "Premier League", "Everton", "Manchester City"]]);
  assert.deepEqual(out[0].tv, [{ country: "Indonesia", channel: "Vidio" }]);
  asked.length = 0;
  await defaultFetchMatches(fake, 0, known, now + 3_600_000);
  assert.equal(asked.filter((p) => p.startsWith("lookuptv")).length, 0); // remembered
  await assert.rejects(defaultFetchMatches(async () => ({ ok: false, status: 429 }), 0, new Map(), now, undefined, 0), /unavailable/);
  let refused = 0, turns = 0, calls = 0; // "too many requests" for the broadcaster: asked again, not left empty until the next refresh
  const busy = async (url) => { calls++; return url.includes("lookuptv.php?id=1") && !refused++ ? { ok: false, status: 429 } : fake(url); };
  const again = await defaultFetchMatches(busy, 0, new Map(), now, async () => { turns++; }, 0);
  assert.deepEqual(again[0].tv, [{ country: "Indonesia", channel: "Vidio" }]);
  assert.equal(refused, 2); assert.equal(turns, calls); // every call waits its turn
});

test("public matches: one refresh for everyone; 503 while there is nothing yet", async () => {
  let calls = 0, fail = true;
  const db = openDb(":memory:");
  const srv = createTahoeServer({ db, sessionSecret: "x".repeat(32), secureCookies: false, fetchSports: async () => [], fetchMatches: async () => { calls++; if (fail) throw new Error("down"); return [{ id: "1" }]; } });
  await new Promise((r) => srv.listen(0, "127.0.0.1", r));
  try {
    const base = `http://127.0.0.1:${srv.address().port}/api/public/matches`;
    assert.equal((await fetch(base)).status, 503);
    fail = false;
    assert.equal((await fetch(base)).status, 503); // waits before it asks again
    assert.equal(calls, 1);
  } finally {
    srv.closeAllConnections?.();
    await new Promise((r) => srv.close(r));
    db.close();
  }
});

test("sports: the server's leagues match the TV's fallback list", async () => {
  const { SPORTS_LEAGUES } = await import("../src/sports.mjs");
  const { readFileSync } = await import("node:fs");
  const java = readFileSync(new URL("../../launcher/src/main/java/tv/clean/home/Sports.java", import.meta.url), "utf8");
  const tv = [...java.matchAll(/\{"(\d+)", "([^"]+)", "[a-z]+"\}/g)].map((m) => [m[1], m[2]]);
  assert.deepEqual(tv, SPORTS_LEAGUES);
});

test("posters: one failing provider does not hide the other", async () => {
  const { defaultFetchPosters } = await import("../src/app.mjs");
  const fake = async (url) => url.includes("themoviedb")
    ? { ok: false, status: 500, json: async () => ({}) }
    : { ok: true, json: async () => ({ items: [{ id: "v1", snippet: { title: "T", channelTitle: "C", thumbnails: { high: { url: "https://i.ytimg.com/a.jpg" } } } }] }) };
  const out = await defaultFetchPosters({ TMDB_API_KEY: "k", YOUTUBE_API_KEY: "k" }, fake);
  assert.equal(out.length, 1);
  assert.equal(out[0].source, "youtube");
});

test("appNotes: apps get only what changed, not the download guide", () => {
  const body = "## 📥 File mana?\n\n| a | b |\n\n---\n\n## Apa yang baru\n\n**ONCE v4.0.4**\n\n### STB\n- x\n";
  assert.equal(appNotes(body), "**ONCE v4.0.4**\n\n### STB\n- x");
  assert.equal(appNotes("**ONCE v4.0.3**\n- y"), "**ONCE v4.0.3**\n- y"); // older releases: whole body
  assert.equal(appNotes(null), "");
});

test("reportSignature groups the same crash and ignores user reports", () => {
  const log = "boom\njava.lang.NoSuchMethodError: No virtual method getContentLengthLong()J in class 123456\n\tat tech.kousozo.tahoetv.core.Updates.downloadOnce(Updates.kt:240)\n";
  const a = reportSignature("crash", "", log), b = reportSignature("crash", "", log.replace("123456", "987654"));
  assert.equal(a, b);
  assert.match(a, /NoSuchMethodError.*@ tech\.kousozo\.tahoetv\.core\.Updates\.downloadOnce/);
  assert.equal(reportSignature("user", "help", log), "");
});

test("insertReport caps reports per device per day", () => {
  const db = openDb(":memory:");
  for (let i = 0; i < 20; i++) assert.ok(insertReport(db, { device_id: "dev-12345678", kind: "error", message: "x" }));
  assert.equal(insertReport(db, { device_id: "dev-12345678", kind: "error", message: "x" }), null);
  assert.ok(insertReport(db, { device_id: "other-12345678", kind: "error", message: "x" }));
});

test("device reports reach /api/admin/reports and /api/admin/stats", async () => {
  const srv = await startTestServer();
  try {
    const post = (b) => fetch(`${srv.base}/api/devices/report`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) });
    assert.equal((await post({ device_id: "x" })).status, 400);
    const crash = "java.lang.IllegalStateException: bad\n\tat tv.clean.home.Home.onCreate(Home.java:1)";
    for (const d of ["tv-aaaaaaaa", "tv-bbbbbbbb"]) {
      const r = await post({ device_id: d, kind: "crash", app_role: "tv_home", platform: "android_tv", app_version: "4.0.5", version_code: 57, device_model: "ZTE B860H", log: crash });
      assert.equal(r.status, 200);
    }
    assert.equal((await post({ device_id: "ph-cccccccc", kind: "user", message: "Channel tidak jalan", log: "..." })).status, 200);

    assert.equal((await fetch(`${srv.base}/api/admin/stats`)).status, 401);
    const { token } = await (await fetch(`${srv.base}/api/admin/login`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ username: "admin", password: "SuperSecretPass123!" }) })).json();
    const auth = { Authorization: `Bearer ${token}` };
    const stats = await (await fetch(`${srv.base}/api/admin/stats`, { headers: auth })).json();
    assert.equal(stats.downloads.total, 115); // checksums too: the same total as GitHub
    assert.deepEqual(stats.downloads.by_kind.at(-1), { kind: "Checksum", downloads: 99 });
    assert.equal(stats.downloads.by_kind[0].kind, "Android TV (APK)");
    assert.equal(stats.reports.crashed_devices_7d, 2);
    assert.equal(stats.reports.top_issues.length, 1);
    assert.equal(stats.reports.top_issues[0].devices, 2);

    const list = await (await fetch(`${srv.base}/api/admin/reports?kind=crash`, { headers: auth })).json();
    assert.equal(list.total, 2);
    const one = await (await fetch(`${srv.base}/api/admin/reports/${list.items[0].id}`, { headers: auth })).json();
    assert.match(one.log, /IllegalStateException/);
    const put = await fetch(`${srv.base}/api/admin/reports/${one.id}`, { method: "PUT", headers: { ...auth, "Content-Type": "application/json" }, body: JSON.stringify({ status: "resolved" }) });
    assert.equal(put.status, 200);
    const open = await (await fetch(`${srv.base}/api/admin/reports?kind=crash&status=open`, { headers: auth })).json();
    assert.equal(open.total, 0); // both reports share the signature
  } finally {
    await srv.close();
  }
});

test("public stats include downloads; /api/public/project serves the cached GitHub facts", async () => {
  const srv = await startTestServer();
  try {
    const st = await (await fetch(`${srv.base}/api/public/stats`)).json();
    assert.equal(st.downloads.total, 115);
    assert.equal(typeof st.active_30d, "number");
    const r = await fetch(`${srv.base}/api/public/project`);
    assert.equal(r.status, 200);
    const p = await r.json();
    assert.equal(p.stars, 189);
    assert.equal(p.contributors[0].login, "fk0u");
    assert.ok(p.updated_at);
  } finally {
    await srv.close();
  }
});


const adminToken = adminLogin;

const hb = (base, id, headers = {}) => fetch(`${base}/api/devices/heartbeat`, {
  method: "POST", headers: { "Content-Type": "application/json", ...headers },
  body: JSON.stringify({ device_id: id, app_role: "tv_home", platform: "android_tv" }),
});

test("device tokens: register signs the id, soft mode still serves apps without a token", async () => {
  const srv = await startTestServer();
  try {
    const id = "6f1c2d3e-aaaa-bbbb-cccc-0123456789ab";
    const reg = await (await fetch(`${srv.base}/api/devices/register`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ device_id: id }) })).json();
    assert.equal(reg.ok, true);
    assert.equal(reg.mode, "soft");
    assert.ok(reg.device_token.length >= 40);
    assert.equal((await hb(srv.base, id, { "X-Once-Device": id, "X-Once-Token": reg.device_token })).status, 200);
    assert.equal((await hb(srv.base, "old-app-device-0001")).status, 200, "4.0.6 apps send no headers and keep working");
    assert.equal((await hb(srv.base, id, { "X-Once-Device": id, "X-Once-Token": "forged" })).status, 200, "soft mode only counts");
    const bad = await fetch(`${srv.base}/api/devices/register`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ device_id: "x" }) });
    assert.equal(bad.status, 400);
    const tok = await adminToken(srv.base);
    const st = await (await fetch(`${srv.base}/api/admin/device-auth`, { headers: { Authorization: `Bearer ${tok}` } })).json();
    assert.equal(st.ok, 1);
    assert.equal(st.missing, 1);
    assert.equal(st.invalid, 1);
    assert.equal(st.registered, 1);
  } finally { await srv.close(); }
});

test("device tokens: a forged header id cannot dodge a block, and only verified calls spend a device's budget", async () => {
  const srv = await startTestServer();
  try {
    const victim = "victim-device-0001";
    const tok = await adminLogin(srv.base);
    await fetch(`${srv.base}/api/admin/devices/blocked-dev-0001/block`, { method: "POST", headers: { Authorization: `Bearer ${tok}`, "Content-Type": "application/json" }, body: "{}" });
    assert.equal((await hb(srv.base, "blocked-dev-0001", { "X-Once-Device": "other-dev-00001", "X-Once-Token": "x" })).status, 403);
    // 250 unverified calls naming the victim (push acks have no per-address limit) do not use up its 240-call budget
    for (let i = 0; i < 250; i++) {
      await fetch(`${srv.base}/api/push/ack`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ device_id: victim, notification_id: 1 }) });
    }
    const reg = await (await fetch(`${srv.base}/api/devices/register`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ device_id: victim }) })).json();
    assert.equal((await hb(srv.base, victim, { "X-Once-Device": victim, "X-Once-Token": reg.device_token })).status, 200);
  } finally { await srv.close(); }
});

test("an unknown ONCE_DEVICE_AUTH value stops the server instead of weakening it", () => {
  assert.throws(() => createTahoeServer({ db: openDb(":memory:"), sessionSecret: "s".repeat(32), deviceAuthMode: "enforced" }), /off, soft or enforce/);
});

test("device tokens: enforce mode refuses missing, forged and mismatched tokens; blocked ids get 403", async () => {
  const srv = await startTestServer({ deviceAuthMode: "enforce", deviceSecret: "d".repeat(64) });
  try {
    const id = "tv-enforce-0000-0001";
    const reg = await (await fetch(`${srv.base}/api/devices/register`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ device_id: id }) })).json();
    const h = { "X-Once-Device": id, "X-Once-Token": reg.device_token };
    assert.equal((await hb(srv.base, id, h)).status, 200);
    const none = await hb(srv.base, id);
    assert.equal(none.status, 401);
    assert.equal((await none.json()).error, "device_auth_required");
    assert.equal((await hb(srv.base, id, { ...h, "X-Once-Token": reg.device_token.slice(0, -2) + "xx" })).status, 401);
    assert.equal((await hb(srv.base, "someone-else-0001", h)).status, 401, "a token only covers its own id");
    const pend = await fetch(`${srv.base}/api/push/pending?device_id=${id}`, { headers: h });
    assert.equal(pend.status, 200);
    assert.equal((await fetch(`${srv.base}/api/push/pending?device_id=${id}`)).status, 401);
    assert.equal((await fetch(`${srv.base}/api/push/pending?device_id=bad%20id%20%21%21%21`, { headers: h })).status, 401, "a malformed id is still a claim");

    const tok = await adminToken(srv.base);
    const auth = { Authorization: `Bearer ${tok}`, "Content-Type": "application/json" };
    assert.equal((await fetch(`${srv.base}/api/admin/devices/${id}/block`, { method: "POST", headers: auth, body: JSON.stringify({ reason: "abuse" }) })).status, 200);
    assert.equal((await hb(srv.base, id, h)).status, 403);
    assert.equal((await fetch(`${srv.base}/api/devices/register`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ device_id: id }) })).status, 403);
    const st = await (await fetch(`${srv.base}/api/admin/device-auth`, { headers: auth })).json();
    assert.equal(st.blocked.length, 1);
    assert.equal(st.blocked[0].reason, "abuse");
    assert.equal((await fetch(`${srv.base}/api/admin/devices/${id}/unblock`, { method: "POST", headers: auth })).status, 200);
    assert.equal((await hb(srv.base, id, h)).status, 200);
  } finally { await srv.close(); }
});

test("device registrations are rate-limited per address", async () => {
  const srv = await startTestServer();
  try {
    const codes = [];
    for (let i = 0; i < 32; i++) {
      codes.push((await fetch(`${srv.base}/api/devices/register`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ device_id: "reg-spam-" + String(i).padStart(4, "0") }) })).status);
    }
    assert.deepEqual(codes.slice(0, 30), Array(30).fill(200), "a home's registrations go through");
    assert.deepEqual(codes.slice(30), [429, 429]);
  } finally { await srv.close(); }
});

test("/api/public/project works with the server's own GitHub reader, not only a fake", async () => {
  const real = globalThis.fetch;
  globalThis.fetch = async (url, o) => !String(url).startsWith("https://api.github.com") ? real(url, o)
    : Response.json(/\/repos\/[^/]+\/[^/]+$/.test(url) ? { stargazers_count: 7, created_at: "2026-01-01T00:00:00Z" } : /search/.test(url) ? { total_count: 1 } : []);
  const srv = await startTestServer({ fetchProject: undefined });
  try {
    const r = await real(`${srv.base}/api/public/project`);
    assert.equal(r.status, 200);
    assert.equal((await r.json()).stars, 7);
  } finally { globalThis.fetch = real; await srv.close(); }
});

test("the admin sees one device: online or not, and its reports", async () => {
  const srv = await startTestServer();
  try {
    const id = "tv-detail-0001", json = { "Content-Type": "application/json" };
    assert.equal((await hb(srv.base, id)).status, 200);
    assert.equal((await hb(srv.base, "tv-detail-0002")).status, 200);
    await fetch(`${srv.base}/api/devices/report`, { method: "POST", headers: json, body: JSON.stringify({ device_id: id, kind: "user", message: "no sound", log: "the log" }) });
    assert.equal((await fetch(`${srv.base}/api/admin/devices/${id}`)).status, 401);
    const auth = { Authorization: `Bearer ${await adminToken(srv.base)}` };
    const get = async (p) => (await fetch(`${srv.base}/api/admin/devices${p}`, { headers: auth })).json();
    assert.equal((await fetch(`${srv.base}/api/admin/devices/nobody-here`, { headers: auth })).status, 404);

    let d = await get(`/${id}`);
    assert.equal(d.device.online_since, 0);
    assert.equal(d.reports.length, 1);
    assert.equal(d.reports[0].message, "no sound");
    assert.ok(!("last_ip_hash" in d.device), "the address hash stays on the server");
    assert.equal((await get("?online=1")).total, 0);

    const stop = new AbortController();
    const stream = await fetch(`${srv.base}/api/push/stream?device_id=${id}`, { signal: stop.signal });
    await stream.body.getReader().read();
    d = await get(`/${id}`);
    assert.ok(d.device.online_since > 0);
    const on = await get("?online=1");
    assert.deepEqual(on.devices.map((x) => [x.device_id, x.open_reports]), [[id, 1]]);
    assert.ok(!("last_ip_hash" in on.devices[0]));
    assert.equal((await get("")).total, 2);
    stop.abort();
  } finally { await srv.close(); }
});

/** A tiny .mmdb: 203.0.113.0/24 (as IPv4 in an IPv6 tree) is Samarinda, ID; nothing else is in it. */
function tinyGeo(bits) {
  const str = (x) => { const b = Buffer.from(x); return Buffer.concat([Buffer.from([0x40 | b.length]), b]); };
  const map = (o) => Buffer.concat([Buffer.from([0xe0 | Object.keys(o).length]), ...Object.entries(o).flatMap(([k, v]) => [str(k), v])]);
  const num = (v) => Buffer.from([0xc4, v >>> 24, (v >>> 16) & 255, (v >>> 8) & 255, v & 255]);
  // the country code is a pointer to the string at the start of the data
  const data = Buffer.concat([str("ID"), map({ city: map({ names: map({ en: str("Samarinda") }) }), country: map({ iso_code: Buffer.from([0x20, 0]) }) })]);
  const path = [...Array(96).fill(0), ...[203, 0, 113].flatMap((b) => [...b.toString(2).padStart(8, "0")].map(Number))];
  const N = path.length, tree = [];
  path.forEach((bit, i) => {
    const next = i === N - 1 ? N + 16 + 3 : i + 1, [l, r] = bit ? [N, next] : [next, N];
    if (bits === 28) tree.push(Buffer.from([l >> 16, l >> 8, l, ((l >> 24) << 4) | (r >> 24), r >> 16, r >> 8, r].map((x) => x & 255)));
    else for (const v of [l, r]) { const b = Buffer.alloc(bits / 8); b.writeUIntBE(v, 0, bits / 8); tree.push(b); }
  });
  const file = join(mkdtempSync(join(tmpdir(), "geo-")), "t.mmdb");
  writeFileSync(file, Buffer.concat([...tree, Buffer.alloc(16), data, Buffer.from("\xab\xcd\xefMaxMind.com", "latin1"),
    map({ node_count: num(N), record_size: num(bits), ip_version: num(6) })]));
  return openGeo(file);
}

test("city lookup reads .mmdb files of every record size, and shrugs at the rest", () => {
  for (const bits of [24, 28, 32]) {
    const geo = tinyGeo(bits);
    assert.deepEqual(geo("203.0.113.77"), { city: "Samarinda", country: "ID" });
    assert.deepEqual(geo("::ffff:203.0.113.5"), { city: "Samarinda", country: "ID" });
    for (const none of ["198.51.100.1", "127.0.0.1", "2001:db8::1", "", "unknown", undefined]) assert.equal(geo(none), null);
  }
  assert.equal(openGeo(""), null);
  assert.throws(() => openGeo(new URL("../package.json", import.meta.url).pathname), /mmdb/);
});

test("activity is kept only with consent, as one present state, and deleted when it is switched off", async () => {
  const srv = await startTestServer({ geo: () => ({ city: "Samarinda", country: "ID" }) });
  try {
    const id = "tv-activity-01", json = { "Content-Type": "application/json" };
    const say = async (b) => (await fetch(`${srv.base}/api/devices/activity`, { method: "POST", headers: json, body: JSON.stringify({ device_id: id, ...b }) })).status;
    const auth = { Authorization: `Bearer ${await adminToken(srv.base)}` };
    const seen = async () => (await (await fetch(`${srv.base}/api/admin/devices/${id}`, { headers: auth })).json()).device.activity;
    assert.equal(await say({ share: true, kind: "live", title: "RCTI" }), 404, "a device that never checked in");
    await hb(srv.base, id);
    assert.equal(await seen(), null, "a check-in alone shares nothing");
    assert.equal(await say({ kind: "live", title: "RCTI" }), 200);
    assert.equal(await say({ share: "true", kind: "live", title: "RCTI" }), 200);
    assert.equal(await seen(), null, "no clear consent, nothing kept");
    assert.equal(await say({ share: true, kind: "spying" }), 400);

    assert.equal(await say({ share: true, kind: "live", title: "RCTI" }), 200);
    const a = await seen();
    assert.deepEqual([a.kind, a.title, a.city, a.country], ["live", "RCTI", "Samarinda", "ID"]);
    assert.ok(a.ip);
    assert.equal((await (await fetch(`${srv.base}/api/admin/devices`, { headers: auth })).json()).devices[0].activity.title, "RCTI");
    await say({ share: true, kind: "app", title: "RCTI" });
    assert.deepEqual([(await seen()).kind, (await seen()).title], ["app", ""], "only a channel has a name");
    assert.equal(await say({ share: false }), 200);
    assert.equal(await seen(), null);
  } finally { await srv.close(); }
});

test("what was on is forgotten after 15 minutes, the address after 7 days", () => {
  const db = openDb(":memory:"), t = Date.now(), min = 60_000;
  setActivity(db, { device_id: "d1", kind: "live", title: "RCTI", ip: "203.0.113.7", city: "Samarinda", country: "ID" }, t - 14 * min);
  assert.equal(activityOf(db, ["d1"]).get("d1").title, "RCTI");
  purgeActivity(db, t + 2 * min);
  const a = activityOf(db, ["d1"]).get("d1");
  assert.deepEqual([a.kind, a.title, a.city], ["", "", "Samarinda"]);
  purgeActivity(db, t + 7 * 1440 * min);
  assert.equal(activityOf(db, ["d1"]).size, 0);
});

test("a new release is announced once, to devices on an older version", async () => {
  assert.equal(releaseHeadline("## 4.1.0\n\n**ONCE v4.1.0** · Trans TV dan **Trans7** baru.\n\n### TV"), "Trans TV dan Trans7 baru.");
  assert.equal(releaseHeadline("Test notes"), "");
  const files = ["ONCE-Android-TV.apk", "ONCE-Phone-and-Tablet.apk", "SHA256SUMS"].map((name) => ({ name, url: "https://example.com/" + name }));
  const rel = { version: "4.0.9", tag_name: "v4.0.9", notes: "**ONCE v4.0.9** · Lama.", page: "https://github.com/fk0u/once-home/releases/tag/v4.0.9", assets: files };
  let code = 0;
  const db = openDb(":memory:");
  const server = createTahoeServer({ db, sessionSecret: "test-secret-0123456789abcdef0123456789abcdef", releaseTtlMs: 0, fetchRelease: async () => ({ ...rel }), fetchVersionCode: async () => code });
  const count = () => db.prepare("SELECT COUNT(*) n FROM notifications").get().n;
  await server.announceRelease();
  assert.equal(count(), 0, "what is out at the first look is not news");
  Object.assign(rel, { version: "4.1.0", tag_name: "v4.1.0", notes: "**ONCE v4.1.0** · Baru.", assets: files.slice(0, 1) });
  code = 62;
  await server.announceRelease();
  assert.equal(count(), 0, "waits for every file");
  rel.assets = files; code = 0;
  await server.announceRelease();
  assert.equal(count(), 0, "waits for the build number");
  code = 62;
  await server.announceRelease();
  await server.announceRelease();
  const all = db.prepare("SELECT title, body, kind, target_max_version_code FROM notifications").all().map((r) => ({ ...r }));
  assert.deepEqual(all, [{ title: "ONCE 4.1 sudah tersedia", body: "Baru.", kind: "update", target_max_version_code: 61 }]);
  rel.version = "4.0.9";
  await server.announceRelease();
  assert.equal(count(), 1, "going back is not news");
  server.closeAll();
});

test("channel monitor: remembers changes and tells only the chosen device", async () => {
  const db = openDb(":memory:");
  const server = createTahoeServer({ db, sessionSecret: "test-secret-0123456789abcdef0123456789abcdef" });
  const m = server.monitor;
  const doc = (min, over = {}) => ({ checked_at_utc: new Date(Date.UTC(2026, 11, 30, 1, min)).toISOString(),
    channels: ["rcti", "sctv", "transtv", "trans7", "gtv", "mnctv", "indosiar", "local"].map((id) => ({ id, name: id.toUpperCase(), national: id !== "local", state: over[id] || "up", up: 1, limited: 0, down: 0 })) });
  const sent = () => db.prepare("SELECT title, body, target_device FROM notifications ORDER BY id").all().map((r) => ({ ...r }));
  m.setAlerts("my-phone-0001", true);
  assert.equal(m.apply(doc(0, { gtv: "down" })).died, 0, "the first report is the starting point");
  assert.deepEqual(sent(), []);
  m.apply(doc(30, { gtv: "down", rcti: "down", local: "down", sctv: "limited" }));
  assert.deepEqual(sent(), [{ title: "Saluran mati", body: "RCTI", target_device: "my-phone-0001" }]);
  assert.equal(m.apply(doc(30, {})), null, "the same check is not read twice");
  assert.throws(() => m.apply(doc(40, Object.fromEntries(["rcti", "sctv", "transtv", "trans7", "mnctv", "indosiar"].map((x) => [x, "down"])))), /at once/);
  m.apply(doc(50, { gtv: "down" }));
  assert.deepEqual(sent()[1], { title: "Saluran hidup lagi", body: "RCTI", target_device: "my-phone-0001" });
  assert.equal(m.report().channels[0].id, "gtv", "dead national channels first");
  const { notificationMatchesDevice } = await import("../src/db.mjs");
  const one = db.prepare("SELECT * FROM notifications LIMIT 1").get();
  assert.ok(notificationMatchesDevice(one, { device_id: "my-phone-0001" }));
  assert.ok(!notificationMatchesDevice(one, { device_id: "someone-else-1" }));
  m.setAlerts("my-phone-0001", false);
  m.apply(doc(55, { rcti: "down" }));
  assert.equal(sent().length, 2, "switched off: silence");
  assert.throws(() => m.apply({ channels: [] }), /unreadable/);
  server.closeAll();
});

test("only TV and phone apps 4.1.0 and 4.1.1 are told to skip the 160x90 Trans TV and Trans7 address", async () => {
  const srv = await startTestServer();
  try {
    const blocked = async (id, app_role, app_version) => {
      const r = await fetch(`${srv.base}/api/devices/heartbeat`, {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ device_id: id, app_role, platform: app_role === "tv_home" ? "android_tv" : "android_phone", app_version }),
      });
      assert.equal(r.status, 200);
      return (await r.json()).channel_overrides.blocked_urls;
    };
    const tiny = ["transtv", "trans7"].map((c) => `https://dsgtq5sngxkde.cloudfront.net/${c}/index.m3u8`);
    assert.deepEqual(await blocked("trans-tv-411", "tv_home", "4.1.1"), tiny);
    assert.deepEqual(await blocked("trans-phone-410", "phone_remote", "4.1.0-dev"), tiny);
    assert.deepEqual(await blocked("trans-tv-409", "tv_home", "4.0.9"), []);
    assert.deepEqual(await blocked("trans-tv-4110", "tv_home", "4.1.10"), []);
    assert.deepEqual(await blocked("trans-desktop", "desktop", "4.1.1"), []);
  } finally {
    await srv.close();
  }
});
