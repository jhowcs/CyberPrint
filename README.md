# iOrder Print

Android app that prints iOrder receipts on Bluetooth ESC/POS thermal printers (58 mm and 80 mm). English and Brazilian Portuguese. Android 8.0 or newer.

Distributed as a direct download (`iorder-print.apk`), not through Google Play. App ID: `br.app.iorder.print`.

## Printing

- **One tap from the web app.** The page opens `intent:base64,<data>#Intent;scheme=iorderprint;package=br.app.iorder.print;end;`, where `<data>` is standard base64 ESC/POS, up to 256 KB. The bytes are sent to the chosen printer unchanged, so the page controls text, feed and cut. A link containing a cash drawer command (`ESC p`, `DLE DC4`) or a printer setup command (`GS ( E`) is refused. Any web page can open this link; the app never fetches anything and has no internet permission.
- **Android print dialog.** Enable the iOrder Print service, then print from Chrome or another app. The paper, image, feed, cut and drawer settings apply here and to the test print.

## Setup

1. Install the APK and allow the Bluetooth and notification permissions.
2. Pair the printer in Android Bluetooth settings, then tap **Choose printer**.
3. Tap **Test print**.
4. On phones that stop background apps, use **Background and battery help**.

## Building

JDK 17 and Android SDK platform 35.

```bash
./gradlew testDebugUnitTest assembleDebug
```

A release build needs `IORDER_KEYSTORE_FILE` (PKCS12 path), `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEY_ALIAS`, and fails without them.

GitHub Actions builds a debug APK for every pull request. Signed builds run only for version tags, using the secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEY_ALIAS` and publish a GitHub release. `versionCode` is `run number * 100 + attempt`, so do not rename the workflow file (that restarts the run number).

## Versions and releases

The version lives in the `VERSION` file, and [CHANGELOG.md](CHANGELOG.md) needs an entry for it. Tag a commit that is on `main`, then approve the signed build.

- **Test build:** `git tag v1.0.0-rc.1 origin/main && git push origin v1.0.0-rc.1` (a GitHub pre-release; next is `-rc.2`).
- **Release:** first replace "not released yet" in the changelog with the date and merge that, then `git tag v1.0.0 origin/main && git push origin v1.0.0`.

Any other tag format, a version that differs from `VERSION`, a commit outside `main` or a missing changelog entry stops the build before signing.

## Credits and licence

Based on [CyberPrint](https://github.com/mohammad-sharif99/CyberPrint) by Mohammad Alshref (CyberLap), which provides the print service and Bluetooth transport. [MIT licence](LICENSE), original copyright © 2026 Mohammad Alshref.
