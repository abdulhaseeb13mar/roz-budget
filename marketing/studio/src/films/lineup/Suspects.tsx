import React from 'react';
import {clamp01, rnd} from '../../lib/anim';
import {LOGO_PATH} from '../../app/icons';
import {C, F} from '../../theme';
import {Eye, Hand, Mouth, type Mood, type Skin} from '../shared/Toon';

/** The usual suspects. Each stands with its feet at 0, 0, one pixel to about 80 cents tall. They are drawn in greys: the film has one colour. */
type Part = {m: Mood; f: number; talk?: number};

const Board: React.FC<{x?: number; y: number; w: number; h: number; name: string; amount: string; note?: string; r?: number}> = ({x = 0, y, w, h, name, amount, note = 'ROZ P.D.  12-26', r = 0}) => (
  <g transform={`translate(${x} ${y}) rotate(${r})`}>
    <rect x={-w / 2} y={-h / 2} width={w} height={h} rx={h * 0.05} fill="#0b0b0b" stroke="#e9e9e9" strokeWidth={h * 0.03} />
    <text y={-h * 0.17} textAnchor="middle" fontFamily={F.mono} fontWeight={700} fontSize={h * 0.2} letterSpacing="-0.02em" fill="#f2f2f2">
      {name}
    </text>
    <text y={h * 0.2} textAnchor="middle" fontFamily={F.mono} fontWeight={800} fontSize={h * 0.34} letterSpacing="-0.05em" fill="#fff">
      {amount}
    </text>
    <text y={h * 0.4} textAnchor="middle" fontFamily={F.mono} fontWeight={600} fontSize={h * 0.11} fill="#9a9a9a" xmlSpace="preserve">
      {note}
    </text>
  </g>
);

const Arm: React.FC<{d: string; w: number; from: string; to: string}> = ({d, w, from, to}) => (
  <>
    <path d={d} stroke={from} strokeWidth={w} strokeLinecap="round" fill="none" />
    <path d={d} stroke={to} strokeWidth={w * 0.7} strokeLinecap="round" fill="none" />
  </>
);

const STONE: Skin = {ink: '#141414', lid: ['#8f8f8f', '#7d7d7d'], cheek: '#767676', hand: ['#c4c4c4', '#7a7a7a'], mouth: '#0c0c0c', tongue: '#8a8a8a'};
/** An apartment block that has seen it all, once a month. */
export const Rent: React.FC<Part> = ({m, f}) => {
  const lit = (i: number) => rnd(i * 7 + 2) > 0.5;
  return (
    <g>
      <defs>
        <linearGradient id="rent-body" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0" stopColor="#a5a5a5" />
          <stop offset="0.55" stopColor="#858585" />
          <stop offset="1" stopColor="#575757" />
        </linearGradient>
        <pattern id="rent-brick" width="44" height="28" patternUnits="userSpaceOnUse">
          <path d="M0 0H44 M0 14H44 M10 0V14 M32 14V28" stroke="#000" strokeOpacity={0.16} strokeWidth={2} />
        </pattern>
      </defs>
      {/* The water tower sits like a hat. */}
      <g transform={`translate(72 -1186) rotate(${7 + m.cr})`}>
        <path d="M-40 0 L-34 -46 M40 0 L34 -46 M-34 -8 L32 -40" stroke="#3a3a3a" strokeWidth={9} />
        <rect x={-54} y={-132} width={108} height={90} rx={6} fill="#6d6d6d" stroke="#2a2a2a" strokeWidth={5} />
        <path d="M-54 -110H54 M-54 -66H54" stroke="#2a2a2a" strokeWidth={5} />
        <path d="M-64 -130 L0 -184 L64 -130 Z" fill="#4b4b4b" stroke="#2a2a2a" strokeWidth={5} strokeLinejoin="round" />
      </g>
      <rect x={-172} y={-1160} width={344} height={1160} fill="url(#rent-body)" stroke="#1f1f1f" strokeWidth={6} />
      <rect x={-172} y={-1160} width={344} height={1160} fill="url(#rent-brick)" />
      <rect x={-196} y={-1190} width={392} height={40} rx={5} fill="#c2c2c2" stroke="#1f1f1f" strokeWidth={6} />
      {Array.from({length: 12}, (_, i) => (
        <rect key={i} x={-184 + i * 32.6} y={-1150} width={14} height={16} fill="#7a7a7a" />
      ))}
      {Array.from({length: 9}, (_, i) => {
        const x = -112 + (i % 3) * 112;
        const y = -420 + Math.floor(i / 3) * 122;
        return y > -190 && i % 3 === 1 ? null : (
          <g key={i}>
            <rect x={x - 32} y={y - 44} width={64} height={84} rx={3} fill={lit(i) ? '#f1f1f1' : '#262626'} stroke="#1f1f1f" strokeWidth={5} />
            <path d={`M${x} ${y - 44}V${y + 40} M${x - 32} ${y - 4}H${x + 32}`} stroke="#1f1f1f" strokeWidth={4} />
            <rect x={x - 40} y={y + 40} width={80} height={10} fill="#bdbdbd" />
          </g>
        );
      })}
      <path d="M-52 0V-118 Q0 -164 52 -118 V0 Z" fill="#1d1d1d" stroke="#c2c2c2" strokeWidth={8} />
      <circle cx={28} cy={-60} r={6} fill="#dcdcdc" />
      <Arm d="M-166 -742 Q-236 -640 -148 -596" w={44} from="#1f1f1f" to="#9b9b9b" />
      <Arm d="M166 -742 Q236 -640 148 -596" w={44} from="#1f1f1f" to="#6f6f6f" />
      <g transform="translate(0 -930) scale(1.34)">
        <Eye cx={-54} cy={-14} m={m} side={-1} f={f} skin={STONE} id="rent" />
        <Eye cx={54} cy={-14} m={m} side={1} f={f} skin={STONE} id="rent" />
        <Mouth m={m} y={72} skin={STONE} id="rent" />
      </g>
      <Board y={-590} w={292} h={156} name="RENT" amount="$1,450" />
      <g transform="translate(0 -590) scale(1.05)">
        <Hand x={-140} y={14} r={20} skin={STONE} id="rent-l" />
        <Hand x={140} y={14} r={-20} flip skin={STONE} id="rent-r" />
      </g>
    </g>
  );
};

const PAPER: Skin = {ink: '#161616', lid: ['#a9a9a9', '#979797'], cheek: '#8d8d8d', hand: ['#cfcfcf', '#858585'], mouth: '#0c0c0c', tongue: '#8a8a8a'};
/** A paper bag with an alibi: it only bought bread. */
export const Groceries: React.FC<Part> = ({m, f}) => (
  <g>
    <defs>
      <linearGradient id="bag" x1="0" y1="0" x2="1" y2="0.2">
        <stop offset="0" stopColor="#bcbcbc" />
        <stop offset="1" stopColor="#6c6c6c" />
      </linearGradient>
    </defs>
    <g transform="translate(-60 -400) rotate(-14)">
      <rect x={-26} y={-170} width={52} height={230} rx={26} fill="#989898" stroke="#1f1f1f" strokeWidth={5} />
      <path d="M-14 -130 L16 -112 M-14 -90 L16 -72 M-14 -50 L16 -32" stroke="#d8d8d8" strokeWidth={8} strokeLinecap="round" />
    </g>
    <path d="M40 -390 Q10 -520 -4 -500 Q30 -560 62 -500 Q96 -570 104 -500 Q150 -520 112 -440 L96 -380 Z" fill="#5d5d5d" stroke="#1f1f1f" strokeWidth={5} strokeLinejoin="round" />
    <path d="M-140 -400 l22 -16 l24 16 l24 -16 l24 16 l24 -16 l24 16 l24 -16 l24 16 l24 -16 l24 16 l24 -16 l18 16 L132 0 H-132 Z" fill="url(#bag)" stroke="#1f1f1f" strokeWidth={6} strokeLinejoin="round" />
    <path d="M-118 -30 L-104 -380 M118 -30 L108 -380" stroke="#000" strokeOpacity={0.2} strokeWidth={6} />
    <g transform="translate(0 -266) scale(0.86)">
      <Eye cx={-50} cy={-10} m={m} side={-1} f={f} skin={PAPER} id="bag" />
      <Eye cx={50} cy={-10} m={m} side={1} f={f} skin={PAPER} id="bag" />
      <Mouth m={m} y={66} skin={PAPER} id="bag" />
    </g>
    <Board y={-92} w={214} h={116} name="GROCERIES" amount="$422" />
    <g transform="translate(0 -92) scale(0.8)">
      <Hand x={-134} y={12} r={20} skin={PAPER} id="bag-l" />
      <Hand x={134} y={12} r={-20} flip skin={PAPER} id="bag-r" />
    </g>
  </g>
);

const CUP: Skin = {ink: '#121212', lid: ['#6f6f6f', '#606060'], cheek: '#5a5a5a', hand: ['#e2e2e2', '#9a9a9a'], mouth: '#0a0a0a', tongue: '#8a8a8a'};
/** A small cup with a big conscience. `shiver` 0…1. */
export const Coffee: React.FC<Part & {shiver?: number}> = ({m, f, shiver = 1}) => {
  const j = shiver * (Math.sin(f * 2.7) * 2.1 + Math.sin(f * 4.1) * 1.1);
  const drops = [[-70, -168, 0], [72, -150, 17], [-60, -196, 31], [64, -190, 9]];
  return (
    <g transform={`translate(${j} 0) rotate(${j * 0.35})`}>
      <defs>
        <linearGradient id="cup" x1="0" y1="0" x2="1" y2="0.1">
          <stop offset="0" stopColor="#f2f2f2" />
          <stop offset="1" stopColor="#a5a5a5" />
        </linearGradient>
        <linearGradient id="sleeve" x1="0" y1="0" x2="1" y2="0.1">
          <stop offset="0" stopColor="#7c7c7c" />
          <stop offset="1" stopColor="#474747" />
        </linearGradient>
      </defs>
      {[0, 1, 2].map((i) => {
        const t = ((f + i * 22) % 66) / 66;
        const x = -22 + i * 22;
        return <path key={i} d={`M${x} ${-232 - t * 70} q${12 * Math.sin(f * 0.2 + i)} -16 0 -32 t0 -30`} stroke="#fff" strokeOpacity={0.5 * Math.sin(t * Math.PI)} strokeWidth={8} strokeLinecap="round" fill="none" />;
      })}
      <path d="M-64 -196 L-48 0 H48 L64 -196 Z" fill="url(#cup)" stroke="#1a1a1a" strokeWidth={4} strokeLinejoin="round" />
      <path d="M-60 -156 L-52 -58 H52 L60 -156 Z" fill="url(#sleeve)" stroke="#1a1a1a" strokeWidth={4} strokeLinejoin="round" />
      <path d="M-62 -222 Q-60 -228 -52 -228 H52 Q60 -228 62 -222 L66 -206 H-66 Z" fill="#dadada" stroke="#1a1a1a" strokeWidth={4} strokeLinejoin="round" />
      <rect x={-73} y={-208} width={146} height={15} rx={7} fill="#fafafa" stroke="#1a1a1a" strokeWidth={4} />
      <g transform="translate(0 -122) scale(0.5)">
        <Eye cx={-44} cy={-6} m={m} side={-1} f={f} skin={CUP} id="cup" />
        <Eye cx={44} cy={-6} m={m} side={1} f={f} skin={CUP} id="cup" />
        <Mouth m={m} y={62} skin={CUP} id="cup" />
      </g>
      {drops.map(([x, y, o], i) => {
        const t = ((f + o) % 34) / 34;
        return <path key={i} d={`M${x} ${y + t * 34} q-5 9 0 13 q5 -4 0 -13 Z`} fill="#fff" stroke="#fff" strokeWidth={3} opacity={shiver * Math.sin(t * Math.PI)} transform={`translate(${Math.sign(x) * t * 14} 0)`} />;
      })}
      <Board y={-30} w={112} h={60} name="COFFEE" amount="$4.80" r={j * 0.6} />
      <g transform="translate(0 -30) scale(0.42)">
        <Hand x={-136} y={8} r={18} skin={CUP} id="cup-l" />
        <Hand x={136} y={8} r={-18} flip skin={CUP} id="cup-r" />
      </g>
    </g>
  );
};

const CARD: Skin = {ink: '#101010', lid: ['#8b8b8b', '#7a7a7a'], cheek: '#747474', hand: ['#c9c9c9', '#7c7c7c'], mouth: '#0a0a0a', tongue: '#8a8a8a'};
/** The parcel. Hat down, tape up. The mood's `cy` lifts the hat, `cr` tilts it; `sweat` 0…1. */
export const Parcel: React.FC<Part & {sweat?: number; amount?: string; /** Behind bars it has nothing to hold up. */ held?: boolean}> = ({m, f, sweat = 0, amount = '$ ? ? ?', held = false}) => (
  <g>
    <defs>
      <linearGradient id="box" x1="0" y1="0" x2="1" y2="0.4">
        <stop offset="0" stopColor="#b0b0b0" />
        <stop offset="1" stopColor="#686868" />
      </linearGradient>
      <linearGradient id="felt" x1="0" y1="0" x2="1" y2="0.5">
        <stop offset="0" stopColor="#6b6b6b" />
        <stop offset="1" stopColor="#2c2c2c" />
      </linearGradient>
    </defs>
    <path d="M214 -396 L262 -432 V-44 L214 0 Z" fill="#4a4a4a" stroke="#1a1a1a" strokeWidth={6} strokeLinejoin="round" />
    <path d="M-214 -396 L-164 -432 H262 L214 -396 Z" fill="#c9c9c9" stroke="#1a1a1a" strokeWidth={6} strokeLinejoin="round" />
    <rect x={-214} y={-396} width={428} height={396} rx={5} fill="url(#box)" stroke="#1a1a1a" strokeWidth={6} />
    <path d="M-34 -396 L14 -432 H84 L36 -396 Z" fill={C.lime} opacity={0.94} />
    <path d="M-34 -396 H36 V-330 l-9 -9 l-9 9 l-9 -9 l-9 9 l-9 -9 l-9 9 l-8 -9 l-8 9 Z" fill={C.lime} />
    <path d="M-188 -58 V-104 M-206 -86 L-188 -106 L-170 -86 M-146 -58 V-104 M-164 -86 L-146 -106 L-128 -86" transform="translate(10 16)" stroke="#2a2a2a" strokeWidth={8} fill="none" strokeLinecap="round" strokeLinejoin="round" />
    <g transform="translate(0 -236) scale(1.16)">
      <Eye cx={-56} cy={-8} m={m} side={-1} f={f} skin={CARD} id="box" />
      <Eye cx={56} cy={-8} m={m} side={1} f={f} skin={CARD} id="box" />
      <Mouth m={m} y={70} skin={CARD} id="box" />
    </g>
    {sweat > 0
      ? [[-186, -330, 0], [184, -318, 15], [-196, -250, 27], [192, -230, 6]].map(([x, y, o], i) => {
          const t = ((f + o) % 38) / 38;
          return <path key={i} d={`M${x} ${y + t * 96} q-13 22 0 32 q13 -10 0 -32 Z`} fill="#fff" opacity={sweat * Math.sin(Math.min(1, t * 1.2) * Math.PI)} />;
        })
      : null}
    {held ? null : (
      <>
        <Board y={-72} w={286} h={124} name="ONLINE SHOPPING" amount={amount} />
        <g transform="translate(0 -72)">
          <Hand x={-152} y={10} r={20} skin={CARD} id="box-l" />
          <Hand x={152} y={10} r={-20} flip skin={CARD} id="box-r" />
        </g>
      </>
    )}
    <g transform={`translate(${m.cx} ${-372 - m.cy}) rotate(${m.cr})`}>
      <path d="M-132 -30 Q-150 -168 -70 -176 Q-30 -178 0 -152 Q34 -180 78 -172 Q148 -156 132 -30 Z" fill="url(#felt)" stroke="#121212" strokeWidth={6} strokeLinejoin="round" />
      {/* The hat band is packing tape: the only colour in town. */}
      <path d="M-133 -22 Q0 14 133 -22 L137 -74 Q0 -40 -139 -74 Z" fill={C.lime} stroke="#121212" strokeWidth={4} strokeLinejoin="round" />
      <path d="M-262 -34 Q-190 22 0 22 Q190 22 262 -34 Q240 -44 214 -34 Q130 -14 0 -14 Q-130 -14 -214 -34 Q-240 -44 -262 -34 Z" fill="url(#felt)" stroke="#121212" strokeWidth={6} strokeLinejoin="round" />
      <path d="M-236 -30 Q-120 2 0 2" stroke="#a9a9a9" strokeWidth={5} fill="none" strokeLinecap="round" />
    </g>
  </g>
);

/** Four fingers and a thumb around a bar, `w` px wide. */
export const Grip: React.FC<{x: number; y: number; w: number; flip?: boolean}> = ({x, y, w, flip}) => (
  <g transform={`translate(${x} ${y}) scale(${flip ? -1 : 1} 1)`}>
    {[0, 1, 2, 3].map((i) => (
      <rect key={i} x={-w / 2 - 16 + (i === 3 ? 8 : 0)} y={-74 + i * 38} width={w + 30 - (i === 3 ? 14 : 0)} height={42} rx={21} fill={['#d8d8d8', '#c9c9c9', '#b8b8b8', '#a4a4a4'][i]} stroke="#141414" strokeWidth={5} />
    ))}
    <path d={`M${w / 2 + 4} 66 Q${w / 2 + 46} 40 ${w / 2 + 34} -30`} stroke="#141414" strokeWidth={46} strokeLinecap="round" fill="none" />
    <path d={`M${w / 2 + 4} 66 Q${w / 2 + 46} 40 ${w / 2 + 34} -30`} stroke="#bdbdbd" strokeWidth={36} strokeLinecap="round" fill="none" />
  </g>
);

/** The victim: four hundred dollars, last seen in December. */
export const Chalk: React.FC = () => (
  <g fill="none" stroke="#f4f4f4" strokeLinejoin="round" strokeLinecap="round" filter="url(#chalk)">
    <path
      strokeWidth={17}
      d="M-205 -104 L205 -104 L205 -46 L318 -148 Q346 -170 364 -144 Q376 -120 350 -98 L205 32 L205 104 L118 104 L176 262 Q184 298 150 304 Q122 306 114 278 L44 104 L-46 104 L-104 214 L-46 288 Q-34 314 -60 328 Q-84 334 -98 314 L-172 222 Q-178 208 -170 196 L-122 104 L-205 104 L-205 36 L-322 112 Q-350 124 -364 98 Q-370 74 -346 60 L-205 -40 Z"
    />
    <rect x={-174} y={-76} width={348} height={152} rx={12} strokeWidth={9} />
    <text textAnchor="middle" y={45} fontFamily={F.display} fontWeight={900} fontSize={122} letterSpacing="-0.07em" fill="#f4f4f4" stroke="none">
      $400
    </text>
  </g>
);

/** The detective, from behind, with the only light he trusts. `glow` 0…1. */
export const Detective: React.FC<{glow: number; f: number}> = ({glow, f}) => (
  <g transform={`translate(0 ${Math.sin(f / 40) * 5})`}>
    <defs>
      <radialGradient id="det-glow">
        <stop offset="0" stopColor={C.lime} stopOpacity={0.55} />
        <stop offset="1" stopColor={C.lime} stopOpacity={0} />
      </radialGradient>
    </defs>
    <path d="M-330 560 Q-318 250 -190 206 Q-110 182 -92 138 L-96 60 H96 L92 138 Q110 182 190 206 Q318 250 330 560 Z" fill="#050505" />
    <path d="M-150 212 L-70 96 Q0 160 70 96 L150 212 L60 262 L0 190 L-60 262 Z" fill="#0c0c0c" stroke="#3a3a3a" strokeWidth={3} strokeLinejoin="round" />
    <ellipse cx={0} cy={48} rx={88} ry={98} fill="#050505" />
    <path d="M-104 -14 Q-124 -140 -56 -150 Q-22 -152 0 -132 Q26 -152 60 -148 Q124 -138 104 -14 Z" fill="#070707" stroke="#4a4a4a" strokeWidth={4} />
    <path d="M-214 -8 Q-150 40 0 40 Q150 40 214 -8 Q190 -22 166 -12 Q100 6 0 6 Q-100 6 -166 -12 Q-190 -22 -214 -8 Z" fill="#070707" stroke="#5a5a5a" strokeWidth={4} />
    {/* The phone in his hand, seen past his shoulder. */}
    <g transform="translate(286 172) rotate(9)" opacity={clamp01(glow * 2)}>
      <circle r={300} fill="url(#det-glow)" opacity={glow} />
      <rect x={-64} y={-128} width={128} height={256} rx={22} fill="#060606" stroke="#5a5a5a" strokeWidth={4} />
      <rect x={-54} y={-118} width={108} height={236} rx={15} fill={C.lime} opacity={glow} />
      <path d={LOGO_PATH} fill="#0b0f0c" opacity={glow} transform="translate(-46 -46) scale(0.09)" />
    </g>
    <path d="M330 560 Q318 380 296 300 Q300 262 344 268 Q380 276 372 320 Q356 420 380 560 Z" fill="#050505" />
    <path d="M206 -6 Q150 34 40 39 M96 60 Q92 120 108 160 M196 210 Q262 232 292 300" stroke={C.lime} strokeOpacity={glow * 0.8} strokeWidth={6} strokeLinecap="round" fill="none" />
  </g>
);
