const test = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const { encryptSession, decryptSession } = require('../src/main/session-crypto');

const session = { tabs: [{ url: 'https://example.com/ä', title: 'Beispiel' }], timestamp: 1 };

// How releases up to 0.5.0 wrote session.dat.
function writtenBy(version) {
  const key = crypto.pbkdf2Sync('Shiira' + version, 'session-salt-v1', 100000, 32, 'sha256');
  const iv = crypto.randomBytes(16);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  let encrypted = cipher.update(JSON.stringify(session), 'utf8', 'hex');
  encrypted += cipher.final('hex');
  return iv.toString('hex') + ':' + encrypted + ':' + cipher.getAuthTag().toString('hex');
}

test('open tabs survive an update from every earlier release', () => {
  for (const version of ['0.5.0', '0.4.0', '0.3.9', '0.3.3', '0.2.6-alpha']) assert.deepEqual(decryptSession(writtenBy(version)), session, version);
});

test('new session files do not depend on the app version', () => {
  const saved = encryptSession(session);
  assert.doesNotMatch(saved, /example/);
  assert.deepEqual(decryptSession(saved), session);
  delete require.cache[require.resolve('../src/main/session-crypto')];
  assert.deepEqual(require('../src/main/session-crypto').decryptSession(saved), session);
});

test('damaged or altered session files are rejected', () => {
  const [iv, body, tag] = encryptSession(session).split(':');
  const flipped = (parseInt(body[0], 16) ^ 1).toString(16) + body.slice(1);
  for (const text of ['', 'abc', `${iv}:${flipped}:${tag}`, `${iv}:${body}:${tag.slice(0, 8)}`]) assert.throws(() => decryptSession(text));
});
