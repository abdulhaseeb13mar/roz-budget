import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import {Flood, splashBlobs, surge} from '../../gl/Flood';
import {E, clamp01, lerp, shake, smooth, spr, tw} from '../../lib/anim';
import {Grain} from '../../lib/stage';
import {C, F, H, W, loadFonts} from '../../theme';
import {EndCard, type Cta} from '../shared/EndCard';
import {AdCard, App, Composer, Coupon, Locked, NewName, Pin, RateMe, Sticker, Thread, You, lines, type Msg} from './Chat';
import {feel, type Key} from '../shared/Toon';
import {Face} from './Face';
import {S, T} from './timeline';

loadFonts();

const at = (id: string, word?: string, nth = 0) => S.at(id, word, nth);
const FACE = {x: 540, y: 432, size: 1.22};
/** What the old app says, for its lips. */
const ITS = ['about', 'change', 'locked', 'who', 'have', 'less'];

const NOS = [at('nothing', 'Nothing'), at('nothing', 'No', 0), at('nothing', 'No', 1), at('nothing', 'No', 2)];
const adCard = S.end('about') + 6;
const coupon = at('change', 'Seventy') - 8;

const MSGS: Msg[] = [
  {id: 'p0', who: 'app', at: -9, h: lines(1), body: () => <App>We miss you!</App>},
  {id: 'p1', who: 'app', at: -8, h: lines(1), body: () => <App>You’re over budget.</App>},
  {id: 'p2', who: 'app', at: -7, h: lines(1), body: () => <App>Rate me?</App>},
  {id: 'p3', who: 'app', at: -6, h: lines(1), body: () => <App>Rate me? Please?</App>},
  {id: 'need', who: 'you', at: at('need') - 5, h: lines(1), body: () => <You>We need to talk.</You>},
  {id: 'about', who: 'app', dots: S.end('need') + 6, at: at('about') - 5, h: lines(1), body: () => <App>Is this about the ads?</App>},
  {id: 'ad', who: 'app', at: adCard, h: 330, body: (f) => <AdCard f={f} />},
  {id: 'ads', who: 'you', at: at('ads') - 5, h: lines(1), body: () => <You>It’s about the ads.</You>},
  {id: 'change', who: 'app', dots: S.end('ads') + 4, at: at('change') - 5, h: lines(1), body: () => <App>I can change!</App>},
  {id: 'coupon', who: 'app', at: coupon, h: 300, body: (f) => <Coupon f={f} at={coupon} />},
  {id: 'sorry', who: 'you', at: at('sorry') - 5, h: lines(1), body: () => <You>Just say you’re sorry.</You>},
  {id: 'locked', who: 'app', dots: S.end('sorry') + 6, at: at('locked') - 5, h: 356, body: (f) => <Locked f={f} at={at('locked') - 5} />},
  {id: 'else', who: 'you', at: at('else') - 5, h: lines(1), body: () => <You>There’s someone else.</You>},
  {id: 'who', who: 'app', at: at('who') - 4, h: lines(1), body: () => <App>Who?</App>},
  {id: 'roz', who: 'you', at: T.roz - 2, h: 222, body: (f) => <NewName f={f} at={T.roz - 2} />},
  {id: 'have', who: 'app', at: at('have') - 5, h: lines(2), body: () => <App>{'What does Roz have\nthat I don’t?'}</App>},
  {id: 'nothing', who: 'you', at: NOS[0] - 4, h: lines(1), body: () => <You lime bold>Nothing.</You>},
  {id: 'noads', who: 'you', at: NOS[1] - 4, h: lines(1), body: () => <You lime bold>No ads.</You>},
  {id: 'nosub', who: 'you', at: NOS[2] - 4, h: lines(1), body: () => <You lime bold>No subscription.</You>},
  {id: 'notrack', who: 'you', at: NOS[3] - 4, h: lines(1), body: () => <You lime bold>No tracking.</You>},
  {id: 'less', who: 'app', dots: S.end('nothing') + 8, at: at('less') - 5, h: lines(1), body: () => <App>That’s… just less.</App>},
  {id: 'exactly', who: 'you', at: at('exactly') - 4, h: lines(1), body: () => <You lime bold>Exactly.</You>},
];

const TYPED: [string, number][] = MSGS.filter((m) => m.who === 'you').map((m) => [
  ({need: 'We need to talk.', ads: 'It’s about the ads.', sorry: 'Just say you’re sorry.', else: 'There’s someone else.', roz: 'Roz.', nothing: 'Nothing.', noads: 'No ads.', nosub: 'No subscription.', notrack: 'No tracking.', exactly: 'Exactly.'} as Record<string, string>)[m.id],
  m.at,
]);

/** The performance. */
const ACT: Key[] = [
  [-5, {smile: 1, open: 0.5, brow: 0.4, low: 0.25}],
  // "We need to talk." The grin stays on, the eyes do not believe it.
  [at('need') + 8, {x: 0.35, y: 0.95, low: 0, lid: 0, pupil: 0.72, open: 0.3}, 5],
  [S.end('need') + 4, {tilt: 0.9, brow: 0.7, smile: 0.35, open: 0.16, lx: -112, ly: 118, rx: 112, ry: 118, lr: 24, rr: -24}, 10],
  [at('about') - 4, {x: 0, y: 0.05, pupil: 0.95, tilt: 1, open: 0.2}, 7],
  [at('about', 'ads') + 4, {x: -0.8, y: 0.2}, 6],
  // The ad gets out before it can stop itself.
  [adCard + 2, {x: -0.2, y: 1, pupil: 0.62, smile: 0.5, open: 0.12, wide: 1.15, brow: 1, lx: -70, ly: 82, rx: 70, ry: 82, lr: 60, rr: -60}, 4],
  [adCard + 34, {x: 0, y: 0, pupil: 0.8, blush: 1}, 7],
  [at('ads') + 6, {x: 0.35, y: 0.95, lx: -112, ly: 118, rx: 112, ry: 118, lr: 24, rr: -24}, 6],
  [at('ads', 'ads') + 2, {lid: 0.98, tilt: 0.6, smile: -0.55, open: 0, wide: 0.72, brow: 0.1, squash: 1}, 7],
  // "I can change!"
  [at('change') - 8, {lid: 0, x: 0, y: 0, pupil: 1.34, tilt: 1, brow: 1, smile: 0.5, open: 0.3, wide: 0.95, squash: -0.6, blush: 0.4, lx: -30, ly: 128, rx: 30, ry: 128, lr: 74, rr: -74}, 7],
  [coupon - 1, {pupil: 0.9, tilt: 0.1, brow: 1, smile: 1, open: 0.7, wide: 1.2, squash: 0, lx: -216, ly: -52, rx: 216, ry: -52, lr: -28, rr: 28}, 5],
  [S.end('change') + 4, {open: 0.55, low: 0.4}, 6],
  // "Just say you're sorry."
  [at('sorry') + 6, {x: 0.35, y: 0.9, low: 0, open: 0.25}, 6],
  [at('sorry', 'sorry') + 6, {x: -0.95, y: -0.25, smile: 0.1, open: 0, wide: 0.62, tilt: 0.5, brow: 0.5, lx: -178, ly: 70, rx: 178, ry: 70, lr: 0, rr: 0}, 8],
  // It has an apology. It is on the paid plan.
  [at('locked') - 6, {x: 0, y: 0, lid: 0.3, smile: 1, open: 0.4, wide: 1.1, tilt: -0.25, brow: 0.6, rx: 196, ry: -36, rr: 20, blush: 0}, 7],
  [S.end('locked') + 2, {open: 0.35, low: 0.45, lid: 0.12}, 7],
  // "There's someone else."
  [at('else') + 8, {x: 0.35, y: 0.95, low: 0, lid: 0}, 5],
  [at('else', 'someone') + 6, {smile: -0.1, open: 0.12, wide: 0.7, pupil: 0.5, tilt: 0.7, brow: 1, low: 0, x: 0, y: 0, rx: 176, ry: 92, rr: 0, lx: -176, ly: 92, cr: 17, cx: 34, cy: 8}, 12],
  [at('who') - 5, {pupil: 1.25, tears: 0.75, smile: -0.4, wide: 0.42, open: 0.25, tilt: 1}, 9],
  // "Roz."
  [T.roz + 2, {x: 0.6, y: 1, pupil: 0.55, tears: 0, open: 0.95, wide: 0.72, smile: -0.1, brow: 1, lx: -196, ly: 30, rx: 196, ry: 30, lr: -20, rr: 20}, 4],
  [at('have') - 6, {x: 0, y: 0, pupil: 0.8, tilt: -1, brow: -0.35, lid: 0.16, smile: -0.75, open: 0.2, wide: 0.95, blush: 0.9, squash: -0.7, lx: -166, ly: 92, rx: 166, ry: 92, lr: 66, rr: -66}, 7],
  // "Nothing." For one beat, there is hope.
  [NOS[0] + 8, {x: 0, y: 0, tilt: 0.7, brow: 0.9, lid: 0, smile: 0.9, open: 0.45, wide: 0.95, blush: 0.2, pupil: 1.2, squash: 0, lx: -60, ly: 112, rx: 60, ry: 112, lr: 62, rr: -62}, 7],
  [NOS[1] + 4, {x: -0.6, y: 0.9, pupil: 0.8, smile: 0.1, open: 0.2, tilt: 0.7, lx: -182, ly: 60, rx: 182, ry: 60, lr: 0, rr: 0}, 5],
  [NOS[2] + 4, {x: 0, y: -1, smile: -0.35, open: 0.4, wide: 0.7, brow: 1}, 5],
  [NOS[2] + 22, {x: 0.7, y: 0.9, open: 0.1}, 7],
  [NOS[3] + 5, {x: 0.35, y: 0.95, smile: -0.7, open: 0, tilt: 1, brow: 0.4, lid: 0.2}, 8],
  // Smaller, and grey.
  [S.end('nothing') + 6, {size: 0.76, grey: 0.9, x: 0, y: 0.3, lid: 0.34, tears: 0.6, wide: 0.6, pupil: 1.1, lx: -156, ly: 112, rx: 156, ry: 112}, 22],
  [at('less', 'just') - 2, {x: -0.5, y: 0.7}, 10],
  [at('exactly') + 6, {x: 0.35, y: 0.95, tears: 0.3}, 6],
  // One more try.
  [T.rate - 2, {x: 0, y: 0, grey: 0, size: 1, lid: 0, tears: 0, tilt: 0.2, brow: 1, smile: 1, open: 0.6, wide: 1.15, pupil: 1, lx: -206, ly: -40, rx: 206, ry: -40, lr: -24, rr: 24}, 6],
];

const STATUS: [number, string][] = [
  [-10, '12 m from you'],
  [S.end('need') + 6, 'typing…'],
  [at('about') - 5, '12 m from you'],
  [S.end('ads') + 4, 'typing…'],
  [at('change') - 5, '11 m from you'],
  [S.end('sorry') + 6, 'typing…'],
  [at('locked') - 5, '10 m from you'],
];

const Header: React.FC<{f: number; close: number}> = ({f, close}) => {
  const m = feel(f, ACT);
  const talk = S.mouth(ITS, f);
  const crown = NOS[2] + 8;
  const k = Math.max(0, f - crown);
  m.cx += k * 7;
  m.cy += k ? -k * 17 + k * k * 1.15 : 0;
  m.cr += k * 11;
  const label = 1 - clamp01(close * 1.6);
  const status = [...STATUS].reverse().find(([t]) => f >= t)![1];
  const pinOff = NOS[3] + 6;
  const p = Math.max(0, f - pinOff);
  const hop = Math.abs(Math.sin(f / 15)) * (f < at('need') ? 14 : 0);
  const [sx] = shake(f, adCard + 2, 16, 20);
  return (
    <>
      <div style={{position: 'absolute', left: FACE.x - 380 + sx, top: FACE.y - 350 - hop}}>
        <div style={{position: 'absolute', left: 230, top: 506 + hop, width: 300, height: 34, borderRadius: '50%', background: 'rgba(0,0,0,.45)', filter: 'blur(14px)', transform: `scale(${m.size * (1 - hop / 60)})`}} />
        <Face m={{...m, size: m.size * FACE.size}} talk={talk} f={f} light={tw(f, T.roz, T.roz + 12, 0, 1)}>
          <Sticker f={f} at={adCard + 10} off={NOS[1] + 5} x={-112} y={92} r={-16} bg="#ffd426" color="#161616" text="AD" size={46} />
          <Sticker f={f} at={coupon + 12} off={NOS[1] + 9} x={104} y={104} r={12} bg="#ff3d6e" text="SALE" />
          <Sticker f={f} at={at('locked') + 20} off={NOS[2] + 5} x={-86} y={-100} r={-11} bg="#19c3ff" text="$9.99" size={38} />
        </Face>
      </div>
      <div style={{position: 'absolute', left: 0, right: 0, top: 622, textAlign: 'center', fontFamily: F.app, color: '#fff', opacity: label}}>
        <div style={{fontSize: 46, fontWeight: 700, letterSpacing: '-0.015em'}}>Budget App</div>
        <div style={{display: 'flex', justifyContent: 'center', alignItems: 'center', gap: 10, marginTop: 4, height: 44, fontSize: 34, color: '#C9BEEA', fontVariantNumeric: 'tabular-nums'}}>
          {status.includes('from you') ? (
            <div style={{transform: `translate(${p * 4}px, ${p ? -p * 9 + p * p * 1.1 : 0}px) rotate(${p * 12}deg)`}}>
              <Pin size={36} color="#ff5f7e" />
            </div>
          ) : null}
          <span>{f >= pinOff ? 'no idea where you are' : status}</span>
        </div>
      </div>
    </>
  );
};

/** Something with strings attached, until they are cut. */
const Strings: React.FC<{f: number; children: React.ReactNode}> = ({f, children}) => {
  const ends: [number, number][] = [[156, 322], [322, 366], [806, 366]];
  const blade = 236;
  const sweep = tw(f, T.snip - 12, T.snip + 8, 1240, -260, E.linear);
  const cutAt = (x: number) => T.snip - 12 + ((1240 - x) / 1500) * 20;
  const loose = f - cutAt(ends[0][0]);
  const fall = loose > 0 ? spr(f, Math.round(cutAt(ends[0][0])), 'wobble') : 0;
  const swing = Math.sin((f - T.endIn) / 19) * 1.1 * (1 - clamp01(loose / 10));
  const drop = tw(f, T.endIn - 2, T.endIn + 20, -900, 0, E.out);
  const snap = Math.abs(Math.sin(f * 1.25));
  return (
    <AbsoluteFill style={{background: C.lime, overflow: 'hidden'}}>
      <div style={{position: 'absolute', inset: 0, transform: `translateY(${drop - 34 * (1 - fall)}px) rotate(${swing}deg)`, transformOrigin: '540px -700px'}}>
        {children}
        <svg width={W} height={H} style={{position: 'absolute', inset: 0, overflow: 'visible'}}>
          {ends.map(([x, y], i) => {
            const t = Math.max(0, f - cutAt(x));
            const up = t * t * 6 + t * 26;
            const curl = Math.min(1, t / 7);
            return (
              <g key={i} stroke={C.onLime} strokeWidth={6} fill="none" strokeLinecap="round">
                <path d={`M${x} -1200 L${x} ${(t > 0 ? blade : y) - up}${t > 0 ? ` q ${18 * curl} ${-30 * curl} ${-6 * curl} ${-46 * curl}` : ''}`} />
                {t > 0 && t < 26 ? <path d={`M${x} ${y} Q ${x + 34 * curl} ${lerp(blade, y - 40, curl)} ${x + 62 * curl} ${lerp(blade, y - 10, curl)}`} opacity={1 - clamp01((t - 12) / 14)} /> : null}
                <circle cx={x} cy={y} r={11} fill={C.onLime} stroke="none" opacity={t > 0 ? 1 - clamp01((t - 12) / 14) : 1} />
              </g>
            );
          })}
        </svg>
      </div>
      {sweep < 1230 && sweep > -250 ? (
        <svg width={360} height={240} viewBox="-60 -120 360 240" style={{position: 'absolute', left: sweep - 60, top: blade - 120, overflow: 'visible'}}>
          {[1, -1].map((s) => (
            <g key={s} transform={`rotate(${s * snap * 20})`}>
              <path d={`M-10 ${s * -4} L-150 ${s * -13} Q-162 ${s * -4} -148 ${s * 3} L16 ${s * 14} Z`} fill={C.onLime} />
              <path d={`M0 0 L92 ${s * 34}`} stroke={C.onLime} strokeWidth={22} strokeLinecap="round" />
              <ellipse cx={132} cy={s * 54} rx={48} ry={34} fill="none" stroke={C.onLime} strokeWidth={20} transform={`rotate(${s * 18} 132 ${s * 54})`} />
            </g>
          ))}
          <circle r={7} fill={C.lime} />
        </svg>
      ) : null}
    </AbsoluteFill>
  );
};

/** "We need to talk": a breakup by text message. Every word is on the screen, so it works without sound. */
export const Talk: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  const who = at('who');
  const lime = tw(f, T.roz - 2, T.roz + 16, 0, 1, E.out);
  const creep = smooth(at('else', 'someone'), who - 6, f) * 0.26;
  const close = f < T.roz - 2 ? spr(f, who - 6, 'snap') : 1 - spr(f, T.roz - 2, 'snap');
  const zoom = 1 + (f < T.roz - 2 ? creep : 0) * (1 - close) + close * 1.06;
  const dread = f < T.roz - 2 ? smooth(at('else', 'someone'), who, f) : 0;
  const flood = f - T.flood;
  const [kx, ky] = shake(f, T.roz - 1, 18, 16);
  const beat = f >= T.roz && f < T.flood ? Math.exp(-((f - T.roz) % 30) / 7) : 0;
  if (f >= T.endIn) {
    return (
      <AbsoluteFill>
        <Strings f={f}>
          <EndCard
            cta={cta}
            enter={T.endIn - 14}
            name={at('end') - 3}
            lines={[
              {words: [['Free.', at('end', 'Free') - 3]], fill: 0.72},
              {words: [['No', at('end', 'No') - 3], ['strings', at('end', 'strings') - 3]]},
              {words: [['attached.', at('end', 'attached') - 3]]},
            ]}
            ctaAt={T.cta}
          />
        </Strings>
        <Grain />
        <Audio src={staticFile('audio/talk/mix.flac')} />
      </AbsoluteFill>
    );
  }
  return (
    <AbsoluteFill style={{background: '#120C24', overflow: 'hidden'}}>
      <AbsoluteFill style={{background: 'radial-gradient(90% 46% at 50% 23%, #4a2f8f 0%, #271a52 46%, rgba(18,12,36,0) 100%)', opacity: 1 - lime}} />
      <AbsoluteFill style={{background: C.bg2, opacity: lime}} />
      <AbsoluteFill style={{background: `radial-gradient(95% 60% at 84% ${lerp(74, 62, lime)}%, rgba(185,243,74,${0.26 + beat * 0.07}) 0%, rgba(110,160,40,.10) 48%, rgba(8,11,9,0) 100%)`, opacity: lime}} />
      <div style={{position: 'absolute', inset: 0, transform: `translate(${kx}px, ${ky + close * 330}px) scale(${zoom})`, transformOrigin: `${FACE.x}px ${FACE.y}px`}}>
        <div style={{position: 'absolute', inset: 0, opacity: 1 - clamp01(close * 1.5)}}>
          <Thread f={f} msgs={MSGS} bottom={1478} top={740} left={64} right={W - 976} />
          <Composer f={f} texts={TYPED} lime={lime} top={1512} />
        </div>
        <Header f={f} close={close} />
      </div>
      <AbsoluteFill style={{background: 'radial-gradient(62% 40% at 50% 40%, rgba(6,3,14,0) 30%, rgba(6,3,14,.86) 100%)', opacity: dread}} />
      {close > 0.02 && f < T.roz - 2 ? (
        <div style={{position: 'absolute', left: 0, right: 0, top: 1220, textAlign: 'center', fontFamily: F.app, fontWeight: 700, fontSize: 150, letterSpacing: '-0.03em', color: '#fff', opacity: clamp01(close * 1.4), transform: `scale(${lerp(0.7, 1, close)})`}}>Who?</div>
      ) : null}
      {f >= T.roz - 2 && f < T.roz + 26 ? (
        <div style={{position: 'absolute', left: 820, top: 1370, width: 10, height: 10, marginLeft: -5, marginTop: -5, borderRadius: '50%', boxShadow: `0 0 0 ${3 + 60 * (1 - tw(f, T.roz, T.roz + 24, 0, 1))}px ${C.lime}`, transform: `scale(${1 + tw(f, T.roz - 2, T.roz + 24, 0, 1, E.outSoft) * 130})`, opacity: 1 - tw(f, T.roz + 6, T.roz + 24, 0, 1)}} />
      ) : null}
      <RateMe f={f} at={T.rate} />
      {flood >= 0 ? <Flood width={W} height={H} x={800} y={1400} {...surge(flood, 2300, 13)} blobs={splashBlobs(800, 1400, flood + 1, 1.1)} style={{position: 'absolute', inset: 0}} /> : null}
      <Grain />
      <Audio src={staticFile('audio/talk/mix.flac')} />
    </AbsoluteFill>
  );
};
