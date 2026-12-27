// Command bar (Ctrl+T in the sidebar layout): open a site, search, jump to any tab or space, or run an action.
// Modelled on Arc's command bar and Solamar's (https://github.com/Bambeek/solamar, GPL-3.0-or-later).

import { escapeHtml } from './utils.js';
import { hostOf, letterIcon, sortByPosition } from './spaces-model.js';
import { matchSiteSearch, siteSearchUrl } from './site-search.js';

const MAX_RESULTS = 12;

function looksLikeAddress(text) {
  return /^(https?|shiira|file):\/\//i.test(text) || /^[\w-]+(\.[\w-]+)+(:\d+)?(\/\S*)?$/.test(text) || /^localhost(:\d+)?(\/\S*)?$/i.test(text);
}

function matches(query, ...fields) {
  const haystack = fields.filter(Boolean).join(' ').toLowerCase();
  return query.split(/\s+/).every(word => haystack.includes(word));
}

export const CommandBarMixin = {
  initCommandBar() {
    this.commandBar = document.getElementById('command-bar');
    this.commandInput = document.getElementById('command-bar-input');
    this.commandResults = document.getElementById('command-bar-results');
    if (!this.commandBar) return;
    this.commandItems = [];
    this.commandIndex = 0;
    this.commandSuggestions = [];
    this.commandSiteButton = document.getElementById('command-site-search');
    this.commandSiteButton?.addEventListener('click', () => this.setCommandSiteSearch(null));

    this.commandInput.addEventListener('input', () => {
      this.commandIndex = 0;
      this.renderCommandResults();
      this.fetchCommandSuggestions();
    });
    this.commandInput.addEventListener('keydown', (event) => {
      if (['Tab', 'ArrowDown', 'ArrowUp', 'Enter', 'Escape'].includes(event.key) || (event.key === 'Backspace' && this.commandSiteSearch && !this.commandInput.value)) event.stopPropagation();
      const site = !this.commandSiteSearch && matchSiteSearch(this.commandInput.value);
      if (event.key === 'Tab' && !event.shiftKey && site) {
        event.preventDefault();
        this.setCommandSiteSearch(site);
      } else if (event.key === 'Backspace' && this.commandSiteSearch && !this.commandInput.value) {
        event.preventDefault();
        this.setCommandSiteSearch(null);
      } else if (event.key === 'ArrowDown' || (event.key === 'Tab' && !event.shiftKey)) {
        event.preventDefault();
        this.moveCommandSelection(1);
      } else if (event.key === 'ArrowUp' || (event.key === 'Tab' && event.shiftKey)) {
        event.preventDefault();
        this.moveCommandSelection(-1);
      } else if (event.key === 'Enter') {
        event.preventDefault();
        this.runCommandItem(this.commandItems[this.commandIndex], { background: event.altKey, split: event.shiftKey });
      } else if (event.key === 'Escape') {
        event.preventDefault();
        if (this.commandSiteSearch) this.setCommandSiteSearch(null);
        else this.hideCommandBar();
      }
    });
    this.commandBar.addEventListener('mousedown', (event) => {
      if (event.target === this.commandBar) this.hideCommandBar();
    });
  },

  openCommandBar(text = '') {
    if (!this.commandBar) {
      this.createTab();
      return;
    }
    this.hideSidebarMenu?.();
    this.commandBar.classList.remove('hidden');
    this.commandInput.value = text;
    this.commandSiteSearch = null;
    this.updateCommandSiteSearch();
    this.commandIndex = 0;
    this.commandSuggestions = [];
    this.renderCommandResults();
    this.commandInput.focus();
    this.commandInput.select();
  },

  hideCommandBar() {
    if (!this.commandBar || this.commandBar.classList.contains('hidden')) return;
    this.commandBar.classList.add('hidden');
    clearTimeout(this.commandSuggestTimer);
  },

  isCommandBarOpen() {
    return Boolean(this.commandBar && !this.commandBar.classList.contains('hidden'));
  },

  moveCommandSelection(step) {
    if (!this.commandItems.length) return;
    this.commandIndex = (this.commandIndex + step + this.commandItems.length) % this.commandItems.length;
    this.highlightCommandResult();
  },

  updateCommandSiteSearch() {
    if (this.commandSiteButton) {
      this.commandSiteButton.classList.toggle('hidden', !this.commandSiteSearch);
      this.commandSiteButton.textContent = this.commandSiteSearch ? `${this.commandSiteSearch.name} ×` : '';
    }
    this.commandInput.placeholder = this.commandSiteSearch ? `Search ${this.commandSiteSearch.name}` : 'Search, enter an address, or type a command';
  },

  setCommandSiteSearch(site) {
    this.commandSiteSearch = site;
    this.commandInput.value = '';
    this.commandIndex = 0;
    this.commandSuggestions = [];
    clearTimeout(this.commandSuggestTimer);
    this.updateCommandSiteSearch();
    this.renderCommandResults();
    this.commandInput.focus();
  },

  fetchCommandSuggestions() {
    clearTimeout(this.commandSuggestTimer);
    const query = this.commandInput.value.trim();
    if (this.tabs.find(tab => tab.id === this.activeTabId)?.privateMode || this.commandSiteSearch || !query || looksLikeAddress(query) || query.length < 2) {
      this.commandSuggestions = [];
      return;
    }
    this.commandSuggestTimer = setTimeout(async () => {
      try {
        const suggestions = await window.shiiraAPI.getUrlSuggestions(query, this.currentSearchEngine);
        if (this.commandSiteSearch || !this.isCommandBarOpen() || this.commandInput.value.trim() !== query) return;
        this.commandSuggestions = (Array.isArray(suggestions) ? suggestions : [])
          .filter(s => typeof s === 'string' && s.toLowerCase() !== query.toLowerCase())
          .slice(0, 3);
        this.renderCommandResults();
      } catch {
        this.commandSuggestions = [];
      }
    }, 160);
  },

  getCommandActions() {
    const active = this.tabs.find(t => t.id === this.activeTabId);
    const space = this.getFocusedSpace?.();
    const actions = [
      { label: 'Notes and Easels', keywords: 'notes canvas notebook documents easel', run: () => this.showWorkspace() },
      { label: 'New Note', keywords: 'write text checklist note', run: () => this.showWorkspace('note') },
      { label: 'New Easel', keywords: 'canvas draw capture image sticky board', run: () => this.showWorkspace('easel') },
      { label: 'New Little Shiira Window', keywords: 'little arc mini quick window', hint: 'Ctrl+Alt+N', run: () => this.openLittleWindow() },
      { label: 'External Link Routing…', keywords: 'air traffic control route external links little space', run: () => this.showSettings('links') },
      { label: 'Keyboard Shortcuts…', keywords: 'keys keyboard shortcuts remap record', run: () => this.showSettings('shortcuts') },
      { label: 'New Space…', keywords: 'create add space', hint: '', run: () => this.openSpaceEditor('new') },
      space && { label: `Edit Space “${space.title}”…`, keywords: 'rename colour color icon emoji space theme', run: () => this.openSpaceEditor('edit', space.id) },
      this.layout === 'sidebar' && { label: this.sidebarCollapsed ? 'Show Sidebar' : 'Hide Sidebar', keywords: 'toggle sidebar collapse', hint: 'Ctrl+S', run: () => this.toggleSidebar() },
      { label: this.layout === 'sidebar' ? 'Use Top Tabs Layout' : 'Use Vertical Sidebar Layout', keywords: 'layout tabs sidebar vertical horizontal arc classic', run: () => this.setLayout(this.layout === 'sidebar' ? 'tabs' : 'sidebar') },
      active && !active.isHome && { label: this.splitPair ? 'Exit Split View' : 'Split View with Next Tab', keywords: 'split view side by side', hint: 'Ctrl+Shift+\\', run: () => this.toggleSplitView() },
      active && active.section === 'today' && this.canPin?.(active) && { label: 'Pin Tab', keywords: 'pin keep', hint: 'Ctrl+D', run: () => this.togglePin(active.id) },
      active && active.section === 'pinned' && { label: 'Unpin Tab', keywords: 'unpin', hint: 'Ctrl+D', run: () => this.togglePin(active.id) },
      active && active.section !== 'favorites' && this.canPin?.(active) && { label: 'Add Tab to Favorites', keywords: 'favorite favourite star', run: () => this.toggleFavorite(active.id) },
      active && !active.isHome && { label: 'Copy Link', keywords: 'copy url address', hint: 'Ctrl+Shift+C', run: () => this.copyTabUrl(active.id) },
      active && !active.isHome && { label: 'Copy Link as Markdown', keywords: 'copy markdown clean link', hint: 'Ctrl+Alt+Shift+C', run: () => this.copyTabUrl(active.id, { markdown: true }) },
      this.canSendToDevice?.(active) && { label: 'Send Tab to Device…', keywords: 'send share phone device mobile pairdrop', run: () => this.sendTabToDevice(active.id) },
      { label: 'Open PairDrop', keywords: 'devices phone receive files send mobile android', run: () => this.openPairDrop() },
      { label: 'Devices…', keywords: 'devices phone pair send mobile android', run: () => this.showSettings('devices') },
      active?.webview && { label: 'Find in Page…', keywords: 'find search text page', hint: 'Ctrl+F', run: () => this.openFind() },
      active?.webview && { label: 'Print…', keywords: 'print paper pdf', hint: 'Ctrl+P', run: () => this.printPage() },
      active?.webview && { label: 'Save Page As…', keywords: 'save page offline html mhtml', run: () => this.savePage() },
      active?.webview && { label: 'Capture an Area to Clipboard', keywords: 'screenshot capture image area', hint: 'Ctrl+Shift+2', run: () => this.startAreaCapture() },
      active?.webview && { label: 'Save Visible Page Capture…', keywords: 'screenshot capture image visible png', run: () => this.capturePage('visible') },
      active?.webview && { label: 'Save Full Page Capture…', keywords: 'screenshot capture image full entire png', run: () => this.capturePage('full') },
      active?.webview && !active.privateMode && { label: 'Boost This Site…', keywords: 'boost css customize zap hide element', run: () => this.showBoosts() },
      active?.webview && { label: this.isDeveloperMode?.() ? 'Turn Developer Mode Off' : 'Turn Developer Mode On', keywords: 'developer localhost toolbar url', run: () => this.toggleDeveloperMode() },
      active?.webview && { label: 'Open Page Developer Tools', keywords: 'developer devtools inspect console', hint: 'Ctrl+Shift+I', run: () => this.togglePageDevTools() },
      active?.webview && { label: 'Toggle Automatic Picture-in-Picture for This Site', keywords: 'video pip picture automatic', run: () => this.toggleSiteAutoPip() },
      this.splitPair?.length < 4 && { label: 'Add Page to Split View', keywords: 'add pane third fourth split', run: () => this.addNextSplitPane() },
      this.splitPair && { label: 'Arrange Split Pages Side by Side', keywords: 'split horizontal columns', run: () => this.setSplitLayout('columns') },
      this.splitPair && { label: 'Stack Split Pages Vertically', keywords: 'split vertical rows stacked', run: () => this.setSplitLayout('rows') },
      this.splitPair?.length > 2 && { label: 'Arrange Split Pages in a Grid', keywords: 'split grid panes', run: () => this.setSplitLayout('grid') },
      space && { label: 'Export Space as Bookmarks…', keywords: 'export share space bookmarks html', run: () => this.exportSpaceBookmarks(space.id) },
      { label: 'New Folder…', keywords: 'folder group pinned', run: () => this.createSidebarFolder() },
      { label: 'Clear Today Tabs', keywords: 'clear close archive today', run: () => this.clearTodayTabs() },
      { label: 'Archived Tabs', keywords: 'archive old closed', hint: 'Ctrl+Shift+A', run: () => this.showArchivePanel() },
      this.closedTabs?.length && { label: 'Reopen Closed Tab', keywords: 'reopen undo closed', hint: 'Ctrl+Shift+T', run: () => this.reopenClosedTab() },
      { label: 'New Private Tab', keywords: 'private incognito', hint: 'Ctrl+Shift+N', run: () => this.createTab(null, { privateMode: true, title: 'Private Tab' }) },
      { label: 'History', keywords: 'history visited', hint: 'Ctrl+H', run: () => this.showHistoryPanel() },
      { label: 'Downloads', keywords: 'downloads files saved', hint: 'Ctrl+J', run: () => this.showDownloads() },
      { label: 'Tab Expose', keywords: 'expose overview all tabs grid', hint: 'Ctrl+Shift+E', run: () => this.showTabExpose() },
      { label: 'Toggle Bookmarks Bar', keywords: 'bookmarks bar', hint: 'Ctrl+Shift+B', run: () => this.toggleBookmarksBar() },
      { label: 'Passwords', keywords: 'password anvil logins', run: () => this.showPasswordAnvil?.() },
      { label: 'Import from Arc…', keywords: 'arc import migrate move spaces', run: () => this.importFromArc() },
      { label: 'Import Bookmarks from Another Browser…', keywords: 'import migrate chrome edge brave firefox safari vivaldi opera html bookmarks', run: () => this.showBrowserImport() },
      { label: 'Themes', keywords: 'theme colour color look appearance', run: () => this.showThemesModal?.() },
      { label: 'Settings', keywords: 'settings preferences options', hint: 'Ctrl+,', run: () => this.showSettings() }
    ];
    return actions.filter(Boolean).map(action => ({ ...action, hint: action.hint && this.shortcutHint ? this.shortcutHint(action.hint) : action.hint, type: 'action' }));
  },

  buildCommandItems() {
    const raw = this.commandInput.value.trim();
    const query = raw.toLowerCase();
    const items = [];

    if (this.commandSiteSearch) {
      const site = this.commandSiteSearch;
      const url = siteSearchUrl(site, raw, this.getSearchMode?.('scira') || 'web');
      return [{ type: 'search', label: raw || `Search ${site.name}`, subtitle: raw ? `Search ${site.name}` : 'Type your search · Backspace or Escape to leave site search', url,
        run: (opts) => { if (raw) this.openFromCommandBar(url, opts); } }];
    }

    if (!query) {
      items.push({ type: 'new', label: 'Open a New Tab', subtitle: 'Shiira home page', run: () => this.createTab() });
      const recent = [...this.tabs]
        .filter(t => !t.isHome && t.id !== this.activeTabId && !t.element?.classList.contains('closing'))
        .sort((a, b) => (b.lastActiveAt || 0) - (a.lastActiveAt || 0))
        .slice(0, 5);
      recent.forEach(tab => items.push(this.tabCommandItem(tab)));
      return items.concat(this.getCommandActions().slice(0, 4));
    }

    // First choice: go to the address, or search for the words.
    if (looksLikeAddress(raw)) {
      const url = this.processUrl(raw);
      items.push({ type: 'open', label: raw, subtitle: 'Open this address', url, run: (opts) => this.openFromCommandBar(url, opts) });
    } else {
      const url = this.processUrl(raw);
      const engine = this.currentSearchEngine ? this.currentSearchEngine.charAt(0).toUpperCase() + this.currentSearchEngine.slice(1) : 'the web';
      items.push({ type: 'search', label: raw, subtitle: `Search ${engine}`, url, run: (opts) => this.openFromCommandBar(url, opts) });
    }

    // Tabs in every space.
    this.tabs
      .filter(t => !t.isHome && !t.element?.classList.contains('closing') && matches(query, t.customTitle, t.title, this.currentTabUrl?.(t)))
      .slice(0, 5)
      .forEach(tab => items.push(this.tabCommandItem(tab)));

    const site = matchSiteSearch(raw);
    if (site) items.push({ type: 'site', label: `Search ${site.name}`, subtitle: 'Press Tab, then type your search', hint: 'Tab', run: () => this.setCommandSiteSearch(site) });

    // Archived tabs remain discoverable after their page closes.
    (this.archive || [])
      .filter(entry => (entry.profileId || 'default') === (this.profileForSpace?.() || 'default'))
      .filter(entry => matches(query, entry.title, entry.url))
      .slice(0, 3)
      .forEach(entry => items.push({ type: 'archive', label: entry.title || entry.url, subtitle: `Archived · ${hostOf(entry.url)}`, url: entry.url, favicon: entry.favicon,
        run: (opts) => {
          const space = this.spaceForProfile ? this.spaceForProfile(entry.profileId || 'default', entry.spaceId) : { id: entry.spaceId };
          if (!space) { this.setStatus?.('Create a Space for this browser profile before restoring its archive.', 3000); return; }
          return this.openFromCommandBar(entry.url, { ...opts, spaceId: space.id });
        } }));

    // Spaces.
    sortByPosition(this.spaces || [])
      .filter(space => space.id !== this.focusedSpaceId && matches(query, space.title, 'space'))
      .forEach(space => items.push({ type: 'space', label: `${space.icon || ''} ${space.title}`.trim(), subtitle: 'Go to space', run: () => this.focusSpace(space.id) }));

    // Actions.
    this.getCommandActions()
      .filter(action => matches(query, action.label, action.keywords))
      .slice(0, 4)
      .forEach(action => items.push(action));

    // History.
    const openUrls = new Set(this.tabs.map(t => this.currentTabUrl?.(t)));
    (this.getHistorySuggestions?.(raw) || [])
      .filter(h => !openUrls.has(h.url))
      .slice(0, 4)
      .forEach(h => items.push({ type: 'history', label: h.text, subtitle: h.url, url: h.url, favicon: h.favicon, run: (opts) => this.openFromCommandBar(h.url, opts) }));

    // Online suggestions (only if suggestions are on in Settings > Search).
    this.commandSuggestions.forEach(text => {
      const url = this.processUrl(text);
      items.push({ type: 'suggestion', label: text, subtitle: 'Search suggestion', url, run: (opts) => this.openFromCommandBar(url, opts) });
    });

    return [...items.filter(item => item.type === 'tab'), ...items.filter(item => item.type !== 'tab')].slice(0, MAX_RESULTS);
  },

  tabCommandItem(tab) {
    const space = tab.spaceId && this.spaces?.find(s => s.id === tab.spaceId);
    const where = tab.section === 'favorites' ? 'Favorite' : tab.section === 'pinned' ? 'Pinned' : 'Tab';
    const spaceLabel = space && space.id !== this.focusedSpaceId ? ` · ${space.icon || ''} ${space.title}` : '';
    const url = this.currentTabUrl?.(tab) || tab.url || '';
    return {
      type: 'tab',
      label: tab.customTitle || tab.title || hostOf(url) || 'Tab',
      subtitle: `Switch to ${where.toLowerCase()} · ${hostOf(url) || url}${spaceLabel}`,
      url,
      favicon: tab.favicon,
      run: () => this.switchTab(tab.id)
    };
  },

  openFromCommandBar(url, { background = false, split = false, spaceId } = {}) {
    const active = this.tabs.find(tab => tab.id === this.activeTabId);
    const targetSpace = this.spaces?.some(space => space.id === spaceId) ? spaceId : this.focusedSpaceId;
    const canSplit = split && active && !active.isHome && !url.startsWith('shiira://search?');
    const id = this.createTab(url, { background: Boolean(canSplit || background), spaceId: canSplit ? this.focusedSpaceId : targetSpace, privateMode: active?.privateMode === true });
    if (canSplit) this.openSplitView(id);
  },

  renderCommandResults() {
    this.commandItems = this.buildCommandItems();
    this.commandIndex = Math.min(this.commandIndex, Math.max(0, this.commandItems.length - 1));
    const icons = {
      action: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="m13 2-9 12h8l-1 8 9-12h-8z"/></svg>',
      search: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>',
      suggestion: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>',
      open: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18"/></svg>',
      new: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg>',
      space: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="3" width="7" height="7" rx="2"/><rect x="14" y="3" width="7" height="7" rx="2"/><rect x="3" y="14" width="7" height="7" rx="2"/><rect x="14" y="14" width="7" height="7" rx="2"/></svg>'
    };
    this.commandResults.replaceChildren(...this.commandItems.map((item, index) => {
      const row = document.createElement('div');
      row.className = 'command-result';
      row.setAttribute('role', 'option');
      row.id = `command-result-${index}`;
      let icon = icons[item.type] || icons.open;
      if (item.favicon) icon = `<img src="${escapeHtml(item.favicon)}" width="16" height="16" alt="">`;
      else if (item.type === 'tab' || item.type === 'history') {
        const { letter, hue } = letterIcon(item.url, item.label);
        icon = `<span class="letter-icon" style="background:hsl(${hue} 45% 46%)">${escapeHtml(letter)}</span>`;
      }
      row.innerHTML = `
        <span class="command-result-icon">${icon}</span>
        <span class="command-result-text">
          <span class="command-result-label">${escapeHtml(item.label)}</span>
          ${item.subtitle ? `<span class="command-result-subtitle">${escapeHtml(item.subtitle)}</span>` : ''}
        </span>
        ${item.hint ? `<kbd class="command-result-hint">${escapeHtml(item.hint)}</kbd>` : ''}`;
      // A favicon that fails to load becomes the site's letter.
      row.querySelector('img')?.addEventListener('error', (event) => {
        const { letter, hue } = letterIcon(item.url, item.label);
        const fallback = document.createElement('span');
        fallback.className = 'letter-icon';
        fallback.style.background = `hsl(${hue} 45% 46%)`;
        fallback.textContent = letter;
        event.currentTarget.replaceWith(fallback);
      });
      row.addEventListener('mousemove', () => {
        if (this.commandIndex === index) return;
        this.commandIndex = index;
        this.highlightCommandResult();
      });
      row.addEventListener('mousedown', (event) => event.preventDefault());
      row.addEventListener('click', (event) => this.runCommandItem(item, { background: event.altKey, split: event.shiftKey }));
      return row;
    }));
    this.highlightCommandResult();
  },

  highlightCommandResult() {
    [...this.commandResults.children].forEach((row, index) => {
      const selected = index === this.commandIndex;
      row.classList.toggle('selected', selected);
      row.setAttribute('aria-selected', String(selected));
      if (selected) row.scrollIntoView({ block: 'nearest' });
    });
    this.commandInput.setAttribute('aria-activedescendant', `command-result-${this.commandIndex}`);
  },

  runCommandItem(item, options = {}) {
    if (!item) return;
    if (item.type === 'site') { item.run(); return; }
    if (this.commandSiteSearch && !this.commandInput.value.trim()) return;
    this.hideCommandBar();
    item.run(options);
  },

  // Ctrl+T: the command bar in the sidebar layout, a plain new tab in the top tabs layout.
  handleNewTabShortcut() {
    if (this.layout === 'sidebar' && this.commandBar) {
      if (this.isCommandBarOpen()) this.hideCommandBar();
      else this.openCommandBar();
    } else {
      this.createTab();
    }
  }
};
