#!/usr/bin/env bash
# Mini Launcher: build (if needed), install on the TV stick over adb, set it as Home.
#   ./install.sh --ip ADDRESS [--tunnel NAME] [--clock 24|12] [--ad-blocker] [--yes]
#   ./install.sh --ip ADDRESS --check      read-only: show what is installed / reachable, change nothing
#   ./install.sh --ip ADDRESS --uninstall  remove the launcher; the stock launcher takes over again
set -uo pipefail
cd "$(dirname "$0")" || exit 1

IP=""; PORT=5555; TUNNEL=""; CLOCK=""; MODE=install; YES=0; ADBLOCK=0
PKG="app.minilauncher"; ACT="$PKG/.MainActivity"; WG="com.wireguard.android"
LOG="install-log.txt"

while [ $# -gt 0 ]; do
  case "$1" in
    --ip) IP="$2"; shift 2;;
    --tunnel) TUNNEL="$2"; shift 2;;
    --clock) CLOCK="$2"; shift 2;;
    --check) MODE=check; shift;;
    --uninstall) MODE=uninstall; shift;;
    --ad-blocker) ADBLOCK=1; shift;;
    --yes) YES=1; shift;;
    -h|--help) sed -n 2,6p "$0" | sed 's/^# \{0,1\}//'; exit 0;;
    *) echo "unknown option: $1" >&2; exit 2;;
  esac
done
IP="${IP%%:*}"
if [ -z "$IP" ]; then
  echo "ERROR: give the TV's address with --ip, for example: ./install.sh --ip 192.168.1.50" >&2
  exit 2
fi
# Only an IPv4 address or a hostname. The value is passed to adb and perl as arguments, never to a shell.
if ! grep -Eq '^[A-Za-z0-9.-]{1,253}$' <<< "$IP"; then
  echo "ERROR: --ip must be an IP address or a hostname (got: $IP)" >&2
  exit 2
fi
case "$CLOCK" in ""|24|12) ;; *) echo "ERROR: --clock must be 24 or 12" >&2; exit 2;; esac

exec > >(tee "$LOG") 2>&1
say() { printf '%s\n' "$*"; }
die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
# Steps that fail are recorded here and the script exits non-zero at the end, instead of printing "Done".
FAILS=()
fail_step() { say "FAILED: $*"; FAILS+=("$*"); }
finish() {
  if [ ${#FAILS[@]} -eq 0 ]; then
    say "$1"
    exit 0
  fi
  say "Finished with ${#FAILS[@]} problem(s):"
  for f in "${FAILS[@]}"; do say "  - $f"; done
  say "Fix the problem(s) above and rerun. Log: $LOG"
  exit 1
}
tmo() { local s="$1"; shift; perl -e 'alarm shift; exec @ARGV' "$s" "$@"; }

# ---- locate tools ---------------------------------------------------------
ADBBIN="$(command -v adb || true)"
for c in /opt/homebrew/bin/adb /usr/local/bin/adb "$HOME/Library/Android/sdk/platform-tools/adb"; do
  [ -z "$ADBBIN" ] && [ -x "$c" ] && ADBBIN="$c"
done
[ -n "$ADBBIN" ] || die "adb not found (brew install --cask android-platform-tools)"

have_javac() { javac -version >/dev/null 2>&1; }   # macOS ships a /usr/bin/javac stub that fails without a JDK
find_java() {
  have_javac && return 0
  local c h
  for c in /opt/homebrew/opt/openjdk@17 /opt/homebrew/opt/openjdk@21 /opt/homebrew/opt/openjdk \
           /usr/local/opt/openjdk@17 /usr/local/opt/openjdk; do
    if [ -x "$c/bin/javac" ]; then
      export JAVA_HOME="$c"; export PATH="$c/bin:$PATH"
      have_javac && return 0
    fi
  done
  if [ -x /usr/libexec/java_home ]; then
    h="$(/usr/libexec/java_home 2>/dev/null)" || h=""
    if [ -n "$h" ] && [ -x "$h/bin/javac" ]; then
      export JAVA_HOME="$h"; export PATH="$h/bin:$PATH"
      have_javac && return 0
    fi
  fi
  return 1
}
find_sdk() {
  local cand
  for cand in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Library/Android/sdk" \
              /opt/homebrew/share/android-commandlinetools /usr/local/share/android-commandlinetools; do
    [ -n "$cand" ] && [ -d "$cand/build-tools" ] && ls "$cand"/platforms/*/android.jar >/dev/null 2>&1 \
      && { export ANDROID_HOME="$cand"; return 0; }
  done
  return 1
}

# ---- read-only environment report ----------------------------------------
report_env() {
  say "== Mac =="
  say "adb:   $ADBBIN ($("$ADBBIN" version 2>/dev/null | head -1))"
  if find_java; then say "javac: $(command -v javac) ($(javac -version 2>&1 | grep '^javac'))"; else say "javac: MISSING (no real JDK; /usr/bin/javac is only a stub)"; fi
  if find_sdk; then say "sdk:   $ANDROID_HOME"; else say "sdk:   MISSING (needs build-tools + a platform)"; fi
  say "brew:  $(command -v brew || echo MISSING)"
  say "apk:   $( [ -f MiniLauncher.apk ] && echo present || echo 'not built yet')"
}

connect() {
  say "== Stick $IP:$PORT =="
  # The address and port are passed as arguments to perl, so nothing is evaluated by a shell.
  tmo 8 perl -MIO::Socket::INET -e 'exit(IO::Socket::INET->new(PeerHost => $ARGV[0], PeerPort => $ARGV[1], Timeout => 5) ? 0 : 1)' "$IP" "$PORT" 2>/dev/null \
    && say "tcp $PORT: open" || say "tcp $PORT: NOT reachable"
  tmo 25 "$ADBBIN" connect "$IP:$PORT" 2>&1 | tail -1
  S="$(tmo 15 "$ADBBIN" -s "$IP:$PORT" get-state 2>&1 | tail -1)"
  say "state: $S"
  case "$S" in
    device) ;;
    *unauthorized*|*offline*) die "The stick asks for permission. Look at the TV, tick 'Always allow from this computer' and press OK, then rerun." ;;
    *) die "Cannot reach the stick at $IP:$PORT. Wake it, check USB debugging is on and that this Mac is on the same network." ;;
  esac
}
A() { tmo 40 "$ADBBIN" -s "$IP:$PORT" "$@"; }
rsh() { A shell "$@" | tr -d '\r'; }

# Runs one adb command as a step. It fails if adb exits non-zero or the output reports an error.
adb_step() {
  local what="$1"; shift
  local out rc
  out="$(A "$@" 2>&1)"; rc=$?
  printf '%s\n' "$out" | tr -d '\r' | tail -2 | sed 's/^/   /'
  local lines
  lines="$(printf '%s\n' "$out" | tr -d '\r')"
  if [ $rc -ne 0 ] || grep -Eq '^(Failure|Error|adb: error|Exception|java\.|.*Exception occurred)' <<< "$lines"; then
    fail_step "$what"
    return 1
  fi
  return 0
}
# Reads the device back: "is this package installed for this user" and similar checks.
installed_here() { local list; list="$(rsh pm list packages "$1")"; grep -qx "package:$1" <<< "$list"; }

device_facts() {
  say "model:   $(rsh getprop ro.product.model)  android $(rsh getprop ro.build.version.release) (sdk $(rsh getprop ro.build.version.sdk))"
  say "wireguard installed: $(installed_here "$WG" && echo yes || echo NO)"
  say "HOME activities:"
  rsh cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | grep '/' | sed 's/^/   /'
  say "current default HOME: $(rsh cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
  say "mini launcher installed: $(installed_here "$PKG" && echo yes || echo no)"
}

if [ "$MODE" = check ]; then report_env; connect; device_facts; exit 0; fi

if [ "$MODE" = uninstall ]; then
  connect
  if adb_step "uninstall $PKG" shell pm uninstall --user 0 "$PKG"; then
    if installed_here "$PKG"; then fail_step "$PKG is still installed after uninstall"; else say "Removed $PKG."; fi
  fi
  A shell input keyevent KEYCODE_HOME
  CUR="$(rsh cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
  say "default HOME now: $CUR"
  case "$CUR" in
    *"$PKG"*) fail_step "Home is still Mini Launcher" ;;
  esac
  finish "Uninstall done."
fi

# ---- build ---------------------------------------------------------------
if [ ! -f MiniLauncher.apk ] || [ -n "$(find src res AndroidManifest.xml -newer MiniLauncher.apk 2>/dev/null | head -1)" ]; then
  report_env
  if ! find_java || ! find_sdk; then
    command -v brew >/dev/null 2>&1 || die "Missing JDK/Android build tools and Homebrew is not installed. Install Android Studio, or Homebrew, then rerun."
    say "Missing build tools. Will install via Homebrew: OpenJDK 17 + Android command-line tools (build-tools 34, platform 34), ~600 MB."
    if [ "$YES" != 1 ]; then read -r -p "Proceed? [y/N] " a; [ "$a" = y ] || [ "$a" = Y ] || die "Cancelled."; fi
    find_java || { brew install openjdk@17 && find_java; } || die "JDK install failed"
    if ! find_sdk; then
      command -v sdkmanager >/dev/null 2>&1 || [ -x "$(brew --prefix)/share/android-commandlinetools/cmdline-tools/latest/bin/sdkmanager" ] \
        || brew install --cask android-commandlinetools || die "android-commandlinetools install failed"
      R="$(brew --prefix)/share/android-commandlinetools"
      SM="$(command -v sdkmanager || echo "$R/cmdline-tools/latest/bin/sdkmanager")"
      yes | "$SM" --sdk_root="$R" --licenses >/dev/null 2>&1
      "$SM" --sdk_root="$R" "build-tools;34.0.0" "platforms;android-34" || die "sdkmanager failed"
      find_sdk || die "SDK still not usable"
    fi
  fi
  say "== build =="
  BT="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
  "$BT/aapt2" version >/dev/null 2>&1 || die "aapt2 cannot run here. On Apple Silicon run:  softwareupdate --install-rosetta --agree-to-license"
  ./build.sh || die "build failed (see above)"
fi

# ---- install -------------------------------------------------------------
connect
device_facts
say "== install =="
if ! adb_step "install the launcher" install -r MiniLauncher.apk; then
  finish "" # nothing else is changed when the install itself fails
fi
if ! installed_here "$PKG"; then
  fail_step "$PKG is not on the stick after install"
  finish ""
fi
say "installed: $PKG"

# "Display over other apps" for the VPN pill, granted over adb via appops (no prompt on the TV)
if adb_step "allow display over other apps (VPN pill)" shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow; then
  APPOPS="$(rsh appops get "$PKG" SYSTEM_ALERT_WINDOW)"
  case "$APPOPS" in *allow*) ;; *) fail_step "display-over-apps permission not confirmed" ;; esac
fi

# Opt-in only: lets the launcher switch Private DNS for the ad and tracker blocker. This is a security-level grant.
if [ "$ADBLOCK" = 1 ]; then
  say "Granting WRITE_SECURE_SETTINGS for the ad and tracker blocker"
  if adb_step "grant WRITE_SECURE_SETTINGS" shell pm grant "$PKG" android.permission.WRITE_SECURE_SETTINGS; then
    DUMP="$(rsh dumpsys package "$PKG")"   # read into a variable: piping a large dump into grep -q can break under pipefail
    case "$DUMP" in *"android.permission.WRITE_SECURE_SETTINGS: granted=true"*) ;; *) fail_step "WRITE_SECURE_SETTINGS not confirmed" ;; esac
  fi
fi

if installed_here "$WG"; then
  if adb_step "grant WireGuard tunnel control" shell pm grant "$PKG" "$WG.permission.CONTROL_TUNNELS"; then
    DUMP="$(rsh dumpsys package "$PKG")"
    case "$DUMP" in *"$WG.permission.CONTROL_TUNNELS: granted=true"*) ;; *) fail_step "WireGuard tunnel control not confirmed" ;; esac
  fi
  adb_step "allow WireGuard to run in the background" shell dumpsys deviceidle whitelist "+$WG" || true
else
  say "NOTE: WireGuard is not installed on the stick; the VPN button will do nothing until it is."
fi

ARGS=()
[ -n "$TUNNEL" ] && ARGS+=(--es tunnel "$TUNNEL")
[ -n "$CLOCK" ]  && ARGS+=(--es clock "$CLOCK")
if [ ${#ARGS[@]} -gt 0 ]; then
  adb_step "pass tunnel and clock settings to the launcher" shell am start -n "$PKG/.SetupActivity" "${ARGS[@]}" || true
  sleep 1
fi
say "settings: $(A logcat -d -s MiniLauncher:I 2>/dev/null | tr -d '\r' | grep 'settings:' | tail -1)"

say "== set as Home =="
A shell cmd package set-home-activity --user 0 "$ACT" >/dev/null 2>&1
sleep 1
CUR="$(rsh cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | tail -1)"
say "default HOME: $CUR"
case "$CUR" in
  "$ACT") say "OK: Mini Launcher is the default Home." ;;
  *) fail_step "could not set Mini Launcher as the default Home silently. Press Home on the remote and choose Mini Launcher, 'Always'." ;;
esac

say "== stop other launchers =="
for comp in $(rsh cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tr -d '\r' | sed 's/^ *//' | grep '/'); do
  p="${comp%%/*}"
  [ "$p" = "$PKG" ] && continue
  if adb_step "force-stop $p" shell am force-stop "$p"; then say "force-stopped: $p"; fi
done
A shell input keyevent KEYCODE_HOME >/dev/null 2>&1
sleep 3
A exec-out screencap -p > screenshot.png 2>/dev/null && say "screenshot saved: screenshot.png" || say "(no screenshot)"
finish "Done. To undo: ./install.sh --uninstall"
