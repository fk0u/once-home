import type { Metadata } from "next";
import Legal from "@/components/ed/Legal";
import { SITE } from "@/lib/site";

export const metadata: Metadata = {
  title: "ONCE · Terms of Use",
  description: "The terms for using ONCE apps, the ONCE server and this website: GPL-3.0 licence, broadcast content, fair use and no warranty.",
  alternates: { canonical: `${SITE}/terms` },
};

export default function Page() { return <Legal doc="terms" />; }
