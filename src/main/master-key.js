// The key that encrypts saved passwords and the Safe Folder. It lives in the
// operating system's credential store, or in a file where there is no store.
//
// A second key must never be made while something is still encrypted with the
// first one: that data could not be read again.
const crypto = require('crypto');
const fs = require('fs');

const SERVICE = 'Shiira Browser';
const ACCOUNT = 'master-encryption-key';
const KEY_BYTES = 32;

class KeyUnavailableError extends Error {
  constructor(message, missing = false) { super(message); this.name = 'KeyUnavailableError'; this.missing = missing; }
}

class MasterKey {
  constructor({ keychain, file, retryDelay = 250 }) {
    this.keychain = keychain;
    this.file = file;
    this.retryDelay = retryDelay;
  }

  // Returns { primary, older, complete }. `older` holds a key left behind by a
  // session that could not open the credential store. `complete` is false when
  // the store is still unavailable, so another key may exist.
  async load({ hasData, replaceMissing = false }) {
    let stored;
    try {
      stored = await this.read();
    } catch (error) {
      const fileKey = this.readFile();
      if (fileKey) return { primary: fileKey, older: [], complete: false };
      if (hasData) throw new KeyUnavailableError('Shiira could not open this computer’s credential store, so saved passwords and the Safe Folder are locked. Nothing was deleted. Try again, or restart Shiira.');
      return { primary: this.writeFile(crypto.randomBytes(KEY_BYTES)), older: [], complete: false };
    }

    const fileKey = this.readFile();
    if (stored) {
      const primary = Buffer.from(stored, 'hex');
      if (primary.length !== KEY_BYTES) throw new KeyUnavailableError('The key for your saved passwords is damaged in this computer’s credential store.');
      return { primary, older: fileKey && !fileKey.equals(primary) ? [fileKey] : [], complete: true };
    }

    if (fileKey) return { primary: fileKey, older: [], complete: await this.write(fileKey) };
    // Some systems report a locked store as an empty one.
    if (hasData && !replaceMissing) throw new KeyUnavailableError('The key for your saved passwords is missing from this computer’s credential store. If the store is locked, unlock it and restart Shiira. If the key is gone, use Delete all passwords to start again.', true);
    const primary = crypto.randomBytes(KEY_BYTES);
    const complete = await this.write(primary);
    if (!complete) this.writeFile(primary);
    return { primary, older: [], complete };
  }

  async read() {
    let failure;
    for (let attempt = 0; attempt < 3; attempt++) {
      if (attempt) await new Promise(resolve => setTimeout(resolve, this.retryDelay));
      try { return await this.keychain.getPassword(SERVICE, ACCOUNT); } catch (error) { failure = error; }
    }
    throw failure;
  }

  // True only once the store gives the same key back.
  async write(key) {
    try {
      await this.keychain.setPassword(SERVICE, ACCOUNT, key.toString('hex'));
      return await this.keychain.getPassword(SERVICE, ACCOUNT) === key.toString('hex');
    } catch { return false; }
  }

  readFile() {
    try {
      const key = fs.readFileSync(this.file);
      return key.length === KEY_BYTES ? key : null;
    } catch { return null; }
  }

  writeFile(key) {
    fs.writeFileSync(this.file, key, { mode: 0o600 });
    return key;
  }

  // Call once nothing on disk needs the file's key any more.
  removeFile() { fs.rmSync(this.file, { force: true }); }
}

module.exports = { MasterKey, KeyUnavailableError };
