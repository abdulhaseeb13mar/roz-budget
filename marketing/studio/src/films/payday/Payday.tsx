import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import {PaceScreen} from '../../app/PaceScreen';
import {Coaster} from '../../gl/Coaster';
import {Flood, splashBlobs, surge} from '../../gl/Flood';
import {Phone3D} from '../../gl/Phone3D';
import {E, clamp01, lerp, rnd, shake, spr, tw} from '../../lib/anim';
import {Grain} from '../../lib/stage';
import {Rise, Rolling} from '../../lib/type';
import {C, F, H, W, loadFonts} from '../../theme';
import {EndCard, type Cta} from '../shared/EndCard';
import {feel, type Key} from '../shared/Toon';
import {RIDE, ahead, behind, speed} from './ride';
import {COSTS, S, START, T, left} from './timeline';
import {Note, Wallet} from './Wallet';

loadFonts();

const at = (id: string, word?: string, nth = 0) => S.at(id, word, nth);
const ninth = at('ninth', 'ninth');

/** Two cameras: one looks back at the wallet, the other over its shoulder. Every cut has a reason to be there. */
const CUTS: [number, 'face' | 'track'][] = [
  [0, 'face'],
  [at('wallet', 'all') - 4, 'track'],
  [T.rent + 9, 'face'],
  [T.food - 42, 'track'],
  [T.food + 9, 'face'],
  [T.bday - 40, 'track'],
  [T.loopEnd + 66, 'face'],
  [ninth - 8, 'track'],
];
const shot = (f: number) => [...CUTS].reverse().find(([t]) => f >= t)!;

/** The performance. */
const ACT: Key[] = [
  [-9, {smile: 1, open: 0.55, brow: 0.5, low: 0.3, lx: -150, ly: 132, rx: 150, ry: 132, lr: 40, rr: -40}],
  [at('wallet') + 4, {x: 0.1, y: -0.9, open: 0.35, low: 0}, 8],
  [at('wallet', 'wallet') + 2, {x: 0, y: 0, pupil: 0.72, smile: 0.4, open: 0.1, tilt: 0.7, brow: 0.8}, 6],
  [at('wallet', 'inside') + 4, {x: 0.85, y: 0.35}, 7],
  [at('wallet', 'ride') + 2, {x: 0, y: 0.2, smile: -0.3, open: 0.12, wide: 0.8, tilt: 1}, 8],
  // The drop.
  [T.drop + 2, {lx: -232, ly: -170, rx: 232, ry: -170, lr: 8, rr: -8, smile: -0.62, open: 1, wide: 0.9, pupil: 0.45, tilt: 1, brow: 1.1, x: 0, y: 0, lid: 0, low: 0}, 10],
  [T.rent + 26, {x: -0.5, y: -0.9}, 6],
  [T.food + 9, {x: 0.6, y: -0.7, smile: -0.5, tears: 0.7, pupil: 0.55, open: 0.9}, 5],
  [T.food + 30, {x: -0.6, y: -0.8}, 5],
  // The end of the line, and of the money.
  [T.loopEnd + 60, {lid: 0.35, low: 0.2, tears: 0, tilt: 0.4, brow: 0.2, smile: -0.35, open: 0.35, wide: 0.7, x: -0.9, y: 0.4, lx: -176, ly: 110, rx: 176, ry: 110, lr: 0, rr: 0, grey: 0.55}, 8],
  [T.stop - 8, {x: 0.9, y: -0.3}, 12],
  [T.stop + 14, {x: 0, y: 0.1, open: 0, lid: 0.42, smile: -0.5, wide: 0.6, tilt: 0.8}, 10],
  [T.stop + 34, {x: -0.3, y: -1, lid: 0.1, brow: 0.7}, 8],
  [T.stop + 62, {x: 0.7, y: -1}, 20],
  [T.phone + 10, {grey: 0, x: 0.8, y: -0.7, lid: 0, tilt: 0.3, brow: 1, smile: 0.4, open: 0.25, wide: 0.8, pupil: 1.05}, 10],
  [at('next', 'before'), {smile: 1, open: 0.5, low: 0.35, brow: 0.7}, 10],
];

/** How full it still is. */
const cash = (f: number) => {
  const v = left(f) / START;
  return v < 0.03 ? 0 : lerp(0.12, 1, (v - 0.03) / 0.97);
};

/** Money leaving. Seen from the front it whirls away behind the wallet; from behind it comes straight at you. */
const Flying: React.FC<{f: number; from: number; view: 'face' | 'track'}> = ({f, from, view}) => (
  <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
    {COSTS.flatMap((c, k) =>
      Array.from({length: Math.round(7 + Math.min(17, c.amount / 80))}, (_, i) => {
        const seed = k * 40 + i;
        const born = c.at - 5 + rnd(seed) * (c.amount > 500 ? 26 : 12) + (view === 'face' ? 6 : 0);
        const t = f - born;
        if (t < 0 || t > 70 || born < from - 30) return null;
        const spin = t * (7 + rnd(seed + 9) * 13) * (rnd(seed + 3) > 0.5 ? 1 : -1) + rnd(seed + 5) * 360;
        const turn = Math.cos((t * (0.12 + rnd(seed + 7) * 0.16) + rnd(seed) * 6) * 1) || 0.1;
        const a = (rnd(seed + 11) - 0.5) * 2;
        let x: number, y: number, s: number;
        if (view === 'face') {
          s = 1.34 / (1 + t * 0.05);
          x = 540 + a * (120 + t * 19) * (0.4 + s * 0.8) + Math.sin(t / 5 + seed) * 26;
          y = 850 - t * 15 * (0.35 + s * 0.8) * (0.7 + rnd(seed + 17) * 0.7) + Math.sin(t / 7 + seed) * 18 + t * t * 0.06;
        } else {
          s = 0.62 * Math.exp(t * 0.062);
          x = 540 + a * (60 + 34 * (Math.exp(t * 0.075) - 1) * 3);
          y = 1250 - (28 + rnd(seed + 13) * 46) * (Math.exp(t * 0.07) - 1) * 1.7;
        }
        if (s > 4.6 || y < -500 || Math.abs(x - 540) > 1100) return null;
        return (
          <g key={seed} transform={`translate(${x} ${y}) rotate(${spin}) scale(${s * turn} ${s})`} opacity={clamp01(view === 'face' ? (70 - t) / 20 : (4.6 - s) / 0.5)}>
            <Note back={turn < 0} />
          </g>
        );
      }),
    )}
  </svg>
);

/** What moves into an empty wallet. */
const Moth: React.FC<{f: number}> = ({f}) => {
  const t = f - T.stop - 26;
  if (t < 0) return null;
  const flap = Math.abs(Math.sin(t * 0.72));
  const x = 540 + Math.sin(t / 15) * 120 + t * 0.7;
  const y = 940 - Math.min(t, 40) * 6.5 - Math.max(0, t - 40) * 1.7 + Math.sin(t / 6) * 26;
  return (
    <g transform={`translate(${x} ${y}) rotate(${Math.sin(t / 9) * 16})`}>
      {[-1, 1].map((s) => (
        <g key={s} transform={`scale(${s * (0.35 + 0.65 * flap)} 1)`}>
          <path d="M4 0 C30 -52 82 -50 78 -18 C75 2 40 12 4 6 Z" fill="#d8cbb4" stroke="#75654c" strokeWidth={4} />
          <path d="M4 4 C28 10 54 22 46 40 C38 52 14 32 4 12 Z" fill="#bcab8d" stroke="#75654c" strokeWidth={4} />
          <circle cx={50} cy={-22} r={8} fill="#75654c" />
        </g>
      ))}
      <ellipse rx={7} ry={20} cy={4} fill="#5d4f3a" />
      <path d="M-2 -14 Q-10 -30 -18 -32 M2 -14 Q10 -30 18 -32" stroke="#5d4f3a" strokeWidth={3.500} fill="none" strokeLinecap="round" />
    </g>
  );
};

const Seat: React.FC = () => (
  <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
    <path d="M250 1960 L262 1010 Q270 880 400 872 L680 872 Q810 880 818 1010 L830 1960 Z" fill="#12161c" stroke="#05070a" strokeWidth={8} />
    <path d="M292 1900 L302 1030 Q308 918 410 912 L670 912 Q772 918 778 1030 L788 1900" fill="none" stroke={C.lime} strokeWidth={8} strokeOpacity={0.9} />
  </svg>
);
const LapBar: React.FC = () => (
  <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
    <path d="M-40 1960 L-40 1470 Q540 1378 1120 1470 L1120 1960 Z" fill="#0d1116" />
    <path d="M-40 1470 Q540 1378 1120 1470" fill="none" stroke={C.lime} strokeWidth={9} />
    <rect x={150} y={1286} width={780} height={52} rx={26} fill="#2a323c" stroke="#05070a" strokeWidth={6} />
    <rect x={250} y={1280} width={580} height={64} rx={32} fill="#161b22" stroke="#05070a" strokeWidth={6} />
    <rect x={280} y={1291} width={520} height={12} rx={6} fill="rgba(255,255,255,.16)" />
    <text x={540} y={1532} textAnchor="middle" fontFamily={F.display} fontWeight={800} fontSize={58} letterSpacing="-0.03em" fill={C.lime}>
      PAYDAY EXPRESS
    </text>
  </svg>
);
const SeatBack: React.FC = () => (
  <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
    <path d="M288 1960 L306 1500 Q312 1404 404 1400 L676 1400 Q768 1404 774 1500 L792 1960 Z" fill="#12161c" stroke="#05070a" strokeWidth={8} />
    <path d="M324 1960 L340 1512 Q346 1438 412 1434 L668 1434 Q734 1438 740 1512 L756 1960" fill="none" stroke={C.lime} strokeWidth={7} />
    <text x={540} y={1556} textAnchor="middle" fontFamily={F.display} fontWeight={900} fontSize={88} letterSpacing="-0.05em" fill={C.lime}>
      01
    </text>
  </svg>
);

const DAYS: [number, number][] = [[0, 1], [T.food, 3], [T.bday, 5], [T.bday2, 6], [COSTS[4].at, 7], [COSTS[5].at, 8], [COSTS[6].at, 9]];
/** The date and what is left. On the ninth the calendar steps forward. */
const Hud: React.FC<{f: number}> = ({f}) => {
  const [since, day] = [...DAYS].reverse().find(([t]) => f >= t)!;
  const flip = since ? spr(f, since, 'snap') : 1;
  const big = spr(f, ninth - 4, 'pop') * (1 - tw(f, ninth + 34, ninth + 46, 0, 1, E.inOut));
  const last = [...COSTS].reverse().find((c) => f >= c.at);
  const hurt = last ? Math.exp(-(f - last.at) / 9) : 0;
  const away = tw(f, T.phone - 6, T.phone + 6, 0, 1, E.in);
  return (
    <div style={{position: 'absolute', left: 0, right: 0, top: 0, height: 480, opacity: 1 - away}}>
      <div style={{position: 'absolute', left: 48, top: 212, width: 206 + 118 * (left(f) >= 1000 ? 4.66 : left(f) < 100 ? 2.6 : 3.4) + 30, height: 210, borderRadius: 52, background: 'rgba(5,7,13,.78)', boxShadow: 'inset 0 0 0 3px rgba(255,255,255,.10)'}} />
      <div style={{position: 'absolute', left: 72, top: 236, width: 150, height: 162, borderRadius: 30, overflow: 'hidden', background: '#F6F4EE', boxShadow: '0 12px 40px rgba(0,0,0,.5)', transform: `translate(${big * 393}px, ${big * 330}px) scale(${1 + big * 1.9})`, zIndex: 2}}>
        <div style={{height: 46, background: '#E5484D', color: '#fff', textAlign: 'center', fontFamily: F.display, fontWeight: 800, fontSize: 29, lineHeight: '46px', letterSpacing: '-0.01em'}}>DEC</div>
        <div style={{textAlign: 'center', fontFamily: F.display, fontWeight: 900, fontSize: 92, lineHeight: '112px', letterSpacing: '-0.05em', color: C.onLime, transform: `rotateX(${(1 - flip) * 90}deg)`}}>{day}</div>
      </div>
      <div style={{position: 'absolute', left: 254, top: 234, fontFamily: F.display, color: '#fff', textShadow: '0 4px 24px rgba(0,0,0,.6)'}}>
        <div style={{fontSize: 34, fontWeight: 700, letterSpacing: '-0.01em', color: 'rgba(255,255,255,.78)'}}>Money left</div>
        <div style={{fontSize: 118, fontWeight: 900, letterSpacing: '-0.055em', lineHeight: '124px', color: `color-mix(in srgb, #ff5a5f ${Math.max(hurt * 100, left(f) < 100 ? 70 : 0)}%, #fff)`, transform: `scale(${1 + hurt * 0.06})`, transformOrigin: '0 50%'}}>
          <Rolling value={left(f)} decimals={0} group />
        </div>
      </div>
    </div>
  );
};

const Welcome: React.FC<{f: number}> = ({f}) => {
  const a = at('welcome');
  const out = tw(f, at('wallet') - 12, at('wallet') - 2, 0, 1, E.in);
  const p = at('welcome', 'payday') - 3;
  const on = f < p ? 0 : f < p + 3 ? 1 : f < p + 6 ? 0.2 : 1;
  if (out >= 1) return null;
  return (
    <div style={{position: 'absolute', left: 0, right: 0, top: 436, textAlign: 'center', fontFamily: F.display, opacity: 1 - out, transform: `translateY(${-out * 60}px)`}}>
      <div style={{fontSize: 58, fontWeight: 700, letterSpacing: '-0.03em', color: '#fff', opacity: tw(f, a - 4, a + 6, 0, 1), textShadow: '0 4px 24px rgba(0,0,0,.7)'}}>Welcome to</div>
      <div style={{fontSize: 186, fontWeight: 900, letterSpacing: '-0.06em', lineHeight: '196px', color: C.lime, opacity: 0.12 + 0.88 * on, textShadow: `0 0 ${50 * on}px rgba(185,243,74,.75), 0 0 ${130 * on}px rgba(185,243,74,.45)`}}>payday!</div>
    </div>
  );
};

/** The safety notice, read out word by word. */
const Notice: React.FC<{f: number}> = ({f}) => {
  const a = at('wallet') - 6;
  const s = spr(f, a, 'pop');
  const out = tw(f, T.drop - 16, T.drop - 4, 0, 1, E.in);
  if (f < a || out >= 1) return null;
  const words = S.said('wallet');
  const rows = [words.slice(0, 4), words.slice(4, 7), words.slice(7)];
  return (
    <div style={{position: 'absolute', left: 90, right: 90, top: 448, borderRadius: 34, padding: 16, background: 'repeating-linear-gradient(-45deg, #14110a 0 34px, #FBC02D 34px 68px)', transform: `rotate(-1.4deg) scale(${lerp(0.7, 1, s)}) translateY(${-out * 700}px)`, opacity: clamp01(s * 3), boxShadow: '0 24px 70px rgba(0,0,0,.55)'}}>
      <div style={{background: '#FBC02D', borderRadius: 20, padding: '24px 20px 28px', textAlign: 'center', fontFamily: F.display, fontWeight: 900, fontSize: 57, lineHeight: '68px', letterSpacing: '-0.045em', color: '#14110a', whiteSpace: 'nowrap'}}>
        {rows.map((r, i) => (
          <div key={i}>
            {r.map((w, j) => (
              <span key={j} style={{opacity: f >= w.from - 3 ? 1 : 0.22}}>
                {w.w.replace(/\.$/, '')}
                {j < r.length - 1 ? ' ' : ''}
              </span>
            ))}
          </div>
        ))}
      </div>
    </div>
  );
};

/** "Payday": the first nine days of the month as a roller coaster, seen from the front row. */
export const Payday: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  const [cut, view] = shot(f);
  const v = clamp01(speed(f) / 0.6);
  const m = feel(f, ACT);
  const [kx, ky] = COSTS.reduce<[number, number]>(
    (a, c) => {
      const [x, y] = shake(f, c.at, c.amount > 400 ? 26 : 13, 16);
      return [a[0] + x, a[1] + y];
    },
    [0, 0],
  );
  const bob = Math.sin(f * 0.83) * 9 * v + Math.sin(f * 1.47) * 5 * v;
  const climb = f < T.crest ? Math.abs(Math.sin((f / 15) * Math.PI)) * 5 : 0;
  const sway = (ahead(f + 1).fwd[0] - ahead(f - 1).fwd[0]) * (view === 'face' ? -900 : 900) * v;
  const phone = spr(f, T.phone, 'soft');
  const flood = f - T.flood;
  const punch = f - cut < 10 && cut > 0 ? 1 + 0.05 * (1 - (f - cut) / 10) : 1;
  if (f >= T.endIn) {
    return (
      <AbsoluteFill>
        <EndCard
          cta={cta}
          enter={T.endIn}
          name={at('end') - 3}
          lines={[
            {words: [['See', at('end', 'See') - 3], ['it', at('end', 'it') - 3]], fill: 0.8},
            {words: [['coming.', at('end', 'coming') - 3]]},
          ]}
          ctaAt={T.cta}
        />
        <Grain />
        <Audio src={staticFile('audio/payday/mix.flac')} />
      </AbsoluteFill>
    );
  }
  return (
    <AbsoluteFill style={{background: '#04050b', overflow: 'hidden'}}>
      <div style={{position: 'absolute', inset: 0, transform: `translate(${kx}px, ${ky}px) scale(${punch * 1.015})`}}>
        <Coaster ride={RIDE} f={f} camera={view === 'face' ? behind : ahead} rush={v} dim={lerp(1, 0.2, phone)} samples={v > 0.35 ? 12 : 6} width={W} height={H} />
        <div style={{position: 'absolute', inset: 0, transform: `translateY(${phone * 760}px)`}}>
          {view === 'face' ? (
            <>
              <Seat />
              <Flying f={f} from={cut} view={view} />
              <div style={{position: 'absolute', left: 90 + sway, top: 712 + bob + climb, transform: `rotate(${sway * 0.02 + Math.sin(f * 1.1) * v}deg)`}}>
                <Wallet m={{...m, size: 1.42}} f={f} cash={cash(f)} wind={v} view="front" glow={0.7} />
              </div>
              <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
                <Moth f={f} />
              </svg>
              <LapBar />
            </>
          ) : (
            <>
              <div style={{position: 'absolute', left: 90 + sway, top: 938 + bob + climb, transform: `rotate(${sway * 0.02 + Math.sin(f * 1.1) * v}deg)`}}>
                <Wallet m={{...m, size: 1.02}} f={f} cash={cash(f)} wind={v} view="back" />
              </div>
              <SeatBack />
              <Flying f={f} from={cut} view={view} />
            </>
          )}
        </div>
      </div>
      <Welcome f={f} />
      <Notice f={f} />
      <Hud f={f} />
      {phone > 0 ? (
        <>
          <div style={{position: 'absolute', left: 0, right: 0, top: 232}}>
            <Rise size={92} weight={900} words={['See', 'where'].map((w) => ({text: w, at: at('next', w) - 3}))} lineHeight={1.1} />
            <Rise size={92} weight={900} words={['your', 'month', 'ends'].map((w) => ({text: w, at: at('next', w) - 3, color: C.lime}))} lineHeight={1.1} />
            <Rise size={60} weight={700} words={['before', 'you', 'get', 'there.'].map((w) => ({text: w, at: at('next', w) - 3}))} lineHeight={1.5} />
          </div>
          <div style={{position: 'absolute', left: 418, top: 900 + (1 - spr(f, T.phone + 16, 'pop')) * 900, transform: 'rotate(7deg)'}}>
            <Wallet m={{...m, size: 0.8, lx: -90, ly: 118}} f={f} cash={0} view="front" glow={0.8} />
          </div>
          <Phone3D width={W} height={H} x={430} y={1330 + (1 - phone) * 1500} scale={1.62} yaw={lerp(-0.7, 0.13, phone) + Math.sin(f / 70) * 0.02} pitch={0.05} roll={-0.035} sheen={f * 0.002} glow={0.35} style={{position: 'absolute', inset: 0}}>
            <PaceScreen scroll={tw(f, at('next', 'before') - 12, at('next', 'before') + 22, 0, 176, E.inOut)} grow={tw(f, at('next', 'before') - 4, at('next', 'before') + 50, 0, 1, E.inOut)} mark={tw(f, at('next', 'ends') - 6, at('next', 'ends') + 8, 0, 1)} />
          </Phone3D>
        </>
      ) : null}
      {flood >= 0 ? <Flood width={W} height={H} x={430} y={1080} {...surge(flood, 2300, 13)} blobs={splashBlobs(430, 1080, flood + 1, 1.1)} style={{position: 'absolute', inset: 0}} /> : null}
      <Grain />
      <Audio src={staticFile('audio/payday/mix.flac')} />
    </AbsoluteFill>
  );
};
