import React from 'react';
import {Shader} from '../lib/gl';
import {LIQUID_LIGHTING, SDF_LIB} from './lighting.glsl';

const FRAG = `#version 300 es
precision highp float;
uniform vec2 uRes, uFrame, uPos, uSize;
uniform float uTime, uWobble, uAlpha, uSolid;
uniform vec4 uHit[4];     // where something bounced off: angle, strength
out vec4 o;
${SDF_LIB}
${LIQUID_LIGHTING}
void main() {
  float px = uRes.x / uFrame.x;
  vec2 p = (vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y) / px - uPos) * vec2(1., -1.) / uSize;
  float a = atan(p.y, p.x);
  float w = uWobble * (sin(a * 3. + uTime * 2.1) * .5 + sin(a * 5. - uTime * 1.6) * .3 + sin(a * 2. + uTime * 1.1) * .4);
  for (int i = 0; i < 4; i++) {
    float da = abs(mod(a - uHit[i].x + 3.14159, 6.28318) - 3.14159);
    w -= uHit[i].y * exp(-da * da * 14.);
  }
  float r = length(p) / (1. + w);
  float edge = (1. - r) * min(uSize.x, uSize.y);
  float cover = clamp(edge * px + .5, 0., 1.);
  float outer = max(-edge, 0.);
  vec3 halo = LIME * (exp(-outer / 24.) * .05 + exp(-outer / 90.) * .012);
  if (cover <= 0.) { o = vec4(pow(halo, vec3(1. / 2.2)) * uAlpha, 0.); return; }
  float z = sqrt(max(0., 1. - r * r));
  vec3 n = normalize(vec3(p / (1. + w), max(z, .001)));
  float e = 1. - z;
  vec3 c = studio(reflect(vec3(0., 0., -1.), normalize(vec3(n.xy * .40, n.z)))) * .42 * smoothstep(.36, .82, e);
  vec3 film = .5 + .5 * cos(6.2832 * (vec3(.0, .33, .67) + e * 1.6 + n.y * .35 + uTime * .05));
  c += mix(LIME, film, .26) * pow(e, 3.4) * 1.05;
  c += rim(n, z) * 1.3;
  c += LIME * .006;
  float alpha = clamp(.01 + pow(e, 3.) * .60, 0., 1.);
  vec3 s = pow(clamp(c / (1. + max(vec3(0.), c - .82)), 0., 1.), vec3(1. / 2.2));
  // Turning solid: the bubble closes into a coin of flat lime.
  vec3 lime = vec3(.7255, .9529, .2902);
  s = mix(s * smoothstep(0., .12, max(s.r, max(s.g, s.b))), lime, uSolid);
  alpha = mix(alpha, 1., uSolid);
  o = vec4(s, alpha) * cover * uAlpha;
}`;

/** A clear, wobbling bubble with a lime film. `hits` dent it where something bounces off; angles run clockwise from the right. */
export const Bubble: React.FC<{
  x: number;
  y: number;
  rx: number;
  ry: number;
  wobble?: number;
  time?: number;
  alpha?: number;
  solid?: number;
  hits?: {angle: number; strength: number}[];
  width: number;
  height: number;
  style?: React.CSSProperties;
}> = ({x, y, rx, ry, wobble = 0.012, time = 0, alpha = 1, solid = 0, hits = [], width, height, style}) => (
  <Shader
    frag={FRAG}
    width={width}
    height={height}
    style={style}
    uniforms={{
      uFrame: [width, height],
      uPos: [x, y],
      uSize: [rx, ry],
      uTime: time,
      uWobble: wobble,
      uAlpha: alpha,
      uSolid: solid,
      'uHit[]': Array.from({length: 4}, (_, i) => (hits[i] ? [-hits[i].angle, hits[i].strength, 0, 0] : [0, 0, 0, 0])).flat(),
    }}
  />
);
