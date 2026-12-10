import type { Metadata } from "next";
import Roadmap from "@/components/ed/Roadmap";

export const metadata: Metadata = { title: "ONCE · Roadmap", description: "What ONCE just shipped, what is in progress and what comes next." };

export default function Page() {
  return <Roadmap />;
}
