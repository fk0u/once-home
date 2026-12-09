import type { Metadata } from "next";
import Dashboard from "./Dashboard";

export const metadata: Metadata = { title: "ONCE+ Dashboard Hotel", robots: { index: false, follow: false }, referrer: "no-referrer" };

export default function HotelDashboardPage() {
  return <Dashboard />;
}
