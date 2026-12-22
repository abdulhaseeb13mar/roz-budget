import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {E, clamp01, lerp, spr, tw} from '../../lib/anim';
import {LOGO_PARTS, LogoTile} from '../../lib/stage';
import {fit, measure} from '../../lib/type';
import {C, F} from '../../theme';

export type Cta = 'soon' | 'live';
export const CTA: Record<Cta, string> = {soon: 'Coming soon to Google Play', live: 'Free on Google Play'};

export type EndLine = {words: [string, number][]; /** Share of the full width. */ fill?: number};

/** The end card every film closes on. `name` and the words in `lines` carry the frames they are spoken at. */
export const EndCard: React.FC<{cta: Cta; enter: number; name: number; lines: EndLine[]; ctaAt: number; top?: number}> = ({cta, enter, name, lines, ctaAt, top = 560}) => {
  const f = useCurrentFrame();
  const tile = spr(f, enter + 2, 'pop');
  const n = tw(f, name, name + 14, 0, 1, E.out);
  const pill = spr(f, ctaAt, 'pop');
  const url = tw(f, ctaAt + 8, ctaAt + 22, 0, 1, E.out);
  let y = top;
  const rows = lines.map((l) => {
    const text = l.words.map(([w]) => w).join(' ');
    const size = fit(text, 930 * (l.fill ?? 1), 900, -0.055);
    const row = {...l, size, y};
    y += size * 1.02;
    return row;
  });
  // The full stop gathers itself into one last drop.
  const last = rows[rows.length - 1];
  const swell = tw(f, ctaAt + 14, ctaAt + 44, 0, 1, E.inOut);
  const go = Math.max(0, f - ctaAt - 44) / 60;
  const dotR = last.size * 0.112;
  const right = 72 + 930 * (last.fill ?? 1);
  return (
    <AbsoluteFill style={{background: C.lime, overflow: 'hidden'}}>
      <div style={{position: 'absolute', left: 72, top: top - 242, display: 'flex', alignItems: 'center', gap: 34}}>
        <div style={{transform: `scale(${tile}) rotate(${(1 - tile) * -14}deg)`}}>
          <LogoTile size={168} parts={LOGO_PARTS} notes={tw(f, enter + 6, enter + 24, 0, 1, E.out)} back={tw(f, enter + 10, enter + 30, 0, 1, E.out)} coin={spr(f, enter + 18, 'wobble')} />
        </div>
        <div style={{fontFamily: F.display, fontWeight: 800, fontSize: 82, letterSpacing: '-0.045em', color: C.onLime, transform: `translateX(${(1 - n) * -40}px)`, opacity: n}}>Roz Budget</div>
      </div>
      {rows.map((r, i) => (
        <div key={i} style={{position: 'absolute', top: r.y, left: 72, display: 'flex', gap: `${measure(' ', 900, -0.055) / 100 - 0.055}em`, fontFamily: F.display, fontWeight: 900, fontSize: r.size, letterSpacing: '-0.055em', lineHeight: 1, color: C.onLime, whiteSpace: 'nowrap'}}>
          {r.words.map(([w, at]) => {
            const p = tw(f, at, at + 14, 0, 1, E.out);
            return (
              <span key={w} style={{display: 'inline-block', overflow: 'clip', padding: '0.05em 0.06em 0.22em', margin: '-0.05em -0.06em -0.22em'}}>
                <span style={{display: 'inline-block', transform: `translateY(${(1 - p) * 125}%) rotate(${(1 - p) * 6}deg)`, transformOrigin: '0 100%', opacity: p > 0 ? 1 : 0}}>{w}</span>
              </span>
            );
          })}
        </div>
      ))}
      <div style={{position: 'absolute', left: 72, top: y + 54, transform: `scale(${lerp(0.7, 1, pill)})`, transformOrigin: '0 50%', opacity: clamp01(pill * 3)}}>
        <div style={{display: 'inline-block', background: C.onLime, color: C.lime, fontFamily: F.display, fontWeight: 700, fontSize: cta === 'soon' ? 42 : 52, letterSpacing: '-0.03em', borderRadius: 999, padding: cta === 'soon' ? '34px 50px 38px' : '34px 58px 40px', whiteSpace: 'nowrap'}}>{CTA[cta]}</div>
      </div>
      <div style={{position: 'absolute', left: 78, top: y + 212, fontFamily: F.mono, fontWeight: 600, fontSize: 44, letterSpacing: '-0.03em', color: C.onLime, opacity: url, transform: `translateY(${(1 - url) * 24}px)`}}>rozbudget.download</div>
      {swell > 0 ? (
        <div style={{position: 'absolute', left: right - dotR * 2 - last.size * 0.012, top: last.y + last.size * 0.665, width: dotR * 2, height: dotR * 2 * (1 + swell * 0.22 + Math.min(0.5, go * 1.4)), borderRadius: '50% 50% 50% 50% / 62% 62% 40% 40%', background: C.onLime, transform: `translateY(${2100 * go * go}px)`}} />
      ) : null}
    </AbsoluteFill>
  );
};
