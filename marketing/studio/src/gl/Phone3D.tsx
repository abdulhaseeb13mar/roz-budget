import React from 'react';
import {DP_H, DP_W} from '../app/ui';
import {HtmlShader} from '../lib/htmlTexture';
import {LIQUID_LIGHTING} from './lighting.glsl';

const FRAG = `#version 300 es
precision highp float;
uniform sampler2D uTex;
uniform vec2 uRes, uFrame;     // canvas pixels, CSS pixels
uniform vec2 uPos;             // the phone's middle, CSS pixels from the top left
uniform float uScale;          // CSS pixels per dp at the phone's depth
uniform vec3 uRot;             // yaw, pitch, roll
uniform vec4 uUv;              // where the screen sits in the texture: offset, size
uniform float uSheen, uGlow, uDim;
out vec4 o;
${LIQUID_LIGHTING}

const vec2 SCREEN = vec2(${(DP_W / 2).toFixed(1)}, ${(DP_H / 2).toFixed(1)});
const vec3 BODY = vec3(SCREEN + 9., 13.);
const float RC = 52., RE = 7.;

float rrect(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return min(max(q.x, q.y), 0.) + length(max(q, 0.)) - r; }

float body(vec3 p) {
  float d = rrect(p.xy, BODY.xy, RC);
  vec2 w = vec2(d + RE, abs(p.z) - BODY.z + RE);
  float b = min(max(w.x, w.y), 0.) + length(max(w, 0.)) - RE;
  // Volume and power keys on the right-hand rail.
  vec3 k = vec3(p.x - BODY.x, p.y, p.z);
  float keys = min(rrect(k.yz - vec2(170., 0.), vec2(28., 3.4), 3.), rrect(k.yz - vec2(82., 0.), vec2(52., 3.4), 3.));
  return min(b, max(keys, abs(k.x) - 2.6));
}

vec3 normal(vec3 p) {
  vec2 e = vec2(.35, 0.);
  return normalize(vec3(body(p + e.xyy) - body(p - e.xyy), body(p + e.yxy) - body(p - e.yxy), body(p + e.yyx) - body(p - e.yyx)));
}

mat3 rotation(vec3 r) {
  float cy = cos(r.x), sy = sin(r.x), cp = cos(r.y), sp = sin(r.y), cr = cos(r.z), sr = sin(r.z);
  mat3 Y = mat3(cy, 0., -sy, 0., 1., 0., sy, 0., cy);
  mat3 P = mat3(1., 0., 0., 0., cp, sp, 0., -sp, cp);
  mat3 R = mat3(cr, sr, 0., -sr, cr, 0., 0., 0., 1.);
  return Y * P * R;
}

void main() {
  float px = uRes.x / uFrame.x;
  vec2 frag = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y) / px;
  vec2 uv = (frag - uPos) * vec2(1., -1.) / uScale;
  const float D = 2600.;
  mat3 m = transpose(rotation(uRot));
  vec3 ro = m * vec3(0., 0., D);
  vec3 rd = normalize(m * vec3(uv, -D));
  float t = D - 620., d = 1e4, near = 1e4, tn = t;
  bool hit = false;
  for (int i = 0; i < 90; i++) {
    d = body(ro + rd * t);
    if (d < near) { near = d; tn = t; }
    if (d < .05) { hit = true; break; }
    t += d;
    if (t > D + 700.) break;
  }
  float pixel = 1. / (uScale * px);
  float cover = hit ? 1. : clamp(1. - near / pixel, 0., 1.);
  vec3 glow = vec3(.55, .92, .12) * exp(-max(near, 0.) / 46.) * uGlow;
  if (cover <= 0.) { o = vec4(glow, 0.); return; }
  if (!hit) t = tn;
  vec3 p = ro + rd * t, n = normal(p), v = -rd;
  // Lights stay put while the phone turns.
  vec3 nw = n * m, vw = v * m, rw = reflect(-vw, nw);
  float ndv = clamp(dot(nw, vw), 0., 1.);
  float fres = .04 + .96 * pow(1. - ndv, 5.);
  vec3 col;
  if (n.z > .985 && p.z > 0.) {
    vec2 q = p.xy;
    float s = rrect(q, SCREEN, 43.);
    vec2 st = vec2(q.x, -q.y) / (2. * SCREEN) + .5;
    vec3 screen = texture(uTex, vec2(uUv.x + st.x * uUv.z, 1. - (uUv.y + st.y * uUv.w))).rgb * uDim;
    vec3 bezel = vec3(.012, .015, .013);
    col = mix(screen, bezel, smoothstep(-.6, .6, s));
    // Glass: a faint diagonal sheen plus the softbox when the phone is turned towards it.
    float band = smoothstep(.0, .5, sin((q.x * .9 + q.y * .55) * .0042 + uSheen * 6.2832));
    col += vec3(.90, 1., .92) * band * .018;
    col += pow(studio(rw) * fres * .55, vec3(1. / 2.2)) * .35 * smoothstep(.0, .25, length(uRot.xy));
  } else {
    // Dark brushed metal.
    vec3 env = studio(rw);
    vec3 metal = vec3(.17, .19, .18) * (.25 + .75 * clamp(nw.y * .5 + .6, 0., 1.)) + env * mix(vec3(.11), vec3(.75), fres);
    col = pow(clamp(metal / (1. + metal * .35), 0., 1.), vec3(1. / 2.2));
  }
  o = vec4(col * cover + glow * (1. - cover), cover);
}`;

export type PhoneShot = {
  x: number;
  y: number;
  /** Pixels per dp. The phone is 430×933 dp. */
  scale: number;
  yaw?: number;
  pitch?: number;
  roll?: number;
  sheen?: number;
  glow?: number;
  dim?: number;
};

/**
 * A phone lit like the liquid, showing live app screens. The screen is laid out once at `texScale` pixels per
 * dp and mapped onto the glass, so camera moves never re-layout or jitter its text.
 */
export const Phone3D: React.FC<PhoneShot & {width: number; height: number; density?: number; children: React.ReactNode; style?: React.CSSProperties}> = ({
  x,
  y,
  scale,
  yaw = 0,
  pitch = 0,
  roll = 0,
  sheen = 0,
  glow = 0,
  dim = 1,
  width,
  height,
  density = 2,
  children,
  style,
}) => {
  const k = Math.min(width / DP_W, height / DP_H);
  return (
    <HtmlShader
      frag={FRAG}
      width={width}
      height={height}
      density={density}
      style={style}
      uniforms={{
        uFrame: [width, height],
        uPos: [x, y],
        uScale: scale,
        uRot: [yaw, pitch, roll],
        uUv: [0, 0, (DP_W * k) / width, (DP_H * k) / height],
        uSheen: sheen,
        uGlow: glow,
        uDim: dim,
      }}
    >
      <div style={{position: 'absolute', left: 0, top: 0, width: DP_W, height: DP_H, transform: `scale(${k})`, transformOrigin: '0 0'}}>{children}</div>
    </HtmlShader>
  );
};
