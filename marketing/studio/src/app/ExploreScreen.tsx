import React from 'react';
import {money} from '../lib/anim';
import {C} from '../theme';
import {BottomNav, Icon, Screen, T, TransactionRow, type Category} from './ui';

export const ONLINE: Category = {name: 'Online', group: 'Shopping', icon: 'shopping_cart_checkout', color: C.sky};
/** Four nights of one filtered search, scrolled until its total is at the top. Made-up figures. */
export const NIGHTS = [
  {day: 'Thu, 17 Dec', amount: 74.5},
  {day: 'Wed, 16 Dec', amount: 142.4},
  {day: 'Tue, 15 Dec', amount: 64.9},
  {day: 'Mon, 14 Dec', amount: 118.2},
];
/** Where things are on this screen, in dp. */
export const EXPLORE = {total: {x: 20, y: 112}, list: 262, day: 36, row: 62, time: {x: 176, y: 74}};

export const ExploreScreen: React.FC<{time?: string}> = ({time}) => (
  <Screen time={time}>
    <div style={{position: 'absolute', top: 44, left: 16, right: 16, height: 64, display: 'flex', alignItems: 'center', gap: 24}}>
      <T k="titleLarge" style={{flex: 1}}>
        Explore
      </T>
      <Icon name="search" color={C.text2} />
      <Icon name="more_vert" color={C.text2} />
    </div>
    <div style={{position: 'absolute', top: EXPLORE.total.y, left: 20, right: 20}}>
      <T k="hero">$ {money(NIGHTS.reduce((a, n) => a + n.amount, 0))}</T>
      <T k="bodyMedium" color={C.text2} style={{marginTop: 2}}>
        4 expenses · $ 17.39/day
      </T>
      <div style={{display: 'flex', justifyContent: 'space-between', marginTop: 12}}>
        <T k="labelLarge" color={C.lime}>
          Filtered
        </T>
        <T k="labelLarge" color={C.lime}>
          Clear filters
        </T>
      </div>
    </div>
    <div style={{position: 'absolute', top: 216, left: 16, display: 'flex', gap: 8}}>
      {['List', 'Day', 'Week', 'Weekend', 'Month'].map((v, i) => (
        <div key={v} style={{height: 32, borderRadius: 8, padding: '0 14px', display: 'grid', placeItems: 'center', background: i === 0 ? `color-mix(in srgb, ${C.lime} 26%, ${C.bg})` : undefined, border: `1px solid ${i === 0 ? 'transparent' : C.border}`, boxSizing: 'border-box'}}>
          <T k="labelLarge" color={i === 0 ? C.text : C.text2}>
            {v}
          </T>
        </div>
      ))}
    </div>
    <div style={{position: 'absolute', top: EXPLORE.list, left: 0, right: 0}}>
      {NIGHTS.map((n) => (
        <div key={n.day}>
          <div style={{display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', height: EXPLORE.day, padding: '0 16px 4px', boxSizing: 'border-box'}}>
            <T k="labelLarge" color={C.text2}>
              {n.day}
            </T>
            <T k="amountSmall">$ {money(n.amount)}</T>
          </div>
          <TransactionRow row={{cat: ONLINE, note: 'Shopping · 11:47 pm', amount: n.amount}} style={{height: EXPLORE.row}} />
        </div>
      ))}
    </div>
    <BottomNav active={1} />
  </Screen>
);
