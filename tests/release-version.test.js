const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const read = (file) => JSON.parse(fs.readFileSync(path.join(root, file), 'utf8'));

test('the legacy installer ships with the same version as the browser', () => {
  const version = read('package.json').version;
  assert.match(version, /^\d+\.\d+\.\d+$/);
  assert.equal(read('installer/package.json').version, version);
  assert.equal(read('package-lock.json').version, version);
  const html = fs.readFileSync(path.join(root, 'installer/renderer/index.html'), 'utf8');
  assert.match(html, new RegExp(`id="version-text">v${version.replace(/\./g, '\\.')}<`));
});

test('local Android builds default to the same version as the desktop browser', () => {
  const version = read('package.json').version;
  const gradle = fs.readFileSync(path.join(root, 'android/app/build.gradle.kts'), 'utf8');
  const match = gradle.match(/versionName = .*\?: "([^"]+)"/);
  assert.ok(match, 'versionName default not found in android/app/build.gradle.kts');
  assert.equal(match[1], version);
});
