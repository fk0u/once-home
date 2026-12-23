"use client";
// The frame of every working page (admin, ONCE+ Command Center, hotel dashboard, web player): the site's meadow as a
// quiet band on top, in the light of the visitor's own hour, and mist paper for the work below.
import { useEffect, useState, type ReactNode } from "react";
import { Sky } from "../ed/parts";
import "./desk.css";

export default function Desk({ brand, right, className = "", children }: { brand: ReactNode; right?: ReactNode; className?: string; children?: ReactNode }) {
  const [night, setNight] = useState<boolean | null>(null); // null until the visitor's clock is read: paper, no flash of day
  useEffect(() => {
    const read = () => { const h = new Date().getHours(); setNight(h >= 18 || h < 5); };
    read(); const t = setInterval(read, 60_000); return () => clearInterval(t);
  }, []);
  return (
    <div className={`desk ${night === null ? "" : night ? "night" : "day"} ${className}`}>
      <Sky />
      <div className="desk-sky" aria-hidden="true"><i className="d" /><i className="n" /></div>
      <header className="nav">{brand}{right && <div className="nav-right">{right}</div>}</header>
      {children}
    </div>
  );
}

/** The ONCE mark with the page's name, linking home (or to `href`). */
export function DeskBrand({ name, href = "/" }: { name: string; href?: string }) {
  return <a className="brand" href={href}><img src="/assets/logo-mark.svg" alt="" width="28" height="28" /><span>{name}</span></a>;
}
