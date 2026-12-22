import React from 'react';
import {Shader, type Uniforms} from '../lib/gl';
import {F} from '../theme';
import {LIQUID_LIGHTING, SDF_LIB} from './lighting.glsl';
import {EDGE_SLOPE, textField} from './textSdf';

export const MAX_DRIPS = 9;

/** A bead hanging from the number: attached at (x, y) ems, hanging `len` below it, radius `r`. */
export type Drip = {x: number; y: number; len: number; r: number; neck: number};
/** A drop in free fall. `stretch` is how far its tail trails above it, in ems. */
export type Drop = {x: number; y: number; r: number; stretch: number};

const FRAG = `#version 300 es
precision highp float;
#define EDGE ${EDGE_SLOPE.toFixed(3)}
uniform vec2 uRes;
uniform vec2 uCenter;      // where the number sits, in canvas pixels from the bottom-left
uniform float uEm;         // canvas pixels per em at the number's depth
uniform sampler2D uTextA, uTextB;
uniform vec2 uSizeA, uSizeB;
uniform float uMix, uYaw, uPitch, uMelt, uTime, uGlow, uInflate;
uniform vec4 uDrip[${MAX_DRIPS}];
uniform vec4 uNeck[${MAX_DRIPS}];
uniform vec4 uDrop[${MAX_DRIPS}];
out vec4 o;
${SDF_LIB}
${LIQUID_LIGHTING}

/** (balloon height² / 2, its slope), continued outside the texture by plain distance. */
vec2 shape(sampler2D t, vec2 size, vec2 p) {
  vec2 lim = size * .5 - .01;
  vec2 q = clamp(p, -lim, lim);
  vec4 s = texture(t, vec2(q.x / size.x + .5, .5 - q.y / size.y));
  return vec2(s.y - EDGE * length(p - q), length(s.zw));
}

vec2 text2(vec2 p) {
  // The bottoms of the digits sag as they melt.
  float low = smoothstep(.12, -.42, p.y);
  p.y += uMelt * low * (.35 + .65 * noise1(p.x * 3.1 + 4.));
  p.x += .12 * uMelt * low * sin(p.y * 9. + uTime * 1.7 + p.x * 3.);
  vec2 a = shape(uTextA, uSizeA, p);
  if (uMix <= 0.) return a;
  return mix(a, shape(uTextB, uSizeB, p), uMix);
}

float map(vec3 p) {
  vec2 s = text2(p.xy);
  float c = 2. * uInflate;
  // |z|² = c·u is the balloon; dividing by the gradient turns that into a distance.
  float d = (p.z * p.z - c * s.x) / sqrt(c * c * max(s.y * s.y, .0016) + 4. * p.z * p.z + 1e-4);
  d = max(d, abs(p.z) - .30);
  float drips = 1e3;
  for (int i = 0; i < ${MAX_DRIPS}; i++) {
    vec4 h = uDrip[i];
    if (h.w > 0.) {
      vec3 q = p - vec3(h.x, h.y - h.z, 0.);
      float bead = roundCone(q, h.w, max(.012, uNeck[i].x), max(h.w * 1.5, .02));
      float neck = roundCone(q - vec3(0., h.w * .6, 0.), max(.010, uNeck[i].x), .062, max(h.z - h.w * .6, .02));
      drips = min(drips, smin(bead, neck, .07));
    }
    vec4 f = uDrop[i];
    if (f.z > 0.) {
      vec3 q = p - vec3(f.x, f.y, 0.);
      // A sphere with a thin, slightly hollow tail.
      float ball = length(q) - f.z;
      if (f.w > .01) ball = smin(ball, roundCone(q - vec3(0., f.z * .35, 0.), f.z * .55, f.z * .06, f.z * .9 + f.w), f.z * .75);
      drips = min(drips, ball);
    }
  }
  return smin(d, drips, .10);
}

vec3 normal(vec3 p) {
  vec2 e = vec2(.0035, 0.);
  return normalize(vec3(map(p + e.xyy) - map(p - e.xyy), map(p + e.yxy) - map(p - e.yxy), map(p + e.yyx) - map(p - e.yyx)));
}

mat3 rot(float yaw, float pitch) {
  float cy = cos(yaw), sy = sin(yaw), cp = cos(pitch), sp = sin(pitch);
  return mat3(cy, 0., -sy, 0., 1., 0., sy, 0., cy) * mat3(1., 0., 0., 0., cp, sp, 0., -sp, cp);
}

void main() {
  const float D = 8.;
  vec2 uv = (gl_FragCoord.xy - uCenter) / uEm;
  mat3 m = rot(uYaw, uPitch);
  vec3 ro = m * vec3(0., 0., D);
  vec3 rd = normalize(m * vec3(uv / D, -1.));
  float t = D - 1.1, near = 1e3;
  bool hit = false;
  for (int i = 0; i < 110; i++) {
    float d = map(ro + rd * t);
    near = min(near, d);
    if (d < .0012) { hit = true; break; }
    t += d * .82;
    if (t > D + 1.3) break;
  }
  float far_ = max(near, 0.);
  vec3 glow = LIME * (exp(-far_ * 9.) * .020 + exp(-far_ * 2.6) * .0045) * uGlow;
  glow += (hash(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) - .5) * .0006;
  if (!hit) {
    vec3 g = pow(glow, vec3(1. / 2.2));
    o = vec4(g, 0.);
    return;
  }
  vec3 p = ro + rd * t, n = normal(p);
  float ao = clamp(.35 + .65 * (map(p + n * .10) / .10), 0., 1.) * clamp(.5 + .5 * (map(p + n * .28) / .28), 0., 1.);
  vec3 c = gel(n, -rd, ao, LIME, DEEP);
  o = vec4(tone(c), 1.);
}`;

const pack = (n: number, f: (i: number) => number[]) => Array.from({length: n}, (_, i) => f(i)).flat();

/**
 * The hook's hero: a number made of glossy lime liquid that sags, drips and changes its digits by
 * melting from one to the next. Positions are in ems of the number, with (0, 0) at its middle.
 */
export const LiquidNumber: React.FC<{
  from: string;
  to?: string;
  mix?: number;
  em: number;
  cx: number;
  cy: number;
  width: number;
  height: number;
  drips?: Drip[];
  drops?: Drop[];
  melt?: number;
  yaw?: number;
  pitch?: number;
  glow?: number;
  time?: number;
  /** How round the strokes are: 1 is a circular tube. */
  inflate?: number;
  ratio?: number;
  style?: React.CSSProperties;
}> = ({from, to, mix = 0, em, cx, cy, width, height, drips = [], drops = [], melt = 0, yaw = 0, pitch = 0, glow = 1, time = 0, inflate = 1.25, ratio = 2, style}) => {
  const a = textField(from, F.display, 800);
  const b = textField(to ?? from, F.display, 800);
  const none = [0, 0, 0, 0];
  const uniforms: Uniforms = {
    uCenter: [cx * ratio, (height - cy) * ratio],
    uEm: em * ratio,
    uTextA: a,
    uTextB: b,
    uSizeA: [a.emW, a.emH],
    uSizeB: [b.emW, b.emH],
    uMix: mix,
    uYaw: yaw,
    uPitch: pitch,
    uMelt: melt,
    uTime: time,
    uGlow: glow,
    uInflate: inflate,
    'uDrip[]': pack(MAX_DRIPS, (i) => (drips[i] ? [drips[i].x, drips[i].y, drips[i].len, drips[i].r] : none)),
    'uNeck[]': pack(MAX_DRIPS, (i) => (drips[i] ? [drips[i].neck, 0, 0, 0] : none)),
    'uDrop[]': pack(MAX_DRIPS, (i) => (drops[i] ? [drops[i].x, drops[i].y, drops[i].r, drops[i].stretch] : none)),
  };
  return <Shader frag={FRAG} uniforms={uniforms} width={width} height={height} ratio={ratio} style={style} />;
};
