<!--
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 10:18:08.624389
+ Revised: 	2026/12/08 19:49:08.868923
-->

# Backlog

Ideas worth keeping that don't block 1.0 and aren't planned yet. Planned
work (everything that blocks 1.0) lives in `TODO.md`; nothing here is picked
up by "do next". Items are light on purpose: the full spec is written when
an item is promoted to `TODO.md`, against the code as it is then.

| To do | Backlog |
|:-----:|:-------:|
| **6** | **2** |

Next backlog number: 4

## Index

- [B1. Downloads of `blob:` and `data:` links](#b1-downloads-of-blob-and-data-links)
- [B2. Screen-lock unlock on Android 9 and 10](#b2-screen-lock-unlock-on-android-9-and-10)

## B1. Downloads of `blob:` and `data:` links

**Why:** Android's download manager only fetches `http(s)` URLs, so a file
the panel builds in the page (a `blob:` or `data:` link) isn't saved; the
app says so instead. No panel page makes such links today.
**Goal:** if a page starts making them, read them through a small script
and save them with the system's file picker.

## B2. Screen-lock unlock on Android 9 and 10

**Why:** before Android 11 a key can't be tied to "a fingerprint **or** the
screen lock for each use", so on Android 9 and 10 only biometrics unlock.
**Goal:** decide whether a time-bound key (unlock valid a few seconds)
is acceptable there, or keep biometrics only.
