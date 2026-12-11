import type { Metadata } from "next";
import Legal from "@/components/ed/Legal";
import { SITE } from "@/lib/site";

export const metadata: Metadata = {
  title: "ONCE · About",
  description: "What ONCE is, why it exists, what's inside, and who makes it. Free, open source and ad-free.",
  alternates: { canonical: `${SITE}/about` },
};

export default function Page() { return <Legal doc="about" />; }
