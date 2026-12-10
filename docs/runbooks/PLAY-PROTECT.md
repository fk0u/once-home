# Play Protect and Android developer verification

Why Android warns about ONCE, and what the maintainer does so it stops. There is no code trick that makes an app
"pass" Play Protect: Google decides from who signed the app and from its own scan. The steps below are the legitimate
way, and the only lasting one.

## Why the warning appears

- ONCE is installed outside the Play Store (sideloaded), from a developer Google does not know yet.
- It asks for powers Play Protect looks at closely: installing other apps (`REQUEST_INSTALL_PACKAGES`, for updates and
  for putting ONCE on the TV), replacing the home screen, app usage stats and closing background apps (the cleaner).
  ONCE needs these for its features; they are declared openly in the manifests.

## What changes from 30 September 2026 (Indonesia, Brazil, Singapore, Thailand)

Google's [Android developer verification](https://developer.android.com/developer-verification) starts in these four
countries first. On certified devices, apps from developers who have not registered with Google get blocked or need an
extra "advanced flow" to install. It goes worldwide in 2027. Installs over **ADB are not affected**, so ONCE's
"Install to TV from the phone" path keeps working. Installing the phone app from the browser is affected.

## Maintainer checklist

1. **Register as a developer** in the Android Developer Console (the verification flow on
   [developer.android.com/developer-verification](https://developer.android.com/developer-verification/guides)).
   The hobby / limited-distribution account is enough for an open-source project.
2. **Register the package names and the release signing key** used by the GitHub releases:
   - `tech.kousozo.once.home` (TV app), `tech.kousozo.once.live` (Live TV only), `tech.kousozo.once.mobile` (phone app).
   - The key's SHA-256: `keytool -list -v -keystore <release.jks> -alias tahoetv` (keystore from the `KEYSTORE_B64`
     secret). Never commit the keystore or its passwords.
3. **Ask Google to re-check the app** if Play Protect still flags it as harmful: the
   [Play Protect appeals form](https://support.google.com/googleplay/android-developer/contact/protectappeals), with a
   link to the release APK and to this repository.
4. **Keep the signing key the same** for every release. A new key looks like a different (unknown) developer and
   breaks updates.
5. **Keep `targetSdk` current** (TV 35, phone 34 today): Play Protect warns about apps built for old Android versions.
6. Longer term: publish the phone app on Google Play or F-Droid/IzzyOnDroid (`packaging/fdroid/`), which removes the
   sideload warning for most users.

## What users are told

`docs/id/INSTALL.md#play-protect`, the release notes and the install video: tap **More details → Install anyway**;
only if that button is missing, turn Play Protect off for the install and **turn it back on** right after.
