import type { Metadata } from "next";
import Home from "@/components/ed/Home";
import { SITE, jsonLd } from "@/lib/site";

export const metadata: Metadata = {
  title: "ONCE: Free Open-Source Android TV Launcher & Live TV App",
  description:
    "ONCE (One Calm Experience) is a free, open-source home screen launcher and live TV player for Android TV, Google TV, Android phones, macOS, Windows and Linux. No ads, no account, runs on 512 MB TV boxes.",
  keywords: ["Android TV launcher", "Google TV home screen", "free live TV app", "IPTV player", "open source TV launcher", "STB launcher", "no ads TV app", "ONCE"],
  alternates: { canonical: SITE + "/" },
};

export default function Page() {
  return (
    <>
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(jsonLd) }} />
      <Home />
    </>
  );
}
