const test = require('node:test');
const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { DownloadsService, isProgram } = require('../src/main/downloads-service');
const BrowserSettings = require('../src/main/browser-settings');
const load = name => import(pathToFileURL(path.join(__dirname, '../src/renderer/modules', name + '.js')).href);

class Item extends EventEmitter {
  constructor(name, url = `https://files.example/${name}`) {
    super();
    Object.assign(this, { name, url, path: '', received: 0, total: 10, paused: false, resumable: true, dialog: null });
  }
  getFilename() { return this.name; }
  getURL() { return this.url; }
  getURLChain() { return [this.url]; }
  getTotalBytes() { return this.total; }
  getReceivedBytes() { return this.received; }
  getCurrentBytesPerSecond() { return 5; }
  getSavePath() { return this.path; }
  setSavePath(value) { this.path = value; }
  setSaveDialogOptions(value) { this.dialog = value; }
  isPaused() { return this.paused; }
  canResume() { return this.resumable; }
  pause() { this.paused = true; }
  resume() { this.paused = false; }
  cancel() { this.end('cancelled'); }
  end(state, content = 'data') {
    if (state === 'completed') { fs.writeFileSync(this.path, content); this.received = this.total; }
    this.emit('done', {}, state);
  }
}

function setup(t, { ask = false, isPrivate = false, chosen = null } = {}) {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-downloads-'));
  const folder = path.join(root, 'folder');
  fs.mkdirSync(folder);
  const started = [], shown = [];
  const create = () => {
    const service = new DownloadsService({
      dialog: { showSaveDialog: async (_win, options) => ({ canceled: !chosen, filePath: chosen && path.join(root, chosen), options }) },
      shell: { showItemInFolder: file => shown.push(file) },
      getFolder: () => folder, shouldAsk: () => ask, nextPath: BrowserSettings.nextAvailablePath,
      profileOf: () => ({ profileId: 'default', isPrivate }),
      sessionFor: id => (id === 'default' ? { id } : null),
      startDownload: (session, url) => started.push([session.id, url]), onChange: () => {}
    });
    service.initialize(path.join(root, 'downloads.json'), path.join(root, 'held'));
    return service;
  };
  const service = create();
  t.after(() => {
    for (const s of [service]) { clearTimeout(s.saveTimer); clearTimeout(s.notifyTimer); s.file = null; }
    fs.rmSync(root, { recursive: true, force: true });
  });
  return { root, folder, service, started, shown, create };
}

test('a download gets a free name at once and reports progress, pause and completion', t => {
  const { folder, service } = setup(t);
  fs.writeFileSync(path.join(folder, 'report.pdf'), 'existing');
  const first = new Item('report.pdf'), second = new Item('report.pdf');
  const id = service.track({}, first);
  service.track({}, second);
  // Electron opens its own dialog unless the path is set before track returns.
  assert.equal(first.path, path.join(folder, 'report (1).pdf'));
  assert.equal(second.path, path.join(folder, 'report (2).pdf'), 'two running downloads must not share a file');
  first.received = 4;
  first.emit('updated', {}, 'progressing');
  assert.deepEqual([service.list()[1].received, service.list()[1].speed, service.list()[1].state], [4, 5, 'running']);
  void service.act(id, 'pause');
  assert.equal(first.paused, true);
  assert.equal(service.list()[1].paused, true);
  void service.act(id, 'resume');
  first.end('completed');
  assert.equal(service.list()[1].state, 'completed');
  assert.equal(fs.readFileSync(path.join(folder, 'report.pdf'), 'utf8'), 'existing');
});

test('asking where to save uses one dialog, and cancelling it lists nothing', t => {
  const { root, service } = setup(t, { ask: true });
  const item = new Item('photo.png');
  service.track({}, item, { title: 'Save Image As' });
  assert.equal(item.dialog.title, 'Save Image As');
  assert.equal(path.basename(item.dialog.defaultPath), 'photo.png');
  assert.equal(service.list().length, 0, 'the choice has not been made yet');
  item.end('cancelled');
  assert.equal(service.entries.length, 0);

  const chosen = new Item('photo.png');
  service.track({}, chosen);
  chosen.setSavePath(path.join(root, 'holiday.png'));
  chosen.emit('updated', {}, 'progressing');
  assert.equal(service.list()[0].name, 'holiday.png');
});

test('programs wait outside the download folder until the user decides', async t => {
  const { root, folder, service } = setup(t);
  const item = new Item('setup.exe');
  const id = service.track({}, item);
  assert.ok(item.path.startsWith(path.join(root, 'held')));
  assert.notEqual(path.extname(item.path), '.exe', 'a held program must not be runnable');
  item.end('completed', 'program');
  assert.equal(service.list()[0].state, 'confirm');
  assert.deepEqual(fs.readdirSync(folder), []);
  service.clear();
  assert.equal(service.entries.length, 1, 'clearing must not lose a pending decision');
  assert.deepEqual(await service.act(id, 'show'), { error: 'The file was moved or deleted.' });
  assert.equal((await service.act(id, 'keep')).success, true);
  assert.equal(fs.readFileSync(path.join(folder, 'setup.exe'), 'utf8'), 'program');
  assert.deepEqual(fs.readdirSync(path.join(root, 'held')), []);

  const refused = new Item('other.msi');
  const refusedId = service.track({}, refused);
  refused.end('completed');
  await service.act(refusedId, 'discard');
  assert.deepEqual(fs.readdirSync(path.join(root, 'held')), []);
  assert.equal(service.entries.some(entry => entry.id === refusedId), false);
});

test('keeping a program asks for a place only when asking is on, and can be retried', async t => {
  const { service } = setup(t, { ask: true });
  const item = new Item('setup.exe');
  const id = service.track({}, item);
  assert.equal(item.dialog, null, 'no dialog before the program is confirmed');
  item.end('completed');
  assert.deepEqual(await service.act(id, 'keep'), { canceled: true });
  assert.equal(service.list()[0].state, 'confirm');
});

test('disguised and unusual program names are recognised', () => {
  for (const name of ['a.exe', 'A.EXE', 'invoice.pdf.exe', 'x.lnk', 'x.ps1', 'x.jar', 'x.hta', 'x.exe. ', 'x.msc']) assert.equal(isProgram(name), true, name);
  for (const name of ['a.pdf', 'exe', 'archive.zip', 'notes.txt', 'song.mp3']) assert.equal(isProgram(name), false, name);
});

test('the saved list survives a restart without running, private or unsafe entries', t => {
  const { root, service, create } = setup(t);
  const running = new Item('big.iso'), done = new Item('done.txt');
  service.track({}, running);
  service.track({}, done);
  done.end('completed');
  service.flush();
  fs.mkdirSync(path.join(root, 'held', 'left-over'), { recursive: true });
  fs.writeFileSync(path.join(root, 'held', 'left-over', 'unconfirmed.download'), 'program');
  const next = create();
  assert.deepEqual(next.list().map(i => [i.name, i.state]), [['done.txt', 'completed'], ['big.iso', 'interrupted']]);
  assert.equal(fs.existsSync(path.join(root, 'held')), false, 'unanswered programs are deleted at startup');

  fs.writeFileSync(path.join(root, 'downloads.json'), JSON.stringify({ items: [null, { id: 1 }, { id: 'a', name: 'x', url: 'file:///c:/x', state: 'confirm' }] }));
  const damaged = create();
  assert.deepEqual(damaged.list().map(i => [i.state, i.canRetry]), [['interrupted', false]]);
  fs.writeFileSync(path.join(root, 'downloads.json'), '{broken');
  assert.deepEqual(create().list(), []);
});

test('private downloads are listed but never written to disk or retried', async t => {
  const { root, service, started } = setup(t, { isPrivate: true });
  const item = new Item('secret.txt');
  const id = service.track({}, item);
  item.end('interrupted');
  assert.equal(service.list()[0].private, true);
  assert.equal(service.list()[0].canRetry, false);
  assert.ok((await service.act(id, 'retry')).error);
  assert.deepEqual(started, []);
  service.flush();
  assert.doesNotMatch(fs.readFileSync(path.join(root, 'downloads.json'), 'utf8'), /secret/);
});

test('a failed download starts again from its original address', async t => {
  const { service, started } = setup(t);
  const item = new Item('a.zip');
  item.getURL = () => 'https://cdn.example/expired-signature';
  const id = service.track({}, item);
  item.end('interrupted');
  assert.equal((await service.act(id, 'retry')).success, true);
  assert.deepEqual(started, [['default', 'https://files.example/a.zip']]);
  assert.equal(service.entries.length, 0);
});

test('the panel describes each state and only offers actions that work', async () => {
  const { downloadStatus, downloadActions, downloadProgress, formatBytes } = await load('downloads');
  const base = { received: 1024, total: 2048, host: 'a.example', speed: 0 };
  const actions = item => downloadActions({ ...base, ...item }).map(([id]) => id);
  assert.equal(formatBytes(1536), '1.5 KB');
  assert.equal(formatBytes(0), '0 B');
  assert.equal(downloadStatus({ ...base, state: 'running', speed: 1024 }), '1.0 KB of 2.0 KB · 1.0 KB/s');
  assert.match(downloadStatus({ ...base, state: 'confirm' }), /program.*a\.example/);
  assert.deepEqual(actions({ state: 'running' }), ['pause', 'cancel']);
  assert.deepEqual(actions({ state: 'running', paused: true }), ['resume', 'cancel']);
  assert.deepEqual(actions({ state: 'running', stalled: true, canResume: true }), ['resume', 'cancel']);
  assert.deepEqual(actions({ state: 'running', stalled: true, canResume: false }), ['cancel']);
  assert.deepEqual(actions({ state: 'confirm' }), ['keep', 'discard']);
  assert.deepEqual(actions({ state: 'interrupted', canRetry: false }), ['remove']);
  assert.equal(downloadProgress([{ ...base, state: 'running' }, { ...base, state: 'completed' }]), 0.5);
  assert.equal(downloadProgress([{ ...base, state: 'running', total: 0 }]), null);
});
