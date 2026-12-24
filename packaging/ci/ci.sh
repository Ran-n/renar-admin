#!/usr/bin/env bash
# ------------------------------------------------------------------------------
#+ Authors: 	Ran# <ran.hash@proton.me>
#+ Created: 	2026/12/24 09:03:54.678492
#+ Revised: 	2026/12/24 09:04:22.193490
# ------------------------------------------------------------------------------

# The checks before every push to main: the dev PC's pre-push hook runs this script, and so do GitHub's check
# workflow (.github/workflows/check.yml, pull requests) and the release build. ktlint, detekt, source sizes,
# Android lint, every JVM test and the release build. The instrumented tests need an emulator with a screen
# lock and stay out of it (docs/development.md, "Checks and tests").
#
# CI runners start clean each time and set CI=true, so there Gradle runs without a daemon. On the dev PC
# the daemon stays warm; stop it afterwards with ./gradlew --stop.
#
# Extra arguments are more Gradle tasks run in the same build (the release build adds :tools:sign:installDist):
#
#   packaging/ci/ci.sh [gradle-task...]
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."

gradle_flags=()
if [[ -n "${CI:-}" ]]; then
    gradle_flags+=(--no-daemon)
fi
./gradlew "${gradle_flags[@]}" build "$@"
