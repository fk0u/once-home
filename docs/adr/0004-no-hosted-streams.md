# 0004. ONCE hosts no streams

- **Status:** Accepted
- **Date:** 2026-12-04 (records an earlier decision)
- **Owner:** [@fk0u](https://github.com/fk0u)

## Context

Live TV needs channels. Hosting or re-broadcasting video would bring copyright risk, cost and legal duties that a
small open-source project can't carry.

## Decision

ONCE plays only free broadcasts from public playlists (iptv-org and others) or URLs the user adds. It never hosts
video, never bypasses DRM, and removes reported sources within 7 days. The full policy is in
[SOURCES.md](../SOURCES.md).

## Consequences

- No hosting cost and low legal exposure.
- Channel quality depends on upstream sources; the channel sentinel workflow monitors them.
- DRM channels play only with valid keys from their source. The browser player plays open HLS only.
