import { test } from "node:test";
import assert from "node:assert/strict";
import { cleanConfig } from "../src/hospitality.mjs";

import { createTahoeServer } from "../src/app.mjs";
import { openDb } from "../src/db.mjs";
import { ensureBootstrapAdmin } from "../src/auth.mjs";

async function start() {
  const db = openDb(":memory:");
  ensureBootstrapAdmin(db, "admin", "test-password-123");
  const srv = createTahoeServer({ db, sessionSecret: "test-secret-0123456789abcdef0123456789abcdef", secureCookies: false,
    fetchRelease: async () => null, fetchCatalog: async () => null, fetchChannelPreview: async () => [] });
  await new Promise((r) => srv.listen(0, "127.0.0.1", r));
  const base = `http://127.0.0.1:${srv.address().port}`;
  return { base, close: () => new Promise((r) => { srv.closeAll(); srv.close(() => { db.close(); r(); }); }) };
}
const j = (base, path, { method = "GET", body, headers = {} } = {}) =>
  fetch(base + path, { method, headers: { "Content-Type": "application/json", ...headers }, body: body && JSON.stringify(body) })
    .then(async (r) => ({ status: r.status, data: await r.json().catch(() => ({})) }));

test("cleanConfig keeps only safe fields", () => {
  const c = cleanConfig({ branding: { name: "X", accent: "red", logo_url: "javascript:alert(1)" }, menu: [{ name: "Soto", price: "58000" }, { price: 1 }], channel0: [{ url: "ftp://x" }, { url: "https://x.test/a.mp4", seconds: 1 }] });
  assert.equal(c.branding.accent, "#FF8A5C");
  assert.equal(c.branding.logo_url, "");
  assert.deepEqual(c.menu.map((m) => [m.name, m.price]), [["Soto", 58000]]);
  assert.equal(c.channel0.length, 1);
  assert.equal(c.channel0[0].seconds, 3);
});

test("hospitality: owner creates client, hotel manages content, TV gets bundle and orders", async (t) => {
  const s = await start();
  t.after(s.close);
  const login = await j(s.base, "/api/admin/login", { method: "POST", body: { username: "admin", password: "test-password-123" } });
  const token = login.data.token;
  assert.ok(token, "admin login");
  const A = { Authorization: `Bearer ${token}` };

  assert.equal((await j(s.base, "/api/admin/hospitality/clients", { method: "POST", body: { name: "Hotel Kenanga" } })).status, 401);
  const made = await j(s.base, "/api/admin/hospitality/clients", { method: "POST", headers: A, body: { name: "Hotel Kenanga", kind: "hotel" } });
  assert.equal(made.status, 201);
  const { manage_token: M, tv_token: TV, client } = made.data;
  assert.match(M, /^hm_/); assert.match(TV, /^ht_/);

  // the TV token cannot manage, the manage token cannot pose as a TV
  assert.equal((await j(s.base, "/api/hospitality/manage", { headers: { "X-Hotel-Token": TV } })).status, 401);
  assert.equal((await j(s.base, "/api/hospitality/tv?room=1204", { headers: { "X-Hotel-Token": M } })).status, 401);

  const H = { "X-Hotel-Token": M };
  const cfg = { branding: { name: "Hotel Kenanga", accent: "#123456" }, wifi: "Kenanga-Guest", menu: [{ category: "Makanan", name: "Soto Banjar", price: 58000 }], channel0: [{ title: "Promo", url: "https://cdn.test/promo.mp4", kind: "video", seconds: 30 }] };
  assert.equal((await j(s.base, "/api/hospitality/manage/config", { method: "PUT", headers: H, body: { config: cfg } })).status, 200);
  assert.equal((await j(s.base, "/api/hospitality/manage/rooms/1204", { method: "PUT", headers: H, body: { guest_name: "Andi Pratama", guest_title: "Bapak", checkout: "Jumat 12.00" } })).status, 200);
  assert.equal((await j(s.base, "/api/hospitality/manage/rooms/..%2Fx", { method: "PUT", headers: H, body: {} })).status, 400);

  const T = { "X-Hotel-Token": TV };
  const b = await j(s.base, "/api/hospitality/tv?room=1204", { headers: T });
  assert.equal(b.status, 200);
  assert.equal(b.data.greeting, "Selamat datang, Bapak Andi Pratama");
  assert.equal(b.data.branding.accent, "#123456");
  assert.equal(b.data.channel0[0].url, "https://cdn.test/promo.mp4");

  // prices come from the menu, never from the TV
  const o = await j(s.base, "/api/hospitality/tv/requests?room=1204", { method: "POST", headers: T, body: { kind: "order", items: [{ name: "Soto Banjar", qty: 2, price: 1 }, { name: "Ghost", qty: 1 }] } });
  assert.equal(o.status, 201);
  assert.equal((await j(s.base, "/api/hospitality/tv/requests?room=1204", { method: "POST", headers: T, body: { kind: "help", id: "nope" } })).status, 400);
  assert.equal((await j(s.base, "/api/hospitality/tv/requests?room=1204", { method: "POST", headers: T, body: { kind: "help", id: "housekeeping" } })).status, 201);

  const man = await j(s.base, "/api/hospitality/manage", { headers: H });
  assert.equal(man.data.requests.length, 2);
  const order = man.data.requests.find((r) => r.kind === "order");
  assert.equal(order.payload.total, 116000);
  assert.equal((await j(s.base, `/api/hospitality/manage/requests/${order.id}`, { method: "PATCH", headers: H, body: { status: "in_progress", staff: "Dapur" } })).status, 200);
  const tvReq = await j(s.base, "/api/hospitality/tv/requests?room=1204", { headers: T });
  assert.equal(tvReq.data.requests.find((r) => r.id === order.id).status, "in_progress");

  // owner sees counts; rotating the manage token revokes the old link
  const list = await j(s.base, "/api/admin/hospitality/clients", { headers: A });
  assert.equal(list.data.clients[0].open_requests, 2);
  const rot = await j(s.base, `/api/admin/hospitality/clients/${client.id}/rotate`, { method: "POST", headers: A, body: { which: "manage" } });
  assert.match(rot.data.manage_token, /^hm_/);
  assert.equal((await j(s.base, "/api/hospitality/manage", { headers: H })).status, 401);
  assert.equal((await j(s.base, "/api/hospitality/manage", { headers: { "X-Hotel-Token": rot.data.manage_token } })).status, 200);
});

test("hospitality: TV event stream fires on config, room and request changes", async (t) => {
  const s = await start();
  t.after(s.close);
  const login = await j(s.base, "/api/admin/login", { method: "POST", body: { username: "admin", password: "test-password-123" } });
  const A = { Authorization: `Bearer ${login.data.token}` };
  const made = await j(s.base, "/api/admin/hospitality/clients", { method: "POST", headers: A, body: { name: "Hotel Seroja" } });
  const { manage_token: M, tv_token: TV } = made.data;

  assert.equal((await fetch(`${s.base}/api/hospitality/tv/events?room=101`, { headers: { "X-Hotel-Token": M } })).status, 401);
  const ac = new AbortController();
  t.after(() => ac.abort());
  const r = await fetch(`${s.base}/api/hospitality/tv/events?room=101`, { headers: { "X-Hotel-Token": TV }, signal: ac.signal });
  assert.equal(r.status, 200);
  const reader = r.body.getReader();
  const dec = new TextDecoder();
  let buf = "";
  const waitFor = async (ev) => {
    while (!buf.includes(`event: ${ev}`)) {
      const { value, done } = await reader.read();
      if (done) throw new Error("stream ended");
      buf += dec.decode(value);
    }
    buf = buf.slice(buf.indexOf(`event: ${ev}`) + ev.length + 7);
  };
  await waitFor("hello");
  const H = { "X-Hotel-Token": M };
  await j(s.base, "/api/hospitality/manage/config", { method: "PUT", headers: H, body: { config: { wifi: "x" } } });
  await waitFor("changed");
  await j(s.base, "/api/hospitality/manage/rooms/202", { method: "PUT", headers: H, body: { guest_name: "Other room" } });
  await j(s.base, "/api/hospitality/manage/rooms/101", { method: "PUT", headers: H, body: { guest_name: "Andi" } });
  await waitFor("changed");
  assert.ok(!buf.includes("event:"), "room 202 must not wake room 101");
});

test("hospitality: dashboard event stream gets new requests and status changes at once", async (t) => {
  const s = await start();
  t.after(s.close);
  const login = await j(s.base, "/api/admin/login", { method: "POST", body: { username: "admin", password: "test-password-123" } });
  const A = { Authorization: `Bearer ${login.data.token}` };
  const { manage_token: M, tv_token: TV } = (await j(s.base, "/api/admin/hospitality/clients", { method: "POST", headers: A, body: { name: "Hotel Melati" } })).data;

  assert.equal((await fetch(`${s.base}/api/hospitality/manage/events`, { headers: { "X-Hotel-Token": TV } })).status, 401);
  const ac = new AbortController();
  t.after(() => ac.abort());
  const r = await fetch(`${s.base}/api/hospitality/manage/events`, { headers: { "X-Hotel-Token": M }, signal: ac.signal });
  assert.equal(r.status, 200);
  const reader = r.body.getReader(), dec = new TextDecoder();
  let buf = "";
  const next = async (ev) => {
    for (;;) {
      const at = buf.indexOf(`event: ${ev}\ndata: `);
      if (at >= 0) {
        const end = buf.indexOf("\n\n", at);
        if (end > 0) { const data = JSON.parse(buf.slice(at + ev.length + 14, end)); buf = buf.slice(end + 2); return data; }
      }
      const { value, done } = await reader.read();
      if (done) throw new Error("stream ended");
      buf += dec.decode(value);
    }
  };
  await next("hello");
  const sos = await j(s.base, "/api/hospitality/tv/requests?room=305", { method: "POST", headers: { "X-Hotel-Token": TV }, body: { kind: "help", id: "emergency" } });
  assert.equal(sos.status, 201);
  const got = await next("new");
  assert.equal(got.id, sos.data.id); assert.equal(got.room, "305"); assert.equal(got.payload.urgent, true);
  const patched = await j(s.base, `/api/hospitality/manage/requests/${sos.data.id}`, { method: "PATCH", headers: { "X-Hotel-Token": M }, body: { status: "in_progress", staff: "Budi" } });
  assert.equal(patched.status, 200);
  const upd = await next("updated");
  assert.equal(upd.status, "in_progress"); assert.equal(upd.staff, "Budi");

  // rotating the dashboard link ends the open stream at once
  const clientId = (await j(s.base, "/api/admin/hospitality/clients", { headers: A })).data.clients[0].id;
  assert.equal((await j(s.base, `/api/admin/hospitality/clients/${clientId}/rotate`, { method: "POST", headers: A, body: { which: "manage" } })).status, 200);
  for (;;) { const { done } = await reader.read(); if (done) break; }
  assert.equal((await fetch(`${s.base}/api/hospitality/manage/events`, { headers: { "X-Hotel-Token": M } })).status, 401);
});
