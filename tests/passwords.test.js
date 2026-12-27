const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { randomBytes } = require('node:crypto');
const { matchSite } = require('../src/main/site-match');
const PasswordService = require('../src/main/password-service');
const VaultService = require('../src/main/vault-service');

const services = new Map();
const temp = t => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-passwords-'));
  services.set(dir, []);
  // Windows cannot delete a database that is still open.
  t.after(() => { services.get(dir).forEach(s => s.close()); fs.rmSync(dir, { recursive: true, force: true, maxRetries: 5 }); });
  return dir;
};
const create = (dir, store) => {
  const service = new PasswordService({ dir, keychain: store, retryDelay: 1 });
  services.get(dir).push(service);
  return service;
};
const keychain = (key = null) => ({
  key, down: false,
  async getPassword() { if (this.down) throw new Error('store is locked'); return this.key; },
  async setPassword(_s, _a, value) { if (this.down) throw new Error('store is locked'); this.key = value; }
});
const open = async (dir, store) => {
  const service = create(dir, store);
  await service.initialize();
  return service;
};
const save = (service, url, username = 'me', password = 'secret') => Number(service.addPassword(url, username, password));

test('a login is offered only to its own site', () => {
  const offered = [
    ['https://apple.com', 'https://apple.com/login'], ['https://apple.com', 'https://appleid.apple.com'],
    ['https://www.amazon.co.uk', 'https://amazon.co.uk'], ['example.com', 'https://example.com'],
    ['http://example.com', 'https://example.com'], ['http://localhost:3000', 'http://localhost:3000/a'],
    ['192.168.1.1', 'http://192.168.1.1/'], ['https://me.github.io', 'https://me.github.io/x']
  ];
  const refused = [
    ['https://apple.com', 'https://apple.phish.xyz'], ['https://mybank.com', 'https://bank.com'],
    ['https://bank.com', 'https://mybank.com'], ['https://apple.com', 'https://t.co'], ['https://apple.com', 'https://apple.org'],
    ['https://apple.com', 'https://apple.com.evil.net'], ['https://apple.com', 'https://evil.net/?apple.com'],
    ['https://apple.com', 'https://apple.com@evil.net'], ['https://a.co.uk', 'https://b.co.uk'],
    ['https://me.github.io', 'https://you.github.io'], ['https://example.com', 'http://example.com'],
    ['example.com', 'http://example.com'], ['http://localhost:3000', 'http://localhost:4000'],
    ['http://192.168.1.1', 'http://192.168.1.2'], ['http://nas.local', 'http://tv.local'],
    ['https://apple.com', 'file:///C:/apple.com'], ['https://apple.com', 'about:blank'], ['https://apple.com', 'null'], ['', 'https://apple.com']
  ];
  for (const [saved, page] of offered) assert.ok(matchSite(saved, page), `${saved} on ${page}`);
  for (const [saved, page] of refused) assert.equal(matchSite(saved, page), null, `${saved} on ${page}`);
});

test('suggestions and the list never contain passwords', async t => {
  const service = await open(temp(t), keychain());
  const id = save(service, 'https://shop.example.com', 'sub', 'secret-1');
  save(service, 'https://example.com', 'main', 'secret-2');
  save(service, 'https://other.net', 'other', 'secret-3');
  const suggestions = service.suggestionsFor('https://example.com');
  assert.deepEqual(suggestions.map(s => s.username), ['main', 'sub'], 'the exact site comes first');
  assert.doesNotMatch(JSON.stringify([suggestions, service.list()]), /secret/);
  assert.deepEqual(service.loginFor(id, 'https://example.com'), { username: 'sub', password: 'secret-1' });
  assert.equal(service.loginFor(id, 'https://other.net'), null, 'the site is checked again before filling');
  assert.equal(service.get(id), 'secret-1');
});

test('deleting every password keeps the Safe Folder', async t => {
  const dir = temp(t), store = keychain();
  const service = await open(dir, store);
  save(service, 'https://example.com');
  const file = new VaultService(service.keys, dir).addFile('tax.txt', Buffer.from('hello'), 'text/plain');
  await service.deleteAll();
  assert.equal(service.list().length, 0);
  service.close();
  const again = await open(dir, store);
  assert.equal(new VaultService(again.keys, dir).getFile(file.id).data.toString(), 'hello');
  save(again, 'https://example.com');
});

test('a credential store failure never makes a second key', async t => {
  const dir = temp(t), store = keychain();
  const first = await open(dir, store);
  const id = save(first, 'https://example.com', 'me', 'original');
  const key = store.key;
  first.close();

  store.down = true;
  const locked = create(dir, store);
  await assert.rejects(locked.initialize(), /credential store/);
  assert.equal(locked.list().length, 1, 'the list still loads');
  assert.throws(() => save(locked, 'https://new.example'), /locked/);
  assert.throws(() => locked.importSelected([{ url: 'https://a.example', username: 'a', password: 'b' }]), /locked/);
  assert.ok(!fs.existsSync(path.join(dir, 'password.key')));

  store.down = false;
  await locked.loadKey();
  assert.equal(locked.get(id), 'original', 'works again without a restart');
  assert.equal(store.key, key);
});

test('a key missing from the store is not replaced while data needs it', async t => {
  const dir = temp(t), store = keychain();
  const first = await open(dir, store);
  save(first, 'https://example.com');
  first.close();
  store.key = null;
  const service = create(dir, store);
  await assert.rejects(service.initialize(), /missing/);
  assert.equal(store.key, null);
  await service.deleteAll();
  assert.match(store.key, /^[0-9a-f]{64}$/);
  save(service, 'https://example.com');
});

test('entries saved with 1.1.0’s second key are recovered', async t => {
  const dir = temp(t), store = keychain(randomBytes(32).toString('hex'));
  const main = await open(dir, store);
  const a = save(main, 'https://a.example', 'a', 'from-main');
  const mainKeys = main.keys, second = randomBytes(32);
  main.keys = { primary: second, older: [], complete: false };
  const b = save(main, 'https://b.example', 'b', 'from-second');
  main.db.prepare("INSERT INTO passwords (url, username, password, created_at, updated_at) VALUES ('https://c.example','c','00:00:00',1,1)").run();
  const vault = new VaultService(main.keys, dir);
  const file = vault.addFile('note.txt', Buffer.from('from second'), 'text/plain');
  main.close();
  fs.writeFileSync(path.join(dir, 'password.key'), second);

  const service = await open(dir, store);
  assert.equal(service.get(a), 'from-main');
  assert.equal(service.get(b), 'from-second');
  assert.equal(service.list().length, 3, 'one damaged entry does not hide the rest');
  assert.throws(() => service.get(b + 1), /can’t be read/);
  new VaultService(service.keys, dir).reencryptOldFiles();
  service.masterKey.removeFile();
  service.close();

  const after = await open(dir, store);
  assert.deepEqual(after.keys.older, []);
  assert.deepEqual(after.keys.primary, mainKeys.primary);
  assert.equal(after.get(b), 'from-second');
  assert.equal(new VaultService(after.keys, dir).getFile(file.id).data.toString(), 'from second');
});

test('a computer without a credential store uses the key file', async t => {
  const dir = temp(t), store = keychain();
  store.down = true;
  const service = await open(dir, store);
  const id = save(service, 'https://example.com');
  service.close();
  assert.equal((await open(dir, store)).get(id), 'secret');
});

test('the Safe Folder checks its PIN and lock itself', t => {
  const keys = { primary: randomBytes(32), older: [], complete: true };
  const vault = new VaultService(keys, temp(t));
  const win = {}, other = {};
  vault.setupPIN('1234', win);
  assert.ok(vault.isUnlocked(win));
  assert.throws(() => vault.requireUnlocked(other), /locked/);
  assert.throws(() => vault.setupPIN('9999', other), /already has a PIN/);
  for (let i = 0; i < 5; i++) assert.equal(vault.unlockWithPIN('0000', other).ok, false);
  assert.ok(vault.unlockWithPIN('1234', other).wait > 0, 'too many tries needs a wait, even with the right PIN');
  vault.waitUntil = 0;
  assert.ok(vault.unlockWithPIN('1234', other).ok);
  vault.requireUnlocked(other);
});

test('a Safe Folder list that cannot be opened is never overwritten', t => {
  const dir = temp(t), right = { primary: randomBytes(32), older: [], complete: true };
  const file = new VaultService(right, dir).addFile('a.txt', Buffer.from('a'), 'text/plain');
  const locked = new VaultService({ primary: randomBytes(32), older: [], complete: false }, dir);
  assert.throws(() => locked.list(), /Nothing was deleted/);
  assert.throws(() => locked.addFile('b.txt', Buffer.from('b'), 'text/plain'), /Nothing was deleted/);
  assert.equal(new VaultService(right, dir).getFile(file.id).data.toString(), 'a');
  const lost = new VaultService({ primary: randomBytes(32), older: [], complete: true }, dir);
  lost.addFile('b.txt', Buffer.from('b'), 'text/plain');
  assert.equal(lost.list().length, 1);
  assert.ok(fs.readdirSync(path.join(dir, 'vault')).some(name => name.startsWith('safe-index.unreadable-')));
});
