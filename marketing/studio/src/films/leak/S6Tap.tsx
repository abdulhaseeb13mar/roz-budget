import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {AddExpense, CATEGORIES, Home, Pages, SLICES, type KeyName, type Row} from '../../app/ui';
import {Phone3D, type PhoneShot} from '../../gl/Phone3D';
import {E, clamp01, lerp, money, spr, tapAt, tw} from '../../lib/anim';
import {fit} from '../../lib/type';
import {C, F, H, W} from '../../theme';
import {DEMO, T} from './timeline';

export const TODAY: Row[] = [
  {cat: CATEGORIES.lunch, note: 'Food & Drinks · 1:05 pm', amount: 12.5},
  {cat: CATEGORIES.coffee, note: 'Food & Drinks · 8:35 am', amount: 4.8},
  {cat: CATEGORIES.fuel, note: 'full tank · 8:11 am', amount: 63.4},
];

/** The home screen's total, from the middle of the phone, in dp. */
const TOTAL_AT = {x: -86.5, y: -284.2};
/** Ends with that total exactly where the donut's total will be, at the same size. */
const MATCH = {x: 540 - TOTAL_AT.x * 2.4, y: 1010 - TOTAL_AT.y * 2.4, scale: 2.4, yaw: 0, pitch: 0, roll: 0};

type Shot = Required<Pick<PhoneShot, 'x' | 'y' | 'scale' | 'yaw' | 'pitch' | 'roll'>>;
const mixShot = (a: Shot, b: Shot, t: number): Shot => ({
  x: lerp(a.x, b.x, t),
  y: lerp(a.y, b.y, t),
  scale: lerp(a.scale, b.scale, t),
  yaw: lerp(a.yaw, b.yaw, t),
  pitch: lerp(a.pitch, b.pitch, t),
  roll: lerp(a.roll, b.roll, t),
});

/** "Open. Type. Tap. Saved." One expense, start to finish, in the time it takes to say it. */
export const S6Tap: React.FC = () => {
  const f = useCurrentFrame();
  const d = DEMO;
  const typed = d.keys.filter(([, at]) => f >= at).map(([k]) => k).join('');
  const press: Partial<Record<KeyName, number>> = {};
  for (const [k, at] of d.keys) press[k] = Math.max(press[k] ?? 0, tapAt(f, at));
  press.save = tapAt(f, d.saved - 1);
  const chosen = f >= d.tap + 1;
  const home = f >= d.saved + 9;
  const swap = tw(f, d.saved + 9, d.saved + 21, 0, 1, E.out);

  const shots: [number, Shot][] = [
    [d.open - 8, {x: 540, y: 2700, scale: 1.5, yaw: 0.9, pitch: -0.5, roll: 0.2}],
    [d.open + 14, {x: 560, y: 1330, scale: 1.72, yaw: -0.3, pitch: 0.2, roll: 0.045}],
    [d.type + 12, {x: 530, y: 1290, scale: 1.52, yaw: 0.26, pitch: 0.27, roll: -0.04}],
    [d.tap + 9, {x: 585, y: 1500, scale: 1.92, yaw: -0.27, pitch: 0.1, roll: 0.03}],
    [d.saved + 14, {x: 540, y: 1370, scale: 1.7, yaw: 0.0, pitch: 0.08, roll: 0}],
  ];
  let shot = shots[0][1];
  for (let i = 1; i < shots.length; i++) {
    const [at, s] = shots[i];
    const lead = i === 1 ? 22 : 20;
    shot = mixShot(shot, s, tw(f, at - lead, at, 0, 1, i === 1 ? E.out : E.inOut));
  }
  const drift = (f - d.open) * 0.0009 * (1 - tw(f, T.seeIn - 18, T.seeIn, 0, 1, E.inOut));

  // Leaving: the camera goes through the glass.
  const go = tw(f, T.seeIn - 18, T.seeIn, 0, 1, E.inOut);
  shot = mixShot(shot, MATCH, go);

  const words: [string, number, number][] = [
    ['Open.', d.open - 3, d.type - 4],
    ['Type.', d.type - 3, d.tap - 4],
    ['Tap.', d.tap - 3, d.saved - 4],
    ['Saved.', d.saved - 3, 1e6],
  ];
  const ring = f - d.saved;
  const dark = tw(f, T.seeIn - 5, T.seeIn, 0, 1, E.linear);

  return (
    <AbsoluteFill style={{background: f < T.tapIn + 6 ? undefined : C.lime, overflow: 'hidden'}}>
      <AbsoluteFill style={{background: C.bg2, opacity: tw(f, T.seeIn - 9, T.seeIn - 1, 0, 1, E.linear)}} />
      {words.map(([w, at, out]) => {
        if (f < at || f > out + 8) return null;
        const p = spr(f, at, 'snap');
        const q = tw(f, out, out + 7, 0, 1, E.in);
        return (
          <div key={w} style={{position: 'absolute', top: 236, left: 0, right: 0, textAlign: 'center', fontFamily: F.display, fontWeight: 900, fontSize: Math.min(300, fit(w, 900, 900, -0.055)), letterSpacing: '-0.055em', lineHeight: 1, color: C.onLime, transform: `translateY(${(1 - p) * 170 - q * 210}px) scale(${lerp(0.8, 1, p)})`, opacity: clamp01(p * 3) * (1 - q) * (1 - clamp01(go * 2.4))}}>
            {w}
          </div>
        );
      })}
      {ring >= 0 && ring < 26 ? (
        <div style={{position: 'absolute', left: 540, top: 1500, width: 0, height: 0}}>
          {[0, 1].map((i) => {
            const t = clamp01((ring - i * 4) / 22);
            const r = 120 + E.out(t) * 1150;
            return <div key={i} style={{position: 'absolute', left: -r, top: -r, width: 2 * r, height: 2 * r, borderRadius: '50%', border: `${lerp(56, 2, E.out(t))}px solid rgba(11,15,12,${(1 - t) * 0.5})`, boxSizing: 'border-box'}} />;
          })}
        </div>
      ) : null}
      {/* A soft contact shadow keeps the phone off the page. */}
      <div style={{position: 'absolute', left: shot.x - 330 * (shot.scale / 1.7), top: shot.y - 690 * (shot.scale / 1.7), width: 700 * (shot.scale / 1.7), height: 1500 * (shot.scale / 1.7), borderRadius: 120, background: 'rgba(30,50,0,.42)', filter: 'blur(70px)', transform: `rotate(${shot.roll}rad)`, opacity: 1 - go}} />
      <Phone3D width={W} height={H} {...shot} dim={1 - dark} yaw={shot.yaw + drift} sheen={0.2 + f * 0.002} style={{position: 'absolute', inset: 0}}>
        <Pages>
          {!home || swap < 1 ? (
            <AddExpense
              amount={typed === '' ? '0' : typed}
              category={chosen ? CATEGORIES.lunch : null}
              categoryPop={spr(f, d.tap + 1, 'pop')}
              press={press}
              chipPress={tapAt(f, d.tap)}
            />
          ) : null}
          {home ? (
            <div style={{position: 'absolute', inset: 0, transform: `translateX(${(1 - swap) * 420}px)`}}>
              <Home
                total={lerp(3814.2, 3826.7, E.out(clamp01((f - d.saved - 14) / 18)))}
                slices={SLICES}
                rows={TODAY}
                todayTotal={lerp(68.2, 80.7, E.out(clamp01((f - d.saved - 14) / 18)))}
                firstRow={spr(f, d.saved + 13, 'snap')}
                highlight={1 - tw(f, d.saved + 24, d.saved + 60, 0, 1, E.outSoft)}
              />
            </div>
          ) : null}
        </Pages>
      </Phone3D>
      {/* The total stays lit while the phone goes dark around it: it is the first thing in the next shot. */}
      {dark > 0 ? (
        <div style={{position: 'absolute', left: shot.x + TOTAL_AT.x * shot.scale, top: shot.y + TOTAL_AT.y * shot.scale, transform: 'translate(-50%, -50%)', opacity: clamp01(dark * 5), fontFamily: F.app, fontSize: 40 * shot.scale, lineHeight: 1, fontWeight: 700, color: C.text, fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap'}}>$ {money(3826.7)}</div>
      ) : null}
    </AbsoluteFill>
  );
};
