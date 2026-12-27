# Credits & Attributions

This document credits the contributors, historical creators, and underlying libraries of the modern **Shiira Browser**.

---

## Modern Project Summary & Licensing

The modern **Shiira Browser** is a fully Electron-based web browser reimagining and homage to the classic Mac OS X Shiira web browser.

* **Core Shell & Execution Engine**: Developed on top of **Electron**, **Chromium**, and **Node.js**.
* **Modern Codebase License**: The reimagined Electron repository and all its modern, functional browser modules are released under the **GNU General Public License v3 (GPL-3.0-only)**.

---

## Forgeworks Interactive Limited Attribution (MIT License)

Custom additions, branding themes (such as **Shiira Night**), specific visual assets, and tailored Electron window styles are designed and maintained by **Forgeworks Interactive Limited**. These specific contributions and tailored assets are released under the terms of the **MIT License**.

```text
MIT License

Copyright (c) 2026 Forgeworks Interactive Limited

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Silver Browser Attribution (Apache License 2.0)

Shiira's **Shield** (encrypted DNS / DNS-over-HTTPS) feature and the **Safe Folder** and PIN/Touch ID unlock gate of the **Vault** are adapted from [Silver Browser](https://github.com/nichin-labs/silver) by **Hitroo Labs**, released under the Apache License 2.0. The adapted code was reworked to fit Shiira's existing architecture (plain JS/CommonJS instead of TypeScript, Shiira's own OS-keychain-backed encryption key instead of Silver's machine-fingerprint key, Shiira's own UI panel/menu conventions). Silver Browser's "Ghost" AI agent and everything that supports it were **not** used anywhere in Shiira.

A verbatim copy of the Apache License 2.0 is included at [`THIRD_PARTY_NOTICES/APACHE-2.0.txt`](THIRD_PARTY_NOTICES/APACHE-2.0.txt), as required by the license.

---

## Zenium Attribution (Apache License 2.0)

Shiira's first-run setup, settings layout, and custom color wheel were adapted from the corresponding Zenium browser features by Bennett Buhner. The implementation was rewritten for Shiira's plain JavaScript renderer and existing browser preferences. Zenium is licensed under the Apache License 2.0; its license and copyright notice are included at [`THIRD_PARTY_NOTICES/zenium-APACHE-2.0.txt`](THIRD_PARTY_NOTICES/zenium-APACHE-2.0.txt).

## Bansify Browser Attribution (GPL-3.0-only)

Shiira for Android (the `android/` folder) is a modified version of [Bansify Browser](https://github.com/Bansify/browser), a GeckoView browser by **BansifyOfficial**, **Pawan Kumar Meena** and contributors, under the GNU General Public License v3 (GPL-3.0-only). It is renamed and re-iconed as Shiira, as Bansify's trademark terms require of forks. Bansify Account, Sync, report servers and the self-updater are disabled, and device pairing uses PeerPayload Connect instead. See [the Bansify Browser notice](THIRD_PARTY_NOTICES/bansify-browser-GPL-3.0-NOTICE.txt) and [the full license](THIRD_PARTY_NOTICES/GPL-3.0.txt).

## PeerPayload Attribution (Apache License 2.0)

Device pairing, contact cards, end-to-end encrypted envelopes and the mailbox client used to send pages between Shiira devices (desktop and Android) come from [PeerPayload](https://github.com/Aditya-Karn234/PeerPayload) Connect, copyright 2026 **Aditya Karn**, under the Apache License 2.0. Shiira vendors the protocol and part of Connect's client core in `src/main/connect/peerpayload/`, replaces the native key generator with a JavaScript one, and adds its own link message; the changes are listed in that folder's `README.md`. On Android, its Kotlin protocol and mailbox client are in `android/peerpayload/`, with the same changes listed in that folder's `README.md`. The license and NOTICE are included at [`THIRD_PARTY_NOTICES/peerpayload-APACHE-2.0.txt`](THIRD_PARTY_NOTICES/peerpayload-APACHE-2.0.txt).

## Orbe Attribution (MIT License)

Browser bookmark readers, the Netscape HTML parser, clean-link copying, Zap selector validation, keep-alive site rules, and synthetic bookmark fixtures are adapted from [Orbe](https://github.com/amadoubaui/orbe), copyright (c) 2026 **Amadou Ba (PIXEWORK)**, under the MIT License. The MRU switcher, Boosts editor, split layouts, capture tools and background media workflows were adapted to Shiira's existing renderer and session architecture. The complete license is included in [`THIRD_PARTY_NOTICES/orbe-MIT.txt`](THIRD_PARTY_NOTICES/orbe-MIT.txt).

The shortcut canonicalizer and defaults/override/conflict workflow, host/path routing rules, and Little-window promotion workflow also follow Orbe's `shortcuts.js`, `prefs.js` and `little.js`. Little Shiira reuses Shiira's existing sandboxed webviews and player, with its own English UI and main-process delivery acknowledgements.

Profiles per Space follow Orbe's persistent Chromium session model. Notes text blocks and sanitization, Easel item types and geometry bounds, safe image handling, and document export behavior are adapted from Orbe's `sessions.js`, `notes.js` and `easels.js`. Shiira supplies its own shared-sidebar merge protocol and English editors while preserving the existing player design.

---

## Silas Attribution (MIT License)

The downloads panel, the confirmation step for downloaded programs, and the one-day lifetime of the ad-block lists are adapted from [Silas](https://github.com/redtied/Silas), copyright (c) 2026 **Silas**, under the MIT License. Find in page, the link preview, load error pages, and restoring the scroll position of sleeping tabs follow Silas's behavior and were written for Shiira's `<webview>` renderer. Silas's AI agent, wallet, chat and licensing were **not** used. The complete license is included in [`THIRD_PARTY_NOTICES/silas-MIT.txt`](THIRD_PARTY_NOTICES/silas-MIT.txt).

---

## Bundled fonts (SIL Open Font License 1.1)

- [Onest](https://github.com/googlefonts/onest), copyright 2021 The Onest Project Authors, is the interface font. License: [`THIRD_PARTY_NOTICES/onest-OFL.txt`](THIRD_PARTY_NOTICES/onest-OFL.txt).
- [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), copyright 2020 The JetBrains Mono Project Authors, is used for code and shortcut keys. License: [`THIRD_PARTY_NOTICES/jetbrains-mono-OFL.txt`](THIRD_PARTY_NOTICES/jetbrains-mono-OFL.txt).
- Shiira for Android includes DM Sans, Inter, JetBrains Mono, Lora, Manrope, Outfit, Plus Jakarta Sans and Space Grotesk. Copyrights and license: [`THIRD_PARTY_NOTICES/android-fonts-OFL.txt`](THIRD_PARTY_NOTICES/android-fonts-OFL.txt).

---

## Solamar Attribution (GPL-3.0-or-later)

Shiira's Arc-style sidebar follows [Solamar](https://github.com/Bambeek/solamar) by **Bambeek**: spaces, favorites shared by every space, pinned tabs with folders, today tabs that archive themselves, tab sleep, the command bar, split view, Peek, the Arc importer, and Chrome extension support. The Arc sidebar parser (`src/main/arc-importer.js`) and its tests are adapted from Solamar's `arc-parse.ts`, and the extension service (`src/main/extensions-service.js`) from Solamar's `extensions.ts`; the rest was written for Shiira's plain JavaScript `<webview>` renderer. Solamar is licensed GPL-3.0-or-later and is used here under GPL-3.0, Shiira's own license. Solamar's AI agent and Claude Code server are **not** included.

Chrome extensions use [electron-chrome-extensions](https://github.com/samuelmaddock/electron-browser-shell) and [electron-chrome-web-store](https://github.com/samuelmaddock/electron-browser-shell) by Samuel Maddock, both under the MIT License. See [`THIRD_PARTY_NOTICES/solamar-GPL-3.0-NOTICE.txt`](THIRD_PARTY_NOTICES/solamar-GPL-3.0-NOTICE.txt).

---

## YARC Attribution (GPL-3.0-or-later)

Shiira's expanded Arc migration and command-bar site search are adapted from [YARC / Arc Shell](https://github.com/yenebeb/arc-shell) by **YARC contributors**, using the local `yarc-main` source snapshot. This includes modern and legacy sidebar layouts, all profiles' favorites, archives, copied Arc folders, cached PNG icons, and history read from temporary SQLite copies. The sanitized Arc sample used in tests also comes from YARC. Matching-tab priority, archive search, Shift+Enter split view, and pinned-link Peek follow YARC's behavior and are implemented for Shiira's renderer.

YARC is GPL-3.0-or-later; these adaptations are used under GPL-3.0. See [the YARC notice](THIRD_PARTY_NOTICES/yarc-GPL-3.0-NOTICE.txt) and [the full license](THIRD_PARTY_NOTICES/GPL-3.0.txt).

---

## Historical Roots: The Original Shiira Browser

This modern project stands as a dedicated homage to the classic, open-source **Shiira** browser, which was originally developed for Apple's Mac OS X.

### Who is Makoto Kinoshita?
The original Shiira web browser was created and primarily developed by **Makoto Kinoshita** alongside members of the **Shiira Project**.

* **Identity & Background**: Makoto Kinoshita is a highly respected Japanese software developer, author, and UI/UX expert. He is the founder and president of **HMDT Co., Ltd.**, a software design and engineering firm based in Japan that specializes in iOS, macOS, and Android application development.
* **Influence in the Apple Developer Community**: Within the Japanese macOS and iOS developer community, Kinoshita is a prominent figure. He has authored multiple popular technical books and educational guides on Objective-C, Cocoa, and iOS application development, helping train a generation of Japanese developers.
* **The Shiira Vision**: In 2004, Kinoshita launched the open-source Shiira Project to create a highly flexible, lightweight, and customizable web browser built natively in Cocoa using Apple's WebKit rendering engine. Shiira was built as a modern, feature-rich alternative to Safari, pioneering features that we replicate in our modern homage:
  * **Tab Expose**: A full-window visual grid of all active tabs, allowing users to quickly see and navigate between open pages.
  * **Palette Drawer**: A customizable sidebar drawer containing bookmarked folders, history search, web feeds (RSS), and cache tools.
  * **Tailored Aesthetics**: Comprehensive window themes and custom appearances, allowing users to style the frame.

### Original Shiira Project License (BSD-3-Clause)
The historical Shiira browser was released under the **3-Clause BSD License**. We preserve and acknowledge their licensing terms here for historical continuity and legal integrity:

```text
Copyright © Shiira Project. All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution.
3. Neither the name of Shiira Project nor the names of its contributors may be used to endorse or promote products derived from this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY SHIIRA PROJECT "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL SHIIRA PROJECT BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

---

## Dependency & Third-Party Library Credits

YouTube playback adapts [Litube v4](https://github.com/HydeYYHH/litube) and
[MediaServiceCore](https://github.com/HydeYYHH/MediaServiceCore)'s VisionOS-first
stream selection, shared extraction and bounded recovery to Electron. The
JavaScript stream resolver uses [YouTube.js](https://github.com/LuanRT/YouTube.js)
(MIT), and the adaptive player uses [Shaka Player](https://github.com/shaka-project/shaka-player)
(Apache 2.0 and included component licenses). See
[`THIRD_PARTY_NOTICES/litube-GPL-3.0-NOTICE.txt`](THIRD_PARTY_NOTICES/litube-GPL-3.0-NOTICE.txt).

HLS-only playback for the visionOS and iOS clients, server-issued visitor IDs
and iOS visitor rotation follow [Stream Tube](https://github.com/Avaneesh-Inamdar/Stream-Tube-Desktop)'s
`src/api/streams.rs` (MIT, Copyright (c) 2026 Avaneesh Inamdar). See
[`THIRD_PARTY_NOTICES/stream-tube-MIT.txt`](THIRD_PARTY_NOTICES/stream-tube-MIT.txt).

Playback diagnostics use FastPix, Inc's MIT-licensed Shaka analytics adapter
1.0.7 from the supplied `shaka-player-analytics-main` project, adapted to use
Shiira's local collector. The FastPix cloud core is not bundled. See the
[adapter notes](src/preload/vendor/shaka-player-analytics/README.md) and
[retained MIT license](THIRD_PARTY_NOTICES/fastpix-shaka-analytics-MIT.txt).

Our modern browser shell utilizes the following open-source frameworks and dependencies:

| Dependency | Purpose | License |
| :--- | :--- | :--- |
| [Electron](https://github.com/electron/electron) | Cross-platform desktop application framework | MIT |
| [Chromium](https://www.chromium.org/Home) | High-performance browser rendering engine | BSD / Various |
| [Node.js](https://github.com/nodejs/node) | JavaScript backend runtime | MIT / Custom |
| [better-sqlite3](https://github.com/WiseLibs/better-sqlite3) | High-speed SQLite3 bindings for historical/settings storage | MIT |
| [darkreader](https://github.com/darkreader/darkreader) | Real-time dark mode styles for web content | MIT |
| [electron-log](https://github.com/megahertz/electron-log) | Diagnostic logging utility | MIT |
| [electron-updater](https://github.com/develar/electron-updater) | Seamless over-the-air app updates | MIT |
| [electron-widevinecdm](https://github.com/castlabs/electron-widevinecdm) | Widevine DRM helper for streaming media | MIT |
| [keytar](https://github.com/atom/node-keytar) | Integration with native credential storage (Keychain, Credential Manager) | MIT |
| [ws](https://github.com/websockets/ws) | WebSocket client for the Devices mailbox connection | MIT |
| [qrcode](https://github.com/soldair/node-qrcode) | Draws the Devices pairing QR code | MIT |
| [BoofCV](https://github.com/lessthanoptimal/BoofCV) | Reads pairing QR codes from the camera, and draws them, in Shiira for Android | Apache 2.0 |
| [Trove](https://bitbucket.org/trove4j/trove) (trove4j) | Collections library used by BoofCV | [LGPL 2.1](THIRD_PARTY_NOTICES/trove-LGPL-2.1.txt) |
| [GeckoView](https://geckoview.dev) | Browser engine of Shiira for Android | [MPL 2.0](THIRD_PARTY_NOTICES/geckoview-MPL-2.0.txt) |
| [Bouncy Castle](https://www.bouncycastle.org) | Encryption for paired devices in Shiira for Android | [MIT](THIRD_PARTY_NOTICES/android-libraries.txt) |
| [CameraX](https://developer.android.com/jetpack/androidx/releases/camera) | Camera preview, autofocus and zoom for the pairing-code scanner | Apache 2.0 |
| [three](https://github.com/mrdoob/three.js) | Three.js WebGL library for aesthetic background visual effects | MIT |
| [jimp](https://github.com/jimp-dev/jimp) | Image manipulation utility for processing custom icons | MIT |
| [rcedit](https://github.com/electron/rcedit) | Native executable modification utility for Windows | MIT |
