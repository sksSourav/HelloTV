# Mini Launcher

A small, quiet Home screen for Android TV sticks. It was built for the Xiaomi Mi TV Stick
(model MiTV-AYFR0, Android 11) and should work on other Android TV devices.

## What it shows

**Top left:** a **VPN** box that is green when the WireGuard tunnel is up and red when it is off.
Press OK to switch it. Hold OK to open the WireGuard app. Next to it are the **Apps** and **Settings** buttons.

**Top middle:** two clocks, Netherlands (Europe/Amsterdam) on the left and India (Asia/Kolkata) on the right.

**Top right:** a box with download and upload speed, your IP address, and RAM use. Optionally (off by default),
a **scan-to-join Wi-Fi QR code** sits next to the text, with a small Wi-Fi symbol in the middle. Turn it on in
Settings after setting up the network (see below).

**News bar:** one full-width bar under the top row. Headlines scroll from right to left, in order:
WORLD (BBC News), INDIA (Times of India), NETHERLANDS (DutchNews.nl). Headlines refresh every 30 minutes.

**Middle:**
- **Left column:** the live EUR to INR rate, and the weather in Amstelveen and Utrecht.
- **Middle:** up to six pinned apps. Long-press an app in the Apps grid to pin or unpin it.
- **Right column:** the weather in Balangir (Odisha) and Chandigarh.

**Bottom:** a calendar with three months. The current month is in the middle, and today is circled.
Saturdays and Sundays are red. Press Left or Right on the remote to move back or forward through the
months, or click a month card. Click the middle card to return to the current month.

**Background:** a faint photo that changes every 15 minutes. You can turn it off in Settings.

**Over other apps:** a small VPN box in the top-left corner, so you can see the tunnel state while
watching something. You can turn it off in Settings.

The live rate, weather, and news come from the internet. If a download fails, that box retries after
20 seconds.

## Requirements

- An Android TV device with Android 5.0 (API 21) or newer. Tested on a Mi TV Stick (Android 11).
- The official **WireGuard** app from the Play Store, with one tunnel already set up.
- To install from a computer: the TV's **Developer options** and **USB / network debugging**
  turned on. Turn them off again when you are done.
- To build: JDK 17, the Android SDK platform 34, and build-tools 34. The `build.sh` script looks for the SDK in the usual places, or use `ANDROID_HOME`.

## Build

    ./build.sh

This creates `MiniLauncher.apk`. Build needs a JDK 11 or newer. It finds Homebrew's `openjdk@17`
by itself, or uses `JAVA_HOME`.

The first build also creates a local signing key, `.minilauncher.keystore`, and a random password for it,
`.minilauncher.keystore.pass`. Both are git-ignored and never committed. Keep them private, because
anyone holding the key can sign updates for your install. Keys made by older builds use the password
`android`, which is still accepted so an installed copy can be updated.

To use your own key, set `MINILAUNCHER_KEYSTORE`, `MINILAUNCHER_KEY_ALIAS`, and `MINILAUNCHER_KS_PASS`.

## Tests

    ./test.sh

These run the plain-Java checks for the weather labels, the Wi-Fi QR text, and the QR encoder. They need
only a JDK. The same checks, the syntax checks, and a build run in GitHub Actions on every push
(see `.github/workflows/ci.yml`).

## Install

Find the TV's address in its network settings, then:

    ./install.sh --ip 192.168.1.50                   # build if needed, install, set as Home
    ./install.sh --ip 192.168.1.50 --check           # read only: shows what is installed and reachable
    ./install.sh --ip 192.168.1.50 --uninstall
    ./install.sh --ip 192.168.1.50 --ad-blocker      # also allows the ad and tracker blocker (see below)

The script writes its output to `install-log.txt`, which is not committed.

Optional: `--clock 12` switches the clock to 12-hour time, and `--tunnel NAME` sets the WireGuard
tunnel name the VPN box controls. The launcher's Settings shows the tunnel name it is using.

## One-time WireGuard setup

1. Install WireGuard and import your tunnel. Note its exact name.
2. Start the tunnel once by hand, and accept Android's VPN prompt.
3. Run `./install.sh --ip ADDRESS --tunnel NAME` with the tunnel's exact name, or the VPN box will say the setup is missing.

On the TV version of WireGuard there is no "Allow remote control" setting, and the TV build ignores
the launcher's on and off commands. Switch the tunnel in the WireGuard app. The VPN box shows the
real tunnel state, and holding OK on it opens WireGuard.

## Wi-Fi QR code (optional)

The QR code is off until you turn it on in Settings > **Wi-Fi QR code**. It shows only after the name and
password are set. Enter them on the TV in Settings > **Wi-Fi network name** and **Wi-Fi password** (the password
is shown as dots), using the TV's own keyboard. The QR code is drawn at 64 dp, so it stays small beside the stats.

The name can be up to 32 characters, and the password must be 8 to 63 characters. The password is
stored only on the TV, in the launcher's private settings. Until both are set, the toggle will not turn on.

You can also set both from a computer with the setup command. It is not written to the repository or to the log:

    read -s -p "Wi-Fi password: " WIFI_PASS; echo
    adb -s 192.168.1.50:5555 shell am start -n app.minilauncher/.SetupActivity --es wifi_ssid "YOUR_NETWORK" --es wifi_pass "$WIFI_PASS"
    unset WIFI_PASS

## Ads and trackers blocker

Settings has an **Ads and trackers blocker** row. When it is ON, the whole TV resolves domains
through **AdGuard DNS** (`dns.adguard-dns.com`), which blocks ad and tracker domains. It works in the
background, does not use a VPN, and does not interfere with WireGuard. Turning it OFF returns Android
to its default DNS setting.

It needs a one-time permission, `WRITE_SECURE_SETTINGS`, which apps cannot get on their own. Either
run `./install.sh --ip ADDRESS --ad-blocker`, or run this once on a computer:

    adb -s 192.168.1.50:5555 shell pm grant app.minilauncher android.permission.WRITE_SECURE_SETTINGS

Until then the row says SETUP. Limits: the blocker works on domain names, so it cannot remove ads
that a video app serves from the same domains as its videos, and some sites may break. Turn it off in
Settings if that happens.

## Settings

Open the gear icon on Home. The Settings screen has:

- **Launcher:** make Mini Launcher the Home app, 24-hour clock, background photo, Wi-Fi QR code (needs
  the Wi-Fi setup first), VPN box over other apps (shows SETUP until the display permission is allowed),
  ads and trackers blocker, and clear pinned apps. When Mini Launcher is the default Home app, the
  Default launcher row also stops other launchers' background processes.
- **VPN:** the tunnel name, and a shortcut to WireGuard.
- **Permissions:** whether the launcher can control WireGuard.
- **System settings:** shortcuts to Android's own settings pages.

## Known limitations

- **VPN detection:** Android's public APIs do not say which app owns a VPN. The VPN box shows the
  state of "a VPN" (a tun interface or a VPN network), not specifically WireGuard. If another VPN
  app is on, the box shows green too.
- The stock Google TV launcher may stay the Home app even after you pick Mini Launcher.
  Check **Settings > Apps > Default apps > Home app** on the TV. Disabling the stock launcher
  (`pm disable-user --user 0 com.google.android.tvlauncher`) makes Mini Launcher the Home app,
  and `pm enable --user 0 com.google.android.tvlauncher` undoes it. Do this only if you understand
  the risk.
- Apps cannot read whole-system CPU use on Android TV, so the launcher shows no CPU figure.
- Some remote buttons are handled by the TV itself and never reach apps.
- The YouTube app pauses when you leave it, and the launcher cannot stop that.

## Privacy and network use

The launcher makes these requests, and nothing else:

- `picsum.photos`: background photo.
- `api.frankfurter.app`: the EUR to INR rate.
- `api.open-meteo.com`: the weather for the four cities listed in `Feeds.java`.
- `feeds.bbci.co.uk`, `timesofindia.indiatimes.com`, `www.dutchnews.nl`: news headlines (`News.java`).

When the ads and trackers blocker is ON, Android sends DNS lookups for the whole TV to
`dns.adguard-dns.com`, not to your router's DNS server.

It has no accounts, no analytics, and no telemetry. It stores its settings on the device only.

## Permissions

- **Internet and network state:** photo, rate, weather, news, and speed readings.
- **Display over other apps:** the VPN box over other apps. Granted over adb by `install.sh`.
- **Control WireGuard:** declared by WireGuard. `install.sh` grants it over adb.
- **Write secure settings:** only for the ads and trackers blocker. Optional; see above.
- **Kill background processes:** the Default launcher row only, and only while Mini Launcher is the Home app.

## Third-party code

The QR code generator in `src/io/nayuki/qrcodegen/` is by Project Nayuki, MIT licensed. See
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Feedback and contributing

Bug reports and ideas are welcome in the issue tracker. For a bug, include your TV model, the
Android version, and the output of `adb logcat -s MiniLauncher` taken while the problem happens.
See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build and send a change.

## License

MIT License. See [LICENSE](LICENSE). The bundled QR code library is MIT licensed too; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
