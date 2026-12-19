// Find and Print belong to the page first: editors such as Figma or an online
// IDE have their own. Shiira acts only when the page leaves the key alone.
const PAGE_FIRST = new Set(['find-in-page', 'print-page']);
const REPLY_TIMEOUT = 500;

// These editors read keys in a nested frame, which the tab preload cannot see.
function ownsShortcut(value) {
  try {
    const url = new URL(value);
    return url.protocol === 'https:' && url.hostname === 'docs.google.com' && /^\/(document|spreadsheets|presentation)\//.test(url.pathname);
  } catch { return false; }
}

class PageShortcuts {
  constructor(ipcMain) {
    this.pending = new WeakMap();
    ipcMain.on('page-shortcut-result', (event, handled) => {
      // Only a key the main process is already waiting on can have an effect.
      if (event.senderFrame === event.sender.mainFrame) this.settle(event.sender, handled === true);
    });
  }

  settle(contents, handled) {
    const request = this.pending.get(contents);
    if (!request) return;
    this.pending.delete(contents);
    clearTimeout(request.timer);
    if (!handled) request.run();
  }

  // Returns true when the key must reach the page instead of being taken here.
  offer(contents, shortcut, run) {
    if (!PAGE_FIRST.has(shortcut)) return false;
    if (ownsShortcut(contents.getURL())) return true;
    const focused = contents.focusedFrame;
    if (focused && focused.frameTreeNodeId !== contents.mainFrame.frameTreeNodeId) return false;
    if (this.pending.has(contents)) return true;
    // A page that is busy or has no preload never answers; don't lose the key.
    const timer = setTimeout(() => { if (!contents.isDestroyed()) this.settle(contents, false); }, REPLY_TIMEOUT);
    this.pending.set(contents, { run, timer });
    return true;
  }
}

module.exports = { PageShortcuts, ownsShortcut };
