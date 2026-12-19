const test = require('node:test');
const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { MAX_AGE, checkedFetch, isStale, replaceFile, listsUpdatedAt } = require('../src/main/ad-blocker/filter-lists');
const { PageShortcuts, ownsShortcut } = require('../src/main/page-shortcuts');
const { ShortcutsService } = require('../src/main/shortcuts-service');
const load = name => import(pathToFileURL(path.join(__dirname, '../src/renderer/modules', name + '.js')).href);
const delay = ms => new Promise(resolve => setTimeout(resolve, ms));

test('filter lists are refreshed after a day, or when their date makes no sense', async t => {
  const now = Date.now();
  assert.equal(isStale(null, now), true);
  assert.equal(isStale(now - MAX_AGE + 1000, now), false);
  assert.equal(isStale(now - MAX_AGE, now), true);
  assert.equal(isStale(now + 60 * 60 * 1000, now), true);

  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-lists-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const file = path.join(dir, 'engine.bin');
  assert.equal(await listsUpdatedAt(file), null);
  await replaceFile(file, Buffer.from('new'));
  assert.equal(isStale(await listsUpdatedAt(file)), false);
  assert.deepEqual(fs.readdirSync(dir), ['engine.bin']);
});

test('an error page is never accepted as a filter list', async () => {
  await assert.rejects(checkedFetch(async () => ({ ok: false, status: 503 }))('https://lists.example'), /503/);
  const good = { ok: true };
  assert.equal(await checkedFetch(async () => good)('https://lists.example'), good);
});

function shortcutPage(url = 'https://app.example/') {
  const mainFrame = { frameTreeNodeId: 1 };
  return { mainFrame, focusedFrame: mainFrame, getURL: () => url, isDestroyed: () => false };
}

test('a page uses Ctrl+F and Ctrl+P first; Shiira acts when it does not', () => {
  const ipc = new EventEmitter();
  const shortcuts = new PageShortcuts(ipc);
  let runs = 0;
  const run = () => { runs++; };
  const page = shortcutPage();
  const answer = (handled, senderFrame = page.mainFrame) => ipc.emit('page-shortcut-result', { sender: page, senderFrame }, handled);

  assert.equal(shortcuts.offer(page, 'reload', run), false, 'other commands stay with the browser');
  assert.equal(shortcuts.offer(page, 'find-in-page', run), true);
  answer(true);
  assert.equal(runs, 0);
  assert.equal(shortcuts.offer(page, 'print-page', run), true);
  answer(false, { frameTreeNodeId: 2 });
  assert.equal(runs, 0, 'only the main frame may answer');
  answer(false);
  assert.equal(runs, 1);
  answer(false);
  assert.equal(runs, 1, 'an unrequested answer does nothing');
});

test('a silent page, a nested frame and Google editors are each handled', async () => {
  const shortcuts = new PageShortcuts(new EventEmitter());
  let runs = 0;
  shortcuts.offer(shortcutPage(), 'find-in-page', () => { runs++; });
  await delay(600);
  assert.equal(runs, 1, 'a frozen page must not swallow the key');

  const framed = shortcutPage();
  framed.focusedFrame = { frameTreeNodeId: 9 };
  assert.equal(shortcuts.offer(framed, 'find-in-page', () => {}), false);
  const docs = shortcutPage('https://docs.google.com/document/d/1/edit');
  docs.focusedFrame = { frameTreeNodeId: 9 };
  assert.equal(shortcuts.offer(docs, 'find-in-page', () => { throw new Error('taken from the editor'); }), true);
  assert.equal(ownsShortcut('https://docs.google.com.evil.example/document/'), false);
});

test('new commands never displace a key the user chose or discard their map', t => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-new-keys-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const file = path.join(dir, 'shortcuts.json');
  fs.writeFileSync(file, JSON.stringify({ 'toggle-sidebar': 'Ctrl+F', 'new-tab': 'Ctrl+Shift+Y' }));
  const service = new ShortcutsService('win32');
  service.initialize(file);
  assert.deepEqual(service.keys('toggle-sidebar'), ['Ctrl+F']);
  assert.deepEqual(service.keys('new-tab'), ['Ctrl+Shift+Y']);
  assert.deepEqual(service.keys('find-in-page'), []);
  assert.deepEqual(service.keys('print-page'), ['Ctrl+P']);
});

test('load errors are explained for the address that failed', async () => {
  const { describeLoadError } = await load('page-status');
  const explain = (code, url = 'https://shop.example/a', shield) => describeLoadError({ code, url, shield });
  assert.match(explain(-105).title, /Couldn’t find shop\.example/);
  assert.doesNotMatch(explain(-105).detail, /Shield/);
  assert.match(explain(-105, undefined, true).detail, /Shield/);
  assert.match(explain(-102, 'http://localhost:3000/').title, /Nothing is running at localhost:3000/);
  assert.match(explain(-102).title, /refused/);
  assert.match(explain(-201).detail, /expired/);
  assert.match(explain(-299).title, /isn’t secure/);
  assert.equal(explain(-9999, 'not a url').title, 'This page didn’t load');
});

test('link previews show the real host and hide misleading user names', async () => {
  const { linkPreviewParts } = await load('page-status');
  assert.deepEqual(linkPreviewParts('https://www.bank.example@evil.example/login?x=1#y'), { scheme: '', host: 'evil.example', rest: '/login?x=1#y' });
  assert.deepEqual(linkPreviewParts('http://a.example:8080/'), { scheme: 'http://', host: 'a.example:8080', rest: '' });
  assert.equal(linkPreviewParts('https://аpple.com/').host, 'xn--pple-43d.com');
  assert.equal(linkPreviewParts('mailto:a@b.example').rest, 'mailto:a@b.example');
  assert.equal(linkPreviewParts('javascript:alert(1)'), null);
  assert.equal(linkPreviewParts(''), null);
});

test('a sleeping tab returns to its scroll position only on the same page', async () => {
  const { PageStatusMixin, scrollRestoreScript } = await load('page-status');
  const scripts = [];
  const webview = { getURL: () => 'https://a.example/', executeJavaScript: async code => { scripts.push(code); return { x: 0, y: 420.6 }; } };
  const tab = { webview };
  tab.sleepScroll = await PageStatusMixin.readTabScroll(tab);
  assert.deepEqual(tab.sleepScroll, { url: 'https://a.example/', x: 0, y: 421 });
  scripts.length = 0;
  PageStatusMixin.restoreTabScroll(tab, webview, 'https://a.example/');
  assert.match(scripts[0], /top: 421/);
  PageStatusMixin.restoreTabScroll(tab, webview, 'https://a.example/');
  assert.equal(scripts.length, 1, 'a later reload is left alone');
  tab.sleepScroll = { url: 'https://a.example/', x: 0, y: 9 };
  PageStatusMixin.restoreTabScroll(tab, webview, 'https://login.example/');
  assert.equal(scripts.length, 1);
  assert.doesNotMatch(scrollRestoreScript({ x: 'alert(1)', y: '}' }), /alert/);
});

test('match counts ignore results for text that was replaced, including request 0', async () => {
  const { FindInPageMixin } = await load('find-in-page');
  const tab = { id: 't', find: { text: 'abc', matches: null, active: 0, requestId: 0 } };
  const browser = { tabs: [tab], activeTabId: 't', rendered: 0, renderFindCount() { this.rendered++; } };
  FindInPageMixin.onFoundInPage.call(browser, 't', { requestId: 5, matches: 9, activeMatchOrdinal: 1 });
  assert.equal(tab.find.matches, null);
  FindInPageMixin.onFoundInPage.call(browser, 't', { requestId: 0, matches: 3, activeMatchOrdinal: 1 });
  assert.deepEqual([tab.find.matches, tab.find.active, browser.rendered], [3, 1, 1]);
});
