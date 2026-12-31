<div align="center">
<img src="docs/logo.png" width="128px" alt="" />
<h1>OpenFreebuds for Android</h1>
<p>Control HUAWEI and HONOR earbuds from your phone, without the official app.</p>
</div>

An Android port of [OpenFreebuds](https://github.com/melianmiko/OpenFreebuds), written in Kotlin with a
native Material 3 (Material You) interface. It talks to the earbuds over Bluetooth Classic using the same
reverse-engineered protocol as the desktop application.

> **Unofficial port.** This project is independent: it is not affiliated with, endorsed by or maintained by
> MelianMiko or the OpenFreebuds project, nor by HUAWEI or HONOR. Problems with this app belong in
> [this repository's issues](../../issues), not upstream's.

<table align="center">
  <tr>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Connected: earbuds card, battery, noise cancellation and Quick Settings tile options" /></td>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Connected: earbud settings, device information and credits" /></td>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Not connected: controls stay visible but greyed out" /></td>
  </tr>
  <tr>
    <td align="center">Connected: battery, noise cancellation and tile options</td>
    <td align="center">Connected: earbud settings, device information and credits</td>
    <td align="center">Not connected: controls stay visible but greyed out</td>
  </tr>
</table>

<div align="center">
<img src="docs/screenshots/quick-settings-tile.png" width="520" alt="Quick Settings tile showing the noise cancellation mode and battery levels" />
<br />
<sub>Quick Settings tile: tap to switch noise cancellation; the subtitle shows left, right and case battery.</sub>
</div>

<div align="center">
<img src="docs/screenshots/widget.png" width="520" alt="Home screen widget with battery bars for left, right and case and three noise cancellation buttons" />
<br />
<sub>Home screen widget (illustration): battery bars for both earbuds and the case, like the app, and one tap to change the noise cancellation mode. Colours follow Material You.</sub>
</div>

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
- **Home screen widget**: battery of left, right and case plus the noise cancellation mode; tap a mode to switch, or the refresh icon to reconnect briefly. Shows the last known values (dimmed) while the earbuds are away.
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

Nearly the same list as OpenFreebuds, see [docs/devices](docs/devices). HONOR Earbuds X10 Pro and Earbuds 3 Pro, and a
few newer features, are not in the app yet; they are listed in
[`deferred_upstream.txt`](.github/scripts/deferred_upstream.txt). Only the FreeBuds Pro 4 has been tried with this app
itself. Pair the earbuds in the system Bluetooth settings first.

The list is imported from upstream automatically (see [Staying in sync with upstream](#staying-in-sync-with-upstream)).
Each model's profile (which features the app offers for it) is generated from upstream's per-model drivers into
[`GeneratedProfiles.kt`](app/src/main/kotlin/io/github/ih8legal/openfreebuds/device/GeneratedProfiles.kt).

## Install

[<img src="docs/badges/badge-obtainium.png" alt="Get it on Obtainium" height="56">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.ih8legal.openfreebuds%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fih8legal%2FOpenFreebudsAndroid%22%2C%22author%22%3A%22ih8legal%22%2C%22name%22%3A%22OpenFreebuds%20Android%22%7D)

- **Obtainium** (recommended for now): installs from the GitHub releases and notifies you about every new
  version. Tap the badge above on your phone, or in Obtainium choose *Add app* and paste
  `https://github.com/ih8legal/OpenFreebudsAndroid`. If the badge does nothing, use the second way.
- **GitHub releases**: signed APKs are attached to every [release](../../releases). Download the `.apk`
  and open it; updates are manual.
- **F-Droid** and **IzzyOnDroid**: not available yet, see [docs/PUBLISHING.md](docs/PUBLISHING.md).
- **CI builds**: every push produces a debug APK; open the latest run of the *Build APK* workflow and download
  the `OpenFreebuds-debug-apk` artifact.

Requires Android 10 or newer. Pair the earbuds in the system Bluetooth settings first, then grant the "Nearby
devices" permission when asked.

Maintainers: the repository secrets that keep the signature stable, and how releases are made, are described
in [docs/PUBLISHING.md](docs/PUBLISHING.md). Without them every CI build is signed with a throwaway debug key.

## Build

```
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Needs JDK 21 and the Android SDK. No Android Studio required.

## Branches

- `main`: the Android app (this branch).
- `upstream`: an untouched mirror of [melianmiko/OpenFreebuds](https://github.com/melianmiko/OpenFreebuds),
  including the original Python driver the Kotlin protocol code is ported from. Updated automatically.

## Staying in sync with upstream

A weekly GitHub Action (`sync-upstream.yml`) refreshes the `upstream` branch and, when upstream's
supported-devices documentation or Huawei drivers changed, opens a pull request that imports `docs/devices`
and regenerates the device profiles (`.github/scripts/gen_profiles.py` translates upstream's Python
`per_model` drivers into Kotlin). When every driver translates and upstream's handlers did not change, the pull
request merges itself once the build passes. A driver the script does not understand, or a change to
upstream's handlers, is left open for a manual port. Releasing stays manual, so nothing untested reaches users. Last imported upstream commit: see
[`UPSTREAM_SYNC`](UPSTREAM_SYNC).

## Credits

This project would not exist without **[OpenFreebuds](https://github.com/melianmiko/OpenFreebuds)** by
**[MelianMiko](https://github.com/melianmiko)** and its contributors. This repository is a fork of it, and
the following come from that project:

- the reverse-engineered Huawei SPP protocol: packet format, checksums and every command used here;
- the per-model device profiles and their documentation in [docs/devices](docs/devices);
- the equalizer presets, translations of feature names and the original application logo, which the round launcher icon is redrawn from.

The Kotlin code in `app/` is a port of the Python driver in `openfreebuds/driver/huawei`. The complete original
sources, history and README are kept in this repository's
[`upstream` branch](../../tree/upstream) and at [melianmiko/OpenFreebuds](https://github.com/melianmiko/OpenFreebuds).
Thank you to everyone who documented and tested these devices there.

The "Get it on Obtainium" badge image comes from [Obtainium](https://github.com/ImranR98/Obtainium) (GPL-3.0).

Other credits:

- The first quick settings tile prototype, which showed the approach worked on the FreeBuds Pro 3, was built
  with Google Antigravity; its connection handling was used as a reference for this app.
- The Android port was written with [Claude](https://claude.ai) by Anthropic.
- HUAWEI, FreeBuds and HONOR are trademarks of their owners. This project is not affiliated with or endorsed
  by them or by the OpenFreebuds author.

## Privacy

The app collects nothing and has no internet access, see [PRIVACY.md](PRIVACY.md).

## License

[GPL-3.0-or-later](LICENSE), the same as OpenFreebuds. As a derivative work, this port is distributed under
the same license, and its source is available in this repository.
