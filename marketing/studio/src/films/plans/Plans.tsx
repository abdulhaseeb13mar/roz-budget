import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import {Flood, splashBlobs} from '../../gl/Flood';
import {E, clamp01, lerp, shake, spr, tw} from '../../lib/anim';
import {DarkStage, Grain} from '../../lib/stage';
import {Rise, Rolling, fit} from '../../lib/type';
import {C, F, H, W, loadFonts} from '../../theme';
import {NoAds, NoSub} from '../shared/Claims';
import {EndCard, type Cta} from '../shared/EndCard';
import {S, T} from './timeline';

loadFonts();

const CARD = {w: 936, h: 312, x: 72, y: [540, 880, 1220]};
const PLANS = [
  {name: 'Monthly', note: 'Billed never', per: '/ month', tag: null},
  {name: 'Yearly', note: 'Also billed never', per: '/ year', tag: 'SAVE 0%'},
  {name: 'Lifetime', note: 'Still nothing', per: 'forever', tag: 'BEST VALUE'},
];

const face: React.CSSProperties = {position: 'absolute', inset: 0, borderRadius: 60, backfaceVisibility: 'hidden', overflow: 'hidden', boxSizing: 'border-box'};

/** Three cards dealt face down. Each one turns over as it is named, and its price falls to nothing. */
const Deal: React.FC = () => {
  const f = useCurrentFrame();
  const leave = tw(f, T.noIn - 12, T.noIn, 0, 1, E.in);
  return (
    <DarkStage glowY={52} glow={1.2}>
      <div style={{position: 'absolute', top: 246, left: 0, right: 0, transform: `translateY(${-leave * 500}px)`}}>
        <Rise size={70} words={['Here', 'are', 'our'].map((w) => ({text: w, at: S.at('here', w) - 4}))} />
        <Rise size={150} weight={900} color={C.lime} tracking={-0.05} words={[{text: 'plans.', at: S.at('here', 'plans') - 4}]} />
      </div>
      {PLANS.map((p, i) => {
        const deal = spr(f, -14 + i * 7, 'soft');
        const flip = tw(f, T.flip[i], T.flip[i] + 20, 0, 1, E.inOut);
        const zero = T.zero[i];
        const roll = tw(f, zero - 5, zero + 14, 9.99, 0, E.inOut);
        const guess = i === 2 && f < zero - 5;
        const done = spr(f, zero + 12, 'pop');
        const [sx, sy] = shake(f, zero + 12, 7, 10);
        const lift = Math.sin(flip * Math.PI);
        const y = lerp(H + 300, CARD.y[i], deal) + leave * (900 + i * 260);
        return (
          <div key={p.name} style={{position: 'absolute', left: CARD.x + sx, top: y + sy, width: CARD.w, height: CARD.h, perspective: 1700, transform: `rotate(${(1 - deal) * (i % 2 ? 24 : -24) + leave * (i % 2 ? 18 : -18) + (1 - flip) * [-1.4, 1.1, -0.8][i]}deg)`}}>
            <div style={{position: 'absolute', inset: 0, transformStyle: 'preserve-3d', transform: `translateZ(${lift * 160}px) rotateX(${180 - flip * 180}deg) scale(${1 + 0.025 * Math.sin(Math.min(1, done) * Math.PI)})`}}>
              <div style={{...face, transform: 'rotateX(180deg)', background: C.lime, boxShadow: '0 40px 90px rgba(0,0,0,.5)'}}>
                <div style={{position: 'absolute', inset: 22, borderRadius: 42, border: `4px solid ${C.onLime}`, opacity: 0.9}} />
                <div style={{position: 'absolute', inset: 40, overflow: 'hidden', borderRadius: 30, display: 'grid', placeItems: 'center'}}>
                  <div style={{fontFamily: F.display, fontWeight: 900, fontSize: 190, letterSpacing: '-0.05em', color: C.onLime, lineHeight: 1}}>$?</div>
                </div>
              </div>
              <div style={{...face, background: 'linear-gradient(180deg, #1a211c, #111614)', border: `3px solid ${done > 0.02 ? `color-mix(in srgb, ${C.lime} ${clamp01(done) * 80}%, ${C.border})` : C.border}`, boxShadow: `0 40px 90px rgba(0,0,0,.55), 0 0 ${90 * clamp01(done)}px rgba(185,243,74,${0.22 * clamp01(done)})`, padding: '0 52px', display: 'flex', alignItems: 'center', justifyContent: 'space-between'}}>
                <div>
                  <div style={{fontFamily: F.display, fontWeight: 800, fontSize: 68, letterSpacing: '-0.045em', color: C.text, lineHeight: 1.1}}>{p.name}</div>
                  <div style={{fontFamily: F.app, fontSize: 38, color: C.muted, marginTop: 14}}>{p.note}</div>
                  {p.tag ? (
                    <div style={{display: 'inline-block', marginTop: 20, background: C.lime, color: C.onLime, fontFamily: F.display, fontWeight: 800, fontSize: 27, letterSpacing: '-0.01em', borderRadius: 999, padding: '9px 22px 11px', transform: `scale(${spr(f, T.flip[i] + 15, 'pop')})`, transformOrigin: '0 50%'}}>{p.tag}</div>
                  ) : null}
                </div>
                <div style={{textAlign: 'right'}}>
                  <div style={{fontFamily: F.display, fontWeight: 900, fontSize: 158, letterSpacing: '-0.06em', color: C.lime, lineHeight: 1, transform: `scale(${1 + 0.16 * Math.sin(Math.min(1, done) * Math.PI)})`, transformOrigin: '100% 50%'}}>
                    {guess ? <span style={{display: 'inline-block', transform: `rotate(${Math.sin(f / 3.2) * 9}deg)`}}>$?</span> : roll > 0.004 ? <span style={{fontSize: 108}}><Rolling value={roll} /></span> : '$0'}
                  </div>
                  <div style={{fontFamily: F.app, fontSize: 36, color: C.text2, marginTop: 8}}>{p.per}</div>
                </div>
              </div>
            </div>
          </div>
        );
      })}
    </DarkStage>
  );
};

/** "No Pro." The crown comes off. */
const NoPro: React.FC<{at: number; word: number}> = ({at, word}) => {
  const f = useCurrentFrame();
  const s = spr(f, at, 'snap');
  const w = spr(f, word, 'snap');
  const k = Math.max(0, f - word - 12);
  const size = fit('Pro.', 900, 900, -0.055);
  return (
    <>
      <div style={{position: 'absolute', left: 0, right: 0, top: 470, display: 'flex', justifyContent: 'center', transform: `scale(${lerp(1.4, 1, s)})`}}>
        <span style={{fontFamily: F.display, fontWeight: 900, fontSize: 300, letterSpacing: '-0.055em', color: C.onLime, lineHeight: 1}}>No</span>
      </div>
      {f >= word ? (
        <>
          <div style={{position: 'absolute', left: 0, right: 0, top: 910, display: 'flex', justifyContent: 'center', transform: `scale(${lerp(1.3, 1, w)})`}}>
            <span style={{fontFamily: F.display, fontWeight: 900, fontSize: size, letterSpacing: '-0.055em', color: C.onLime, lineHeight: 1}}>Pro.</span>
          </div>
          <svg width={250} height={190} viewBox="0 0 130 100" style={{position: 'absolute', left: 104, top: 762, transformOrigin: '50% 90%', transform: `translate(${-k * 5}px, ${-Math.sin(clamp01(k / 16) * Math.PI * 0.5) * 130 + k * k * 1.7}px) rotate(${-12 - k * 7}deg) scale(${w})`}}>
            <path d="M10 88 L2 22 L38 50 L65 6 L92 50 L128 22 L120 88 Z" fill={C.onLime} />
          </svg>
        </>
      ) : null}
    </>
  );
};

/** "Plans": a price list with nothing on it. */
export const Plans: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  const at = [T.noIn, S.at('no', 'No', 1) - 2, S.at('no', 'No', 2) - 2];
  const beat = f < at[1] ? 0 : f < at[2] ? 1 : 2;
  const [sx, sy] = shake(f, at[beat], 12, 10);
  const flood = f - (T.noIn - 6);
  return (
    <AbsoluteFill style={{background: C.bg2, overflow: 'hidden'}}>
      {f < T.noIn ? <Deal /> : null}
      {flood >= 0 && f < T.noIn ? <Flood width={W} height={H} x={540} y={1000} r={1900 * E.inSoft(clamp01(flood / 7))} ragged={0.14} blobs={splashBlobs(540, 1000, flood)} style={{position: 'absolute', inset: 0}} /> : null}
      {f >= T.endIn ? (
        <EndCard
          cta={cta}
          enter={T.endIn}
          name={S.at('end') - 2}
          lines={[
            {words: [['Free', S.at('end', 'Free') - 3], ["isn't", S.at('end', "isn't") - 3]]},
            {words: [['a', S.at('end', 'a') - 3], ['trial.', S.at('end', 'trial') - 3]], fill: 0.8},
            {words: [["It's", S.at('end', "It's") - 3], ['the', S.at('end', 'the') - 3]], fill: 0.86},
            {words: [['price.', S.at('end', 'price') - 3]]},
          ]}
          top={500}
          ctaAt={T.cta}
        />
      ) : null}
      {/* The last claim is still on its way out while the end card opens. */}
      {f >= T.noIn && f < T.endIn + 3 ? (
        <AbsoluteFill style={{background: f >= T.endIn ? undefined : beat === 1 ? C.bg : C.lime, overflow: 'hidden'}}>
          <AbsoluteFill style={{transform: `translate(${sx}px, ${sy - tw(f, T.endIn - 10, T.endIn + 3, 0, 1700, E.in)}px)`}}>
            {beat === 0 ? <NoAds at={at[0]} word={S.at('no', 'ads') - 2} /> : null}
            {beat === 1 ? <NoSub at={at[1]} word={S.at('no', 'upsell') - 2} text="upsell." /> : null}
            {beat === 2 ? <NoPro at={at[2]} word={S.at('no', 'Pro') - 2} /> : null}
          </AbsoluteFill>
        </AbsoluteFill>
      ) : null}
      <Grain />
      <Audio src={staticFile('audio/plans/mix.flac')} />
    </AbsoluteFill>
  );
};
