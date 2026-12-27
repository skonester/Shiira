# Shiira Android + cross-device plan

> **Finished plan, kept for reference.** It describes the work on 0.6.0 to 1.0.0. PeerPayload, which it
> is built around, was removed in 1.2.0 and replaced with PairDrop. For what is true now, see
> [`README.md`](README.md) and [`docs/audit.md`](../docs/audit.md).

## Goal

Build **Shiira for Android** from Bansify Browser (a GPL-3.0 Kotlin/Compose
GeckoView browser), fully rebranded as Shiira, and connect it to the Shiira
desktop (Electron) browser through PeerPayload Connect: the same pairing,
identity, encrypted envelopes and mailbox code on both platforms. Separately,
prepare desktop Shiira `1.0.0` as the first stable release (no alpha).

Cesium is no longer used. Bansify Browser replaces it as the Android base.

## What exists today

- Shiira desktop is an Electron browser for Windows, macOS, and Linux. Its
  root `package.json` and lockfile are at `0.6.0`; its `main` branch workflow
  builds and publishes releases on pushes to `main`.
- Bansify Browser (`github.com/Bansify/browser`, local copy at
  `Desktop/browser-main`) is a GPL-3.0 Kotlin/Compose GeckoView browser for
  phones, tablets and Android TV. It is GPL-3.0 like Shiira, so it can be
  forked and modified.
- PeerPayload Connect is Apache-2.0 (GPL-3.0-compatible). Its protocol is
  implemented in JavaScript (`protocol/`, `connect/core/`) and Kotlin
  (`connect/android/.../protocol`, `net/MailboxClient.kt`).
- Shiira declares `GPL-3.0-only`. Bansify (GPL-3.0) and PeerPayload
  (Apache-2.0) are both compatible; keep their notices and mark changes.

## Step 1 baseline findings (2026-12-20)

Sources inspected: `Desktop/browser-main` (Bansify) and
`Desktop/PeerPayload-main/PeerPayload-main`. Neither is a git checkout, so no
upstream revision can be recorded from them.

### Bansify Browser

- License: GPL-3.0 (`LICENSE`). **Trademark condition (README):** the Bansify
  name, the Bansify Browser logo and the app icon are not covered by the GPL;
  a fork must use a different name and icon. Closed or paid forks are not
  allowed (the GPL requires source availability anyway).
- `applicationId`/`namespace` `com.bansify.browser`, `compileSdk 37`,
  `minSdk 26`, `targetSdk 36`, `versionCode 2`, `versionName 1.1.0` (CI
  overrides both), ABIs `arm64-v8a`/`armeabi-v7a` (+`x86_64` for debug),
  GeckoView via the version catalog, Room (KSP), Secrets and Google Services
  Gradle plugins (Firebase dependencies are commented out). Gradle 9.3.1, CI
  on JDK 17.
- Size: 238 Kotlin files, about 101k lines. "bansify" appears about 4,650 times in 219
  files (mostly the package name).
- **Bansify services wired into the app, which a fork must not call:**
  - Bansify Account OAuth and Bansify Sync (`accounts.bansify.com`,
    `api.browser.bansify.com`): `data/BansifyOAuth.kt`,
    `data/RealBansifyAccountProvider.kt`, `sync/SyncApi.kt`,
    `sync/SyncEngine.kt`, `ui/screens/BansifyAccountScreen.kt`.
  - Self-updater reading `github.com/Bansify/browser/releases`
    (`updater/`, `viewmodel/BrowserViewModelDevAndUpdates.kt`).
  - Community/bug reports and feedback (`browser.bansify.com/reports`,
    `data/CommunityReportApi.kt`, `data/GitHubCommunityRepository.kt`,
    `ui/screens/support/`).
  - Links to other Bansify services (mail, drive, notes, pay):
    `ui/screens/ServiceNavigation.kt`, home widgets, settings "Bansify
    services" and "You and Bansify".
  - "Bansify Safe Browsing" wording and `feedback/BansifySounds.kt`.
- The upstream repo also holds `server/` (Cloudflare Worker sync API) and
  `web/` (its website). Neither is imported.

### PeerPayload Connect

- Apache-2.0, `Copyright 2026 Aditya Karn`. NOTICE also covers statically
  linked OpenSSL (engine only), AndroidX/CameraX, Compose, Kotlin and ZXing.
- Android (`connect/android`, `com.peerpayload.connect`, `versionName 0.3.1`,
  `minSdk 26`, `targetSdk 35`) is layered:
  - `protocol/` (Identity, Card, Envelope, PairingLink, Messages, Tokens) and
    `net/MailboxClient.kt` are **pure JVM**: BouncyCastle, OkHttp,
    kotlinx.serialization, coroutines. No JNI.
  - `engine/NativeEngine.kt`, `net/RelayBridge.kt` and `net/ReverseBridge.kt`
    are for file transfer and need the native engine.
  - `app/` and `ui/` are the Connect app shell (service, notifications, QR
    scanner, screens). Shiira should not import these as-is.
  - Tests worth carrying over: `protocol/VectorsTest.kt` (cross-language vectors).
- Desktop: `connect/core` is a plain CommonJS library (`identity`,
  `envelope`, `pairing`, `contacts`, `mailboxClient`, `transfers`, `node`).
  Its dependencies are `client-core`, `protocol` (both local `file:` packages in
  the monorepo) and `ws`. Shiira's Electron main process could load it directly,
  so the separate Connect desktop app is not required.
- Messages today: `pair-request`, `pair-accept`, `offer`, `accept`, `decline`, …
  **No link/URL message type exists.** Unknown types parse to `null` on both
  sides, so a new `link` type would be ignored by stock Connect apps.
- Default mailbox (store-and-forward relay for envelopes):
  `https://peerpayload-connect-mailbox.onrender.com`, hosted by the
  PeerPayload author. The server source is in `connect/mailbox` if Shiira
  self-hosts one.

- **Identity creation uses the native engine.** `ppkeygen`
  (`engine/src/keygen.cpp`) writes an Ed25519 key and self-signed certificate
  (`device.crt`/`device.key`) on both desktop (`execFileSync`) and Android
  (JNI `runKeygen`). The X25519 `box.key` is generated in JS/Kotlin. Peers only
  check that a card's certificate parses, holds an Ed25519 key, and that its
  SHA-256 equals the device ID (`protocol/device.js` `deviceKey`). Validity
  dates and the self-signature are only relevant to the engine's mutual TLS for
  files.

**Implication:** a links-only v1 needs the protocol, envelope and mailbox
layers, one new message type, and a non-native certificate generator: a
hand-built DER certificate signed with Node `crypto` on desktop, and BouncyCastle
`X509v3CertificateBuilder` on Android (bcpkix is already a dependency). No
native engine, NDK build or OpenSSL is required. File transfer would pull in
all three. Apache-2.0 code is GPL-3.0-compatible; keep its NOTICE and mark
modified files.

### Shiira desktop version inventory

- Root `package.json`: `0.6.0`.
- `installer/package.json`: `0.2.6-alpha`.
- `installer/main.js:369` hard-coded `0.2.5-alpha`; `:618` and `:620` fall back
  to `0.2.5-alpha`.
- `installer/renderer/index.html:43`: `v0.2.4-alpha`.
- Workflow: `.github/workflows/build-release.yml`.

## Decisions made (2026-12-20)

- **Android base: Bansify Browser** (GPL-3.0), replacing Cesium (no license).
- **PeerPayload on both platforms:** desktop uses the vendored JS protocol and
  core; Android uses PeerPayload's Kotlin protocol and mailbox client. Both
  speak the same wire format and the `shiira-link` message.
- **v1 scope: links only.** Pair devices, then send a page URL and title. The
  receiver confirms before opening. No files, no native engine.
- **Mailbox:** PeerPayload's hosted mailbox
  (`peerpayload-connect-mailbox.onrender.com`).
- **Android package identity:** `com.skonester.shiira.browser`, matching the
  desktop `appId`. A fork cannot keep `com.bansify.browser`: it would clash
  with Bansify's own app and its signing key, and violate the trademark
  condition. Fresh install; no Bansify data migration. Version restarts at
  `versionCode 1`.
- **Bansify Sync is replaced, not kept.** Bansify Account, its sync API,
  updater, feedback/report endpoints and service links are removed or disabled.
  PeerPayload is the only cross-device channel.

## Progress

### Done (2026-12-20): desktop link-sharing core, no UI yet

- Vendored PeerPayload `protocol/` and `connect/core/{identity,envelope,
  pairing,contacts,mailboxClient}.js` into `src/main/connect/peerpayload/`
  with LICENSE, NOTICE and a README listing every change.
- `src/main/connect/device-certificate.js`: pure-JS Ed25519 self-signed
  certificate, replacing `ppkeygen`.
- New `shiira-link` message `{ linkId, url (http/https, ≤8192), title? (≤300) }`
  in `protocol/messages.js`. **The Android client must mirror this exactly**
  in its Kotlin `Messages.kt`.
- `src/main/connect/link-share-node.js`: setup, invite, add contact,
  remove contact, `sendLink`, and a `link` event. Links are accepted only
  from paired contacts, deduplicated by `linkId`, and their URLs are
  re-validated (no `javascript:`, `file:`, `data:`, internal schemes or
  embedded credentials). Default mailbox: PeerPayload's hosted one.
- Added the `ws` dependency.
- Tests: `tests/link-share.test.js` covers certificates, URL and title
  sanitizing, pairing and sending both ways over two local mailboxes,
  single-use invites, unpaired senders and redelivery. 
  `tests/peerpayload-protocol.test.js` runs upstream's protocol tests against
  the vendored copy. The mailbox server is vendored as a test fixture in
  `tests/fixtures/peerpayload-mailbox/`. `npm test`: 278/278 passing (includes restart-reconnect test).
- Credits: `credits.md` and `THIRD_PARTY_NOTICES/peerpayload-APACHE-2.0.txt`.

### Done (2026-12-20): Shiira for Android from Bansify Browser

- Imported Bansify's Android project into `android/` (`app/`, Gradle files);
  `server/`, `web/`, `.github/`, `fastlane/` and docs not imported. The
  unchanged import built (`assembleDebug`) before any change.
- Identity: `com.skonester.shiira.browser`, `versionCode 1`,
  `versionName 0.1.0`, project name "Shiira". Packages moved; every `Bansify`
  identifier, string and internal key renamed to Shiira (fresh install, so no
  data migration). Built-in extension ID `cookie-sync@shiira.browser`.
- Icons: launcher (adaptive and legacy), monochrome, notification and TV banner
  regenerated from `assets/shiira.png` (`android/tools/make-launcher-icons.cjs`).
  Unused Bansify artwork deleted.
- Bansify services disconnected: `data/UpstreamServices.kt` makes every
  inherited request to `*.bansify.com` fail closed, and the updater is off
  (`selfUpdateEnabled` defaults to false, and updater HTTP is blocked).
  Report-reply jobs stay unscheduled. The account, services, feedback and
  bug-report screens and the home services/report cards are removed or
  redirected. Sign-in entry points open Settings > Devices. Feedback goes to
  `github.com/skonester/Shiira/issues`. `github.com/Bansify/browser` links
  now point at `skonester/Shiira`. Upstream authors credited under
  "Based on Bansify Browser".
- PeerPayload on Android: new `:peerpayload` module with PeerPayload's Kotlin
  protocol, mailbox client and contacts (BouncyCastle certificate instead of the
  native keygen, plus `Message.ShiiraLink`), and Shiira's `LinkShareNode`.
  `app/.../devices/ShiiraDevices.kt` makes it opt-in.
  `ShiiraDevicesScreen` handles turning sharing on, pairing links (copy/share or
  paste), the device list with safety codes, removing devices, and "Send current
  page" (never from private tabs). `IncomingLinkDialog` asks before opening.
- Tests: `:peerpayload:testDebugUnitTest`, 17 passing (upstream
  vectors 9, Shiira desktop-to-Android `shiira-link` vectors 6, helpers 2). Vectors
  come from `tests/make-android-vectors.js` (desktop code).
- Builds: `:app:assembleDebug` and the minified `:app:assembleRelease` (R8,
  unsigned) both succeed. `:app:testDebugUnitTest`: 188/189 pass on Windows.
  `FilePickerHelperTest.stageUriForGeckoUpload_returnsReadableFileUriWithCleanName`
  also fails on unmodified Bansify here (Windows temp path in the file name), so
  it was not introduced by Shiira. `Phase2FeaturesTest`'s database name was
  shortened because the longer package name pushed Robolectric's temp path past
  Windows `MAX_PATH`.
- Local builds: this machine's scoop Gradle cache has a corrupt
  `caches/9.3.1/generated-gradle-jars/gradle-api-9.3.1.jar` (settings script
  fails with "Unresolved reference 'uri'", also in unmodified Bansify). Delete
  that folder or build with a separate `GRADLE_USER_HOME`.
- Attribution: `THIRD_PARTY_NOTICES/bansify-browser-GPL-3.0-NOTICE.txt`,
  `credits.md`, `android/README.md`.

### Done (2026-12-21): Devices on both sides, fixes, desktop 1.0.0

- **Android onboarding crash fixed.** "Get started" crashed with
  `NoSuchMethodError` on `FlowRow` (OnboardingStepCards.kt:195). GeckoView 162
  pulls newer AndroidX (core 1.19, lifecycle 2.11) onto the runtime classpath,
  which dragged Compose to 1.11 while the app was compiled against the 2024.09
  BOM (Compose 1.7). The BOM is now `2026.06.01` (Compose 1.11.4, Material3
  1.4.0) so both classpaths agree. `OnboardingCustomizeStepTest` renders every
  onboarding step. Keep the BOM in step when GeckoView is updated.
- **Branding:** the home tagline, settings footer and welcome badge say "Quiet
  by default", matching the desktop welcome screen; "Made in India" is gone.
- **Desktop Devices** (`src/main/connect/devices-service.js`,
  `src/renderer/modules/devices.js`): opt-in, keys stay in the main process,
  IPC only for trusted browser chrome. Settings > Devices shows a pairing QR
  code (`qrcode`) and link, pastes links, lists devices with safety codes and
  removes them. "Send to <device>" in the tab menu and command bar; private
  tabs offer no targets. Incoming pages wait in the main process and prompt
  (sender, title, URL, Open/Dismiss) in the front window. Tests:
  `tests/devices-service.test.js` and `npm run test:devices:electron` (real
  Electron, local mailbox, a second node as the phone: pair, compare safety
  codes, receive with prompt, send, private tab refused, turn off).
- **Android Devices:** "Scan pairing code" (ZXing, Apache-2.0; camera asked
  for only when scanning, camera hardware optional) and this phone's own
  pairing QR. `DevicesActionActivity` handles `peerpayload://pair#…` links
  (confirm before pairing) and the share sheet ("Send to device", choose a
  paired device). The page menu has "Send to device"; private tabs are
  refused. `DevicesRequestTest` covers the intent parsing.
- **Decision on `peerpayload://` links on desktop:** pasted into Settings only.
  Desktop never registers the scheme; on Android, opening one asks first.
- **Desktop 1.0.0:** `package.json`, lockfile, legacy `installer/` metadata and
  UI, and its hard-coded `0.2.5-alpha` fallbacks (now `app.getVersion()`).
  `tests/release-version.test.js` keeps them in step. README has 1.0.0 notes,
  PRIVACY.md describes the mailbox, credits list `ws`, `qrcode` and ZXing.
- **Release workflow:** unchanged. A push to `main` runs electron-builder with
  `--publish always`, which uploads to a **draft** GitHub release (the
  electron-builder default), so 1.0.0 goes public only when the draft is
  published.
- **Real-device pairing works** (user-tested): desktop and phone pair and send
  pages over the hosted mailbox.
- **Rebrand finish:** Android reports 1.0.0 (local default `versionName`,
  checked against `package.json` by `tests/release-version.test.js`). The
  update card's channel badge opens github.com/skonester/Shiira. The "Shiira"
  home shortcut points there too, and older installs are rewritten off
  bansify.com on start. The "Based on Bansify Browser" row is removed from
  Support & feedback and Help (it stays in About, as the GPL attribution).
  Help/feedback text and crash-report links point at Shiira's GitHub issues.
- **Themes:** Android offers the seven desktop themes (Shiira Night, Pearl,
  Classic Dark, Abyssal Red, Steelheart, Rustveil, Sakura Shadow;
  `ui/theme/ShiiraThemes.kt`). Dark mode uses the desktop colours unchanged;
  light mode keeps each accent on light surfaces. Shiira Expressive, the
  Bansify palettes and Material You wallpaper colours are gone; saved older
  values load as Shiira Simple + Shiira Night. The Expressive drawing code
  is now unreachable and can go with the dead-code cleanup.

- **Live install check (moto g power 5G 2024, Android 15, over adb):** cold
  start clean (~2 s); themes switch in light and dark; shortcut, channel badge,
  About, Help, share target and malformed pairing links all behave. Fixed
  during it: settings section titles and accents now follow the theme; About
  shows the Shiira logo instead of Bansify's "B" and no longer claims "Sync";
  with the updater off, "Check now" says Android updates aren't published yet
  instead of blaming the server.

Still to do:

- Background/resume check on the phone for Devices (needs re-pairing; the
  reinstall wiped the old pairing).
- Bansify indigo is still hard-coded in a few non-settings places (video
  player overlay, Discover, tab thumbnail fallback, Gecko container).
- Android release signing and Shiira's own APK release workflow (Bansify's
  workflows were not imported).
- Dead Bansify code (account, sync, report and updater classes and their
  strings) is unreachable but still compiled. Delete it once the fork settles.
- Packaged desktop build check (`npm run build:win`) and the existing Electron
  smoke suites against the packaged 1.0.0 app.
- Optional: interop check against stock PeerPayload Connect (it should pair and
  ignore `shiira-link`).
- `FilePickerHelperTest.stageUriForGeckoUpload_returnsReadableFileUriWithCleanName`
  fails on unmodified Bansify too; not caused by the fork.

## Implementation sequence

### 1. Establish source and release baselines

- Record Bansify provenance and attribution, and its third-party licenses.
  Done: GPL-3.0, trademark condition noted.
- Identify the exact PeerPayload Connect revision and inspect its Kotlin/JS
  protocol tests, Android engine/JNI build, desktop integration surface, and
  release constraints before selecting a reuse boundary.
- Agree on v1 cross-device actions, consent/confirmation behavior, and whether
  the two browsers exchange only links or other data.
- Inventory all desktop version/alpha strings, including root `package.json`
  and lockfile, release notes, installer subproject metadata and hard-coded
  fallbacks, installer UI, and release workflow. The installer currently has
  `0.2.6-alpha` metadata and older alpha fallbacks/UI text; do not leave these
  conflicting with a stable desktop release.
- Review release automation before changing the version: the current workflow
  runs on every push to `main` and invokes electron-builder with
  `--publish always`. Ensure the `1.0.0` publish is intentional and artifacts
  are not prematurely released.

### 2. Establish the Android project in `android/`

- Import the authorized Android browser source with its history/provenance
  documented. Build and test it unchanged first; keep the desktop browser
  build independent.
- Rebrand visible UI and resources to Shiira: launcher/adaptive icons, app
  label, onboarding, menus, themes, notifications, localized strings, README,
  and package/release presentation. Search for Bansify branding in source,
  resources, tests, metadata, and generated assets. Remove Bansify service
  integrations (see findings).
- Apply the agreed application/package identity strategy and data migration
  plan. Avoid broad renames of persisted preference/database keys unless a
  tested migration is included.
- Verify GeckoView, ABI support, minimum/target SDK, permissions, signing,
  backup/data-extraction rules, privacy disclosures, and release artifact
  naming for Shiira.

### 3. Add PeerPayload interoperability

- Implement the chosen boundary behind a small browser-facing interface; keep
  network/protocol work out of Compose UI and Electron renderer code.
- Reuse PeerPayload pairing, identity/key storage, encrypted transfer, and
  transport rather than inventing a parallel wire format. Keep device trust
  and transfer consent visible; validate received data before handing it to
  browser navigation or file handling.
- On desktop, integrate through a reviewed main-process/service boundary and a
  narrow, validated IPC API. Do not expose keys, arbitrary filesystem access,
  or general network controls to web content.
- Preserve PeerPayload protocol-vector and Kotlin interoperability tests.
  Document connection behavior, offline/relay limitations, permissions,
  background-service/battery impact, and recovery/revocation limitations.

### 4. Prepare and ship desktop `1.0.0` stable

- Update desktop package and lockfile to `1.0.0`, align installer metadata and
  displayed/fallback versions, and remove alpha wording from release-facing
  docs and UI. Preserve historical changelog entries.
- Define release tags/notes and adjust the current publish workflow if needed
  so the stable release only publishes from the intended release event.
- Update Shiira's README/platform/status messaging to describe the Android
  companion accurately; do not claim cross-device capabilities until tested
  end to end.
- Treat Android's version independently unless a coordinated release number
  has been agreed; never lower its `versionCode`.

### 5. Verify before calling it stable

- Desktop: run `npm test`, relevant Electron smoke tests, and Windows/macOS/
  Linux packaging checks. Verify installer displays `1.0.0` without alpha
  fallbacks and release artifacts are named/versioned correctly.
- Android: run unit tests and debug/release builds; test install/upgrade and
  app-data behavior on supported Android versions and architectures.
- Interop: test pairing and the agreed action in both directions between
  Shiira desktop and Android, including same-network and relay/offline cases,
  rejected transfers, malformed input, app restart, and loss of connectivity.
- Privacy/security: verify no data moves without user action, private browsing
  remains excluded, secrets stay in platform-secure storage, and permissions
  and disclosures match actual behavior.

## Completion criteria

- `android/` contains the buildable Shiira Android project (from Bansify) and
  project-specific build/test instructions.
- Android is recognizably Shiira, with its upgrade/data behavior and licensing
  decisions documented.
- The agreed, user-consented PeerPayload-backed action works both ways between
  desktop Shiira and Android, with tests and documented failure behavior.
- Desktop metadata, installer UI, docs, and release artifacts consistently
  identify `1.0.0` as stable; no alpha fallbacks remain in the release path.
- Desktop and Android release checks pass, and the published claims match the
  behavior actually verified.
