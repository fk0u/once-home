import type { Metadata } from "next";
import Try from "@/components/ed/try/Try";
import { SITE } from "@/lib/site";

export const metadata: Metadata = {
  title: "Try ONCE in your browser · Coba ONCE",
  description: "A working ONCE TV in your browser: move along the Dock with the remote, watch real channels, change the look, and see channel 000's guide. Nothing to install.",
  alternates: { canonical: SITE + "/try" },
};
export default function Page() { return <Try />; }
