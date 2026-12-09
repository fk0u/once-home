"use client";
// ONCE+ Command Center (owner): Enterprise hospitality clients. Uses the same admin session cookie as /admin.
// Tokens are shown once, right after they are created or rotated; the server keeps only their hash.
import { useCallback, useEffect, useState, type FormEvent, type ReactNode } from "react";

type Client = { id: string; name: string; kind: string; plan: string; status: string; rooms: number; tvs_online: number; open_requests: number; created_at: number };
type Issued = { name: string; manage_token?: string; tv_token?: string };

async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(path, { credentials: "include", ...init, headers: { "Content-Type": "application/json", ...(init.headers || {}) } });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw Object.assign(new Error(data.error || `HTTP ${res.status}`), { status: res.status });
  return data as T;
}

function Shell({ children }: { children: ReactNode }) {
  return (
    <>
      <div className="aurora" aria-hidden="true"><span></span><span></span><span></span></div>
      <header className="nav">
        <a className="brand" href="/admin"><img src="/assets/logo-mark.svg" alt="" width="28" height="28" /><span>ONCE+ Command Center</span></a>
        <div className="nav-right"><a className="nav-pill" href="/admin">← Admin</a></div>
      </header>
      <main className="admin-wrap">{children}</main>
    </>
  );
}

export default function Owner() {
  const [clients, setClients] = useState<Client[] | null>(null);
  const [err, setErr] = useState("");
  const [needLogin, setNeedLogin] = useState(false);
  const [issued, setIssued] = useState<Issued | null>(null);
  const [name, setName] = useState("");
  const [kind, setKind] = useState("hotel");

  const load = useCallback(async () => {
    try { setClients((await api<{ clients: Client[] }>("/api/admin/hospitality/clients")).clients); setErr(""); }
    catch (e) { if ((e as { status?: number }).status === 401) setNeedLogin(true); else setErr((e as Error).message); }
  }, []);
  useEffect(() => { load(); }, [load]);

  const origin = typeof window === "undefined" ? "" : window.location.origin;
  const dashLink = (t: string) => `${origin}/hospitality/dashboard?t=${encodeURIComponent(t)}`;

  async function create(e: FormEvent) {
    e.preventDefault();
    try {
      const r = await api<{ client: Client; manage_token: string; tv_token: string }>("/api/admin/hospitality/clients", { method: "POST", body: JSON.stringify({ name, kind }) });
      setIssued({ name: r.client.name, manage_token: r.manage_token, tv_token: r.tv_token }); setName(""); load();
    } catch (e2) { window.alert("Failed: " + (e2 as Error).message); }
  }
  async function rotate(c: Client, which: "manage" | "tv") {
    const what = which === "manage" ? "dashboard link (the old link stops working)" : "TV token (every TV of this property must be re-provisioned)";
    if (!window.confirm(`Rotate the ${what} for ${c.name}?`)) return;
    try { const r = await api<Issued>(`/api/admin/hospitality/clients/${c.id}/rotate`, { method: "POST", body: JSON.stringify({ which }) }); setIssued({ ...r, name: c.name }); }
    catch (e) { window.alert("Failed: " + (e as Error).message); }
  }
  async function setStatus(c: Client, status: string) {
    try { await api(`/api/admin/hospitality/clients/${c.id}`, { method: "PATCH", body: JSON.stringify({ status }) }); load(); }
    catch (e) { window.alert("Failed: " + (e as Error).message); }
  }

  if (needLogin) return <Shell><section className="card admin-login"><h2>Sign in first</h2><p className="dl-sub">The Command Center uses your ONCE admin session.</p><a className="btn primary small" href="/admin">Go to admin sign-in</a></section></Shell>;

  const total = (k: keyof Client) => (clients || []).reduce((s, c) => s + Number(c[k] || 0), 0);
  return (
    <Shell>
      <div className="admin-head"><div><h1>Klien Hospitality</h1><p className="dl-sub">Paket Enterprise · hotel & penginapan</p></div></div>
      {err && <p className="dl-sub admin-err">{err}</p>}
      <div className="kpi-grid">
        <div className="kpi-card"><small>Klien</small><b>{clients ? clients.length : "…"}</b></div>
        <div className="kpi-card"><small>TV terdaftar</small><b>{total("rooms")}</b></div>
        <div className="kpi-card"><small>TV online (15 mnt)</small><b>{total("tvs_online")}</b></div>
        <div className="kpi-card"><small>Permintaan terbuka</small><b>{total("open_requests")}</b></div>
      </div>

      {issued && (
        <section className="card" style={{ marginTop: 20, borderColor: "#FF8A5C" }}>
          <h3>Token baru untuk {issued.name}: salin sekarang, tidak akan ditampilkan lagi</h3>
          {issued.manage_token && (<div className="field"><label>Link dashboard hotel</label><input className="input" readOnly value={dashLink(issued.manage_token)} onFocus={(e) => e.currentTarget.select()} /></div>)}
          {issued.tv_token && (<div className="field"><label>Token TV (untuk provisioning tiap TV)</label><input className="input" readOnly value={issued.tv_token} onFocus={(e) => e.currentTarget.select()} />
            <p className="dl-sub">adb shell am broadcast -n tech.kousozo.once.hospitality/tv.clean.home.RoomConfig --es token {issued.tv_token.slice(0, 6)}… --es room 101</p></div>)}
          <button className="btn small" type="button" onClick={() => setIssued(null)}>Sudah disalin</button>
        </section>
      )}

      <section className="card" style={{ marginTop: 20 }}>
        <h3>Klien baru</h3>
        <form onSubmit={create} style={{ display: "flex", gap: 12, flexWrap: "wrap", marginTop: 12 }}>
          <input className="input" style={{ flex: 2, minWidth: 220 }} placeholder="Nama properti" value={name} onChange={(e) => setName(e.target.value)} required maxLength={80} />
          <select className="input" style={{ flex: 1, minWidth: 140 }} value={kind} onChange={(e) => setKind(e.target.value)}>
            <option value="hotel">Hotel</option><option value="guesthouse">Penginapan</option>
          </select>
          <button className="btn primary small" type="submit">+ Buat klien</button>
        </form>
      </section>

      <section className="card" style={{ marginTop: 20 }}>
        <h3>Semua klien</h3>
        <div className="table-wrap"><table style={{ width: "100%" }}>
          <thead><tr><th align="left">Properti</th><th align="left">Tipe</th><th>TV</th><th>Online</th><th>Terbuka</th><th align="left">Status</th><th align="left">Aksi</th></tr></thead>
          <tbody>
            {(clients || []).map((c) => (
              <tr key={c.id}>
                <td><b>{c.name}</b></td><td>{c.kind === "guesthouse" ? "Penginapan" : "Hotel"}</td>
                <td align="center">{c.rooms}</td><td align="center">{c.tvs_online}</td><td align="center">{c.open_requests}</td>
                <td><select className="input" value={c.status} onChange={(e) => setStatus(c, e.target.value)}><option value="active">Aktif</option><option value="trial">Trial</option><option value="disabled">Nonaktif</option></select></td>
                <td style={{ whiteSpace: "nowrap" }}>
                  <button className="nav-pill" type="button" onClick={() => rotate(c, "manage")}>Link dashboard baru</button>{" "}
                  <button className="nav-pill" type="button" onClick={() => rotate(c, "tv")}>Token TV baru</button>
                </td>
              </tr>
            ))}
            {clients && !clients.length && <tr><td colSpan={7} className="dl-sub">Belum ada klien.</td></tr>}
          </tbody>
        </table></div>
      </section>
    </Shell>
  );
}
