#!/usr/bin/env bash
# ------------------------------------------------------------------------------
#+ Authors: 	Ran# <ran.hash@proton.me>
#+ Created: 	2026/12/01 11:18:08.206453
#+ Revised: 	2026/12/14 19:42:38.601269
# ------------------------------------------------------------------------------

# The release workflow's build step (GitHub Actions and GitLab CI run the
# same script): checks the tag against gradle.properties, runs every check
# and test, builds the release APK unsigned (Android's signature and the
# update signature are added on the maintainer's machine, so no key ever
# reaches CI: packaging/android/sign-release.sh), then writes
#
#   dist/renar-admin-<version>-android-universal-portable-unsigned.apk  (+ .b3)
#   dist/notes.md   (the version's CHANGELOG section)
#
#   packaging/ci/release-build.sh <tag>
set -euo pipefail

tag="${1:?usage: release-build.sh <tag>}"
version="$(sed -n 's/^renarAdminVersion=//p' gradle.properties)"
[ "$tag" = "v$version" ] || { echo "tag $tag doesn't match renarAdminVersion=$version" >&2; exit 1; }

# One release build, with its update target: the APK that ships is the one `build`'s
# PublicSourceTest scanned, not a second build made after the tests.
export RENAR_ADMIN_RELEASE_TARGET="android-universal"
./gradlew --no-daemon build :tools:sign:installDist

sign_tool="tools/sign/build/install/renar-admin-sign/bin/renar-admin-sign"
asset="$("$sign_tool" asset-name)"
unsigned="${asset%.apk}-unsigned.apk"
mkdir -p dist
cp app/build/outputs/apk/release/app-release-unsigned.apk "dist/$unsigned"
"$sign_tool" b3 "dist/$unsigned"

awk -v version="$version" '
    index($0, "## [" version "]") == 1 { found = 1; next }
    found && index($0, "## [") == 1 { exit }
    found { print }
' CHANGELOG.md > dist/notes.md
[ -s dist/notes.md ] || { echo "CHANGELOG.md has no section for $version" >&2; exit 1; }
ls -l dist
