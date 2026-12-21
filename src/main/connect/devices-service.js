// Devices: pairs this browser with the user's other Shiira browsers (desktop or
// Android) through PeerPayload and passes pages between them.
//
// Off until the user turns it on: no identity, no files and no mailbox
// connection before that. Keys stay in the main process; the browser chrome
// gets names, safety codes and links only.
const fs = require('fs');
const os = require('os');
const path = require('path');
const { createLinkShareNode } = require('./link-share-node');

const MAX_PENDING_LINKS = 20;
const NAME_LIMIT = 64;

function cleanDeviceName(value) {
  const name = String(value ?? '').replace(/[\u0000-\u001f\u007f]/g, '').trim().slice(0, NAME_LIMIT);
  return name || null;
}

function defaultDeviceName() {
  return cleanDeviceName(`Shiira on ${os.hostname()}`) || 'Shiira desktop';
}

class DevicesService {
  constructor({ dir, createNode = createLinkShareNode, mailboxUrl, onChange = () => {}, onLinks = () => {}, log = () => {} }) {
    this.dir = dir;
    this.createNode = createNode;
    this.mailboxUrl = mailboxUrl;
    this.onChange = onChange;
    this.onLinks = onLinks;
    this.log = log;
    this.node = null;
    this.pending = [];
    this.statePath = path.join(dir, 'shiira-devices.json');
  }

  readState() {
    try { return JSON.parse(fs.readFileSync(this.statePath, 'utf8')) || {}; } catch { return {}; }
  }

  writeState(state) {
    fs.mkdirSync(this.dir, { recursive: true });
    fs.writeFileSync(this.statePath, JSON.stringify(state));
  }

  get enabled() { return this.readState().enabled === true; }

  ensureNode() {
    if (this.node) return this.node;
    const options = { dir: this.dir };
    if (this.mailboxUrl !== undefined) options.mailboxUrl = this.mailboxUrl;
    const node = this.node = this.createNode(options);
    const changed = () => this.onChange(this.snapshot());
    node.on('status', changed);
    node.on('contacts', changed);
    node.on('paired', changed);
    node.on('log', message => this.log(message));
    node.on('link', link => {
      if (!this.enabled) return;
      this.pending.push(link);
      if (this.pending.length > MAX_PENDING_LINKS) this.pending.shift();
      this.onLinks(this.pendingLinks());
    });
    return node;
  }

  // Called at startup: reconnects only if the user turned Devices on before.
  startIfEnabled() {
    if (this.enabled) this.ensureNode().start();
  }

  snapshot() {
    const enabled = this.enabled;
    const status = this.node ? this.node.status() : { hasIdentity: false, name: null, connected: false };
    let contacts = [];
    if (enabled && status.hasIdentity) {
      try { contacts = this.node.contacts(); } catch { contacts = []; }
    }
    return {
      enabled,
      hasIdentity: status.hasIdentity,
      name: status.name,
      suggestedName: defaultDeviceName(),
      connected: Boolean(enabled && status.connected),
      devices: contacts.map(c => ({ fp: c.fp, name: c.name, status: c.status, safetyCode: c.safetyCode }))
    };
  }

  enable(name) {
    const node = this.ensureNode();
    node.start();
    if (!node.status().hasIdentity) node.setup(cleanDeviceName(name) || defaultDeviceName());
    this.writeState({ ...this.readState(), enabled: true });
    return this.snapshot();
  }

  disable() {
    this.writeState({ ...this.readState(), enabled: false });
    this.node?.stop();
    this.pending = [];
    this.onLinks([]);
    return this.snapshot();
  }

  requireEnabled() {
    if (!this.enabled || !this.node?.status().hasIdentity) throw new Error('Turn on Devices first.');
    return this.node;
  }

  createInvite() { return this.requireEnabled().createInvite(); }

  async addDevice(link) {
    const value = String(link ?? '').trim();
    if (!value.startsWith('peerpayload://pair#')) throw new Error('That is not a pairing link.');
    await this.requireEnabled().addContact(value);
    return this.snapshot();
  }

  removeDevice(fp) {
    this.requireEnabled().removeContact(String(fp));
    return this.snapshot();
  }

  sendLink(fp, url, title) {
    return this.requireEnabled().sendLink(String(fp), { url, title });
  }

  pendingLinks() { return this.pending.map(link => ({ ...link, from: { ...link.from } })); }

  resolveLink(linkId) {
    const before = this.pending.length;
    this.pending = this.pending.filter(link => link.linkId !== linkId);
    if (this.pending.length !== before) this.onLinks(this.pendingLinks());
  }

  reconnectNow() { if (this.enabled) this.node?.reconnectNow(); }

  stop() { this.node?.stop(); }
}

// Wires the service to IPC for trusted browser chrome only.
function installDevices({ ipcMain, isTrusted, service, qrSvg }) {
  const guard = fn => async (event, ...args) => {
    if (!isTrusted(event)) return { error: 'Unavailable.' };
    try { return await fn(...args); } catch (error) { return { error: error.message || 'Something went wrong.' }; }
  };
  ipcMain.handle('devices-get', guard(() => service.snapshot()));
  ipcMain.handle('devices-enable', guard(name => service.enable(name)));
  ipcMain.handle('devices-disable', guard(() => service.disable()));
  ipcMain.handle('devices-create-invite', guard(async () => {
    const invite = service.createInvite();
    return { ...invite, qrSvg: await qrSvg(invite.link) };
  }));
  ipcMain.handle('devices-add', guard(link => service.addDevice(link)));
  ipcMain.handle('devices-remove', guard(fp => service.removeDevice(fp)));
  ipcMain.handle('devices-send', guard(async (fp, url, title) => { await service.sendLink(fp, url, title); return { sent: true }; }));
  ipcMain.handle('devices-pending-links', guard(() => service.pendingLinks()));
  ipcMain.handle('devices-resolve-link', guard(linkId => { service.resolveLink(String(linkId)); return { ok: true }; }));
  ipcMain.handle('devices-reconnect', guard(() => { service.reconnectNow(); return { ok: true }; }));
}

module.exports = { DevicesService, installDevices, cleanDeviceName };
