import React from 'react';
import {Composition} from 'remotion';
import {InstallTutorial, INSTALL_TUTORIAL_FRAMES} from './InstallTutorial';
import {OnceChannel} from './OnceChannel';
import {Tutorial, videoFrames, FPS} from './tutorial/Tutorial';
import {OnceSplash} from './OnceSplash';
import {OnceSlate} from './OnceSlate';
import {ReadmeHero, SPLASH, SLIDE} from './ReadmeHero';

// Channel 000: a calm 60 s loop, 1280x720 at 30 fps (light enough for a 1 GB TV stick)
export const Root: React.FC = () => (
  <>
    <Composition id="OnceChannel" component={OnceChannel} durationInFrames={1800} fps={30} width={1280} height={720} />
    {/* G1: 1.75 s splash (53 frames), ends on the finished frame; the launcher zooms and fades it out */}
    <Composition id="OnceSplash" component={OnceSplash} durationInFrames={53} fps={30} width={1920} height={1080} />
    {/* G2: 8 s loop over the "channel unavailable" card */}
    <Composition id="OnceSlate" component={OnceSlate} durationInFrames={240} fps={30} width={1280} height={720} />
    {/* README banner: bumper + real screenshots, rendered to docs/readme/once-hero.gif */}
    <Composition id="ReadmeHero" component={ReadmeHero} durationInFrames={SPLASH + 4 * SLIDE} fps={30} width={1280} height={640} />
      <Composition id="InstallTutorial" component={InstallTutorial} durationInFrames={INSTALL_TUTORIAL_FRAMES} fps={30} width={1280} height={720} />
    {(['tv', 'stb', 'phone', 'desktop'] as const).map((v) => (
      <Composition key={v} id={`Tutorial-${v}`} component={Tutorial} defaultProps={{video: v}} durationInFrames={videoFrames(v)} fps={FPS} width={1920} height={1080} />
    ))}
  </>
);
