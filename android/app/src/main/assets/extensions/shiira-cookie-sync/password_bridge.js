/*
 * Shiira GeckoView Password Manager Content Script.
 * Runs exclusively on top-level HTTPS documents to detect password forms, capture
 * user-submitted credentials (when permitted by app settings), and perform CSP-safe
 * autofill via WebExtension messaging without javascript: URIs.
 */
(function () {
  "use strict";

  if (window.top !== window.self) return;
  if (!window.location || window.location.protocol !== "https:") return;

  const ORIGIN = window.location.origin;
  let lastReportedHasField = null;
  let lastSubmittedSignature = "";
  let lastSubmittedAt = 0;

  function findPasswordInputs() {
    try {
      return Array.from(document.querySelectorAll('input[type="password"]')).filter(function (el) {
        return el && !el.disabled;
      });
    } catch (_) {
      return [];
    }
  }

  function findUsernameInput(pwInput) {
    const scope = (pwInput && pwInput.form) || document;
    const selectors = [
      'input[autocomplete="username"]',
      'input[autocomplete="email"]',
      'input[type="email"]',
      'input[name*="user" i]',
      'input[name*="email" i]',
      'input[name*="login" i]',
      'input[id*="user" i]',
      'input[id*="email" i]',
      'input[type="text"]'
    ];
    for (let i = 0; i < selectors.length; i++) {
      try {
        const candidates = scope.querySelectorAll(selectors[i]);
        for (let j = 0; j < candidates.length; j++) {
          const el = candidates[j];
          if (el && !el.disabled && el.offsetParent !== null) {
            return el;
          }
        }
      } catch (_) {}
    }
    return null;
  }

  function reportPasswordFieldPresence() {
    const hasField = findPasswordInputs().length > 0;
    if (hasField === lastReportedHasField) return;
    lastReportedHasField = hasField;
    try {
      browser.runtime.sendMessage({
        type: "gecko_password_field",
        origin: ORIGIN,
        tabUrl: String(window.location.href || ""),
        hasPasswordField: hasField
      });
    } catch (_) {}
  }

  let awaitingOutcome = false;
  let outcomeCheckTimer = null;
  const ERROR_RE = /\b(incorrect|invalid|wrong password|try again|didn't match|did not match|authentication failed|login failed|sign in failed|invalid credentials)\b/i;

  function detectVisibleErrorMarker() {
    try {
      const candidates = document.querySelectorAll(
        '[role="alert"], [aria-live="assertive"], .error, .error-message, .alert-danger, .form-error, .field-error'
      );
      for (let i = 0; i < candidates.length; i++) {
        const el = candidates[i];
        if (!el || el.offsetParent === null) continue;
        const txt = String(el.innerText || el.textContent || "").trim();
        if (txt && txt.length <= 280 && ERROR_RE.test(txt)) {
          return true;
        }
      }
      const bodyText = String(document.body && document.body.innerText || "").slice(0, 4000);
      return ERROR_RE.test(bodyText);
    } catch (_) {
      return false;
    }
  }

  function sendPasswordOutcome() {
    if (!awaitingOutcome) return;
    const hasField = findPasswordInputs().length > 0;
    const hasError = detectVisibleErrorMarker();
    if (!hasField || hasError) {
      awaitingOutcome = false;
    }
    try {
      browser.runtime.sendMessage({
        type: "gecko_password_outcome",
        origin: ORIGIN,
        tabUrl: String(window.location.href || ""),
        hasPasswordField: hasField,
        hasErrorMarker: hasError
      });
    } catch (_) {}
  }

  function scheduleOutcomeCheck() {
    if (outcomeCheckTimer) clearTimeout(outcomeCheckTimer);
    outcomeCheckTimer = setTimeout(function () {
      outcomeCheckTimer = null;
      sendPasswordOutcome();
    }, 900);
  }

  function emitCaptureFromInput(pwInput) {
    if (!pwInput || !pwInput.value) return;
    const password = String(pwInput.value);
    if (!password || password.length > 512) return;
    const userEl = findUsernameInput(pwInput);
    const username = userEl && userEl.value ? String(userEl.value).trim() : "";
    if (username.length > 256) return;
    const ac = String(pwInput.getAttribute("autocomplete") || "").toLowerCase();
    const isNewPassword = ac.indexOf("new-password") >= 0;

    const now = Date.now();
    const sig = ORIGIN + "|" + username + "|" + password.length;
    if (sig === lastSubmittedSignature && now - lastSubmittedAt < 2000) return;
    lastSubmittedSignature = sig;
    lastSubmittedAt = now;
    awaitingOutcome = true;

    try {
      browser.runtime.sendMessage({
        type: "gecko_password_submitted",
        origin: ORIGIN,
        tabUrl: String(window.location.href || ""),
        username: username,
        password: password,
        isNewPasswordField: isNewPassword
      });
    } catch (_) {}
    scheduleOutcomeCheck();
  }

  function setNativeInputValue(el, value) {
    try {
      const proto = window.HTMLInputElement && window.HTMLInputElement.prototype;
      const descriptor = proto && Object.getOwnPropertyDescriptor(proto, "value");
      if (descriptor && typeof descriptor.set === "function") {
        descriptor.set.call(el, value);
      } else {
        el.value = value;
      }
      el.dispatchEvent(new Event("input", { bubbles: true }));
      el.dispatchEvent(new Event("change", { bubbles: true }));
      return true;
    } catch (_) {
      return false;
    }
  }

  document.addEventListener(
    "submit",
    function (event) {
      try {
        const form = event && event.target;
        const pwInput =
          (form && form.querySelector && form.querySelector('input[type="password"]')) ||
          findPasswordInputs().find(function (el) {
            return Boolean(el.value);
          });
        if (pwInput) emitCaptureFromInput(pwInput);
      } catch (_) {}
    },
    true
  );

  document.addEventListener(
    "click",
    function (event) {
      try {
        const target = event && event.target;
        const btn =
          target && target.closest
            ? target.closest('button, input[type="submit"], input[type="button"], [role="button"]')
            : null;
        if (!btn) return;
        const pwInput =
          (btn.form && btn.form.querySelector && btn.form.querySelector('input[type="password"]')) ||
          findPasswordInputs().find(function (el) {
            return Boolean(el.value);
          });
        if (pwInput && pwInput.value) {
          emitCaptureFromInput(pwInput);
        }
      } catch (_) {}
    },
    true
  );

  document.addEventListener(
    "keydown",
    function (event) {
      if (event && event.key === "Enter" && event.target && event.target.type === "password") {
        emitCaptureFromInput(event.target);
      }
    },
    true
  );

  browser.runtime.onMessage.addListener(function (msg) {
    if (!msg || typeof msg !== "object" || msg.type !== "fill_gecko_credential") {
      return undefined;
    }
    if (String(msg.origin || "") !== ORIGIN) {
      return Promise.resolve({ filled: false });
    }
    const pwInputs = findPasswordInputs();
    const pwInput = pwInputs[0];
    if (!pwInput) {
      return Promise.resolve({ filled: false });
    }
    let filled = false;
    const userEl = findUsernameInput(pwInput);
    if (userEl && typeof msg.username === "string" && msg.username.length > 0) {
      filled = setNativeInputValue(userEl, msg.username) || filled;
    }
    if (typeof msg.password === "string" && msg.password.length > 0) {
      filled = setNativeInputValue(pwInput, msg.password) || filled;
    }
    return Promise.resolve({ filled: filled });
  });

  reportPasswordFieldPresence();

  let scanTimer = null;
  try {
    const observer = new MutationObserver(function () {
      if (scanTimer) return;
      scanTimer = setTimeout(function () {
        scanTimer = null;
        reportPasswordFieldPresence();
        if (awaitingOutcome) {
          sendPasswordOutcome();
        }
      }, 450);
    });
    if (document.documentElement) {
      observer.observe(document.documentElement, { childList: true, subtree: true });
    }
  } catch (_) {}
})();
