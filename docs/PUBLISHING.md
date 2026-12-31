# Publishing and automation

## What is automatic

| Step | How |
| --- | --- |
| Build, unit tests, release (R8) build on every push | `build-apk.yml` |
| Mirror of upstream in the `upstream` branch, weekly | `sync-upstream.yml` |
| Import of upstream's `docs/devices` and regeneration of the Kotlin device profiles (`GeneratedProfiles.kt`) as a pull request | `sync-upstream.yml`, `.github/scripts/gen_profiles.py` |
| Merge of that pull request once the build passes, only if every upstream driver translated, upstream's handlers did not change, and just `docs/devices`, `UPSTREAM_SYNC` and `GeneratedProfiles.kt` changed | `sync-upstream.yml` (labels it `auto-merge`, starts the build) and `automerge-sync.yml` |
| Check that `GeneratedProfiles.kt` equals what the generator makes from the upstream commit in `UPSTREAM_SYNC`, and that no upstream driver lacks a profile | `build-apk.yml` |
| Version bump, changelog roll, tag, signed APK and AAB, GitHub release | `release.yml` (run it from the Actions tab) |
| F-Droid picks up new tags | after the app is accepted (`UpdateCheckMode: Tags`) |
| IzzyOnDroid picks up new GitHub releases | after the app is accepted |
| Google Play upload | `release.yml`, once enabled (below) |

Deliberately **not** automatic: releasing, and merging a sync pull request that needs a human: upstream changed
a handler, or a new driver uses a handler or option the generator does not know. Nothing should reach users
untested, and a merged sync PR now *does* change what the app does (it can add or change a device profile), so
the app only gets it with the next release you run.

## Working in pull requests

Changes go to a branch, then a pull request into `main`, so CI and [CodeRabbit](https://coderabbit.ai) review them
before they merge (settings in `.coderabbit.yaml`, checklist in `.github/pull_request_template.md`).

1. Branch (`feat/...`, `fix/...`) and push. The *Build APK* workflow runs on every branch.
2. Open the pull request **in this repository**: `gh pr create --repo ih8legal/OpenFreebudsAndroid --base main`.
   This repository is a fork, and GitHub's "Compare & pull request" button defaults to the upstream project
   (melianmiko/OpenFreebuds). Check that the base repository says `ih8legal/OpenFreebudsAndroid` before you press *Create*.
3. Wait for CI and CodeRabbit, answer or fix its comments (`@coderabbitai` in a comment talks to it), then squash-merge.

`main` is protected by a repository ruleset ("Protect main"): changes need a pull request, the *Build APK* check
(`apk`) must pass, review threads must be resolved, and only squash merges are allowed. Repository admins can bypass it. The rules are kept in `.github/rulesets/protect-main.json` (Settings, Rules, Rulesets, New ruleset, Import a ruleset).
CodeRabbit does not review automatically on a repository with fewer than 10 stars: comment `@coderabbitai review`
on the pull request to start it.

The weekly upstream sync merges its own pull request, which satisfies the rules. The release workflow commits the
version bump and the tag straight to `main`, so it needs an admin's token:

1. GitHub, Settings, Developer settings, Fine-grained tokens: new token, resource owner = you, only this repository,
   permission *Contents: Read and write*, no expiry shorter than you are willing to renew.
2. Repository, Settings, Secrets and variables, Actions: new secret `RELEASE_PAT` with that token.

Without `RELEASE_PAT` the release stops at its first step with an error that says so.

If a release stops after the version commit reached `main` but before the tag exists (the "Bump version" step failed on
its last lines), do not run the workflow again: it would find nothing under `## Unreleased`. Create the tag by hand on
that commit instead (`git tag vX.Y.Z <commit> && git push origin vX.Y.Z`); a pushed `v*` tag starts the build and publish
jobs on its own.

The weekly routine that ports what the workflow cannot, and its merge rules, are in [UPKEEP.md](UPKEEP.md).

### Features and devices the app does not have yet

`.github/scripts/deferred_upstream.txt` lists upstream handlers and whole devices the app deliberately does not
support yet. The generator leaves a deferred handler out of every driver that uses it (the device keeps working
without that feature) and leaves a deferred device out of the app; both show up in the sync pull request, and a
deferred device is listed as unsupported in `GeneratedProfiles.deferredTitles` so the docs check still passes.
Remove a line once the feature or device has been ported.

### When a sync pull request is left open ("needs a manual port")

The pull request body lists what the generator could not translate. Either

1. teach `.github/scripts/gen_profiles.py` the new handler or option (add it to `HANDLERS`, and port the handler
   itself into `Handlers.kt` if it is new), run `python3 .github/scripts/gen_profiles.py --git-ref <sha> --write`,
   and push to the PR branch; or
2. port the one model by hand: write its `DeviceProfile` in `ManualProfiles.kt`, map its Bluetooth names there,
   and add the upstream driver class name to `.github/scripts/manual_profiles.txt`.

The build re-runs the generator on the commit in `UPSTREAM_SYNC` and fails until both agree. Handlers and options
that need Kotlin code (like the FreeBuds 7 pinch gestures) always need this manual step first.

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

1. Use the latest release tag (currently `v1.0.1`); `fdroid/io.github.ih8legal.openfreebuds.yml` already points at it.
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

## Upstream relationship

This is published as an **unofficial, independent port**. The code is GPL-3.0-or-later, derived from OpenFreebuds,
which the licence allows without asking. The name and logo are the open points: the upstream repository carries no
separate trademark or asset licence, but they are still the original author's identity.

- Everywhere users look (README, store description, About screen) the app says it is unofficial and unaffiliated.
- The store title is "OpenFreebuds Android", not the bare upstream name.
- If MelianMiko ever asks for the name or logo to be dropped, rename the app and replace the icon
  (`app/src/main/res`, `fastlane/.../images/icon.png`, `docs/logo.png`) and release again.
- Public contact points found for the author: the GitHub profile lists only a website (mmk.pw), a donation page and a
  4PDA forum profile; no email or chat handle. Opening an issue on the upstream repository is the courtesy notice.
