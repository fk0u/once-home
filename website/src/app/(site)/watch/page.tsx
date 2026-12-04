import type { Metadata } from "next";
import WatchPlayer from "@/components/WatchPlayer";
import { SITE } from "@/lib/site";

export const metadata: Metadata = {
  title: "Watch · ONCE",
  description: "Watch free public live TV channels in your browser with ONCE.",
  alternates: { canonical: SITE + "/watch" },
};

export default function Watch() {
  return (
    <div className="watch-page">
      <header className="nav">
        <a className="brand" href="/"><img src="/assets/logo-mark.svg" alt="" width="28" height="28" /><span>ONCE</span></a>
        <nav className="links">
          <a href="/" data-i18n="w.home">Home</a>
          <a href="/#start" data-i18n="nav.start">Download</a>
        </nav>
        <div className="nav-right">
          <div className="lang" role="group" aria-label="Language">
            <button data-lang="en">EN</button><button data-lang="id">ID</button><button data-lang="zh">中文</button><button data-lang="ar">العربية</button>
          </div>
        </div>
      </header>
      <WatchPlayer i18n syncUrl />
      <footer className="footer">
        <p className="fine" data-i18n="foot.fine">Independent open-source project; not an Apple product or affiliated with Apple Inc. ONCE hosts no streams.</p>
      </footer>
    </div>
  );
}
