// Tells the main process whether the page used a key itself. See
// src/main/page-shortcuts.js. Nothing is exposed to the page.
const { ipcRenderer } = require('electron');
window.addEventListener('keydown', event => {
  if (!event.isTrusted || !(event.ctrlKey || event.metaKey || event.altKey || /^F\d/.test(event.key))) return;
  // Wait until every page listener has run.
  setTimeout(() => ipcRenderer.send('page-shortcut-result', event.defaultPrevented), 0);
}, true);
