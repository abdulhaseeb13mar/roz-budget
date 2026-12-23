import React, {useLayoutEffect, useRef, useState} from 'react';
import {continueRender, delayRender} from 'remotion';
import {rnd} from '../lib/anim';
import {F, loadFonts} from '../theme';

/** A place on the ride and which way the train points there. */
export type Pose = {p: V3; fwd: V3; up: V3; right: V3};
export type V3 = [number, number, number];
export type Cam = {eye: V3; fwd: V3; up: V3; fov: number};
/** A sign over the track, readable from the train and from behind. */
export type Gate = {at: number; title: string; sub?: string; color: string; w?: number; lift?: number; small?: boolean};

export const add = (a: V3, b: V3, k = 1): V3 => [a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k];
export const cross = (a: V3, b: V3): V3 => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
export const dot = (a: V3, b: V3) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
export const unit = (a: V3): V3 => {
  const l = Math.hypot(...a) || 1;
  return [a[0] / l, a[1] / l, a[2] / l];
};
const linear = (hex: string): V3 => [1, 3, 5].map((i) => (parseInt(hex.slice(i, i + 2), 16) / 255) ** 2.2) as V3;

const STRIDE = 10;
/** Collects triangles: position, normal, colour and how much of the colour is its own light. */
class Mesh {
  data: number[] = [];
  tri(a: V3, b: V3, c: V3, n: [V3, V3, V3], col: V3, glow: number) {
    [a, b, c].forEach((v, i) => this.data.push(...v, ...n[i], ...col, glow));
  }
  /** Rings of points joined into a tube. */
  tube(rings: {c: V3; r: V3; u: V3}[], radius: number, sides: number, col: V3, glow: number) {
    const at = (k: number, i: number): [V3, V3] => {
      const a = (i / sides) * Math.PI * 2;
      const n = add([0, 0, 0], rings[k].r, Math.cos(a));
      const m = add(n, rings[k].u, Math.sin(a));
      return [add(rings[k].c, m, radius), m];
    };
    for (let k = 0; k + 1 < rings.length; k++) {
      for (let i = 0; i < sides; i++) {
        const [a, na] = at(k, i);
        const [b, nb] = at(k, i + 1);
        const [c, nc] = at(k + 1, i + 1);
        const [d, nd] = at(k + 1, i);
        this.tri(a, b, c, [na, nb, nc], col, glow);
        this.tri(a, c, d, [na, nc, nd], col, glow);
      }
    }
  }
  /** A bar from `a` to `b` with a square section. */
  bar(a: V3, b: V3, thick: number, col: V3, glow: number) {
    const z = unit(add(b, a, -1));
    const x = unit(cross(z, Math.abs(z[1]) > 0.9 ? [1, 0, 0] : [0, 1, 0]));
    const y = cross(z, x);
    const c = (e: V3, i: number, j: number) => add(add(e, x, i * thick), y, j * thick);
    for (const [i, j, k, l, n] of [
      [1, -1, 1, 1, x],
      [-1, 1, -1, -1, x.map((v) => -v)],
      [1, 1, -1, 1, y],
      [-1, -1, 1, -1, y.map((v) => -v)],
    ] as [number, number, number, number, V3][]) {
      this.tri(c(a, i, j), c(a, k, l), c(b, k, l), [n, n, n], col, glow);
      this.tri(c(a, i, j), c(b, k, l), c(b, i, j), [n, n, n], col, glow);
    }
  }
}

const RAIL = 0.62;
/** The track, everything that holds it up, and the lights along it. `pose` runs from `from` to `to`. */
const buildTrack = (pose: (u: number) => Pose, from: number, to: number, gates: Gate[]) => {
  const m = new Mesh();
  // Even steps along the track, whatever the train's speed.
  const steps: {q: Pose; s: number}[] = [];
  let s = 0;
  let last = pose(from);
  steps.push({q: last, s});
  for (let u = from; u <= to; u += 0.25) {
    const q = pose(u);
    const d = Math.hypot(...add(q.p, last.p, -1));
    if (d >= 0.45) {
      s += d;
      steps.push({q, s});
      last = q;
    }
  }
  const lime = linear('#B9F34A');
  const steel: V3 = [0.055, 0.06, 0.075];
  for (const side of [-1, 1]) {
    const rings = steps.map(({q}) => ({c: add(q.p, q.right, side * RAIL), r: q.right, u: q.up}));
    m.tube(rings, 0.055, 7, lime, 1.15);
  }
  m.tube(steps.map(({q}) => ({c: add(q.p, q.up, -0.62), r: q.right, u: q.up})), 0.2, 8, steel, 0);
  let tie = 0;
  let leg = 4;
  for (const {q, s: at} of steps) {
    if (at >= tie) {
      tie = at + 1.15;
      const spine = add(q.p, q.up, -0.5);
      m.bar(add(q.p, q.right, -RAIL), spine, 0.045, steel, 0);
      m.bar(add(q.p, q.right, RAIL), spine, 0.045, steel, 0);
    }
    if (at >= leg) {
      leg = at + 8.5;
      const foot = add(q.p, q.up, -0.75);
      if (q.up[1] > 0.45 && foot[1] > 1) {
        m.bar(foot, [foot[0], 0, foot[2]], 0.13, steel, 0);
        if (foot[1] > 9) {
          const wide = foot[1] * 0.16;
          m.bar(add(foot, [0, -1, 0]), [foot[0] + wide, 0, foot[2]], 0.09, steel, 0);
          m.bar(add(foot, [0, -1, 0]), [foot[0] - wide, 0, foot[2]], 0.09, steel, 0);
        }
      }
    }
  }
  for (const g of gates) {
    const q = pose(g.at);
    const c = linear(g.color);
    const half = (g.w ?? 8.4) / 2 + 0.35;
    const top = (g.lift ?? 4.1) + (g.small ? 1 : 2.1);
    for (const side of [-1, 1]) m.bar(add(add(q.p, q.right, side * half), q.up, -1.6), add(add(q.p, q.right, side * half), q.up, top), 0.1, c, 1.0);
    m.bar(add(add(q.p, q.right, -half), q.up, top), add(add(q.p, q.right, half), q.up, top), 0.1, c, 1.0);
  }
  // Specks in the air, for the wind.
  for (let i = 0; i < 900; i++) {
    const {q} = steps[Math.floor(rnd(i + 0.3) * steps.length)];
    const a = rnd(i + 0.7) * Math.PI * 2;
    const r = 1.9 + rnd(i + 0.1) * 6;
    const c = add(add(q.p, q.right, Math.cos(a) * r), q.up, 1 + Math.sin(a) * r);
    m.bar(c, add(c, q.up, 0.035), 0.017, [0.75, 0.85, 1], 0.9);
  }
  return new Float32Array(m.data);
};

const SIGN_W = 1024;
const SIGN_H = 440;
/** A neon sign, drawn once per gate. */
const drawSign = (g: Gate) => {
  const c = document.createElement('canvas');
  c.width = SIGN_W;
  c.height = SIGN_H;
  const x = c.getContext('2d')!;
  x.fillStyle = 'rgba(7,9,14,.93)';
  x.beginPath();
  x.roundRect(16, 16, SIGN_W - 32, SIGN_H - 32, 54);
  x.fill();
  x.lineWidth = 15;
  x.strokeStyle = g.color;
  x.stroke();
  x.textAlign = 'center';
  x.textBaseline = 'alphabetic';
  const fitted = (text: string, size: number, weight: number, y: number, color: string) => {
    let s = size;
    do {
      x.font = `${weight} ${s}px "${F.display}"`;
      x.letterSpacing = `${-0.04 * s}px`;
      s -= 4;
    } while (x.measureText(text).width > SIGN_W - 130);
    x.fillStyle = color;
    x.fillText(text, SIGN_W / 2, y);
  };
  if (g.sub) {
    fitted(g.title, 172, 900, 206, '#F4F1EA');
    fitted(g.sub, 158, 800, 370, g.color);
  } else fitted(g.title, 250, 900, 306, '#F4F1EA');
  return c;
};

const MESH_VS = `#version 300 es
in vec3 aPos, aNor; in vec4 aCol; uniform mat4 uVP; uniform vec3 uEye;
out vec3 vPos, vNor; out vec4 vCol;
void main() { vPos = aPos; vNor = aNor; vCol = aCol; gl_Position = uVP * vec4(aPos - uEye, 1.); }`;
/** What is far away: the same night for the sky, the ground and the mist everything fades into. */
const NIGHT = `
uniform vec3 uEye; uniform float uTime;
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
vec3 haze(vec3 d) {
  float h = d.y;
  vec3 c = mix(vec3(.0085, .0080, .0230), vec3(.0016, .0022, .0060), smoothstep(-.02, .50, h));
  c += vec3(.115, .030, .105) * exp(-abs(h) * 13.) * .42 + vec3(.20, .085, .035) * exp(-abs(h) * 42.) * .30;
  return c;
}`;
const MESH_FS = `#version 300 es
precision highp float;
in vec3 vPos, vNor; in vec4 vCol; out vec4 o; uniform vec3 uLook;
${NIGHT}
void main() {
  vec3 to = vPos - uEye; float d = length(to); vec3 dir = to / d; vec3 n = normalize(vNor);
  float moon = max(0., dot(n, normalize(vec3(-.4, .8, .3))));
  float lamp = pow(max(0., dot(dir, uLook)), 3.) * max(0., dot(n, -dir)) * 5. / (1. + d * d * .02);
  vec3 c = vCol.rgb * (vec3(.10, .09, .16) + moon * vec3(.55, .62, .85) + lamp * vec3(1., .95, .85));
  c = mix(c, vCol.rgb * vCol.a, step(.01, vCol.a));
  float fog = 1. - exp(-d * (vCol.a > .01 ? .0070 : .011));
  o = vec4(mix(c, haze(dir), fog), 1.);
}`;
const FULL_VS = `#version 300 es
in vec2 aPos; out vec2 vUv; void main() { vUv = aPos * .5 + .5; gl_Position = vec4(aPos, 1., 1.); }`;
const SKY_FS = `#version 300 es
precision highp float;
in vec2 vUv; out vec4 o; uniform vec3 uRight, uUp, uLook; uniform vec2 uTan;
${NIGHT}
void main() {
  vec2 q = vUv * 2. - 1.;
  vec3 d = normalize(uLook + uRight * q.x * uTan.x + uUp * q.y * uTan.y);
  vec3 c = haze(d);
  float az = atan(d.x, -d.z);
  if (d.y > 0.) {
    // Stars, and a skyline with some of its windows lit.
    vec2 g = vec2(az * 24., asin(d.y) * 26.); vec2 id = floor(g); vec2 f = fract(g) - .5;
    float s = hash(id); vec2 off = vec2(hash(id + 3.), hash(id + 7.)) * .7 - .35;
    c += mix(vec3(.75, .85, 1.), vec3(1., .85, .7), hash(id + 2.)) * smoothstep(.055, .0, length(f - off)) * step(.70, s) * pow(hash(id + 11.), 3.) * 1.6 * smoothstep(.05, .35, d.y);
    for (int k = 0; k < 2; k++) {
      float n = k == 0 ? 17. : 31.; float block = floor(az * n + float(k) * .4);
      float bh = (k == 0 ? .022 : .010) + (k == 0 ? .105 : .055) * pow(hash(vec2(block, 1. + float(k))), 3.);
      float gap = step(.06, fract(az * n + float(k) * .4)) * smoothstep(bh + .0012, bh - .0012, d.y);
      vec2 w = vec2(fract(az * n + float(k) * .4) * 5., d.y * 105.);
      vec2 e = abs(fract(w) - .5);
      float lit = step(.66, hash(floor(w) + block * 17.)) * smoothstep(.34, .22, e.x) * smoothstep(.30, .16, e.y);
      c = mix(c, vec3(.0045, .0045, .0110) * (k == 0 ? 1. : 1.7) + vec3(1., .60, .28) * lit * (k == 0 ? .30 : .20), gap);
    }
  } else {
    float t = -uEye.y / min(d.y, -1e-4); vec3 p = uEye + d * t;
    float foot = max(.02, t * uTan.y * 2. / 1400. / max(.05, -d.y));
    vec3 g = vec3(.0030, .0036, .0070);
    for (int k = 0; k < 2; k++) {
      float cell = k == 0 ? 7.5 : 19.; vec2 id = floor(p.xz / cell); vec2 f = (fract(p.xz / cell) - .5) * cell;
      float h = hash(id + float(k) * 31.); vec2 off = (vec2(hash(id + 5.), hash(id + 9.)) - .5) * cell * .6;
      float r = length(f - off); float size = k == 0 ? .15 : .30;
      vec3 tint = h > .93 ? vec3(.485, .896, .066) : h > .82 ? vec3(1., .16, .42) : vec3(1., .56, .22);
      float core = smoothstep(size + foot, size * .4, r) * min(1., size * size / (foot * foot) * 2.2 + .12);
      g += tint * step(k == 0 ? .50 : .40, h) * (core * (k == 0 ? 4. : 6.) + .055 / (1. + r * r * (k == 0 ? 1.1 : .35)));
    }
    // Mist over the park: dark close by, glowing only where it meets the sky.
    c = mix(g, haze(normalize(vec3(d.x, .42 * exp(-t * .0040), d.z))), 1. - exp(-t * .0068));
  }
  o = vec4(c, 1.);
}`;
const SIGN_VS = `#version 300 es
in vec3 aPos; in vec2 aUv; uniform mat4 uVP; uniform vec3 uEye; out vec2 vUv; out float vD;
void main() { vUv = aUv; vec3 q = aPos - uEye; vD = length(q); gl_Position = uVP * vec4(q, 1.); }`;
const SIGN_FS = `#version 300 es
precision highp float; in vec2 vUv; in float vD; out vec4 o; uniform sampler2D uTex; uniform float uGain;
void main() {
  vec4 t = texture(uTex, vUv); vec3 c = pow(t.rgb, vec3(2.2)); float fog = exp(-vD * .0075);
  o = vec4(c * uGain * fog, t.a * mix(.2, 1., fog));
}`;
const ADD_FS = `#version 300 es
precision highp float; in vec2 vUv; out vec4 o; uniform sampler2D uTex; uniform float uGain; void main() { o = vec4(texture(uTex, vUv).rgb * uGain, 1.); }`;
const DOWN_FS = `#version 300 es
precision highp float; in vec2 vUv; out vec4 o; uniform sampler2D uTex; uniform vec2 uPx; uniform float uCut;
void main() {
  vec3 c = texture(uTex, vUv).rgb * 4.;
  c += texture(uTex, vUv + uPx).rgb + texture(uTex, vUv - uPx).rgb + texture(uTex, vUv + uPx * vec2(1., -1.)).rgb + texture(uTex, vUv - uPx * vec2(1., -1.)).rgb;
  c /= 8.;
  float l = max(c.r, max(c.g, c.b));
  o = vec4(uCut > 0. ? c * smoothstep(uCut, uCut + .5, l) : c, 1.);
}`;
const UP_FS = `#version 300 es
precision highp float; in vec2 vUv; out vec4 o; uniform sampler2D uTex; uniform vec2 uPx;
void main() {
  vec3 c = vec3(0.);
  for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) c += texture(uTex, vUv + uPx * vec2(i, j)).rgb * (2. - abs(float(i))) * (2. - abs(float(j)));
  o = vec4(c / 16., 1.);
}`;
const FINAL_FS = `#version 300 es
precision highp float; in vec2 vUv; out vec4 o; uniform sampler2D uTex, uBloom; uniform float uRush, uDim;
void main() {
  vec2 q = vUv - vec2(.5, .56); float e = dot(q, q);
  // At speed the edges smear outwards and split a little.
  vec3 c = vec3(0.);
  for (int i = 0; i < 6; i++) {
    float k = float(i) / 5.; vec2 s = q * (1. - uRush * e * .22 * k); float ca = uRush * e * .012;
    c += vec3(texture(uTex, s * (1. - ca) + vec2(.5, .56)).r, texture(uTex, s + vec2(.5, .56)).g, texture(uTex, s * (1. + ca) + vec2(.5, .56)).b);
  }
  c = c / 6. + texture(uBloom, vUv).rgb * .34;
  c *= (1. - e * .75) * uDim;
  // Compress the brightest channel and keep the hue, so that lime stays lime; only the hottest cores turn white.
  float top = max(c.r, max(c.g, max(c.b, 1e-5)));
  float mapped = 1. - exp(-top * 1.55);
  c *= mapped / top;
  c = mix(c, vec3(mapped), smoothstep(1.5, 5., top) * .7);
  o = vec4(pow(clamp(c, 0., 1.), vec3(1. / 2.2)), 1.);
}`;

type Gl = WebGL2RenderingContext;
const link = (gl: Gl, vs: string, fs: string, attribs: string[]) => {
  const p = gl.createProgram()!;
  for (const [t, src] of [[gl.VERTEX_SHADER, vs], [gl.FRAGMENT_SHADER, fs]] as const) {
    const s = gl.createShader(t)!;
    gl.shaderSource(s, src);
    gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(`Coaster: ${gl.getShaderInfoLog(s)}`);
    gl.attachShader(p, s);
  }
  attribs.forEach((a, i) => gl.bindAttribLocation(p, i, a));
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(`Coaster: ${gl.getProgramInfoLog(p)}`);
  const cache = new Map<string, WebGLUniformLocation | null>();
  return {p, u: (n: string) => (cache.has(n) ? cache.get(n)! : (cache.set(n, gl.getUniformLocation(p, n)), cache.get(n)!))};
};
type Target = {fbo: WebGLFramebuffer; tex: WebGLTexture; w: number; h: number};
const target = (gl: Gl, w: number, h: number): Target => {
  const tex = gl.createTexture()!;
  gl.bindTexture(gl.TEXTURE_2D, tex);
  gl.texStorage2D(gl.TEXTURE_2D, 1, gl.RGBA16F, w, h);
  for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, gl.LINEAR], [gl.TEXTURE_MAG_FILTER, gl.LINEAR], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
  const fbo = gl.createFramebuffer()!;
  gl.bindFramebuffer(gl.FRAMEBUFFER, fbo);
  gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, tex, 0);
  return {fbo, tex, w, h};
};

const setup = (gl: Gl, w: number, h: number, track: Float32Array, pose: (u: number) => Pose, gates: Gate[]) => {
  if (!gl.getExtension('EXT_color_buffer_float') || !gl.getExtension('OES_texture_float_linear')) throw new Error('Coaster needs float targets');
  const vao = (draw: () => void) => {
    const v = gl.createVertexArray()!;
    gl.bindVertexArray(v);
    draw();
    gl.bindVertexArray(null);
    return v;
  };
  const buffer = (data: Float32Array) => {
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
  };
  const attr = (i: number, size: number, stride: number, off: number) => {
    gl.enableVertexAttribArray(i);
    gl.vertexAttribPointer(i, size, gl.FLOAT, false, stride * 4, off * 4);
  };
  const mesh = vao(() => {
    buffer(track);
    attr(0, 3, STRIDE, 0);
    attr(1, 3, STRIDE, 3);
    attr(2, 4, STRIDE, 6);
  });
  const full = vao(() => {
    buffer(new Float32Array([-1, -1, 3, -1, -1, 3]));
    attr(0, 2, 2, 0);
  });
  const signs = gates.map((g) => {
    const q = pose(g.at);
    const sw = g.w ?? 8.4;
    const sh = (sw * SIGN_H) / SIGN_W;
    const mid = add(q.p, q.up, g.lift ?? 4.1);
    const c = (x: number, y: number) => add(add(mid, q.right, x * sw), q.up, y * sh);
    const v = (x: number, y: number) => [...c(x, y), x + 0.5, y + 0.5];
    const tex = gl.createTexture()!;
    gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
    gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, drawSign(g));
    gl.generateMipmap(gl.TEXTURE_2D);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
    const flip = (x: number, y: number) => [...c(x, y), 0.5 - x, y + 0.5];
    return {
      mid,
      fwd: q.fwd,
      tex,
      front: vao(() => {
        buffer(new Float32Array([v(-0.5, -0.5), v(0.5, -0.5), v(0.5, 0.5), v(-0.5, -0.5), v(0.5, 0.5), v(-0.5, 0.5)].flat()));
        attr(0, 3, 5, 0);
        attr(1, 2, 5, 3);
      }),
      back: vao(() => {
        buffer(new Float32Array([flip(-0.5, -0.5), flip(0.5, -0.5), flip(0.5, 0.5), flip(-0.5, -0.5), flip(0.5, 0.5), flip(-0.5, 0.5)].flat()));
        attr(0, 3, 5, 0);
        attr(1, 2, 5, 3);
      }),
    };
  });
  // The scene is drawn into a multisampled buffer, resolved, and added up over the shutter's time.
  const ms = gl.createFramebuffer()!;
  gl.bindFramebuffer(gl.FRAMEBUFFER, ms);
  for (const [format, at] of [[gl.RGBA16F, gl.COLOR_ATTACHMENT0], [gl.DEPTH_COMPONENT24, gl.DEPTH_ATTACHMENT]] as const) {
    const rb = gl.createRenderbuffer()!;
    gl.bindRenderbuffer(gl.RENDERBUFFER, rb);
    gl.renderbufferStorageMultisample(gl.RENDERBUFFER, 4, format, w, h);
    gl.framebufferRenderbuffer(gl.FRAMEBUFFER, at, gl.RENDERBUFFER, rb);
  }
  if (gl.checkFramebufferStatus(gl.FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) throw new Error('Coaster: no multisampled float buffer');
  const one = target(gl, w, h);
  const sum = target(gl, w, h);
  const mips: Target[] = [];
  for (let k = 1; k <= 6; k++) mips.push(target(gl, Math.max(2, w >> k), Math.max(2, h >> k)));
  const quad = ['aPos'];
  return {
    mesh, full, signs, ms, one, sum, mips, count: track.length / STRIDE,
    pMesh: link(gl, MESH_VS, MESH_FS, ['aPos', 'aNor', 'aCol']),
    pSky: link(gl, FULL_VS, SKY_FS, quad),
    pSign: link(gl, SIGN_VS, SIGN_FS, ['aPos', 'aUv']),
    pAdd: link(gl, FULL_VS, ADD_FS, quad),
    pDown: link(gl, FULL_VS, DOWN_FS, quad),
    pUp: link(gl, FULL_VS, UP_FS, quad),
    pFinal: link(gl, FULL_VS, FINAL_FS, quad),
  };
};

const NEAR = 0.12;
const FAR = 900;
const project = (c: Cam, aspect: number) => {
  const right = unit(cross(c.fwd, c.up));
  const up = cross(right, c.fwd);
  const t = Math.tan(c.fov / 2);
  const sx = 1 / (t * aspect);
  const sy = 1 / t;
  const a = -(FAR + NEAR) / (FAR - NEAR);
  const b = (-2 * FAR * NEAR) / (FAR - NEAR);
  const z: V3 = [-c.fwd[0], -c.fwd[1], -c.fwd[2]];
  // Column-major projection times rotation; positions arrive relative to the eye.
  const m = new Float32Array(16);
  for (let i = 0; i < 3; i++) {
    m[i * 4] = right[i] * sx;
    m[i * 4 + 1] = up[i] * sy;
    m[i * 4 + 2] = z[i] * a;
    m[i * 4 + 3] = -z[i];
  }
  m[14] = b;
  return {m, right, up, tan: [t * aspect, t] as [number, number]};
};

export type Ride = {pose: (u: number) => Pose; from: number; to: number; gates: Gate[]};
const built = new WeakMap<Ride, Float32Array>();

/** A roller coaster at night. `camera` gives the view at any moment, so that every frame can be exposed over time. */
export const Coaster: React.FC<{ride: Ride; camera: (f: number) => Cam; f: number; samples?: number; shutter?: number; rush?: number; dim?: number; width: number; height: number; ratio?: number; style?: React.CSSProperties}> = ({
  ride, camera, f, samples = 8, shutter = 0.9, rush = 0, dim = 1, width, height, ratio = 1.5, style,
}) => {
  const ref = useRef<HTMLCanvasElement>(null);
  const st = useRef<{gl: Gl; k: ReturnType<typeof setup>} | null>(null);
  const [ready, setReady] = useState(false);
  const [handle] = useState(() => delayRender('Building the ride'));
  // The signs are drawn with the films' own typeface, so it has to be there first.
  useLayoutEffect(() => {
    Promise.resolve(loadFonts()).then(() => setReady(true));
  }, []);

  useLayoutEffect(() => {
    if (!ready) return;
    const canvas = ref.current!;
    const {width: w, height: h} = canvas;
    if (!st.current) {
      const gl = canvas.getContext('webgl2', {alpha: false, antialias: false, depth: false, preserveDrawingBuffer: true});
      if (!gl) throw new Error('WebGL2 is unavailable: render with --gl=angle-egl or --gl=angle');
      if (!built.has(ride)) built.set(ride, buildTrack(ride.pose, ride.from, ride.to, ride.gates));
      st.current = {gl, k: setup(gl, w, h, built.get(ride)!, ride.pose, ride.gates)};
    }
    const {gl, k} = st.current;
    const fill = (prog: ReturnType<typeof link>, to: Target | null, tex: WebGLTexture) => {
      gl.bindFramebuffer(gl.FRAMEBUFFER, to ? to.fbo : null);
      gl.viewport(0, 0, to ? to.w : w, to ? to.h : h);
      gl.useProgram(prog.p);
      gl.activeTexture(gl.TEXTURE0);
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.uniform1i(prog.u('uTex'), 0);
      gl.bindVertexArray(k.full);
    };
    gl.disable(gl.BLEND);
    gl.bindFramebuffer(gl.FRAMEBUFFER, k.sum.fbo);
    gl.clearColor(0, 0, 0, 1);
    gl.clear(gl.COLOR_BUFFER_BIT);
    for (let i = 0; i < samples; i++) {
      const c = camera(f + ((i + 0.5) / samples - 0.5) * shutter);
      const {m, right, up, tan} = project(c, w / h);
      gl.bindFramebuffer(gl.FRAMEBUFFER, k.ms);
      gl.viewport(0, 0, w, h);
      gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.disable(gl.DEPTH_TEST);
      gl.useProgram(k.pSky.p);
      gl.uniform3fv(k.pSky.u('uEye'), c.eye);
      gl.uniform3fv(k.pSky.u('uRight'), right);
      gl.uniform3fv(k.pSky.u('uUp'), up);
      gl.uniform3fv(k.pSky.u('uLook'), c.fwd);
      gl.uniform2fv(k.pSky.u('uTan'), tan);
      gl.bindVertexArray(k.full);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
      gl.enable(gl.DEPTH_TEST);
      gl.useProgram(k.pMesh.p);
      gl.uniformMatrix4fv(k.pMesh.u('uVP'), false, m);
      gl.uniform3fv(k.pMesh.u('uEye'), c.eye);
      gl.uniform3fv(k.pMesh.u('uLook'), c.fwd);
      gl.bindVertexArray(k.mesh);
      gl.drawArrays(gl.TRIANGLES, 0, k.count);
      gl.useProgram(k.pSign.p);
      gl.uniformMatrix4fv(k.pSign.u('uVP'), false, m);
      gl.uniform3fv(k.pSign.u('uEye'), c.eye);
      gl.uniform1i(k.pSign.u('uTex'), 0);
      gl.uniform1f(k.pSign.u('uGain'), 0.92);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
      gl.activeTexture(gl.TEXTURE0);
      for (const s of [...k.signs].sort((a, b) => Math.hypot(...add(b.mid, c.eye, -1)) - Math.hypot(...add(a.mid, c.eye, -1)))) {
        gl.bindTexture(gl.TEXTURE_2D, s.tex);
        gl.bindVertexArray(dot(add(s.mid, c.eye, -1), s.fwd) > 0 ? s.front : s.back);
        gl.drawArrays(gl.TRIANGLES, 0, 6);
      }
      gl.disable(gl.BLEND);
      gl.disable(gl.DEPTH_TEST);
      gl.bindFramebuffer(gl.READ_FRAMEBUFFER, k.ms);
      gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, k.one.fbo);
      gl.blitFramebuffer(0, 0, w, h, 0, 0, w, h, gl.COLOR_BUFFER_BIT, gl.NEAREST);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.ONE, gl.ONE);
      fill(k.pAdd, k.sum, k.one.tex);
      gl.uniform1f(k.pAdd.u('uGain'), 1 / samples);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
      gl.disable(gl.BLEND);
    }
    k.mips.forEach((t, i) => {
      const src = i ? k.mips[i - 1] : k.sum;
      fill(k.pDown, t, src.tex);
      gl.uniform2f(k.pDown.u('uPx'), 1 / src.w, 1 / src.h);
      gl.uniform1f(k.pDown.u('uCut'), i ? 0 : 0.55);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    });
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE);
    for (let i = k.mips.length - 1; i > 0; i--) {
      fill(k.pUp, k.mips[i - 1], k.mips[i].tex);
      gl.uniform2f(k.pUp.u('uPx'), 1 / k.mips[i].w, 1 / k.mips[i].h);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    }
    gl.disable(gl.BLEND);
    fill(k.pFinal, null, k.sum.tex);
    gl.activeTexture(gl.TEXTURE1);
    gl.bindTexture(gl.TEXTURE_2D, k.mips[0].tex);
    gl.uniform1i(k.pFinal.u('uBloom'), 1);
    gl.uniform1f(k.pFinal.u('uRush'), rush);
    gl.uniform1f(k.pFinal.u('uDim'), dim);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.finish();
    continueRender(handle);
  });

  useLayoutEffect(
    () => () => {
      st.current?.gl.getExtension('WEBGL_lose_context')?.loseContext();
      st.current = null;
    },
    [],
  );
  return <canvas ref={ref} width={Math.round(width * ratio)} height={Math.round(height * ratio)} style={{width, height, display: 'block', ...style}} />;
};
