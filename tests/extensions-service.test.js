const test = require('node:test');
const assert = require('node:assert/strict');
const { describePermissions } = require('../src/main/extensions-service');

test('broad host access is described as all websites', () => {
  assert.deepEqual(
    describePermissions({ host_permissions: ['<all_urls>'], permissions: ['tabs', 'storage'] }),
    ['Read and change everything on all websites', 'See your open tabs and their addresses']
  );
});

test('specific sites are named, with a count for the rest', () => {
  const [line] = describePermissions({
    content_scripts: [{ matches: ['https://*.github.com/*', 'https://example.com/*'] }],
    host_permissions: ['https://a.test/*', 'https://b.test/*']
  });
  assert.equal(line, 'Read and change your data on a.test, b.test, github.com and 1 more sites');
});

test('no special access gives an empty list', () => {
  assert.deepEqual(describePermissions({ permissions: ['storage', 'alarms'] }), []);
  assert.deepEqual(describePermissions(undefined), []);
});

test('wildcard hosts with a path still count as all websites', () => {
  assert.deepEqual(describePermissions({ host_permissions: ['https://*/login*'] }), ['Read and change everything on all websites']);
});

test('an extension cannot add permissions without the user agreeing once', async t => {
  const fs = require('node:fs'), os = require('node:os'), path = require('node:path');
  const ExtensionsService = require('../src/main/extensions-service');
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-extensions-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const service = new ExtensionsService();
  service.extensionsPath = path.join(dir, 'Extensions');
  const asked = [];
  let answer = false;
  service.ask = async prompt => { asked.push(prompt.permissions); return answer; };
  const extension = { id: 'a'.repeat(32), name: 'Test', manifest: { permissions: ['tabs'], optional_permissions: ['history', 'topSites'] } };
  assert.equal(await service.confirmPermissions(extension, { permissions: ['tabs'] }), true, 'already agreed at install');
  assert.equal(asked.length, 0);
  assert.equal(await service.confirmPermissions(extension, { permissions: ['history', 'topSites'], origins: ['<all_urls>'] }), false);
  assert.deepEqual(asked[0], ['Read and change everything on all websites', 'Read and change your browsing history', 'Use “topSites”']);
  answer = true;
  assert.equal(await service.confirmPermissions(extension, { permissions: ['history'] }), true);
  assert.equal(await service.confirmPermissions(extension, { permissions: ['history'] }), true);
  assert.equal(asked.length, 2, 'the answer is remembered');
});
