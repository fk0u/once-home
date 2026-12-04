# Runbook: release a new version

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u)

[← Docs](../README.md)

## Summary

A `v*` git tag triggers [`desktop.yml`](../../.github/workflows/desktop.yml). It builds every installer, attaches them
to the GitHub release with SHA-256 checksums for the APKs and IPK, and uses the matching `CHANGELOG.md` section as release notes. Apps
then offer the update.

| Artifact | Platform |
|---|---|
| `ONCE-Android-TV.apk` | Android TV launcher |
| `ONCE-Live-Android-TV.apk` (= `ONCE-Android-TV-Standalone.apk`) | Live TV only, installed next to the stock launcher (`tech.kousozo.once.live`) |
| `ONCE-TV-Suite-Bundle.zip` | All APKs in one zip |
| `ONCE-Phone-and-Tablet.apk` | Android phone and tablet |
| `ONCE-macos-arm64.dmg`, `ONCE-macos-intel.dmg` | macOS |
| `ONCE-windows.msi` | Windows 10/11 |
| `ONCE-linux-amd64.deb` | Debian / Ubuntu |
| `ONCE-webOS.ipk` (+ `.sha256`) | LG webOS |
| `SHA256SUMS` | Checksums for the APKs |

[TODO: confirm where the DMG, MSI and DEB checksums are published.]

## Prerequisites

- All PRs for the release are merged and CI on `main` is green.
- The release signing key is set as a CI secret. Every APK must use the same key, or OTA updates fail.
- The release has been tested on a Mi TV Stick (Android 9, 1 GB RAM).

## Steps

1. Bump the version in `gradle.properties`:

   ```properties
   tahoe.version=4.0.2
   tahoe.versionCode=54
   ```

   `versionCode` must be higher than the last release.

2. Bump `website/package.json` `version` to match.

3. In `CHANGELOG.md`, rename `## Unreleased` to `## 4.0.2` and add a fresh empty `## Unreleased` above it.

4. Open a PR with these changes. Merge it when CI is green.

5. Tag the merge commit and push the tag:

   ```bash
   git switch main && git pull
   git tag v4.0.2
   git push origin v4.0.2
   ```

6. Watch the **Multi-platform Release** run in GitHub Actions until every job is green.

7. Check the release page: all artifacts and `SHA256SUMS` are attached, and the notes match the changelog.

8. Install the TV APK on a test TV over the previous version to confirm the OTA path:

   ```bash
   adb install -r ONCE-Android-TV.apk
   ```

9. Deploy the website so its download links and version badge update ([DEPLOY.md](DEPLOY.md)).

## Block old versions (optional)

When an old version has a serious bug:

1. Open [once.kousozo.tech/admin](https://once.kousozo.tech/admin) → **Push & config → App versions**.
2. Set `min` for the platform, or add the bad version to `blocked`, and write a short message.
3. Save. Online apps receive the change at once; others on their next check-in.
4. Confirm with `curl -s https://once.kousozo.tech/api/public/version-policy`.

Only the TV app enforces this today ([4.0.2 plan](../ROADMAP-4.0.2.md)).

## Rollback

GitHub releases can't be un-installed from devices. To stop a bad release from spreading:

1. Mark the GitHub release as a pre-release, so it is no longer `latest`. (Tags with a `-`, such as `v4.0.2-rc1`,
   are published as pre-releases automatically.)
2. Fix forward: release a new patch version with a higher `versionCode`.
3. If the bad version must not run, add it to `blocked` in the version policy (above).

## Escalation

| Situation | Action |
|---|---|
| A release job fails | Re-run the failed job once. Network errors (for example Maven `429`) usually pass on retry |
| Signing fails | Check the signing secrets. Never commit a keystore |
| Owner | [@fk0u](https://github.com/fk0u) |
