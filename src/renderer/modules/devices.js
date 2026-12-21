import { escapeHtml } from './utils.js';
import { cleanUrl } from './page-tools-model.js';

// Settings > Devices, "Send to <device>" actions and the prompt for pages
// that other Shiira browsers send here. Pages never open without a click.
const status = message => {
  const el = document.getElementById('devices-status');
  if (el) el.textContent = message || '';
};
const STATUS_LABELS = { paired: 'Paired', pending: 'Waiting for the other device to answer' };

export const DevicesMixin = {
  initDevices() {
    this.devicesSnapshot = null;
    this.incomingLinks = [];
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
      <p>Send pages between Shiira on this computer and Shiira on your phone or other computers. Pages travel end-to-end encrypted through a PeerPayload mailbox, which cannot read them. Nothing connects until you turn this on, and private tabs are never sent.</p>
      <div id="devices-off" class="settings-group hidden">
        <h5>Turn on Devices</h5>
        <label for="devices-name">Name for this computer</label>
        <div class="settings-inline"><input id="devices-name" type="text" maxlength="64" autocomplete="off"><button id="devices-enable" type="button" class="settings-action">Turn on</button></div>
        <p>Your other devices see this name.</p>
      </div>
      <div id="devices-on" class="hidden">
        <div class="settings-group">
          <h5>This computer</h5>
          <p id="devices-self"></p>
          <button id="devices-disable" type="button" class="settings-action">Turn off Devices</button>
        </div>
        <div class="settings-group">
          <h5>Add a device</h5>
          <p>On your phone, open Shiira, go to Settings &gt; Devices and scan this code, or send the link to it. Each link works once, for 24 hours.</p>
          <div class="settings-inline"><button id="devices-invite" type="button" class="settings-action">Show pairing code</button></div>
          <div id="devices-invite-box" class="devices-invite hidden">
            <div id="devices-qr" class="devices-qr" aria-label="Pairing QR code" role="img"></div>
            <div class="devices-invite-link"><input id="devices-invite-link" type="text" readonly aria-label="Pairing link"><button id="devices-copy-invite" type="button" class="settings-action">Copy link</button></div>
            <p id="devices-invite-expiry"></p>
          </div>
          <label for="devices-add-link">Or paste a pairing link from another device</label>
          <div class="settings-inline"><input id="devices-add-link" type="text" placeholder="peerpayload://pair#…" autocomplete="off"><button id="devices-add" type="button" class="settings-action">Pair</button></div>
        </div>
        <div class="settings-group">
          <h5>Your devices</h5>
          <p>Compare the safety code with the one your other device shows. If they match, nobody is in between.</p>
          <div id="devices-list"></div>
        </div>
      </div>
      <p id="devices-status" role="status" aria-live="polite"></p>`;
    document.querySelector('.settings-pages')?.appendChild(page);

    document.getElementById('devices-enable').onclick = () => this.enableDevices();
    document.getElementById('devices-disable').onclick = () => this.disableDevices();
    document.getElementById('devices-invite').onclick = () => this.showDeviceInvite();
    document.getElementById('devices-copy-invite').onclick = () => {
      const link = document.getElementById('devices-invite-link').value;
      if (link) window.shiiraAPI.clipboard.writeText(link).then(() => status('Pairing link copied.'), () => status('Could not copy the link.'));
    };
    document.getElementById('devices-add').onclick = () => this.addDeviceFromLink();
    document.getElementById('devices-add-link').onkeydown = event => { if (event.key === 'Enter') this.addDeviceFromLink(); };

    window.shiiraAPI.devices.onChanged(snapshot => this.applyDevicesSnapshot(snapshot));
    window.shiiraAPI.devices.onLinks((links, front) => this.receiveDeviceLinks(links, front));
    window.addEventListener('focus', () => {
      if (!this.devicesSnapshot?.enabled) return;
      void window.shiiraAPI.devices.reconnect();
      void this.refreshDeviceLinks();
    });
    void this.loadDevices();
  },

  async loadDevices() {
    const snapshot = await window.shiiraAPI.devices.get();
    if (snapshot?.error) { status(snapshot.error); return; }
    this.applyDevicesSnapshot(snapshot);
    if (snapshot.enabled) void this.refreshDeviceLinks();
  },

  async refreshDeviceLinks() {
    if (!document.hasFocus()) return;
    const links = await window.shiiraAPI.devices.pendingLinks();
    if (Array.isArray(links)) this.receiveDeviceLinks(links, true);
  },

  applyDevicesSnapshot(snapshot) {
    if (!snapshot || snapshot.error) return;
    this.devicesSnapshot = snapshot;
    document.getElementById('devices-off')?.classList.toggle('hidden', snapshot.enabled);
    document.getElementById('devices-on')?.classList.toggle('hidden', !snapshot.enabled);
    const nameInput = document.getElementById('devices-name');
    if (nameInput && !nameInput.value) nameInput.value = snapshot.name || snapshot.suggestedName || '';
    if (!snapshot.enabled) {
      document.getElementById('devices-invite-box')?.classList.add('hidden');
      return;
    }
    document.getElementById('devices-self').textContent =
      `${snapshot.name || 'This computer'} · ${snapshot.connected ? 'Connected' : 'Connecting to the mailbox…'}`;
    this.renderDeviceList();
  },

  renderDeviceList() {
    const host = document.getElementById('devices-list');
    const devices = this.devicesSnapshot?.devices || [];
    if (!host) return;
    host.innerHTML = devices.map(device => `<div class="devices-row" data-device-fp="${escapeHtml(device.fp)}">
        <div><strong>${escapeHtml(device.name)}</strong><small>${escapeHtml(STATUS_LABELS[device.status] || device.status)}</small><small>Safety code <code>${escapeHtml(device.safetyCode || '')}</code></small></div>
        <div class="devices-row-buttons">${device.status === 'paired' ? '<button type="button" class="settings-action" data-device-action="send">Send current tab</button>' : ''}<button type="button" class="settings-action" data-device-action="remove">Remove</button></div>
      </div>`).join('') || '<p>No devices yet.</p>';
    host.querySelectorAll('[data-device-action]').forEach(button => {
      button.onclick = () => {
        const fp = button.closest('[data-device-fp]').dataset.deviceFp;
        if (button.dataset.deviceAction === 'send') void this.sendTabToDevice(fp);
        else void this.removeDevice(fp);
      };
    });
  },

  async enableDevices() {
    status('Turning on…');
    const result = await window.shiiraAPI.devices.enable(document.getElementById('devices-name').value);
    if (result?.error) { status(result.error); return; }
    this.applyDevicesSnapshot(result);
    status('Devices is on. Add your phone below.');
  },

  async disableDevices() {
    const ok = await this.showConfirmation('Turn off Devices?', 'Shiira stops checking for pages from your other devices. Your paired devices are kept for when you turn it back on.', { confirmText: 'Turn off' });
    if (!ok) return;
    const result = await window.shiiraAPI.devices.disable();
    if (result?.error) { status(result.error); return; }
    this.applyDevicesSnapshot(result);
    status('Devices is off.');
  },

  async showDeviceInvite() {
    const invite = await window.shiiraAPI.devices.createInvite();
    if (invite?.error) { status(invite.error); return; }
    // The SVG comes from the main process's QR encoder, built from our own link.
    document.getElementById('devices-qr').innerHTML = invite.qrSvg;
    document.getElementById('devices-invite-link').value = invite.link;
    document.getElementById('devices-invite-expiry').textContent = `Works once, until ${new Date(invite.expiresAt).toLocaleString()}.`;
    document.getElementById('devices-invite-box').classList.remove('hidden');
    status('');
  },

  async addDeviceFromLink() {
    const input = document.getElementById('devices-add-link');
    const link = input.value.trim();
    if (!link) return;
    status('Pairing…');
    const result = await window.shiiraAPI.devices.add(link);
    if (result?.error) { status(result.error); return; }
    input.value = '';
    this.applyDevicesSnapshot(result);
    status('Pairing request sent. The device shows as paired once it answers.');
  },

  async removeDevice(fp) {
    const device = this.devicesSnapshot?.devices?.find(d => d.fp === fp);
    const ok = await this.showConfirmation(`Remove ${device?.name || 'this device'}?`, 'It will no longer be able to send pages here. To use it again, pair it again.', { confirmText: 'Remove', danger: true });
    if (!ok) return;
    const result = await window.shiiraAPI.devices.remove(fp);
    if (result?.error) { status(result.error); return; }
    this.applyDevicesSnapshot(result);
  },

  // Paired devices a tab can be sent to: none for private tabs or non-web pages.
  deviceTargetsFor(tab) {
    if (!tab || tab.privateMode || !this.devicesSnapshot?.enabled) return [];
    if (!/^https?:/i.test(this.currentTabUrl(tab) || '')) return [];
    return this.devicesSnapshot.devices.filter(device => device.status === 'paired');
  },

  async sendTabToDevice(fp, tabId = this.activeTabId) {
    const tab = this.tabs.find(t => t.id === tabId);
    const device = this.devicesSnapshot?.devices?.find(d => d.fp === fp);
    if (!tab || tab.privateMode) { this.setStatus?.('Private tabs are never sent', 2500); status('Private tabs are never sent.'); return; }
    const url = cleanUrl(this.currentTabUrl(tab));
    if (!/^https?:/i.test(url || '')) { this.setStatus?.('Only web pages can be sent', 2500); status('Open a web page first.'); return; }
    const result = await window.shiiraAPI.devices.send(fp, url, tab.customTitle || tab.title || '');
    const message = result?.error ? `Could not send: ${result.error}` : `Sent to ${device?.name || 'your device'}`;
    this.setStatus?.(message, 2500);
    status(result?.error ? message : `${message}.`);
  },

  receiveDeviceLinks(links, front) {
    this.incomingLinks = Array.isArray(links) ? links : [];
    if (front) this.showNextDeviceLink();
  },

  async showNextDeviceLink() {
    const link = this.incomingLinks[0];
    if (!link || this.showingDeviceLink === link.linkId) return;
    // Wait for any other confirmation (it shares the modal) to close first.
    if (this.confirmationModal && !this.confirmationModal.classList.contains('hidden')) {
      clearTimeout(this.deviceLinkRetry);
      this.deviceLinkRetry = setTimeout(() => this.showNextDeviceLink(), 1500);
      return;
    }
    this.showingDeviceLink = link.linkId;
    const title = link.title ? `${link.title}\n` : '';
    const open = await this.showConfirmation(`${link.from?.name || 'Your device'} sent you a page`, `${title}${link.url}`, { confirmText: 'Open', cancelText: 'Dismiss' });
    this.showingDeviceLink = null;
    await window.shiiraAPI.devices.resolveLink(link.linkId);
    if (open) this.createTab(link.url);
  }
};
