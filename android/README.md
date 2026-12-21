# Shiira for Android

A GeckoView browser for Android phones, tablets and Android TV. It is a
modified version of [Bansify Browser](https://github.com/Bansify/browser)
(GPL-3.0-only); see `../THIRD_PARTY_NOTICES/bansify-browser-GPL-3.0-NOTICE.txt`.
It pairs with Shiira on the desktop through PeerPayload Connect to send pages
between devices (Settings > Devices).

- Application ID: `com.skonester.shiira.browser`
- Min SDK 26 (Android 8.0), target SDK 36, compile SDK 37
- Modules: `:app` (the browser), `:peerpayload` (PeerPayload Connect protocol,
  mailbox client and Shiira's `LinkShareNode`; see `peerpayload/README.md`)

## Build

Requirements: JDK 17 or newer, and the Android SDK with platform 37. Point
Gradle at the SDK with `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`.

```sh
cd android
./gradlew :app:assembleDebug            # debug APK (all ABIs)
./gradlew :peerpayload:testDebugUnitTest # protocol + desktop interop tests
./gradlew :app:testDebugUnitTest         # browser unit tests (Robolectric)
./gradlew :app:assembleRelease           # minified release (unsigned without signing env)
```

Release signing reads its keystore from the environment, as in Bansify's
`app/build.gradle.kts`. Gradle properties `-PversionCode`, `-PversionName`,
`-PsplitAbis`, `-PallAbis` and `-PuniversalApk` are also inherited.

## Desktop interop

Shiira desktop (`../src/main/connect/`) and `:peerpayload` must agree on the
PeerPayload wire format and the `shiira-link` message. After changing either
side, regenerate the shared vectors and run both test suites:

```sh
node tests/make-android-vectors.js           # from the repository root
npm test
(cd android && ./gradlew :peerpayload:testDebugUnitTest)
```

## Pairing with Shiira desktop

1. Desktop: **Settings → Devices**, turn it on, choose **Show pairing code**.
2. Phone: **Settings → Devices**, turn it on, choose **Scan pairing code**.
3. Check that both sides show the same safety code.

Then use **Send to device** in the page menu or the Android share sheet, or
**Send to …** in a desktop tab's right-click menu. Opening a
`peerpayload://pair#…` link on the phone also offers to pair, after asking.

## Compose and GeckoView versions

GeckoView pulls newer AndroidX libraries onto the runtime classpath than the
app declares. Keep the Compose BOM in `gradle/libs.versions.toml` at least as
new as the Compose runtime GeckoView brings in (check with
`./gradlew :app:dependencyInsight --configuration releaseRuntimeClasspath --dependency androidx.compose.runtime:runtime`).
Otherwise the app compiles against older Compose than it runs with and crashes
with `NoSuchMethodError` (this is what broke onboarding).

## Icons

`node android/tools/make-launcher-icons.cjs` (from the repository root)
regenerates the launcher, notification and TV banner icons from
`assets/shiira.png`.
