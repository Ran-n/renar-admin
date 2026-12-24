<!--
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 10:18:08.693855
+ Revised: 	2026/12/24 09:04:22.316198
-->

# Development guide

[README](../README.md) · [User guide](user-guide.md) · **Development guide** · [Design decisions](design-decisions.md)

How to build, test and release renar admin. New here? Read
[Repository layout](#repository-layout), then run [the checks](#checks-and-tests).

[Clone](#clone) · [Layout](#repository-layout) · [Build](#build) · [Checks and tests](#checks-and-tests) · [Screenshots](#screenshots) · [Release keys](#release-keys) · [Releases](#releases)

## Clone

| Forge | HTTPS | SSH |
|---|---|---|
| GitHub | `https://github.com/Ran-n/renar-admin.git` | `git@github.com:Ran-n/renar-admin.git` |
| GitLab | `https://gitlab.com/Ran-n/renar-admin.git` | `git@gitlab.com:Ran-n/renar-admin.git` |

You need JDK 21 and the Android SDK (platform 36, build-tools 36); put the
SDK folder in `local.properties` as `sdk.dir=...` (forward slashes on
Windows).

## Repository layout

| Path | What it is |
|---|---|
| `model/` | Pure Kotlin: domain, rules, ports; JUnit 5 tests |
| `platform/` | Android implementations: keys, network, web view, scanner, installer, storage |
| `ui/` | Compose screens, strings (`values/`, `values-es/`), Breren logo drawables |
| `app/` | Activity, composition root, manifest; instrumented tests in `src/androidTest` |
| `tools/sign/` | `renar-admin-sign`, the release signing tool |
| `build-logic/` | Gradle convention plugins (Kotlin, Android, Compose, quality checks) |
| `config/` | detekt and Android lint settings |
| `gradle/libs.versions.toml` | Every dependency and tool version |
| `packaging/android/sign-release.sh` | Signs a release on the dev PC |
| `packaging/ci/ci.sh` | The checks before every push (the dev PC), also run by GitHub for pull requests and releases |
| `packaging/ci/release-build.sh` | The release workflow's build step |
| `assets/breren-logo.svg` | Breren's original logo (README footer; About draws it from `ui` drawables) |
| `assets/screenshots/` | The README's screenshots, written by `packaging/readme-screenshots.py` |
| `assets/badges/` | The README's badges (shields.io, see the README's credits) |
| `assets/renar-admin-icon.svg` | The app icon for the README; same geometry as the launcher icon in `app/src/main/res/drawable/ic_launcher_foreground.xml` and `ic_launcher_monochrome.xml` (see design-decisions, "The app icon") |

## Build

```sh
./gradlew installDebug        # debug build on a connected phone or emulator
./gradlew assembleRelease     # unsigned release APK in app/build/outputs/apk/release/
```

Debug builds may pair with a plain-HTTP dev backend on `10.0.2.2`,
`localhost` or `127.0.0.1`; release builds only with HTTPS.

Release builds are shrunk by R8, which the Android Gradle Plugin 9 runs in
full mode. Full mode stripped parts of ML Kit's barcode scanner, and the app
closed as soon as the camera opened (0.1.3). `app/proguard-rules.pro` keeps
those classes. A debug build never shows this kind of break, so before every
release, install the release APK on an emulator or phone, signed with the
debug key (`apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android`),
tap **Scan the code**, and check that the log shows `camera_started`. The
emulator needs `-camera-back emulated` for a camera.

## Checks and tests

```sh
bash packaging/ci/ci.sh                # every check before a push: ktlint, detekt, size checks, lint, unit tests, release build
./gradlew --stop                       # stop the Gradle daemon ci.sh leaves running on the dev PC
./gradlew ktlintFormat                 # fix formatting
./gradlew connectedDebugAndroidTest    # instrumented tests, with an emulator running
```

The instrumented tests need an emulator with a screen lock for the Keystore
check: `adb shell locksettings set-pin 1111`. Unlock it and keep it awake
before a run: a locked or sleeping emulator fails nearly every test with "No
compose hierarchies found" or "timed out waiting for the home page"
(`adb shell svc power stayon true`, `adb shell input keyevent KEYCODE_WAKEUP`,
`adb shell input keyevent 82`, `adb shell input text 1111`, `adb shell input keyevent 66`). Each test runs in a fresh
process with no saved servers (Test Orchestrator). With a phone also plugged in,
set `ANDROID_SERIAL=emulator-<port>` first: without it the tests are installed on
and run on the phone too. They run against
`FakePanel`, a MockWebServer that implements the backend's phone routes and
checks signatures the backend's way.

| Group | Where | What |
|---|---|---|
| Unit (model) | `model/src/test` | Pairing data, signed bytes against the backend's vectors, links, lock timing, errors, versions, signatures, checksums, downloads, the server list and its keys under cancellation (`ServerBookTest`) |
| Unit (platform) | `platform/src/test` | Panel routes and update source against a MockWebServer (statuses, Cloudflare headers, session cookie, no redirects, size caps, HTTPS only), failure sorting, web view errors, install statuses, upload accept types, fingerprint prompt errors, saved update settings, the scanner's one-time code hand-off (`CodeHandOffTest`) |
| Unit (tools) | `tools/sign/src/test` | Signing tool, README keys |
| Unit (ui) | `ui/src/test` | English/Spanish parity, contrast, Breren logo, when About offers Install update (`InstallOfferTest`) |
| Unit (app) | `app/src/test` `PublicSourceTest` | No server name, address, token or local account name in the repository or the release APK |
| Unit (app) | `app/src/test` `ManifestTest` | No backups, no cleartext, the system's certificate authorities only, one exported screen |
| Unit (app) | `app/src/test` `LauncherIconTest` | The launcher icon's layers (own themed layer, same placement, the README icon's tile colour and shapes) |
| Unit (app) | `app/src/test` `ReadmeScreenshotsTest` | The README's screenshots hold the current baselines, light and dark |
| Unit (app) | `app/src/test` `ScriptModeTest` | Every shell script and `gradlew` is executable in git (the release workflows run them) |
| Unit (app) | `app/src/test` `WorkflowPinTest` | Every action in the GitHub workflows is pinned to a full commit, with its version in a comment |
| Unit (app) | `app/src/test` `ReleaseNotesTest` | The release scripts' awk program finds the notes of the version in `gradle.properties` in CHANGELOG.md (needs `awk` on the PATH) |
| Unit (app) | `app/src/test` `SignScriptSdkTest` | `sign-release.sh` reads the SDK path from `local.properties` in every form Android Studio writes (needs `bash` on the PATH) |
| Instrumented flows | `app/src/androidTest` `PanelFlowTest`, `NetworkProblemTest`, `UpdateTest` | Pairing, sign-in, lock, removed phone, expired session, rotation, Back, links, About before pairing, certificate and server errors, updates from fake forges (from the banner and from About) |
| Camera permission | `CameraPermissionTest` | A camera refused for good offers the app's settings instead of Allow |
| Security | `SecurityTest` | FLAG_SECURE, exported components, backups, cleartext, logcat, Keystore key |
| Screenshots | `ScreenshotTest` | Screens light and dark, English and Spanish (welcome, pairing refused, camera failed, camera blocked, phone removed, locked with the server bar, About from its top and scrolled to its last links) |

## Checks on every push

`packaging/ci/ci.sh` must pass before a push to `main`. On the maintainer's PC a
git pre-push hook runs it on the pushed commit and refuses the push if it fails.
GitHub runs the same script for pull requests (`.github/workflows/check.yml`; by
hand, `gh workflow run check.yml --ref <branch>`) and in the release build, not on
every push. The instrumented tests need an emulator and stay on the dev PC.
GitLab runs nothing.

Workflows name every action by its full commit, never by a tag its owner can
move (`WorkflowPinTest` checks it). To update one, take its latest release and
that release's commit:

```sh
tag=$(gh api repos/actions/checkout/releases/latest --jq .tag_name)
gh api "repos/actions/checkout/commits/$tag" --jq .sha
```

Write it as `uses: actions/checkout@<commit> # <tag>`, the same in every
workflow, after reading the release notes of any new major version.

## Screenshots

Baselines live in `app/src/androidTest/assets/screenshots/`, made on the
`generic_phone_api34` emulator (1080x2400, 420 dpi, API 34 Google APIs).
Each run writes its captures to
`app/build/outputs/connected_android_test_additional_output/`. After a
visible change: run the tests, look at every new capture, then copy the
reviewed ones over the baselines and run
`python packaging/readme-screenshots.py`, which writes the README's from them.

## Release keys

All in `~/.release-keys` on the dev PC, backed up in the owner's KeePass:

| File | What |
|---|---|
| `renar-admin-release-signing.key.gpg` | minisign signing key (key id `66216bf3230ae11f`), GPG-encrypted |
| `renar-admin-android-release.p12` | Android signing keystore, alias `renar-admin` |
| `renar-admin-android-release.pass.gpg` | its password (store and key), GPG-encrypted |

The backup minisign key (key id `f63affbae8b1a6e9`) is only in KeePass. The
public keys are built into the app (`model/.../ReleaseKeys.kt`) and printed
in the README; `SignToolTest` keeps the two equal.

## Releases

1. Bump `renarAdminVersion` in `gradle.properties` and promote the
   changelog's `[Unreleased]` section; commit; tag `vX.Y.Z`; push the tag.
2. The release workflow builds and tests, attests the unsigned APK and opens
   a draft release (GitHub). Download its unsigned APK and check it:
   `gh attestation verify <apk> --repo Ran-n/renar-admin`.
3. From the tag's clean checkout:
   `packaging/android/sign-release.sh <unsigned-apk>` (without an argument it
   builds the APK itself and runs `PublicSourceTest` on it first). It writes the signed
   `dist/renar-admin-<version>-android-universal-portable.apk` with its `.b3`
   and `.minisig`.
4. Delete the two `-unsigned` files from the GitHub draft (they are there
   for step 2 only), attach the three signed files to the GitHub draft and
   the GitLab release, then publish. Phones find the release on GitHub and GitLab.
   GitLab runs no pipeline: `glab release create vX.Y.Z` makes its release, with the
   three signed files and the same notes as GitHub.
