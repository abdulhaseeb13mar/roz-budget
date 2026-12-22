import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {E, clamp01, lerp, rnd, shake, spr, tw} from '../../lib/anim';
import {Rolling, fit} from '../../lib/type';
import {C, F, W} from '../../theme';
import {NoAds, NoSub, big, mid} from '../shared/Claims';
import {S, T} from './timeline';


/** "Free." The price spins down to nothing. */
const Free: React.FC<{at: number}> = ({at}) => {
  const f = useCurrentFrame();
  const s = spr(f, at, 'snap');
  return (
    <>
      <div style={{...mid, top: 560, transform: `scale(${lerp(1.5, 1, s) * (1 + (f - at) * 0.0009)})`}}>
        <span style={big(fit('Free.', 930, 900, -0.055), C.onLime)}>Free.</span>
      </div>
      <div style={{...mid, top: 990, transform: `translateY(${(1 - spr(f, at + 4, 'snap')) * 70}px)`, opacity: clamp01((f - at - 2) / 4)}}>
        <span style={{...big(150, C.lime, 800), background: C.onLime, borderRadius: 60, padding: '34px 62px 38px'}}>
          <Rolling value={tw(f, at + 6, at + 25, 9.99, 0, E.inOut)} />
        </span>
      </div>
    </>
  );
};

/** "Forever." A wall of it, scrolling without end. */
const Forever: React.FC<{at: number}> = ({at}) => {
  const f = useCurrentFrame();
  const t = f - at;
  const row = 212;
  return (
    <AbsoluteFill style={{transform: `rotate(-7deg) scale(${lerp(1.34, 1.16, E.out(clamp01(t / 20)))})`}}>
      {Array.from({length: 13}, (_, i) => {
        const k = i - 6;
        const centre = k === 0;
        const dir = i % 2 ? 1 : -1;
        const x = dir * (t * 9 + 120) - 900 + (centre ? 0 : rnd(i) * 200);
        const rise = E.out(clamp01((t - Math.abs(k) * 0.9) / 12));
        return (
          <div key={i} style={{position: 'absolute', top: 960 - row / 2 + k * row - 60, left: 0, width: W, height: row, display: 'grid', placeItems: centre ? 'center' : 'start', opacity: rise}}>
            {centre ? (
              <span style={{...big(fit('Forever.', 940, 900, -0.055), C.lime), transform: `scale(${lerp(0.7, 1, spr(f, at, 'snap'))})`}}>Forever.</span>
            ) : (
              <span style={{...big(178, C.bg, 900), WebkitTextStroke: `6px color-mix(in srgb, ${C.lime} ${62 - Math.abs(k) * 7}%, ${C.bg})`, paintOrder: 'stroke fill', transform: `translateX(${x}px)`}}>{'forever '.repeat(6)}</span>
            )}
          </div>
        );
      })}
    </AbsoluteFill>
  );
};

/** "No catch." With the footnote you'd be looking for. */
const NoCatch: React.FC<{at: number; word: number}> = ({at, word}) => {
  const f = useCurrentFrame();
  const s = spr(f, at, 'snap');
  const w = spr(f, word, 'snap');
  const note = spr(f, word + 16, 'snap');
  return (
    <>
      <div style={{...mid, top: 540, transform: `scale(${lerp(1.4, 1, s)})`}}>
        <span style={big(330, C.onLime)}>No</span>
      </div>
      {f >= word ? (
        <div style={{...mid, top: 880, transform: `scale(${lerp(1.25, 1, w)})`}}>
          <span style={big(fit('catch.*', 940, 900, -0.055), C.onLime)}>catch.*</span>
        </div>
      ) : null}
      <div style={{...mid, top: 1230, opacity: clamp01(note * 1.5), transform: `translateY(${(1 - note) * 40}px)`}}>
        <span style={{fontFamily: F.mono, fontWeight: 600, fontSize: 44, letterSpacing: '-0.02em', color: C.onLime}}>* No, really. That&apos;s it.</span>
      </div>
    </>
  );
};

export const S5Free: React.FC = () => {
  const f = useCurrentFrame();
  const at = {
    free: T.freeIn,
    forever: S.at('free', 'Forever') - 2,
    ads: S.at('free', 'No', 0) - 2,
    sub: S.at('free', 'No', 1) - 2,
    catch: S.at('free', 'No', 2) - 2,
  };
  const beat = f < at.forever ? 0 : f < at.ads ? 1 : f < at.sub ? 2 : f < at.catch ? 3 : 4;
  const dark = beat % 2 === 1;
  const hit = [at.free, at.forever, at.ads, at.sub, at.catch][beat];
  const [sx, sy] = shake(f, hit, 12, 10);
  return (
    <AbsoluteFill style={{background: dark ? C.bg : C.lime, overflow: 'hidden'}}>
      <AbsoluteFill style={{transform: `translate(${sx}px, ${sy - tw(f, T.tapIn - 9, T.tapIn + 5, 0, 1500, E.in)}px)`}}>
        {beat === 0 ? <Free at={at.free} /> : null}
        {beat === 1 ? <Forever at={at.forever} /> : null}
        {beat === 2 ? <NoAds at={at.ads} word={S.at('free', 'ads') - 2} /> : null}
        {beat === 3 ? <NoSub at={at.sub} word={S.at('free', 'subscription') - 2} /> : null}
        {beat === 4 ? <NoCatch at={at.catch} word={S.at('free', 'catch') - 2} /> : null}
      </AbsoluteFill>
    </AbsoluteFill>
  );
};
