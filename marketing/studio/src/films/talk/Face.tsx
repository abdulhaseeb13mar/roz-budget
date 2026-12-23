import React from 'react';
import {Eye, Hand, Mouth, type Mood, type Skin} from '../shared/Toon';

const SKIN: Skin = {ink: '#260b44', lid: ['#7440ea', '#9a3ad6'], cheek: '#b32c9d', hand: ['#b26bff', '#a11fa0']};

/** The budgeting app you used to have: eager, expensive, and not taking this well. About 260 px wide at size 1. */
export const Face: React.FC<{m: Mood; talk: number; f: number; light?: number; children?: React.ReactNode}> = ({m, talk, f, light = 0, children}) => {
  const breathe = Math.sin(f / 21) * 0.008;
  return (
    <svg width={760} height={700} viewBox="-380 -350 760 700" style={{display: 'block', overflow: 'visible', filter: m.grey > 0.01 ? `grayscale(${m.grey}) brightness(${1 - m.grey * 0.12})` : undefined}}>
      <defs>
        <linearGradient id="old-body" x1="0" y1="0" x2="0.75" y2="1">
          <stop offset="0" stopColor="#7c4dff" />
          <stop offset="0.55" stopColor="#c62fb4" />
          <stop offset="1" stopColor="#ff7a45" />
        </linearGradient>
        <linearGradient id="old-gold" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#ffe27a" />
          <stop offset="1" stopColor="#f5a800" />
        </linearGradient>
        <linearGradient id="old-rim" x1="0.15" y1="0.2" x2="1" y2="1">
          <stop offset="0.45" stopColor="#B9F34A" stopOpacity="0" />
          <stop offset="1" stopColor="#D9FF7A" />
        </linearGradient>
        <clipPath id="old-shape">
          <rect x={-134} y={-134} width={268} height={268} rx={66} />
        </clipPath>
      </defs>
      <g transform={`scale(${m.size * (1 + m.squash * 0.1 + breathe)} ${m.size * (1 - m.squash * 0.12 - breathe)})`} style={{transformOrigin: '0px 134px'}}>
        <rect x={-134} y={-134} width={268} height={268} rx={66} fill="url(#old-body)" />
        <g clipPath="url(#old-shape)">
          <ellipse cx={-40} cy={-150} rx={190} ry={62} fill="rgba(255,255,255,.17)" />
          <ellipse cx={0} cy={172} rx={190} ry={62} fill="rgba(40,0,60,.22)" />
          <ellipse cx={-92} cy={44} rx={28} ry={17} fill={`rgba(255,60,90,${m.blush * 0.75})`} />
          <ellipse cx={92} cy={44} rx={28} ry={17} fill={`rgba(255,60,90,${m.blush * 0.75})`} />
        </g>
        <rect x={-131} y={-131} width={262} height={262} rx={63} fill="none" stroke="rgba(255,255,255,.22)" strokeWidth={5} />
        {light > 0 ? <rect x={-129} y={-129} width={258} height={258} rx={61} fill="none" stroke="url(#old-rim)" strokeWidth={9} opacity={light} /> : null}
        <Eye cx={-54} m={m} side={-1} f={f} skin={SKIN} id="old" />
        <Eye cx={54} m={m} side={1} f={f} skin={SKIN} id="old" />
        <Mouth m={m} talk={talk} skin={SKIN} id="old" />
        {children}
        <g transform={`translate(${m.cx} ${-116 + m.cy}) rotate(${m.cr})`}>
          <path d="M-62 0 L-74 -78 L-32 -44 L0 -98 L32 -44 L74 -78 L62 0 Z" fill="url(#old-gold)" stroke="#b36b00" strokeWidth={5} strokeLinejoin="round" />
          <circle cx={0} cy={-22} r={10} fill="#ff3d6e" />
          <circle cx={-36} cy={-18} r={7} fill="#38bdf8" />
          <circle cx={36} cy={-18} r={7} fill="#38bdf8" />
        </g>
        <Hand x={m.lx} y={m.ly} r={m.lr} skin={SKIN} id="old-l" />
        <Hand x={m.rx} y={m.ry} r={m.rr} flip skin={SKIN} id="old-r" />
      </g>
    </svg>
  );
};
