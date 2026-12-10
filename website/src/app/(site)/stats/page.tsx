import type { Metadata } from "next";
import Admin from "../admin/Admin";

// /stats: the same signed-in dashboard as /admin (users, downloads, issues and device logs), opened under its own address.
export const metadata: Metadata = { title: "ONCE Stats", robots: { index: false, follow: false } };

export default function StatsPage() {
  return <Admin title="ONCE stats" />;
}
