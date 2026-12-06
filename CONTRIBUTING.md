# Contributing

Thank you for trying Mini Launcher. Feedback helps most when it says what you did, what you
saw, and what you expected.

## Reporting a problem

Open an issue using the bug report template. Include the TV model, the Android version, and the
output of `adb logcat -s MiniLauncher` taken while the problem happens. Remove anything you do not
want public, such as your IP address or place names.

## Building

1. Install JDK 17 (on macOS: `brew install openjdk@17`).
2. Install the Android SDK platform 34 and build-tools 34 (`sdkmanager`).
3. Run `./build.sh`. The first run creates a local signing key, which is never committed.

## Making a change

- Keep changes small and focused, and explain the reason in the pull request.
- The launcher has no third-party libraries. Please keep it that way unless there is a strong reason.
- Test on a real TV or stick if the change touches Home, the remote, or the VPN.
- Do not commit the signing key, the APK, `install-log.txt`, screenshots, or anything that contains an
  address, account, or personal place.

## Tests

Run `./test.sh` before sending a change. It needs only a JDK. CI runs it too, together with the
shell syntax checks and a build. Add a check to `tests/java/app/minilauncher/LauncherTest.java`
when you change the pure helpers (`Weather`, `WifiCode`).
