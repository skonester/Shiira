/*
 * Shiira GeckoView Native Bridge (Page Zoom, Native/Force Dark Mode & Autofill).
 * Uses `browser.runtime.connectNative` + `browser.browserSettings.overrideContentColorScheme`
 * so GeckoView content always honors active dark/light preference and coordinates subframes.
 */
(function () {
  "use strict";

  const NATIVE_APP = "shiiraCookieBridge";
  let port = null;
  let pageZoomPercent = 100;
  let websiteDarkMode = false;
  let forceDarkWebsites = false;
  const topFrameModeByTab = Object.create(null);
  let registeredUserscripts = [];
  const executedScriptsByTab = Object.create(null);

  function escapeRegexLiteral(str) {
    return str.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  }

  function matchPatternToRegex(pattern) {
    if (!pattern || typeof pattern !== "string") return null;
    const p = pattern.trim();
    if (!p) return null;
    if (p === "<all_urls>" || p === "*://*/*") {
      return /^https?:\/\/.+$/i;
    }
    const m = p.match(/^(\*|https?):\/\/([^/]+)(\/.*)$/i);
    if (!m) return null;
    const schemePart = m[1] === "*" ? "https?" : escapeRegexLiteral(m[1].toLowerCase());
    const hostRaw = m[2].toLowerCase();
    const pathRaw = m[3];
    let hostRegex = "";
    if (hostRaw === "*") {
      hostRegex = "[^/]+";
    } else if (hostRaw.startsWith("*.")) {
      const base = escapeRegexLiteral(hostRaw.slice(2));
      hostRegex = "(?:[^/]+\\.)?" + base;
    } else {
      hostRegex = escapeRegexLiteral(hostRaw);
    }
    const pathRegex = escapeRegexLiteral(pathRaw).replace(/\\\*/g, ".*");
    try {
      return new RegExp("^" + schemePart + "://" + hostRegex + "(?::\\d+)?" + pathRegex + "$", "i");
    } catch (_) {
      return null;
    }
  }

  function globOrRegexMatch(pattern, urlStr) {
    if (!pattern || typeof pattern !== "string") return false;
    const p = pattern.trim();
    if (!p) return false;
    if (p.length >= 2 && p.startsWith("/") && p.endsWith("/")) {
      try {
        return new RegExp(p.slice(1, -1), "i").test(urlStr);
      } catch (_) {
        return false;
      }
    }
    try {
      const re = new RegExp("^" + escapeRegexLiteral(p).replace(/\\\*/g, ".*") + "$", "i");
      return re.test(urlStr);
    } catch (_) {
      return false;
    }
  }

  function doesUserscriptMatchUrl(script, urlStr) {
    if (!urlStr || (!urlStr.startsWith("http://") && !urlStr.startsWith("https://"))) {
      return false;
    }
    const excludes = Array.isArray(script.excludes) ? script.excludes : [];
    for (let i = 0; i < excludes.length; i++) {
      const mRe = matchPatternToRegex(excludes[i]);
      if (mRe ? mRe.test(urlStr) : globOrRegexMatch(excludes[i], urlStr)) {
        return false;
      }
    }
    const matches = Array.isArray(script.matches) ? script.matches : [];
    const includes = Array.isArray(script.includes) ? script.includes : [];
    if (!matches.length && !includes.length) return true;
    for (let i = 0; i < matches.length; i++) {
      const re = matchPatternToRegex(matches[i]);
      if (re ? re.test(urlStr) : globOrRegexMatch(matches[i], urlStr)) {
        return true;
      }
    }
    for (let i = 0; i < includes.length; i++) {
      if (globOrRegexMatch(includes[i], urlStr)) {
        return true;
      }
    }
    return false;
  }

  function buildUserscriptEnvelope(script) {
    const metaJson = JSON.stringify({
      id: String(script.id || ""),
      name: String(script.name || "Userscript")
    });
    const rawCode = String(script.code || "");
    return [
      "(function(){",
      "try{",
      "var __shiiraMeta=" + metaJson + ";",
      "var __shiiraStorePrefix='shiira_us_'+__shiiraMeta.id+'_';",
      "var GM_info={script:{name:__shiiraMeta.name},scriptHandler:'Shiira'};",
      "var unsafeWindow=(typeof window!=='undefined'&&window.wrappedJSObject)?window.wrappedJSObject:(typeof window!=='undefined'?window:globalThis);",
      "function GM_addStyle(css){try{var s=document.createElement('style');s.textContent=String(css||'');(document.head||document.documentElement).appendChild(s);return s;}catch(_){return null;}}",
      "function GM_getValue(k,d){try{var v=localStorage.getItem(__shiiraStorePrefix+String(k));return v===null?d:JSON.parse(v);}catch(_){return d;}}",
      "function GM_setValue(k,v){try{localStorage.setItem(__shiiraStorePrefix+String(k),JSON.stringify(v));}catch(_){}}",
      "function GM_deleteValue(k){try{localStorage.removeItem(__shiiraStorePrefix+String(k));}catch(_){}}",
      "var GM={info:GM_info,addStyle:GM_addStyle,getValue:function(k,d){return Promise.resolve(GM_getValue(k,d));},setValue:function(k,v){GM_setValue(k,v);return Promise.resolve();},deleteValue:function(k){GM_deleteValue(k);return Promise.resolve();}};",
      rawCode,
      "\n}catch(__shiiraErr){try{console.warn('[Shiira Userscript]'," + JSON.stringify(String(script.name || "Userscript")) + ",__shiiraErr);}catch(_){}}",
      "})();"
    ].join("\n");
  }

  function runMatchingUserscriptsForTab(tabId, urlStr, isIncognito, phase) {
    if (!registeredUserscripts.length || typeof tabId !== "number" || tabId < 0) return;
    if (!urlStr || (!urlStr.startsWith("http://") && !urlStr.startsWith("https://"))) return;
    let state = executedScriptsByTab[tabId];
    if (!state || state.url !== urlStr) {
      state = { url: urlStr, ran: Object.create(null) };
      executedScriptsByTab[tabId] = state;
    }
    for (let i = 0; i < registeredUserscripts.length; i++) {
      const script = registeredUserscripts[i];
      if (!script || !script.id || !script.code) continue;
      if (isIncognito && !script.allowInPrivateBrowsing) continue;
      if (state.ran[script.id]) continue;
      const targetRunAt = script.runAt || "document_end";
      if (phase === "loading" && targetRunAt !== "document_start") continue;
      if (!doesUserscriptMatchUrl(script, urlStr)) continue;
      state.ran[script.id] = true;
      const geckoRunAt =
        targetRunAt === "document_start"
          ? "document_start"
          : targetRunAt === "document_idle"
            ? "document_idle"
            : "document_end";
      try {
        const p = browser.tabs.executeScript(tabId, {
          code: buildUserscriptEnvelope(script),
          runAt: geckoRunAt,
          allFrames: false
        });
        if (p && typeof p.catch === "function") p.catch(() => {});
      } catch (_) {}
    }
  }

  async function applyUserscriptsUpdate(scripts) {
    registeredUserscripts = Array.isArray(scripts) ? scripts : [];
    for (const k of Object.keys(executedScriptsByTab)) {
      delete executedScriptsByTab[k];
    }
    if (!registeredUserscripts.length) return;
    try {
      const tabs = await browser.tabs.query({});
      for (let i = 0; i < tabs.length; i++) {
        const t = tabs[i];
        if (!t || typeof t.id !== "number" || !t.url) continue;
        if (t.status === "complete") {
          runMatchingUserscriptsForTab(t.id, t.url, Boolean(t.incognito), "complete");
        }
      }
    } catch (_) {}
  }

  function syncNativeContentColorScheme(isDark) {
    try {
      const api =
        browser.browserSettings &&
        browser.browserSettings.overrideContentColorScheme;
      if (api && typeof api.set === "function") {
        const result = api.set({ value: isDark ? "dark" : "light" });
        if (result && typeof result.catch === "function") {
          result.catch(() => {});
        }
      }
    } catch (_) {}
  }

  async function findSingleTargetTab(geckoTabId, targetUrl, origin, incognitoFilter) {
    if (typeof geckoTabId === "number" && geckoTabId >= 0) {
      try {
        const direct = await browser.tabs.get(geckoTabId);
        if (direct && (incognitoFilter === null || Boolean(direct.incognito) === Boolean(incognitoFilter))) {
          if (!origin || (direct.url && new URL(direct.url).origin === origin)) {
            return direct;
          }
        }
      } catch (_) {}
    }
    const allTabs = await browser.tabs.query({});
    const candidates = [];
    for (let i = 0; i < allTabs.length; i++) {
      const tab = allTabs[i];
      if (!tab || typeof tab.id !== "number" || !tab.url) continue;
      if (incognitoFilter !== null && Boolean(tab.incognito) !== Boolean(incognitoFilter)) continue;
      if (origin) {
        let tabOrigin = "";
        try {
          tabOrigin = new URL(tab.url).origin;
        } catch (_) {
          continue;
        }
        if (tabOrigin !== origin) continue;
      }
      candidates.push(tab);
    }
    if (!candidates.length) return null;
    if (targetUrl) {
      const exactActive = candidates.find((t) => t.active && t.url === targetUrl);
      if (exactActive) return exactActive;
      const exactAny = candidates.find((t) => t.url === targetUrl);
      if (exactAny) return exactAny;
    }
    const activeMatch = candidates.find((t) => t.active);
    if (activeMatch) return activeMatch;
    candidates.sort((a, b) => (b.lastAccessed || 0) - (a.lastAccessed || 0));
    return candidates[0];
  }

  async function fillGeckoCredential(msg) {
    try {
      const origin = String(msg.origin || "");
      if (!origin.startsWith("https://")) return;
      const geckoTabId = typeof msg.geckoTabId === "number" ? msg.geckoTabId : -1;
      const targetUrl = String(msg.tabUrl || "");
      const tab = await findSingleTargetTab(geckoTabId, targetUrl, origin, false);
      if (!tab || typeof tab.id !== "number") return;
      await browser.tabs.sendMessage(tab.id, {
        type: "fill_gecko_credential",
        origin: origin,
        username: String(msg.username || ""),
        password: String(msg.password || "")
      });
    } catch (_) {}
  }

  async function handleDomSnapshotRequest(msg) {
    const requestId = String(msg.requestId || "");
    if (!requestId || !port) return;
    try {
      const tab = await findSingleTargetTab(
        typeof msg.geckoTabId === "number" ? msg.geckoTabId : -1,
        String(msg.targetUrl || ""),
        "",
        typeof msg.incognito === "boolean" ? msg.incognito : null
      );
      if (!tab || typeof tab.id !== "number") {
        port.postMessage({ type: "dom_snapshot_result", requestId: requestId, ok: false, html: "" });
        return;
      }
      const res = await browser.tabs.sendMessage(tab.id, { type: "capture_dom_snapshot" });
      port.postMessage({
        type: "dom_snapshot_result",
        requestId: requestId,
        ok: Boolean(res && res.ok && res.html),
        html: res && res.html ? String(res.html) : ""
      });
    } catch (_) {
      try {
        if (port) port.postMessage({ type: "dom_snapshot_result", requestId: requestId, ok: false, html: "" });
      } catch (_) {}
    }
  }

  async function handleInspectWebManifestRequest(msg) {
    const requestId = String(msg.requestId || "");
    if (!requestId || !port) return;
    try {
      const tab = await findSingleTargetTab(
        typeof msg.geckoTabId === "number" ? msg.geckoTabId : -1,
        String(msg.targetUrl || ""),
        "",
        typeof msg.incognito === "boolean" ? msg.incognito : null
      );
      if (!tab || typeof tab.id !== "number") {
        port.postMessage({ type: "web_manifest_result", requestId: requestId, ok: false });
        return;
      }
      const res = await browser.tabs.sendMessage(tab.id, { type: "inspect_web_manifest" });
      port.postMessage(
        Object.assign(
          { type: "web_manifest_result", requestId: requestId, ok: false },
          res && typeof res === "object" ? res : {}
        )
      );
    } catch (_) {
      try {
        if (port) port.postMessage({ type: "web_manifest_result", requestId: requestId, ok: false });
      } catch (_) {}
    }
  }

  async function handleDomVideoRequest(msg) {
    const requestId = String(msg.requestId || "");
    if (!requestId || !port) return;
    try {
      const tab = await findSingleTargetTab(
        typeof msg.geckoTabId === "number" ? msg.geckoTabId : -1,
        String(msg.targetUrl || ""),
        "",
        typeof msg.incognito === "boolean" ? msg.incognito : null
      );
      if (!tab || typeof tab.id !== "number") {
        port.postMessage({ type: "dom_video_result", requestId: requestId, found: false });
        return;
      }
      const payload =
        msg.type === "dom_video_command"
          ? {
              type: "dom_video_command",
              command: String(msg.command || ""),
              deltaMs: Number(msg.deltaMs || 0),
              positionMs: Number(msg.positionMs || 0),
              muted: Boolean(msg.muted),
              speed: Number(msg.speed || 1.0)
            }
          : { type: "dom_video_query" };
      const res = await browser.tabs.sendMessage(tab.id, payload);
      port.postMessage(
        Object.assign(
          { type: "dom_video_result", requestId: requestId, found: false },
          res && typeof res === "object" ? res : {}
        )
      );
    } catch (_) {
      try {
        if (port) port.postMessage({ type: "dom_video_result", requestId: requestId, found: false });
      } catch (_) {}
    }
  }

  async function broadcastPageZoom(percent) {
    const numeric = Number(percent);
    pageZoomPercent = Number.isFinite(numeric)
      ? Math.max(50, Math.min(200, Math.round(numeric)))
      : 100;
    try {
      const tabs = await browser.tabs.query({});
      for (let i = 0; i < tabs.length; i++) {
        const tab = tabs[i];
        if (!tab || typeof tab.id !== "number") continue;
        try {
          await browser.tabs.sendMessage(tab.id, {
            type: "apply_page_zoom",
            zoomPercent: pageZoomPercent
          });
        } catch (_) {}
      }
    } catch (_) {}
  }

  async function broadcastDarkMode(isDark, forceDark) {
    websiteDarkMode = Boolean(isDark);
    forceDarkWebsites = Boolean(forceDark);
    syncNativeContentColorScheme(websiteDarkMode);
    try {
      const tabs = await browser.tabs.query({});
      for (let i = 0; i < tabs.length; i++) {
        const tab = tabs[i];
        if (!tab || typeof tab.id !== "number") continue;
        try {
          await browser.tabs.sendMessage(tab.id, {
            type: "apply_dark_mode",
            isDark: websiteDarkMode,
            forceDark: forceDarkWebsites
          });
        } catch (_) {}
      }
    } catch (_) {}
  }

  async function handleExtractPageIconsRequest(msg) {
    const requestId = String(msg.requestId || "");
    if (!requestId || !port) return;
    try {
      const tab = await findSingleTargetTab(
        typeof msg.geckoTabId === "number" ? msg.geckoTabId : -1,
        String(msg.targetUrl || ""),
        "",
        typeof msg.incognito === "boolean" ? msg.incognito : null
      );
      if (!tab || typeof tab.id !== "number") {
        port.postMessage({ type: "page_icons_result", requestId: requestId, ok: false, icons: [] });
        return;
      }
      const res = await browser.tabs.sendMessage(tab.id, { type: "extract_page_icons" });
      port.postMessage(
        Object.assign(
          { type: "page_icons_result", requestId: requestId, ok: false, icons: [] },
          res && typeof res === "object" ? res : {}
        )
      );
    } catch (_) {
      try {
        if (port) port.postMessage({ type: "page_icons_result", requestId: requestId, ok: false, icons: [] });
      } catch (_) {}
    }
  }

  let passkeyBridgeState = { enabled: true, deviceSecure: true };
  let passkeyReqSeq = 1;
  const pendingPasskeyRequests = Object.create(null);

  function resolvePasskeyBridgeRequest(msg) {
    const reqId = String((msg && msg.requestId) || "");
    if (!reqId) return;
    const entry = pendingPasskeyRequests[reqId];
    if (!entry) return;
    delete pendingPasskeyRequests[reqId];
    clearTimeout(entry.timer);
    entry.resolve(msg.payload || { status: "fallback" });
  }

  function connectNativePort() {
    try {
      port = browser.runtime.connectNative(NATIVE_APP);
      port.onMessage.addListener((msg) => {
        if (!msg || typeof msg !== "object") return;
        if (msg.type === "fill_gecko_credential") {
          fillGeckoCredential(msg);
        } else if (msg.type === "update_zoom_percent") {
          broadcastPageZoom(msg.zoomPercent);
        } else if (msg.type === "update_dark_mode") {
          broadcastDarkMode(msg.isDark, msg.forceDark);
        } else if (msg.type === "update_passkey_state") {
          passkeyBridgeState = {
            enabled: Boolean(msg.enabled),
            deviceSecure: Boolean(msg.deviceSecure)
          };
        } else if (msg.type === "passkey_bridge_result") {
          resolvePasskeyBridgeRequest(msg);
        } else if (msg.type === "capture_dom_snapshot") {
          handleDomSnapshotRequest(msg);
        } else if (msg.type === "inspect_web_manifest") {
          handleInspectWebManifestRequest(msg);
        } else if (msg.type === "extract_page_icons") {
          handleExtractPageIconsRequest(msg);
        } else if (msg.type === "dom_video_query" || msg.type === "dom_video_command") {
          handleDomVideoRequest(msg);
        } else if (msg.type === "update_page_console") {
          setPageConsole(msg.enabled === true);
        } else if (msg.type === "update_userscripts") {
          applyUserscriptsUpdate(msg.scripts);
        }
      });
      port.onDisconnect.addListener(() => {
        port = null;
        for (const k of Object.keys(pendingPasskeyRequests)) {
          const pending = pendingPasskeyRequests[k];
          delete pendingPasskeyRequests[k];
          clearTimeout(pending.timer);
          pending.resolve({ status: "fallback" });
        }
        setTimeout(connectNativePort, 1500);
      });
    } catch (e) {
      setTimeout(connectNativePort, 2000);
    }
  }

  try {
    if (browser.tabs && browser.tabs.onRemoved) {
      browser.tabs.onRemoved.addListener((tabId) => {
        delete topFrameModeByTab[tabId];
        delete executedScriptsByTab[tabId];
      });
    }
    if (browser.tabs && browser.tabs.onUpdated) {
      browser.tabs.onUpdated.addListener((tabId, changeInfo, tab) => {
        const urlStr = String((changeInfo && changeInfo.url) || (tab && tab.url) || "");
        if (!urlStr || (!urlStr.startsWith("http://") && !urlStr.startsWith("https://"))) return;
        const incog = Boolean(tab && tab.incognito);
        if (changeInfo && changeInfo.url && (!changeInfo.status || changeInfo.status === "loading")) {
          executedScriptsByTab[tabId] = { url: urlStr, ran: Object.create(null) };
          runMatchingUserscriptsForTab(tabId, urlStr, incog, "loading");
        } else if (changeInfo && changeInfo.status === "loading") {
          executedScriptsByTab[tabId] = { url: urlStr, ran: Object.create(null) };
          runMatchingUserscriptsForTab(tabId, urlStr, incog, "loading");
        } else if (changeInfo && changeInfo.status === "complete") {
          runMatchingUserscriptsForTab(tabId, urlStr, incog, "complete");
        }
      });
    }
  } catch (_) {}

  // A Boost goes in as a user style sheet: the page cannot see it, and its own rules cannot block it.
  // The JavaScript console in Developer options. Pages only get its script while it is on.
  let pageConsoleWanted = false;
  let pageConsoleWork = Promise.resolve();
  let pageConsoleScript = null;

  function setPageConsole(enabled) {
    pageConsoleWanted = enabled;
    pageConsoleWork = pageConsoleWork.then(syncPageConsole).catch(() => {});
  }

  async function syncPageConsole() {
    if (pageConsoleWanted === Boolean(pageConsoleScript)) return;
    if (!pageConsoleWanted) {
      const script = pageConsoleScript;
      pageConsoleScript = null;
      await script.unregister();
      return;
    }
    pageConsoleScript = await browser.contentScripts.register({
      matches: ["http://*/*", "https://*/*"],
      js: [{ file: "page_console.js" }],
      runAt: "document_start",
      allFrames: false
    });
    // Pages that are already open.
    for (const tab of await browser.tabs.query({})) {
      browser.tabs.executeScript(tab.id, { file: "page_console.js", runAt: "document_start" }).catch(() => {});
    }
  }

  async function applyBoostCss(tabId, css, previous) {
    const details = (code) => ({ code: code, cssOrigin: "user", runAt: "document_start", allFrames: false });
    if (css) await browser.tabs.insertCSS(tabId, details(css)).catch(() => {});
    if (previous) await browser.tabs.removeCSS(tabId, details(previous)).catch(() => {});
  }

  browser.runtime.onMessage.addListener((msg, sender) => {
    if (!msg || typeof msg !== "object") return undefined;
    if (msg.type === "arc_apply_css") {
      const boostTab = sender && sender.tab;
      if (boostTab && typeof boostTab.id === "number" && sender.frameId === 0 && !boostTab.incognito) {
        applyBoostCss(boostTab.id, String(msg.css || ""), String(msg.previous || ""));
      }
      return undefined;
    }
    if (msg.type === "get_zoom_percent") {
      return Promise.resolve({ zoomPercent: pageZoomPercent });
    }
    if (msg.type === "get_dark_mode_state") {
      const tabId = sender && sender.tab ? sender.tab.id : undefined;
      const topMode =
        typeof tabId === "number" && topFrameModeByTab[tabId]
          ? topFrameModeByTab[tabId]
          : "unknown";
      return Promise.resolve({
        isDark: websiteDarkMode,
        forceDark: forceDarkWebsites,
        topMode: topMode
      });
    }
    if (msg.type === "report_top_frame_mode") {
      if (sender && sender.tab && typeof sender.tab.id === "number" && sender.frameId === 0) {
        const mode = String(msg.mode || "off");
        const tabId = sender.tab.id;
        topFrameModeByTab[tabId] = mode;
        try {
          const p = browser.tabs.sendMessage(tabId, {
            type: "top_frame_fd_mode",
            mode: mode
          });
          if (p && typeof p.catch === "function") p.catch(() => {});
        } catch (_) {}
      }
      return undefined;
    }
    if (!sender || !sender.tab) return undefined;
    const isIncognito = Boolean(sender.tab.incognito);
    const senderUrl = String(sender.url || sender.tab.url || "");
    let verifiedOrigin = "";
    try {
      verifiedOrigin = new URL(senderUrl).origin;
    } catch (_) {
      return undefined;
    }

    if (msg.type === "shiira_passkey_get_state") {
      if (isIncognito || sender.frameId !== 0 || String(msg.origin || "") !== verifiedOrigin) {
        return Promise.resolve({ enabled: false, deviceSecure: false });
      }
      return Promise.resolve(passkeyBridgeState);
    }

    if (msg.type === "shiira_passkey_create" || msg.type === "shiira_passkey_get") {
      if (!port || isIncognito || sender.frameId !== 0) {
        return Promise.resolve({ status: "fallback" });
      }
      if (String(msg.origin || "") !== verifiedOrigin) {
        return Promise.resolve({
          status: "error",
          errorName: "SecurityError",
          errorMessage: "Origin mismatch."
        });
      }
      const isHttps = senderUrl.startsWith("https://");
      let isLoopback = false;
      try {
        const parsedHost = new URL(senderUrl).hostname;
        isLoopback = senderUrl.startsWith("http://") && (parsedHost === "localhost" || parsedHost === "127.0.0.1");
      } catch (_) {}
      if (!isHttps && !isLoopback) {
        return Promise.resolve({ status: "fallback" });
      }
      const reqId = "pk_" + Date.now() + "_" + (passkeyReqSeq++);
      const geckoTabId = typeof sender.tab.id === "number" ? sender.tab.id : -1;
      const tabUrl = String(msg.tabUrl || sender.tab.url || senderUrl);
      return new Promise((resolve) => {
        const timer = setTimeout(() => {
          if (pendingPasskeyRequests[reqId]) {
            delete pendingPasskeyRequests[reqId];
            resolve({
              status: "error",
              errorName: "NotAllowedError",
              errorMessage: "Passkey request timed out."
            });
          }
        }, 180000);
        pendingPasskeyRequests[reqId] = { resolve, timer };
        try {
          port.postMessage({
            type: msg.type,
            requestId: reqId,
            origin: verifiedOrigin,
            geckoTabId: geckoTabId,
            tabUrl: tabUrl,
            requestJson: String(msg.requestJson || "")
          });
        } catch (_) {
          delete pendingPasskeyRequests[reqId];
          clearTimeout(timer);
          resolve({ status: "fallback" });
        }
      });
    }

    if (!port) return undefined;
    if (isIncognito) return undefined;
    if (!senderUrl.startsWith("https://")) return undefined;
    if (String(msg.origin || "") !== verifiedOrigin) return undefined;

    const geckoTabId = typeof sender.tab.id === "number" ? sender.tab.id : -1;
    const tabUrl = String(msg.tabUrl || sender.tab.url || senderUrl);

    if (msg.type === "gecko_password_field") {
      try {
        port.postMessage({
          type: "gecko_password_field",
          origin: verifiedOrigin,
          geckoTabId: geckoTabId,
          tabUrl: tabUrl,
          hasPasswordField: Boolean(msg.hasPasswordField)
        });
      } catch (_) {}
    } else if (msg.type === "gecko_password_submitted") {
      const password = String(msg.password || "");
      const username = String(msg.username || "").trim();
      if (!password || password.length > 512 || username.length > 256) return undefined;
      try {
        port.postMessage({
          type: "gecko_password_submitted",
          origin: verifiedOrigin,
          geckoTabId: geckoTabId,
          tabUrl: tabUrl,
          username: username,
          password: password,
          isNewPasswordField: Boolean(msg.isNewPasswordField)
        });
      } catch (_) {}
    } else if (msg.type === "gecko_password_outcome") {
      try {
        port.postMessage({
          type: "gecko_password_outcome",
          origin: verifiedOrigin,
          geckoTabId: geckoTabId,
          tabUrl: tabUrl,
          hasPasswordField: Boolean(msg.hasPasswordField),
          hasErrorMarker: Boolean(msg.hasErrorMarker)
        });
      } catch (_) {}
    }
    return undefined;
  });

  connectNativePort();
})();
