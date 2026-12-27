// Tells Shiira's window when a login field has focus, and types in the login the
// user picks. This runs in the preload's own world, where page scripts cannot
// see or call it. Only the field's position is sent, never page text.
const LOGIN_NAME = /user|e-?mail|login|identifier|account/i;

function installLoginFields({ ipcRenderer, document, window }) {
  let current = null;
  let shown = false;
  let framePending = false;

  const visible = input => {
    const box = input.getBoundingClientRect();
    return box.width > 0 && box.height > 0 && window.getComputedStyle(input).visibility !== 'hidden';
  };

  const kindOf = input => {
    if (!(input instanceof window.HTMLInputElement) || input.disabled || input.readOnly) return null;
    const hint = input.autocomplete || '';
    if (/new-password|one-time-code/i.test(hint)) return null;
    if (input.type === 'password') return 'password';
    if (!['text', 'email', 'tel'].includes(input.type)) return null;
    return input.type === 'email' || /username|email/i.test(hint) ||
      LOGIN_NAME.test([input.name, input.id, input.placeholder].join(' ')) ? 'username' : null;
  };

  const report = channel => {
    const { left, top, width, height } = current.getBoundingClientRect();
    ipcRenderer.sendToHost(channel, { left, top, width, height });
  };

  const show = field => {
    current = field;
    shown = true;
    report('shiira-login-field');
    // Forms often slide into place just after they appear.
    window.setTimeout(moved, 500);
  };

  const hide = () => {
    if (!shown) return;
    shown = false;
    ipcRenderer.sendToHost('shiira-login-field-gone');
  };

  function moved() {
    if (!shown || framePending) return;
    framePending = true;
    window.requestAnimationFrame(() => {
      framePending = false;
      if (!shown) return;
      if (current.isConnected && visible(current)) report('shiira-login-field-moved');
      else hide();
    });
  }

  const onField = event => {
    if (!event.isTrusted) return;
    const field = event.composedPath()[0];
    if (kindOf(field)) show(field);
  };

  document.addEventListener('focusin', onField, true);
  document.addEventListener('click', onField, true);
  // Typing means the user is not picking from the list.
  document.addEventListener('input', event => { if (event.isTrusted) hide(); }, true);
  // Wait, so that a click on Shiira's list still counts.
  document.addEventListener('focusout', event => {
    const field = event.composedPath()[0];
    window.setTimeout(() => { if (field === current && !field.matches(':focus')) hide(); }, 250);
  }, true);
  window.addEventListener('scroll', moved, { capture: true, passive: true });
  window.addEventListener('resize', moved, { passive: true });

  const type = (input, value) => {
    input.value = value;
    for (const name of ['input', 'change']) input.dispatchEvent(new window.Event(name, { bubbles: true, composed: true }));
  };

  ipcRenderer.on('shiira-fill-login', (_event, login) => {
    shown = false;
    const kind = current?.isConnected ? kindOf(current) : null;
    if (!kind || login.origin !== window.location.origin) return;
    const scope = current.form ? [...current.form.elements] : [...current.getRootNode().querySelectorAll('input')];
    const inputs = scope.filter(input => input instanceof window.HTMLInputElement && (input === current || visible(input)));
    const password = kind === 'password' ? current : inputs.find(input => kindOf(input) === 'password');
    let username = kind === 'username' ? current : null;
    if (!username) {
      // The closest field before the password, preferring one named like a login.
      const before = inputs.slice(0, inputs.indexOf(password)).reverse();
      username = before.find(input => kindOf(input) === 'username') ||
        before.find(input => input.type === 'text' && !input.disabled && !input.readOnly);
    }
    if (username) type(username, login.username);
    if (password) type(password, login.password);
  });
}

module.exports = { installLoginFields };
