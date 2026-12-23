import type {Cue, CueSheet} from '../../lib/cues';
import {S, T} from './timeline';

const c = (sound: string, f: number, gain = 0, extra: Partial<Cue> = {}): Cue => ({sound, f, gain, ...extra});
const at = (id: string, word?: string, nth = 0) => S.at(id, word, nth);
/** Expenses landing on the new phone, one after the other. */
const LAND = Array.from({length: 26}, (_, i) => T.home + 16 + ((T.cent - 4 - T.home - 16) * i) / 25);

export const CUES: CueSheet = {
  film: 'drop',
  frames: T.total,
  vo: S.cues,
  music: {
    mood: 'suspense', bpm: 120, key: -3, build: 0,
    marks: [S.end('phone') + 2, S.end('every') + 2], held: T.buzz[1], tip: T.tip, smash: T.smash, after: S.end('was') + 5,
    // The groove comes in on tiptoe with the new phone and opens up when everything is back.
    stop: at('new') - 1, drop: at('new'), dark: [at('new'), at('new') + 300], end: at('end'), chord: 60, total: T.total,
  },
  sfx: [
    ...T.buzz.flatMap((f, i) => [c('vibrate', f, -8 + i * 0.6), c('ding', f, -21)]),
    c('vibrate', T.mom, -5),
    c('ding', T.mom, -17, {pitch: 1.2}),
    c('roll', at('every', 'ever') - 8, -22, {len: 0.76}),
    c('rolldown', at('every', 'ever') + 50, -24, {len: 0.56}),
    // It lets go.
    c('slide', T.tip, -11, {len: 0.37}),
    c('fall', T.tip + 21, -12),
    c('whoosh', T.under - 3, -9, {len: 0.36}),
    c('smash', T.smash, -1),
    // Somebody comes to look.
    c('tube', T.light, -11),
    c('glitch', T.light + 8, -23, {len: 0.8}),
    c('poweroff', at('was', 'phone') + 14, -16),
    c('whoosh', T.newIn, -13, {len: 0.5}),
    c('shimmer', T.newIn + 8, -17),
    c('key', T.press, -8, {pitch: 0.9}),
    c('pop', T.press + 10, -16, {pitch: 0.8}),
    c('found', T.mark, -15),
    c('key', T.pick, -8, {pitch: 0.9}),
    c('whip', T.home, -16),
    ...LAND.map((f, i) => c('pop', f, -22 + i * 0.12, {pitch: 0.8 + i * 0.045, pan: Math.sin(i * 2.4) * 0.6})),
    c('saved', T.cent, -8),
    c('splash', T.flood, -4),
    c('impact', T.endIn, -6),
    c('tile', T.endIn + 3, -14),
    c('drip', T.cta + 45, -8),
    c('drip', T.cta + 45 + 46, -13, {pitch: 1.5, far: true}),
  ],
};
