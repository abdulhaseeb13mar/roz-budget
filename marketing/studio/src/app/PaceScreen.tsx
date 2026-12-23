import React from 'react';
import {C} from '../theme';
import {clamp01} from '../lib/anim';
import {BottomNav, Card, Donut, HighlightRow, Icon, Screen, T, type Slice} from './ui';

const DAYS = 31;
const TOP = 6000;
/** Running totals by day. `spent` stops at today. All figures are made up. */
const spent = [1450, 1450, 1872, 1872, 1962, 2047, 2657, 2897, 3159];
const PARTS: Slice[] = [
  {name: 'Housing', color: C.amber, amount: 1450},
  {name: 'Vehicle', color: C.violet, amount: 610},
  {name: 'Shopping', color: C.sky, amount: 422},
  {name: 'Food & Drinks', color: C.orange, amount: 262},
  {name: 'Fun', color: C.green, amount: 240},
  {name: 'Gifts', color: C.rose, amount: 175},
];
const usual = Array.from({length: DAYS}, (_, i) => 1450 + 2385 * ((i / (DAYS - 1)) * 0.93 + 0.07 * Math.sin((i / (DAYS - 1)) * Math.PI * 0.5)));
const previous = Array.from({length: DAYS}, (_, i) => 1450 + 2440 * Math.pow(i / (DAYS - 1), 0.9) + Math.sin(i * 1.7) * 38 * (i > 0 ? 1 : 0));

const W = 346;
const H = 172;
const x = (i: number) => 28 + (i / (DAYS - 1)) * (W - 32);
const y = (v: number) => H - 20 - (v / TOP) * (H - 30);
const line = (v: number[], grow = 1) => {
  const n = Math.max(0, (v.length - 1) * grow);
  const whole = Math.floor(n);
  const pts = v.slice(0, whole + 1).map((p, i) => [x(i), y(p)]);
  if (whole < v.length - 1) pts.push([x(n), y(v[whole] + (v[whole + 1] - v[whole]) * (n - whole))]);
  return {d: `M${pts.map((p) => p.join(' ')).join(' L')}`, end: pts[pts.length - 1]};
};

const Key: React.FC<{color: string; label: string}> = ({color, label}) => (
  <div style={{display: 'flex', alignItems: 'center', gap: 4}}>
    <div style={{width: 10, height: 10, borderRadius: 5, background: color}} />
    <T k="labelMedium" color={C.text2}>
      {label}
    </T>
  </div>
);

/** Insights on day 9 of the month: where it is heading, and the pace card. `grow` draws the lines, `mark` lights up the forecast. */
export const PaceScreen: React.FC<{grow?: number; mark?: number; scroll?: number; time?: string}> = ({grow = 1, mark = 0, scroll = 0, time}) => {
  const now = line(spent, clamp01(grow * 1.4 - 0.4));
  return (
    <Screen time={time}>
      <div style={{position: 'absolute', top: 104, left: 0, right: 0, transform: `translateY(${-scroll}px)`}}>
        <Card title="Overview">
          <T k="hero">$ 3,159.00</T>
          <T k="bodyMedium" color={C.text2} style={{marginTop: 2}}>
            7 expenses · $ 351.00 a day
          </T>
          <div style={{position: 'relative', margin: '8px -8px -4px', padding: '6px 8px', borderRadius: 10, background: `color-mix(in srgb, ${C.lime} ${mark * 20}%, transparent)`, boxShadow: mark > 0 ? `inset 0 0 0 1.5px color-mix(in srgb, ${C.lime} ${mark * 100}%, transparent)` : undefined}}>
            <T k="bodyMedium">On pace for $ 4,180 · a usual month is $ 3,835</T>
          </div>
        </Card>
        <Card title="Highlights">
          <HighlightRow icon="speed" color={C.error} title="On pace for $ 4,180" body="9% above a usual month ($ 3,835)" />
        </Card>
        <Card title="Spending pace">
          <T k="bodySmall" color={C.text2} style={{whiteSpace: 'normal'}}>
            Day 9 (9 Dec): Dec 2026 $ 3,159.00 · Nov 2026 $ {previous[8].toFixed(2).replace(/(\d)(\d{3}\.)/, '$1,$2')} · average $ {usual[8].toFixed(2).replace(/(\d)(\d{3}\.)/, '$1,$2')}
          </T>
          <svg width={W} height={H} viewBox={`0 0 ${W} ${H}`} style={{display: 'block', marginTop: 8}}>
            {[2000, 4000, 6000].map((v) => (
              <g key={v}>
                <path d={`M28 ${y(v)} H${W}`} stroke={C.border} strokeWidth={1} strokeDasharray="4 4" />
                <text x={22} y={y(v) + 4} textAnchor="end" fontSize={11} fill={C.muted} fontFamily="Roboto Variable">
                  {v / 1000}K
                </text>
              </g>
            ))}
            {[1, 16, 31].map((d) => (
              <text key={d} x={x(d - 1)} y={H - 3} textAnchor="middle" fontSize={11} fill={C.muted} fontFamily="Roboto Variable">
                {d}
              </text>
            ))}
            <path d={line(usual, grow).d} stroke={C.muted} strokeWidth={2} strokeDasharray="6 5" fill="none" />
            <path d={line(previous, grow).d} stroke={C.info} strokeWidth={1.5} fill="none" />
            <path d={now.d} stroke={C.lime} strokeWidth={3} strokeLinejoin="round" strokeLinecap="round" fill="none" />
            <circle cx={now.end[0]} cy={now.end[1]} r={5} fill={C.lime} />
          </svg>
          <div style={{display: 'flex', gap: 12, marginTop: 8}}>
            <Key color={C.lime} label="Dec 2026" />
            <Key color={C.info} label="Nov 2026" />
            <Key color={C.muted} label="6-month average" />
          </div>
        </Card>
        <Card title="Categories">
          <div style={{display: 'grid', placeItems: 'center', padding: '6px 0 14px'}}>
            <Donut slices={PARTS} size={180} thickness={22}>
              <T k="bodySmall" color={C.text2}>
                Total
              </T>
              <T k="titleLarge" style={{fontWeight: 700}}>
                $ 3.2K
              </T>
            </Donut>
          </div>
        </Card>
      </div>
      <div style={{position: 'absolute', top: 0, left: 0, right: 0, height: 104, background: C.bg}}>
        <div style={{position: 'absolute', top: 44, left: 16, right: 16, height: 60, display: 'flex', alignItems: 'center', gap: 24}}>
          <T k="titleLarge" style={{flex: 1}}>
            Insights
          </T>
          <Icon name="compare_arrows" color={C.text2} />
          <Icon name="table_chart" color={C.text2} />
        </div>
      </div>
      <BottomNav active={2} />
    </Screen>
  );
};
