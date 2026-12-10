"use client";
// Live public numbers from the control plane (same origin): the fleet and downloads, and the GitHub project facts.
// Both are cached on the server; a failure leaves the value null and the page shows a dash, never a made-up number.
import { useEffect, useState } from "react";

export type PublicStats = {
  total_installed: number; active_24h: number; active_7d: number; active_30d?: number; online_now: number; countries?: number;
  platforms: { platform: string; count: number; active_24h?: number }[];
  downloads?: { total: number; by_kind: { kind: string; downloads: number }[]; by_release: { tag: string; date: string; downloads: number }[] } | null;
  latest_release?: { version: string; date: string; page: string; assets: { name: string; url: string; size: number }[] } | null;
};
export type Person = { login: string; avatar: string; contributions?: number; issues?: number };
export type Project = {
  url: string; stars: number; forks: number; watchers: number; open_issues: number; closed_issues: number; merged_prs: number;
  created_at: string; pushed_at: string; license: string; weeks: { week: string; commits: number }[] | null;
  commits_year: number | null; active_weeks: number | null; weeks_since_start: number;
  contributors: Person[]; reporters: Person[]; updated_at?: string;
};

function useJson<T>(url: string) {
  const [v, setV] = useState<T | null>(null);
  const [err, setErr] = useState(false);
  useEffect(() => {
    let live = true;
    fetch(url).then((r) => (r.ok ? r.json() : Promise.reject(r.status))).then((d) => live && setV(d)).catch(() => live && setErr(true));
    return () => { live = false; };
  }, [url]);
  return { data: v, failed: err };
}

export const usePublicStats = () => useJson<PublicStats>("/api/public/stats");
export const useProject = () => useJson<Project>("/api/public/project");

export const fmt = (v: number | null | undefined, lang: string) => (v == null ? "—" : v.toLocaleString(lang === "id" ? "id-ID" : "en-US"));
