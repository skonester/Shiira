// One start of the app for run-session-smoke.cjs: open tabs must survive quitting and crashing.
const { app, BrowserWindow } = require('electron');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = process.env.SHIIRA_SESSION_PROFILE;
const step = process.env.SHIIRA_SESSION_STEP;
if (!root) throw new Error('run this with npm run test:session:electron');
app.setPath('userData', root);
app.setPath('sessionData', root);
app.on('browser-window-created', (_event, win) => { win.setSkipTaskbar(true); win.on('show', () => win.hide()); });
const write = value => fs.writeFileSync(path.join(root, `result-${step}.json`), JSON.stringify(value));
let closing = false; // Pages cut off while the app closes reject whatever was still running in them.
const fail = error => { if (closing) return; write({ error: error.stack || String(error) }); app.exit(1); };
setTimeout(() => fail(new Error('Timed out')), 80000);
process.on('unhandledRejection', fail);
const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
const page = name => `data:text/html,<title>${name}</title>${name}`;

const ui = (win, script) => win.webContents.executeJavaScript(`(async () => { const b = window.ShiiraBrowser; ${script} })()`, true);
const browsers = () => BrowserWindow.getAllWindows().filter(w => !w.isDestroyed() && w.webContents.getLastWebPreferences().webviewTag);
async function ready(count) {
  for (let i = 0; i < 300; i++) {
    const list = browsers();
    if (list.length === count && (await Promise.all(list.map(w => ui(w, 'return Boolean(b?.sessionRestored && b.activeTabId)').catch(() => false)))).every(Boolean)) return list;
    await delay(100);
  }
  throw new Error(`Expected ${count} windows, found ${browsers().length}`);
}
const names = win => ui(win, "return b.tabs.filter(t => !t.isHome).map(t => (t.pendingUrl || t.url).split('title>')[1].slice(0, 2)).sort().join()");
const everything = async list => (await Promise.all(list.map(names))).sort();
const active = win => ui(win, "const t = b.tabs.find(t => t.id === b.activeTabId); return t.isHome ? 'home' : (t.pendingUrl || t.url).split('title>')[1].slice(0, 2)");
const open = async (win, ...list) => { for (const name of list) await ui(win, `b.createTab(${JSON.stringify(page(name))})`); };
const kill = () => process.kill(process.pid, 'SIGKILL');

require('../src/main/main');
app.whenReady().then(async () => {
  const expected = { 'fill-and-quit': [''], 'kill-after-restore': ['a1,a2,a3', 'b1,b2'], 'open-tab-and-kill': ['a1,a2,a3', 'b1,b2'],
    'close-both': ['a1,a2,a3,a4', 'b1,b2'], 'close-one-then-other': ['a1,a2,a3,a4', 'b1,b2'], 'turn-off': ['a1,a2,a3,a4'], 'expect-nothing': [''] }[step];
  let list = await ready(expected.length);
  await delay(300);
  const windows = await everything(list);
  assert.deepEqual(windows, expected);
  if (expected.length === 2) assert.deepEqual((await Promise.all(list.map(active))).map(name => name[0]).sort(), ['a', 'b'], 'each window shows one of its own tabs');
  const pass = () => { write({ windows }); closing = true; };
  let first = list[0], second;
  for (const win of list) if ((await names(win)).startsWith('a')) first = win; else second = win;

  if (step === 'fill-and-quit') {
    await ui(first, 'b.finishWelcomeSetup(); b.closeAllPopups();');
    await open(first, 'a1', 'a2', 'a3');
    await ui(first, `const id = b.createTab(${JSON.stringify(page('p1'))}, { privateMode: true })`);
    await ui(first, 'await window.shiiraAPI.createNewWindow()');
    list = await ready(2);
    second = list.find(win => win !== first);
    assert.equal(await names(second), '', 'a new window starts empty');
    await open(second, 'b1', 'b2');
    pass(); app.quit();
  } else if (step === 'kill-after-restore') {
    pass(); kill();
  } else if (step === 'open-tab-and-kill') {
    await open(first, 'a4');
    await delay(2000);
    pass(); kill();
  } else if (step === 'close-both') {
    pass();
    for (const win of [second, first]) win.close();
  } else if (step === 'close-one-then-other') {
    second.close();
    await delay(11000);
    assert.equal(browsers().length, 1);
    pass(); first.close();
  } else if (step === 'turn-off') {
    await ui(first, "localStorage.setItem('shiira-restore-session', 'false'); await window.shiiraAPI.session.clear();");
    pass(); first.close();
  } else { pass(); app.exit(0); }
}).catch(fail);
