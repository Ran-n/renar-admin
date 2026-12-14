#!/usr/bin/env bash
# ------------------------------------------------------------------------------
#+ Authors: 	Ran# <ran.hash@proton.me>
#+ Created: 	2026/12/01 11:18:08.177851
#+ Revised: 	2026/12/14 20:20:41.636270
# ------------------------------------------------------------------------------

# Signs a release and writes its files:
#
#   dist/renar-admin-<version>-android-universal-portable.apk
#   dist/renar-admin-<version>-android-universal-portable.apk.b3
#   dist/renar-admin-<version>-android-universal-portable.apk.minisig
#
#   packaging/android/sign-release.sh [<unsigned-apk>]
#
# <unsigned-apk> is the APK the tag's release workflow built and attested
# (download it from the draft release and check it first, docs/development.md "Releases");
# without it, the release APK is built here. The APK gets Android's signature
# (apksigner, the release keystore), then the BLAKE3 line and the minisign
# signature the in-app updater checks.
#
# Run it from the repository root, from the release tag's clean checkout.
# The keystore's password and the minisign signing key are decrypted by gpg
# and handed over in memory (an environment variable of apksigner, a pipe
# into renar-admin-sign); neither is written to disk. The keys live in
# ~/.release-keys (docs/development.md, "Release keys").
set -euo pipefail

keys_dir="${RENAR_ADMIN_KEYS_DIR:-$HOME/.release-keys}"
keystore="$keys_dir/renar-admin-android-release.p12"
password_file="$keys_dir/renar-admin-android-release.pass.gpg"
signing_key="$keys_dir/renar-admin-release-signing.key.gpg"
sign_tool="tools/sign/build/install/renar-admin-sign/bin/renar-admin-sign"

fail() {
    echo "sign-release: $*" >&2
    exit 1
}

find_apksigner() {
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [ -z "$sdk" ] && [ -f local.properties ]; then
        # A properties file escapes ':' and '\' (sdk.dir=C\:\\Users\\...).
        sdk="$(sed -n 's/^sdk\.dir=//p' local.properties | sed -e 's/\\:/:/g' -e 's#\\\\#/#g' -e 's#\\#/#g')"
    fi
    [ -n "$sdk" ] || fail "set ANDROID_HOME to the Android SDK"
    local tools
    tools="$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
    for name in apksigner apksigner.bat; do
        if [ -f "$tools/$name" ]; then
            echo "$tools/$name"
            return
        fi
    done
    fail "no apksigner in $sdk/build-tools (install a build-tools package)"
}

[ -f gradle.properties ] && [ -f settings.gradle.kts ] || fail "run it from the repository root"
for file in "$keystore" "$password_file" "$signing_key"; do
    [ -f "$file" ] || fail "missing $file (docs/development.md, \"Release keys\")"
done
[ -z "$(git status --porcelain)" ] || fail "uncommitted changes; release from the tag's clean checkout"

./gradlew --no-daemon --quiet :tools:sign:installDist
asset="$("$sign_tool" asset-name)"
apksigner="$(find_apksigner)"

unsigned="${1:-}"
if [ -z "$unsigned" ]; then
    # Every app test task builds the release APK first (app/build.gradle.kts), then PublicSourceTest scans it.
    echo "Building and scanning the release APK..."
    RENAR_ADMIN_RELEASE_TARGET="android-universal" ./gradlew --no-daemon --quiet :app:clean \
        :app:testDebugUnitTest --tests '*PublicSourceTest'
    unsigned="app/build/outputs/apk/release/app-release-unsigned.apk"
fi
[ -f "$unsigned" ] || fail "no APK at $unsigned"

mkdir -p dist
rm -f "dist/$asset" "dist/$asset.b3" "dist/$asset.minisig"

echo "Signing the APK (gpg asks for the passphrase)..."
RENAR_ADMIN_KEYSTORE_PASSWORD="$(gpg --quiet --decrypt "$password_file")"
[ -n "$RENAR_ADMIN_KEYSTORE_PASSWORD" ] || fail "the keystore password decrypted empty"
export RENAR_ADMIN_KEYSTORE_PASSWORD
"$apksigner" sign --ks "$keystore" --ks-type PKCS12 --ks-key-alias renar-admin \
    --ks-pass env:RENAR_ADMIN_KEYSTORE_PASSWORD --key-pass env:RENAR_ADMIN_KEYSTORE_PASSWORD \
    --out "dist/$asset" "$unsigned"
unset RENAR_ADMIN_KEYSTORE_PASSWORD
rm -f "dist/$asset.idsig"
"$apksigner" verify --print-certs "dist/$asset" | grep -i "SHA-256 digest"

echo "Writing the checksum and the update signature..."
"$sign_tool" b3 "dist/$asset"
gpg --quiet --decrypt "$signing_key" | "$sign_tool" sign - "dist/$asset"
"$sign_tool" verify "dist/$asset"

echo "Done: dist/$asset, dist/$asset.b3, dist/$asset.minisig"
