import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import {RestoreDialog, WelcomeScreen} from '../../app/RestoreScreens';
import {Badge, CATEGORIES, Home, Icon, Pages, SLICES, T as Text, type Category, type Row} from '../../app/ui';
import {Flood, splashBlobs, surge} from '../../gl/Flood';
import {Phone3D} from '../../gl/Phone3D';
import {PhoneScene, turned} from '../../gl/PhoneScene';
import {Shatter} from '../../gl/Shatter';
import {E, clamp01, lerp, money, rnd, shake, spr, tapAt, tw} from '../../lib/anim';
import {DarkStage, Grain} from '../../lib/stage';
import {Rise} from '../../lib/type';
import {C, F, H, W, loadFonts} from '../../theme';
import {EndCard, type Cta} from '../shared/EndCard';
import {FLOOR, cameraAt, phoneAt} from './motion';
import {S, T} from './timeline';

loadFonts();

const at = (id: string, word?: string, nth = 0) => S.at(id, word, nth);
const TOTAL = 3826.7;

/** How bright the broken screen can still get. */
const GLASS = 0.5;

/** Everything on the phone. The last entry is from yesterday, before the evening's backup. */
const DAYS: {label: string; rows: Row[]}[] = (() => {
  const kinds: [Category, string, number][] = [
    [CATEGORIES.groceries, 'Shopping', 82.3], [CATEGORIES.lunch, 'Food & Drinks', 12.5], [CATEGORIES.taxi, 'Transportation', 13.8], [CATEGORIES.coffee, 'Food & Drinks', 4.8],
    [CATEGORIES.restaurants, 'Food & Drinks', 46.2], [CATEGORIES.fuel, 'Vehicle', 52.4],
  ];
  const names = ['Yesterday', 'Mon, 21 Dec', 'Sun, 20 Dec', 'Sat, 19 Dec', 'Fri, 18 Dec', 'Thu, 17 Dec', 'Wed, 16 Dec', 'Tue, 15 Dec', 'Mon, 14 Dec', 'Sun, 13 Dec', 'Sat, 12 Dec', 'Fri, 11 Dec', 'Thu, 10 Dec', 'Wed, 9 Dec'];
  const times = ['6:20 pm', '1:05 pm', '9:05 am'];
  return names.map((label, d) => ({
    label,
    rows: times.slice(0, d === 0 ? 3 : 2 + (d % 2)).map((time, i) => {
      const [cat, group, amount] = kinds[d === 0 ? i : (d * 3 + i * 2) % kinds.length];
      return {cat, note: `${group} · ${time}`, amount: d === 0 ? amount : Math.round(amount * (0.7 + rnd(d * 9 + i) * 0.8) * 20) / 20};
    }),
  }));
})();

/** The home screen as it was: whipped through once, while someone says how much is on it. */
const Old: React.FC<{f: number}> = ({f}) => {
  const a = at('every', 'ever') - 8;
  const scroll = 1900 * (tw(f, a, a + 46, 0, 1, E.inOut) - tw(f, a + 58, a + 92, 0, 1, E.inOut));
  return <Home total={TOTAL} slices={SLICES} rows={[]} days={DAYS} todayTotal={0} time="8:12" scroll={scroll} />;
};

/** Struck glass: jagged spokes from the corner that landed, joined by broken rings. They shine in the lamp's light, whatever the screen does. */
const Cracks: React.FC<{light: number}> = ({light}) => {
  const [cx, cy] = [304, 196];
  const n = 17;
  const ring = [0, 26, 70, 135, 225, 345, 500, 700, 940];
  const pt = (i: number, k: number) => {
    const a = ((i + (rnd(i * 13 + k) - 0.5) * 0.55) / n) * Math.PI * 2;
    const r = ring[k] * (1 + (rnd(i * 7 + k * 3) - 0.5) * 0.34);
    return [cx + Math.cos(a) * r, cy + Math.sin(a) * r];
  };
  const spokes = Array.from({length: n}, (_, i) => `M${cx} ${cy} ${ring.slice(1, 4 + Math.round(rnd(i + 3) * 5)).map((_, k) => `L${pt(i, k + 1).join(' ')}`).join(' ')}`);
  const webs = Array.from({length: n * 5}, (_, j) => {
    const i = j % n;
    const k = 1 + Math.floor(j / n);
    return rnd(j + 50) < 0.62 - k * 0.07 ? `M${pt(i, k).join(' ')} L${pt((i + 1) % n, k).join(' ')}` : '';
  });
  const d = [...spokes, ...webs].join(' ');
  return (
    <svg width={412} height={915} style={{position: 'absolute', inset: 0, zIndex: 9}}>
      <path d={d} stroke="rgba(0,0,0,.75)" strokeWidth={3.4} fill="none" transform="translate(1.4 1.6)" />
      <path d={d} stroke={`rgba(235,245,240,${0.95 * light})`} strokeWidth={1.5} fill="none" />
      <circle cx={cx} cy={cy} r={13} fill={`rgba(240,250,245,${0.6 * light})`} />
    </svg>
  );
};

type Ping = {at: number; who: string; text: string; color: string; letter: string; hold: number};
const PINGS: Ping[] = [
  {at: T.buzz[0], who: 'Group chat', text: '12 new messages', color: '#60A5FA', letter: 'G', hold: 46},
  {at: T.buzz[1], who: 'Group chat', text: '47 new messages', color: '#60A5FA', letter: 'G', hold: 52},
  {at: T.buzz[2], who: 'Group chat', text: '112 new messages', color: '#60A5FA', letter: 'G', hold: 22},
  {at: T.buzz[3], who: 'Group chat', text: '113 new messages', color: '#60A5FA', letter: 'G', hold: 40},
  {at: T.mom, who: 'Mom', text: 'Careful with that phone!', color: '#FB7185', letter: 'M', hold: 62},
];
const Pings: React.FC<{f: number; top: number}> = ({f, top}) => (
  <>
    {PINGS.map((p) => {
      if (f < p.at || f > p.at + p.hold + 10) return null;
      const s = spr(f, p.at, 'pop');
      const out = tw(f, p.at + p.hold, p.at + p.hold + 9, 0, 1, E.in);
      const j = f < p.at + 20 ? Math.sin(f * 2.9) * 5 : 0;
      return (
        <div key={p.at} style={{position: 'absolute', left: 90, width: 852, top, boxSizing: 'border-box', borderRadius: 52, background: 'rgba(38,46,42,.96)', padding: '28px 34px', display: 'flex', alignItems: 'center', gap: 28, fontFamily: F.app, color: '#fff', transform: `translate(${j}px, ${(1 - s) * 150 + out * 70}px) scale(${lerp(0.6, 1, s) * lerp(1, 0.9, out)})`, opacity: clamp01(s * 3) * (1 - out), boxShadow: '0 30px 80px rgba(0,0,0,.55)'}}>
          <div style={{width: 108, height: 108, borderRadius: 54, background: p.color, display: 'grid', placeItems: 'center', fontSize: 58, fontWeight: 700, color: '#10151a', flexShrink: 0}}>{p.letter}</div>
          <div style={{minWidth: 0, whiteSpace: 'nowrap'}}>
            <div style={{fontSize: 40, fontWeight: 600, color: 'rgba(255,255,255,.75)', lineHeight: '48px'}}>{p.who} · now</div>
            <div style={{fontSize: 56, fontWeight: 700, letterSpacing: '-0.02em', lineHeight: '66px'}}>{p.text}</div>
          </div>
        </div>
      );
    })}
  </>
);

/** One expense, as it leaves one phone and comes back to the next. */
const Chip: React.FC<{cat: Category; amount: number; x: number; y: number; r: number; s: number; o?: number}> = ({cat, amount, x, y, r, s, o = 1}) => (
  <div style={{position: 'absolute', left: x, top: y, transform: `translate(-50%, -50%) rotate(${r}deg) scale(${s})`, opacity: o, display: 'flex', alignItems: 'center', gap: 16, background: 'rgba(29,36,32,.97)', border: `2px solid ${C.border}`, borderRadius: 40, padding: '14px 30px 14px 16px', boxShadow: '0 18px 50px rgba(0,0,0,.5)'}}>
    <Badge icon={cat.icon} color={cat.color} size={64} />
    <Text k="titleLarge" style={{fontSize: 40, lineHeight: '48px', fontWeight: 600}}>
      $ {money(amount)}
    </Text>
  </div>
);
const ITEMS = DAYS.flatMap((d) => d.rows).slice(0, 26);

/** What the narrator says, set like the label under an exhibit. */
const Says: React.FC<{rows: {words: [string, number][]; size: number; color?: string; weight?: number}[]; out: number; top?: number}> = ({rows, out, top = 232}) => (
  <div style={{position: 'absolute', left: 72, top}}>
    {rows.map((r, i) => (
      <Rise key={i} size={r.size} weight={r.weight ?? 900} color={r.color ?? '#fff'} align="left" out={out} lineHeight={1.08} gap={0.22} tracking={-0.05} words={r.words.map(([text, t]) => ({text, at: t - 3}))} />
    ))}
  </div>
);

/** The floor's point of view. */
const Under: React.FC<{f: number}> = ({f}) => {
  const p = clamp01((f - T.under) / (T.smash - T.under));
  const s = 0.16 + 2.62 * p ** 2.6;
  return (
    <AbsoluteFill style={{background: '#050608', overflow: 'hidden'}}>
      <div style={{position: 'absolute', left: 540 - 420, top: 620 - 420, width: 840, height: 840, borderRadius: '50%', background: 'radial-gradient(circle, rgba(255,226,180,.9) 0%, rgba(255,205,140,.28) 26%, rgba(255,190,120,0) 66%)'}} />
      <div style={{position: 'absolute', left: 540 - 206, top: 960 - 457, width: 412, height: 915, transform: `rotate(${lerp(-34, -7, p)}deg) scale(${s})`}}>
        <div style={{position: 'absolute', inset: -9, borderRadius: 52, background: '#0b0d0c', boxShadow: `0 0 ${70 / s}px rgba(0,0,0,.9)`}} />
        <div style={{position: 'absolute', inset: 0, borderRadius: 43, overflow: 'hidden'}}>
          <Home total={TOTAL} slices={SLICES} rows={[]} days={DAYS} todayTotal={0} time="8:12" />
        </div>
      </div>
    </AbsoluteFill>
  );
};

/** The new phone: welcome, the list of backups, and everything back in its place. */
const New: React.FC<{f: number}> = ({f}) => {
  const inn = spr(f, T.newIn, 'soft');
  const open = spr(f, T.press + 10, 'snap') * (1 - tw(f, T.home - 6, T.home + 2, 0, 1));
  const mark = tw(f, T.mark, T.mark + 10, 0, 1);
  const home = tw(f, T.home, T.home + 14, 0, 1, E.out);
  const p = tw(f, T.home + 6, T.cent, 0, 1, E.inOut);
  const kick = Math.exp(-Math.max(0, f - T.cent) / 7) * (f >= T.cent ? 1 : 0);
  return (
    <>
      <Phone3D width={W} height={H} x={540} y={1268 + (1 - inn) * 1500 - kick * 16} scale={1.5} yaw={lerp(-1.5, -0.14, inn) + Math.sin(f / 80) * 0.03} pitch={0.04} roll={0.02} sheen={f * 0.004} glow={0.35 + kick * 0.6} style={{position: 'absolute', inset: 0}}>
        <Pages time="6:41">
          {home < 1 ? (
            <WelcomeScreen press={tapAt(f, T.press)}>
              {open > 0 ? <RestoreDialog open={open} mark={mark} press={tapAt(f, T.pick)} busy={f >= T.pick + 3 ? 1 : 0} /> : null}
            </WelcomeScreen>
          ) : null}
          {home > 0 ? (
            <div style={{position: 'absolute', inset: 0, transform: `translateX(${(1 - home) * 420}px)`}}>
              <Home total={TOTAL * p} slices={SLICES} rows={[]} days={DAYS} todayTotal={0} />
            </div>
          ) : null}
        </Pages>
      </Phone3D>
      {ITEMS.map((it, i) => {
        const land = lerp(T.home + 16, T.cent - 4, i / (ITEMS.length - 1));
        const t = f - land + 24;
        if (t < 0 || t > 25) return null;
        const q = (t / 24) ** 1.7;
        const x0 = 540 + (rnd(i + 5) - 0.5) * 980;
        return <Chip key={i} cat={it.cat} amount={it.amount} x={lerp(x0, 540 + (x0 - 540) * 0.32, q)} y={lerp(380, 1010 + rnd(i) * 260, q)} r={(rnd(i + 8) - 0.5) * 50 * (1 - q)} s={lerp(1.05, 0.42, q)} o={clamp01(t / 5) * clamp01((25 - t) / 5)} />;
      })}
    </>
  );
};

/** "The Drop": what gravity does to a phone, and does not do to its numbers. */
export const Drop: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  const flood = f - T.flood;
  let picture: React.ReactNode;
  if (f < T.under) {
    const cam = cameraAt(f);
    const {pos, turn} = phoneAt(f);
    const on = tw(f, -20, 12, 0, 1);
    const air = f - T.tip - 16;
    picture = (
      <>
        <PhoneScene {...cam} pos={pos} turn={turn} floor={FLOOR} lamp={[-420, 1750, 760]} light={on * 1.4} screen={1.05} sheen={0.2 + pos[2] * 0.0004} width={W} height={H} style={{position: 'absolute', inset: 0}}>
          <Old f={f} />
        </PhoneScene>
        {air > 0
          ? ITEMS.slice(0, 11).map((it, i) => {
              const t = air - i * 4;
              if (t <= 0) return null;
              const a = (i / 11) * Math.PI * 2 + 0.5;
              const grow = E.outSoft(clamp01(t / 60));
              return <Chip key={i} cat={it.cat} amount={it.amount} x={540 + Math.cos(a) * 470 * grow} y={1150 + Math.sin(a) * 400 * grow - t * 3.4} r={(rnd(i) - 0.5) * 70 * grow} s={lerp(0.25, 0.75 + rnd(i + 4) * 0.4, grow)} o={clamp01(t / 8)} />;
            })
          : null}
        <Says out={T.buzz[0] + 6} rows={[{words: [['This', at('phone', 'This')], ['is', at('phone', 'is')]], size: 112, color: 'rgba(255,255,255,.72)', weight: 700}, {words: [['a', at('phone', 'a')], ['phone.', at('phone', 'phone')]], size: 148}]} />
        <Says
          out={T.buzz[3] + 24}
          rows={[
            {words: ['Every', 'expense'].map((w) => [w, at('every', w)]), size: 92},
            {words: ["you've", 'ever', 'logged'].map((w) => [w.replace("'", '’'), at('every', w)]), size: 70, color: 'rgba(255,255,255,.72)', weight: 700},
            {words: ['is', 'on', 'it.'].map((w) => [w, at('every', w)]), size: 92},
          ]}
        />
        <Says out={T.under - 8} rows={[{words: [['This…', at('gravity', 'This')], ['is', at('gravity', 'is')]], size: 112, color: 'rgba(255,255,255,.72)', weight: 700}, {words: [['gravity.', at('gravity', 'gravity')]], size: 168}]} />
        <Pings f={f} top={f < T.mom ? 548 : 556} />
      </>
    );
  } else if (f < T.light) {
    const since = f - T.smash;
    const crack = tw(f, T.smash, T.smash + 2, 0, 1);
    const slow = since - 5;
    const time = slow <= 0 ? 0 : (slow * 0.3 + Math.max(0, slow - 6) ** 1.35 * 0.42) / 60;
    const [sx, sy] = shake(f, T.smash, 40, 18);
    picture =
      since < 0 ? (
        <Under f={f} />
      ) : since < 78 ? (
        <AbsoluteFill style={{background: '#000', transform: `translate(${sx}px, ${sy}px) scale(1.04)`}}>
          <Shatter crack={crack} time={time} x={620} y={700} width={W} height={H} style={{position: 'absolute', inset: 0}}>
            <Under f={T.smash} />
          </Shatter>
          {since < 3 ? <AbsoluteFill style={{background: '#fff', opacity: 0.85 - since * 0.28}} /> : null}
        </AbsoluteFill>
      ) : null;
  } else if (f < T.newIn) {
    const t = f - T.light;
    // A tired tube light coming on.
    const lamp = t < 3 ? 1 : t < 9 ? 0.05 : t < 12 ? 0.8 : t < 19 ? 0.1 : 0.92 + 0.08 * Math.sin(f);
    const glitch = rnd(Math.floor(f / 3) + 3);
    const dying = f < at('was', 'phone') + 14 ? (glitch > 0.45 ? 0.42 : 0.12) : tw(f, at('was', 'phone') + 14, at('was', 'phone') + 24, 0.3, 0);
    picture = (
      <>
        <PhoneScene eye={[300 - t * 0.5, FLOOR + 1880, 2080]} look={[0, FLOOR + 110, 780]} fov={38} tilt={-0.05} pos={[0, FLOOR + 13, 800]} turn={turned(-Math.PI / 2, 0.42)} floor={FLOOR} lamp={[-260, FLOOR + 2100, 1150]} light={lamp * 1.15} warm={0.15} screen={GLASS} spill={dying} dead={1} width={W} height={H} style={{position: 'absolute', inset: 0}}>
          <div style={{position: 'absolute', inset: 0, transform: `translateX(${glitch > 0.75 ? 9 : 0}px)`}}>
            <Home total={TOTAL} slices={SLICES} rows={[]} days={DAYS} todayTotal={0} time="8:12" />
          </div>
          <div style={{position: 'absolute', left: 0, right: 0, top: 120 + glitch * 600, height: 34, background: `rgba(185,243,74,${glitch * 0.4})`, zIndex: 8}} />
          <div style={{position: 'absolute', inset: 0, background: '#000', opacity: 1 - (dying / GLASS) ** (1 / 2.2), zIndex: 8}} />
          <Cracks light={(0.66 + 0.34 * clamp01(dying / 0.42)) * lamp ** 0.45} />
        </PhoneScene>
        <Says out={T.newIn} rows={[{words: [['This', at('was', 'This')], ['was', at('was', 'was')]], size: 112, color: 'rgba(255,255,255,.72)', weight: 700}, {words: [['a', at('was', 'a')], ['phone.', at('was', 'phone')]], size: 148}]} />
      </>
    );
  } else if (f < T.endIn) {
    const same = spr(f, T.cent, 'pop');
    picture = (
      <>
        <DarkStage glowY={62} glow={1.5} />
        <New f={f} />
        <Says out={at('backup', 'And') - 16} rows={[{words: [['This', at('new', 'This')], ['is', at('new', 'is')]], size: 112, color: 'rgba(255,255,255,.72)', weight: 700}, {words: [['a', at('new', 'a')], ['new', at('new', 'new')], ['one.', at('new', 'one')]], size: 134, color: C.lime}]} />
        <Says
          out={at('backup', 'It') - 14}
          rows={[
            {words: [['And', at('backup', 'And')], ['this', at('backup', 'this')], ['is', at('backup', 'is')]], size: 72, color: 'rgba(255,255,255,.72)', weight: 700},
            {words: [['last', at('backup', 'last')], ['night’s', at('backup', "night's")]], size: 104, color: C.lime},
            {words: [['backup.', at('backup', 'backup')]], size: 104, color: C.lime},
          ]}
        />
        <Says
          out={T.home - 8}
          rows={[
            {words: [['It', at('backup', 'It')], ['made', at('backup', 'made')]], size: 128},
            {words: [['itself.', at('backup', 'itself')]], size: 128},
          ]}
        />
        {/* The honest small print. */}
        {f >= at('backup', 'made') - 4 && f < T.home + 10 ? (
          <div style={{position: 'absolute', left: 0, right: 0, top: 1330, display: 'flex', justifyContent: 'center', opacity: tw(f, at('backup', 'made') - 4, at('backup', 'made') + 8, 0, 1) * tw(f, T.home, T.home + 10, 1, 0)}}>
            <div style={{display: 'flex', alignItems: 'center', gap: 26, background: 'rgba(8,11,9,.96)', border: `2px solid ${C.border}`, borderRadius: 40, padding: '24px 42px 24px 32px', fontFamily: F.app, fontWeight: 600, fontSize: 45, lineHeight: '58px', color: C.text, boxShadow: '0 24px 70px rgba(0,0,0,.6)'}}>
              <Icon name="cloud_done" size={76} color={C.lime} />
              <div>
                Connect Google Drive once.
                <br />
                Then it’s automatic.
              </div>
            </div>
          </div>
        ) : null}
        <Says out={T.flood - 4} rows={[{words: [['Everything’s', at('back', "Everything's")]], size: 100}, {words: [['back.', at('back', 'back')]], size: 100}]} />
        {f >= T.cent - 14 && f < T.flood ? (
          <div style={{position: 'absolute', left: 72, top: 450, display: 'flex', alignItems: 'center', gap: 20, background: C.lime, color: C.onLime, borderRadius: 999, padding: '14px 36px 16px 22px', fontFamily: F.display, fontWeight: 800, fontSize: 50, letterSpacing: '-0.045em', transform: `scale(${lerp(0.6, 1, same)})`, transformOrigin: '0 50%', opacity: clamp01(same * 3)}}>
            <Icon name="check_circle" size={62} color={C.onLime} />
            Down to the cent
          </div>
        ) : null}
      </>
    );
  } else {
    picture = (
      <EndCard
        cta={cta}
        enter={T.endIn}
        name={at('end') - 3}
        lines={[
          {words: ['Drop', 'your'].map((w) => [w, at('end', w) - 3])},
          {words: [['phone.', at('end', 'phone') - 3]]},
          {words: [['Not', at('end', 'Not') - 3], ['your', at('end', 'your', 1) - 3]], fill: 0.86},
          {words: [['numbers.', at('end', 'numbers') - 3]]},
        ]}
        ctaAt={T.cta}
        top={500}
      />
    );
  }
  return (
    <AbsoluteFill style={{background: '#000', overflow: 'hidden'}}>
      {picture}
      {flood >= 0 && f < T.endIn ? <Flood width={W} height={H} x={540} y={1200} {...surge(flood, 2300, 13)} blobs={splashBlobs(540, 1200, flood + 1, 1.1)} style={{position: 'absolute', inset: 0}} /> : null}
      <Grain />
      <Audio src={staticFile('audio/drop/mix.flac')} />
    </AbsoluteFill>
  );
};

