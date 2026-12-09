# Changelog

## Unreleased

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
