import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import {AddExpense, CATEGORIES, Home, Icon, InsightsScreen, Pages, SLICES, type Category, type KeyName} from '../../app/ui';
import {Flood, splashBlobs, surge} from '../../gl/Flood';
import {Phone3D} from '../../gl/Phone3D';
import {E, clamp01, lerp, shake, spr, tapAt, tw} from '../../lib/anim';
import {Grain, Shade} from '../../lib/stage';
import {Rise, fit} from '../../lib/type';
import {C, F, H, W, loadFonts} from '../../theme';
import {AdButton} from '../shared/AdButton';
import {EndCard, type Cta} from '../shared/EndCard';
import {RUNS, S, T} from './timeline';

loadFonts();

const ITEMS: {cat: Category; amount: string; label: string}[] = [
  {cat: CATEGORIES.lunch, amount: '12.50', label: 'Lunch'},
  {cat: CATEGORIES.coffee, amount: '4.80', label: 'Coffee'},
  {cat: CATEGORIES.taxi, amount: '13.80', label: 'Taxi'},
];

const Tube: React.FC<{a: string; b: string; fill: number}> = ({a, b, fill}) => (
  <div style={{width: 92, height: 218, borderRadius: '14px 14px 46px 46px', border: '7px solid rgba(255,255,255,.9)', overflow: 'hidden', display: 'flex', flexDirection: 'column', justifyContent: 'flex-end'}}>
    <div style={{height: 82 * fill, background: a}} />
    <div style={{height: 92, background: b}} />
  </div>
);

/** The other app, which would love to help right after this. */
const Rival: React.FC = () => {
  const f = useCurrentFrame();
  const left = Math.max(0, Math.ceil(((T.zero - f) / (T.zero - T.go)) * 5));
  const count = f < T.go ? 5 : left;
  const ready = f >= T.zero;
  const second = f >= T.second;
  const p = clamp01((f - T.go) / (T.zero - T.go));
  const pulse = 1 + 0.05 * Math.sin(f / 3.5);
  const [sx, sy] = shake(f, T.second, 16, 14);
  const press = tapAt(f, T.skipTap);
  const start = spr(f, T.second, 'pop');
  // A fingertip.
  const hand = tw(f, T.skipTap - 16, T.skipTap - 2, 0, 1, E.out) * (1 - tw(f, T.skipTap + 5, T.skipTap + 14, 0, 1, E.in));
  return (
    <div style={{position: 'absolute', left: 0, top: 0, width: W, height: 960, overflow: 'hidden', background: second ? '#2b1055' : '#0a62d0', transform: `translate(${sx}px, ${sy}px)`}}>
      {second ? (
        <AbsoluteFill style={{height: 960, background: 'linear-gradient(150deg,#5b2bd9,#d8349b 65%,#ff8a3c)', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', gap: 26, fontFamily: F.app, color: '#fff', transform: `scale(${lerp(1.2, 1, start)})`, paddingTop: 110, boxSizing: 'border-box'}}>
          <svg width={190} height={146} viewBox="0 0 130 100">
            <path d="M10 88 L2 22 L38 50 L65 6 L92 50 L128 22 L120 88 Z" fill="#ffc83d" />
          </svg>
          <div style={{fontSize: 92, fontWeight: 900, letterSpacing: '-0.02em'}}>Hate ads?</div>
          <AdButton bg="#ffc83d" color="#1a1030" size={50}>
            Go Premium · $9.99/mo
          </AdButton>
        </AbsoluteFill>
      ) : (
        <AbsoluteFill style={{height: 960, background: 'linear-gradient(180deg,#19c3ff,#0a62d0)', fontFamily: F.app, color: '#fff'}}>
          {Array.from({length: 7}, (_, i) => (
            <div key={i} style={{position: 'absolute', left: ((i * 197 + f * 1.4) % 1300) - 110, top: 180 + ((i * 263) % 620), width: 60 + (i % 3) * 40, height: 60 + (i % 3) * 40, borderRadius: '50%', background: 'rgba(255,255,255,.13)'}} />
          ))}
          <div style={{position: 'absolute', top: 318, left: 0, right: 0, textAlign: 'center', fontSize: 76, fontWeight: 900, letterSpacing: '-0.02em', transform: `rotate(${Math.sin(f / 14) * 1.6}deg)`}}>Only 1% can solve this!</div>
          <div style={{position: 'absolute', top: 440, left: 0, right: 0, display: 'flex', gap: 34, justifyContent: 'center'}}>
            {[['#ff3d6e', '#ffd426'], ['#38e07b', '#ff3d6e'], ['#ffd426', '#38e07b'], ['#ff3d6e', '#38e07b']].map((c, i) => (
              <div key={i} style={{transform: `translateY(${-Math.max(0, Math.sin(f / 11 - i * 1.3)) * 34}px) rotate(${Math.sin(f / 11 - i * 1.3) * 5}deg)`}}>
                <Tube a={c[0]} b={c[1]} fill={0.6 + 0.4 * Math.sin(f / 17 + i)} />
              </div>
            ))}
          </div>
          <div style={{position: 'absolute', top: 722, left: 0, right: 0, display: 'flex', justifyContent: 'center', transform: `scale(${pulse})`}}>
            <AdButton bg="#38e07b" color="#053b1b" size={52}>
              PLAY NOW
            </AdButton>
          </div>
        </AbsoluteFill>
      )}
      <div style={{position: 'absolute', left: 54, top: 232, display: 'flex', gap: 14, alignItems: 'center', fontFamily: F.app}}>
        <div style={{background: '#ffd426', color: '#111', fontWeight: 800, fontSize: 38, borderRadius: 12, padding: '8px 18px'}}>{second ? 'Ad 2 of 2' : 'Ad 1 of 2'}</div>
      </div>
      <div style={{position: 'absolute', right: 0, bottom: 34, height: 104, display: 'flex', alignItems: 'center', gap: 20, background: ready && !second ? '#fff' : 'rgba(0,0,0,.72)', color: ready && !second ? '#111' : '#fff', fontFamily: F.app, fontWeight: 700, fontSize: 46, padding: '0 40px', transform: `scale(${1 - press * 0.08})`, transformOrigin: '100% 50%'}}>
        {second ? `Skip in ${30 - Math.floor((f - T.second) / 60)}` : ready ? 'Skip ad' : `Skip in ${count}`}
        {ready && !second ? (
          <svg width={44} height={44} viewBox="0 0 24 24">
            <path d="M5 4.5v15l10-7.5zM16.500 4.500h3v15h-3z" fill="#111" />
          </svg>
        ) : (
          <svg width={58} height={58} viewBox="-30 -30 60 60">
            <circle r={24} fill="none" stroke="rgba(255,255,255,.3)" strokeWidth={7} />
            <circle r={24} fill="none" stroke="#ffd426" strokeWidth={7} strokeDasharray={151} strokeDashoffset={151 * (second ? 1 : p)} transform="rotate(-90)" />
          </svg>
        )}
      </div>
      <div style={{position: 'absolute', left: 0, bottom: 0, height: 12, width: `${(second ? tw(f, T.second, T.second + 900, 0, 1, E.linear) : p) * 100}%`, background: '#ffd426'}} />
      {hand > 0.01 ? (
        <div style={{position: 'absolute', left: 905, top: 874, width: 124, height: 124, marginLeft: -62, marginTop: -62, borderRadius: '50%', background: `rgba(20,22,28,${0.30 + press * 0.2})`, border: '5px solid rgba(255,255,255,.95)', boxShadow: '0 10px 30px rgba(0,0,0,.45)', boxSizing: 'border-box', opacity: hand, transform: `scale(${lerp(1.9, 1, hand) * (1 - press * 0.28)})`}} />
      ) : null}
    </div>
  );
};

/** Roz Budget, getting on with it. */
const Us: React.FC = () => {
  const f = useCurrentFrame();
  const run = f < RUNS[0].save + 12 ? 0 : f < RUNS[1].save + 12 ? 1 : 2;
  const r = RUNS[run];
  const item = ITEMS[run];
  const over = f >= RUNS[2].save + 12;
  const typed = over ? '' : r.keys.filter(([, at]) => f >= at).map(([k]) => k).join('');
  const press: Partial<Record<KeyName, number>> = {};
  for (const [k, at] of r.keys) press[k as KeyName] = Math.max(press[k as KeyName] ?? 0, tapAt(f, at));
  press.save = Math.max(...RUNS.map((x) => tapAt(f, x.save - 1)));
  const chosen = !over && f >= r.cat;
  const doneCount = RUNS.filter((x) => f >= x.save).length;
  const last = doneCount ? RUNS[doneCount - 1].save : -100;
  const banner = spr(f, last + 1, 'snap') * (1 - tw(f, last + 40, last + 52, 0, 1, E.in));
  const kick = Math.exp(-Math.max(0, f - last) / 6) * (doneCount ? 1 : 0);
  // With all that time left over: a look at the list, then at where the month went.
  const homeIn = tw(f, RUNS[2].save + 16, RUNS[2].save + 32, 0, 1, E.out);
  const statsIn = tw(f, RUNS[2].save + 54, RUNS[2].save + 70, 0, 1, E.out);
  return (
    <div style={{position: 'absolute', left: 0, top: 960, width: W, height: 960, overflow: 'hidden', background: C.lime}}>
      <div style={{position: 'absolute', left: 96, top: 290, width: 640, height: 1500, borderRadius: 120, background: 'rgba(30,50,0,.40)', filter: 'blur(46px)'}} />
      <Phone3D width={W} height={H} x={372} y={956 - kick * 14} scale={1.42} yaw={-0.2 + Math.sin(f / 60) * 0.05} pitch={0.1} roll={-0.015} sheen={f * 0.003} style={{position: 'absolute', left: 0, top: 0}}>
        <Pages>
          {homeIn < 1 ? (
            <AddExpense amount={typed === '' ? '0' : typed} category={chosen ? item.cat : null} categoryPop={spr(f, r.cat, 'pop')} press={press} chipPress={tapAt(f, r.cat)} suggested={[item.cat, ...[CATEGORIES.lunch, CATEGORIES.coffee, CATEGORIES.fuel, CATEGORIES.taxi, CATEGORIES.groceries].filter((c) => c.name !== item.cat.name)]} banner={clamp01(banner)} bannerText={doneCount ? `$ ${ITEMS[doneCount - 1].amount} · ${ITEMS[doneCount - 1].cat.name}` : ''} />
          ) : null}
          {homeIn > 0 && statsIn < 1 ? (
            <div style={{position: 'absolute', inset: 0, transform: `translateX(${(1 - homeIn) * 420 - statsIn * 130}px)`}}>
              <Home
                total={3826.7}
                slices={SLICES}
                rows={[...ITEMS].reverse().map((it) => ({cat: it.cat, note: `${it.cat.group} · 1:05 pm`, amount: Number(it.amount)}))}
              />
            </div>
          ) : null}
          {statsIn > 0 ? (
            <div style={{position: 'absolute', inset: 0, transform: `translateX(${(1 - statsIn) * 420}px)`}}>
              <InsightsScreen grow={tw(f, RUNS[2].save + 62, RUNS[2].save + 100, 0, 1, E.inOut)} />
            </div>
          ) : null}
        </Pages>
      </Phone3D>
      <div style={{position: 'absolute', left: 716, top: 96, display: 'flex', flexDirection: 'column', gap: 26}}>
        {ITEMS.map((it, i) => {
          const s = spr(f, RUNS[i].save, 'pop');
          return (
            <div key={it.label} style={{width: 262, height: 118, borderRadius: 34, border: `4px ${f >= RUNS[i].save ? 'solid' : 'dashed'} ${f >= RUNS[i].save ? C.onLime : 'rgba(11,15,12,.35)'}`, boxSizing: 'border-box', position: 'relative'}}>
              {f >= RUNS[i].save ? (
                <div style={{position: 'absolute', inset: -4, borderRadius: 34, background: C.onLime, color: C.lime, display: 'flex', alignItems: 'center', gap: 14, padding: '0 22px', transform: `scale(${s})`, fontFamily: F.display, fontWeight: 800, fontSize: 34, letterSpacing: '-0.04em'}}>
                  <Icon name="check_circle" size={54} color={C.lime} />
                  {it.label}
                </div>
              ) : null}
            </div>
          );
        })}
      </div>
    </div>
  );
};

const LINES: {id: string; words: [string, number][]; out: number}[] = (() => {
  const d = (w: string, i: number) => S.at('done', w, i) - 3;
  const third = S.end('done') + 22;
  return [
    {id: 'l', words: [['Lunch,', d('Lunch', 0)], ['done.', d('done', 0)]], out: d('Coffee', 0) - 9},
    {id: 'c', words: [['Coffee,', d('Coffee', 0)], ['done.', d('done', 1)]], out: d('Taxi', 0) - 9},
    {id: 't', words: [['Taxi,', d('Taxi', 0)], ['done.', d('done', 2)]], out: third},
  ];
})();

/** What is being said, in the lime space above the phone. */
const Says: React.FC = () => (
  <>
    {LINES.map((l) => (
      <div key={l.id} style={{position: 'absolute', left: 54, top: 1080}}>
        <Rise size={70} weight={800} color={C.onLime} align="left" gap={0.2} out={l.out} words={l.words.map(([text, at]) => ({text, at}))} />
      </div>
    ))}
    <div style={{position: 'absolute', left: 54, top: 1070}}>
      <Rise size={88} weight={900} color={C.onLime} align="left" gap={0.2} out={S.at('look', 'You') - 8} words={[{text: 'Oh,', at: S.at('look', 'Oh') - 3}, {text: 'look.', at: S.at('look', 'look') - 3}]} />
    </div>
    <div style={{position: 'absolute', left: 54, top: 1078}}>
      {[['You', 'can', 'skip'], ['the', 'ad', 'now.']].map((row) => (
        <Rise key={row[0]} size={66} weight={900} color={C.onLime} align="left" gap={0.2} lineHeight={1.08} words={row.map((w) => ({text: w, at: S.at('look', w) - 3}))} />
      ))}
    </div>
  </>
);

/** "Skip ad": one lunch, two apps, a fair race. */
export const Skip: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  const flood = f - T.flood;
  const logged = RUNS.filter((r) => f >= r.save).length;
  const lastSave = logged ? RUNS[logged - 1].save : 0;
  const go = spr(f, T.go - 2, 'snap');
  const goOut = tw(f, T.go + 16, T.go + 26, 0, 1, E.in);
  const open = tw(f, T.go - 4, T.go + 14, 0, 1, E.inOutHard);
  const word = (w: string, at: number, size: number, color: string) => {
    const s = spr(f, at - 3, 'snap');
    return (
      <span style={{display: 'inline-block', fontFamily: F.display, fontWeight: 900, fontSize: size, letterSpacing: '-0.055em', lineHeight: 1, color, transform: `scale(${lerp(1.5, 1, s)})`, opacity: clamp01(s * 3), whiteSpace: 'nowrap'}}>{w}</span>
    );
  };
  return (
    <AbsoluteFill style={{background: C.bg2, overflow: 'hidden'}}>
      {f < T.endIn ? (
        <>
          <Rival />
          <Us />
          <Says />
          {/* The shutters carry the rules of the race, then part on "Go". */}
          <div style={{position: 'absolute', left: 0, top: 0, width: W, height: 960, background: '#1b1e26', transform: `translateY(${-open * 980}px)`, display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'flex-end', paddingBottom: 90, boxSizing: 'border-box', gap: 10}}>
            {word('Two budget', -8, fit('Two budget', 900, 900, -0.055), '#fff')}
            {word('apps.', S.at('setup', 'apps'), 220, '#fff')}
          </div>
          <div style={{position: 'absolute', left: 0, top: 960, width: W, height: 960, background: C.lime, transform: `translateY(${open * 980}px)`, display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'flex-start', paddingTop: 90, boxSizing: 'border-box', gap: 10}}>
            {word('One', S.at('setup', 'One'), 220, C.onLime)}
            {word('lunch.', S.at('setup', 'lunch'), fit('lunch.', 900, 900, -0.055), C.onLime)}
          </div>
          <div style={{position: 'absolute', left: 0, top: 952, width: W, height: 16, background: C.bg}} />
          {open > 0.6 ? (
            <>
              <div style={{position: 'absolute', left: 54, top: 852, opacity: clamp01((open - 0.6) * 3), background: '#1b1e26', color: '#fff', fontFamily: F.app, fontWeight: 700, fontSize: 38, borderRadius: 999, padding: '16px 30px', boxShadow: '0 10px 30px rgba(0,0,0,.35)'}}>Other app · 0 logged</div>
              <div style={{position: 'absolute', left: 54, top: 990, opacity: clamp01((open - 0.6) * 3), background: C.onLime, color: C.lime, fontFamily: F.app, fontWeight: 700, fontSize: 38, borderRadius: 999, padding: '16px 30px', transform: `scale(${1 + 0.16 * Math.exp(-Math.max(0, f - lastSave) / 7) * (logged ? 1 : 0)})`, transformOrigin: '0 50%'}}>Roz Budget · {logged} logged</div>
            </>
          ) : null}
          {go > 0 && goOut < 1 ? (
            <div style={{position: 'absolute', inset: 0, display: 'grid', placeItems: 'center', opacity: 1 - goOut}}>
              <div style={{position: 'relative', width: 470, height: 470, transform: `scale(${go * (1 + goOut * 0.6)})`}}>
                <Shade color="rgba(0,0,0,.5)" blur={90} y={30} radius="50%" />
                <div style={{position: 'absolute', inset: 0, borderRadius: '50%', background: C.onLime, display: 'grid', placeItems: 'center'}}>
                  <span style={{fontFamily: F.display, fontWeight: 900, fontSize: 190, letterSpacing: '-0.06em', color: C.lime, lineHeight: 1}}>Go.</span>
                </div>
              </div>
            </div>
          ) : null}
          {flood >= 0 ? <Flood width={W} height={H} x={420} y={1300} {...surge(flood, 2300, 12)} blobs={splashBlobs(420, 1300, flood + 1, 1.1)} style={{position: 'absolute', inset: 0}} /> : null}
        </>
      ) : (
        <EndCard
          cta={cta}
          enter={T.endIn}
          name={S.at('end') - 2}
          lines={[
            {words: [['No', S.at('end', 'No') - 3], ['ads.', S.at('end', 'ads') - 3]]},
            {words: [['Not', S.at('end', 'Not') - 3], ['now.', S.at('end', 'now') - 3]]},
            {words: [['Not', S.at('end', 'Not', 1) - 3], ['ever.', S.at('end', 'ever') - 3]]},
          ]}
          ctaAt={T.cta}
        />
      )}
      <Grain />
      <Audio src={staticFile('audio/skip/mix.flac')} />
    </AbsoluteFill>
  );
};
