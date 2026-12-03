import React from 'react';
import {Composition} from 'remotion';
import {OnceChannel} from './OnceChannel';

// Channel 000: a calm 60 s loop, 1280x720 at 30 fps (light enough for a 1 GB TV stick)
export const Root: React.FC = () => (
  <Composition id="OnceChannel" component={OnceChannel} durationInFrames={1800} fps={30} width={1280} height={720} />
);
