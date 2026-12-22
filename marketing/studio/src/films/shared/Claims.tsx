import React from 'react';
import {useCurrentFrame} from 'remotion';
import {E, clamp01, lerp, spr, tw} from '../../lib/anim';
import {fit} from '../../lib/type';
import {C, F, W} from '../../theme';

/** Poster type: one word, as large as it goes. */
export const big = (size: number, color: string, weight = 900, tracking = -0.055): React.CSSProperties => ({fontFamily: F.display, fontWeight: weight, fontSize: size, letterSpacing: `${tracking}em`, color, whiteSpace: 'nowrap', lineHeight: 1});
export const mid: React.CSSProperties = {position: 'absolute', left: 0, right: 0, display: 'flex', justifyContent: 'center'};

/** "No ads." The word gets knocked over and drops out. */
export const NoAds: React.FC<{at: number; word: number}> = ({at, word}) => {
  const f = useCurrentFrame();
  const s = spr(f, at, 'snap');
  const w = spr(f, word, 'snap');
  const k = Math.max(0, f - word - 9);
  return (
    <>
      <div style={{...mid, top: 470, transform: `scale(${lerp(1.4, 1, s)})`}}>
        <span style={big(fit('ads.', 900), C.onLime)}>No</span>
      </div>
      {f >= word ? (
        <div style={{...mid, top: 900, transformOrigin: '22% 100%', transform: `translateY(${k * k * 1.9}px) rotate(${E.inSoft(clamp01(k / 22)) * 38}deg) scale(${lerp(1.3, 1, w)})`}}>
          <span style={big(fit('ads.', 900), C.onLime)}>ads.</span>
        </div>
      ) : null}
    </>
  );
};

/** "No subscription." The long word is cut in half and slides apart. */
export const NoSub: React.FC<{at: number; word: number; text?: string}> = ({at, word, text = 'subscription.'}) => {
  const f = useCurrentFrame();
  const s = spr(f, at, 'snap');
  const w = spr(f, word, 'snap');
  const cut = word + 22;
  const c = tw(f, cut, cut + 16, 0, 1, E.out);
  const size = fit(text, 900, 900, -0.05);
  // Whole until the blade gets there: two halves side by side would already show the seam.
  const half = (top: boolean) => (
    <span
      style={{
        ...big(size, C.lime, 900, -0.05),
        position: 'absolute',
        top: 0,
        clipPath: c === 0 ? undefined : top ? 'polygon(-5% -20%, 105% -20%, 105% 44%, -5% 66%)' : 'polygon(-5% 66%, 105% 44%, 105% 130%, -5% 130%)',
        transform: `translate(${(top ? -1 : 1) * c * 34}px, ${(top ? -1 : 1) * c * 26}px) rotate(${(top ? -1 : 1) * c * 1.6}deg)`,
      }}
    >
      {text}
    </span>
  );
  return (
    <>
      <div style={{...mid, top: 560, transform: `scale(${lerp(1.4, 1, s)})`}}>
        <span style={big(330, C.lime)}>No</span>
      </div>
      {f >= word ? (
        <div style={{...mid, top: 960, transform: `scale(${lerp(1.25, 1, w)})`}}>
          {half(true)}
          {c > 0 ? half(false) : null}
          {c > 0 && c < 0.98 ? <div style={{position: 'absolute', top: size * 0.55, left: 0, width: W * E.outSoft(clamp01((f - cut) / 5)), height: 6, background: '#fff', transform: 'rotate(-3.6deg)', opacity: 1 - c}} /> : null}
        </div>
      ) : null}
    </>
  );
};
