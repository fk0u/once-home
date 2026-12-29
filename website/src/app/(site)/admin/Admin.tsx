"use client";
// The admin console. Everything it shows comes from the control plane (server/, behind /api/admin/*, which checks the
// session cookie on every call), the public GitHub API (release download counts) or data/health/status.json (the
// health bot). A number with no source is shown as an empty state, never made up.
import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import Desk, { DeskBrand } from "@/components/desk/Desk";
import WatchPlayer from "@/components/WatchPlayer";
import Channel0 from "./Channel0";
import { assetKind, ASSETS, REPO } from "@/lib/site";
import { countryName, regionOf } from "@/lib/regions";

type Me = { username: string; expires_at: number };
type Count = { count: number; active_24h?: number };
type Overview = {
  total_installed: number; active_1h: number; active_24h: number; active_7d: number; active_30d: number; online_sse: number;
  by_platform: (Count & { platform: string })[]; by_role: (Count & { app_role: string })[];
  by_version: (Count & { app_version: string; version_code: number })[]; by_country: (Count & { country: string })[];
  top_models: (Count & { model: string; platform: string })[];
};
type Analytics = {
  days: number; usage_total_seconds: number; usage_sessions: number; avg_session_seconds: number;
  usage_by_day: { day: string; seconds: number; sessions: number }[];
  usage_by_platform: { platform: string; seconds: number; sessions: number }[];
  installs_by_day: { day: string; count: number }[]; last_seen_by_day: { day: string; count: number }[];
  by_country: { country: string; count: number; active_30d: number }[];
  by_os: { platform: string; os_version: string; count: number }[];
};
type Issue = { signature: string; latest_id: number; kind: string; count: number; devices: number; last_at: number; first_at: number; versions: string };
type ReportSummary = { last_24h: number; last_7d: number; open: number; crashes_7d: number; crashed_devices_7d: number; top_issues: Issue[]; by_day: { day: string; kind: string; count: number }[] };
type Stats = { downloads: { total: number; by_kind: { kind: string; downloads: number }[] } | null; reports: ReportSummary };
type Report = { id: number; device_id: string; kind: string; app_role: string; platform: string; app_version: string; version_code: number; device_model: string; os_version: string; message: string; signature: string; status: string; created_at: number; log?: string };
type Notification = { id: number; title: string; kind: string; target_platform?: string; target_role?: string; delivered_count?: number; opened_count?: number };
type Config = {
  update_policy: { force_modal?: boolean; min_version_code?: number; recommended_version?: string; modal_title?: string; modal_message?: string };
  channel_overrides: { announcement?: string; featured_notice?: string; blocked_hosts?: string[]; blocked_urls?: string[] };
  version_policy?: Record<string, { min: string; blocked: string[]; message: string }>;
  feature_flags?: Record<string, boolean>;
};
const VERSION_PLATFORMS = [["tv", "TV (ONCE Home)"], ["phone", "Phone & tablet"], ["desktop", "Desktop"], ["webos", "LG webOS"]] as const;
const VERSION_LIST = String.raw`\s*\d{1,5}(\.\d{1,5}){0,3}(\s*,\s*\d{1,5}(\.\d{1,5}){0,3})*\s*`;
const nl = (v: FormDataEntryValue | null) => String(v || "").split(/\r?\n/).map((x) => x.trim()).filter(Boolean);
const lines = (v: FormDataEntryValue | null) => String(v || "").split(/[\r\n,]+/).map((x) => x.trim()).filter(Boolean);
type AdminOverview = { overview: Overview; config: Config; recent_notifications: Notification[] };
type Device = { device_id: string; platform: string; app_role: string; device_model?: string; app_version: string; version_code: number; country?: string; os_version?: string; last_seen_at: number; first_seen_at?: number; heartbeats?: number; arch?: string; lang?: string; online_since?: number; open_reports?: number; activity?: Activity | null };
/** Only from devices whose viewer switched "Share what's on" on. kind is empty once it is no longer now. */
type Activity = { kind: string; title: string; ip: string; city: string; country: string; at: number };
const DOING: Record<string, string> = { recording: "Playing a recording", cast: "Showing something from a phone", app: "In ONCE", away: "ONCE not in front" };
const doing = (a?: Activity | null) => (!a ? "Not shared" : a.kind === "live" ? `Watching ${a.title || "Live TV"}` : DOING[a.kind] || "Not known now");
const place = (a: Activity) => [a.city, a.country].filter(Boolean).join(", ");
type Audit = { created_at: number; actor: string; action: string; details: string };
type GhRelease = { tag_name: string; published_at: string; draft: boolean; assets: { name: string; download_count: number }[] };
type Health = {
  api: { ok: boolean; ms: number; online_sse?: number; error?: string } | null;
  catalog: { channels?: number; countries?: number; updated_at?: string } | null;
  bot: { checked_at_utc: string; summary: Record<string, number>; servers: { id: string; name: string; kind: string; status: string; latency_ms: number; http_code: number; channels_found: number; note: string }[] } | null;
};

const TABS = ["Overview", "Issues & logs", "Downloads", "Usage", "Devices", "Countries", "Health", "Live", "Channel 0", "Push & config"] as const;
type Tab = (typeof TABS)[number];

async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(path, { credentials: "include", ...init, headers: { "Content-Type": "application/json", ...(init.headers || {}) } });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw Object.assign(new Error(data.error || `HTTP ${res.status}`), { status: res.status });
  return data as T;
}

const n = (v: unknown) => Number(v || 0).toLocaleString();
function dur(sec: number) {
  if (sec < 60) return `${sec} s`;
  const mins = Math.round(sec / 60), h = Math.floor(mins / 60), m = mins % 60;
  return h ? `${h.toLocaleString()} h ${m} m` : `${m} m`;
}

/** A destructive admin action: asks first, reports a failure instead of failing silently. */
async function act(question: string, run: () => Promise<unknown>, after: () => unknown) {
  if (!window.confirm(question)) return;
  try { await run(); await after(); } catch (e) { window.alert("Failed: " + (e as Error).message); }
}

// ------------------------------------------------------------------ small pieces
function Card({ title, sub, children }: { title: string; sub?: ReactNode; children: ReactNode }) {
  return (
    <div className="card">
      <h3>{title}</h3>
      {sub && <p className="dl-sub" style={{ margin: "4px 0 0" }}>{sub}</p>}
      <div style={{ marginTop: 14 }}>{children}</div>
    </div>
  );
}
const Empty = ({ children }: { children: ReactNode }) => <p className="dl-sub">{children}</p>;
function Kpi({ label, value, hint }: { label: string; value: ReactNode; hint?: string }) {
  return <div className="kpi-card"><small>{label}</small><b>{value}</b>{hint && <span className="dl-sub">{hint}</span>}</div>;
}
function Bars({ items, empty = "No data yet." }: { items: { label: string; value: number; display?: string }[]; empty?: string }) {
  if (!items.length) return <Empty>{empty}</Empty>;
  const max = Math.max(1, ...items.map((i) => i.value));
  return (
    <>
      {items.map((i) => (
        <div className="bar-row" key={i.label}>
          <div className="top"><span>{i.label}</span><b>{i.display ?? n(i.value)}</b></div>
          <div className="progress-track"><div className="progress-fill" style={{ width: `${Math.round((i.value / max) * 100)}%` }} /></div>
        </div>
      ))}
    </>
  );
}
/** One bar per day, oldest left; the days with no data are shown as gaps so the timeline stays honest. */
function DayChart({ rows, days, format = n }: { rows: { day: string; value: number }[]; days: number; format?: (v: number) => string }) {
  const byDay = new Map(rows.map((r) => [r.day, r.value]));
  const all = Array.from({ length: days }, (_, i) => new Date(Date.now() - (days - 1 - i) * 86_400_000).toISOString().slice(0, 10));
  const max = Math.max(1, ...rows.map((r) => r.value));
  if (!rows.length) return <Empty>No data in the last {days} days.</Empty>;
  return (
    <div>
      <div className="day-chart" role="img" aria-label="Daily values">
        {all.map((d) => {
          const v = byDay.get(d) || 0;
          return <div key={d} className="day-bar" title={`${d}: ${format(v)}`}><i style={{ height: `${(v / max) * 100}%` }} /></div>;
        })}
      </div>
      <div className="day-axis"><span>{all[0]}</span><span>{all[all.length - 1]}</span></div>
    </div>
  );
}

// ------------------------------------------------------------------ the console
export default function Admin({ title = "ONCE dashboard" }: { title?: string }) {
  const [me, setMe] = useState<Me | null>(null);
  const [checked, setChecked] = useState(false);
  const [tab, setTab] = useState<Tab>("Overview");
  const [ov, setOv] = useState<AdminOverview | null>(null);
  const [an, setAn] = useState<Analytics | null>(null);
  const [anErr, setAnErr] = useState("");
  const [stats, setStats] = useState<Stats | null>(null);
  const [err, setErr] = useState("");
  const [seen0, setSeen0] = useState(false); // Channel 0 stays mounted once opened, so a look at another tab keeps unsaved edits

  const load = useCallback(async () => {
    setErr("");
    try { setOv(await api<AdminOverview>("/api/admin/overview")); } catch (e) {
      if ((e as { status?: number }).status === 401) { setMe(null); return; }
      setErr((e as Error).message);
    }
    api<Stats>("/api/admin/stats").then(setStats).catch(() => setStats(null)); // older control plane: no downloads / issues summary
    try { setAn(await api<Analytics>("/api/admin/analytics?days=30")); setAnErr(""); } catch (e) {
      setAn(null);
      setAnErr((e as { status?: number }).status === 404 ? "This control plane is older than the analytics endpoint: update server/ to see usage." : (e as Error).message);
    }
  }, []);

  useEffect(() => {
    api<Me>("/api/admin/me").then(setMe).catch(() => {}).finally(() => setChecked(true));
  }, []);
  useEffect(() => { if (me) load(); }, [me, load]);

  if (!checked) return <Shell />;
  if (!me) return <Shell><Login onIn={setMe} /></Shell>;

  return (
    <Shell
      right={
        <>
          <button className="nav-pill" type="button" onClick={load}>↻ Refresh</button>
          <button className="btn danger small" type="button" onClick={async () => { await api("/api/admin/logout", { method: "POST" }).catch(() => {}); setMe(null); }}>Log out</button>
        </>
      }
    >
      <div className="admin-head">
        <div>
          <h1>{title}</h1>
          <p className="dl-sub">Signed in as {me.username} · session valid until {new Date(me.expires_at).toLocaleDateString()}</p>
        </div>
        {ov && <span className="pill"><span className="dot" />{n(ov.overview.online_sse)} online now</span>}
      </div>
      <div className="tabs admin-tabs" role="tablist">
        {TABS.map((t) => (
          <button key={t} role="tab" type="button" aria-selected={tab === t} className={tab === t ? "on" : ""} onClick={() => { setTab(t); if (t === "Channel 0") setSeen0(true); }}>{t}</button>
        ))}
      </div>
      {err && <p className="dl-sub admin-err">Could not load the fleet: {err}</p>}
      {tab === "Overview" && <OverviewTab ov={ov?.overview} an={an} anErr={anErr} stats={stats} openIssues={() => setTab("Issues & logs")} />}
      {tab === "Issues & logs" && <IssuesTab summary={stats?.reports} reload={load} />}
      {tab === "Downloads" && <DownloadsTab />}
      {tab === "Usage" && <UsageTab an={an} anErr={anErr} ov={ov?.overview} />}
      {tab === "Devices" && <DevicesTab ov={ov?.overview} an={an} />}
      {tab === "Countries" && <CountriesTab an={an} ov={ov?.overview} />}
      {tab === "Health" && <HealthTab />}
      {tab === "Live" && <div className="admin-live"><WatchPlayer heading="h2" /></div>}
      {seen0 && <div hidden={tab !== "Channel 0"}><Channel0 active={tab === "Channel 0"} /></div>}
      {tab === "Push & config" && ov && <PushTab ov={ov} reload={load} />}
    </Shell>
  );
}

function Shell({ children, right }: { children?: ReactNode; right?: ReactNode }) {
  return (
    <Desk brand={<DeskBrand name="ONCE Admin" />} right={<><a className="nav-pill" href="/admin/hospitality">ONCE+ Hospitality</a><a className="nav-pill wide-only" href="/">← Public site</a>{right}</>}>
      <main className="admin-wrap">{children}</main>
    </Desk>
  );
}

function Login({ onIn }: { onIn: (m: Me) => void }) {
  const [user, setUser] = useState("admin");
  const [pass, setPass] = useState("");
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);
  async function submit(e: FormEvent) {
    e.preventDefault();
    setErr(""); setBusy(true);
    try { onIn(await api<Me>("/api/admin/login", { method: "POST", body: JSON.stringify({ username: user, password: pass }) })); }
    catch (x) { setErr((x as Error).message); }
    finally { setBusy(false); }
  }
  return (
    <section className="card admin-login">
      <h2>Admin sign-in</h2>
      <p className="dl-sub" style={{ margin: "6px 0 18px" }}>Downloads, active devices, usage, countries, server health and push notifications.</p>
      <form onSubmit={submit}>
        <div className="field"><label htmlFor="adm-user">Username</label><input className="input" id="adm-user" autoComplete="username" value={user} onChange={(e) => setUser(e.target.value)} required /></div>
        <div className="field"><label htmlFor="adm-pass">Password</label><input className="input" id="adm-pass" type="password" autoComplete="current-password" value={pass} onChange={(e) => setPass(e.target.value)} required /></div>
        <button className="btn primary small" style={{ width: "100%" }} type="submit" disabled={busy}>{busy ? "Signing in…" : "Sign in"}</button>
        {err && <p className="dl-sub admin-err">{err}</p>}
      </form>
    </section>
  );
}

// ------------------------------------------------------------------ tabs
function OverviewTab({ ov, an, anErr, stats, openIssues }: { ov?: Overview; an: Analytics | null; anErr: string; stats: Stats | null; openIssues: () => void }) {
  if (!ov) return <Empty>Loading…</Empty>;
  return (
    <>
      <div className="kpi-grid">
        <Kpi label="Installed devices" value={n(ov.total_installed)} hint="every device that ever checked in" />
        <Kpi label="Active · 1 h" value={n(ov.active_1h)} />
        <Kpi label="Active · 24 h" value={n(ov.active_24h)} />
        <Kpi label="Active · 7 days" value={n(ov.active_7d)} />
        <Kpi label="Active · 30 days" value={n(ov.active_30d)} />
        <Kpi label="Online now" value={n(ov.online_sse)} hint="open push connections" />
        <Kpi label="Active time · 30 days" value={an ? dur(an.usage_total_seconds) : "—"} hint={an ? `${n(an.usage_sessions)} connections` : anErr || undefined} />
        <Kpi label="Average connection" value={an ? dur(an.avg_session_seconds) : "—"} />
        <Kpi label="All downloads" value={stats?.downloads ? n(stats.downloads.total) : "—"} hint="GitHub release files, all versions" />
        <Kpi label="Crashes · 7 days" value={stats ? n(stats.reports.crashes_7d) : "—"} hint={stats ? `${n(stats.reports.crashed_devices_7d)} devices` : undefined} />
      </div>
      {stats && stats.reports.open > 0 && (
        <p className="dl-sub"><button className="nav-pill" type="button" onClick={openIssues}>⚠ {n(stats.reports.open)} open reports from devices →</button></p>
      )}
      <div className="split-2">
        <Card title="Platforms"><Bars items={ov.by_platform.map((p) => ({ label: `${p.platform} · ${n(p.active_24h)} active 24 h`, value: p.count }))} /></Card>
        <Card title="Top countries" sub="The country set in the app, not looked up from an address.">
          <Bars items={ov.by_country.slice(0, 8).map((c) => ({ label: countryName(c.country), value: c.count }))} />
        </Card>
      </div>
    </>
  );
}

const CHECKSUMS = "Checksums (file verification)";
const isChecksum = (name: string) => /(\.sha256|^sha256sums|\.txt)$/i.test(name); // same rule as assetKind in server/src/app.mjs
const relTotal = (r: GhRelease) => r.assets.reduce((a, x) => a + x.download_count, 0);

function DownloadsTab() {
  const [rels, setRels] = useState<GhRelease[] | null>(null);
  const [err, setErr] = useState("");
  useEffect(() => {
    (async () => {
      const all: GhRelease[] = [];
      for (let page = 1; page <= 10; page++) { // every page, so the totals are complete
        const r = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=100&page=${page}`, { headers: { Accept: "application/vnd.github+json" } });
        if (!r.ok) throw new Error(r.status === 403 ? "GitHub rate limit reached; try again in an hour." : `GitHub HTTP ${r.status}`);
        const list: GhRelease[] = await r.json();
        all.push(...list);
        if (list.length < 100) break;
      }
      return all;
    })()
      .then((list) => setRels(list.filter((r) => !r.draft)))
      .catch((e: Error) => setErr(e.message));
  }, []);
  if (err) return <Empty>Could not read releases: {err}</Empty>;
  if (!rels) return <Empty>Loading release download counts from GitHub…</Empty>;
  if (!rels.length) return <Empty>No published releases yet.</Empty>;
  const total = rels.reduce((a, r) => a + relTotal(r), 0);
  const byKind = new Map<string, number>();
  for (const r of rels) for (const a of r.assets) {
    const k = assetKind(a.name);
    const label = isChecksum(a.name) ? CHECKSUMS : k ? ASSETS[k].role : "Other files";
    byKind.set(label, (byKind.get(label) || 0) + a.download_count);
  }
  const latest = rels[0];
  return (
    <>
      <div className="kpi-grid">
        <Kpi label="All downloads" value={n(total)} hint={`${rels.length} releases`} />
        <Kpi label={`Latest · ${latest.tag_name}`} value={n(relTotal(latest))} hint={latest.published_at.slice(0, 10)} />
      </div>
      <p className="dl-sub">GitHub&apos;s <code>download_count</code> per release file: every download counts, repeats and checksum files included, so the total is the one GitHub shows.</p>
      <div className="split-2">
        <Card title="By product (all releases)"><Bars items={[...byKind].sort((a, b) => Number(a[0] === CHECKSUMS) - Number(b[0] === CHECKSUMS) || b[1] - a[1]).map(([label, value]) => ({ label, value }))} /></Card>
        <Card title={`Files in ${latest.tag_name}`}>
          <Bars items={[...latest.assets].sort((a, b) => b.download_count - a.download_count).map((a) => ({ label: a.name, value: a.download_count }))} empty="This release has no files." />
        </Card>
      </div>
      <div className="split-2">
        <Card title="By release">
          <Bars items={rels.slice(0, 20).map((r) => ({ label: `${r.tag_name} · ${r.published_at.slice(0, 10)}`, value: relTotal(r) }))} />
        </Card>
      </div>
    </>
  );
}

function UsageTab({ an, anErr, ov }: { an: Analytics | null; anErr: string; ov?: Overview }) {
  if (!an) return <Empty>{anErr || "Loading…"}</Empty>;
  return (
    <>
      <div className="kpi-grid">
        <Kpi label="Active time · 30 days" value={dur(an.usage_total_seconds)} />
        <Kpi label="Push connections" value={n(an.usage_sessions)} />
        <Kpi label="Average connection" value={dur(an.avg_session_seconds)} />
        {ov && <Kpi label="Active · 7 days" value={n(ov.active_7d)} />}
      </div>
      <p className="dl-sub">Active time is how long apps keep their push connection open (an app holds it while running), summed per day on the server. A reconnect starts a new connection, so this measures connection length, not whole app runs. No per-device history is kept.</p>
      <div className="split-2">
        <Card title="Active time per day"><DayChart rows={an.usage_by_day.map((r) => ({ day: r.day, value: r.seconds }))} days={an.days} format={dur} /></Card>
        <Card title="New installs per day" sub="First check-in of a device."><DayChart rows={an.installs_by_day.map((r) => ({ day: r.day, value: r.count }))} days={an.days} /></Card>
      </div>
      <div className="split-2">
        <Card title="Active time by platform"><Bars items={an.usage_by_platform.map((p) => ({ label: `${p.platform} · ${n(p.sessions)} connections`, value: p.seconds, display: dur(p.seconds) }))} /></Card>
        <Card title="Devices by last check-in day" sub="Each device counted once, on the day it was last seen."><DayChart rows={an.last_seen_by_day.map((r) => ({ day: r.day, value: r.count }))} days={an.days} /></Card>
      </div>
    </>
  );
}

function DevicesTab({ ov, an }: { ov?: Overview; an: Analytics | null }) {
  const [q, setQ] = useState("");
  const [platform, setPlatform] = useState("");
  const [online, setOnline] = useState(false);
  const [picked, setPicked] = useState("");
  const [devices, setDevices] = useState<Device[] | null>(null);
  const [devErr, setDevErr] = useState("");
  const [total, setTotal] = useState(0);
  const [offset, setOffset] = useState(0);
  const PAGE = 100;
  useEffect(() => setOffset(0), [q, platform, online]);
  const loadDevices = useCallback(() => {
    let live = true; // a slower answer for an older search must not replace the current one
    api<{ devices: Device[]; total: number }>(`/api/admin/devices?q=${encodeURIComponent(q)}&platform=${encodeURIComponent(platform)}&online=${online ? 1 : 0}&limit=${PAGE}&offset=${offset}`)
      .then((d) => {
        if (!live) return;
        const t = Number(d.total || 0);
        // the last device on a later page was removed: step back to the last page that still has rows
        if (!d.devices?.length && offset > 0 && t > 0) { setOffset(Math.floor((t - 1) / PAGE) * PAGE); return; }
        setDevErr(""); setDevices(d.devices || []); setTotal(t);
      })
      .catch((e: Error) => { if (live) { setDevErr(e.message); setDevices([]); } });
    return () => { live = false; };
  }, [q, platform, online, offset]);
  useEffect(() => {
    let cancel = () => {};
    const t = setTimeout(() => { cancel = loadDevices(); }, 250);
    return () => { clearTimeout(t); cancel(); };
  }, [loadDevices]);
  if (!ov) return <Empty>Loading…</Empty>;
  return (
    <>
      <div className="split-2">
        <Card title="Platforms"><Bars items={ov.by_platform.map((p) => ({ label: p.platform, value: p.count }))} /></Card>
        <Card title="Apps"><Bars items={ov.by_role.map((r) => ({ label: r.app_role, value: r.count }))} /></Card>
      </div>
      <div className="split-2">
        <Card title="Device models"><Bars items={ov.top_models.map((m) => ({ label: `${m.model} · ${m.platform}`, value: m.count }))} /></Card>
        <Card title="OS versions"><Bars items={(an?.by_os || []).map((o) => ({ label: `${o.platform} ${o.os_version}`, value: o.count }))} empty={an ? "No data yet." : "Needs the analytics endpoint."} /></Card>
      </div>
      <div className="split-2">
        <Card title="App versions"><Bars items={ov.by_version.map((v) => ({ label: `v${v.app_version || "?"} (${v.version_code})`, value: v.count }))} /></Card>
      </div>
      <div className="card" style={{ marginTop: 20 }}>
        <h3>Devices</h3>
        <div className="toolbar" style={{ marginTop: 12 }}>
          <input className="input grow" type="search" placeholder="Search id, model, version, country" value={q} onChange={(e) => setQ(e.target.value)} />
          <select className="input" value={platform} onChange={(e) => setPlatform(e.target.value)}>
            <option value="">All platforms</option>
            {ov.by_platform.map((p) => <option key={p.platform} value={p.platform}>{p.platform}</option>)}
          </select>
          <button className="nav-pill" type="button" aria-pressed={online} onClick={() => setOnline(!online)}>{online ? "✓ " : ""}Online now</button>
        </div>
        <div className="table-wrap">
          <table className="data">
            <thead><tr><th>Anonymous id</th><th>Platform</th><th>App</th><th>Model</th><th>Version</th><th>Country</th><th>Now</th><th>Open reports</th><th>Last seen</th><th></th></tr></thead>
            <tbody>
              {devices === null ? <tr><td colSpan={10} className="dl-sub">Loading…</td></tr>
                : devErr ? <tr><td colSpan={10} className="dl-sub admin-err">Could not load devices: {devErr}</td></tr>
                : !devices.length ? <tr><td colSpan={10} className="dl-sub">No matching devices.</td></tr>
                : devices.map((d) => (
                  <tr key={d.device_id}>
                    <td><code>{d.device_id}</code></td><td>{d.platform}</td><td>{d.app_role}</td><td>{d.device_model || "—"}</td>
                    <td>{d.app_version} ({d.version_code})</td><td>{d.country || "—"}</td><td>{doing(d.activity)}</td><td>{n(d.open_reports)}</td>
                    <td title={new Date(d.last_seen_at).toLocaleString()}>{d.online_since ? <span className="pill"><span className="dot" />Online</span> : ago(d.last_seen_at)}</td>
                    <td><button className="nav-pill" type="button" onClick={() => setPicked(d.device_id)}>Details</button></td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
        {total > PAGE && (
          <div className="toolbar" style={{ marginTop: 12 }}>
            <button className="btn ghost small" type="button" disabled={offset === 0} onClick={() => setOffset(Math.max(0, offset - PAGE))}>‹ Previous</button>
            <span className="dl-sub">{n(offset + 1)}–{n(Math.min(offset + PAGE, total))} of {n(total)}</span>
            <button className="btn ghost small" type="button" disabled={offset + PAGE >= total} onClick={() => setOffset(offset + PAGE)}>Next ›</button>
          </div>
        )}
      </div>
      {picked && <DevicePanel key={picked} id={picked} close={() => setPicked("")} removed={() => { setPicked(""); loadDevices(); }} />}
    </>
  );
}

function CountriesTab({ an, ov }: { an: Analytics | null; ov?: Overview }) {
  const rows = an?.by_country || ov?.by_country.map((c) => ({ ...c, active_30d: 0 })) || [];
  const regions = new Map<string, number>();
  for (const r of rows) { const g = regionOf(r.country); regions.set(g, (regions.get(g) || 0) + r.count); }
  return (
    <>
      <p className="dl-sub">Countries are the region each app is set to (ISO code sent with its check-in), not geolocation; no IP address is stored.</p>
      <div className="split-2">
        <Card title="Regions"><Bars items={[...regions].sort((a, b) => b[1] - a[1]).map(([label, value]) => ({ label, value }))} /></Card>
        <Card title="Countries" sub={an ? undefined : "Top 15 only until the analytics endpoint is deployed."}>
          <Bars items={rows.map((c) => ({ label: `${countryName(c.country)} (${c.country})${an ? ` · ${n(c.active_30d)} active 30 d` : ""}`, value: c.count }))} />
        </Card>
      </div>
    </>
  );
}

const RAW_STATUS = `https://raw.githubusercontent.com/${REPO}/main/data/health/status.json`;
type ChannelRow = { id: string; name: string; national: boolean; state: "up" | "limited" | "down" | "unknown"; since: number; up: number; limited: number; down: number };
type ChannelReport = { checked_at: number; error: string; channels: ChannelRow[]; events: { id: number; name: string; national: number; was: string; now: string; at: number }[] };
const STATE: Record<string, [string, string]> = { up: ["online", "Live"], limited: ["degraded", "Indonesia only"], down: ["offline", "Down"], unknown: ["", "Not checked yet"] };

/** Every channel in the lists the apps use, with one state over all its sources. */
function ChannelMonitor() {
  const [r, setR] = useState<ChannelReport | null>(null);
  const [err, setErr] = useState("");
  const [q, setQ] = useState("");
  const [state, setState] = useState("");
  const [all, setAll] = useState(false);
  useEffect(() => {
    const load = () => api<ChannelReport>("/api/admin/channels").then((x) => { setR(x); setErr(""); }).catch((e: Error) => setErr(e.message));
    load(); const t = setInterval(load, 60_000); return () => clearInterval(t);
  }, []);
  const count = (s: string) => (r?.channels || []).filter((c) => c.state === s && (all || c.national)).length;
  const rows = (r?.channels || []).filter((c) => (all || c.national) && (!state || c.state === state) && c.name.toLowerCase().includes(q.trim().toLowerCase()));
  const old = !!r?.checked_at && Date.now() - r.checked_at > 2 * 3600_000;
  return (
    <div className="card" style={{ marginTop: 20 }}>
      <div className="admin-head">
        <h3>Channels</h3>
        <div className="toolbar">
          <input aria-label="Search channels" placeholder="Search channels" value={q} onChange={(e) => setQ(e.target.value)} />
          <select aria-label="State" value={state} onChange={(e) => setState(e.target.value)}>
            <option value="">Every state</option>{Object.entries(STATE).map(([k, v]) => <option key={k} value={k}>{v[1]}</option>)}
          </select>
          <select aria-label="Which channels" value={all ? "all" : "national"} onChange={(e) => setAll(e.target.value === "all")}>
            <option value="national">National</option><option value="all">All channels</option>
          </select>
        </div>
      </div>
      <p className="dl-sub">{r?.checked_at ? `Checked ${ago(r.checked_at)}, every half hour from abroad. “Indonesia only” means the source answers but refuses other countries, so it can’t be played from the check.` : "No check has been read yet."}</p>
      {old && <p className="dl-sub admin-err">The last check is old: the scheduled check may have stopped.</p>}
      {(err || r?.error) && <p className="dl-sub admin-err">{err || r?.error}</p>}
      <div className="kpi-grid">
        <Kpi label="Live" value={n(count("up"))} /><Kpi label="Indonesia only" value={n(count("limited"))} />
        <Kpi label="Down" value={n(count("down"))} /><Kpi label="Not checked yet" value={n(count("unknown"))} />
      </div>
      {!rows.length ? <Empty>{r ? "No channel matches." : "Loading…"}</Empty> : (
        <div className="table-wrap" style={{ maxHeight: 520, overflow: "auto" }}>
          <table className="data">
            <thead><tr><th>Channel</th><th>State</th><th>Since</th><th>Sources: live · Indonesia only · down</th></tr></thead>
            <tbody>{rows.slice(0, 400).map((c) => (
              <tr key={c.id}><td>{c.name}</td><td><span className={`status-dot ${STATE[c.state][0]}`} />{STATE[c.state][1]}</td><td>{ago(c.since)}</td><td>{c.up} · {c.limited} · {c.down}</td></tr>
            ))}</tbody>
          </table>
        </div>
      )}
      {rows.length > 400 && <p className="dl-sub">Showing 400 of {n(rows.length)}. Search to narrow it down.</p>}
      <h3 style={{ marginTop: 20 }}>What changed</h3>
      {!r?.events.length ? <Empty>No changes yet.</Empty> : r.events.filter((e) => all || e.national).slice(0, 20).map((e) => (
        <p key={e.id} className="dl-sub"><span className={`status-dot ${STATE[e.now]?.[0] || ""}`} />{e.name}: {STATE[e.was]?.[1] || e.was} → {STATE[e.now]?.[1] || e.now} · {ago(e.at)}</p>
      ))}
    </div>
  );
}

function HealthTab() {
  const [h, setH] = useState<Health>({ api: null, catalog: null, bot: null });
  const [loading, setLoading] = useState(true);
  const check = useCallback(async () => {
    setLoading(true);
    const t0 = performance.now();
    const apiRes = await fetch("/api/health", { cache: "no-store" })
      .then(async (r) => ({ ok: r.ok, ms: Math.round(performance.now() - t0), ...(await r.json().catch(() => ({}))) }))
      .catch((e: Error) => ({ ok: false, ms: Math.round(performance.now() - t0), error: e.message }));
    const catalog = await fetch("/api/public/catalog").then((r) => (r.ok ? r.json() : null)).catch(() => null);
    const bot = await fetch(RAW_STATUS, { cache: "no-store" }).then((r) => (r.ok ? r.json() : null)).catch(() => null);
    setH({ api: apiRes, catalog, bot });
    setLoading(false);
  }, []);
  useEffect(() => { check(); }, [check]);
  const s = h.bot?.summary;
  return (
    <>
      <div className="toolbar"><button className="btn ghost small" type="button" onClick={check} disabled={loading}>{loading ? "Checking…" : "Check again"}</button></div>
      <div className="kpi-grid">
        <Kpi label="Control plane" value={h.api ? (h.api.ok ? "Up" : "Down") : "…"} hint={h.api ? `${h.api.ms} ms${h.api.error ? " · " + h.api.error : ""}` : undefined} />
        <Kpi label="Push connections" value={h.api?.online_sse !== undefined ? n(h.api.online_sse) : "—"} />
        <Kpi label="Channel catalogue" value={h.catalog?.channels ? n(h.catalog.channels) : "—"} hint={h.catalog?.countries ? `${n(h.catalog.countries)} countries` : "not reachable"} />
        <Kpi label="Stream servers online" value={s ? `${s.servers_online}/${s.servers_total}` : "—"} hint={h.bot ? `checked ${h.bot.checked_at_utc}` : undefined} />
        <Kpi label="Channels live (probed)" value={s ? `${s.channels_live}/${s.channels_probed}` : "—"} hint={s ? `avg ${s.avg_live_latency_ms} ms` : undefined} />
      </div>
      <ChannelMonitor />
      <div className="card" style={{ marginTop: 20 }}>
        <h3>Stream servers</h3>
        <p className="dl-sub" style={{ margin: "4px 0 12px" }}>From the scheduled health check (<code>data/health/status.json</code>).</p>
        {!h.bot ? <Empty>{loading ? "Loading…" : "The health report is not reachable."}</Empty> : (
          <div className="table-wrap">
            <table className="data">
              <thead><tr><th>Server</th><th>Kind</th><th>Status</th><th>HTTP</th><th>Latency</th><th>Channels</th><th>Note</th></tr></thead>
              <tbody>
                {h.bot.servers.map((x) => (
                  <tr key={x.id}>
                    <td>{x.name}</td><td>{x.kind}</td><td><span className={`status-dot ${x.status}`} />{x.status}</td>
                    <td>{x.http_code || "—"}</td><td>{x.latency_ms ? `${x.latency_ms} ms` : "—"}</td><td>{n(x.channels_found)}</td><td className="dl-sub">{x.note}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  );
}

function PushTab({ ov, reload }: { ov: AdminOverview; reload: () => Promise<void> }) {
  const [pushSt, setPushSt] = useState("");
  const [cfgSt, setCfgSt] = useState("");
  const [audit, setAudit] = useState<Audit[]>([]);
  useEffect(() => { api<{ logs: Audit[] }>("/api/admin/audit").then((a) => setAudit(a.logs || [])).catch(() => {}); }, [ov]);
  const pol = ov.config.update_policy || {};
  const ch = ov.config.channel_overrides || {};

  async function push(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = e.currentTarget;
    const f = new FormData(form);
    setPushSt("Sending…");
    try {
      const res = await api<{ notification: { id: number }; live_sse_delivered: number }>("/api/admin/notifications", {
        method: "POST",
        body: JSON.stringify({
          title: f.get("title"), body: f.get("body"), kind: f.get("kind"),
          target_platform: f.get("platform") || null, target_role: f.get("role") || null,
          action_url: f.get("url"), force_modal: f.get("modal") === "on",
        }),
      });
      setPushSt(`Sent (#${res.notification.id}, ${res.live_sse_delivered} delivered live).`);
      form.reset();
      await reload();
    } catch (x) { setPushSt("Error: " + (x as Error).message); }
  }
  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    setCfgSt("Saving…");
    try {
      await api("/api/admin/config", {
        method: "PUT",
        body: JSON.stringify({
          update_policy: {
            force_modal: f.get("force") === "on", min_version_code: Number(f.get("minvc") || 0),
            recommended_version: f.get("recver"), modal_title: f.get("mtitle"), modal_message: f.get("mbody"),
          },
          channel_overrides: {
            announcement: f.get("announce"),
            featured_notice: f.get("featured"),
            blocked_hosts: nl(f.get("blocked")),
            blocked_urls: nl(f.get("blockedurls")),
          },
        }),
      });
      setCfgSt("Saved and pushed to online apps.");
      await reload();
    } catch (x) { setCfgSt("Error: " + (x as Error).message); }
  }

  const [verSt, setVerSt] = useState("");
  const vp = ov.config.version_policy || {};
  const flags = ov.config.feature_flags || {};
  async function saveVersions(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    const nextFlags: Record<string, boolean> = {};
    for (const k of Object.keys(flags)) if (f.get("flag-del-" + k) !== "on") nextFlags[k] = f.get("flag-" + k) === "on";
    const added = String(f.get("newflag") || "").trim().toLowerCase();
    if (added) nextFlags[added] = true;
    setVerSt("Saving…");
    try {
      await api("/api/admin/config", {
        method: "PUT",
        body: JSON.stringify({
          version_policy: Object.fromEntries(VERSION_PLATFORMS.map(([p]) => [p, { min: f.get("min-" + p), blocked: lines(f.get("blk-" + p)), message: f.get("msg-" + p) }])),
          feature_flags: nextFlags,
        }),
      });
      setVerSt("Saved and pushed to online apps.");
      await reload();
    } catch (x) { setVerSt("Error: " + (x as Error).message); }
  }

  return (
    <>
      <Card title="App versions & feature flags" sub="Apps below the minimum, or on a blocked version, show a “please update” screen. Versions look like 4.0.1; empty means no minimum. Served at /api/public/version-policy and in the config push; the apps start enforcing it from the release that adds support for it, so older builds ignore it.">
        <form onSubmit={saveVersions} key={JSON.stringify([vp, flags])}>
          <div className="table-wrap">
            <table className="data">
              <thead><tr><th>Platform</th><th>Minimum version</th><th>Blocked versions (comma-separated)</th><th>Message</th></tr></thead>
              <tbody>
                {VERSION_PLATFORMS.map(([p, label]) => (
                  <tr key={p}>
                    <td>{label}</td>
                    <td><input className="input" name={"min-" + p} aria-label={label + " minimum version"} placeholder="4.0.1" pattern="\d{1,5}(\.\d{1,5}){0,3}" defaultValue={vp[p]?.min || ""} /></td>
                    <td><input className="input" name={"blk-" + p} aria-label={label + " blocked versions"} placeholder="3.9.0, 3.9.1" pattern={VERSION_LIST} title="Numbers like 3.9.0, separated by commas" defaultValue={(vp[p]?.blocked || []).join(", ")} /></td>
                    <td><input className="input" name={"msg-" + p} aria-label={label + " update message"} maxLength={300} defaultValue={vp[p]?.message || ""} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <fieldset className="field">
            <legend>Feature flags</legend>
            {!Object.keys(flags).length && <p className="dl-sub">No flags yet.</p>}
            {Object.entries(flags).map(([k, v]) => (
              <div key={k}>
                <label className="check"><input type="checkbox" name={"flag-" + k} defaultChecked={v} /> <code>{k}</code></label>{" "}
                <label className="check"><input type="checkbox" name={"flag-del-" + k} aria-label={`Remove flag ${k}`} /> remove</label>
              </div>
            ))}
            <label htmlFor="f-newflag">Add a flag (on)</label>
            <input className="input" id="f-newflag" name="newflag" placeholder="new_feature" pattern="[a-z0-9_]{1,40}" />
          </fieldset>
          <button className="btn primary small" type="submit">Save</button> <span className="dl-sub" role="status">{verSt}</span>
        </form>
      </Card>
      <div className="split-2">
        <Card title="Send a push notification" sub="Delivered live to open apps and in the background on Android.">
          <form onSubmit={push}>
            <div className="field"><label htmlFor="f-title">Title</label><input className="input" id="f-title" name="title" required /></div>
            <div className="field"><label htmlFor="f-body">Message</label><textarea className="input" id="f-body" name="body" required /></div>
            <div className="split-2 tight">
              <div className="field"><label htmlFor="f-kind">Kind</label>
                <select className="input" id="f-kind" name="kind"><option value="info">Info</option><option value="update">Update</option><option value="warning">Warning</option><option value="urgent">Urgent</option></select>
              </div>
              <div className="field"><label htmlFor="f-platform">Platform</label>
                <select className="input" id="f-platform" name="platform">
                  <option value="">All platforms</option><option value="android_tv">Android TV</option><option value="android_phone">Android phone</option>
                  <option value="macos_intel">macOS Intel</option><option value="macos_arm64">macOS Apple Silicon</option><option value="windows">Windows</option><option value="linux">Linux</option>
                </select>
              </div>
            </div>
            <div className="split-2 tight">
              <div className="field"><label htmlFor="f-role">App</label>
                <select className="input" id="f-role" name="role"><option value="">All apps</option><option value="tv_home">ONCE Home (TV)</option><option value="phone_remote">ONCE (phone & tablet)</option><option value="desktop">Desktop</option></select>
              </div>
              <div className="field"><label htmlFor="f-url">Link (optional)</label><input className="input" id="f-url" name="url" placeholder="https://once.kousozo.tech/#start" /></div>
            </div>
            <label className="check"><input type="checkbox" name="modal" /> Show as a pop-up in the apps</label>
            <button className="btn cyan small" type="submit">Send now</button> <span className="dl-sub">{pushSt}</span>
          </form>
        </Card>
        <Card title="Update policy & announcement">
          <form onSubmit={save} key={JSON.stringify(ov.config)}>
            <label className="check"><input type="checkbox" name="force" defaultChecked={Boolean(pol.force_modal)} /> Force the update pop-up</label>
            <div className="split-2 tight">
              <div className="field"><label htmlFor="f-minvc">Minimum version code</label><input className="input" id="f-minvc" name="minvc" type="number" defaultValue={pol.min_version_code || 0} /></div>
              <div className="field"><label htmlFor="f-recver">Recommended version</label><input className="input" id="f-recver" name="recver" defaultValue={pol.recommended_version || ""} /></div>
            </div>
            <div className="field"><label htmlFor="f-mtitle">Pop-up title</label><input className="input" id="f-mtitle" name="mtitle" defaultValue={pol.modal_title || ""} /></div>
            <div className="field"><label htmlFor="f-mbody">Pop-up message</label><textarea className="input" id="f-mbody" name="mbody" defaultValue={pol.modal_message || ""} /></div>
            <div className="field"><label htmlFor="f-announce">Announcement banner</label><input className="input" id="f-announce" name="announce" defaultValue={ch.announcement || ""} /></div>
            <div className="field"><label htmlFor="f-featured">Featured notice</label><input className="input" id="f-featured" name="featured" defaultValue={ch.featured_notice || ""} /></div>
            <div className="field"><label htmlFor="f-blocked">Blocked stream hosts (one per line)</label><textarea className="input" id="f-blocked" name="blocked" defaultValue={(ch.blocked_hosts || []).join("\n")} /></div>
            <div className="field"><label htmlFor="f-blockedurls">Blocked channel URLs (one per line)</label><textarea className="input" id="f-blockedurls" name="blockedurls" defaultValue={(ch.blocked_urls || []).join("\n")} /></div>
            <button className="btn primary small" type="submit">Save</button> <span className="dl-sub">{cfgSt}</span>
          </form>
        </Card>
      </div>
      <div className="split-2">
        <Card title="Recent notifications">
          <div className="table-wrap">
            <table className="data">
              <thead><tr><th>#</th><th>Title</th><th>Target</th><th>Delivered / opened</th><th></th></tr></thead>
              <tbody>
                {!ov.recent_notifications.length ? <tr><td colSpan={5} className="dl-sub">No notifications sent yet.</td></tr>
                  : ov.recent_notifications.map((x) => (
                    <tr key={x.id}>
                      <td>{x.id}</td><td><b>{x.title}</b><br /><small className="dl-sub">{x.kind}</small></td>
                      <td>{x.target_platform || "All"} / {x.target_role || "All"}</td><td>{n(x.delivered_count)} / {n(x.opened_count)}</td>
                      <td><button className="btn danger small" type="button" onClick={() => act(`Delete notification #${x.id}?`, () => api(`/api/admin/notifications/${x.id}`, { method: "DELETE" }), reload)}>Delete</button></td>
                    </tr>
                  ))}
              </tbody>
            </table>
          </div>
        </Card>
        <Card title="Audit log">
          <div className="table-wrap">
            <table className="data">
              <thead><tr><th>When</th><th>Who</th><th>Action</th><th>Details</th></tr></thead>
              <tbody>
                {!audit.length ? <tr><td colSpan={4} className="dl-sub">Nothing yet.</td></tr>
                  : audit.slice(0, 25).map((a, i) => (
                    <tr key={i}><td>{new Date(a.created_at).toLocaleString()}</td><td>{a.actor}</td><td>{a.action}</td><td className="dl-sub">{a.details}</td></tr>
                  ))}
              </tbody>
            </table>
          </div>
        </Card>
      </div>
    </>
  );
}

// ------------------------------------------------------------------ issues & logs
const KIND_LABEL: Record<string, string> = { crash: "Crash", error: "Error", user: "User report" };
const ago = (t: number) => {
  const m = Math.round((Date.now() - t) / 60_000);
  return m < 60 ? `${m} min ago` : m < 1440 ? `${Math.round(m / 60)} h ago` : `${Math.round(m / 1440)} d ago`;
};

/** One report with its log; [changed] after its status changed or it was deleted. */
function LogView({ open, close, changed }: { open: Report; close: () => void; changed: () => void | Promise<void> }) {
  const setSt = (r: Report, st: string) => act(`Mark ${r.signature ? "every report of this crash" : "this report"} as ${st}?`,
    () => api(`/api/admin/reports/${r.id}`, { method: "PUT", body: JSON.stringify({ status: st }) }), changed);
  return (
    <div className="card log-view" style={{ marginTop: 20 }}>
      <div className="admin-head">
        <h3>#{open.id} · {KIND_LABEL[open.kind] || open.kind} · {open.status}</h3>
        <div className="toolbar">
          <button className="nav-pill" type="button" onClick={() => navigator.clipboard?.writeText(open.log || "")}>Copy log</button>
          {open.status !== "resolved" && <button className="nav-pill" type="button" onClick={() => setSt(open, "resolved")}>Resolve</button>}
          {open.status !== "ignored" && <button className="nav-pill" type="button" onClick={() => setSt(open, "ignored")}>Ignore</button>}
          {open.status !== "open" && <button className="nav-pill" type="button" onClick={() => setSt(open, "open")}>Reopen</button>}
          <button className="btn danger small" type="button" onClick={() => act("Delete this report?", () => api(`/api/admin/reports/${open.id}`, { method: "DELETE" }), changed)}>Delete</button>
          <button className="nav-pill" type="button" onClick={close}>Close</button>
        </div>
      </div>
      <p className="dl-sub">{new Date(open.created_at).toLocaleString()} · {open.device_model} · {open.platform} {open.os_version} · {open.app_role} {open.app_version} ({open.version_code}) · device {open.device_id}</p>
      {open.message && <p>{open.message}</p>}
      {open.signature && <p><code>{open.signature}</code></p>}
      <pre className="log-pre">{open.log || "(no log attached)"}</pre>
    </div>
  );
}

/** Everything one device has told us: what it is, whether it is connected now, and its reports with their logs. */
function DevicePanel({ id, close, removed }: { id: string; close: () => void; removed: () => void }) {
  const [d, setD] = useState<{ device: Device; reports: Report[]; channel_alerts?: boolean } | null>(null);
  const [err, setErr] = useState("");
  const [open, setOpen] = useState<Report | null>(null);
  const load = useCallback(() => api<{ device: Device; reports: Report[]; channel_alerts?: boolean }>(`/api/admin/devices/${encodeURIComponent(id)}`)
    .then((x) => { setD(x); setErr(""); }).catch((e: Error) => setErr(e.message)), [id]);
  useEffect(() => { load(); const t = setInterval(load, 30_000); return () => clearInterval(t); }, [load]);
  const show = async (r: number) => { try { setOpen(await api<Report>(`/api/admin/reports/${r}`)); } catch (e) { window.alert((e as Error).message); } };
  const box = useRef<HTMLDivElement>(null);
  useEffect(() => { box.current?.scrollIntoView({ block: "start" }); }, []); // the list above it may be long
  const v = d?.device;
  return (
    <div ref={box} className="card" style={{ marginTop: 20 }}>
      <div className="admin-head">
        <h3>{v ? v.device_model || v.platform : "Device"}</h3>
        <div className="toolbar">
          {d && <button className="btn ghost small" type="button" aria-pressed={!!d.channel_alerts} onClick={() => api(`/api/admin/devices/${encodeURIComponent(id)}/channel-alerts`, { method: "PUT", body: JSON.stringify({ on: !d.channel_alerts }) }).then(load).catch((e: Error) => setErr(e.message))}>{d.channel_alerts ? "Stop channel alerts" : "Send channel alerts here"}</button>}
          <button className="btn danger small" type="button" onClick={() => act(`Remove device ${id}?`, () => api(`/api/admin/devices/${encodeURIComponent(id)}`, { method: "DELETE" }), removed)}>Remove</button>
          <button className="nav-pill" type="button" onClick={close}>Close</button>
        </div>
      </div>
      {err && <p className="dl-sub admin-err">Could not load this device: {err}</p>}
      {!v ? !err && <Empty>Loading…</Empty> : (
        <>
          <div className="kpi-grid">
            <Kpi label="Status" value={v.online_since ? "Online" : "Offline"} hint={v.online_since ? `connected for ${dur(Math.round((Date.now() - v.online_since) / 1000))}` : `last seen ${ago(v.last_seen_at)}`} />
            <Kpi label="App" value={v.app_version || "?"} hint={`${v.app_role} · build ${v.version_code}`} />
            <Kpi label="System" value={v.os_version || "?"} hint={[v.platform, v.arch].filter(Boolean).join(" · ")} />
            <Kpi label="Country · language" value={[v.country, v.lang].filter(Boolean).join(" · ") || "—"} hint="as set in the app" />
            <Kpi label="First seen" value={new Date(v.first_seen_at || 0).toLocaleDateString()} hint={`${n(v.heartbeats)} check-ins`} />
            <Kpi label="Open reports" value={n(d.reports.filter((r) => r.status === "open").length)} hint={`${n(d.reports.length)} kept in all`} />
            <Kpi label="Now" value={doing(v.activity)} hint={v.activity ? `told ${ago(v.activity.at)}` : "the viewer has not switched sharing on"} />
            {v.activity && <Kpi label="Address" value={v.activity.ip || "—"} hint={place(v.activity) ? `about ${place(v.activity)}` : "place not known"} />}
          </div>
          {v.activity && place(v.activity) && <p className="dl-sub"><a href="https://db-ip.com" rel="noreferrer" target="_blank">IP Geolocation by DB-IP</a></p>}
          <p className="dl-sub">Device <code>{v.device_id}</code></p>
          {!d.reports.length ? <Empty>This device has sent no reports.</Empty> : d.reports.map((r) => (
            <button key={r.id} type="button" className="issue-row" onClick={() => show(r.id)}>
              <code>{r.message || r.signature || "—"}</code>
              <span className="dl-sub">{KIND_LABEL[r.kind] || r.kind} · {r.status} · v{r.app_version || "?"} · {ago(r.created_at)}</span>
            </button>
          ))}
        </>
      )}
      {open && <LogView open={open} close={() => setOpen(null)} changed={async () => { setOpen(null); await load(); }} />}
    </div>
  );
}

/** Crash reports and "send log" reports from TVs, phones and desktops: the biggest open crashes first, then every report,
 *  with the redacted log one click away. Resolving a crash resolves every report with the same signature. */
function IssuesTab({ summary, reload }: { summary?: ReportSummary; reload: () => Promise<void> }) {
  const [kind, setKind] = useState("");
  const [status, setStatus] = useState("open");
  const [q, setQ] = useState("");
  const [list, setList] = useState<{ items: Report[]; total: number } | null>(null);
  const [err, setErr] = useState("");
  const [open, setOpen] = useState<Report | null>(null);

  const fetchList = useCallback(async () => {
    const p = new URLSearchParams({ kind, status, q, limit: "100" });
    try { setList(await api<{ items: Report[]; total: number }>(`/api/admin/reports?${p}`)); setErr(""); } catch (e) { setErr((e as Error).message); }
  }, [kind, status, q]);
  useEffect(() => { const t = setTimeout(fetchList, 250); return () => clearTimeout(t); }, [fetchList]);

  const show = async (id: number) => { try { setOpen(await api<Report>(`/api/admin/reports/${id}`)); } catch (e) { window.alert((e as Error).message); } };

  return (
    <>
      <div className="kpi-grid">
        <Kpi label="Reports · 24 h" value={summary ? n(summary.last_24h) : "—"} />
        <Kpi label="Reports · 7 days" value={summary ? n(summary.last_7d) : "—"} />
        <Kpi label="Open" value={summary ? n(summary.open) : "—"} />
        <Kpi label="Crashes · 7 days" value={summary ? n(summary.crashes_7d) : "—"} hint={summary ? `${n(summary.crashed_devices_7d)} devices` : undefined} />
      </div>
      <div className="split-2">
        <Card title="Reports per day" sub="Crashes, errors and user reports over the last 30 days.">
          <DayChart rows={Object.entries((summary?.by_day || []).reduce<Record<string, number>>((a, r) => ({ ...a, [r.day]: (a[r.day] || 0) + r.count }), {})).map(([day, value]) => ({ day, value }))} days={30} />
        </Card>
        <Card title="Top open crashes" sub="Grouped by the first exception line; most affected devices first.">
          {!summary?.top_issues.length ? <Empty>No open crashes. 🎉</Empty> : summary.top_issues.map((i) => (
            <button key={i.signature} type="button" className="issue-row" onClick={() => show(i.latest_id)}>
              <code>{i.signature}</code>
              <span className="dl-sub">{n(i.devices)} devices · {n(i.count)} reports · v{i.versions} · last {ago(i.last_at)}</span>
            </button>
          ))}
        </Card>
      </div>
      <div className="card" style={{ marginTop: 20 }}>
        <h3>All reports</h3>
        <div className="toolbar" style={{ marginTop: 12 }}>
          <input className="input grow" type="search" placeholder="Search message, model, device id, version" value={q} onChange={(e) => setQ(e.target.value)} />
          <select className="input" value={kind} onChange={(e) => setKind(e.target.value)}>
            <option value="">Every kind</option><option value="crash">Crashes</option><option value="error">Errors</option><option value="user">User reports</option>
          </select>
          <select className="input" value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="open">Open</option><option value="resolved">Resolved</option><option value="ignored">Ignored</option><option value="">Any status</option>
          </select>
        </div>
        <div className="table-wrap">
          <table className="data">
            <thead><tr><th>When</th><th>Kind</th><th>Message</th><th>Device</th><th>App</th><th></th></tr></thead>
            <tbody>
              {err ? <tr><td colSpan={6} className="dl-sub admin-err">Could not load reports: {err}</td></tr>
                : list === null ? <tr><td colSpan={6} className="dl-sub">Loading…</td></tr>
                : !list.items.length ? <tr><td colSpan={6} className="dl-sub">No reports match.</td></tr>
                : list.items.map((r) => (
                  <tr key={r.id}>
                    <td title={new Date(r.created_at).toLocaleString()}>{ago(r.created_at)}</td>
                    <td>{KIND_LABEL[r.kind] || r.kind}</td>
                    <td className="msg">{r.message || r.signature || "—"}</td>
                    <td>{r.device_model || "—"}<br /><span className="dl-sub">{r.platform} {r.os_version}</span></td>
                    <td>{r.app_version || "—"}</td>
                    <td><button className="nav-pill" type="button" onClick={() => show(r.id)}>Open log</button></td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
        {list && list.total > list.items.length && <p className="dl-sub">Showing the newest {list.items.length} of {n(list.total)}.</p>}
      </div>
      {open && <LogView open={open} close={() => setOpen(null)} changed={async () => { setOpen(null); await fetchList(); await reload(); }} />}
    </>
  );
}
