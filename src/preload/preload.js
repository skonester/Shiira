const { contextBridge, ipcRenderer } = require('electron');

// Set the document canvas before stylesheets or the renderer module can paint.
function applyStartupBackground() {
  const root = document.documentElement;
  if (!root) return false;
  root.style.backgroundColor = 'var(--bg-primary, #020308)';
  root.style.colorScheme = 'dark';
  if (typeof process !== 'undefined' && process.argv.includes('--shiira-window-kind=little')) root.classList.add('little-window');
  return true;
}

if (!applyStartupBackground()) {
  const observer = new MutationObserver(() => {
    if (applyStartupBackground()) observer.disconnect();
  });
  observer.observe(document, { childList: true });
}

// Expose protected methods to the renderer process
contextBridge.exposeInMainWorld('shiiraAPI', {
  startupReady: () => ipcRenderer.send('startup-ready'),
  playbackAnalytics: {
    list: () => ipcRenderer.invoke('youtube-analytics-list'),
    get: id => ipcRenderer.invoke('youtube-analytics-get', id),
    export: id => ipcRenderer.invoke('youtube-analytics-export', id)
  },
  windowMode: typeof process !== 'undefined' && process.argv.includes('--shiira-window-kind=little') ? 'little' : 'browser',
  shortcuts: {
    get: () => ipcRenderer.invoke('shortcuts-get'),
    assign: (id, key, options) => ipcRenderer.invoke('shortcuts-assign', id, key, options),
    reset: (id, options) => ipcRenderer.invoke('shortcuts-reset', id, options),
    record: (id, recordId) => ipcRenderer.invoke('shortcuts-record', id, recordId),
    cancelRecord: () => ipcRenderer.invoke('shortcuts-cancel-record'),
    onChanged: callback => ipcRenderer.on('shortcuts-changed', (_event, settings) => callback(settings)),
    onRecorded: callback => ipcRenderer.on('shortcuts-recorded', (_event, result) => callback(result))
  },
  externalLinks: {
    get: () => ipcRenderer.invoke('external-links-get'),
    save: input => ipcRenderer.invoke('external-links-save', input),
    preview: url => ipcRenderer.invoke('external-links-preview', url),
    openLittle: url => ipcRenderer.invoke('external-links-open-little', url),
    openMain: (url, spaceId) => ipcRenderer.invoke('external-links-open-main', url, spaceId),
    promote: spaceId => ipcRenderer.invoke('external-links-promote', spaceId),
    onOpen: callback => ipcRenderer.on('external-link-open', (_event, request) => callback(request)),
    acknowledge: (id, result) => ipcRenderer.send('external-link-opened', id, result),
    onLittleOpen: callback => ipcRenderer.on('little-open', (_event, url) => callback(url)),
    onFocusAddress: callback => ipcRenderer.on('little-focus-address', () => callback()),
    onError: callback => ipcRenderer.on('little-error', (_event, error) => callback(error))
  },
  // Window controls
  minimize: () => ipcRenderer.invoke('window-minimize'),
  maximize: () => ipcRenderer.invoke('window-maximize'),
  close: () => ipcRenderer.invoke('window-close'),
  isMaximized: () => ipcRenderer.invoke('window-is-maximized'),
  
  // Window state listeners
  onMaximized: (callback) => {
    ipcRenderer.on('window-maximized', callback);
  },
  onRestored: (callback) => {
    ipcRenderer.on('window-restored', callback);
  },
  onOpenUrl: (callback) => {
    ipcRenderer.on('open-url', (event, url) => callback(url));
  },
  onOpenUrlInNewTab: (callback) => {
    ipcRenderer.on('open-url-in-new-tab', (event, url) => callback(url));
  },
  
  // Permission requests
  onPermissionRequest: (callback) => {
    ipcRenderer.on('permission-request', (event, data) => callback(data));
  },
  sendPermissionResponse: (requestId, granted, remember) => {
    ipcRenderer.send(`permission-response-${requestId}`, granted, remember);
  },
  
  // App info
  getAppInfo: () => ipcRenderer.invoke('get-app-info'),
  
  // Asset path resolver
  getAssetPath: (relativePath) => ipcRenderer.invoke('get-asset-path', relativePath),
  
  // Window management
  createNewWindow: (url) => ipcRenderer.invoke('create-new-window', url),
  createPasswordAnvilWindow: () => ipcRenderer.invoke('create-password-anvil-window'),
  downloadFile: (url, options) => ipcRenderer.invoke('download-url', url, options),
  copyImage: (url) => ipcRenderer.invoke('copy-image-url', url),
  clipboard: {
    readText: () => ipcRenderer.invoke('clipboard-read-text'),
    writeText: (text) => ipcRenderer.invoke('clipboard-write-text', text)
  },
  downloads: {
    list: () => ipcRenderer.invoke('downloads-list'),
    act: (id, action) => ipcRenderer.invoke('downloads-action', id, action),
    clear: () => ipcRenderer.invoke('downloads-clear'),
    onChanged: callback => ipcRenderer.on('downloads-changed', (_event, items, front) => callback(items, front))
  },
  devices: {
    get: () => ipcRenderer.invoke('devices-get'),
    enable: name => ipcRenderer.invoke('devices-enable', name),
    disable: () => ipcRenderer.invoke('devices-disable'),
    createInvite: () => ipcRenderer.invoke('devices-create-invite'),
    add: link => ipcRenderer.invoke('devices-add', link),
    remove: fp => ipcRenderer.invoke('devices-remove', fp),
    send: (fp, url, title) => ipcRenderer.invoke('devices-send', fp, url, title),
    pendingLinks: () => ipcRenderer.invoke('devices-pending-links'),
    resolveLink: linkId => ipcRenderer.invoke('devices-resolve-link', linkId),
    reconnect: () => ipcRenderer.invoke('devices-reconnect'),
    onChanged: callback => ipcRenderer.on('devices-changed', (_event, snapshot) => callback(snapshot)),
    onLinks: callback => ipcRenderer.on('devices-links', (_event, links, front) => callback(links, front))
  },
  showItemInFolder: (pathToShow) => ipcRenderer.invoke('show-item-in-folder', pathToShow),
  
  // Session management (tab persistence)
  session: {
    save: (sessionData) => ipcRenderer.invoke('session-save', sessionData),
    load: () => ipcRenderer.invoke('session-load'),
    clear: () => ipcRenderer.invoke('session-clear'),
    getWindowCount: () => ipcRenderer.invoke('get-window-count')
  },

  // Spaces, pinned tabs, favorites and archive (Arc-style sidebar)
  spaces: {
    load: () => ipcRenderer.invoke('spaces-load'),
    save: (doc, revision) => ipcRenderer.invoke('spaces-save', doc, revision),
    onChanged: callback => ipcRenderer.on('spaces-changed', (_event, doc) => callback(doc))
  },
  profiles: {
    list: () => ipcRenderer.invoke('profiles-list'),
    create: name => ipcRenderer.invoke('profiles-create', name),
    rename: (id, name) => ipcRenderer.invoke('profiles-rename', id, name),
    onChanged: callback => ipcRenderer.on('profiles-changed', (_event, profiles) => callback(profiles))
  },
  workspace: {
    list: profileId => ipcRenderer.invoke('workspace-list', profileId),
    read: id => ipcRenderer.invoke('workspace-read', id),
    create: (kind, profileId, title) => ipcRenderer.invoke('workspace-create', kind, profileId, title),
    save: doc => ipcRenderer.invoke('workspace-save', doc),
    copy: doc => ipcRenderer.invoke('workspace-copy', doc),
    remove: (id, revision) => ipcRenderer.invoke('workspace-delete', id, revision),
    image: (id, name) => ipcRenderer.invoke('workspace-image', id, name),
    addImage: (id, options) => ipcRenderer.invoke('workspace-add-image', id, options),
    export: (id, png) => ipcRenderer.invoke('workspace-export', id, png),
    onChanged: callback => ipcRenderer.on('workspace-changed', (_event, change) => callback(change))
  },

  // Chrome extensions
  extensions: {
    list: profileId => ipcRenderer.invoke('extensions-list', profileId),
    uninstall: (id, profileId) => ipcRenderer.invoke('extensions-uninstall', id, profileId),
    tabCreated: (requestId, webContentsId) => ipcRenderer.invoke('extensions-tab-created', requestId, webContentsId),
    tabSelected: (webContentsId) => ipcRenderer.invoke('extensions-tab-selected', webContentsId),
    decideInstall: (id, ok) => ipcRenderer.invoke('extensions-install-decision', id, ok),
    onCreateTab: (callback) => ipcRenderer.on('extensions-create-tab', (event, request) => callback(request)),
    onSelectTab: (callback) => ipcRenderer.on('extensions-select-tab', (event, webContentsId) => callback(webContentsId)),
    onCloseTab: (callback) => ipcRenderer.on('extensions-close-tab', (event, webContentsId) => callback(webContentsId)),
    onInstallPrompt: (callback) => ipcRenderer.on('extensions-install-prompt', (event, prompt) => callback(prompt)),
    onChanged: (callback) => ipcRenderer.on('extensions-changed', () => callback())
  },

  // Arc import (reads Arc's sidebar file, never changes it)
  arc: {
    locate: () => ipcRenderer.invoke('arc-locate'),
    chooseFile: () => ipcRenderer.invoke('arc-choose-file'),
    read: (filePath, options) => ipcRenderer.invoke('arc-read', filePath, options)
  },


  // Chrome Import
  boosts: {
    get: id => ipcRenderer.invoke('boosts-get', id),
    save: (id, origin, patch) => ipcRenderer.invoke('boosts-save', id, origin, patch)
  },
  pageTools: {
    mediaControl: (id, action, value) => ipcRenderer.invoke('page-media-control', id, action, value),
    canSleep: id => ipcRenderer.invoke('page-can-sleep', id),
    capture: (id, options) => ipcRenderer.invoke('page-capture', id, options),
    save: id => ipcRenderer.invoke('page-save', id),
    exportBookmarks: (title, html) => ipcRenderer.invoke('spaces-export-html', title, html)
  },
  browserImport: {
    detect: () => ipcRenderer.invoke('browser-import-detect'),
    preview: (source) => ipcRenderer.invoke('browser-import-preview', source),
    apply: (token, target) => ipcRenderer.invoke('browser-import-apply', token, target)
  },
  chromeImport: {
    getProfiles: () => ipcRenderer.invoke('chrome-get-profiles'),
    getImportSummary: (profileId) => ipcRenderer.invoke('chrome-get-import-summary', profileId),
    importBookmarks: (profileId) => ipcRenderer.invoke('chrome-import-bookmarks', profileId),
    importHistory: (profileId, limit) => ipcRenderer.invoke('chrome-import-history', profileId, limit),
    getSavedLogins: (profileId) => ipcRenderer.invoke('chrome-get-saved-logins', profileId)
  },
  
  // Privacy Settings
  privacy: {
    getSettings: () => ipcRenderer.invoke('privacy-get-settings'),
    setSetting: (key, value) => ipcRenderer.invoke('privacy-set-setting', key, value),
    clearBrowsingData: (kind) => ipcRenderer.invoke('privacy-clear-browsing-data', kind),
    clearSitePermissions: (hostname) => ipcRenderer.invoke('privacy-clear-site-permissions', hostname)
  },
  browserSettings: {
    get: () => ipcRenderer.invoke('browser-settings-get'),
    set: (key, value) => ipcRenderer.invoke('browser-settings-set', key, value),
    chooseDownloadDirectory: () => ipcRenderer.invoke('downloads-choose-directory'),
    resetDownloadDirectory: () => ipcRenderer.invoke('downloads-reset-directory'),
    openDownloadDirectory: () => ipcRenderer.invoke('downloads-open-directory')
  },

  // Shield (Encrypted DNS)
  shield: {
    getStatus: () => ipcRenderer.invoke('shield-get-status'),
    setEnabled: (enabled) => ipcRenderer.invoke('shield-set-enabled', enabled)
  },

  // Vault (Safe Folder)
  vault: {
    hasPin: () => ipcRenderer.invoke('vault-has-pin'),
    setupPin: (pin) => ipcRenderer.invoke('vault-setup-pin', pin),
    verifyPin: (pin) => ipcRenderer.invoke('vault-verify-pin', pin),
    tryBiometric: (reason) => ipcRenderer.invoke('vault-try-biometric', reason),
    safeList: () => ipcRenderer.invoke('vault-safe-list'),
    safeAdd: (name, base64Data, mimeType) => ipcRenderer.invoke('vault-safe-add', name, base64Data, mimeType),
    safeGet: (id) => ipcRenderer.invoke('vault-safe-get', id),
    safeRemove: (id) => ipcRenderer.invoke('vault-safe-remove', id)
  },

  // Favorites
  favorites: {
    get: () => ipcRenderer.invoke('favorites-get'),
    setEnabled: (enabled) => ipcRenderer.invoke('favorites-set-enabled', enabled),
    set: (slotIndex, url, name) => ipcRenderer.invoke('favorites-set', slotIndex, url, name),
    remove: (slotIndex) => ipcRenderer.invoke('favorites-remove', slotIndex)
  },
  
  // Bookmarks
  bookmarks: {
    get: () => ipcRenderer.invoke('bookmarks-get'),
    setBarEnabled: (enabled) => ipcRenderer.invoke('bookmarks-set-bar-enabled', enabled),
    isBarEnabled: () => ipcRenderer.invoke('bookmarks-is-bar-enabled'),
    add: ({ url, title, icon, folderId }) => ipcRenderer.invoke('bookmarks-add', { url, title, icon, folderId }),
    createFolder: ({ name, parentFolderId }) => ipcRenderer.invoke('bookmarks-create-folder', { name, parentFolderId }),
    remove: (itemId) => ipcRenderer.invoke('bookmarks-remove', itemId),
    update: (itemId, updates) => ipcRenderer.invoke('bookmarks-update', itemId, updates),
    move: (itemId, targetFolderId, targetIndex) => ipcRenderer.invoke('bookmarks-move', itemId, targetFolderId, targetIndex),
    isBookmarked: (url) => ipcRenderer.invoke('bookmarks-is-bookmarked', url),
    findByUrl: (url) => ipcRenderer.invoke('bookmarks-find-by-url', url),
    getFolders: () => ipcRenderer.invoke('bookmarks-get-folders'),
    import: (htmlContent) => ipcRenderer.invoke('bookmarks-import', htmlContent),
    saveIcon: (bookmarkId, base64Data, mimeType) => ipcRenderer.invoke('bookmarks-save-icon', bookmarkId, base64Data, mimeType),
    deleteIcon: (bookmarkId) => ipcRenderer.invoke('bookmarks-delete-icon', bookmarkId)
  },
  
  // URL Autocomplete
  getUrlSuggestions: (query, provider) => ipcRenderer.invoke('get-url-suggestions', query, provider),
  search: {
    status: () => ipcRenderer.invoke('search-status'),
    setKey: (provider, key) => ipcRenderer.invoke('search-set-key', provider, key),
    query: (request) => ipcRenderer.invoke('search-query', request),
    cancel: (id) => ipcRenderer.invoke('search-cancel', id)
  },
  
  // Auto-updater
  updates: {
    checkForUpdates: () => ipcRenderer.invoke('check-for-updates'),
    downloadUpdate: () => ipcRenderer.invoke('download-update'),
    installUpdate: () => ipcRenderer.invoke('install-update'),
    getStatus: () => ipcRenderer.invoke('get-update-status'),
    onUpdateStatus: (callback) => {
      ipcRenderer.on('update-status', (event, data) => callback(data));
    }
  },
  
  // Ad-blocker controls
  adBlocker: {
    getStatus: () => ipcRenderer.invoke('adblock-get-status'),
    setEnabled: (enabled) => ipcRenderer.invoke('adblock-set-enabled', enabled),
    getStats: () => ipcRenderer.invoke('adblock-get-stats'),
    resetStats: () => ipcRenderer.invoke('adblock-reset-stats'),
    getRulesets: () => ipcRenderer.invoke('adblock-get-rulesets'),
    setRulesets: (rulesetIds) => ipcRenderer.invoke('adblock-set-rulesets', rulesetIds),
    onStatsUpdated: (callback) => {
      const listener = (_event, stats) => callback(stats);
      ipcRenderer.on('adblock-stats-updated', listener);
      return () => ipcRenderer.removeListener('adblock-stats-updated', listener);
    }
  },
  
  // Cosmetic filter controls (element hiding)
  cosmeticFilter: {
    getStatus: () => ipcRenderer.invoke('cosmetic-get-status'),
    setEnabled: (enabled) => ipcRenderer.invoke('cosmetic-set-enabled', enabled),
    getCSS: (url) => ipcRenderer.invoke('cosmetic-get-css', url)
  },

  // Forced dark page rendering
  darkMode: {
    getDarkReaderScript: () => ipcRenderer.invoke('dark-reader-get-script')
  },
  
  // Script injection controls (YouTube ad blocking)
  scriptInjector: {
    getStatus: () => ipcRenderer.invoke('script-get-status'),
    setEnabled: (enabled) => ipcRenderer.invoke('script-set-enabled', enabled),
    getScript: (url) => ipcRenderer.invoke('script-get-for-url', url)
  },
  
  // Tab audio state
  isWebContentsAudible: (webContentsId) => ipcRenderer.invoke('is-webcontents-audible', webContentsId),
  
  // Keyboard shortcuts (from main process)
  onKeyboardShortcut: (callback) => {
    ipcRenderer.on('keyboard-shortcut', (event, shortcut) => callback(shortcut));
  },
});

// Expose password manager API
contextBridge.exposeInMainWorld('electronAPI', {
  passwords: {
    getAll: () => ipcRenderer.invoke('passwords-get-all'),
    getForUrl: (url) => ipcRenderer.invoke('passwords-get-for-url', url),
    add: (url, username, password) => ipcRenderer.invoke('passwords-add', url, username, password),
    update: (id, url, username, password) => ipcRenderer.invoke('passwords-update', id, url, username, password),
    delete: (id) => ipcRenderer.invoke('passwords-delete', id),
    importCSV: (csvData) => ipcRenderer.invoke('passwords-import-csv', csvData),
    importSelected: (entries) => ipcRenderer.invoke('passwords-import-selected', entries),
    deleteAll: () => ipcRenderer.invoke('passwords-delete-all')
  }
});
