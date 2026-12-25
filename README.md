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

## Building

JDK 17, Gradle 9.9.4, AGP 9.5.3 (built-in Kotlin 2.5.0), Jetpack Compose, Preferences DataStore, Android SDK `compileSdk` 37.1 (`targetSdk` 35, `minSdk` 26).

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

A release build needs `IORDER_KEYSTORE_FILE` (PKCS12 path), `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEYSTORE_ALIAS`, and fails without them.

GitHub Actions builds a debug APK for every pull request. Signed builds run only from `main` and `v*` tags, using the secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEYSTORE_ALIAS`; a tag also publishes a GitHub release. `versionCode` is `run number * 100 + attempt`, so do not rename the workflow file (that restarts the run number).

## Credits and licence

Based on [CyberPrint](https://github.com/mohammad-sharif99/CyberPrint) by Mohammad Alshref (CyberLap), which provides the print service and Bluetooth transport. [MIT licence](LICENSE), original copyright © 2026 Mohammad Alshref.

Bundled with the [Manrope](LICENSES/Manrope-OFL.txt) font family (SIL Open Font License 1.1) for offline use.
