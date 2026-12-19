// Downloads panel, adapted from Silas (MIT). See THIRD_PARTY_NOTICES/silas-MIT.txt.

const UNITS = ['B', 'KB', 'MB', 'GB', 'TB'];

export function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  const unit = Math.min(UNITS.length - 1, Math.floor(Math.log(bytes) / Math.log(1024)));
  const value = bytes / 1024 ** unit;
  return `${value >= 100 || unit === 0 ? Math.round(value) : value.toFixed(1)} ${UNITS[unit]}`;
}

export function downloadStatus(item) {
  const amount = item.total ? `${formatBytes(item.received)} of ${formatBytes(item.total)}` : formatBytes(item.received);
  switch (item.state) {
    case 'running':
      if (item.paused) return `Paused · ${amount}`;
      if (item.stalled) return `Connection lost · ${amount}`;
      return item.speed ? `${amount} · ${formatBytes(item.speed)}/s` : amount;
    case 'confirm': return `This file is a program. Keep it only if you trust ${item.host || 'where it came from'}.`;
    case 'completed': return [formatBytes(item.received), item.host].filter(Boolean).join(' · ');
    case 'cancelled': return ['Cancelled', item.host].filter(Boolean).join(' · ');
    default: return ['Did not finish', item.host].filter(Boolean).join(' · ');
  }
}

export function downloadActions(item) {
  const resumable = item.paused || (item.stalled && item.canResume);
  switch (item.state) {
    case 'running': return [resumable ? ['resume', 'Resume'] : !item.stalled && ['pause', 'Pause'], ['cancel', 'Cancel']].filter(Boolean);
    case 'confirm': return [['keep', 'Keep'], ['discard', 'Discard']];
    case 'completed': return [['show', 'Show in folder'], ['remove', 'Remove']];
    default: return [item.canRetry && ['retry', 'Try again'], ['remove', 'Remove']].filter(Boolean);
  }
}

// Overall progress of running downloads from 0 to 1, or null when a size is unknown.
export function downloadProgress(items) {
  const running = items.filter(item => item.state === 'running');
  if (!running.length || running.some(item => !item.total)) return null;
  const total = running.reduce((sum, item) => sum + item.total, 0);
  return Math.min(1, running.reduce((sum, item) => sum + item.received, 0) / total);
}

export const DownloadsMixin = {
  initDownloads() {
    const button = document.createElement('button');
    button.id = 'btn-downloads';
    button.className = 'nav-btn downloads-btn hidden';
    button.setAttribute('aria-label', 'Downloads');
    // Inline, because an image here delays the window's load event at startup.
    button.innerHTML = '<svg class="nav-menu-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4v11m0 0l-4.5-4.5M12 15l4.5-4.5M5 19h14"/></svg><span class="downloads-meter"><span></span></span>';
    button.addEventListener('click', () => this.toggleDownloads());
    document.getElementById('btn-tab-expose')?.before(button);
    this.btnDownloads = button;

    const panel = document.createElement('section');
    panel.id = 'downloads-panel';
    panel.className = 'downloads-panel hidden';
    panel.setAttribute('aria-label', 'Downloads');
    panel.tabIndex = -1;
    panel.innerHTML = `<header><h3>Downloads</h3><button type="button" class="settings-action" data-downloads="folder">Open folder</button>
      <button type="button" class="settings-action" data-downloads="clear">Clear list</button>
      <button type="button" class="downloads-close" data-downloads="close" aria-label="Close downloads">×</button></header>
      <p class="downloads-message" role="status"></p><div class="downloads-list"></div>`;
    panel.addEventListener('click', event => void this.onDownloadsClick(event));
    this.browserContent.appendChild(panel);
    this.downloadsPanel = panel;
    this.downloadRows = new Map();
    this.downloadItems = [];
    window.shiiraAPI.downloads.onChanged((items, front) => this.updateDownloads(items, front));
    void window.shiiraAPI.downloads.list().then(items => this.updateDownloads(items, false))
      .catch(error => console.error('[Downloads] Could not load the list:', error));
  },

  updateDownloads(items, front) {
    const waiting = new Set(this.downloadItems.filter(item => item.state === 'confirm').map(item => item.id));
    const newlyWaiting = items.some(item => item.state === 'confirm' && !waiting.has(item.id));
    this.downloadItems = items;
    this.renderDownloads();
    // A held program needs an answer, so show it where the user is looking.
    if (newlyWaiting && front) this.showDownloads();
  },

  toggleDownloads() {
    if (!this.downloadsPanel.classList.contains('hidden')) { this.hideDownloads(); return; }
    this.showDownloads();
    // Moves focus out of the page, so clicking the page closes the panel.
    this.downloadsPanel.focus();
  },

  showDownloads() {
    this.setDownloadsMessage('');
    this.downloadsPanel.classList.remove('hidden');
    this.renderDownloads();
  },

  hideDownloads() {
    this.downloadsPanel?.classList.add('hidden');
  },

  setDownloadsMessage(text) {
    this.downloadsPanel.querySelector('.downloads-message').textContent = text;
  },

  async onDownloadsClick(event) {
    const control = event.target.closest('button');
    if (!control) return;
    this.setDownloadsMessage('');
    switch (control.dataset.downloads) {
      case 'close': this.hideDownloads(); return;
      case 'clear': await window.shiiraAPI.downloads.clear(); return;
      case 'folder': {
        const opened = await window.shiiraAPI.browserSettings.openDownloadDirectory();
        if (opened?.error) this.setDownloadsMessage('The download folder could not be opened.');
        return;
      }
    }
    const id = control.closest('[data-download-id]')?.dataset.downloadId;
    if (!id || !control.dataset.action) return;
    const result = await window.shiiraAPI.downloads.act(id, control.dataset.action);
    if (result?.error) this.setDownloadsMessage(result.error);
  },

  renderDownloads() {
    const items = this.downloadItems;
    const running = items.filter(item => item.state === 'running').length;
    const waiting = items.some(item => item.state === 'confirm');
    const progress = downloadProgress(items);
    this.btnDownloads.classList.toggle('hidden', !items.length);
    this.btnDownloads.classList.toggle('running', running > 0);
    this.btnDownloads.classList.toggle('waiting', waiting);
    this.btnDownloads.classList.toggle('unknown', running > 0 && progress === null);
    this.btnDownloads.querySelector('.downloads-meter span').style.width = `${Math.round((progress ?? 1) * 100)}%`;
    this.btnDownloads.title = waiting ? 'Downloads: a program is waiting for your decision' : running ? `Downloads: ${running} in progress` : 'Downloads';

    if (this.downloadsPanel.classList.contains('hidden')) return;
    const list = this.downloadsPanel.querySelector('.downloads-list');
    this.downloadsPanel.querySelector('[data-downloads="clear"]').classList.toggle('hidden', !items.some(item => !['running', 'confirm'].includes(item.state)));
    if (!items.length) {
      this.downloadRows.clear();
      const empty = document.createElement('p');
      empty.className = 'downloads-empty';
      empty.textContent = 'Files you download appear here.';
      list.replaceChildren(empty);
      return;
    }
    list.querySelector('.downloads-empty')?.remove();
    const ids = new Set(items.map(item => item.id));
    for (const [id, row] of this.downloadRows) if (!ids.has(id)) { row.remove(); this.downloadRows.delete(id); }
    items.forEach((item, index) => {
      let row = this.downloadRows.get(item.id);
      if (!row) {
        row = document.createElement('article');
        row.dataset.downloadId = item.id;
        row.innerHTML = '<div class="download-name"><strong></strong><span class="download-tag hidden"></span></div><p></p><div class="download-progress hidden"><span></span></div><div class="download-actions"></div>';
        this.downloadRows.set(item.id, row);
      }
      if (list.children[index] !== row) list.insertBefore(row, list.children[index] || null);
      this.renderDownloadRow(row, item);
    });
  },

  // Progress arrives several times a second. Rows stay in place so a click or
  // keyboard focus on a button is never lost to a redraw.
  renderDownloadRow(row, item) {
    row.className = `download-item ${item.state}`;
    const name = row.querySelector('strong');
    name.textContent = item.name;
    name.title = item.name;
    const tag = row.querySelector('.download-tag');
    const profile = item.profileId !== 'default' ? this.profiles?.find(p => p.id === item.profileId)?.name : '';
    tag.textContent = item.private ? 'Private' : profile || '';
    tag.classList.toggle('hidden', !tag.textContent);
    row.querySelector('p').textContent = downloadStatus(item);
    const progress = row.querySelector('.download-progress');
    progress.classList.toggle('hidden', item.state !== 'running');
    progress.classList.toggle('unknown', !item.total);
    progress.firstElementChild.style.width = item.total ? `${Math.min(100, item.received / item.total * 100)}%` : '100%';

    const actions = downloadActions(item);
    const signature = actions.map(([id]) => id).join();
    if (row.dataset.actions === signature) return;
    row.dataset.actions = signature;
    row.querySelector('.download-actions').replaceChildren(...actions.map(([id, label]) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'settings-action';
      button.dataset.action = id;
      button.textContent = label;
      button.setAttribute('aria-label', `${label}: ${item.name}`);
      return button;
    }));
  }
};
