import type { Metadata, Viewport } from "next";
import Script from "next/script";

// Its own root layout: the arcade controller is a full-screen phone gamepad with its own look, not the site's.
export const metadata: Metadata = { title: "ONCE Arcade", robots: { index: false, follow: false } };
// zoom is off on purpose: pinch and double-tap zoom fire constantly while thumbs are on the sticks mid-game
export const viewport: Viewport = { themeColor: "#0b1220", width: "device-width", initialScale: 1, maximumScale: 1, userScalable: false, viewportFit: "cover" };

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
