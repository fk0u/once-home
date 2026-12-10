import type { Metadata } from "next";
import Help from "@/components/ed/Help";

export const metadata: Metadata = {
  title: "ONCE · Bantuan & FAQ",
  description: "Jawaban untuk pertanyaan yang paling sering: perangkat yang didukung, cara unduh, Play Protect, layar hitam di Google TV, dan cara kembali ke launcher bawaan.",
};

export default function Page() {
  return <Help />;
}
