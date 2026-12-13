# Publishing and automation

## What is automatic

| Step | How |
| --- | --- |
| Build, unit tests, release (R8) build on every push | `build-apk.yml` |
| Mirror of upstream in the `upstream` branch, weekly | `sync-upstream.yml` |
| Import of upstream's `docs/devices` as a pull request, with a list of models that have no Kotlin profile | `sync-upstream.yml` |
| Version bump, changelog roll, tag, signed APK and AAB, GitHub release | `release.yml` (run it from the Actions tab) |
| F-Droid picks up new tags | after the app is accepted (`UpdateCheckMode: Tags`) |
| IzzyOnDroid picks up new GitHub releases | after the app is accepted |
| Google Play upload | `release.yml`, once enabled (below) |

Deliberately **not** automatic: merging the upstream sync pull request and releasing. A new device only
works once someone ports its profile into `DeviceProfile.kt`, and nothing should reach users untested.

## One-time repository setup

1. Settings > Actions > General > Workflow permissions: allow *Read and write*, and tick
   *Allow GitHub Actions to create and approve pull requests* (needed by the sync job).
2. Actions tab: enable workflows (scheduled workflows are off by default in forks).
3. Secrets (Settings > Secrets and variables > Actions): `DEBUG_KEYSTORE_B64`, `DEBUG_STORE_PASSWORD`,
   `DEBUG_KEY_ALIAS`, `DEBUG_KEY_PASSWORD`. The same permanent key signs debug and release builds. **Never
   lose or change it** once you publish anywhere except F-Droid's own build: updates must carry the same
   signature.
4. Optional secret `SYNC_TOKEN`: a personal access token with `repo` and `workflow` scopes, so the `upstream`
   mirror can also take upstream changes to workflow files.

## Releasing

Actions > Release > Run workflow > enter a version such as `1.0.1`. It moves the *Unreleased* section of
`CHANGELOG.md` under the new version, writes the store changelog, bumps `versionCode`/`versionName`, tags
`v1.0.1`, builds the signed APK/AAB and publishes the GitHub release. `versionCode` is
`major * 10000 + minor * 100 + patch`.

## F-Droid (main repository)

1. Make the first release (`1.0.0`) so the tag `v1.0.0` exists.
2. Fork https://gitlab.com/fdroid/fdroiddata, copy `fdroid/io.github.ih8legal.openfreebuds.yml` to
   `metadata/io.github.ih8legal.openfreebuds.yml`, open a merge request and answer the reviewers. Read the
   [inclusion policy](https://f-droid.org/docs/Inclusion_Policy/) first. Likely review points: the app name
   and logo belong to the upstream project (get MelianMiko's OK, see below), and the Java/Gradle versions
   the build needs.
3. After acceptance every new `v*` tag is built and published automatically, usually within a few days. F-Droid
   signs with its own key, so F-Droid and GitHub builds cannot update each other.

Store texts and the icon come from `fastlane/metadata/android/en-US`. Screenshots live in
`fastlane/metadata/android/en-US/images/phoneScreenshots/` (2 to 8 PNGs; crop out serial numbers and Bluetooth
addresses) and are also shown in the README.

## IzzyOnDroid

Request inclusion at https://gitlab.com/IzzyOnDroid/repo (issue template). It reads the signed APK from GitHub
releases, so the `release.yml` output is all it needs.

## Google Play (later)

- Developer account: one-time US$25 fee. Personal accounts created after 13 Nov 2023 need a closed test with at
  least 12 testers opted in for 14 days before production access
  ([Google's rules](https://support.google.com/googleplay/android-developer/answer/14151465)).
- Create the app (`io.github.ih8legal.openfreebuds`), fill the data-safety form (no data collected), content rating, and point
  the privacy policy to `PRIVACY.md`. Use Play App Signing; upload the first AAB from the GitHub release by hand.
- For automatic uploads: create a service account with Play Console access, store its JSON as secret
  `PLAY_SERVICE_ACCOUNT_JSON`, and set the repository variable `PLAY_PUBLISH` to `true` (optionally `PLAY_TRACK`,
  default `internal`).
- Keep "HUAWEI"/"HONOR" out of the app title and make clear in the description that the app is unofficial.
- GPL-3.0 allows free distribution on Play; as a derivative of OpenFreebuds, ask MelianMiko to confirm.

## Upstream permission

The name and icon are OpenFreebuds'. Before publishing, get written agreement from MelianMiko (an issue on the
upstream repo is enough) covering: the name, the logo, and distribution of this port on F-Droid and Google Play.
If the answer is no, rename the app and replace the icon (`app/src/main/res`, `fastlane/.../images/icon.png`,
`docs/logo.png`).
