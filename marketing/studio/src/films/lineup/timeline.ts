import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** The detective takes his time; the lights, the evidence and the verdict land on beats (30 frames, a bar is 120). */
const STARTS: Starts = {
  gone: [14, 82, 190],
  suspects: [240, null],
  rent: [420, 464],
  coffee: [600, 660, 726],
  shopping: [792, 870],
  time: [960, 1110],
  closed: ['closed.', 1260],
  end: [1320, 1392],
};
export const S = new Script(vo, STARTS);

export const T = {
  /** The torch goes out, the lamps come on. */
  dark: S.end('gone') + 4,
  wall: 238,
  rent: S.at('rent') - 9,
  coffee: S.at('coffee') - 9,
  shopping: S.at('shopping') - 8,
  /** The lamp over the last suspect. */
  caught: S.at('shopping', 'online') - 2,
  desk: S.at('time') - 9,
  flashes: [0, 22, 44, 66].map((d) => S.at('time', 'Four') + d),
  sum: S.end('time') + 4,
  cell: S.at('closed') - 16,
  stamp: S.at('closed', 'closed') - 2,
  flood: S.at('end') - 18,
  endIn: S.at('end') - 5,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 8,
  total: S.at('end') + 330,
  /** The cover: the usual suspects. */
  cover: S.end('suspects') - 4,
};
