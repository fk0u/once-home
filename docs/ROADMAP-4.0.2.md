# ONCE 4.0.2 plan

Target: a stable fix release focused on the TV guide and on India. Keep everything light for 1 GB devices.

## 1. TV guide (#197, black screen on H96 / 3.8.12)
- [x] `Live.fetch` catches `Throwable`, so an `OutOfMemoryError` while parsing a large XMLTV guide shows
      "guide failed" instead of killing the screen.
- [x] Parse the EPG in small records (split at closing tags), so minified one-line guides don't build a huge string.
- [ ] Skip whole guides over a size limit on 1 GB devices.
- [x] A **Try again** button on the guide screen when the channel list fails to load.
- [x] When only the guide fails, the channel list stays on screen (no error, no retry).
- [ ] Reproduce on an H96-class box (Android 9/10, 1–2 GB) and on the Mi TV Stick before release.

## 2. India features
- [x] Channel languages for Telugu, Marathi, Malayalam, Kannada, Gujarati and Punjabi (Hindi, Bengali, Tamil already there).
- [ ] Indian EPG sources in `Region.guides("IN")`.
- [ ] Hindi UI review by a native speaker; Hindu festival calendar check in worship reminders.
- [ ] India trending row (public sources only).

## 3. Version policy everywhere
- [ ] Wire `VersionPolicy` into the phone, desktop and webOS apps (TV is done in 4.0.1+).
- [ ] Admin dashboard: per-platform minimum version and message, with a preview.

## 4. Channels and content
- [ ] More countries (12 test countries), health-checked by the channel bot.
- [ ] Anime and movie platforms row (free, legal sources only).

## 5. Setup
- [ ] Phone-only setup: scan a QR on the TV, finish setup on the phone, bulk-install apps via `/tv2`.

## 6. Ops
- [ ] Website auto-deploy: a restricted deploy user + key on the VPS and the `DEPLOY_*` repo secrets (owner decision).
- [ ] Back up the site and API before each manual deploy.

Out of scope for 4.0.2: ONCE+ Hospitality (separate project, later), ONCE Cast (own repo, fk0u/once-cast).
