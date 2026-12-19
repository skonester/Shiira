// What a page cannot show for itself: a load failure, the address behind a
// link, and the scroll position of a tab that was put to sleep.

import { getDomain } from './utils.js';

const CERTIFICATE_REASONS = {
  '-200': 'The site’s certificate was issued for a different address.',
  '-201': 'The site’s certificate has expired, or this computer’s clock is wrong.',
  '-202': 'The site’s certificate was not issued by an authority this computer trusts.',
  '-206': 'The site’s certificate has been revoked by its issuer.'
};

// Plain-language reason for a Chromium network error.
export function describeLoadError({ code, url, shield = false }) {
  let host = '', local = false;
  try {
    const parsed = new URL(url);
    host = parsed.host;
    local = ['localhost', '127.0.0.1', '[::1]'].includes(parsed.hostname);
  } catch {}
  const site = host || 'This page';
  if (code <= -200 && code > -300) return { title: 'This connection isn’t secure',
    detail: `${CERTIFICATE_REASONS[code] || 'The site’s certificate could not be verified.'} Shiira did not open ${host || 'this page'}, because someone could read or change what you send it.` };
  switch (code) {
    case -105: case -137: return { title: `Couldn’t find ${host || 'this site'}`,
      detail: `Check the address for typing mistakes. If it is correct, the site may no longer exist.${shield ? ' If other sites fail too, try turning off Shield in Settings.' : ''}` };
    case -106: return { title: 'You’re offline', detail: 'Check your Wi-Fi or network cable, then reload.' };
    case -21: return { title: 'Your network changed', detail: 'The connection switched while this page was loading. Reload to try again.' };
    case -102: return local
      ? { title: `Nothing is running at ${site}`, detail: 'Start the local server, then reload. If it is already running, check the port number.' }
      : { title: `${site} refused to connect`, detail: 'The site may be down, or a firewall may be blocking it. Try again in a moment.' };
    case -7: case -118: return { title: `${site} took too long to respond`, detail: 'The site may be busy or down. Try again in a moment.' };
    case -100: case -101: case -103: case -104: case -108: case -109: case -324:
      return { title: `${site} closed the connection`, detail: 'The site may be down, or something on your network interrupted it. Try again in a moment.' };
    case -107: case -113: case -117: return { title: 'A secure connection failed', detail: 'Shiira and the site could not agree on how to connect securely. The site may need to update its security settings.' };
    case -111: case -115: case -130: case -336: return { title: 'The proxy server isn’t responding', detail: 'This computer is set to use a proxy. Check the proxy or VPN settings, then reload.' };
    case -310: return { title: `${site} redirected too many times`, detail: 'Clearing the site’s cookies can fix this.' };
    case -6: return { title: 'File not found', detail: 'The file may have been moved, renamed or deleted.' };
    case -10: return { title: 'Access denied', detail: 'This file or page cannot be opened from here.' };
    case -20: case -22: case -27: return { title: `${site} was blocked`, detail: 'The request was stopped by a filter, an extension or the site itself.' };
    case -300: case -301: case -302: return { title: 'This address can’t be opened', detail: 'Check the address for typing mistakes.' };
    case -379: return { title: `${site} sent an error`, detail: 'The site answered with an error and no page to show. Try again in a moment.' };
    default: return { title: 'This page didn’t load', detail: 'Something went wrong while opening it. Try again in a moment.' };
  }
}

// The host is shown separately so it stands out: it is the part that says
// where a link really goes. Any user name in the address is left out.
export function linkPreviewParts(value) {
  let url;
  try { url = new URL(value); } catch { return null; }
  if (/^https?:$/.test(url.protocol)) {
    return { scheme: url.protocol === 'http:' ? 'http://' : '', host: url.host, rest: `${url.pathname}${url.search}${url.hash}`.replace(/^\/$/, '') };
  }
  return /^(mailto|tel|file|ftp):$/.test(url.protocol) ? { scheme: '', host: '', rest: url.href } : null;
}

// Runs inside the page after a sleeping tab wakes. Long pages fill in late, so
// keep trying for a few seconds and stop as soon as the user takes over.
export function scrollRestoreScript({ x, y }) {
  const left = Number(x) || 0, top = Number(y) || 0;
  return `(() => {
    let stopped = false;
    const until = Date.now() + 6000;
    const stop = () => { stopped = true; };
    for (const type of ['wheel', 'touchstart', 'pointerdown', 'keydown']) addEventListener(type, stop, { capture: true, passive: true, once: true });
    const step = () => {
      if (stopped) return;
      scrollTo({ left: ${left}, top: ${top}, behavior: 'instant' });
      if (scrollY < ${top} - 2 && Date.now() < until) setTimeout(step, 100);
    };
    step();
  })()`;
}

const PANE_PROPERTIES = { left: '0px', top: '0px', width: '100%', height: '100%' };

export const PageStatusMixin = {
  initPageStatus() {
    this.linkPreview = document.createElement('div');
    this.linkPreview.id = 'link-preview';
    this.linkPreview.className = 'link-preview hidden';
    this.linkPreview.setAttribute('aria-hidden', 'true');
    this.browserContent.appendChild(this.linkPreview);
  },

  // ---------- Load errors ----------

  setLoadError(tab, { errorCode, errorDescription, validatedURL }) {
    this.closeFind?.(tab);
    tab.loadError = { code: errorCode, name: errorDescription || '', url: validatedURL || tab.url };
    tab.url = tab.loadError.url;
    if (tab.title === 'New Tab') this.updateTabTitle(tab.id, getDomain(tab.url) || tab.url);
    if (tab.id === this.activeTabId) {
      // A failed page never reports did-navigate, so the bar would keep the old address.
      this.urlInput.value = tab.url;
      this.updateSecurityIndicator('');
      this.updateNavigationButtons();
    }
    this.renderPageStatus();
  },

  // Forgets everything tied to the page a tab was showing.
  clearPageStatus(tab) {
    if (!tab) return;
    tab.loadError = null;
    tab.find = null;
    this.renderPageStatus();
  },

  renderPageStatus() {
    this.showLinkPreview('');
    for (const tab of this.tabs) {
      const visible = tab.loadError && tab.webview?.classList.contains('active');
      if (tab.errorElement && (!visible || tab.errorElement.loadError !== tab.loadError)) {
        tab.errorElement.remove();
        tab.errorElement = null;
      }
      if (!visible) continue;
      if (!tab.errorElement) {
        tab.errorElement = this.buildLoadError(tab);
        this.browserContent.appendChild(tab.errorElement);
      }
      // Split panes are sized with inline styles; a single page fills the area.
      for (const [property, fallback] of Object.entries(PANE_PROPERTIES)) tab.errorElement.style[property] = tab.webview.style[property] || fallback;
    }
    this.renderFindBar?.();
  },

  buildLoadError(tab) {
    const { title, detail } = describeLoadError({ ...tab.loadError, shield: Boolean(this.shieldEnabled) });
    const element = document.createElement('div');
    element.className = 'load-error';
    element.loadError = tab.loadError;
    element.setAttribute('role', 'alert');
    element.innerHTML = `<div class="load-error-content"><h2></h2><p class="load-error-detail"></p><p class="load-error-url"></p>
      <div class="load-error-actions"><button type="button" class="settings-action load-error-reload">Reload</button><button type="button" class="settings-action load-error-back">Go back</button></div>
      <p class="load-error-code"></p></div>`;
    element.querySelector('h2').textContent = title;
    element.querySelector('.load-error-detail').textContent = detail;
    element.querySelector('.load-error-url').textContent = tab.loadError.url;
    element.querySelector('.load-error-code').textContent = tab.loadError.name || `Error ${tab.loadError.code}`;
    let canGoBack = false;
    try { canGoBack = tab.webview.canGoBack(); } catch {}
    element.querySelector('.load-error-back').classList.toggle('hidden', !canGoBack);
    element.querySelector('.load-error-back').addEventListener('click', () => tab.webview?.goBack());
    element.querySelector('.load-error-reload').addEventListener('click', () => tab.webview?.reload());
    element.addEventListener('pointerdown', () => { if (tab.id !== this.activeTabId) this.switchTab(tab.id); });
    return element;
  },

  // ---------- Link preview ----------

  showLinkPreview(url, webview = null) {
    const preview = this.linkPreview;
    if (!preview) return;
    const parts = url && webview?.classList.contains('active') ? linkPreviewParts(url) : null;
    preview.classList.toggle('hidden', !parts);
    if (!parts) return;
    const host = document.createElement('strong');
    host.textContent = parts.host;
    preview.replaceChildren(parts.scheme, host, parts.rest.slice(0, 400));
    preview.style.left = `${webview.offsetLeft}px`;
    preview.style.bottom = `${Math.max(0, this.browserContent.clientHeight - webview.offsetTop - webview.offsetHeight)}px`;
    preview.style.maxWidth = `${Math.round(webview.offsetWidth * 0.7)}px`;
  },

  // ---------- Scroll position of sleeping tabs ----------

  async readTabScroll(tab) {
    try {
      const url = tab.webview.getURL();
      const scroll = await Promise.race([
        tab.webview.executeJavaScript('({ x: scrollX, y: scrollY })'),
        // A frozen page must not hold up the other tabs.
        new Promise(resolve => setTimeout(resolve, 500, null))
      ]);
      if (!Number.isFinite(scroll?.x) || !Number.isFinite(scroll?.y) || (scroll.x < 1 && scroll.y < 1)) return null;
      return { url, x: Math.round(scroll.x), y: Math.round(scroll.y) };
    } catch { return null; }
  },

  restoreTabScroll(tab, webview, url) {
    const scroll = tab?.sleepScroll;
    if (!scroll) return;
    tab.sleepScroll = null;
    // A redirect, such as a sign-in page, is not the page that was left.
    if (scroll.url !== url) return;
    webview.executeJavaScript(scrollRestoreScript(scroll)).catch(() => {});
  },

  // ---------- Print and save ----------

  async printPage(webview = this.tabs.find(t => t.id === this.activeTabId)?.webview) {
    const tab = this.tabs.find(t => t.webview === webview);
    if (!webview || tab?.loadError) { this.setStatus?.('Open a page to print it.', 2500); return; }
    try { await webview.print(); }
    catch (error) { if (!/cancel/i.test(error.message)) this.setStatus?.('This page could not be printed.', 3000); }
  },

  async savePage(webview = this.tabs.find(t => t.id === this.activeTabId)?.webview) {
    const tab = this.tabs.find(t => t.webview === webview);
    if (!webview || tab?.loadError) { this.setStatus?.('Open a page to save it.', 2500); return; }
    const result = await window.shiiraAPI.pageTools.save(webview.getWebContentsId());
    if (result.original) await this.downloadFromPage(webview, webview.getURL(), { title: 'Save File As', prompt: true });
    else if (result.error) this.setStatus?.(`This page could not be saved. ${result.error}`, 4000);
    else if (result.success) this.setStatus?.('Page saved', 2000);
  },

  // Downloads with the page's own profile, so its sign-in applies.
  downloadFromPage(webview, url, options = {}) {
    return window.shiiraAPI.downloadFile(url, { ...options, partition: webview?.getAttribute('partition') || undefined });
  }
};
