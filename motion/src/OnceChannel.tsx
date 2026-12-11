import React from 'react';
import {AbsoluteFill, interpolate, staticFile, useCurrentFrame, useVideoConfig, Easing, delayRender, continueRender} from 'remotion';
import {RING, DOT} from './enso';

const font = new FontFace('Quicksand', `url(${staticFile('Quicksand.ttf')})`, {weight: '300 700'});
// Hold frames until the font is in, but only while this composition renders (Root imports every file).
const useQuicksand = () => {
  const [wait] = React.useState(() => delayRender('Quicksand'));
  React.useEffect(() => {
    font.load().then(() => document.fonts.add(font)).catch(() => {}).finally(() => continueRender(wait));
  }, [wait]);
};

const LINES = [
  ['ONCE', 'Rumah yang tenang untuk TV-mu'],
  ['ONCE Live', 'Siaran gratis, tanpa iklan dari kami'],
  ['Saluran 000', 'Siaran ONCE sendiri segera hadir'],
];

export const OnceChannel: React.FC = () => {
  useQuicksand();
  const f = useCurrentFrame();
  const {durationInFrames: D, fps} = useVideoConfig();
  const t = f / D; // 0..1, the loop ends where it starts
  const wave = Math.sin(t * Math.PI * 2);
  // warm gradient that slowly breathes
  const top = `hsl(24, ${20 + wave * 3}%, ${11 + wave * 1.5}%)`;
  const bottom = `hsl(22, 21%, ${44 + wave * 4}%)`;
  // ensō turns once per loop and breathes
  const rot = t * 360;
  const scale = 1 + 0.03 * Math.sin(t * Math.PI * 4);
  const dot = 1 + 0.08 * Math.sin(t * Math.PI * 8);
  // captions: 3 x 20 s, each fades in and out
  const seg = D / LINES.length, i = Math.floor(f / seg), local = f - i * seg;
  const op = interpolate(local, [0, fps, seg - fps, seg], [0, 1, 1, 0], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp'});
  const rise = interpolate(local, [0, fps * 1.2], [16, 0], {extrapolateRight: 'clamp', easing: Easing.out(Easing.cubic)});
  const [title, sub] = LINES[Math.min(i, LINES.length - 1)];
  return (
    <AbsoluteFill style={{background: `linear-gradient(${top}, ${bottom})`, fontFamily: 'Quicksand, sans-serif', color: '#FFF6EC'}}>
      <svg viewBox="140 100 500 500" style={{position: 'absolute', left: 140, top: 160, width: 400, height: 400}}>
        <defs>
          <linearGradient id="g" x1="344.5" y1="350" x2="32" y2="388" gradientUnits="userSpaceOnUse">
            <stop stopColor="#FFF6EC" /><stop offset="1" stopColor="#FFB066" />
          </linearGradient>
        </defs>
        <g transform={`rotate(${rot} 392 349) translate(392 349) scale(${scale}) translate(-392 -349)`}>
          <path d={RING} fill="url(#g)" />
        </g>
        <g transform={`translate(385 374) scale(${dot}) translate(-385 -374)`}>
          <path d={DOT} fill="#FFF6EC" />
        </g>
      </svg>
      <div style={{position: 'absolute', left: 620, top: 290, width: 560, opacity: op, transform: `translateY(${rise}px)`}}>
        <div style={{fontSize: 72, fontWeight: 700, letterSpacing: 2}}>{title}</div>
        <div style={{fontSize: 30, fontWeight: 400, marginTop: 14, opacity: 0.85}}>{sub}</div>
      </div>
      <div style={{position: 'absolute', right: 56, bottom: 40, fontSize: 22, fontWeight: 600, opacity: 0.7, letterSpacing: 4}}>000 · ONCE</div>
    </AbsoluteFill>
  );
};
