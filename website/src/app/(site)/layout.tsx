import type { Metadata, Viewport } from "next";
import localFont from "next/font/local";
import "./globals.css";
import { SITE } from "@/lib/site";

// served from this site, so no other host is asked before the first words show; Next adds a fallback of the same width
const quicksand = localFont({ src: "../../../node_modules/@fontsource-variable/quicksand/files/quicksand-latin-wght-normal.woff2", weight: "300 700", variable: "--font", display: "swap" });

export const metadata: Metadata = {
  metadataBase: new URL(SITE),
  title: "ONCE",
  applicationName: "ONCE",
  robots: { index: true, follow: true, "max-image-preview": "large" },
  icons: { icon: { url: "/assets/logo-mark.svg", type: "image/svg+xml" }, apple: "/assets/app-icon-1024.png" },
  openGraph: {
    type: "website",
    siteName: "ONCE",
    title: "ONCE: One Calm Experience for your TV",
    description: "Free, open-source Android TV launcher and live TV app for the whole family. No ads, no account, light enough for a 1 GB TV stick.",
    images: ["/assets/app-icon-1024.png"],
    url: SITE + "/",
    locale: "en_US",
    alternateLocale: ["id_ID", "zh_CN", "ar_AR"],
  },
  twitter: {
    card: "summary_large_image",
    title: "ONCE: One Calm Experience for your TV",
    description: "Free, open-source Android TV launcher and live TV app. No ads, no account.",
    images: ["/assets/app-icon-1024.png"],
  },
};

export const viewport: Viewport = { themeColor: "#b9d3da", width: "device-width", initialScale: 1 };

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className={quicksand.variable} suppressHydrationWarning>
      <head>
        {/* CSS hides content for the scroll reveal only when JS runs */}
        <script src="/assets/js-on.js" />
      </head>
      <body>{children}</body>
    </html>
  );
}
