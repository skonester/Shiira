# Android integration: Shiira 1.1.0

> **Finished in 1.1.0, kept for reference.** Only [Version bump](#version-bump) still applies to new
> releases. Open bugs and untested items are in [`docs/audit.md`](../docs/audit.md).

Working notes for bringing the desktop app's Arc-style features to Shiira for
Android. `gameplan.md` covers the original fork and the 1.0.0 work.

## Rules for this work

- **Add, don't remove.** The GeckoView backend, Room schema, profiles, groups,
  downloads, vault and settings stay as they are.
- New code goes in `app/.../browser/arc/`. Existing files only get small hooks.
- Arc data (Spaces, pinned tabs, archive, notes…) is kept in its own per-profile
  JSON files. The Room database stays at version 9, so there is no migration.
- Private tabs never enter a Space, the archive, notes, boosts or routing.
- No desktop changes except the version bump.

## Checklist

### 1. Home screen and search
- [x] Shiira logo, name and tagline as on the desktop home page
- [x] Search bar offers only Brave, DuckDuckGo and Scira
- [x] Scira scopes (Web, Reddit, X, People)
- [x] Saved engines that are no longer offered move to Brave, as on the desktop

### 2. Arc core
- [x] Spaces (name, emoji, colour), per-profile storage, tab-to-Space mapping
- [x] Sidebar: Favorites, Pinned (with folders), Today, Space switcher
- [x] Archive, with optional automatic archiving of idle Today tabs
- [x] Command bar actions, Space and archive matches, site search ("Tab to Search")

### 3. Page tools
- [x] Copy clean link, copy as Markdown, export a Space as bookmarks
- [x] Peek (preview a link over the page)
- [x] Little Shiira and Link Routing for links from other apps
- [x] Boosts (per-site CSS) and Zap

### 4. Notes and Easels
- [x] Notes with checklists, saved as Markdown
- [x] Easel canvas (the desktop's item format)

### 5. Extras, if the above is solid
- [x] Split view for two tabs (menu, link menu, Peek, sidebar, Ctrl+Shift+\\)
- [x] Page capture with cropping: copy, share, save, or put on an easel

### 6. Finish
- [x] Unit tests for the new code
- [x] Build the 1.1.0 APKs

## Version bump

`tests/release-version.test.js` requires the desktop and the Android default to
match, so bump them together:

- `package.json`, `package-lock.json`, `installer/package.json`
- `installer/renderer/index.html` (`version-text`)
- `versionName` default in `android/app/build.gradle.kts`

Released APKs take their version from `package.json` and their version code from the workflow run number.
