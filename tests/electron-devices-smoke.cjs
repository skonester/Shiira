// Settings > Devices end to end in real Electron: turn Devices on, pair a second
// device (a link-share node standing in for the phone) through the pairing link
// shown in Settings, then send pages both ways. Uses a local mailbox and a
// disposable profile; nothing reaches the hosted PeerPayload mailbox.
const { app, BrowserWindow } = require('electron');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const http = require('node:http');
const { randomBytes } = require('node:crypto');

const root = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-electron-devices-'));
const artifacts = path.resolve(__dirname, '../tmp/devices-smoke');
fs.mkdirSync(artifacts, { recursive: true });
app.setPath('userData', path.join(root, 'profile'));
app.setPath('sessionData', path.join(root, 'profile'));
app.on('browser-window-created', (_event, win) => { win.setSkipTaskbar(true); win.on('show', () => win.hide()); });
require('../src/main/password-service').prototype.initializeEncryption = async function () { this.encryptionKey = randomBytes(32); };

// Point every link-share node at the local mailbox before main.js loads it.
const linkShare = require('../src/main/connect/link-share-node');
const { createMailbox } = require('./fixtures/peerpayload-mailbox/server');
const mailbox = createMailbox({ log: { warn() {}, info() {}, error() {} } });
let mailboxUrl = null;
const realCreateNode = linkShare.createLinkShareNode;
linkShare.createLinkShareNode = options => realCreateNode({ ...options, mailboxUrl });

const page = http.createServer((_request, response) => {
  response.setHeader('content-type', 'text/html');
  response.end('<!doctype html><title>Devices fixture</title><p>Page to send</p>');
});

const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
const steps = [];
let finished = false;
let phone = null;

async function finish(error) {
  if (finished) return;
  finished = true;
  clearTimeout(deadline);
  phone?.stop();
  await mailbox.close().catch(() => {});
  page.close();
  fs.writeFileSync(path.join(artifacts, 'result.json'), JSON.stringify({ success: !error, steps, error: error?.stack, temporaryProfile: root }, null, 2));
  app.exit(error ? 1 : 0);
}
const deadline = setTimeout(() => void finish(new Error('Devices smoke timed out')), 50000);

async function waitFor(win, expression, label) {
  for (let n = 0; n < 200; n++) {
    if (await win.webContents.executeJavaScript(expression).catch(() => false)) return;
    await delay(50);
  }
  throw new Error(`Timed out waiting for ${label}: ${expression}`);
}
async function until(check, label) {
  for (let n = 0; n < 200; n++) {
    if (await check()) return;
    await delay(50);
  }
  throw new Error(`Timed out waiting for ${label}`);
}
async function click(win, id) {
  const point = await win.webContents.executeJavaScript(`(() => {
    const element = document.getElementById(${JSON.stringify(id)});
    element.scrollIntoView({ block: 'center' });
    const rect = element.getBoundingClientRect();
    const x = Math.round(rect.left + rect.width / 2), y = Math.round(rect.top + rect.height / 2);
    if (!element.contains(document.elementFromPoint(x, y))) throw new Error('Control is covered: ${id}');
    return { x, y };
  })()`);
  win.webContents.sendInputEvent({ type: 'mouseDown', button: 'left', clickCount: 1, ...point });
  win.webContents.sendInputEvent({ type: 'mouseUp', button: 'left', clickCount: 1, ...point });
  await delay(50);
}

(async () => {
  mailboxUrl = `http://127.0.0.1:${await mailbox.listen(0, '127.0.0.1')}`;
  await new Promise(resolve => page.listen(0, '127.0.0.1', resolve));
  const pageUrl = `http://127.0.0.1:${page.address().port}/article`;
  require('../src/main/main');
  await app.whenReady();
  try {
    let win;
    for (let n = 0; n < 150; n++) {
      win = BrowserWindow.getAllWindows().find(w => w.webContents.getLastWebPreferences().webviewTag);
      if (win && await win.webContents.executeJavaScript('Boolean(window.ShiiraBrowser?.spacesLoaded && window.ShiiraBrowser.activeTabId)').catch(() => false)) break;
      await delay(100);
    }
    assert.ok(win, 'browser window');
    win.focus();

    // Off by default: no identity files until the user turns it on.
    await win.webContents.executeJavaScript(`(() => { const b = window.ShiiraBrowser; b.finishWelcomeSetup?.(); b.showSettings('devices'); })()`);
    await waitFor(win, `!document.getElementById('devices-off').classList.contains('hidden')`, 'off state');
    assert.equal(fs.existsSync(path.join(root, 'profile', 'connect', 'cert.pem')), false);
    steps.push('off by default');

    await win.webContents.executeJavaScript(`document.getElementById('devices-name').value = 'Smoke Desktop'`);
    await click(win, 'devices-enable');
    await waitFor(win, `document.getElementById('devices-self').textContent === 'Smoke Desktop · Connected'`, 'connected');
    steps.push('turned on and connected');

    await click(win, 'devices-invite');
    await waitFor(win, `document.getElementById('devices-invite-link').value.startsWith('peerpayload://pair#')`, 'invite');
    const invite = await win.webContents.executeJavaScript(`({ link: document.getElementById('devices-invite-link').value, qr: Boolean(document.querySelector('#devices-qr svg path')) })`);
    assert.ok(invite.qr, 'QR code drawn');
    steps.push('pairing code shown');

    phone = linkShare.createLinkShareNode({ dir: path.join(root, 'phone') });
    const phoneLinks = [];
    phone.on('link', link => phoneLinks.push(link));
    phone.setup('Smoke Phone');
    await phone.addContact(invite.link);
    await waitFor(win, `[...document.querySelectorAll('#devices-list .devices-row')].some(r => r.textContent.includes('Smoke Phone') && r.textContent.includes('Paired'))`, 'paired in settings');
    await until(() => phone.contacts().some(c => c.status === 'paired'), 'phone paired');
    const codes = await win.webContents.executeJavaScript(`document.querySelector('#devices-list code').textContent`);
    assert.equal(codes, phone.contacts()[0].safetyCode, 'both sides show the same safety code');
    steps.push('paired with matching safety codes');

    // Phone -> desktop: a prompt, never an automatic open.
    const desktopFp = phone.contacts()[0].fp;
    const tabsBefore = await win.webContents.executeJavaScript('window.ShiiraBrowser.tabs.length');
    await phone.sendLink(desktopFp, { url: 'https://example.com/from-phone', title: 'From the phone' });
    await waitFor(win, `!document.getElementById('confirmation-modal').classList.contains('hidden') && document.getElementById('confirmation-modal-message').textContent.includes('https://example.com/from-phone')`, 'incoming prompt');
    assert.equal(await win.webContents.executeJavaScript('window.ShiiraBrowser.tabs.length'), tabsBefore, 'nothing opened before the click');
    const promptTitle = await win.webContents.executeJavaScript(`document.getElementById('confirmation-modal-title').textContent`);
    assert.equal(promptTitle, 'Smoke Phone sent you a page');
    await win.webContents.executeJavaScript(`document.getElementById('confirmation-modal-confirm').click()`);
    await waitFor(win, `window.ShiiraBrowser.tabs.some(t => (t.url || '').startsWith('https://example.com/from-phone'))`, 'opened tab');
    assert.deepEqual(await win.webContents.executeJavaScript('window.shiiraAPI.devices.pendingLinks()'), []);
    steps.push('incoming page prompted, then opened');

    // Desktop -> phone from the tab menu actions; private tabs offer no targets.
    const sent = await win.webContents.executeJavaScript(`(async () => {
      const b = window.ShiiraBrowser; b.hideSettings();
      const id = b.createTab(${JSON.stringify(pageUrl)});
      const tab = b.tabs.find(t => t.id === id);
      for (let n = 0; n < 100 && !/^http/.test(b.currentTabUrl(tab) || ''); n++) await new Promise(r => setTimeout(r, 50));
      const targets = b.deviceTargetsFor(tab).map(d => d.name);
      const privateId = b.createTab(${JSON.stringify(pageUrl)}, { privateMode: true });
      const privateTargets = b.deviceTargetsFor(b.tabs.find(t => t.id === privateId)).length;
      await b.sendTabToDevice(b.deviceTargetsFor(tab)[0].fp, id);
      await b.sendTabToDevice(b.devicesSnapshot.devices[0].fp, privateId);
      return { targets, privateTargets, commands: b.getCommandActions().map(a => a.label).filter(l => /Send Tab to|Devices/.test(l)) };
    })()`);
    assert.deepEqual(sent.targets, ['Smoke Phone']);
    assert.equal(sent.privateTargets, 0);
    assert.ok(sent.commands.includes('Devices…'));
    await until(() => phoneLinks.length === 1, 'phone receives the page');
    await delay(500);
    assert.equal(phoneLinks.length, 1, 'the private tab was not sent');
    assert.equal(phoneLinks[0].url, pageUrl);
    assert.equal(phoneLinks[0].from.name, 'Smoke Desktop');
    steps.push('sent a page to the phone; private tab refused');

    // Turning off stops the mailbox connection; the pairing is kept.
    await win.webContents.executeJavaScript(`window.ShiiraBrowser.showSettings('devices')`);
    await click(win, 'devices-disable');
    await waitFor(win, `!document.getElementById('confirmation-modal').classList.contains('hidden')`, 'turn off confirmation');
    await win.webContents.executeJavaScript(`document.getElementById('confirmation-modal-confirm').click()`);
    await waitFor(win, `!document.getElementById('devices-off').classList.contains('hidden')`, 'off again');
    const off = await win.webContents.executeJavaScript('window.shiiraAPI.devices.get()');
    assert.equal(off.enabled, false);
    assert.equal(off.connected, false);
    steps.push('turned off');
    await finish();
  } catch (error) { await finish(error); }
})().catch(finish);
