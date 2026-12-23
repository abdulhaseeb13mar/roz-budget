import React from 'react';
import {HtmlShader} from '../lib/htmlTexture';
import {H, W} from '../theme';

/** A black-and-white film stock: lights and darkens whatever is drawn below it, and lets one colour through, lime. */
const FRAG = `#version 300 es
precision highp float;
uniform sampler2D uTex;
uniform vec2 uRes, uFrame;
uniform vec3 uCam;          // where the scene's origin is on the picture, CSS px, and its scale
uniform vec4 uLamps[4];     // in the scene: x, y, how tight the cone is, how bright
uniform vec4 uPool;         // a torch or a desk lamp on the picture: x, y, half width, half height
uniform vec2 uTorch;        // its brightness and how soft its edge is
uniform vec4 uBlind;        // light through a blind: how much, offset, spacing, angle
uniform float uAmb, uHaze, uFlash, uTime, uRain, uLime;
out vec4 o;

float h(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float n(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f);
  return mix(mix(h(i), h(i + vec2(1., 0.)), f.x), mix(h(i + vec2(0., 1.)), h(i + vec2(1., 1.)), f.x), f.y); }
float fog(vec2 p) { return n(p) * .5 + n(p * 2.1 + 7.) * .3 + n(p * 4.3 + 19.) * .2; }
float limeness(vec3 c) { float hi = max(c.g, .001); return smoothstep(.34, .6, (c.g - c.b) / hi) * smoothstep(-.02, .06, c.g - c.r) * smoothstep(.45, .6, c.r / hi); }
vec3 look(vec2 uv, float lod) { return pow(textureLod(uTex, uv, lod).rgb, vec3(2.2)); }

void main() {
  float tick = floor(uTime * 24.);
  vec2 uv = gl_FragCoord.xy / uRes + (vec2(h(vec2(tick, 1.)), h(vec2(tick, 2.))) - .5) * vec2(1.7, 2.4) / uFrame;
  vec2 p = vec2(uv.x, 1. - uv.y) * uFrame, w = (p - uCam.xy) / uCam.z;
  vec3 c = look(uv, 0.);
  float lime = limeness(c) * uLime;

  float light = uAmb, haze = 0.;
  for (int i = 0; i < 4; i++) {
    vec4 L = uLamps[i];
    if (L.w <= 0.) continue;
    vec2 d = w - L.xy;
    // A lamp close to a wall draws a scallop.
    float edge = d.y - sqrt(70. * 70. + d.x * d.x * L.z * L.z);
    float far_ = length(d * vec2(1., .8));
    float in_ = smoothstep(-6., 46. + far_ * .05, edge);
    light += L.w * in_ * 1.7 / (1. + far_ * far_ / 900000.);
    float cone = smoothstep(1., 0., abs(d.x) * L.z / max(d.y + 20., 1.)) * step(0., d.y);
    haze += L.w * cone * exp(-d.y * .0016) * (.55 + .9 * fog(w * .004 + vec2(uTime * .10, -uTime * .05)));
  }
  vec2 q = (p - uPool.xy) / uPool.zw; float r = length(q);
  if (uTorch.x > 0.) {
    float spot = smoothstep(1. + uTorch.y, 1. - uTorch.y, r);
    // The rings of a cheap torch.
    light += uTorch.x * (spot * (1.05 - .5 * r * r + .10 * cos(r * 15.)) + .16 * exp(-r * r * .55));
  }
  float s = p.x * sin(uBlind.w) + p.y * cos(uBlind.w) + uBlind.y;
  float gap = 1. - smoothstep(.20, .29, abs(fract(s / uBlind.z) - .5));
  float wet = smoothstep(.50, .78, n(vec2(p.x * .020 + n(p * .006) * 2., p.y * .0042 - uTime * 1.3)));
  light *= mix(1., gap * 1.35 + .16, uBlind.x);
  light *= 1. - uRain * wet * .55;
  light += uFlash * 3.2 * exp(-r * r * .10);
  light *= .965 + .07 * h(vec2(tick, 9.));

  // Lamps and highlights bleed into the film.
  vec3 bleed = vec3(0.); vec2 px = 1. / uFrame;
  for (int i = 0; i < 12; i++) { float a = float(i) * .5236; vec2 k = vec2(cos(a), sin(a)); bleed += look(uv + k * px * 26., 4.) * .6 + look(uv + k * px * 70., 5.) * .4; }
  bleed /= 12.;
  float bl = limeness(bleed) * uLime;

  float grey = dot(c, vec3(.32, .56, .12)) * light;
  grey += max(0., dot(bleed, vec3(.33)) - .16) * light * .34 * (1. - bl);
  grey += haze * uHaze * .055;
  grey = 1. - exp(-grey * 1.75);
  grey = mix(grey, grey * grey * (3. - 2. * grey), .55);
  vec3 col = grey * mix(vec3(.93, .985, 1.05), vec3(1.015, 1., .965), smoothstep(.1, .8, grey));
  vec3 vivid = c * (.42 + .62 * min(light, 1.35)) + c * uFlash * .5;
  col = mix(col, vivid, lime);
  col += vec3(.36, .60, .07) * bl * dot(bleed, vec3(.33)) * .5 * (1. - lime);

  vec2 v = (gl_FragCoord.xy / uRes - .5) * vec2(1., 1.18);
  col *= 1. - .78 * smoothstep(.26, .78, length(v));
  col = pow(clamp(col, 0., 1.), vec3(1. / 2.2));
  // Coarse grain at 24 pictures a second, the odd hair and scratch.
  float g = h(floor(p / 1.6) + tick * 17.) + h(floor(p / 2.6) + tick * 29. + 3.) - 1.;
  col += g * .062 * (.45 + .9 * grey * (1. - grey) * 4. * .5);
  float line = h(vec2(tick, 21.)) > .86 ? smoothstep(1.3, 0., abs(p.x - h(vec2(tick, 22.)) * uFrame.x)) * .10 : 0.;
  vec2 dc = vec2(h(vec2(tick, 31.)), h(vec2(tick, 32.))) * uFrame;
  float dust = h(vec2(tick, 33.)) > .74 ? smoothstep(7., 3., length((p - dc) * vec2(1., .55) + 5. * sin(p.yx * .2))) * .5 : 0.;
  col = col * (1. - dust) + line;
  o = vec4(col, 1.);
}`;

export type Lamp = [x: number, y: number, tight: number, bright: number];
export type NoirLight = {
  cam?: [number, number, number];
  lamps?: Lamp[];
  pool?: [number, number, number, number];
  torch?: number;
  soft?: number;
  blind?: [number, number, number, number];
  amb?: number;
  haze?: number;
  flash?: number;
  rain?: number;
  lime?: number;
};

export const Noir: React.FC<NoirLight & {f: number; children: React.ReactNode; density?: number}> = ({
  f, cam = [W / 2, H / 2, 1], lamps = [], pool = [W / 2, H / 2, 400, 400], torch = 0, soft = 0.1, blind = [0, 0, 100, 0], amb = 0.05, haze = 1, flash = 0, rain = 0, lime = 1, children, density = 1.5,
}) => {
  const all = [0, 1, 2, 3].flatMap((i) => lamps[i] ?? [0, 0, 1, 0]);
  return (
    <HtmlShader
      frag={FRAG}
      width={W}
      height={H}
      density={density}
      style={{position: 'absolute', inset: 0}}
      uniforms={{uFrame: [W, H], uCam: cam, 'uLamps[]': all, uPool: pool, uTorch: [torch, soft], uBlind: blind, uAmb: amb, uHaze: haze, uFlash: flash, uTime: f / 60, uRain: rain, uLime: lime}}
    >
      <div style={{position: 'absolute', inset: 0, width: W, height: H, overflow: 'hidden', background: '#000'}}>{children}</div>
    </HtmlShader>
  );
};
