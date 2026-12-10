import type { Metadata, Viewport } from "next";
import "./globals.css";
import { SITE } from "@/lib/site";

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

export const viewport: Viewport = { themeColor: "#15100D", width: "device-width", initialScale: 1 };

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" suppressHydrationWarning>
      <head>
        {/* CSS hides content for the scroll reveal only when JS runs */}
        <script src="/assets/js-on.js" />
        <link rel="preconnect" href="https://fonts.googleapis.com" />
        <link rel="preconnect" href="https://fonts.gstatic.com" crossOrigin="" />
        {/* eslint-disable-next-line @next/next/no-page-custom-font */}
        <link href="https://fonts.googleapis.com/css2?family=Fraunces:ital,opsz,wght@0,9..144,300..600;1,9..144,300..600&family=Quicksand:wght@300;400;500;600;700&display=swap" rel="stylesheet" />
      </head>
      <body>{children}</body>
    </html>
  );
}
