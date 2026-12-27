// Webview Events Module
// Handles webview event setup and content script injection coordination

import { isInternalUrl, getDomain } from './utils.js';
import { linkRoutingScript } from './link-routing.js';

export const WebviewEventsMixin = {
  setupWebviewEvents(webview, tabId) {
    const self = this;
    self.setupPasswordAutofill(webview);
    
    // Close bookmark context menus when webview receives focus (user clicked inside)
    webview.addEventListener('focus', () => {
      if (self.splitPair?.includes(tabId) && tabId !== self.activeTabId) self.switchTab(tabId);
      if (self.hideAllContextMenus) {
        self.hideAllContextMenus();
      }
    });
    
    webview.addEventListener('did-start-loading', () => {
      self.updateStatus('Loading...');
      self.updateTabLoading(tabId, true);
    });
    
    webview.addEventListener('did-stop-loading', () => {
      self.updateStatus('Ready');
      self.updateTabLoading(tabId, false);
      if (tabId === self.activeTabId) {
        self.updateNavigationButtons();
      }
    });
    
    webview.addEventListener('page-title-updated', (e) => {
      self.updateTabTitle(tabId, e.title);
    });
    
    webview.addEventListener('page-favicon-updated', (e) => {
      if (e.favicons && e.favicons.length > 0) {
        self.updateTabFavicon(tabId, e.favicons[0]);
      }
    });
    
    webview.addEventListener('did-start-navigation', (e) => {
      if (!e.isMainFrame || e.isInPlace) return;
      const tab = self.tabs.find(t => t.id === tabId);
      if (tab?.webview !== webview) return;
      self.closeFind?.(tab);
      self.clearPageStatus?.(tab);
    });

    webview.addEventListener('found-in-page', (e) => self.onFoundInPage?.(tabId, e.result));
    webview.addEventListener('update-target-url', (e) => self.showLinkPreview?.(e.url, webview));

    webview.addEventListener('did-navigate', (e) => {
      const tab = self.tabs.find(t => t.id === tabId);
      
      // Close any open context menus when navigating
      if (self.hideAllContextMenus) {
        self.hideAllContextMenus();
      }
      
      // Store URL on the tab object for other methods to use
      if (tab) {
        tab.url = e.url;
        tab.hasUserInput = false;
        tab.isPictureInPicture = false;
        tab.sleepBlocked = false;
        self.updateLittleWindow?.();
        tab.mediaState = null;
        self.renderMiniPlayers?.();
        self.recordTabNavigation?.(tab, e.url);
      }
      
      if (tabId === self.activeTabId) {
        self.urlInput.value = e.url;
        self.updateSecurityIndicator(e.url);
        self.updateNavigationButtons();
        
        // Update bookmark icon state
        if (self.updateBookmarkIconState) {
          self.updateBookmarkIconState(e.url);
        }
        
        // Hide welcome page when navigating
        if (e.url && e.url !== 'about:blank') {
          self.welcomePage.classList.add('hidden');
          self.welcomePage.classList.remove('blank-tab');
        }
      }
      
      if (tab && !tab.privateMode && !isInternalUrl(e.url)) {
        const title = tab ? tab.title : 'New Tab';
        const favicon = tab ? tab.favicon : null;
        self.addToHistory(e.url, title, favicon, self.profileForTab?.(tab) || 'default');
      }
      
      // Inject scripts
      console.log('[Webview] did-navigate event for:', e.url);
      self.injectCosmeticCSS(webview, e.url);
      self.injectAdBlockScript(webview, e.url);
      self.injectLinkRouting(webview, e.url);
      self.injectForcedDarkMode?.(webview, e.url);
    });
    
    webview.addEventListener('dom-ready', () => {
      try {
        const url = webview.getURL();
        if (url) {
          console.log('[Webview] dom-ready event for:', url);
          self.restoreTabScroll?.(self.tabs.find(t => t.id === tabId), webview, url);
          self.injectAdBlockScript(webview, url);
          self.injectCosmeticCSS(webview, url);
          self.injectLinkRouting(webview, url);
          self.injectForcedDarkMode?.(webview, url);
          if (tabId === self.activeTabId) self.updateDeveloperMode?.();
          if (tabId === self.activeTabId) {
            self.updateNavigationButtons();
          }
        }
      } catch (e) {
        console.error('[Webview] Error in dom-ready:', e);
      }
    });
    
    webview.addEventListener('did-navigate-in-page', (e) => {
      const tab = self.tabs.find(t => t.id === tabId);
      if (tabId === self.activeTabId && e.isMainFrame) {
        self.recordTabNavigation?.(tab, e.url);
        self.urlInput.value = e.url;
        self.updateSecurityIndicator(e.url);
        self.updateNavigationButtons();
        
        // Update bookmark icon state
        if (self.updateBookmarkIconState) {
          self.updateBookmarkIconState(e.url);
        }
      }
      
      if (e.isMainFrame && tab && !tab.privateMode && !isInternalUrl(e.url)) {
        const title = tab ? tab.title : 'New Tab';
        const favicon = tab ? tab.favicon : null;
        self.addToHistory(e.url, title, favicon, self.profileForTab?.(tab) || 'default');
        self.injectCosmeticCSS(webview, e.url);
        self.injectAdBlockScript(webview, e.url);
        self.injectLinkRouting(webview, e.url);
        self.injectForcedDarkMode?.(webview, e.url);
      }
    });
    
    webview.addEventListener('context-menu', (e) => {
      self.showWebviewContextMenu(e, webview);
    });
    
    webview.addEventListener('focus', () => {
      self.closeAllPopups();
      // Clicking the other half of a split view makes that tab the active one.
      if (self.splitPair?.includes(tabId) && tabId !== self.activeTabId) {
        self.switchTab(tabId);
      }
    });
    
    // Crash and error handling
    webview.addEventListener('crashed', (e) => {
      console.error('[Webview] Page crashed:', { killed: e.killed, tabId });
      const tab = self.tabs.find(t => t.id === tabId);
      if (tab) {
        tab.element.classList.add('tab-crashed');
        self.setStatus('Page crashed - please reload', 5000);
      }
    });
    
    webview.addEventListener('did-fail-load', (e) => {
      if (e.errorCode !== -3) { // -3 is ERR_ABORTED (user navigation)
        console.error('[Webview] Failed to load:', { 
          url: e.validatedURL, 
          errorCode: e.errorCode, 
          errorDescription: e.errorDescription,
          tabId
        });
        const tab = self.tabs.find(t => t.id === tabId);
        if (e.isMainFrame && tab?.webview === webview) self.setLoadError?.(tab, e);
      }
    });
    
    webview.addEventListener('plugin-crashed', (e) => {
      console.error('[Webview] Plugin crashed:', { name: e.name, version: e.version, tabId });
    });
    
    webview.addEventListener('unresponsive', () => {
      console.warn('[Webview] Page became unresponsive:', tabId);
    });
    
    webview.addEventListener('responsive', () => {
      console.log('[Webview] Page became responsive again:', tabId);
    });
    
    // Console messages come from the page itself, so they may only do what a page
    // could do anyway. Never answer one with private data.
    webview.addEventListener('console-message', (e) => {
      if (e.message && e.message.startsWith('[SHIIRA_PEEK_LINK] ')) {
        const url = e.message.slice('[SHIIRA_PEEK_LINK] '.length).trim();
        if (/^https?:\/\//i.test(url)) {
          self.openPeek ? self.openPeek(url, tabId) : self.openLinkInTabOnce(url, tabId);
        }
        return;
      }

      if (e.message && e.message.startsWith('[SHIIRA_OPEN_LINK] ')) {
        const url = e.message.slice('[SHIIRA_OPEN_LINK] '.length).trim();
        if (/^https?:\/\//i.test(url)) {
          self.openLinkInTabOnce(url, tabId);
        }
        return;
      }

      if (e.message && e.message.startsWith('[SHIIRA_AD_BLOCKED]')) {
        const count = parseInt(e.message.split(' ')[1], 10);
        const tab = self.tabs.find(t => t.id === tabId);
        if (tab && !isNaN(count)) {
          tab.adsBlocked = count;
          if (tabId === self.activeTabId) {
            self.updateAdCounter(count);
          }
        }
      }
    });
    
    // Event-driven media state replaces a 500 ms IPC poll for every loaded tab.
    const mediaState = playing => {
      const tab = self.tabs.find(t => t.id === tabId);
      if (!tab) return;
      tab.isPlayingAudio = playing;
      self.updateTabAudioIcon(tabId);
    };
    webview.addEventListener('media-started-playing', () => mediaState(true));
    webview.addEventListener('media-paused', () => mediaState(false));
    webview.addEventListener('ipc-message', event => {
      const tab = self.tabs.find(t => t.id === tabId);
      if (!tab) return;
      if (event.channel === 'shiira-page-edited') tab.hasUserInput = true;
      if (event.channel === 'shiira-page-pip') tab.isPictureInPicture = event.args[0] === true;
      if (event.channel === 'shiira-media-state') {
        const state = event.args[0];
        if (!state || typeof state.paused !== 'boolean') return;
        const previous = tab.mediaState;
        if (!state.paused && tab.mediaState?.paused !== false) tab.mediaDismissed = false;
        tab.mediaState = { paused: state.paused, muted: state.muted === true,
          time: Number.isFinite(state.time) ? Math.max(0, state.time) : 0, duration: Number.isFinite(state.duration) ? Math.max(0, state.duration) : 0 };
        tab.isPlayingAudio = !state.paused;
        self.updateTabAudioIcon(tab.id);
        if (!previous || previous.paused !== state.paused || previous.muted !== state.muted || previous.duration !== state.duration) self.renderMiniPlayers?.();
        else self.updateMiniPlayerProgress?.(tab);
      }
    });

  },

  openLinkInTabOnce(url, sourceTabId = this.activeTabId) {
    if (!url || url === 'about:blank') return;
    if (this.isLittle) { void window.shiiraAPI.externalLinks.openMain(url); return; }

    const now = Date.now();
    if (!this._recentlyOpenedLinks) {
      this._recentlyOpenedLinks = new Map();
    }

    for (const [key, time] of this._recentlyOpenedLinks) {
      if (now - time > 1500) {
        this._recentlyOpenedLinks.delete(key);
      }
    }

    const source = this.tabs.find(tab => tab.id === sourceTabId);
    const key = `${sourceTabId}\n${url}`;
    const previous = this._recentlyOpenedLinks.get(key);
    if (previous && now - previous < 1000) {
      return;
    }

    this._recentlyOpenedLinks.set(key, now);
    this.createTab(url, { spaceId: source?.spaceId || this.focusedSpaceId, privateMode: source?.privateMode === true });
  },

  injectLinkRouting(webview, url) {
    if (!webview || !url || isInternalUrl(url) || url === 'about:blank') return;
    const tab = this.tabs.find(tab => tab.webview === webview);
    const script = linkRoutingScript({ peekEnabled: this.isPeekEnabled?.() === true,
      pinned: tab?.section === 'pinned' || tab?.section === 'favorites' });

    webview.executeJavaScript(script, true).catch(error => {
      console.warn('[Webview] Failed to inject link routing:', error);
    });
  }
};
