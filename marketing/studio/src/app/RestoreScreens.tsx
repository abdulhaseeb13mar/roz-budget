import React from 'react';
import {clamp01, lerp} from '../lib/anim';
import {C} from '../theme';
import {DP_H, DP_W, Icon, Screen, T} from './ui';

/** The first screen on a new phone. `press` pushes "Restore from Google Drive". */
export const WelcomeScreen: React.FC<{press?: number; time?: string; children?: React.ReactNode}> = ({press = 0, time, children}) => (
  <Screen time={time}>
    <div style={{position: 'absolute', left: 24, top: 196, width: 72, height: 72, borderRadius: 20, background: C.lime, display: 'grid', placeItems: 'center'}}>
      <Icon name="account_balance_wallet" size={40} color={C.onLime} />
    </div>
    <T k="hero" style={{position: 'absolute', left: 24, top: 286, fontSize: 28, lineHeight: '36px', fontWeight: 500}}>
      Welcome to Roz Budget
    </T>
    <T k="bodyLarge" color={C.text2} style={{position: 'absolute', left: 24, top: 336, width: DP_W - 48, whiteSpace: 'normal'}}>
      Fast expense capture and clear answers about where your money goes. Everything stays on this phone.
    </T>
    <div style={{position: 'absolute', left: 24, right: 24, top: 424, height: 60, borderRadius: 12, background: C.surface, display: 'flex', alignItems: 'center', gap: 16, padding: '0 16px', boxSizing: 'border-box'}}>
      <Icon name="payments" color={C.text2} />
      <div style={{flex: 1}}>
        <T k="labelMedium" color={C.text2}>
          Currency
        </T>
        <T k="bodyLarge">US Dollar · $</T>
      </div>
      <T k="labelLarge" color={C.lime}>
        Change
      </T>
    </div>
    {[
      ['Import existing Roz Budget data', C.lime, C.onLime, 648],
      ['Start fresh', 'transparent', C.text, 720],
    ].map(([label, bg, color, top]) => (
      <div key={label as string} style={{position: 'absolute', left: 24, right: 24, top: top as number, height: 56, borderRadius: 28, background: bg as string, border: bg === 'transparent' ? `1px solid ${C.border}` : undefined, display: 'grid', placeItems: 'center', boxSizing: 'border-box'}}>
        <T k="labelLarge" color={color as string}>
          {label}
        </T>
      </div>
    ))}
    <div style={{position: 'absolute', left: 24, right: 24, top: 790, height: 48, borderRadius: 24, display: 'grid', placeItems: 'center', background: `color-mix(in srgb, ${C.lime} ${press * 24}%, transparent)`, transform: `scale(${1 - press * 0.04})`}}>
      <T k="labelLarge" color={C.lime}>
        Restore from Google Drive
      </T>
    </div>
    <T k="bodySmall" color={C.text2} style={{position: 'absolute', left: 0, right: 0, top: 846, textAlign: 'center'}}>
      You can import Roz Budget data later in Settings.
    </T>
    {children}
  </Screen>
);

const BACKUPS = [
  ['Yesterday, 7:00 pm', '1,203 records · 48 KB'],
  ['Yesterday, 7:00 am', '1,200 records · 48 KB'],
  ['Mon, 21 Dec, 7:00 pm', '1,199 records · 48 KB'],
];

/** The list of backups in Drive. `open` slides it in, `mark` lights up the newest, `press` picks it. */
export const RestoreDialog: React.FC<{open: number; mark?: number; press?: number; busy?: number}> = ({open, mark = 0, press = 0, busy = 0}) => (
  <div style={{position: 'absolute', inset: 0, zIndex: 4, background: `rgba(0,0,0,${0.6 * clamp01(open)})`}}>
    <div style={{position: 'absolute', left: 24, right: 24, top: DP_H / 2 - 196, borderRadius: 28, background: C.surfaceHigh, padding: 24, boxSizing: 'border-box', opacity: clamp01(open * 1.6), transform: `scale(${lerp(0.86, 1, open)})`}}>
      <T k="titleLarge" style={{fontSize: 24, lineHeight: '32px'}}>
        Restore from Google Drive
      </T>
      <T k="bodyMedium" color={C.text2} style={{whiteSpace: 'normal', margin: '14px 0 10px'}}>
        Next you’ll see what the backup holds, and choose to merge it or put it in place of your data.
      </T>
      {BACKUPS.map(([when, what], i) => (
        <div key={when} style={{margin: '0 -12px', padding: '9px 12px', borderRadius: 14, background: i === 0 ? `color-mix(in srgb, ${C.lime} ${mark * 16 + press * 22}%, transparent)` : undefined, boxShadow: i === 0 && mark > 0 ? `inset 0 0 0 2px color-mix(in srgb, ${C.lime} ${mark * 100}%, transparent)` : undefined}}>
          <T k="bodyLarge">{when}</T>
          <T k="bodyMedium" color={C.text2}>
            {i === 0 && busy > 0 ? 'Downloading…' : what}
          </T>
        </div>
      ))}
      <T k="labelLarge" color={C.lime} style={{textAlign: 'right', margin: '18px 8px 0'}}>
        Cancel
      </T>
    </div>
  </div>
);
