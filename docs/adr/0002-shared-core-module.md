# 0002. Shared logic lives in a pure-JVM `:core` module

- **Status:** Accepted
- **Date:** 2026-12-04 (records an earlier decision)
- **Owner:** [@fk0u](https://github.com/fk0u)

## Context

Three apps (TV, phone, desktop) play the same channels. Playback fixes, such as detecting recorded broadcasts or
ranking servers, must reach every app at once. Desktop runs on the JVM without Android.

## Decision

Logic used by more than one app goes into `core/`, a Kotlin module with no Android APIs. It covers playlists, the
program guide, stream checks and ranking, DRM helpers, i18n, faith calendars, version policy and the control-plane
client, plus shared TV setup over ADB (`TvAdb`). Most of it has unit tests (`./gradlew :core:test`); `TvAdb` is
not covered yet.

## Consequences

- One fix applies to all apps; tests run fast on the JVM without an emulator.
- Android-only runtime concerns (UI, ExoPlayer) stay in each app, so some glue code repeats. TV setup over ADB is
  shared because the phone and desktop both run it.
- `:core` must avoid Java APIs newer than Android 8 (`minSdk 26`) because the Android apps use it too; the TV app (`minSdk 23`) gets `java.time` and friends through core library desugaring.
