"use client";
import "./editorial.css";
import { LangProvider, useT } from "./lang";
import { Page, SectionHead } from "./parts";
import { CONTACT_URL, DOCS, UPDATED, type DocKey } from "@/lib/legal";

const OTHERS: { key: DocKey; href: string }[] = [
  { key: "privacy", href: "/privacy" },
  { key: "terms", href: "/terms" },
  { key: "about", href: "/about" },
];

function Body({ doc }: { doc: DocKey }) {
  const t = useT();
  const d = DOCS[doc];
  return (
    <>
      <section className="ed-hero ed-wrap">
        <div className="ed-issue"><span>ONCE</span><span>{t({ id: "Diperbarui " + UPDATED.id, en: "Updated " + UPDATED.en })}</span></div>
        <h1>{t(d.title)}</h1>
        <div className="ed-hero-row"><p>{t(d.lead)}</p></div>
      </section>
      {d.sections.map((s, i) => (
        <section key={i} className="ed-section ed-wrap">
          <SectionHead n={String(i + 1).padStart(2, "0")} kicker={t(d.title)} title={t(s.h)} />
          <div className="ed-legal reveal">
            {s.p.map((p, k) => <p key={k}>{t(p)}</p>)}
            {s.list && <ul>{s.list.map((p, k) => <li key={k}>{t(p)}</li>)}</ul>}
          </div>
        </section>
      ))}
      <section className="ed-section ed-wrap">
        <div className="ed-legal reveal">
          <p>
            {OTHERS.filter((o) => o.key !== doc).map((o) => <a key={o.key} href={o.href} style={{ marginRight: "1.5em" }}>{t(DOCS[o.key].title)}</a>)}
            <a href={CONTACT_URL}>{t({ id: "Hubungi kami", en: "Contact us" })}</a>
          </p>
        </div>
      </section>
    </>
  );
}

export default function Legal({ doc }: { doc: DocKey }) {
  return <LangProvider><Page current={"/" + doc}><Body doc={doc} /></Page></LangProvider>;
}
