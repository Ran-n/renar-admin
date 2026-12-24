<!--
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 10:18:08.396243
+ Revised: 	2026/12/24 09:41:01.148046
-->

# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- The development guide says to pin the device tests to an emulator when a phone is also plugged in
- `packaging/ci/ci.sh` holds every check: it runs before each push to `main`, and GitHub runs it for pull requests (`check.yml`) and releases

### Security
- The GitHub workflows name each action by its full commit instead of a tag its owner can move, and `WorkflowPinTest` keeps it so
- The GitHub workflows use the actions' current releases, because `setup-java` v4 no longer gets updates

### Removed
- The GitLab pipeline, which built each tag a second time
- renar admin is on GitHub and GitLab only: About, the README and the guides no longer link Codeberg, and new versions no longer go there

## [0.2.1] - 2026-12-23

### Changed
- The license is now PBL v2.1; earlier releases stay under v2.0
- The guide says the whole panel works from the phone, pairing another phone included (needs the server's next version, after 0.29.1)
- The test that keeps server names and secrets out of the repository skips PNG data embedded in the README's screenshots, as it already skipped PNG files

### Added
- The README shows the app's screens, in light or dark like the reader's page, and the latest version
- The development guide says how to finish a release when GitLab CI or Codeberg runs out of room

## [0.2.0] - 2026-12-14

### Added
- A new app icon: a safe whose combination dial is the Renar mark, with a one-colour version for Android's themed icons
- Before any server is paired, the welcome screen links to About, so Check now and the licence are reachable

### Changed
- The update banner stays visible on About and the licence, so an update started from About shows its progress, Cancel and outcome there
- A file the app can't download now says to download it from the panel in a browser

### Fixed
- A pairing code read just before Cancel no longer starts a pairing
- A pairing code with an impossible port, or with characters a Cloudflare token can't hold, is refused as not a pairing code instead of failing as an app error
- Pairing the same server written with a trailing dot no longer adds it twice
- A Cloudflare secret or admin path can no longer reach the log when the saved server list is unreadable or a code is malformed
- Long phone names are cut without breaking an emoji
- Switching or forgetting a server at the moment the list is saved no longer deletes the key of a saved server, leaves an unused key behind, or rolls the list back
- A stable update is offered even when the other forge has a newer pre-release this copy doesn't take
- Cancelling an update right after its signature check no longer starts the download, and a failed download or install leaves no partial file or staged install behind
- About's Install update is hidden while an update downloads or installs
- The GitLab release build keeps its Gradle home outside the checkout, so the public-source test no longer scans Gradle's caches and fails a tag (v0.1.2 and v0.1.3 failed that way)

## [0.1.5] - 2026-12-09

### Fixed
- An update that fails in an unexpected way (a full phone, an odd release address) shows a failure banner instead of closing the app
- Checking for updates while one downloads no longer stops it or leaves the download banner stuck, and a second tap on Update doesn't start a second download
- A refused or failed download closes its connection
- If the panel's web page engine crashes, the app shows a problem with Try again instead of closing, whenever it crashes
- Opening About or the licence and coming back keeps the panel page as it was, instead of loading an older page and losing what was typed
- When the panel can't be reached on the locked or welcome screen, the server bar is still there to switch to another server, forget this one or pair a new one; "Lock now" shows only while the panel is open
- A camera refused for good no longer leaves the scan screen with an Allow button that does nothing: it says the camera is turned off and opens the app's settings, and allowing it there takes effect on return
- A fingerprint or face sensor that is busy for a moment says so with Try again, instead of asking to set up a screen lock; a key Android invalidates while signing asks to pair again instead of reporting an app failure
- A pairing left before the panel answers, or one that can't be saved, no longer leaves an unused key in the phone's key store
- A session cookie the phone refuses now shows a problem with Try again, instead of signing in again and again
- The log names a server by its address only, never by the panel's admin path
- Two quick changes to the server list (switch, then forget) can no longer write the saved list at the same time and corrupt it
- If the panel keeps sending the phone back to its login page right after signing in, the app stops with a problem and Try again instead of asking for the fingerprint over and over
- A failure the app didn't expect while signing in or pairing shows a problem with Try again instead of closing the app
- Locking, forgetting a server or switching also clears the panel pages' web storage and cache, so nothing of one session stays on the phone for the next
- Before pairing, a problem's button says Scan again and opens the camera, instead of a Try again that did the same
- A form on a panel page that posts to another site opens the browser instead of loading that site inside the app, and a link like admin/../other is judged by where it really leads
- Once an update is downloaded and proven, its banner says it is installing and to confirm in Android's window, instead of a download at 100 % with a Cancel that no longer stopped anything
- A failed install says why in your language (cancelled, no space, clashes with the installed app, …) instead of Android's own English message
- An update Android won't start installing shows a failure banner instead of an Installing banner that never ends
- An upload field that takes one file opens a picker for one file, and a field that accepts extensions like .pdf shows those files instead of graying them out
- The update button says Install update instead of Update and restart: Android closes the app to replace it, and Open in its window brings it back
- About links the releases on GitLab and Codeberg too
- Leaving the scan screen right after opening it no longer freezes the app while the camera starts, and a frame still being read can't fail as the camera stops
- A panel file offered over plain HTTP is no longer downloaded in release builds, and a refused download (not HTTPS, or made by the page itself) says why instead of doing nothing
- Closing the app and opening it again within 5 minutes asks for the fingerprint again, as the guide says, instead of reopening the panel unlocked
- After a Check now that fails, the update banner's Install update and Skip this version still work on the version found before
- A forge that fails in an unexpected way no longer hides the update the other forge offers
- A newer release whose files aren't all uploaded yet shows "renar admin X is out, but has no build for this phone yet" instead of "up to date"
- Closing the app during an update download stops it and deletes the partial file, and Android's install window never opens after the app was closed
- Automatic update checks run a minute after the app opens and then once a day while it stays open, instead of only when its window is created
- A download on a phone with Android's Download Manager turned off says so instead of failing silently
- A panel link no app on the phone can open shows a short message instead of doing nothing
- Android's install window opens only while the app is on screen (it waits if the app is in the background), and an install nobody confirms within 15 minutes fails with a message instead of leaving Installing up for good
- Closing the app after approving an update in Android's window no longer cancels that install; only a confirmation not shown yet is dropped, and the banner then offers the newest version found (none when no newer version is known)
- About's Install update stays available after a failed Check now, as the banner's does
- After an update is cancelled or the app closed mid-install, the banner offers the version its buttons install (the newest one found), and closing the app while an install's files are still being prepared stops it before Android is asked

### Changed
- About's screenshots cover the whole screen down to its last link, so a link that goes missing from the bottom of About is caught

## [0.1.4] - 2026-12-08

### Fixed

- The GitLab release job passes its public-source check (it read GitLab's Gradle cache inside the checkout)
- `sign-release.sh` finds the Android SDK from `local.properties` without `ANDROID_HOME`
- The README's badges show every time: they are files in `assets/badges/` instead of shields.io images fetched through GitHub's image proxy, which timed out now and then and left some of them broken
- Opening the camera to pair the phone no longer closes the app in release builds: the release shrinker removed parts of the barcode scanner (ML Kit) it needs, and the build now keeps them
- When the camera can't start, the pairing screen says so and offers "Try again" instead of closing the app

## [0.1.3] - 2026-12-02

### Fixed

- The release workflows find the release notes in CHANGELOG.md (0.1.2's runs stopped there, so 0.1.2 has no release either)

## [0.1.2] - 2026-12-02

### Fixed

- The release workflows pass their public-source check (the CI account's name is a common word in the build files), so 0.1.1 has no release either

## [0.1.1] - 2026-12-02

### Fixed

- The release workflows can run the build scripts (they were committed without the executable bit, so 0.1.0 has no release)

## [0.1.0] - 2026-12-02

### Added

- Pair the phone with a renar server by scanning the code on the panel's **Phones** page; the phone makes its own key, kept in the phone's secure hardware
- Open the panel with a fingerprint, face or the phone's screen lock; when the 8-hour session ends the app asks again and returns to the same page
- The app locks after more than 5 minutes in the background, and locking signs the panel out
- Several servers (prod and dev) with a switch at the top, coloured by kind so dev never looks like prod
- A removed phone, or a key Android invalidated after a new fingerprint, says so and offers to pair again
- Separate messages, each with **Try again**, for no network, server down and certificate errors; a certificate error can't be skipped
- Only the paired server's admin pages open inside the app; every other link opens in the browser. File upload and downloads work
- **Back** goes to the previous page, then asks before closing
- Light and dark follow the phone; English and Spanish
- The screen is kept out of screenshots and the recent-apps preview, and nothing goes into Android backups
- **About** with name, version and build, author, Breren, license and links
- Updates from GitHub and GitLab, asked at once (the newest wins): a newer version is offered on every screen, its signature and BLAKE3 checksum are checked before Android's installer is shown, and an older version is never offered
- The source is public; nothing about a server is in the code or the APK (the pairing QR code carries it), and a test keeps it that way
- `renar-admin-sign`, the release signing tool (minisign-format signatures, BLAKE3 checksums, release file names)
