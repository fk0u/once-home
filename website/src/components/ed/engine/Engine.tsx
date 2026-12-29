"use client";
// /engine: what ONCE does between the OK button and the picture, first told, then handed over to be tested.
import Link from "next/link";
import "../editorial.css";
import "./engine.css";
import { LangProvider, useT } from "../lang";
import { Hero, Page } from "../parts";
import Anatomy from "./Anatomy";
import { BufferLab, ServerLab } from "./Labs";
import SystemMap from "./Map";

function Body() {
  const t = useT();
  return (
    <Page current="/engine">
      <Hero title={t({ id: "Kamu tekan OK. Lalu apa?", en: "You press OK. Then what?" })}>{t({ id: "Gulir untuk membuka TV-nya, lalu uji sendiri mesinnya di bawah.", en: "Scroll to open the TV, then test the engine yourself below." })}</Hero>
      <Anatomy /><ServerLab /><BufferLab /><SystemMap />
      <section className="ed-section ed-wrap en-end"><h2>{t({ id: "Sekarang rasakan hasilnya.", en: "Now feel the result." })}</h2><div className="ed-cta"><Link className="ed-btn" href="/try">{t({ id: "Coba ONCE di browser", en: "Try ONCE in the browser" })}</Link><a className="ed-btn ghost" href="https://github.com/fk0u/once-home/blob/main/docs/ARCHITECTURE.md">{t({ id: "Baca arsitekturnya", en: "Read the architecture" })}</a></div></section>
    </Page>
  );
}
export default function Engine() { return <LangProvider><Body /></LangProvider>; }
