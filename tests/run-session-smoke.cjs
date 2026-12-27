// Starts the real app several times on one throwaway profile, ending it in different ways.
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const root = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-electron-session-'));
fs.writeFileSync(path.join(root, 'browser-settings.json'), JSON.stringify({ autoCheckUpdates: false }));
// Each start checks what came back, then ends the app as its name says.
const steps = ['fill-and-quit', 'kill-after-restore', 'open-tab-and-kill', 'close-both', 'close-one-then-other', 'turn-off', 'expect-nothing'];
let failed = false;
for (const step of steps) {
  const env = { ...process.env, SHIIRA_SESSION_PROFILE: root, SHIIRA_SESSION_STEP: step };
  delete env.ELECTRON_RUN_AS_NODE;
  const resultFile = path.join(root, `result-${step}.json`);
  const child = spawnSync(require('electron'), ['-r', path.join(__dirname, 'fake-keychain.cjs'), path.join(__dirname, 'electron-session-smoke.cjs')],
    { env, encoding: 'utf8', windowsHide: true, timeout: 90000 });
  const result = fs.existsSync(resultFile) ? JSON.parse(fs.readFileSync(resultFile, 'utf8')) : { error: 'no result' };
  if (child.error) result.error ||= child.error.message;
  console.log(result.error ? 'FAIL' : 'ok  ', step, JSON.stringify(result.error || result.windows));
  if (result.error) { console.log((child.stdout + child.stderr).slice(-3000)); failed = true; break; }
}
try { fs.rmSync(root, { recursive: true, force: true, maxRetries: 5, retryDelay: 300 }); } catch { /* Windows may still hold a file */ }
process.exit(failed ? 1 : 0);
