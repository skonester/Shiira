// Fills saved logins into pages. The page never takes part: it cannot ask for a
// login, and it receives one only after the user picks it in Shiira's own menu.
// The site is taken from the tab itself, not from anything the page says.
function installPasswordAutofill({ ipcMain, webContents, isTrusted, getSession, passwords }) {
  const pageFor = (event, id) => {
    if (!isTrusted(event) || !Number.isInteger(id)) return null;
    const contents = webContents.fromId(id);
    if (!contents || contents.isDestroyed() || contents.hostWebContents !== event.sender || contents.session !== getSession()) return null;
    const frame = contents.mainFrame;
    // A sandboxed page has the origin "null" and gets nothing.
    return /^https?:\/\//.test(frame?.origin || '') ? frame : null;
  };

  ipcMain.handle('passwords-suggest', async (event, id) => {
    const frame = pageFor(event, id);
    return frame ? (await passwords()).suggestionsFor(frame.origin) : [];
  });

  ipcMain.handle('passwords-fill', async (event, id, loginId) => {
    if (!Number.isInteger(loginId)) return false;
    const service = await passwords();
    const frame = pageFor(event, id);
    const login = frame && service.loginFor(loginId, frame.origin);
    if (!login) return false;
    // Goes to this document only; the preload checks the origin once more.
    frame.send('shiira-fill-login', { ...login, origin: frame.origin });
    return true;
  });
}

module.exports = { installPasswordAutofill };
