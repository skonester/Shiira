import { cleanUrl } from './page-tools-model.js';
import { DEFAULT_PAIRDROP, isPairDropUrl, pairDropPairUrl, pairDropSendUrl, pairDropServer } from './pairdrop.js';

// Settings > Devices and "Send to Device…". PairDrop does the sending in a normal tab: it finds
// devices on the same network, remembers paired ones, and shows what arrives.
const SERVER_KEY = 'shiira-pairdrop-server';
const status = message => {
  const el = document.getElementById('devices-status');
  if (el) el.textContent = message || '';
};

export const DevicesMixin = {
  initDevices() {
    const nav = document.createElement('button');
    nav.type = 'button';
    nav.dataset.settingsSection = 'devices';
    nav.textContent = 'Devices';
    nav.onclick = () => this.selectSettingsSection('devices');
    const navHost = document.querySelector('.settings-nav');
    navHost?.insertBefore(nav, navHost.querySelector('[data-settings-section="updates"]'));
    const page = document.createElement('section');
    page.className = 'settings-page hidden';
    page.dataset.settingsPage = 'devices';
    page.innerHTML = `<h4>Devices</h4>
      <p>Send pages, text and files to your phone or another computer with PairDrop. Nothing connects until you open it, and private tabs are never sent.</p>
      <div class="settings-group">
        <h5>Send and receive</h5>
        <p>Open PairDrop on both devices. Devices on the same Wi-Fi find each other. PairDrop has to stay open to receive.</p>
        <div class="settings-inline"><button id="devices-open" type="button" class="settings-action">Open PairDrop</button></div>
        <p>To send the page you’re on, right-click its tab and choose Send to Device.</p>
      </div>
      <div class="settings-group">
        <h5>Pair a device</h5>
        <p>Paired devices find each other on any network. PairDrop shows a six-digit code: on the other device, choose Pair in PairDrop and type it in.</p>
        <div class="settings-inline"><button id="devices-pair" type="button" class="settings-action">Pair a device</button></div>
      </div>
      <div class="settings-group">
        <label for="devices-server">PairDrop server</label>
        <div class="settings-inline"><input id="devices-server" type="text" autocomplete="off" spellcheck="false" placeholder="${DEFAULT_PAIRDROP}"><button id="devices-save-server" type="button" class="settings-action">Save</button></div>
        <p>The server only helps devices find each other, and relays encrypted data when they can’t connect directly. Use the same one on every device. Leave empty for ${new URL(DEFAULT_PAIRDROP).host}.</p>
      </div>
      <p id="devices-status" role="status" aria-live="polite"></p>`;
    document.querySelector('.settings-pages')?.appendChild(page);

    document.getElementById('devices-open').onclick = () => this.openPairDrop();
    document.getElementById('devices-pair').onclick = () => this.openPairDrop(pairDropPairUrl(this.getPairDropServer()));
    const input = document.getElementById('devices-server');
    input.value = localStorage.getItem(SERVER_KEY) || '';
    const save = () => {
      const server = input.value.trim() ? pairDropServer(input.value) : DEFAULT_PAIRDROP;
      if (!server) { status('Enter a valid http or https address.'); return; }
      if (server === DEFAULT_PAIRDROP) localStorage.removeItem(SERVER_KEY);
      else localStorage.setItem(SERVER_KEY, server);
      input.value = server === DEFAULT_PAIRDROP ? '' : server;
      status(`Saved. Devices now uses ${new URL(server).host}.`);
    };
    document.getElementById('devices-save-server').onclick = save;
    input.onkeydown = event => { if (event.key === 'Enter') save(); };
  },

  getPairDropServer() {
    return pairDropServer(localStorage.getItem(SERVER_KEY)) || DEFAULT_PAIRDROP;
  },

  isPairDropTab(tab) {
    return Boolean(tab) && !tab.privateMode && !tab.isHome && isPairDropUrl(this.currentTabUrl(tab), this.getPairDropServer());
  },

  // One PairDrop tab is enough, and it keeps what it already received.
  openPairDrop(url) {
    this.hideSettings?.();
    const open = this.tabs.find(tab => this.isPairDropTab(tab));
    if (!open) return this.createTab(url || this.getPairDropServer());
    this.switchTab(open.id);
    if (url) this.navigate(url);
    return open.id;
  },

  canSendToDevice(tab) {
    return Boolean(tab) && !tab.privateMode && !this.isPairDropTab(tab) && /^https?:/i.test(this.currentTabUrl(tab) || '');
  },

  sendTabToDevice(tabId = this.activeTabId) {
    const tab = this.tabs.find(t => t.id === tabId);
    if (tab?.privateMode) { this.setStatus?.('Private tabs are never sent', 2500); return null; }
    if (!this.canSendToDevice(tab)) { this.setStatus?.('Only web pages can be sent', 2500); return null; }
    return this.openPairDrop(pairDropSendUrl(this.getPairDropServer(), cleanUrl(this.currentTabUrl(tab))));
  }
};
