import type { Metadata } from "next";
import Engine from "@/components/ed/engine/Engine";
import { SITE } from "@/lib/site";

export const metadata: Metadata = {
  title: "How ONCE works · Cara kerja ONCE",
  description: "Open the TV layer by layer, score channel servers with ONCE's own formula, break a pretend network and watch the player cope, and follow every message on the system map.",
  alternates: { canonical: SITE + "/engine" },
};
export default function Page() { return <Engine />; }
