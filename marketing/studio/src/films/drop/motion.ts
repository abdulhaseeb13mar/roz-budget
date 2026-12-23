import {turned, type Mat, type V3} from '../../gl/PhoneScene';
import {E, clamp01, lerp, smooth, tw} from '../../lib/anim';
import {T} from './timeline';

const rad = Math.PI / 180;
export const FLOOR = -4300;
/** How far the middle of the phone is from the edge of the worktop, after each buzz. Past 0 it cannot stay. */
const STOPS = [-640, -470, -300, -140, -16];

const buzzing = (f: number, at: number) => (f >= at && f < at + 20 ? 1 : 0);
const reach = (f: number) => {
  let z = STOPS[0];
  T.buzz.forEach((at, i) => {
    z = lerp(z, STOPS[i + 1], smooth(0, 1, (f - at) / 20));
  });
  return lerp(z, 34, smooth(0, 1, (f - T.mom) / 14));
};
/** Balanced on the edge, it rocks. */
const rock = (f: number) => {
  const t = f - T.buzz[3] - 12;
  return t <= 0 ? 0 : 5.4 * (0.5 - 0.5 * Math.cos((t / 46) * Math.PI * 2)) * Math.exp(-t / 130);
};
/** The frame it loses touch with the edge. Everything after is a slowed-down free fall. */
const FREE = T.tip + 22;
const lean = (f: number) => (f < T.tip ? rock(f) : rock(T.tip) + 1.1 * (Math.cosh((f - T.tip) / 5.6) - 1));

const held = (f: number): {pos: V3; pitch: number} => {
  const pitch = (-90 + lean(f)) * rad;
  const {y, z} = turned(pitch);
  const zc = reach(f);
  return {pos: [0, -zc * y[1] + 13 * z[1], -zc * y[2] + 13 * z[2]], pitch};
};

export const phoneAt = (f: number): {pos: V3; turn: Mat; pitch: number} => {
  if (f <= FREE) {
    const h = held(f);
    const shaking = T.buzz.some((b) => buzzing(f, b)) || buzzing(f, T.mom);
    const j = shaking ? Math.sin(f * 2.9) : 0;
    return {pos: [h.pos[0] + j * 3, h.pos[1], h.pos[2]], turn: turned(h.pitch, j * 0.008), pitch: h.pitch};
  }
  const a = held(FREE);
  const b = held(FREE - 1);
  const t = f - FREE;
  const v = [0, 1, 2].map((i) => a.pos[i] - b.pos[i]);
  const spin = Math.min(a.pitch - b.pitch, 2.1 * rad);
  const pitch = a.pitch + spin * t * (1 - 0.0028 * t);
  return {
    pos: [a.pos[0] + 0.7 * t, a.pos[1] + v[1] * t - 0.42 * t * t, a.pos[2] + (v[2] + 2.4) * t],
    turn: turned(pitch, 0.0042 * t, 0.0034 * t),
    pitch,
  };
};

/** The camera: high above the worktop, down to the edge for the balancing act, then along with the fall. */
export const cameraAt = (f: number): {eye: V3; look: V3; fov: number; tilt: number} => {
  const p = phoneAt(f).pos;
  const low = tw(f, T.buzz[1] - 10, T.buzz[3] + 30, 0, 1, E.inOut);
  const drift = f * 0.22;
  const eyeA: V3 = [lerp(210, 560, low) - drift * 0.4, lerp(1690, 820, low), lerp(1080, 1330, low)];
  const lookA: V3 = [lerp(10, 0, low), lerp(160, 20, low), lerp(-470, -150, low)];
  if (f <= T.tip) return {eye: eyeA, look: lookA, fov: 42, tilt: lerp(-0.05, 0.07, low)};
  const k = E.inOut(clamp01((f - T.tip) / 46));
  const eyeB: V3 = [p[0] + 300, p[1] + 250 - (f - T.tip) * 1.6, p[2] + 1640];
  const lookB: V3 = [p[0], p[1] + 60, p[2]];
  return {
    eye: [0, 1, 2].map((i) => lerp(eyeA[i], eyeB[i], k)) as V3,
    look: [0, 1, 2].map((i) => lerp(lookA[i], lookB[i], k)) as V3,
    fov: lerp(42, 46, k),
    tilt: lerp(0.07, -0.1, k),
  };
};
