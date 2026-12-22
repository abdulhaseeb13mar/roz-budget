import {Easing, interpolate, spring} from 'remotion';
import {FPS} from '../theme';

/** The film's few easing curves. Entrances decelerate, exits accelerate, moves do both. */
export const E = {
  out: Easing.bezier(0.16, 1, 0.3, 1),
  outSoft: Easing.bezier(0.33, 1, 0.68, 1),
  in: Easing.bezier(0.7, 0, 0.84, 0),
  inSoft: Easing.bezier(0.32, 0, 0.67, 0),
  inOut: Easing.bezier(0.65, 0, 0.35, 1),
  inOutHard: Easing.bezier(0.87, 0, 0.13, 1),
  back: Easing.bezier(0.34, 1.56, 0.64, 1),
  linear: (t: number) => t,
} as const;

type Ease = (t: number) => number;

/** From `a` to `b` while the frame goes from `t0` to `t1`, held at both ends. */
export const tw = (f: number, t0: number, t1: number, a: number, b: number, ease: Ease = E.out) =>
  t1 <= t0
    ? f < t0
      ? a
      : b
    : interpolate(f, [t0, t1], [a, b], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp', easing: ease});

/** 0 → 1 → 0: in over `i` frames from `t0`, out over `o` frames ending at `t1`. */
export const hold = (f: number, t0: number, t1: number, i = 10, o = 8) =>
  Math.min(tw(f, t0, t0 + i, 0, 1, E.outSoft), tw(f, t1 - o, t1, 1, 0, E.inSoft));

type SpringKind = 'snap' | 'pop' | 'soft' | 'wobble' | 'heavy';
const SPRINGS: Record<SpringKind, {damping: number; mass: number; stiffness: number}> = {
  snap: {damping: 22, mass: 0.6, stiffness: 260},
  pop: {damping: 13, mass: 0.6, stiffness: 210},
  soft: {damping: 20, mass: 1, stiffness: 90},
  wobble: {damping: 8, mass: 0.7, stiffness: 170},
  heavy: {damping: 16, mass: 1.6, stiffness: 160},
};

export const spr = (f: number, start: number, kind: SpringKind = 'snap', durationInFrames?: number) =>
  f < start ? 0 : spring({frame: f - start, fps: FPS, config: SPRINGS[kind], durationInFrames});

export const lerp = (a: number, b: number, t: number) => a + (b - a) * t;
export const clamp01 = (t: number) => Math.max(0, Math.min(1, t));
export const smooth = (a: number, b: number, x: number) => {
  const t = clamp01((x - a) / (b - a));
  return t * t * (3 - 2 * t);
};

/** A decaying shake for hits: returns [x, y] in px. Deterministic. */
export const shake = (f: number, at: number, amp = 14, len = 18): [number, number] => {
  if (f < at || f > at + len) return [0, 0];
  const t = (f - at) / len;
  const k = amp * (1 - t) ** 2;
  return [Math.sin((f - at) * 2.4) * k, Math.cos((f - at) * 3.1) * k * 0.8];
};

/** Seeded pseudo-random in [0, 1). */
export const rnd = (seed: number) => {
  const x = Math.sin(seed * 127.1 + 311.7) * 43758.5453123;
  return x - Math.floor(x);
};

export const money = (v: number, decimals = 2) =>
  v.toLocaleString('en-US', {minimumFractionDigits: decimals, maximumFractionDigits: decimals});

/** A finger: down fast, up softly. */
export const tapAt = (f: number, at: number) => (f < at - 3 || f > at + 14 ? 0 : f < at ? (f - at + 3) / 3 : 1 - E.outSoft((f - at) / 14));
