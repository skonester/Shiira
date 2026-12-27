# Shiira 1.2: audit and bug list

Updated 2026-12-27. This replaces the separate 1.2 plan. "1.1.0" means the version people had before 1.2.

## Result

- **Fixed:** every password and privacy hole found on desktop, both bugs that lost open tabs, and three Android developer options bugs.
- **Replaced:** Devices. PeerPayload's server was shut down, so PairDrop took over in both apps.
- **Still broken:** 12 bugs, listed under [Still to fix](#still-to-fix).
- **Not tested:** Android on a real phone, and updating a real 1.1.0 installation. See [Not tested](#not-tested).

## Where the project stood in 1.1.0

Shiira had far more features than anyone had checked. That was the main problem, and 1.2 exists to fix it.

| What we said it did | What it did in 1.1.0 | In 1.2 |
| --- | --- | --- |
| Password manager keeps logins safe | Web pages could read them, and autofill offered them to the wrong sites | Fixed (1, 2) |
| Safe Folder protects files | "Delete all passwords" made them permanently unreadable | Fixed (3) |
| Tabs come back after a restart | Lost if two windows were open, or after a crash soon after startup | Fixed (4, 5) |
| Private tabs leave no trace | Right-clicked links opened in a normal tab and went into history; site names stayed on disk | Fixed (7, 8) |
| Shield improves privacy | It sent websites a false Referer | Fixed (10) |
| Devices sends pages between phone and computer | It couldn't connect at all | Replaced with PairDrop |
| Mac app updates itself | There is no update file it can install | **Still broken (12)** |
| History shows where you've been | Each page has the previous page's title | **Still broken (13)** |

**Why these were missed**

- All 287 unit tests passed, but none checked which site gets a password.
- The Devices tests used a local server, so they passed while the real service was down.
- Claude spent time on licence files, notices and polish before checking that features worked. A dead link at the top of the README was missed over several sessions.
- The README was about 4,600 words, while release notes had been blank since v0.3.5.

## Fixed

"App" means tested in the running desktop app with a throwaway profile. "Unit" means automated tests of the code only.

### Passwords and lost data

| Bug | Problem in 1.1.0 | Now | Tested |
| --- | --- | --- | --- |
| 1 | Any web page could read saved passwords | Pages can't ask. A login is sent only after the user picks it from Shiira's own list | App, unit |
| 2 | Logins were offered to look-alike sites | The site's real domain must match, using the address of the tab itself | App, unit |
| 3 | "Delete all passwords" destroyed the Safe Folder | Only the passwords are deleted | App, unit |
| 4 | Quitting with two windows open lost all open tabs | Every window saves its own tabs and reopens with them | App, unit |
| 5 | A crash soon after startup lost all open tabs | Saved tabs are never deleted on restore, and changes are saved after about a second | App, unit |
| 6 | One credential store failure created a second key and broke passwords | Passwords lock until the store works again. Entries saved with a second key are recovered | App; recovery is unit only |
| 23 | The Safe Folder PIN was checked only by the window | The code that opens the files checks it. Five wrong PINs cause a 30-second wait | App, unit |

### Privacy and security

| Bug | Problem in 1.1.0 | Now | Tested |
| --- | --- | --- | --- |
| 7 | Links from private tabs opened in normal tabs | They stay private, including `window.open()` | App |
| 8 | Private site names were kept in the icon list | Not saved. Old entries are removed after 7 days | App; clean-up not tested |
| 9 | The password list told Google which sites have logins | Opening the list no longer looks up icons | App |
| 10 | Shield sent a false Referer | It sends the real site, without the page address | App, unit |
| 11 | Shield could fall back to normal DNS | It never falls back. Tested with Cloudflare blocked | App |
| 22 | Extensions could add permissions without asking | Shiira asks, and remembers a yes | Unit only; not tried with a real extension |
| 26 | Three high-severity problems in shipped packages | Fixed. One moderate problem remains, in `semver`, used by install tools | `npm audit` |
| – | A page could make Shiira open a local file in a tab | Only web addresses are accepted | App |
| – | Android backups could include the Devices private keys | Those keys are gone, and old ones are deleted | App, unit |

### Android developer options

| Bug | Problem in 1.1.0 | Now | Tested |
| --- | --- | --- | --- |
| 28 | The screen said "on" when they were off, and the error log kept recording site addresses | The screen follows the switch, and the log stops | Unit |
| 29 | The JavaScript console never showed messages from websites, and typed code showed no result | It shows messages, errors and results for the current tab. Messages from embedded frames aren't shown, and some sites block typed code | Page side in Firefox Nightly; app side unit only |
| 30 | A changed user agent stayed active after they were turned off | Every changed tab goes back to normal and reloads | Unit |

### What users will notice

- A saved login no longer fills itself in. The user has to click it.
- A login saved for a secure (`https`) site isn't offered on an unencrypted page.
- With Shield on, no websites load if Cloudflare can't be reached. The error page suggests turning Shield off.
- Devices paired with PeerPayload have to be paired again with PairDrop.

## Devices: PairDrop

**Settings → Devices** and **Send to Device** open [PairDrop](https://github.com/schlagmichdoch/PairDrop) in a tab.

| | |
| --- | --- |
| Server | pairdrop.net, run by PairDrop's author. Users can enter another PairDrop server in Settings |
| New | Sends files and text too, and works with any browser on any device |
| Lost | PairDrop has to be open to receive. Pages no longer wait for a device that is offline |
| Old pairings | Deleted, along with their keys |

On desktop, pairing and sending pages both ways passed through the real pairdrop.net. **A real phone with a real computer hasn't been tested.**

## Still to fix

"Reproduced" means it happened in the running desktop app. "From code" means the code shows it, but nobody has triggered it yet.

- [ ] **12. Mac: updates can't install.** From code and the 1.1.0 release files. The updater needs a `.zip`, but we only publish a `.dmg`. The Mac build is also unsigned, which Mac updates require. **Mac users have to download 1.2 themselves to get the security fixes.** `package.json`
- [ ] **13. History shows the wrong titles.** Reproduced. Each entry gets the title of the page before it. `webview-events.js`
- [ ] **14. The address bar searches the web for local addresses.** Reproduced with `localhost:3000`, `localhost` and `file:///C:/a.html`. `navigation.js`
- [ ] **15. The address bar treats some searches as addresses.** Reproduced. `node.js tutorial` becomes `https://node.js tutorial`. `192.168.1.1` also gets `https`, which many routers don't support. Android already handles local addresses properly. `navigation.js`
- [ ] **16. A crashed page shows no message.** Reproduced. The code waits for an event Electron has removed. Use `render-process-gone`. `webview-events.js`
- [ ] **17. Email and app links do nothing.** Reproduced with a `mailto:` link. Every request to open another app is refused. `main.js`
- [ ] **18. Websites can't send notifications.** Reproduced. Always refused, with no prompt or setting. `main.js`
- [ ] **19. Password import only understands Chrome's column order.** Reproduced. A Firefox export is read into the wrong columns and rejected. Notes with line breaks also create false error rows. `password-manager.js`
- [ ] **20. Zoom jumps after changing site.** Reproduced. The page returns to 100%, but the next zoom step continues from the old level. `keyboard-shortcuts.js`
- [ ] **21. Update messages only reach the first window.** From code. If it was closed, the others never hear about an update. `auto-updater.js`
- [ ] **24. Shiira uses three different Windows app IDs.** From code. This may split taskbar icons; check with the installed app. `main.js`, `package.json`
- [ ] **25. Android: the split-view menu item may not update.** From lint, which fails on it. `ArcMenus.kt`

**Tests that need work**

- [ ] **27.** `orbe-shared` fails now and then after a restart with "Render frame was disposed". Cause unknown. The Windows release build runs this test, so a failure there can stop the release; run that job again.
- [ ] The live YouTube test doesn't start. It gets the wrong argument since the test runner began loading the fake credential store. This is a fault in the test setup, not the app.
- [ ] `FilePickerHelperTest` fails on Windows only.

**Smaller Android items**

- [ ] Time voice search on the S905X4 box, from the TV's home screen and from Shiira. If both are slow, it isn't Shiira.
- [ ] Test memory use on Android 14 and newer, and on a 2 GB TV box with 1, 4 and 8 tabs. Those Android versions no longer send most of the warnings our tab unloading listens for.
- [ ] Set `.lowMemoryDetection(true)` explicitly, so a change to Mozilla's default can't turn it off unnoticed.

## Test results

Run on 2026-12-27, on Windows.

| Test | Result |
| --- | --- |
| Desktop unit tests | 291 of 291 passed |
| Desktop app suites | 15 of 15 passed. The live YouTube test didn't run (see above); the YouTube suite with test videos passed |
| Open tabs after quitting and crashing | 6 of 6 runs passed. Each run starts the app 7 times (`npm run test:session:electron`) |
| Security suite, repeated | 4 of 4 passed |
| `orbe-shared` suite, repeated | 6 of 7 passed (bug 27) |
| Android unit tests | 356 of 357 passed. `FilePickerHelperTest` fails on Windows only |
| Android JavaScript console, page side, in Firefox Nightly | 16 of 16 passed |
| Android debug and minified release builds | Built |
| Windows installer and portable 1.2.0 | Built, not opened |
| `npm audit`, shipped packages | 1 moderate |
| `npm audit`, including build tools | 7 moderate, 1 high (`tar`). Build tools aren't part of the app |

These ran before the version number was changed to 1.2.0. The security suite (`npm run test:security:electron`) acts as a hostile web page. The app suites use a fake credential store, so they can't touch the real password key.

**Real login pages**, tried with made-up logins; nothing was submitted:

| Site | Result |
| --- | --- |
| GitHub, Google, Microsoft, Instagram, Discord | Offered and filled |
| Reddit | Offered once the page had finished loading. Filling not tested |
| Wikipedia | Not offered: it signs in on `wikimedia.org`, a different domain |

## Not tested

- [ ] Update a real 1.1.0 desktop profile, and check that tabs, saved passwords and Safe Folder files still open
- [ ] The installed desktop app, including the logo in the installer and uninstaller, and its startup time
- [ ] PairDrop between a real phone and a real computer, on Wi-Fi and on mobile data: a page and a file, both ways
- [ ] Android: fresh install on a phone and a TV box, ideally one with 32-bit Android
- [ ] Android: update from an older release, and check that tabs, shortcuts and settings are kept
- [ ] macOS and Linux
- [ ] A real extension asking for more access

Autofill doesn't support login forms inside embedded frames.

## Browser engine

| | Version | Chromium |
| --- | --- | --- |
| Shiira | Electron 45.5.0 (Castlabs) | 156.0.8078.109 |
| Regular Electron | 45.8.2, released December 18 | 156.0.8078.159 |

Shiira uses the Castlabs build, which is updated about once a month. 45.5.0 is its newest stable version. Android uses GeckoView 162.0.20261218144139.

## Decisions

- **Shiira stays on the Castlabs build of Electron.** Its fixes arrive later than regular Electron's, and that is accepted.
- **PairDrop replaces PeerPayload.** We use pairdrop.net and don't host a server.
- **1.2 has no new features** except PairDrop.
- **After 1.2, one update a month,** with security updates first.
- **Paid streaming (Netflix and similar) isn't supported or tested.** There is no Widevine licence.
- **Android offers only Brave, DuckDuckGo and Scira.** People who used Google, Bing or Ecosia moved to Brave in 1.1.0.
- **Sounds are off on new Android installs.** Existing users keep their setting, and website notification sounds stay on.

## Rules

1. **A bug is done when it has been reproduced, fixed and checked again in the running app,** with a test that would catch it coming back.
2. **Use every feature named in the release notes,** in the built app, with its real online service. If something wasn't tested or doesn't work, hold it back or say so in the notes.
3. **No licence, notice or credits work** unless the owner asks or it blocks the release.
4. **Check every README link and claim** before release.

## Every month

- [ ] Update to the newest stable Castlabs Electron and GeckoView. A new GeckoView also needs its version changed in `THIRD_PARTY_NOTICES/geckoview-MPL-2.0.txt`
- [ ] Run `npm audit --omit=dev`
- [ ] Run every desktop suite and the Android tests
- [ ] Release

If a Chromium or Firefox flaw is already being used in attacks, release as soon as Castlabs or GeckoView has the fix instead of waiting for the month.
