import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** 120 BPM: a beat is 30 frames. The groove enters on "No ads"; the three claims and the end card keep to its beats. */
const STARTS: Starts = {here: 6, monthly: [84, 120], yearly: [174, 210], lifetime: [264, 315], no: [390, 450, 510], end: [570, 630, 696]};
export const S = new Script(vo, STARTS);

export const T = {
  zero: [S.at('monthly', 'Zero'), S.at('yearly', 'zero'), S.at('lifetime', 'guessed')],
  flip: [S.at('monthly') - 5, S.at('yearly') - 5, S.at('lifetime') - 5],
  noIn: S.at('no') - 3,
  endIn: S.at('end') - 14,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 6,
  total: 840,
  /** The cover: three prices, none turned over yet. */
  cover: S.at('monthly') - 24,
};
