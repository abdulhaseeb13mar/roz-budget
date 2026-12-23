import React from 'react';
import {useCurrentFrame} from 'remotion';
import {C, F} from '../theme';
import {E, clamp01, spr, tw} from './anim';

let probe: CanvasRenderingContext2D | null = null;
const widths = new Map<string, number>();

/** Width of `text` at 100 px, in px. */
export const measure = (text: string, weight = 800, tracking = -0.04, family: string = F.display) => {
  const key = `${text}|${weight}|${tracking}|${family}`;
  const hit = widths.get(key);
  if (hit !== undefined) return hit;
  probe ??= document.createElement('canvas').getContext('2d')!;
  probe.font = `${weight} 100px "${family}"`;
  probe.letterSpacing = `${tracking * 100}px`;
  const w = probe.measureText(text).width - tracking * 100;
  widths.set(key, w);
  return w;
};

/** The font size at which `text` is exactly `width` px wide. */
export const fit = (text: string, width: number, weight = 800, tracking = -0.04, family?: string) => (width / measure(text, weight, tracking, family)) * 100;

export type WordCue = {text: string; at: number; color?: string; size?: number; weight?: number; dy?: number};

/** Words that rise out of a mask as they are spoken, on one line, and leave together. */
export const Rise: React.FC<{
  words: WordCue[];
  size: number;
  out?: number;
  color?: string;
  weight?: number;
  tracking?: number;
  gap?: number;
  align?: 'center' | 'left' | 'right';
  lineHeight?: number;
  dur?: number;
  style?: React.CSSProperties;
}> = ({words, size, out = Infinity, color = C.text, weight = 700, tracking = -0.035, gap = 0.26, align = 'center', lineHeight = 1.16, dur = 16, style}) => {
  const f = useCurrentFrame();
  return (
    <div
      style={{
        display: 'flex',
        justifyContent: align === 'center' ? 'center' : align === 'left' ? 'flex-start' : 'flex-end',
        alignItems: 'baseline',
        gap: `${gap}em`,
        fontFamily: F.display,
        fontSize: size,
        letterSpacing: `${tracking}em`,
        whiteSpace: 'nowrap',
        lineHeight,
        ...style,
      }}
    >
      {words.map((w, i) => {
        const p = tw(f, w.at, w.at + dur, 0, 1, E.out);
        const q = tw(f, out + i, out + i + 9, 0, 1, E.in);
        return (
          <span key={i} style={{display: 'inline-block', overflow: 'clip', overflowClipMargin: '0.02em', padding: '0.06em 0.05em 0.14em', margin: '-0.06em -0.05em -0.14em', fontSize: w.size}}>
            <span
              style={{
                display: 'inline-block',
                color: w.color ?? color,
                fontWeight: w.weight ?? weight,
                transform: `translateY(${(1 - p) * 118 - q * 118}%) rotate(${(1 - p) * 7 - q * 4}deg)`,
                transformOrigin: '0 100%',
                opacity: p <= 0 || q >= 1 ? 0 : 1,
              }}
            >
              {w.text}
            </span>
          </span>
        );
      })}
    </div>
  );
};

/** One huge word that hits the frame on its beat: overshoots, settles, and drifts so it never sits still. */
export const Slam: React.FC<{
  text: string;
  at: number;
  out: number;
  width?: number;
  size?: number;
  color?: string;
  weight?: number;
  tracking?: number;
  from?: number;
  exit?: 'cut' | 'up' | 'shrink';
  style?: React.CSSProperties;
}> = ({text, at, out, width = 900, size, color = C.onLime, weight = 900, tracking = -0.055, from = 1.5, exit = 'cut', style}) => {
  const f = useCurrentFrame();
  if (f < at || f >= out + (exit === 'cut' ? 0 : 10)) return null;
  const s = spr(f, at, 'snap');
  const drift = 1 + (f - at) * 0.0007;
  const q = exit === 'cut' ? 0 : tw(f, out, out + 10, 0, 1, E.in);
  const fs = size ?? fit(text, width, weight, tracking);
  return (
    <div
      style={{
        position: 'absolute',
        inset: 0,
        display: 'grid',
        placeItems: 'center',
        fontFamily: F.display,
        fontWeight: weight,
        fontSize: fs,
        letterSpacing: `${tracking}em`,
        color,
        whiteSpace: 'nowrap',
        lineHeight: 1,
        transform: `translateY(${exit === 'up' ? -q * 1100 : 0}px) scale(${(from + (1 - from) * s) * drift * (exit === 'shrink' ? 1 - q : 1)})`,
        opacity: clamp01(s * 3) * (exit === 'shrink' ? 1 - q : 1),
        filter: s < 0.6 ? `blur(${(0.6 - s) * 14}px)` : undefined,
        ...style,
      }}
    >
      <span style={{marginRight: `${tracking}em`}}>{text}</span>
    </div>
  );
};

/** A line struck through from left to right. */
export const Strike: React.FC<{at: number; color?: string; thickness?: number; children: React.ReactNode; dur?: number}> = ({at, color = C.error, thickness = 0.12, children, dur = 10}) => {
  const f = useCurrentFrame();
  const p = tw(f, at, at + dur, 0, 1, E.inOut);
  return (
    <span style={{position: 'relative', display: 'inline-block'}}>
      {children}
      <span style={{position: 'absolute', left: '-4%', width: '108%', top: '50%', height: `${thickness}em`, marginTop: `${-thickness / 2}em`, borderRadius: '1em', background: color, transform: `scaleX(${p}) rotate(-3deg)`, transformOrigin: '0 50%', opacity: p > 0 ? 1 : 0}} />
    </span>
  );
};

/** Digits that roll like an odometer to `value`. */
export const Rolling: React.FC<{value: number; decimals?: number; prefix?: string; /** Commas between thousands. */ group?: boolean}> = ({value, decimals = 2, prefix = '$', group = false}) => {
  const scaled = Math.round(Math.max(0, value) * 10 ** decimals * 1e6) / 1e6;
  const whole = Math.floor(Math.max(0, value));
  const digits = Math.max(1, String(whole).length) + decimals;
  // A wheel turns with the one to its right only while that one passes from 9 to 0.
  const pos: number[] = [];
  for (let p = 0; p < digits; p++) pos.push(p === 0 ? scaled % 10 : (Math.floor(scaled / 10 ** p + 1e-9) % 10) + clamp01(pos[p - 1] - 9));
  const cell = (place: number) => {
    return (
      <span key={place} style={{display: 'inline-block', height: '1em', overflow: 'clip', overflowClipMargin: '0.08em', lineHeight: 1, verticalAlign: 'baseline'}}>
        <span style={{display: 'block', transform: `translateY(${-pos[place]}em)`}}>
          {Array.from({length: 11}, (_, d) => (
            <span key={d} style={{display: 'block', height: '1em', textAlign: 'center'}}>
              {d % 10}
            </span>
          ))}
        </span>
      </span>
    );
  };
  const out: React.ReactNode[] = [];
  for (let p = digits - 1; p >= 0; p--) {
    out.push(cell(p));
    if (p === decimals && decimals > 0) out.push(<span key="dot">.</span>);
    if (group && p > decimals && (p - decimals) % 3 === 0) out.push(<span key={`comma${p}`}>,</span>);
  }
  return (
    <span style={{display: 'inline-flex', alignItems: 'baseline', lineHeight: 1}}>
      <span>{prefix}</span>
      {out}
    </span>
  );
};
