import React from 'react';
import {AbsoluteFill, Audio, Easing, Img, interpolate, Sequence, spring, staticFile, useCurrentFrame, useVideoConfig, delayRender, continueRender} from 'remotion';
import {VIDEOS} from './script';
import {RING, DOT} from '../enso';
import durations from '../../public/vo/durations.json';

// Narrated install tutorials, one per install path (tv, stb, phone, desktop). Each scene lasts as long as its
// ElevenLabs voiceover line (public/vo/<video>/NN.mp3) plus a short breath. Left: editorial step text and a caption
// that follows the voice. Right: a device that acts the step out. The whole stage drifts slowly (a "camera").

export const FPS = 30;
const PAD = 0.7; // seconds of breath after each line
const C = {bg: '#15100D', card: '#2b2420', card2: '#3a302a', line: 'rgba(243,233,220,.14)', text: '#F3E9DC', dim: 'rgba(243,233,220,.66)',
  accent: '#FFB066', ember: '#FF8A3D', ok: '#7FD1A8', blue: '#8ab4f8', warn: '#ff8a65'};
const SANS = 'Quicksand, sans-serif';
const SERIF = 'Fraunces, Georgia, serif';
const ease = Easing.bezier(0.23, 1, 0.32, 1);
const at = (f: number, a: number, b: number) => interpolate(f, [a, b], [0, 1], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp', easing: ease});

const fonts = [new FontFace('Quicksand', `url(${staticFile('Quicksand.ttf')})`, {weight: '300 700'}),
  new FontFace('Fraunces', `url(${staticFile('fonts/Fraunces.ttf')})`, {weight: '300 700'})];
let fontsReady: Promise<unknown> | null = null;
const useFonts = () => {
  const [h] = React.useState(() => delayRender('fonts'));
  React.useEffect(() => {
    fontsReady ??= Promise.all(fonts.map((f) => f.load().then((x) => { document.fonts.add(x); }).catch(() => {})));
    fontsReady.catch(() => {}).finally(() => continueRender(h));
  }, [h]);
};

export type VideoKey = keyof typeof VIDEOS;
const DUR = durations as Record<string, number[]>;
const sceneFrames = (v: VideoKey) => DUR[v].map((d) => Math.ceil((d + PAD) * FPS));
export const videoFrames = (v: VideoKey) => sceneFrames(v).reduce((a, b) => a + b, 0);

// ------------------------------------------------------------------ device mockups (scaled for 1080p)

const Tap: React.FC<{x: number; y: number; t: number}> = ({x, y, t}) => {
  const f = useCurrentFrame() - t;
  if (f < 0 || f > 24) return null;
  const k = f / 24;
  return <div style={{position: 'absolute', left: x - 40, top: y - 40, width: 80, height: 80, borderRadius: 40, border: `5px solid ${C.accent}`,
    background: `rgba(255,176,102,${0.25 * (1 - k)})`, opacity: 1 - k, transform: `scale(${0.4 + k})`}} />;
};

const Phone: React.FC<{children: React.ReactNode; x?: number; y?: number; s?: number}> = ({children, x = 1250, y = 140, s = 0.9}) => {
  const f = useCurrentFrame();
  const t = at(f, 0, 20);
  return (
    <div style={{position: 'absolute', left: x, top: y, width: 420, height: 840, borderRadius: 54, background: '#0b0807', border: `10px solid ${C.card}`,
      boxShadow: '0 60px 120px rgba(0,0,0,.65), 0 0 0 1px rgba(255,255,255,.04)', overflow: 'hidden', fontFamily: SANS, color: C.text,
      opacity: t, transform: `translateY(${50 * (1 - t)}px) scale(${s}) rotate(${-1.5 + 1.5 * t}deg)`, transformOrigin: 'top left'}}>
      <div style={{height: 36, display: 'flex', justifyContent: 'space-between', padding: '8px 26px', fontSize: 17, color: C.dim}}><span>09.41</span><span>Wi-Fi ▮▮▮</span></div>
      <div style={{position: 'relative', height: 784}}>{children}</div>
    </div>
  );
};

const Tv: React.FC<{children: React.ReactNode; x?: number; y?: number; w?: number}> = ({children, x = 900, y = 210, w = 900}) => {
  const f = useCurrentFrame();
  const t = at(f, 0, 20);
  const h = w * 9 / 16;
  return (
    <div style={{position: 'absolute', left: x, top: y, width: w, opacity: t, transform: `translateY(${40 * (1 - t)}px) perspective(2000px) rotateY(${-8 * (1 - t) - 3}deg)`}}>
      <div style={{width: w, height: h, borderRadius: 18, background: '#0b0807', border: `12px solid #1d1714`, overflow: 'hidden',
        boxShadow: '0 60px 140px rgba(0,0,0,.7)', position: 'relative', fontFamily: SANS, color: C.text}}>{children}</div>
      <div style={{width: 200, height: 18, margin: '0 auto', background: '#1d1714', borderRadius: '0 0 10px 10px'}} />
    </div>
  );
};

const Laptop: React.FC<{children: React.ReactNode}> = ({children}) => {
  const t = at(useCurrentFrame(), 0, 20);
  return (
    <div style={{position: 'absolute', left: 860, top: 200, width: 960, opacity: t, transform: `translateY(${40 * (1 - t)}px)`}}>
      <div style={{height: 580, borderRadius: '18px 18px 0 0', background: '#0b0807', border: '12px solid #1d1714', borderBottom: 0, overflow: 'hidden',
        position: 'relative', fontFamily: SANS, color: C.text, boxShadow: '0 60px 140px rgba(0,0,0,.7)'}}>{children}</div>
      <div style={{height: 26, margin: '0 -50px', background: 'linear-gradient(#2a221d,#15100d)', borderRadius: '0 0 22px 22px'}} />
    </div>
  );
};

const Row: React.FC<{children: React.ReactNode; hi?: boolean; style?: React.CSSProperties}> = ({children, hi, style}) => (
  <div style={{margin: '10px 20px', padding: '18px 22px', borderRadius: 16, background: hi ? 'rgba(255,176,102,.16)' : C.card,
    border: `2px solid ${hi ? C.accent : 'transparent'}`, fontSize: 22, display: 'flex', justifyContent: 'space-between', alignItems: 'center', ...style}}>{children}</div>
);
const Toggle: React.FC<{on: number}> = ({on}) => (
  <div style={{width: 62, height: 34, borderRadius: 17, background: on > 0.5 ? C.accent : '#5a4d44', position: 'relative'}}>
    <div style={{position: 'absolute', top: 4, left: 4 + 28 * on, width: 26, height: 26, borderRadius: 13, background: '#fff'}} />
  </div>
);
const Dialog: React.FC<{children: React.ReactNode; top?: number; side?: number; t?: number}> = ({children, top = 220, side = 22, t = 1}) => (
  <>
    <div style={{position: 'absolute', inset: 0, background: `rgba(0,0,0,${0.55 * t})`}} />
    <div style={{position: 'absolute', left: side, right: side, top, borderRadius: 26, background: '#2e2622', padding: 26, fontSize: 21, lineHeight: 1.45,
      opacity: t, transform: `scale(${0.92 + 0.08 * t})`}}>{children}</div>
  </>
);
const Btn: React.FC<{children: React.ReactNode; strong?: boolean; hi?: boolean}> = ({children, strong, hi}) => (
  <span style={{color: strong ? C.accent : C.blue, fontWeight: 700, fontSize: 21, padding: '6px 10px', borderRadius: 10, background: hi ? 'rgba(255,176,102,.18)' : 'none'}}>{children}</span>
);
const Shot: React.FC<{src: string; style?: React.CSSProperties}> = ({src, style}) => (
  <Img src={staticFile('screens/' + src)} style={{width: '100%', height: '100%', objectFit: 'cover', ...style}} />
);
const Enso: React.FC<{size: number; t: number}> = ({size, t}) => (
  <svg viewBox="180 140 440 430" width={size} height={size}>
    <path d={RING} fill={C.text} style={{opacity: t, transformOrigin: '400px 360px', transform: `rotate(${-40 * (1 - t)}deg)`}} />
    <path d={DOT} fill={C.accent} style={{opacity: at(t, 0.5, 1)}} />
  </svg>
);
const Progress: React.FC<{k: number}> = ({k}) => (
  <div style={{height: 10, borderRadius: 5, background: C.card2, overflow: 'hidden', margin: '16px 20px'}}>
    <div style={{width: `${k * 100}%`, height: '100%', background: `linear-gradient(90deg,${C.ember},${C.accent})`}} />
  </div>
);

// ------------------------------------------------------------------ the visual for each scene (by id)

type V = React.FC<{d: number}>; // d = scene length in frames
const big = (title: string, sub: string, shots?: React.ReactNode): V => ({d}) => {
  const f = useCurrentFrame();
  return (
    <>
      {shots}
      <div style={{position: 'absolute', left: 0, right: 0, top: 300, textAlign: 'center', fontFamily: SERIF, color: C.text, opacity: at(f, 4, 26) * (1 - at(f, d - 12, d))}}>
        <div style={{display: 'flex', justifyContent: 'center'}}><Enso size={170} t={at(f, 0, 30)} /></div>
        <div style={{fontSize: 108, letterSpacing: -3, marginTop: 10}}>{title}</div>
        <div style={{fontFamily: SANS, fontSize: 34, color: C.dim, marginTop: 14}}>{sub}</div>
      </div>
    </>
  );
};

const Settings: React.FC<{rows: string[]; hi: number; right?: React.ReactNode; title: string; head?: string}> = ({rows, hi, right, title, head = 'Setelan'}) => (
  <div style={{position: 'absolute', inset: 0, display: 'flex'}}>
    <div style={{width: '42%', padding: 40, background: 'linear-gradient(135deg,#2a211c,#120d0a)'}}>
      <div style={{fontSize: 22, color: C.dim}}>{head}</div><div style={{fontSize: 40, fontWeight: 700, marginTop: 6}}>{title}</div>
    </div>
    <div style={{flex: 1, paddingTop: 30}}>{rows.map((r, i) => <Row key={r} hi={i === hi}><span>{r}</span>{i === hi && right}</Row>)}</div>
  </div>
);

const Need: V = () => {
  const f = useCurrentFrame();
  const items = [['📺', 'Android TV / TV box'], ['📱', 'HP Android'], ['📶', 'Satu Wi-Fi yang sama']];
  return <>{items.map(([e, l], i) => {
    const s = spring({frame: f - 10 - i * 22, fps: FPS, config: {damping: 14}});
    return <div key={l} style={{position: 'absolute', left: 900 + i * 310, top: 330, width: 280, height: 360, borderRadius: 30, background: C.card,
      border: `1px solid ${C.line}`, display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', gap: 26,
      transform: `translateY(${80 * (1 - s)}px) scale(${0.8 + 0.2 * s})`, opacity: s, fontFamily: SANS, color: C.text}}>
      <div style={{fontSize: 110}}>{e}</div><div style={{fontSize: 26, fontWeight: 700, textAlign: 'center', padding: '0 20px'}}>{l}</div></div>;
  })}</>;
};

const Dev: V = ({d}) => {
  const f = useCurrentFrame();
  const taps = Math.min(7, Math.max(0, Math.floor((f - 40) / 16) + 1));
  return <Tv><Settings title="Tentang" rows={['Nama perangkat', 'Model', 'Versi Android', 'Build']} hi={3}
    right={<b style={{color: C.accent}}>{taps ? `${taps}×` : ''}</b>} />
    {Array.from({length: 7}, (_, i) => <Tap key={i} x={640} y={375} t={40 + i * 16} />)}
    {f > 40 + 7 * 16 && <div style={{position: 'absolute', bottom: 40, left: '50%', transform: `translateX(-50%) translateY(${20 * (1 - at(f, 152, 170))}px)`, opacity: at(f, 152, 170),
      background: '#efe6da', color: '#1b1410', borderRadius: 40, padding: '16px 30px', fontSize: 24, fontWeight: 700}}>Anda sudah menjadi developer!</div>}
  </Tv>;
};

const Usb: V = () => {
  const f = useCurrentFrame();
  return <Tv><Settings title="Opsi developer" rows={['Tetap terjaga', 'Debugging', 'USB debugging', 'Debugging nirkabel']} hi={2} right={<Toggle on={at(f, 60, 72)} />} /><Tap x={760} y={290} t={58} /></Tv>;
};

const Apk: V = () => {
  const f = useCurrentFrame();
  return <Phone>
    <div style={{margin: 18, padding: '14px 20px', borderRadius: 30, background: C.card, fontSize: 20, color: C.dim}}>🔒 once.kousozo.tech/install</div>
    <div style={{padding: '30px 30px 0', fontFamily: SERIF, fontSize: 46, lineHeight: 1.05}}>Pasang dalam <i style={{color: C.accent}}>lima menit</i>.</div>
    <Row hi style={{marginTop: 40}}><span><b>ONCE-Phone-and-Tablet.apk</b><br /><small style={{color: C.dim}}>HP & tablet · 24 MB</small></span><span>⬇</span></Row>
    <Row><span>ONCE-Android-TV.apk</span></Row>
    <Tap x={200} y={330} t={50} />
    {f > 56 && <div style={{position: 'absolute', left: 20, right: 20, bottom: 40, borderRadius: 18, background: C.card2, padding: 18, fontSize: 19}}>
      Mengunduh… {Math.round(100 * at(f, 56, 150))}%<Progress k={at(f, 56, 150)} /></div>}
  </Phone>;
};

const Protect: V = () => {
  const f = useCurrentFrame();
  const more = f > 90;
  return <Phone>
    <Dialog t={at(f, 8, 22)}>
      <div style={{fontSize: 40}}>🛡️</div>
      <div style={{fontSize: 27, fontWeight: 700, margin: '10px 0'}}>Diblokir oleh Play Protect</div>
      <div style={{color: C.dim}}>Aplikasi ini dibuat untuk Android versi lama…</div>
      {more && <div style={{marginTop: 16, color: C.dim, opacity: at(f, 92, 104)}}>Aplikasi ini tidak dikenal oleh Play Protect.</div>}
      <div style={{display: 'flex', justifyContent: 'space-between', marginTop: 26}}>
        {more ? <Btn strong hi={f > 128}>Tetap instal</Btn> : <Btn hi={f > 64}>Detail lainnya ▾</Btn>}<Btn>OK</Btn>
      </div>
    </Dialog>
    <Tap x={110} y={more ? 520 : 470} t={more ? 128 : 64} />
    {f > 150 && <div style={{position: 'absolute', inset: 0, background: '#0b0807', display: 'flex', alignItems: 'center', justifyContent: 'center', flexDirection: 'column', gap: 20, opacity: at(f, 150, 166)}}>
      <Enso size={120} t={1} /><div style={{fontSize: 26}}>ONCE terpasang ✓</div></div>}
  </Phone>;
};

const Scan: V = () => {
  const f = useCurrentFrame();
  const found = f > 70;
  return <Phone>
    <div style={{padding: '20px 26px', fontSize: 38, fontWeight: 700}}>Pasang</div>
    <div style={{position: 'relative', height: 300, display: 'flex', alignItems: 'center', justifyContent: 'center'}}>
      {[0, 1, 2].map((i) => { const k = ((f + i * 20) % 60) / 60; return <div key={i} style={{position: 'absolute', width: 260 * k, height: 260 * k, borderRadius: '50%', border: `3px solid ${C.accent}`, opacity: 1 - k}} />; })}
      <div style={{fontSize: 60}}>📶</div>
    </div>
    <div style={{textAlign: 'center', color: C.dim, fontSize: 20}}>{found ? 'Ditemukan 1 TV' : 'Mencari TV di Wi-Fi…'}</div>
    {found && <Row hi={f > 120} style={{marginTop: 30, opacity: at(f, 70, 84)}}><span>📺 <b>Mi TV Stick</b><br /><small style={{color: C.dim}}>192.168.1.50</small></span><span>›</span></Row>}
    <Tap x={200} y={500} t={120} />
  </Phone>;
};

const Allow: V = () => {
  const f = useCurrentFrame();
  return <>
    <Phone x={1440} y={260} s={0.8}><div style={{padding: 40, textAlign: 'center', fontSize: 24, color: C.dim}}>Menunggu izin di TV…<Progress k={(f % 60) / 60} /></div></Phone>
    <Tv x={700} y={170} w={860}><Shot src="tv-3.jpg" style={{filter: 'brightness(.4)'}} />
      <div style={{position: 'absolute', left: 140, right: 140, top: 90, borderRadius: 20, background: '#2e2622', padding: 34, fontSize: 24, lineHeight: 1.5, opacity: at(f, 6, 20)}}>
        <b style={{fontSize: 28}}>Izinkan USB debugging?</b>
        <div style={{color: C.dim, marginTop: 8}}>Sidik jari kunci RSA komputer: 5F:2A:…</div>
        <div style={{marginTop: 18, display: 'flex', gap: 14, alignItems: 'center'}}><span style={{width: 30, height: 30, borderRadius: 6, border: `3px solid ${C.accent}`, background: f > 70 ? C.accent : 'none', color: C.bg, textAlign: 'center', lineHeight: '24px', fontWeight: 900}}>{f > 70 ? '✓' : ''}</span> Selalu izinkan dari komputer ini</div>
        <div style={{display: 'flex', justifyContent: 'flex-end', gap: 26, marginTop: 22}}><Btn>Batal</Btn><Btn strong hi={f > 150}>OK</Btn></div>
      </div></Tv>
  </>;
};

const Setup: V = () => {
  const f = useCurrentFrame();
  const type = (s: string, a: number) => s.slice(0, Math.max(0, Math.floor((f - a) / 2)));
  return <Phone>
    <div style={{padding: '20px 26px', fontSize: 34, fontWeight: 700}}>Atur TV</div>
    <Row><span style={{color: C.dim}}>Nama</span><span>{type('Keluarga Kou', 10)}</span></Row>
    <Row><span style={{color: C.dim}}>Kota</span><span>{type('Samarinda', 40)}</span></Row>
    <Row><span style={{color: C.dim}}>Dock</span><span>{f > 80 ? 'YouTube · Netflix · Vidio' : ''}</span></Row>
    <div style={{margin: '40px 20px 0', padding: 24, borderRadius: 40, background: C.accent, color: C.bg, textAlign: 'center', fontWeight: 700, fontSize: 24}}>Pasang ke Android TV</div>
    <Tap x={210} y={440} t={170} />
    {f > 176 && <div style={{position: 'absolute', left: 20, right: 20, bottom: 50, fontSize: 20}}>Memasang ONCE Home… <Progress k={at(f, 176, 240)} /></div>}
  </Phone>;
};

const Done: V = () => {
  const f = useCurrentFrame();
  return <>
    <Tv x={700} y={170} w={940}><Shot src="tv-1.jpg" /></Tv>
    <Phone x={1500} y={330} s={0.72}><Shot src="phone-3.jpg" /></Phone>
    <div style={{position: 'absolute', left: 760, top: 760, fontSize: 26, color: C.ok, fontFamily: SANS, fontWeight: 700, opacity: at(f, 30, 50)}}>✓ ONCE Home aktif · ✓ HP terhubung</div>
  </>;
};

// STB
const Box: V = () => {
  const f = useCurrentFrame();
  return <>
    <Tv x={760} y={150} w={960}><Shot src="tv-3.jpg" /></Tv>
    <div style={{position: 'absolute', left: 1040, top: 760, width: 400, height: 70, borderRadius: 18, background: 'linear-gradient(#2a221d,#120d0a)',
      border: `1px solid ${C.line}`, opacity: at(f, 20, 40), display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 14, color: C.dim, fontFamily: SANS, fontSize: 20}}>
      <span style={{width: 10, height: 10, borderRadius: 5, background: C.ok}} /> STB · 512 MB · Android 6</div>
  </>;
};
const Pick: V = () => {
  const f = useCurrentFrame();
  const card = (i: number, name: string, sub: string, hi: boolean) => {
    const s = spring({frame: f - 10 - i * 18, fps: FPS, config: {damping: 14}});
    return <div style={{position: 'absolute', left: 900 + i * 470, top: 330, width: 430, padding: 36, borderRadius: 30, background: hi ? 'rgba(255,176,102,.12)' : C.card,
      border: `2px solid ${hi ? C.accent : C.line}`, opacity: s, transform: `translateY(${60 * (1 - s)}px)`, fontFamily: SANS, color: C.text}}>
      <div style={{fontSize: 18, letterSpacing: 3, color: C.accent, fontWeight: 700}}>{i ? 'HANYA APLIKASI TV' : 'LAYAR UTAMA'}</div>
      <div style={{fontFamily: SERIF, fontSize: 40, margin: '14px 0'}}>{name}</div><div style={{fontSize: 22, color: C.dim}}>{sub}</div></div>;
  };
  return <>{card(0, 'ONCE-Android-TV.apk', 'Mengganti layar utama TV', f < 150)}{card(1, 'ONCE-Live-Android-TV.apk', 'Launcher bawaan tetap', f >= 150)}</>;
};
const UsbDisk: V = () => {
  const f = useCurrentFrame();
  const plug = at(f, 20, 60);
  return <>
    <Tv x={900} y={150} w={880}>{f > 70 ? <Settings head="Pengelola file" title="USB" rows={['USB Drive', '📁 Download', '📦 ONCE-Android-TV.apk']} hi={2} right={<span>›</span>} /> : <Shot src="tv-3.jpg" style={{filter: 'brightness(.6)'}} />}</Tv>
    <div style={{position: 'absolute', left: 1260 - 300 * (1 - plug), top: 760, width: 160, height: 54, borderRadius: 10, background: '#c9c2b8', opacity: at(f, 0, 14),
      boxShadow: '0 20px 40px rgba(0,0,0,.5)'}}><div style={{position: 'absolute', right: -40, top: 12, width: 40, height: 30, background: '#999', borderRadius: 4}} /></div>
    <Tap x={1340} y={460} t={110} />
  </>;
};
const Downloader: V = () => {
  const f = useCurrentFrame();
  const url = 'once.kousozo.tech'.slice(0, Math.max(0, Math.floor((f - 20) / 3)));
  return <Tv x={820} y={190}>
    <div style={{position: 'absolute', inset: 0, background: '#1a2733', padding: 50}}>
      <div style={{fontSize: 34, fontWeight: 700, color: '#ff9f43'}}>Downloader</div>
      <div style={{marginTop: 30, padding: '20px 26px', borderRadius: 10, background: '#fff', color: '#222', fontSize: 30}}>{url}<span style={{opacity: f % 30 < 15 ? 1 : 0}}>|</span></div>
      <div style={{marginTop: 26, display: 'inline-block', padding: '14px 40px', borderRadius: 8, background: f > 90 ? '#ff9f43' : '#3a4a58', fontSize: 26, fontWeight: 700}}>Go</div>
      {f > 110 && <div style={{marginTop: 30, fontSize: 24, color: '#cfe'}}>Mengunduh ONCE-Android-TV.apk…<Progress k={at(f, 110, 200)} /></div>}
    </div></Tv>;
};
const Unknown: V = () => {
  const f = useCurrentFrame();
  return <Tv><Settings title="Sumber tidak dikenal" rows={['Chrome', 'Downloader', 'File Manager']} hi={1} right={<Toggle on={at(f, 50, 62)} />} /><Tap x={760} y={220} t={48} />
    {f > 110 && <Dialog t={at(f, 110, 124)} top={120} side={160}><b style={{fontSize: 26}}>Pasang aplikasi ini?</b><div style={{color: C.dim}}>ONCE Home</div>
      <div style={{display: 'flex', justifyContent: 'flex-end', gap: 26, marginTop: 20}}><Btn>Batal</Btn><Btn strong hi={f > 150}>Pasang</Btn></div></Dialog>}</Tv>;
};
const HomePick: V = () => {
  const f = useCurrentFrame();
  return <Tv><Shot src="tv-3.jpg" style={{filter: 'brightness(.35)'}} />
    <Dialog t={at(f, 20, 34)} top={70} side={170}><b style={{fontSize: 26}}>Pilih aplikasi layar utama</b>
      <Row hi={f > 70} style={{margin: '16px 0'}}><span>◐ ONCE Home</span></Row><Row style={{margin: 0}}><span>Launcher bawaan</span></Row>
      <div style={{display: 'flex', justifyContent: 'flex-end', gap: 26, marginTop: 18}}><Btn>Sekali saja</Btn><Btn strong hi={f > 110}>Selalu</Btn></div></Dialog>
    <div style={{position: 'absolute', left: 30, top: 24, padding: '10px 20px', borderRadius: 30, background: C.card, fontSize: 22, opacity: at(f, 0, 14) * (1 - at(f, 20, 30))}}>⌂ Home</div></Tv>;
};
const Lite: V = () => {
  const f = useCurrentFrame();
  const mb = Math.round(interpolate(at(f, 40, 140), [0, 1], [150, 72]));
  return <>
    <Tv x={760} y={150} w={960}><Shot src="tv-1.jpg" /></Tv>
    <div style={{position: 'absolute', left: 820, top: 760, display: 'flex', gap: 24, fontFamily: SANS, color: C.text}}>
      {[['Mode Ringan', 'aktif otomatis'], [`${mb} MB`, 'memori Beranda'], ['Tanpa kaca', 'panel datar & cepat']].map(([a, b], i) =>
        <div key={a} style={{padding: '20px 30px', borderRadius: 20, background: C.card, border: `1px solid ${C.line}`, opacity: at(f, 10 + i * 14, 30 + i * 14)}}>
          <div style={{fontFamily: SERIF, fontSize: 38, color: i === 1 ? C.accent : C.text}}>{a}</div><div style={{fontSize: 20, color: C.dim}}>{b}</div></div>)}
    </div>
  </>;
};

// phone
const PhoneIntro: V = () => <><Phone x={980} y={120}><Shot src="phone-1.jpg" /></Phone><Phone x={1440} y={200} s={0.85}><Shot src="phone-3.jpg" /></Phone></>;
const Lang: V = () => {
  const f = useCurrentFrame();
  return <Phone><div style={{padding: '40px 30px 10px', fontFamily: SERIF, fontSize: 44}}>Selamat datang</div>
    {['🇮🇩  Bahasa Indonesia', '🇬🇧  English', '🇨🇳  中文', '🇸🇦  العربية'].map((l, i) => <Row key={l} hi={i === 0 && f > 40}><span>{l}</span>{i === 0 && f > 40 && <span style={{color: C.accent}}>✓</span>}</Row>)}
    <Tap x={200} y={200} t={40} />
    {f > 90 && <div style={{position: 'absolute', inset: 0, opacity: at(f, 90, 110)}}><Shot src="phone-2.jpg" /></div>}</Phone>;
};
const Remote: V = () => <Phone><Shot src="phone-3.jpg" /><Tap x={210} y={430} t={70} /><Tap x={210} y={430} t={110} /></Phone>;

// desktop
const DeskIntro: V = () => <Laptop><Shot src="desktop-watch.jpg" /></Laptop>;
const Mac: V = () => {
  const f = useCurrentFrame();
  const k = at(f, 40, 110);
  return <Laptop><div style={{position: 'absolute', inset: 0, background: 'linear-gradient(135deg,#3b2f28,#15100d)'}}>
    <div style={{position: 'absolute', left: 170, top: 110, width: 600, height: 340, borderRadius: 16, background: '#ece6de', color: '#222', boxShadow: '0 30px 60px rgba(0,0,0,.5)'}}>
      <div style={{padding: 14, textAlign: 'center', fontSize: 18, borderBottom: '1px solid #ccc'}}>ONCE</div>
      <div style={{position: 'absolute', left: 90 + 300 * k, top: 110 - 10 * Math.sin(Math.PI * k), textAlign: 'center', opacity: f > 112 ? 0 : 1}}><div style={{width: 110, height: 110, borderRadius: 26, background: C.bg, display: 'flex', alignItems: 'center', justifyContent: 'center'}}><Enso size={80} t={1} /></div><div>ONCE</div></div>
      <div style={{position: 'absolute', left: 390, top: 110, textAlign: 'center', transform: `scale(${f > 105 && f < 125 ? 1.1 : 1})`}}><div style={{fontSize: 100, lineHeight: '110px'}}>📁</div><div>Applications</div></div>
    </div>
    {f > 160 && <div style={{position: 'absolute', left: 300, top: 470, padding: '12px 22px', borderRadius: 10, background: '#ece6de', color: '#222', fontSize: 20, opacity: at(f, 160, 175)}}>Klik kanan ▸ <b>Buka</b></div>}
  </div></Laptop>;
};
const Win: V = () => {
  const f = useCurrentFrame();
  const more = f > 80;
  return <Laptop><div style={{position: 'absolute', inset: 0, background: '#0b3a6b', padding: 60, color: '#fff', fontFamily: 'Segoe UI, sans-serif'}}>
    <div style={{fontSize: 40}}>Windows protected your PC</div>
    <div style={{fontSize: 22, marginTop: 20, opacity: .85}}>Microsoft Defender SmartScreen mencegah aplikasi yang tidak dikenal…</div>
    <div style={{fontSize: 22, marginTop: 18, textDecoration: 'underline', color: f > 50 && !more ? '#ffd28a' : '#fff'}}>Info selengkapnya</div>
    {more && <div style={{fontSize: 22, marginTop: 18, opacity: at(f, 80, 92)}}>Aplikasi: ONCE-windows.msi</div>}
    <div style={{position: 'absolute', right: 60, bottom: 50, display: 'flex', gap: 16}}>{more && <div style={{padding: '12px 30px', border: '2px solid #fff', background: f > 130 ? '#fff' : 'none', color: f > 130 ? '#0b3a6b' : '#fff', fontSize: 22}}>Tetap jalankan</div>}<div style={{padding: '12px 30px', border: '2px solid #fff', fontSize: 22}}>Jangan jalankan</div></div>
  </div></Laptop>;
};
const Linux: V = () => {
  const f = useCurrentFrame();
  const cmd = 'sudo apt install ./ONCE-linux-amd64.deb';
  const typed = cmd.slice(0, Math.max(0, Math.floor((f - 15) / 2)));
  const out = ['Membaca daftar paket... Selesai', 'Memasang once (4.0.5) ...', 'Menyiapkan once (4.0.5) ...  ✓'];
  return <Laptop><div style={{position: 'absolute', inset: 0, background: '#120d0a', padding: 40, fontFamily: 'Menlo, monospace', fontSize: 24, color: '#e8dccb', lineHeight: 1.7}}>
    <div><span style={{color: C.ok}}>kou@rumah</span>:<span style={{color: C.blue}}>~/Unduhan</span>$ {typed}<span style={{opacity: f % 30 < 15 ? 1 : 0}}>▌</span></div>
    {out.map((l, i) => f > 110 + i * 25 && <div key={l} style={{color: i === 2 ? C.ok : C.dim}}>{l}</div>)}
  </div></Laptop>;
};

const VISUAL: Record<string, Record<string, V>> = {
  tv: {intro: big('ONCE di Android TV', 'Lewat HP · tanpa kabel · ± 5 menit'), need: Need, dev: Dev, usb: Usb, apk: Apk, protect: Protect, scan: Scan, allow: Allow, setup: Setup, done: Done,
    outro: big('Selamat menonton.', 'once.kousozo.tech')},
  stb: {intro: Box, pick: Pick, usbdisk: UsbDisk, downloader: Downloader, unknown: Unknown, home: HomePick, lite: Lite, outro: big('Selesai.', 'Selamat menonton · once.kousozo.tech')},
  phone: {intro: PhoneIntro, apk: Apk, protect: Protect, open: Lang, remote: Remote, outro: big('Itu saja.', 'Selamat menonton · once.kousozo.tech')},
  desktop: {intro: DeskIntro, mac: Mac, win: Win, linux: Linux, outro: big('Gratis & open source.', 'once.kousozo.tech')},
};
// scenes that fill the whole frame (no left text column)
const FULL = new Set(['tv/intro', 'tv/outro', 'stb/outro', 'phone/outro', 'desktop/outro']);

// ------------------------------------------------------------------ chrome: background, text column, caption, progress

const Backdrop: React.FC<{seed: number}> = ({seed}) => {
  const f = useCurrentFrame();
  const x = 70 + 12 * Math.sin((f + seed * 40) / 140), y = 10 + 8 * Math.cos((f + seed * 40) / 170);
  return <AbsoluteFill style={{background: `radial-gradient(1300px 900px at ${x}% ${y}%, rgba(255,138,61,.16), transparent 60%), radial-gradient(900px 700px at 0% 100%, rgba(255,176,102,.07), transparent 60%), ${C.bg}`}} />;
};

const TITLES: Record<string, string> = {
  need: 'Siapkan', dev: 'Jadi developer', usb: 'USB debugging', apk: 'Unduh ONCE', protect: 'Play Protect', scan: 'Cari TV', allow: 'Izinkan di TV', setup: 'Atur & pasang', done: 'Selesai!',
  intro: 'Mulai', pick: 'Pilih file', usbdisk: 'Lewat flashdisk', downloader: 'Lewat Downloader', unknown: 'Izinkan pemasangan', home: 'Jadikan layar utama', lite: 'Mode Ringan',
  open: 'Buka ONCE', remote: 'HP jadi remote', mac: 'macOS', win: 'Windows', linux: 'Debian / Ubuntu',
};

const Caption: React.FC<{text: string; d: number}> = ({text, d}) => {
  const f = useCurrentFrame();
  const words = text.split(' ');
  const speak = d - PAD * FPS; // voice length in frames: reveal words across it
  const lit = Math.floor(interpolate(f, [4, speak], [0, words.length], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp'}));
  return <div style={{position: 'absolute', left: 120, right: 120, bottom: 70, textAlign: 'center', fontFamily: SANS, fontSize: 34, lineHeight: 1.4, fontWeight: 600, opacity: at(f, 0, 10)}}>
    <span style={{background: 'rgba(18,13,10,.72)', padding: '8px 18px', borderRadius: 12, boxDecorationBreak: 'clone', WebkitBoxDecorationBreak: 'clone'}}>
      {words.map((w, i) => <span key={i} style={{color: i < lit ? C.text : 'rgba(243,233,220,.38)'}}>{w} </span>)}
    </span></div>;
};

const Scene: React.FC<{video: VideoKey; i: number; d: number; total: number; steps: number; stepNo: number}> = ({video, i, d, steps, stepNo}) => {
  const f = useCurrentFrame();
  const sc = VIDEOS[video].scenes[i];
  const full = FULL.has(`${video}/${sc.id}`);
  const Vis = VISUAL[video][sc.id];
  const cam = interpolate(f, [0, d], [1.0, 1.035]);
  const drift = interpolate(f, [0, d], [12, -12]);
  const fadeOut = 1 - at(f, d - 8, d);
  const t = at(f, 0, 22);
  return <AbsoluteFill style={{opacity: Math.min(at(f, 0, 8), fadeOut)}}>
    <Backdrop seed={i} />
    <AbsoluteFill style={{transform: `scale(${cam}) translateX(${drift}px)`, transformOrigin: '70% 50%'}}><Vis d={d} /></AbsoluteFill>
    {!full && <div style={{position: 'absolute', left: 120, top: 250, width: 640, fontFamily: SANS, color: C.text, opacity: t, transform: `translateY(${30 * (1 - t)}px)`}}>
      <div style={{display: 'flex', alignItems: 'center', gap: 18, fontSize: 22, letterSpacing: 5, fontWeight: 700, color: C.accent}}>
        <span>{String(stepNo).padStart(2, '0')} / {String(steps).padStart(2, '0')}</span><span style={{width: 60, height: 2, background: C.line}} /></div>
      <div style={{fontFamily: SERIF, fontSize: 92, lineHeight: 1, letterSpacing: -2, marginTop: 26}}>{TITLES[sc.id] || sc.id}</div>
    </div>}
    <Audio src={staticFile(`vo/${video}/${String(i).padStart(2, '0')}.mp3`)} />
    <Caption text={sc.vo} d={d} />
  </AbsoluteFill>;
};

const Chrome: React.FC<{video: VideoKey; frames: number[]}> = ({video, frames}) => {
  const f = useCurrentFrame();
  const total = frames.reduce((a, b) => a + b, 0);
  return <>
    <div style={{position: 'absolute', left: 120, top: 70, display: 'flex', alignItems: 'center', gap: 16, fontFamily: SANS, color: C.dim, fontSize: 22, letterSpacing: 4, fontWeight: 700}}>
      <Enso size={44} t={1} /><span>ONCE · {VIDEOS[video].title.toUpperCase()}</span></div>
    <div style={{position: 'absolute', left: 120, right: 120, top: 1040, height: 4, display: 'flex', gap: 6}}>
      {frames.map((d, i) => { const s = frames.slice(0, i).reduce((a, b) => a + b, 0); return <div key={i} style={{flex: d, background: C.line, borderRadius: 2, overflow: 'hidden'}}>
        <div style={{width: `${100 * Math.min(1, Math.max(0, (f - s) / d))}%`, height: '100%', background: C.accent}} /></div>; })}
    </div>
    <div style={{position: 'absolute', right: 120, top: 76, fontFamily: SANS, color: C.dim, fontSize: 20}}>{Math.floor(f / FPS / 60)}:{String(Math.floor(f / FPS) % 60).padStart(2, '0')} / {Math.floor(total / FPS / 60)}:{String(Math.floor(total / FPS) % 60).padStart(2, '0')}</div>
  </>;
};

export const Tutorial: React.FC<{video: VideoKey}> = ({video}) => {
  useFonts();
  const frames = sceneFrames(video);
  const scenes = VIDEOS[video].scenes;
  const steps = scenes.filter((s) => !FULL.has(`${video}/${s.id}`)).length;
  let from = 0, step = 0;
  return <AbsoluteFill style={{background: C.bg}}>
    {scenes.map((s, i) => {
      const d = frames[i];
      if (!FULL.has(`${video}/${s.id}`)) step++;
      const el = <Sequence key={i} from={from} durationInFrames={d}><Scene video={video} i={i} d={d} total={0} steps={steps} stepNo={step} /></Sequence>;
      from += d;
      return el;
    })}
    <Chrome video={video} frames={frames} />
  </AbsoluteFill>;
};
