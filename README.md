# Hello TV

A quiet Home screen for Android TV, styled like Hello Remote. It was built for the Xiaomi Mi TV Stick
(Android 11) and works on other Android TV devices and screen sizes. The Android package is `app.minilauncher`.

## What it shows

**Top left:** a **VPN** box, green when the WireGuard tunnel is up and red when it is off. Press OK to switch it,
or hold OK to open WireGuard. Next to it are the **Apps** and **Settings** buttons.

**Top middle:** two clocks, with the places you choose in Settings (Netherlands and India by default). Beside
them, four weather boxes: two on the left and two on the right, for the cities you choose.

**Top right:** download and upload speed, your IP address, and RAM use.

**News bar:** headlines scroll in a loop. Choose which sources show in Settings (World, Top Stories, India,
Netherlands, Business, Technology, Sport).

**Markets bar:** a slower loop under the news, with the EUR and USD rates in INR and any indices or gold you
switch on. Rises show in green with ▲, falls in red with ▼.

**Middle:** up to six pinned apps. Long-press an app in the Apps grid to pin or unpin it.

**Bottom:** a calendar with three months. The current month is in the middle and today is circled.
Press Left or Right on the remote to move through the months. The blue outline marks the centre month.

**Background:** a faint photo that changes every 15 minutes. You can turn it off in Settings.

**Over other apps:** a small VPN box in the top-left corner, so you can see the tunnel state while watching.

Weather, rates, news and markets come from the internet. A box that fails to load retries after 20 seconds.

## Requirements

- An Android TV device running Android 5.0 (API 21) or newer.
- The **WireGuard** app, with one tunnel set up, if you want the VPN box.
- To install from a computer: **Developer options** and **USB / network debugging** turned on on the TV.

## Build

    ./build.sh

This creates `MiniLauncher.apk`. It needs a JDK 11 or newer (it finds Homebrew's `openjdk@17` by itself, or
uses `JAVA_HOME`) and an Android SDK with a platform and build-tools (`ANDROID_HOME`, or the usual locations).

To build the Google Play bundle (`build/MiniLauncher.aab`), download bundletool from
https://github.com/google/bundletool/releases and run:

    BUNDLETOOL=/path/to/bundletool-all-1.18.3.jar ./build-aab.sh

The first build creates a local signing key, `.minilauncher.keystore`, and a random password for it,
`.minilauncher.keystore.pass`. Both are git-ignored. Keep them private and back them up: without them the app
cannot be updated. To use your own key, set `MINILAUNCHER_KEYSTORE`, `MINILAUNCHER_KEY_ALIAS` and
`MINILAUNCHER_KS_PASS`.

Version settings (target API, version code and name) are at the top of `build.sh`. Raise `VERSION_CODE` for
every new upload.

## Tests

    ./test.sh

These run plain-Java checks for the weather labels, the place lists and the weather text. They need only a JDK.

## Install on an Android TV

Find the TV's address in its network settings, then:

    ./install.sh --ip 192.168.1.50                   # build if needed, install, and set as Home
    ./install.sh --ip 192.168.1.50 --check           # read only: shows what is installed and reachable
    ./install.sh --ip 192.168.1.50 --uninstall

Optional: `--clock 12` sets 12-hour time, and `--tunnel NAME` sets the WireGuard tunnel name the VPN box
controls. The script writes its output to `install-log.txt`, which is not committed.

## WireGuard setup

1. Install WireGuard and import your tunnel. Note its exact name.
2. Start the tunnel once by hand, and accept Android's VPN prompt.
3. Run `./install.sh --ip ADDRESS --tunnel NAME` with the tunnel's exact name.

On the TV version of WireGuard the launcher cannot switch the tunnel for you. Switch it in the WireGuard app.
The VPN box shows the real tunnel state.

## Settings

Open the gear on Home. The Settings screen has:

- **Launcher:** make Hello TV the Home app, 24-hour clock, background photo, VPN box over other apps, and
  clear pinned apps.
- **Clocks:** choose the place for each clock. Pick from the list, or choose "Type a country or city".
- **Weather:** choose the city for each of the four weather boxes, from the list or by typing a place.
- **News bar:** switch each news source on or off.
- **Markets bar:** switch each rate or index on or off.
- **VPN:** the tunnel name, and a shortcut to WireGuard.
- **Permissions:** whether the launcher can control WireGuard.
- **System settings:** shortcuts to Android's own settings pages.

## Known limitations

- **VPN detection:** Android's public APIs do not say which app owns a VPN. The VPN box shows the state of
  "a VPN", so another VPN app also turns it green.
- **Index quotes:** indices and gold come from Yahoo Finance's public chart data, which can rate-limit requests.
  A box shows "unavailable" until a later request succeeds. Currency rates come from the European Central Bank
  through Frankfurter.
- The stock Google TV launcher may stay the Home app even after you pick Hello TV. Check
  **Settings > Apps > Default apps > Home app**.
- Apps cannot read whole-system CPU use on Android TV, so the launcher shows no CPU figure.
- Some remote buttons are handled by the TV itself and never reach apps.

## Privacy and network use

The launcher has no accounts, no analytics and no telemetry. It stores its settings on the device only. It
connects only to the services listed in [PRIVACY.md](PRIVACY.md).

## Permissions

- **Internet and network state:** weather, rates, news, markets, background photo, and speed readings.
- **Display over other apps:** the VPN box over other apps. You allow it in Settings.
- **Kill background processes:** the Default launcher row only, and only while Hello TV is the Home app.
- **Control WireGuard:** declared by WireGuard. Only works when WireGuard is installed and grants it.

## Feedback and contributing

Bug reports and ideas are welcome. For a bug, include your TV model, the Android version, and the output of
`adb logcat -s MiniLauncher` taken while the problem happens. See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

MIT License. See [LICENSE](LICENSE).
