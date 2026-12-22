import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** 120 BPM: a beat is 30 frames. The groove enters on "Everything". */
const STARTS: Starts = {who: 14, servers: [126, 171], ads: [231, 283], trackers: [330, 372], you: [420, 450], whole: 516, end: [630, 690]};
export const S = new Script(vo, STARTS);

export const T = {
  blink: S.end('who') + 4,
  listIn: S.at('servers') - 8,
  answers: [S.at('servers', 'We'), S.at('ads', 'No'), S.at('trackers', 'None'), S.at('you', 'Everything')],
  asks: [S.at('servers'), S.at('ads'), S.at('trackers'), S.at('you')],
  /** What you can do with it, in sixteenths. */
  yours: [S.at('you', 'Everything') + 23, S.at('you', 'Everything') + 30, S.at('you', 'Everything') + 38],
  whole: S.at('whole'),
  flood: S.at('end') - 20,
  endIn: S.at('end') - 6,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 6,
  total: 900,
  /** The cover: the whole question, and the eye wide open before it blinks. */
  cover: S.end('who'),
};
