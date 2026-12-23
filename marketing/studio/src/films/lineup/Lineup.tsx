import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import {EXPLORE, ExploreScreen, NIGHTS} from '../../app/ExploreScreen';
import {DP_H, DP_W} from '../../app/ui';
import {Flood, splashBlobs, surge} from '../../gl/Flood';
import {Noir, type Lamp} from '../../gl/Noir';
import {E, clamp01, lerp, rnd, shake, tw} from '../../lib/anim';
import {Grain} from '../../lib/stage';
import {Rise} from '../../lib/type';
import {C, F, H, W, loadFonts} from '../../theme';
import {EndCard, type Cta} from '../shared/EndCard';
import {feel, type Key} from '../shared/Toon';
import {Chalk, Coffee, Detective, Grip, Groceries, Parcel, Rent} from './Suspects';
import {S, T} from './timeline';

loadFonts();

const at = (id: string, word?: string, nth = 0) => S.at(id, word, nth);
const X = {rent: -640, food: -196, coffee: 152, parcel: 610};

/** Things the wall and the desk are made of. */
const Defs: React.FC = () => (
  <svg width={0} height={0} style={{position: 'absolute'}}>
    <filter id="chalk" x="-10%" y="-10%" width="120%" height="120%">
      <feTurbulence type="fractalNoise" baseFrequency="0.055" numOctaves={3} seed={4} result="n" />
      <feDisplacementMap in="SourceGraphic" in2="n" scale={13} result="d" />
      <feTurbulence type="fractalNoise" baseFrequency="0.42" numOctaves={2} seed={9} result="g" />
      <feColorMatrix in="g" type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  0 0 0 -3.4 2.55" result="holes" />
      <feComposite in="d" in2="holes" operator="in" />
    </filter>
  </svg>
);

/** Scene one: a floor, a torch, an outline. */
const Floor: React.FC<{f: number}> = ({f}) => {
  const sweep = tw(f, -6, 50, 0, 1, E.inOut);
  const sway = Math.sin(f / 21) * 16;
  const x = lerp(250, 540, sweep) + sway;
  const y = lerp(1370, 1010, sweep) + Math.sin(f / 17 + 1) * 12;
  const out = f >= T.dark ? 0 : f > T.dark - 9 ? (Math.floor(f / 2) % 2 ? 0.25 : 1) : 1;
  return (
    <Noir f={f} pool={[x, y, 455 - 30 * sweep, 470 - 30 * sweep]} torch={1.25 * out} soft={0.07} amb={0.05} haze={0} blind={[0, 0, 100, 0]} rain={0}>
      <div style={{position: 'absolute', inset: 0, background: '#4c4c4c'}} />
      <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
        {Array.from({length: 8}, (_, i) => (
          <g key={i}>
            <rect x={i * 142 - 20} y={0} width={142} height={H} fill={`rgb(${[92, 78, 99, 84, 73, 95, 81, 90][i]},${[92, 78, 99, 84, 73, 95, 81, 90][i]},${[92, 78, 99, 84, 73, 95, 81, 90][i]})`} />
            {Array.from({length: 9}, (_, k) => {
              const gx = i * 142 - 20 + 12 + rnd(i * 20 + k) * 118;
              return <path key={k} d={`M${gx} 0 C${gx + (rnd(i + k * 3) - 0.5) * 50} 600 ${gx + (rnd(i * 3 + k) - 0.5) * 50} 1300 ${gx + (rnd(i * 5 + k) - 0.5) * 20} 1920`} stroke="#000" strokeOpacity={0.10 + rnd(k + i) * 0.1} strokeWidth={2 + rnd(k * 9 + i) * 4} fill="none" />;
            })}
            <path d={`M${i * 142 - 20} 0V${H}`} stroke="#141414" strokeWidth={8} />
            <path d={`M${i * 142 - 15} 0V${H}`} stroke="#a8a8a8" strokeOpacity={0.35} strokeWidth={2} />
            <path d={`M${i * 142 - 20} ${[380, 1290, 760, 1580, 240, 1120, 1660, 560][i]}h142`} stroke="#141414" strokeWidth={6} />
          </g>
        ))}
        <g transform="translate(540 1010) rotate(-11) scale(1.12)">
          <Chalk />
        </g>
        {/* Evidence, number one. */}
        <g transform="translate(834 1318)">
          <ellipse cx={4} cy={76} rx={106} ry={20} fill="rgba(0,0,0,.55)" />
          <path d="M-72 74 L-46 -70 H46 L72 74 Z" fill={C.lime} stroke="#0c0c0c" strokeWidth={5} strokeLinejoin="round" />
          <path d="M46 -70 L72 74 L98 58 L62 -76 Z" fill="#7fae2a" stroke="#0c0c0c" strokeWidth={5} strokeLinejoin="round" />
          <text y={52} textAnchor="middle" fontFamily={F.display} fontWeight={900} fontSize={118} fill="#0c0c0c">
            1
          </text>
        </g>
        <g transform="translate(540 1622) rotate(-5)">
          <rect x={-760} y={-46} width={1520} height={92} fill="#ededed" />
          <text textAnchor="middle" y={21} fontFamily={F.display} fontWeight={800} fontSize={56} letterSpacing="-0.03em" fill="#101010" xmlSpace="preserve">
            {'BUDGET LINE   DO NOT CROSS   BUDGET LINE   DO NOT CROSS'}
          </text>
        </g>
      </svg>
    </Noir>
  );
};

type Shot = {x: number; y: number; z: number};
const WIDE: Shot = {x: 26, y: -792, z: 0.56};
const NEAR = {
  rent: {x: X.rent, y: -862, z: 1.16},
  coffeeFar: {x: X.coffee, y: -420, z: 0.98},
  coffee: {x: X.coffee, y: -122, z: 3.05},
  parcel: {x: X.parcel + 14, y: -262, z: 1.5},
} satisfies Record<string, Shot>;
const mix = (a: Shot, b: Shot, p: number): Shot => ({x: lerp(a.x, b.x, p), y: lerp(a.y, b.y, p), z: a.z * (b.z / a.z) ** p});

const shotAt = (f: number): Shot => {
  if (f < T.rent) return {...WIDE, z: WIDE.z * (1 + (f - T.wall) * 0.00022)};
  let s = mix(WIDE, NEAR.rent, tw(f, T.rent, T.rent + 20, 0, 1, E.inOutHard));
  s = {...s, z: s.z * (1 + Math.max(0, f - T.rent - 20) * 0.0002)};
  // Down from the top floor to something very small, then right into its face.
  s = mix(s, NEAR.coffeeFar, tw(f, T.coffee, T.coffee + 20, 0, 1, E.inOutHard));
  s = mix(s, NEAR.coffee, tw(f, at('coffee', 'Nervous') - 7, at('coffee', 'Nervous') + 5, 0, 1, E.inOutHard));
  s = mix(s, NEAR.parcel, tw(f, T.shopping, T.shopping + 20, 0, 1, E.inOutHard));
  return f > T.caught ? {...s, z: s.z * (1 + Math.min(150, f - T.caught) * 0.0003 + 0.05 * tw(f, T.caught, T.caught + 7, 0, 1, E.out))} : s;
};

const RENT: Key[] = [
  [T.rent + 14, {x: 0, y: 0.1, lid: 0.56, brow: 0.1}],
  // A yawn.
  [at('rent', 'Same') - 4, {open: 0.9, wide: 0.62, smile: -0.5, lid: 0.92, brow: 1.0}, 14],
  [at('rent', 'every') + 2, {open: 0, wide: 0.8, smile: -0.35, lid: 0.55, brow: 0.2, x: 0.3}, 12],
  [at('rent', 'month') + 14, {x: 0.85, y: 0.5}, 10],
];
const CUP: Key[] = [
  [T.coffee + 8, {x: -0.6, y: -0.4, pupil: 0.8}],
  [at('coffee', 'Nervous') - 3, {x: 0, y: 0, pupil: 0.5, lid: 0, brow: 1.1, smile: -0.8, open: 0.18, wide: 0.95, tilt: 1}, 5],
  [at('coffee', 'Nervous') + 16, {x: -0.8}, 4],
  [at('coffee', 'Nervous') + 30, {x: 0.8}, 4],
  [at('coffee', 'But') - 2, {x: 0, y: -0.1, pupil: 0.95, brow: 0.7, smile: 0.7, open: 0.3, wide: 0.7, tilt: 0.7}, 10],
];
const BOX: Key[] = [
  [T.shopping + 14, {x: -0.85}, 4],
  [T.shopping + 34, {x: 0.85}, 4],
  [T.shopping + 54, {x: -0.6}, 4],
  // The lamp finds it.
  [T.caught, {x: 0, y: 0, lid: 0, low: 0, pupil: 0.42, brow: 1.3, tilt: 0.9, cy: 74, cr: 9, smile: -0.4, open: 0.55, wide: 0.6}, 5],
  [T.caught + 14, {cy: 0, cr: -3}, 7],
  [T.caught + 24, {x: 0.9, y: -0.3, smile: 0.35, open: 0, wide: 0.55, brow: 0.8, pupil: 0.7}, 6],
  [T.caught + 46, {x: -0.9}, 5],
  [T.caught + 66, {x: 0.2, y: 0.1, smile: -0.4, wide: 0.7}, 6],
  [T.cell - 20, {x: 0, y: 0.1, pupil: 0.8, lid: 0.1, brow: 1, tilt: 1, smile: -0.7, open: 0.1, wide: 0.8, cy: 0, cr: -4}, 1],
  [T.stamp, {squash: 0, lid: 0.42, y: 0.75, smile: -1, brow: 0.7, pupil: 0.9}, 8],
];

const Pendant: React.FC<{x: number; y: number; on: number}> = ({x, y, on}) => (
  <g transform={`translate(${x} ${y})`}>
    <path d="M0 -60 V-1400" stroke="#1a1a1a" strokeWidth={8} />
    <path d="M-20 -64 H20 L30 -40 H-30 Z" fill="#2a2a2a" />
    <ellipse cx={0} cy={26} rx={44} ry={26} fill={on > 0.05 ? '#fff' : '#333'} />
    <path d="M-30 -42 H30 L104 24 H-104 Z" fill="#1c1c1c" stroke="#0a0a0a" strokeWidth={4} />
  </g>
);

/** The wall with the height marks, and everyone in front of it. */
const Wall: React.FC<{f: number; shot: Shot; on: number[]; held?: boolean}> = ({f, shot, on, held = false}) => {
  const [cx, cy] = [W / 2 - shot.x * shot.z, H / 2 - shot.y * shot.z];
  const parcel = feel(f, BOX, {x: 0.2, lid: 0.35, smile: -0.1, open: 0, wide: 0.6, brow: 0, cy: -16, cr: -5, pupil: 0.9});
  const marks = Array.from({length: 9}, (_, i) => i + 1);
  return (
    <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
      <defs>
        <linearGradient id="floor" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#6a6a6a" />
          <stop offset="0.5" stopColor="#262626" />
          <stop offset="1" stopColor="#0c0c0c" />
        </linearGradient>
        <filter id="cast" x="-40%" y="-20%" width="200%" height="140%">
          <feGaussianBlur in="SourceAlpha" stdDeviation={9} />
          <feColorMatrix type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 .72 0" />
        </filter>
      </defs>
      <g transform={`translate(${cx} ${cy}) scale(${shot.z})`}>
        <rect x={-2600} y={-3000} width={5200} height={3000} fill="#7d7d7d" />
        {marks.map((i) => (
          <g key={i}>
            <rect x={-2600} y={-i * 200 - 3} width={5200} height={i % 2 ? 4 : 9} fill="#1e1e1e" opacity={i % 2 ? 0.55 : 0.9} />
            {i % 2
              ? null
              : [-900, -410, 330, 912].map((x) => (
                  <text key={x} x={x} y={-i * 200 - 16} textAnchor="middle" fontFamily={F.display} fontWeight={800} fontSize={38} letterSpacing="-0.03em" fill="#1a1a1a">
                    ${(i * 250).toLocaleString('en-US')}
                  </text>
                ))}
          </g>
        ))}
        <rect x={-2600} y={0} width={5200} height={1500} fill="url(#floor)" />
        <rect x={-2600} y={-26} width={5200} height={26} fill="#2c2c2c" />
        {[
          <Rent key="r" f={f} m={feel(f, RENT, {x: 0.1, y: 0.2, lid: 0.5, smile: -0.25, open: 0, wide: 0.8, brow: 0})} />,
          <Groceries key="g" f={f} m={feel(f, [[T.wall + 60, {x: 0.6}], [T.wall + 100, {x: -0.6}]], {x: -0.2, smile: 0.4, open: 0, wide: 0.7, lid: 0.12, brow: 0.6})} />,
          <Coffee key="c" f={f} m={feel(f, CUP, {x: 0.4, smile: -0.5, open: 0.1, wide: 0.8, brow: 1, tilt: 0.8, pupil: 0.8})} shiver={0.7 + 0.3 * tw(f, at('coffee', 'Nervous'), at('coffee', 'Nervous') + 8, 0, 1) - 0.65 * tw(f, at('coffee', 'small-time'), at('coffee', 'small-time') + 12, 0, 1)} />,
          <Parcel key="p" f={f} m={parcel} sweat={tw(f, T.caught + 10, T.caught + 24, 0, 1)} held={held} />,
        ].map((who, i) => {
          const x = [X.rent, X.food, X.coffee, X.parcel][i];
          return (
            <g key={i}>
              <g transform={`translate(${x + [74, 60, 24, 66][i]} ${[34, 26, 9, 26][i]})`} filter="url(#cast)">
                {who}
              </g>
              <g transform={`translate(${x} 0)`}>{who}</g>
            </g>
          );
        })}
        {[X.rent, X.food, X.coffee, X.parcel].map((x, i) => (
          <Pendant key={x} x={x} y={LAMP_Y} on={on[i]} />
        ))}
      </g>
    </svg>
  );
};
const LAMP_Y = -1500;
const lampsFor = (on: number[]): Lamp[] => [X.rent, X.food, X.coffee, X.parcel].map((x, i) => [x, LAMP_Y + 26, 3.1, on[i]]);

/** Scene two to five: the line-up. */
const Lineup5: React.FC<{f: number}> = ({f}) => {
  const shot = shotAt(f);
  // Four switches: clack, clack, clack, and one that takes its time.
  const clack = (t: number, i: number) => (f < t ? 0 : f < t + 3 ? 1.5 : f < t + 6 ? 0.3 : 1 + 0.025 * Math.sin(f * 1.7 + i));
  const wide = [0, 1, 2, 3].map((i) => clack(T.wall + [2, 14, 26, 44][i], i));
  const who = f < T.coffee + 10 ? 0 : f < T.shopping + 10 ? 2 : 3;
  const single = tw(f, T.rent, T.rent + 14, 0, 1);
  const on = wide.map((v, i) => {
    let own = i === who ? 1.15 : 0.06;
    if (who === 3) own = i === 3 ? (f < T.caught ? 0.16 + (rnd(Math.floor(f / 4)) > 0.7 ? 0.14 : 0) : clack(T.caught, 3) * 1.5) : 0.03;
    return lerp(v, own, single);
  });
  const cam: [number, number, number] = [W / 2 - shot.x * shot.z, H / 2 - shot.y * shot.z, shot.z];
  const boss = tw(f, T.rent - 2, T.rent + 12, 0, 1, E.in);
  return (
    <>
      <Noir f={f} cam={cam} lamps={lampsFor(on)} amb={0.045} haze={1.3} blind={[0.34 * single + 0.16, 0, 150 * Math.max(0.7, shot.z), 0.2]} rain={0.3}>
        <Wall f={f} shot={shot} on={on} />
        {boss < 1 ? (
          <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
            <g transform={`translate(${392 - boss * 900} ${1510 + boss * 300 + (1 - tw(f, T.wall + 30, T.wall + 60, 0, 1, E.out)) * 700}) scale(1.08)`}>
              <Detective glow={tw(f, T.wall + 58, T.wall + 74, 0, 1)} f={f} />
            </g>
          </svg>
        ) : null}
      </Noir>
    </>
  );
};

/** The marker's ring around something, drawn from 0 to 1. */
const Ring: React.FC<{cx: number; cy: number; rx: number; ry: number; p: number; w?: number; seed?: number}> = ({cx, cy, rx, ry, p, w = 7, seed = 1}) => {
  if (p <= 0) return null;
  const pts = Array.from({length: 49}, (_, i) => {
    const a = -2.3 + (i / 48) * Math.PI * 2.18;
    const k = 1 + 0.05 * Math.sin(a * 2 + seed) - (i / 48) * 0.05;
    return `${cx + Math.cos(a) * rx * k},${cy + Math.sin(a) * ry * k}`;
  });
  return <polyline points={pts.slice(0, Math.max(2, Math.round(49 * p))).join(' ')} fill="none" stroke={C.lime} strokeWidth={w} strokeLinecap="round" strokeLinejoin="round" />;
};

/** Scene six: the phone on the desk, under the lamp and the lens. */
const Desk: React.FC<{f: number}> = ({f}) => {
  const k = 1.62;
  const phone = {x: 500, y: 1252, r: -3.4};
  const land = tw(f, T.desk - 4, T.desk + 9, 0, 1, E.out);
  const rowAt = (i: number) => EXPLORE.list + i * (EXPLORE.day + EXPLORE.row) + EXPLORE.day + 42;
  const time = {x: 150, y: rowAt(3)};
  // The lens: in from the right, down the four times, and away.
  const stops = [at('time', 'forty-seven') + 6, at('time', 'p.m') - 14, at('time', 'p.m') + 13];
  const slide = stops.reduce((a, t) => a + tw(f, t, t + 11, 0, 1, E.inOut), 0);
  const lensIn = tw(f, T.desk + 4, at('time', 'Eleven') + 12, 0, 1, E.out) * (1 - tw(f, S.at('time', 'Four') - 14, S.at('time', 'Four') - 2, 0, 1, E.in));
  const R = 262;
  const M = 4.1;
  const focus = {x: time.x + 6, y: rowAt(0) + slide * (EXPLORE.day + EXPLORE.row) - 2};
  const rad = (phone.r * Math.PI) / 180;
  const toPic = (x: number, y: number) => {
    const [dx, dy] = [(x - DP_W / 2) * k, (y - DP_H / 2) * k];
    return [phone.x + dx * Math.cos(rad) - dy * Math.sin(rad), phone.y + dx * Math.sin(rad) + dy * Math.cos(rad)];
  };
  const [fx, fy] = toPic(focus.x, focus.y);
  const [lx, ly] = [lerp(1500, fx, lensIn), lerp(1900, fy, lensIn)];
  const flash = T.flashes.reduce((a, t) => Math.max(a, f >= t ? Math.exp(-(f - t) / 4.2) : 0), 0);
  const rings = T.flashes.map((t) => tw(f, t + 1, t + 10, 0, 1, E.out));
  const push = 1 + (f - T.desk) * 0.00022;
  const screen = (
    <div style={{position: 'absolute', left: 0, top: 0, width: DP_W, height: DP_H, borderRadius: 43, overflow: 'hidden'}}>
      <ExploreScreen time="9:41" />
      <svg width={DP_W} height={DP_H} style={{position: 'absolute', inset: 0, zIndex: 5}}>
        {NIGHTS.map((n, i) => (
          <Ring key={n.day} cx={time.x + 7} cy={rowAt(i)} rx={42} ry={16} p={rings[3 - i]} w={3.6} seed={i} />
        ))}
        <Ring cx={104} cy={EXPLORE.total.y + 21} rx={104} ry={30} p={tw(f, T.sum - 6, T.sum + 6, 0, 1, E.out)} w={4.6} seed={3} />
      </svg>
    </div>
  );
  return (
    <Noir f={f} pool={[540, 1130, 760, 830]} torch={0.95} soft={0.42} amb={0.05} flash={flash * 0.55} haze={0} blind={[0.38, 40, 210, 0.62]} rain={0.75}>
      <div style={{position: 'absolute', inset: 0, transform: `scale(${push})`, transformOrigin: '50% 60%'}}>
        <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
          <rect width={W} height={H} fill="#5a5a5a" />
          {Array.from({length: 46}, (_, i) => (
            <path key={i} d={`M0 ${i * 43 + rnd(i) * 26} C 360 ${i * 43 + rnd(i + 3) * 60} 700 ${i * 43 - rnd(i + 9) * 40} 1080 ${i * 43 + rnd(i + 5) * 40}`} stroke="#000" strokeOpacity={0.12 + rnd(i + 1) * 0.2} strokeWidth={2 + rnd(i + 4) * 7} fill="none" />
          ))}
        </svg>
        {/* The file on the case. */}
        <div style={{position: 'absolute', left: 60, top: 640, width: 900, height: 1240, background: '#a8a8a8', transform: 'rotate(5deg)', borderRadius: 8, boxShadow: '0 20px 50px rgba(0,0,0,.7)'}}>
          <div style={{position: 'absolute', right: 40, top: -44, width: 330, height: 60, background: '#a8a8a8', borderRadius: '14px 14px 0 0', display: 'grid', placeItems: 'center', fontFamily: F.mono, fontWeight: 700, fontSize: 32, color: '#1b1b1b'}}>CASE 12-26</div>
          <div style={{position: 'absolute', inset: '30px 26px', background: '#dedede', boxShadow: '0 3px 10px rgba(0,0,0,.4)'}} />
        </div>
        <div style={{position: 'absolute', left: phone.x - DP_W / 2, top: phone.y - DP_H / 2, width: DP_W, height: DP_H, transform: `rotate(${phone.r + (1 - land) * 9}deg) scale(${k * lerp(1.5, 1, land)})`, opacity: clamp01(land * 4)}}>
          <div style={{position: 'absolute', inset: -9, borderRadius: 52, background: '#0a0a0a', boxShadow: '0 26px 46px rgba(0,0,0,.85), inset 0 0 0 2px #6d6d6d'}} />
          {screen}
        </div>
        {lensIn > 0.01 ? (
          <>
            <div style={{position: 'absolute', left: lx - R, top: ly - R, width: R * 2, height: R * 2, borderRadius: '50%', overflow: 'hidden', background: '#0B0F0C', boxShadow: '26px 40px 50px rgba(0,0,0,.75)'}}>
              <div style={{position: 'absolute', left: R - focus.x * k * M, top: R - focus.y * k * M, width: DP_W, height: DP_H, transform: `scale(${k * M})`, transformOrigin: '0 0'}}>{screen}</div>
              <div style={{position: 'absolute', inset: 0, borderRadius: '50%', boxShadow: 'inset 0 0 70px rgba(0,0,0,.75), inset 0 0 0 5px rgba(255,255,255,.12)'}} />
              <div style={{position: 'absolute', left: 60, top: 40, width: 230, height: 120, borderRadius: '50%', background: 'linear-gradient(180deg, rgba(255,255,255,.34), rgba(255,255,255,0))', transform: 'rotate(-32deg)'}} />
            </div>
            <svg width={W} height={H} style={{position: 'absolute', inset: 0, overflow: 'visible'}}>
              <g transform={`translate(${lx} ${ly})`}>
                <circle r={R + 6} fill="none" stroke="#1b1b1b" strokeWidth={30} />
                <circle r={R + 8} fill="none" stroke="#d6d6d6" strokeWidth={9} />
                <g transform="rotate(47)">
                  <rect x={R + 16} y={-24} width={46} height={48} fill="#8a8a8a" stroke="#1b1b1b" strokeWidth={5} />
                  <rect x={R + 58} y={-34} width={420} height={68} rx={30} fill="#1a1a1a" stroke="#5a5a5a" strokeWidth={5} />
                </g>
              </g>
            </svg>
          </>
        ) : null}
      </div>
    </Noir>
  );
};

/** Scene seven: the four nights, as bars. */
const Cell: React.FC<{f: number}> = ({f}) => {
  const [sx, sy] = shake(f, T.stamp, 26, 12);
  const z = 1.62;
  // Its eyes look out between the bars.
  const BAR = {w: 92, gap: 210, x: 225};
  const shot = {x: X.parcel + 105 / z, y: -352, z};
  const cam: [number, number, number] = [W / 2 - shot.x * shot.z, H / 2 - shot.y * shot.z, shot.z];
  const on = [0.03, 0.03, 0.05, 1.5];
  const names = ['MON', 'TUE', 'WED', 'THU'];
  return (
    <AbsoluteFill style={{transform: `translate(${sx}px, ${sy}px) scale(1.03)`}}>
      <Noir f={f} cam={cam} lamps={lampsFor(on)} amb={0.05} haze={1.3} blind={[0.2, 0, 240, 0.2]} rain={0.3}>
        <Wall f={f} shot={shot} on={on} held />
        {names.map((n, i) => {
          const t = f - (T.cell + 2 + i * 4);
          if (t < 0) return null;
          const p = Math.min(1, (t / 7) ** 2);
          const bounce = t > 7 ? Math.abs(Math.sin((t - 7) * 0.5)) * 26 * Math.exp(-(t - 7) / 4) : 0;
          return (
            <div key={n} style={{position: 'absolute', left: BAR.x + i * BAR.gap - BAR.w / 2, top: (p - 1) * 2100 - bounce - 60, width: BAR.w, height: 1640, borderRadius: '0 0 28px 28px', background: `linear-gradient(90deg, #d8ff7a 0%, ${C.lime} 26%, ${C.lime} 62%, #86b92c 100%)`, boxShadow: '26px 14px 34px rgba(0,0,0,.65)'}}>
              <div style={{position: 'absolute', left: 0, right: 0, bottom: 26, textAlign: 'center', fontFamily: F.display, fontWeight: 900, fontSize: 33, letterSpacing: '-0.05em', color: C.onLime}}>{n}</div>
            </div>
          );
        })}
        {f > T.cell + 20 ? (
          <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
            <Grip x={BAR.x} y={1330 - 60 * tw(f, T.cell + 20, T.cell + 27, 0, 1, E.out)} w={BAR.w} flip />
            <Grip x={BAR.x + 2 * BAR.gap} y={1330 - 60 * tw(f, T.cell + 23, T.cell + 30, 0, 1, E.out)} w={BAR.w} />
          </svg>
        ) : null}
      </Noir>
    </AbsoluteFill>
  );
};

const Stamp: React.FC<{f: number}> = ({f}) => {
  if (f < T.stamp - 3) return null;
  const s = tw(f, T.stamp - 3, T.stamp + 2, 2.3, 1, E.in);
  return (
    <div style={{position: 'absolute', left: 520, top: 440, transform: `translate(-50%, -50%) rotate(-7deg) scale(${s})`, opacity: clamp01((f - T.stamp + 4) / 3)}}>
      <div style={{border: `16px solid ${C.lime}`, borderRadius: 30, padding: '16px 38px 26px', background: 'rgba(8,10,8,.90)', textAlign: 'center', fontFamily: F.display, fontWeight: 900, letterSpacing: '-0.055em', lineHeight: 0.98, color: C.lime, whiteSpace: 'nowrap', boxShadow: '0 30px 90px rgba(0,0,0,.7)'}}>
        <div style={{fontSize: 164}}>CASE</div>
        <div style={{fontSize: 164}}>CLOSED</div>
      </div>
    </div>
  );
};

/** The trail itself, walking off the card. */
const Steps: React.FC<{f: number}> = ({f}) => (
  <svg width={W} height={H} style={{position: 'absolute', inset: 0}}>
    {Array.from({length: 11}, (_, i) => {
      const t = at('end', 'leaves') + i * 10;
      if (f < t) return null;
      const u = i / 10;
      const [x, y] = [60 + u * 980, 1790 - 150 * Math.sin(u * 1.9) + (i % 2 ? 34 : -34)];
      return (
        <g key={i} transform={`translate(${x} ${y}) rotate(${78 - u * 20}) scale(${1.05 + 0.3 * Math.exp(-(f - t) / 3)})`} fill={C.onLime} opacity={0.17}>
          <path d="M-20 -52 Q0 -74 20 -52 Q30 -28 20 4 Q14 18 0 18 Q-14 18 -20 4 Q-30 -28 -20 -52 Z" />
          <path d="M-16 32 Q0 24 16 32 L15 54 Q0 66 -15 54 Z" />
        </g>
      );
    })}
  </svg>
);

type Line = {words: [string, number][]; size: number; color?: string; weight?: number};
const Says: React.FC<{rows: Line[]; out: number; top?: number}> = ({rows, out, top = 226}) => (
  <div style={{position: 'absolute', left: 72, top, filter: 'drop-shadow(0 6px 26px rgba(0,0,0,.85))'}}>
    {rows.map((r, i) => (
      <Rise key={i} size={r.size} weight={r.weight ?? 900} color={r.color ?? '#fff'} align="left" out={out} lineHeight={1.08} gap={0.22} tracking={-0.05} words={r.words.map(([text, t]) => ({text, at: t - 3}))} />
    ))}
  </div>
);
const SOFT = 'rgba(255,255,255,.72)';

/** "The Lineup": who took the four hundred dollars. */
export const Lineup: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  const flood = f - T.flood;
  let picture: React.ReactNode;
  let steps: React.ReactNode = null;
  if (f < T.wall) picture = <Floor f={f} />;
  else if (f < T.desk) picture = <Lineup5 f={f} />;
  else if (f < T.cell) picture = <Desk f={f} />;
  else if (f < T.endIn) {
    picture = (
      <>
        <Cell f={f} />
        <Stamp f={f} />
      </>
    );
  } else {
    picture = (
      <EndCard
        cta={cta}
        enter={T.endIn}
        name={at('end') - 3}
        lines={[
          {words: [['Money', at('end', 'Money') - 3]]},
          {words: [['always', at('end', 'always') - 3]]},
          {words: [['leaves', at('end', 'leaves') - 3], ['a', at('end', 'a') - 3]], fill: 0.94},
          {words: [['trail.', at('end', 'trail') - 3]], fill: 0.8},
        ]}
        ctaAt={T.cta}
        top={480}
      />
    );
    steps = <Steps f={f} />;
  }
  return (
    <AbsoluteFill style={{background: '#000', overflow: 'hidden'}}>
      <Defs />
      {picture}
      {steps}
      {f < T.endIn ? (
        <>
          <Says out={T.wall - 14} rows={[{words: [['December.', at('gone', 'December')]], size: 84, color: SOFT, weight: 700}, {words: [['$400…', at('gone', 'Four')]], size: 134}, {words: [['gone.', at('gone', 'gone')]], size: 134}]} />
          <Says out={T.rent - 5} rows={[{words: [['The', at('suspects', 'the')], ['usual', at('suspects', 'usual')]], size: 92, color: SOFT, weight: 700}, {words: [['suspects.', at('suspects', 'suspects')]], size: 152}]} />
          <Says out={T.coffee - 5} rows={[{words: [['Rent.', at('rent', 'Rent')]], size: 168}, {words: [['Same', at('rent', 'Same')], ['story', at('rent', 'story')], ['every', at('rent', 'every')], ['month.', at('rent', 'month')]], size: 62, color: SOFT, weight: 700}]} />
          <Says out={T.shopping - 4} rows={[{words: [['Coffee.', at('coffee', 'Coffee')]], size: 152}, {words: [['Nervous.', at('coffee', 'Nervous')]], size: 84, color: SOFT, weight: 700}, {words: [['But', at('coffee', 'But')], ['small-time.', at('coffee', 'small-time')]], size: 84, color: SOFT, weight: 700}]} />
          <Says out={T.desk - 6} rows={[{words: [['And', at('shopping', 'And')], ['then', at('shopping', 'then')], ['there’s…', at('shopping', "there's")]], size: 76, color: SOFT, weight: 700}, {words: [['online', at('shopping', 'online')], ['shopping.', at('shopping', 'shopping')]], size: 88, color: C.lime}]} />
          <Says out={T.cell - 14} rows={[{words: [['11:47', at('time', 'Eleven')], ['p.m.', at('time', 'p.m')]], size: 152}, {words: [['Four', at('time', 'Four')], ['nights', at('time', 'nights')], ['in', at('time', 'in')], ['a', at('time', 'a')], ['row.', at('time', 'row')]], size: 76, color: C.lime, weight: 800}]} />
        </>
      ) : null}
      {flood >= 0 && f < T.endIn ? <Flood width={W} height={H} x={540} y={900} {...surge(flood, 2300, 13)} blobs={splashBlobs(540, 900, flood + 1, 1.1)} style={{position: 'absolute', inset: 0}} /> : null}
      <Grain amount={0.03} />
      <Audio src={staticFile('audio/lineup/mix.flac')} />
    </AbsoluteFill>
  );
};
