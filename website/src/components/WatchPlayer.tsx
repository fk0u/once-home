"use client";
// A small web player for the open HLS channels of the public directory, used by /watch and the admin's live view.
// hls.js (loaded only when a channel starts) where Media Source Extensions exist, the browser's own HLS on iPhone.
import { useEffect, useRef } from "react";
import type HlsType from "hls.js";
import L from "@/lib/tv-lineup";
import { $, $$, I18N, onLangButtons, pickLang, setDocLang } from "@/lib/dom";

type Channel = { name: string; group: string; source?: string; logo?: string; stream?: string; streams?: string[]; site?: string; once?: boolean };
// Channel 000: ONCE's own broadcast, programmed in ONCE Studio. The browser joins the programme on air at the same second as
// the TVs; nothing on air: the ONCE intro loop.
type OnAir = { title: string; source?: string; live?: boolean; url: string; offset: number; end: string; category?: string } | null;
const LISTS = ["https://raw.githubusercontent.com/fk0u/once-home/main/data/once/live.m3u", "https://server-once.kousozo.tech/live.m3u"];
const ONCE_INTRO = "https://once.kousozo.tech/channel/once-000.mp4";

const EN_EXTRA: Record<string, string> = {
  "w.cant": "This channel doesn't play in the browser. Try another one, or watch it in the ONCE app.",
  "w.loading": "Connecting…", "w.none": "No channels match.", "w.offline": "The channel directory is not reachable right now.",
  "w.site": "Its broadcaster only lets it play on its own site, free of charge.", "w.onsite": "official site", "w.inapp": "app",
  "cat.national": "National", "cat.sports": "Sports", "cat.movies": "Movies & Cinema", "cat.entertainment": "Entertainment", "cat.news": "News", "cat.kids": "Kids", "cat.documentary": "Documentary",
  "cat.music": "Music", "cat.lifestyle": "Lifestyle", "cat.religious": "Religious", "cat.tvri": "TVRI Regional", "cat.local": "Local TV", "cat.other": "Other",
  "w.search": "Search channels", "w.all": "All", "w.player": "Player", "w.onair": "Now playing", "w.courtesy": "Courtesy: ",
};

function init(root: HTMLElement, signal: AbortSignal, opts: { i18n: boolean; syncUrl: boolean }) {
  const q = <T extends Element = HTMLElement>(s: string) => $<T>(s, root)!;
  const on = <K extends keyof HTMLElementEventMap>(el: EventTarget, ev: K, fn: (e: HTMLElementEventMap[K]) => void) =>
    el.addEventListener(ev, fn as EventListener, { signal });
  const video = q<HTMLVideoElement>("video");
  const mse = "MediaSource" in window || "ManagedMediaSource" in window;
  const native = !mse && !!video.canPlayType("application/vnd.apple.mpegurl");

  // ------------------------------------------------------------ language (same choice as the landing page)
  const scope = opts.i18n ? document : root; // the whole page on /watch, so the header and footer follow too
  const english: Record<string, string> = {};
  $$("[data-i18n]", scope).forEach((el) => { english[el.dataset.i18n!] = el.textContent || ""; });
  $$("[data-i18n-label]", root).forEach((el) => { english[el.dataset.i18nLabel!] = el.getAttribute("aria-label") || ""; });
  let lang = "en";
  const t = (k: string) => (I18N[lang] || {})[k] || english[k] || EN_EXTRA[k] || "";
  function applyLang(l: string) {
    lang = l;
    setDocLang(l);
    $$("[data-i18n]", scope).forEach((el) => { if (!el.dataset.dynamic) el.textContent = t(el.dataset.i18n!); });
    $$("[data-i18n-label]", root).forEach((el) => el.setAttribute("aria-label", t(el.dataset.i18nLabel!)));
    const s = q<HTMLInputElement>(".w-search");
    s.placeholder = t("w.search");
    s.setAttribute("aria-label", t("w.search"));
    if (opts.i18n) document.title = (current ? current.name : t("w.title")) + " · ONCE";
    renderGroups();
    if (branded) brand(branded);
  }
  if (opts.i18n) onLangButtons(applyLang, signal);

  // ------------------------------------------------------------ directory
  let channels: Channel[] = [], groups: string[] = [], group = "", current: Channel | null = null, hls: HlsType | null = null;
  const playable = () => channels.filter((c) => c.stream);
  /** Logos sit on many other hosts, some of them gone: the first letter shows at once, and the logo takes its place when it has loaded.
   *  The list asks for them only once the visitor moves, touches or scrolls. */
  const wanted = new IntersectionObserver((es) => es.forEach((e) => { if (e.isIntersecting) { wanted.unobserve(e.target); fetchLogo(e.target as HTMLElement); } }), { rootMargin: "200px" });
  const waiting = new Set<HTMLElement>(); let here = false;
  const fetchLogo = (box: HTMLElement) => { const src = box.dataset.src!, img = new Image(48, 48); img.alt = ""; img.referrerPolicy = "no-referrer"; img.onload = () => { if (box.dataset.src === src) box.replaceChildren(img); }; img.src = src; };
  const showLogo = (box: HTMLElement, c: Channel, now = false) => {
    box.textContent = (c.name || "?").charAt(0).toUpperCase(); delete box.dataset.src; if (!c.logo) return;
    box.dataset.src = c.logo; if (now) fetchLogo(box); else if (here) wanted.observe(box); else waiting.add(box);
  };
  for (const e of ["pointermove", "touchstart", "scroll", "keydown", "focusin"]) addEventListener(e, () => { if (here) return; here = true; waiting.forEach((b) => wanted.observe(b)); waiting.clear(); }, { signal, passive: true, capture: true });
  signal.addEventListener("abort", () => wanted.disconnect());
  const li = (text: string) => { const el = document.createElement("li"); el.className = "dl-sub"; el.textContent = text; return el; };

  // ------------------------------------------------------------ channel 000
  const onceChannel: Channel = { name: "000 · ONCE", group: "ONCE", stream: "once", once: true, logo: "/assets/logo-mark.svg" };
  let onceTimer = 0, thirdTimer = 0, branded: OnAir = null;
  /** ONCE's branding over channel 000's films: the logo and the clock all the time, what is on when it starts and then every
   *  10 minutes. Never over YouTube's player, whose page has its own bar. */
  function brand(now: OnAir) {
    branded = now;
    const box = q(".c0-brand"), third = q(".c0-third");
    clearInterval(thirdTimer); third.classList.remove("show"); box.hidden = !now;
    if (!now) return;
    q(".c0-third small").textContent = (now.live ? "LIVE  ·  " : "") + t("w.onair");
    q(".c0-third b").textContent = now.title;
    q(".c0-third span").textContent = now.source ? t("w.courtesy") + now.source : "";
    q<HTMLImageElement>(".c0-bug img").src = onceChannel.logo!;
    const from = Date.now();
    const tick = () => {
      q(".c0-bug time").textContent = new Date().toLocaleTimeString("id-ID", { hour: "2-digit", minute: "2-digit" });
      const s = ((Date.now() - from) / 1000) % 600;
      third.classList.toggle("show", s >= 4 && s < 16);
    };
    tick(); thirdTimer = window.setInterval(tick, 1000);
  }
  fetch("/api/public/channel000", { signal }).then((r) => (r.ok ? r.json() : null)).then((d) => {
    if (!d) return;
    onceChannel.name = "000 · " + (d.name || "ONCE");
    if (d.logo_url) onceChannel.logo = d.logo_url;
    renderList();
  }).catch(() => {});

  /** A song of channel 000: YouTube's own player, in our page that follows the schedule (public/channel/music.html). */
  function songs(show: boolean) {
    const had = video.parentElement!.querySelector("iframe");
    video.hidden = show;
    if (!show) had?.remove();
    if (!show || had) return;
    const f = document.createElement("iframe");
    f.src = "/channel/music.html?lang=" + (document.documentElement.lang || "id"); f.title = "ONCE 000"; f.allow = "autoplay; encrypted-media";
    video.after(f);
  }

  /** YouTube can't play it here: the ONCE loop until the next programme. */
  window.addEventListener("message", (e) => {
    const f = video.parentElement!.querySelector("iframe");
    if (!f || e.source !== f.contentWindow || !["once:fail", "once:skip"].includes(e.data)) return;
    songs(false); brand(null); video.loop = true; video.src = ONCE_INTRO; video.play().catch(() => {});
  }, { signal });

  // a film over before its time: the same loop until the next programme
  video.addEventListener("ended", () => { if (branded) { brand(null); video.loop = true; video.src = ONCE_INTRO; video.play().catch(() => {}); } }, { signal });

  function playOnce(user: boolean) {
    clearTimeout(onceTimer);
    const asked = Date.now();
    fetch("/api/public/channel000", { signal, cache: "no-store" }).then((r) => (r.ok ? r.json() : null)).catch(() => null).then((d) => {
      if (signal.aborted || !current?.once) return;
      const now: OnAir = d?.now || null;
      const grp = q(".w-group"); grp.dataset.dynamic = "1";
      grp.textContent = now ? now.title + (now.category ? " · " + now.category : "") : (d?.tagline || "ONCE");
      const src = now ? now.url : ONCE_INTRO;
      const at = now ? now.offset + (Date.now() - asked) / 1000 : 0;
      const song = /^https:\/\/www\.youtube\.com\/watch/.test(src);
      songs(song); brand(song || now?.url.endsWith("/channel000/live.m3u8") ? null : now); // ONCE's own stream has it in the picture
      gen++; if (hls) { hls.destroy(); hls = null; } // the programme before it
      if (song) { video.removeAttribute("src"); video.load(); message("", false); }
      video.loop = !now; // the intro loops; a programme ends and the next one follows
      const seek = () => { if (at > 1) try { video.currentTime = at; } catch { /* live stream: stays at its edge */ } };
      video.addEventListener("loadedmetadata", seek, { once: true, signal });
      // through the server: many hosts send no CORS on playlists, which browsers then refuse
      if (song) { /* playing in its own page */ } else if (/\.m3u8(\?|$)/i.test(src)) play("/api/public/channel000/hls?u=" + encodeURIComponent(src), user);
      else { const mine = ++gen; video.src = src; video.play().catch(() => {}); if (mine !== gen) return; }
      if (now) onceTimer = window.setTimeout(() => { if (current?.once) playOnce(false); }, Math.max(5000, Date.parse(now.end) - Date.now() + 1500));
    });
  }

  /** The app's own channel list, put together by the rules the LG app uses (webos/app/js/lib.js): one row per channel with
   *  its backup sources, national channels first. A browser may only play open https HLS, so the rest is named, not played. */
  function lineup(m3u: string): Channel[] {
    const rows = L.arrange(L.parseM3u(m3u).filter(L.isFree).concat(L.officialChannels()));
    return rows.map((e) => {
      const site = e.streams.find((u) => L.isOfficial(u)), streams = e.streams.filter((u) => /^https:/i.test(u) && !/\.mpd(\?|$)/i.test(u) && !L.isOfficial(u) && !closed(u));
      return { name: e.name, group: e.cat, logo: e.logos[0]?.replace(/^http:/, "https:"), stream: streams[0] || "", streams, site };
    });
  }
  /** Sources that answer only their own page or app: known, so the visitor need not wait for the refusal. */
  let blocked: string[] = [];
  const closed = (u: string) => {
    let host = ""; try { host = new URL(u).hostname.toLowerCase(); } catch { return true; }
    return ["pluto.tv", "ezdrm.detik.com", "live.cnnindonesia.com", "live.cnbcindonesia.com", "video.detik.com", "linier-gtv.rctiplus.id", "allcutv.rctiplus.id", ...blocked].some((b) => host === b || host.endsWith("." + b));
  };

  let every: Channel[] | null = null, asking = false;
  /** ONCE's list as the apps read it: first the copy that arrives compressed, then our own server's. */
  async function list(): Promise<Channel[]> {
    fetch("/api/public/channels/preview?q=000", { signal }).then((r) => (r.ok ? r.json() : null)).then((d) => { // hosts the admin has blocked
      if (!Array.isArray(d?.blocked_hosts) || !d.blocked_hosts.length) return;
      blocked = d.blocked_hosts;
      every?.forEach((c) => { c.streams = c.streams?.filter((u) => !closed(u)); if (c.streams) c.stream = c.streams[0] || ""; });
      if (every) show();
    }).catch(() => {});
    for (const u of LISTS) {
      try {
        const r = await fetch(u, { signal }); if (!r.ok) continue;
        const rows = lineup(await r.text()); if (rows.length) return rows;
      } catch { if (signal.aborted) break; }
    }
    throw new Error("no list");
  }

  function load() {
    if (every) { show(); return; }
    if (asking) return;
    asking = true;
    list().then((l) => {
      every = l; asking = false;
      if (signal.aborted) return;
      groups = L.CATS.filter((c) => l.some((x) => x.group === c));
      show();
      const want = opts.syncUrl ? new URLSearchParams(location.search).get("ch") : null;
      if (!current && want) {
        const plain = (n: string) => L.cleanName(n).toLowerCase(), hit = [onceChannel, ...l].find((c) => c.name.toLowerCase() === want.toLowerCase() || plain(c.name) === plain(want));
        if (hit) select(hit, false);
      }
    }).catch(() => { asking = false; if (signal.aborted) return; const l = q(".w-list"); l.classList.remove("busy"); l.textContent = ""; l.append(li(t("w.offline"))); });
  }

  /** The rows for the search and the category. In each category, what plays here comes before what needs the app. */
  function show() {
    const s = q<HTMLInputElement>(".w-search").value.trim().toLowerCase(), order = (c: Channel) => groups.indexOf(c.group) * 2 + (c.stream || c.site ? 0 : 1);
    channels = (every || []).filter((c) => (!group || c.group === group) && (!s || c.name.toLowerCase().includes(s) || t("cat." + c.group).toLowerCase().includes(s)));
    channels = channels.map((c, i) => [c, i] as const).sort((a, b) => order(a[0]) - order(b[0]) || a[1] - b[1]).map(([c]) => c);
    if (!group && "000 once".includes(s)) channels.unshift(onceChannel);
    q(".w-list").classList.remove("busy"); renderGroups(); renderList(true);
  }

  function renderGroups() {
    const box = q(".w-groups");
    box.textContent = "";
    ["", ...groups].forEach((g) => {
      const b = document.createElement("button");
      b.type = "button"; b.className = "chip-btn" + (g === group ? " on" : "");
      b.textContent = g ? t("cat." + g) : t("w.all");
      b.setAttribute("aria-pressed", String(g === group));
      b.addEventListener("click", () => { group = g; show(); });
      box.appendChild(b);
    });
  }

  // the list is long: a hundred rows at a time, the next ones when the end comes near
  let shown = 100;
  const more = new IntersectionObserver((es) => { if (es.some((e) => e.isIntersecting)) { const at = shown; shown += 100; rows(at); } }, { rootMargin: "600px" });
  signal.addEventListener("abort", () => more.disconnect());
  function renderList(fresh = false) {
    const list = q(".w-list");
    if (list.classList.contains("busy")) return; // still loading: channel 000 may answer before the directory
    const top = fresh ? 0 : list.scrollTop;
    if (fresh) shown = 100;
    wanted.disconnect(); waiting.clear(); list.textContent = "";
    if (!channels.length) { list.append(li(t("w.none"))); return; }
    rows(0); list.scrollTop = top;
  }
  function rows(from: number) {
    const list = q(".w-list"); more.disconnect();
    channels.slice(from, shown).forEach((c) => {
      const item = document.createElement("li");
      const b = document.createElement("button");
      b.type = "button"; b.className = "w-row" + (c.name === current?.name ? " on" : "") + (c.stream || c.site ? "" : " off");
      if (c.name === current?.name) b.setAttribute("aria-current", "true");
      const logo = document.createElement("span"); logo.className = "ch-logo";
      showLogo(logo, c);
      const meta = document.createElement("span"); meta.className = "ch-meta";
      const name = document.createElement("b"); name.textContent = c.name;
      const sub = document.createElement("small"); sub.textContent = label(c) + (c.stream ? "" : " · " + t(c.site ? "w.onsite" : "w.inapp"));
      meta.append(name, sub);
      b.append(logo, meta);
      b.addEventListener("click", () => select(c, true));
      item.appendChild(b); list.appendChild(item);
    });
    if (shown < channels.length && list.lastElementChild) more.observe(list.lastElementChild);
  }

  // ------------------------------------------------------------ playback
  const label = (c: Channel) => (c.once ? c.group : t("cat." + c.group));
  function message(text: string, showApp: boolean) {
    q(".screen-msg").hidden = !text;
    const p = q(".msg-text"); p.dataset.dynamic = "1"; p.textContent = text;
    q(".msg-app").hidden = !showApp;
    const site = q<HTMLAnchorElement>(".msg-site"); site.hidden = !showApp || !current?.site; if (current?.site) site.href = current.site;
  }

  function select(c: Channel, user: boolean) {
    current = c;
    const name = q(".w-name"); name.dataset.dynamic = "1"; name.textContent = c.name;
    const grp = q(".w-group"); grp.dataset.dynamic = "1"; grp.textContent = label(c);
    const logo = q(".w-logo"); logo.textContent = "";
    showLogo(logo, c, true);
    if (opts.syncUrl) {
      document.title = c.name + " · ONCE";
      const url = new URL(location.href); url.searchParams.set("ch", c.name); history.replaceState(null, "", url);
    }
    renderList();
    stop();
    feed = 0;
    if (!c.stream) { q(".w-live").hidden = true; message(t(c.site ? "w.site" : "w.cant"), true); return; }
    message(t("w.loading"), false);
    if (c.once) { playOnce(user); return; }
    play(c.stream, user);
  }

  function stop() { brand(null);
    gen++;
    clearTimeout(onceTimer); video.loop = false; songs(false);
    if (hls) { hls.destroy(); hls = null; }
    video.removeAttribute("src"); video.load();
  }

  /** Kept for this visit only (session storage may be blocked). */
  function remember(k: string, v?: string) {
    try { if (v === undefined) return sessionStorage.getItem("once_" + k); sessionStorage.setItem("once_" + k, v); } catch { /* private window */ }
    return null;
  }

  let gen = 0; // bumps on every channel change, so a late hls.js load for an old channel is dropped
  function play(src: string, user: boolean) {
    const mine = ++gen;
    const start = () => video.play().catch(() => { /* autoplay blocked: the controls stay available */ });
    if (native) { video.src = src; start(); return; }
    import("hls.js").then(({ default: Hls }) => {
      if (signal.aborted || mine !== gen) return;
      if (!Hls.isSupported()) { message(t("w.cant"), true); return; }
      // A slow connection: start at the speed it had last time, stay further behind live with each stall (hls.js never
      // jumps ahead by itself then), and try again before giving up.
      const speed = Number(remember("bw")) || 0;
      let late = Math.min(30, Number(remember("late:" + src)) || 0), dry: number[] = [], tries = 0, up = 0, calm = Date.now();
      const h = hls = new Hls({
        enableWorker: false, maxBufferLength: 60, backBufferLength: 30, capLevelToPlayerSize: true,
        liveSyncDuration: 18 + late, liveMaxLatencyDuration: 150 + late, abrBandWidthFactor: 0.8, abrBandWidthUpFactor: 0.6,
        ...(speed > 0 ? { abrEwmaDefaultEstimate: Math.max(300_000, Math.min(20_000_000, speed)) } : {}),
      });
      h.on(Hls.Events.ERROR, (_e, d) => {
        if (d.details === Hls.ErrorDetails.BUFFER_STALLED_ERROR && up && Date.now() - up > 10_000) {
          const now = calm = Date.now(); dry = dry.filter((t) => now - t < 180_000); dry.push(now);
          if (dry.length >= 2) { dry = []; late = Math.min(30, late + 10); remember("late:" + src, String(late)); h.config.liveSyncDuration = 18 + late; }
        }
        if (!d.fatal) return;
        if (++tries > 4 || !up) { fail(); return; }
        if (d.type === Hls.ErrorTypes.MEDIA_ERROR) h.recoverMediaError();
        else setTimeout(() => { if (mine === gen && hls === h) h.startLoad(); }, 1000 * tries);
      });
      h.on(Hls.Events.FRAG_BUFFERED, () => { up ||= Date.now(); tries = 0; if (late && Date.now() - calm > 600_000) { calm = Date.now(); late -= 10; remember("late:" + src, String(late)); h.config.liveSyncDuration = 18 + late; } if (h.bandwidthEstimate > 0) remember("bw", String(Math.round(h.bandwidthEstimate))); });
      hls.loadSource(src); hls.attachMedia(video);
      hls.on(Hls.Events.MANIFEST_PARSED, start);
    }).catch(fail);
    if (user) video.focus({ preventScroll: true });
  }
  let feed = 0; // the source of the channel now being tried; the next one takes over when it fails
  function fail() {
    stop(); q(".w-live").hidden = true;
    const next = current?.streams?.[++feed];
    if (next) { message(t("w.loading"), false); play(next, false); return; }
    message(t(current?.site ? "w.site" : "w.cant"), true);
  }

  on(video, "playing", () => { message("", false); q(".w-live").hidden = false; });
  on(video, "error", () => { if (video.getAttribute("src")) fail(); });

  // ------------------------------------------------------------ prev/next and keys
  function step(d: number) {
    const list = playable(); if (!list.length) return;
    const i = current ? list.findIndex((c) => c.name === current!.name) : -1;
    select(list[(i + d + list.length) % list.length], true);
  }
  on(q(".w-prev"), "click", () => step(-1));
  on(q(".w-next"), "click", () => step(1));
  on(document, "keydown", (e) => {
    const target = e.target as HTMLElement;
    // on /watch the keys are the remote; elsewhere (the admin) only while focus is inside the player
    if (!opts.syncUrl && !root.contains(target)) return;
    if (target.closest("input, textarea, select") || e.metaKey || e.ctrlKey || e.altKey) return;
    if (e.key === "ArrowUp" || e.key === "PageUp") { e.preventDefault(); step(-1); }
    else if (e.key === "ArrowDown" || e.key === "PageDown") { e.preventDefault(); step(1); }
    else if (e.key === "m" || e.key === "M") video.muted = !video.muted;
    else if (e.key === "f" || e.key === "F") {
      if (document.fullscreenElement) document.exitFullscreen(); else q(".screen").requestFullscreen?.();
    }
  });

  let typing = 0;
  on(q(".w-search"), "input", () => { clearTimeout(typing); typing = window.setTimeout(load, 150); });

  applyLang(opts.i18n ? pickLang() : "en");
  load();
  return stop;
}

export default function WatchPlayer({ i18n = false, syncUrl = false, heading = "h1" }: { i18n?: boolean; syncUrl?: boolean; heading?: "h1" | "h2" }) {
  const ref = useRef<HTMLElement>(null);
  useEffect(() => {
    const ac = new AbortController();
    const stop = init(ref.current!, ac.signal, { i18n, syncUrl });
    return () => { ac.abort(); stop(); };
  }, [i18n, syncUrl]);
  const H = heading;
  return (
    <main className="watch" ref={ref}>
      <section className="stage" aria-label="Player" data-i18n-label="w.player">
        <div className="screen">
          <video playsInline controls preload="none"></video>
          <div className="c0-brand" aria-hidden="true" hidden>
            <div className="c0-bug"><img src="/assets/logo-mark.svg" alt="" /><time></time></div>
            <div className="c0-third"><small></small><b></b><span></span></div>
          </div>
          <div className="screen-msg">
            <p className="msg-text" data-i18n="w.pick">Pick a channel to start watching.</p>
            <a className="btn small msg-site" target="_blank" rel="noopener noreferrer" href="/watch" hidden data-i18n="w.opensite">Watch on the official site</a>
            <a className="btn ghost small msg-app" href="/#start" hidden data-i18n="w.app">Get the ONCE app</a>
          </div>
        </div>
        <div className="now">
          <div className="ch-logo w-logo" aria-hidden="true">▶</div>
          <div className="now-meta">
            <span className="live-badge w-live" hidden><i></i>LIVE</span>
            <H className="w-name" data-i18n="w.title">Live TV in your browser</H>
            <p className="w-group" data-i18n="w.sub">Free public channels. Nothing to install.</p>
          </div>
          <div className="now-actions">
            <button className="round w-prev" type="button" data-i18n-label="w.prev" aria-label="Previous channel"><span aria-hidden="true">‹</span></button>
            <button className="round w-next" type="button" data-i18n-label="w.next" aria-label="Next channel"><span aria-hidden="true">›</span></button>
          </div>
        </div>
        <p className="dl-sub" data-i18n="w.note">The same channels as in the ONCE app. A browser can only play open streams: the ones marked “app” need ONCE on a TV, phone or computer.</p>
      </section>
      <aside className="guide" aria-label="Channels">
        <input className="input w-search" type="search" placeholder="Search channels" aria-label="Search channels" />
        <div className="pills-row w-groups"></div>
        <ol className="w-list busy"><li className="dl-sub" data-i18n="exp.loading">Loading public directory…</li></ol>
      </aside>
    </main>
  );
}
