// Two field recordings (a morning breeze, crickets at night) that cross-fade with the hour. Fetched only when asked for.
export function createSound() {
  const ctx = new AudioContext(), out = ctx.createGain(), comp = ctx.createDynamicsCompressor(); out.gain.value = 0; out.connect(comp).connect(ctx.destination);
  const track = async (url: string, level: number) => {
    const g = ctx.createGain(); g.gain.value = level; g.connect(out);
    const raw = await ctx.decodeAudioData(await (await fetch(url)).arrayBuffer()), f = Math.floor(raw.sampleRate * 2), n = raw.length - f, b = ctx.createBuffer(raw.numberOfChannels, n, raw.sampleRate);
    for (let c = 0; c < raw.numberOfChannels; c++) { // the tail is folded into the head, so the loop has no seam
      const s = raw.getChannelData(c), d = b.getChannelData(c); d.set(s.subarray(0, n)); for (let i = 0; i < f; i++) { const k = i / f; d[i] = s[i] * Math.sqrt(k) + s[n + i] * Math.sqrt(1 - k); }
    }
    const src = ctx.createBufferSource(); src.buffer = b; src.loop = true; src.connect(g); src.start(); return g;
  };
  const LOUD = 9; // the recordings are very quiet (about -50 dB)
  let k = 0; const day = track("/meadow/day.mp3", LOUD), night = track("/meadow/night.mp3", 0); day.catch(() => {}); night.catch(() => {});
  const mix = () => { void day.then((g) => g.gain.setTargetAtTime(LOUD * (1 - 0.8 * k), ctx.currentTime, 0.6), () => {}); void night.then((g) => g.gain.setTargetAtTime(LOUD * 0.7 * k, ctx.currentTime, 0.6), () => {}); };
  let rest = 0;
  return {
    play(on: boolean) { clearTimeout(rest); if (on) void ctx.resume(); else rest = window.setTimeout(() => void ctx.suspend(), 1500); // after the fade
      out.gain.cancelScheduledValues(ctx.currentTime); out.gain.setTargetAtTime(on ? 1 : 0, ctx.currentTime, on ? 0.9 : 0.25); },
    night(v: number) { if (v !== k && (Math.abs(v - k) > 0.01 || v === 0 || v === 1)) { k = v; mix(); } },
    close() { clearTimeout(rest); void ctx.close(); },
  };
}
