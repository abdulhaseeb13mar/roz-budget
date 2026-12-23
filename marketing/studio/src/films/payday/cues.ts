import type {Cue, CueSheet} from '../../lib/cues';
import {COSTS, S, T} from './timeline';

const c = (sound: string, f: number, gain = 0, extra: Partial<Cue> = {}): Cue => ({sound, f, gain, ...extra});
const ninth = S.at('ninth', 'ninth');
const back = T.drop + 720;

export const CUES: CueSheet = {
  film: 'payday',
  frames: T.total,
  vo: S.cues,
  music: {
    mood: 'fairground', bpm: 120, key: 3, build: 0, stop: T.crest, drop: T.drop,
    // The train brakes, and takes the band with it. It only dares to come back with the good news.
    breaks: [T.stop - 6, back], dark: [back, S.at('end')], end: S.at('end'), chord: 60, total: T.total,
  },
  sfx: [
    c('station', 1, -11),
    c('neon', S.at('welcome', 'payday') - 3, -13),
    c('chain', 92, -14, {len: (T.crest - 92) / 60}),
    c('tile', S.at('wallet') - 5, -14),
    // The top. Nobody says anything.
    c('gulp', T.crest + 8, -2),
    c('whoosh', T.drop - 6, -8, {len: 0.9}),
    c('whistle', T.drop + 2, -14, {len: 1.0, pitch: 0.5}),
    c('impact', T.drop, -8),
    c('wind', T.drop + 4, -12, {len: (T.stop - T.drop - 4) / 60}),
    ...COSTS.flatMap((k, i) => [
      c('gate', k.at - 11, i < 4 ? -8 : -11, {pan: i % 2 ? 0.25 : -0.25}),
      c('flutter', k.at, k.amount > 400 ? -9 : -13, {len: k.amount > 400 ? 1.3 : 0.7}),
      c('rolldown', k.at, -17, {len: 0.28}),
      c('hit', k.at, k.amount > 400 ? -9 : -14, {n: i % 3}),
    ]),
    c('page', T.food, -17),
    c('page', T.bday, -17),
    c('whoosh', T.loop, -12, {len: 1.3}),
    c('brake', T.stop - 58, -11, {len: 0.95}),
    // What is left: insects.
    c('crickets', T.stop + 14, -14, {len: (T.phone - T.stop + 20) / 60}),
    c('moth', T.stop + 26, -17, {len: 1.5}),
    c('page', ninth - 5, -11),
    c('thud', ninth - 1, -11),
    c('whoosh', T.phone, -13, {len: 0.5}),
    c('pop', T.phone + 18, -15, {pitch: 0.8, pan: 0.4}),
    c('found', S.at('next', 'ends') - 6, -16),
    c('chart', S.at('next', 'before') - 4, -17, {len: 0.8}),
    c('splash', T.flood, -4),
    c('impact', T.endIn, -6),
    c('tile', T.endIn + 3, -14),
    c('drip', T.cta + 45, -8),
    c('drip', T.cta + 45 + 46, -13, {pitch: 1.5, far: true}),
  ],
};
