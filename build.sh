#!/usr/bin/env bash
# Builds MiniLauncher.apk with the plain Android SDK command-line tools (no Gradle).
# Needs: a JDK (11+ recommended), an Android SDK with one platform + build-tools
#        (ANDROID_HOME / ANDROID_SDK_ROOT, or ~/Library/Android/sdk, or ./sdk), zip.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
for cand in "$SDK" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" "/opt/homebrew/share/android-commandlinetools" "/usr/local/share/android-commandlinetools" "$(pwd)/sdk"; do
  if [ -n "$cand" ] && [ -d "$cand/build-tools" ]; then SDK="$cand"; break; fi
done
[ -d "${SDK:-/nonexistent}/build-tools" ] || { echo "ERROR: no Android SDK with build-tools found (set ANDROID_HOME)." >&2; exit 1; }

JAR="$(find "$SDK/platforms" -maxdepth 2 -name android.jar 2>/dev/null | sort -V | tail -1)"
[ -n "$JAR" ] || { echo "ERROR: no platform android.jar under $SDK/platforms" >&2; exit 1; }

BT=""
for d in $(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V); do
  if [ -x "$d/aapt2" ] && [ -x "$d/d8" ] && [ -x "$d/zipalign" ] && [ -x "$d/apksigner" ]; then BT="$d"; fi
done
[ -n "$BT" ] || { echo "ERROR: no build-tools with aapt2, d8, zipalign, apksigner under $SDK/build-tools" >&2; exit 1; }
echo "sdk:         $SDK"
echo "android.jar: $JAR"
echo "build-tools: $BT"

# Java 8 bytecode: no invokedynamic, so d8 needs no extra desugaring.
JV="$(javac -version 2>&1 | grep -E '^javac' | head -1 | sed -E 's/[^0-9]*([0-9]+)(\.([0-9]+))?.*/\1.\3/')"
JMAJOR="${JV%%.*}"; [ "$JMAJOR" = "1" ] && JMAJOR="${JV#1.}" && JMAJOR="${JMAJOR%%.*}"
if [ "${JMAJOR:-0}" -ge 9 ]; then JFLAGS="--release 8"; else JFLAGS="-source 8 -target 8"; fi

rm -rf build && mkdir -p build/classes build/dex build/gen

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/app.unsigned.apk -I "$JAR" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 21 --target-sdk-version 28 \
  --version-code 1 --version-name 1.0 \
  --java build/gen build/res.zip

javac $JFLAGS -Xlint:-options -cp "$JAR" -d build/classes \
  $(find src build/gen -name '*.java')

"$BT/d8" --release --min-api 21 --lib "$JAR" --output build/dex \
  $(find build/classes -name '*.class')

( cd build/dex && zip -q ../app.unsigned.apk classes.dex )
"$BT/zipalign" -f -p 4 build/app.unsigned.apk build/app.aligned.apk

KS=".minilauncher.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias minilauncher \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=minilauncher" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias minilauncher --out MiniLauncher.apk build/app.aligned.apk
"$BT/apksigner" verify MiniLauncher.apk
echo "Built: $(pwd)/MiniLauncher.apk"
