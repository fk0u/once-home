import type { Metadata } from "next";
import Owner from "./Owner";

export const metadata: Metadata = { title: "ONCE+ Command Center", robots: { index: false, follow: false } };

export default function OwnerPage() {
  return <Owner />;
}
