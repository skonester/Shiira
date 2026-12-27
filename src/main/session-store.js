// Keeps the open tabs of every browser window in session.dat.
// The file always holds the last known tabs: restoring them never removes them, so a crash at any
// moment leaves something to come back to. Each window only replaces its own part.

const fs = require('fs');

// Windows closed one after another this quickly count as leaving the app, so they all come back.
const CLOSE_TOGETHER_MS = 10000;

const hasTabs = entry => Array.isArray(entry?.data?.tabs) && entry.data.tabs.length > 0;

class SessionStore {
  constructor({ encrypt, decrypt, now = Date.now, log = console }) {
    Object.assign(this, { encrypt, decrypt, now, log });
    this.filePath = null;
    this.legacyPath = null;
    this.entries = null; // { owner: window id or null while waiting for a window, data, closedAt, keep }
    this.quitAt = -Infinity;
  }

  initialize(filePath, legacyPath) {
    this.filePath = filePath;
    this.legacyPath = legacyPath;
    this.entries = null;
  }

  read() {
    if (this.entries) return this.entries;
    this.entries = [];
    const add = data => {
      const windows = Array.isArray(data?.windows) ? data.windows : [data]; // Up to 1.1.0: one window only
      this.entries = windows.map(item => ({ owner: null, data: item, closedAt: null, keep: false })).filter(hasTabs);
    };
    try {
      if (fs.existsSync(this.filePath)) {
        add(this.decrypt(fs.readFileSync(this.filePath, 'utf8')));
      } else if (this.legacyPath && fs.existsSync(this.legacyPath)) {
        // Unencrypted file from very old versions: move it over before removing it.
        add(JSON.parse(fs.readFileSync(this.legacyPath, 'utf8')));
        if (this.write()) fs.unlinkSync(this.legacyPath);
      }
    } catch (error) {
      this.log.error('[Session] Could not read the saved tabs:', error.message);
    }
    return this.entries;
  }

  write() {
    const temp = `${this.filePath}.tmp`;
    try {
      const windows = this.entries.filter(hasTabs).map(entry => entry.data);
      // A crash during the write must not leave half a file.
      fs.writeFileSync(temp, this.encrypt({ version: 2, windows }), 'utf8');
      fs.renameSync(temp, this.filePath);
      return true;
    } catch (error) {
      try { fs.unlinkSync(temp); } catch {}
      this.log.error('[Session] Could not save the open tabs:', error.message);
      return false;
    }
  }

  // The first window takes the first saved set of tabs; the others wait in takeWaiting().
  startFirstWindow(owner) {
    this.read();
    for (const entry of this.entries) Object.assign(entry, { owner: null, closedAt: null, keep: false });
    this.entries = this.entries.filter(hasTabs);
    if (this.entries[0]) this.entries[0].owner = owner;
  }

  hasWaiting() {
    return this.read().some(entry => entry.owner === null);
  }

  // Gives a newly opened window the next saved set of tabs.
  giveWaiting(owner) {
    const entry = this.read().find(item => item.owner === null);
    if (entry) entry.owner = owner;
    return Boolean(entry);
  }

  load(owner) {
    return this.read().find(entry => entry.owner === owner)?.data || null;
  }

  save(owner, data) {
    this.read();
    this.entries = this.entries.filter(entry => entry.closedAt === null || entry.keep
      || this.now() - entry.closedAt <= CLOSE_TOGETHER_MS);
    const entry = this.entries.find(item => item.owner === owner);
    if (entry) entry.data = data;
    else this.entries.push({ owner, data, closedAt: null, keep: false });
    return this.write();
  }

  windowClosed(owner) {
    const entry = this.read().find(item => item.owner === owner);
    if (!entry) return;
    entry.closedAt = this.now();
    entry.keep = this.now() - this.quitAt <= CLOSE_TOGETHER_MS;
  }

  quitRequested() {
    this.quitAt = this.now();
  }

  clear() {
    this.entries = [];
    for (const file of [this.filePath, this.legacyPath]) {
      try { if (file) fs.rmSync(file, { force: true }); } catch (error) {
        this.log.error('[Session] Could not remove the saved tabs:', error.message);
      }
    }
  }
}

module.exports = { SessionStore, CLOSE_TOGETHER_MS };
