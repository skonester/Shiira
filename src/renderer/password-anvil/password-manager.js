// Shiira Browser - Password Manager Module
// Handles password autofill and Password Anvil panel

import { escapeHtml, plainError } from '../modules/utils.js';

/**
 * Password Manager Mixin
 * Adds password autofill functionality to ShiiraBrowser
 */
export const PasswordManagerMixin = {
  // Store passwords for filtering
  _passwords: [],
  
  // Store import preview data
  _importPreviewData: [],
  
  /**
   * Initialize password manager
   */
  initPasswordManager() {
    console.log('[PasswordManager] Initialized');
  },

  /**
   * Show Password Anvil panel
   */
  async showPasswordAnvil() {
    this.passwordAnvilPanel?.classList.remove('hidden');
    await this.loadPasswords();
  },

  /**
   * Hide Password Anvil panel
   */
  hidePasswordAnvilPanel() {
    this.passwordAnvilPanel?.classList.add('hidden');
  },

  /**
   * Load all passwords and render
   */
  async loadPasswords() {
    try {
      this._passwords = await window.electronAPI.passwords.list();
      this.renderPasswords(this._passwords);
    } catch (err) {
      console.error('[PasswordManager] Failed to load passwords:', err);
      this._passwords = [];
      this.renderPasswords([]);
      await this.showError(plainError(err), 'Passwords');
    }
  },

  /**
   * Render passwords list
   */
  renderPasswords(passwords) {
    if (!this.passwordList) return;
    
    if (!passwords || passwords.length === 0) {
      this.passwordList.innerHTML = `
        <div class="password-empty">
          <div class="password-empty-icon">🔐</div>
          <div class="password-empty-text">No passwords saved yet</div>
          <div class="password-empty-subtext">Add your first password or import from CSV</div>
        </div>
      `;
      return;
    }
    
    const html = passwords.map(pwd => {
      let hostname = pwd.url;
      try {
        hostname = new URL(pwd.url).hostname;
      } catch (e) {}
      
      const favicon = this.getCachedFavicon ? this.getCachedFavicon(pwd.url) : null;
      const faviconSrc = favicon || 'shiira-asset://ui-icons/globe.svg';
      const isGlobeIcon = !favicon; // True if using fallback globe icon
      
      return `
        <div class="password-item" data-id="${pwd.id}">
          <img class="password-favicon ${isGlobeIcon ? 'password-favicon-fallback' : ''}" src="${escapeHtml(faviconSrc)}" 
               onerror="this.src='shiira-asset://ui-icons/globe.svg'; this.classList.add('password-favicon-fallback');">
          <div class="password-item-content">
            <div class="password-url">${escapeHtml(hostname)}</div>
            <div class="password-username">${escapeHtml(pwd.username)}</div>
          </div>
          <div class="password-actions">
            <button class="password-action-btn copy" data-id="${pwd.id}" title="Copy password">
              <img src="shiira-asset://ui-icons/copy.svg" alt="Copy">
            </button>
            <button class="password-action-btn edit" data-id="${pwd.id}" title="Edit">
              <img src="shiira-asset://ui-icons/edit.svg" alt="Edit">
            </button>
            <button class="password-action-btn delete" data-id="${pwd.id}" title="Delete">
              <img src="shiira-asset://ui-icons/delete.svg" alt="Delete">
            </button>
          </div>
        </div>
      `;
    }).join('');
    
    this.passwordList.innerHTML = html;
    
    // Add event listeners
    this.passwordList.querySelectorAll('.password-action-btn.copy').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        this.copyPassword(parseInt(btn.dataset.id));
      });
    });
    
    this.passwordList.querySelectorAll('.password-action-btn.edit').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        this.editPassword(parseInt(btn.dataset.id));
      });
    });
    
    this.passwordList.querySelectorAll('.password-action-btn.delete').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        this.deletePassword(parseInt(btn.dataset.id));
      });
    });
    
    // Click on row opens URL
    this.passwordList.querySelectorAll('.password-item').forEach(item => {
      item.addEventListener('click', () => {
        const pwd = this._passwords.find(p => p.id === parseInt(item.dataset.id));
        if (pwd) {
          this.createTab(pwd.url);
          this.hidePasswordAnvilPanel();
        }
      });
    });
  },

  /**
   * Filter passwords by search query
   */
  filterPasswords() {
    const query = this.passwordSearch?.value?.toLowerCase() || '';
    const filtered = this._passwords.filter(pwd => 
      pwd.url.toLowerCase().includes(query)
    );
    this.renderPasswords(filtered);
  },

  /**
   * Show password modal for add/edit
   */
  showPasswordModal(password = null) {
    if (!this.passwordModal) return;
    
    if (password) {
      this.passwordModalTitle.textContent = 'Edit Password';
      this.passwordEditId.value = password.id;
      this.passwordUrlInput.value = password.url;
      this.passwordUsernameInput.value = password.username;
      this.passwordPasswordInput.value = password.password;
    } else {
      this.passwordModalTitle.textContent = 'Add Password';
      this.passwordEditId.value = '';
      this.passwordUrlInput.value = '';
      this.passwordUsernameInput.value = '';
      this.passwordPasswordInput.value = '';
    }
    
    this.passwordModal.classList.remove('hidden');
    this.passwordUrlInput.focus();
  },

  /**
   * Hide password modal
   */
  hidePasswordModal() {
    this.passwordModal?.classList.add('hidden');
    if (this.passwordPasswordInput) this.passwordPasswordInput.value = '';
  },

  /**
   * Save password (add or update)
   */
  async savePassword() {
    const url = this.passwordUrlInput?.value?.trim();
    const username = this.passwordUsernameInput?.value?.trim();
    const password = this.passwordPasswordInput?.value;
    const editId = this.passwordEditId?.value;
    
    if (!url || !username || !password) {
      await this.showError('Please fill in all fields', 'Validation Error');
      return;
    }
    
    // Security: URL validation
    const urlPattern = /^(https?:\/\/)?[\w.-]+(?:\.[\w.-]+)+[\w\-._~:/?#[\]@!$&'()*+,;=]*$/;
    if (!urlPattern.test(url)) {
      await this.showError('Please enter a valid URL (e.g., https://example.com)', 'Invalid URL');
      return;
    }
    
    // Security: Block dangerous URL schemes
    const urlLower = url.toLowerCase();
    if (urlLower.startsWith('javascript:') || urlLower.startsWith('data:') || 
        urlLower.startsWith('file:') || urlLower.startsWith('about:')) {
      await this.showError('Invalid URL scheme. Please use http:// or https://', 'Invalid URL');
      return;
    }
    
    // Security: Password strength check (minimum 8 characters recommended)
    if (password.length < 8) {
      const proceed = await this.showConfirmation(
        'Weak Password',
        'Warning: Password is less than 8 characters. This is not recommended for security. Continue anyway?',
        { danger: true, confirmText: 'Save Anyway' }
      );
      if (!proceed) {
        return;
      }
    }
    
    try {
      if (editId) {
        await window.electronAPI.passwords.update(parseInt(editId), url, username, password);
      } else {
        await window.electronAPI.passwords.add(url, username, password);
      }
      
      this.hidePasswordModal();
      await this.loadPasswords();
    } catch (err) {
      console.error('[PasswordManager] Failed to save password:', err);
      await this.showError('Failed to save password: ' + plainError(err));
    }
  },

  /**
   * Edit existing password
   */
  async editPassword(id) {
    const entry = this._passwords.find(p => p.id === id);
    if (!entry) return;
    let password = '';
    try {
      password = await window.electronAPI.passwords.get(id);
    } catch (err) {
      await this.showError(plainError(err), 'Edit Password');
    }
    this.showPasswordModal({ ...entry, password });
  },

  /**
   * Delete password
   */
  async deletePassword(id) {
    const confirmed = await this.showConfirmation(
      'Delete Password',
      'Are you sure you want to delete this password?',
      { danger: true, confirmText: 'Delete' }
    );
    
    if (confirmed) {
      try {
        await window.electronAPI.passwords.delete(id);
        await this.loadPasswords();
      } catch (err) {
        console.error('[PasswordManager] Failed to delete password:', err);
        await this.showError('Failed to delete password: ' + err.message);
      }
    }
  },

  /**
   * Copy password to clipboard
   */
  async copyPassword(id) {
    const password = this._passwords.find(p => p.id === id);
    if (password) {
      try {
        await window.shiiraAPI.clipboard.writeText(await window.electronAPI.passwords.get(id));
        
        // Show feedback
        const btn = this.passwordList.querySelector(`.password-action-btn.copy[data-id="${id}"]`);
        if (btn) {
          btn.classList.add('copied');
          setTimeout(() => btn.classList.remove('copied'), 2000);
        }
      } catch (err) {
        await this.showError(plainError(err), 'Copy Password');
      }
    }
  },

  /**
   * Delete all passwords
   */
  async deleteAllPasswords() {
    const confirmed = await this.showConfirmation(
      'Delete All Passwords',
      'Are you sure you want to delete ALL passwords?\n\n' +
      'This cannot be undone. Files in your Safe Folder are kept.',
      { danger: true, confirmText: 'Delete All' }
    );
    
    if (!confirmed) return;
    
    try {
      const result = await window.electronAPI.passwords.deleteAll();
      
      if (result.success) {
        await this.showSuccess('All passwords have been deleted.');
        await this.loadPasswords();
      } else {
        await this.showError('Failed to delete passwords: ' + (result.error || 'Unknown error'));
      }
    } catch (err) {
      console.error('[PasswordManager] Failed to delete all passwords:', err);
      await this.showError('Failed to delete passwords: ' + err.message);
    }
  },

  /**
   * Import passwords from CSV
   */
  async importPasswordsCSV(file) {
    // This method is now replaced by showPasswordImportModal
    // Kept for backward compatibility
    if (!file) return;
    
    // Security: Check file size (1MB max)
    const MAX_SIZE = 1024 * 1024; // 1MB
    if (file.size > MAX_SIZE) {
      await this.showError('CSV file is too large. Maximum size is 1MB.', 'File Too Large');
      return;
    }
    
    const reader = new FileReader();
    reader.onload = async (e) => {
      try {
        const csvData = e.target.result;
        const result = await this.parseCSVForPreview(csvData);
        this._importPreviewData = result.entries;
        this._duplicateCount = result.duplicateCount;
        
        // Check if all passwords are duplicates (nothing to import)
        if (this._importPreviewData.length === 0 && this._duplicateCount > 0) {
          this.showAllDuplicatesError();
          return;
        }
        
        this.renderImportPreview();
        this.showPasswordImportModal(true);
        
        // Show duplicate notification if any
        if (this._duplicateCount > 0) {
          this.showDuplicateNotification();
        }
      } catch (err) {
        console.error('[PasswordManager] Failed to parse CSV:', err);
        await this.showError('Failed to read CSV file: ' + err.message);
      }
    };
    reader.readAsText(file);
  },

  /**
   * Show password import modal
   */
  showPasswordImportModal(showPreview = false) {
    const modal = document.getElementById('password-import-modal');
    const instructions = document.getElementById('import-instructions');
    const preview = document.getElementById('import-preview');
    
    if (!modal) return;
    
    if (showPreview) {
      instructions?.classList.add('hidden');
      preview?.classList.remove('hidden');
    } else {
      instructions?.classList.remove('hidden');
      preview?.classList.add('hidden');
      this._importPreviewData = [];
    }
    
    modal.classList.remove('hidden');
  },

  /**
   * Hide password import modal
   */
  hidePasswordImportModal() {
    const modal = document.getElementById('password-import-modal');
    modal?.classList.add('hidden');
    this._importPreviewData = [];
    
    // Reset file input
    if (this.passwordFileInput) {
      this.passwordFileInput.value = '';
    }
  },

  /**
   * Parse CSV and validate entries for preview
   */
  async parseCSVForPreview(csvData) {
    const lines = csvData.split('\n');
    const entries = [];
    let duplicateCount = 0;
    
    // Get existing passwords to check for duplicates
    const existingPasswords = await window.electronAPI.passwords.list();
    const existingSet = new Set(
      existingPasswords.map(p => `${p.url}|${p.username}`)
    );
    
    // Skip header row (name,url,username,password)
    for (let i = 1; i < lines.length; i++) {
      const line = lines[i].trim();
      if (!line) continue;
      
      const lineNum = i + 1;
      
      try {
        const fields = this.parseCSVLine(line);
        
        if (fields.length < 4) {
          entries.push({
            lineNum,
            name: fields[0] || '',
            url: fields[1] || '',
            username: fields[2] || '',
            password: fields[3] || '',
            selected: false,
            error: `Incomplete data - expected 4 fields, got ${fields.length}`,
            valid: false
          });
          continue;
        }
        
        const [name, url, username, password] = fields;
        let error = null;
        let valid = true;
        
        // Check for duplicate
        const key = `${url.trim()}|${username.trim()}`;
        if (existingSet.has(key)) {
          duplicateCount++;
          continue; // Skip duplicates entirely
        }
        
        // Validate required fields
        if (!url || !url.trim()) {
          error = 'Missing website URL';
          valid = false;
        } else if (!username || !username.trim()) {
          error = 'Missing username/email';
          valid = false;
        } else if (!password || !password.trim()) {
          error = 'Missing password';
          valid = false;
        } else if (!url.includes('.') && !url.includes('://')) {
          error = 'Invalid URL format';
          valid = false;
        }
        
        entries.push({
          lineNum,
          name: name || '',
          url: url || '',
          username: username || '',
          password: password || '',
          selected: valid, // Auto-select valid entries
          error,
          valid
        });
        
      } catch (e) {
        entries.push({
          lineNum,
          name: '',
          url: '',
          username: '',
          password: '',
          selected: false,
          error: `Parse error: ${e.message}`,
          valid: false
        });
      }
    }
    
    return { entries, duplicateCount };
  },

  /**
   * Parse CSV line (handle quoted fields)
   */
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
  },

  /**
   * Render import preview list
   */
  renderImportPreview() {
    const list = document.getElementById('import-preview-list');
    const countSpan = document.getElementById('import-selection-count');
    const importBtn = document.getElementById('btn-import-selected');
    
    if (!list) return;
    
    const selectedCount = this._importPreviewData.filter(e => e.selected).length;
    const totalCount = this._importPreviewData.length;
    
    if (countSpan) {
      countSpan.textContent = `${selectedCount} of ${totalCount} selected`;
    }
    
    if (importBtn) {
      importBtn.disabled = selectedCount === 0;
    }
    
    const html = this._importPreviewData.map((entry, idx) => {
      let hostname = entry.url;
      try {
        hostname = new URL(entry.url).hostname;
      } catch (e) {}
      
      const itemClass = entry.valid ? 'import-preview-item' : 'import-preview-item import-preview-item-error';
      const errorHtml = entry.error ? `<div class="import-preview-item-error-text">${escapeHtml(entry.error)}</div>` : '';
      
      return `
        <div class="${itemClass}">
          <input type="checkbox" 
                 data-index="${idx}" 
                 ${entry.selected ? 'checked' : ''} 
                 ${!entry.valid ? 'disabled' : ''}>
          <div class="import-preview-item-content">
            <div class="import-preview-item-url">${escapeHtml(hostname || entry.url || '(no URL)')}</div>
            <div class="import-preview-item-username">${escapeHtml(entry.username || '(no username)')}</div>
          </div>
          ${errorHtml}
        </div>
      `;
    }).join('');
    
    list.innerHTML = html;
    
    // Add checkbox event listeners
    list.querySelectorAll('input[type="checkbox"]').forEach(checkbox => {
      checkbox.addEventListener('change', (e) => {
        const idx = parseInt(e.target.dataset.index);
        this._importPreviewData[idx].selected = e.target.checked;
        this.updateImportSelectionCount();
      });
    });
  },

  /**
   * Update selection count and button state
   */
  updateImportSelectionCount() {
    const countSpan = document.getElementById('import-selection-count');
    const importBtn = document.getElementById('btn-import-selected');
    
    const selectedCount = this._importPreviewData.filter(e => e.selected).length;
    const totalCount = this._importPreviewData.length;
    
    if (countSpan) {
      countSpan.textContent = `${selectedCount} of ${totalCount} selected`;
    }
    
    if (importBtn) {
      importBtn.disabled = selectedCount === 0;
    }
  },

  /**
   * Show duplicate notification
   */
  showDuplicateNotification() {
    const countSpan = document.getElementById('import-selection-count');
    if (!countSpan) return;
    
    const originalText = countSpan.textContent;
    countSpan.textContent = `Removed ${this._duplicateCount} duplicate${this._duplicateCount !== 1 ? 's' : ''}. These already exist.`;
    countSpan.classList.add('import-duplicate-notification');
    
    setTimeout(() => {
      countSpan.classList.add('fade-out');
      
      setTimeout(() => {
        countSpan.textContent = originalText;
        countSpan.classList.remove('import-duplicate-notification', 'fade-out');
        countSpan.classList.add('fade-in');
        
        setTimeout(() => {
          countSpan.classList.remove('fade-in');
        }, 500);
      }, 500);
    }, 3000);
  },

  /**
   * Show error when all passwords are duplicates
   */
  showAllDuplicatesError() {
    // Show modal with instructions still visible
    this.showPasswordImportModal(false);
    
    // Show error in the instructions section
    const instructionsSection = document.getElementById('import-instructions');
    if (!instructionsSection) return;
    
    // Create or get error message element
    let errorMsg = instructionsSection.querySelector('.import-all-duplicates-error');
    if (!errorMsg) {
      errorMsg = document.createElement('div');
      errorMsg.className = 'import-all-duplicates-error';
      instructionsSection.insertBefore(errorMsg, instructionsSection.firstChild);
    }
    
    errorMsg.textContent = 'All imported passwords already exist in Password Anvil.';
    errorMsg.style.display = 'block';
    errorMsg.classList.remove('fade-out');
    
    // Fade out after 3 seconds
    setTimeout(() => {
      errorMsg.classList.add('fade-out');
      setTimeout(() => {
        errorMsg.style.display = 'none';
      }, 500);
    }, 3000);
    
    // Reset file input
    if (this.passwordFileInput) {
      this.passwordFileInput.value = '';
    }
  },

  /**
   * Select all valid entries
   */
  selectAllImportEntries() {
    this._importPreviewData.forEach(entry => {
      if (entry.valid) {
        entry.selected = true;
      }
    });
    this.renderImportPreview();
  },

  /**
   * Deselect all entries
   */
  deselectAllImportEntries() {
    this._importPreviewData.forEach(entry => {
      entry.selected = false;
    });
    this.renderImportPreview();
  },

  /**
   * Import selected passwords
   */
  async importSelectedPasswords() {
    const selected = this._importPreviewData.filter(e => e.selected && e.valid);
    
    if (selected.length === 0) {
      await this.showError('No passwords selected for import', 'Import Error');
      return;
    }
    
    try {
      const result = await window.electronAPI.passwords.importSelected(selected);
      
      let message = '';
      
      if (result.count > 0) {
        message += `Successfully imported: ${result.count} password${result.count !== 1 ? 's' : ''}`;
      }
      
      if (result.failed > 0) {
        if (message) message += '\\n\\n';
        message += `Failed to import: ${result.failed} password${result.failed !== 1 ? 's' : ''}`;
      }
      
      // Show success or error based on result
      if (result.count > 0 && result.failed === 0) {
        await this.showSuccess(message, 'Import Successful');
      } else if (result.count === 0 && result.failed > 0) {
        await this.showError(message, 'Import Failed');
      } else {
        await this.showNotification('Import Complete', message, 'info');
      }
      
      this.hidePasswordImportModal();
      
      // Reload passwords if any were imported
      if (result.count > 0) {
        await this.loadPasswords();
      }
    } catch (err) {
      console.error('[PasswordManager] Failed to import selected passwords:', err);
      await this.showError('Failed to import passwords: ' + plainError(err), 'Import Error');
    }
  },

  /**
   * OLD: Import passwords from CSV (kept for reference, now unused)
   */
  async _oldImportPasswordsCSV(file) {
    if (!file) return;
    
    const reader = new FileReader();
    reader.onload = async (e) => {
      try {
        const csvData = e.target.result;
        const result = await window.electronAPI.passwords.importCSV(csvData);
        
        // Build result message
        let message = '';
        
        if (result.count > 0) {
          message += `✓ Successfully imported: ${result.count} password${result.count !== 1 ? 's' : ''}`;
        }
        
        if (result.failed > 0) {
          if (message) message += '\n';
          message += `✗ Failed to import: ${result.failed} password${result.failed !== 1 ? 's' : ''}`;
          
          // Add detailed error information
          if (result.failedEntries && result.failedEntries.length > 0) {
            message += '\n\nError Details:';
            
            // Show first 10 errors, or all if less than 10
            const errorsToShow = result.failedEntries.slice(0, 10);
            errorsToShow.forEach((entry, idx) => {
              message += `\n${idx + 1}. Line ${entry.line}: ${entry.username} (${entry.url})`;
              message += `\n   Reason: ${entry.reason}`;
            });
            
            if (result.failedEntries.length > 10) {
              message += `\n... and ${result.failedEntries.length - 10} more errors`;
            }
          }
        }
        
        if (!result.count && !result.failed) {
          message = 'No passwords found in file. Please check your CSV format.\n\nExpected format: name,url,username,password';
        }
        
        alert(message);
        
        // Reload passwords if any were imported
        if (result.count > 0) {
          await this.loadPasswords();
        }
      } catch (err) {
        console.error('[PasswordManager] Failed to import CSV:', err);
        alert('Failed to import passwords: ' + err.message);
      }
    };
    reader.readAsText(file);
    
    // Reset file input
    if (this.passwordFileInput) {
      this.passwordFileInput.value = '';
    }
  },

  /**
   * Offer saved logins in a tab. The tab's preload reports where a login field
   * is; the main process decides which logins belong to that tab.
   */
  setupPasswordAutofill(webview) {
    webview.addEventListener('did-start-navigation', (event) => {
      if (event.isMainFrame && !event.isInPlace) this.hideAutofillPopup(webview);
    });
    webview.addEventListener('ipc-message', (event) => {
      if (event.channel === 'shiira-login-field-gone') this.hideAutofillPopup(webview);
      if (event.channel === 'shiira-login-field') void this.showAutofillPopup(webview, event.args[0]);
      if (event.channel === 'shiira-login-field-moved' && this._autofillWebview === webview) this.placeAutofillPopup(webview, event.args[0]);
    });
  },

  async showAutofillPopup(webview, field) {
    // Saved logins belong to the Default profile, never to other profiles or private tabs.
    if (webview.getAttribute('partition') !== 'persist:main') return;
    const popup = document.getElementById('password-autofill-popup');
    if (!popup) return;
    this._autofillWebview = webview;
    const request = this._autofillRequest = {};
    let logins = [];
    try {
      logins = await window.electronAPI.passwords.suggest(webview.getWebContentsId());
    } catch (err) {
      console.error('[Password] Could not look up logins:', plainError(err));
    }
    if (this._autofillRequest !== request) return;
    if (!logins.length) { this.hideAutofillPopup(); return; }

    popup.replaceChildren(...logins.map((login) => {
      const item = document.createElement('div');
      item.className = 'password-autofill-item';
      const name = document.createElement('div');
      name.className = 'password-autofill-username';
      name.textContent = login.username;
      const site = document.createElement('div');
      site.className = 'password-autofill-url';
      site.textContent = login.site;
      item.append(name, site);
      item.addEventListener('mousedown', (event) => {
        event.preventDefault();
        event.stopPropagation();
        if (event.button === 0) void this.fillLogin(webview, login.id);
      });
      return item;
    }));
    popup.classList.remove('hidden');
    this.placeAutofillPopup(webview, field);
  },

  async fillLogin(webview, id) {
    this.hideAutofillPopup();
    try {
      await window.electronAPI.passwords.fill(webview.getWebContentsId(), id);
    } catch (err) {
      await this.showError(plainError(err), 'Passwords');
    }
  },

  // The field's position comes from the page, so keep the list over that page.
  placeAutofillPopup(webview, field) {
    const popup = document.getElementById('password-autofill-popup');
    if (!popup || ![field?.left, field?.top, field?.width, field?.height].every(Number.isFinite)) return;
    const page = webview.getBoundingClientRect();
    const zoom = webview.getZoomFactor?.() || 1;
    const within = (value, low, high) => Math.max(low, Math.min(value, high));
    popup.style.width = `${within(field.width * zoom, 280, 400)}px`;
    const { width, height } = popup.getBoundingClientRect();
    popup.style.left = `${within(page.left + field.left * zoom, page.left, page.right - width)}px`;
    popup.style.top = `${within(page.top + (field.top + field.height) * zoom + 4, page.top, page.bottom - height)}px`;
  },

  hideAutofillPopup(webview = null) {
    if (webview && this._autofillWebview !== webview) return;
    this._autofillRequest = null;
    this._autofillWebview = null;
    const popup = document.getElementById('password-autofill-popup');
    popup?.classList.add('hidden');
    popup?.replaceChildren();
  }
};

export default PasswordManagerMixin;
