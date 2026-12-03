import React from 'react';
import {AbsoluteFill, Img, staticFile, useCurrentFrame, useVideoConfig} from 'remotion';

// G2: "Siaran tidak dapat diakses" as a calm loop over the designed card (once_live_unavailable.jpg).
// Only light moves: a warm glow drifts across the gradient and the logo's ember breathes. The text and the
// support QR stay still and sharp (nothing scales over them), so the QR keeps scanning.
export const OnceSlate: React.FC = () => {
  const f = useCurrentFrame();
  const {durationInFrames: D} = useVideoConfig();
  const t = (f / D) * Math.PI * 2; // the loop ends where it starts
  const gx = 30 + 18 * Math.cos(t), gy = 70 + 14 * Math.sin(t);
  const breath = 0.5 + 0.5 * Math.sin(t * 2);
  return (
    <AbsoluteFill>
      <Img src={staticFile('once_live_unavailable.jpg')} style={{width: 1280, height: 720}} />
      <AbsoluteFill style={{background: `radial-gradient(ellipse 46% 60% at ${gx}% ${gy}%, rgba(255,176,102,0.16), rgba(255,176,102,0) 70%)`, mixBlendMode: 'screen'}} />
      {/* the ember in the "live." logo, top left (≈ 106,109 on the 1280 card) */}
      <div style={{position: 'absolute', left: 106 - 22, top: 109 - 22, width: 44, height: 44, borderRadius: 22,
        background: 'radial-gradient(circle, rgba(255,176,102,0.55), rgba(255,176,102,0) 70%)', opacity: 0.35 + 0.65 * breath, transform: `scale(${0.8 + 0.4 * breath})`}} />
    </AbsoluteFill>
  );
};
