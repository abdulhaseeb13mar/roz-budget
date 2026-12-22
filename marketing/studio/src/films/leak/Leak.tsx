import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame} from 'remotion';
import {Grain} from '../../lib/stage';
import {C, loadFonts} from '../../theme';
import {S1Leak} from './S1Leak';
import {S2Over} from './S2Over';
import {S3Ads} from './S3Ads';
import {S4Enough} from './S4Enough';
import {S5Free} from './S5Free';
import {S6Tap} from './S6Tap';
import {S7See} from './S7See';
import {S8Yours} from './S8Yours';
import {EndCard, type Cta} from '../shared/EndCard';
import {S, T} from './timeline';

loadFonts();

/** "The Leak": the hero film. */
export const Leak: React.FC<{cta: Cta}> = ({cta}) => {
  const f = useCurrentFrame();
  return (
    <AbsoluteFill style={{background: C.bg2}}>
      {f < T.dive + 24 ? <S1Leak /> : null}
      {f >= T.dive + 24 && f < T.adsIn + 14 ? <S2Over /> : null}
      {f >= T.adsIn && f < T.slam - 3 ? <S3Ads /> : null}
      {f >= T.slam - 3 && f < T.freeIn ? <S4Enough /> : null}
      {f >= T.freeIn && f < T.tapIn + 6 ? <S5Free /> : null}
      {f >= T.tapIn - 8 && f < T.seeIn ? <S6Tap /> : null}
      {f >= T.seeIn && f < T.yoursIn ? <S7See /> : null}
      {f >= T.yoursIn && f < T.endIn + 6 ? <S8Yours /> : null}
      {f >= T.endIn + 6 ? (
        <EndCard
          cta={cta}
          enter={T.endIn + 6}
          name={S.at('end') - 2}
          lines={[
            {words: [['Stop', S.at('end', 'Stop') - 3], ['paying', S.at('end', 'paying') - 3]]},
            {words: [['to', S.at('end', 'to') - 3], ['save', S.at('end', 'save') - 3]]},
            {words: [['money.', S.at('end', 'money') - 3]]},
          ]}
          ctaAt={T.cta}
        />
      ) : null}
      <Grain />
      <Audio src={staticFile('audio/leak/mix.flac')} />
    </AbsoluteFill>
  );
};
