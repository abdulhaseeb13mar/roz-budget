import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {Icon} from '../../app/ui';
import {clamp01, lerp, rnd, shake, spr, tw, E} from '../../lib/anim';
import {Shade} from '../../lib/stage';
import {Rise} from '../../lib/type';
import {C, F} from '../../theme';
import {AdButton} from '../shared/AdButton';
import {POP_TIMES, S, T} from './timeline';

const Close: React.FC<{dark?: boolean; size?: number}> = ({dark, size = 26}) => (
  <div style={{position: 'absolute', right: 18, top: 18, width: size, height: size, borderRadius: '50%', display: 'grid', placeItems: 'center', background: dark ? 'rgba(255,255,255,.22)' : 'rgba(0,0,0,.16)'}}>
    <Icon name="close" size={size * 0.72} color={dark ? '#fff' : '#555'} />
  </div>
);
const box = (bg: string, w: number, h: number, extra: React.CSSProperties = {}): React.CSSProperties => ({
  width: w,
  height: h,
  boxSizing: 'border-box',
  borderRadius: 34,
  background: bg,
  padding: 40,
  position: 'relative',
  display: 'flex',
  flexDirection: 'column',
  alignItems: 'center',
  justifyContent: 'center',
  gap: 20,
  fontFamily: F.app,
  textAlign: 'center',
  overflow: 'hidden',
  boxShadow: '0 0 0 1.5px rgba(255,255,255,.12)',
  ...extra,
});

const Video: React.FC<{left: number}> = ({left}) => (
  <div style={box('linear-gradient(150deg,#5b2bd9,#d8349b 70%,#ff8a3c)', 860, 560, {color: '#fff'})}>
    <div style={{position: 'absolute', left: 24, top: 22, background: '#ffd426', color: '#111', fontWeight: 800, fontSize: 30, borderRadius: 8, padding: '4px 14px'}}>Ad · 0:{String(left).padStart(2, '0')}</div>
    <div style={{width: 168, height: 168, borderRadius: '50%', background: 'rgba(255,255,255,.94)', display: 'grid', placeItems: 'center'}}>
      <svg width={84} height={84} viewBox="0 0 24 24">
        <path d="M7 4.5v15l12.5-7.5z" fill="#5b2bd9" />
      </svg>
    </div>
    <div style={{fontSize: 46, fontWeight: 800}}>Watch to add your expense</div>
    <div style={{position: 'absolute', right: 0, bottom: 34, background: 'rgba(0,0,0,.62)', fontSize: 34, fontWeight: 600, padding: '16px 26px'}}>You can skip in {left}s</div>
    <div style={{position: 'absolute', left: 0, bottom: 0, height: 10, width: `${(1 - left / 30) * 100}%`, background: '#ffd426'}} />
  </div>
);
const Pro = (
  <div style={box('linear-gradient(170deg,#2a1b55,#120a2b)', 720, 620, {color: '#fff', gap: 16})}>
    <Close dark />
    <svg width={130} height={100} viewBox="0 0 130 100">
      <path d="M10 88 L2 22 L38 50 L65 6 L92 50 L128 22 L120 88 Z" fill="#ffc83d" />
    </svg>
    <div style={{fontSize: 64, fontWeight: 900}}>Go Premium</div>
    <div style={{fontSize: 38, opacity: 0.82, lineHeight: 1.3}}>
      Charts, export and
      <br />
      your 4th category
    </div>
    <AdButton bg="#ffc83d" color="#1a1030">
      $9.99 / month
    </AdButton>
  </div>
);
const Trial = (
  <div style={box('#fff', 780, 440, {color: '#15181f'})}>
    <Close />
    <div style={{fontSize: 56, fontWeight: 900, lineHeight: 1.12}}>
      Your free trial
      <br />
      has ended
    </div>
    <AdButton bg="#1a73e8">Add a card to continue</AdButton>
  </div>
);
const Track = (
  <div style={box('#f2f2f7', 700, 500, {color: '#111', padding: 0, gap: 0, justifyContent: 'space-between'})}>
    <div style={{padding: '46px 50px 10px'}}>
      <div style={{fontSize: 46, fontWeight: 800, lineHeight: 1.18}}>Allow “Budget app” to track you?</div>
      <div style={{fontSize: 33, marginTop: 18, lineHeight: 1.3, color: '#444'}}>Your spending will be shared with 847 partners.</div>
    </div>
    <div style={{width: '100%', borderTop: '2px solid #d3d3da', color: '#0a7aff', fontSize: 42, fontWeight: 700, padding: '26px 0'}}>Allow</div>
  </div>
);
const Sale = (
  <div style={box('repeating-linear-gradient(45deg,#e6203a 0 44px,#cf1530 44px 88px)', 820, 380, {color: '#fff', gap: 6})}>
    <Close dark size={22} />
    <div style={{fontSize: 44, fontWeight: 800}}>TODAY ONLY</div>
    <div style={{fontSize: 146, fontWeight: 900, lineHeight: 0.95, letterSpacing: '-0.04em'}}>70% OFF</div>
    <div style={{fontSize: 36, fontWeight: 600}}>Lifetime* plan *12 months</div>
  </div>
);
const Limit = (
  <div style={box('#fff7e6', 760, 400, {color: '#4a2c00'})}>
    <Close />
    <Icon name="warning" size={92} color="#f29900" />
    <div style={{fontSize: 50, fontWeight: 900, lineHeight: 1.15}}>3 of 3 free expenses used today</div>
    <AdButton bg="#f29900" size={34}>
      Watch an ad for +1
    </AdButton>
  </div>
);
const Rate = (
  <div style={box('#ffffff', 660, 350, {color: '#15181f'})}>
    <Close />
    <div style={{fontSize: 52, fontWeight: 900}}>Enjoying the ads?</div>
    <svg width={470} height={86} viewBox="0 0 470 86">
      {[0, 1, 2, 3, 4].map((i) => (
        <path key={i} transform={`translate(${i * 96} 0)`} d="M43 4 L54 31 L83 33 L61 52 L68 80 L43 64 L18 80 L25 52 L3 33 L32 31 Z" fill={i < 1 ? '#ffb400' : '#d9dce3'} />
      ))}
    </svg>
    <div style={{fontSize: 34, color: '#5b6478'}}>Rate us to continue</div>
  </div>
);
const Game = (
  <div style={box('linear-gradient(180deg,#19c3ff,#0a62d0)', 700, 540, {color: '#fff', gap: 24})}>
    <div style={{fontSize: 52, fontWeight: 900}}>Only 1% can solve this!</div>
    <div style={{display: 'flex', gap: 26}}>
      {[['#ff3d6e', '#ffd426'], ['#38e07b', '#ff3d6e'], ['#ffd426', '#38e07b'], ['#ff3d6e', '#38e07b']].map((c, i) => (
        <div key={i} style={{width: 88, height: 210, borderRadius: '14px 14px 44px 44px', border: '7px solid rgba(255,255,255,.85)', overflow: 'hidden', display: 'flex', flexDirection: 'column', justifyContent: 'flex-end'}}>
          <div style={{height: 78, background: c[0]}} />
          <div style={{height: 88, background: c[1]}} />
        </div>
      ))}
    </div>
    <AdButton bg="#38e07b" color="#053b1b" size={44}>
      PLAY NOW
    </AdButton>
  </div>
);
const Offer = (
  <div style={box('linear-gradient(160deg,#ff7a18,#ff2d78)', 640, 380, {color: '#fff'})}>
    <Close dark size={20} />
    <div style={{fontSize: 60, fontWeight: 900, lineHeight: 1.05}}>Get a loan in 5 minutes!</div>
    <AdButton bg="#fff" color="#e0205f">
      APPLY
    </AdButton>
  </div>
);

type Pop = {x: number; y: number; r: number; at: number; s?: number; el: (f: number) => React.ReactNode};

const pops = (): Pop[] => {
  const a = POP_TIMES[0];
  const left = (f: number) => Math.max(26, 30 - Math.floor((f - a) / 34));
  const list: Omit<Pop, 'at'>[] = [
    {x: 540, y: 980, r: -1.5, el: (f) => <Video left={left(f)} />},
    {x: 380, y: 1420, r: 4, el: () => Limit},
    {x: 640, y: 560, r: -4, el: () => Trial},
    {x: 420, y: 1010, r: 3, el: () => Pro},
    {x: 700, y: 1480, r: -5, el: () => Offer},
    {x: 560, y: 260, r: 3.5, el: () => Sale},
    {x: 690, y: 960, r: -3, el: () => Track},
    {x: 330, y: 640, r: 5, el: () => Game},
    {x: 520, y: 1650, r: -2.5, el: () => Sale},
    {x: 700, y: 330, r: 5.5, el: () => Limit},
    {x: 340, y: 1290, r: -4, el: () => Rate},
    {x: 610, y: 820, r: 2, s: 1.06, el: () => Pro},
    {x: 500, y: 1240, r: -3.5, s: 1.08, el: (f) => <Video left={left(f)} />},
  ];
  const times = POP_TIMES;
  return list.map((p, i) => ({...p, at: times[i]}));
};
export const POPS = pops();
export const LAST_POP = POPS[POPS.length - 1].at;

/** The pile itself, reused as the pane of glass that breaks. */
export const Pile: React.FC<{frame: number}> = ({frame: f}) => {
  const hits = POPS.filter((p) => f >= p.at);
  const [sx, sy] = hits.length ? shake(f, hits[hits.length - 1].at, 12 + hits.length, 9) : [0, 0];
  const zoom = 1 + tw(f, POPS[0].at, LAST_POP + 30, 0, 0.055, E.linear);
  return (
    <AbsoluteFill style={{transform: `translate(${sx}px, ${sy}px) scale(${zoom})`}}>
      {hits.map((p, i) => {
        const s = spr(f, p.at, 'pop');
        const buried = clamp01((hits.length - 1 - i) / 9);
        return (
          <div
            key={i}
            style={{
              position: 'absolute',
              left: p.x,
              top: p.y,
              transform: `translate(-50%, -50%) rotate(${p.r + (1 - s) * (rnd(i) > 0.5 ? 16 : -16)}deg) scale(${lerp(0.35, p.s ?? 1, s)})`,
              opacity: clamp01(s * 5),
              filter: buried > 0.05 ? `brightness(${1 - buried * 0.32})` : undefined,
            }}
          >
            <Shade color="rgba(0,0,0,.6)" blur={80} y={34} radius={34} />
            {p.el(f)}
          </div>
        );
      })}
    </AbsoluteFill>
  );
};

/** The line itself, slapped over the mess for everyone who watches without sound. */
const Slap: React.FC<{top: number; size: number; words: string[]}> = ({top, size, words}) => {
  const f = useCurrentFrame();
  return (
    <div style={{position: 'absolute', top, left: 0, right: 0, display: 'flex', justifyContent: 'center', transform: 'rotate(-3deg)', fontFamily: F.display, fontWeight: 900, fontSize: size, letterSpacing: '-0.05em', lineHeight: 1}}>
      {words.map((w) => {
        const s = spr(f, S.at('ads', w) - 3, 'snap');
        return (
          <span key={w} style={{background: '#000', color: '#fff', padding: '0.12em 0.16em 0.2em', margin: '0 -0.02em', transform: `scale(${lerp(1.5, 1, s)})`, opacity: clamp01(s * 4), whiteSpace: 'nowrap'}}>
            {w}
          </span>
        );
      })}
    </div>
  );
};

export const S3Ads: React.FC = () => {
  const f = useCurrentFrame();
  const enter = tw(f, T.adsIn, T.adsIn + 14, 0, 1, E.out);
  return (
    <AbsoluteFill>
      <AbsoluteFill style={{background: '#0a0b0f', opacity: enter}} />
      <AbsoluteFill style={{opacity: enter, background: 'radial-gradient(80% 46% at 50% 50%, rgba(120,140,190,.20), rgba(9,10,13,0))'}} />
      <div style={{position: 'absolute', top: 690, left: 0, right: 0}}>
        <Rise size={96} words={['Or', "it's"].map((w) => ({text: w, at: S.at('ads', w) - 3}))} />
        <Rise size={250} weight={900} color={C.text} tracking={-0.055} lineHeight={1.1} words={[{text: 'free,', at: S.at('ads', 'free') - 3}]} />
      </div>
      <Pile frame={f} />
      <Slap top={1130} size={92} words={['and', 'you', 'pay']} />
      <Slap top={1244} size={190} words={['in', 'ads.']} />
    </AbsoluteFill>
  );
};
