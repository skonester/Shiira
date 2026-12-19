// Find in page. Each tab keeps its own search, so switching tabs and back
// returns to the same match count.

const currentFind = tab => (tab?.find && tab.webview && !tab.loadError ? tab.find : null);

export const FindInPageMixin = {
  initFindInPage() {
    const bar = document.createElement('div');
    bar.id = 'find-bar';
    bar.className = 'find-bar hidden';
    bar.setAttribute('role', 'search');
    bar.innerHTML = `<input id="find-input" type="text" spellcheck="false" autocomplete="off" maxlength="200" placeholder="Find in page" aria-label="Find in page">
      <span id="find-count" role="status" aria-live="polite"></span>
      <button type="button" data-find="previous" title="Previous match (Shift+Enter)" aria-label="Previous match">↑</button>
      <button type="button" data-find="next" title="Next match (Enter)" aria-label="Next match">↓</button>
      <button type="button" data-find="close" title="Close (Esc)" aria-label="Close find bar">×</button>`;
    this.browserContent.appendChild(bar);
    this.findBar = bar;
    this.findInput = bar.querySelector('input');
    this.findCount = bar.querySelector('#find-count');
    this.findInput.addEventListener('input', () => this.searchInPage(this.findInput.value));
    this.findInput.addEventListener('keydown', event => {
      if (event.key !== 'Enter' || event.isComposing) return;
      event.preventDefault();
      this.stepFind(!event.shiftKey);
    });
    bar.addEventListener('click', event => {
      const action = event.target.closest('button')?.dataset.find;
      if (action === 'close') this.closeFind();
      else if (action) this.stepFind(action === 'next');
    });
    window.addEventListener('resize', () => this.placeFindBar());
  },

  async openFind() {
    if (this.settingsModal && !this.settingsModal.classList.contains('hidden')) {
      document.getElementById('settings-find')?.focus();
      return;
    }
    const tab = this.tabs.find(t => t.id === this.activeTabId);
    if (!tab?.webview || tab.loadError) { this.setStatus?.('Open a page to search in it.', 2500); return; }
    const wasOpen = Boolean(tab.find);
    tab.find = tab.find || { text: this.lastFindText || '', matches: null, active: 0, requestId: null };
    this.renderFindBar();
    this.findInput.focus();
    this.findInput.select();

    const typed = this.findInput.value;
    const selected = await tab.webview.executeJavaScript('String(getSelection())').catch(() => '');
    const text = String(selected || '').trim();
    // The user may have typed, closed the bar or changed tabs meanwhile.
    if (!currentFind(tab) || this.activeTabId !== tab.id || this.findInput.value !== typed) return;
    if (text && text.length <= 200 && !/[\r\n]/.test(text)) {
      this.findInput.value = text;
      this.findInput.select();
      if (text !== tab.find.text || !wasOpen) this.searchInPage(text);
    } else if (!wasOpen && typed) this.searchInPage(typed);
  },

  searchInPage(text) {
    const tab = this.tabs.find(t => t.id === this.activeTabId);
    const find = currentFind(tab);
    if (!find) return;
    find.text = text;
    find.matches = null;
    find.active = 0;
    // A private tab's search must not appear in other tabs.
    if (!tab.privateMode) this.lastFindText = text;
    try {
      // findNext: true starts a new search; false moves between its matches.
      if (text) find.requestId = tab.webview.findInPage(text, { findNext: true });
      else { find.requestId = null; tab.webview.stopFindInPage('clearSelection'); }
    } catch (error) { console.warn('[Find] Search failed:', error.message); }
    this.renderFindCount(find);
  },

  stepFind(forward) {
    const tab = this.tabs.find(t => t.id === this.activeTabId);
    const find = currentFind(tab);
    if (!find?.text) return;
    if (find.requestId === null) { this.searchInPage(find.text); return; }
    try { find.requestId = tab.webview.findInPage(find.text, { findNext: false, forward }); }
    catch (error) { console.warn('[Find] Step failed:', error.message); }
  },

  onFoundInPage(tabId, result) {
    const tab = this.tabs.find(t => t.id === tabId);
    // Results for text the user has since replaced would show a wrong count.
    // A page's first request id is 0.
    if (!tab?.find || !result || result.requestId !== tab.find.requestId) return;
    if (Number.isInteger(result.matches)) tab.find.matches = result.matches;
    if (Number.isInteger(result.activeMatchOrdinal)) tab.find.active = result.activeMatchOrdinal;
    if (tabId === this.activeTabId) this.renderFindCount(tab.find);
  },

  // Returns true when the bar was on screen.
  closeFind(tab = this.tabs.find(t => t.id === this.activeTabId)) {
    if (!tab?.find) return false;
    const visible = tab.id === this.activeTabId && !this.findBar.classList.contains('hidden');
    const hadFocus = visible && this.findBar.contains(document.activeElement);
    tab.find = null;
    try { tab.webview?.stopFindInPage('keepSelection'); } catch {}
    this.renderFindBar();
    if (hadFocus) tab.webview?.focus();
    return visible;
  },

  // Shows the active tab's search, or hides the bar when it has none.
  renderFindBar() {
    if (!this.findBar) return;
    const find = currentFind(this.tabs.find(t => t.id === this.activeTabId));
    this.findBar.classList.toggle('hidden', !find);
    if (!find) return;
    if (this.findInput.value !== find.text) this.findInput.value = find.text;
    this.renderFindCount(find);
    this.placeFindBar();
  },

  renderFindCount(find) {
    const known = Boolean(find.text) && find.matches !== null;
    this.findCount.textContent = !known ? '' : find.matches ? `${find.active} / ${find.matches}` : 'No matches';
    this.findBar.classList.toggle('no-matches', known && !find.matches);
    for (const button of this.findBar.querySelectorAll('[data-find="previous"], [data-find="next"]')) button.disabled = !find.text;
  },

  // In Split View the bar belongs to the focused pane.
  placeFindBar() {
    const webview = this.tabs.find(t => t.id === this.activeTabId)?.webview;
    if (!webview || this.findBar.classList.contains('hidden')) return;
    this.findBar.style.top = `${webview.offsetTop + 10}px`;
    this.findBar.style.right = `${Math.max(0, this.browserContent.clientWidth - webview.offsetLeft - webview.offsetWidth) + 14}px`;
  }
};
