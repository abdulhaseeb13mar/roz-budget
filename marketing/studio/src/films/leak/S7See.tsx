import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {Badge, CATEGORIES, Donut, Icon, SLICES, T as Txt} from '../../app/ui';
import {GelDrop} from '../../gl/GelDrop';
import {Flood, splashBlobs} from '../../gl/Flood';
import {E, clamp01, lerp, money, shake, spr, tw} from '../../lib/anim';
import {DarkStage, Shade} from '../../lib/stage';
import {Rise} from '../../lib/type';
import {C, F, H, W} from '../../theme';
import {LEAKS, S, T} from './timeline';

const SIZE = 780;
const CX = W / 2;
const CY = 1010;
const TOTAL = SLICES.reduce((a, s) => a + s.amount, 0);

/** Nudges, so that no label covers the total. */
const CHIP_DY = [-120, 0, 150, -40];
const ICONS = [CATEGORIES.rent, CATEGORIES.groceries, CATEGORIES.lunch, CATEGORIES.fuel, null, CATEGORIES.subs];

/** Where the money goes, and then, dripping out of the smallest slice, where it leaks. */
export const S7See: React.FC = () => {
  const f = useCurrentFrame();
  const leak = S.at('see', 'And');
  const leaks = S.at('see', 'leaks');
  const grow = tw(f, T.seeIn + 2, T.seeIn + 46, 0, 1, E.inOut);
  const spin = tw(f, T.seeIn, T.seeIn + 60, -70, 0, E.out);

  // The guilty slice swells, lets go of one drop, and the drop lands on the evidence.
  const dropAt = LEAKS.drop;
  const hitAt = LEAKS.hit;
  const swell = tw(f, leak - 4, dropAt, 0, 1, E.inOut);
  const up = tw(f, leak - 8, leak + 22, 0, 1, E.inOut);
  const scale = lerp(1, 0.70, up) * lerp(0.7, 1, E.out(clamp01((f - T.seeIn) / 24)));
  const cy = lerp(CY, 872, up);
  const last = (SLICES[SLICES.length - 1].amount / TOTAL) * 180;
  const turn = up * (180 + last); // brings the middle of the last slice to the bottom
  const fallT = clamp01((f - dropAt) / (hitAt - dropAt));
  const y0 = cy + (SIZE / 2) * scale + 10;
  const y1 = 1384;
  const dropY = lerp(y0, y1, fallT * fallT);
  const card = spr(f, hitAt, 'pop');
  const [sx, sy] = shake(f, hitAt, 10, 14);
  const t = f - hitAt;
  // At the end the whole picture turns edge-on, and the next shot's phone comes out of the turn.
  const flip = tw(f, T.yoursIn - 18, T.yoursIn, 0, 1, E.inSoft);

  let a = -90;
  const mids = SLICES.map((s) => {
    const sweep = (s.amount / TOTAL) * 360 * grow;
    const m = a + sweep / 2;
    a += sweep;
    return m;
  });

  return (
    <DarkStage glowY={50} glow={0.9 * tw(f, T.seeIn, T.seeIn + 14, 0, 1, E.outSoft)}>
      <AbsoluteFill style={{transform: flip > 0 ? `perspective(2600px) scale(${1 - flip * 0.42}) rotateY(${flip * -88}deg)` : `translate(${sx}px, ${sy}px)`, transformOrigin: `${CX}px 1120px`}}>
        <div style={{position: 'absolute', top: 268, left: 0, right: 0, transform: `translateY(${-up * 26}px)`}}>
          <Rise size={74} out={leak - 19} words={['See', 'exactly', 'where'].map((w) => ({text: w, at: S.at('see', w) - 3}))} />
          <Rise size={92} weight={800} out={leak - 18} color={C.lime} words={['your', 'money', 'goes.'].map((w) => ({text: w, at: S.at('see', w) - 3}))} />
        </div>
        <div style={{position: 'absolute', top: 280, left: 0, right: 0}}>
          <Rise size={74} words={[{text: 'And', at: leak - 3}, {text: 'where', at: S.at('see', 'where', 1) - 3}, {text: 'it', at: S.at('see', 'it') - 3}]} />
          <Rise size={150} weight={800} color={C.lime} words={[{text: 'leaks.', at: leaks - 3}]} />
        </div>

        <div style={{position: 'absolute', left: CX - SIZE / 2, top: cy - SIZE / 2, transform: `scale(${scale}) rotate(${spin + turn}deg)`}}>
          <Donut slices={SLICES} size={SIZE} thickness={104} grow={grow} gap={2.2} lift={(i) => (i === SLICES.length - 1 ? swell * 1.7 : -0.12 * swell)} />
        </div>
        <div style={{position: 'absolute', left: 0, right: 0, top: cy - 105, height: 210, textAlign: 'center', transform: `scale(${lerp(1, 0.70, up)})`, transformOrigin: '50% 50%'}}>
          <div style={{fontFamily: F.app, fontSize: 38, lineHeight: '50px', color: C.muted, fontWeight: 500, opacity: clamp01(grow * 3)}}>December</div>
          <div style={{fontFamily: F.app, fontSize: 96, lineHeight: '110px', fontWeight: 700, color: C.text, fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap'}}>$ {money(TOTAL)}</div>
        </div>

        {SLICES.map((s, i) => {
          const meta = ICONS[i];
          if (!meta || i > 3) return null;
          const p = spr(f, T.seeIn + 20 + i * 7, 'pop') * (1 - tw(f, leak - 10 + i * 2, leak + 2 + i * 2, 0, 1, E.in));
          if (p <= 0.01) return null;
          const m = ((mids[i] + spin) / 180) * Math.PI;
          const R = SIZE / 2 + 74;
          // Kept off the total in the middle and inside the frame.
          const x = Math.max(196, Math.min(W - 196, CX + Math.cos(m) * R * 0.9));
          const y = CY + Math.sin(m) * R * 1.04 + CHIP_DY[i];
          return (
            <div key={s.name} style={{position: 'absolute', left: x, top: y, transform: `translate(-50%, -50%) scale(${p}) translateY(${Math.sin((f + i * 20) / 22) * 7}px)`}}>
              <div style={{display: 'flex', alignItems: 'center', gap: 16, background: 'rgba(29,36,32,.96)', border: `2px solid ${C.border}`, borderRadius: 28, padding: '16px 26px 16px 16px', boxShadow: '0 24px 60px rgba(0,0,0,.55)'}}>
                <Badge icon={meta.icon} color={s.color} size={72} />
                <div>
                  <div style={{fontFamily: F.app, fontSize: 27, color: C.text2, whiteSpace: 'nowrap'}}>{s.name}</div>
                  <div style={{fontFamily: F.app, fontSize: 38, fontWeight: 700, color: C.text, fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap'}}>${money(s.amount)}</div>
                </div>
              </div>
            </div>
          );
        })}

        {f >= dropAt - 16 && f < hitAt ? (
          <GelDrop width={W} height={H} x={CX} y={f < dropAt ? y0 - 6 : dropY} r={lerp(12, 46, E.outSoft(clamp01((f - dropAt + 16) / 16)))} tail={f < dropAt ? 0.7 : 0.6 + fallT * 0.9} style={{position: 'absolute', inset: 0}} />
        ) : null}
        {t >= 0 && t < 30 ? <Flood width={W} height={H} x={CX} y={y1} r={0} blobs={splashBlobs(CX, y1, t + 1, 0.62, 18).filter((b) => b.y > y1 - 250)} style={{position: 'absolute', inset: 0}} /> : null}

        {t >= 0 ? (
          <div style={{position: 'absolute', left: (W - 900) / 2, top: 1276, width: 900, transform: `scale(${lerp(0.55, 1, card)})`, opacity: clamp01(card * 3)}}>
            <Shade color="rgba(185,243,74,.35)" blur={lerp(180, 70, clamp01(t / 26))} radius={48} />
            <Shade color="rgba(0,0,0,.6)" blur={100} y={40} radius={48} />
            <div style={{position: 'relative', background: C.surface, border: `3px solid ${C.lime}`, borderRadius: 48, padding: '36px 38px', display: 'flex', alignItems: 'center', gap: 30}}>
              <Badge icon="event_repeat" color={C.info} size={112} tint={0.18} />
              <div style={{flex: 1}}>
                <Txt k="titleMedium" style={{fontSize: 46, lineHeight: '58px', letterSpacing: 0}}>
                  Recurring: Budget app
                </Txt>
                <Txt k="bodyMedium" color={C.text2} style={{fontSize: 35, lineHeight: '46px', whiteSpace: 'normal', letterSpacing: 0}}>
                  About $ 9.99 a month for 7 months
                </Txt>
              </div>
              <Icon name="chevron_right" size={56} color={C.text2} />
            </div>
          </div>
        ) : null}
      </AbsoluteFill>
    </DarkStage>
  );
};
