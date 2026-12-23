import React from 'react';
import {C, F, W} from '../../theme';
import {E, clamp01, lerp, spr, tw} from '../../lib/anim';
import {LOGO_PARTS, LogoTile} from '../../lib/stage';
import {AdButton} from '../shared/AdButton';

export type Msg = {
  id: string;
  who: 'app' | 'you' | 'day';
  /** The frame it is sent. */
  at: number;
  /** Its height in px, so that the others know how far to move. */
  h: number;
  /** Three dots are shown from here until `at`. */
  dots?: number;
  body: (f: number) => React.ReactNode;
};

const FONT: React.CSSProperties = {fontFamily: F.app, fontWeight: 500, fontSize: 60, lineHeight: '70px', letterSpacing: '-0.012em', whiteSpace: 'pre'};
export const PAD = 31;
export const lines = (n: number) => n * 70 + PAD * 2;

/** What you say: pale until there is someone else, then lime. */
export const You: React.FC<{lime?: boolean; bold?: boolean; children: React.ReactNode}> = ({lime = false, bold = false, children}) => (
  <div style={{...FONT, fontWeight: bold ? 700 : 500, background: lime ? C.lime : '#ECE9F5', color: lime ? C.onLime : '#171126', padding: `${PAD}px 44px`, borderRadius: '54px 54px 16px 54px'}}>{children}</div>
);

export const App: React.FC<{children: React.ReactNode; style?: React.CSSProperties}> = ({children, style}) => (
  <div style={{...FONT, background: '#3B2C63', color: '#fff', padding: `${PAD}px 44px`, borderRadius: '54px 54px 54px 16px', ...style}}>{children}</div>
);

const Dots: React.FC<{f: number}> = ({f}) => (
  <div style={{background: '#3B2C63', borderRadius: '54px 54px 54px 16px', height: 108, padding: '0 40px', display: 'flex', gap: 16, alignItems: 'center'}}>
    {[0, 1, 2].map((i) => (
      <div key={i} style={{width: 24, height: 24, borderRadius: 12, background: '#CFC4F2', opacity: 0.45 + 0.55 * Math.max(0, Math.sin(f / 4.2 - i * 0.9)), transform: `translateY(${-Math.max(0, Math.sin(f / 4.2 - i * 0.9)) * 12}px)`}} />
    ))}
  </div>
);

const Tube: React.FC<{a: string; b: string; fill: number}> = ({a, b, fill}) => (
  <div style={{width: 62, height: 132, borderRadius: '10px 10px 32px 32px', border: '5px solid rgba(255,255,255,.92)', boxSizing: 'border-box', overflow: 'hidden', display: 'flex', flexDirection: 'column', justifyContent: 'flex-end'}}>
    <div style={{height: 48 * fill, background: a}} />
    <div style={{height: 54, background: b}} />
  </div>
);

/** It cannot help itself. */
export const AdCard: React.FC<{f: number}> = ({f}) => (
  <div style={{width: 690, height: 330, borderRadius: 40, overflow: 'hidden', position: 'relative', background: 'linear-gradient(180deg,#19c3ff,#0a62d0)', fontFamily: F.app, color: '#fff'}}>
    <div style={{position: 'absolute', left: 26, top: 24, background: '#ffd426', color: '#111', fontWeight: 800, fontSize: 32, borderRadius: 10, padding: '5px 14px'}}>Ad</div>
    <div style={{position: 'absolute', top: 24, left: 110, right: 0, fontSize: 48, fontWeight: 900, letterSpacing: '-0.02em', whiteSpace: 'nowrap'}}>Only 1% can solve this!</div>
    <div style={{position: 'absolute', left: 44, top: 134, display: 'flex', gap: 20}}>
      {[['#ff3d6e', '#ffd426'], ['#38e07b', '#ff3d6e'], ['#ffd426', '#38e07b']].map((c, i) => (
        <div key={i} style={{transform: `translateY(${-Math.max(0, Math.sin(f / 9 - i * 1.3)) * 20}px) rotate(${Math.sin(f / 9 - i * 1.3) * 6}deg)`}}>
          <Tube a={c[0]} b={c[1]} fill={0.6 + 0.4 * Math.sin(f / 14 + i)} />
        </div>
      ))}
    </div>
    <div style={{position: 'absolute', right: 36, top: 160, transform: `scale(${1 + 0.05 * Math.sin(f / 3.5)})`}}>
      <AdButton bg="#38e07b" color="#053b1b" size={46}>
        PLAY NOW
      </AdButton>
    </div>
  </div>
);

/** A peace offering, with small print. */
export const Coupon: React.FC<{f: number; at: number}> = ({f, at}) => {
  const left = Math.max(0, 599 - Math.floor((f - at) / 6));
  const shine = ((f - at) * 26) % 1500;
  return (
    <div style={{width: 716, height: 300, position: 'relative', color: '#3a0a2c', fontFamily: F.app}}>
      <div style={{position: 'absolute', inset: 0, background: 'linear-gradient(120deg,#ffd426,#ffb01f 55%,#ff7a45)', WebkitMask: 'radial-gradient(circle 34px at 0 50%, #0000 98%, #000) 0 0/51% 100% no-repeat, radial-gradient(circle 34px at 100% 50%, #0000 98%, #000) 100% 0/51% 100% no-repeat', borderRadius: 34, overflow: 'hidden'}}>
        <div style={{position: 'absolute', top: -60, bottom: -60, width: 90, left: shine - 300, background: 'rgba(255,255,255,.55)', transform: 'rotate(18deg)', filter: 'blur(8px)'}} />
      </div>
      <div style={{position: 'absolute', left: 64, top: 22, fontSize: 148, lineHeight: '150px', fontWeight: 900, letterSpacing: '-0.055em', whiteSpace: 'nowrap'}}>70% OFF</div>
      <div style={{position: 'absolute', left: 68, top: 180, fontSize: 44, fontWeight: 800, whiteSpace: 'nowrap', fontVariantNumeric: 'tabular-nums'}}>
        Ends in 00:0{Math.floor(left / 60)}:{String(left % 60).padStart(2, '0')}
      </div>
      <div style={{position: 'absolute', left: 68, top: 238, fontSize: 27, fontWeight: 600, opacity: 0.8, whiteSpace: 'nowrap'}}>First month only. Then $9.99/month, forever.</div>
    </div>
  );
};

/** The apology is a premium feature. */
export const Locked: React.FC<{f: number; at: number}> = ({f, at}) => (
  <div style={{width: 760, height: 356, borderRadius: '54px 54px 54px 16px', background: '#3B2C63', position: 'relative', overflow: 'hidden', fontFamily: F.app}}>
    <div style={{...FONT, color: '#fff', padding: `${PAD}px 44px`, filter: 'blur(13px)', opacity: 0.85}}>{'I am so sorry. For the\nads, the pop-ups, the\nfake countdowns and all'}</div>
    <div style={{position: 'absolute', inset: 0, display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', gap: 24}}>
      <svg width={92} height={104} viewBox="0 0 92 104" style={{transform: `rotate(${Math.sin((f - at) / 3) * 11 * Math.exp(-Math.max(0, f - at - 8) / 16)}deg)`}}>
        <path d="M24 46 V30 a22 22 0 0 1 44 0 V46" fill="none" stroke="#ffd426" strokeWidth={12} />
        <rect x={8} y={44} width={76} height={56} rx={14} fill="#ffd426" />
        <circle cx={46} cy={68} r={8} fill="#3B2C63" />
        <rect x={42.5} y={70} width={7} height={16} rx={3} fill="#3B2C63" />
      </svg>
      <div style={{transform: `scale(${1 + 0.035 * Math.sin(f / 4)})`}}>
        <AdButton bg="#ffd426" color="#2a1246" size={44}>
          Upgrade to read · $9.99
        </AdButton>
      </div>
    </div>
  </div>
);

/** Someone else, with their picture. */
export const NewName: React.FC<{f: number; at: number}> = ({f, at}) => (
  <div style={{background: C.lime, color: C.onLime, borderRadius: '64px 64px 16px 64px', padding: '34px 60px 38px 38px', display: 'flex', alignItems: 'center', gap: 34, fontFamily: F.display, fontWeight: 900, fontSize: 132, letterSpacing: '-0.055em', lineHeight: 1}}>
    <LogoTile size={150} parts={LOGO_PARTS} notes={tw(f, at + 3, at + 18, 0, 1, E.out)} back={tw(f, at + 6, at + 22, 0, 1, E.out)} coin={spr(f, at + 13, 'wobble')} />
    Roz.
  </div>
);

/** The conversation, newest at the bottom. Every message pushes the older ones up. */
export const Thread: React.FC<{f: number; msgs: Msg[]; bottom: number; top: number; left: number; right: number}> = ({f, msgs, bottom, top, left, right}) => {
  // How much room the messages below each one take, from the newest up.
  const rows: React.ReactNode[] = [];
  let y = bottom;
  for (const m of [...msgs].reverse()) {
    const dots = m.dots !== undefined && f >= m.dots && f < m.at;
    if (f < m.at && !dots) continue;
    const since = dots ? m.dots! : m.at;
    const grown = since <= 0 ? 1 : spr(f, since, 'snap');
    const from = dots || m.dots === undefined ? 0 : 108 + 20;
    const room = dots ? (108 + 20) * grown : lerp(from, m.h + 20, m.at <= 0 ? 1 : spr(f, m.at, 'snap'));
    const pop = since <= 0 ? 1 : dots ? grown : spr(f, m.at, 'pop');
    y -= room;
    const fade = clamp01((y + room - top) / 120);
    if (fade <= 0) break;
    const mine = m.who === 'you';
    // What you send flies out of the box you typed it in; what you get comes up from behind it.
    rows.push(
      <div key={m.id} style={{position: 'absolute', top: y, left, right, display: 'flex', justifyContent: m.who === 'day' ? 'center' : mine ? 'flex-end' : 'flex-start', opacity: clamp01(pop * 3), clipPath: mine ? undefined : `inset(-200px -200px ${Math.max(0, y + (dots ? 108 : m.h) - bottom)}px -200px)`}}>
        <div style={{transform: `scale(${lerp(0.55, 1, pop)})`, transformOrigin: `${mine ? 100 : 0}% 100%`}}>{dots ? <Dots f={f} /> : m.body(f)}</div>
      </div>,
    );
  }
  return <div style={{position: 'absolute', inset: 0, WebkitMaskImage: `linear-gradient(to bottom, transparent ${top - 10}px, #000 ${top + 90}px)`}}>{rows}</div>;
};

/** A little label stuck on the old app: every trick it tries leaves one behind. */
export const Sticker: React.FC<{f: number; at: number; off: number; x: number; y: number; r: number; bg: string; color?: string; text: string; size?: number}> = ({f, at, off, x, y, r, bg, color = '#fff', text, size = 40}) => {
  if (f < at) return null;
  const s = spr(f, at, 'pop');
  const k = Math.max(0, f - off);
  const swing = off < f ? Math.sin(Math.min(1, k / 7) * Math.PI * 0.5) * 24 : 0;
  const drop = Math.max(0, k - 5);
  return (
    <g transform={`translate(${x + drop * (x > 0 ? 5 : -5)} ${y + drop * drop * 1.5 - Math.min(drop, 6) * 5}) rotate(${r + swing + drop * (x > 0 ? 7 : -7)}) scale(${lerp(2, 1, s)})`} opacity={clamp01(s * 3)}>
      <rect x={-(text.length * size * 0.33 + 16)} y={-size * 0.72} width={text.length * size * 0.66 + 32} height={size * 1.44} rx={12} fill={bg} stroke="rgba(0,0,0,.18)" strokeWidth={3} />
      <text x={0} y={size * 0.36} textAnchor="middle" fontFamily={F.app} fontWeight={900} fontSize={size} fill={color}>
        {text}
      </text>
    </g>
  );
};

export const Pin: React.FC<{size: number; color: string}> = ({size, color}) => (
  <svg width={size} height={size} viewBox="0 0 24 24" style={{display: 'block'}}>
    <path d="M12 2a7.500 7.500 0 0 0-7.500 7.500C4.500 15 12 22 12 22s7.500-7 7.500-12.500A7.500 7.500 0 0 0 12 2zm0 10.200a2.700 2.700 0 1 1 0-5.400 2.700 2.700 0 0 1 0 5.400z" fill={color} />
  </svg>
);

/** One last request. */
export const RateMe: React.FC<{f: number; at: number}> = ({f, at}) => {
  const s = spr(f, at, 'pop');
  if (f < at) return null;
  return (
    <div style={{position: 'absolute', left: 120, top: 780, width: 800, boxSizing: 'border-box', background: '#fff', borderRadius: 56, padding: '52px 40px 46px', textAlign: 'center', fontFamily: F.app, color: '#171126', transform: `scale(${lerp(0.6, 1, s)})`, opacity: clamp01(s * 3), boxShadow: '0 40px 120px rgba(0,0,0,.55)'}}>
      <div style={{fontSize: 62, fontWeight: 800, letterSpacing: '-0.025em', whiteSpace: 'nowrap'}}>Enjoying this breakup?</div>
      <div style={{display: 'flex', justifyContent: 'center', gap: 16, margin: '30px 0 34px'}}>
        {[0, 1, 2, 3, 4].map((i) => (
          <svg key={i} width={96} height={96} viewBox="0 0 24 24" style={{transform: `scale(${spr(f, at + 6 + i * 3, 'pop')})`}}>
            <path d="M12 1.800l3.100 6.500 7.100 0.900-5.200 4.900 1.300 7.100L12 17.700l-6.300 3.500 1.300-7.100L1.800 9.200l7.100-0.900z" fill="#ffb01f" />
          </svg>
        ))}
      </div>
      <AdButton bg="#7c4dff" size={48}>
        Rate us 5 stars
      </AdButton>
    </div>
  );
};

/** Where you type. `texts` are the messages you send, with the frame each one goes. */
export const Composer: React.FC<{f: number; texts: [text: string, sent: number][]; lime: number; top: number}> = ({f, texts, lime, top}) => {
  const next = texts.find(([, sent]) => f < sent);
  const last = [...texts].reverse().find(([, sent]) => f >= sent);
  const typed = next ? next[0].slice(0, Math.max(0, Math.floor(next[0].length - (next[1] - 7 - f) / 1.7))) : '';
  const tap = last ? Math.exp(-(f - last[1]) / 5) : 0;
  const ready = typed.length > 0 || tap > 0.3;
  return (
    <div style={{position: 'absolute', left: 64, right: W - 976, top, height: 122, display: 'flex', gap: 22, alignItems: 'center'}}>
      <div style={{flex: 1, height: 122, borderRadius: 61, border: '3px solid rgba(255,255,255,.17)', background: 'rgba(255,255,255,.06)', boxSizing: 'border-box', display: 'flex', alignItems: 'center', padding: '0 44px', fontFamily: F.app, fontSize: 50, color: typed ? '#fff' : 'rgba(255,255,255,.4)', whiteSpace: 'pre', overflow: 'hidden'}}>
        {typed || 'Message'}
        {typed ? <div style={{width: 5, height: 60, marginLeft: 4, background: C.lime, opacity: 0.35 + 0.65 * lime, borderRadius: 3}} /> : null}
      </div>
      <div style={{width: 122, height: 122, borderRadius: 61, background: lime > 0.5 ? C.lime : '#ECE9F5', opacity: ready ? 1 : 0.28, display: 'grid', placeItems: 'center', transform: `scale(${1 - tap * 0.16})`}}>
        <svg width={58} height={58} viewBox="0 0 24 24">
          <path d="M12 3.500v17M12 3.500l-7 7M12 3.500l7 7" stroke={C.onLime} strokeWidth={3.200} strokeLinecap="round" strokeLinejoin="round" fill="none" />
        </svg>
      </div>
    </div>
  );
};
