# 0001. The TV launcher uses Android Views, not Compose

- **Status:** Accepted
- **Date:** 2026-12-04 (records an earlier decision)
- **Owner:** [@fk0u](https://github.com/fk0u)

## Context

The target device is a Xiaomi Mi TV Stick: Android 9, 1 GB RAM, a slow CPU. The launcher runs all the time and must
start fast after the TV wakes. Jetpack Compose adds runtime size, start-up time and memory that matter on this
hardware. The phone and desktop apps run on stronger devices.

## Decision

`launcher/` uses Java and classic Android Views. Compose is allowed in `companion/` (phone) and `desktop/`.

## Consequences

- Lower memory use and faster cold start on 1 GB devices.
- More hand-written layout code; UI patterns can't be shared with the phone app.
- `tools/lean-budget.sh` in CI guards the launcher APK size and bans ads/analytics SDKs.
