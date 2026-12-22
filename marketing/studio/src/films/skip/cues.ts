import type {Cue, CueSheet} from '../../lib/cues';
import {RUNS, S, T} from './timeline';

const c = (sound: string, f: number, gain = 0, extra: Partial<Cue> = {}): Cue => ({sound, f, gain, ...extra});
const second = (T.zero - T.go) / 5;

export const CUES: CueSheet = {
  film: 'skip',
  frames: T.total,
  vo: S.cues,
  music: {bpm: 120, drop: T.go, stop: T.go - 3, end: S.at('end'), chord: 60, total: T.total, build: 0, key: 1},
  sfx: [
    c('hit', S.at('setup', 'apps') - 2, -12, {n: 1}),
    c('hit', S.at('setup', 'One') - 2, -11),
    c('hit', S.at('setup', 'lunch') - 2, -9, {n: 2}),
    c('slam', T.go - 1, -7),
    c('whoosh', T.go - 4, -11, {len: 0.4}),
    // The ad's own soundtrack: a cheap little countdown.
    ...[1, 2, 3, 4].map((i) => c('pop', Math.round(T.go + i * second), -19, {pitch: 1.5, pan: 0.5})),
    ...RUNS.flatMap((r) => r.keys.map(([, f], i) => c('key', f, -11, {pitch: [1, 1.12, 0.9, 1.26, 1.4][i], pan: -0.2}))),
    ...RUNS.map((r) => c('key', r.cat, -9, {pitch: 0.84, pan: -0.2})),
    ...RUNS.map((r, i) => c(i === 2 ? 'saved' : 'coin', r.save + 7, i === 2 ? -10 : -12, {pan: 0.2})),
    c('whip', RUNS[2].save + 15, -17),
    c('whip', RUNS[2].save + 53, -17),
    c('chart', RUNS[2].save + 62, -17, {len: 0.6}),
    c('ding', T.zero, -14, {pan: 0.4}),
    c('key', T.skipTap, -7, {pitch: 0.7, pan: 0.3}),
    c('error', T.second, -11),
    c('thud', T.second, -10),
    c('splash', T.flood, -4),
    c('impact', T.endIn, -6),
    c('tile', T.endIn + 3, -14),
    c('drip', T.cta + 45, -8),
    c('drip', T.cta + 45 + 46, -13, {pitch: 1.5, far: true}),
  ],
};
