const test = require('node:test');
const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const Module = require('node:module');

function loadService(context) {
  const updater = Object.assign(new EventEmitter(), {
    checks: 0,
    async checkForUpdates() {
      this.checks++;
      this.emit('checking-for-update');
      this.emit('update-available', { version: '9.9.9' });
      return { updateInfo: { version: '9.9.9' } };
    }
  });
  const handlers = {};
  let updaterLoads = 0;
  const modules = {
    electron: { ipcMain: { handle: (channel, handler) => { handlers[channel] = handler; } } },
    'electron-log': { info() {}, error() {}, transports: { file: {} } }
  };
  const load = Module._load;
  Module._load = function (request, ...rest) {
    if (request === 'electron-updater') { updaterLoads++; return { autoUpdater: updater }; }
    return modules[request] || load.call(this, request, ...rest);
  };
  const file = require.resolve('../src/main/auto-updater');
  delete require.cache[file];
  context.after(() => { Module._load = load; delete require.cache[file]; });
  const sent = [];
  const service = require(file);
  service.initialize({ isDestroyed: () => false, webContents: { send: (_channel, data) => sent.push(data.status) } });
  return { service, updater, handlers, sent, loads: () => updaterLoads };
}

test('startup does not load electron-updater, but the update buttons already work', context => {
  const { handlers, loads } = loadService(context);
  assert.deepEqual(Object.keys(handlers).sort(), ['check-for-updates', 'download-update', 'get-update-status', 'install-update']);
  assert.equal(handlers['get-update-status']().updateAvailable, false);
  assert.equal(loads(), 0);
});

test('the first check sets the updater up before any event, and later checks do not repeat messages', async context => {
  const { service, updater, handlers, sent, loads } = loadService(context);
  await service.checkForUpdates();
  assert.equal(updater.autoDownload, false);
  assert.deepEqual(sent, ['checking-for-update', 'update-available']);
  assert.equal(handlers['get-update-status']().updateInfo.version, '9.9.9');
  assert.equal((await handlers['check-for-updates']()).success, true);
  assert.equal(updater.checks, 2);
  assert.equal(sent.length, 4);
  assert.equal(loads(), 1);
});
