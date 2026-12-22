import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {Icon} from '../../app/ui';
import {E, clamp01, shake, spr, tw} from '../../lib/anim';
import {Shade} from '../../lib/stage';
import {Rise} from '../../lib/type';
import {C, F, W} from '../../theme';
import {S, T} from './timeline';

const Notice: React.FC<{title: string; body: string; alert?: boolean}> = ({title, body, alert}) => (
  <div style={{position: 'relative', width: 900}}>
    {alert ? <Shade color="rgba(248,113,113,.28)" blur={120} radius={48} /> : null}
    <Shade color={`rgba(0,0,0,${alert ? 0.6 : 0.55})`} blur={90} y={40} radius={48} />
    <div
      style={{
        position: 'relative',
        padding: '34px 40px 38px 36px',
        borderRadius: 48,
        background: alert ? 'linear-gradient(180deg, #3a1a1c, #2a1315)' : 'linear-gradient(180deg, #262a33, #1d2027)',
        boxShadow: `inset 0 1.5px 0 ${alert ? 'rgba(255,190,190,.28)' : 'rgba(255,255,255,.14)'}`,
        display: 'flex',
        gap: 30,
        fontFamily: F.app,
        color: '#fff',
      }}
    >
      <div style={{width: 112, height: 112, borderRadius: 30, flexShrink: 0, display: 'grid', placeItems: 'center', background: alert ? 'linear-gradient(160deg, #ff8a80, #d43c3c)' : 'linear-gradient(160deg, #8f9bb3, #5b6478)'}}>
        <Icon name={alert ? 'warning' : 'pie_chart'} size={68} color="#fff" />
      </div>
      <div style={{flex: 1}}>
        <div style={{display: 'flex', justifyContent: 'space-between', fontSize: 31, color: 'rgba(255,255,255,.62)', fontWeight: 500}}>
          <span>Budget app</span>
          <span>now</span>
        </div>
        <div style={{fontSize: 50, fontWeight: 700, lineHeight: '64px', letterSpacing: '-0.01em'}}>{title}</div>
        <div style={{fontSize: 38, lineHeight: '50px', color: 'rgba(255,255,255,.82)'}}>{body}</div>
      </div>
    </div>
  </div>
);

export const CARD_Y = 1010;

/** The two notifications: what it charged you, then what it has to say about that. */
export const Cards: React.FC<{y?: number}> = ({y = CARD_Y}) => {
  const f = useCurrentFrame();
  const second = S.at('over', "you're") - 4;
  const p = spr(f, second, 'snap');
  const push = spr(f, second, 'soft');
  return (
    <>
      <div style={{position: 'absolute', left: (W - 900) / 2, top: y - 110 + push * 236, transform: `scale(${1 - push * 0.07})`, filter: `brightness(${1 - push * 0.35})`}}>
        <Notice title="Payment received: $9.99" body="Thanks for being Premium!" />
      </div>
      {f >= second ? (
        <div style={{position: 'absolute', left: (W - 900) / 2, top: y - 110, transform: `translateY(${(1 - p) * -260}px) scale(${0.86 + p * 0.14})`, opacity: clamp01(p * 2.4)}}>
          <Notice alert title="You're over budget" body="By $9.99 this month." />
        </div>
      ) : null}
    </>
  );
};

export const S2Over: React.FC = () => {
  const f = useCurrentFrame();
  const hit = S.at('over', 'budget');
  const [sx, sy] = shake(f, hit, 10, 16);
  const out = T.adsIn;
  const leave = tw(f, out - 2, out + 12, 0, 1, E.in);
  const red = tw(f, S.at('over', "you're"), hit + 8, 0, 1, E.outSoft);
  return (
    <AbsoluteFill style={{background: '#090a0d', transform: `translate(${sx}px, ${sy}px)`}}>
      <AbsoluteFill style={{background: 'radial-gradient(80% 46% at 50% 50%, rgba(110,130,170,.16), rgba(9,10,13,0))'}} />
      <AbsoluteFill style={{opacity: red, background: 'radial-gradient(90% 52% at 50% 50%, rgba(248,80,80,.26), rgba(9,10,13,0))'}} />
      <AbsoluteFill style={{transform: `translateY(${-leave * 1700}px)`}}>
        <div style={{position: 'absolute', top: 372, left: 0, right: 0}}>
          <Rise size={78} words={['To', 'tell', 'you...'].map((w) => ({text: w.replace('...', '…'), at: S.at('over', w) - 3}))} />
          <div style={{height: 14}} />
          <Rise size={118} weight={800} color={C.error} words={["you're", 'over'].map((w) => ({text: w, at: S.at('over', w) - 3}))} />
          <Rise size={118} weight={800} color={C.error} words={[{text: 'budget.', at: hit - 3}]} />
        </div>
        <Cards />
      </AbsoluteFill>
    </AbsoluteFill>
  );
};
