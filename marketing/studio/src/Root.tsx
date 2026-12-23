import React from 'react';
import {Composition} from 'remotion';
import {Drop} from './films/drop/Drop';
import {T as TDrop} from './films/drop/timeline';
import {Lineup} from './films/lineup/Lineup';
import {T as TLineup} from './films/lineup/timeline';
import {Leak} from './films/leak/Leak';
import {T as TLeak} from './films/leak/timeline';
import {List} from './films/list/List';
import {T as TList} from './films/list/timeline';
import {Payday} from './films/payday/Payday';
import {T as TPayday} from './films/payday/timeline';
import {Plans} from './films/plans/Plans';
import {T as TPlans} from './films/plans/timeline';
import type {Cta} from './films/shared/EndCard';
import {Skip} from './films/skip/Skip';
import {T as TSkip} from './films/skip/timeline';
import {Talk} from './films/talk/Talk';
import {T as TTalk} from './films/talk/timeline';
import {FPS, H, W} from './theme';

const size = {width: W, height: H, fps: FPS};

/** `cta` picks the end card: 'soon' until the app is public on Google Play, 'live' from then on. */
export const Root: React.FC = () => (
  <>
    <Composition id="leak" component={Leak} {...size} durationInFrames={TLeak.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="plans" component={Plans} {...size} durationInFrames={TPlans.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="skip" component={Skip} {...size} durationInFrames={TSkip.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="list" component={List} {...size} durationInFrames={TList.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="talk" component={Talk} {...size} durationInFrames={TTalk.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="payday" component={Payday} {...size} durationInFrames={TPayday.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="drop" component={Drop} {...size} durationInFrames={TDrop.total} defaultProps={{cta: 'soon' as Cta}} />
    <Composition id="lineup" component={Lineup} {...size} durationInFrames={TLineup.total} defaultProps={{cta: 'soon' as Cta}} />
  </>
);
