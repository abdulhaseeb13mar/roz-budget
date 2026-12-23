import React from 'react';
import {clamp01, lerp, rnd} from '../../lib/anim';
import {F} from '../../theme';
import {Eye, Hand, Mouth, type Mood, type Skin} from '../shared/Toon';

const SKIN: Skin = {ink: '#2b1309', lid: ['#96582f', '#83482a'], cheek: '#6f3a1f', hand: ['#c07f4e', '#7d4425'], mouth: '#2a0a08', tongue: '#e8616b'};

/** One banknote, 200×96 around its middle. */
export const Note: React.FC<{back?: boolean}> = ({back = false}) => (
  <g>
    <rect x={-100} y={-48} width={200} height={96} rx={9} fill={back ? '#7dbb3f' : '#9ED84A'} stroke="#2f5a12" strokeWidth={4} />
    <rect x={-86} y={-35} width={172} height={70} rx={5} fill="none" stroke="#3f7419" strokeWidth={3} />
    <circle r={27} fill={back ? '#8fcc4a' : '#c8f27f'} stroke="#3f7419" strokeWidth={3} />
    <text y={15} textAnchor="middle" fontFamily={F.app} fontWeight={900} fontSize={42} fill="#2f5a12">
      $
    </text>
    <circle cx={-66} r={7} fill="#3f7419" />
    <circle cx={66} r={7} fill="#3f7419" />
  </g>
);

/** The notes that stick out of the wallet: `cash` from 1 (payday) to 0. */
const Stack: React.FC<{cash: number; wind: number; f: number}> = ({cash, wind, f}) => {
  const n = 9;
  return (
    <g>
      {Array.from({length: n}, (_, i) => {
        // The last note to go is in the middle.
        const rank = Math.abs(i - 4) * 2 - (i > 4 ? 1 : 0);
        const here = clamp01(cash * (n + 0.6) - rank);
        if (here <= 0) return null;
        const a = (i - 4) * 9.5;
        const flap = wind * Math.sin(f * (0.9 + rnd(i) * 0.5) + i * 2) * 5;
        return (
          <g key={i} transform={`rotate(${a + flap} 0 40) translate(${(i - 4) * 9} ${-152 - (4 - Math.abs(i - 4)) * 9 + (1 - here) * 120}) rotate(90) `}>
            <Note back={i % 2 === 1} />
          </g>
        );
      })}
    </g>
  );
};

const Arm: React.FC<{from: [number, number]; to: [number, number]; bend: number}> = ({from, to, bend}) => {
  const mx = (from[0] + to[0]) / 2 + bend;
  const my = (from[1] + to[1]) / 2 + 26;
  const d = `M${from[0]} ${from[1]} Q${mx} ${my} ${to[0]} ${to[1]}`;
  return (
    <>
      <path d={d} stroke="#3d1c0c" strokeWidth={34} strokeLinecap="round" fill="none" />
      <path d={d} stroke="#9a5c34" strokeWidth={24} strokeLinecap="round" fill="none" />
    </>
  );
};

/** The passenger: a leather wallet, about 400 px wide at size 1. It has a face in front and a seat behind it. */
export const Wallet: React.FC<{m: Mood; f: number; cash: number; wind?: number; talk?: number; view: 'front' | 'back'; glow?: number}> = ({m, f, cash, wind = 0, view, glow = 0}) => {
  const front = view === 'front';
  // An empty wallet is a flat wallet.
  const plump = lerp(0.9, 1, Math.min(1, cash * 1.6));
  const flap = wind * Math.sin(f * 1.3) * 0.02;
  const shoulder = 168 * plump;
  return (
    <svg width={900} height={900} viewBox="-450 -450 900 900" style={{display: 'block', overflow: 'visible', filter: m.grey > 0.01 ? `grayscale(${m.grey * 0.7}) brightness(${1 - m.grey * 0.15})` : undefined}}>
      <defs>
        <linearGradient id="wal-body" x1="0.1" y1="0" x2="0.7" y2="1">
          <stop offset="0" stopColor="#b8733f" />
          <stop offset="0.55" stopColor="#8a4e2a" />
          <stop offset="1" stopColor="#54290f" />
        </linearGradient>
        <linearGradient id="wal-inside" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#35180a" />
          <stop offset="1" stopColor="#5c2f16" />
        </linearGradient>
        <clipPath id="wal-top">
          <rect x={-450} y={-700} width={900} height={612} />
        </clipPath>
      </defs>
      <g transform={`scale(${m.size * (1 + m.squash * 0.1 + flap)} ${m.size * (1 - m.squash * 0.12 - flap) * plump})`} style={{transformOrigin: '0px 150px'}}>
        <rect x={-172 * plump} y={-132} width={344 * plump} height={110} rx={30} fill="url(#wal-inside)" />
        <g clipPath="url(#wal-top)">
          <Stack cash={cash} wind={wind} f={f} />
        </g>
        {front ? (
          <>
            <Arm from={[-shoulder + 8, 50]} to={[m.lx, m.ly]} bend={-26} />
            <Arm from={[shoulder - 8, 50]} to={[m.rx, m.ry]} bend={26} />
          </>
        ) : null}
        <path d={`M${-176 * plump} -92 Q0 ${-112 + (1 - Math.min(1, cash * 3)) * 26} ${176 * plump} -92 L${178 * plump} 98 Q${178 * plump} 142 ${132 * plump} 142 L${-132 * plump} 142 Q${-178 * plump} 142 ${-178 * plump} 98 Z`} fill="url(#wal-body)" stroke="#3d1c0c" strokeWidth={6} strokeLinejoin="round" />
        <path d={`M${-158 * plump} -72 Q0 ${-90 + (1 - Math.min(1, cash * 3)) * 26} ${158 * plump} -72 L${160 * plump} 92 Q${160 * plump} 124 ${126 * plump} 124 L${-126 * plump} 124 Q${-160 * plump} 124 ${-160 * plump} 92 Z`} fill="none" stroke="#f0c48f" strokeOpacity={0.8} strokeWidth={5} strokeDasharray="15 11" strokeLinecap="round" />
        <path d={`M${-150 * plump} -58 Q-60 -78 60 -70`} stroke="rgba(255,235,210,.28)" strokeWidth={12} strokeLinecap="round" fill="none" />
        {glow > 0 ? <path d={`M${178 * plump} -80 L${178 * plump} 98 Q${178 * plump} 142 ${132 * plump} 142 L-60 142`} stroke="#D9FF7A" strokeOpacity={glow} strokeWidth={9} strokeLinecap="round" fill="none" /> : null}
        {front ? (
          <>
            <ellipse cx={-112} cy={56} rx={26} ry={16} fill={`rgba(230,80,60,${m.blush * 0.6})`} />
            <ellipse cx={112} cy={56} rx={26} ry={16} fill={`rgba(230,80,60,${m.blush * 0.6})`} />
            <Eye cx={-56} cy={-14} m={m} side={-1} f={f} skin={SKIN} id="wal" />
            <Eye cx={56} cy={-14} m={m} side={1} f={f} skin={SKIN} id="wal" />
            <Mouth m={{...m, open: clamp01(m.open + wind * 0.06 * Math.sin(f * 1.9))}} y={66} skin={SKIN} id="wal" />
            <Hand x={m.lx} y={m.ly} r={m.lr} skin={SKIN} id="wal-l" />
            <Hand x={m.rx} y={m.ry} r={m.rr} flip skin={SKIN} id="wal-r" />
          </>
        ) : (
          <>
            <circle cx={0} cy={26} r={52} fill="none" stroke="#5a2d13" strokeWidth={9} />
            <text y={51} textAnchor="middle" fontFamily={F.app} fontWeight={900} fontSize={72} fill="#5a2d13">
              $
            </text>
            <Arm from={[-shoulder + 8, 60]} to={[m.lx, m.ly]} bend={-26} />
            <Arm from={[shoulder - 8, 60]} to={[m.rx, m.ry]} bend={26} />
            <Hand x={m.lx} y={m.ly} r={m.lr} skin={SKIN} id="wal-l" />
            <Hand x={m.rx} y={m.ry} r={m.rr} flip skin={SKIN} id="wal-r" />
          </>
        )}
      </g>
    </svg>
  );
};
