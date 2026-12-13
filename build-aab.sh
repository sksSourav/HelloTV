#!/usr/bin/env bash
# Builds the Google Play release bundle (build/MiniLauncher.aab) and a universal APK to test it.
# Needs what build.sh needs, plus bundletool: set BUNDLETOOL=/path/to/bundletool-all-x.y.z.jar
# (download from https://github.com/google/bundletool/releases). It is not committed.
set -euo pipefail
cd "$(dirname "$0")"
: "${BUNDLETOOL:?set BUNDLETOOL to the bundletool jar}"

# same JDK and SDK lookup as build.sh
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
  for cand in /opt/homebrew/opt/openjdk@17 /usr/local/opt/openjdk@17; do
    if [ -x "$cand/bin/javac" ]; then JAVA_HOME="$cand"; break; fi
  done
fi
export JAVA_HOME; export PATH="$JAVA_HOME/bin:$PATH"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
for cand in "$SDK" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" /opt/homebrew/share/android-commandlinetools /usr/local/share/android-commandlinetools; do
  if [ -n "$cand" ] && [ -d "$cand/build-tools" ]; then SDK="$cand"; break; fi
done
JAR="$(find "$SDK/platforms" -maxdepth 2 -name android.jar | sort -V | tail -1)"
BT="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"

# same version settings as build.sh
TARGET_SDK=36; VERSION_CODE=2; VERSION_NAME=1.1
KS=".minilauncher.keystore"; ALIAS="${MINILAUNCHER_KEY_ALIAS:-minilauncher}"
KS_PASS="$(cat "$KS.pass")"

./build.sh >/dev/null   # makes build/dex and build/gen with the current code

# 1. resources and manifest in the proto format that bundles use
rm -rf build/aab && mkdir -p build/aab/module
"$BT/aapt2" compile --dir res -o build/aab/res-proto.zip
"$BT/aapt2" link --proto-format -o build/aab/base-proto.zip -I "$JAR" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 21 --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java build/gen build/aab/res-proto.zip
( cd build/aab && rm -rf unz && mkdir unz && cd unz && unzip -q ../base-proto.zip )

# 2. the base module layout: manifest, resources, res, dex
M=build/aab/module/base
mkdir -p "$M/manifest" "$M/dex"
mv build/aab/unz/AndroidManifest.xml "$M/manifest/AndroidManifest.xml"
mv build/aab/unz/resources.pb "$M/resources.pb"
[ -d build/aab/unz/res ] && mv build/aab/unz/res "$M/res"
[ -d build/aab/unz/assets ] && mv build/aab/unz/assets "$M/assets"
cp build/dex/classes.dex "$M/dex/classes.dex"
( cd build/aab/module/base && zip -qr ../../base.zip . )

# 3. bundle, sign (the bundle is signed like a jar), validate
java -jar "$BUNDLETOOL" build-bundle --modules=build/aab/base.zip --output=build/MiniLauncher.aab --overwrite
jarsigner -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
  -sigalg SHA256withRSA -digestalg SHA-256 build/MiniLauncher.aab "$ALIAS" >/dev/null
java -jar "$BUNDLETOOL" validate --bundle=build/MiniLauncher.aab

# 4. a universal APK made from the bundle, for testing on the TV (signed with the same key)
java -jar "$BUNDLETOOL" build-apks --bundle=build/MiniLauncher.aab --output=build/MiniLauncher.apks \
  --mode=universal --overwrite \
  --ks="$KS" --ks-key-alias="$ALIAS" --ks-pass="file:$KS.pass" --key-pass="file:$KS.pass"
( cd build && rm -rf universal && mkdir universal && unzip -q MiniLauncher.apks -d universal && cp universal/universal.apk MiniLauncher-universal.apk )
echo "bundle: build/MiniLauncher.aab"
echo "test apk: build/MiniLauncher-universal.apk"
