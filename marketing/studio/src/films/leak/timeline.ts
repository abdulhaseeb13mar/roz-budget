import {Script, type Starts} from '../../lib/vo';
import vo from './vo.json';

/** 120 BPM at 60 fps: a beat is 30 frames, a bar 120. */
export const BEAT = 30;

/** Where each spoken line starts. From the splash on, every claim lands on a downbeat of the groove. */
const STARTS: Starts = {
  leaking: 10,
  coffee: ['coffee', 150],
  app: ['app', 255],
  over: [300, 404, ['budget', 495]],
  ads: [562, ['ads', 645]],
  enough: 720,
  meet: 870,
  free: [960, 1020, 1080, 1140, 1200],
  tap: [1260, 1290, 1335, 1365],
  see: [1440, ['leaks', 1590]],
  yours: [1680, 1723, 1776, 1860],
  end: [1936, 1986],
};

export const S = new Script(vo, STARTS);

/** Picture cuts. */
export const T = {
  detach: S.at('coffee') - 14,
  bigIn: S.at('app') - 14,
  dive: S.at('over', 'To') - 16,
  adsIn: S.at('ads') - 8,
  slam: S.at('enough'),
  break: S.at('enough') + 30,
  fall: S.at('enough') + 86,
  splash: 840,
  freeIn: S.at('free') - 6,
  tapIn: S.at('tap') - 6,
  seeIn: S.at('see') - 10,
  yoursIn: S.at('yours') - 12,
  /** The end card opens on the bar; the name is spoken just after. */
  endIn: 1914,
  finale: 1920,
  /** The call to action; from here on the two end cards differ. */
  cta: S.end('end') + 8,
  total: 2190,
  /** The cover: the headline is complete and the first big drop hasn't let go yet. */
  cover: S.at('coffee') - 20,
};

/** Drops that leave the number before the one the camera follows: [frame, x in ems]. */
export const DRIPS: [number, number][] = [
  [16, -1.46],
  [38, 0.7],
  [62, 1.72],
];

/** The demo's taps. */
export const DEMO = (() => {
  const open = S.at('tap', 'Open');
  const type = S.at('tap', 'Type');
  const tap = S.at('tap', 'Tap');
  const saved = S.at('tap', 'Saved');
  const step = Math.max(4, Math.min(7, Math.floor((tap - type - 4) / 5)));
  const keys = (['1', '2', '.', '5', '0'] as const).map((k, i) => [k, type + 1 + i * step] as const);
  return {open, type, tap, saved, keys};
})();

/** Pop-ups land on the voice first, then every eighth of a second until the frame is buried. */
export const POP_TIMES = (() => {
  const ads = S.at('ads', 'ads') - 3;
  const pay = S.at('ads', 'pay') - 3;
  const times = [S.at('ads', 'and') - 4, S.at('ads', 'you') - 2, pay, pay + 9, S.at('ads', 'in') - 2, ads, ads + 8];
  while (times.length < 13) times.push(times[times.length - 1] + 8);
  return times;
})();

/** When each intruder hits the bubble. */
export const HITS = [S.at('yours', 'account') + 12, S.at('yours', 'tracking') + 4, S.at('yours', 'tracking') + 13, S.at('yours', 'tracking') + 22];

/** "It's yours": the export card comes out of the phone. */
export const GIVE = S.at('yours', "It's") - 10;

export const LEAKS = {drop: S.at('see', 'leaks') - 20, hit: S.at('see', 'leaks')};
