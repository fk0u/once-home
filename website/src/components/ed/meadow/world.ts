// The ONCE meadow: one small TV on a quiet hill, from dawn (0) over noon (1) and dusk (2) to night (3).
// Sun and moon are the ONCE mark. Everything is generated here; the only images are the app's own screenshots.
import {
  BufferAttribute, BufferGeometry, Color, ConeGeometry, CylinderGeometry, DoubleSide, Group, IcosahedronGeometry, InstancedBufferAttribute,
  InstancedBufferGeometry, InstancedMesh, Matrix4, Mesh, Object3D, PerspectiveCamera, PlaneGeometry, Points, Scene, ShaderMaterial, Shape, ShapeGeometry,
  SphereGeometry, SRGBColorSpace, BoxGeometry, Texture, TextureLoader, Vector2, Vector3, WebGLRenderer, AdditiveBlending, type IUniform,
} from "three";
import { RoundedBoxGeometry } from "three/examples/jsm/geometries/RoundedBoxGeometry.js";
import { mergeGeometries } from "three/examples/jsm/utils/BufferGeometryUtils.js";

type Sky = { top: string; low: string; fog: string; sun: string; amb: string; base: string; tip: string; power: number; night: number; glow: number; body: [number, number] };
// body = [azimuth, elevation] of the sun in degrees; the moon has its own place
const DAY: Sky[] = [
  { top: "#86b4c6", low: "#fbe6cf", fog: "#e9e8dc", sun: "#ffd3a0", amb: "#a5bcc0", base: "#35602f", tip: "#aebf62", power: 1.0, night: 0, glow: 0.05, body: [19.5, 8.5] },
  { top: "#6fb0d2", low: "#e2f1ee", fog: "#d2e6e3", sun: "#fff2d6", amb: "#b4cdd2", base: "#37702e", tip: "#9fc25c", power: 1.15, night: 0, glow: 0, body: [8, 46] },
  { top: "#65799f", low: "#ffc094", fog: "#dfb49c", sun: "#ffa873", amb: "#8f8ea4", base: "#2f5230", tip: "#a7a257", power: 0.86, night: 0.12, glow: 0.35, body: [-8.5, 7] },
  { top: "#0a1626", low: "#31505f", fog: "#1d3441", sun: "#8fb4cf", amb: "#2d4558", base: "#10261d", tip: "#3d6149", power: 0.42, night: 1, glow: 1, body: [-24, -14] },
];
const MOON: [number, number] = [10, 13];
const dir = ([az, el]: [number, number]) => {
  const a = (az * Math.PI) / 180, e = (el * Math.PI) / 180;
  return new Vector3(Math.sin(a) * Math.cos(e), Math.sin(e), -Math.cos(a) * Math.cos(e));
};

const smooth = (a: number, b: number, x: number) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };
/** Ground height: flat under the TV, a valley around it, rolling hills behind. */
export function ground(x: number, z: number) {
  const d = Math.hypot(x, z * 1.1);
  const near = 0.42 * Math.sin(x * 0.27 + 1.1) * Math.cos(z * 0.21) + 0.2 * Math.sin(x * 0.5 + z * 0.33);
  const back = smooth(-7, -48, z);
  const sides = smooth(5, 24, Math.abs(x + 1.5 + z * 0.12)) * (2.1 + 0.6 * Math.sin(z * 0.11 + x * 0.05));
  const hills = back * (2.3 + 2.6 * Math.sin(x * 0.085 + 0.6 + z * 0.02) + 1.7 * Math.sin(x * 0.047 - z * 0.075 + 2.2) + 0.8 * Math.sin(x * 0.17 + z * 0.1));
  const dip = -1.5 * smooth(-3, -12, z) * smooth(-34, -14, z);
  return near * smooth(1.6, 6, d) + sides * 0.9 + hills + dip;
}

function rng(seed: number) { return () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; }; }

const LIGHT = /* glsl */ `
uniform vec3 uSun, uSunCol, uAmb, uFog, uGlowCol; uniform float uPower, uGlow, uTime, uNight, uTv;
float shade(vec3 p) { // soft contact shadow of the TV, stretched away from the sun
  vec2 q = p.xz - vec2(0.0, -0.05); vec2 s = normalize(uSun.xz + 1e-4); float len = mix(2.6, 0.5, clamp(uSun.y * 1.3, 0.0, 1.0));
  float al = dot(q, -s), ac = dot(q, vec2(-s.y, s.x));
  float body = smoothstep(2.2, 0.7, length(vec2(q.x * 0.85, q.y * 1.5)));
  float fall = smoothstep(1.9, 0.9, abs(ac)) * smoothstep(-0.4, 0.4, al) * smoothstep(len + 1.6, len * 0.4, al) * (1.0 - uNight);
  return 1.0 - max(body * 0.62, fall * 0.42) * uTv;
}
vec3 screenLight(vec3 p) { vec3 d = p - vec3(0.0, 1.1, 1.0); float f = 1.0 / (1.0 + dot(d * vec3(0.8, 1.0, 0.75), d)); return uGlowCol * f * uGlow * step(0.2, p.z + 0.4) * 1.25; }
vec3 fog(vec3 c, float d, float y) { float f = 1.0 - exp(-pow(max(d - 11.0, 0.0) * 0.0132, 1.3)); f = clamp(f + 0.2 * smoothstep(1.2, -1.6, y) * smoothstep(14.0, 34.0, d), 0.0, 1.0); return mix(c, uFog, f); }
`;
const NOISE = /* glsl */ `
float hash(vec2 p) { uvec2 q = uvec2(ivec2(floor(p * 8.0 + 0.5))) * uvec2(1597334673u, 3812015801u); uint n = (q.x ^ q.y) * 1597334673u; return float(n >> 8) / 16777215.0; } // integers: no seams on any GPU
float noise(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y); }
float fbm(vec2 p) { float a = 0.5, s = 0.0; for (int i = 0; i < 4; i++) { s += a * noise(p); p = p * 2.03 + 17.1; a *= 0.5; } return s; }
`;

export type World = { setTime(t: number): void; setShot(shot: number): void; setScreen(a: number, b: number, mix: number): void; setHomes(n: number | null): void; resize(): void; frame(now: number): void; showTv(v: boolean): void; dispose(): void; pointer(x: number, y: number): void; lighten(): void };

export function createWorld(canvas: HTMLCanvasElement, screens: string[], opts: { still: boolean; small: boolean }): World {
  const renderer = new WebGLRenderer({ canvas, antialias: true, powerPreference: "low-power", alpha: false });
  let dpr = Math.min(window.devicePixelRatio || 1, opts.small ? 1.5 : 1.6);
  renderer.setPixelRatio(dpr);
  const scene = new Scene(), cam = new PerspectiveCamera(33, 1, 0.1, 400), rand = rng(11);

  const u: Record<string, IUniform> = {
    uTime: { value: 0 }, uSun: { value: new Vector3() }, uSunCol: { value: new Color() }, uAmb: { value: new Color() }, uFog: { value: new Color() },
    uTop: { value: new Color() }, uLow: { value: new Color() }, uBase: { value: new Color() }, uTip: { value: new Color() }, uGlowCol: { value: new Color("#ffc890") },
    uPower: { value: 1 }, uGlow: { value: 0 }, uNight: { value: 0 }, uTv: { value: 1 }, uBody: { value: new Vector3() }, uMoon: { value: dir(MOON) },
  };
  const mat = (vertexShader: string, fragmentShader: string, extra: Record<string, IUniform> = {}, more = {}) => {
    const m = new ShaderMaterial({ vertexShader, fragmentShader, ...more }); m.uniforms = { ...u, ...extra }; return m; // shared objects: one update reaches every material
  };
  const END = "\n#include <colorspace_fragment>\n}";

  /* sky, with the mark as sun and moon */
  const sky = new Mesh(new SphereGeometry(300, 32, 20), mat(
    "varying vec3 vD; void main() { vD = position; vec4 p = projectionMatrix * mat4(mat3(viewMatrix)) * vec4(position, 1.0); gl_Position = p.xyww; }",
    /* glsl */ `uniform vec3 uTop, uLow, uFog, uSunCol, uBody, uMoon; uniform float uTime, uNight; varying vec3 vD; ${NOISE}
    vec2 mark(vec3 d, vec3 c, float r) { // x: dot, y: open ring
      vec3 rt = normalize(cross(c, vec3(0, 1, 0))), up = cross(rt, c); if (dot(d, c) < 0.0) return vec2(0.0);
      vec2 p = vec2(dot(d, rt), dot(d, up)) / r; float l = length(p), a = atan(p.y, p.x), w = fwidth(l) * 1.2;
      float ring = smoothstep(w, -w, abs(l - 1.0) - 0.125) * smoothstep(0.37, 0.41, abs(a - 0.87));
      float dotm = smoothstep(w, -w, length(p - vec2(-0.04, -0.13)) - 0.3); return vec2(dotm, ring); }
    void main() { vec3 d = normalize(vD); float y = max(d.y, 0.0);
      vec3 c = mix(uLow, uTop, pow(smoothstep(0.0, 0.46, y), 0.8)); c = mix(uFog, c, smoothstep(-0.01, 0.07, d.y));
      vec2 q = d.xz / (d.y + 0.16); float cl = smoothstep(0.50, 0.86, fbm(q * vec2(0.75, 1.9) + vec2(uTime * 0.006, 3.0))) * smoothstep(0.02, 0.2, d.y);
      c = mix(c, mix(mix(uLow, vec3(1.0), 0.55), uLow * 0.8, uNight), cl * mix(0.6, 0.22, uNight));
      float s = max(dot(d, uBody), 0.0); vec2 m = mark(d, uBody, 0.052); float up = smoothstep(-0.06, 0.03, uBody.y);
      c += uSunCol * (pow(s, 12.0) * 0.10 + pow(s, 120.0) * 0.14) * up; c = mix(c, vec3(1.0, 0.33, 0.075), m.x * 0.92 * up); c = mix(c, vec3(1.0, 0.56, 0.21), m.y * 0.85 * up);
      float n = smoothstep(0.55, 1.0, uNight); float mo = max(dot(d, uMoon), 0.0); m = mark(d, uMoon, 0.045);
      c += vec3(0.35, 0.5, 0.6) * (pow(mo, 30.0) * 0.12 + pow(mo, 400.0) * 0.25) * n; c = mix(c, vec3(1.0, 0.86, 0.66), max(m.x, m.y * 0.85) * n);
      vec2 g = vec2(atan(d.x, -d.z), d.y) * 62.0, id = floor(g); float h = hash(id); vec2 o = fract(g) - 0.5 - 0.6 * (vec2(hash(id + 3.1), hash(id + 7.7)) - 0.5);
      c += vec3(0.9, 0.95, 1.0) * step(0.86, h) * smoothstep(0.09, 0.0, length(o)) * (0.45 + 0.4 * sin(uTime * (0.4 + h) + h * 90.0)) * n * smoothstep(0.06, 0.3, d.y) * (1.0 - cl);
      c += (hash(gl_FragCoord.xy) - 0.5) / 255.0; gl_FragColor = vec4(c, 1.0);${END}`, {}, { side: DoubleSide, depthWrite: false, depthTest: false }));
  sky.renderOrder = -10; sky.frustumCulled = false; scene.add(sky);

  /* two mountain ridges */
  for (const [z, hgt, seed, dark] of [[-190, 25, 1.7, 0.22], [-135, 13, 4.2, 0.4]] as const) {
    const n = 160, pos: number[] = [], idx: number[] = [];
    for (let i = 0; i <= n; i++) {
      const x = (i / n - 0.5) * 420, f = x * 0.02 + seed;
      const y = hgt * (0.42 + 0.26 * Math.sin(f) + 0.2 * Math.sin(f * 2.3 + 1) + 0.09 * Math.sin(f * 5.1) + 0.035 * Math.sin(f * 13) + 0.02 * Math.sin(f * 29));
      pos.push(x, -12, z, x, y, z); if (i < n) idx.push(i * 2, i * 2 + 2, i * 2 + 1, i * 2 + 1, i * 2 + 2, i * 2 + 3);
    }
    const g = new BufferGeometry(); g.setAttribute("position", new BufferAttribute(new Float32Array(pos), 3)); g.setIndex(idx);
    scene.add(new Mesh(g, mat("varying float vY; void main() { vY = position.y; gl_Position = projectionMatrix * viewMatrix * vec4(position, 1.0); }",
      `uniform vec3 uFog, uTop, uAmb; uniform float uDark, uTall; varying float vY; void main() { vec3 c = mix(uTop, uAmb, 0.45) * 0.82; gl_FragColor = vec4(mix(uFog, c, uDark * smoothstep(-1.0, uTall, vY) + 0.04), 1.0);${END}`,
      { uDark: { value: dark * 1.6 }, uTall: { value: hgt * 0.8 } }, { side: DoubleSide })));
  }

  /* ground */
  const gg = new PlaneGeometry(190, 128, opts.small ? 130 : 200, opts.small ? 100 : 150); gg.rotateX(-Math.PI / 2); gg.translate(0, 0, -46);
  const gp = gg.attributes.position; for (let i = 0; i < gp.count; i++) gp.setY(i, ground(gp.getX(i), gp.getZ(i))); gg.computeVertexNormals();
  scene.add(new Mesh(gg, mat("varying vec3 vP, vN; varying float vZ; void main() { vP = position; vN = normal; vec4 v = viewMatrix * vec4(position, 1.0); vZ = -v.z; gl_Position = projectionMatrix * v; }",
    `${LIGHT}${NOISE} uniform vec3 uBase, uTip; varying vec3 vP, vN; varying float vZ; void main() { vec3 n = normalize(vN);
      float band = noise(vP.xz * 0.11 + 4.0), fine = noise(vP.xz * vec2(1.6, 5.0)); vec3 c = mix(uBase, uTip, clamp(0.16 + 0.5 * band + 0.22 * (fine - 0.5) + 0.25 * n.y - 0.1, 0.0, 1.0));
      float l = max(dot(n, uSun) * 0.6 + 0.4, 0.0); c *= uAmb * 0.75 + uSunCol * l * uPower * 0.95; c *= shade(vP); c += screenLight(vP) * uTip * 0.9; c = fog(c, vZ, vP.y); gl_FragColor = vec4(c, 1.0);${END}`)));

  /* grass */
  const blades = opts.small ? 26000 : 78000, blade = new InstancedBufferGeometry();
  blade.setAttribute("position", new BufferAttribute(new Float32Array([-1, 0, 0, 1, 0, 0, -0.8, 0.4, 0, 0.8, 0.4, 0, -0.45, 0.75, 0, 0.45, 0.75, 0, 0, 1, 0]), 3)); blade.setIndex([0, 1, 2, 2, 1, 3, 2, 3, 4, 4, 3, 5, 4, 5, 6]);
  const root = new Float32Array(blades * 4), spec = new Float32Array(blades * 4);
  for (let i = 0; i < blades;) {
    const r = rand(), z = 9.2 - 36 * Math.pow(r, 1.55), span = 3.4 + (9.5 - z) * 0.62, x = (rand() * 2 - 1) * span;
    if (Math.abs(x) < 1.42 && z > -0.5 && z < 0.44) continue; // the TV stands here
    const far = (9.2 - z) / 36, tuft = 0.55 + 0.45 * Math.sin(x * 1.3 + Math.sin(z * 1.1) * 2) * Math.cos(z * 0.9);
    root.set([x, ground(x, z) - 0.03, z, rand() * 6.283], i * 4);
    spec.set([(0.2 + 0.2 * rand() + 0.14 * tuft) * (1 + far * 0.5) * (Math.abs(x) < 1.7 && z > 0.4 && z < 2.4 ? 0.72 : 1), (0.011 + 0.008 * rand()) * (1 + far * 3.4) * (opts.small ? 1.7 : 1), rand(), tuft], i * 4); i++;
  }
  blade.setAttribute("aRoot", new InstancedBufferAttribute(root, 4)); blade.setAttribute("aSpec", new InstancedBufferAttribute(spec, 4)); blade.instanceCount = blades;
  const WIND = /* glsl */ `vec2 wind(vec2 p, float ph) { float g = sin(p.x * 0.35 + p.y * 0.22 - uTime * 0.75) * 0.5 + 0.5; return vec2(0.20 * g + 0.05 * sin(uTime * 1.5 + ph) + 0.04, 0.05 * sin(uTime * 0.9 + ph * 1.7)); }`;
  const grass = new Mesh(blade, mat(/* glsl */ `attribute vec4 aRoot, aSpec; uniform float uTime; varying vec3 vP; varying float vV, vZ, vR, vT; ${WIND}
    void main() { float v = position.y, c = cos(aRoot.w), s = sin(aRoot.w); vec3 p = vec3(position.x * aSpec.y * c, v * aSpec.x, position.x * aSpec.y * s);
      vec2 w = wind(aRoot.xz, aRoot.w) + vec2(c, s) * 0.16; p.xz += w * v * v * aSpec.x * 1.5; p.y -= dot(w, w) * v * v * aSpec.x * 0.7; p += aRoot.xyz;
      vP = p; vV = v; vR = aSpec.z; vT = aSpec.w; vec4 m = viewMatrix * vec4(p, 1.0); vZ = -m.z; gl_Position = projectionMatrix * m; }`,
    `${LIGHT}${NOISE} uniform vec3 uBase, uTip; varying vec3 vP; varying float vV, vZ, vR, vT; void main() { float band = noise(vP.xz * 0.11 + 4.0);
      vec3 c = mix(uBase * 0.62, uTip, clamp(vV * 0.78 + 0.28 * (vR - 0.5) + 0.35 * (band - 0.5) + 0.08 * vT, 0.0, 1.0)); vec3 e = normalize(vP - cameraPosition); float back = pow(max(dot(e, uSun), 0.0), 5.0);
      c *= uAmb * 0.75 + uSunCol * uPower * (0.74 + 0.9 * back * vV); c *= shade(vP) * mix(0.72, 1.0, vV); c += screenLight(vP) * uTip * (0.35 + vV); c = fog(c, vZ, vP.y); gl_FragColor = vec4(c, 1.0);${END}`, {}, { side: DoubleSide }));
  grass.frustumCulled = false; scene.add(grass);

  /* wild flowers */
  const fl = opts.small ? 240 : 620, fg = new InstancedBufferGeometry(), fq = new PlaneGeometry(1, 1); fg.index = fq.index; fg.setAttribute("position", fq.attributes.position); fg.setAttribute("uv", fq.attributes.uv);
  const fr = new Float32Array(fl * 4), fk = new Float32Array(fl);
  for (let i = 0; i < fl; i++) {
    const c = Math.floor(rand() * 16), cx = Math.sin(c * 2.4) * (2.6 + c * 0.5), cz = 5.4 - c * 1.15; let x = cx + (rand() + rand() - 1) * 2.4; const z = cz + (rand() + rand() - 1) * 1.8;
    if (Math.abs(x) < 1.9 && z > -1 && z < 3) x += x < 0 ? -2.2 : 2.2;
    fr.set([x, ground(x, z) + 0.3 + rand() * 0.2, z, rand() * 6.28], i * 4); fk[i] = c % 3 === 0 ? 1 : 0;
  }
  fg.setAttribute("aRoot", new InstancedBufferAttribute(fr, 4)); fg.setAttribute("aKind", new InstancedBufferAttribute(fk, 1)); fg.instanceCount = fl;
  const flowers = new Mesh(fg, mat(`attribute vec4 aRoot; attribute float aKind; uniform float uTime; varying vec2 vU; varying float vK, vZ, vA; varying vec3 vP; ${WIND}
    void main() { vU = uv * 2.0 - 1.0; vK = aKind; vA = aRoot.w; vec3 p = aRoot.xyz; p.xz += wind(p.xz, aRoot.w) * 0.42; vP = p; vec4 m = viewMatrix * vec4(p, 1.0); m.xy += position.xy * vec2(0.078, 0.07); vZ = -m.z; gl_Position = projectionMatrix * m; }`,
    `${LIGHT} varying vec2 vU; varying float vK, vZ, vA; varying vec3 vP; void main() { float l = length(vU), a = atan(vU.y, vU.x) + vA; if (l > 0.62 + 0.34 * abs(cos(a * 2.5))) discard;
      vec3 c = mix(vec3(0.95, 0.93, 0.86), vec3(1.0, 0.62, 0.16), vK); c = mix(mix(vec3(0.95, 0.6, 0.1), vec3(0.55, 0.22, 0.05), vK), c, smoothstep(0.2, 0.32, l));
      c *= uAmb * 0.7 + uSunCol * uPower * 0.8; c += screenLight(vP) * 0.6; c = fog(c, vZ, vP.y); gl_FragColor = vec4(c, 1.0);${END}`)); flowers.frustumCulled = false; scene.add(flowers);

  /* soft solids: trees, homes, the TV */
  const SV = (inst: boolean) => `varying vec3 vP, vN, vO; varying float vZ; void main() { vO = position; mat4 m = modelMatrix${inst ? " * instanceMatrix" : ""}; vec4 w = m * vec4(position, 1.0); vP = w.xyz; vN = normalize(mat3(m) * normal); vec4 v = viewMatrix * w; vZ = -v.z; gl_Position = projectionMatrix * v; }`;
  const soft = (hex: string, o: { inst?: boolean; leaf?: boolean; gloss?: number; lit?: number } = {}) => mat(SV(!!o.inst),
    `${LIGHT}${NOISE} uniform vec3 uCol; uniform float uGloss, uLeaf, uLit; varying vec3 vP, vN, vO; varying float vZ; void main() { vec3 n = normalize(vN); vec3 c = uCol;
      if (uLeaf > 0.5) { float k = noise(vP.xy * 5.0 + vP.z * 3.0); n = normalize(n + (vec3(noise(vP.xy * 4.0), noise(vP.yz * 4.0), noise(vP.zx * 4.0)) - 0.5) * 1.1); c *= 0.65 + 0.6 * k; c *= 0.55 + 0.45 * smoothstep(0.0, 1.5, vO.y); }
      float hemi = n.y * 0.5 + 0.5, l = smoothstep(-0.35, 1.0, dot(n, uSun)); vec3 e = normalize(cameraPosition - vP); vec3 h = normalize(e + uSun);
      vec3 front = uSunCol * 0.32 * max(dot(n, vec3(0.0, 0.2, 1.0)), 0.0); vec3 col = c * (uAmb * mix(0.5, 1.05, hemi) + uSunCol * uPower * l * 0.85 + front * uPower);
      col += uSunCol * uGloss * (pow(max(dot(n, h), 0.0), 38.0) * 0.5 + pow(1.0 - max(dot(n, e), 0.0), 3.0) * 0.28) * uPower; col = mix(col, uGlowCol * 1.15, uLit * uNight);
      col = fog(col, vZ, vP.y); gl_FragColor = vec4(col, 1.0);${END}`,
    { uCol: { value: new Color(hex) }, uGloss: { value: o.gloss ?? 0 }, uLeaf: { value: o.leaf ? 1 : 0 }, uLit: { value: o.lit ?? 0 } });

  const puff = [[0, 0.75, 0, 0.72], [0.5, 0.55, 0.1, 0.5], [-0.52, 0.5, 0.05, 0.52], [0.12, 1.15, -0.05, 0.5], [-0.15, 0.45, 0.4, 0.45]].map(([x, y, z, r]) => { const g = new IcosahedronGeometry(r, opts.small ? 2 : 3), a = g.attributes.position;
    for (let i = 0; i < a.count; i++) { const px = a.getX(i), py = a.getY(i), pz = a.getZ(i), k = 1 + 0.07 * Math.sin(px * 13 + x * 9) * Math.sin(py * 14 + y * 7) * Math.sin(pz * 12 + 1) + 0.05 * Math.sin(px * 29 + pz * 17) * Math.sin(py * 31 + x); a.setXYZ(i, px * k, py * k, pz * k); }
    g.translate(x, y, z); return g; });
  const tg = mergeGeometries(puff)!, spots: [number, number, number][] = [];
  for (const [x, z, n, w] of [[-19, -20, 9, 2.6], [11.5, -14, 7, 2.4], [-25, -32, 10, 5], [22, -27, 11, 5], [4, -35, 8, 5], [-7, -47, 10, 7], [33, -46, 9, 7], [-42, -50, 9, 8]] as const)
    for (let i = 0; i < n; i++) spots.push([x + (rand() + rand() - 1) * w, z + (rand() - 0.5) * w * 0.6, 0.85 + rand() * 0.9]);
  const trees = new InstancedMesh(tg, soft("#4d7a45", { inst: true, leaf: true }), spots.length), o3 = new Object3D();
  spots.forEach(([x, z, s], i) => { o3.position.set(x, ground(x, z) - 0.15, z); o3.rotation.y = i * 2.1; o3.scale.set(s, s * (0.9 + (i % 4) * 0.13), s); o3.updateMatrix(); trees.setMatrixAt(i, o3.matrix); }); trees.frustumCulled = false; scene.add(trees);

  /* homes on the hills */
  const gable = new BufferGeometry().copy(new CylinderGeometry(0.01, 1.02, 0.75, 4, 1)); gable.rotateY(Math.PI / 4); gable.scale(1, 1, 0.8);
  const homes: [number, number, number][] = [[7.4, -20, 1.05], [10.2, -23, 0.9], [-9.5, -25, 1], [-25, -31, 1.1], [17, -36, 1.2], [-3, -41, 1.15], [1.5, -44, 1.1], [27, -42, 1.3]];
  const add = (g: BufferGeometry, hex: string, place: (o: Object3D, h: [number, number, number]) => void, lit = 0) => {
    const m = new InstancedMesh(g, soft(hex, { inst: true, lit }), homes.length);
    homes.forEach((h, i) => { o3.position.set(h[0], ground(h[0], h[1]), h[1]); o3.rotation.set(0, 0, 0); o3.scale.setScalar(h[2]); place(o3, h); o3.updateMatrix(); m.setMatrixAt(i, o3.matrix); }); m.frustumCulled = false; scene.add(m); return m;
  };
  add(new BoxGeometry(1.3, 0.9, 1), "#efe4d2", (o) => { o.position.y += 0.4; }); add(gable, "#a2603f", (o, h) => { o.position.y += 0.85 * h[2] + 0.33 * h[2] - 0.05; });
  const windows = [-1, 1].map((side) => add(new BoxGeometry(0.24, 0.28, 0.05), "#5a6a6c", (o, h) => { o.position.y += 0.45; o.position.x += side * 0.3 * h[2]; o.position.z += 0.51 * h[2]; }, 1));

  /* one light per device that is online now: first the windows of the homes, then lanterns on the hills */
  const MAXL = 400, lp = new Float32Array(MAXL * 3), ls = new Float32Array(MAXL);
  const seen = (x: number, y: number, z: number) => { for (let k = 0.15; k < 0.97; k += 0.04) if (ground(x * k, 13 + (z - 13) * k) > 2.9 + (y - 2.9) * k - 0.1) return false; return true; }; // not behind a hill in the closing view
  for (let i = 0, tries = 0; i < MAXL; tries++) { const z = -15 - rand() * 60, x = (rand() * 2 - 1) * (7 - z * 0.5), y = ground(x, z) + 0.5; if (tries < 6000 && (Math.abs(x) < 2.4 - z * 0.1 || !seen(x, y, z))) continue; lp.set([x, y, z], i * 3); ls[i++] = rand(); }
  const lg = new BufferGeometry(); lg.setAttribute("position", new BufferAttribute(lp, 3)); lg.setAttribute("aSeed", new BufferAttribute(ls, 1)); lg.setDrawRange(0, 0);
  const lights = new Points(lg, mat("attribute float aSeed; uniform float uTime, uPx; varying float vA; void main() { vec4 m = viewMatrix * vec4(position, 1.0); vA = 0.75 + 0.25 * sin(uTime * 0.6 + aSeed * 40.0); gl_PointSize = uPx * max(16.0, (860.0 + 260.0 * aSeed) / -m.z); gl_Position = projectionMatrix * m; }",
    `uniform float uNight; varying float vA; void main() { float l = length(gl_PointCoord - 0.5) * 2.0; float a = smoothstep(0.24, 0.08, l) + 0.32 * pow(max(1.0 - l, 0.0), 2.2); gl_FragColor = vec4(vec3(1.0, 0.47, 0.13) * a * 1.5 * vA * smoothstep(0.35, 1.0, uNight), 1.0);${END}`,
    { uPx: { value: 1 } }, { transparent: true, depthWrite: false, blending: AdditiveBlending })); lights.frustumCulled = false; scene.add(lights);

  /* the TV */
  const tv = new Group(); tv.position.set(0, 0.42, 0); tv.rotation.y = -0.1; scene.add(tv);
  const part = (g: BufferGeometry, m: ShaderMaterial, x = 0, y = 0, z = 0) => { const p = new Mesh(g, m); p.position.set(x, y, z); tv.add(p); return p; };
  const wood = soft("#b07a4c", { gloss: 0.12 }), cream = soft("#f1e6d4", { gloss: 0.35 }), dark = soft("#2a231e", { gloss: 0.5 });
  part(new RoundedBoxGeometry(3.3, 2.22, 0.95, 8, 0.3), cream, 0, 1.11, -0.05);
  part(new RoundedBoxGeometry(2.6, 1.6, 0.6, 6, 0.28), cream, 0, 1.08, -0.6);
  part(new RoundedBoxGeometry(3.0, 1.78, 0.2, 6, 0.1), dark, 0, 1.2, 0.36);
  for (const [x, z] of [[-1.2, 0.22], [1.2, 0.22], [-1.0, -0.6], [1.0, -0.6]]) { const l = part(new CylinderGeometry(0.075, 0.045, 0.62, 14), wood, x, -0.2, z); l.rotation.z = x > 0 ? 0.2 : -0.2; l.rotation.x = z > 0 ? -0.14 : 0.14; }
  const ember = soft("#f07a45", { gloss: 0.4, lit: 0.7 }); part(new SphereGeometry(0.048, 18, 14), ember, 1.22, 0.175, 0.415).scale.z = 0.5;
  for (let i = 0; i < 7; i++) part(new RoundedBoxGeometry(0.05, 0.026, 0.03, 2, 0.012), dark, -1.26 + i * 0.09, 0.175, 0.42);

  const W = 2.82, H = W * 9 / 16, R = 0.1, sh = new Shape();
  sh.moveTo(-W / 2 + R, -H / 2); sh.lineTo(W / 2 - R, -H / 2); sh.quadraticCurveTo(W / 2, -H / 2, W / 2, -H / 2 + R); sh.lineTo(W / 2, H / 2 - R); sh.quadraticCurveTo(W / 2, H / 2, W / 2 - R, H / 2);
  sh.lineTo(-W / 2 + R, H / 2); sh.quadraticCurveTo(-W / 2, H / 2, -W / 2, H / 2 - R); sh.lineTo(-W / 2, -H / 2 + R); sh.quadraticCurveTo(-W / 2, -H / 2, -W / 2 + R, -H / 2);
  const sg = new ShapeGeometry(sh, 8), sp = sg.attributes.position, suv = sg.attributes.uv; for (let i = 0; i < sp.count; i++) suv.setXY(i, sp.getX(i) / W + 0.5, sp.getY(i) / H + 0.5);
  const blank = new Texture(), su = { uA: { value: blank }, uB: { value: blank }, uMix: { value: 0 }, uOn: { value: 0 } };
  part(sg, mat("varying vec2 vU; varying vec3 vP; void main() { vU = uv; vec4 w = modelMatrix * vec4(position, 1.0); vP = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }",
    `uniform sampler2D uA, uB; uniform float uMix, uOn; uniform vec3 uTop, uLow; uniform float uNight; varying vec2 vU; varying vec3 vP; void main() {
      vec3 c = mix(texture2D(uA, vU).rgb, texture2D(uB, vU).rgb, smoothstep(0.0, 1.0, uMix)); c = mix(vec3(0.012, 0.01, 0.008), c * 1.12, uOn);
      float g = smoothstep(0.42, 0.0, abs(vU.x * 0.9 - vU.y * 0.55 - 0.08)) * smoothstep(0.25, 1.0, vU.y); c += mix(uLow, uTop, 0.5) * g * 0.07 * (1.0 - uNight); gl_FragColor = vec4(c, 1.0);${END}`, su), 0, 1.2, 0.463);

  /* a bird that has nowhere to be */
  const bird = new Group(); bird.position.set(-0.95, 2.22, 0.05); bird.rotation.y = 0.55; tv.add(bird);
  const bp = (g: BufferGeometry, hex: string, x: number, y: number, z: number) => { const m = new Mesh(g, soft(hex, { gloss: 0.1 })); m.position.set(x, y, z); bird.add(m); return m; };
  bp(new SphereGeometry(0.13, 22, 16), "#5f7f95", 0, 0.14, 0).scale.set(1.25, 1, 0.95); bp(new SphereGeometry(0.1, 18, 14), "#f0c7a0", 0.06, 0.11, 0.035).scale.set(1.05, 0.95, 0.9);
  const head = new Group(); head.position.set(0.13, 0.26, 0); bird.add(head);
  const hp = (g: BufferGeometry, hex: string, x: number, y: number, z: number) => { const m = new Mesh(g, soft(hex, { gloss: 0.2 })); m.position.set(x, y, z); head.add(m); return m; };
  hp(new SphereGeometry(0.09, 20, 14), "#5f7f95", 0, 0, 0); hp(new ConeGeometry(0.024, 0.075, 10), "#d98a3d", 0.11, -0.01, 0).rotation.z = -Math.PI / 2;
  hp(new SphereGeometry(0.014, 10, 8), "#1b1714", 0.045, 0.02, 0.075); hp(new SphereGeometry(0.014, 10, 8), "#1b1714", 0.045, 0.02, -0.075);
  const tail = bp(new BoxGeometry(0.2, 0.025, 0.08), "#4b687c", -0.2, 0.16, 0); tail.rotation.z = -0.35;

  /* screens */
  const loader = new TextureLoader(), tex: (Texture | null)[] = screens.map(() => null); let want: [number, number, number] = [0, 0, 0], dead = false;
  const apply = () => { const a = tex[want[0]], b = tex[want[1]]; if (a) su.uA.value = a; su.uB.value = b || a || blank; su.uMix.value = b ? want[2] : 0; };
  screens.forEach((s, i) => loader.load(s, (t) => { if (dead) return t.dispose(); t.colorSpace = SRGBColorSpace; t.anisotropy = 4; tex[i] = t; apply(); dirty = true; }));

  let time = 0, shot = 0, dirty = true, w = 1, h = 1, last = 0, clock = 0; const ptr = new Vector2(), eased = new Vector2(), ca = new Color(), cb = new Color();
  const mixc = (k: keyof Sky, u0: string, a: Sky, b: Sky, f: number) => (u[u0].value as Color).copy(ca.set(a[k] as string)).lerp(cb.set(b[k] as string), f);
  const setTime = (t: number) => {
    time = Math.min(3, Math.max(0, t)); const i = Math.min(2, Math.floor(time)), f = time - i, a = DAY[i], b = DAY[i + 1], L = (x: number, y: number) => x + (y - x) * f;
    mixc("top", "uTop", a, b, f); mixc("low", "uLow", a, b, f); mixc("fog", "uFog", a, b, f); mixc("sun", "uSunCol", a, b, f); mixc("amb", "uAmb", a, b, f); mixc("base", "uBase", a, b, f); mixc("tip", "uTip", a, b, f);
    u.uPower.value = L(a.power, b.power); u.uNight.value = L(a.night, b.night); u.uGlow.value = L(a.glow, b.glow);
    const body = dir([L(a.body[0], b.body[0]), L(a.body[1], b.body[1])]); (u.uBody.value as Vector3).copy(body);
    // light stays a little higher than the disc, so low suns still model the hills
    (u.uSun.value as Vector3).copy(body).setY(Math.max(body.y, 0.1) + 0.28).lerp(dir(MOON).setY(0.7), smooth(2.5, 3, time)).normalize(); dirty = true;
  };
  const resize = () => {
    w = canvas.clientWidth || 1; h = canvas.clientHeight || 1; renderer.setPixelRatio(dpr); renderer.setSize(w, h, false); cam.aspect = w / h; (lights.material as ShaderMaterial).uniforms.uPx.value = (dpr * h) / 900; dirty = true;
  };
  const place = () => {
    const wide = smooth(0.8, 1.25, w / h), half = Math.tan((cam.fov * Math.PI) / 360);
    const s1 = smooth(0, 1, shot), s2 = smooth(1, 2, shot); // 0 hero · 1 the day, TV to one side · 2 the wide night
    const fit = 3.3 / (0.84 * 2 * half * (w / h)); let dist = Math.max(10.2, fit); dist = dist + (Math.max(8.0, fit) - dist) * s1 * wide; dist += (Math.max(13, fit * 1.25) - dist) * s2;
    (u.uMoon.value as Vector3).copy(dir([MOON[0] + ((wide > 0.5 ? 20.5 : 5) - MOON[0]) * s2, MOON[1] + ((wide > 0.5 ? 9 : 5.5) - MOON[1]) * s2])); // clear of the closing headline
    const ex = eased.x * 0.35, ey = eased.y * 0.12; cam.position.set(ex + Math.sin(clock * 0.07) * 0.1, 1.75 + ey + s2 * 1.15, dist); cam.lookAt(ex * 0.3, 1.62 + s2 * 0.7, 0);
    const sx = 0.2 * wide * s1 * (1 - s2), sy = 0.225 * (1 - s1 * wide) * (1 - s2) + 0.1 * s1 * wide * (1 - s2) + 0.24 * s2; cam.setViewOffset(w, h, -sx * w, -sy * h, w, h); cam.updateProjectionMatrix();
  };
  setTime(0); resize();
  return {
    setTime, resize, setShot(s) { shot = s; dirty = true; },
    setScreen(a, b, m) { want = [a, b, m]; apply(); dirty = true; },
    // n = devices online, null = not known yet. Each home (both its windows) is one device; the rest are lanterns
    setHomes(n) { for (const w of windows) w.count = n == null ? homes.length : Math.min(homes.length, n); lg.setDrawRange(0, Math.max(0, Math.min(MAXL, (n ?? 0) - homes.length))); dirty = true; },
    showTv(v) { tv.visible = v; u.uTv.value = v ? 1 : 0; dirty = true; }, // off for the still pictures used as page headers
    pointer(x, y) { ptr.set(x, y); },
    lighten() { if (dpr > 1) dpr = Math.max(1, dpr - 0.4); else blade.instanceCount = Math.max(12000, Math.floor(blade.instanceCount * 0.6)); resize(); },
    frame(now) {
      const dt = Math.min(0.05, last ? (now - last) / 1000 : 0.016); last = now; if (opts.still && !dirty) return;
      if (!opts.still) { clock += dt; eased.lerp(ptr, 1 - Math.exp(-dt * 1.6)); } u.uTime.value = clock + 20;
      if (tex[want[0]]) su.uOn.value = opts.still ? 1 : Math.min(1, su.uOn.value + dt / 1.4);
      const c = clock % 11; head.rotation.y = opts.still ? 0 : 0.9 * (smooth(2, 2.25, c) - smooth(4.2, 4.45, c)) - 0.7 * (smooth(6.5, 6.7, c) - smooth(8.3, 8.5, c)); bird.position.y = 2.2 + 0.006 * Math.sin(clock * 2.4); tail.rotation.z = -0.35 + 0.18 * (smooth(5, 5.1, c) - smooth(5.15, 5.35, c));
      place(); renderer.render(scene, cam); dirty = false;
    },
    dispose() { dead = true; scene.traverse((o) => { const m = o as Mesh; m.geometry?.dispose?.(); (m.material as ShaderMaterial | undefined)?.dispose?.(); }); tex.forEach((t) => t?.dispose()); renderer.dispose(); },
  };
}
