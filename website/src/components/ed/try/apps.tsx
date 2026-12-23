// What the TV in the browser shows: the tiles of its Dock and the four looks that are open in the app today.
import type { ReactNode } from "react";

const I = ({ children }: { children: ReactNode }) => <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{children}</svg>;
export const Mark = () => <svg viewBox="0 0 256 256" aria-hidden="true"><path fill="var(--m1, #FFB066)" d="M216.3,81.1 A100,100 0 1 1 158.9,32.9 A12,12 0 0 1 161.5,47.7 A76,76 0 1 0 205.1,84.3 A12,12 0 0 1 216.3,81.1 Z" /><circle fill="var(--m2, #F07A45)" cx="124" cy="140" r="26" /></svg>;

export type AppId = "live" | "zero" | "guide" | "look" | "calm";
type Two = { id: string; en: string };
export const APPS: { id: AppId; name: Two; kicker: Two; line: Two; act: Two; icon: ReactNode }[] = [
  { id: "live", name: { id: "ONCE Live", en: "ONCE Live" }, kicker: { id: "Bawaan ONCE", en: "Built into ONCE" }, line: { id: "Saluran sungguhan, diputar di browser ini", en: "Real channels, playing in this browser" }, act: { id: "Tonton ONCE Live", en: "Watch ONCE Live" }, icon: <Mark /> },
  { id: "zero", name: { id: "Saluran 000", en: "Channel 000" }, kicker: { id: "Siaran ONCE sendiri", en: "ONCE's own broadcast" }, line: { id: "Musik, film, dan kartun, 24 jam", en: "Music, films and cartoons, day and night" }, act: { id: "Buka saluran 000", en: "Open channel 000" }, icon: <I><rect x="3" y="7" width="18" height="13" rx="3" /><path d="m8 3 4 4 4-4" /></I> },
  { id: "guide", name: { id: "Jadwal", en: "Guide" }, kicker: { id: "Hari ini di 000", en: "Today on 000" }, line: { id: "Yang sedang tayang dan yang berikutnya", en: "What is on now, and what comes next" }, act: { id: "Lihat jadwal", en: "See the guide" }, icon: <I><rect x="3" y="5" width="18" height="16" rx="3" /><path d="M3 10h18M8 3v4M16 3v4M8 14h4M8 17h7" /></I> },
  { id: "look", name: { id: "Tema", en: "Looks" }, kicker: { id: "Empat wajah", en: "Four faces" }, line: { id: "tvOS Default, Material Flow, Klasik, dan Clean", en: "tvOS Default, Material Flow, Classic and Clean" }, act: { id: "Ganti tema", en: "Change the look" }, icon: <I><path d="M12 3a9 9 0 1 0 0 18c1.6 0 2-1 1.6-2.2-.5-1.4.3-2.8 2-2.8H18a3 3 0 0 0 3-3c0-5.5-4-10-9-10Z" /><path d="M7.5 12h.01M10 7.7h.01M15 8h.01" /></I> },
  { id: "calm", name: { id: "Mode tenang", en: "Calm mode" }, kicker: { id: "Untuk malam", en: "For the night" }, line: { id: "Tinggal pemandangan dan jam", en: "Only a landscape and the clock" }, act: { id: "Tenangkan layar", en: "Settle the screen" }, icon: <I><path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5Z" /></I> },
];

export type Look = "tvos" | "flow" | "classic" | "clean";
export const LOOKS: { id: Look; name: Two; line: Two }[] = [
  { id: "tvos", name: { id: "tvOS Default", en: "tvOS Default" }, line: { id: "Gelap, kaca, banner asli aplikasi", en: "Dark, glass, the apps' own banners" } },
  { id: "flow", name: { id: "Material Flow", en: "Material Flow" }, line: { id: "Ungu hangat dengan bentuk organik", en: "Warm plum with organic shapes" } },
  { id: "classic", name: { id: "Klasik", en: "Classic" }, line: { id: "Panggung mengilap gaya 2013", en: "The glossy stage of 2013" } },
  { id: "clean", name: { id: "Clean", en: "Clean" }, line: { id: "Jam besar di atas pemandangan", en: "A big clock over a landscape" } },
];
