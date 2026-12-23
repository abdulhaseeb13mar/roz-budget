import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** 120 BPM: a beat is 30 frames. The train lets go on a downbeat, and every expense lands on one. */
const DROP = 420;
const STARTS: Starts = {
  welcome: 8,
  wallet: [104, null],
  rent: DROP + 60,
  food: DROP + 150,
  birthday: [['birthday', DROP + 240], ['Another', DROP + 330]],
  ninth: [DROP + 525, ['ninth', DROP + 600]],
  next: [DROP + 705, null, null],
  end: [DROP + 960, DROP + 1020],
};
export const S = new Script(vo, STARTS);

const bday2 = S.at('birthday', 'Another');
export const T = {
  crest: DROP - 26,
  drop: DROP,
  rent: S.at('rent'),
  food: S.at('food'),
  bday: S.at('birthday', 'birthday'),
  bday2,
  loop: bday2 + 14,
  loopEnd: bday2 + 100,
  /** The train has stopped. */
  stop: DROP + 522,
  phone: S.at('next') - 14,
  flood: S.at('end') - 18,
  endIn: S.at('end') - 5,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 8,
  total: S.at('end') + 235,
  /** The cover: first screams, money everywhere. */
  cover: S.at('rent') + 18,
};

/** What is left, and when each sign takes its part. */
export const START = 3200;
export const COSTS: {at: number; title: string; sub: string; amount: number; color: string}[] = [
  {at: T.rent, title: 'RENT', sub: '−$1,450', amount: 1450, color: '#FBBF24'},
  {at: T.food, title: 'GROCERIES', sub: '−$422', amount: 422, color: '#38BDF8'},
  {at: T.bday, title: 'A BIRTHDAY', sub: '−$90', amount: 90, color: '#FB7185'},
  {at: T.bday2, title: 'ANOTHER BIRTHDAY', sub: '−$85', amount: 85, color: '#FB7185'},
  {at: T.loopEnd + 10, title: 'CAR REPAIR', sub: '−$610', amount: 610, color: '#A78BFA'},
  {at: T.loopEnd + 24, title: 'CONCERT', sub: '−$240', amount: 240, color: '#4ADE80'},
  {at: T.loopEnd + 38, title: 'DINNER', sub: '−$262', amount: 262, color: '#FB923C'},
];
export const left = (f: number) => COSTS.reduce((v, c) => v - c.amount * (f < c.at ? 0 : 1 - (1 - Math.min(1, (f - c.at) / 16)) ** 3), START);
