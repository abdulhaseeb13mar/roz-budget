import React, {useCallback, useRef} from 'react';
import {HtmlInCanvas, type HtmlInCanvasOnInit, type HtmlInCanvasOnPaint} from 'remotion';
import {newState, setUniforms, type GlState, type Uniforms} from './gl';

/**
 * Draws live React children as the texture `uTex` of a fragment shader, so real app screens can be lit,
 * bent and refracted. The canvas can be larger than its content: `width`×`height` is the content's size and
 * `outWidth`×`outHeight` the size of the picture the shader draws, `ratio` its pixels per CSS pixel.
 */
export const HtmlShader: React.FC<{
  frag: string;
  uniforms: Uniforms;
  width: number;
  height: number;
  /** Texture pixels per CSS pixel of the content. */
  density?: number;
  children: React.ReactNode;
  style?: React.CSSProperties;
}> = ({frag, uniforms, width, height, density = 1, children, style}) => {
  const state = useRef<GlState | null>(null);
  const tex = useRef<WebGLTexture | null>(null);
  const latest = useRef(uniforms);
  latest.current = uniforms;

  const onInit: HtmlInCanvasOnInit = useCallback(
    ({canvas}) => {
      const gl = canvas.getContext('webgl2', {alpha: true, premultipliedAlpha: true, antialias: false, preserveDrawingBuffer: true}) as WebGL2RenderingContext | null;
      if (!gl) throw new Error('WebGL2 is unavailable: render with --gl=angle-egl or --gl=angle');
      const s = newState(gl, frag);
      state.current = s;
      const t = gl.createTexture()!;
      tex.current = t;
      gl.bindTexture(gl.TEXTURE_2D, t);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      const aniso = gl.getExtension('EXT_texture_filter_anisotropic');
      if (aniso) gl.texParameterf(gl.TEXTURE_2D, aniso.TEXTURE_MAX_ANISOTROPY_EXT, gl.getParameter(aniso.MAX_TEXTURE_MAX_ANISOTROPY_EXT));
      return () => {
        state.current = null;
        gl.getExtension('WEBGL_lose_context')?.loseContext();
      };
    },
    [frag],
  );

  const onPaint: HtmlInCanvasOnPaint = useCallback(({canvas, elementImage}) => {
    const s = state.current;
    if (!s || !tex.current) return;
    const {gl} = s;
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, tex.current);
    gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
    // This Chrome does not expose the element image's size, so the texture takes the canvas's.
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, canvas.width, canvas.height, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
    gl.texElementSubImage2D(gl.TEXTURE_2D, 0, 0, 0, elementImage, {width: canvas.width, height: canvas.height});
    gl.generateMipmap(gl.TEXTURE_2D);
    gl.viewport(0, 0, canvas.width, canvas.height);
    gl.useProgram(s.program);
    gl.uniform1i(gl.getUniformLocation(s.program, 'uTex'), 0);
    setUniforms(s, {uRes: [canvas.width, canvas.height], ...latest.current}, 1);
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.finish();
  }, []);

  return (
    <HtmlInCanvas width={width} height={height} pixelDensity={density} onInit={onInit} onPaint={onPaint} style={style}>
      {children}
    </HtmlInCanvas>
  );
};
