import { I18N, I18N_RTL } from "./i18n";

export const $ = <T extends Element = HTMLElement>(s: string, el: ParentNode = document) => el.querySelector<T>(s) as T | null;
export const $$ = <T extends Element = HTMLElement>(s: string, el: ParentNode = document) => Array.from(el.querySelectorAll<T>(s));

export const store = {
  get(k: string) { try { return localStorage.getItem(k); } catch { return null; } },
  set(k: string, v: string) { try { localStorage.setItem(k, v); } catch { /* private mode */ } },
};

export function escHtml(s: unknown) {
  return String(s ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}

const normLang = (l?: string | null) => (l ? l.toLowerCase().split(/[-_]/)[0] : "");

/** The language to show: ?lang=, then the saved choice, then the browser's languages; English by default. */
export function pickLang() {
  const q = normLang(new URLSearchParams(location.search).get("lang"));
  const nav = (navigator.languages || [navigator.language || "en"]).map(normLang);
  return [q, normLang(store.get("lang")), ...nav].find((l) => l && (l === "en" || Object.hasOwn(I18N, l))) || "en";
}

export function setDocLang(lang: string) {
  document.documentElement.lang = lang === "zh" ? "zh-Hans" : lang;
  document.documentElement.dir = I18N_RTL.includes(lang) ? "rtl" : "ltr";
  $$<HTMLButtonElement>(".lang button").forEach((b) => {
    b.classList.toggle("on", b.dataset.lang === lang);
    b.setAttribute("aria-pressed", String(b.dataset.lang === lang));
  });
}

/** Wires the language buttons; `apply` re-renders the page's text. */
export function onLangButtons(apply: (l: string) => void, signal: AbortSignal) {
  $$<HTMLButtonElement>(".lang button").forEach((b) =>
    b.addEventListener("click", () => { store.set("lang", b.dataset.lang || "en"); apply(b.dataset.lang || "en"); }, { signal }),
  );
}

export { I18N };
