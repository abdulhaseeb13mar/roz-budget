import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** Deadpan: every statement gets its own silence. From the new phone on, 120 BPM: a beat is 30 frames. */
const NEW = 750;
const STARTS: Starts = {
  phone: 14,
  every: [122, null],
  gravity: [392, ['gravity', 478]],
  was: 642,
  new: NEW,
  backup: [NEW + 105, NEW + 225],
  back: [NEW + 315, NEW + 390],
  end: [NEW + 480, NEW + 540, NEW + 615],
};
export const S = new Script(vo, STARTS);

const every = S.end('every');
export const T = {
  /** Each buzz walks the phone a little closer to the edge. */
  buzz: [S.end('phone') + 14, S.at('every', 'logged') - 6, every + 6, every + 34],
  /** One message too many. */
  mom: S.at('gravity', 'gravity') - 40,
  tip: S.at('gravity', 'gravity') - 34,
  /** The cut to the floor's point of view, and the end of it. */
  under: S.at('gravity', 'gravity') + 58,
  smash: S.at('gravity', 'gravity') + 76,
  light: S.at('was') - 26,
  newIn: S.at('new') - 10,
  press: S.at('backup') - 4,
  mark: S.at('backup', 'last') - 4,
  pick: S.end('backup') + 10,
  home: S.at('back') - 12,
  /** The total is back to where it was. */
  cent: S.at('back', 'cent') - 2,
  flood: S.at('end') - 18,
  endIn: S.at('end') - 5,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 8,
  total: S.at('end') + 310,
  /** The cover: broken, and still trying. */
  cover: S.at('was') + 42,
};
