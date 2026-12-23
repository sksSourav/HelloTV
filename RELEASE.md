# Releasing Hello TV to Google Play

## Done in the project
- Ads and trackers blocker and Wi-Fi QR code removed (code, settings, permissions and docs).
- Target API 36 (Play requires a recent target for new uploads). Minimum API 21. See `build.sh`.
- Version: `VERSION_CODE=7`, `VERSION_NAME=1.6` in `build.sh`. Raise `VERSION_CODE` by one for every upload.
- Home is drawn at 960 x 540 dp and scaled to fit the screen (`FitLayout.java`). Checked on the TV at 1920x1080 (1:1),
  1280x720 at 320 dpi (scaled to 0.67) and 3840x2160 at 480 dpi (scaled to 1.33). The TV display was reset afterwards.
- Privacy policy draft: `PRIVACY.md` (fill in the contact line and host it on a public URL).
- Android TV banner 320x180 (`res/drawable-xhdpi/banner.png`) and the launcher intent for TV are in place.

## Still to do (needs you)
1. **Store icon 512 x 512 px.** The app icon in the project is 256 x 256. Play needs a 512 px icon.
2. **Feature graphic 1280 x 720 (Android TV listing) and 1024 x 500 (phone listing, if wanted).** Not made yet.
3. **Screenshots** of Home and Settings taken on the TV (1920 x 1080).
4. **Release bundle (.aab): done.** Build it with `BUNDLETOOL=/path/to/bundletool-all-1.18.3.jar ./build-aab.sh`.
   The output is `build/MiniLauncher.aab`, validated by bundletool and signed with the upload key. The script also writes
   `build/MiniLauncher-universal.apk` for testing on the TV, which was installed and launched with no fatal errors.
   bundletool is not in the repo; download it from https://github.com/google/bundletool/releases.
5. **Signing.** The upload key is `.minilauncher.keystore` (git-ignored). Back up this file and its `.pass` file somewhere
   safe. If they are lost, the app can never be updated on the Play Store. Enrol in Play App Signing when you create the app.
6. **Play Console**: app listing, content rating questionnaire, data safety form (use `PRIVACY.md`), and the
   declaration for "Display over other apps" (`SYSTEM_ALERT_WINDOW`).
7. **Permissions review.** Play may question these, and they behave differently for a Play-store install:
   - `KILL_BACKGROUND_PROCESSES` (Default launcher row only, while Hello TV is the Home app).
   - `SYSTEM_ALERT_WINDOW` (VPN box over other apps). Declare it in the console.
   - `com.wireguard.android.permission.CONTROL_TUNNELS` (VPN): a permission owned by the WireGuard app. Declare the reason in the console or remove it.
8. **Data sources.** The index and gold quotes use Yahoo's public chart endpoint, which is not an official licensed feed.
   Publishing commercially, or at scale, needs a licensed market-data source. Check the terms of each public source before release.
   The wallpaper (picsum.photos) and news headlines also need a licence check before publication. Google News feeds are for
   personal, non-commercial use only, so typed topics need another source in a store version.
9. **Commit.** Nothing is committed yet. Review the diff and commit when ready.
