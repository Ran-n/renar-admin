<!--
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 10:18:08.356462
+ Revised: 	2026/12/23 18:54:36.190283
-->

<div align="center">

<img src="assets/renar-admin-icon.svg" alt="renar admin icon: a safe whose combination dial is the Renar mark" width="144">

# renar admin

### The renar admin panel on your phone, behind your fingerprint

renar admin is the Android app for the people who run a renar server. Pair
it once with the panel's **Phones** page; after that, a touch of the
fingerprint sensor opens the panel, signed in.

[![Download renar admin](assets/badges/download.svg)](https://github.com/Ran-n/renar-admin/releases/latest)

[![GitHub-releases](assets/badges/github-releases.svg)](https://github.com/Ran-n/renar-admin/releases)
[![GitLab-releases](assets/badges/gitlab-releases.svg)](https://gitlab.com/Ran-n/renar-admin/-/releases)
[![Codeberg-releases](assets/badges/codeberg-releases.svg)](https://codeberg.org/Ran-n/renar-admin/releases)

[![Latest version](https://img.shields.io/github/v/release/Ran-n/renar-admin?label=version)](https://github.com/Ran-n/renar-admin/releases/latest)
[![Android 9+](assets/badges/android-9.svg)](#download-and-install)
[![Status: pre-release](assets/badges/status.svg)](CHANGELOG.md)
[![Languages: English, Spanish](assets/badges/languages.svg)](#questions)
[![License: PBL v2.1](assets/badges/license.svg)](LICENSE)

[Why](#why-renar-admin) · [A closer look](#a-closer-look) · [A session](#a-session-in-renar-admin) · [Download](#download-and-install) · [Getting started](#getting-started) · [Privacy](#privacy-and-your-data) · [Open source](#open-source-and-still-safe) · [Questions](#questions) · [Source](#run-from-source)

</div>

> [!NOTE]
> Pre-release: every test group passes on the emulator; the real-phone
> checks (fingerprint, prod behind Cloudflare Access) are still to do. What's
> planned: [TODO.md](TODO.md). What changed: [CHANGELOG.md](CHANGELOG.md).

---

## Why renar admin?

Running a server means checking on it at odd hours, from wherever you are.
The renar panel already works at phone width; what a browser can't do is keep
you signed in safely. renar admin can.

- **One touch to get in.** Your fingerprint, face or screen lock opens the panel, already signed in.
- **Nothing to steal.** The phone signs in with its own key, kept in Android's keystore (in the phone's secure hardware when it has one); there is no password to type or leak.
- **Never the wrong server.** The bar at the top names the server you are on, prod and dev in different colours.
- **Locks itself.** More than 5 minutes away and it asks again; locking signs the panel out.
- **Out of reach when lost.** Remove the phone on the panel's **Phones** page and it can't get in any more.
- **Updates itself.** A new version is checked against its signature before Android installs it.

---

## A closer look

The app is the panel itself, with a bar on top that names the server. Around it there are only a few screens:

<table>
  <tr>
    <td width="33%" valign="top"><img src="assets/screenshots/welcome.svg" alt="The first screen: Pair this phone, with a button to scan the code from the panel's Phones page" width="100%"><br><b>Pairing</b><br>One scan and the phone is yours.</td>
    <td width="33%" valign="top"><img src="assets/screenshots/locked-with-bar.svg" alt="The locked screen under a green bar that names the production server, with a message that the panel can't be reached and a Try again button" width="100%"><br><b>The server bar</b><br>Always says where you are, even when that server is down.</td>
    <td width="33%" valign="top"><img src="assets/screenshots/phone-removed.svg" alt="The locked screen of a removed phone: This phone was removed, with a Pair again button" width="100%"><br><b>A lost phone</b><br>Removed on the panel, shut out on the phone.</td>
  </tr>
</table>

There is no picture of the panel here because the app doesn't allow any: screenshots are blocked, so nobody's data
ends up in a gallery. The screens above come from the app's own tests, and follow your light or dark mode.

---

## A session in renar admin

1. On the panel's **Phones** page (in a browser, or on a phone already paired), you type a code from your authenticator and press **Pair a phone**. A QR code appears.
2. You open renar admin and press **Scan the code**; the app makes its key, pairs and opens the panel.
3. Later, you open the app and touch the fingerprint sensor: the dashboard is there.
4. You press **Servers and settings** in the bar at the top, pick your development server, and the bar turns its development colour while you change a setting.
5. Eight hours on, the session ends; the app asks for your fingerprint again and comes back to the same page.
6. You lose the phone. From a browser or another paired phone, you remove it on the **Phones** page; the lost phone now says "This phone was removed. Pair it again".

---

## Download and install

renar admin is in the [latest release](https://github.com/Ran-n/renar-admin/releases/latest), also on [GitLab](https://gitlab.com/Ran-n/renar-admin/-/releases) and [Codeberg](https://codeberg.org/Ran-n/renar-admin/releases).

| System | File | What it is |
|---|---|---|
| Android 9 or newer | `renar-admin-<version>-android-universal-portable.apk` | **The app. Pick this one.** Android installs it; there is no separate installer. |

Once installed, the app updates itself: it asks GitHub and GitLab for a newer
version and checks its signature before Android's installer is shown. Your paired servers
survive updates; uninstalling removes them (the keys can't leave the phone).

> [!NOTE]
> Android asks once to allow installs from your browser (or file manager),
> and once more, at the first update, to allow them from renar admin.

<details>
<summary>Check that a download is genuine</summary>

Each APK comes with a `.b3` file (its BLAKE3 checksum) and a `.minisig` file
(its signature). With [`b3sum`](https://github.com/BLAKE3-team/BLAKE3) and
[`minisign`](https://jedisct1.github.io/minisign/) in the folder of the
download:

```sh
b3sum --check renar-admin-<version>-android-universal-portable.apk.b3
minisign -Vm renar-admin-<version>-android-universal-portable.apk -P RWRmIWvzIwrhHyuygWFdlpoTivMg+WmxTmO7IwjMOWYJo9/sGILWrN7W
```

The second key, kept offline for when the first has to be replaced, is
`RWT2Ov+66LGm6XSwJ7UuXgNs1NZCSV4oXfSFgzPs1rR2KDaLgSFrX2v4`. A signature by
either key is genuine; the app trusts exactly these two.

The APK itself is signed for Android with the certificate whose SHA-256 is
`48:BA:83:F6:D3:10:9E:C3:C1:5E:0B:CC:31:E7:DD:19:A6:FE:0A:18:70:F9:95:0D:DC:C0:BE:D4:A6:48:53:71`
(`apksigner verify --print-certs <apk>`).

</details>

---

## Getting started

1. Install the APK on your phone (Android 9 or newer, with a screen lock set).
2. In a browser (or on a phone already paired), open the panel's **Phones** page, type a code from your authenticator and press **Pair a phone**.
3. Open renar admin, press **Scan the code** and allow the camera.
4. Point the phone at the code. The app pairs and opens the panel.
5. To add another server (dev), open **Servers and settings** at the top and choose **Pair another panel**.

The [user guide](docs/user-guide.md) covers every screen and what each
message means.

### Removing a phone

On the panel's **Phones** page, press **Remove** next to the phone. The next
time that phone asks to sign in, the server refuses it and the app shows "This
phone was removed. Pair it again"; its key is useless. To use it again, pair it
as in Getting started. To remove a server from the app instead, open **Servers and settings**
at the top and choose **Forget <name> on this phone**.

---

## Privacy and your data

- **No account, no telemetry.** The app talks to the servers you paired and, to look for updates, to GitHub and GitLab (the request carries only the app's name and version; **About › Check for updates automatically** turns it off).
- **The key never leaves the phone.** It is made in Android's keystore, inside the phone's secure hardware when it has one (StrongBox, or the trusted execution environment), and works only right after you unlock.
- **What is saved:** the list of paired servers (address, name, the phone's number on each, any Cloudflare Access token), encrypted with a key in Android's keystore. The session cookie is cleared at every lock.
- **No backups, no screenshots.** Nothing goes into Android backups, and the screen is hidden from screenshots and the recent-apps preview.
- **Links stay apart.** Only the paired server's admin pages open inside; anything else opens in your browser.

> [!WARNING]
> Uninstalling the app, or Android invalidating the key after a new
> fingerprint is enrolled, means pairing again. Nothing else is lost: the
> panel's data stays on the server.

---

## Open source, and still safe

The code is public, on purpose: anyone can read how the app signs in and check
that it does nothing else. Nothing about your server is in the code or in the
APK: its address, its admin path and any Cloudflare Access token reach the
phone only in the QR code you scan, and a test fails the build if a server
name, an address or a token ever appears in the repository or the APK.

Security rests on what a stranger can't get from the code:

- **The phone's own key**, kept in Android's keystore and usable only after your fingerprint, face or screen lock.
- **Your account's password and authenticator code**, needed on the panel to pair a phone at all.
- **Cloudflare Access**, where the panel sits behind it, turning away anyone without its token (planned for prod: [TODO.md](TODO.md) item 6).

---

## Questions

<details><summary><b>Is it free?</b></summary>

Yes, for personal and non-commercial use, under the
[PayBack License (PBL) v2.1](LICENSE). Commercial use needs a revenue-share
agreement.

</details>

<details><summary><b>Do I need an account?</b></summary>

You need a renar server and an account on its admin panel with the admin or
moderator role. The app pairs with that account.

</details>

<details><summary><b>Which phones does it run on?</b></summary>

Android 9 or newer, with a screen lock. On Android 9 and 10 the unlock is
fingerprint or face only; from Android 11 the screen lock works too.

</details>

<details><summary><b>Does it replace the panel in the browser?</b></summary>

No, it shows the same panel, and everything works from the phone. You need a
browser to pair your first phone, and to save recovery codes to a file or print
them (the app copies them).

</details>

<details><summary><b>How do I update it?</b></summary>

The app offers new versions itself (**About › Check now** looks right away).
Builds made from source never update themselves.

</details>

<details><summary><b>It says the certificate isn't trusted.</b></summary>

The server's HTTPS certificate isn't valid for this phone; the app never lets
you skip it. Fix the certificate on the server, then press **Try again**. More in
the user guide's [Troubleshooting](docs/user-guide.md#troubleshooting).

</details>

<details><summary><b>What does the name mean?</b></summary>

It is renar's admin app: renar is the server it manages.

</details>

<details><summary><b>How do I report a problem?</b></summary>

See [Reporting Bugs](CONTRIBUTING.md#reporting-bugs) and open an issue on
[GitHub](https://github.com/Ran-n/renar-admin/issues),
[GitLab](https://gitlab.com/Ran-n/renar-admin/-/issues) or
[Codeberg](https://codeberg.org/Ran-n/renar-admin/issues).

</details>

---

## Run from source

You need [JDK 21](https://adoptium.net/) and the
[Android SDK](https://developer.android.com/studio#command-line-tools-only)
(platform 36); write its folder in `local.properties` as `sdk.dir=...`.

```sh
git clone https://github.com/Ran-n/renar-admin.git
cd renar-admin
./gradlew installDebug
```

**Test it:** `./gradlew build` (lint, style, size checks and unit tests), then
`./gradlew connectedDebugAndroidTest` with an emulator running.

**Build it:** `./gradlew assembleRelease`. A release for the forges is signed
with `packaging/android/sign-release.sh` (see the [development guide](docs/development.md#releases)).

The [development guide](docs/development.md) covers the layout, the tests,
the release keys and releases.

---

## Contributing

Contributions are welcome; [CONTRIBUTING.md](CONTRIBUTING.md) explains how.
Contributors are recorded in [CONTRIBUTORS](CONTRIBUTORS), which is also the
license's revenue-share record.

---

## Technical details

| Document | What's in it |
|---|---|
| [User guide](docs/user-guide.md) | Every screen, every message, troubleshooting |
| [Development guide](docs/development.md) | Layout, building, tests, release keys, releases |
| [Design decisions](docs/design-decisions.md) | Why the app is built the way it is |
| [TODO.md](TODO.md) and [BACKLOG.md](BACKLOG.md) | Planned work, and ideas not yet scheduled |
| [CONTRIBUTING.md](CONTRIBUTING.md) | How to contribute |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each version |
| [CONTRIBUTORS](CONTRIBUTORS) | Who owns what |

**Built with** Kotlin, Jetpack Compose, the Android Keystore and biometric
prompt, CameraX with ML Kit's bundled barcode scanner, OkHttp and
BouncyCastle.

**Credits:** the badges in `assets/badges/` were made with [shields.io](https://shields.io), the forge logos on them come from [Simple Icons](https://simpleicons.org) (CC0); every other asset is the project's own.

---

## License

[PayBack License (PBL) v2.1](LICENSE): free for personal and non-commercial use; commercial use shares revenue with the project's owners.

---

<div align="center">

<a href="https://breren.com"><img src="assets/breren-logo.svg" alt="Breren logo" width="56"></a>

Made by **[Breren](https://breren.com)**

</div>
