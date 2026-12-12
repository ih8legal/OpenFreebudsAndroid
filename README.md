<div align="center">
<img src="docs/logo.png" width="128px" alt="" />
<h1>OpenFreebuds for Android</h1>
<p>Control HUAWEI and HONOR earbuds from your phone, without the official app.</p>
</div>

An Android port of [OpenFreebuds](https://github.com/melianmiko/OpenFreebuds), written in Kotlin with a
native Material 3 (Material You) interface. It talks to the earbuds over Bluetooth Classic using the same
reverse-engineered protocol as the desktop application.

## Features

Everything lives on one scrolling page; controls stay visible but greyed out while the earbuds are not
connected or do not support them.

- **Earbuds card**: pick the paired device and its model profile from dropdowns. It folds up to a
  "connected" check mark once connected.
- **Battery** for left, right and case, with charging state.
- **Noise cancellation**: cancellation, awareness and off, plus levels (comfortable, normal, ultra, dynamic,
  voice boost) where the model supports them.
- **Quick Settings tile**: tap to cycle noise cancellation, long-press to open the app. Battery of each earbud
  and the case shows in the tile subtitle. Tile options (which modes to cycle, cancellation level) are on the
  main page. The tile is greyed out as "Not connected" when the earbuds are not connected to the phone.
- **Earbud settings**: pause when removed, low latency mode, sound quality preference, in-ear status per earbud,
  gestures (double tap, triple tap, press and hold, swipe, power button), equalizer (built-in and custom presets
  with per-band sliders), dual connect (multipoint) and voice prompt language.
- **Device information**, including a diagnostics list of messages the app does not understand yet.
- Profiles for every model OpenFreebuds supports, and a manual profile picker for renamed or unknown ones.

Not ported because they only make sense on a desktop: tray icons, global hotkeys and the HTTP server.

### How it connects

The app does not poll. It asks Android whether the selected earbuds are connected to the phone and listens for
connect and disconnect events. Only when they are connected does it open the control channel (Bluetooth
Classic RFCOMM, the standard serial UUID with channel fallbacks), and it gives up after about 20 seconds. The
connection is opened on demand and closed shortly after the shade or the app is closed, so there is no
background service or notification.

## Supported devices

Same list as OpenFreebuds, see [docs/devices](docs/devices). Models that are marked untested there are
untested here too. Pair the earbuds in the system Bluetooth settings first.

## Install

Debug builds are produced by GitHub Actions on every push: open the latest run of the *Build APK* workflow
and download the `OpenFreebuds-debug-apk` artifact. Requires Android 10 or newer. Pair the earbuds in the
system Bluetooth settings first, then grant the "Nearby devices" permission when asked.

To keep the same signature between builds (so updates install over each other), add these repository
secrets under Settings > Secrets and variables > Actions: `DEBUG_KEYSTORE_B64` (the base64 of a PKCS12
keystore), `DEBUG_STORE_PASSWORD`, `DEBUG_KEY_ALIAS` and `DEBUG_KEY_PASSWORD`. Without them every build is
signed with a throwaway debug key and must be uninstalled before the next one is installed.

## Build

```
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Needs JDK 21 and the Android SDK. No Android Studio required.

## Credits

This project would not exist without **[OpenFreebuds](https://github.com/melianmiko/OpenFreebuds)** by
**[MelianMiko](https://github.com/melianmiko)** and its contributors. This repository is a fork of it, and
the following come from that project:

- the reverse-engineered Huawei SPP protocol: packet format, checksums and every command used here;
- the per-model device profiles and their documentation in [docs/devices](docs/devices);
- the equalizer presets, translations of feature names and the application logo used as the launcher icon.

The Kotlin code in `app/` is a port of the Python driver in `openfreebuds/driver/huawei`, which is kept in
this repository unchanged for reference together with the rest of the original sources. The original README
is in [docs/README_upstream.md](docs/README_upstream.md). Thank you to everyone who documented and tested these
devices there.

Other credits:

- The first quick settings tile prototype, which showed the approach worked on the FreeBuds Pro 3, was built
  with Google Antigravity; its connection handling was used as a reference for this app.
- The Android port was written with [Claude](https://claude.ai) by Anthropic.
- HUAWEI, FreeBuds and HONOR are trademarks of their owners. This project is not affiliated with or endorsed
  by them or by the OpenFreebuds author.

## License

[GPL-3.0-or-later](LICENSE), the same as OpenFreebuds. As a derivative work, this port is distributed under
the same license, and its source is available in this repository.
