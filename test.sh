#!/usr/bin/env bash
# Runs the launcher's plain-Java unit tests. Needs only a JDK (11+), no Android device.
set -euo pipefail
cd "$(dirname "$0")"

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
  JAVA_HOME=""
  for cand in /opt/homebrew/opt/openjdk@17 /usr/local/opt/openjdk@17 "$(/usr/libexec/java_home -v 17 2>/dev/null || true)"; do
    if [ -n "$cand" ] && [ -x "$cand/bin/javac" ]; then JAVA_HOME="$cand"; break; fi
  done
fi
if [ -n "$JAVA_HOME" ]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
case "$(javac -version 2>&1)" in javac*) ;; *) echo "ERROR: no JDK found; set JAVA_HOME" >&2; exit 1 ;; esac

OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -d "$OUT" -Xlint:-options --release 8 \
  src/app/minilauncher/Weather.java src/app/minilauncher/Places.java src/app/minilauncher/MuteState.java \
  src/app/minilauncher/Items.java src/app/minilauncher/Pages.java src/app/minilauncher/Json.java src/app/minilauncher/Trip.java src/app/minilauncher/Motis.java src/app/minilauncher/Transport.java \
  tests/java/app/minilauncher/LauncherTest.java
java -cp "$OUT" app.minilauncher.LauncherTest
