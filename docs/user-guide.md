<!--
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 10:18:08.726756
+ Revised: 	2026/12/19 23:05:12.493727
-->

# User guide

[README](../README.md) · **User guide** · [Development guide](development.md) · [Design decisions](design-decisions.md)

How to use renar admin, screen by screen. New here? Start with
[Pairing](#pairing).

[Pairing](#pairing) · [Unlocking](#unlocking) · [The panel](#the-panel) · [Servers](#servers) · [Removing a phone](#removing-a-phone) · [Updates](#updates) · [About](#about) · [Troubleshooting](#troubleshooting) · [Help](#help)

## Pairing

1. The phone needs a screen lock (and, on Android 9 and 10, a fingerprint or face).
2. In a browser (or on a phone already paired), open the panel's **Phones** page, type a code from your
   authenticator and press **Pair a phone**. A QR code appears; it works once
   and for a short time.
3. In renar admin, press **Scan the code** and allow the camera. If the camera
   was refused before and Android no longer asks, the app says so: press
   **Open settings**, allow the camera under **Permissions** and come back.
4. Point the camera at the code. The app makes its key, pairs and opens the
   panel.

## Unlocking

Each time the app opens, and after more than 5 minutes away, it asks at once
for your fingerprint, face or (Android 11 and up) the screen lock. If you close
that prompt, the app says "Unlocking was cancelled." and **Try again** asks
again. When the panel's 8-hour session ends the app asks again and comes back to the page
you were on.

## The panel

The panel's own pages, signed in. Only the paired panel's pages open inside;
any other link opens in your browser. Everything your account may do works here;
pairing another phone, making recovery codes and **It was me** ask for an
authenticator code. **Back** goes to the previous page;
on the first page it asks **Close renar admin?** (**Close** or **Stay**).
Uploads and downloads work as in a browser.

## Servers

The bar at the top shows the selected server: green for production, amber
for development. A server counts as development when its address is plain
`http`, `localhost` (or the emulator's `10.0.2.2`) or an IP address, or
when one of its host name's parts, between dots or dashes, is exactly `dev`,
`development`, `local`, `staging` or `test` (`dev.example.com`,
`api-test.example.com`, but not `devbox.example.com`); every other server
is production. Press **Servers and settings** on it to switch server,
**Pair another panel**, **Forget** a server on this phone, **Lock now** and
open **About renar admin**. The bar stays on the locked screen too, so a
server that can't be reached never leaves you stuck: switch to another one
or forget it there. **Lock now** shows only while a panel is open.

## Removing a phone

On the panel's **Phones** page (in a browser or on any paired phone), press **Remove** next to the
phone. That phone then shows "This phone was removed. Pair it again." and
can't get in. Forgetting a server in the app deletes its key on the phone; to
also remove it from the server, remove it on the **Phones** page.

## Updates

When GitHub or GitLab has a newer version, a banner says so above every
screen, About included: **Install update**, **Skip this version** or **Hide**.
About's Updates part offers **Install update** too; once a download starts,
the banner shows its progress, **Cancel** and how it ended. The download is checked against
its signature and checksum; the banner then says it is installing, and Android
asks to install it (the first time, also to allow installs from renar admin).
Android closes the app to replace it: press **Open** in its window to come back.
**About › Check now** looks right away; **Check for updates automatically**
turns the automatic checks on or off.

## About

Version and build, author, Breren, the license (**Read the license**), the
third-party code and links. Open it from **Servers and settings › About renar
admin**, or, before any server is paired, from **About renar admin** under
**Scan the code**.

## Troubleshooting

| What you see | What to do |
|---|---|
| The phone has no connection | Turn on Wi-Fi or mobile data, then **Try again**. |
| The panel can't be reached right now | The server is down or restarting; **Try again** in a moment. |
| The panel's certificate isn't trusted | The server's HTTPS certificate is wrong or expired; fix it on the server. It can't be skipped. |
| This phone was removed. Pair it again | The phone was removed on the **Phones** page; pair it again. |
| A new fingerprint was added to this phone | Android invalidated the key; pair it again. |
| The panel refused the code | The code expired, was used, or your account has the most phones; make a new code. |
| That isn't a pairing code from the panel | Scan the QR code on the panel's **Phones** page. |
| That code points at a server without HTTPS | Release builds only pair over HTTPS. |
| Set up a screen lock or a fingerprint | Add one in Android's settings, then **Try again**. |
| Too many tries | Unlock the phone with its screen lock, then **Try again**. |
| That code is from a newer panel | Update renar admin (**About › Check now**), then scan again. |
| The fingerprint or face sensor isn't available right now | Another app is using it; **Try again** in a moment. |
| Unlocking was cancelled | The unlock prompt was closed; **Try again**. |
| Something went wrong in renar admin | **Try again**; if it keeps happening, collect a log (below) and report it. |
| The camera didn't start | Close any other app that uses the camera, then **Try again**. |
| The camera is turned off for renar admin | **Open settings**, allow the camera under **Permissions** and come back. |
| No app on this phone can open that link | Install a browser or an app for that kind of link. |
| The file wasn't downloaded | The message says why: the panel offered it without HTTPS, Android's Download Manager is off (turn it on in Settings, Apps), or the page made the file itself, which the app can't download: download it from the panel in a browser. |
| An update wasn't installed (checksum or signature) | The download was damaged or not genuine; try again later and report it if it repeats. |
| An update couldn't be saved on the phone | Free some space, then **Install update** again. |
| An update couldn't be installed | The message says why: cancelled, out of space, installs blocked on this phone, or not confirmed within 15 minutes. Fix that, then **Install update** again from About. |

To collect a log for a report, with the phone on USB:
`adb logcat -d --pid=$(adb shell pidof com.breren.renar.admin) > renar-admin.log`.
The app never logs keys, codes or cookies.

## Help

Report problems as [CONTRIBUTING](../CONTRIBUTING.md#reporting-bugs)
describes, on [GitHub](https://github.com/Ran-n/renar-admin/issues),
[GitLab](https://gitlab.com/Ran-n/renar-admin/-/issues) or
[Codeberg](https://codeberg.org/Ran-n/renar-admin/issues).
