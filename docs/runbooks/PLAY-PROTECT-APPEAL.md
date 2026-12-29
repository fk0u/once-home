# Play Protect appeal: additional information (English)

Paste the block below into the "Additional information" field. Fill in the **[brackets]** first.

---

ONCE is a free, open-source home screen (launcher) and live-TV app for Android TV set-top boxes, with a companion phone app that acts as a remote. It is developed by kousozo (Indonesia). The full source code is public under an open-source licence: https://github.com/fk0u/once-home (mirrored on GitLab). Every release APK is built by GitHub Actions from that public source, and the build logs are public.

Packages and signing certificate:
- tech.kousozo.once.home: Android TV home screen
- tech.kousozo.once.live: Live TV player for Android TV
- tech.kousozo.once.mobile: phone and tablet companion/remote
- All three are signed with the same release key since the first public release. SHA-256: 30:D6:EE:FB:1A:DD:45:04:E4:85:4F:6F:39:98:85:6C:95:85:1D:63:5D:B6:C2:C2:E3:A2:64:B5:51:BD:36:FC

The apps are distributed outside Google Play: GitHub Releases, F-Droid/IzzyOnDroid, Aptoide, APKPure and the project website. Because many users installed them from those channels before Android developer verification existed, I cannot register these package names as new ones. I am the original developer and I hold the signing key above, so I can prove ownership by signing any file or APK you request with it.

Why the app requests sensitive permissions (each is used only for the stated feature):
- REQUEST_INSTALL_PACKAGES / REQUEST_DELETE_PACKAGES: the launcher updates itself and its own companion apps from our GitHub releases, and lets the user uninstall apps from the home screen. The installer only accepts APKs signed with the same certificate as above. The user always confirms on screen.
- Accessibility service: (1) catches the TV remote's Apps button so it opens our app list, and (2) lets the user's own paired phone act as a remote and a touchpad inside other apps: D-pad, OK, Back, typing, and a cursor that taps and scrolls. For a press it looks up the focused control, and for the cursor the list, button, text field or keyboard key under it, on the TV only. Only while the phone's touchpad is in use does it also ask Android for click, focus and window-change events, to know whether a tap already opened something and when a text field is waiting for text. The phone is told that a field is waiting, never what is in it. It is off until the user turns it on in system settings, after a screen in our app that explains it, and it does not log, store or send screen content or keystrokes anywhere.
- PACKAGE_USAGE_STATS / KILL_BACKGROUND_PROCESSES: optional "free up memory" feature for low-RAM TV boxes (512 MB–1 GB). It closes background apps the viewer has left. It never touches the app on screen, audio playback or foreground services, and it can be turned off.
- ACCESS_FINE_LOCATION, Wi-Fi and Bluetooth: Android requires location permission to scan for Wi-Fi networks and Bluetooth remotes and speakers in the app's TV settings screens. Location is also optionally used for local weather and prayer times. It is never collected by us.
- RECORD_AUDIO: on the TV, voice search, only while the user holds the mic button. In the phone app, screen mirroring to the user's own TV: it takes the sound of apps, never the microphone, and only after Android's own permission and screen-sharing questions.
- CAMERA (phone app only): scanning the pairing QR code shown on the TV.

Data and safety:
- No ads and no third-party analytics or tracking SDKs. No personal data is sold or shared.
- The only data sent to our own server (once.kousozo.tech) is an anonymous device ID, device model, Android and app version, country and language. It is used for update notices and announcements. If the app crashes, the error and a redacted recent log (no stream addresses, tokens or personal data) are sent so we can fix it; users can turn this off in Settings. Both are disclosed in our store listings.
- The apps do not contain or download any executable code outside the signed APK.
- They do not hide their icon, do not run without user interaction at install time, and do not request device admin.

The apps have [number] active installs, mostly on older Android TV set-top boxes in Indonesia. Play Protect is currently warning users or blocking installation, which leaves them on old versions without security fixes. Please review the apps and their source code and mark them as safe. I am happy to provide any further information, test builds or proof of key ownership.

Contact: [your developer email]

---

## Short version (if the field has a character limit)

ONCE is a free, open-source Android TV launcher and live-TV app (source: https://github.com/fk0u/once-home, APKs built publicly by GitHub Actions). Packages tech.kousozo.once.home, .live and .mobile are all signed with one key, SHA-256 30:D6:EE:FB:1A:DD:45:04:E4:85:4F:6F:39:98:85:6C:95:85:1D:63:5D:B6:C2:C2:E3:A2:64:B5:51:BD:36:FC. I am the original developer and can prove key ownership. I cannot register the package names because users already installed them from GitHub/F-Droid before developer verification existed. Sensitive permissions are used only as follows:
- install/delete packages: self-update from our releases (same certificate only), with user confirmation
- accessibility: remote Apps button, and the user's paired phone as remote and touchpad in other apps; opt-in, no data collected
- usage stats/kill background: optional memory saver for 512 MB TV boxes
- location: Wi-Fi/Bluetooth scanning required by Android
- mic: voice search on the TV; in the phone app only the sound of apps during screen mirroring, never the microphone
- camera: pairing QR, phone app only

No ads, no third-party trackers (only an anonymous device ID and version info go to our own server for update notices), no downloaded code. Please review and mark the apps as safe.
