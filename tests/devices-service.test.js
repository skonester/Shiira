const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { EventEmitter } = require('node:events');
const { DevicesService, installDevices, cleanDeviceName } = require('../src/main/connect/devices-service');

function fakeNode() {
  const events = new EventEmitter();
  const node = {
    started: 0, stopped: 0, identity: null, list: [], sent: [],
    on: (name, fn) => events.on(name, fn),
    emit: (name, data) => events.emit(name, data),
    start() { if (this.identity) this.started++; },
    stop() { this.stopped++; },
    reconnectNow() {},
    status() { return { hasIdentity: Boolean(this.identity), name: this.identity, connected: this.started > this.stopped }; },
    setup(name) { this.identity = name; this.start(); },
    contacts() { return this.list; },
    createInvite() { return { link: 'peerpayload://pair#abc', expiresAt: 1 }; },
    async addContact(link) { this.list.push({ fp: 'f1', name: 'Phone', status: 'pending', safetyCode: '1234', link }); },
    removeContact(fp) { this.list = this.list.filter(c => c.fp !== fp); },
    async sendLink(fp, link) { this.sent.push({ fp, ...link }); }
  };
  return node;
}

function setup() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-devices-'));
  const nodes = [];
  const changes = [];
  const linkUpdates = [];
  const service = new DevicesService({
    dir,
    createNode: () => { const n = fakeNode(); nodes.push(n); return n; },
    onChange: s => changes.push(s),
    onLinks: l => linkUpdates.push(l)
  });
  return { dir, nodes, changes, linkUpdates, service };
}

test('devices stay off and create nothing until turned on', () => {
  const { dir, nodes, service } = setup();
  service.startIfEnabled();
  assert.equal(nodes.length, 0);
  const snapshot = service.snapshot();
  assert.equal(snapshot.enabled, false);
  assert.deepEqual(snapshot.devices, []);
  assert.ok(snapshot.suggestedName.length > 0);
  assert.deepEqual(fs.readdirSync(dir), []);
  assert.throws(() => service.createInvite(), /Turn on Devices/);
});

test('turning on creates the identity once and is remembered across restarts', async () => {
  const { dir, nodes, service } = setup();
  const snapshot = service.enable('  My\u0007 Laptop  ');
  assert.equal(snapshot.enabled, true);
  assert.equal(nodes[0].identity, 'My Laptop');
  await service.addDevice('peerpayload://pair#xyz');
  assert.equal(service.snapshot().devices[0].status, 'pending');
  await assert.rejects(service.addDevice('https://example.com'), /not a pairing link/);

  const again = new DevicesService({ dir, createNode: () => { const n = fakeNode(); n.identity = 'My Laptop'; nodes.push(n); return n; } });
  again.startIfEnabled();
  assert.equal(nodes[1].started, 1);

  service.disable();
  assert.equal(nodes[0].stopped, 1);
  const third = new DevicesService({ dir, createNode: () => { throw new Error('should not start'); } });
  third.startIfEnabled();
  assert.equal(third.snapshot().enabled, false);
});

test('incoming links queue until resolved, and are dropped while off', () => {
  const { nodes, linkUpdates, service } = setup();
  service.enable('Laptop');
  const link = id => ({ linkId: id, url: 'https://example.com/' + id, title: null, from: { fp: 'f1', name: 'Phone' } });
  nodes[0].emit('link', link('a'));
  nodes[0].emit('link', link('b'));
  assert.deepEqual(service.pendingLinks().map(l => l.linkId), ['a', 'b']);
  service.resolveLink('a');
  assert.deepEqual(linkUpdates.at(-1).map(l => l.linkId), ['b']);
  for (let i = 0; i < 30; i++) nodes[0].emit('link', link('x' + i));
  assert.equal(service.pendingLinks().length, 20);
  service.disable();
  assert.deepEqual(service.pendingLinks(), []);
  nodes[0].emit('link', link('late'));
  assert.deepEqual(service.pendingLinks(), []);
});

test('IPC answers only trusted browser chrome and reports errors as values', async () => {
  const { service, nodes } = setup();
  const handlers = new Map();
  installDevices({ ipcMain: { handle: (name, fn) => handlers.set(name, fn) }, isTrusted: event => event.trusted, service, qrSvg: async text => `<svg>${text.length}</svg>` });
  const call = (name, trusted, ...args) => handlers.get(name)({ trusted }, ...args);

  assert.deepEqual(await call('devices-enable', false, 'X'), { error: 'Unavailable.' });
  assert.equal(nodes.length, 0);
  assert.match((await call('devices-create-invite', true)).error, /Turn on Devices/);
  assert.equal((await call('devices-enable', true, 'Laptop')).enabled, true);
  const invite = await call('devices-create-invite', true);
  assert.equal(invite.link, 'peerpayload://pair#abc');
  assert.equal(invite.qrSvg, '<svg>22</svg>');
  assert.deepEqual(await call('devices-send', true, 'f1', 'https://example.com', 'Hi'), { sent: true });
  assert.deepEqual(nodes[0].sent, [{ fp: 'f1', url: 'https://example.com', title: 'Hi' }]);
});

test('device names are trimmed, cleaned and limited', () => {
  assert.equal(cleanDeviceName(' a\nb '), 'ab');
  assert.equal(cleanDeviceName(''), null);
  assert.equal(cleanDeviceName('x'.repeat(100)).length, 64);
});
