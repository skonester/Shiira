[Read a review of Shiira Browser](https://www.byearc.workers.dev/browsers/shiira/)

<div align="center">

  <img src="Shiira.png" alt="Shiira Browser logo" width="128" height="128">

  # Shiira Browser

  ### A calm, capable browser for the way you actually browse.

  A modern Electron homage to the classic Shiira browser for Mac OS X — with a dark, customizable interface, powerful tab workflows, and practical privacy tools.

  <p>
    <a href="https://github.com/skonester/Shiira/releases"><strong>Download</strong></a>
    ·
    <a href="https://github.com/skonester/Shiira/issues">Report a bug</a>
    ·
    <a href="https://github.com/skonester/Shiira/discussions">Join the discussion</a>
  </p>

  <p>
    <a href="https://github.com/skonester/Shiira/releases"><img src="https://img.shields.io/github/v/release/skonester/Shiira?display_name=tag&sort=semver&color=8b5cf6&label=latest" alt="Latest release"></a>
    <a href="https://github.com/skonester/Shiira/blob/main/LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0--only-22c55e" alt="GPL-3.0-only license"></a>
    <a href="https://github.com/skonester/Shiira/stargazers"><img src="https://img.shields.io/github/stars/skonester/Shiira?style=flat&color=f59e0b" alt="GitHub stars"></a>
    <a href="https://github.com/skonester/Shiira/issues"><img src="https://img.shields.io/github/issues/skonester/Shiira?color=38bdf8" alt="Open issues"></a>
    <a href="https://www.electronjs.org/"><img src="https://img.shields.io/badge/built%20with-Electron-47848f?logo=electron&logoColor=white" alt="Built with Electron"></a>
  </p>

  <img src="github.png" alt="Shiira Browser interface" width="820">

</div>

> [!NOTE]
> Shiira is in active development and is best used as a secondary browser while the project matures. Please report bugs and unexpected behavior with your operating system, Shiira version, and reproduction steps.

## At a glance

| | |
| --- | --- |
| **Engine** | Chromium 156 via Castlabs Electron 45 ([runtime maintenance](docs/runtime.md)) |
| **Release** | `1.0.0` |
| **Platforms** | Windows · macOS · Linux |
| **License** | GPL-3.0-only |
| **Best for** | Tab-heavy workflows, customization, and focused browsing |

## Why Shiira?

Shiira is built for people who want a browser that feels like *their* workspace. It pairs a focused dark interface with the browser features you depend on every day, without turning the window into a dashboard.

|  |  |
| --- | --- |
| **Organize your attention** | Spaces, favorites, pinned tabs, folders, split view, Peek, and an archive for tabs you have not used recently. |
| **Make it yours** | Shiira Night, themes, a custom color wheel, flexible sidebar/top-tab layouts, and configurable startup behavior. |
| **Browse with confidence** | Native ad blocking, cosmetic filtering, private tabs, site-permission controls, cache tools, and secure password storage. |
| **Keep your workflow moving** | Command bar, Tab Expose, Chrome extension support, Arc import, bookmarks, history, RSS, and session restore. |

## Feature highlights

### A better way to manage tabs

- **Spaces** keep separate projects in their own tab sets, names, emoji, and colors.
- **Profiles per Space** separate website logins, storage, permissions, history, favorites and extensions. Create or rename a profile in the Space editor. Existing data stays in Default.
- **Live sidebar updates** share Spaces, pinned tabs, folders, favorites and the archive between windows, merging independent edits while each window keeps its active page.
- **Favorites, pinned tabs, and folders** stay available across restarts.
- **Today tabs** automatically move inactive tabs to the Archive.
- **Split view** places up to four pages in columns, stacked rows or a grid, while **Peek** previews links without interrupting the page you are reading.
- **Tab sleep** releases memory from tabs you are not using, then reloads them at the same scroll position when you return.
- **Tab Expose** gives you a visual overview of every open tab.

### Practical browser tools

- **Browser bookmark import** from Chrome, Edge, Brave, Vivaldi, Opera, Chromium, Firefox, Safari or an HTML export. Preview a source/profile, then choose a new Space, current Space or the bookmarks bar. Pinned bookmarks start asleep. **Arc migration** also brings spaces, nested pinned tabs, all profiles' favorites, optional Today tabs and history, archived tabs, and cached icons into Shiira's Default profile; assign different profiles to imported Spaces afterwards.
- **Recent-tab switcher** with Ctrl+Tab, clean link and Markdown copying, Space export, area/full-page capture, per-site CSS **Boosts and Zap**, localhost developer mode, automatic picture-in-picture and sidebar media controls.
- **Little Shiira** opens quick pages with Ctrl/Cmd+Alt+N and promotes them into a chosen Space. **Link Routing** sends links from other apps to a Space or Little window. **Settings → Keyboard Shortcuts** records custom bindings, resolves browser-command conflicts and resets defaults.
- **Notes and Easels** open from the pen button or command bar. Write formatted notes and checklists, or arrange text, drawings, shapes, images and page captures on a canvas. Documents autosave locally by profile, preserve concurrent edits through Save as copy, and export to text or PNG.
- **Tab to Search** in the command bar: type a site such as `youtube` or `github`, press `Tab`, then enter your query. Search archived tabs too, or use `Shift+Enter` to open a webpage result in split view. Brave, Scira and DuckDuckGo shortcuts use Shiira's internal search tab.
- Manifest V3 **Chrome extensions** from the Chrome Web Store.
- Search inside the home tab with **Brave Search API**, **Scira AI API** (Web, Reddit, X, and People), or **DuckDuckGo Quick** instant answers. Add Brave and Scira keys in **Settings → Search**; keys stay in the operating system keychain. Brave and Scira automatically search their websites in the same tab if their APIs fail. See [search setup](docs/search.md).
- **Downloads panel** with progress, pause, resume, cancel and retry. Downloaded programs wait for your confirmation before they reach your folders.
- **Find in page, printing and complete page saving**, plus a link preview that shows where a link goes before you click it.
- Bookmarks bar, favorites launcher, searchable history, RSS, and session restore.
- Cache, cookies, site storage, downloads, permissions, passwords, and update controls.

### Privacy without ceremony

- Network and cosmetic ad blocking powered by a bundled filtering engine, with filter lists that update daily.
- Direct YouTube playback without YouTube's ads, using the HLS streams YouTube serves to its Apple apps, with adaptive buffering, source recovery and a built-in YouTube-player fallback. See the [playback audit](docs/litube-playback-audit.md) and [live test notes](docs/youtube-live-test-2026-11-14.md).
- Private tabs that keep extensions disabled.
- Optional clear-on-exit cache behavior and straightforward browsing-data controls.
- Password storage backed by the operating system keychain.

Password Anvil and the bookmarks bar are app-wide tools. Vault autofill is enabled only in Default; other profiles do not receive its credentials automatically. Notes, Easels and shared sidebars are local to this installation, with no cloud account or cross-device sync.

## Latest release — `1.0.0`

Version 1.0.0 is Shiira's first stable release. It adds **Devices**: send the page you are reading between Shiira on your computer and Shiira on your Android phone.

### New

- **Devices** (**Settings → Devices**). Turn it on, choose **Show pairing code**, and scan the code with Shiira on your phone. Paired devices show a safety code on both sides; if the codes match, nobody is in between.
- **Send a tab to your phone** from the tab's right-click menu or the command bar (**Send Tab to …**). Private tabs are never sent.
- **Pages from your phone ask first.** A page sent from your phone shows who sent it and its address, with **Open** and **Dismiss**. Nothing opens by itself.
- Devices is off until you turn it on. Pages are end-to-end encrypted and pass through the [PeerPayload](https://github.com/Aditya-Karn234/PeerPayload) mailbox, which cannot read them. Only links are shared: no history, passwords or bookmarks. See the [privacy policy](PRIVACY.md).

### Shiira for Android (preview)

The [`android/`](android/) folder contains Shiira for Android, a GeckoView browser based on [Bansify Browser](https://github.com/Bansify/browser) (GPL-3.0). It pairs with the desktop app by scanning the pairing code, and can send pages with **Send to device** in the page menu or the Android share sheet. It is a preview: build it from source as described in [`android/README.md`](android/README.md).

### Release checks

- On Windows, all desktop unit tests pass, along with a new Electron smoke test that pairs a second device through **Settings → Devices** and sends pages both ways over a local mailbox.
- Devices was not tested between a real phone and a real computer over the hosted mailbox.
- macOS and Linux builds and paid DRM streaming services were not tested.

## Previous releases

<details>
<summary><strong><code>0.6.0</code> — Downloads, find in page, print, and tabs that survive updates</strong></summary>

Version 0.6.0 adds everyday browser tools that were missing, keeps the ad blocker current, and stops updates from losing your open tabs.

### New

- **Downloads panel** (`Ctrl+J`). Follow progress, pause, resume, cancel or retry a download, and show finished files in their folder. Programs and scripts, such as `.exe` and `.bat` files, are held outside your folders until you choose **Keep**. Private downloads never appear in the saved list.
- **Find in page** (`Ctrl+F`) with a match count. Each tab keeps its own search.
- **Print** (`Ctrl+P`), also in the main menu and the command bar.
- **Link preview.** Hover over a link to see its address at the bottom of the page, with the site name emphasized.
- **Error pages.** When a page fails to load, Shiira explains why in plain language and offers Reload and Go back.

### Fixed and improved

- **Open tabs survive updates.** The saved session was tied to the app version, so every update lost your tabs. Version 0.6.0 also restores tabs saved by earlier releases.
- **Ad-block lists update daily.** They were previously downloaded once and never refreshed. Updates apply while you browse, and a failed update keeps the lists you already have. **Settings → Privacy and Security** shows when they last changed.
- **Copy buttons on websites work.** Reading your clipboard is still blocked for websites.
- **Saving a page keeps the whole page** (right-click → Save Page As, or the command bar), either with its images and styles or as a single MHTML file. PDFs and images are saved as the original file.
- **Sleeping tabs remember where you were** and return to the same scroll position.
- **Cleaner, more readable text.** The interface now uses [Onest](https://github.com/googlefonts/onest) throughout, replacing the decorative Cinzel lettering on buttons, menus and dialogs. Fonts ship with the app, so Shiira no longer contacts Google Fonts when it starts.
- **Shiira Palettes has its own icon** instead of sharing the bookmark icon.
- **Newer browser engine:** Castlabs Electron `45.5.0+wvcus` with Chromium `156.0.8078.109`, up from `45.2.1+wvcus` with Chromium `156.0.8078.75`.

Find in page, Print and Downloads can be changed in **Settings → Keyboard Shortcuts**. If you had already assigned one of their keys to another command, your choice is kept. Websites with their own `Ctrl+F` or `Ctrl+P`, such as Google Docs, can still use them.

The downloads panel, program confirmation and daily list updates are adapted from [Silas](https://github.com/redtied/Silas) (MIT). See the [credits](credits.md).

> [!IMPORTANT]
> **Google sign-in can still be rejected** with "This browser or app may not be secure". This release does not change that. See [website sign-in compatibility](docs/site-sign-in.md).

### Release checks

- On Windows, all **264 unit tests** and the Electron smoke suites pass, and six of those suites also pass against the packaged app.
- The live YouTube test failed once when a video's first load dropped and had to recover, then passed three repeat runs.
- macOS and Linux builds and paid DRM streaming services were not tested.

</details>

<details>
<summary><strong><code>0.5.0</code> — Reliable YouTube playback and native sign-in popups</strong></summary>

Version 0.5.0 makes YouTube playback reliable when signed out and replaces the old sign-in modal with real website popups.

### YouTube playback

- **Seeking works.** Earlier releases built DASH streams from the iOS and visionOS clients. YouTube cuts those URLs off after about 1 MB unless the request carries a proof-of-origin token, so playback stopped and every seek outside the buffer failed with HTTP 403. Shiira now plays these clients' HLS manifests, which need neither a token nor the player-script solver.
- **Fewer bot checks.** visionOS requests carry a visitor ID issued by YouTube instead of a locally generated one. The iOS client rotates to a fresh visitor when YouTube leaves out the HLS manifest, and keeps the first one that works.
- **Audio starts.** YouTube labels every HLS segment `seg.ts`, whatever its real format. Shiira now reports each segment's container (MPEG-TS, fMP4 or packed AAC) so the player buffers audio correctly.
- visionOS and iOS now come first in the client order, ahead of the web clients.

In a signed-out live test of the same 16-minute video that failed in 0.4.0, Shiira played 1080p60 in about one second, completed all four seek scenarios, and made 92 media requests without one failure. 0.4.0 lost 90 of 295 requests to HTTP 403. Only that one video was tested. This approach follows [Stream Tube](https://github.com/Avaneesh-Inamdar/Stream-Tube-Desktop) (MIT).

### Website sign-in

- **Native site popups.** Login and other popups that a page requests open as real windows in the originating page's profile, including private tabs. They keep `window.opener`, cross-origin messaging, referrers, form submissions and named windows. The old sign-in modal, which loaded popup URLs in an unrelated view, has been removed.
- **Browser identity.** Shiira reports the installed Chromium version and the real operating system, without Electron or Shiira product tokens, and disables Blink's automation indicator.
- Regular new-tab links still open in Shiira's tab strip.

> [!IMPORTANT]
> **Google sign-in can still be rejected.** Google may still answer "This browser or app may not be secure", for example on Scira's **Continue with Google**. The cause has not been found. See [website sign-in compatibility](docs/site-sign-in.md).

### Release checks

- The Windows release workflow runs a new sign-in smoke test against two local origins, covering popups, cross-origin messages, form POSTs and profile isolation.
- Local verification passed **240 unit tests** and the YouTube Electron smoke test.

</details>

<details>
<summary><strong><code>0.4.0</code> — Litube-based playback recovery and faster startup</strong></summary>

- YouTube media requests retain Litube-style pre-roll availability deadlines, adaptive query ranges, and same-source POST compatibility after a refused GET. Shaka retries temporary failures before source recovery.
- Pre-roll handling includes modern ad slots and forecasting ads with unknown duration. Buffering alone no longer unloads the player. Equal challenges share evaluation, and VOD HLS path challenges are resolved.
- The separate WEB_SAFARI route preserves its request/media identity. Playback confirmation requires a decoded frame from Shiira's player; local diagnostics identify extraction, transport and player failures.
- YouTube player DOM rebuilds retain the loaded stream. Terminal failures show a retry choice; native YouTube playback requires selecting its button.
- Startup enables persistent V8 compilation caching before loading the main application, covering CommonJS and ES modules.
- A lightweight splash uses the bundled Shiira logo while the browser prepares its initial tab.
- The UI preload sets the home screen's dark canvas before renderer initialization. Remote fonts wait until initial readiness, and the splash timeout waits for first paint.
- Graphics selection uses Chromium's platform defaults and driver restrictions instead of forcing Vulkan on every operating system.

The [Litube playback audit](docs/litube-playback-audit.md) records the remaining gaps in the adaptation.

</details>

<details>
<summary><strong><code>0.3.9</code> — Chromium 156 engine upgrade and native Shorts playback</strong></summary>

Version 0.3.9 brings a major browser-engine upgrade, fixes YouTube Shorts compatibility, and updates clipboard handling, password-storage dependencies, packaging, and release checks.

> [!IMPORTANT]
> **Scira API key support is still under investigation.** This release does not resolve the Scira API integration issue. Scira website searches remain available, with Web, Reddit and X source selection preserved. When an API request fails or no key is configured, Shiira opens Scira's website in the same tab.

- **Browser-engine upgrade:** moved from Castlabs Electron `39.0.0+wvcus` / Chromium `142.0.7444.52` to Castlabs Electron `45.2.1+wvcus` / Chromium `156.0.8078.75`, with embedded Node.js `24.22.1`. The application and packaged builds use the same pinned Castlabs runtime. See [runtime maintenance](docs/runtime.md) for the update policy and Castlabs' release cadence.
- **Native YouTube Shorts playback:** disabled Shiira's built-in ad blocking and Litube stream replacement on `/shorts` pages by default, so Shorts uses YouTube's own player and scrolling feed.
- **Navigation between Shorts and watch videos:** entering Shorts releases the replacement player and its pending media work, including when switching to the same video without a page reload. Returning to a regular watch page restores filtering and Litube playback. Direct Shorts loads receive the same exception.
- **Clipboard compatibility:** updated Copy image for Electron's asynchronous clipboard API, covering both image URLs and image data. Failed clipboard writes report an error instead of being treated as successful copies.
- **Password-storage compatibility:** upgraded `better-sqlite3` to `13.1.1` and verified encrypted password creation, updates and deletion with the new runtime. SQLite and keytar use Node-API binaries, avoiding a rebuild for each Electron ABI.
- **Widevine initialization:** restored explicit component initialization in the background, allowing the browser to open while Widevine installs or updates. Production streaming-service compatibility still depends on signing and provider requirements.
- **Packaging and clean installs:** upgraded electron-builder to `26.18.0`, updated the sandboxed preload target for Chromium 156, explicitly unpacked native libraries, and added a lockfile workaround for npm's unnecessary SQLite compilation. The release workflow explicitly downloads the Castlabs runtime before building.
- **Automated release checks:** added unit tests to the release workflow and a Windows runtime check before publishing. Expanded coverage includes encrypted SQLite storage, image clipboard handling, a local Manifest V3 extension, Shorts filtering exceptions, native playback, and transitions back to regular videos.

Local verification passed **103 unit tests**, the YouTube playback and Shorts checks against both source and packaged Windows code, and Windows installer/portable builds. The broader Electron smoke suites also cover Arc import, search, settings persistence and Scira website source selection; these fixture checks do not establish that live Scira API key access is working.

</details>

## Download and run

### Download a release

Visit the **[Releases](https://github.com/skonester/Shiira/releases)** page to download the latest installer or portable build.

| Platform | Available builds |
| --- | --- |
| Windows | Installer and portable executable |
| macOS | DMG |
| Linux | AppImage and DEB |

> [!WARNING]
> Development builds may change behavior or browser-data formats. Back up important browser data before testing unreleased builds.

### Run from source

Use Node.js 22.12.0 or newer. The `.nvmrc` file selects Node 22, matching the release workflow.

```bash
git clone https://github.com/skonester/Shiira.git
cd Shiira
npm install
npm run dev
```

The development command starts Electron with logging enabled. To run the packaged application directly:

```bash
npm start
```

## Keyboard shortcuts

| Shortcut | Action |
| --- | --- |
| `Ctrl+T` | Open the command bar or a new tab |
| `Ctrl+W` | Close or unload the current tab |
| `Ctrl+S` | Show or hide the sidebar |
| `Ctrl+D` | Pin or unpin the current tab |
| `Ctrl+Shift+\` | Split view with the next tab |
| `Ctrl+Shift+A` | Open archived tabs |
| `Ctrl+Shift+N` | Open a private tab |
| `Ctrl+Shift+E` | Open Tab Expose |
| `Ctrl+L` | Focus the URL bar |
| `Ctrl+F` | Find in page |
| `Ctrl+P` | Print the page |
| `Ctrl+J` | Show downloads |
| `Ctrl+H` | Open history |
| `Ctrl+,` | Open settings |
| `Ctrl+Tab` / `Ctrl+Shift+Tab` | Next / previous tab |
| `Alt+1` … `Alt+9` | Switch to a space |
| `Shift` + click a link | Open Peek |

<details>
<summary><strong>More shortcuts</strong></summary>

| Shortcut | Action |
| --- | --- |
| `Ctrl+Shift+C` | Copy page address |
| `Ctrl+Shift+T` | Reopen closed tab |
| `Ctrl+Shift+B` | Toggle bookmarks bar |
| `Ctrl+Shift+I` | Open developer tools |
| `Ctrl+Alt+Left` / `Ctrl+Alt+Right` | Previous / next space |
| `Ctrl+R` / `F5` | Reload |
| `Ctrl+Shift+R` | Hard reload |
| `Alt+Left` / `Alt+Right` | Back / forward |
| `Escape` | Close popups and panels |

</details>

## Build

```bash
npm run build
```

For a platform-specific package:

```bash
npm run build:win
npm run build:mac
npm run build:linux
```

Build artifacts are written to `dist/`.

## How it works

Shiira is a desktop browser built around Electron and Chromium:

- **Main process** handles windows, tabs, downloads, updates, browser services, filtering, and persistence.
- **Preload bridge** exposes a constrained IPC API to the renderer.
- **Renderer** provides the browser chrome, sidebar, palettes, settings, and tab workflow.
- **Filter lists and assets** ship with the application and support the browser’s ad-blocking and visual identity.

## Project structure

```text
src/main/                 Main Electron process and browser services
src/preload/              Secure IPC bridge
src/renderer/             Browser UI
src/renderer/modules/     Browser feature modules
assets/                   App artwork, UI icons, and site logos
filter-lists/             Ad-blocking rules
build/                    Build hooks and installer assets
installer/                Installer UI
```

## Status and roadmap

Shiira is usable today as a secondary desktop browser and is still evolving. The classic Shiira-inspired feature set is being rebuilt incrementally around the modern sidebar workflow.

**Implemented:** tabbed windows, bookmarks, history, palettes, bookmarks bar, themes, favicons, cache controls, session restore, ad blocking, spaces, extensions, split view, Peek, tab sleep, Arc import, password storage, a downloads panel, find in page, printing, and page saving.

**Still planned:** Safari bookmark sharing, toolbar customization, per-bookmark favicon controls, a full help document, source/header inspection, wheel-button tab actions, and bookmark-folder auto-tabs.

## Contributing

Bug reports, feature ideas, and pull requests are welcome. Before opening an issue, please search existing issues and include your operating system, Shiira version, steps to reproduce, and relevant logs or screenshots.

- **[Open an issue](https://github.com/skonester/Shiira/issues/new/choose)**
- **[Browse discussions](https://github.com/skonester/Shiira/discussions)**
- **[Read the credits and attributions](credits.md)**

For code changes, start with a focused issue or pull request description and include screenshots when changing browser chrome or user-facing behavior. Run the test suite before submitting:

```bash
npm test
```

## License

Shiira Browser is licensed under **[GPL-3.0-only](LICENSE)**.

This project is an independent Electron implementation and homage to the classic Shiira browser. It does not include original Shiira source code. For copyright attributions and dependency licensing details, see [credits.md](credits.md) and [`THIRD_PARTY_NOTICES/`](THIRD_PARTY_NOTICES/).

<div align="center">

  <sub>Built with curiosity, Chromium, and a fondness for beautiful browser chrome.</sub>

</div>
