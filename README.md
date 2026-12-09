<div align="center">
<img src="docs/logo.png" width="128px" alt="" />
<h1>OpenFreebuds for Android</h1>
<p>Control HUAWEI and HONOR earbuds from your phone, without the official app.</p>
</div>

An Android port of [OpenFreebuds](https://github.com/melianmiko/OpenFreebuds), written in Kotlin with a
native Material 3 (Material You) interface. It talks to the earbuds over Bluetooth Classic using the same
reverse-engineered protocol as the desktop application.

## Features

- **Quick Settings tile**: tap to cycle noise cancellation, long-press to open the app. Battery of each earbud
  and the case shows in the tile subtitle. The Bluetooth connection is opened on demand and closed again
  shortly after the shade collapses, so there is no background service or notification.
- **Noise cancellation**: cancellation, awareness and off, plus levels (comfortable, normal, ultra, dynamic,
  voice boost) where the model supports them.
- **Battery** for left, right and case, with charging state.
- **Gestures**: double tap, triple tap, press and hold, noise cancellation cycle, swipe, power button.
- **Equalizer**: built-in presets, custom presets with per-band sliders, save and discard.
- **Sound quality preference**, **low latency mode**, **wear detection** (pause when removed).
- **Dual connect** (multipoint) management.
- **Voice prompt language** and **device information**.
- Profiles for every model OpenFreebuds supports, and a manual profile picker for renamed or unknown ones.

Not ported because they only make sense on a desktop: tray icons, global hotkeys and the HTTP server.

## Supported devices

Same list as OpenFreebuds, see [docs/devices](docs/devices). Models that are marked untested there are
untested here too. Pair the earbuds in the system Bluetooth settings first.

## Install

Debug builds are produced by GitHub Actions on every push: open the latest run of the *Build APK* workflow
and download the `OpenFreebuds-debug-apk` artifact. Requires Android 10 or newer.

To keep the same signature between builds (so updates install over each other), add these repository
secrets: `DEBUG_KEYSTORE_B64`, `DEBUG_STORE_PASSWORD`, `DEBUG_KEY_ALIAS`, `DEBUG_KEY_PASSWORD`.
Without them every build is signed with a throwaway debug key.

## Build

```
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Needs JDK 21 and the Android SDK. No Android Studio required.

## Credits

- [OpenFreebuds](https://github.com/melianmiko/OpenFreebuds) by [MelianMiko](https://github.com/melianmiko) and
  contributors: the protocol research, per-model device profiles, equalizer presets and the application logo.
  The Kotlin code here is a port of the Python driver in `openfreebuds/driver/huawei`, which is kept in this
  repository unchanged for reference. The original README is in
  [docs/README_upstream.md](docs/README_upstream.md).
- The first quick settings tile prototype was built with Google Antigravity.
- HUAWEI and HONOR are trademarks of their owners. This project is not affiliated with or endorsed by them.

## License

[GPL-3.0-or-later](LICENSE), the same as OpenFreebuds.
