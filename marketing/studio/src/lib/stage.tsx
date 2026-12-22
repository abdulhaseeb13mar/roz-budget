import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {LOGO_PATH} from '../app/icons';
import {C, H, W} from '../theme';
import {Shader} from './gl';
import {rnd} from './anim';

const GRAIN = `#version 300 es
precision highp float;
uniform vec2 uRes; uniform float uSeed, uAmount;
out vec4 o;
uint pcg(uint v) { uint s = v * 747796405u + 2891336453u; uint w = ((s >> ((s >> 28u) + 4u)) ^ s) * 277803737u; return (w >> 22u) ^ w; }
float h(uvec2 p, uint k) { return float(pcg(p.x + pcg(p.y + pcg(k)))) / 4294967295.; }
void main() {
  uvec2 p = uvec2(gl_FragCoord.xy);
  float n = h(p, uint(uSeed)) + h(p, uint(uSeed) + 500u) - 1.;
  float a = abs(n) * uAmount;
  o = vec4(vec3(n > 0. ? a : 0.), a);
}`;

/** Fine film grain. It also hides the banding that dark gradients get when platforms recompress a video. */
export const Grain: React.FC<{amount?: number}> = ({amount = 0.05}) => {
  const f = useCurrentFrame();
  return (
    <AbsoluteFill style={{pointerEvents: 'none'}}>
      <Shader frag={GRAIN} width={W} height={H} ratio={1} uniforms={{uSeed: Math.floor(f / 2) % 97, uAmount: amount}} />
    </AbsoluteFill>
  );
};

/** The dark studio the liquid lives in. */
export const DarkStage: React.FC<{glowY?: number; glow?: number; children?: React.ReactNode}> = ({glowY = 46, glow = 1, children}) => (
  <AbsoluteFill style={{background: C.bg2}}>
    <AbsoluteFill style={{background: `radial-gradient(75% 42% at 50% ${glowY}%, rgba(120,170,40,${0.13 * glow}) 0%, rgba(60,90,30,${0.06 * glow}) 45%, rgba(8,11,9,0) 100%)`}} />
    {children}
  </AbsoluteFill>
);

/** A box's large shadow or glow, as `0 {y}px {blur}px {color}` would draw it; put it before the box, in the same parent. The
 *  browser paints big CSS box shadows in tiles whose edges show on dark backgrounds. A blurred box has none. */
export const Shade: React.FC<{color: string; blur: number; y?: number; radius: number | string; scaleX?: number}> = ({color, blur, y = 0, radius, scaleX = 1}) => (
  <div style={{position: 'absolute', inset: 0, borderRadius: radius, background: color, filter: `blur(${blur / 2}px)`, transform: `translateY(${y}px) scaleX(${scaleX})`, transformOrigin: '0 50%'}} />
);

/** Faint streaks that rush upwards while the camera falls. `speed` in px per frame. */
export const Streaks: React.FC<{travel: number; speed: number; opacity?: number}> = ({travel, speed, opacity = 1}) => {
  if (opacity <= 0.01) return null;
  return (
    <AbsoluteFill style={{opacity}}>
      {Array.from({length: 26}, (_, i) => {
        const depth = 0.35 + rnd(i + 5) * 0.9;
        const len = 40 + speed * 5 * depth;
        const span = H + len + 200;
        const y = span - ((travel * depth + rnd(i + 31) * span) % span) - len;
        return (
          <div
            key={i}
            style={{
              position: 'absolute',
              left: rnd(i + 71) * W,
              top: y,
              width: 1.5 + depth * 2.2,
              height: len,
              borderRadius: 4,
              background: `linear-gradient(to bottom, rgba(228,255,156,${0.34 * depth}), rgba(185,243,74,0))`,
            }}
          />
        );
      })}
    </AbsoluteFill>
  );
};

/** The logo's strokes in drawing order, so that they can arrive one by one. */
export const LOGO_PARTS = LOGO_PATH.match(/M[^M]+/g) as string[];

/** The app icon as a tile. Its notes slide in and its coin pops, each from 0 to 1. */
export const LogoTile: React.FC<{size: number; notes?: number; back?: number; coin?: number; bg?: string; fg?: string; parts: string[]; style?: React.CSSProperties}> = ({
  size,
  notes = 1,
  back = 1,
  coin = 1,
  bg = C.bg,
  fg = C.lime,
  parts,
  style,
}) => (
  <div style={{width: size, height: size, borderRadius: size * 0.2266, background: bg, overflow: 'hidden', ...style}}>
    <svg width={size} height={size} viewBox="0 0 1024 1024" style={{display: 'block'}}>
      <g fill={fg}>
        <g transform={`translate(${-(1 - notes) * 760} ${(1 - notes) * 760})`}>
          <path d={parts[0]} />
          <path d={parts[4]} />
        </g>
        <path d={parts[2]} transform={`translate(${-(1 - back) * 900} ${(1 - back) * 900})`} />
        <path d={`${parts[1]} ${parts[3]}`} fillRule="evenodd" transform={`translate(240.5 783.5) scale(${Math.max(0, coin)}) translate(-240.5 -783.5)`} />
      </g>
    </svg>
  </div>
);
