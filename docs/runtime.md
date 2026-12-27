# Browser runtime maintenance

Shiira uses **Castlabs Electron 45.5.0+wvcus**, embedding **Chromium 156.0.8078.109** and **Node.js 24.22.3**. This is the latest stable Castlabs release verified on December 18, 2026. The exact Git tag and commit are pinned in `package.json` and `package-lock.json`; electron-builder uses the installed Castlabs distribution.

Electron 39 / Chromium 142 is out of support. Updating a user-agent string cannot update the browser engine or install security fixes. The engine changes when a new Shiira binary is built and distributed.

## Startup

Website login compatibility is applied before Electron is ready. Native
site popups preserve the opener and the originating profile's session;
[sign-in implementation and verification](site-sign-in.md) describe the
startup defaults and authentication smoke test.

The application entry point is `src/main/bootstrap.js`. It enables Node's V8
compile cache before loading `main.js` and its dependencies. CommonJS and ES
modules reuse cached bytecode on subsequent launches. Cache files live under
`v8-compile-cache` in Shiira's user-data directory. Node handles source changes
and runtime-version separation. An unavailable cache directory allows normal
startup to continue. This uses the runtime's existing cross-platform cache
support. [Node compile cache documentation](https://nodejs.org/api/module.html#module-compile-cache)

As soon as Electron is ready, a small splash window loads the bundled Shiira
logo and local HTML/CSS. The browser stays hidden until it has painted and the
renderer has selected its initial tab. The splash closes during that handoff.
Closing it cancels startup. A renderer failure exposes the browser window for
recovery. The 15-second readiness timeout permits handoff after the first paint;
it cannot expose an unpainted document. The UI preload sets a dark document
canvas before renderer initialization. Interface fonts are bundled in
`src/renderer/fonts`, so startup makes no font requests over the network.

Graphics startup uses Chromium's normal backend and driver restrictions.
Shiira no longer forces ANGLE/Vulkan, zero-copy/native GPU buffers, experimental
WebGPU, or a GPU blocklist bypass on every platform. A GPU vendor name does not
establish that a particular backend is supported. This removes a compatibility
hazard; visual confirmation of the reported white home surface is still needed.

## Keeping security fixes current

[Electron supports its latest three stable major versions](https://www.electronjs.org/docs/latest/tutorial/electron-timelines). [Castlabs supports those branches on a best-effort basis and normally produces one build per branch per month](https://github.com/castlabs/electron-releases/wiki). Shiira releases one update a month with the newest stable [Castlabs release](https://github.com/castlabs/electron-releases/releases), or sooner if a Chromium flaw is already being used in attacks and Castlabs has the fix. Move to each new supported stable major after compatibility checks.

As of December 27, 2026, upstream Electron is at **45.8.2** (Chromium 156.0.8078.159), ahead of the Castlabs build. Shiira stays on Castlabs, and accepts that its fixes arrive later. For an urgent fix without a Castlabs build, request one from Castlabs. Widevine component updates do not update Chromium itself.

## Upgrade procedure

1. Select the newest stable Castlabs release and read [Electron's breaking changes](https://www.electronjs.org/docs/latest/breaking-changes) for every intervening major.
2. Update the `electron` development dependency using its exact Castlabs Git tag and regenerate the lockfile with npm. Preserve the SQLite `gypfile: false` lockfile workaround described below. Set `build.electronVersion` to the matching upstream version, without `+wvcus`, and update the Chromium target in `build/preloads.js`.
3. Install from the lockfile with `npm ci`, then explicitly download the runtime with `node node_modules/electron/install.js`. Electron 42+ otherwise downloads on first use.
4. Run `npm test` and the Electron smoke tests: `test:runtime:electron`, `test:security:electron`, `test:session:electron`, `test:auth:electron`, `test:pages:electron`, `test:orbe:electron`, `test:orbe-next:electron`, `test:orbe-shared:electron`, `test:devices:electron` (needs internet), `test:clipboard:electron`, `test:arc:electron`, `test:search:electron`, `test:settings:electron`, `test:scira:website:electron`, and `test:youtube:electron`. These use temporary browser profiles and a fake credential store. The runtime test checks encrypted SQLite password storage, the sandboxed clipboard bridge, and a local MV3 extension without changing the OS clipboard. The clipboard test briefly opens a browser window and exercises real keyboard and right-click editing in browser chrome, regular tabs, and private tabs. It snapshots the OS clipboard before editing and restores it before exiting, including on test failures.
5. Build each supported platform, verify the runtime reported by the packaged browser, and test ordinary browsing, installed extensions, profile persistence, and downloads. Paid streaming services are not supported or tested: they need a production Widevine license, which Shiira does not have.
6. Bump Shiira's application version and distribute a new release through the existing release/update workflow. Dependency changes alone do not upgrade already-installed browsers.

## Native modules and packaging

`better-sqlite3` 13 ships prebuilt Node-API binaries, and `keytar` uses Node-API too. They do not need rebuilding for each Electron ABI. `build.npmRebuild` is disabled to avoid unnecessary source compilation, and `build.asarUnpack` explicitly unpacks native `.node` files. A clean `npm ci` must still install keytar's platform binary. Revisit this setting if adding a native dependency that does not use Node-API, or targeting an architecture without prebuilt binaries.

The SQLite lockfile entry explicitly preserves the package's `gypfile: false` metadata. [npm issue 9837](https://github.com/npm/cli/issues/9837) causes clean lockfile installs to discard that field and attempt an unnecessary C++ build. Keep it when regenerating the lockfile until npm fixes this issue; always verify a clean `npm ci` after dependency updates.

To verify the Windows package with the same isolated runtime smoke test, set `SHIIRA_SMOKE_APP_ROOT` to the absolute path of `dist/win-unpacked/resources/app.asar` and run `npm run test:runtime:electron`. The harness loads the packaged main process, renderer, preloads, and native modules using the installed matching Castlabs executable.

The Electron 44 clipboard migration uses asynchronous `ClipboardItem`/`Blob` writes for Copy image. Sandboxed preloads use bundled browser code and Electron's bridge; they cannot depend on the Node shims removed in Electron 45.

This runtime requires macOS 13 or newer. Electron 44+ removed Windows ia32 and Linux armv7l support; build x64 or arm64 instead. The separate `installer/` project is a legacy installer UI with its own Electron dependency and is not built by the current release workflow.

## Clipboard regression checks

[Electron 44 made clipboard reads and writes asynchronous and moved the Electron clipboard API to the main process](https://www.electronjs.org/blog/electron-44-0). The browser-chrome IPC bridge must await `clipboard.writeText()` before acknowledging a copy, and propagate write failures. Its tests deliberately delay and reject writes; synchronous mocks hide this upgrade error.

Text menus must release their full-window overlay on actions, outside clicks, and Escape. Closing animations cannot intercept clicks, and a completed clipboard request cannot dismiss a newly opened menu. The native smoke test checks partial selections and repeated menu use. Website editing commands force a fresh guest focus transition because clicking a menu in browser chrome can move native focus while leaving the webview DOM element active. A plain `focus()` call can therefore do nothing on the second action.

Both event loops are monitored during native clipboard tests. A click-blocking overlay or lost guest focus can look like a hung main thread even while its event loop keeps running. These tests distinguish those failures from an actual event-loop stall; they do not establish responsiveness for every site or graphics configuration.

Verified on Windows with Castlabs Electron 45.2.1 on November 14, 2026: all 168 unit tests and all seven Electron smoke suites passed. The native clipboard test restored the original clipboard contents. These were source launches; a newly packaged release was not tested in this audit.

Verified on Windows with Castlabs Electron 45.5.0 on December 18, 2026: all 264 unit tests and every Electron smoke suite passed from source. The live YouTube test failed once on a dropped first load, then passed three repeat runs. The packaged 0.6.0 build passed the runtime, auth, orbe, orbe-next, orbe-shared and youtube suites, and `Shiira.exe` started on a temporary profile. Paid DRM streaming was not tested.

Verified on Windows with Castlabs Electron 45.5.0 on December 27, 2026, for Shiira 1.2.0: all 291 unit tests and 15 Electron suites passed from source. The live YouTube test did not run. The packaged 1.2.0 build was not opened. Details are in [the audit](audit.md).
