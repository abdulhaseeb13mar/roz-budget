import {add, cross, unit, type Cam, type Gate, type Pose, type Ride, type V3} from '../../gl/Coaster';
import {clamp01, lerp, smooth} from '../../lib/anim';
import {COSTS, T} from './timeline';

/** The ride is written in time: how fast the train goes and where it points at every frame. The track follows from that. */
type Keys = [number, number][];
const keyed = (keys: Keys, f: number) => {
  if (f <= keys[0][0]) return keys[0][1];
  for (let i = 1; i < keys.length; i++) {
    const [b, vb] = keys[i];
    const [a, va] = keys[i - 1];
    if (f <= b) return lerp(va, vb, smooth(0, 1, (f - a) / (b - a)));
  }
  return keys[keys.length - 1][1];
};

const FROM = -460;
const STOP = T.stop;
const TO = STOP + 1250;
/** Metres per frame. */
const SPEED: Keys = [
  [FROM, 0.26], [-6, 0.26], [0, 0.1], [T.crest - 10, 0.1], [T.drop + 6, 0.12], [T.drop + 62, 0.6], [T.food - 34, 0.5], [T.food + 20, 0.46], [T.bday - 10, 0.56], [T.loop, 0.58],
  [(T.loop + T.loopEnd) / 2, 0.42], [T.loopEnd, 0.55], [T.loopEnd + 46, 0.5], [STOP - 4, 0.012], [STOP, 0.012], [STOP + 1, 0.34], [TO, 0.34],
];
/** Degrees. */
const PITCH: Keys = [
  [FROM, 0], [-330, 0], [-250, 33], [T.crest - 62, 33], [T.crest, 3], [T.drop, -6], [T.drop + 44, -60], [T.rent + 6, -58], [T.rent + 52, 17], [T.food + 8, 6], [T.bday - 18, -30], [T.bday + 12, -20],
  [T.bday2 - 14, 5], [T.loop, 6], [T.loopEnd, 366], [T.loopEnd + 34, 356], [STOP - 30, 360], [TO, 360],
];
const YAW: Keys = [[FROM, 0], [T.rent + 24, 0], [T.food + 46, -80], [T.bday - 6, -70], [T.bday2 - 20, 6], [T.loop, 8], [T.loopEnd, 14], [T.loopEnd + 50, 30], [TO, 30]];
const ROLL: Keys = [[FROM, 0], [T.rent + 26, 0], [T.food - 8, -46], [T.food + 24, -44], [T.food + 58, 0], [T.bday + 26, 44], [T.bday2 - 24, 30], [T.bday2 - 2, 0], [T.loopEnd, 0], [T.loopEnd + 26, 26], [STOP - 34, 0], [TO, 0]];

const rad = Math.PI / 180;
const facing = (f: number) => {
  const y = keyed(YAW, f) * rad;
  const p = keyed(PITCH, f) * rad;
  const r = keyed(ROLL, f) * rad;
  const fwd: V3 = [Math.sin(y) * Math.cos(p), Math.sin(p), -Math.cos(y) * Math.cos(p)];
  const up0: V3 = [-Math.sin(y) * Math.sin(p), Math.cos(p), Math.cos(y) * Math.sin(p)];
  const right0: V3 = [Math.cos(y), 0, Math.sin(y)];
  const up = add(add([0, 0, 0], up0, Math.cos(r)), right0, Math.sin(r));
  return {fwd, up, right: cross(fwd, up)};
};

const path = (() => {
  const p: V3[] = [[0, 0, 0]];
  for (let f = FROM; f < TO; f++) {
    const q = facing(f + 0.5);
    // Inside the loop the track slips sideways, or it would run into itself.
    const slip = f > T.loop && f < T.loopEnd ? 0.045 * Math.sin(((f - T.loop) / (T.loopEnd - T.loop)) * Math.PI) : 0;
    p.push(add(add(p[p.length - 1], q.fwd, keyed(SPEED, f + 0.5)), q.right, slip));
  }
  const low = Math.min(...p.map((v) => v[1]));
  return p.map(([x, y, z]) => [x, y - low + 3.4, z] as V3);
})();

const pose = (f: number): Pose => {
  const u = Math.max(0, Math.min(path.length - 1.001, f - FROM));
  const i = Math.floor(u);
  const k = u - i;
  const [a, b, c, d] = [path[Math.max(0, i - 1)], path[i], path[i + 1], path[Math.min(path.length - 1, i + 2)]];
  const p = [0, 1, 2].map((n) => b[n] + 0.5 * k * (c[n] - a[n] + k * (2 * a[n] - 5 * b[n] + 4 * c[n] - d[n] + k * (3 * (b[n] - c[n]) + d[n] - a[n])))) as V3;
  return {p, ...facing(f)};
};

const gates: Gate[] = [
  {at: -92, title: 'PAYDAY', color: '#B9F34A', w: 11, lift: 5.2},
  ...COSTS.map((c) => ({at: c.at, title: c.title, sub: c.sub, color: c.color, w: 9.4, lift: 4.6})),
  {at: STOP + 40, title: 'NEXT PAYDAY', sub: 'IN 23 DAYS', color: '#F87171', w: 9.6, lift: 4.4},
  ...Array.from({length: 21}, (_, i) => ({at: STOP + 84 + i * 40, title: `DAY ${10 + i}`, color: '#7C8798', w: 5, lift: 3.2, small: true})),
];

export const RIDE: Ride = {pose, from: FROM, to: TO, gates};

/** Time stands still for the train once it has stopped, though the film goes on. */
const at = (f: number) => (f < STOP ? f : STOP - 0.001);
export const speed = (f: number) => (f >= STOP ? 0 : keyed(SPEED, f));
const rattle = (f: number, seed: number, amp: number) => (Math.sin(f * 0.91 + seed) + Math.sin(f * 1.73 + seed * 2.1) * 0.6 + Math.sin(f * 0.37 + seed * 3.7)) * amp;

/** From the seat behind the wallet. */
export const ahead = (f: number): Cam => {
  const q = pose(at(f));
  const v = speed(f);
  const eye = add(add(q.p, q.up, 1.75 + rattle(f, 1, 0.018) * v), q.fwd, -1.2);
  const far = pose(at(f) + 12 / Math.max(0.3, v || 0.34));
  const look = unit(add(unit(add(add(far.p, far.up, 0.9), eye, -1)), q.fwd, 0.9));
  const up = add(q.up, q.right, rattle(f, 5, 0.006) * v * 2);
  return {eye, fwd: look, up, fov: lerp(86, 100, clamp01(v / 0.6)) * rad};
};
/** From the nose of the train, back at whoever sits in it. */
export const behind = (f: number): Cam => {
  const q = pose(at(f));
  const v = speed(f);
  const eye = add(add(q.p, q.up, 1.9 + rattle(f, 2, 0.02) * v), q.fwd, 1.6);
  const back = unit(add(add([0, 0, 0], q.fwd, -1), q.up, -0.04));
  return {eye, fwd: back, up: add(q.up, q.right, rattle(f, 7, 0.007) * v * 2), fov: lerp(80, 96, clamp01(v / 0.6)) * rad};
};
