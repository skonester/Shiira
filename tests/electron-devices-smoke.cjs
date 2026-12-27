// Settings > Devices and "Send to Device…" in the real app, through the real pairdrop.net.
// It needs internet on purpose: the last sharing service was down while its tests, which used a
// local server, passed. A second window with its own storage stands in for the phone.
const { app, BrowserWindow, webContents } = require('electron');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const root = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-electron-devices-'));
const artifacts = path.resolve(__dirname, '../tmp/devices-smoke');
fs.mkdirSync(artifacts, { recursive: true });
fs.writeFileSync(path.join(root, 'browser-settings.json'), JSON.stringify({ autoCheckUpdates: false }));
// Left behind by the PeerPayload sharing in 1.0 and 1.1.
fs.mkdirSync(path.join(root, 'connect'));
fs.writeFileSync(path.join(root, 'connect', 'key.pem'), 'old');
app.setPath('userData', root);
app.setPath('sessionData', root);
app.on('browser-window-created', (_event, win) => { win.setSkipTaskbar(true); win.on('show', () => win.hide()); });

const steps = [];
let finished = false;
const finish = error => {
  if (finished) return;
  finished = true;
  fs.writeFileSync(path.join(artifacts, 'result.json'), JSON.stringify({ success: !error, steps, error: error?.stack, temporaryProfile: root }, null, 2));
  app.exit(error ? 1 : 0);
};
setTimeout(() => finish(new Error('Devices smoke timed out')), 110000);
process.on('unhandledRejection', finish);
const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
const until = async (what, check, ms = 20000) => {
  for (const end = Date.now() + ms; Date.now() < end; await delay(150)) { const value = await Promise.resolve().then(check).catch(() => false); if (value) return value; }
  throw new Error(`Timed out: ${what}`);
};

require('../src/main/main');
app.whenReady().then(run).then(() => finish(), finish);

async function run() {
  const win = await until('the browser window', async () => {
    const w = BrowserWindow.getAllWindows().find(w => w.webContents.getLastWebPreferences().webviewTag);
    return w && await w.webContents.executeJavaScript('Boolean(window.ShiiraBrowser?.sessionRestored && window.ShiiraBrowser.activeTabId)') && w;
  });
  const ui = script => win.webContents.executeJavaScript(`(async () => { const b = window.ShiiraBrowser; ${script} })()`, true);
  await ui('b.finishWelcomeSetup(); b.closeAllPopups();');
  assert.equal(fs.existsSync(path.join(root, 'connect')), false);
  steps.push('old PeerPayload keys removed');

  // Every request Shiira's pages make, to prove what does and does not leave the computer.
  const requested = []; // Without the part after "#", which HTTP never transmits.
  const { session } = require('electron');
  session.fromPartition('persist:main').webRequest.onSendHeaders({ urls: ['*://*/*', 'ws://*/*', 'wss://*/*'] }, details => requested.push(details.url.split('#')[0]));

  const pairDropTabs = () => ui('return b.tabs.filter(t => b.isPairDropTab(t)).length');
  const shiira = async script => webContents.fromId(await ui('return b.tabs.find(t => b.isPairDropTab(t)).webview.getWebContentsId()')).executeJavaScript(script, true);
  const code = "[...document.querySelectorAll('#pair-device-dialog .key')].map(e => e.textContent).join('').replace(/\\D/g, '')";

  // Pair, starting from Settings.
  await ui("b.showSettings('devices'); document.getElementById('devices-pair').click();");
  const pairKey = await until('a pairing code', async () => { const key = await shiira(code); return /^\d{6}$/.test(key) && key !== '000000' && key; });
  steps.push('pairing code shown');
  const phone = new BrowserWindow({ show: false, webPreferences: { partition: 'phone', backgroundThrottling: false } });
  await phone.loadURL(`https://pairdrop.net/?pair_key=${pairKey}`);
  const onPhone = script => phone.webContents.executeJavaScript(script, true);
  await until('the phone to be paired', () => onPhone("document.querySelectorAll('x-peer.type-secret').length === 1"));
  const peerId = await until('Shiira to see the phone', () => shiira("document.querySelector('x-peer.type-secret')?.id"));
  steps.push('paired through pairdrop.net');

  // Only ever the paired device: other people on this network may have PairDrop open too.
  const READY = "Boolean(document.querySelector('x-peer.type-secret input[disabled]'))";
  const PRESS = "document.querySelector('x-peer.type-secret').dispatchEvent(new PointerEvent('pointerdown', { bubbles: true, cancelable: true }))";
  const RECEIVED = "document.querySelector('#receive-text-dialog[show] #text')?.innerText || ''";

  // Shiira -> phone.
  const page = 'https://example.com/article?id=7';
  const send = async () => {
    await ui(`let t = b.tabs.find(t => b.currentTabUrl(t) === ${JSON.stringify(page)}); const id = t ? t.id : b.createTab(${JSON.stringify(page)}); await new Promise(r => setTimeout(r, 2500)); b.sendTabToDevice(id);`);
    assert.equal(await pairDropTabs(), 1, 'the open PairDrop tab is used again');
    await until('PairDrop ready to share', () => shiira(READY));
    await shiira(PRESS);
    await until('the page on the phone', async () => (await onPhone(RECEIVED)).includes(page));
  };
  await send();
  steps.push('page sent to the phone');
  await onPhone("document.querySelector('#receive-text-dialog #close').click()");
  await until('the message to close', async () => await onPhone(RECEIVED) === '');
  await delay(1000);
  await send();
  steps.push('sent again from the same tab');
  const encoded = Buffer.from(page).toString('base64').slice(0, 20);
  const toPairDrop = requested.filter(url => /^(https|wss):\/\/pairdrop\.net/.test(url));
  assert.ok(toPairDrop.length > 0);
  assert.deepEqual(toPairDrop.filter(url => decodeURIComponent(url).includes('example.com') || url.includes(encoded)), []);
  steps.push("the page's address never went to pairdrop.net");

  // Phone -> Shiira: shown with a link, never opened on its own.
  const before = await ui('return b.tabs.length');
  await phone.loadURL('https://pairdrop.net/?base64text=hash#' + Buffer.from('https://example.com/from-phone').toString('base64'));
  await until('the phone ready to share', () => onPhone(READY));
  await onPhone(PRESS);
  await until('the page in Shiira', async () => (await shiira(RECEIVED)).includes('from-phone'));
  assert.equal(await ui('return b.tabs.length'), before);
  await shiira("document.querySelector('#receive-text-dialog #text a').click()");
  await until('the link to open in a tab', () => ui("return b.tabs.some(t => (b.currentTabUrl(t) || '').includes('/from-phone'))"));
  steps.push('page received from the phone, opened on click');

  const rules = await ui(`
    const secret = b.createTab('https://example.com/private', { privateMode: true });
    const refused = b.sendTabToDevice(secret);
    const drop = b.tabs.find(t => b.isPairDropTab(t));
    return { refused, privateAllowed: b.canSendToDevice(b.tabs.find(t => t.id === secret)), itself: b.canSendToDevice(drop), commands: b.getCommandActions().map(a => a.label) };`);
  assert.equal(rules.refused, null);
  assert.equal(rules.privateAllowed, false);
  assert.equal(rules.itself, false);
  assert.ok(rules.commands.includes('Open PairDrop'));
  steps.push('private tabs refused');

  await ui(`localStorage.setItem('shiira-sleep-minutes', '1'); const t = b.tabs.find(t => b.isPairDropTab(t)); t.lastActiveAt = 1; await b.runTabMaintenance();`);
  assert.equal(await ui('return Boolean(b.tabs.find(t => b.isPairDropTab(t))?.webview)'), true);
  steps.push('PairDrop stays awake in the background');

  await ui("b.showSettings('devices'); const i = document.getElementById('devices-server'); i.value = 'file:///C:/x'; document.getElementById('devices-save-server').click();");
  assert.equal(await ui('return b.getPairDropServer()'), 'https://pairdrop.net/');
  await ui("const i = document.getElementById('devices-server'); i.value = '192.168.1.5:3000'; document.getElementById('devices-save-server').click();");
  steps.push(`server setting: ${await ui('return b.getPairDropServer()')}`);
}
