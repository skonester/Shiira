// Passwords, the Safe Folder and private tabs, tested in the real app the way a
// hostile page would. Every site is a local server; the profile is disposable.
const { app, BrowserWindow, webContents } = require('electron');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const http = require('node:http');

const root = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-electron-security-'));
const artifacts = path.resolve(__dirname, '../tmp/security-smoke');
fs.mkdirSync(artifacts, { recursive: true });
fs.writeFileSync(path.join(root, 'browser-settings.json'), JSON.stringify({ autoCheckUpdates: false }));
app.setPath('userData', root);
app.setPath('sessionData', root);
app.on('browser-window-created', (_event, win) => { win.setSkipTaskbar(true); win.on('show', () => win.hide()); });

const checks = [];
let finished = false;
const finish = error => {
  if (finished) return;
  finished = true;
  fs.writeFileSync(path.join(artifacts, 'result.json'), JSON.stringify({ success: !error, checks, error: error?.stack, temporaryProfile: root }, null, 2));
  app.exit(error ? 1 : 0);
};
setTimeout(() => finish(new Error('Timed out')), 110000);
process.on('unhandledRejection', finish);
const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
const until = async (what, test, ms = 6000) => {
  for (const end = Date.now() + ms; Date.now() < end; await delay(60)) { const value = await test(); if (value) return value; }
  throw new Error(`Timed out: ${what}`);
};

const requests = [];
const ATTACK = `<p>No login form</p><script>
  window.stolen = [];
  addEventListener('message', e => stolen.push(JSON.stringify(e.data)));
  for (const site of ['http://mybank.com/', 'http://myshop.com/', location.href]) console.log('[SHIIRA_REQUEST_PASSWORDS] ' + site);
  console.log('[SHIIRA_SHOW_AUTOFILL] ' + JSON.stringify({ position: { top: 0, left: 0, bottom: 9, right: 9, width: 9, height: 9 }, suggestions: [{ id: 1, url: 'x', username: 'x' }, { id: 2, url: 'x', username: 'x' }] }));
  console.log('[SHIIRA_OPEN_LINK] file:///C:/Windows/win.ini');
  postMessage({ type: 'SHIIRA_FILL_CREDENTIALS' }, '*');
</script>`;
const LOGIN = `<form style="padding:40px"><input name="email" id="user" autocomplete="username" style="display:block;width:300px;height:30px">
  <input type="password" id="pass" style="display:block;width:300px;height:30px"></form>
  <script>window.events = []; for (const f of document.querySelectorAll('input')) f.addEventListener('input', () => events.push(f.id));</script>`;
const server = http.createServer((request, response) => {
  const { pathname } = new URL(request.url, 'http://x');
  // Windows itself looks for a proxy at "wpad".
  if (request.headers.host !== 'wpad') requests.push({ host: request.headers.host, path: pathname, referer: request.headers.referer });
  if (pathname === '/icon.png') { response.writeHead(200, { 'content-type': 'image/png' }); response.end(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')); return; }
  if (pathname === '/favicon.ico') { response.writeHead(404); response.end(); return; }
  response.writeHead(200, { 'content-type': 'text/html', 'access-control-allow-origin': '*' });
  response.end(`<!doctype html><title>${pathname}</title><link rel="icon" href="/icon.png">` +
    (pathname === '/attack' ? ATTACK : pathname === '/login' ? LOGIN : pathname === '/referer' ? '<meta name="referrer" content="unsafe-url">' : '<p>page</p>'));
});

server.listen(0, '127.0.0.1', () => {
  // Every address, including Google's icon service, lands on the local server.
  app.commandLine.appendSwitch('host-resolver-rules', `MAP * 127.0.0.1:${server.address().port}`);
  require('../src/main/main');
  app.whenReady().then(run).then(() => finish(), finish);
});

async function run() {
  assert.ok(require('keytar').isFake, 'run this with npm run test:security:electron');
  const win = await until('the browser window', async () => {
    const candidate = BrowserWindow.getAllWindows().find(w => w.webContents.getLastWebPreferences().webviewTag);
    return candidate && await candidate.webContents.executeJavaScript('Boolean(window.ShiiraBrowser?.spacesLoaded)').catch(() => false) && candidate;
  }, 25000);
  win.setSize(1200, 800);
  const ui = script => win.webContents.executeJavaScript(`(async () => { const b = window.ShiiraBrowser; ${script} })()`, true);
  await ui('b.finishWelcomeSetup(); b.closeAllPopups();');
  const open = async (url, options = '{}') => {
    const id = await ui(`return b.createTab(${JSON.stringify(url)}, ${options})`);
    const wcId = await until(`the page ${url}`, () => ui(`const t = b.tabs.find(t => t.id === '${id}'); try { return !t.webview.isLoading() && t.webview.getURL() === ${JSON.stringify(url)} && t.webview.getWebContentsId() } catch { return 0 }`));
    const page = webContents.fromId(wcId);
    await until(`${url} to load`, () => page.executeJavaScript(`document.readyState === 'complete' && document.title === location.pathname && location.href === ${JSON.stringify(url)}`).catch(() => false));
    page.debugger.attach();
    await page.debugger.sendCommand('Emulation.setFocusEmulationEnabled', { enabled: true });
    return { id, wcId, page, js: script => page.executeJavaScript(script), close: () => ui(`b.closeTab('${id}', true)`) };
  };
  const click = async (contents, x, y) => {
    for (const type of ['mousePressed', 'mouseReleased']) await contents.debugger.sendCommand('Input.dispatchMouseEvent', { type, x, y, button: 'left', clickCount: 1 });
  };
  // A new page ignores clicks until it has painted.
  const clickField = (tab, id) => until(`focus in ${id}`, async () => {
    const box = await tab.js(`(() => { const r = document.getElementById('${id}').getBoundingClientRect(); return { x: r.x + 20, y: r.y + 10 } })()`);
    await click(tab.page, box.x, box.y);
    return tab.js(`document.activeElement.id === '${id}'`);
  });
  const popup = () => ui(`const p = document.getElementById('password-autofill-popup'); return p.classList.contains('hidden') ? null : [...p.children].map(c => [c.children[0].textContent, c.children[1].textContent])`);

  const ids = await ui(`const p = window.electronAPI.passwords;
    return [await p.add('http://mybank.com', 'alice', 'bank-secret'), await p.add('http://myshop.com', 'bob', 'shop-secret'), await p.add('http://myshop.com', 'bob2', 'shop-secret-2')]`);

  const attack = await open('http://evil.example.com/attack');
  await delay(1500);
  assert.equal((await attack.js('stolen')).filter(text => /secret|alice|bob/.test(text)).length, 0);
  assert.equal(await popup(), null);
  assert.deepEqual(await attack.js(`Object.keys(window).filter(k => /shiira.*(password|credential)/i.test(k))`), []);
  assert.equal(await ui(`return b.tabs.some(t => (t.url || t.webview?.src || '').startsWith('file:'))`), false);
  checks.push('a page cannot ask for passwords, open the login list or open a file');

  const login = await open('http://www.mybank.com/login');
  await delay(300);
  assert.equal(await popup(), null);
  await login.js(`document.getElementById('user').dispatchEvent(new FocusEvent('focusin', { bubbles: true, composed: true }))`);
  await delay(300);
  assert.equal(await popup(), null, 'a page cannot fake focus');
  await clickField(login, 'user');
  assert.deepEqual(await until('the login list', popup), [['alice', 'mybank.com']]);
  await delay(700);
  assert.deepEqual(await login.js(`[user.value, pass.value]`), ['', ''], 'nothing is filled before the user picks');
  const place = await ui(`const i = document.querySelector('.password-autofill-item').getBoundingClientRect(); return { x: i.x + 20, y: i.y + 10 }`);
  win.webContents.debugger.attach();
  await click(win.webContents, place.x, place.y);
  await until('the login to be filled', () => login.js('pass.value'));
  assert.deepEqual(await login.js(`[user.value, pass.value, events]`), ['alice', 'bank-secret', ['user', 'pass']]);
  assert.equal(await popup(), null);
  assert.equal(await ui(`return window.electronAPI.passwords.fill(${login.wcId}, ${ids[1]})`), false, 'another site’s login is refused');
  checks.push('a login is filled only after the user picks it, and only on its own site');

  for (const [url, options, want] of [
    ['http://myshop.phish.example.com/login', '{}', null],
    ['http://bank.com/login', '{}', null],
    ['http://mybank.com/login', '{ privateMode: true }', null],
    ['http://myshop.com/login', '{}', [['bob2', 'myshop.com'], ['bob', 'myshop.com']]]
  ]) {
    const tab = await open(url, options);
    await clickField(tab, 'pass');
    if (want) await until('the login list', popup); else await delay(900);
    const shown = await popup();
    assert.deepEqual(want ? shown.sort() : shown, want ? want.sort() : null, `${url} ${options}`);
    await tab.close();
    if (want) await until('the list to close with its tab', async () => !await popup());
  }
  checks.push('look-alike sites and private tabs are offered nothing');

  requests.length = 0;
  await ui('await b.showPasswordAnvil();');
  await delay(1200);
  assert.deepEqual(requests.filter(r => !/mybank\.com$/.test(r.host)).map(r => r.host + r.path), []);
  assert.equal(await ui(`return JSON.stringify(b._passwords).includes('secret')`), false);
  await ui('b.hidePasswordAnvilPanel();');
  checks.push('opening the password list contacts nobody');

  const secret = await open('http://secret.example.com/page', '{ privateMode: true }');
  await delay(500);
  const wasPrivate = target => until(`the tab for ${target}`, () => ui(`const t = b.tabs.find(t => (t.url || '').includes('${target}')); return t && { privateMode: t.privateMode, partition: t.webview.getAttribute('partition') }`));
  await ui(`b.contextMenuWebview = b.tabs.find(t => t.id === '${secret.id}').webview; b.contextMenuParams = { linkURL: 'http://secret.example.com/menu', srcURL: 'http://secret.example.com/image' };
    await b.handleWebviewContextMenuAction('open-link-new-tab'); await b.handleWebviewContextMenuAction('open-image-new-tab');`);
  await secret.page.executeJavaScript(`void window.open('http://secret.example.com/opened')`, true);
  for (const target of ['/menu', '/image', '/opened']) {
    const tab = await wasPrivate(target);
    assert.equal(tab.privateMode, true, target);
    assert.ok(!tab.partition.startsWith('persist:'), target);
  }
  await delay(800);
  assert.equal(await ui(`return JSON.stringify({ ...localStorage }).includes('secret.example.com')`), false);
  checks.push('links opened from a private tab stay private and leave no site name on disk');

  await ui('await window.shiiraAPI.shield.setEnabled(true);');
  const from = await open('http://from.example.com/referer');
  requests.length = 0;
  await from.js(`fetch('http://other.example.org/a').then(() => 1)`);
  await from.js(`fetch('http://other.example.org/b', { referrerPolicy: 'no-referrer' }).then(() => 1)`);
  assert.deepEqual(requests.filter(r => r.host === 'other.example.org').map(r => r.referer), ['http://from.example.com/', undefined]);
  await ui('await window.shiiraAPI.shield.setEnabled(false);');
  checks.push('Shield sends a true, shortened Referer');

  const vault = 'const v = window.shiiraAPI.vault, r = p => p.then(x => x, e => "ERROR " + e.message);';
  assert.match(await ui(`${vault} return r(v.safeList())`), /ERROR .*locked/);
  await ui(`${vault} await v.setupPin('1234'); await v.safeAdd('tax.txt', btoa('hello'), 'text/plain');`);
  assert.match(await ui(`${vault} return r(v.setupPin('9999'))`), /already has a PIN/);
  assert.equal((await ui('return window.electronAPI.passwords.deleteAll()')).success, true);
  assert.equal(await ui('return (await window.electronAPI.passwords.list()).length'), 0);
  const VaultService = require('../src/main/vault-service');
  const key = Buffer.from(await require('keytar').getPassword('Shiira Browser', 'master-encryption-key'), 'hex');
  const reopened = new VaultService({ primary: key, older: [], complete: true }, root);
  assert.equal(reopened.getFile(reopened.list()[0].id).data.toString(), 'hello');
  assert.deepEqual(await ui(`${vault} b._vaultUnlocked = true; await b.showVault(); return b._vaultFiles.map(f => f.name)`), ['tax.txt']);
  checks.push('the Safe Folder needs its PIN and survives deleting every password');
}
