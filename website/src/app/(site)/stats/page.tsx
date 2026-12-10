import type { Metadata } from "next";
import Stats from "@/components/ed/Stats";

// Public: users, downloads, GitHub activity and contributors. The signed-in dashboard (issues, device logs) is /admin.
export const metadata: Metadata = { title: "ONCE · Public stats", description: "Live ONCE numbers: devices, downloads, GitHub stars, weekly commits and contributors." };

export default function Page() {
  return <Stats />;
}
