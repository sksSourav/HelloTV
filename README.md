# Hello TV

A quiet Home screen for Android TV, styled like Hello Remote. It was built for the Xiaomi Mi TV Stick
(Android 11) and works on other Android TV devices and screen sizes. The Android package is `app.minilauncher`.
This is version 1.8, with the [MIT License](LICENSE).

## What it shows

Everything sits in black boxes that come out of the edges of the screen. To change what a box shows, go to it with
the remote and press OK.

**Top left:** a **VPN** box, green when the WireGuard tunnel is up, yellow while it starts and red when it is off.
Press OK to switch it, or hold OK to open WireGuard. Next to it are the **Apps** and **Settings** buttons, and the
**Wi-Fi, Bluetooth and infrared icons** of Hello Remote. They blink when the remote is used. While the
sound is off, a red mute icon stands beside them.

**Top middle:** two clocks (Netherlands and India by default) with two weather boxes on each side. The left clock
is the main one: it is larger, and the calendar and the time over other apps follow it. OK on a clock or a city picks
another place from a list, or lets you type a country or city.

**Top right:** download and upload speed, your IP address, and RAM use.

**News bar:** one whole headline after the other. Press OK and type your topics with commas between them, for example
`World, India, Formula 1`. World, Top stories, India, Netherlands, Business, Tech and Sport have their own newspaper
feed; any other topic is looked up in Google News.

**Markets bar:** as many whole items as fit, then the next ones. Press OK and type what you want to follow, for example
`EUR = INR, NIFTY 50, Apple`. Rises show in green with ▲, falls in red with ▼.

**Left and right edge:** two travel boxes with the next departures. At first they go from Amstelveen Busstation to
Utrecht Centraal (bus and train) and to Amsterdam Bijlmer ArenA. Green is on time, yellow is late or a missed
connection, red is cancelled, white means that only the timetable is known. OK on a box chooses another From and To,
swaps them, goes back to the standard route, or shows the next trips in full. No key is needed.

- The buses to Bijlmer come from [OVapi](https://github.com/koch-t/KV78Turbo-OVAPI), every minute.
- The trips to Utrecht and the routes that you choose yourself come from [Transitous](https://transitous.org), a free
  planner run by volunteers; see [its sources](https://transitous.org/sources). Hello TV asks at most every five
  minutes for each box, only while Home is on the screen, and never more than 600 times a day. Without an answer, the
  Utrecht box shows the buses.
- If you change this app, put your own contact in `CONTACT` in `Transitous.java`, as Transitous asks.

**Middle:** up to six pinned apps. Long-press an app in the Apps grid to pin or unpin it.

**Bottom:** a calendar with three months. The current month is in the middle and today is circled.
Press Left or Right on the remote to move through the months. The blue outline marks the centre month.

**Background:** a faint photo that changes every 15 minutes. You can turn it off in Settings.

**Screen margin:** many TVs cut off the edges of the picture. Hello TV keeps 5% free on every side. If something is
still hidden, or the space is too wide, change it in Settings > Screen margin (0 to 8%).

**Over other apps:** in small black boxes at the top left VPN (green when connected, yellow when not), the time of the
main clock, a red mute icon for as long as the sound is off, and beside it the radio icons for a moment when the remote
is used.

**With Hello Remote 1.7 or newer:** the TV stick cannot see infrared, so Hello Remote tells it over Bluetooth when it
used infrared or Wi-Fi, and when it muted only the TV (keys F5 to F8). For this, turn on Hello TV once under
Settings > Accessibility. From Hello Remote 1.8 on, its mute button mutes the TV and the stick together.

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

These run plain-Java checks for the weather, the mute icon, the place lists, the pages of the bars, and the travel times. They need only a JDK.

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

- **Launcher:** make Hello TV the Home app, 24-hour clock, background photo, what shows over other apps, and
  clear pinned apps.
- **VPN:** the tunnel name, and a shortcut to WireGuard.
- **Permissions:** whether the launcher can control WireGuard.
- **System settings:** shortcuts to Android's own settings pages.

## Known limitations

- **VPN detection:** Android's public APIs do not say which app owns a VPN. The VPN box shows the state of
  "a VPN", so another VPN app also turns it green.
- **Index quotes:** indices and gold come from Yahoo Finance's public chart data, which can rate-limit requests.
  A box shows "unavailable" until a later request succeeds. Currency rates come from the European Central Bank
  through Frankfurter.
- **Mute icon:** it follows the sound of the stick itself. The TV does not tell the stick whether it is muted, so the
  icon does not know when you mute the TV with its own remote.
- **Hello Remote over Wi-Fi:** while a VPN is on, the stick may not answer Hello Remote over Wi-Fi. Bluetooth still works.
- **Google News** offers its feeds for personal, non-commercial use only.
- **Bus times** come from OVapi, which only works over plain HTTP. Everything else uses HTTPS.
- The stock Google TV launcher may stay the Home app even after you pick Hello TV. Check
  **Settings > Apps > Default apps > Home app**.
- Apps cannot read whole-system CPU use on Android TV, so the launcher shows no CPU figure.
- Some remote buttons are handled by the TV itself and never reach apps.

## Privacy and network use

The launcher has no accounts, no analytics and no telemetry. It stores its settings on the device only. It
connects only to the services listed in [PRIVACY.md](PRIVACY.md).

## Permissions

- **Internet and network state:** weather, rates, news, markets, background photo, and speed readings.
- **Display over other apps:** VPN, the time, radio icons and the mute icon. You allow it in Settings.
- **Bluetooth:** only to show whether it is on.
- **Accessibility (optional):** sees the keys of the remote in other apps, for the app buttons, radio icons and mute
  icon. It keeps no record of keys and reads no screen content.
- **Kill background processes:** the Default launcher row only, and only while Hello TV is the Home app.
- **Control WireGuard:** declared by WireGuard. Only works when WireGuard is installed and grants it.

## Feedback and contributing

Bug reports and ideas are welcome. For a bug, include your TV model, the Android version, and the output of
`adb logcat -s MiniLauncher` taken while the problem happens. See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

MIT License. See [LICENSE](LICENSE).
