// Find, print, save, load errors, link preview, sleeping scroll, downloads,
// copy permission and live filter-list updates in the real app. Uses a local
// server and disposable data, and never opens a system dialog.
const { app, BrowserWindow, dialog, session, shell, webContents } = require('electron');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const http = require('node:http');
const assert = require('node:assert/strict');
const { randomBytes } = require('node:crypto');

const root = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-electron-pages-'));
const artifacts = path.resolve(__dirname, '../tmp/pages-smoke');
fs.mkdirSync(artifacts, { recursive: true });
const downloads = path.join(root, 'downloads');
fs.mkdirSync(downloads);
fs.writeFileSync(path.join(root, 'browser-settings.json'), JSON.stringify({ askWhereToSave: false, autoCheckUpdates: false, downloadDirectory: downloads }));
// A key the user already chose must stay theirs when a new command wants it.
fs.writeFileSync(path.join(root, 'shortcuts.json'), JSON.stringify({ 'show-boosts': 'Ctrl+J' }));
app.setPath('userData', root);
app.setPath('sessionData', root);
app.on('browser-window-created', (_event, win) => { win.setSkipTaskbar(true); win.on('show', () => win.hide()); });
require('../src/main/password-service').prototype.initializeEncryption = async function () { this.encryptionKey = randomBytes(32); };

const permissionHandlers = new Map();
app.on('session-created', created => {
  const install = created.setPermissionRequestHandler.bind(created);
  created.setPermissionRequestHandler = handler => { permissionHandlers.set(created, handler); install(handler); };
});
let savePath = '', saveDialogs = 0, shown = '';
dialog.showSaveDialog = async () => { saveDialogs++; return { canceled: !savePath, filePath: savePath }; };
shell.showItemInFolder = file => { shown = file; };

let releaseSlow;
const server = http.createServer((req, res) => {
  const { pathname } = new URL(req.url, 'http://localhost');
  const html = (title, body) => { res.writeHead(200, { 'content-type': 'text/html' }); res.end(`<!doctype html><title>${title}</title>${body}`); };
  if (pathname === '/find') return html('Find', `<h1>needle one</h1><p>needle two</p><p style="margin-top:3000px">needle three</p><a id="link" href="http://user:secret@sub.example.com/a/b?c=1" style="position:fixed;left:0;top:0;width:300px;height:60px">link</a><img src="/pixel.png">`);
  if (pathname === '/editor') return html('Editor', `<p>editor</p><script>window.keys=[];addEventListener('keydown',e=>{if(e.ctrlKey&&e.key==='f'){keys.push('f');e.preventDefault()}})</script>`);
  if (pathname === '/long') return html('Long', `<div id="fill"></div><script>setTimeout(()=>{document.getElementById('fill').style.height='6000px'},400)</script>`);
  if (pathname === '/ads') return html('Ads', '<p>ads</p>');
  if (pathname === '/pixel.png') { res.writeHead(200, { 'content-type': 'image/png' }); return res.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')); }
  if (pathname === '/redirect') { res.writeHead(302, { location: '/file.txt' }); return res.end(); }
  if (pathname === '/file.txt' || pathname === '/tool.exe') {
    res.writeHead(200, { 'content-type': 'application/octet-stream', 'content-disposition': `attachment; filename="${pathname.slice(1)}"` });
    return res.end(`contents of ${pathname}`);
  }
  if (pathname === '/slow.bin') {
    res.writeHead(200, { 'content-type': 'application/octet-stream', 'content-disposition': 'attachment; filename="slow.bin"', 'content-length': 200000 });
    res.write(Buffer.alloc(100000));
    releaseSlow = () => res.end(Buffer.alloc(100000));
    return undefined;
  }
  res.writeHead(200, { 'content-type': 'text/plain' });
  return res.end('ok');
});

const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
let finished = false, phase = 'startup';
const results = {};
const deadline = setTimeout(() => finish(new Error('Pages smoke timed out')), 100000);
function finish(error) {
  if (finished) return;
  finished = true;
  clearTimeout(deadline);
  server.close();
  fs.writeFileSync(path.join(artifacts, 'result.json'), JSON.stringify({ success: !error, error: error?.stack, phase, temporaryProfile: root, ...results }, null, 2));
  app.exit(error ? 1 : 0);
}
const step = name => { phase = name; console.log('[Pages smoke]', name); };
async function until(fn, message, tries = 100) {
  for (let i = 0; i < tries; i++) { const value = await fn(); if (value) return value; await delay(100); }
  throw new Error(message);
}

require('../src/main/main');
app.whenReady().then(async () => {
  try {
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    const base = `http://127.0.0.1:${server.address().port}`;
    const win = await until(async () => {
      const candidate = BrowserWindow.getAllWindows().find(w => w.webContents.getLastWebPreferences().webviewTag);
      return candidate && await candidate.webContents.executeJavaScript('Boolean(window.ShiiraBrowser?.spacesLoaded)').catch(() => false) ? candidate : null;
    }, 'Browser did not initialize');
    const run = script => win.webContents.executeJavaScript(`(() => { const b = window.ShiiraBrowser; const active = b.tabs.find(t => t.id === b.activeTabId); ${script} })()`, true)
      .catch(error => { throw new Error(`${error.message}\nIn: ${script.slice(0, 200)}`); });
    const shot = async name => { await delay(250); fs.writeFileSync(path.join(artifacts, `${name}.png`), (await win.webContents.capturePage()).toPNG()); };
    const open = async (url, title) => {
      const id = await run(`return b.createTab(${JSON.stringify(url)});`);
      if (title) await until(() => run(`const t = b.tabs.find(t => t.id === '${id}'); return t?.title === '${title}' && !t.element.classList.contains('loading');`), `${title} did not load`);
      const contents = title ? webContents.fromId(await run(`return b.tabs.find(t => t.id === '${id}').webview.getWebContentsId();`)) : null;
      return { id, contents };
    };
    // Chromium discards keys sent before a new page first paints.
    const focusPage = async contents => {
      contents.focus();
      await contents.executeJavaScript('new Promise(done => requestAnimationFrame(() => requestAnimationFrame(() => setTimeout(done, 100))))');
    };
    const press = (contents, keyCode, modifiers = []) => {
      contents.sendInputEvent({ type: 'keyDown', keyCode, modifiers });
      contents.sendInputEvent({ type: 'keyUp', keyCode, modifiers });
    };
    await run(`b.finishWelcomeSetup(); b.closeAllPopups();`);
    // Give pages a drawing surface without showing anything on the desktop.
    win.removeAllListeners('show');
    win.setOpacity(0);
    win.setIgnoreMouseEvents(true);
    win.showInactive();

    step('find in page');
    const find = await open(`${base}/find`, 'Find');
    await focusPage(find.contents);
    press(find.contents, 'F', ['control']);
    await until(() => run(`return !b.findBar.classList.contains('hidden');`), 'Ctrl+F in a page did not open the find bar');
    const count = () => run(`return b.findCount.textContent;`);
    await run(`b.findInput.value = 'needle'; b.findInput.dispatchEvent(new Event('input'));`);
    await until(async () => await count() === '1 / 3', 'The first match was not counted');
    await run(`b.findInput.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));`);
    await until(async () => await count() === '2 / 3', 'Enter did not move to the next match');
    await run(`b.findInput.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true }));`);
    await until(async () => await count() === '1 / 3', 'Shift+Enter did not move back');
    await shot('find');
    await run(`b.findInput.value = 'absent'; b.findInput.dispatchEvent(new Event('input'));`);
    await until(async () => await count() === 'No matches', 'A missing word was not reported');
    press(win.webContents, 'Escape');
    await until(() => run(`return b.findBar.classList.contains('hidden');`), 'Escape did not close the find bar');
    await find.contents.executeJavaScript(`getSelection().selectAllChildren(document.querySelector('h1'))`);
    await run(`void b.openFind();`);
    await until(async () => await run(`return b.findInput.value;`) === 'needle one', 'The selected text was not used');
    await until(async () => await count() === '1 / 1', 'The selected text was not searched');

    step('page shortcuts first');
    const editor = await open(`${base}/editor`, 'Editor');
    await focusPage(editor.contents);
    press(editor.contents, 'F', ['control']);
    await until(async () => (await editor.contents.executeJavaScript('keys.length')) === 1, 'The page did not receive its own Ctrl+F');
    await delay(800);
    assert.equal(await run(`return b.findBar.classList.contains('hidden');`), true, 'Shiira took a key the page handled');
    await run(`window.printed = 0; active.webview.print = async () => { window.printed++; };`);
    press(editor.contents, 'P', ['control']);
    await until(() => win.webContents.executeJavaScript('window.printed === 1'), 'Ctrl+P did not print');
    assert.deepEqual((await run(`return window.shiiraAPI.shortcuts.get();`)).commands.filter(c => ['downloads', 'show-boosts'].includes(c.id)).map(c => c.accels), [[], ['Ctrl+J']]);
    await run(`b.switchTab('${find.id}');`);
    assert.equal(await run(`return b.findInput.value;`), 'needle one', 'A tab lost its own search');
    await run(`b.closeFind();`);

    step('link preview');
    find.contents.sendInputEvent({ type: 'mouseMove', x: 50, y: 30 });
    const preview = await until(() => run(`return b.linkPreview.classList.contains('hidden') ? '' : b.linkPreview.textContent;`), 'Hovering a link showed no address');
    assert.equal(preview, 'http://sub.example.com/a/b?c=1');
    await shot('link-preview');
    find.contents.sendInputEvent({ type: 'mouseMove', x: 600, y: 400 });
    await until(() => run(`return b.linkPreview.classList.contains('hidden');`), 'The link address stayed on screen');

    step('save page');
    savePath = path.join(root, 'saved.html');
    await run(`return b.savePage();`);
    assert.match(fs.readFileSync(savePath, 'utf8'), /needle two/);
    assert.ok(fs.readdirSync(path.join(root, 'saved_files')).length >= 1, 'The page image was not saved');
    savePath = path.join(root, 'saved.mhtml');
    await run(`return b.savePage();`);
    assert.match(fs.readFileSync(savePath, 'utf8'), /multipart\/related/);
    assert.equal(saveDialogs, 2);

    step('load errors');
    const probe = http.createServer();
    const deadPort = await new Promise(resolve => probe.listen(0, '127.0.0.1', () => { const { port } = probe.address(); probe.close(() => resolve(port)); }));
    const broken = await open(`http://127.0.0.1:${deadPort}/page`);
    await until(() => run(`return document.querySelector('.load-error h2')?.textContent === 'Nothing is running at 127.0.0.1:${deadPort}';`), 'A refused connection showed no explanation');
    assert.equal(await run(`return b.urlInput.value;`), `http://127.0.0.1:${deadPort}/page`);
    await shot('load-error');
    await run(`b.switchTab('${find.id}');`);
    assert.equal(await run(`return document.querySelectorAll('.load-error').length;`), 0, 'The error covered another tab');
    await run(`b.switchTab('${broken.id}'); b.openSplitView('${find.id}');`);
    const split = await run(`const e = document.querySelector('.load-error'), w = active.webview; return [e.offsetWidth - w.offsetWidth, e.offsetLeft - w.offsetLeft, e.offsetWidth < b.browserContent.clientWidth * 0.7];`);
    assert.deepEqual(split, [0, 0, true], 'The error does not match its split pane');
    await run(`b.exitSplitView();`);
    const revived = http.createServer((_req, res) => { res.writeHead(200, { 'content-type': 'text/html' }); res.end('<title>Back</title>up'); });
    await new Promise(resolve => revived.listen(deadPort, '127.0.0.1', resolve));
    await run(`document.querySelector('.load-error-reload').click();`);
    await until(() => run(`return active.title === 'Back' && !document.querySelector('.load-error');`), 'Reload did not recover the page');
    revived.close();

    step('sleeping scroll');
    const long = await open(`${base}/long`, 'Long');
    await until(async () => (await long.contents.executeJavaScript('document.documentElement.scrollHeight')) > 5000, 'The long page did not grow');
    await long.contents.executeJavaScript('scrollTo(0, 2500)');
    await run(`b.switchTab('${find.id}'); b.tabs.forEach(t => { t.lastActiveAt = Date.now(); }); const t = b.tabs.find(t => t.id === '${long.id}'); t.lastActiveAt = Date.now() - 45 * 60000; t.hasUserInput = false; return b.runTabMaintenance();`);
    assert.equal(await run(`return Boolean(b.tabs.find(t => t.id === '${long.id}').webview);`), false, 'The idle tab did not sleep');
    await run(`b.switchTab('${long.id}');`);
    await until(() => run(`return active.webview.executeJavaScript('Math.round(scrollY)').then(y => y === 2500, () => false);`), 'The scroll position was not restored');

    step('downloads');
    const items = () => run(`return window.shiiraAPI.downloads.list();`);
    const item = (name, state) => until(async () => (await items()).find(i => i.name === name && i.state === state), `${name} did not reach ${state}`);
    await run(`return window.shiiraAPI.downloadFile('${base}/redirect');`);
    const text = await item('file.txt', 'completed');
    assert.equal(fs.readFileSync(path.join(downloads, 'file.txt'), 'utf8'), 'contents of /file.txt');
    await run(`return window.shiiraAPI.downloads.act('${text.id}', 'show');`);
    assert.equal(shown, path.join(downloads, 'file.txt'));

    await run(`return window.shiiraAPI.downloadFile('${base}/slow.bin');`);
    const slow = await item('slow.bin', 'running');
    await until(async () => (await items()).find(i => i.id === slow.id).received === 100000, 'Progress was not reported');
    await run(`b.showDownloads();`);
    await run(`return window.shiiraAPI.downloads.act('${slow.id}', 'pause');`);
    assert.equal((await items()).find(i => i.id === slow.id).paused, true);
    await until(() => run(`return document.querySelector('[data-download-id="${slow.id}"] [data-action="resume"]');`).then(Boolean), 'A paused download offered no Resume');
    await run(`return window.shiiraAPI.downloads.act('${slow.id}', 'resume');`);
    releaseSlow();
    await item('slow.bin', 'completed');

    await run(`b.hideDownloads(); return window.shiiraAPI.downloadFile('${base}/tool.exe');`);
    const tool = await item('tool.exe', 'confirm');
    assert.equal(fs.existsSync(path.join(downloads, 'tool.exe')), false, 'A program reached the download folder unconfirmed');
    await until(() => run(`return !b.downloadsPanel.classList.contains('hidden') && document.querySelector('[data-download-id="${tool.id}"] [data-action="keep"]');`).then(Boolean), 'The program decision was not shown');
    await shot('downloads');
    await run(`document.querySelector('[data-download-id="${tool.id}"] [data-action="keep"]').click();`);
    await item('tool.exe', 'completed');
    assert.equal(fs.readFileSync(path.join(downloads, 'tool.exe'), 'utf8'), 'contents of /tool.exe');
    await run(`return window.shiiraAPI.downloadFile('${base}/tool.exe');`);
    const second = await item('tool.exe', 'confirm');
    await run(`return window.shiiraAPI.downloads.act('${second.id}', 'discard');`);
    assert.deepEqual(fs.readdirSync(path.join(root, 'unconfirmed-downloads')), []);

    const privateTab = await run(`const id = b.createTab('${base}/ads', { privateMode: true }); return b.tabs.find(t => t.id === id).webview.getAttribute('partition');`);
    await until(() => run(`return active.title === 'Ads';`), 'The private page did not load');
    await run(`return b.downloadFromPage(active.webview, '${base}/file.txt');`);
    const hidden = await item('file (1).txt', 'completed');
    assert.equal(hidden.private, true, `The download did not use ${privateTab}`);
    await delay(1300);
    const saved = JSON.parse(fs.readFileSync(path.join(root, 'downloads.json'), 'utf8')).items;
    assert.ok(saved.some(i => i.id === text.id));
    assert.equal(saved.some(i => i.id === hidden.id), false, 'A private download was written to disk');
    await run(`document.querySelector('[data-downloads="clear"]').click();`);
    await until(async () => (await items()).length === 0, 'The list was not cleared');

    step('copy permission');
    const main = session.fromPartition('persist:main');
    const ask = permission => new Promise(resolve => permissionHandlers.get(main)(find.contents, permission, resolve, {}));
    assert.equal(await ask('clipboard-sanitized-write'), true);
    assert.equal(await ask('clipboard-read'), false);
    assert.equal(await find.contents.executeJavaScript(`navigator.permissions.query({ name: 'clipboard-write' }).then(p => p.state)`), 'granted');
    assert.notEqual(await find.contents.executeJavaScript(`navigator.permissions.query({ name: 'clipboard-read' }).then(p => p.state)`), 'granted');

    step('filter lists');
    const { getAdBlocker } = require('../src/main/ad-blocker');
    const { ElectronBlocker } = require('@ghostery/adblocker-electron');
    const blocker = getAdBlocker();
    await until(() => blocker.initialized && !blocker.updatingLists, 'The ad blocker did not start', 400);
    results.engine = blocker.getStats().aggressiveEngine;
    const file = blocker.listsFile();
    if (results.engine === 'ghostery-full') {
      const ads = await open(`${base}/ads`, 'Ads');
      const blocked = () => ads.contents.executeJavaScript(`fetch('/smoke-blocked-resource').then(() => false, () => true)`);
      assert.equal(await blocked(), false);
      const tiny = ElectronBlocker.parse('/smoke-blocked-resource').serialize();
      const old = new Date(Date.now() - 25 * 60 * 60 * 1000);
      fs.utimesSync(file, old, old);
      assert.equal(await blocker.updateFilterLists(async () => tiny), false, 'Suspiciously small lists replaced working ones');
      assert.equal(blocker.ghosteryEnabled, true);
      fs.writeFileSync(file, 'x'); fs.utimesSync(file, old, old);
      assert.equal(await blocker.updateFilterLists(async () => tiny), true);
      assert.equal(await blocked(), true, 'New lists were not used by an open page');
      assert.equal(await blocker.updateFilterLists(async () => { throw new Error('unexpected'); }), false, 'Fresh lists were downloaded again');
      blocker.setEnabled(false);
      assert.equal(await blocked(), false);
      blocker.setEnabled(true);
      assert.equal(await blocked(), true);
    }
    finish();
  } catch (error) { finish(error); }
});
