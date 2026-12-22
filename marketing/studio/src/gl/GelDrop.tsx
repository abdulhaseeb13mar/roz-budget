import React from 'react';
import {HtmlShader} from '../lib/htmlTexture';
import {LIQUID_LIGHTING, SDF_LIB} from './lighting.glsl';

const FRAG = `#version 300 es
precision highp float;
uniform sampler2D uTex;
uniform vec2 uRes, uFrame, uPos;
uniform float uR;          // radius in CSS pixels
uniform float uTail;       // how long the tail is, in radii
uniform vec2 uWobble;      // squash along y, and its phase
uniform float uClear;      // 0 = thick gel, 1 = clear lens
uniform float uGlow;
uniform float uBend;       // 1 = a real lens, 0 = no refraction
uniform float uVoid;       // 1 = inside is as dark as the scene behind it
out vec4 o;
${SDF_LIB}
${LIQUID_LIGHTING}

float map(vec3 p) {
  float sq = 1. + uWobble.x * sin(uWobble.y);
  p *= vec3(sqrt(sq), 1. / sq, sqrt(sq));
  p.x += .025 * sin(p.y * 3. + uWobble.y * 1.3);
  float d = length(p) - 1.;
  if (uTail > .01) d = smin(d, roundCone(p - vec3(0., .35, 0.), .58, .05, .9 + uTail), .75);
  return d * .8;
}
vec3 normal(vec3 p) {
  vec2 e = vec2(.004, 0.);
  return normalize(vec3(map(p + e.xyy) - map(p - e.xyy), map(p + e.yxy) - map(p - e.yxy), map(p + e.yyx) - map(p - e.yyx)));
}
vec4 inside(vec3 p, vec3 n, float ior) {
  vec3 r = refract(vec3(0., 0., -1.), n, 1. / ior);
  vec2 q = p.xy + r.xy * (p.z / -r.z) * .92 * uBend;
  vec2 css = uPos + q * vec2(1., -1.) * uR;
  vec2 st = css / uFrame;
  if (st.x < 0. || st.y < 0. || st.x > 1. || st.y > 1.) return vec4(0.);
  return texture(uTex, vec2(st.x, 1. - st.y));
}

void main() {
  float px = uRes.x / uFrame.x;
  vec2 frag = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y) / px;
  vec2 uv = (frag - uPos) * vec2(1., -1.) / uR;
  float near = 1e3, z = 1.6, zn = z;
  bool hit = false;
  for (int i = 0; i < 48; i++) {
    float d = map(vec3(uv, z));
    if (d < near) { near = d; zn = z; }
    if (d < .001) { hit = true; break; }
    z -= d;
    if (z < -1.6) break;
  }
  float pixel = 1. / (uR * px);
  float cover = hit ? 1. : clamp(1. - near / pixel, 0., 1.);
  float far_ = max(near, 0.);
  vec3 glow = pow(LIME * (exp(-far_ * 5.) * .030 + exp(-far_ * 1.5) * .006) * uGlow, vec3(1. / 2.2));
  if (cover <= 0.) { o = vec4(glow, 0.); return; }
  if (!hit) z = zn;
  vec3 p = vec3(uv, z), n = normal(p), v = vec3(0., 0., 1.);
  float ndv = clamp(n.z, 0., 1.);
  // The gel itself: light gathers low on the right, the rim is dense.
  float gather = pow(clamp(dot(n, normalize(vec3(.40, -.70, .50))), 0., 1.), 1.7);
  float key = clamp(dot(n, normalize(vec3(-.46, .74, .50))) * .5 + .5, 0., 1.);
  vec3 gelC = mix(LIME * .16, LIME * 1.04, smoothstep(.02, .74, ndv));
  gelC = mix(gelC, vec3(.66, 1.02, .10), gather * .70);
  gelC *= mix(.50, 1.08, key * .5 + ndv * .5);
  vec3 clearC = mix(vec3(.010, .030, .006), LIME * .30, pow(1. - ndv, 1.6)) + LIME * gather * .28;
  vec3 col = mix(gelC, mix(clearC, vec3(.0032, .0037, .0050), uVoid), uClear);
  // What floats inside, bent by the surface, with a little colour fringing near the rim.
  vec4 a = inside(p, n, 1.29), b = inside(p, n, 1.33), c = inside(p, n, 1.37);
  float ink = b.a * smoothstep(.16, .42, ndv);
  vec3 content = pow(vec3(a.r, b.g, c.b) / max(vec3(a.a, b.a, c.a), 1e-3), vec3(2.2));
  col = mix(col, content, ink);
  float fres = .05 + .95 * pow(1. - ndv, 5.);
  // The window reflections sit near the edge, so they never cover what floats inside.
  vec3 m = normalize(vec3(n.xy * .60, n.z));
  col = col * (1. - fres) + (studio(reflect(-v, m)) * mix(.05, fres, .55) + rim(n, ndv) * .9) * (1. - uVoid);
  o = vec4(mix(glow, tone(col), cover), cover);
}`;

/**
 * A drop of lime gel, big enough to look into: its children float inside and bend with the surface.
 * Children are laid out in frame coordinates, so centre them on (x, y).
 */
export const GelDrop: React.FC<{
  x: number;
  y: number;
  r: number;
  tail?: number;
  squash?: number;
  phase?: number;
  clear?: number;
  glow?: number;
  bend?: number;
  dark?: number;
  width: number;
  height: number;
  children?: React.ReactNode;
  style?: React.CSSProperties;
}> = ({x, y, r, tail = 0, squash = 0, phase = 0, clear = 0, glow = 1, bend = 1, dark = 0, width, height, children, style}) => (
  <HtmlShader
    frag={FRAG}
    width={width}
    height={height}
    density={2}
    style={style}
    uniforms={{uFrame: [width, height], uPos: [x, y], uR: r, uTail: tail, uWobble: [squash, phase], uClear: clear, uGlow: glow, uBend: bend, uVoid: dark}}
  >
    {children}
  </HtmlShader>
);
