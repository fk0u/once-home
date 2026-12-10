import React from 'react';
import {AbsoluteFill, Easing, interpolate, Sequence, spring, useCurrentFrame, useVideoConfig} from 'remotion';
import {OnceSplash} from './OnceSplash';

// Install tutorial (Indonesian): which file, phone install, Play Protect ("Install anyway", or turning it off for a
// moment and back on), then putting ONCE on the TV from the phone. The screens are simplified drawings of the real
// steps in README.md, not screenshots.

const C = {bg: '#15100D', card: '#2b2420', line: '#3d332d', text: '#FFF6EC', dim: '#cbb8a6', accent: '#FFB066', ok: '#7bd389', warn: '#ff8a65', blue: '#8ab4f8'};
const F = 'Quicksand, sans-serif';
const ease = Easing.bezier(0.23, 1, 0.32, 1);

const useIn = (d = 14) => interpolate(useCurrentFrame(), [0, d], [0, 1], {extrapolateRight: 'clamp', easing: ease});
const at = (f: number, a: number, b: number) => interpolate(f, [a, b], [0, 1], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp', easing: ease});

/** Finger tap: a ring that grows and fades at (x, y) starting at frame `t`. */
const Tap: React.FC<{x: number; y: number; t: number}> = ({x, y, t}) => {
  const f = useCurrentFrame() - t;
  if (f < 0 || f > 22) return null;
  const k = f / 22;
  return <div style={{position: 'absolute', left: x - 30, top: y - 30, width: 60, height: 60, borderRadius: 30,
    border: `4px solid ${C.accent}`, opacity: 1 - k, transform: `scale(${0.5 + k})`}} />;
};

/** The left half: step number, title, one line of help. */
const Caption: React.FC<{n?: string; title: string; sub: string; tone?: 'warn' | 'ok'}> = ({n, title, sub, tone}) => {
  const t = useIn();
  return (
    <div style={{position: 'absolute', left: 80, top: 0, bottom: 0, width: 520, display: 'flex', flexDirection: 'column', justifyContent: 'center',
      fontFamily: F, color: C.text, opacity: t, transform: `translateX(${-24 * (1 - t)}px)`}}>
      {n && <div style={{fontSize: 20, letterSpacing: 3, fontWeight: 700, color: tone === 'warn' ? C.warn : C.accent}}>{n}</div>}
      <div style={{fontSize: 46, fontWeight: 700, lineHeight: 1.12, marginTop: 10}}>{title}</div>
      <div style={{fontSize: 24, lineHeight: 1.4, marginTop: 18, color: C.dim}}>{sub}</div>
    </div>
  );
};

const Phone: React.FC<{children: React.ReactNode}> = ({children}) => {
  const t = useIn(18);
  return (
    <div style={{position: 'absolute', right: 140, top: 50, width: 320, height: 620, borderRadius: 40, background: '#0d0a08',
      border: `8px solid ${C.card}`, boxShadow: '0 30px 80px rgba(0,0,0,.6)', overflow: 'hidden', fontFamily: F, color: C.text,
      opacity: t, transform: `translateY(${30 * (1 - t)}px)`}}>
      <div style={{height: 26, display: 'flex', justifyContent: 'space-between', padding: '4px 18px', fontSize: 13, color: C.dim}}><span>09.41</span><span>▮▮▮ 🔋</span></div>
      <div style={{position: 'relative', height: 586}}>{children}</div>
    </div>
  );
};

const Tv: React.FC<{children: React.ReactNode}> = ({children}) => {
  const t = useIn(18);
  return (
    <div style={{position: 'absolute', right: 70, top: 130, width: 600, height: 360, opacity: t, transform: `translateY(${30 * (1 - t)}px)`}}>
      <div style={{width: 600, height: 340, borderRadius: 14, background: '#0d0a08', border: `10px solid ${C.card}`, overflow: 'hidden',
        boxShadow: '0 30px 80px rgba(0,0,0,.6)', position: 'relative', fontFamily: F, color: C.text}}>{children}</div>
      <div style={{width: 120, height: 14, margin: '0 auto', background: C.card, borderRadius: '0 0 8px 8px'}} />
    </div>
  );
};

const Row: React.FC<{children: React.ReactNode; hi?: boolean; style?: React.CSSProperties}> = ({children, hi, style}) => (
  <div style={{margin: '8px 14px', padding: '14px 16px', borderRadius: 14, background: hi ? 'rgba(255,176,102,.16)' : C.card,
    border: hi ? `2px solid ${C.accent}` : `2px solid transparent`, fontSize: 16, display: 'flex', justifyContent: 'space-between', alignItems: 'center', ...style}}>{children}</div>
);

const Toggle: React.FC<{on: number}> = ({on}) => (
  <div style={{width: 46, height: 26, borderRadius: 13, background: on > 0.5 ? C.accent : '#5a4d44', position: 'relative'}}>
    <div style={{position: 'absolute', top: 3, left: 3 + 20 * on, width: 20, height: 20, borderRadius: 10, background: '#fff'}} />
  </div>
);

const Dialog: React.FC<{children: React.ReactNode; top?: number}> = ({children, top = 170}) => (
  <>
    <div style={{position: 'absolute', inset: 0, background: 'rgba(0,0,0,.55)'}} />
    <div style={{position: 'absolute', left: 16, right: 16, top, borderRadius: 22, background: '#2e2622', padding: 20, fontSize: 15, lineHeight: 1.4}}>{children}</div>
  </>
);

const Btn: React.FC<{children: React.ReactNode; strong?: boolean}> = ({children, strong}) => (
  <span style={{color: strong ? C.accent : C.blue, fontWeight: 700, fontSize: 15}}>{children}</span>
);

// ---------------------------------------------------------------- scenes

const Title: React.FC = () => {
  const t = useIn(20);
  return (
    <AbsoluteFill style={{alignItems: 'center', justifyContent: 'center', fontFamily: F, color: C.text, opacity: t}}>
      <div style={{fontSize: 22, letterSpacing: 6, color: C.accent, fontWeight: 700}}>PANDUAN</div>
      <div style={{fontSize: 72, fontWeight: 700, marginTop: 10}}>Pasang ONCE</div>
      <div style={{fontSize: 28, color: C.dim, marginTop: 14}}>di HP dan TV · ±3 menit · tanpa komputer</div>
    </AbsoluteFill>
  );
};

const FILES = [
  ['📺', 'TV Android / STB / TV box', 'ONCE-Android-TV.apk'],
  ['📱', 'HP atau tablet Android', 'ONCE-Phone-and-Tablet.apk'],
  ['📺', 'TV LG (webOS)', 'ONCE-webOS.ipk'],
  ['💻', 'Windows · Mac · Linux', '.msi · .dmg · .deb'],
];
const WhichFile: React.FC = () => {
  const f = useCurrentFrame();
  return (
    <AbsoluteFill style={{fontFamily: F, color: C.text, padding: '70px 120px'}}>
      <div style={{fontSize: 20, letterSpacing: 3, color: C.accent, fontWeight: 700, opacity: at(f, 0, 12)}}>LANGKAH 0</div>
      <div style={{fontSize: 48, fontWeight: 700, marginTop: 8, opacity: at(f, 0, 12)}}>Cukup satu file untuk tiap perangkat</div>
      <div style={{marginTop: 34}}>
        {FILES.map(([e, d, file], i) => {
          const k = at(f, 14 + i * 12, 30 + i * 12);
          return (
            <div key={file} style={{display: 'flex', alignItems: 'center', gap: 24, padding: '18px 26px', marginBottom: 14, borderRadius: 18,
              background: i < 2 ? 'rgba(255,176,102,.12)' : C.card, border: i < 2 ? `2px solid ${C.accent}` : '2px solid transparent',
              opacity: k, transform: `translateX(${40 * (1 - k)}px)`}}>
              <span style={{fontSize: 34}}>{e}</span>
              <span style={{fontSize: 28, flex: 1}}>{d}</span>
              <span style={{fontSize: 26, fontWeight: 700, color: C.accent, fontFamily: 'Menlo, monospace'}}>{file}</span>
            </div>
          );
        })}
      </div>
      <div style={{fontSize: 24, color: C.dim, marginTop: 12, opacity: at(f, 80, 100)}}>Untuk TV, cukup pasang aplikasi HP dulu: HP yang akan memasang ONCE ke TV.</div>
    </AbsoluteFill>
  );
};

const Download: React.FC = () => {
  const f = useCurrentFrame();
  const bar = at(f, 50, 110);
  return (
    <AbsoluteFill>
      <Caption n="LANGKAH 1 · HP" title="Unduh aplikasi HP" sub="Buka once.kousozo.tech di HP, lalu ketuk Unduh untuk HP. Atau buka halaman rilis GitHub dan pilih ONCE-Phone-and-Tablet.apk." />
      <Phone>
        <div style={{margin: 14, padding: '10px 14px', borderRadius: 20, background: C.card, fontSize: 14, color: C.dim}}>🔒 once.kousozo.tech</div>
        <div style={{textAlign: 'center', marginTop: 40, fontSize: 30, fontWeight: 700}}>ONCE</div>
        <div style={{textAlign: 'center', fontSize: 15, color: C.dim, marginTop: 6}}>TV gratis yang tenang</div>
        <div style={{margin: '40px 30px 0', padding: 16, borderRadius: 16, background: C.accent, color: '#1a120d', textAlign: 'center', fontWeight: 700, fontSize: 17}}>Unduh untuk HP</div>
        <div style={{margin: '12px 30px 0', padding: 16, borderRadius: 16, background: C.card, textAlign: 'center', fontSize: 15, color: C.dim}}>Unduh untuk TV</div>
        {f > 45 && (
          <div style={{position: 'absolute', left: 12, right: 12, bottom: 16, padding: 14, borderRadius: 16, background: C.card, fontSize: 14}}>
            <div>⬇️ ONCE-Phone-and-Tablet.apk</div>
            <div style={{height: 6, borderRadius: 3, background: C.line, marginTop: 10}}><div style={{width: `${bar * 100}%`, height: 6, borderRadius: 3, background: C.accent}} /></div>
            {bar >= 1 && <div style={{marginTop: 10, textAlign: 'right'}}><Btn strong>Buka</Btn></div>}
          </div>
        )}
        <Tap x={160} y={218} t={28} />
        <Tap x={268} y={555} t={122} />
      </Phone>
    </AbsoluteFill>
  );
};

const Unknown: React.FC = () => {
  const f = useCurrentFrame();
  return (
    <AbsoluteFill>
      <Caption n="LANGKAH 2 · HP" title="Izinkan pemasangan dari browser" sub='HP akan bilang aplikasi dari sumber ini tidak diizinkan. Ketuk Setelan, nyalakan "Izinkan dari sumber ini", lalu kembali.' />
      <Phone>
        {f < 50 ? (
          <Dialog>
            <div style={{fontWeight: 700, fontSize: 17}}>Untuk keamanan, HP Anda tidak diizinkan memasang aplikasi tak dikenal dari sumber ini.</div>
            <div style={{display: 'flex', justifyContent: 'flex-end', gap: 22, marginTop: 18}}><Btn>Batal</Btn><Btn strong>Setelan</Btn></div>
          </Dialog>
        ) : (
          <>
            <div style={{padding: '20px 20px 6px', fontSize: 22, fontWeight: 700}}>Instal aplikasi tak dikenal</div>
            <Row>Chrome</Row>
            <Row hi>Izinkan dari sumber ini <Toggle on={at(f, 75, 90)} /></Row>
          </>
        )}
        <Tap x={252} y={262} t={34} />
        <Tap x={262} y={150} t={72} />
      </Phone>
    </AbsoluteFill>
  );
};

const PlayProtect: React.FC = () => {
  const f = useCurrentFrame();
  const more = f > 70;
  return (
    <AbsoluteFill>
      <Caption n="LANGKAH 3 · PLAY PROTECT" tone="warn" title="Muncul peringatan Play Protect?"
        sub="Itu normal untuk aplikasi di luar Play Store. Ketuk Detail lainnya, lalu Tetap instal. Play Protect tetap menyala dan tetap melindungi HP-mu." />
      <Phone>
        {f < 150 ? (
          <Dialog top={140}>
            <div style={{fontSize: 34, textAlign: 'center'}}>🛡️</div>
            <div style={{fontWeight: 700, fontSize: 18, textAlign: 'center', marginTop: 6}}>Diblokir oleh Play Protect</div>
            <div style={{color: C.dim, marginTop: 10}}>Aplikasi ini dibuat untuk Android versi lama / berasal dari developer yang tidak dikenal.</div>
            <div style={{marginTop: 14}}><Btn>Detail lainnya {more ? '▴' : '▾'}</Btn></div>
            {more && <div style={{marginTop: 12, padding: 12, borderRadius: 12, background: 'rgba(255,176,102,.14)', border: `2px solid ${C.accent}`, textAlign: 'center'}}><Btn strong>Tetap instal</Btn></div>}
            <div style={{marginTop: 14, textAlign: 'right'}}><Btn>OK</Btn></div>
          </Dialog>
        ) : (
          <AbsoluteFill style={{alignItems: 'center', justifyContent: 'center', flexDirection: 'column'}}>
            <div style={{fontSize: 56}}>✅</div>
            <div style={{fontSize: 20, fontWeight: 700, marginTop: 10}}>Aplikasi terinstal</div>
            <div style={{marginTop: 18}}><Btn strong>Buka</Btn></div>
          </AbsoluteFill>
        )}
        <Tap x={80} y={290} t={58} />
        <Tap x={150} y={340} t={128} />
      </Phone>
    </AbsoluteFill>
  );
};

const TurnOff: React.FC = () => {
  const f = useCurrentFrame();
  const off = at(f, 100, 115), back = at(f, 205, 220);
  const toggle = f < 190 ? 1 - off : back;
  return (
    <AbsoluteFill>
      <Caption n="HANYA JIKA TIDAK ADA TOMBOL TETAP INSTAL" tone="warn" title="Matikan sebentar, lalu nyalakan lagi"
        sub="Play Store → foto profil → Play Protect → ⚙️ → matikan Pindai aplikasi. Pasang ONCE. Setelah selesai, NYALAKAN LAGI." />
      <Phone>
        {f < 60 ? (
          <>
            <div style={{display: 'flex', justifyContent: 'space-between', padding: 16, alignItems: 'center'}}>
              <div style={{padding: '10px 14px', borderRadius: 20, background: C.card, fontSize: 14, color: C.dim, width: 200}}>🔍 Telusuri aplikasi</div>
              <div style={{width: 36, height: 36, borderRadius: 18, background: C.accent}} />
            </div>
            {f > 22 && (
              <div style={{position: 'absolute', right: 12, top: 64, width: 240, borderRadius: 18, background: '#2e2622', padding: 8}}>
                <Row>Kelola aplikasi &amp; perangkat</Row>
                <Row hi>🛡️ Play Protect</Row>
                <Row>Setelan</Row>
              </div>
            )}
          </>
        ) : (
          <>
            <div style={{padding: '20px 20px 6px', fontSize: 22, fontWeight: 700, display: 'flex', justifyContent: 'space-between'}}>Play Protect <span>⚙️</span></div>
            <Row hi>Pindai aplikasi dengan Play Protect <Toggle on={toggle} /></Row>
            <Row style={{color: C.dim}}>Tingkatkan deteksi aplikasi berbahaya</Row>
            {f > 125 && f < 190 && (
              <div style={{margin: '24px 14px', padding: 16, borderRadius: 16, background: C.card, fontSize: 15}}>⬇️ Pasang ONCE-Phone-and-Tablet.apk … ✅</div>
            )}
            {f >= 190 && (
              <div style={{margin: '24px 14px', padding: 16, borderRadius: 16, background: 'rgba(123,211,137,.15)', border: `2px solid ${C.ok}`, fontSize: 16, fontWeight: 700, color: C.ok}}>
                Nyalakan lagi! Play Protect melindungi HP dari aplikasi berbahaya.
              </div>
            )}
          </>
        )}
        <Tap x={280} y={36} t={10} />
        <Tap x={160} y={138} t={44} />
        <Tap x={262} y={92} t={96} />
        <Tap x={262} y={92} t={200} />
      </Phone>
    </AbsoluteFill>
  );
};

const TvDev: React.FC = () => {
  const f = useCurrentFrame();
  const taps = Math.min(7, Math.floor(Math.max(0, f - 30) / 9));
  const dev = f > 110;
  return (
    <AbsoluteFill>
      <Caption n="LANGKAH 4 · TV" title="Nyalakan opsi pengembang" sub="Di TV: Settings → Device Preferences → About. Tekan Build 7 kali, lalu buka Developer options dan nyalakan USB debugging." />
      <Tv>
        {!dev ? (
          <div style={{padding: 26}}>
            <div style={{fontSize: 24, fontWeight: 700}}>About</div>
            <Row>Model <span style={{color: C.dim}}>Android TV</span></Row>
            <Row hi>Build <span style={{color: C.dim}}>{taps > 0 ? `${taps}× ditekan` : 'QTG3.200…'}</span></Row>
            {taps >= 7 && <div style={{marginTop: 14, textAlign: 'center', fontSize: 16, padding: 10, borderRadius: 20, background: C.card}}>You are now a developer!</div>}
          </div>
        ) : (
          <div style={{padding: 26}}>
            <div style={{fontSize: 24, fontWeight: 700}}>Developer options</div>
            <Row hi>USB debugging <Toggle on={at(f, 130, 145)} /></Row>
            <Row>Network debugging <Toggle on={at(f, 150, 165)} /></Row>
          </div>
        )}
      </Tv>
    </AbsoluteFill>
  );
};

const PickTv: React.FC = () => {
  const f = useCurrentFrame();
  const p = at(f, 80, 160);
  return (
    <AbsoluteFill>
      <Caption n="LANGKAH 5 · HP" title="Buka ONCE → Install, pilih TV-mu" sub="HP dan TV harus di Wi-Fi yang sama. TV muncul sendiri di daftar." />
      <Phone>
        <div style={{padding: '20px 20px 6px', fontSize: 22, fontWeight: 700}}>Install ke TV</div>
        <div style={{padding: '0 20px', fontSize: 14, color: C.dim}}>Mencari TV di Wi-Fi ini…</div>
        <Row hi={f > 40}>📺 Ruang tamu <span style={{color: C.dim, fontSize: 13}}>192.168.1.20</span></Row>
        <Row>📺 Kamar</Row>
        {f > 60 && (
          <div style={{margin: '24px 14px', padding: 16, borderRadius: 16, background: C.card, fontSize: 15}}>
            {p < 1 ? 'Memasang ONCE di TV…' : '✅ ONCE terpasang di TV'}
            <div style={{height: 6, borderRadius: 3, background: C.line, marginTop: 10}}><div style={{width: `${p * 100}%`, height: 6, borderRadius: 3, background: C.accent}} /></div>
          </div>
        )}
        <Tap x={160} y={100} t={36} />
      </Phone>
    </AbsoluteFill>
  );
};

const AllowTv: React.FC = () => {
  const f = useCurrentFrame();
  const ck = f > 40;
  return (
    <AbsoluteFill>
      <Caption n="LANGKAH 6 · TV" title="Terima izin di TV" sub='Saat muncul "Allow USB debugging?", centang Always allow from this computer, lalu pilih OK dengan remote.' />
      <Tv>
        <AbsoluteFill style={{background: 'rgba(0,0,0,.5)', alignItems: 'center', justifyContent: 'center'}}>
          <div style={{width: 440, borderRadius: 16, background: '#2e2622', padding: 22, fontSize: 16}}>
            <div style={{fontWeight: 700, fontSize: 20}}>Allow USB debugging?</div>
            <div style={{color: C.dim, marginTop: 8, fontSize: 14}}>The computer's RSA key fingerprint is: 3A:9F:…</div>
            <div style={{marginTop: 14, padding: 10, borderRadius: 10, border: f < 60 ? `2px solid ${C.accent}` : '2px solid transparent'}}>{ck ? '☑' : '☐'} Always allow from this computer</div>
            <div style={{display: 'flex', justifyContent: 'flex-end', gap: 16, marginTop: 14}}>
              <span style={{padding: '8px 16px'}}>Cancel</span>
              <span style={{padding: '8px 22px', borderRadius: 10, background: f >= 60 ? C.accent : C.card, color: f >= 60 ? '#1a120d' : C.text, fontWeight: 700}}>OK</span>
            </div>
          </div>
        </AbsoluteFill>
      </Tv>
    </AbsoluteFill>
  );
};

const Done: React.FC = () => {
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const s = spring({frame: f, fps, config: {damping: 14}});
  return (
    <AbsoluteFill>
      <Caption n="SELESAI 🎉" tone="ok" title="Tekan Home di remote" sub="ONCE sekarang jadi layar utama TV. Selamat menonton!" />
      <Tv>
        <AbsoluteFill style={{background: 'radial-gradient(120% 120% at 20% 10%, #3a2a20, #15100D 60%)', padding: 26}}>
          <div style={{fontSize: 14, letterSpacing: 2, color: C.dim}}>SELAMAT MALAM</div>
          <div style={{position: 'absolute', left: 120, right: 120, bottom: 28, height: 70, borderRadius: 20, background: 'rgba(255,255,255,.08)',
            display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 18, transform: `scale(${s})`}}>
            {['● live.', '♪ Musik', '🎮 Arcade'].map((x, i) => (
              <div key={x} style={{padding: '10px 18px', borderRadius: 12, background: i === 0 ? 'rgba(255,176,102,.35)' : 'rgba(255,255,255,.08)', fontSize: 16}}>{x}</div>
            ))}
          </div>
        </AbsoluteFill>
      </Tv>
    </AbsoluteFill>
  );
};

const Outro: React.FC = () => {
  const t = useIn(16);
  return (
    <AbsoluteFill style={{alignItems: 'center', justifyContent: 'center', fontFamily: F, color: C.text, opacity: t, textAlign: 'center'}}>
      <div style={{fontSize: 56, fontWeight: 700}}>ONCE</div>
      <div style={{fontSize: 28, color: C.accent, marginTop: 18, fontWeight: 700}}>once.kousozo.tech</div>
      <div style={{fontSize: 22, color: C.dim, marginTop: 10}}>github.com/fk0u/once-home · gratis &amp; open source</div>
      <div style={{fontSize: 20, color: C.dim, marginTop: 34}}>Tidak punya TV Android? Tonton langsung di once.kousozo.tech/watch</div>
    </AbsoluteFill>
  );
};

// ---------------------------------------------------------------- timeline

const SCENES: [React.FC, number][] = [
  [OnceSplash, 56], [Title, 80], [WhichFile, 170], [Download, 160], [Unknown, 140], [PlayProtect, 210],
  [TurnOff, 270], [TvDev, 200], [PickTv, 190], [AllowTv, 110], [Done, 130], [Outro, 120],
];
export const INSTALL_TUTORIAL_FRAMES = SCENES.reduce((a, [, d]) => a + d, 0);

export const InstallTutorial: React.FC = () => {
  let from = 0;
  return (
    <AbsoluteFill style={{background: `radial-gradient(120% 120% at 20% 10%, #2a1f19, ${C.bg} 60%)`}}>
      {SCENES.map(([S, d], i) => {
        const el = <Sequence key={i} from={from} durationInFrames={d}><S /></Sequence>;
        from += d;
        return el;
      })}
    </AbsoluteFill>
  );
};
