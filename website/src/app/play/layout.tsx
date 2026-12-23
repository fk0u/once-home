import type { Metadata, Viewport } from "next";
import Script from "next/script";
import { SITE } from "@/lib/site";

// Its own root layout: the arcade controller is a full-screen phone gamepad with its own look, not the site's.
export const metadata: Metadata = {
  title: "ONCE Arcade · HP jadi stik game",
  description: "Pakai HP sebagai stik untuk game ONCE Arcade di TV: masukkan kode ruangan di layar TV, lalu main bareng.",
  alternates: { canonical: SITE + "/play" },
  icons: { icon: { url: "/assets/logo-mark.svg", type: "image/svg+xml" } },
};
// play.css turns the zoom gestures off on the game screen (touch-action: none), where they fire while thumbs are on the sticks; everywhere else you can zoom
export const viewport: Viewport = { themeColor: "#0b1220", width: "device-width", initialScale: 1, viewportFit: "cover" };

export default function PlayLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="id">
      <head>
        <link rel="stylesheet" href="/assets/play.css" />
      </head>
      <body>
        {children}
        {/* the controller (rooms, sticks, emotes) wires this page's DOM; kept as one plain script */}
        <Script src="/assets/play.js" strategy="afterInteractive" />
      </body>
    </html>
  );
}
