const { app } = require('electron');
const Database = require('better-sqlite3');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { MasterKey } = require('./master-key');
const { matchSite, siteLabel } = require('./site-match');

const UNREADABLE = 'This password can’t be read, because it was saved with a key this computer no longer has. Edit it to enter the password again, or delete it.';

class PasswordService {
    constructor({ dir, keychain, retryDelay } = {}) {
        this.dir = dir || null;
        this.keychain = keychain || null;
        this.retryDelay = retryDelay;
        this.db = null;
        this.keys = null;
        this.loadingKey = null;
    }

    async initialize() {
        if (!this.dir) this.dir = app.getPath('userData');
        if (!this.keychain) this.keychain = require('keytar');
        this.masterKey = new MasterKey({ keychain: this.keychain, file: path.join(this.dir, 'password.key'), retryDelay: this.retryDelay });
        if (!this.db) {
            this.db = new Database(path.join(this.dir, 'passwords.db'));
            this.db.pragma('secure_delete = ON');
            this.db.exec(`
                CREATE TABLE IF NOT EXISTS passwords (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    url TEXT NOT NULL,
                    username TEXT NOT NULL,
                    password TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                );
            
                CREATE INDEX IF NOT EXISTS idx_passwords_url ON passwords(url);
            `);
        }
        await this.loadKey();
    }

    // The credential store can fail for a moment. Nothing is written until the
    // right key is available. Until then, each later use tries again.
    loadKey({ replaceMissing = false } = {}) {
        if (this.keys) return Promise.resolve(this.keys);
        this.loadingKey ||= (async () => {
            const hasPasswords = this.db.prepare('SELECT COUNT(*) AS count FROM passwords').get().count > 0;
            const hasFiles = fs.existsSync(path.join(this.dir, 'vault', 'safe-index.enc'));
            this.keys = await this.masterKey.load({ hasData: hasPasswords || hasFiles, replaceMissing });
            this.reencryptOldEntries();
            return this.keys;
        })().finally(() => { this.loadingKey = null; });
        return this.loadingKey;
    }

    // Version 1.1.0 and earlier made a second key if the store failed once.
    // Move anything saved with it back to the main key.
    reencryptOldEntries() {
        if (!this.keys.older.length) return;
        const update = this.db.prepare('UPDATE passwords SET password = ? WHERE id = ?');
        this.db.transaction(() => {
            for (const row of this.db.prepare('SELECT id, password FROM passwords').all()) {
                if (this.tryDecrypt(row.password, this.keys.primary) !== null) continue;
                const text = this.keys.older.map(key => this.tryDecrypt(row.password, key)).find(value => value !== null);
                if (text !== undefined) update.run(this.encrypt(text), row.id);
            }
        })();
    }

    requireKey() {
        if (!this.keys) throw new Error('Saved passwords are locked. Restart Shiira and try again.');
        return this.keys;
    }

    encrypt(text) {
        const iv = crypto.randomBytes(16);
        const cipher = crypto.createCipheriv('aes-256-gcm', this.requireKey().primary, iv);
        let encrypted = cipher.update(text, 'utf8', 'hex');
        encrypted += cipher.final('hex');
        const authTag = cipher.getAuthTag().toString('hex');
        return iv.toString('hex') + ':' + encrypted + ':' + authTag;
    }

    tryDecrypt(text, key) {
        try {
            const [iv, encrypted, authTag, extra] = text.split(':');
            if (authTag === undefined || extra !== undefined) return null;
            const decipher = crypto.createDecipheriv('aes-256-gcm', key, Buffer.from(iv, 'hex'), { authTagLength: 16 });
            decipher.setAuthTag(Buffer.from(authTag, 'hex'));
            return decipher.update(encrypted, 'hex', 'utf8') + decipher.final('utf8');
        } catch { return null; }
    }

    decrypt(text) {
        const { primary, older } = this.requireKey();
        for (const key of [primary, ...older]) {
            const value = this.tryDecrypt(text, key);
            if (value !== null) return value;
        }
        throw new Error(UNREADABLE);
    }

    addPassword(url, username, password) {
        const encryptedPassword = this.encrypt(password);
        const now = Date.now();
        
        const stmt = this.db.prepare(`
            INSERT INTO passwords (url, username, password, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?)
        `);
        
        const result = stmt.run(url, username, encryptedPassword, now, now);
        return result.lastInsertRowid;
    }

    updatePassword(id, url, username, password) {
        const encryptedPassword = this.encrypt(password);
        const now = Date.now();
        
        const stmt = this.db.prepare(`
            UPDATE passwords
            SET url = ?, username = ?, password = ?, updated_at = ?
            WHERE id = ?
        `);
        
        stmt.run(url, username, encryptedPassword, now, id);
    }

    deletePassword(id) {
        const stmt = this.db.prepare('DELETE FROM passwords WHERE id = ?');
        stmt.run(id);
    }

    // Deletes the passwords only. The key stays: the Safe Folder uses it too.
    async deleteAll() {
        this.db.prepare('DELETE FROM passwords').run();
        // With the passwords gone, a key that no longer exists can be replaced.
        if (!this.keys) await this.loadKey({ replaceMissing: true }).catch(() => {});
    }

    // Logins for a page, without the passwords. The closest match comes first.
    suggestionsFor(pageUrl) {
        return this.db.prepare('SELECT id, url, username FROM passwords ORDER BY updated_at DESC').all()
            .map(row => ({ id: row.id, username: row.username, site: siteLabel(row.url), match: matchSite(row.url, pageUrl) }))
            .filter(row => row.match)
            .sort((a, b) => (b.match === 'exact') - (a.match === 'exact'))
            .map(({ match, ...row }) => row);
    }

    // The login itself, only if it belongs to the page.
    loginFor(id, pageUrl) {
        const row = this.db.prepare('SELECT url, username, password FROM passwords WHERE id = ?').get(id);
        if (!row || !matchSite(row.url, pageUrl)) return null;
        return { username: row.username, password: this.decrypt(row.password) };
    }

    // For the password list. Entries that cannot be decrypted are still listed.
    list() {
        return this.db.prepare('SELECT id, url, username, created_at, updated_at FROM passwords ORDER BY url, username').all();
    }

    get(id) {
        const row = this.db.prepare('SELECT password FROM passwords WHERE id = ?').get(id);
        return row ? this.decrypt(row.password) : null;
    }

    importFromCSV(csvData) {
        this.requireKey();
        // Security: Limit CSV size to prevent DoS (1MB max)
        const MAX_CSV_SIZE = 1024 * 1024; // 1MB
        if (csvData.length > MAX_CSV_SIZE) {
            return {
                success: false,
                count: 0,
                imported: 0,
                failed: 0,
                failedEntries: [{
                    line: 0,
                    username: 'N/A',
                    url: 'N/A',
                    reason: 'CSV file too large (max 1MB)'
                }]
            };
        }
        
        const lines = csvData.split('\n');
        let imported = 0;
        const failedEntries = [];
        
        // Skip header row (name,url,username,password)
        for (let i = 1; i < lines.length; i++) {
            const line = lines[i].trim();
            if (!line) continue;
            
            const lineNum = i + 1; // For user-friendly line numbers
            
            try {
                // Parse CSV line (handle quoted fields)
                const fields = this.parseCSVLine(line);
                
                if (fields.length < 4) {
                    failedEntries.push({
                        line: lineNum,
                        username: fields[2] || '(empty)',
                        url: fields[1] || '(empty)',
                        reason: `Incomplete data - expected 4 fields, got ${fields.length}`
                    });
                    continue;
                }
                
                const [name, url, username, password] = fields;
                
                // Validate required fields
                if (!url || !url.trim()) {
                    failedEntries.push({
                        line: lineNum,
                        username: username || '(empty)',
                        url: '(empty)',
                        reason: 'Missing website URL'
                    });
                    continue;
                }
                
                if (!username || !username.trim()) {
                    failedEntries.push({
                        line: lineNum,
                        username: '(empty)',
                        url: url,
                        reason: 'Missing username/email'
                    });
                    continue;
                }
                
                if (!password || !password.trim()) {
                    failedEntries.push({
                        line: lineNum,
                        username: username,
                        url: url,
                        reason: 'Missing password'
                    });
                    continue;
                }
                
                // Validate URL format (basic check)
                if (!url.includes('.') && !url.includes('://')) {
                    failedEntries.push({
                        line: lineNum,
                        username: username,
                        url: url,
                        reason: 'Invalid URL format'
                    });
                    continue;
                }
                
                // Security: Block javascript: and data: URLs
                const urlLower = url.toLowerCase().trim();
                if (urlLower.startsWith('javascript:') || urlLower.startsWith('data:') || 
                    urlLower.startsWith('file:') || urlLower.startsWith('about:')) {
                    failedEntries.push({
                        line: lineNum,
                        username: username,
                        url: url,
                        reason: 'Unsafe URL scheme'
                    });
                    continue;
                }
                
                // All validations passed, add the password
                this.addPassword(url.trim(), username.trim(), password);
                imported++;
                
            } catch (e) {
                if (!app.isPackaged) {
                    console.error('[Password Service] Error importing line:', e.message);
                }
                failedEntries.push({
                    line: lineNum,
                    username: '(unknown)',
                    url: '(unknown)',
                    reason: `Parse error: ${e.message}`
                });
            }
        }
        
        return { 
            success: imported > 0, 
            count: imported, 
            imported,
            failed: failedEntries.length,
            failedEntries
        };
    }

    importSelected(entries) {
        this.requireKey();
        let imported = 0;
        let failed = 0;
        
        entries.forEach(entry => {
            try {
                if (entry.url && entry.username && entry.password) {
                    this.addPassword(entry.url.trim(), entry.username.trim(), entry.password);
                    imported++;
                } else {
                    failed++;
                }
            } catch (e) {
                if (!app.isPackaged) {
                    console.error('[Password Service] Error importing entry:', e.message);
                }
                failed++;
            }
        });
        
        return { 
            success: imported > 0, 
            count: imported, 
            imported,
            failed
        };
    }

    parseCSVLine(line) {
        const fields = [];
        let current = '';
        let inQuotes = false;
        
        for (let i = 0; i < line.length; i++) {
            const char = line[i];
            
            if (char === '"') {
                if (inQuotes && line[i + 1] === '"') {
                    current += '"';
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (char === ',' && !inQuotes) {
                fields.push(current);
                current = '';
            } else {
                current += char;
            }
        }
        
        fields.push(current);
        return fields;
    }

    close() {
        if (this.db) {
            this.db.close();
            this.db = null;
        }
    }
}

module.exports = PasswordService;
