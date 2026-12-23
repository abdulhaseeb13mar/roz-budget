import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** The talk has its own pace; from "Roz." on, 120 BPM: a beat is 30 frames, and every answer lands on one. */
const BEAT = 30;
const ROZ = 960;
const STARTS: Starts = {
  need: 14,
  about: 106,
  ads: 222,
  change: [318, 392],
  sorry: 510,
  locked: [610, 692],
  else: 810,
  who: 900,
  roz: ROZ,
  have: [ROZ + 2 * BEAT, null],
  nothing: [ROZ + 7 * BEAT, ROZ + 9 * BEAT, ROZ + 11 * BEAT, ROZ + 13 * BEAT],
  less: [ROZ + 16 * BEAT, null],
  exactly: ROZ + 20 * BEAT,
  end: [ROZ + 24 * BEAT, ROZ + 26 * BEAT, ROZ + 28 * BEAT],
};
export const S = new Script(vo, STARTS);

export const T = {
  roz: S.at('roz'),
  /** The pop-up that asks for a rating of the breakup. */
  rate: S.end('exactly') + 14,
  flood: S.at('end') - 18,
  endIn: S.at('end') - 5,
  /** The strings are cut on the word. */
  snip: S.at('end', 'attached') + 2,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 8,
  total: S.at('end') + 305,
  /** The cover: "I can change!", with the coupon out. */
  cover: S.end('change') + 6,
};
