<!--
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 10:18:08.589686
+ Revised: 	2026/12/08 19:49:08.839806
-->

# TODO

The planned work: everything here blocks the first release (1.0). Each item
is self-contained: reading it alone is enough to implement it fully, without
asking anything. Work top to bottom unless an item says otherwise.

Every item here blocks 1.0 and carries the tag line `[Blocking for 1.0]`, or
`[Pending manual review]` when its code is done and tested and only a
one-time human action is left (safeguarding a credential, checking on a
real phone). "1.0" means the next major version bump (first stable
release), not the next minor/patch. Anything that doesn't block 1.0 lives
in `BACKLOG.md` as a light `B<n>` item and is promoted here when it is
planned. Done or dropped items are deleted, never marked done: history
lives in git, `CHANGELOG.md` and `docs/design-decisions.md`.

| To do | Backlog |
|:-----:|:-------:|
| **6** | **2** |

Next item number: 9

## Index

- [1. Back up the release keys to KeePass and delete the plain copies](#1-back-up-the-release-keys-to-keepass-and-delete-the-plain-copies)
- [3. Check the app on a real phone against dev and prod](#3-check-the-app-on-a-real-phone-against-dev-and-prod)
- [4. Publish the first release and update a phone from N to N+1](#4-publish-the-first-release-and-update-a-phone-from-n-to-n1)
- [6. Make the panel work behind Cloudflare Access in strict mode](#6-make-the-panel-work-behind-cloudflare-access-in-strict-mode)
- [7. Screenshot every screen and state, and renew the About baselines](#7-screenshot-every-screen-and-state-and-renew-the-about-baselines)
- [8. Check every push and merge request in CI, with pinned actions](#8-check-every-push-and-merge-request-in-ci-with-pinned-actions)

## Adding an item

- Write for someone who has never seen the conversation: what happens today,
  what should happen instead, and why each non-obvious decision was made.
- Be concrete: real file paths, names, sizes, colours, keys. No open "maybe";
  if the implementer must choose, say how to choose and how to check.
- Use the template below. Implementation is a numbered list of steps in the
  order to do them; Done when is a checklist.
- Number it with "Next item number" above, then increase that number.
- File order is priority: the first item is the next one to do.
- Numbers ascend in file order. Deleting leaves a gap; when adding at the top
  or moving an item breaks the order, renumber every item in file order (from
  the lowest number in use) and update every reference to them.
- Keep the Index in file order: one `- [<n>. title](#anchor)` line per item;
  update it whenever an item is added, retitled, moved or deleted.
- Keep the count table above the Index equal to the items here and in
  `BACKLOG.md`, in both files; update it whenever an item is added, deleted,
  promoted or parked.
- Screenshots go in `docs/todo/<n>-<slug>.png`, linked from the item.
- Split anything bigger than one sitting into items that ship alone.

## Implementing an item

1. Read the whole item and every file it names; check `git status` first.
2. If the code has drifted from the item, adapt and note it; if the item
   contradicts a newer decision, ask before building.
3. Do the Implementation steps in order.
4. Write the listed tests, plus any others the change needs.
5. Lint, format, update file headers and run every test group until clean
   (`./gradlew build`, then `./gradlew connectedDebugAndroidTest` on an
   emulator).
6. For visible changes, run the app and check it in the states the item names.
7. Update the listed docs; write the changelog line when committing.
8. Tick every Done when line, with evidence.
9. Delete the item, its Index line and its screenshots; add follow-up work as
   new items (here if it's planned, in `BACKLOG.md` if not).

## Template

```markdown
## <n>. <short imperative title>

**Why:** what happens today and what is wrong with it.
**Goal:** the result, as the user will see it.

### Behaviour
- One bullet per case, edge cases included.

### Out of scope
- What this item deliberately doesn't change.

### Implementation
1. `<path>`: what changes and why.

### Tests
- `<test file>`: each case and what it proves.

### Docs
- `<doc file>`: what to change. Changelog: "<line>".

### Done when
- [ ] Checkable result.
```

---

## 1. Back up the release keys to KeePass and delete the plain copies

`[Pending manual review]`

**Copies for the backup (2026-12-02):** every renar key still waiting for KeePass is also in `~/Desktop/claudeshareme/renar-release-keys/` (admin, backend and frontend minisign keys, the admin keystore and its `.pass.gpg`). After saving them in KeePass, delete that folder as well (`shred -u ~/Desktop/claudeshareme/renar-release-keys/*`, then remove the folder).

**Why:** the two minisign keys and the Android signing keystore were made on
the dev PC in `~/.release-keys`. The minisign signing key is also there
GPG-encrypted (for unattended signing), and the keystore's password only
GPG-encrypted, but the plain minisign files stay until a backup exists.
Losing the Android keystore means no update can ever replace an installed
copy; losing both minisign keys means installed copies refuse every update.
**Goal:** every key has a copy in the owner's KeePass, and no secret is left
in a plain file.

### Behaviour
- KeePass holds four entries, each with the file attached:
  `renar-admin-release-signing.key` (minisign, key id `66216bf3230ae11f`),
  `renar-admin-release-backup.key` (minisign, key id `f63affbae8b1a6e9`),
  `renar-admin-android-release.p12` (alias `renar-admin`, certificate
  SHA-256 `48:BA:83:F6:D3:10:9E:C3:C1:5E:0B:CC:31:E7:DD:19:A6:FE:0A:18:70:F9:95:0D:DC:C0:BE:D4:A6:48:53:71`)
  and its password (decrypt with
  `gpg -d ~/.release-keys/renar-admin-android-release.pass.gpg`; the same
  password opens the store and the key).
- The backup minisign key lives **only** in KeePass afterwards.

### Out of scope
- Rotating any key.

### Implementation
1. Attach the four files and the password to KeePass entries, save and
   close KeePass, reopen it and check each attachment opens.
2. Check the encrypted signing key still decrypts:
   `gpg -d ~/.release-keys/renar-admin-release-signing.key.gpg | wc -c`.
3. Delete the plain minisign keys:
   `shred -u ~/.release-keys/renar-admin-release-signing.key ~/.release-keys/renar-admin-release-backup.key`
   (on Windows without `shred`, `cipher /w` the folder after deleting them).
4. Keep `renar-admin-android-release.p12` and
   `renar-admin-android-release.pass.gpg` (the release script needs them).

### Done when
- [ ] KeePass holds all four entries and opens each.
- [ ] `ls ~/.release-keys/renar-admin-*` shows only `.key.gpg`, `.p12` and `.pass.gpg` files.

## 3. Check the app on a real phone against dev and prod

`[Pending manual review]`

**Why:** the emulator has no real fingerprint sensor or StrongBox and can't
reach prod's Cloudflare Access; item 52's Done-when needs a real phone.
**Goal:** the app works on the owner's phone with both servers.

### Implementation
1. Install the debug build: `./gradlew installDebug` with the phone on USB.
2. On dev (`https://<dev-host>:<port>`): on the panel's **Phones** page,
   pair, close the app, open it with the fingerprint, change a setting.
3. On prod: pair, check the switch shows prod in its own colour. Behind
   Cloudflare Access this needs item 6 first.
4. Leave the app for more than 5 minutes: it asks for the fingerprint again.
5. Enrol a new fingerprint in Android's settings: the app asks to pair again.
6. Remove the phone on the panel's **Phones** page: the app says "This phone
   was removed. Pair it again".

### Done when
- [ ] Every step above behaves as written.

## 4. Publish the first release and update a phone from N to N+1

`[Pending manual review]`

**Why:** the app looks for updates on GitHub and GitLab; until a release
is published there, no phone can update itself.
**Goal:** a tag gives a signed APK with `.b3` and `.minisig`, the server
offers it, and the phone installs it itself.

### Implementation
1. Bump `renarAdminVersion` in `gradle.properties`, promote the changelog's
   `[Unreleased]`, commit, tag `v<version>` and push the tag (the forges'
   CI makes a draft release with the unsigned APK and its attestation).
2. On the dev PC, from the tag's checkout:
   `packaging/android/sign-release.sh` (signs the APK with the release
   keystore, writes `dist/renar-admin-<version>-android-universal-portable.apk`
   with its `.b3` and `.minisig`; asks for the GPG passphrase).
3. Attach the three files to each forge's draft release and publish it.
4. Install version N on the phone, publish N+1, open **About ›
   Check now**, update.

### Done when
- [ ] The phone updates itself from N to N+1.
- [ ] The release is on the three forges with its `.b3` and `.minisig`.

## 6. Make the panel work behind Cloudflare Access in strict mode

**Why:** the app sends the Cloudflare Access service-token headers
(`CF-Access-Client-Id`, `CF-Access-Client-Secret`) on its own OkHttp calls
and on top-level page loads only (`PanelWebViewClient.openInside`,
`PanelBridge` `loadUrl(url, headers)`). The panel's styles, scripts, `fetch`
calls and form posts go out without them. That works only if Access answers
the first request with a `CF_Authorization` cookie. Cloudflare's docs
(https://developers.cloudflare.com/cloudflare-one/identity/service-tokens/,
read 2026-12-08) say that with *strict service token authentication*
"Access does not return a `CF_Authorization` cookie" and "Subsequent requests
should continue to use service token headers". They also say organizations
created on or after 2026-10-05 have it on and can't turn it off, and they
recommend it for older ones. So behind Access, the panel page loads bare:
no styles, no scripts, and every form post refused. A web view can't add
headers to POSTs or sub-resources, so this can't be patched in the current
design. Prod isn't behind Access yet, so nothing is broken today; this blocks
putting it there (item 3's prod step).
**Goal:** with prod behind Cloudflare Access (strict mode), the paired phone
opens the full panel and every action on it works; a stranger without the
phone's credential is still turned away by Cloudflare.

### Behaviour
- Every request the web view makes to the paired server (page, CSS, JS,
  images, `fetch`, form `POST`, downloads) passes Access.
- Requests to any other host never carry the credential.
- A phone that isn't paired (or was removed) is refused by Cloudflare before
  the panel.

### Out of scope
- The panel's own sign-in (device key and session cookie) doesn't change.

### Implementation
1. Choose the mechanism, in this order, and write the choice with its
   reason in `docs/design-decisions.md`:
   - **Client certificate (mTLS)**, if Cloudflare's official docs show it
     works on the account's plan for an Access application or a zone WAF rule
     (`cf.tls_client_auth.cert_verified`). TLS carries it on every request,
     POSTs included. The web view answers `onReceivedClientCertRequest` with
     a key made in the Keystore at pairing, and its certificate is issued by
     the account's Cloudflare client CA. Check the plan with the docs
     (https://developers.cloudflare.com/ssl/client-certificates/ and the
     Access mTLS page), not from memory.
   - Otherwise **intercept GETs**: `shouldInterceptRequest` fetches the
     paired server's GET sub-resources through OkHttp with the headers and
     the session cookie. Form posts on the panel then move to `fetch` calls
     the app can carry, or Access gets a narrow Bypass rule for the panel's
     POST routes (they still need the session). Write down why each route is
     safe.
2. Implement the chosen mechanism in `platform/.../panel/` and the pairing
   flow (backend TODO for any new pairing field, such as the certificate
   request, in renar-backend).
3. Update the Cloudflare setup steps in renar-backend's deployment docs.

### Tests
- Instrumented: a fake panel that refuses any request without the
  credential serves a page with CSS, a script, a `fetch` and a form post;
  all of them succeed from the app.
- Instrumented: a link to another host gets no credential.

### Docs
- `docs/design-decisions.md` (Network): the mechanism and why; drop "only on
  top-level page loads". README "Open source, and still safe": what Access
  checks. Changelog: "The panel works behind Cloudflare Access with strict
  service tokens".

### Done when
- [ ] The two instrumented tests pass.
- [ ] Item 3's prod step passes on a real phone with prod behind Access.

## 7. Screenshot every screen and state, and renew the About baselines

[Blocking for 1.0]

**Why:** `app/src/androidTest/kotlin/com/breren/renar/admin/app/ScreenshotTest.kt`
covers seven screens (welcome, pairing refused, camera failed, camera
blocked, phone removed, locked with the server bar, About). The rest are
never drawn in a test, so a broken layout, a clipped Spanish string or an
unreadable dark colour on them goes unnoticed. The About baselines are also
out of date: About now has two more links (Releases on GitLab, Releases on
Codeberg), so `about-*.png` no longer match and `ScreenshotTest.about` fails
until they are renewed.
**Goal:** every screen and banner state has a reviewed baseline in English
and Spanish, light and dark, and the whole `ScreenshotTest` passes.

### Behaviour
- New cases, each through `everyLook(name) { … }` as the existing ones:
  `locked` (`LockedScreen` with no problem: the Unlock button),
  `busy` (`BusyScreen` with the unlocking message),
  `update-offer`, `update-downloading` (percent 42), `update-installing`,
  `update-failed` (`UpdateFailure.Install(InstallReason.NO_SPACE)`): each
  `UpdateBannerBar` above an empty `Box`,
  `license` (`LicenseScreen` with the first 40 lines of `LICENSE`),
  `close-dialog` (the "Close renar admin?" dialog: `CloseDialog` is private
  in `ui/.../workspace/AdminScreen.kt`, so draw `AdminScreen` with
  `AdminScreenState(askingToClose = true)` on the locked state),
  `welcome-scan-again` (`WelcomeScreen(Problem.SERVER_DOWN)`: the button reads Scan again).

### Out of scope
- The panel web view itself (its pages are the backend's).

### Implementation
1. `ScreenshotTest.kt`: add the cases above.
2. Run `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.breren.renar.admin.app.ScreenshotTest`
   on the `generic_phone_api34` emulator (docs/development.md, "Screenshots").
3. Review every capture in
   `app/build/outputs/connected_android_test_additional_output/`: nothing
   clipped, both languages fit, dark text readable. Copy the reviewed ones,
   `about-*` included, into `app/src/androidTest/assets/screenshots/`.

### Tests
- `ScreenshotTest`: every case above, four looks each.

### Docs
- `docs/development.md`: the Screenshots row of the test table lists every
  screen. No changelog line (tests only).

### Done when
- [ ] `ScreenshotTest` passes on `generic_phone_api34`, the About cases included.
- [ ] Every new baseline was looked at before it was added.

## 8. Check every push and merge request in CI, with pinned actions

[Blocking for 1.0]

**Why:** CI runs only on a `v*` tag (`.github/workflows/release.yml`,
`.gitlab-ci.yml`), so a push to `main` or a merge request that breaks the
build, lint or a test is found only when a release is tagged. The GitHub
workflow also names its actions by a moving tag (`actions/checkout@v4`,
`actions/setup-java@v4`, `actions/attest-build-provenance@v2`,
`actions/upload-artifact@v4`, `actions/download-artifact@v4`): whoever
controls those tags controls code that runs with the release job's
`id-token: write` and `attestations: write`.
**Goal:** every push and merge request on GitHub and GitLab runs the same
checks and JVM tests as a release; every action is pinned to a full commit
SHA with its version in a comment.

### Behaviour
- A push to any branch and every pull/merge request runs `./gradlew --no-daemon build`
  (ktlint, detekt, source size, Android lint, every JVM test).
- No signing, no APK upload, no release on those runs; tags keep the release jobs as today.
- Codeberg gets no CI (its runners are FLOSS-only and time-limited).

### Out of scope
- Instrumented tests in CI (they need an emulator with a screen lock).
- Changing the release jobs beyond the pinning.

### Implementation
1. `.github/workflows/check.yml`: `on: push` (branches `**`) and
   `pull_request`; `permissions: contents: read`; one job on
   `ubuntu-24.04`: checkout, setup-java (temurin 21, gradle cache),
   `./gradlew --no-daemon build`.
2. `.github/workflows/release.yml` and `check.yml`: replace every `uses: x@vN`
   by `uses: x@<40-char SHA> # vN.M.K`, the SHA of the release the tag points
   to today (`gh api repos/actions/checkout/git/ref/tags/v4.2.2` and so on;
   follow an annotated tag to its commit).
3. `.gitlab-ci.yml`: a `check` job on the same image with
   `rules: - if: $CI_PIPELINE_SOURCE == "merge_request_event"` and
   `- if: $CI_COMMIT_BRANCH`, running `./gradlew --no-daemon build`; pin the
   image by digest (`ghcr.io/cirruslabs/android-sdk:36@sha256:…`) in both jobs.
4. Push a throwaway branch to see both checks go green, then delete it.

### Tests
- The new workflows themselves: one green run on GitHub and on GitLab for a push and for a merge request.

### Docs
- `docs/development.md`, "Releases": the checks on every push and merge
  request, and how to bump a pinned SHA. No changelog line (CI only).

### Done when
- [ ] A push to a branch runs `build` on GitHub and GitLab, and it passes.
- [ ] `grep -rn "uses:" .github/workflows` shows only 40-character SHAs.
- [ ] The GitLab image is pinned by digest.
