import type { Metadata } from "next";
import HomeScript from "./home-script";
import { SITE, jsonLd } from "@/lib/site";

export const metadata: Metadata = {
  title: "ONCE: Free Open-Source Android TV Launcher & Live TV App",
  description:
    "ONCE (One Calm Experience) is a free, open-source home screen launcher and live TV player for Android TV, Google TV, Android phones, macOS, Windows and Linux. No ads, no account, runs on 1 GB TV sticks. Available worldwide in English, Bahasa Indonesia, Chinese and Arabic.",
  keywords: ["Android TV launcher", "Google TV home screen", "free live TV app", "IPTV player", "open source TV launcher", "Mi TV Stick launcher", "no ads TV app", "M3U player", "ONCE"],
  alternates: {
    canonical: SITE + "/",
    languages: { en: SITE + "/?lang=en", id: SITE + "/?lang=id", "zh-Hans": SITE + "/?lang=zh", ar: SITE + "/?lang=ar", "x-default": SITE + "/" },
  },
};

export default function Home() {
  return (
    <>
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(jsonLd) }} />
      <svg xmlns="http://www.w3.org/2000/svg" width="0" height="0" id="sprite" style={{position:"absolute"}} aria-hidden="true" focusable="false"><symbol id="i-star" viewBox="0 0 24 24"><path d="M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z"/></symbol><symbol id="i-globe" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10"/><path d="M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20"/><path d="M2 12h20"/></symbol><symbol id="i-tv" viewBox="0 0 24 24"><rect width="20" height="15" x="2" y="7" rx="2"/><path d="m17 2-5 5-5-5"/></symbol><symbol id="i-phone" viewBox="0 0 24 24"><rect width="14" height="20" x="5" y="2" rx="2"/><path d="M12 18h.01"/></symbol><symbol id="i-monitor" viewBox="0 0 24 24"><rect width="20" height="14" x="2" y="3" rx="2"/><path d="M8 21h8M12 17v4"/></symbol><symbol id="i-sparkles" viewBox="0 0 24 24"><path d="M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z"/><path d="M20 3v4M22 5h-4M4 17v2M5 18H3"/></symbol><symbol id="i-tower" viewBox="0 0 24 24"><path d="M4.9 16.1C1 12.2 1 5.8 4.9 1.9M7.8 4.7a6.14 6.14 0 0 0-.8 7.5M16.2 4.8c2 2 2.26 5.11.8 7.47M19.1 1.9a9.96 9.96 0 0 1 0 14.1M9.5 18h5m-6.5 4 4-11 4 11"/><circle cx="12" cy="9" r="2"/></symbol><symbol id="i-bell" viewBox="0 0 24 24"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/></symbol><symbol id="i-users" viewBox="0 0 24 24"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/></symbol><symbol id="i-sliders" viewBox="0 0 24 24"><path d="M21 4h-7M10 4H3M21 12h-9M8 12H3M21 20h-5M12 20H3M14 2v4M8 10v4M16 18v4"/></symbol><symbol id="i-moon" viewBox="0 0 24 24"><path d="M18 5h4M20 3v4"/><path d="M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401"/></symbol><symbol id="i-wand" viewBox="0 0 24 24"><path d="m21.64 3.64-1.28-1.28a1.21 1.21 0 0 0-1.72 0L2.36 18.64a1.21 1.21 0 0 0 0 1.72l1.28 1.28a1.2 1.2 0 0 0 1.72 0L21.64 5.36a1.2 1.2 0 0 0 0-1.72"/><path d="m14 7 3 3M5 6v4M19 14v4M10 2v2M7 8H3M21 16h-4M11 3H9"/></symbol><symbol id="i-gamepad" viewBox="0 0 24 24"><path d="M6 11h4M8 9v4M15 12h.01M18 10h.01"/><path d="M17.32 5H6.68a4 4 0 0 0-3.978 3.59c-.006.052-.01.101-.017.152C2.604 9.416 2 14.456 2 16a3 3 0 0 0 3 3c1 0 1.5-.5 2-1l1.414-1.414A2 2 0 0 1 9.828 16h4.344a2 2 0 0 1 1.414.586L17 18c.5.5 1 1 2 1a3 3 0 0 0 3-3c0-1.545-.604-6.584-.685-7.258-.007-.05-.011-.1-.017-.151A4 4 0 0 0 17.32 5z"/></symbol><symbol id="i-lock" viewBox="0 0 24 24"><rect width="18" height="11" x="3" y="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></symbol><symbol id="i-file" viewBox="0 0 24 24"><path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4M10 9H8M16 13H8M16 17H8"/></symbol><symbol id="i-house" viewBox="0 0 24 24"><path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8"/><path d="M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/></symbol><symbol id="i-record" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10"/><circle cx="12" cy="12" r="3" fill="currentColor"/></symbol><symbol id="i-wrench" viewBox="0 0 24 24"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"/></symbol><symbol id="i-bug" viewBox="0 0 24 24"><path d="m8 2 1.88 1.88M14.12 3.88 16 2M9 7.13v-1a3.003 3.003 0 1 1 6 0v1"/><path d="M12 20c-3.3 0-6-2.7-6-6v-3a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v3c0 3.3-2.7 6-6 6M12 20v-9M6.53 9C4.6 8.8 3 7.1 3 5M6 13H2M3 21c0-2.1 1.7-3.9 3.8-4M20.97 5c0 2.1-1.6 3.8-3.5 4M22 13h-4M17.2 17c2.1.1 3.8 1.9 3.8 4"/></symbol><symbol id="i-x" viewBox="0 0 24 24"><path d="M18 6 6 18M6 6l12 12"/></symbol></svg>

      <div className="aurora" aria-hidden="true"><span></span><span></span><span></span></div>

      <div className="live-notice" id="live-notice" hidden>
        <span className="dot"></span>
        <span id="live-notice-text"></span>
        <button id="btn-open-update-modal" hidden data-i18n="notice.view">See update</button>
      </div>

      <header className="nav" id="top">
        <a className="brand" href="#top"><img src="/assets/logo-mark.svg" alt="" width="28" height="28" /><span>ONCE</span></a>
        <nav className="links">
          <a href="#features" data-i18n="nav.features">Features</a>
          <a href="/watch" data-i18n="nav.watch">Watch</a>
          <a href="#explore" data-i18n="nav.explore">Channels</a>
          <a href="#start" data-i18n="nav.start">Download</a>
          <a href="#tools" data-i18n="nav.tools">Tools</a>
          <a href="#faq" data-i18n="nav.faq">FAQ</a>
        </nav>
        <div className="nav-right">
          <div className="lang" role="group" aria-label="Language">
            <button data-lang="en">EN</button><button data-lang="id">ID</button><button data-lang="zh">中文</button><button data-lang="ar">العربية</button>
          </div>
          <a className="gh" href="https://github.com/fk0u/once-home" aria-label="GitHub">
            <svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor" aria-hidden="true"><path d="M12 .5a11.5 11.5 0 0 0-3.64 22.41c.58.1.79-.25.79-.56v-2c-3.2.7-3.88-1.37-3.88-1.37-.53-1.33-1.28-1.69-1.28-1.69-1.05-.72.08-.7.08-.7 1.16.08 1.77 1.19 1.77 1.19 1.03 1.77 2.7 1.26 3.36.96.1-.75.4-1.26.73-1.55-2.55-.29-5.24-1.28-5.24-5.69 0-1.26.45-2.29 1.19-3.1-.12-.29-.52-1.46.11-3.05 0 0 .97-.31 3.17 1.18a11 11 0 0 1 5.78 0c2.2-1.49 3.17-1.18 3.17-1.18.63 1.59.23 2.76.11 3.05.74.81 1.19 1.84 1.19 3.1 0 4.42-2.7 5.4-5.26 5.68.41.36.78 1.06.78 2.14v3.17c0 .31.21.67.8.56A11.5 11.5 0 0 0 12 .5Z"/></svg>
            <span id="stars"><svg className="ic" aria-hidden="true"><use href="#i-star"/></svg> <b id="stars-n"></b></span>
          </a>
        </div>
      </header>

      <main>
      <section className="hero hero-centered">
        <div className="hero-text reveal">
          <button className="pill" id="version-pill" type="button"><span className="dot"></span><span data-i18n="hero.badge">Open source · GPL-3.0</span> <b id="version">v3.5.0</b></button>
          <h1 data-i18n="hero.title">You choose what to watch.</h1>
          <p className="lead" data-i18n="hero.lead">ONCE: calm, simple TV for the whole family. A free, open-source glass TV home & smart live TV player for Android TV, Android phones, Mac, Windows PC and Debian/Ubuntu Linux. Light enough for a 1 GB TV stick.</p>
          <div className="cta">
            <a className="btn cyan" id="cta-download" href="#start"><span data-i18n="hero.download">Download</span> <small id="cta-os"></small></a>
            <a className="btn ghost" href="/watch"><span data-i18n="w.title">Live TV in your browser</span></a>
            <a className="btn ghost" href="https://github.com/fk0u/once-home"><span data-i18n="hero.source">View source</span></a>
            <a className="btn ghost" href="https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n" rel="noopener">WhatsApp</a>
          </div>
          <p className="works"><span data-i18n="hero.works">Works on</span> <b>Android TV</b><b>Android</b><b>macOS</b><b>Windows</b><b>Linux</b></p>
          <ul className="stats">
            <li id="hero-stat-channels" hidden><b id="stat-channels">…</b><span data-i18n="stats.channels">channels indexed</span></li>
            <li id="hero-stat-countries" hidden><b id="stat-countries">…</b><span data-i18n="stats.countries">countries</span></li>
            <li><b>1 GB</b><span data-i18n="stats.ram">RAM is enough</span></li>
            <li><b>0</b><span data-i18n="stats.ads">ads, no root</span></li>
          </ul>
        </div>
        <div className="wave-showcase reveal" aria-label="ONCE previews">
          <a className="wave-tile t1" href="/watch"><img src="/assets/shots/v2/02-beranda.jpg" alt="" loading="eager" /></a>
          <a className="wave-tile t2" href="/watch"><img src="/assets/shots/mobile-v4/01-beranda.jpg" alt="" loading="eager" /></a>
          <a className="wave-tile t3" href="/watch"><img src="/assets/shots/v2/03-hero-aksi.jpg" alt="" loading="eager" /></a>
          <a className="wave-tile t4" href="/watch"><img src="/assets/shots/mobile-v4/04-tv-live.jpg" alt="" loading="eager" /></a>
          <a className="wave-tile t5" href="/watch"><img src="/assets/shots/v2/06-pusat-kontrol.jpg" alt="" loading="eager" /></a>
          <a className="wave-tile t6" href="/watch"><img src="/assets/shots/mobile-v4/03-halaman-saluran.jpg" alt="" loading="eager" /></a>
          <a className="wave-tile t7" href="/watch"><img src="/assets/shots/v2/04-launchpad.jpg" alt="" loading="eager" /></a>
        </div>
      </section>

      <section className="section world-section">
        <h2 className="reveal" data-i18n="world.title">Channels from around the world</h2>
        <p className="sub reveal" data-i18n="world.sub">Public broadcasts sorted by region, language, and category — ready on TV, phone, desktop, and browser.</p>
        <div className="world-grid reveal">
          <a className="world-card wc-news" href="/watch">
            <span className="wc-tag" data-i18n="world.live">LIVE</span>
            <div><h3 data-i18n="world.c1.t">News & Live</h3><p data-i18n="world.c1.d">24/7 national & international headlines in your language.</p></div>
          </a>
          <a className="world-card wc-sports" href="/watch">
            <span className="wc-tag" data-i18n="world.live">LIVE</span>
            <div><h3 data-i18n="world.c2.t">Sports & Arena</h3><p data-i18n="world.c2.d">Matches, highlights, and live commentary across regions.</p></div>
          </a>
          <a className="world-card wc-family" href="/watch">
            <span className="wc-tag" data-i18n="world.family_tag">FAMILY</span>
            <div><h3 data-i18n="world.c3.t">Kids & Family</h3><p data-i18n="world.c3.d">Safe channels with PIN-locked Kids profile on TV.</p></div>
          </a>
          <a className="world-card wc-culture" href="/watch">
            <span className="wc-tag" id="world-count"><svg className="ic" aria-hidden="true"><use href="#i-globe"/></svg></span>
            <div><h3 data-i18n="world.c4.t">Movies & Culture</h3><p data-i18n="world.c4.d">Documentaries, cinema, music, and local community TV.</p></div>
          </a>
        </div>
      </section>

      <section className="telemetry-bar reveal" aria-label="Live network statistics">
        <div className="telemetry-card">
          <div className="metric-item"><small data-i18n="pulse.installed">Installed Devices</small><strong id="stat-installed">—</strong><span data-i18n="pulse.installed_sub">All platforms combined</span></div>
          <div className="metric-item"><small data-i18n="pulse.active24">Active Last 24h</small><strong id="stat-active24">—</strong><span data-i18n="pulse.active24_sub">Recent TVs & apps</span></div>
          <div className="metric-item"><small data-i18n="pulse.online">Online Now (Push)</small><strong id="stat-online">—</strong><span data-i18n="pulse.online_sub">Real-time SSE stream</span></div>
          <div className="metric-item"><small data-i18n="pulse.release">Latest Build</small><strong id="stat-rel">—</strong><span id="stat-rel-date" data-i18n="pulse.release_sub">Auto-checked via SHA-256</span></div>
        </div>
      </section>

      <section id="screens" className="section">
        <h2 className="reveal" data-i18n="screens.title">See it in action</h2>
        <p className="sub reveal" data-i18n="screens.sub">Real screenshots from a Mi TV Stick and an Android phone.</p>
        <div className="tv-frame reveal">
          <div className="tv-screen">
            <img className="slide on" src="/assets/shots/v2/02-beranda.jpg" alt="" data-cap="cap.home" />
            <img className="slide" src="/assets/shots/v2/03-hero-aksi.jpg" alt="" data-cap="cap.hero" loading="lazy" />
            <img className="slide" src="/assets/shots/v2/04-launchpad.jpg" alt="" data-cap="cap.launchpad" loading="lazy" />
            <img className="slide" src="/assets/shots/v2/06-pusat-kontrol.jpg" alt="" data-cap="cap.cc" loading="lazy" />
            <img className="slide" src="/assets/shots/v2/07-asisten.jpg" alt="" data-cap="cap.assistant" loading="lazy" />
            <img className="slide" src="/assets/shots/v2/05-jadwal-shalat.jpg" alt="" data-cap="cap.prayer" loading="lazy" />
            <img className="slide" src="/assets/shots/v2/09-hubungkan-hp.jpg" alt="" data-cap="cap.pair" loading="lazy" />
          </div>
          <div className="tv-stand"></div>
        </div>
        <div className="carousel-nav reveal">
          <button className="round" id="slide-prev" type="button" aria-label="Previous"><span aria-hidden="true">‹</span></button>
          <div className="dots" id="dots"></div>
          <button className="round" id="slide-next" type="button" aria-label="Next"><span aria-hidden="true">›</span></button>
        </div>
        <p className="caption reveal" id="caption"></p>
        <div className="phones" tabIndex={0} aria-label="Phone screenshots">
          <figure className="phone reveal"><img src="/assets/shots/mobile-v4/01-beranda.jpg" alt="" loading="lazy" /><figcaption data-i18n="cap.phome">Home</figcaption></figure>
          <figure className="phone reveal"><img src="/assets/shots/mobile-v4/04-tv-live.jpg" alt="" loading="lazy" /><figcaption data-i18n="cap.plive">Live TV</figcaption></figure>
          <figure className="phone reveal"><img src="/assets/shots/mobile-v4/03-halaman-saluran.jpg" alt="" loading="lazy" /><figcaption data-i18n="cap.pchannel">Channel page</figcaption></figure>
          <figure className="phone reveal"><img src="/assets/shots/mobile-v4/02-mini-player.jpg" alt="" loading="lazy" /><figcaption data-i18n="cap.pmini">Mini player</figcaption></figure>
        </div>
      </section>

      <section id="features" className="section">
        <h2 className="reveal" data-i18n="features.title">One home for everything you watch</h2>
        <p className="sub reveal" data-i18n="features.sub">Multi-stage fuzzy server selection, DASH/DRM support, and live push updates on every screen.</p>
        <div className="tabs reveal" role="tablist">
          <button role="tab" id="tab-tv" className="on" aria-selected="true" aria-controls="panel-tv" tabIndex={0} data-tab="tv"><svg className="ic" aria-hidden="true"><use href="#i-tv"/></svg> <span data-i18n="tab.tv">TV Launcher</span></button>
          <button role="tab" id="tab-phone" aria-selected="false" aria-controls="panel-phone" tabIndex={-1} data-tab="phone"><svg className="ic" aria-hidden="true"><use href="#i-phone"/></svg> <span data-i18n="tab.phone">Phone & Tablet</span></button>
          <button role="tab" id="tab-desktop" aria-selected="false" aria-controls="panel-desktop" tabIndex={-1} data-tab="desktop"><svg className="ic" aria-hidden="true"><use href="#i-monitor"/></svg> <span data-i18n="tab.desktop">Desktop & Web</span></button>
        </div>
        <div className="grid features" role="tabpanel" id="panel-tv" aria-labelledby="tab-tv" tabIndex={0} data-panel="tv">
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-sparkles"/></svg></i><h3 data-i18n="f.tv1.t">Built for Android TV</h3><p data-i18n="f.tv1.d">Full glass landscape launcher tailored for D-pad TV remotes, Mi TV Stick (1 GB RAM), and 4K displays.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-tower"/></svg></i><h3 data-i18n="f.tv2.t">Fuzzy Multi-Stage Live Engine</h3><p data-i18n="f.tv2.d">Tests all servers per channel, scores latency, bitrate & EWMA reliability, and switches smoothly.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-bell"/></svg></i><h3 data-i18n="f.tv3.t">Pop-up Update & Push Alerts</h3><p data-i18n="f.tv3.d">Interactive modal pop-ups with SHA-256 verification and real-time push notifications even without Google Play.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-users"/></svg></i><h3 data-i18n="f.tv4.t">Family profiles & CC/Audio</h3><p data-i18n="f.tv4.d">Me, Guest, and PIN-locked Kids profiles plus closed captions and multi-audio track switching.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-sliders"/></svg></i><h3 data-i18n="f.tv5.t">Control Center</h3><p data-i18n="f.tv5.d">Volume, Wi-Fi, Bluetooth, wallpaper, weather, sleep timer, assistant and updates in one place.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-moon"/></svg></i><h3 data-i18n="f.tv6.t">Prayer times & more</h3><p data-i18n="f.tv6.d">Prayer times with adhan, weather, a Gemini assistant, Home Assistant and gamepad support.</p></article>
        </div>
        <div className="grid features" role="tabpanel" id="panel-phone" aria-labelledby="tab-phone" tabIndex={0} data-panel="phone" hidden>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-wand"/></svg></i><h3 data-i18n="f.ph1.t">Push ONCE over Wi-Fi</h3><p data-i18n="f.ph1.d">Install the main TV app onto your TV Stick over Wi-Fi without needing a laptop.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-gamepad"/></svg></i><h3 data-i18n="f.ph2.t">Smart Touch Remote</h3><p data-i18n="f.ph2.d">Swipe pad, volume slider, numbers, media keys, power, sleep timer, and typing straight onto the TV.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-tv"/></svg></i><h3 data-i18n="f.ph3.t">Live TV & PiP in your pocket</h3><p data-i18n="f.ph3.d">Mini player, DASH ClearKey/Widevine support, channel pages, and typo-tolerant fuzzy search.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-bell"/></svg></i><h3 data-i18n="f.ph4.t">Instant Update Modals</h3><p data-i18n="f.ph4.d">Get notified immediately when updates or channel notices arrive, with one-tap APK install.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-lock"/></svg></i><h3 data-i18n="f.ph5.t">Connect without codes</h3><p data-i18n="f.ph5.d">On the same Wi-Fi, tap your TV and press OK on it. On another network, use the QR code or PIN.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-file"/></svg></i><h3 data-i18n="f.ph6.t">Send log</h3><p data-i18n="f.ph6.d">One tap collects phone + TV diagnostic logs without tokens or passwords.</p></article>
        </div>
        <div className="grid features" role="tabpanel" id="panel-desktop" aria-labelledby="tab-desktop" tabIndex={0} data-panel="desktop" hidden>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-monitor"/></svg></i><h3 data-i18n="f.pc1.t">macOS, Windows & Linux Player</h3><p data-i18n="f.pc1.d">HLS + DASH ClearKey + seamless WebPlayer EME handoff for Widevine/PlayReady streams.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-bell"/></svg></i><h3 data-i18n="f.pc2.t">Instant Update & Push Alerts</h3><p data-i18n="f.pc2.d">Receive macOS/Windows system notifications and interactive SHA-256 verified update modals.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-house"/></svg></i><h3 data-i18n="f.pc3.t">IPTV server for the home</h3><p data-i18n="f.pc3.d">Authenticated playlist & EPG relay for TVs, phones, VLC, Kodi and TiviMate.</p></article>
          <article className="card reveal"><i><svg className="ic" aria-hidden="true"><use href="#i-record"/></svg></i><h3 data-i18n="f.pc4.t">DVR Recording & Mirroring</h3><p data-i18n="f.pc4.d">Record shows from the EPG and mirror/control your Android TV from your computer.</p></article>
        </div>
      </section>

      <section id="explore" className="section">
        <h2 className="reveal" data-i18n="exp.title">Live Channel Directory</h2>
        <p className="sub reveal" data-i18n="exp.sub">Explore indexed public & regional streams directly from ONCE's directory (no video streams hosted here).</p>
        <div className="toolbar reveal">
          <input className="input grow" id="ch-search" type="search" placeholder="Search channel or category (e.g. TVRI, News, Sports)..." aria-label="Search channels" />
          <button className="btn ghost small" id="ch-refresh" type="button" data-i18n="exp.refresh">Refresh</button>
        </div>
        <div className="pills-row reveal" id="ch-groups"></div>
        <div className="channel-grid reveal" id="ch-grid"><p className="dl-sub" data-i18n="exp.loading">Loading public directory…</p></div>
      </section>

      <section id="start" className="section">
        <h2 className="reveal" data-i18n="start.title">Which device are you installing on?</h2>
        <p className="sub reveal" data-i18n="start.sub">Clear, everyday names — so you never install a phone remote by mistake on your TV (or vice versa).</p>

        <div className="tabs reveal" role="group" aria-label="Filter downloads by device" id="dl-filter">
          <button className="on" aria-pressed="true" data-filter="all" type="button" data-i18n="dl.filter.all">All devices</button>
          <button aria-pressed="false" data-filter="tv" type="button" ><svg className="ic" aria-hidden="true"><use href="#i-tv"/></svg> <span data-i18n="dl.filter.tv">Smart TV / Box</span></button>
          <button aria-pressed="false" data-filter="phone" type="button" ><svg className="ic" aria-hidden="true"><use href="#i-phone"/></svg> <span data-i18n="dl.filter.phone">Android Phone</span></button>
          <button aria-pressed="false" data-filter="desktop" type="button" ><svg className="ic" aria-hidden="true"><use href="#i-monitor"/></svg> <span data-i18n="dl.filter.desktop">Mac / Windows / Linux</span></button>
        </div>

        <div className="grid downloads">
          <article className="card dl reveal" data-os="android" data-kind="tv">
            <span className="role-tag" data-i18n="dl.main.badge">Android TV Only · Google TV / TV Stick</span>
            <h3><svg className="ic" aria-hidden="true"><use href="#i-tv"/></svg> <span data-i18n="dl.tv.t">For Android TV / TV Box (Not for Phones)</span></h3>
            <ol>
              <li data-i18n="dl.tv.1">Install strictly on your Android TV / Mi TV Stick / Google TV for the full glass TV launcher & Live TV experience.</li>
              <li data-i18n="dl.tv.2">Requires Android TV (leanback) and landscape TV remote navigation — Android phones should use ONCE instead.</li>
              <li data-i18n="dl.tv.3">Or push it wirelessly from a phone using the ONCE app over Wi-Fi.</li>
            </ol>
            <a className="btn primary small" id="dl-main-apk" href="https://github.com/fk0u/once-home/releases/latest/download/ONCE-Android-TV.apk" data-i18n="dl.main.btn">Download TV Launcher (APK)</a>
            <p className="dl-sub"><code id="code-main-apk">ONCE-Android-TV.apk</code> · <span data-i18n="dl.main.label">TV icon name: <b>ONCE Home</b></span></p>
          </article>

          <article className="card dl reveal" data-os="android" data-kind="phone">
            <span className="role-tag green" data-i18n="dl.rem.badge">Android Phone & Tablet</span>
            <h3><svg className="ic" aria-hidden="true"><use href="#i-phone"/></svg> <span data-i18n="dl.ph.t">For Android Phone & Tablet (Watch + Remote + Setup TV)</span></h3>
            <ol>
              <li data-i18n="dl.ph.1">Watch Live TV on phones & tablets with responsive grid/landscape fullscreen, DASH/DRM support, and PiP mode.</li>
              <li data-i18n="dl.ph.2">Built-in TV Control & Setup wizard: pair via QR and push ONCE Home to your TV over Wi-Fi with zero laptop.</li>
              <li data-i18n="dl.ph.3">Receive real-time announcements, EPG alerts, and one-tap updates.</li>
            </ol>
            <div className="row">
              <a className="btn primary small" id="dl-remote-apk" href="https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk" data-i18n="dl.rem.btn">Download Phone & Tablet App (APK)</a>
            </div>
            <p className="dl-sub"><code id="code-remote-apk">ONCE-Phone-and-Tablet.apk</code> · <span data-i18n="dl.rem.label">Android icon name: <b>ONCE</b></span></p>
          </article>

          <article className="card dl reveal" data-os="mac" data-kind="desktop">
            <span className="role-tag amber" data-i18n="dl.desk.badge">macOS · Windows · Linux</span>
            <h3><svg className="ic" aria-hidden="true"><use href="#i-monitor"/></svg> <span data-i18n="dl.desk.t">For Desktop (Mac, Windows & Linux)</span></h3>
            <ol>
              <li data-i18n="dl.mac.1">Download the DMG for Apple Silicon or Intel Mac and drag ONCE to Applications.</li>
              <li data-i18n="dl.win.1">Download and run the MSI installer for Windows 10/11, or install the 64-bit .deb on Debian/Ubuntu.</li>
              <li data-i18n="dl.mac.2">Includes Live TV, Multi-view 2×2, DVR Recording, Home IPTV Server, TV Mirroring, and instant update alerts.</li>
            </ol>
            <div className="row">
              <a className="btn primary small" id="dl-mac-arm" href="https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg">macOS Apple Silicon</a>
              <a className="btn ghost small" id="dl-mac-intel" href="https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg">macOS Intel</a>
              <a className="btn ghost small" id="dl-win" href="https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi">Windows (.msi)</a>
              <a className="btn ghost small" id="dl-linux" href="https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb">Linux (.deb)</a>
            </div>
            <p className="dl-sub"><code>ONCE-macos-arm64.dmg</code> · <code>ONCE-macos-intel.dmg</code> · <code>ONCE-windows.msi</code> · <code>ONCE-linux-amd64.deb</code></p>
          </article>
        </div>

        <div className="compare-box reveal">
          <h3 data-i18n="compare.title">Which Android APK should I install? Simple rule:</h3>
          <div className="compare-grid">
            <div className="compare-item">
              <strong>1. ONCE-Android-TV.apk (<span data-i18n="compare.app1">App icon: ONCE Home</span>)</strong>
              <p data-i18n="compare.desc1">Strictly for Android TV / Google TV / TV Box only. Built specifically for TV screens and D-pad remotes (requires Android TV Leanback).</p>
            </div>
            <div className="compare-item">
              <strong>2. ONCE-Phone-and-Tablet.apk (<span data-i18n="compare.app2">App icon: ONCE</span>)</strong>
              <p data-i18n="compare.desc2">Strictly for Android Phones & Tablets. Watch Live TV on mobile, use it as a TV remote, and install ONCE Home onto your TV over Wi-Fi.</p>
            </div>
          </div>
        </div>
      </section>

      <section id="tools" className="section">
        <h2 className="reveal" data-i18n="tools.title">Release Inspector & Playlist Helper</h2>
        <p className="sub reveal" data-i18n="tools.sub">Verify official SHA-256 download checksums and test your custom M3U snippets locally in your browser.</p>

        <div className="table-wrap reveal" id="sha-box">
          <table className="data">
            <thead>
              <tr>
                <th data-i18n="tbl.file">Installer File</th>
                <th data-i18n="tbl.target">Best For</th>
                <th data-i18n="tbl.size">Size</th>
                <th>SHA-256</th>
              </tr>
            </thead>
            <tbody id="sha-tbody">
              <tr><td colSpan={4} className="dl-sub">Loading release manifests…</td></tr>
            </tbody>
          </table>
        </div>

        <div className="compare-box reveal" style={{marginTop:"24px"}}>
          <h3 data-i18n="m3u.title">Quick M3U / Playlist Structure Checker (Offline in Browser)</h3>
          <p className="dl-sub" data-i18n="m3u.sub">Paste part of an .m3u or .m3u8 file to check #EXTINF lines, HLS vs DASH streams, and DRM keys before loading it into ONCE.</p>
          <textarea className="input" id="m3u-input" placeholder="#EXTM3U&#10;#EXTINF:-1 group-title=&quot;News&quot;,Sample TV&#10;https://example.com/live/index.m3u8" />
          <div className="toolbar" style={{marginTop:"10px",marginBottom:"0"}}>
            <button className="btn cyan small" id="m3u-check-btn" type="button" data-i18n="m3u.btn">Inspect Playlist</button>
            <span id="m3u-result" className="dl-sub"></span>
          </div>
        </div>
      </section>

      <section id="community" className="section">
        <h2 className="reveal" data-i18n="com.title">Free, open source, and yours to build on</h2>
        <p className="sub reveal" data-i18n="com.sub">ONCE is GPL-3.0 licensed. Use it, fork it, ship your own version, or send improvements back — everyone is welcome.</p>
        <div className="grid ways">
          <a className="card way reveal" href="https://github.com/fk0u/once-home"><i><svg className="ic" aria-hidden="true"><use href="#i-star"/></svg></i><h3 data-i18n="com.star.t">Star the repo</h3><p data-i18n="com.star.d">It helps more people find ONCE.</p></a>
          <a className="card way reveal" href="https://github.com/fk0u/once-home/labels/i18n"><i><svg className="ic" aria-hidden="true"><use href="#i-globe"/></svg></i><h3 data-i18n="com.tr.t">Translate & add countries</h3><p data-i18n="com.tr.d">Bring your language and your country's channels.</p></a>
          <a className="card way reveal" href="https://github.com/fk0u/once-home/labels/good%20first%20issue"><i><svg className="ic" aria-hidden="true"><use href="#i-wrench"/></svg></i><h3 data-i18n="com.code.t">Pick a first issue</h3><p data-i18n="com.code.d">Kotlin, Java, Compose, Node, web — there's something for you.</p></a>
          <a className="card way reveal" href="https://github.com/fk0u/once-home/issues/new/choose"><i><svg className="ic" aria-hidden="true"><use href="#i-bug"/></svg></i><h3 data-i18n="com.bug.t">Report a bug</h3><p data-i18n="com.bug.d">Use Send log in the app, then open an issue.</p></a>
        </div>
        <h3 className="center reveal" data-i18n="com.contributors">Contributors</h3>
        <div className="contributors reveal" id="contributors">
          <a href="https://github.com/fk0u/once-home/graphs/contributors"><img src="https://contrib.rocks/image?repo=fk0u/once-home" alt="Contributors" loading="lazy" /></a>
        </div>
        <p className="center reveal"><a className="btn ghost small" href="https://github.com/fk0u/once-home/blob/main/CONTRIBUTING.md" id="contrib-link" data-i18n="com.guide">Contributing guide</a></p>
      </section>

      <section id="faq" className="section narrow">
        <h2 className="reveal" data-i18n="faq.title">Questions</h2>
        <details className="reveal"><summary data-i18n="faq.q1">Which APK goes on my TV and which goes on my phone?</summary><p data-i18n="faq.a1">Put ONCE-Android-TV.apk (app icon: ONCE Home) strictly on your Android TV / Google TV / TV Stick. Put ONCE-Phone-and-Tablet.apk (app icon: ONCE) on your Android phone or tablet for mobile Live TV, remote control, and 1-tap Wi-Fi installation onto your TV.</p></details>
        <details className="reveal"><summary data-i18n="faq.q2">Which TVs work?</summary><p data-i18n="faq.a2">Android TV 8.0 or newer, including cheap sticks like the Xiaomi Mi TV Stick (1 GB RAM).</p></details>
        <details className="reveal"><summary data-i18n="faq.q3">How do updates and push notifications work?</summary><p data-i18n="faq.a3">ONCE checks releases with SHA-256 integrity verification and connects to once.kousozo.tech for instant push notifications and an interactive update pop-up modal—no Google Play Store required.</p></details>
        <details className="reveal"><summary data-i18n="faq.q4">Do I need root?</summary><p data-i18n="faq.a4">No. The phone remote app pushes ONCE over Wi-Fi using Android TV's debugging option, or you can install directly via USB/downloader.</p></details>
        <details className="reveal"><summary data-i18n="faq.q5">Is it safe and privacy-friendly?</summary><p data-i18n="faq.a5">Device counts use an anonymous random UUID only—no personal data, emails, or account logins are required to watch TV.</p></details>
      </section>
      </main>

      <div className="modal-backdrop" id="update-modal" hidden role="dialog" aria-modal="true" aria-labelledby="modal-title">
        <div className="modal-box">
          <div className="modal-head">
            <div>
              <span className="role-tag" id="modal-tag">Release</span>
              <h3 id="modal-title">ONCE Update</h3>
            </div>
            <button className="btn ghost small" id="modal-close" type="button" aria-label="Close"><svg className="ic" aria-hidden="true"><use href="#i-x"/></svg></button>
          </div>
          <div className="modal-body" id="modal-body"></div>
          <div className="modal-actions">
            <a className="btn primary small" id="modal-dl" href="#start" data-i18n="modal.download">Go to downloads</a>
            <button className="btn ghost small" id="modal-ok" type="button" data-i18n="modal.close">Close</button>
          </div>
        </div>
      </div>

      <footer className="footer">
        <div className="foot-grid">
          <div className="foot-brand">
            <div className="brand"><img src="/assets/logo-mark.svg" alt="" width="26" height="26" /><span>ONCE</span></div>
            <p data-i18n="foot.tag">Calm, simple TV for the whole family.</p>
            <p data-i18n="foot.made">Made in Indonesia, for everyone. GPL-3.0 license.</p>
          </div>
          <nav aria-labelledby="foot-get">
            <h4 id="foot-get" data-i18n="foot.get">Get ONCE</h4>
            <a href="#start"><svg className="ic" aria-hidden="true"><use href="#i-tv"/></svg> <span data-i18n="dl.filter.tv">Smart TV / Box</span></a>
            <a href="#start"><svg className="ic" aria-hidden="true"><use href="#i-phone"/></svg> <span data-i18n="dl.filter.phone">Android Phone</span></a>
            <a href="#start"><svg className="ic" aria-hidden="true"><use href="#i-monitor"/></svg> <span data-i18n="dl.filter.desktop">Mac / Windows / Linux</span></a>
            <a href="https://github.com/fk0u/once-home/releases">Releases</a>
          </nav>
          <nav aria-labelledby="foot-com">
            <h4 id="foot-com" data-i18n="foot.community">Community</h4>
            <a href="https://github.com/fk0u/once-home">GitHub</a>
            <a href="https://github.com/fk0u/once-home/blob/main/docs/TRANSLATING.md" data-i18n="com.tr.t">Translate & add countries</a>
            <a href="https://github.com/fk0u/once-home/issues/new/choose" data-i18n="com.bug.t">Report a bug</a>
            <a href="https://github.com/fk0u/once-home/blob/main/CONTRIBUTING.md" data-i18n="com.guide">Contributing guide</a>
          </nav>
          <nav aria-labelledby="foot-help">
            <h4 id="foot-help" data-i18n="foot.help">Help</h4>
            <a id="install-link" href="https://github.com/fk0u/once-home/blob/main/docs/INSTALL.md">INSTALL.md</a>
            <a href="#faq" data-i18n="nav.faq">FAQ</a>
            <a href="https://github.com/fk0u/once-home/blob/main/docs/SOURCES.md" data-i18n="foot.sources">Sources</a>
            <a href="https://github.com/fk0u/once-home/security/advisories/new" data-i18n="foot.security">Report a security issue</a>
          </nav>
        </div>
        <p className="fine" data-i18n="foot.fine">Independent open-source project; not an Apple product or affiliated with Apple Inc. ONCE hosts no streams.</p>
      </footer>
      <HomeScript />
    </>
  );
}
