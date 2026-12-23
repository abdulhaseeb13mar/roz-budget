import type {Cue, CueSheet} from '../../lib/cues';
import {S, T} from './timeline';

const c = (sound: string, f: number, gain = 0, extra: Partial<Cue> = {}): Cue => ({sound, f, gain, ...extra});
const at = (id: string, word?: string, nth = 0) => S.at(id, word, nth);

const mine = [at('need') - 5, at('ads') - 5, at('sorry') - 5, at('else') - 5, T.roz - 2, at('nothing') - 4, at('nothing', 'No', 0) - 4, at('nothing', 'No', 1) - 4, at('nothing', 'No', 2) - 4, at('exactly') - 4];
const its = [at('about') - 5, at('change') - 5, at('have') - 5, at('less') - 5];
const no = [0, 1, 2].map((i) => at('nothing', 'No', i));

export const CUES: CueSheet = {
  film: 'talk',
  frames: T.total,
  vo: S.cues,
  music: {
    mood: 'ballad', bpm: 120, key: -2, build: 0,
    // Whenever the app has something to sell, its jingle comes on.
    jingles: [at('change') - 2, S.end('change') + 8, at('locked') - 3, S.end('locked') + 6],
    sting: S.end('else') + 6, stop: at('who') - 6, drop: T.roz,
    // It gets smaller, and so does the music, until "Exactly."
    dark: [at('less') - 30, at('exactly')], lift: 0,
    end: at('end'), chord: 60, total: T.total,
  },
  sfx: [
    ...mine.flatMap((f, i) => [c('typing', f - (i > 4 ? 14 : 26), -24, {len: i > 4 ? 0.2 : 0.4, pan: 0.3}), c('send', f, i > 4 ? -15 : -13, {pan: 0.35})]),
    ...its.map((f, i) => c('receive', f, -13, {pan: -0.3, pitch: [1, 1.12, 0.94, 0.8][i]})),
    // The ad gets out, and sticks.
    c('popup', S.end('about') + 6, -8, {n: 1, pan: -0.1}),
    c('tile', S.end('about') + 16, -17),
    c('register', at('change', 'Seventy') - 8, -9, {pan: -0.1}),
    c('tile', at('change', 'Seventy') + 4, -17),
    c('receive', at('locked') - 5, -20, {pan: -0.3}),
    c('locked', at('locked') - 6, -5, {pan: -0.15}),
    c('tile', at('locked') + 20, -17),
    c('heartbeat', S.end('else') + 24, -10),
    c('swell', at('who') - 12, -20, {len: 0.2}),
    c('heartbeat', S.end('who') + 6, -3),
    c('splash', T.roz - 1, -7),
    c('impact', T.roz - 1, -8),
    // What it was wearing falls off, item by item.
    c('peel', no[0] + 5, -13, {pan: -0.25}),
    c('peel', no[0] + 9, -14, {pan: 0.25}),
    c('peel', no[1] + 5, -14, {pan: -0.15}),
    c('clatter', no[1] + 38, -15, {pan: 0.5}),
    c('fallaway', no[2] + 6, -18, {len: 0.4}),
    c('fallaway', S.end('nothing') + 8, -17, {len: 0.55}),
    c('popup', T.rate, -7, {n: 3}),
    c('splash', T.flood, -4),
    c('impact', T.endIn, -6),
    c('tile', T.endIn + 3, -14),
    ...[-9, 1, 6].map((d, i) => c('snip', T.snip + d - 2, -8, {pan: 0.5 - i * 0.5})),
    ...[-7, 2, 5].map((d, i) => c('twang', T.snip + d, -13, {pitch: [1, 1.26, 1.5][i], pan: 0.5 - i * 0.5})),
    c('wobble', T.snip + 8, -11),
    c('drip', T.cta + 45, -8),
    c('drip', T.cta + 45 + 46, -13, {pitch: 1.5, far: true}),
  ],
};
