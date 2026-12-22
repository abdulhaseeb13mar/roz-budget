import React, {useLayoutEffect, useRef} from 'react';

/** A float texture made on the CPU, such as a distance field. `key` identifies its content. */
export type FloatTex = {key: string; data: Float32Array; width: number; height: number; channels?: 1 | 4};
export type UniformValue = number | number[] | FloatTex;
export type Uniforms = Record<string, UniformValue>;

const VS = `#version 300 es
in vec2 aPos; void main(){ gl_Position = vec4(aPos, 0., 1.); }`;

type State = {
  gl: WebGL2RenderingContext;
  program: WebGLProgram;
  loc: Map<string, WebGLUniformLocation | null>;
  tex: Map<string, {t: WebGLTexture; key: string}>;
};

const compile = (gl: WebGL2RenderingContext, type: number, src: string) => {
  const s = gl.createShader(type)!;
  gl.shaderSource(s, src);
  gl.compileShader(s);
  if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) {
    throw new Error(`Shader: ${gl.getShaderInfoLog(s)}`);
  }
  return s;
};

export const makeProgram = (gl: WebGL2RenderingContext, frag: string) => {
  const p = gl.createProgram()!;
  gl.attachShader(p, compile(gl, gl.VERTEX_SHADER, VS));
  gl.attachShader(p, compile(gl, gl.FRAGMENT_SHADER, frag));
  gl.bindAttribLocation(p, 0, 'aPos');
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(`Link: ${gl.getProgramInfoLog(p)}`);
  const b = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, b);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
  gl.enableVertexAttribArray(0);
  gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
  return p;
};

const isTex = (v: UniformValue): v is FloatTex => typeof v === 'object' && !Array.isArray(v);

/** Sets numbers, vectors, vec4 arrays (names ending in "[]") and float textures by name. */
export const setUniforms = (s: State, uniforms: Uniforms, firstUnit = 0) => {
  const {gl, program} = s;
  let unit = firstUnit;
  for (const [name, v] of Object.entries(uniforms)) {
    const glName = name.replace('[]', '');
    if (!s.loc.has(glName)) s.loc.set(glName, gl.getUniformLocation(program, glName));
    const l = s.loc.get(glName) ?? null;
    if (isTex(v)) {
      let entry = s.tex.get(name);
      gl.activeTexture(gl.TEXTURE0 + unit);
      if (!entry) {
        entry = {t: gl.createTexture()!, key: ''};
        s.tex.set(name, entry);
        gl.bindTexture(gl.TEXTURE_2D, entry.t);
        for (const [k, val] of [
          [gl.TEXTURE_MIN_FILTER, gl.LINEAR],
          [gl.TEXTURE_MAG_FILTER, gl.LINEAR],
          [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE],
          [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE],
        ]) {
          gl.texParameteri(gl.TEXTURE_2D, k, val);
        }
      }
      gl.bindTexture(gl.TEXTURE_2D, entry.t);
      if (entry.key !== v.key) {
        gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false);
        const [internal, format] = v.channels === 4 ? [gl.RGBA32F, gl.RGBA] : [gl.R32F, gl.RED];
        gl.texImage2D(gl.TEXTURE_2D, 0, internal, v.width, v.height, 0, format, gl.FLOAT, v.data);
        entry.key = v.key;
      }
      gl.uniform1i(l, unit++);
    } else if (typeof v === 'number') gl.uniform1f(l, v);
    else if (name.endsWith('[]')) gl.uniform4fv(l, v);
    else if (v.length === 2) gl.uniform2fv(l, v);
    else if (v.length === 3) gl.uniform3fv(l, v);
    else if (v.length === 4) gl.uniform4fv(l, v);
  }
};

export const newState = (gl: WebGL2RenderingContext, frag: string): State => {
  if (!gl.getExtension('OES_texture_float_linear')) throw new Error('Float textures cannot be filtered here');
  return {gl, program: makeProgram(gl, frag), loc: new Map(), tex: new Map()};
};
export type GlState = State;

/**
 * A full-canvas fragment shader. It gets `uRes` (device pixels) plus the given uniforms, and draws
 * synchronously so a frame is always complete when Remotion captures it.
 */
export const Shader: React.FC<{
  frag: string;
  uniforms: Uniforms;
  width: number;
  height: number;
  /** Canvas pixels per CSS pixel: 2 renders at double size and lets the browser average it down. */
  ratio?: number;
  style?: React.CSSProperties;
}> = ({frag, uniforms, width, height, ratio = 2, style}) => {
  const ref = useRef<HTMLCanvasElement>(null);
  const state = useRef<State | null>(null);

  useLayoutEffect(() => {
    const canvas = ref.current!;
    if (!state.current) {
      const gl = canvas.getContext('webgl2', {alpha: true, premultipliedAlpha: true, antialias: false, preserveDrawingBuffer: true});
      if (!gl) throw new Error('WebGL2 is unavailable: render with --gl=angle-egl or --gl=angle');
      state.current = newState(gl, frag);
    }
    const s = state.current;
    const {gl} = s;
    gl.viewport(0, 0, canvas.width, canvas.height);
    gl.useProgram(s.program);
    setUniforms(s, {uRes: [canvas.width, canvas.height], ...uniforms});
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.finish();
  });

  useLayoutEffect(
    () => () => {
      state.current?.gl.getExtension('WEBGL_lose_context')?.loseContext();
      state.current = null;
    },
    [],
  );

  return <canvas ref={ref} width={Math.round(width * ratio)} height={Math.round(height * ratio)} style={{width, height, display: 'block', ...style}} />;
};
