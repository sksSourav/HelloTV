#!/usr/bin/env bash
# Builds MiniLauncher.apk with the plain Android SDK command-line tools (no Gradle).
# Needs: a JDK 11+ (JAVA_HOME, or Homebrew openjdk@17 is found automatically), an Android SDK with one platform + build-tools
#        (ANDROID_HOME / ANDROID_SDK_ROOT, or ~/Library/Android/sdk, or ./sdk), zip.
set -euo pipefail
cd "$(dirname "$0")"

# ---- JDK: use JAVA_HOME if it works, else look for a JDK 17 (Homebrew or macOS). /usr/bin/javac is a stub on macOS.
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
  JAVA_HOME=""
  for cand in /opt/homebrew/opt/openjdk@17 /usr/local/opt/openjdk@17 "$(/usr/libexec/java_home -v 17 2>/dev/null || true)"; do
    if [ -n "$cand" ] && [ -x "$cand/bin/javac" ]; then JAVA_HOME="$cand"; break; fi
  done
fi
if [ -n "$JAVA_HOME" ]; then export JAVA_HOME; export PATH="$JAVA_HOME/bin:$PATH"; fi
case "$(javac -version 2>&1)" in javac*) ;; *)
  echo "ERROR: no working JDK found. Install one (brew install openjdk@17) or set JAVA_HOME to a JDK 11+." >&2
  exit 1
  ;;
esac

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

# Store release settings. Bump VERSION_CODE by 1 for every upload to Google Play (it must always go up).
TARGET_SDK=36      # Google Play requires a recent target API level for new uploads
VERSION_CODE=7
VERSION_NAME=1.6

rm -rf build && mkdir -p build/classes build/dex build/gen

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/app.unsigned.apk -I "$JAR" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 21 --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java build/gen build/res.zip

JAVA_SRC=()
while IFS= read -r f; do JAVA_SRC+=("$f"); done < <(find src build/gen -name '*.java')
javac $JFLAGS -Xlint:-options -cp "$JAR" -d build/classes "${JAVA_SRC[@]}"

CLASS_FILES=()
while IFS= read -r f; do CLASS_FILES+=("$f"); done < <(find build/classes -name '*.class')
"$BT/d8" --release --min-api 21 --lib "$JAR" --output build/dex "${CLASS_FILES[@]}"

( cd build/dex && zip -q ../app.unsigned.apk classes.dex )
"$BT/zipalign" -f -p 4 build/app.unsigned.apk build/app.aligned.apk

# Signing. The local key is .minilauncher.keystore and is never committed. Its password is kept in
# .minilauncher.keystore.pass (also never committed), created with the key on first build. Keys made by
# older builds use the password "android"; that is still accepted so an installed copy can be updated.
# Override with MINILAUNCHER_KEYSTORE, MINILAUNCHER_KEY_ALIAS and MINILAUNCHER_KS_PASS.
KS="${MINILAUNCHER_KEYSTORE:-.minilauncher.keystore}"
ALIAS="${MINILAUNCHER_KEY_ALIAS:-minilauncher}"
PASS_FILE="$KS.pass"
if [ ! -f "$KS" ]; then
  if [ -n "${MINILAUNCHER_KS_PASS:-}" ]; then
    PASS="$MINILAUNCHER_KS_PASS"
  else
    PASS="$(python3 -c 'import secrets,string; print("".join(secrets.choice(string.ascii_letters + string.digits) for _ in range(32)))')"
    ( umask 077; printf '%s' "$PASS" > "$PASS_FILE" )
  fi
  KS_PASS="$PASS" keytool -genkeypair -keystore "$KS" -storepass:env KS_PASS -keypass:env KS_PASS -alias "$ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=minilauncher" >/dev/null 2>&1 \
    || { echo "ERROR: could not create the signing key" >&2; exit 1; }
elif [ -n "${MINILAUNCHER_KS_PASS:-}" ]; then
  PASS="$MINILAUNCHER_KS_PASS"
elif [ -f "$PASS_FILE" ]; then
  PASS="$(cat "$PASS_FILE")"
else
  PASS="android"
  echo "NOTE: $KS uses the older password. Keep it; a new key would stop installed copies from updating." >&2
fi
export KS_PASS="$PASS"
"$BT/apksigner" sign --ks "$KS" --ks-pass env:KS_PASS --key-pass env:KS_PASS \
  --ks-key-alias "$ALIAS" --out MiniLauncher.apk build/app.aligned.apk
"$BT/apksigner" verify MiniLauncher.apk
echo "Built: $(pwd)/MiniLauncher.apk"
