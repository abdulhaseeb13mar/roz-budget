import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {Home, Icon, SLICES} from '../../app/ui';
import {Bubble} from '../../gl/Bubble';
import {Phone3D} from '../../gl/Phone3D';
import {E, clamp01, lerp, rnd, spr, tw} from '../../lib/anim';
import {DarkStage} from '../../lib/stage';
import {Rise} from '../../lib/type';
import {C, F, H, W} from '../../theme';
import {TODAY} from './S6Tap';
import {GIVE, HITS, S, T} from './timeline';

const EYE = 'M480-320q75 0 127.5-52.5T660-500q0-75-52.5-127.5T480-680q-75 0-127.5 52.5T300-500q0 75 52.5 127.5T480-320Zm0-72q-45 0-76.5-31.5T372-500q0-45 31.5-76.5T480-608q45 0 76.5 31.5T588-500q0 45-31.5 76.5T480-392Zm0 192q-146 0-266-81.5T40-500q54-137 174-218.5T480-800q146 0 266 81.5T920-500q-54 137-174 218.5T480-200Z';
const PIN = 'M480-480q33 0 56.5-23.5T560-560q0-33-23.5-56.5T480-640q-33 0-56.5 23.5T400-560q0 33 23.5 56.5T480-480Zm0 400Q319-217 239.5-334.500T160-552q0-150 96.500-239T480-880q127 0 223.500 89T800-552q0 100-79.500 217.500T480-80Z';

const Form: React.FC = () => (
  <div style={{width: 430, borderRadius: 36, background: '#fff', padding: '34px 36px', boxSizing: 'border-box', fontFamily: F.app, color: '#15181f', boxShadow: '0 30px 80px rgba(0,0,0,.55)'}}>
    <div style={{fontSize: 40, fontWeight: 800, marginBottom: 22}}>Create account</div>
    {['Email', 'Password'].map((x) => (
      <div key={x} style={{height: 72, borderRadius: 16, border: '3px solid #cfd4de', marginBottom: 18, display: 'flex', alignItems: 'center', padding: '0 22px', fontSize: 30, color: '#7b8497'}}>
        {x}
      </div>
    ))}
    <div style={{height: 78, borderRadius: 18, background: '#1a73e8', color: '#fff', fontSize: 32, fontWeight: 700, display: 'grid', placeItems: 'center'}}>Sign up</div>
  </div>
);
const Tag: React.FC<{path: string; label: string; bg: string}> = ({path, label, bg}) => (
  <div style={{display: 'flex', alignItems: 'center', gap: 16, background: bg, borderRadius: 999, padding: '20px 34px 20px 22px', fontFamily: F.app, fontWeight: 800, fontSize: 40, color: '#fff', whiteSpace: 'nowrap', boxShadow: '0 24px 60px rgba(0,0,0,.5)'}}>
    <svg width={66} height={66} viewBox="0 -960 960 960">
      <path d={path} fill="#fff" />
    </svg>
    {label}
  </div>
);

/** Nothing gets in, but you can take everything out. */
const Export: React.FC = () => (
  <div style={{display: 'flex', alignItems: 'center', gap: 30, background: C.surfaceAlt, border: `4px solid ${C.lime}`, borderRadius: 52, padding: '26px 46px 26px 28px', whiteSpace: 'nowrap', boxShadow: '0 44px 120px rgba(0,0,0,.72), 0 0 100px rgba(185,243,74,.30)'}}>
    <div style={{width: 122, height: 122, borderRadius: 34, background: C.lime, display: 'grid', placeItems: 'center'}}>
      <Icon name="ios_share" size={80} color={C.onLime} />
    </div>
    <div>
      <div style={{fontFamily: F.display, fontWeight: 800, fontSize: 54, letterSpacing: '-0.045em', lineHeight: 1.15, color: C.text}}>Take it anywhere</div>
      <div style={{fontFamily: F.app, fontWeight: 500, fontSize: 40, lineHeight: 1.25, color: C.lime}}>Export as CSV</div>
    </div>
  </div>
);

type Hit = {at: number; angle: number; spin: number; s: number; el: React.ReactNode};

/** Where on the bubble an intruder is stopped, as a share of its radii. */
const TOUCH = {x: 0.8, y: 0.66};

/** Everything that wants in bounces off. */
export const S8Yours: React.FC = () => {
  const f = useCurrentFrame();
  const tracking = S.at('yours', 'tracking');
  const data = S.at('yours', 'Your');
  const its = S.at('yours', "It's");
  const hits: Hit[] = [
    {at: HITS[0], angle: Math.PI * 0.82, spin: -26, s: 1, el: <Form />},
    {at: HITS[1], angle: -0.42, spin: 24, s: 1, el: <Tag path={EYE} label="Tracker" bg="#e6203a" />},
    {at: HITS[2], angle: Math.PI * 1.02, spin: -28, s: 1, el: <Tag path={PIN} label="Location" bg="#7b3fe4" />},
    {at: HITS[3], angle: 0.62, spin: 22, s: 1, el: <Tag path={EYE} label="Ad ID" bg="#ff7a18" />},
  ];
  const inn = spr(f, T.yoursIn, 'soft');
  const close = tw(f, data - 6, its + 6, 0, 1, E.inOut);
  const own = spr(f, its - 2, 'pop');
  const give = spr(f, GIVE, 'pop');
  const morph = tw(f, T.endIn - 20, T.endIn - 4, 0, 1, E.inOut);
  const burst = tw(f, T.endIn - 6, T.endIn + 6, 0, 1, E.in);

  const cx = W / 2;
  const cy = lerp(1120, 1090, close);
  const RX = 352;
  const RY = 610;
  const rx = lerp(lerp(0, RX + close * 26 + own * 14, inn), 150, morph) + burst * 1500;
  const ry = lerp(lerp(0, RY + close * 30 + own * 18, inn), 150, morph) + burst * 1500;
  const dents = hits
    .map((h) => ({angle: Math.atan2(Math.sin(h.angle) * TOUCH.y, Math.cos(h.angle) * TOUCH.x), strength: f < h.at ? 0 : 0.10 * Math.exp(-(f - h.at) / 9) * Math.cos((f - h.at) / 3.4)}))
    .slice(0, 4);

  return (
    <DarkStage glowY={57} glow={1 + own * 1.2}>
      {/* The expenses themselves, as motes that never leave the bubble. */}
      <AbsoluteFill style={{opacity: clamp01(inn * 1.4 - 0.3) * (1 - morph)}}>
        {Array.from({length: 34}, (_, i) => {
          const s = SLICES[i % SLICES.length];
          const a = rnd(i) * 6.28 + (f / 60) * (0.5 + rnd(i + 9) * 0.7) * (i % 2 ? 1 : -1);
          const k = 0.74 + rnd(i + 20) * 0.17;
          const r = 5 + rnd(i + 40) * 8;
          return <div key={i} style={{position: 'absolute', left: cx + Math.cos(a) * rx * k - r, top: cy + Math.sin(a) * ry * k - r, width: 2 * r, height: 2 * r, borderRadius: '50%', background: s.color, boxShadow: `0 0 ${r * 2}px ${s.color}`}} />;
        })}
      </AbsoluteFill>

      {morph < 1 ? (
        <Phone3D width={W} height={H} x={cx} y={cy + 6} scale={lerp(0.6, 1.0, inn) * lerp(1, 1.06, close) * (1 - morph * 0.94)} yaw={lerp(1.5, 0, inn) + Math.sin((f - T.yoursIn) / 46) * 0.26 * (1 - own * 0.8)} pitch={0.06} roll={Math.sin((f - T.yoursIn) / 60) * 0.03} sheen={f * 0.003} glow={0.10 + own * 0.12} style={{position: 'absolute', inset: 0}}>
          <Home total={3826.7} slices={SLICES} rows={TODAY} />
        </Phone3D>
      ) : null}

      <Bubble width={W} height={H} x={cx} y={cy} rx={Math.max(4, rx)} ry={Math.max(4, ry)} time={f / 60} wobble={0.012 * (1 - morph)} solid={morph} hits={dents} style={{position: 'absolute', inset: 0}} />

      {hits.map((h, i) => {
        // Thrown from beside the camera at the glass, then straight back where it came from.
        const from = h.at - 17;
        if (f < from || f > h.at + 34) return null;
        const ex = Math.cos(h.angle);
        const ey = Math.sin(h.angle);
        const px = cx + ex * RX * TOUCH.x;
        const py = cy + ey * RY * TOUCH.y;
        const t = clamp01((f - from) / 17);
        const b = clamp01((f - h.at - 2) / 30);
        const k = f < h.at ? t * t * t : 1;
        const x = f < h.at ? lerp(cx + ex * 1050, px, k) : px + ex * E.outSoft(b) * 1000;
        const y = f < h.at ? lerp(cy + ey * 900 + 260, py, k) : py + ey * E.outSoft(b) * 460 + b * b * 900;
        const size = h.s * (f < h.at ? lerp(1.9, 1, k) : 1 + E.outSoft(b) * 0.7);
        const squash = f >= h.at ? Math.exp(-(f - h.at) / 4) * 0.26 : 0;
        return (
          <div key={i} style={{position: 'absolute', left: x, top: y, transform: `translate(-50%, -50%) rotate(${f < h.at ? (1 - k) * h.spin : b * h.spin * 3.4}deg) scale(${(1 - squash) * size}, ${(1 + squash * 0.5) * size})`}}>
            {h.el}
          </div>
        );
      })}

      {give > 0 && morph < 1 ? (
        <div style={{position: 'absolute', left: cx, top: lerp(lerp(cy + 40, 1372, give), cy, morph), transform: `translate(-50%, -50%) rotate(${lerp(-16, -3, give)}deg) scale(${lerp(0.15, 1, give) * (1 - morph * 0.9)})`, opacity: clamp01(give * 4) * (1 - morph)}}>
          <Export />
        </div>
      ) : null}

      <div style={{position: 'absolute', top: 236, left: 0, right: 0, opacity: 1 - morph}}>
        <Rise size={104} weight={800} out={S.at('yours', 'No', 1) - 12} words={['No', 'account.'].map((w) => ({text: w, at: S.at('yours', w) - 3}))} />
      </div>
      <div style={{position: 'absolute', top: 236, left: 0, right: 0}}>
        <Rise size={104} weight={800} out={data - 12} words={[{text: 'No', at: S.at('yours', 'No', 1) - 3}, {text: 'tracking.', at: tracking - 3}]} />
      </div>
      <div style={{position: 'absolute', top: 204, left: 0, right: 0}}>
        <Rise size={76} out={its - 12} words={[{text: 'Your', at: data - 3}, {text: 'data', at: S.at('yours', 'data') - 3}, {text: 'stays', at: S.at('yours', 'stays') - 3}]} />
        <Rise size={92} weight={800} out={its - 11} color={C.lime} words={[{text: 'on', at: S.at('yours', 'on') - 3}, {text: 'your', at: S.at('yours', 'your', 1) - 3}, {text: 'phone.', at: S.at('yours', 'phone') - 3}]} />
      </div>
      <div style={{position: 'absolute', top: 216, left: 0, right: 0, opacity: 1 - morph}}>
        <Rise size={132} weight={900} color={C.lime} words={[{text: "It's", at: its - 3}, {text: 'yours.', at: S.at('yours', 'yours') - 3}]} />
      </div>
    </DarkStage>
  );
};
