# Shiira for Android

A GeckoView browser for Android phones, tablets and Android TV. It is a
modified version of [Bansify Browser](https://github.com/Bansify/browser)
(GPL-3.0-only); see `../THIRD_PARTY_NOTICES/bansify-browser-GPL-3.0-NOTICE.txt`.
It sends pages and files to other devices with PairDrop (Settings > Devices).

- Application ID: `com.skonester.shiira.browser`
- Min SDK 26 (Android 8.0), target SDK 36, compile SDK 37
- Module: `:app` (the browser)

## Build

Requirements: JDK 17 or newer, and the Android SDK with platform 37. Point
Gradle at the SDK with `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`.

```sh
cd android
./gradlew :app:assembleDebug            # debug APK (64-bit ARM and x86)
./gradlew :app:testDebugUnitTest         # browser unit tests (Robolectric)
./gradlew :app:assembleRelease           # minified release (unsigned without signing env)
```

Release signing reads its keystore from the environment, as in Bansify's
`app/build.gradle.kts`. Gradle properties `-PversionCode`, `-PversionName`,
`-PsplitAbis`, `-PallAbis` and `-PuniversalApk` are also inherited.

## Devices

`PairDrop.kt` and the desktop's `src/renderer/modules/pairdrop.js` build the same
[PairDrop](https://github.com/schlagmichdoch/PairDrop) links. Change them together:
`PairDropTest` and `tests/pairdrop.test.js` expect the same results.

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
