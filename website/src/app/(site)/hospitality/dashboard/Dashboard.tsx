"use client";
// ONCE+ hotel dashboard. The link from the owner carries ?t=<manage token>; it is kept in sessionStorage and removed
// from the address bar at once, then sent as X-Hotel-Token. Everything the TVs in the rooms show comes from here.
import { useCallback, useEffect, useRef, useState, type ReactNode } from "react";

type Field = { key: string; label: string; type?: "text" | "url" | "number" | "area" | "select" | "bool"; options?: string[] };
type Item = Record<string, string | number | boolean>;
type Config = {
  branding: { name: string; subtitle: string; accent: string; logo_url: string; wallpaper_url: string };
  greeting: string; greeting_empty: string; wifi: string;
  channel0: Item[]; vod: Item[]; promos: Item[]; info: Item[]; facilities: Item[]; menu: Item[]; help: Item[];
};
type Room = { room: string; guest_name: string; guest_title: string; checkout: string; last_seen_at: number | null };
type Req = { id: number; room: string; kind: "order" | "help"; status: string; staff: string; created_at: number; updated_at?: number;
  payload: { items?: { name: string; qty: number; price: number }[]; total?: number; title?: string; note?: string; urgent?: boolean } };
type Data = { client: { name: string; kind: string; plan: string }; config: Config; rooms: Room[]; requests: Req[] };

const KEY = "once-hotel-token";
const TABS = ["Ringkasan", "Kamar & tamu", "Channel 0", "Video", "Info & promo", "Fasilitas", "Menu", "Bantuan", "Branding"] as const;
type Tab = (typeof TABS)[number];
const rp = (n: number) => "Rp " + Math.round(n).toLocaleString("id-ID");
const STATUS: Record<string, string> = { new: "Baru", in_progress: "Dikerjakan", done: "Selesai", cancelled: "Batal" };
const ago = (t: number) => { const m = Math.round((Date.now() - t) / 60000); return m < 1 ? "baru saja" : m < 60 ? `${m} mnt lalu` : `${Math.round(m / 60)} jam lalu`; };

const LISTS: Record<string, { key: keyof Config; fields: Field[]; blank: Item; hint: string }> = {
  "Channel 0": { key: "channel0", hint: "Diputar berurutan di Channel 0 (tombol TV di remote). Video MP4/HLS, gambar, atau URL stream.",
    fields: [{ key: "title", label: "Judul" }, { key: "url", label: "URL", type: "url" }, { key: "kind", label: "Jenis", type: "select", options: ["video", "image", "stream"] }, { key: "seconds", label: "Durasi gambar (detik)", type: "number" }],
    blank: { title: "", url: "", kind: "video", seconds: 10 } },
  Video: { key: "vod", hint: "Video on demand untuk tamu.", fields: [{ key: "title", label: "Judul" }, { key: "url", label: "URL video", type: "url" }, { key: "poster", label: "Poster", type: "url" }, { key: "category", label: "Kategori" }], blank: { title: "", url: "", poster: "", category: "Film" } },
  "Info & promo": { key: "promos", hint: "Promo tampil besar di layar Info & Promo dan bergantian di beranda.", fields: [{ key: "title", label: "Judul" }, { key: "body", label: "Isi", type: "area" }, { key: "image", label: "Gambar", type: "url" }], blank: { title: "", body: "", image: "" } },
  Fasilitas: { key: "facilities", hint: "Kolam, gym, spa, restoran, antar jemput…", fields: [{ key: "title", label: "Nama" }, { key: "hours", label: "Jam" }, { key: "body", label: "Keterangan", type: "area" }, { key: "status", label: "Status", type: "select", options: ["open", "closed", "booking"] }, { key: "image", label: "Gambar", type: "url" }], blank: { title: "", hours: "", body: "", status: "open", image: "" } },
  Menu: { key: "menu", hint: "Harga di pesanan selalu diambil dari sini.", fields: [{ key: "category", label: "Kategori" }, { key: "name", label: "Nama" }, { key: "desc", label: "Keterangan" }, { key: "price", label: "Harga (Rp)", type: "number" }, { key: "image", label: "Foto", type: "url" }, { key: "available", label: "Tersedia", type: "bool" }], blank: { category: "Makanan", name: "", desc: "", price: 0, image: "", available: true } },
  Bantuan: { key: "help", hint: "Tombol di layar Bantuan. Tombol darurat selalu ada.", fields: [{ key: "id", label: "Kode" }, { key: "title", label: "Judul" }, { key: "desc", label: "Keterangan" }], blank: { id: "", title: "", desc: "" } },
};

// ---- staff alerts -------------------------------------------------------------------------------------------------
// One streamed fetch (X-Hotel-Token can't ride on EventSource) to /api/hospitality/manage/events. "new" rings and
// notifies at once; an emergency keeps ringing until someone takes it. Browsers only allow sound/notifications after a
// click, so staff press "Aktifkan suara" once per device (remembered).
const SOUND_KEY = "once-hotel-sound";
let audio: AudioContext | null = null;
function beep(urgent: boolean) {
  try {
    audio = audio || new AudioContext();
    if (audio.state === "suspended") void audio.resume();
    const notes = urgent ? [880, 660, 880, 660] : [660, 990];
    notes.forEach((f, i) => {
      const o = audio!.createOscillator(), g = audio!.createGain(), t = audio!.currentTime + i * 0.22;
      o.type = urgent ? "square" : "sine"; o.frequency.value = f;
      g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(urgent ? 0.25 : 0.18, t + 0.02); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.2);
      o.connect(g).connect(audio!.destination); o.start(t); o.stop(t + 0.21);
    });
  } catch { /* no audio on this browser */ }
}
/** Browsers keep audio suspended until a user gesture: resume it on the first click/key after a reload. */
function unlockAudioOnGesture() {
  const go = () => { try { audio = audio || new AudioContext(); void audio.resume(); } catch { /* no audio */ } };
  window.addEventListener("pointerdown", go, { once: true });
  window.addEventListener("keydown", go, { once: true });
}
/** Merge two request lists by id, keeping the newer copy of each (a slow snapshot never undoes a live event). */
function mergeReqs(a: Req[], b: Req[]): Req[] {
  const m = new Map<number, Req>();
  for (const r of [...a, ...b]) { const o = m.get(r.id); if (!o || (r.updated_at || 0) >= (o.updated_at || 0)) m.set(r.id, r); }
  return [...m.values()].sort((x, y) => y.created_at - x.created_at).slice(0, 100);
}
const describe = (r: Req) => r.kind === "order"
  ? `Pesanan kamar ${r.room}: ${(r.payload.items || []).map((i) => `${i.name} ×${i.qty}`).join(", ")}`
  : `${r.payload.urgent ? "DARURAT" : "Bantuan"} kamar ${r.room}: ${r.payload.title || ""}`;

function useStaffAlerts(token: string | null, onNew: (r: Req) => void, onUpdated: (r: Req) => void, onResync: () => void) {
  const [live, setLive] = useState(false);
  const cb = useRef({ onNew, onUpdated, onResync });
  cb.current = { onNew, onUpdated, onResync };
  useEffect(() => {
    if (!token) return;
    let stop = false, ctrl: AbortController | null = null, first = true, wait = 2000;
    (async () => {
      while (!stop) {
        try {
          ctrl = new AbortController();
          const res = await fetch("/api/hospitality/manage/events", { headers: { "X-Hotel-Token": token }, cache: "no-store", signal: ctrl.signal });
          if (!res.ok || !res.body) throw new Error(`HTTP ${res.status}`);
          const reader = res.body.getReader(), dec = new TextDecoder();
          let buf = "";
          for (;;) {
            const { value, done } = await reader.read();
            if (done) break;
            buf += dec.decode(value, { stream: true });
            let end;
            while ((end = buf.indexOf("\n\n")) >= 0) {
              const block = buf.slice(0, end); buf = buf.slice(end + 2);
              const ev = /^event: (.+)$/m.exec(block)?.[1], data = /^data: (.+)$/m.exec(block)?.[1];
              if (ev === "hello") { setLive(true); wait = 2000; if (!first) cb.current.onResync(); first = false; }
              else if ((ev === "new" || ev === "updated") && data) {
                const r = JSON.parse(data) as Req;
                if (ev === "new") cb.current.onNew(r); else cb.current.onUpdated(r);
              }
            }
          }
        } catch { /* offline or aborted: retry */ }
        setLive(false);
        if (stop) break;
        await new Promise((ok) => setTimeout(ok, wait));
        wait = Math.min(wait * 2, 30_000);
      }
    })();
    return () => { stop = true; ctrl?.abort(); };
  }, [token]);
  return live;
}

function useToken() {
  const [t, setT] = useState<string | null>(null);
  useEffect(() => {
    const u = new URL(window.location.href);
    const q = u.searchParams.get("t");
    if (q) { sessionStorage.setItem(KEY, q); u.searchParams.delete("t"); window.history.replaceState(null, "", u.pathname + u.search); }
    setT(sessionStorage.getItem(KEY) || "");
  }, []);
  return t;
}

export default function Dashboard() {
  const token = useToken();
  const [data, setData] = useState<Data | null>(null);
  const [cfg, setCfg] = useState<Config | null>(null);
  const [dirty, setDirty] = useState(false);
  const [tab, setTab] = useState<Tab>("Ringkasan");
  const [err, setErr] = useState("");
  const [saving, setSaving] = useState(false);
  const early = useRef<Req[]>([]); // live events that arrive before the first snapshot

  const api = useCallback(async <T,>(path: string, init: RequestInit = {}): Promise<T> => {
    const res = await fetch(path, { cache: "no-store", ...init, headers: { "Content-Type": "application/json", "X-Hotel-Token": token || "", ...(init.headers || {}) } });
    const d = await res.json().catch(() => ({}));
    if (!res.ok) throw Object.assign(new Error(d.error || `HTTP ${res.status}`), { status: res.status });
    return d as T;
  }, [token]);

  const load = useCallback(async () => {
    try {
      const d = await api<Data>("/api/hospitality/manage");
      setData((old) => ({ ...d, requests: mergeReqs(d.requests, [...(old?.requests || []), ...early.current]) }));
      early.current = [];
      setErr(""); setCfg((c) => (c && dirty ? c : d.config));
    }
    catch (e) { setErr((e as Error).message); }
  }, [api, dirty]);

  useEffect(() => { if (token) load(); }, [token, load]);
  const refreshRequests = useCallback(async () => {
    try { const r = await api<{ requests: Req[] }>("/api/hospitality/manage/requests"); setData((d) => (d ? { ...d, requests: mergeReqs(r.requests, d.requests) } : d)); } catch { /* next time */ }
  }, [api]);

  // live alerts; a slow poll stays as a safety net
  const [sound, setSound] = useState(false);
  const [fresh, setFresh] = useState<number[]>([]); // ids that arrived while this page was open, highlighted until handled
  useEffect(() => {
    const on = localStorage.getItem(SOUND_KEY) === "1";
    setSound(on);
    if (on) unlockAudioOnGesture();
  }, []);
  const soundRef = useRef(sound);
  soundRef.current = sound;
  const live = useStaffAlerts(token,
    (r) => {
      setData((d) => { if (!d) { early.current.push(r); return d; } return { ...d, requests: mergeReqs(d.requests, [r]) }; });
      setFresh((f) => [...f, r.id]);
      if (soundRef.current) beep(!!r.payload.urgent);
      if (soundRef.current && "Notification" in window && Notification.permission === "granted" && document.hidden)
        try { new Notification(r.payload.urgent ? "🚨 DARURAT" : "ONCE+ · permintaan baru", { body: describe(r), tag: `req-${r.id}`, requireInteraction: !!r.payload.urgent }); }
        catch { /* e.g. Android Chrome: sound + title still alert */ }
    },
    (r) => setData((d) => { if (!d) { early.current.push(r); return d; } return { ...d, requests: mergeReqs(d.requests, [r]) }; }),
    refreshRequests);
  useEffect(() => {
    if (!token) return;
    const id = setInterval(refreshRequests, live ? 120_000 : 15_000);
    return () => clearInterval(id);
  }, [token, live, refreshRequests]);
  // an emergency nobody has taken keeps ringing every 4 s
  const unanswered = (data?.requests || []).filter((r) => r.payload.urgent && r.status === "new").length;
  useEffect(() => {
    if (!unanswered || !sound) return;
    const id = setInterval(() => beep(true), 4000);
    return () => clearInterval(id);
  }, [unanswered, sound]);
  // tab title shows waiting requests, so a background tab still catches the eye
  const waiting = (data?.requests || []).filter((r) => r.status === "new").length;
  useEffect(() => {
    const base = "ONCE+ Dashboard Hotel";
    document.title = waiting ? `(${waiting}) ${unanswered ? "🚨 " : ""}${base}` : base;
  }, [waiting, unanswered]);
  async function enableSound() {
    beep(false);
    if ("Notification" in window && Notification.permission === "default") { try { await Notification.requestPermission(); } catch { /* ignored */ } }
    localStorage.setItem(SOUND_KEY, "1"); setSound(true);
  }
  function muteSound() { localStorage.setItem(SOUND_KEY, "0"); setSound(false); }

  if (token === null) return null;
  if (!token || (err && !data)) return (
    <Shell name="ONCE+"><section className="card admin-login"><h2>Link dashboard tidak valid</h2><p className="dl-sub">{err || "Buka link dashboard yang diberikan pengelola ONCE+."}</p></section></Shell>
  );
  if (!data || !cfg) return <Shell name="ONCE+"><p className="dl-sub">Memuat…</p></Shell>;

  const edit = (next: Config) => { setCfg(next); setDirty(true); };
  async function save() {
    setSaving(true);
    try { const r = await api<{ config: Config }>("/api/hospitality/manage/config", { method: "PUT", body: JSON.stringify({ config: cfg }) }); setCfg(r.config); setDirty(false); }
    catch (e) { window.alert("Gagal menyimpan: " + (e as Error).message); }
    setSaving(false);
  }
  async function setReq(r: Req, status: string) {
    const staff = status === "in_progress" && !r.staff ? window.prompt("Nama staf yang menangani?", "") || "" : r.staff;
    try { await api(`/api/hospitality/manage/requests/${r.id}`, { method: "PATCH", body: JSON.stringify({ status, staff }) }); setFresh((f) => f.filter((x) => x !== r.id)); refreshRequests(); }
    catch (e) { window.alert("Gagal: " + (e as Error).message); }
  }

  const open = data.requests.filter((r) => r.status === "new" || r.status === "in_progress");
  const online = data.rooms.filter((r) => r.last_seen_at && Date.now() - r.last_seen_at < 15 * 60_000).length;
  const occupied = data.rooms.filter((r) => r.guest_name).length;
  const list = LISTS[tab];

  return (
    <Shell name={cfg.branding.name || data.client.name} accent={cfg.branding.accent}
      right={dirty ? <button className="btn primary small" type="button" disabled={saving} onClick={save}>{saving ? "Menyimpan…" : "Simpan & kirim ke TV"}</button> : <span className="pill"><span className="dot" />Tersimpan</span>}>
      <div className="admin-head"><div><h1>{cfg.branding.name || data.client.name}</h1><p className="dl-sub">{data.rooms.length} TV · {online} online · paket {data.client.plan}</p></div></div>
      <div className="tabs admin-tabs" role="tablist">
        {TABS.map((t) => <button key={t} role="tab" type="button" aria-selected={tab === t} className={tab === t ? "on" : ""} onClick={() => setTab(t)}>{t}{t === "Ringkasan" && open.length ? ` (${open.length})` : ""}</button>)}
      </div>

      {tab === "Ringkasan" && (<>
        <div className="kpi-grid">
          <div className="kpi-card"><small>Kamar terisi</small><b>{occupied} / {data.rooms.length}</b></div>
          <div className="kpi-card"><small>Permintaan terbuka</small><b>{open.length}</b><span className="dl-sub">{open.filter((r) => r.payload.urgent).length} darurat</span></div>
          <div className="kpi-card"><small>Pesanan hari ini</small><b>{rp(data.requests.filter((r) => r.kind === "order" && r.status !== "cancelled" && Date.now() - r.created_at < 864e5).reduce((s, r) => s + (r.payload.total || 0), 0))}</b></div>
          <div className="kpi-card"><small>Channel 0</small><b>{cfg.channel0.length ? "Tayang" : "Kosong"}</b><span className="dl-sub">{cfg.channel0.length} item</span></div>
        </div>
        <section className="card" style={{ marginTop: 20 }}>
          <div style={{ display: "flex", alignItems: "center", gap: 12, flexWrap: "wrap" }}>
            <h3 style={{ margin: 0, flex: 1 }}>Pesanan & bantuan</h3>
            <span className="pill" title={live ? "Permintaan baru muncul seketika" : "Menyambung ulang; daftar tetap diperbarui tiap 15 detik"}>
              <span className="dot" style={{ background: live ? "#34c759" : "#ff9f0a" }} />{live ? "Langsung" : "Menyambung…"}
            </span>
            {sound
              ? <button className="nav-pill" type="button" onClick={muteSound}>🔔 Suara aktif</button>
              : <button className="btn primary small" type="button" onClick={enableSound}>🔕 Aktifkan suara & notifikasi</button>}
          </div>
          {!data.requests.length && <p className="dl-sub">Belum ada permintaan.</p>}
          {data.requests.map((r) => (
            <div key={r.id} className="bar-row" style={{ display: "flex", gap: 14, alignItems: "center", padding: "10px 8px", borderTop: "1px solid rgba(255,255,255,.06)", borderRadius: 10,
              opacity: r.status === "done" || r.status === "cancelled" ? 0.5 : 1,
              background: r.payload.urgent && r.status === "new" ? "rgba(255,69,58,.18)" : fresh.includes(r.id) && r.status === "new" ? "rgba(255,159,10,.12)" : undefined,
              outline: r.payload.urgent && r.status === "new" ? "1px solid rgba(255,69,58,.6)" : undefined }}>
              <b style={{ color: cfg.branding.accent, minWidth: 56 }}>{r.room}</b>
              <div style={{ flex: 1 }}>
                <div>{r.payload.urgent ? "🚨 " : ""}{r.kind === "order" ? `Pesanan: ${(r.payload.items || []).map((i) => `${i.name} ×${i.qty}`).join(", ")} · ${rp(r.payload.total || 0)}` : `Bantuan: ${r.payload.title}`}</div>
                <span className="dl-sub">{ago(r.created_at)}{r.payload.note ? ` · “${r.payload.note}”` : ""}{r.staff ? ` · ${r.staff}` : ""}</span>
              </div>
              <span className="pill">{STATUS[r.status] || r.status}</span>
              {r.status === "new" && <button className="nav-pill" type="button" onClick={() => setReq(r, "in_progress")}>Kerjakan</button>}
              {(r.status === "new" || r.status === "in_progress") && <button className="nav-pill" type="button" onClick={() => setReq(r, "done")}>Selesai</button>}
              {r.status === "new" && <button className="nav-pill" type="button" onClick={() => setReq(r, "cancelled")}>Batal</button>}
            </div>
          ))}
        </section>
      </>)}

      {tab === "Kamar & tamu" && <Rooms rooms={data.rooms} api={api} reload={load} />}

      {list && (
        <section className="card" style={{ marginTop: 20 }}>
          <p className="dl-sub">{list.hint}</p>
          <ListEditor fields={list.fields} items={cfg[list.key] as Item[]} blank={list.blank} onChange={(items) => edit({ ...cfg, [list.key]: items })} />
        </section>
      )}

      {tab === "Branding" && (
        <section className="card" style={{ marginTop: 20 }}>
          {([["name", "Nama hotel"], ["subtitle", "Subjudul (kota, bintang)"], ["logo_url", "URL logo"], ["wallpaper_url", "URL wallpaper"]] as const).map(([k, l]) => (
            <div className="field" key={k}><label>{l}</label><input className="input" value={cfg.branding[k]} onChange={(e) => edit({ ...cfg, branding: { ...cfg.branding, [k]: e.target.value } })} /></div>
          ))}
          <div className="field"><label>Warna aksen</label><input className="input" type="color" value={cfg.branding.accent} onChange={(e) => edit({ ...cfg, branding: { ...cfg.branding, accent: e.target.value.toUpperCase() } })} /></div>
          <div className="field"><label>Sapaan (pakai {"{title}"} dan {"{name}"})</label><input className="input" value={cfg.greeting} onChange={(e) => edit({ ...cfg, greeting: e.target.value })} /></div>
          <div className="field"><label>Sapaan saat kamar kosong</label><input className="input" value={cfg.greeting_empty} onChange={(e) => edit({ ...cfg, greeting_empty: e.target.value })} /></div>
          <div className="field"><label>Wi-Fi (nama / sandi)</label><input className="input" value={cfg.wifi} onChange={(e) => edit({ ...cfg, wifi: e.target.value })} /></div>
          <p className="dl-sub">Pratinjau: <b>{cfg.greeting.replace("{title}", "Bapak").replace("{name}", "Andi Pratama")}</b></p>
        </section>
      )}
    </Shell>
  );
}

function Shell({ name, accent, right, children }: { name: string; accent?: string; right?: ReactNode; children: ReactNode }) {
  return (
    <>
      <div className="aurora" aria-hidden="true"><span></span><span></span><span></span></div>
      <header className="nav">
        <span className="brand"><span style={{ width: 28, height: 28, borderRadius: 99, background: accent || "#FF8A5C", display: "inline-block" }} /><span>{name} · ONCE+</span></span>
        <div className="nav-right">{right}</div>
      </header>
      <main className="admin-wrap">{children}</main>
    </>
  );
}

function ListEditor({ fields, items, blank, onChange }: { fields: Field[]; items: Item[]; blank: Item; onChange: (items: Item[]) => void }) {
  const set = (i: number, k: string, v: string | number | boolean) => onChange(items.map((it, j) => (j === i ? { ...it, [k]: v } : it)));
  const move = (i: number, d: number) => { const n = [...items]; const [x] = n.splice(i, 1); n.splice(Math.max(0, Math.min(n.length, i + d)), 0, x); onChange(n); };
  return (
    <div>
      {items.map((it, i) => (
        <div key={i} style={{ display: "grid", gridTemplateColumns: `repeat(${Math.min(fields.length, 3)}, 1fr) auto`, gap: 10, padding: "12px 0", borderTop: "1px solid rgba(255,255,255,.06)" }}>
          {fields.map((f) => (
            <div className="field" key={f.key} style={{ margin: 0, gridColumn: f.type === "area" ? "1 / -2" : undefined }}>
              <label>{f.label}</label>
              {f.type === "select" ? <select className="input" value={String(it[f.key] ?? "")} onChange={(e) => set(i, f.key, e.target.value)}>{f.options!.map((o) => <option key={o}>{o}</option>)}</select>
                : f.type === "bool" ? <input type="checkbox" checked={it[f.key] !== false} onChange={(e) => set(i, f.key, e.target.checked)} />
                : f.type === "area" ? <textarea className="input" rows={3} value={String(it[f.key] ?? "")} onChange={(e) => set(i, f.key, e.target.value)} />
                : <input className="input" type={f.type === "number" ? "number" : f.type === "url" ? "url" : "text"} value={String(it[f.key] ?? "")} onChange={(e) => set(i, f.key, f.type === "number" ? Number(e.target.value) : e.target.value)} />}
            </div>
          ))}
          <div style={{ display: "flex", gap: 6, alignItems: "end" }}>
            <button className="nav-pill" type="button" onClick={() => move(i, -1)} aria-label="Naik">↑</button>
            <button className="nav-pill" type="button" onClick={() => move(i, 1)} aria-label="Turun">↓</button>
            <button className="btn danger small" type="button" onClick={() => onChange(items.filter((_, j) => j !== i))}>Hapus</button>
          </div>
        </div>
      ))}
      <button className="btn small" type="button" style={{ marginTop: 12 }} onClick={() => onChange([...items, { ...blank }])}>+ Tambah</button>
    </div>
  );
}

function Rooms({ rooms, api, reload }: { rooms: Room[]; api: <T>(p: string, i?: RequestInit) => Promise<T>; reload: () => void }) {
  const [form, setForm] = useState({ room: "", guest_title: "Bapak", guest_name: "", checkout: "" });
  async function save(r: typeof form) {
    try { await api(`/api/hospitality/manage/rooms/${encodeURIComponent(r.room)}`, { method: "PUT", body: JSON.stringify(r) }); setForm({ room: "", guest_title: "Bapak", guest_name: "", checkout: "" }); reload(); }
    catch (e) { window.alert("Gagal: " + (e as Error).message); }
  }
  return (
    <section className="card" style={{ marginTop: 20 }}>
      <p className="dl-sub">Nama tamu muncul sebagai sapaan pribadi di TV kamar. Kosongkan nama saat check-out.</p>
      <form onSubmit={(e) => { e.preventDefault(); save(form); }} style={{ display: "flex", gap: 10, flexWrap: "wrap", margin: "12px 0" }}>
        <input className="input" style={{ width: 100 }} placeholder="Kamar" value={form.room} onChange={(e) => setForm({ ...form, room: e.target.value })} required pattern="[A-Za-z0-9-]{1,12}" />
        <select className="input" style={{ width: 110 }} value={form.guest_title} onChange={(e) => setForm({ ...form, guest_title: e.target.value })}>{["Bapak", "Ibu", "Mr.", "Mrs.", "Ms.", ""].map((t) => <option key={t} value={t}>{t || "(tanpa)"}</option>)}</select>
        <input className="input" style={{ flex: 1, minWidth: 180 }} placeholder="Nama tamu" value={form.guest_name} onChange={(e) => setForm({ ...form, guest_name: e.target.value })} />
        <input className="input" style={{ width: 200 }} placeholder="Check-out (mis. Jumat 12.00)" value={form.checkout} onChange={(e) => setForm({ ...form, checkout: e.target.value })} />
        <button className="btn primary small" type="submit">Simpan</button>
      </form>
      <div className="table-wrap"><table style={{ width: "100%" }}>
        <thead><tr><th align="left">Kamar</th><th align="left">Tamu</th><th align="left">Check-out</th><th align="left">TV</th><th /></tr></thead>
        <tbody>{rooms.map((r) => (
          <tr key={r.room}>
            <td><b>{r.room}</b></td><td>{r.guest_name ? `${r.guest_title} ${r.guest_name}` : <span className="dl-sub">kosong</span>}</td><td>{r.checkout}</td>
            <td>{r.last_seen_at && Date.now() - r.last_seen_at < 15 * 60_000 ? "● online" : <span className="dl-sub">offline</span>}</td>
            <td style={{ whiteSpace: "nowrap" }}>
              <button className="nav-pill" type="button" onClick={() => setForm({ room: r.room, guest_title: r.guest_title, guest_name: r.guest_name, checkout: r.checkout })}>Ubah</button>{" "}
              {r.guest_name && <button className="nav-pill" type="button" onClick={() => save({ room: r.room, guest_title: "", guest_name: "", checkout: "" })}>Check-out</button>}
            </td>
          </tr>))}</tbody>
      </table></div>
    </section>
  );
}
