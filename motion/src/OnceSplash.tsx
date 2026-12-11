import React from 'react';
import {AbsoluteFill, Easing, interpolate, staticFile, useCurrentFrame, useVideoConfig, delayRender, continueRender} from 'remotion';

// G1: the ensō splash as a film, same geometry and beats as launcher Enso.java / Splash.java
// (docs/brand/once/motion.html#splash). The film ends on the finished frame; the launcher does the exit zoom + fade.
const font = new FontFace('Quicksand', `url(${staticFile('Quicksand.ttf')})`, {weight: '300 700'});
// Hold frames until the font is in, but only while this composition renders (Root imports every file).
const useQuicksand = () => {
  const [wait] = React.useState(() => delayRender('Quicksand'));
  React.useEffect(() => {
    font.load().then(() => document.fonts.add(font)).catch(() => {}).finally(() => continueRender(wait));
  }, [wait]);
};

const START = -28, SWEEP = 316; // gap from -72° to -28°, the stroke runs clockwise
const rad = (d: number) => (d * Math.PI) / 180;
// distance from C1 (128,128) to the inner edge C2 (138,120) r76 along angle a: the brush head fits the stroke
const innerAt = (a: number) => { const dx = Math.cos(a), dy = Math.sin(a), b = dx * -10 + dy * 8; return -b + Math.sqrt(b * b + 76 * 76 - 164); };
const pt = (deg: number, r: number) => [128 + Math.cos(rad(deg)) * r, 128 + Math.sin(rad(deg)) * r];
// the launcher's curves (core Brand.EASE_DRAWER / EASE_OUT), so a native fallback moves the same way
const drawer = Easing.bezier(0.32, 0.72, 0, 1);
const out = Easing.bezier(0.23, 1, 0.32, 1);
const overshoot = (t: number, s = 1.4) => { const x = t - 1; return x * x * ((s + 1) * x + s) + 1; };

export const OnceSplash: React.FC = () => {
  useQuicksand();
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const ms = (f / fps) * 1000;
  const reveal = drawer(Math.min(1, ms / 900));
  const e = Math.max(0, Math.min(1, (ms - 700) / 1000));
  const ember = e <= 0 ? 0 : overshoot(Math.min(1, e / 0.45));
  const glow = Math.sin(Math.PI * e);
  const sweep = SWEEP * reveal;
  const [sx, sy] = pt(START, 300), [ex, ey] = pt(START + sweep, 300);
  const wedge = `M128 128 L${sx} ${sy} A300 300 0 ${sweep > 180 ? 1 : 0} 1 ${ex} ${ey} Z`;
  const cap = (deg: number) => { const s = innerAt(rad(deg)), mid = (100 + s) / 2, r = (100 - s) / 2; const [x, y] = pt(deg, mid); return <circle cx={x} cy={y} r={r} fill="#FFB066" />; };
  return (
    <AbsoluteFill style={{background: 'linear-gradient(135deg, #2A211C, #15100D 50%, #15100D)', fontFamily: 'Quicksand, sans-serif', alignItems: 'center', justifyContent: 'center'}}>
      <div style={{display: 'flex', flexDirection: 'column', alignItems: 'center'}}>
        <svg viewBox="0 0 256 256" width={230} height={230} style={{overflow: 'visible'}}>
          <defs>
            <clipPath id="w"><path d={wedge} /></clipPath>
            <mask id="ring"><circle cx={128} cy={128} r={100} fill="#fff" /><circle cx={138} cy={120} r={76} fill="#000" /></mask>
          </defs>
          {glow > 0 && <circle cx={124} cy={140} r={26 + 30 * glow} fill="#F07A45" opacity={(60 * glow) / 255} />}
          {reveal > 0 && (
            <g>
              <g clipPath="url(#w)"><rect width={256} height={256} fill="#FFB066" mask="url(#ring)" /></g>
              {cap(START)}{cap(START + sweep)}
            </g>
          )}
          {ember > 0 && <circle cx={124} cy={140} r={26 * ember} fill="#F07A45" />}
        </svg>
        <div style={{display: 'flex', marginTop: 44}}>
          {'ONCE'.split('').map((c, i) => {
            const t = interpolate(ms, [850 + i * 60, 1300 + i * 60], [0, 1], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp', easing: out});
            return <span key={i} style={{fontSize: 76, fontWeight: 700, color: '#FFF6EC', padding: '0 10px', opacity: t, transform: `translateY(${18 * (1 - t)}px)`, lineHeight: 1}}>{c}</span>;
          })}
        </div>
      </div>
    </AbsoluteFill>
  );
};
