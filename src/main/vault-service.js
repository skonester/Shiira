// Adapted from Silver Browser (github.com/nichin-labs/silver) by Hitroo Labs — Apache License 2.0.
// See THIRD_PARTY_NOTICES/APACHE-2.0.txt. Ghost AI agent not included.
//
// Shiira Vault - Encrypted Safe Folder (arbitrary file storage) with PIN / Touch ID unlock.
// Reuses the OS-keychain-backed encryption key already derived by PasswordService instead of
// deriving a second, separate key (Silver derives its own machine-fingerprint key per vault).

const { createCipheriv, createDecipheriv, randomBytes, scryptSync, timingSafeEqual } = require('crypto');
const { readFileSync, writeFileSync, renameSync, unlinkSync, existsSync, mkdirSync } = require('fs');
const path = require('path');

const ALGORITHM = 'aes-256-gcm';
const MAX_PIN_TRIES = 5;
const PIN_WAIT_MS = 30000;

class VaultService {
  // `keys` comes from MasterKey.load(): { primary, older, complete }.
  constructor(keys, userDataPath) {
    this.keys = keys;
    this.key = keys.primary;
    this.unlockedFor = new WeakSet();
    this.wrongPins = 0;
    this.waitUntil = 0;
    this.vaultDir = path.join(userDataPath, 'vault');
    this.safeDir = path.join(this.vaultDir, 'files');
    this.indexFile = path.join(this.vaultDir, 'safe-index.enc');
    this.pinFile = path.join(this.vaultDir, 'pin.hash');

    this.files = [];
    this.unreadable = false;
    this.loadIndex();
  }

  // --- Lock. Checked here, not only in the window that asks for the PIN. ---

  isUnlocked(owner) { return this.unlockedFor.has(owner); }

  requireUnlocked(owner) {
    if (!this.isUnlocked(owner)) throw new Error('The Safe Folder is locked.');
  }

  // --- AES-256-GCM buffer encryption: [iv(16)][tag(16)][ciphertext] ---

  encryptBuffer(data) {
    const iv = randomBytes(16);
    const cipher = createCipheriv(ALGORITHM, this.key, iv);
    const encrypted = Buffer.concat([cipher.update(data), cipher.final()]);
    const tag = cipher.getAuthTag();
    return Buffer.concat([iv, tag, encrypted]);
  }

  decryptBuffer(data) {
    let failure;
    for (const key of [this.key, ...this.keys.older]) {
      try { return this.decryptWith(key, data); } catch (error) { failure = error; }
    }
    throw failure;
  }

  decryptWith(key, data) {
    const decipher = createDecipheriv(ALGORITHM, key, data.subarray(0, 16), { authTagLength: 16 });
    decipher.setAuthTag(data.subarray(16, 32));
    return Buffer.concat([decipher.update(data.subarray(32)), decipher.final()]);
  }

  // Moves files saved with an older key to the main one. Throws if a file could
  // not be written, so that the older key is kept.
  reencryptOldFiles() {
    if (!this.keys.older.length) return;
    for (const { id } of this.files) {
      const file = path.join(this.safeDir, id);
      if (!existsSync(file)) continue;
      const data = readFileSync(file);
      try { this.decryptWith(this.key, data); continue; } catch { /* Not the main key. */ }
      let plain;
      try { plain = this.decryptBuffer(data); } catch { continue; } // No key opens it.
      this.replaceFile(file, this.encryptBuffer(plain));
    }
    if (!this.unreadable && existsSync(this.indexFile)) this.persistIndex();
  }

  // A crash during the write must not leave half a file.
  replaceFile(file, data) {
    writeFileSync(`${file}.new`, data, { mode: 0o600 });
    renameSync(`${file}.new`, file);
  }

  // --- Safe Folder ---

  addFile(name, data, mimeType) {
    this.requireWritable();
    const id = randomBytes(16).toString('hex');

    if (!existsSync(this.safeDir)) mkdirSync(this.safeDir, { recursive: true, mode: 0o700 });
    const encrypted = this.encryptBuffer(data);
    writeFileSync(path.join(this.safeDir, id), encrypted, { mode: 0o600 });

    const entry = {
      id,
      name,
      mimeType,
      size: data.length,
      createdAt: Date.now()
    };
    this.files.push(entry);
    this.persistIndex();
    return entry;
  }

  getFile(id) {
    const file = this.files.find((f) => f.id === id);
    if (!file) return null;

    const filePath = path.join(this.safeDir, id);
    if (!existsSync(filePath)) return null;

    const encrypted = readFileSync(filePath);
    const data = this.decryptBuffer(encrypted);
    return { data, file };
  }

  list() {
    if (this.unreadable) {
      throw new Error(this.keys.complete
        ? 'The files in your Safe Folder can’t be opened, because this computer no longer has their key. Adding a file starts a new, empty Safe Folder.'
        : 'The Safe Folder is locked, because Shiira could not open this computer’s credential store. Nothing was deleted. Restart Shiira and try again.');
    }
    return this.files.map((f) => ({ ...f }));
  }

  removeFile(id) {
    this.requireWritable();
    if (!this.files.some((f) => f.id === id)) return;
    const filePath = path.join(this.safeDir, id);
    if (existsSync(filePath)) unlinkSync(filePath);
    this.files = this.files.filter((f) => f.id !== id);
    this.persistIndex();
  }

  loadIndex() {
    try {
      if (existsSync(this.indexFile)) {
        const encrypted = readFileSync(this.indexFile);
        const json = this.decryptBuffer(encrypted).toString('utf8');
        this.files = JSON.parse(json);
      }
    } catch (err) {
      console.error('[Vault] Failed to load safe folder index:', err.message);
      this.files = [];
      this.unreadable = true;
    }
  }

  requireWritable() {
    // The right key may come back, so never write over a list it could open.
    if (this.unreadable && !this.keys.complete) this.list();
  }

  persistIndex() {
    this.requireWritable();
    if (!existsSync(this.vaultDir)) mkdirSync(this.vaultDir, { recursive: true, mode: 0o700 });
    if (this.unreadable) {
      renameSync(this.indexFile, path.join(this.vaultDir, `safe-index.unreadable-${Date.now()}.enc`));
      this.unreadable = false;
    }
    this.replaceFile(this.indexFile, this.encryptBuffer(Buffer.from(JSON.stringify(this.files), 'utf8')));
  }

  // --- PIN auth ---

  hasPIN() {
    return existsSync(this.pinFile);
  }

  setupPIN(pin, owner) {
    if (this.hasPIN()) throw new Error('The Safe Folder already has a PIN.');
    if (typeof pin !== 'string' || !pin.trim()) throw new Error('Enter a PIN.');
    if (!existsSync(this.vaultDir)) mkdirSync(this.vaultDir, { recursive: true, mode: 0o700 });
    const salt = randomBytes(32);
    const hash = scryptSync(pin, salt, 64);
    writeFileSync(this.pinFile, Buffer.concat([salt, hash]), { mode: 0o600 });
    this.unlockedFor.add(owner);
  }

  // Unlocks for one window. After five wrong PINs, each new try needs a wait.
  unlockWithPIN(pin, owner) {
    const wait = Math.ceil((this.waitUntil - Date.now()) / 1000);
    if (wait > 0) return { ok: false, wait };
    if (!this.verifyPIN(pin)) {
      if (++this.wrongPins >= MAX_PIN_TRIES) this.waitUntil = Date.now() + PIN_WAIT_MS;
      return { ok: false, wait: 0 };
    }
    this.wrongPins = 0;
    this.unlockedFor.add(owner);
    return { ok: true, wait: 0 };
  }

  verifyPIN(pin) {
    if (typeof pin !== 'string' || !existsSync(this.pinFile)) return false;
    const data = readFileSync(this.pinFile);
    const salt = data.subarray(0, 32);
    const storedHash = data.subarray(32);
    const hash = scryptSync(pin, salt, 64);
    return hash.length === storedHash.length && timingSafeEqual(hash, storedHash);
  }

  // --- Biometric (Touch ID, macOS only) ---

  async tryBiometric(reason, owner) {
    try {
      const { systemPreferences } = require('electron');
      if (typeof systemPreferences.canPromptTouchID !== 'function' || !systemPreferences.canPromptTouchID()) {
        return false;
      }
      await systemPreferences.promptTouchID(reason || 'unlock your Safe Folder');
      this.unlockedFor.add(owner);
      return true;
    } catch (e) {
      // Touch ID unavailable, cancelled, or failed - caller falls back to PIN
      return false;
    }
  }
}

module.exports = VaultService;
