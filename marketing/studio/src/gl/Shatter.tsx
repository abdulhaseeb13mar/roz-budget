import React, {useCallback, useMemo, useRef} from 'react';
import {HtmlInCanvas, type HtmlInCanvasOnInit, type HtmlInCanvasOnPaint} from 'remotion';
import {rnd} from '../lib/anim';

type Shards = {data: Float32Array; count: number};

/** Splits the frame the way struck glass breaks: spokes from the hit, crossed by jagged rings. */
const fracture = (w: number, h: number, cx: number, cy: number): Shards => {
  const rings = [0, 70, 165, 300, 480, 720, 1040, 1460];
  const spokes = 22;
  const pt = (ri: number, si: number): [number, number] => {
    const s = ((si % spokes) + spokes) % spokes;
    if (ri === 0) return [cx, cy];
    const seed = ri * 97 + s * 13;
    const a = ((s + (rnd(seed) - 0.5) * 0.62) / spokes) * Math.PI * 2 + (rnd(s + 400) - 0.5) * 0.1;
    const r = rings[ri] * (1 + (rnd(seed + 7) - 0.5) * 0.36);
    return [cx + Math.cos(a) * r, cy + Math.sin(a) * r];
  };
  const out: number[] = [];
  let id = 0;
  const shard = (poly: [number, number][]) => {
    const mx = poly.reduce((a, p) => a + p[0], 0) / poly.length;
    const my = poly.reduce((a, p) => a + p[1], 0) / poly.length;
    if (mx < -260 || mx > w + 260 || my < -260 || my > h + 260) return;
    id++;
    const r = [rnd(id), rnd(id + 500), rnd(id + 900)];
    for (let i = 0; i < poly.length; i++) {
      const a = poly[i];
      const b = poly[(i + 1) % poly.length];
      out.push(mx, my, mx, my, ...r, 0, a[0], a[1], mx, my, ...r, 1, b[0], b[1], mx, my, ...r, 1);
    }
  };
  for (let ri = 0; ri < rings.length - 1; ri++) {
    for (let s = 0; s < spokes; s++) {
      if (ri === 0) {
        if (s % 2 === 0) shard([pt(0, 0), pt(1, s), pt(1, s + 1), pt(1, s + 2)]);
      } else if (rnd(ri * 31 + s) < 0.45) {
        // Some cells crack once more, corner to corner.
        shard([pt(ri, s), pt(ri + 1, s), pt(ri + 1, s + 1)]);
        shard([pt(ri, s), pt(ri + 1, s + 1), pt(ri, s + 1)]);
      } else shard([pt(ri, s), pt(ri + 1, s), pt(ri + 1, s + 1), pt(ri, s + 1)]);
    }
  }
  return {data: new Float32Array(out), count: out.length / 8};
};

const VS = `#version 300 es
in vec2 aPos, aMid; in vec3 aRnd; in float aEdge;
uniform vec2 uFrame, uHit; uniform float uCrack, uTime;
out vec2 vUv; out float vEdge, vLight, vFacing; out vec3 vN;
mat3 turn(vec3 a, float t) {
  a = normalize(a); float c = cos(t), s = sin(t), k = 1. - c;
  return mat3(c + a.x*a.x*k, a.x*a.y*k + a.z*s, a.x*a.z*k - a.y*s, a.y*a.x*k - a.z*s, c + a.y*a.y*k, a.y*a.z*k + a.x*s, a.z*a.x*k + a.y*s, a.z*a.y*k - a.x*s, c + a.z*a.z*k);
}
void main() {
  vec2 dir = aMid - uHit; float dist = length(dir); dir /= max(dist, 1.);
  float near = exp(-dist / 420.);
  // Each shard lets go a little after the crack reaches it.
  float t = max(0., uTime - dist / 5200. - aRnd.x * .05);
  float spin = (1.2 + 5. * aRnd.y) * t * (aRnd.z > .5 ? 1. : -1.) + uCrack * (aRnd.y - .5) * .16;
  mat3 m = turn(vec3(aRnd.x - .5, aRnd.y - .5, (aRnd.z - .5) * .5) + .001, spin);
  vec3 p = m * vec3(aPos - aMid, 0.);
  vec3 v = vec3(dir * (260. + 900. * near) * (.5 + aRnd.x), 300. + 1500. * near * (.4 + aRnd.y));
  p += vec3(aMid, 0.) + v * t * 1.05 + vec3(0., 1500. * t * t, 0.) + vec3(dir * uCrack * 5., uCrack * (aRnd.z - .2) * 34.);
  vec2 c = uFrame * .5; float D = 1500.;
  float w = max(.05, (D - p.z) / D);
  vec2 s = (p.xy - c) / c;
  gl_Position = vec4(s.x, -s.y, clamp(-p.z / 6000., -.99, .99) * w, w);
  vUv = vec2(aPos.x / uFrame.x, 1. - aPos.y / uFrame.y);
  vEdge = aEdge; vN = m * vec3(0., 0., 1.);
}`;
const FS = `#version 300 es
precision highp float;
uniform sampler2D uTex; uniform float uCrack, uTime;
in vec2 vUv; in float vEdge; in vec3 vN; out vec4 o;
void main() {
  if (vUv.x < 0. || vUv.x > 1. || vUv.y < 0. || vUv.y > 1.) discard;
  vec3 n = normalize(vN); if (n.z < 0.) n = -n;
  vec3 c = texture(uTex, vUv).rgb;
  float w = fwidth(vEdge);
  float edge = smoothstep(1. - 2.2 * w - .012, 1. - .6 * w, vEdge);
  float glint = pow(max(0., dot(reflect(vec3(0., 0., -1.), n), normalize(vec3(-.35, .62, .7)))), 22.);
  c = c * (.72 + .28 * n.z) + vec3(.92, 1., .95) * (edge * uCrack * .62 + glint * .55 * min(1., uTime * 6.));
  o = vec4(c, 1.);
}`;

/**
 * Its children as a pane of glass. `crack` 0…1 opens the fractures; `time` in seconds after that throws the pieces
 * at the viewer and lets them fall.
 */
export const Shatter: React.FC<{crack: number; time: number; x: number; y: number; width: number; height: number; children: React.ReactNode; style?: React.CSSProperties}> = ({crack, time, x, y, width, height, children, style}) => {
  const shards = useMemo(() => fracture(width, height, x, y), [width, height, x, y]);
  const st = useRef<{gl: WebGL2RenderingContext; p: WebGLProgram; tex: WebGLTexture} | null>(null);
  const live = useRef({crack, time});
  live.current = {crack, time};

  const onInit: HtmlInCanvasOnInit = useCallback(
    ({canvas}) => {
      const gl = canvas.getContext('webgl2', {alpha: true, premultipliedAlpha: true, antialias: true, depth: true, preserveDrawingBuffer: true}) as WebGL2RenderingContext | null;
      if (!gl) throw new Error('WebGL2 is unavailable');
      const p = gl.createProgram()!;
      for (const [type, src] of [[gl.VERTEX_SHADER, VS], [gl.FRAGMENT_SHADER, FS]] as const) {
        const s = gl.createShader(type)!;
        gl.shaderSource(s, src);
        gl.compileShader(s);
        if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(`Shatter: ${gl.getShaderInfoLog(s)}`);
        gl.attachShader(p, s);
      }
      gl.linkProgram(p);
      if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(`Shatter: ${gl.getProgramInfoLog(p)}`);
      gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
      gl.bufferData(gl.ARRAY_BUFFER, shards.data, gl.STATIC_DRAW);
      let off = 0;
      for (const [name, size] of [['aPos', 2], ['aMid', 2], ['aRnd', 3], ['aEdge', 1]] as const) {
        const l = gl.getAttribLocation(p, name);
        if (l >= 0) {
          gl.enableVertexAttribArray(l);
          gl.vertexAttribPointer(l, size, gl.FLOAT, false, 32, off);
        }
        off += size * 4;
      }
      const tex = gl.createTexture()!;
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      st.current = {gl, p, tex};
      return () => {
        st.current = null;
        gl.getExtension('WEBGL_lose_context')?.loseContext();
      };
    },
    [shards],
  );

  const onPaint: HtmlInCanvasOnPaint = useCallback(
    ({canvas, elementImage}) => {
      if (!st.current) return;
      const {gl, p, tex} = st.current;
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, canvas.width, canvas.height, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
      gl.texElementSubImage2D(gl.TEXTURE_2D, 0, 0, 0, elementImage, {width: canvas.width, height: canvas.height});
      gl.generateMipmap(gl.TEXTURE_2D);
      gl.viewport(0, 0, canvas.width, canvas.height);
      gl.enable(gl.DEPTH_TEST);
      gl.clearColor(0, 0, 0, 0);
      gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.useProgram(p);
      gl.uniform2f(gl.getUniformLocation(p, 'uFrame'), width, height);
      gl.uniform2f(gl.getUniformLocation(p, 'uHit'), x, y);
      gl.uniform1f(gl.getUniformLocation(p, 'uCrack'), live.current.crack);
      gl.uniform1f(gl.getUniformLocation(p, 'uTime'), live.current.time);
      gl.drawArrays(gl.TRIANGLES, 0, shards.count);
      gl.finish();
    },
    [shards, width, height, x, y],
  );

  return (
    <HtmlInCanvas width={width} height={height} pixelDensity={2} onInit={onInit} onPaint={onPaint} style={style}>
      {children}
    </HtmlInCanvas>
  );
};
