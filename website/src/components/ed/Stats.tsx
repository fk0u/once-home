"use client";
import "./editorial.css";
import { LangProvider, useLang, useT } from "./lang";
import { Page, SectionHead, Figure, CommitStrip, People } from "./parts";
import { usePublicStats, useProject, fmt } from "./data";

function Bars({ rows }: { rows: { label: string; value: number }[] }) {
  const { lang } = useLang();
  const max = Math.max(1, ...rows.map((r) => r.value));
  if (!rows.length) return <p className="ed-muted">—</p>;
  return <div className="ed-bars">{rows.map((r) => <div className="row" key={r.label}><span>{r.label}</span><b>{fmt(r.value, lang)}</b><i style={{ ["--w" as string]: `${(r.value / max) * 100}%` }} /></div>)}</div>;
}

const KIND: Record<string, { id: string; en: string }> = {
  Checksum: { id: "Checksum (cek keaslian file)", en: "Checksums (file verification)" },
  tv: { id: "Android TV", en: "Android TV" }, phone: { id: "HP & tablet", en: "Phone & tablet" }, tvLive: { id: "Live TV (mandiri)", en: "Live TV (standalone)" },
  macArm: { id: "Mac Apple Silicon", en: "Mac Apple Silicon" }, macIntel: { id: "Mac Intel", en: "Mac Intel" }, windows: { id: "Windows", en: "Windows" }, linux: { id: "Linux", en: "Linux" }, webos: { id: "LG webOS", en: "LG webOS" },
};

function Body() {
  const t = useT(); const { lang } = useLang();
  const { data: st, failed } = usePublicStats(); const { data: p } = useProject();
  return (
    <>
      <section className="ed-hero ed-wrap">
        <div className="ed-issue"><span>{t({ id: "Statistik publik", en: "Public stats" })}</span><span className="ed-live">{t({ id: "Langsung", en: "Live" })}</span></div>
        <h1>{t({ id: <>Angka yang <em>jujur</em>.</>, en: <>Honest <em>numbers</em>.</> })}</h1>
        <div className="ed-hero-row"><p>{t({ id: "Semua yang kami tahu tentang ONCE, terbuka untuk siapa saja. Perangkat dihitung dengan ID acak tanpa data pribadi; angka GitHub diambil tiap jam.", en: "Everything we know about ONCE, open to anyone. Devices are counted by a random ID with no personal data; GitHub numbers refresh hourly." })}</p></div>
        {failed && <p className="ed-note">{t({ id: "Server statistik sedang tidak bisa dihubungi. Coba muat ulang sebentar lagi.", en: "The stats server can’t be reached right now. Try reloading shortly." })}</p>}
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="01" kicker={t({ id: "Pengguna", en: "Users" })} title={t({ id: <>Siapa yang <em>menonton</em>.</>, en: <>Who is <em>watching</em>.</> })} />
        <div className="ed-grid-figs reveal">
          <Figure lang={lang} value={st?.total_installed} label={t({ id: "Perangkat terpasang", en: "Devices installed" })} />
          <Figure lang={lang} value={st?.online_now} label={t({ id: "Online sekarang", en: "Online now" })} />
          <Figure lang={lang} value={st?.active_24h} label={t({ id: "Aktif 24 jam", en: "Active 24 h" })} />
          <Figure lang={lang} value={st?.active_7d} label={t({ id: "Aktif 7 hari", en: "Active 7 days" })} />
          <Figure lang={lang} value={st?.active_30d} label={t({ id: "Aktif 30 hari", en: "Active 30 days" })} />
          <Figure lang={lang} value={st?.countries} label={t({ id: "Negara", en: "Countries" })} />
        </div>
        <div className="ed-two reveal">
          <div><h3>{t({ id: "Per platform", en: "By platform" })}</h3><Bars rows={(st?.platforms || []).map((x) => ({ label: x.platform, value: x.count }))} /></div>
          <div><h3>{t({ id: "Unduhan per file", en: "Downloads by file" })}</h3><Bars rows={(st?.downloads?.by_kind || []).map((x) => ({ label: (KIND[x.kind] || { id: x.kind, en: x.kind })[lang], value: x.downloads }))} /></div>
        </div>
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="02" kicker={t({ id: "Unduhan", en: "Downloads" })} title={t({ id: <><em>{fmt(st?.downloads?.total, lang)}</em> kali diunduh.</>, en: <>Downloaded <em>{fmt(st?.downloads?.total, lang)}</em> times.</> })} lead={t({ id: "Jumlah semua file di semua rilis, sama dengan angka di GitHub.", en: "Every file in every release, the same total GitHub shows." })} />
        <div className="reveal"><Bars rows={(st?.downloads?.by_release || []).slice(0, 12).map((r) => ({ label: `${r.tag} · ${r.date?.slice(0, 10) || ""}`, value: r.downloads }))} /></div>
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="03" kicker={t({ id: "Pengembangan", en: "Development" })} title={t({ id: <>Konsistensi <em>pengembangan</em>.</>, en: <>Development, <em>week by week</em>.</> })} lead={t({ id: "Commit per minggu selama setahun terakhir, langsung dari GitHub.", en: "Commits per week over the past year, straight from GitHub." })} />
        <div className="ed-grid-figs reveal">
          <Figure lang={lang} value={p?.stars} label={t({ id: "Bintang", en: "Stars" })} />
          <Figure lang={lang} value={p?.forks} label="Fork" />
          <Figure lang={lang} value={p?.commits_year} label={t({ id: "Commit, 12 bulan", en: "Commits, 12 months" })} />
          <Figure lang={lang} value={p?.merged_prs} label={t({ id: "PR digabung", en: "PRs merged" })} />
          <Figure lang={lang} value={p?.closed_issues} label={t({ id: "Issue selesai", en: "Issues closed" })} />
          <Figure lang={lang} value={p?.open_issues} label={t({ id: "Issue terbuka", en: "Issues open" })} />
        </div>
        <div className="reveal"><CommitStrip p={p} /></div>
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="04" kicker={t({ id: "Orang-orang", en: "People" })} title={t({ id: <>Terima kasih, <em>semuanya</em>.</>, en: <>Thank you, <em>everyone</em>.</> })} lead={t({ id: "Yang menulis kode, dan yang meluangkan waktu melaporkan masalah lewat GitHub Issues.", en: "Those who wrote code, and those who took the time to report problems on GitHub Issues." })} />
        <div className="ed-two reveal" style={{ marginTop: 0 }}>
          <div><h3>{t({ id: "Kontributor kode", en: "Code contributors" })}</h3><People people={p?.contributors || []} unit={(x) => `${fmt(x.contributions, lang)} commit`} /></div>
          <div><h3>{t({ id: "Pelapor issue", en: "Issue reporters" })}</h3><People people={p?.reporters || []} unit={(x) => `${x.issues} issue`} /></div>
        </div>
        {p?.updated_at && <p className="ed-muted" style={{ marginTop: 40, fontSize: 13 }}>{t({ id: "Data GitHub diperbarui", en: "GitHub data updated" })} {new Date(p.updated_at).toLocaleString(lang === "id" ? "id-ID" : "en-GB")}</p>}
      </section>
    </>
  );
}

export default function Stats() {
  return <LangProvider><Page current="/stats"><Body /></Page></LangProvider>;
}
