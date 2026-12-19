// Download list, controls and the confirmation step for programs, adapted from
// Silas's downloads.ts (MIT). See THIRD_PARTY_NOTICES/silas-MIT.txt.
const fs = require('node:fs');
const path = require('node:path');
const { randomUUID } = require('node:crypto');

const MAX_ITEMS = 200;
const FINISHED = new Set(['completed', 'cancelled', 'interrupted']);
// Files that can run code when opened. They wait outside the user's folders
// until the user chooses to keep them.
const PROGRAM = /\.(exe|msi|msp|msc|msix|msixbundle|appx|appxbundle|bat|cmd|com|scr|pif|ps1|psm1|vbs|vbe|js|jse|wsf|wsh|hta|cpl|reg|lnk|jar|dmg|pkg|app|command|deb|rpm|appimage|run|sh)$/i;

const isProgram = name => PROGRAM.test(String(name || '').replace(/[. ]+$/, ''));
const webUrl = value => { try { return /^https?:$/.test(new URL(value).protocol); } catch { return false; } };
const hostOf = value => { try { return new URL(value).hostname; } catch { return ''; } };
const size = value => Number.isFinite(value) && value > 0 ? value : 0;

class DownloadsService {
  constructor({ dialog, shell, getFolder, shouldAsk, nextPath, profileOf, sessionFor, startDownload, onChange }) {
    Object.assign(this, { dialog, shell, getFolder, shouldAsk, nextPath, profileOf, sessionFor, startDownload, onChange });
    this.entries = [];
    this.live = new Map();
    this.reserved = new Set();
  }

  initialize(file, quarantine) {
    this.file = file;
    this.quarantine = quarantine;
    // An unconfirmed program must not outlive the run that downloaded it.
    try { fs.rmSync(quarantine, { recursive: true, force: true }); } catch (error) { console.error('[Downloads] Could not clear unconfirmed files:', error.message); }
    try {
      if (fs.statSync(file).size > 2 * 1024 * 1024) return;
      const saved = JSON.parse(fs.readFileSync(file, 'utf8'));
      const restored = (Array.isArray(saved?.items) ? saved.items : []).slice(0, MAX_ITEMS).filter(item => item && typeof item.id === 'string' && typeof item.name === 'string')
        .map(item => ({ id: item.id, name: item.name.slice(0, 255), url: webUrl(item.url) ? item.url : '', path: typeof item.path === 'string' ? item.path : '',
          profileId: typeof item.profileId === 'string' ? item.profileId : 'default', received: size(item.received), total: size(item.total),
          program: item.program === true, private: false, startedAt: size(item.startedAt),
          // Chromium cannot resume a download from an earlier run.
          state: ['completed', 'cancelled'].includes(item.state) ? item.state : 'interrupted' }));
      this.entries.push(...restored);
    } catch (error) { if (error.code !== 'ENOENT') console.warn('[Downloads] Could not load the download list:', error.message); }
  }

  // Must stay synchronous: Electron opens its own save dialog for any download
  // that has no path by the time the will-download handler returns.
  track(session, item, { prompt, title } = {}) {
    const name = path.basename(item.getFilename() || 'download');
    const chain = item.getURLChain?.() || [];
    const { profileId, isPrivate } = this.profileOf(session);
    const entry = { id: randomUUID(), name, url: chain[0] || item.getURL(), path: '', profileId, private: isPrivate, received: 0, total: size(item.getTotalBytes()),
      program: isProgram(name), state: 'running', startedAt: Date.now() };
    const live = { item, session, held: '', choosing: false, ask: prompt === true || (prompt !== false && this.shouldAsk()), title };

    if (entry.program) {
      live.held = path.join(this.quarantine, entry.id, 'unconfirmed.download');
      fs.mkdirSync(path.dirname(live.held), { recursive: true });
      item.setSavePath(live.held);
    } else if (live.ask) {
      live.choosing = true;
      item.setSaveDialogOptions({ title: title || 'Save File', defaultPath: path.join(this.getFolder(), name) });
    } else {
      entry.path = this.reserve(name);
      entry.name = path.basename(entry.path);
      item.setSavePath(entry.path);
    }

    this.live.set(entry.id, live);
    this.entries.unshift(entry);
    this.trim();
    item.on('updated', (_event, state) => { this.read(entry, live, state); this.changed(); });
    item.once('done', (_event, state) => this.finish(entry, live, state));
    this.changed();
    return entry.id;
  }

  reserve(name) {
    const target = this.nextPath(this.getFolder(), name, this.reserved);
    this.reserved.add(target);
    return target;
  }

  read(entry, live, state) {
    const { item } = live;
    entry.received = size(item.getReceivedBytes());
    entry.total = size(item.getTotalBytes());
    if (live.choosing && item.getSavePath()) {
      live.choosing = false;
      entry.path = item.getSavePath();
      entry.name = path.basename(entry.path);
    }
    live.speed = size(item.getCurrentBytesPerSecond?.());
    live.paused = item.isPaused();
    live.stalled = state === 'interrupted';
    live.canResume = live.stalled && item.canResume();
  }

  finish(entry, live, state) {
    this.read(entry, live, state);
    this.reserved.delete(entry.path);
    // Closing the save dialog is not a download worth listing.
    if (live.choosing) { this.drop(entry.id); this.changed(); return; }
    entry.state = state === 'completed' ? 'completed' : state === 'cancelled' ? 'cancelled' : 'interrupted';
    if (live.held) {
      if (entry.state === 'completed') entry.state = 'confirm';
      else this.discardHeld(live);
    }
    live.item = null;
    if (entry.state !== 'confirm') this.live.delete(entry.id);
    this.changed();
  }

  // A file saved without Chromium's downloader, such as a page or a data: image.
  addSaved(file, { profileId = 'default', isPrivate = false } = {}) {
    let bytes = 0;
    try { bytes = fs.statSync(file).size; } catch {}
    this.entries.unshift({ id: randomUUID(), name: path.basename(file), url: '', path: file, profileId, private: isPrivate, received: bytes, total: bytes,
      program: false, state: 'completed', startedAt: Date.now() });
    this.trim();
    this.changed();
  }

  list() {
    return this.entries.filter(entry => !this.live.get(entry.id)?.choosing).map(entry => {
      const live = this.live.get(entry.id);
      return { id: entry.id, name: entry.name, host: hostOf(entry.url), profileId: entry.profileId, private: entry.private, received: entry.received, total: entry.total,
        program: entry.program, startedAt: entry.startedAt, state: entry.state, paused: live?.paused === true, stalled: live?.stalled === true,
        canResume: live?.canResume === true, speed: entry.state === 'running' ? live?.speed || 0 : 0,
        canRetry: ['cancelled', 'interrupted'].includes(entry.state) && webUrl(entry.url) && !entry.private };
    });
  }

  async act(id, action, owner) {
    const entry = this.entries.find(candidate => candidate.id === id);
    if (!entry) return { error: 'That download is no longer listed.' };
    const live = this.live.get(id);
    switch (action) {
      case 'pause': if (entry.state === 'running' && live?.item) { live.item.pause(); live.paused = true; } break;
      case 'resume': if (entry.state === 'running' && live?.item && (live.item.isPaused() || live.item.canResume())) { live.item.resume(); live.paused = false; live.stalled = false; } break;
      case 'cancel': if (entry.state === 'running') live?.item?.cancel(); break;
      case 'keep': return this.keep(entry, live, owner);
      case 'discard':
        if (entry.state !== 'confirm') break;
        this.discardHeld(live);
        this.drop(id);
        break;
      case 'retry': {
        if (!['cancelled', 'interrupted'].includes(entry.state) || !webUrl(entry.url) || entry.private) return { error: 'This download cannot be started again.' };
        const session = this.sessionFor(entry.profileId);
        if (!session) return { error: 'The profile used for this download no longer exists.' };
        this.drop(id);
        this.startDownload(session, entry.url);
        break;
      }
      case 'show':
        if (entry.state !== 'completed' || !entry.path || !fs.existsSync(entry.path)) return { error: 'The file was moved or deleted.' };
        this.shell.showItemInFolder(entry.path);
        break;
      case 'remove': if (FINISHED.has(entry.state)) this.drop(id); break;
      default: return { error: 'Unknown action.' };
    }
    this.changed();
    return { success: true };
  }

  async keep(entry, live, owner) {
    if (entry.state !== 'confirm' || !live || live.keeping) return { error: 'This file is not waiting for confirmation.' };
    live.keeping = true;
    let target = '';
    try {
      if (live.ask) {
        const chosen = await this.dialog.showSaveDialog(owner || undefined, { title: live.title || 'Save File', defaultPath: path.join(this.getFolder(), entry.name) });
        if (chosen.canceled || !chosen.filePath) return { canceled: true };
        target = chosen.filePath;
      } else target = this.reserve(entry.name);
      await this.move(live.held, target);
      entry.path = target;
      entry.name = path.basename(target);
      entry.state = 'completed';
      this.discardHeld(live);
      this.live.delete(entry.id);
      return { success: true };
    } catch (error) {
      console.error('[Downloads] Could not move the confirmed file:', error);
      return { error: 'The file could not be saved there. Choose Keep to try again.' };
    } finally {
      this.reserved.delete(target);
      live.keeping = false;
      this.changed();
    }
  }

  async move(from, to) {
    try { await fs.promises.rename(from, to); }
    catch (error) {
      // The download folder can be on another drive.
      if (error.code !== 'EXDEV') throw error;
      await fs.promises.copyFile(from, to);
    }
  }

  discardHeld(live) {
    if (!live?.held) return;
    try { fs.rmSync(path.dirname(live.held), { recursive: true, force: true, maxRetries: 3, retryDelay: 100 }); }
    catch (error) { console.error('[Downloads] Could not remove an unconfirmed file:', error.message); }
  }

  clear() {
    this.entries = this.entries.filter(entry => !FINISHED.has(entry.state));
    this.changed();
  }

  drop(id) {
    this.entries = this.entries.filter(entry => entry.id !== id);
    this.live.delete(id);
  }

  trim() {
    for (let i = this.entries.length - 1; i >= 0 && this.entries.length > MAX_ITEMS; i--) if (FINISHED.has(this.entries[i].state)) this.entries.splice(i, 1);
  }

  changed() {
    if (!this.notifyTimer) this.notifyTimer = setTimeout(() => { this.notifyTimer = null; this.onChange(this.list()); }, 150);
    if (!this.saveTimer) this.saveTimer = setTimeout(() => this.flush(), 1000);
  }

  flush() {
    clearTimeout(this.saveTimer);
    this.saveTimer = null;
    if (!this.file) return;
    // Private downloads stay in memory only.
    const items = this.entries.filter(entry => !entry.private && !this.live.get(entry.id)?.choosing);
    try {
      fs.writeFileSync(`${this.file}.tmp`, JSON.stringify({ items }));
      fs.renameSync(`${this.file}.tmp`, this.file);
    } catch (error) { console.error('[Downloads] Could not save the download list:', error.message); }
  }
}

module.exports = { DownloadsService, isProgram };
