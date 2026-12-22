import React from 'react';
import {Composition} from 'remotion';
import {Leak} from './films/leak/Leak';
import {T as TLeak} from './films/leak/timeline';
import {List} from './films/list/List';
import {T as TList} from './films/list/timeline';
import {Plans} from './films/plans/Plans';
import {T as TPlans} from './films/plans/timeline';
import type {Cta} from './films/shared/EndCard';
import {Skip} from './films/skip/Skip';
import {T as TSkip} from './films/skip/timeline';
import {FPS, H, W} from './theme';

const size = {width: W, height: H, fps: FPS};

/** `cta` picks the end card: 'soon' until the app is public on Google Play, 'live' from then on. */
export const Root: React.FC = () => (
  <>
    <Composition id="leak" component={Leak} {...size} durationInFrames={TLeak.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="plans" component={Plans} {...size} durationInFrames={TPlans.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="skip" component={Skip} {...size} durationInFrames={TSkip.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="list" component={List} {...size} durationInFrames={TList.total} defaultProps={{cta: 'soon' as Cta}} />
  </>
);
