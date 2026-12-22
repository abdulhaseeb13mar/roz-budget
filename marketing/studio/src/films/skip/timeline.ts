import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** 120 BPM: a beat is 30 frames. The groove starts on "Go"; one expense takes two beats. */
const STARTS: Starts = {setup: [6, 62, 120], done: [['done', 180], ['done', 240], ['done', 300]], look: [390, 428], end: [600, 645, 690, 735]};
export const S = new Script(vo, STARTS);

const go = S.at('setup', 'Go');
/** Each expense is saved on its "done". */
const saves = [0, 1, 2].map((i) => S.at('done', 'done', i));
export const RUNS = saves.map((save, i) => {
  const from = i === 0 ? go + 8 : saves[i - 1] + 12;
  const keys = (['12.50', '4.80', '13.80'][i].split('') as string[]).slice(0, 5);
  const step = Math.max(3, (save - 14 - from) / keys.length);
  return {save, cat: save - 9, keys: keys.map((k, j) => [k, Math.round(from + j * step)] as const)};
});

export const T = {
  go,
  /** The ad's countdown: 5 at "Go", 0 just before "you can skip". */
  zero: S.at('look', 'skip') - 6,
  skipTap: S.end('look') + 4,
  second: S.end('look') + 12,
  flood: S.at('end') - 16,
  endIn: S.at('end') - 4,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 6,
  total: 880,
  /** The cover: three expenses logged, the phone back on its first page, the ad still running. */
  cover: saves[2] + 36,
};
