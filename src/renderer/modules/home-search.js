import { SEARCH_ENGINES, SCIRA_SCOPES, normalizeSearchEngine, normalizeSearchMode, searchUrl, safeResultUrl, websiteSearchUrl } from './search-model.js';

const WEBSITE_FALLBACK_ERRORS = new Set(['missing_key', 'authentication', 'rate_limit', 'provider_error', 'timeout', 'network', 'invalid_response', 'unavailable', 'busy']);
const SCIRA_FALLBACK_ERRORS = new Set([...WEBSITE_FALLBACK_ERRORS, 'credential_unavailable']);

// Say whose problem it is: a Scira outage must not read like a bad API key.
export function sciraFallbackReason({ code, status } = {}) {
  if (status >= 500) return 'Scira’s API had a server error. Replacing your API key is unlikely to help.';
  return {
    authentication: 'Scira rejected your API key. Check it in Search settings.',
    rate_limit: 'Your Scira API key reached its request limit.',
    timeout: 'Scira’s API took too long to respond.',
    network: 'Scira’s API could not be reached.',
    invalid_response: 'Scira’s API returned an unreadable response.',
    credential_unavailable: 'Shiira could not read your saved Scira API key.'
  }[code] || 'The API request did not complete.';
}

export const HomeSearchMixin = {
  initHomeSearch() {
    this.searchPanel = document.getElementById('ai-search-results');
    this.searchContent = document.getElementById('ai-search-content');
    this.searchBadge = document.getElementById('home-search-provider');
    this.searchScope = document.getElementById('home-search-scope');
    this.sciraSearchMode = normalizeSearchMode('scira', localStorage.getItem('shiira-scira-scope'));
    if (this.searchScope) this.searchScope.value = this.sciraSearchMode;
    document.getElementById('search-fallback-retry')?.addEventListener('click', () => void this.retrySearchFallback());
    document.getElementById('search-fallback-settings')?.addEventListener('click', () => this.showSettings('search'));
    document.getElementById('search-fallback-dismiss')?.addEventListener('click', () => {
      const tab = this.tabs.find(tab => tab.id === this.activeTabId);
      if (tab) tab.searchFallback = null;
      this.renderSearchFallbackNotice(tab);
    });
    document.getElementById('ai-search-close')?.addEventListener('click', () => this.hideHomeSearch());
    document.getElementById('home-search-submit')?.addEventListener('click', () => {
      if (this.homeSearch.value.trim()) void this.performHomeSearch(this.homeSearch.value.trim());
    });
    this.searchScope?.addEventListener('change', () => {
      this.setSciraSearchMode(this.searchScope.value);
      const query = this.homeSearch.value.trim();
      if (query) void this.performHomeSearch(query, 'scira', { mode: this.searchScope.value });
    });
    this.initSearchCredentials();
    void this.loadSearchCredentials();
  },

  getSearchMode(provider = this.currentSearchEngine) {
    return normalizeSearchMode(provider, this.searchScope?.value || this.sciraSearchMode);
  },

  setSciraSearchMode(value) {
    this.sciraSearchMode = normalizeSearchMode('scira', value);
    localStorage.setItem('shiira-scira-scope', this.sciraSearchMode);
    if (this.searchScope) this.searchScope.value = this.sciraSearchMode;
    const tab = this.tabs.find(tab => tab.id === this.activeTabId);
    if (tab?.isHome) tab.homeSearchMode = this.sciraSearchMode;
  },

  async selectHomeSearchProvider(provider) {
    if (!Object.hasOwn(SEARCH_ENGINES, provider)) return;
    this.selectSearchEngine(provider);
    const tab = this.tabs.find(tab => tab.id === this.activeTabId);
    const query = this.homeSearch.value.trim() || tab?.searchState?.query || '';
    if (query) await this.performHomeSearch(query, provider);
    else this.homeSearch.focus();
  },

  createSearchTab(query, options = {}) {
    const provider = normalizeSearchEngine(options.provider || this.currentSearchEngine);
    const id = this.createHomeTab({ ...options, background: true });
    const tab = this.tabs.find(tab => tab.id === id);
    tab.searchState = { query, provider, mode: normalizeSearchMode(provider, options.mode ?? this.getSearchMode(provider)), status: options.deferLoad ? 'restored' : 'idle', page: 0 };
    tab.url = searchUrl(query, provider, tab.searchState.mode);
    this.updateTabTitle(id, `${SEARCH_ENGINES[provider].label}: ${query}`);
    if (!options.background && !options.deferLoad) this.switchTab(id);
    return id;
  },

  async performHomeSearch(query, provider = this.currentSearchEngine, { page = 0, mode, retry = false } = {}) {
    provider = normalizeSearchEngine(provider);
    mode = normalizeSearchMode(provider, mode ?? this.getSearchMode(provider));
    let tab = this.tabs.find(tab => tab.id === this.activeTabId);
    if (!tab?.isHome) {
      const id = this.createSearchTab(query, { provider, mode, privateMode: tab?.privateMode === true, deferLoad: true });
      this.switchTab(id);
      return this.performHomeSearch(query, provider, { page, mode, retry });
    }
    const sameRequest = tab.searchState;
    if (sameRequest?.status === 'loading' && sameRequest.query === query.trim() && sameRequest.provider === provider && sameRequest.mode === mode && sameRequest.page === page) return;
    // Provider chips, fallback buttons, restored tabs and the query input share
    // one source of truth. A fallback must not leave Scira selected in the UI.
    this.selectSearchEngine?.(provider);
    if (this.searchScope && provider === 'scira') this.searchScope.value = mode;
    if (provider === 'scira') tab.homeSearchMode = mode;
    const old = tab.searchState;
    if (old?.requestId) void window.shiiraAPI.search.cancel(old.requestId);
    this.homeSearchSequence = (this.homeSearchSequence || 0) + 1;
    const requestId = `search-${tab.id}-${this.homeSearchSequence}`;
    const state = { query: query.trim(), provider, mode, page, requestId, status: 'loading', result: page > 0 ? old?.result : null };
    tab.searchState = state;
    tab.url = searchUrl(state.query, provider, mode);
    this.updateTabTitle(tab.id, `${SEARCH_ENGINES[provider].label}: ${state.query}`);
    this.homeSearch.value = state.query;
    this.urlInput.value = tab.url;
    this.renderHomeSearch(tab);
    let response;
    try { response = await window.shiiraAPI.search.query({ id: requestId, query: state.query, provider, mode, page, retry }); }
    catch { response = { success: false, code: 'unavailable', error: 'Search is unavailable. Try again.' }; }
    // A newer search or a closed tab must never be overwritten by an old reply.
    if (tab.searchState !== state || !this.tabs.includes(tab)) return;
    if (response.success) {
      if (this.searchCredentialErrors) delete this.searchCredentialErrors[provider];
      let result = response.result;
      if (page > 0 && state.result) {
        const seen = new Set();
        result = { ...result, results: [...state.result.results, ...result.results].filter(item => !seen.has(item.url) && seen.add(item.url)) };
      }
      state.status = 'done';
      state.result = result;
    } else {
      state.status = response.code === 'canceled' ? 'canceled' : response.code === 'missing_key' ? 'setup' : 'error';
      state.error = response.error;
      state.code = response.code;
      state.httpStatus = response.status;
      state.providerRequestId = response.requestId;
      state.retryBlocked = response.retryBlocked === true;
    }
    state.requestId = null;
    // API credentials enhance search; they must never gate access to the selected
    // provider's website or silently switch the user to a different provider.
    const fallbackUrl = !response.success && provider === 'brave' && WEBSITE_FALLBACK_ERRORS.has(response.code) ? websiteSearchUrl(state.query, provider)
      : !response.success && provider === 'scira' && SCIRA_FALLBACK_ERRORS.has(response.code) ? websiteSearchUrl(state.query, provider, mode) : null;
    if (!response.success && response.code !== 'canceled' && response.code !== 'missing_key') {
      this.searchCredentialErrors ||= {};
      this.searchCredentialErrors[provider] = response.error;
    }
    if (fallbackUrl) {
      // Convert the request's own tab, even if the user switched tabs while it
      // was running. Clearing searchState prevents stale replies or retry loops.
      this.createWebviewForHomeTab(tab, fallbackUrl);
      if (response.code !== 'missing_key') {
        tab.searchFallback = { provider, mode, query: state.query, error: response.error, code: response.code, status: response.status, retryBlocked: response.retryBlocked === true };
      }
      if (this.activeTabId === tab.id) this.renderSearchFallbackNotice?.(tab);
    } else if (this.activeTabId === tab.id) this.renderHomeSearch(tab);
    void this.saveSession?.();
  },

  restoreHomeSearch(tab) {
    if (!this.searchPanel) return;
    this.homeSearch.value = tab?.searchState?.query || '';
    if (tab?.searchState) {
      this.urlInput.value = tab.url;
      this.selectSearchEngine?.(tab.searchState.provider);
      if (this.searchScope && tab.searchState.provider === 'scira') this.searchScope.value = normalizeSearchMode('scira', tab.searchState.mode);
    } else if (this.searchScope) {
      this.searchScope.value = normalizeSearchMode('scira', tab?.homeSearchMode || this.sciraSearchMode);
    }
    this.renderHomeSearch(tab);
    if (tab?.searchState?.status === 'idle') void this.performHomeSearch(tab.searchState.query, tab.searchState.provider, { mode: tab.searchState.mode });
  },

  renderHomeSearch(tab) {
    if (!this.searchPanel || !this.searchContent) return;
    const state = tab?.searchState;
    this.searchPanel.classList.toggle('hidden', !state);
    this.welcomePage.classList.toggle('has-search-results', Boolean(state));
    this.searchScope?.parentElement.classList.toggle('hidden', this.currentSearchEngine !== 'scira');
    if (!state) { this.searchContent.replaceChildren(); return; }
    this.searchBadge.textContent = `${SEARCH_ENGINES[state.provider].label}${state.provider === 'scira' && state.mode !== 'web' ? ` · ${state.mode}` : ''}`;
    this.searchPanel.setAttribute('aria-busy', String(state.status === 'loading'));
    this.searchContent.replaceChildren();
    const paragraph = (content, className = '') => {
      const p = document.createElement('p'); p.textContent = content; p.className = className; this.searchContent.append(p); return p;
    };
    const action = (label, run) => {
      const button = document.createElement('button'); button.type = 'button'; button.className = 'home-search-action'; button.textContent = label;
      button.addEventListener('click', run); this.searchContent.append(button);
    };
    if (state.status === 'loading') {
      paragraph(`Searching ${SEARCH_ENGINES[state.provider].label}…`, 'ai-loading');
      action('Cancel search', () => this.cancelHomeSearch(tab));
      return;
    }
    if (state.status === 'restored') paragraph('Your search was restored. Run it again to fetch fresh results.');
    else if (state.status === 'error' || state.status === 'canceled') {
      paragraph(state.error || 'Search canceled.', 'home-search-message');
      if (state.providerRequestId) paragraph(`Request ID: ${state.providerRequestId}`, 'home-search-note');
    }
    const result = state.result;
    if (result) {
      if (result.correctedQuery) paragraph(`Showing results for ${result.correctedQuery}`, 'home-search-note');
      if (result.answer) {
        const answer = document.createElement('div'); answer.className = 'home-search-answer';
        for (const block of result.answer.split(/\n{2,}/)) {
          const heading = /^#{1,4}\s+([^\n]+)$/.exec(block);
          const node = document.createElement(heading ? 'h3' : 'p');
          node.textContent = heading ? heading[1] : block;
          answer.append(node);
        }
        this.searchContent.append(answer);
      }
      for (const [index, item] of result.results.entries()) {
        const url = safeResultUrl(item.url);
        if (!url) continue;
        const card = document.createElement('article'); card.className = 'home-search-result';
        const link = document.createElement('a'); link.href = url; link.textContent = item.title;
        link.addEventListener('click', event => { event.preventDefault(); this.createTab(url, { background: event.ctrlKey || event.metaKey || event.altKey, privateMode: tab.privateMode === true }); });
        const host = document.createElement('small'); host.textContent = `${index + 1} · ${new URL(url).hostname}`;
        card.append(host, link);
        if (item.description) { const description = document.createElement('p'); description.textContent = item.description; card.append(description); }
        this.searchContent.append(card);
      }
      if (!result.answer && !result.results.length) paragraph(state.provider === 'duckduckgo' ? 'No quick answer was found. DuckDuckGo Quick provides instant answers and related topics, rather than full web results. Try Brave Search or Scira AI for a broader search.' : 'No results were returned. Try a different query.');
      if (result.more && state.status === 'done') action('More results', () => void this.performHomeSearch(state.query, state.provider, { page: state.page + 1, mode: state.mode }));
    }
    if (state.status !== 'done') {
      if (['missing_key', 'authentication', 'credential_unavailable'].includes(state.code)) action('Open Search settings', () => this.showSettings('search'));
      if (state.code !== 'missing_key') action(state.provider === 'scira' ? 'Retry Scira' : 'Search again', () => void this.performHomeSearch(state.query, state.provider, { page: state.page, mode: state.mode, retry: true }));
      if (state.provider === 'scira') action('Search on Scira', () => this.createWebviewForHomeTab(tab, websiteSearchUrl(state.query, 'scira', state.mode)));
      if (state.provider !== 'duckduckgo') action('Try DuckDuckGo Quick', () => void this.performHomeSearch(state.query, 'duckduckgo', { mode: 'web' }));
    }
  },

  cancelHomeSearch(tab) {
    if (tab?.searchState?.requestId) {
      void window.shiiraAPI.search.cancel(tab.searchState.requestId);
      tab.searchState = { ...tab.searchState, status: 'canceled', requestId: null, error: 'Search canceled.' };
      if (this.activeTabId === tab.id) this.renderHomeSearch(tab);
    }
  },

  hideHomeSearch() {
    const tab = this.tabs.find(tab => tab.id === this.activeTabId);
    this.cancelHomeSearch(tab);
    if (tab?.isHome) { tab.searchState = null; tab.url = 'shiira://home'; this.updateTabTitle(tab.id, tab.privateMode ? 'Private Tab' : 'Home'); }
    this.homeSearch.value = '';
    this.renderHomeSearch(tab);
  },

  initSearchCredentials() {
    for (const provider of ['brave', 'scira']) {
      document.getElementById(`search-${provider}-save`)?.addEventListener('click', () => void this.saveSearchCredential(provider));
      document.getElementById(`search-${provider}-remove`)?.addEventListener('click', () => void this.saveSearchCredential(provider, true));
      document.getElementById(`search-${provider}-key`)?.addEventListener('keydown', event => {
        if (event.key === 'Enter') { event.preventDefault(); void this.saveSearchCredential(provider); }
      });
    }
  },

  async loadSearchCredentials() {
    const revision = this.searchCredentialRevision;
    try {
      const status = await window.shiiraAPI.search.status();
      if (revision === this.searchCredentialRevision) this.renderSearchCredentials(status);
    } catch {
      if (revision !== this.searchCredentialRevision) return;
      for (const provider of ['brave', 'scira']) {
        const el = document.getElementById(`search-${provider}-status`);
        if (el) el.textContent = 'Could not load API key status. Try opening Search settings again.';
      }
    }
  },

  renderSearchCredentials(status, savedProvider = null) {
    this.searchCredentialStatus = status;
    for (const provider of ['brave', 'scira']) {
      const input = document.getElementById(`search-${provider}-key`);
      if (input?.disabled && provider !== savedProvider) continue;
      const configured = status[provider]?.configured;
      const el = document.getElementById(`search-${provider}-status`);
      const error = this.searchCredentialErrors?.[provider];
      if (el) el.textContent = (status[provider]?.error || (configured ? `API key configured${status[provider].source === 'environment' ? ' through environment' : ' in the system keychain'}.` : 'No API key configured.')) + (error ? ` Last API request: ${error}` : '');
      if (input) input.placeholder = configured ? 'API key configured. Paste a replacement to change it.' : 'Paste a key to save it';
    }
  },

  renderSearchFallbackNotice(tab) {
    const notice = document.getElementById('search-fallback-notice');
    if (!notice) return;
    notice.classList.toggle('hidden', !tab?.searchFallback);
    if (tab?.searchFallback) {
      const { provider, mode, error, code, status } = tab.searchFallback;
      document.getElementById('search-fallback-message').textContent = provider === 'scira'
        ? `Opened Scira ${SCIRA_SCOPES[normalizeSearchMode('scira', mode)].label} search. ${sciraFallbackReason({ code, status })}`
        : `${error} Opened ${SEARCH_ENGINES[provider].label} on the web instead.`;
    }
    document.getElementById('search-fallback-retry')?.classList.toggle('hidden', tab?.searchFallback?.provider !== 'scira');
  },

  async retrySearchFallback(tab = this.tabs.find(tab => tab.id === this.activeTabId)) {
    const fallback = tab?.searchFallback;
    if (!fallback || this.activeTabId !== tab.id) return;
    this.resetTabToHome(tab);
    await this.performHomeSearch(fallback.query, fallback.provider, { mode: fallback.mode, retry: true });
  },

  async saveSearchCredential(provider, remove = false) {
    const input = document.getElementById(`search-${provider}-key`);
    const status = document.getElementById(`search-${provider}-status`);
    if (input.disabled) return false;
    if (!remove && !input.value.trim()) { status.textContent = 'Enter an API key to save.'; return false; }
    const key = remove ? '' : input.value;
    this.searchCredentialRevision = (this.searchCredentialRevision || 0) + 1;
    const controls = [input, document.getElementById(`search-${provider}-save`), document.getElementById(`search-${provider}-remove`)];
    controls.forEach(control => { if (control) control.disabled = true; });
    status.textContent = remove ? 'Removing saved key…' : 'Saving key…';
    try {
      const response = await window.shiiraAPI.search.setKey(provider, key);
      if (!response.success) { status.textContent = response.error; return false; }
      input.value = '';
      if (this.searchCredentialErrors) delete this.searchCredentialErrors[provider];
      this.renderSearchCredentials(response.status, provider);
      return true;
    } catch { status.textContent = 'The API key could not be saved. Try again.'; return false; }
    finally { controls.forEach(control => { if (control) control.disabled = false; }); }
  }
};
