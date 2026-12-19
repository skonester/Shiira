// UI Panels Module
// Handles About, Chrome Import panels and main menu

export const UIPanelsMixin = {
  // Main menu
  toggleMainMenu() {
    if (this.mainMenu.classList.contains('hidden')) {
      this.showMainMenu();
    } else {
      this.hideMainMenu();
    }
  },

  showMainMenu() {
    this.mainMenu.classList.remove('hidden');
    this.updateAdBlockerStats();
  },

  hideMainMenu(instant = false) {
    if (instant || !this.mainMenu) {
      this.mainMenu?.classList.add('hidden');
      this.mainMenu?.classList.remove('closing');
      return;
    }
    
    // Add closing class for reverse animation
    this.mainMenu.classList.add('closing');
    
    // Wait for animation to complete before hiding
    setTimeout(() => {
      this.mainMenu?.classList.add('hidden');
      this.mainMenu?.classList.remove('closing');
    }, 280); // Total animation time including delays
  },

  handleMainMenuAction(action) {
    const panelActions = ['history', 'password-anvil', 'vault', 'themes', 'settings', 'import-chrome', 'import-browsers', 'about', 'shiira-palettes', 'tab-expose', 'private-tab'];
    const toggleActions = ['favorites', 'adblock', 'shield', 'bookmarks-bar']; // Actions that don't close the menu
    const isOpeningPanel = panelActions.includes(action);
    const isToggleAction = toggleActions.includes(action);
    
    switch (action) {
      case 'new-tab':
        this.createTab();
        break;
      case 'bookmarks-bar':
        this.toggleBookmarksBar();
        break;
      case 'history':
        this.hideMainMenu(true); // Instant hide
        this.showHistoryPanel();
        break;
      case 'downloads':
        this.hideMainMenu(true);
        this.showDownloads();
        break;
      case 'find':
        this.hideMainMenu(true);
        void this.openFind();
        break;
      case 'print':
        this.hideMainMenu(true);
        void this.printPage();
        break;
      case 'private-tab':
        this.hideMainMenu(true); // Instant hide
        this.createTab(null, { privateMode: true, title: 'Private Tab' });
        break;
      case 'password-anvil':
        this.hideMainMenu(true); // Instant hide
        this.showPasswordAnvil();
        break;
      case 'vault':
        this.hideMainMenu(true); // Instant hide
        this.showVault();
        break;
      case 'themes':
        this.hideMainMenu(true); // Instant hide
        this.showThemesModal();
        break;
      case 'settings':
        this.hideMainMenu(true);
        this.showSettings();
        break;
      case 'shiira-palettes':
        this.hideMainMenu(true); // Instant hide
        this.showShiiraDrawer();
        break;
      case 'tab-expose':
        this.hideMainMenu(true); // Instant hide
        this.showTabExpose();
        break;
      case 'import-chrome':
      case 'import-browsers':
        this.hideMainMenu(true); // Instant hide
        this.showBrowserImport();
        break;
      case 'about':
        this.hideMainMenu(true); // Instant hide
        this.showAboutPanel();
        break;
      case 'favorites':
        this.toggleFavoritesEnabled();
        break;
      case 'adblock':
        this.toggleAdBlocker();
        break;
      case 'shield':
        this.toggleShield();
        break;
    }
  },

  // Chrome Import panel
  showChromeImportPanel() {
    return this.showBrowserImport();
  },

  hideChromeImportPanel() {
    this.chromeImportPanel?.classList.add('hidden');
  },

  async renderChromeImportPanel() {
    return this.showBrowserImport();
  },

  // About panel
  async showAboutPanel() {
    if (this.aboutPanel) {
      this.aboutPanel.classList.remove('hidden');
      const appInfo = await window.shiiraAPI.getAppInfo();
      if (this.aboutVersion) {
        this.aboutVersion.textContent = `v${appInfo.version}`;
      }

      if (this.updateStatusElement) {
        this.updateStatusElement.innerHTML = '<span class="update-checking">Checking for updates...</span>';
        this.updateStatusElement.className = 'about-update-status checking';
      }

      try {
        await this.checkForUpdates();
      } catch (error) {
        console.warn('[Updates] Failed to auto-check from About panel:', error);
      }
    }
  },

  hideAboutPanel() {
    this.aboutPanel?.classList.add('hidden');
  },

  // Updates
  initUpdateListener() {
    window.shiiraAPI.updates.onUpdateStatus((data) => {
      this.handleUpdateStatus(data);
    });
  },

  handleUpdateStatus(data) {
    if (!this.updateStatusElement) return;
    
    switch (data.status) {
      case 'checking-for-update':
        this.updateStatusElement.innerHTML = '<span class="update-checking">Checking for updates...</span>';
        this.updateStatusElement.className = 'about-update-status checking';
        break;
      case 'update-available':
        this.updateStatusElement.innerHTML = `
          <span>Version ${data.version} is available!</span>
          <button id="download-update-btn" class="about-update-download-btn">Download Update</button>
        `;
        this.updateStatusElement.className = 'about-update-status available';
        document.getElementById('download-update-btn')?.addEventListener('click', async () => {
          await window.shiiraAPI.updates.downloadUpdate();
        });
        break;
      case 'update-not-available':
        this.updateStatusElement.innerHTML = '<span class="update-current">You are running the latest version.</span>';
        this.updateStatusElement.className = 'about-update-status success';
        break;
      case 'download-progress':
        this.updateStatusElement.innerHTML = `<span class="update-downloading">Downloading update: ${(data.percent || 0).toFixed(1)}%</span>`;
        this.updateStatusElement.className = 'about-update-status downloading';
        break;
      case 'update-downloaded':
        this.updateStatusElement.innerHTML = `
          <span>Update ${data.version} ready to install!</span>
          <button id="install-update-btn" class="about-update-install-btn">Restart & Install</button>
        `;
        this.updateStatusElement.className = 'about-update-status ready';
        document.getElementById('install-update-btn')?.addEventListener('click', () => {
          window.shiiraAPI.updates.installUpdate();
        });
        break;
      case 'update-error':
        this.updateStatusElement.innerHTML = `
          <span>Update check failed</span>
          <button id="copy-error-btn" class="about-update-copy-btn">Copy Error</button>
        `;
        this.updateStatusElement.className = 'about-update-status error';
        this.lastUpdateError = data.error || 'Unknown error';
        document.getElementById('copy-error-btn')?.addEventListener('click', async () => {
          await window.shiiraAPI.clipboard.writeText(this.lastUpdateError);
          const btn = document.getElementById('copy-error-btn');
          if (btn) {
            btn.textContent = 'Copied!';
            setTimeout(() => { btn.textContent = 'Copy Error'; }, 2000);
          }
        });
        break;
    }
  },

  async checkForUpdates() {
    if (this.updateStatusElement) {
      this.updateStatusElement.innerHTML = '<span class="update-checking">Checking for updates...</span>';
      this.updateStatusElement.className = 'about-update-status checking';
    }

    try {
      const result = await window.shiiraAPI.updates.checkForUpdates();
      if (result?.success === false) {
        this.handleUpdateStatus({
          status: 'update-error',
          error: result.error || 'Update check failed.'
        });
      }
      return result;
    } catch (error) {
      this.handleUpdateStatus({
        status: 'update-error',
        error: error?.message || 'Update check failed.'
      });
      return { success: false, error: error?.message || 'Update check failed.' };
    }
  },

  // Close all popups
  closeAllPopups() {
    void this.hideWorkspace?.();
    this.hideDownloads?.();
    this.hideAllContextMenus();
    this.hideMainMenu();
    this.hideTabContextMenu();
    this.hideWebviewContextMenu();
    this.hideHistoryPanel();
    this.hideAboutPanel();
    this.hideFavoritesPanel();
    this.hideFavoritesDialog();
    this.hidePasswordAnvilPanel();
    this.hidePasswordModal();
    this.hideVaultPanel?.();
    this.hideChromeImportPanel();
    this.hideBrowserImport?.();
    this.cancelTabSwitcher?.();
    this.cancelAreaCapture?.();
    this.hideBoosts?.();
    this.cancelActiveZap?.();
    this.hideSuggestions();
    this.hideShiiraDrawer?.();
    this.hideTabExpose?.();
    this.hideSettings?.();
    this.hideThemesModal?.();
    this.hideCommandBar?.();
    this.closePeek?.();
    this.hideArchivePanel?.();
    this.hideSpaceEditor?.();
    document.getElementById('little-spaces')?.classList.add('hidden');
    if (this.extensionPrompt) this.decideExtensionInstall?.(false);
  }
};
