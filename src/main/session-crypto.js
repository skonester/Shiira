// Encrypts the saved tab session. The key must stay the same between releases:
// up to 0.5.0 it contained the app version, so every update lost the open tabs.
const crypto = require('node:crypto');

const PASSPHRASE = 'Shiira session';
// Releases that wrote version-keyed files, newest first. Do not add new ones.
const VERSION_KEYED = ['0.5.0', '0.4.0', '0.3.9', '0.3.8', '0.3.7', '0.3.6', '0.3.5', '0.3.4', '0.3.3', '0.3.2', '0.3.1', '0.2.6-alpha'];

const deriveKey = passphrase => crypto.pbkdf2Sync(passphrase, 'session-salt-v1', 100000, 32, 'sha256');
let currentKey = null;
const sessionKey = () => (currentKey ||= deriveKey(PASSPHRASE));

function encryptSession(data) {
  const iv = crypto.randomBytes(16);
  const cipher = crypto.createCipheriv('aes-256-gcm', sessionKey(), iv);
  const encrypted = cipher.update(JSON.stringify(data), 'utf8', 'hex') + cipher.final('hex');
  return `${iv.toString('hex')}:${encrypted}:${cipher.getAuthTag().toString('hex')}`;
}

function decryptWith(key, [iv, encrypted, authTag]) {
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, Buffer.from(iv, 'hex'), { authTagLength: 16 });
  decipher.setAuthTag(Buffer.from(authTag, 'hex'));
  return JSON.parse(decipher.update(encrypted, 'hex', 'utf8') + decipher.final('utf8'));
}

// Throws when the file is damaged or no known key opens it.
function decryptSession(text) {
  const parts = String(text).trim().split(':');
  if (parts.length !== 3) throw new Error('Invalid session file');
  const keys = [sessionKey, ...VERSION_KEYED.map(version => () => deriveKey(`Shiira${version}`))];
  for (const key of keys) {
    try { return decryptWith(key(), parts); } catch {}
  }
  throw new Error('The saved session could not be decrypted');
}

module.exports = { encryptSession, decryptSession };
