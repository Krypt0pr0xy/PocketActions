#!/usr/bin/env bash
# Baut die Release-APK und legt sie auf den Branch "apk" (ein einziger Commit,
# wird jedes Mal ersetzt). Download am Handy:
#   https://github.com/Krypt0pr0xy/PocketActions/raw/apk/PocketActions.apk
# version.json dort liest die Update-Funktion der App.
set -euo pipefail
cd "$(dirname "$0")/.."
BUILD_ID=$(date +%s)
if [ "${1:-}" = "--no-build" ]; then BUILD_ID=0; else ./gradlew -q :app:assembleRelease -PbuildId="$BUILD_ID"; fi
APK=app/build/outputs/apk/release/app-release.apk
# Normale Builds (Paket app.pocketactions.ch): nur der eigene Release-Schlüssel (Gradle).
# LEGACY=1 (altes Paket app.pocketactions, nur für den Daten-Export): Schlüsselwechsel vom
# früheren Debug-Schlüssel (Signatur v3), damit es über die alte App installiert werden kann.
# Schlüssel liegen in keystore/ (nicht in git).
if [ -n "${LEGACY:-}" ] && [ -f keystore.properties ] && [ -f keystore/lineage.bin ]; then
  SIGNER=$(ls -d "$(grep -oP 'sdk.dir=\K.*' local.properties)"/build-tools/* | sort -V | tail -1)/apksigner
  PW=$(grep -oP 'storePassword=\K.*' keystore.properties)
  "$SIGNER" sign --v1-signing-enabled false --v2-signing-enabled false --v3-signing-enabled true \
    --rotation-min-sdk-version 28 --lineage keystore/lineage.bin \
    --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --ks-key-alias androiddebugkey \
    --next-signer --ks keystore/pocketactions-release.jks --ks-pass "pass:$PW" --ks-key-alias pocketactions \
    --in "$APK" --out "$APK.signed"
  mv "$APK.signed" "$APK"
  "$SIGNER" verify --min-sdk-version 28 "$APK"
fi
VER=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
CODE=$(grep -oP 'versionCode = \K[0-9]+' app/build.gradle.kts)
REV=$(git rev-parse --short HEAD)
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
git -C "$TMP" init -q -b apk
cp "$APK" "$TMP/PocketActions.apk"
SHA=$(sha256sum "$APK" | cut -d' ' -f1)
printf '{"versionCode":%s,"buildId":%s,"versionName":"%s","commit":"%s","sha256":"%s","url":"https://github.com/Krypt0pr0xy/PocketActions/raw/apk/PocketActions.apk"}\n' \
  "$CODE" "$BUILD_ID" "$VER" "$REV" "$SHA" > "$TMP/version.json"
printf 'PocketActions %s (Commit %s)\n\nDownload: https://github.com/Krypt0pr0xy/PocketActions/raw/apk/PocketActions.apk\n' "$VER" "$REV" > "$TMP/README.md"
git -C "$TMP" add -A
git -C "$TMP" -c user.name="$(git config user.name || echo PocketActions)" -c user.email="$(git config user.email || echo apk@localhost)" commit -qm "APK $VER ($REV)"
git fetch -q "$TMP" apk
git push -qf origin FETCH_HEAD:refs/heads/apk
echo "https://github.com/Krypt0pr0xy/PocketActions/raw/apk/PocketActions.apk"
