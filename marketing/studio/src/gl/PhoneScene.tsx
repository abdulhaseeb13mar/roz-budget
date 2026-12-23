import React from 'react';
import {DP_H, DP_W} from '../app/ui';
import {HtmlShader} from '../lib/htmlTexture';
import {LIQUID_LIGHTING} from './lighting.glsl';

/** A phone among things: on a table with an edge, in the air, or on the floor. Units are dp; the table's top is y = 0. */
const FRAG = `#version 300 es
precision highp float;
uniform sampler2D uTex;
uniform vec2 uRes;
uniform vec4 uUv;
uniform vec3 uEye, uRight, uUp, uFwd; uniform float uFocal;   // focal length in half heights
uniform vec3 uPos, uX, uY, uZ;                                // the phone's middle and its axes
uniform float uTable;      // 1 = the table is there
uniform float uFloor;      // height of the floor
uniform float uScreen;     // how bright the screen is
uniform float uSpill;      // how much of it falls on the room
uniform vec3 uLamp;        // where the lamp hangs
uniform float uLight, uSheen, uDead, uWarm;
out vec4 o;
${LIQUID_LIGHTING}

const vec2 SCREEN = vec2(${(DP_W / 2).toFixed(1)}, ${(DP_H / 2).toFixed(1)});
const vec3 BODY = vec3(SCREEN + 9., 13.);
const float RC = 52., RE = 7.;

float rrect(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return min(max(q.x, q.y), 0.) + length(max(q, 0.)) - r; }
vec3 local(vec3 p) { vec3 q = p - uPos; return vec3(dot(q, uX), dot(q, uY), dot(q, uZ)); }
float body(vec3 p) {
  float d = rrect(p.xy, BODY.xy, RC);
  vec2 w = vec2(d + RE, abs(p.z) - BODY.z + RE);
  float b = min(max(w.x, w.y), 0.) + length(max(w, 0.)) - RE;
  vec3 k = vec3(p.x - BODY.x, p.y, p.z);
  float keys = min(rrect(k.yz - vec2(170., 0.), vec2(28., 3.4), 3.), rrect(k.yz - vec2(82., 0.), vec2(52., 3.4), 3.));
  // The camera bump on the back.
  vec3 c = p - vec3(-118., 372., -13.);
  float cam = max(rrect(c.xy, vec2(74., 78.), 34.), abs(c.z) - 7.) - 1.;
  return min(min(b, max(keys, abs(k.x) - 2.6)), cam);
}
float phone(vec3 p) { return body(local(p)); }
float table(vec3 p) {
  // A thick slab whose front edge runs along z = 0.
  vec3 q = abs(p - vec3(0., -46., -1500.)) - vec3(4000., 46., 1500.) + 12.;
  return length(max(q, 0.)) + min(max(q.x, max(q.y, q.z)), 0.) - 12.;
}
float hash2(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise2(vec2 p) {
  vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f);
  return mix(mix(hash2(i), hash2(i + vec2(1., 0.)), f.x), mix(hash2(i + vec2(0., 1.)), hash2(i + vec2(1., 1.)), f.x), f.y);
}
/** Light that reaches \`p\` past the phone (and the table), 0…1, softer further away. */
float shade(vec3 p, vec3 l, float far_) {
  float r = 1., t = 6.;
  for (int i = 0; i < 26; i++) {
    float d = phone(p + l * t);
    r = min(r, 9. * d / t + .06);
    t += clamp(d, 8., 160.);
    if (r < .01 || t > far_) break;
  }
  if (uTable > .5) {
    float u = 6.;
    for (int i = 0; i < 12; i++) {
      float d = table(p + l * u);
      r = min(r, 7. * d / u + .02);
      u += clamp(d, 14., 400.);
      if (r < .01 || u > far_) break;
    }
  }
  return clamp(r, 0., 1.);
}
/** The phone's screen as a soft area light. */
vec3 spill(vec3 p, vec3 n) {
  vec3 c = uPos + uZ * 13.; vec3 to = c - p; float d2 = dot(to, to); vec3 l = to / sqrt(d2);
  float k = max(0., dot(n, l)) * max(0., dot(uZ, -l));
  return vec3(.55, .85, .42) * k * uSpill * 160000. / (d2 + 60000.);
}
vec3 lampColor() { return mix(vec3(.93, .97, 1.), vec3(1., .80, .56), uWarm); }

vec3 wood(vec3 p) {
  float g = noise2(vec2(p.x * .0045, p.z * .09 + noise2(p.xz * .012) * 3.)) * .6 + noise2(vec2(p.x * .02, p.z * .42)) * .4;
  return mix(vec3(.050, .034, .024), vec3(.115, .075, .048), g);
}
vec3 stone(vec3 p) {
  vec2 q = p.xz / 620.; vec2 f = abs(fract(q) - .5);
  float gap = smoothstep(.492, .497, max(f.x, f.y));
  float n = noise2(p.xz * .02) * .5 + noise2(p.xz * .11) * .3 + hash2(floor(p.xz * .8)) * .2;
  return mix(mix(vec3(.105, .108, .112), vec3(.155, .158, .16), n) * (.86 + .28 * hash2(floor(q))), vec3(.03), gap);
}
/** The cupboard under the worktop: painted doors with a groove around each and a steel handle. */
vec3 door(vec3 p, out float raise, out float steel) {
  vec2 cell = vec2(1500., 2100.); vec2 q = vec2(p.x + 420., p.y + 110.); vec2 f = (fract(q / cell) - .5) * cell;
  float d = rrect(f, cell * .5 - 14., 10.); float inner = rrect(f, cell * .5 - 190., 6.);
  float h = rrect(f - vec2(0., 860.), vec2(210., 13.), 13.);
  steel = smoothstep(1.5, -1.5, h);
  raise = smoothstep(2., 0., abs(inner) - 5.) + smoothstep(2., 0., -d - 0.) * 1.;
  vec3 c = vec3(.052, .070, .064) * (.92 + .16 * noise2(p.xy * .006));
  c *= mix(1., .28, smoothstep(3., 0., abs(inner) - 6.)) * mix(1., .10, smoothstep(-2., 1., d));
  return mix(c, vec3(.42, .43, .42), steel);
}
vec3 lit(vec3 p, vec3 n, vec3 v, vec3 base, float gloss) {
  vec3 to = uLamp - p; float d = length(to); vec3 l = to / d;
  // A shaded lamp: a pool of light with a soft rim.
  float cone = smoothstep(.62, .93, l.y);
  float key = max(0., dot(n, l)) * cone * 4200000. / (d * d) * uLight;
  float s = key > .001 ? shade(p + n * 2., l, d) : 0.;
  vec3 c = base * (lampColor() * key * s + vec3(.020, .024, .034) * (1. + uLight) + spill(p, n));
  vec3 h = normalize(l + v);
  c += lampColor() * pow(max(0., dot(n, h)), 60.) * gloss * key * s * .5;
  return c;
}

void main() {
  vec2 uv = (gl_FragCoord.xy * 2. - uRes) / uRes.y;
  vec3 rd = normalize(uRight * uv.x + uUp * uv.y + uFwd * uFocal), ro = uEye;
  float pixel = 2. / (uRes.y * uFocal);
  // The floor is a plane, everything else is marched.
  float tf = rd.y < 0. ? (uFloor - ro.y) / rd.y : 1e5;
  float t = 0., d = 1e4, near = 1e4, tn = 0.; int what = 0;
  // Skip ahead to the phone's surroundings when there is no table to hit.
  for (int i = 0; i < 110; i++) {
    vec3 p = ro + rd * t;
    float a = phone(p), b = uTable > .5 ? table(p) : 1e4;
    d = min(a, b);
    if (a < near) { near = a; tn = t; }
    if (d < .04 + t * pixel * .25) { what = a < b ? 1 : 2; break; }
    t += d;
    if (t > min(tf, 9000.)) break;
  }
  // The front of the kitchen unit, a little behind the edge of the worktop.
  float tw = uTable > .5 && rd.z < 0. ? (-58. - ro.z) / rd.z : 1e5;
  if (tw > 0. && tw < 9000.) { float y = ro.y + rd.y * tw; if (y > -88. || y < uFloor) tw = 1e5; } else tw = 1e5;
  vec3 back = vec3(.0040, .0046, .0065) + vec3(.012, .010, .012) * smoothstep(.9, -.4, uv.y);
  vec3 col = back;
  if (what != 1) {
    float tt = what == 2 ? t : min(tf, tw);
    if (what != 2 && tw < tf) {
      vec3 p = ro + rd * tt; float raise, steel; vec3 base = door(p, raise, steel);
      col = lit(p, vec3(0., 0., 1.), -rd, base, .5 + steel * 3.);
      // Under the worktop it is dark.
      col *= smoothstep(-80., -420., p.y) * .85 + .15;
      col *= mix(.45, 1., smoothstep(0., 90., phone(p + vec3(0., 0., 3.))));
      col = mix(back, col, exp(-tt * .00010));
    } else if (tt < 8900.) {
      vec3 p = ro + rd * tt, n = vec3(0., 1., 0.);
      if (what == 2) {
        vec2 e = vec2(.6, 0.);
        n = normalize(vec3(table(p + e.xyy) - table(p - e.xyy), table(p + e.yxy) - table(p - e.yxy), table(p + e.yyx) - table(p - e.yyx)));
        // The front face shows the end of the boards.
        vec3 q = n.y > .7 ? p : vec3(p.x, 0., p.y * 1.7);
        col = lit(p, n, -rd, wood(q) * (n.y > .7 ? 1. : .72), 1.1);
      } else col = lit(p, n, -rd, stone(p), .35);
      // Contact: the closer the phone, the darker.
      float touch = phone(p + n * 3.);
      col *= mix(.30, 1., smoothstep(-2., 60., touch));
      col = mix(back, col, exp(-tt * .00012));
    }
  }
  float cover = what == 1 ? 1. : clamp(1. - near / (pixel * tn), 0., 1.) * step(tn, what == 2 ? t : min(tf, tw));
  if (cover > 0.) {
    if (what != 1) t = tn;
    vec3 w = ro + rd * t, p = local(w), v = -rd;
    vec2 e = vec2(.35, 0.);
    vec3 n = normalize(vec3(body(p + e.xyy) - body(p - e.xyy), body(p + e.yxy) - body(p - e.yxy), body(p + e.yyx) - body(p - e.yyx)));
    vec3 nw = uX * n.x + uY * n.y + uZ * n.z, rw = reflect(-v, nw);
    float ndv = clamp(dot(nw, v), 0., 1.), fres = .04 + .96 * pow(1. - ndv, 5.);
    vec3 to = uLamp - w; float dl = length(to); vec3 l = to / dl;
    float key = max(0., dot(nw, l)) * smoothstep(.55, .9, l.y) * 4200000. / (dl * dl) * uLight;
    vec3 c;
    if (n.z > .985 && p.z > 0.) {
      vec2 q = p.xy; float s = rrect(q, SCREEN, 43.);
      vec2 st = vec2(q.x, -q.y) / (2. * SCREEN) + .5;
      vec3 screen = pow(texture(uTex, vec2(uUv.x + st.x * uUv.z, 1. - (uUv.y + st.y * uUv.w))).rgb, vec3(2.2)) * uScreen;
      c = mix(screen, vec3(.0025, .003, .0028), smoothstep(-.6, .6, s));
      float band = smoothstep(.0, .5, sin((q.x * .9 + q.y * .55) * .0042 + uSheen * 6.2832));
      c += vec3(.9, 1., .92) * band * .0035 + studio(rw) * fres * .05 * (1. - uDead * .6);
      float glint = max(0., dot(rw, l)); c += lampColor() * (pow(glint, 2600.) * .55 + pow(glint, 90.) * .035) * min(1., uLight);
    } else {
      vec3 metal = p.z < -12.5 ? vec3(.030, .034, .033) : vec3(.17, .19, .18);
      c = metal * (lampColor() * key * .9 + .10 + spill(w, nw)) + studio(rw) * mix(vec3(.03), vec3(.42), fres) * (.35 + .65 * uLight);
      vec3 k = p - vec3(-118., 372., -13.);
      if (p.z < -13.5 && abs(k.x) < 76. && abs(k.y) < 80.) c = mix(c, vec3(.004), smoothstep(26., 24., min(length(k.xy - vec2(-30., 34.)), length(k.xy - vec2(30., -34.)))));
    }
    col = mix(col, c, cover);
  }
  // The room falls away at the edges of the picture.
  col *= 1. - .42 * smoothstep(.55, 1.35, length(uv * vec2(1.25, 1.)));
  o = vec4(tone(col), 1.);
}`;

export type V3 = [number, number, number];
export type Mat = {x: V3; y: V3; z: V3};
const cross = (a: V3, b: V3): V3 => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const unit = (a: V3): V3 => {
  const l = Math.hypot(...a) || 1;
  return [a[0] / l, a[1] / l, a[2] / l];
};

/** The phone's axes after leaning back by `pitch` (−90° is flat on its back), turning by `yaw` and rolling by `roll`, in radians. */
export const turned = (pitch: number, yaw = 0, roll = 0): Mat => {
  const [cp, sp, cy, sy, cr, sr] = [Math.cos(pitch), Math.sin(pitch), Math.cos(yaw), Math.sin(yaw), Math.cos(roll), Math.sin(roll)];
  // Roll in the phone's own plane first, then pitch about x, then yaw about the world's y.
  const go = ([x, y, z]: V3): V3 => {
    const a: V3 = [x * cr - y * sr, x * sr + y * cr, z];
    const b: V3 = [a[0], a[1] * cp - a[2] * sp, a[1] * sp + a[2] * cp];
    return [b[0] * cy + b[2] * sy, b[1], -b[0] * sy + b[2] * cy];
  };
  return {x: go([1, 0, 0]), y: go([0, 1, 0]), z: go([0, 0, 1])};
};

export type SceneShot = {
  eye: V3;
  look: V3;
  /** Vertical field of view in degrees. */
  fov: number;
  tilt?: number;
  pos: V3;
  turn: Mat;
  table?: boolean;
  floor: number;
  screen?: number;
  /** The light the screen throws on the room, when that is not simply its brightness. */
  spill?: number;
  lamp: V3;
  light: number;
  warm?: number;
  sheen?: number;
  dead?: number;
};

export const PhoneScene: React.FC<SceneShot & {width: number; height: number; density?: number; children: React.ReactNode; style?: React.CSSProperties}> = ({
  eye, look, fov, tilt = 0, pos, turn, table = true, floor, screen = 1, spill = screen, lamp, light, warm = 0.6, sheen = 0, dead = 0, width, height, density = 1.5, children, style,
}) => {
  const k = Math.min(width / DP_W, height / DP_H);
  const fwd = unit([look[0] - eye[0], look[1] - eye[1], look[2] - eye[2]]);
  const right0 = unit(cross(fwd, [0, 1, 0]));
  const up0 = cross(right0, fwd);
  const [c, s] = [Math.cos(tilt), Math.sin(tilt)];
  const right = right0.map((v, i) => v * c + up0[i] * s) as V3;
  const up = up0.map((v, i) => v * c - right0[i] * s) as V3;
  return (
    <HtmlShader
      frag={FRAG}
      width={width}
      height={height}
      density={density}
      style={style}
      uniforms={{
        uUv: [0, 0, (DP_W * k) / width, (DP_H * k) / height],
        uEye: eye, uRight: right, uUp: up, uFwd: fwd, uFocal: 1 / Math.tan((fov * Math.PI) / 360),
        uPos: pos, uX: turn.x, uY: turn.y, uZ: turn.z,
        uTable: table ? 1 : 0, uFloor: floor, uScreen: screen, uSpill: spill, uLamp: lamp, uLight: light, uWarm: warm, uSheen: sheen, uDead: dead,
      }}
    >
      <div style={{position: 'absolute', left: 0, top: 0, width: DP_W, height: DP_H, transform: `scale(${k})`, transformOrigin: '0 0'}}>{children}</div>
    </HtmlShader>
  );
};
