import type { Metadata } from "next";
import Legal from "@/components/ed/Legal";
import { SITE } from "@/lib/site";

export const metadata: Metadata = {
  title: "ONCE · Privacy Policy",
  description: "What ONCE apps send, what stays on your device, which outside services they use, and your rights. No ads, no data sales, no account needed.",
  alternates: { canonical: `${SITE}/privacy` },
};

export default function Page() { return <Legal doc="privacy" />; }
