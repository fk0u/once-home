"use client";
// The living backdrop of the home page. It stays fixed behind the page; scrolling through [data-hour] blocks moves the
// clock, and [data-sheet] (the paper part of the page) pauses it. Without WebGL the two still pictures do the job.
import { useEffect, useRef, useState } from "react";
import { useT } from "../lang";
import type { World } from "./world";

const S = "/assets/shots/v4/";
const SCREENS = [S + "tv-1.jpg", S + "tv-4.jpg", S + "tv-3.jpg"];
const HOUR_SCREEN = [0, 0, 1, 2]; // what the TV shows at dawn, noon, dusk, night

export default function Meadow({ homes }: { homes: number | null }) {
  const t = useT();
  const canvas = useRef<HTMLCanvasElement>(null), world = useRef<World | null>(null), homesRef = useRef(homes), sound = useRef<ReturnType<typeof import("./sound").createSound> | null>(null);
  const hour = useRef(0), mounted = useRef(true);
  const [live, setLive] = useState(false), [on, setOn] = useState(false);
  homesRef.current = homes;
  useEffect(() => { world.current?.setHomes(homes); }, [homes]);

  useEffect(() => {
    const el = canvas.current!, page = el.closest<HTMLElement>(".ed")!; let raf = 0, gone = false, visible = true; mounted.current = true;
    const still = matchMedia("(prefers-reduced-motion: reduce)").matches, small = Math.min(innerWidth, innerHeight) < 620;
    const steps = [...page.querySelectorAll<HTMLElement>("[data-hour]")], sheet = page.querySelector<HTMLElement>("[data-sheet]"), last = page.querySelector<HTMLElement>("[data-night]");
    const read = () => {
      const vh = innerHeight, mid = vh / 2, box = (e: HTMLElement) => e.getBoundingClientRect(), centre = (e: HTMLElement) => { const r = box(e); return r.top + r.height / 2; };
      const c = steps.map(centre); let i = 0; while (i < c.length - 2 && c[i + 1] < mid) i++;
      let k = Math.min(1, Math.max(0, (mid - c[i]) / (c[i + 1] - c[i]))); k = Math.min(1, Math.max(0, (k - 0.22) / 0.56)); // each hour rests a while before it moves on
      let h = i + k; const closing = !!last && box(last).top < vh; if (closing) h = 3;
      const sh = sheet ? box(sheet) : null; visible = !sh || sh.top > 0 || sh.bottom < vh;
      const bar = (page.querySelector<HTMLElement>(".ed-mast")?.offsetHeight ?? 76) * 0.6, onPaper = !!sh && sh.top < bar && sh.bottom > bar;
      page.dataset.sky = onPaper ? "paper" : h > 2.4 ? "dark" : "light"; hour.current = h; sound.current?.night(h > 2 ? h - 2 : 0);
      const w = world.current; if (!w) return;
      const a = Math.floor(Math.min(h, 2.999)); w.setTime(h); w.setScreen(HOUR_SCREEN[a], HOUR_SCREEN[a + 1], h - a);
      w.setShot(closing ? 2 : Math.min(1, Math.max(0, 1 - (c[0] - mid) / (vh * 0.8))));
    };
    read(); addEventListener("scroll", read, { passive: true }); addEventListener("resize", read);
    const stop = [() => removeEventListener("scroll", read), () => removeEventListener("resize", read)];

    let started = false; const start = async () => { if (started) return;
      started = true; const probe = document.createElement("canvas").getContext("webgl2", { failIfMajorPerformanceCaveat: true }); if (!probe || (navigator as { connection?: { saveData?: boolean } }).connection?.saveData) return;
      probe.getExtension("WEBGL_lose_context")?.loseContext();
      const { createWorld } = await import("./world"); if (gone) return;
      let w: World; try { w = createWorld(el, SCREENS, { still, small }); } catch { return; }
      world.current = w; w.setHomes(homesRef.current); read();
      const ro = new ResizeObserver(() => w.resize()); ro.observe(el); stop.push(() => ro.disconnect());
      const move = (e: PointerEvent) => { if (e.pointerType === "mouse") w.pointer((e.clientX / innerWidth) * 2 - 1, 1 - (e.clientY / innerHeight) * 2); };
      addEventListener("pointermove", move, { passive: true }); stop.push(() => removeEventListener("pointermove", move));
      // a lost GPU context is not rebuilt: the still pictures take over until the next visit
      const lost = (e: Event) => { e.preventDefault(); cancelAnimationFrame(raf); setLive(false); }; el.addEventListener("webglcontextlost", lost); stop.push(() => el.removeEventListener("webglcontextlost", lost));
      let n = 0, t0 = 0, cuts = 0, shown = false;
      const tick = (now: number) => {
        raf = requestAnimationFrame(tick); if (!visible || document.hidden) { n = 0; return; }
        w.frame(now); if (!shown && n > 1) { shown = true; setLive(true); }
        if (n++ === 20) t0 = now; else if (n === 80) { if ((now - t0) / 60 > 26 && cuts++ < 4) w.lighten(); n = 0; } // slower than ~38 fps: draw less
      };
      raf = requestAnimationFrame(tick); if (process.env.NODE_ENV === "development") (window as unknown as { __meadow: World }).__meadow = w;
    };
    // The words and the still picture come first; the 3D scene waits for the first sign of the visitor, or a quiet moment.
    // Where the browser would draw WebGL on the processor (failIfMajorPerformanceCaveat) the still picture stays.
    const signs = ["pointermove", "pointerdown", "touchstart", "scroll", "keydown"], sign = () => { signs.forEach((s) => removeEventListener(s, sign)); start(); };
    signs.forEach((s) => addEventListener(s, sign, { passive: true })); const idle = setTimeout(sign, 3500); stop.push(() => signs.forEach((s) => removeEventListener(s, sign)));
    return () => { gone = true; mounted.current = false; clearTimeout(idle); cancelAnimationFrame(raf); stop.forEach((f) => f()); world.current?.dispose(); world.current = null; sound.current?.close(); sound.current = null; };
  }, []);

  const want = useRef(false); // what the last click asked for, even while the sound is still loading
  const toggle = async () => {
    const next = want.current = !want.current; setOn(next);
    if (!sound.current) { const m = await import("./sound"); if (!mounted.current) return; sound.current ??= m.createSound(); }
    sound.current.night(Math.max(0, hour.current - 2)); sound.current.play(want.current);
  };
  return (
    <>
      <link rel="preload" as="image" href="/meadow/dawn-tall.webp" media="(max-aspect-ratio: 4/5)" fetchPriority="high" /><link rel="preload" as="image" href="/meadow/dawn.webp" media="not all and (max-aspect-ratio: 4/5)" fetchPriority="high" />
      <div className={`mw-back${live ? " live" : ""}`} aria-hidden="true">
        <i className="mw-still dawn" /><i className="mw-still night" /><canvas ref={canvas} />
      </div>
      <button type="button" className="mw-sound" aria-pressed={on} onClick={toggle}>
        <span className="bars" aria-hidden="true"><i /><i /><i /></span>{t({ id: "Suara alam", en: "Nature sounds" })}
      </button>
    </>
  );
}
