const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { SessionStore, CLOSE_TOGETHER_MS } = require('../src/main/session-store');
const { encryptSession, decryptSession } = require('../src/main/session-crypto');

const tabs = (...urls) => ({ tabs: urls.map(url => ({ url })), activeTabIndex: 0 });
const urls = data => data?.tabs.map(tab => tab.url) ?? null;

function setup(t) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-session-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const clock = { time: 1e6 };
  const file = path.join(dir, 'session.dat'), legacy = path.join(dir, 'session.json');
  const start = () => {
    const store = new SessionStore({ encrypt: encryptSession, decrypt: decryptSession, now: () => clock.time, log: { error() {} } });
    store.initialize(file, legacy);
    return store;
  };
  // What a fresh start of the app would bring back, one list per window.
  const next = () => {
    const store = start(), windows = [];
    store.startFirstWindow(1);
    windows.push(urls(store.load(1)));
    for (let id = 2; store.hasWaiting(); id++) { store.giveWaiting(id); windows.push(urls(store.load(id))); }
    return windows;
  };
  return { clock, file, legacy, start, next };
}

test('every window comes back with its own tabs, and reading them does not use them up', t => {
  const { start, next } = setup(t);
  const store = start();
  store.startFirstWindow(1);
  store.save(1, tabs('a', 'b'));
  store.save(2, tabs('c'));
  assert.deepEqual(next(), [['a', 'b'], ['c']]);
  assert.deepEqual(next(), [['a', 'b'], ['c']]);
});

test('the first window saving does not drop windows that have not reopened yet', t => {
  const { start, next } = setup(t);
  const first = start();
  first.save(1, tabs('a')); first.save(2, tabs('b'));
  const second = start();
  second.startFirstWindow(7);
  second.save(7, tabs('a', 'new'));
  assert.deepEqual(next(), [['a', 'new'], ['b']]);
});

test('a window opened by the user starts empty', t => {
  const { start } = setup(t);
  const store = start();
  store.startFirstWindow(1);
  store.save(1, tabs('a'));
  assert.equal(store.load(2), null);
});

test('a window closed on its own stays closed; windows closed together all come back', t => {
  const { start, next, clock } = setup(t);
  const store = start();
  store.save(1, tabs('a')); store.save(2, tabs('b'));
  store.windowClosed(2);
  clock.time += CLOSE_TOGETHER_MS;
  store.save(1, tabs('a'));
  assert.deepEqual(next(), [['a'], ['b']]);
  clock.time += 1;
  store.save(1, tabs('a'));
  assert.deepEqual(next(), [['a']]);
});

test('quitting keeps a closed window even when another one is slow to close', t => {
  const { start, next, clock } = setup(t);
  const store = start();
  store.save(1, tabs('a')); store.save(2, tabs('b'));
  store.quitRequested();
  store.windowClosed(2);
  clock.time += CLOSE_TOGETHER_MS * 5;
  store.save(1, tabs('a'));
  assert.deepEqual(next(), [['a'], ['b']]);
});

test('a window opened again while the app is still running gets the tabs back', t => {
  const { start } = setup(t);
  const store = start();
  store.save(1, tabs('a'));
  store.windowClosed(1);
  store.startFirstWindow(5);
  assert.deepEqual(urls(store.load(5)), ['a']);
  assert.equal(store.hasWaiting(), false);
});

test('files from 1.1.0 and from very old versions still open', t => {
  const { file, legacy, next } = setup(t);
  fs.writeFileSync(file, encryptSession(tabs('old')));
  assert.deepEqual(next(), [['old']]);
  fs.rmSync(file);
  fs.writeFileSync(legacy, JSON.stringify(tabs('older')));
  assert.deepEqual(next(), [['older']]);
  assert.equal(fs.existsSync(legacy), false);
  assert.deepEqual(next(), [['older']]);
});

test('a damaged file, closing every tab and clearing all start empty', t => {
  const { file, start, next } = setup(t);
  fs.writeFileSync(file, 'damaged');
  assert.deepEqual(next(), [null]);
  const store = start();
  store.save(1, tabs('a')); store.save(2, tabs());
  assert.deepEqual(next(), [['a']]);
  store.clear();
  assert.equal(fs.existsSync(file), false);
  assert.deepEqual(next(), [null]);
});
