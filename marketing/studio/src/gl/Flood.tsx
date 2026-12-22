import React from 'react';
import {Shader} from '../lib/gl';
import {E, clamp01, lerp, rnd} from '../lib/anim';
import {LIQUID_LIGHTING, SDF_LIB} from './lighting.glsl';

export const MAX_BLOBS = 26;
/** x, y, radius in CSS pixels. */
export type Blob = {x: number; y: number; r: number};

const FRAG = `#version 300 es
precision highp float;
uniform vec2 uRes, uFrame, uPos;
uniform float uR, uRagged, uTime, uBevel, uBlend, uSeed;
uniform vec4 uBlob[${MAX_BLOBS}];
out vec4 o;
${SDF_LIB}
${LIQUID_LIGHTING}

float ring(float a, float k, float s) {
  // Smooth noise around the circle, seamless at ±π.
  float x = (a / 6.2832 + .5) * k, i = floor(x), f = fract(x);
  f = f * f * (3. - 2. * f);
  return mix(hash(mod(i, k) + s), hash(mod(i + 1., k) + s), f) * 2. - 1.;
}
float sdf(vec2 p) {
  vec2 q = p - uPos;
  float a = atan(q.y, q.x);
  float r = uR * (1. + uRagged * (.55 * ring(a, 9., 3. + uSeed) + .45 * ring(a, 17., 11. + uSeed)));
  float d = uR > 0. ? length(q) - r : 1e4;
  for (int i = 0; i < ${MAX_BLOBS}; i++) {
    vec4 b = uBlob[i];
    if (b.z > 0.) d = smin(d, length(p - b.xy) - b.z, uBlend);
  }
  return d;
}
/** Thickness of the puddle: a rounded edge that levels out. */
float height(vec2 p) {
  float t = clamp(-sdf(p) / uBevel, 0., 1.);
  return uBevel * .62 * sqrt(1. - (1. - t) * (1. - t));
}
void main() {
  float px = uRes.x / uFrame.x;
  vec2 p = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y) / px;
  float d = sdf(p);
  float cover = clamp(.5 - d * px, 0., 1.);
  float far_ = max(d, 0.);
  vec3 glow = pow(LIME * (exp(-far_ / 26.) * .05 + exp(-far_ / 110.) * .012), vec3(1. / 2.2));
  if (cover <= 0.) { o = vec4(glow, 0.); return; }
  float flat_ = smoothstep(.80, 1.25, -d / uBevel);
  vec3 lime = vec3(.7255, .9529, .2902);
  vec3 c = lime;
  if (flat_ < 1.) {
    vec2 e = vec2(1.2, 0.);
    vec2 g = vec2(height(p + e.xy) - height(p - e.xy), height(p + e.yx) - height(p - e.yx)) / 2.4;
    vec3 n = normalize(vec3(-g.x, g.y, 1.));
    c = mix(tone(gel(n, vec3(0., 0., 1.), 1., LIME, DEEP)), lime, flat_);
  }
  o = vec4(mix(glow, c, cover), cover);
}`;

/** A puddle of brand lime seen from above: glossy at its edge, perfectly flat colour in the middle. */
export const Flood: React.FC<{
  x: number;
  y: number;
  r: number;
  ragged?: number;
  bevel?: number;
  blend?: number;
  seed?: number;
  blobs?: Blob[];
  time?: number;
  width: number;
  height: number;
  style?: React.CSSProperties;
}> = ({x, y, r, ragged = 0, bevel = 70, blend = 60, seed = 0, blobs = [], time = 0, width, height, style}) => (
  <Shader
    frag={FRAG}
    width={width}
    height={height}
    style={style}
    uniforms={{
      uFrame: [width, height],
      uPos: [x, y],
      uR: r,
      uRagged: ragged,
      uTime: time,
      uBevel: bevel,
      uBlend: blend,
      uSeed: seed,
      'uBlob[]': Array.from({length: MAX_BLOBS}, (_, i) => (blobs[i] ? [blobs[i].x, blobs[i].y, blobs[i].r, 0] : [0, 0, 0, 0])).flat(),
    }}
  />
);

/** A splash that turns into a flood: the puddle `t` frames after the hit, `full` px wide after `by` frames. */
export const surge = (t: number, full: number, by: number) => ({
  r: 200 * E.out(clamp01(t / 6)) + full * E.inSoft(clamp01((t - 3) / (by - 3))),
  ragged: lerp(0.34, 0.14, clamp01(t / by)),
});

/** Droplets thrown out by a splash, `t` frames after the hit. */
export const splashBlobs = (x: number, y: number, t: number, power = 1, count = 22): Blob[] =>
  t <= 0
    ? []
    : Array.from({length: count}, (_, i) => {
        const a = (i / count) * Math.PI * 2 + (rnd(i) - 0.5) * 0.34;
        const speed = (30 + rnd(i + 40) * 58) * power;
        const drag = 0.9;
        const dist = (speed * (1 - drag ** t)) / (1 - drag);
        const size = (13 + rnd(i + 80) * 34) * power;
        const r = size * Math.min(1, t / 3) * Math.max(0, 1 - Math.max(0, t - 16) / 26);
        return {x: x + Math.cos(a) * dist, y: y + Math.sin(a) * dist, r};
      });
