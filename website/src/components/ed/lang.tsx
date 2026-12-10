"use client";
// Indonesian / English for the editorial pages. The choice is kept in localStorage ("once-lang", shared with the rest
// of the site's ?lang= switch); the first visit follows the browser.
import { createContext, useContext, useEffect, useState, type ReactNode } from "react";

export type Lang = "id" | "en";
const Ctx = createContext<{ lang: Lang; setLang: (l: Lang) => void }>({ lang: "id", setLang: () => {} });

export function LangProvider({ children }: { children: ReactNode }) {
  const [lang, setLangState] = useState<Lang>("id");
  useEffect(() => {
    const q = new URLSearchParams(location.search).get("lang");
    const saved = q || localStorage.getItem("once-lang") || (navigator.language || "id").slice(0, 2);
    setLangState(saved === "en" ? "en" : "id");
  }, []);
  useEffect(() => { document.documentElement.lang = lang; }, [lang]);
  const setLang = (l: Lang) => { setLangState(l); try { localStorage.setItem("once-lang", l); } catch {} };
  return <Ctx.Provider value={{ lang, setLang }}>{children}</Ctx.Provider>;
}

export const useLang = () => useContext(Ctx);

/** Picks the text for the current language: t({ id: "…", en: "…" }). */
export function useT() {
  const { lang } = useLang();
  return <T,>(v: { id: T; en: T }) => v[lang];
}
