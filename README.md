# iOrder Print

Android app that prints iOrder receipts on Bluetooth ESC/POS thermal printers (58 mm and 80 mm). English and Brazilian Portuguese. Android 8.0 (API 26) or newer.

Distributed as a direct download (`iorder-print.apk`), not through Google Play. App ID: `br.app.iorder.print`.

## Printing

- **One tap from the web app.** The page opens `intent:base64,<data>#Intent;scheme=iorderprint;package=br.app.iorder.print;end;`, where `<data>` is standard base64 ESC/POS, up to 256 KB. The bytes are sent to the chosen printer unchanged, so the web app controls paper width, text, image formatting, feed, and cut. Connection settings (**Slow mode**, **Keep the connection open**, and **Always ready**) apply to every print, including one-tap receipts. A link containing a cash drawer command (`ESC p`, `DLE DC4`) or a printer setup command (`GS ( E`) is refused. Any web page can open this link; the app never fetches anything and has no internet permission.
- **Android print dialog and test print.** Enable the iOrder Print service, then print from Chrome or another app. **Paper width**, **Darkness**, **Side margin**, **Lines at the end**, **Improve images**, **Cut the paper**, **Open the cash drawer**, **Image command**, and **Send the whole image** apply to the test print and the Android print dialog only.

## Setup

1. Install the APK and allow the Bluetooth ("Nearby devices") and notification permissions.
2. Pair the printer in Android Bluetooth settings, then tap **Choose printer** (you can also give each paired printer a local nickname on this phone without changing the printer itself).
3. Select **58 mm** or **80 mm** and tap **Test print**.
4. If the test print looks too light, clipped, or stops halfway, open **Printing problems?** (or **All settings** for the full list).
5. On phones that stop background apps, keep **Always ready** on and open **Battery** to allow unrestricted background use.
6. If something goes wrong, open **Log for support** and tap **Share log** to send the full diagnostic log to support (without any custom printer nicknames or receipt contents).

## Building

JDK 17, Gradle 9.9.4, AGP 9.5.3 (built-in Kotlin 2.5.0), Jetpack Compose, Preferences DataStore, Android SDK `compileSdk` 37.1 (`targetSdk` 35, `minSdk` 26).

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

A release build needs `IORDER_KEYSTORE_FILE` (PKCS12 path), `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEY_ALIAS`, and fails without them.

GitHub Actions builds a debug APK for every pull request. Signed builds run only for version tags (`v*`), using the secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEY_ALIAS`, and publish a GitHub release. `versionCode` is `run number * 100 + attempt`, so do not rename the workflow file (that restarts the run number).

## Versions and releases

The version lives in the `VERSION` file, and [CHANGELOG.md](CHANGELOG.md) needs an entry for it. Tag a commit that is on `main`, then approve the signed build.

- **Test build:** `git tag v1.0.0-rc.1 origin/main && git push origin v1.0.0-rc.1` (a GitHub pre-release; next is `-rc.2`).
- **Final release:** first replace `(not released yet / ainda não lançada)` on the `## X.Y.Z` heading in [CHANGELOG.md](CHANGELOG.md) with the `YYYY-MM-DD` release date and merge that commit to `main`, then `git tag v1.0.0 origin/main && git push origin v1.0.0`.

Any other tag format, a version that differs from `VERSION`, a commit outside `main`, a missing changelog entry (or missing release date on a final tag), or a tag that already has a GitHub release stops the build before signing.

### Approving a signed build

Before clicking **Approve and deploy** on the `signing` environment:

1. **Expected tag:** Confirm the run was triggered by a push to the exact `vX.Y.Z` or `vX.Y.Z-rc.N` tag requested.
2. **Exact commit on `main`:** Confirm the commit SHA is the exact reviewed commit on `main`.
3. **No unexpected workflow or build edits:** Check any changes to `.github/workflows/build.yml`, `.github/scripts/`, `app/build.gradle.kts` and `gradle/` since the previous signed build.
4. **Earlier jobs green:** Confirm `test` and `check-tag` both passed.
5. **Fingerprint after signing:** Confirm the build log shows the expected `versionName`, higher `versionCode`, and signing certificate SHA-256 `5987fafdaad790f7b272def50abbc7059771ac8de54951e8b26b980a2ab8d1ec`.

## Credits and licence

Based on [CyberPrint](https://github.com/mohammad-sharif99/CyberPrint) by Mohammad Alshref (CyberLap), which provides the print service and Bluetooth transport. [MIT licence](LICENSE), original copyright © 2026 Mohammad Alshref.

Bundled with the [Manrope](LICENSES/Manrope-OFL.txt) font family (SIL Open Font License 1.1) for offline use.
