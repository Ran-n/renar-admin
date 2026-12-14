<!--
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 10:18:08.663183
+ Revised: 	2026/12/14 20:44:03.405546
-->

# Design decisions

[README](../README.md) · [User guide](user-guide.md) · [Development guide](development.md) · **Design decisions**

Why renar admin is built the way it is. Each entry: the decision, then why.

## Modules

The approved Kotlin + Android layout: Gradle modules `app`, `model`,
`platform`, `ui`, plus `tools/sign`, with the build conventions in
`build-logic`.

- `model` is pure Kotlin/JVM: the domain types, the rules (link policy,
  lock timing, pairing data, the signed bytes, version comparison, update
  checks) and the interfaces (`DeviceKeys`, `PanelApi`, `UpdateSource`,
  `AppInstaller`…) that `platform` implements. Every rule is tested on the
  JVM, without an emulator.
- `platform` is Android: Keystore, biometric prompt, OkHttp, the web view,
  CameraX with ML Kit, PackageInstaller, encrypted storage.
- `ui` is Compose screens that take state and actions; it never touches
  `platform`.
- `app` is the composition root (`AdminContainer`) and the activity. Only it
  knows every concrete type; tests swap parts through `ContainerConfig`.
- `tools/sign` is the release signing tool, the skeleton's `tools` layer. It
  shares `model`'s signature and naming code, so a release and the app's
  check can't drift.

## The panel in a web view, not native pages

The panel's pages already work at phone width; rebuilding them would double
every change. The app adds what a browser can't: the saved sign-in with a
hardware key. The web view runs JavaScript (the panel needs it) with file
access, content access and mixed content off, and no JavaScript bridge.

## Sign-in with a phone key

Pairing gives the server the phone's P-256 public key. Each sign-in asks for
a challenge and signs `renar-admin-phone\0<Host>\0<device id>\0<challenge>`
(renar-backend `users/admin_devices.py`). The host is signed so a fake
server can't relay a challenge to the real one. The key is made in the
Android Keystore (StrongBox when the phone has it), needs an unlock for every
use, and Android invalidates it when a new fingerprint is enrolled.

- Android 11 and up: fingerprint, face or the screen lock
  (`AUTH_BIOMETRIC_STRONG | AUTH_DEVICE_CREDENTIAL`, valid for one use).
- Android 9 and 10 can't tie a per-use key to the screen lock, so only
  biometrics unlock there (`BACKLOG.md` B2).

## Locking

More than 5 minutes in the background locks the app (measured on the
monotonic clock, so changing the phone's time can't skip it). **Close**
locks at once, and the next open always asks to unlock, however soon:
Android usually keeps the process after the window closes, so a closed
window is counted as a lock (`LockPolicy.closed`). A lock clears
the session cookie; unlocking signs in again and returns to the same page.
At every start the cookies are cleared too, so no session survives the
process.

## Several servers

Each paired server has its own key (alias per server). The bar at the top
shows which one is open, green for production and amber for development,
with the server's name, so a change never lands on the wrong one.

## Storage

The server list is in `noBackupFilesDir/servers.bin`, encrypted with
AES-GCM under a Keystore key. Backups are off (`allowBackup="false"`,
data extraction rules exclude everything). `FLAG_SECURE` keeps the screen
out of screenshots and the recent-apps preview.

## Network

- Release builds talk HTTPS only, with the system's certificate authorities;
  a certificate error is never skipped, in OkHttp or in the web view.
- Debug builds also allow plain HTTP to `10.0.2.2`, `localhost` and
  `127.0.0.1` (the dev backend on the computer and the emulator tests).
- Panel downloads follow the same rule before reaching Android's download
  manager (which ignores the network security config): HTTPS only in
  release builds; `blob:`, `data:` and other schemes are refused with a
  message, and only the scheme is logged.
- Cloudflare Access service-token headers go only to the paired server, and
  only on the app's own calls, its top-level page loads and the downloads it
  hands to Android's download manager. The page's own
  requests then rely on the `CF_Authorization` cookie Access returns, which
  it doesn't in strict service-token mode (on for every organization created
  since 2026-10-05): until TODO item 6, the panel can't sit behind Access in
  strict mode.
- Redirects aren't followed on the phone routes; they never redirect.
- No network, server down and certificate errors each have their own
  message, so the person knows what to fix.

## Logging

Records are structured (an event name and key=value fields) and go to
logcat through `AndroidLogSink`: DEBUG and up in debug builds, INFO and up
in release builds. Since logcat can be read over USB debugging, no field
ever holds a secret: no pairing code, challenge, signature, cookie,
Cloudflare token or the panel's admin path. A server is logged by its
origin (`https://host`) only. `AccessControllerTest` checks the log of a
whole pairing, sign-in, lock and unlock for each of these.

## Links

Only the paired server's `ADMIN_PATH` opens inside. Its login page means the
session ended (the app signs in again and comes back). Other `http(s)` links
open in the browser; `javascript:`, `file:`, `intent:` and the like open
nowhere. Downloads go through Android's download manager with the session
cookie; `blob:` and `data:` links aren't supported (`BACKLOG.md` B1).

## A public repository

The code is public so anyone can check what the app does. Nothing about a
server is in it: the address, `ADMIN_PATH` and any Cloudflare Access token
reach the phone only in the pairing QR code, and are kept encrypted on the
phone. `PublicSourceTest` reads the repository and the release APK and
fails on a host name that isn't a forge, documentation or a reserved
example, a subdomain of breren.com, a public IP address, a token or key
shape, or the building account's name. It skips build output, tool caches
and the git folder (`SKIPPED_FOLDERS`), and the `.git` file a linked
worktree has, which names this computer's path. CI keeps the Gradle home
outside the checkout: with `GRADLE_USER_HOME` inside it, the scan read
Gradle's caches and failed the GitLab release-build of v0.1.2 and v0.1.3
(v0.1.0 failed earlier with exit 126, v0.1.1 on the CI account's name);
v0.1.4 was the first green tag. Security rests on the phone's
hardware key, the account's password and authenticator code (needed to
pair), and, where the panel sits behind it, Cloudflare Access
(not prod yet: TODO item 6); none of them is in the
code.

## Updates from GitHub and GitLab

The app asks both forges at the same time, on every screen: a minute after
it opens, then whenever a check is due while it stays open (24 hours after
the last successful check, an hour after a failure; looked at every hour,
stopped when the app is closed), and from **About › Check now**: GitHub's `releases/latest` and GitLab's `releases/permalink/latest`
for `Ran-n/renar-admin`. The newest version either offers wins; a tie goes
to GitHub; a forge that fails is ignored while the other answers, and only
when both fail does the check fail, naming each reason. Requests carry only
the URL, `Accept` and `User-Agent: renar-admin/<version>`: no cookie, no
Cloudflare header, no identifier. A release counts only with its APK, `.b3`
and `.minisig`; a newer release missing one of them (still being uploaded)
shows "renar admin X is out, but has no build for this phone yet", never
"up to date", and offers nothing.

- An offer is shown only when its version is newer than the running one;
  older or equal is never offered.
- The `.minisig` is checked against the two built-in keys (minisign's
  prehashed format, a trusted comment naming the version, the file name and
  its BLAKE3), and the BLAKE3 of the download is checked against the `.b3`
  and the signature, before Android's installer is shown.
- A build from source never updates itself.
- Android installs through a PackageInstaller session; it checks the APK is
  signed with the same certificate. After the update, Android's own "Open"
  button starts the new version.

## Release keys

Two minisign keys: the signing key (also GPG-encrypted in `~/.release-keys`
for unattended signing) and a backup key kept only in the owner's KeePass,
for replacing the first. The Android signing keystore is a PKCS12 file in
`~/.release-keys`, its password GPG-encrypted. No key goes to CI or a forge.

## Releases

A tag `vX.Y.Z` runs the release workflow: checks, tests, the unsigned
release APK, its build provenance and a draft release (GitHub). GitLab has
no drafts, so its job keeps the APK as an artifact. The maintainer signs on
the dev PC (`packaging/android/sign-release.sh`, with the APK from the
draft) and attaches the signed APK, `.b3` and `.minisig` everywhere. The APK
is its own installer, so there is one asset:
`renar-admin-<version>-android-universal-portable.apk`.

## Tests against a fake panel

The emulator tests run against a MockWebServer that implements the phone
routes the backend's way (signature checked with the request's Host), not
the backend itself: the backend's own suite covers its side, and the app's
tests must run without a database. The signed bytes are checked against the
backend's test vectors in `model`. Updates are tested against fake GitHub and
GitLab answers on the emulator (`FakeForges`), so no test reaches the internet.

## Quality numbers

ktlint (`ktlint_official`, 120 columns) and detekt with the clean-code
numbers: functions 40 lines, parameters 4 (constructors too; the few over
it carry `@Suppress` with its reason beside it), nesting 3, complexity 10,
files 500 lines (`sourceSizeCheck`), and 20 functions per file, class or
object (detekt's own default is 11, kept for interfaces and enums; Android's
framework classes and the ports here need more). detekt also refuses unused
imports: ktlint 1.7.1 let five through in one file. Every compiler and lint
warning is an error.

## The app icon

The icon is a safe seen from the front: stone-coloured body and door on a slate tile, two hinges, two feet, a
three-spoke handle on the right and, on the left, a combination dial whose face is the Renar mark (see
renar-frontend `docs/name-and-mark.md`). The admin app is the one that keeps and opens the vault where the
records are held, so the mark sits in it as the dial. The mark keeps everything that carries its meaning: both
rings, the line's fine end in the gap between them and the bronze point, in Renar's reversed colours. Two
size adjustments are made for a dial a few millimetres wide: the rings are drawn heavier and more opaque than in
Renar's own icon so they hold at launcher size, and the launcher layers use the line simplified to 86 points
(at most 1.83 units off in the mark's 512-unit box, about 0.08 dp on screen), because Android Lint refuses
vector paths over 800 characters. The README SVG keeps the full 703-point line. Around the mark the dial has what
makes it read as a real dial without explanation: 60 graduation marks (every fifth longer), a knob lit from the
top left and a fixed index mark on the door above it. The dial sits off-centre with the handle beside it because a
big centred round dial on a box with feet reads as a washing machine, and a contrasting frame round a dark door
reads as an old TV; the body and door are tone on tone (the door is a fine groove) for the same reason.

`assets/renar-admin-icon.svg` (README) and the launcher's `ic_launcher_foreground.xml` (colour) and
`ic_launcher_monochrome.xml` (Android 13 themed icons: one colour, the body as an outline so the dial stays
visible) share one geometry in a 512-unit box. The launcher layers scale it into the adaptive icon's 66 dp safe
zone on the slate `launcher_background` (#17191A). Changing the icon means changing all three the same way;
`LauncherIconTest` checks the layers, their placement, the tile colour and that every shape matches except the
mark's line, which the launcher layers carry with fewer points.
