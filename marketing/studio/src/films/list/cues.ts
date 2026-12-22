import type {Cue, CueSheet} from '../../lib/cues';
import {S, T} from './timeline';

const c = (sound: string, f: number, gain = 0, extra: Partial<Cue> = {}): Cue => ({sound, f, gain, ...extra});

export const CUES: CueSheet = {
  film: 'list',
  frames: T.total,
  vo: S.cues,
  music: {bpm: 120, drop: T.answers[3], stop: T.answers[3] - 6, end: S.at('end'), chord: 60, total: T.total, build: 0, key: -4},
  sfx: [
    c('bubble', 0, -16),
    c('wobble', 18, -16),
    c('wobble', 33, -15),
    c('pop', 70, -15, {pitch: 0.7}),
    c('swell', S.at('who', 'you') - 10, -18, {len: 0.2}),
    c('pop', T.blink + 7, -10, {pitch: 0.5}),
    c('whoosh', T.blink + 11, -17, {len: 0.34}),
    ...T.asks.slice(0, 3).map((f) => c('whip', f - 5, -18)),
    ...T.answers.slice(0, 3).map((f) => c('slice', f - 2, -14)),
    ...T.answers.slice(0, 3).map((f, i) => c('thud', f + 1, -8 - i * 0.5)),
    c('whip', T.asks[3] - 5, -16),
    c('slam', T.answers[3] - 1, -9),
    c('found', T.answers[3] + 10, -12),
    ...T.yours.map((f, i) => c('pop', f + 2, -15, {pitch: [1, 1.19, 1.5][i], pan: [-0.4, 0, 0.4][i]})),
    c('whoosh', T.whole + 8, -12, {len: 0.5}),
    c('hit', S.at('whole', 'list'), -10, {n: 2}),
    c('splash', T.flood, -4),
    c('impact', T.endIn, -6),
    c('tile', T.endIn + 3, -14),
    c('coin', T.endIn + 19, -17),
    c('drip', T.cta + 45, -8),
    c('drip', T.cta + 45 + 46, -13, {pitch: 1.5, far: true}),
  ],
};
