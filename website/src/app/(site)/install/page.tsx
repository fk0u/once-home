import type { Metadata } from "next";
import Install from "@/components/ed/Install";

export const metadata: Metadata = { title: "ONCE · Install guide", description: "Install ONCE on Android TV, phones, Mac, Windows, Linux and LG webOS in about five minutes. Video, step-by-step and Play Protect help." };

export default function Page() {
  return <Install />;
}
