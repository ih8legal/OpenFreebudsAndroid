# Changelog

## Unreleased

## 1.1.1 (2026-12-31)

- The About screen now has a privacy summary and a button that opens the full privacy policy in your browser.

## 1.1.0 (2026-12-31)

- HUAWEI FreeBuds 7i is supported, ported from upstream's driver, with the wear state shown for each earbud.
- FreeBuds SE 4: voice boost for awareness mode, voice prompt language and custom equalizer presets.
- FreeBuds 6i: voice boost for awareness mode, and the long press during a call can reject the call.
- FreeBuds Pro 5: wear detection also looks at the case, so one earbud in and the other in its case counts as "in ear".
- Equalizer: preset names longer than the earbuds' 24 byte field are shortened instead of being silently dropped by the earbuds.
- Not in the app yet, so those devices or features are left out: HONOR Earbuds X10 Pro and 3 Pro, spatial audio, the Pro 5 adaptive audio / conversation awareness switches, and ringing a lost earbud (FreeBuds 6i).

## 1.0.2 (2026-12-19)

- Support for the newest FreeBuds Pro 5 settings from upstream: in-call pinch (answer / reject), pinch and hold, an adaptive awareness level, an "assistant" long press, linked double tap, and the new equalizer presets (Tchaikovsky: Balanced / Concert, Adaptive EQ, Symphony and more). Also fixes how hidden custom equalizer presets are filtered (FreeBuds 7, Pro 5) and makes a linked double tap show the same value for both earbuds.
- An "Install with Obtainium" badge and instructions in the README.

## 1.0.1 (2026-12-18)

- HUAWEI FreeBuds 7 is now supported, ported from upstream's driver: noise cancellation with levels, double tap (one linked setting for both earbuds), triple tap, long press, stem swipe, the new pinch gestures, auto pause, sound quality, low latency, the FreeBuds 7 equalizer presets (including Symphony, Movie, Podcast, Game and Sport) and dual connect. Until now only its documentation page had been imported by the upstream sync, so 1.0.0 did not recognise it.
- Device profiles are now generated from upstream's per-model drivers (`.github/scripts/gen_profiles.py`, `GeneratedProfiles.kt`), so the weekly upstream sync pull request carries new and changed models along with their documentation, and merges itself when everything translates. A driver the script cannot translate is reported in the pull request and fails the build until it is ported by hand (`ManualProfiles.kt`).
- A new test fails the build when a device document from upstream has no matching device profile, so the weekly upstream sync pull request is held for review instead of merging a device the app doesn't support.

## 1.0.0 (2026-12-17)

- Noise control wording: the widget's "Cancel" button, which read like a dismiss action, is now "Cancellation"; modes are "Cancellation", "Awareness" and "Off" everywhere. Widget mode buttons stack the icon above the label so the text has room.

- Widget redesign: Material 3 style battery bars (the same layout as the app: label, bar, percentage) and mode chips, with every colour taken from Material You roles so it follows the wallpaper and dark mode. 4x3 size.

- Widget: shows "Connected" while the earbuds are connected to the phone (it used to read as disconnected as soon as the short control connection closed), keeps the control connection open for 20 seconds after a tap, and gives the name more room. Real screenshot as the widget preview in launcher pickers.

- The weekly upstream sync pull request now merges itself once the build passes, when only device documentation changed.

- New launcher icon: the original OpenFreebuds logo redrawn with a round case. The adaptive icon is full-bleed (cavity and case front as the background, earbuds on top) so it fills every launcher mask, and has a themed-icon layer. Source in `docs/logo.svg`.

- Presented as an unofficial, independent port: notice in the README, About screen and store descriptions; store title is now "OpenFreebuds Android".

- Home screen widget: battery levels (left, right, case) and the noise cancellation mode, with one tap mode switching and a refresh button. Shows the last known values, dimmed, while the earbuds are not connected. Add it from the app or the launcher's widget picker.

- Repository restructured for publishing: the Android port is the root of `main`, the original desktop sources
  live in the automatically updated `upstream` branch, weekly upstream device sync, release workflow, store
  metadata for F-Droid and Google Play, and a privacy policy.
- In-ear: the FreeBuds Pro 4 sends four values, the right earbud is the third one; both earbuds are now read
  correctly. The last known state is kept across reconnects (and the earbuds are asked for it on connect).
- Header finalised: the title is a plain heading that scrolls away with the content; the temporary header
  options card and the fixed/large bar variants are gone.
- In ear now tracks and shows each earbud separately ("Left: in ear · Right: out") and the raw in-ear messages
  are listed under Device information > Diagnostics, to help work out what the Pro 4 really sends.
- The app no longer goes looking for earbuds that are not connected to the phone. It asks Android whether the
  selected earbuds are connected and listens for connect/disconnect events instead of polling: it connects when
  they show up and stops when they leave. The Quick Settings tile is greyed out as "Not connected" meanwhile.
- A failed connection is not retried every time the shade or the app is opened (60 second cooldown); an explicit
  retry always works, and "Try anyway" skips the connected check.
- Connecting now gives up after about 20 seconds instead of cycling through every channel for minutes, so the
  Quick Settings tile no longer spins for ever; a failed tile reads "Tap to retry" and retries when tapped.
- Pull to refresh removed; the refresh button is hidden while the Earbuds card is minimised.
- In-ear status shows as unknown until the earbuds report a change (they only send it on change), instead of
  claiming "Not worn". Device information lists unrecognised messages from the earbuds to help add support.
- Removed the 3-dot menu and the separate App settings screen: Quick Settings tile options are now a card
  under Noise cancellation, and credits are a card at the bottom that opens the About screen.
- The Earbuds card minimises to a connected check mark once connected, with an expand button.
- Refresh: pull down to refresh, plus a refresh button on the Earbuds card.
- The app header no longer collapses while scrolling. A temporary "Interface" card at the bottom switches between
  a fixed bar, a title that scrolls away, and a large static bar.
- Home screen reorganised: device and model profile dropdowns on top with a compact "connected" check mark,
  then battery, noise cancellation, one "Earbud settings" card and device information at the bottom.
- Controls stay visible but greyed out while disconnected or when the earbuds do not support them.
- "Noise control" renamed to "Noise cancellation" (card, tile and gesture option); descriptions added under every setting.
- Device and model profile moved from App settings to the home screen.
- Launcher icon rescaled into the adaptive icon safe zone so circle, squircle and other masks no longer crop it, plus a monochrome layer for themed icons.
- Fixed every connection attempt failing with a BLUETOOTH_SCAN SecurityException on Android 12+.
- Connection now mirrors the working reference tile app: a socket that connects on the standard serial UUID
  or channel 1 is accepted without a handshake probe, and a feature the earbuds do not answer no longer
  aborts the whole connection (fixes "Could not connect" on FreeBuds Pro 4).
- Kotlin rewrite of the OpenFreebuds protocol for Android with a native Material 3 interface.
- Quick Settings tile that cycles noise control, with earbud and case battery in its subtitle.
- Noise control modes and levels, battery, gestures (double, triple, long press, swipe, power button),
  equalizer with custom presets, sound quality, low latency, wear detection, dual connect,
  voice prompt language and device information.
- Device profiles for the same models as OpenFreebuds, with a manual profile override.
- GitHub Actions workflow that runs the protocol tests and builds the debug APK.
