"use client";
// The landing page's behaviour: language, tabs, slideshow, live stats, release table, channel directory, M3U checker,
// GitHub stars and contributors. The markup is server-rendered in page.tsx; this only runs once in the browser.
import { useEffect } from "react";
import { $, $$, escHtml, I18N, onLangButtons, pickLang, setDocLang } from "@/lib/dom";
import { ASSETS, assetKind, REPO, type AssetKey } from "@/lib/site";

type Asset = { name: string; url: string; size?: number; sha256?: string | null };
type Release = { version?: string; date?: string; notes?: string; assets?: Asset[] };

const BLOB = `https://github.com/${REPO}/blob/main/`;
const OS_LABEL: Record<string, string> = { android: "· Android", windows: "· Windows", mac: "· macOS", linux: "· Debian / Ubuntu" };
const CAPTIONS: Record<string, string> = {
  "cap.home": "Home", "cap.hero": "Hero + actions", "cap.launchpad": "Launchpad", "cap.cc": "Control Center",
  "cap.assistant": "Gemini assistant", "cap.prayer": "Prayer times & adhan", "cap.pair": "Connect a phone (QR + code)",
};
/** Download buttons, by the release asset they point at. */
const BUTTONS: [string, AssetKey][] = [
  ["#dl-main-apk", "tv"], ["#dl-remote-apk", "phone"], ["#dl-mac-intel", "macIntel"],
  ["#dl-mac-arm", "macArm"], ["#dl-win", "windows"], ["#dl-linux", "linux"],
];

function detectOs() {
  const u = navigator.userAgent;
  const nav = navigator as Navigator & { userAgentData?: { platform?: string } };
  const p = nav.userAgentData?.platform || navigator.platform || "";
  if (/Android/i.test(u)) return "android";
  if (/Win/i.test(p)) return "windows";
  if (/Mac/i.test(p) && !/iPhone|iPad/.test(u) && !(navigator.maxTouchPoints > 1)) return "mac";
  if (/Linux/i.test(p + " " + u)) return "linux";
  return "";
}

function init(signal: AbortSignal) {
  const on = <K extends keyof HTMLElementEventMap>(el: Element | Document | null, ev: K, fn: (e: HTMLElementEventMap[K]) => void) =>
    el?.addEventListener(ev, fn as EventListener, { signal });
  const timers: number[] = [];

  // ---------------------------------------------------------------- language
  const english: Record<string, string> = {};
  $$("[data-i18n]").forEach((el) => { english[el.dataset.i18n!] = el.textContent || ""; });
  let current = "en";
  function apply(lang: string) {
    current = lang;
    const t = I18N[lang] || {};
    setDocLang(lang);
    $$("[data-i18n]").forEach((el) => {
      const k = el.dataset.i18n!;
      el.textContent = t[k] || english[k] || el.textContent;
    });
    const inst = $<HTMLAnchorElement>("#install-link");
    if (inst) inst.href = BLOB + (t._docs || "docs/INSTALL.md");
    document.title = t._title || "ONCE: Free Open-Source Android TV Launcher & Live TV App";
    $$("button", $("#dots")!).forEach((d, k) => d.setAttribute("aria-label", (t["dot.label"] || "Screenshot ") + (k + 1)));
    caption();
  }
  onLangButtons(apply, signal);

  // ---------------------------------------------------------------- download device filter
  const filterBtns = $$<HTMLButtonElement>("#dl-filter button");
  filterBtns.forEach((btn) => on(btn, "click", () => {
    const f = btn.dataset.filter || "all";
    filterBtns.forEach((b) => { b.classList.toggle("on", b === btn); b.setAttribute("aria-pressed", String(b === btn)); });
    $$(".dl[data-kind]").forEach((card) => {
      card.hidden = f !== "all" && !(card.dataset.kind || "").split(/\s+/).includes(f);
    });
  }));

  // ---------------------------------------------------------------- feature tabs
  const tabBtns = $$<HTMLButtonElement>("#features .tabs button");
  function activateTab(b: HTMLButtonElement, focus: boolean) {
    tabBtns.forEach((x) => {
      const isOn = x === b;
      x.classList.toggle("on", isOn);
      x.setAttribute("aria-selected", String(isOn));
      x.tabIndex = isOn ? 0 : -1;
    });
    $$("[data-panel]").forEach((p) => {
      p.hidden = p.dataset.panel !== b.dataset.tab;
      if (!p.hidden) $$(".reveal", p).forEach((el) => el.classList.add("in"));
    });
    if (focus) b.focus();
  }
  tabBtns.forEach((b, idx) => {
    on(b, "click", () => activateTab(b, false));
    on(b, "keydown", (e) => {
      const n = tabBtns.length;
      const next = e.key === "ArrowRight" ? (idx + 1) % n : e.key === "ArrowLeft" ? (idx - 1 + n) % n : e.key === "Home" ? 0 : e.key === "End" ? n - 1 : null;
      if (next !== null) { e.preventDefault(); activateTab(tabBtns[next], true); }
    });
  });

  // ---------------------------------------------------------------- slideshow
  const slides = $$<HTMLImageElement>(".tv-screen .slide");
  const dots = $("#dots");
  let at = 0, userStopped = false;
  if (dots) {
    dots.textContent = "";
    slides.forEach((_, i) => {
      const d = document.createElement("button");
      d.setAttribute("aria-label", "Screenshot " + (i + 1));
      on(d, "click", () => show(i, true));
      dots.appendChild(d);
    });
  }
  function caption() {
    const s = slides[at];
    const capEl = $("#caption");
    if (!s || !capEl) return;
    const k = s.dataset.cap || "";
    capEl.textContent = (I18N[current] || {})[k] || CAPTIONS[k] || "";
  }
  function show(i: number, user = false) {
    if (!slides.length) return;
    slides[at].classList.remove("on");
    at = (i + slides.length) % slides.length;
    slides[at].classList.add("on");
    $$("button", dots!).forEach((d, k) => {
      d.classList.toggle("on", k === at);
      if (k === at) d.setAttribute("aria-current", "true"); else d.removeAttribute("aria-current");
    });
    caption();
    if (user) userStopped = true;
  }
  on($("#slide-prev"), "click", () => show(at - 1, true));
  on($("#slide-next"), "click", () => show(at + 1, true));
  if (!matchMedia("(prefers-reduced-motion: reduce)").matches && slides.length) {
    timers.push(window.setInterval(() => { if (!userStopped) show(at + 1); }, 4500));
  }
  show(0);

  const os = detectOs();
  if (os) {
    $("#cta-os")!.textContent = OS_LABEL[os];
    $$(`.dl[data-os='${os}']`).forEach((c) => c.classList.add("mine"));
  }

  // ---------------------------------------------------------------- scroll reveal and card glow
  const io = new IntersectionObserver((es) => es.forEach((e) => {
    if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); }
  }), { threshold: 0.08 });
  $$(".reveal").forEach((el, i) => { el.style.transitionDelay = (i % 4) * 55 + "ms"; io.observe(el); });
  signal.addEventListener("abort", () => io.disconnect());
  $$(".card").forEach((c) => on(c, "pointermove", (e) => {
    const r = c.getBoundingClientRect();
    c.style.setProperty("--mx", e.clientX - r.left + "px");
    c.style.setProperty("--my", e.clientY - r.top + "px");
  }));

  // ---------------------------------------------------------------- update modal
  const modal = $("#update-modal");
  function openModal({ tag = "Release", title = "ONCE Update", body = "", href = "#start" }) {
    if (!modal) return;
    $("#modal-tag")!.textContent = tag;
    $("#modal-title")!.textContent = title;
    $("#modal-body")!.textContent = body;
    $<HTMLAnchorElement>("#modal-dl")!.href = href;
    modal.hidden = false;
  }
  const closeModal = () => { if (modal) modal.hidden = true; };
  on($("#modal-close"), "click", closeModal);
  on($("#modal-ok"), "click", closeModal);
  on(modal, "click", (e) => { if (e.target === modal) closeModal(); });

  let latest: Release | null = null;
  on($("#version-pill"), "click", () => {
    if (!latest) return;
    openModal({
      tag: "v" + latest.version + (latest.date ? " · " + latest.date : ""),
      title: "ONCE " + latest.version,
      body: latest.notes || "Latest multi-platform build with SHA-256 verification.",
    });
  });

  // ---------------------------------------------------------------- release table and download links
  const fmtSize = (b?: number) => (b ? (b / (1024 * 1024)).toFixed(1) + " MB" : "—");
  function renderRelease(rel: Release | null) {
    latest = rel;
    if (!rel) return;
    if (rel.version) {
      $("#version")!.textContent = "v" + rel.version;
      $("#stat-rel")!.textContent = "v" + rel.version;
      $("#stat-rel-date")!.textContent = rel.date || "Verified";
    }
    const tb = $("#sha-tbody");
    if (!tb || !Array.isArray(rel.assets)) return;
    const rows = rel.assets.filter((a) => a.name !== "SHA256SUMS");
    tb.innerHTML = rows.length
      ? rows.map((a) => {
          const url = /^https?:\/\//i.test(a.url || "") ? escHtml(a.url) : "#";
          const sha = a.sha256 ? `<code>${escHtml(a.sha256)}</code>` : '<span class="dl-sub">Pending SHA256SUMS</span>';
          const kind = assetKind(a.name);
          return `<tr><td><a href="${url}">${escHtml(a.name)}</a></td><td>${escHtml(kind ? ASSETS[kind].role : "Release asset")}</td><td>${fmtSize(a.size)}</td><td>${sha}</td></tr>`;
        }).join("")
      : '<tr><td colspan="4" class="dl-sub">No installer assets found in latest release.</td></tr>';
    // point every button at the real file of the latest release, whatever it is named
    for (const [sel, key] of BUTTONS) {
      const hit = rel.assets.find((a) => assetKind(a.name) === key);
      const btn = $<HTMLAnchorElement>(sel);
      if (hit && btn) btn.href = hit.url;
    }
  }

  const getJson = (u: string, init?: RequestInit) => fetch(u, { signal, ...init }).then((r) => (r.ok ? r.json() : Promise.reject(r.status)));

  // ---------------------------------------------------------------- real catalogue size (shown only when the server could count it)
  getJson("/api/public/catalog").then((c) => {
    if (!c.channels || !c.countries) return;
    $("#stat-channels")!.textContent = Number(c.channels).toLocaleString();
    $("#stat-countries")!.textContent = Number(c.countries).toLocaleString();
    $("#hero-stat-channels")!.hidden = false;
    $("#hero-stat-countries")!.hidden = false;
    const wc = $("#world-count");
    if (wc) wc.textContent = Number(c.countries).toLocaleString();
  }).catch(() => {});

  // ---------------------------------------------------------------- live stats & release (GitHub directly when the API is away)
  getJson("/api/public/stats").then((s) => {
    $("#stat-installed")!.textContent = Number(s.total_installed || 0).toLocaleString();
    $("#stat-active24")!.textContent = Number(s.active_24h || 0).toLocaleString();
    $("#stat-online")!.textContent = Number(s.online_now || 0).toLocaleString();
    if (s.latest_release) renderRelease(s.latest_release);
    if (s.announcement || s.update_policy?.force_modal) {
      $("#live-notice")!.hidden = false;
      $("#live-notice-text")!.textContent = s.announcement || s.update_policy.modal_title || `ONCE v${s.latest_release?.version || ""} available`;
      const btn = $<HTMLButtonElement>("#btn-open-update-modal")!;
      btn.hidden = false;
      btn.onclick = () => openModal({
        tag: s.update_policy?.force_modal ? "Important Update" : "Announcement",
        title: s.update_policy?.modal_title || `ONCE ${s.latest_release?.version || ""}`,
        body: s.update_policy?.modal_message || s.announcement || s.latest_release?.notes || "",
      });
    }
  }).catch(() =>
    getJson(`https://api.github.com/repos/${REPO}/releases/latest`, { headers: { Accept: "application/vnd.github+json" } })
      .then((r) => renderRelease({
        version: String(r.tag_name || "").replace(/^v/, ""),
        date: String(r.published_at || "").slice(0, 10),
        notes: r.body || "",
        assets: (r.assets || []).map((a: { name: string; browser_download_url: string; size: number }) => ({ name: a.name, url: a.browser_download_url, size: a.size, sha256: null })),
      }))
      .catch(() => {}),
  );

  // ---------------------------------------------------------------- channel directory
  let activeGroup = "", chReq = 0;
  function loadChannels() {
    const mine = ++chReq; // only the latest search may fill the grid
    const q = encodeURIComponent($<HTMLInputElement>("#ch-search")?.value.trim() || "");
    getJson(`/api/public/channels/preview?q=${q}&group=${encodeURIComponent(activeGroup)}`).then((data) => {
      if (mine !== chReq) return;
      const gBox = $("#ch-groups");
      if (gBox) {
        gBox.innerHTML = `<button class="chip-btn ${activeGroup === "" ? "on" : ""}" data-g="">All (${Number(data.total)})</button>` +
          (data.groups as string[]).slice(0, 20).map((g) => `<button class="chip-btn ${activeGroup === g ? "on" : ""}" data-g="${escHtml(g)}">${escHtml(g)}</button>`).join("");
        $$<HTMLButtonElement>("button", gBox).forEach((b) => on(b, "click", () => { activeGroup = b.dataset.g || ""; loadChannels(); }));
      }
      const grid = $("#ch-grid");
      if (!grid) return;
      if (!data.items.length) { grid.innerHTML = '<p class="dl-sub">No channels match your filter.</p>'; return; }
      grid.innerHTML = data.items.map((ch: { name: string; logo?: string; drm?: boolean; group: string; format: string; stream?: string }) => {
        const logo = ch.logo ? `<img src="${escHtml(ch.logo)}" alt="" loading="lazy">` : escHtml((ch.name || "?").charAt(0).toUpperCase());
        const drm = ch.drm ? '<span class="tag drm">DRM</span>' : "";
        const body = `<div class="ch-logo">${logo}</div><div class="ch-meta"><b>${escHtml(ch.name)}</b><small>${escHtml(ch.group)} · <span class="tag">${escHtml(ch.format)}</span>${drm}</small></div>`;
        return ch.stream
          ? `<a class="ch-card play" href="/watch?ch=${encodeURIComponent(ch.name)}">${body}<span class="play-ic" aria-hidden="true">▶</span></a>`
          : `<div class="ch-card">${body}</div>`;
      }).join("");
    }).catch(() => {
      const grid = $("#ch-grid");
      if (grid && !signal.aborted && mine === chReq) grid.innerHTML = '<p class="dl-sub">Channel preview available when connected to once.kousozo.tech.</p>';
    });
  }
  on($("#ch-search"), "input", loadChannels);
  on($("#ch-refresh"), "click", loadChannels);
  loadChannels();

  // ---------------------------------------------------------------- offline M3U inspector
  on($("#m3u-check-btn"), "click", () => {
    const text = $<HTMLTextAreaElement>("#m3u-input")?.value || "";
    let total = 0, hls = 0, dash = 0, drm = 0, curDrm = false;
    for (const raw of text.split(/\r?\n/)) {
      const l = raw.trim();
      if (!l) continue;
      if (l.startsWith("#KODIPROP:") && /license_/i.test(l)) curDrm = true;
      else if (!l.startsWith("#") && /^https?:\/\//i.test(l)) {
        total++;
        if (/\.mpd(\?|$)/i.test(l)) dash++; else hls++;
        if (curDrm) drm++;
        curDrm = false;
      }
    }
    $("#m3u-result")!.textContent = total
      ? `Found ${total} stream(s): ${hls} HLS, ${dash} DASH, ${drm} DRM-tagged.`
      : "Paste at least one http(s):// stream URL + #EXTINF line.";
  });

  // ---------------------------------------------------------------- GitHub stars & contributors
  const gh = (p: string) => getJson(`https://api.github.com/repos/${REPO}${p}`, { headers: { Accept: "application/vnd.github+json" } });
  gh("").then((r) => {
    const n = Number(r.stargazers_count || 0);
    $("#stars-n")!.textContent = n >= 1000 ? (n / 1000).toFixed(1) + "k" : String(n);
  }).catch(() => {});
  gh("/contributors?per_page=60").then((list: { type: string; login: string; html_url: string; avatar_url: string; contributions: number }[]) => {
    const people = list.filter((p) => p.type === "User" && !/\[bot\]$|^ImgBotApp$/i.test(p.login));
    if (!people.length) return;
    const box = $("#contributors")!;
    box.textContent = "";
    people.forEach((p) => {
      const a = document.createElement("a");
      a.className = "person"; a.href = p.html_url; a.title = `${p.login} · ${p.contributions}`;
      const img = document.createElement("img");
      img.src = p.avatar_url + "&s=128"; img.alt = ""; img.loading = "lazy";
      const span = document.createElement("span");
      span.textContent = p.login;
      a.append(img, span);
      box.appendChild(a);
    });
  }).catch(() => {});

  apply(pickLang());
  return () => timers.forEach(clearInterval);
}

export default function HomeScript() {
  useEffect(() => {
    const ac = new AbortController();
    const stop = init(ac.signal);
    return () => { ac.abort(); stop(); };
  }, []);
  return null;
}
