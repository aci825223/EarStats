import { Composition, Still } from 'remotion';
import { EarStatsPromo } from './EarStatsPromo';
import { EarStatsBanner16x9, EarStatsPoster3x4 } from './posters/EarStatsPosters';

export const RemotionRoot = () => (
  <>
    <Composition
      id="EarStatsPromo"
      component={EarStatsPromo}
      width={1080}
      height={1920}
      fps={60}
      durationInFrames={1320}
    />
    <Still
      id="EarStatsBanner16x9"
      component={EarStatsBanner16x9}
      width={2400}
      height={1350}
    />
    <Still
      id="EarStatsPoster3x4"
      component={EarStatsPoster3x4}
      width={1600}
      height={2133}
    />
  </>
);
