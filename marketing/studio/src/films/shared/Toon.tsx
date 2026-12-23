import React from 'react';
import {clamp01, lerp, smooth} from '../../lib/anim';

/** How a character feels, as numbers an animator would pull on. The whole cast shares them. */
export type Mood = {
  /** Where it looks: −1…1 to the right and down. */
  x: number;
  y: number;
  /** Upper lid (0 open, 1 shut) and lower lid. */
  lid: number;
  low: number;
  pupil: number;
  /** Brows: up, and from angry (−1) to worried (1). */
  brow: number;
  tilt: number;
  /** Mouth: −1 sad … 1 happy, how open, how wide. */
  smile: number;
  open: number;
  wide: number;
  blush: number;
  tears: number;
  /** What it wears on its head: sideways, up, turned. */
  cx: number;
  cy: number;
  cr: number;
  grey: number;
  size: number;
  squash: number;
  /** Hands, from the middle of the body. */
  lx: number;
  ly: number;
  lr: number;
  rx: number;
  ry: number;
  rr: number;
};

export const CALM: Mood = {
  x: 0, y: 0, lid: 0.06, low: 0, pupil: 1, brow: 0.2, tilt: 0.1, smile: 1, open: 0.45, wide: 1, blush: 0, tears: 0, cx: 0, cy: 0, cr: 0, grey: 0, size: 1, squash: 0,
  lx: -186, ly: 60, lr: 0, rx: 186, ry: 60, rr: 0,
};

export type Key = [at: number, mood: Partial<Mood>, over?: number];

/** The mood at frame `f`: every key pulls some numbers to new values over a few frames. */
export const feel = (f: number, keys: Key[], base: Partial<Mood> = {}): Mood => {
  const m = {...CALM, ...base};
  for (const [at, to, over = 9] of keys) {
    if (f <= at) break;
    const k = smooth(0, 1, (f - at) / over);
    for (const [name, v] of Object.entries(to) as [keyof Mood, number][]) m[name] = lerp(m[name], v, k);
  }
  return m;
};

/** `ink` draws brows and outlines, `lid` and `cheek` close the eye from above and below, `hand` runs from light to dark. */
export type Skin = {ink: string; lid: [string, string]; cheek: string; hand: [string, string]; mouth?: string; tongue?: string};

export const Hand: React.FC<{x: number; y: number; r: number; flip?: boolean; skin: Skin; id: string}> = ({x, y, r, flip, skin, id}) => (
  <g transform={`translate(${x} ${y}) rotate(${r}) scale(${flip ? -1 : 1} 1)`}>
    <defs>
      <linearGradient id={`${id}-hand`} x1="0" y1="0" x2="0.6" y2="1">
        <stop offset="0" stopColor={skin.hand[0]} />
        <stop offset="1" stopColor={skin.hand[1]} />
      </linearGradient>
    </defs>
    <ellipse cx={3} cy={30} rx={34} ry={14} fill="rgba(12,4,30,.35)" />
    <path d="M-30 6 C-32 -20 -16 -36 6 -34 C30 -32 38 -12 34 8 C31 28 14 36 -4 34 C-20 32 -29 24 -30 6 Z" fill={`url(#${id}-hand)`} />
    <path d="M-24 -4 C-44 -12 -48 -30 -36 -34 C-26 -37 -18 -24 -10 -16 Z" fill={`url(#${id}-hand)`} />
    <path d="M2 -12 L4 8 M16 -8 L16 10" stroke={skin.ink} strokeOpacity={0.45} strokeWidth={5} strokeLinecap="round" />
    <path d="M-14 -22 C-4 -30 12 -28 20 -18" stroke="rgba(255,255,255,.35)" strokeWidth={5} strokeLinecap="round" fill="none" />
  </g>
);

export const Eye: React.FC<{cx: number; cy?: number; m: Mood; side: 1 | -1; f: number; skin: Skin; id: string}> = ({cx, cy = -22, m, side, f, skin, id}) => {
  const wobble = Math.sin(f / 3.1);
  const r = 19 * m.pupil;
  const px = cx + m.x * 19;
  const py = m.y * 22;
  const key = `${id}-eye${side}`;
  // Past three quarters, a lid falls shut: no sliver of white under the lashes.
  const lid = m.lid + smooth(0.72, 0.88, m.lid) * 0.16;
  return (
    <g transform={`translate(0 ${cy})`}>
      <defs>
        <linearGradient id={`${key}-lid`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor={skin.lid[0]} />
          <stop offset="1" stopColor={skin.lid[1]} />
        </linearGradient>
        <clipPath id={key}>
          <ellipse cx={cx} cy={0} rx={42} ry={48} />
        </clipPath>
      </defs>
      <ellipse cx={cx} cy={0} rx={42} ry={48} fill={lid > 1 ? skin.lid[1] : '#fff'} />
      <g clipPath={`url(#${key})`}>
        <ellipse cx={cx} cy={-40} rx={46} ry={22} fill={skin.ink} fillOpacity={0.16} />
        <circle cx={px} cy={py} r={r} fill={skin.ink} />
        <circle cx={px - r * 0.36} cy={py - r * 0.4} r={r * 0.34} fill="#fff" />
        <circle cx={px + r * 0.36 + wobble * 1.5} cy={py + r * 0.34} r={r * 0.17} fill="#fff" />
        {m.tears > 0 ? <ellipse cx={cx} cy={52 - m.tears * 13 + wobble * 1.4} rx={48} ry={17} fill="rgba(125,211,252,.85)" /> : null}
        <rect x={cx - 70} y={-128} width={140} height={78 + lid * 98} fill={`url(#${key}-lid)`} transform={`rotate(${side * m.tilt * 13} ${cx} -18)`} />
        <rect x={cx - 70} y={50 - m.low * 46} width={140} height={90} fill={skin.cheek} />
      </g>
      {/* A closed eye is a line, not a blank disc. */}
      {m.lid > 0.7 ? <path d={`M${cx - 38} ${12 + m.lid * 6} Q${cx} ${46} ${cx + 38} ${12 + m.lid * 6}`} stroke={skin.ink} strokeWidth={9} strokeLinecap="round" fill="none" opacity={smooth(0.72, 0.94, m.lid)} transform={`rotate(${side * m.tilt * 9} ${cx} 24)`} /> : null}
      <g transform={`translate(${cx} ${-64 - m.brow * 15}) rotate(${side * m.tilt * 20})`}>
        <path d="M-34 5 Q0 -13 34 5" stroke={skin.ink} strokeWidth={14} strokeLinecap="round" fill="none" />
      </g>
    </g>
  );
};

export const Mouth: React.FC<{m: Mood; talk?: number; y?: number; skin: Skin; id: string}> = ({m, talk = 0, y = 60, skin, id}) => {
  const open = clamp01(Math.max(m.open * (talk > 0 ? 0.35 : 1), talk));
  const w = 62 * m.wide * (1 - open * 0.16);
  const corner = y - m.smile * 15;
  // The upper lip bows down for a smile and up for a frown; the lower one follows it as far as the mouth is open.
  const up = corner + m.smile * 34;
  const down = up + open * 92 + Math.max(0, m.smile) * 22;
  const low = corner * 0.25 + down * 0.75;
  const d = `M${-w} ${corner} Q0 ${up} ${w} ${corner} C${w * 0.86} ${down} ${-w * 0.86} ${down} ${-w} ${corner} Z`;
  return (
    <g>
      <clipPath id={`${id}-mouth`}>
        <path d={d} />
      </clipPath>
      <path d={d} fill={skin.mouth ?? '#3a0a2c'} stroke={skin.ink} strokeWidth={9} strokeLinejoin="round" />
      <g clipPath={`url(#${id}-mouth)`}>
        <ellipse cx={4} cy={low + 4} rx={w * 0.6} ry={14 + open * 16} fill={skin.tongue ?? '#ff5f7e'} />
        <path d={`M${-w} ${corner - 40} L${w} ${corner - 40} L${w} ${corner} Q0 ${up + 12 + open * 14} ${-w} ${corner} Z`} fill="#fff" />
      </g>
    </g>
  );
};
