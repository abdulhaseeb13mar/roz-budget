import type {Cue, CueSheet} from '../../lib/cues';
import {S, T} from './timeline';

const c = (sound: string, f: number, gain = 0, extra: Partial<Cue> = {}): Cue => ({sound, f, gain, ...extra});
const at = (id: string, word?: string, nth = 0) => S.at(id, word, nth);
/** The bass player only starts and stops on a beat. */
const beat = (f: number) => Math.round(f / 30) * 30;

export const CUES: CueSheet = {
  film: 'lineup',
  frames: T.total,
  vo: S.cues,
  music: {
    mood: 'noir', bpm: 120, key: 0, build: 0, swell: 0,
    walk: beat(T.wall), rent: at('rent'), nervous: beat(at('coffee', 'Nervous')), calm: beat(at('coffee', 'But')), hush: beat(T.shopping), hit: T.caught, desk: beat(at('time')),
    flashes: T.flashes, cell: T.cell, stamp: T.stamp, stop: at('end') - 4, drop: at('end'), end: at('end'), chord: 90, total: T.total,
  },
  sfx: [
    c('rain', 0, -25, {len: T.flood / 60}),
    c('step', 3, -17, {n: 0, pan: -0.3}),
    c('step', 33, -15, {n: 1, pan: 0}),
    c('switch', T.dark - 9, -11, {pan: 0.1}),
    c('switch', T.dark - 1, -9, {pan: 0.1}),
    ...[2, 14, 26, 44].map((d, i) => c('breaker', T.wall + d, -8, {n: i, pan: -0.6 + i * 0.4})),
    c('found', T.wall + 60, -18),
    c('whip', T.rent + 2, -18),
    c('whip', T.coffee + 2, -18),
    c('whip', at('coffee', 'Nervous') - 7, -16),
    c('rattle', at('coffee', 'Nervous') - 2, -17, {len: 1.05}),
    c('whip', T.shopping + 2, -18),
    // The lamp finds it.
    c('breaker', T.caught, -5, {n: 4}),
    c('thunder', T.caught + 5, -12),
    c('gulp', T.caught + 38, -11),
    // The desk, the clock, the lens.
    c('knock', T.desk + 3, -8),
    ...[0, 1, 2, 3, 4].map((i) => c('clock', beat(at('time')) + i * 30, -16, {n: i, pan: -0.5})),
    ...[at('time', 'forty-seven') + 6, at('time', 'p.m') - 14, at('time', 'p.m') + 13].map((f) => c('whip', f, -23)),
    ...T.flashes.flatMap((f, i) => [c('flash', f, -9, {pan: -0.4 + i * 0.27}), c('marker', f + 2, -15, {len: 0.16})]),
    c('marker', T.sum - 6, -11, {len: 0.26}),
    c('found', T.sum + 4, -17),
    // Monday, Tuesday, Wednesday, Thursday.
    ...[0, 1, 2, 3].map((i) => c('clang', T.cell + 9 + i * 4, -9, {pitch: [1, 1.12, 0.94, 1.26][i], pan: -0.6 + i * 0.4})),
    // It lands two frames after the word begins.
    c('stamp', T.stamp + 1, -2),
    c('slam', T.stamp + 1, -8),
    c('splash', T.flood, -4),
    c('impact', T.endIn, -6),
    c('tile', T.endIn + 3, -14),
    // And off it goes.
    ...Array.from({length: 11}, (_, i) => c('step', at('end', 'leaves') + i * 10, -18 - (i > 6 ? (i - 6) * 1.5 : 0), {n: i, pan: -0.8 + i * 0.16})),
    c('drip', T.cta + 45, -8),
    c('drip', T.cta + 45 + 46, -13, {pitch: 1.5, far: true}),
  ],
};
