import React from 'react';
import {AbsoluteFill, Easing, Img, interpolate, Sequence, staticFile, useCurrentFrame} from 'remotion';
import {OnceSplash} from './OnceSplash';

// README banner: the ensō bumper, then real screenshots (TV, website, browser player, phone) in device frames.
// Every image is a real capture from docs/screenshots/, copied into public/readme/.
const SLIDES = [
  {src: 'readme/tv.jpg', label: 'TV · Mi TV Stick', line: 'Layar utama yang tenang', phone: false},
  {src: 'readme/web.jpg', label: 'once.kousozo.tech', line: 'Unduh untuk TV, HP, dan desktop', phone: false},
  {src: 'readme/watch.jpg', label: 'Browser · /watch', line: 'TV gratis tanpa memasang apa pun', phone: false},
  {src: 'readme/phone.jpg', label: 'HP Android', line: 'Nonton dan jadi remote TV', phone: true},
];
export const SPLASH = 56, SLIDE = 75;
const ease = Easing.bezier(0.23, 1, 0.32, 1);

const Slide: React.FC<{s: (typeof SLIDES)[number]}> = ({s}) => {
  const f = useCurrentFrame();
  const inT = interpolate(f, [0, 14], [0, 1], {extrapolateRight: 'clamp', easing: ease});
  const outT = interpolate(f, [SLIDE - 10, SLIDE], [1, 0], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp'});
  const zoom = interpolate(f, [0, SLIDE], [1.0, 1.06]);
  const w = s.phone ? 250 : 760, h = s.phone ? 540 : 428;
  return (
    <AbsoluteFill style={{opacity: Math.min(inT, outT), flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 64}}>
      <div style={{width: w, height: h, borderRadius: s.phone ? 34 : 14, overflow: 'hidden', border: '6px solid #2b2420',
        boxShadow: '0 30px 80px rgba(0,0,0,.55), 0 0 0 1px rgba(255,176,102,.25)', transform: `translateY(${24 * (1 - inT)}px)`}}>
        <Img src={staticFile(s.src)} style={{width: '100%', height: '100%', objectFit: 'cover', objectPosition: 'top', transform: `scale(${zoom})`}} />
      </div>
      <div style={{width: 330, color: '#FFF6EC', fontFamily: 'Quicksand, sans-serif', transform: `translateX(${30 * (1 - inT)}px)`}}>
        <div style={{fontSize: 18, letterSpacing: 2, color: '#FFB066', textTransform: 'uppercase', fontWeight: 700}}>{s.label}</div>
        <div style={{fontSize: 38, fontWeight: 700, lineHeight: 1.15, marginTop: 12}}>{s.line}</div>
        <div style={{fontSize: 16, marginTop: 18, color: '#cbb8a6'}}>Tangkapan layar asli</div>
      </div>
    </AbsoluteFill>
  );
};

export const ReadmeHero: React.FC = () => (
  <AbsoluteFill style={{background: 'radial-gradient(120% 120% at 20% 10%, #3a2a20, #15100D 60%)'}}>
    <Sequence durationInFrames={SPLASH}><OnceSplash /></Sequence>
    {SLIDES.map((s, i) => (
      <Sequence key={s.src} from={SPLASH + i * SLIDE} durationInFrames={SLIDE}><Slide s={s} /></Sequence>
    ))}
    <div style={{position: 'absolute', left: 36, bottom: 24, color: '#FFB066', fontFamily: 'Quicksand, sans-serif', fontWeight: 700, fontSize: 22, letterSpacing: 4}}>ONCE</div>
  </AbsoluteFill>
);
