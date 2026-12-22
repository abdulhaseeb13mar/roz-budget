import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import type {IconName} from '../../app/icons';
import {Icon} from '../../app/ui';
import {Flood, splashBlobs, surge} from '../../gl/Flood';
import {GelDrop} from '../../gl/GelDrop';
import {E, clamp01, lerp, shake, spr, tw} from '../../lib/anim';
import {DarkStage, Grain, Shade} from '../../lib/stage';
import {Rise, fit} from '../../lib/type';
import {C, F, H, W, loadFonts} from '../../theme';
import {EndCard, type Cta} from '../shared/EndCard';
import {S, T} from './timeline';

loadFonts();

const EYE_Y = 1010;

/** A lid: the dark closes over the eye from above or below, `open` from 0 to 1. */
const lids = (open: number, x: number, y: number) => {
  const w = 500;
  const up = 330 * open;
  const dn = 250 * open;
  const p = `M ${x - w} ${y} C ${x - w * 0.55} ${y - up * 1.32}, ${x + w * 0.55} ${y - up * 1.32}, ${x + w} ${y} C ${x + w * 0.55} ${y + dn * 1.32}, ${x - w * 0.55} ${y + dn * 1.32}, ${x - w} ${y} Z`;
  return p;
};

/** The hook: an enormous wet eye that looks straight at you. */
const Eye: React.FC = () => {
  const f = useCurrentFrame();
  const you = S.at('who', 'you');
  // Where it looks: at you, left, right, and back at you when the voice says so.
  const glance = tw(f, 18, 25, 0, -1, E.inOut) + tw(f, 33, 41, 0, 2, E.inOut) + tw(f, you - 5, you + 3, 0, -1, E.inOut);
  const lx = glance * 150;
  const ly = Math.abs(glance) * 14;
  const blink = 1 - Math.max(0, 1 - Math.abs(f - 72) / 5);
  const shut = 1 - tw(f, T.blink, T.blink + 8, 0, 1, E.in);
  const open = Math.min(lerp(0.88, 1, spr(f, you - 4, 'pop')), Math.max(0.02, blink), Math.max(0.004, shut)) * tw(f, -10, 6, 0.4, 1, E.out);
  const pupil = 1 + 0.18 * spr(f, you, 'pop');
  // Shut, the lids are one line, and the line rises to become the rule at the top of the list.
  const closed = f >= T.blink + 8;
  const rise = tw(f, T.blink + 13, T.listIn, 0, 1, E.inOut);
  const lashes = 1 - tw(f, T.blink + 8, T.blink + 14, 0, 1, E.inSoft);
  const d = lids(open, W / 2, EYE_Y);
  const x = W / 2 + lx;
  const y = EYE_Y - 20 + ly;
  return (
    <AbsoluteFill>
      <svg width={0} height={0} style={{position: 'absolute'}}>
        <clipPath id="lids">
          <path d={d} />
        </clipPath>
      </svg>
      {closed ? null : (
        <AbsoluteFill style={{clipPath: 'url(#lids)', background: 'radial-gradient(60% 24% at 50% 52%, #fbfff0 0%, #e7f0cf 55%, #8fa061 100%)'}}>
        <GelDrop width={W} height={H} x={x} y={y} r={268} glow={0} style={{position: 'absolute', inset: 0}}>
          <div style={{position: 'absolute', left: x - 200, top: y - 200, width: 400, height: 400}}>
            <svg width={400} height={400} viewBox="-200 -200 400 400">
              {Array.from({length: 44}, (_, i) => (
                <line key={i} x1={0} y1={-92} x2={0} y2={-168 - (i % 3) * 7} stroke="rgba(30,60,0,.42)" strokeWidth={5} strokeLinecap="round" transform={`rotate(${(i * 360) / 44})`} />
              ))}
              <circle r={96 * pupil} fill={C.onLime} />
            </svg>
          </div>
        </GelDrop>
        <div style={{position: 'absolute', left: 0, right: 0, top: EYE_Y - 330 * open, height: 220, background: 'linear-gradient(to bottom, rgba(11,15,12,.62), rgba(11,15,12,0))'}} />
      </AbsoluteFill>
      )}
      <svg width={W} height={H} style={{position: 'absolute', inset: 0, overflow: 'visible'}}>
        {closed ? (
          <rect x={lerp(32, 84, rise)} y={lerp(EYE_Y - 8, 340, rise)} width={lerp(1016, 912, rise)} height={lerp(16, 4, rise)} rx={lerp(8, 2, rise)} fill={`color-mix(in srgb, ${C.lime} ${100 - rise * 100}%, ${C.border})`} />
        ) : (
          <path d={d} fill="none" stroke={C.lime} strokeWidth={16} strokeLinejoin="round" />
        )}
        {(lashes > 0 ? [-0.62, -0.36, -0.12, 0.12, 0.36, 0.62] : []).map((k) => {
          const bx = W / 2 + k * 500;
          const t = (k + 1) / 2;
          const by = EYE_Y - 330 * open * 1.32 * 3 * t * (1 - t) * 1.0;
          return <line key={k} x1={bx} y1={by - 22} x2={bx + k * 88 * lashes} y2={by - 22 - 92 * (0.55 + 0.45 * open) * lashes} stroke={C.lime} strokeWidth={16} strokeLinecap="round" />;
        })}
      </svg>
    </AbsoluteFill>
  );
};

const ROWS = [
  {q: 'Our servers', a: "don't exist"},
  {q: 'Advertisers', a: 'not invited'},
  {q: 'Trackers', a: 'none'},
  {q: 'You', a: 'everything'},
];
const ROW_Y = [470, 676, 882, 1088];

/** What "everything" includes. */
const YOURS: {icon: IconName; label: string}[] = [
  {icon: 'insights', label: 'Chart it'},
  {icon: 'search', label: 'Search it'},
  {icon: 'ios_share', label: 'Export it'},
];

/** The list: three names struck off, one let in. */
const Names: React.FC = () => {
  const f = useCurrentFrame();
  const drop = Math.max(0, f - T.whole - 14);
  return (
    <DarkStage glowY={52} glow={1}>
      <div style={{position: 'absolute', top: 268, left: 84, right: 84, display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', fontFamily: F.mono, fontWeight: 600, fontSize: 38, color: C.muted, opacity: tw(f, T.listIn, T.listIn + 12, 0, 1, E.outSoft) * (1 - tw(f, T.whole, T.whole + 10, 0, 1, E.in))}}>
        <span>Can see your spending</span>
        <span style={{color: C.lime}}>{f >= T.answers[3] ? '1' : '0'}</span>
      </div>
      <div style={{position: 'absolute', top: 340, left: 84, width: 912, height: 4, borderRadius: 2, background: C.border, transform: `scaleX(${1 - tw(f, T.whole, T.whole + 12, 0, 1, E.in)})`, transformOrigin: '0 50%'}} />
      {ROWS.map((r, i) => {
        if (f < T.asks[i] - 4) return null;
        const you = i === 3;
        const inn = tw(f, T.asks[i] - 4, T.asks[i] + 12, 0, 1, E.out);
        const ans = spr(f, T.answers[i] - 2, 'pop');
        const hit = f >= T.answers[i] - 2;
        const [sx, sy] = shake(f, T.answers[i], you ? 12 : 7, 10);
        const size = you ? 150 : Math.min(104, fit(r.q, 800, 800, -0.05));
        const strike = you ? 0 : tw(f, T.answers[i] - 1, T.answers[i] + 9, 0, 1, E.inOut);
        const fall = you ? 0 : Math.max(0, drop - i * 3);
        if (you) {
          return (
            <div key={r.q} style={{position: 'absolute', left: 60 + sx, top: 1096 + sy - (drop > 0 ? E.inOut(clamp01(drop / 26)) * 330 : 0), width: 960, height: 300, transform: `scale(${1 + 0.04 * Math.sin(clamp01((f - T.answers[i]) / 14) * Math.PI)})`}}>
              {hit ? <Shade color="rgba(185,243,74,.45)" blur={140} radius={64} scaleX={clamp01(ans)} /> : null}
              <div style={{position: 'absolute', inset: 0, borderRadius: 64, background: C.lime, transform: `scaleX(${hit ? clamp01(ans) : 0})`, transformOrigin: '0 50%'}} />
              <div style={{position: 'absolute', left: 48, top: 42, fontFamily: F.display, fontWeight: 900, fontSize: size, letterSpacing: '-0.055em', color: hit && ans > 0.4 ? C.onLime : C.text, lineHeight: 1, transform: `translateY(${(1 - inn) * 60}px)`, opacity: inn}}>You</div>
              {hit ? (
                <>
                  <div style={{position: 'absolute', left: 54, top: 200, fontFamily: F.display, fontWeight: 700, fontSize: 52, letterSpacing: '-0.035em', color: C.onLime, opacity: clamp01(ans * 2 - 0.6)}}>see everything.</div>
                  <div style={{position: 'absolute', right: 54, top: 60, transform: `scale(${ans}) rotate(${(1 - ans) * -90}deg)`}}>
                    <Icon name="check_circle" size={180} color={C.onLime} />
                  </div>
                </>
              ) : null}
              <div style={{position: 'absolute', left: 0, right: 0, top: 332, display: 'flex', gap: 24}}>
                {YOURS.map((y, k) => {
                  const s = spr(f, T.yours[k], 'pop');
                  return (
                    <div key={y.label} style={{flex: 1, height: 112, borderRadius: 40, border: `4px solid ${C.lime}`, background: C.limeSoft, boxSizing: 'border-box', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 12, transform: `translateY(${(1 - s) * -90}px) scale(${lerp(0.5, 1, s)})`, opacity: clamp01(s * 3), fontFamily: F.display, fontWeight: 700, fontSize: 35, letterSpacing: '-0.045em', color: C.lime, whiteSpace: 'nowrap'}}>
                      <Icon name={y.icon} size={48} color={C.lime} />
                      {y.label}
                    </div>
                  );
                })}
              </div>
            </div>
          );
        }
        return (
          <div key={r.q} style={{position: 'absolute', left: 84 + sx, top: ROW_Y[i] + sy + fall * fall * 1.7, width: 912, height: 160, transform: `rotate(${E.inSoft(clamp01(fall / 26)) * [14, -18, 12][i]}deg)`, transformOrigin: i % 2 ? '90% 50%' : '10% 50%'}}>
            <div style={{position: 'absolute', left: 0, top: 0, fontFamily: F.display, fontWeight: 800, fontSize: size, letterSpacing: '-0.05em', lineHeight: 1.1, whiteSpace: 'nowrap', color: `color-mix(in srgb, ${C.text} ${100 - strike * 62}%, ${C.bg})`, opacity: inn, transform: `translateY(${(1 - inn) * 70}px)`}}>
              {r.q}
              <span style={{position: 'absolute', left: -10, right: -10, top: '54%', height: 13, borderRadius: 8, background: C.error, transform: `scaleX(${strike}) rotate(-1.4deg)`, transformOrigin: '0 50%'}} />
            </div>
            {hit ? (
              <div style={{position: 'absolute', right: 0, top: 84, border: `6px solid ${C.error}`, color: C.error, background: 'rgba(11,15,12,.86)', borderRadius: 20, padding: '8px 24px 12px', fontFamily: F.display, fontWeight: 800, fontSize: 46, letterSpacing: '-0.03em', transform: `scale(${lerp(1.9, 1, ans)}) rotate(${[-5, 4, -4][i]}deg)`, opacity: clamp01(ans * 3), whiteSpace: 'nowrap'}}>{r.a}</div>
            ) : null}
          </div>
        );
      })}
      <div style={{position: 'absolute', top: 330, left: 0, right: 0}}>
        <Rise size={92} weight={800} words={[{text: "That's", at: T.whole + 4}, {text: 'the', at: S.at('whole', 'the') + 4}, {text: 'whole', at: S.at('whole', 'whole')}]} style={{display: f < T.whole + 4 ? 'none' : 'flex'}} />
        <Rise size={250} weight={900} color={C.lime} tracking={-0.055} words={[{text: 'list.', at: S.at('whole', 'list')}]} style={{display: f < T.whole + 4 ? 'none' : 'flex'}} />
      </div>
    </DarkStage>
  );
};

/** "The list": who gets to see your money. */
export const List: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  const flood = f - T.flood;
  return (
    <AbsoluteFill style={{background: C.bg2, overflow: 'hidden'}}>
      {f < T.listIn ? (
        <DarkStage glowY={52} glow={tw(f, T.blink, T.listIn, 1.5, 1, E.linear)}>
          <Eye />
          <div style={{position: 'absolute', top: 300, left: 0, right: 0}}>
            <Rise size={84} out={T.blink - 2} words={['Who', 'can', 'see'].map((w) => ({text: w, at: S.at('who', w) - 5}))} />
            <Rise size={fit('what you spend?', 900, 800, -0.035)} weight={800} color={C.lime} out={T.blink - 1} words={['what', 'you', 'spend?'].map((w) => ({text: w, at: S.at('who', w) - 5}))} />
          </div>
        </DarkStage>
      ) : null}
      {f >= T.listIn && f < T.endIn ? <Names /> : null}
      {flood >= 0 && f < T.endIn ? <Flood width={W} height={H} x={540} y={910} {...surge(flood, 2000, 13)} blobs={splashBlobs(540, 910, flood + 1, 1.1)} style={{position: 'absolute', inset: 0}} /> : null}
      {f >= T.endIn ? (
        <EndCard
          cta={cta}
          enter={T.endIn}
          name={S.at('end') - 2}
          lines={[
            {words: [['Your', S.at('end', 'Your') - 3], ['money', S.at('end', 'money') - 3], ['is', S.at('end', 'is') - 3]]},
            {words: [['nobody', S.at('end', 'nobody') - 3]]},
            {words: [["else's", S.at('end', "else's") - 3]], fill: 0.84},
            {words: [['business.', S.at('end', 'business') - 3]]},
          ]}
          top={520}
          ctaAt={T.cta}
        />
      ) : null}
      <Grain />
      <Audio src={staticFile('audio/list/mix.flac')} />
    </AbsoluteFill>
  );
};
