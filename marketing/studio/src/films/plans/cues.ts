import type {Cue, CueSheet} from '../../lib/cues';
import {S, T} from './timeline';

const c = (sound: string, f: number, gain = 0, extra: Partial<Cue> = {}): Cue => ({sound, f, gain, ...extra});
const no = [T.noIn, S.at('no', 'No', 1) - 2, S.at('no', 'No', 2) - 2];

export const CUES: CueSheet = {
  film: 'plans',
  frames: T.total,
  vo: S.cues,
  music: {bpm: 120, drop: S.at('no'), stop: S.at('no') - 9, end: S.at('end'), chord: 60, total: T.total, build: 0, key: -2},
  sfx: [
    ...[0, 1, 2].map((i) => c('whip', 1 + i * 7, -15, {pan: [-0.4, 0.4, 0][i]})),
    c('thud', 10, -16),
    ...T.flip.map((f, i) => c('whoosh', f - 2, -14, {len: 0.36, pan: [-0.3, 0.3, 0][i]})),
    ...T.flip.map((f) => c('tick', f + 18, -14)),
    ...T.zero.map((f) => c('rolldown', f - 5, -19, {len: 0.32})),
    ...T.zero.map((f, i) => c('coin', f + 19, -13 + i)),
    c('wobble', T.flip[2] + 24, -18),
    c('splash', T.noIn - 5, -5),
    c('hit', no[0], -7),
    c('tumble', S.at('no', 'ads') + 8, -14),
    c('hit', no[1], -8, {n: 1}),
    c('slice', S.at('no', 'upsell') + 20, -9),
    c('hit', no[2], -8, {n: 2}),
    c('coin', S.at('no', 'Pro') + 12, -14),
    c('tumble', S.at('no', 'Pro') + 30, -16),
    c('impact', T.endIn, -7),
    c('tile', T.endIn + 3, -14),
    c('coin', T.endIn + 19, -17),
    c('drip', T.cta + 45, -8),
    c('drip', T.cta + 45 + 46, -13, {pitch: 1.5, far: true}),
  ],
};
