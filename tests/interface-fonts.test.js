const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const renderer = path.join(__dirname, '../src/renderer');
const read = file => fs.readFileSync(path.join(renderer, file), 'utf8');

test('the interface loads its fonts from the app, never from a font server', () => {
  for (const page of ['index.html', 'password-anvil/index.html']) {
    const html = read(page);
    assert.doesNotMatch(html, /fonts\.(googleapis|gstatic)\.com/, page);
    const sheet = html.match(/href="([^"]*fonts\.css)"/);
    assert.ok(sheet, `${page} must load the bundled fonts`);
    assert.ok(fs.existsSync(path.join(renderer, path.dirname(page), sheet[1])), page);
  }
  const files = [...read('fonts.css').matchAll(/url\('([^']+)'\)/g)].map(match => match[1]);
  assert.ok(files.length >= 2);
  for (const file of files) assert.equal(fs.readFileSync(path.join(renderer, file)).toString('latin1', 0, 4), 'wOF2', file);
  for (const name of ['onest', 'jetbrains-mono']) assert.ok(fs.existsSync(path.join(__dirname, `../THIRD_PARTY_NOTICES/${name}-OFL.txt`)), name);
});

test('toolbar buttons do not share an icon', () => {
  const toolbar = read('index.html').match(/<div class="nav-actions">[\s\S]*?<\/div>/)[0];
  const icons = ['bookmark.svg', ...[...toolbar.matchAll(/ui-icons\/([\w-]+\.svg)/g)].map(match => match[1])];
  assert.equal(new Set(icons).size, icons.length, icons.join(', '));
});
