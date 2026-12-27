/*
 * The page side of Shiira's Arc features: Boosts (the user's CSS for a site), Zap (hiding parts of
 * a page) and links that open in Peek. It talks to the app over a port of its own, so the app
 * always knows which tab a message came from.
 * The link rules follow src/renderer/modules/link-routing.js and the selector follows
 * src/renderer/modules/boosts.js in the desktop app.
 */
(() => {
  "use strict";
  if (window.top !== window) return;

  const NATIVE_APP = "shiiraArc";
  const MARK = "data-shiira-zap-target";
  let port = null;
  let answered = false;
  let retries = 0;
  let appliedCss = "";
  let options = { peekEnabled: false, pinned: false };
  let zap = null;

  function post(message) {
    try {
      if (!port) return false;
      port.postMessage(message);
      return true;
    } catch (_) {
      return false;
    }
  }
  // For page_console.js, which waits until the app has answered.
  globalThis.shiiraPagePost = (message) => answered && post(message);

  /** Calls page_console.js, which is only here while developer options are on. */
  function pageConsole(name, value) {
    if (globalThis.shiiraConsole) globalThis.shiiraConsole[name](value);
  }

  // ---------- Boost style sheet ----------

  function applyCss(css) {
    const next = String(css || "");
    if (next === appliedCss) return;
    const previous = appliedCss;
    appliedCss = next;
    // The background page adds it as a user style sheet, which the site's own rules cannot block.
    const sent = browser.runtime.sendMessage({ type: "arc_apply_css", css: next, previous: previous });
    if (sent && typeof sent.catch === "function") sent.catch(() => {});
  }

  // ---------- Links that open in Peek ----------

  function hostName(url) {
    try {
      return new URL(url, location.href).hostname.replace(/^www\./, "");
    } catch (_) {
      return "";
    }
  }

  function onClick(event) {
    if (zap || !options.peekEnabled || !event.isTrusted || event.defaultPrevented) return;
    if (event.button !== 0 || event.ctrlKey || event.metaKey || event.altKey) return;
    if (!options.pinned && !event.shiftKey) return;
    const path = typeof event.composedPath === "function" ? event.composedPath() : [];
    const anchor =
      path.find((node) => node && typeof node.matches === "function" && node.matches("a[href]")) ||
      (event.target && event.target.closest ? event.target.closest("a[href]") : null);
    if (!anchor || anchor.hasAttribute("download") || !/^https?:\/\//i.test(anchor.href || "")) return;
    const otherHost = hostName(anchor.href) !== hostName(location.href);
    if (!event.shiftKey && !otherHost) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    post({ type: "peek_link", url: anchor.href });
  }
  document.addEventListener("click", onClick, true);

  // ---------- Zap ----------

  function canZap(element) {
    return Boolean(element && element.nodeType === 1 && !["HTML", "BODY", "HEAD"].includes(element.tagName));
  }

  function selectorFor(element) {
    const parts = [];
    let node = element;
    while (node && node.nodeType === 1 && node !== document.body && node.parentElement) {
      if (node.id) {
        const byId = "#" + CSS.escape(node.id);
        if (document.querySelectorAll(byId).length === 1) {
          parts.unshift(byId);
          return parts.join(" > ");
        }
      }
      const index = Array.prototype.indexOf.call(node.parentElement.children, node) + 1;
      parts.unshift(node.localName + ":nth-child(" + index + ")");
      node = node.parentElement;
    }
    if (node === document.body) parts.unshift("body");
    return parts.join(" > ");
  }

  function describe(element) {
    const text = String(element.innerText || element.alt || element.title || "").replace(/\s+/g, " ").trim();
    return text.slice(0, 60);
  }

  function mark(element) {
    if (!zap) return;
    if (zap.element) zap.element.removeAttribute(MARK);
    zap.element = element;
    if (element) element.setAttribute(MARK, "");
    post({
      type: "zap_marked",
      marked: Boolean(element),
      label: element ? describe(element) : "",
      canWiden: Boolean(element && canZap(element.parentElement)),
      canNarrow: Boolean(zap.inside.length)
    });
  }

  function onZapTap(event) {
    // Every press is ours while Zap is on, so the page cannot follow a link or run a button.
    event.stopImmediatePropagation();
    if (event.type !== "click") return;
    event.preventDefault();
    const point = document.elementFromPoint(event.clientX, event.clientY) || event.target;
    if (!canZap(point)) return;
    zap.inside = [];
    mark(point);
  }

  const ZAP_EVENTS = ["click", "auxclick", "dblclick", "pointerdown", "pointerup", "mousedown", "mouseup", "touchstart", "touchend"];

  function startZap() {
    if (zap) return;
    const style = document.createElement("style");
    style.textContent = "[" + MARK + "] { outline: 3px solid #a78bfa !important; outline-offset: -1px !important; background-color: rgba(167, 139, 250, 0.28) !important; }";
    document.documentElement.appendChild(style);
    zap = { style: style, element: null, inside: [] };
    for (const name of ZAP_EVENTS) window.addEventListener(name, onZapTap, { capture: true, passive: false });
  }

  function stopZap() {
    if (!zap) return;
    const ending = zap;
    zap = null;
    if (ending.element) ending.element.removeAttribute(MARK);
    ending.style.remove();
    for (const name of ZAP_EVENTS) window.removeEventListener(name, onZapTap, { capture: true });
  }

  function widenZap() {
    if (!zap || !zap.element || !canZap(zap.element.parentElement)) return;
    zap.inside.push(zap.element);
    mark(zap.element.parentElement);
  }

  function narrowZap() {
    if (!zap || !zap.inside.length) return;
    mark(zap.inside.pop());
  }

  function takeZap() {
    if (!zap || !zap.element) return;
    const element = zap.element;
    element.removeAttribute(MARK);
    zap.element = null;
    zap.inside = [];
    post({ type: "zap_taken", selector: selectorFor(element) });
  }

  // ---------- Connection ----------

  function onMessage(message) {
    if (!message || typeof message !== "object") return;
    answered = true;
    retries = 0;
    switch (message.type) {
      case "options":
        options = { peekEnabled: message.peekEnabled === true, pinned: message.pinned === true };
        applyCss(message.css);
        pageConsole("set", message.console === true);
        break;
      case "console_run": pageConsole("run", message.code); break;
      case "zap_start": startZap(); break;
      case "zap_stop": stopZap(); break;
      case "zap_widen": widenZap(); break;
      case "zap_narrow": narrowZap(); break;
      case "zap_take": takeZap(); break;
    }
  }

  function connect() {
    if (port) return;
    answered = false;
    let own;
    try {
      own = browser.runtime.connectNative(NATIVE_APP);
    } catch (_) {
      return;
    }
    port = own;
    own.onMessage.addListener(onMessage);
    own.onDisconnect.addListener(() => {
      if (port !== own) return;
      port = null;
      stopZap();
      // The first page can load before the app is listening.
      if (!answered && retries < 8) setTimeout(connect, 250 * Math.pow(1.6, retries++));
    });
  }

  // A page kept for Back loses its port without being told, so it lets go of it itself and gets a
  // new one when it is shown again.
  window.addEventListener("pagehide", () => {
    stopZap();
    const own = port;
    port = null;
    try {
      if (own) own.disconnect();
    } catch (_) {}
  });
  window.addEventListener("pageshow", (event) => {
    if (event.persisted) {
      retries = 0;
      connect();
    }
  });
  connect();
})();
