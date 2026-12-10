import type { Metadata } from "next";
import Help from "@/components/ed/Help";
import { SITE } from "@/lib/site";

export const metadata: Metadata = {
  title: "ONCE · Help & FAQ",
  description: "Answers to the most common questions: supported devices, downloads, Play Protect, the Google TV black screen, and getting the stock launcher back.",
  alternates: { canonical: `${SITE}/help` },
};

export default function Page() {
  return <Help />;
}
