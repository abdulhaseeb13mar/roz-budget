import React from 'react';
import {AbsoluteFill, useCurrentFrame} from 'remotion';
import {Icon} from '../../app/ui';
import {GelDrop} from '../../gl/GelDrop';
import {LiquidNumber, type Drip, type Drop} from '../../gl/LiquidNumber';
import {E, clamp01, lerp, shake, smooth, spr, tw} from '../../lib/anim';
import {DarkStage, Streaks} from '../../lib/stage';
import {Rise, Rolling, fit} from '../../lib/type';
import {C, F, H, W} from '../../theme';
import {CARD_Y, Cards} from './S2Over';
import {DRIPS, S, T} from './timeline';

const EM = 226;
const NUM_Y = 930;
const G = 15; // ems per second², how fast drops fall

/** Every total the number melts through, with the frame at which it starts to change. */
const TOTALS: [number, string][] = [
  [0, '$3,826'],
  [34, '$3,819'],
  [66, '$3,807'],
  [96, '$3,798'],
];

type Plan = {x: number; y: number; grow: number; go: number; len: number; r: number; from?: number};
/** Beads that swell and let go. The last one is the drop the camera follows; it hangs from the comma and moves with it. */
const PLANS: Plan[] = [
  {x: DRIPS[0][1], y: -0.4, grow: -40, go: DRIPS[0][0], len: 0.36, r: 0.085},
  {x: DRIPS[1][1], y: -0.4, grow: -28, go: DRIPS[1][0], len: 0.42, r: 0.095},
  {x: DRIPS[2][1], y: -0.4, grow: -6, go: DRIPS[2][0], len: 0.3, r: 0.075},
  {x: -0.98, y: -0.4, grow: 16, go: 400, len: 0.2, r: 0.07},
  {x: 0.12, y: -0.4, grow: 26, go: 300, len: 0.16, r: 0.06},
  {x: -0.44, from: -0.34, y: -0.42, grow: 38, go: T.detach, len: 0.6, r: 0.118},
];

/** A narrower total sits closer to the middle: a bead goes where its digit goes. */
const xAt = (p: Plan, f: number) => (p.from === undefined ? p.x : lerp(p.from, p.x, tw(f, TOTALS[2][0], TOTALS[2][0] + 14, 0, 1, E.inOut)));

const state = (f: number) => {
  const drips: Drip[] = [];
  const drops: Drop[] = [];
  for (const p of PLANS) {
    if (f < p.grow) continue;
    if (f < p.go) {
      const t = clamp01((f - p.grow) / (p.go - p.grow));
      drips.push({x: xAt(p, f), y: p.y, len: 0.03 + p.len * Math.pow(t, 2.4), r: lerp(0.03, p.r, Math.pow(t, 0.7)), neck: lerp(0.055, 0.012, Math.pow(t, 3))});
    } else {
      const s = (f - p.go) / 60;
      const y = p.y - 0.03 - p.len - 0.5 * G * s * s - 0.6 * s;
      if (p.go !== T.detach && y > -6) drops.push({x: p.x, y, r: p.r, stretch: 0.16 * Math.exp(-s * 5) + 0.05 * s});
      // What is left behind snaps back up into the digit.
      const back = Math.exp(-s * 9);
      if (back > 0.03) drips.push({x: p.x, y: p.y, len: p.len * 0.55 * back, r: 0.035, neck: 0.03});
    }
  }
  return {drips, drops};
};

const totals = (f: number): {from: string; to: string; mix: number} => {
  let k = 0;
  while (k + 1 < TOTALS.length && f >= TOTALS[k + 1][0]) k++;
  if (k === 0) return {from: TOTALS[0][1], to: TOTALS[0][1], mix: 0};
  return {from: TOTALS[k - 1][1], to: TOTALS[k][1], mix: tw(f, TOTALS[k][0], TOTALS[k][0] + 14, 0, 1, E.inOut)};
};

/** The hook, the coffee and the culprit: one unbroken fall, from the total to the biggest drop. */
export const S1Leak: React.FC = () => {
  const f = useCurrentFrame();
  const {drips, drops} = state(f);
  const n = totals(f);

  // Camera: a slow push in, then it lets go together with the drop.
  const since = Math.max(0, f - T.detach);
  const follow = tw(f, T.detach, T.detach + 30, 0, 1, E.inOut);
  const plan = PLANS[PLANS.length - 1];
  const dropX = W / 2 + plan.x * EM;
  const dropY = NUM_Y - (plan.y - 0.03 - plan.len) * EM;
  const push = 1 + tw(f, 0, T.detach, 0, 0.05, E.linear);
  const zoom = push * Math.pow(8.4 / 1, follow * 0.93);
  const fallen = 0.5 * G * EM * (since / 60) ** 2 * 1.0;
  const screenDropX = lerp(dropX, W / 2, follow);
  const screenDropY = lerp(dropY, 1010, follow);
  const numCx = screenDropX - (dropX - W / 2) * zoom;
  const numCy = screenDropY - (dropY - NUM_Y + fallen) * zoom;
  const numberGone = numCy < -500 * zoom;

  const coffeeOut = tw(f, T.bigIn - 4, T.bigIn + 16, 0, 1, E.inSoft);
  const coffeeR = plan.r * EM * zoom * lerp(1, 0.92, smooth(0, 1, follow));
  const travel = since * since * 0.55;
  const speed = Math.min(46, since * 1.3);

  const big = f >= T.bigIn;
  const bigIn = spr(f, T.bigIn, 'heavy');
  // Diving in: the gel turns to clear glass and the charge is already waiting inside.
  const dive = tw(f, T.dive, T.dive + 24, 0, 1, E.inOut);
  const clear = tw(f, T.dive - 2, T.dive + 9, 0, 1, E.outSoft);
  const bigR = lerp(430, 3400, dive) * (1 + 0.018 * Math.sin((f - T.bigIn) / 7));
  const bigY = lerp(-900, 985, bigIn);
  const words = [S.at('app'), S.at('app', 'budgeting'), S.at('app', 'app')];
  const nine = S.at('over');
  const month = S.at('over', 'a');
  const [sx, sy] = shake(f, S.at('app', 'app'), 9, 16);
  const pulse = 1 + 0.05 * Math.exp(-Math.max(0, f - nine) / 7) * (f >= nine ? 1 : 0) + 0.04 * Math.exp(-Math.max(0, f - S.at('over', 'ninety-nine')) / 7) * (f >= S.at('over', 'ninety-nine') ? 1 : 0);
  const priceIn = spr(f, nine - 3, 'pop');

  return (
    <DarkStage glowY={48} glow={1 - follow * 0.4}>
      <Streaks travel={travel} speed={speed} opacity={follow * (1 - dive)} />
      <AbsoluteFill style={{transform: `translate(${sx}px, ${sy}px)`}}>
        {!numberGone ? (
          <LiquidNumber
            {...n}
            em={EM * zoom}
            cx={numCx}
            cy={numCy}
            width={W}
            height={H}
            drips={drips}
            drops={drops}
            melt={0.035 + tw(f, 0, T.detach, 0, 0.075, E.linear)}
            yaw={-0.16 + f * 0.0021}
            pitch={0.06}
            time={f / 60}
            glow={1 - follow}
            style={{position: 'absolute', inset: 0}}
          />
        ) : null}

        {f >= T.detach && coffeeOut < 1 ? (
          <GelDrop
            width={W}
            height={H}
            x={screenDropX}
            y={screenDropY + coffeeOut * 1500}
            r={coffeeR}
            tail={0.95 * Math.exp(-since / 16) + 0.55 + coffeeOut * 1.2}
            squash={0.05 * Math.exp(-since / 40)}
            phase={since / 4.2}
            style={{position: 'absolute', inset: 0}}
          >
            <div style={{position: 'absolute', left: screenDropX - 105, top: screenDropY + coffeeOut * 1500 - 108, transform: `scale(${(coffeeR / 205) * spr(f, T.detach + 8, 'soft')}) rotate(${Math.sin(since / 11) * 7}deg)`}}>
              <Icon name="coffee" size={210} color={C.onLime} />
            </div>
          </GelDrop>
        ) : null}

        {big ? (
          <GelDrop
            width={W}
            height={H}
            x={W / 2}
            y={bigY + dive * 60}
            r={bigR * pulse}
            tail={lerp(0.9, 0.22, clamp01(bigIn)) * (1 - dive)}
            squash={0.07 * Math.exp(-Math.max(0, f - T.bigIn) / 26)}
            clear={clear}
            bend={1 - dive}
            dark={tw(f, T.dive + 4, T.dive + 23, 0, 1, E.inOut)}
            phase={(f - T.bigIn) / 5}
            style={{position: 'absolute', inset: 0}}
          >
            {clear > 0 ? (
              <div style={{position: 'absolute', inset: 0, opacity: clear, transformOrigin: `${W / 2}px ${bigY}px`, transform: `translateY(${lerp(0, CARD_Y - bigY, dive) - (CARD_Y - bigY)}px) scale(${lerp(0.5, 1, dive)})`}}>
                <Cards />
              </div>
            ) : null}
            <div style={{position: 'absolute', left: 0, top: bigY - 205, opacity: 1 - clear, width: W, height: 500, transform: `scale(${(bigR / 430) * pulse})`, fontFamily: F.display, color: C.onLime, textAlign: 'center'}}>
              <div style={{opacity: 1 - tw(f, nine - 8, nine - 1, 0, 1, E.linear), transform: `translateY(${-tw(f, nine - 8, nine, 0, 60, E.in)}px)`}}>
                {["It's your", 'budgeting', 'app.'].map((w, i) => {
                  const s = spr(f, words[i] - 2, 'pop');
                  return (
                    <div key={w} style={{fontWeight: 800, fontSize: [64, fit('budgeting', 468, 800, -0.05), 142][i], lineHeight: [1.2, 1.12, 1.0][i], letterSpacing: '-0.05em', transform: `scale(${s})`, opacity: clamp01(s * 2)}}>
                      {w}
                    </div>
                  );
                })}
              </div>
              {f >= nine - 3 ? (
                <div style={{position: 'absolute', inset: 0, display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'flex-start', paddingTop: 122, transform: `scale(${priceIn})`}}>
                  <div style={{fontWeight: 900, fontSize: fit('$9.99', 476, 900, -0.05), letterSpacing: '-0.05em', lineHeight: 1}}>
                    <Rolling value={tw(f, nine - 3, nine + 26, 0, 9.99, E.out)} />
                  </div>
                  <div style={{fontWeight: 700, fontSize: 56, letterSpacing: '-0.03em', marginTop: 22, transform: `translateY(${(1 - spr(f, month, 'snap')) * 30}px)`, opacity: clamp01(spr(f, month, 'snap'))}}>a month</div>
                </div>
              ) : null}
            </div>
          </GelDrop>
        ) : null}
      </AbsoluteFill>

      <div style={{position: 'absolute', top: 330, left: 0, right: 0}}>
        <Rise size={78} out={T.detach - 1} words={[{text: 'Your', at: S.at('leaking') - 3}, {text: 'money', at: S.at('leaking', 'money') - 3}, {text: 'is', at: S.at('leaking', 'is') - 3}]} />
        <Rise size={fit('leaking.', 860, 800, -0.045)} weight={800} color={C.lime} tracking={-0.045} lineHeight={1.1} out={T.detach + 2} words={[{text: 'leaking.', at: S.at('leaking', 'leaking') - 4}]} dur={20} />
      </div>

      <div style={{position: 'absolute', top: 330, left: 0, right: 0}}>
        {/* "And" waits for the number to fly past. */}
        <Rise size={78} out={T.bigIn - 6} words={['And', 'no,', "it's", 'not'].map((w) => ({text: w, at: S.at('coffee', w) - (w === 'And' ? 0 : 3), color: w === 'not' ? C.lime : undefined}))} />
        <Rise size={124} weight={800} out={T.bigIn - 4} words={['the', 'coffee.'].map((w) => ({text: w, at: S.at('coffee', w) - 3}))} />
      </div>
    </DarkStage>
  );
};
