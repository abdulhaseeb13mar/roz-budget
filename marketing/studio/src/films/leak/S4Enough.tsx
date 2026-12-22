import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {Flood, splashBlobs} from '../../gl/Flood';
import {GelDrop} from '../../gl/GelDrop';
import {Shatter} from '../../gl/Shatter';
import {E, clamp01, lerp, shake, spr, tw} from '../../lib/anim';
import {LOGO_PARTS, LogoTile} from '../../lib/stage';
import {Rise, fit} from '../../lib/type';
import {C, F, H, W} from '../../theme';
import {Pile} from './S3Ads';
import {S, T} from './timeline';

export const HIT = {x: W / 2, y: 880};

const Pane: React.FC<{f: number}> = ({f}) => {
  const s = spr(f, T.slam - 2, 'snap');
  const dim = tw(f, T.slam - 3, T.slam + 4, 0, 1, E.outSoft);
  return (
    <AbsoluteFill style={{background: '#0a0b0f'}}>
      <AbsoluteFill style={{filter: `grayscale(${dim * 0.55}) brightness(${1 - dim * 0.6})`}}>
        <Pile frame={Math.min(f, T.slam)} />
      </AbsoluteFill>
      {f >= T.slam - 2 ? (
        <div
          style={{
            position: 'absolute',
            inset: 0,
            display: 'grid',
            placeItems: 'center',
            paddingBottom: 160,
            fontFamily: F.display,
            fontWeight: 900,
            fontSize: fit('Enough.', 960, 900, -0.055),
            letterSpacing: '-0.055em',
            color: '#fff',
            whiteSpace: 'nowrap',
            transform: `scale(${lerp(1.9, 1, s) * (1 + Math.max(0, f - T.slam) * 0.0012)})`,
            opacity: clamp01(s * 4),
          }}
        >
          <span style={{position: 'absolute', color: 'rgba(0,0,0,.75)', transform: 'translateY(20px)', filter: 'blur(40px)'}}>Enough.</span>
          <span style={{position: 'relative'}}>Enough.</span>
        </div>
      ) : null}
    </AbsoluteFill>
  );
};

/** One word, one crack, a breath of silence, one drop: and everything turns lime. */
export const S4Enough: React.FC = () => {
  const f = useCurrentFrame();
  const [sx, sy] = shake(f, T.slam, 22, 14);
  const [bx, by] = shake(f, T.break, 26, 20);

  // The pieces hang for a moment, then go.
  const since = f - T.break;
  const crack = tw(f, T.break, T.break + 3, 0, 1, E.outSoft);
  const slow = since - 4;
  const time = slow <= 0 ? 0 : (slow * 0.22 + Math.max(0, slow - 7) ** 1.35 * 0.40) / 60;

  // The drop comes in past the camera and then falls away from it.
  const enter = tw(f, T.fall - 7, T.fall, 0, 1, (t) => 1 - Math.pow(1 - t, 1.6));
  const fallP = tw(f, T.fall, T.splash, 0, 1, E.linear);
  const depth = 1 / (1 + 26 * fallP * fallP);
  const dropR = lerp(640, 520, enter) * depth;
  const t = f - T.splash;
  const splat = t < 0 ? 0 : 210 * E.out(clamp01(t / 7)) + 1500 * E.inSoft(clamp01((t - 5) / 15));
  const full = t > 24;

  const tile = spr(f, T.splash + 13, 'pop');
  const notes = tw(f, T.splash + 17, T.splash + 35, 0, 1, E.out);
  const back = tw(f, T.splash + 21, T.splash + 41, 0, 1, E.out);
  const coin = spr(f, T.splash + 30, 'wobble');
  const out = tw(f, T.freeIn - 9, T.freeIn, 0, 1, E.in);

  return (
    <AbsoluteFill style={{background: full ? C.lime : '#040504'}}>
      {f < T.break ? (
        <AbsoluteFill style={{transform: `translate(${sx}px, ${sy}px) scale(1.02)`}}>
          <Pane f={f} />
        </AbsoluteFill>
      ) : f < T.fall + 6 ? (
        <Shatter crack={crack} time={time} x={560} y={900} width={W} height={H} style={{position: 'absolute', inset: 0, transform: `translate(${bx}px, ${by}px) scale(1.02)`}}>
          <Pane f={T.break} />
        </Shatter>
      ) : null}

      {f >= T.fall - 7 && t < 1 ? (
        <GelDrop width={W} height={H} x={HIT.x} y={lerp(HIT.y - 340, HIT.y, Math.sqrt(fallP)) - (1 - enter) * 1300} r={dropR} tail={(1 - enter) * 0.4} squash={0.05} phase={f / 3} glow={0.7} style={{position: 'absolute', inset: 0}} />
      ) : null}

      {t >= 0 && !full ? (
        <Flood width={W} height={H} x={HIT.x} y={HIT.y} r={splat} ragged={tw(f, T.splash, T.splash + 22, 0.34, 0.12, E.linear)} bevel={74} blobs={splashBlobs(HIT.x, HIT.y, t + 1)} style={{position: 'absolute', inset: 0}} />
      ) : null}

      {t >= 12 ? (
        <AbsoluteFill style={{transform: `scale(${1 + out * 0.5})`, opacity: 1 - out, transformOrigin: `${W / 2}px 860px`}}>
          <div style={{position: 'absolute', left: (W - 350) / 2, top: 560, transform: `scale(${tile}) rotate(${(1 - tile) * -14}deg)`}}>
            <LogoTile size={350} parts={LOGO_PARTS} notes={notes} back={back} coin={coin} />
          </div>
          <div style={{position: 'absolute', top: 972, left: 0, right: 0}}>
            <Rise size={64} color={C.onLime} weight={600} words={[{text: 'Meet', at: S.at('meet') - 3}]} />
            <Rise
              size={fit('Roz Budget', 900, 900, -0.05)}
              color={C.onLime}
              weight={900}
              tracking={-0.05}
              gap={0.2}
              words={[
                {text: 'Roz', at: S.at('meet', 'Roz') - 3},
                {text: 'Budget', at: S.at('meet', 'Budget') - 3},
              ]}
            />
          </div>
        </AbsoluteFill>
      ) : null}
    </AbsoluteFill>
  );
};
