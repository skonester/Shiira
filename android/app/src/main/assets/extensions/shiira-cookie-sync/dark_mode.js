/*
 * Shiira GeckoView Force Dark content script (runs in all frames).
 *
 * Behavior:
 * 1. Native dark-mode detection (`prefers-color-scheme: dark`) is enforced cleanly by
 *    GeckoRuntimeSettings.preferredColorScheme + browserSettings.overrideContentColorScheme.
 *    When `forceDark` is OFF, all synthetic attributes and stylesheets are removed cleanly.
 * 2. When BOTH `isDark` and `forceDark` are true:
 *    - Never sets CSS `filter` on `<html>`, `<body>`, or layout containers, preserving
 *      `position: fixed` / `position: sticky` headers, navigation bars, modals, and
 *      CSS-class `background-image: url(...)` artwork or photography.
 *    - Mode "dynamic": Light pages receive dark canvas/surface/text/border/input color
 *      remapping while keeping photos, video, canvas, and photo backgrounds in true color.
 *    - Mode "selective": Natively dark/mixed pages keep their own dark styling while stubborn
 *      light cards, tables, modals, and inputs are darkened in-place.
 */
(function () {
  "use strict";

  const STYLE_ID = "__shiira_force_dark__";
  const SCHEME_META_ID = "__shiira_color_scheme_meta__";
  const ATTR_ROOT_MODE = "data-shiira-fd";
  const ATTR_FD_BG = "data-shiira-fd-bg";
  const ATTR_FD_FG = "data-shiira-fd-fg";
  const ATTR_FD_INPUT = "data-shiira-fd-input";
  const ATTR_FD_NOGRAD = "data-shiira-fd-nograd";
  const ATTR_FD_BORDER = "data-shiira-fd-border";
  const ATTR_FD_ICON = "data-shiira-fd-icon";

  const IS_TOP = (function () {
    try {
      return window === window.top;
    } catch (_) {
      return false;
    }
  })();

  let isDarkMode = false;
  let forceDarkEnabled = false;
  let topFrameMode = "unknown";
  let currentAppliedMode = "off";
  let settleTimer = null;
  let mutationTimer = null;
  let observer = null;
  let scrollListenerAttached = false;

  function parseRgb(colorStr) {
    if (!colorStr || typeof colorStr !== "string") return null;
    let m = colorStr.match(
      /rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)(?:\s*,\s*([\d.]+%?))?\s*\)/i
    );
    if (!m) {
      m = colorStr.match(
        /rgba?\(\s*([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+%?))?\s*\)/i
      );
    }
    if (!m) return null;
    const r = Number(m[1]);
    const g = Number(m[2]);
    const b = Number(m[3]);
    let a = 1;
    if (m[4] !== undefined) {
      a = m[4].endsWith("%") ? Number(m[4].slice(0, -1)) / 100 : Number(m[4]);
    }
    if (!Number.isFinite(a) || a <= 0.08) return null;
    return { r, g, b, a };
  }

  function luminanceOf(rgb) {
    return (0.2126 * rgb.r + 0.7152 * rgb.g + 0.0722 * rgb.b) / 255;
  }

  function isMediaOrCodeTag(tag) {
    return (
      tag === "IMG" ||
      tag === "VIDEO" ||
      tag === "PICTURE" ||
      tag === "CANVAS" ||
      tag === "SVG" ||
      tag === "IFRAME" ||
      tag === "EMBED" ||
      tag === "OBJECT"
    );
  }

  function reportTopModeIfNeeded(mode) {
    if (!IS_TOP) return;
    try {
      const p = browser.runtime.sendMessage({
        type: "report_top_frame_mode",
        mode: mode
      });
      if (p && typeof p.catch === "function") p.catch(() => {});
    } catch (_) {}
  }

  function detectSelfDarkness() {
    try {
      const root = document.documentElement;
      const body = document.body;
      const vw = window.innerWidth || (root ? root.clientWidth : 0) || 0;
      const vh = window.innerHeight || (root ? root.clientHeight : 0) || 0;

      if (vw > 40 && vh > 40 && typeof document.elementsFromPoint === "function" && body) {
        const points = [
          [vw * 0.5, vh * 0.25],
          [vw * 0.5, vh * 0.58],
          [vw * 0.22, vh * 0.45],
          [vw * 0.78, vh * 0.45]
        ];
        let darkSamples = 0;
        let lightSamples = 0;
        for (let p = 0; p < points.length; p++) {
          const stack = document.elementsFromPoint(points[p][0], points[p][1]) || [];
          for (let i = 0; i < stack.length; i++) {
            const el = stack[i];
            if (!el || el.nodeType !== 1 || isMediaOrCodeTag(el.tagName)) continue;
            const style = window.getComputedStyle(el);
            const bg = parseRgb(style.backgroundColor);
            if (bg) {
              if (luminanceOf(bg) < 0.44) {
                darkSamples++;
              } else {
                lightSamples++;
              }
              break;
            }
          }
        }
        if (lightSamples >= 2 || (lightSamples > 0 && darkSamples === 0)) {
          return false;
        }
        if (darkSamples >= 2 && lightSamples === 0) {
          return true;
        }
      }

      const candidates = [body, root];
      for (let i = 0; i < candidates.length; i++) {
        const el = candidates[i];
        if (!el || typeof window.getComputedStyle !== "function") continue;
        const bg = parseRgb(window.getComputedStyle(el).backgroundColor);
        if (bg) {
          return luminanceOf(bg) < 0.44;
        }
      }

      if (body && typeof window.getComputedStyle === "function") {
        const fg = parseRgb(window.getComputedStyle(body).color);
        if (fg && luminanceOf(fg) > 0.65) {
          return true;
        }
      }
    } catch (_) {}
    return false;
  }

  function clearTaggedAttributes() {
    try {
      const attrs = [
        ATTR_FD_BG,
        ATTR_FD_FG,
        ATTR_FD_INPUT,
        ATTR_FD_NOGRAD,
        ATTR_FD_BORDER,
        ATTR_FD_ICON
      ];
      for (let a = 0; a < attrs.length; a++) {
        const attr = attrs[a];
        const nodes = document.querySelectorAll("[" + attr + "]");
        for (let i = 0; i < nodes.length; i++) {
          nodes[i].removeAttribute(attr);
        }
      }
    } catch (_) {}
  }

  function stopObserver() {
    if (observer) {
      try {
        observer.disconnect();
      } catch (_) {}
      observer = null;
    }
    if (mutationTimer) {
      clearTimeout(mutationTimer);
      mutationTimer = null;
    }
  }

  function removeLegacySchemeMeta() {
    try {
      const existingMeta = document.getElementById(SCHEME_META_ID);
      if (existingMeta && existingMeta.parentNode) {
        existingMeta.parentNode.removeChild(existingMeta);
      }
    } catch (_) {}
  }

  function clearForceDark() {
    stopObserver();
    currentAppliedMode = "off";
    try {
      const root = document.documentElement;
      if (root) {
        root.removeAttribute(ATTR_ROOT_MODE);
      }
      const existing = document.getElementById(STYLE_ID);
      if (existing && existing.parentNode) {
        existing.parentNode.removeChild(existing);
      }
    } catch (_) {}
    clearTaggedAttributes();
    removeLegacySchemeMeta();
    reportTopModeIfNeeded("off");
  }

  function upsertStyle(cssText) {
    try {
      let style = document.getElementById(STYLE_ID);
      if (style) {
        if (style.textContent !== cssText) {
          style.textContent = cssText;
        }
        return;
      }
      const parent = document.head || document.documentElement;
      if (!parent) return;
      style = document.createElement("style");
      style.id = STYLE_ID;
      style.textContent = cssText;
      parent.appendChild(style);
    } catch (_) {}
  }

  function darkenInputs() {
    try {
      const inputs = document.querySelectorAll("input, textarea, select");
      for (let i = 0; i < inputs.length && i < 300; i++) {
        const inp = inputs[i];
        if (!inp || inp.type === "hidden" || inp.type === "checkbox" || inp.type === "radio") {
          continue;
        }
        const style = window.getComputedStyle(inp);
        const bg = parseRgb(style.backgroundColor);
        const fg = parseRgb(style.color);
        if ((bg && luminanceOf(bg) > 0.44) || (!bg && fg && luminanceOf(fg) < 0.45)) {
          inp.setAttribute(ATTR_FD_INPUT, "1");
        }
      }
    } catch (_) {}
  }

  function markDarkTextNodes(rootEl, maxNodes) {
    try {
      const nodes = rootEl.querySelectorAll(
        "p, span, div, h1, h2, h3, h4, h5, h6, li, td, th, dt, dd, label, a, button, strong, b, em, i, code, pre, small, figcaption, blockquote"
      );
      const limit = Math.min(nodes.length, maxNodes || 400);
      for (let i = 0; i < limit; i++) {
        const node = nodes[i];
        if (!node || node.hasAttribute(ATTR_FD_FG)) continue;
        const style = window.getComputedStyle(node);
        const fg = parseRgb(style.color);
        if (fg && luminanceOf(fg) < 0.50) {
          node.setAttribute(ATTR_FD_FG, "1");
        }
      }
    } catch (_) {}
  }

  function markSmallDarkSvgIcons() {
    try {
      const svgs = document.querySelectorAll("svg");
      const limit = Math.min(svgs.length, 220);
      for (let i = 0; i < limit; i++) {
        const svg = svgs[i];
        if (!svg || svg.hasAttribute(ATTR_FD_ICON)) continue;
        if (svg.querySelector("image")) continue;
        const rect = svg.getBoundingClientRect();
        if (rect.width <= 0 || rect.height <= 0 || rect.width > 44 || rect.height > 44) continue;
        const color = parseRgb(window.getComputedStyle(svg).color);
        const fillAttr = String(svg.getAttribute("fill") || "").toLowerCase();
        const isExplicitDark =
          (color && luminanceOf(color) < 0.35) ||
          fillAttr === "#000" ||
          fillAttr === "#000000" ||
          fillAttr === "black";
        if (isExplicitDark) {
          svg.setAttribute(ATTR_FD_ICON, "1");
        }
      }
    } catch (_) {}
  }

  function runDynamicDarkPass(fullPage) {
    try {
      const body = document.body;
      if (!body || typeof window.getComputedStyle !== "function") return;

      darkenInputs();

      const containers = document.querySelectorAll(
        "main, section, article, aside, header, footer, nav, div, form, table, thead, tbody, tr, td, th, ul, ol, dialog, details, pre, blockquote, button, a"
      );
      const maxCheck = Math.min(containers.length, fullPage ? 1200 : 800);
      for (let i = 0; i < maxCheck; i++) {
        const el = containers[i];
        if (!el || el.nodeType !== 1 || el === document.documentElement || el === body) continue;
        const style = window.getComputedStyle(el);
        if (style.display === "none" || style.visibility === "hidden") continue;

        const bgImg = style.backgroundImage || "";
        const hasPhotoUrl = /url\(/i.test(bgImg) && !/data:image\/svg\+xml/i.test(bgImg);
        if (hasPhotoUrl) continue;

        const bg = parseRgb(style.backgroundColor);
        const isGradient = /gradient\(/i.test(bgImg);
        const lumThreshold = fullPage ? 0.44 : 0.56;

        if (!el.hasAttribute(ATTR_FD_BG)) {
          if ((bg && luminanceOf(bg) > lumThreshold) || (isGradient && (!bg || luminanceOf(bg) > 0.35))) {
            const rect = el.getBoundingClientRect();
            const tag = el.tagName;
            const isTopBar =
              (style.position === "fixed" || style.position === "sticky") &&
              rect.height <= 140 &&
              rect.width >= 160;
            const isSemantic =
              tag === "HEADER" ||
              tag === "NAV" ||
              tag === "FOOTER" ||
              tag === "TABLE" ||
              tag === "TR" ||
              tag === "TD" ||
              tag === "TH" ||
              tag === "FORM" ||
              tag === "DIALOG" ||
              tag === "DETAILS" ||
              tag === "PRE" ||
              tag === "MAIN" ||
              tag === "ARTICLE" ||
              tag === "BUTTON";
            if (isTopBar || isSemantic || fullPage || (rect.width >= 64 && rect.height >= 28)) {
              const parentLight =
                el.parentElement && el.parentElement.closest("[" + ATTR_FD_BG + "]") !== null;
              const role = isTopBar || tag === "HEADER" || tag === "NAV"
                ? "topbar"
                : parentLight
                ? "elevated"
                : "surface";
              el.setAttribute(ATTR_FD_BG, role);
              if (isGradient) {
                el.setAttribute(ATTR_FD_NOGRAD, "1");
              }
              if (!fullPage) {
                markDarkTextNodes(el, 180);
              }
            }
          }
        }

        if (!el.hasAttribute(ATTR_FD_BORDER)) {
          const borderRgb = parseRgb(style.borderTopColor) || parseRgb(style.borderBottomColor);
          if (borderRgb && luminanceOf(borderRgb) > 0.55) {
            el.setAttribute(ATTR_FD_BORDER, "1");
          }
        }
      }

      if (fullPage) {
        markDarkTextNodes(body, 1100);
        markSmallDarkSvgIcons();
      }
    } catch (_) {}
  }

  function schedulePass() {
    if (!isDarkMode || !forceDarkEnabled) return;
    if (mutationTimer) return;
    mutationTimer = setTimeout(function () {
      mutationTimer = null;
      if (!isDarkMode || !forceDarkEnabled) return;
      if (currentAppliedMode === "dynamic") {
        runDynamicDarkPass(true);
      } else if (currentAppliedMode === "selective") {
        runDynamicDarkPass(false);
      }
    }, 220);
  }

  function ensureObserver() {
    if (!observer && document.documentElement && typeof MutationObserver === "function") {
      observer = new MutationObserver(function () {
        schedulePass();
      });
      try {
        observer.observe(document.documentElement, {
          childList: true,
          subtree: true
        });
      } catch (_) {}
    }
    if (!scrollListenerAttached) {
      scrollListenerAttached = true;
      window.addEventListener("scroll", schedulePass, { passive: true });
    }
  }

  const SHARED_DYNAMIC_RULES =
    'html[' + ATTR_ROOT_MODE + '="dynamic"] {' +
    '  background-color: #131318 !important;' +
    '  color: #e6e6ee !important;' +
    '  color-scheme: dark !important;' +
    '  min-height: 100vh !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="dynamic"] body {' +
    '  background-color: #131318 !important;' +
    '  color: #e6e6ee !important;' +
    '  min-height: 100vh !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '="dynamic"] a {' +
    '  color: #8ab4f8 !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] [' + ATTR_FD_BG + '="surface"] {' +
    '  background-color: #17171e !important;' +
    '  border-color: #2f2f3a !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] [' + ATTR_FD_BG + '="elevated"] {' +
    '  background-color: #22222b !important;' +
    '  border-color: #3a3a47 !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] [' + ATTR_FD_BG + '="topbar"] {' +
    '  background-color: #1c1c24 !important;' +
    '  border-color: #33333f !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] [' + ATTR_FD_BORDER + '="1"] {' +
    '  border-color: #333340 !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] [' + ATTR_FD_NOGRAD + '="1"] {' +
    '  background-image: none !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] [' + ATTR_FD_FG + '="1"] {' +
    '  color: #e8e8ef !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] a[' + ATTR_FD_FG + '="1"] {' +
    '  color: #8ab4f8 !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] [' + ATTR_FD_INPUT + '="1"] {' +
    '  background-color: #22222c !important;' +
    '  color: #f1f1f6 !important;' +
    '  border-color: #464655 !important;' +
    '}\n' +
    'html[' + ATTR_ROOT_MODE + '] svg[' + ATTR_FD_ICON + '="1"] {' +
    '  filter: invert(0.88) hue-rotate(180deg) !important;' +
    '}';

  function applyForceDarkState(darkActive, forceActive) {
    isDarkMode = Boolean(darkActive);
    forceDarkEnabled = Boolean(forceActive);
    removeLegacySchemeMeta();

    if (!isDarkMode || !forceDarkEnabled) {
      clearForceDark();
      return;
    }

    const root = document.documentElement;
    if (!root) return;

    const alreadyDark = detectSelfDarkness();
    const targetMode = alreadyDark ? "selective" : "dynamic";
    if (currentAppliedMode !== targetMode) {
      clearTaggedAttributes();
    }
    currentAppliedMode = targetMode;
    root.setAttribute(ATTR_ROOT_MODE, targetMode);
    upsertStyle(SHARED_DYNAMIC_RULES);
    runDynamicDarkPass(targetMode === "dynamic");
    if (IS_TOP) {
      reportTopModeIfNeeded(targetMode);
    }
    ensureObserver();
  }

  function scheduleReevaluate(delayMs) {
    if (settleTimer) clearTimeout(settleTimer);
    settleTimer = setTimeout(function () {
      applyForceDarkState(isDarkMode, forceDarkEnabled);
    }, typeof delayMs === "number" ? delayMs : 180);
  }

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (!msg || typeof msg !== "object") return;
      if (msg.type === "apply_dark_mode") {
        isDarkMode = Boolean(msg.isDark);
        forceDarkEnabled = Boolean(msg.forceDark);
        applyForceDarkState(isDarkMode, forceDarkEnabled);
        scheduleReevaluate(140);
      } else if (msg.type === "top_frame_fd_mode" && !IS_TOP) {
        topFrameMode = String(msg.mode || "unknown");
        applyForceDarkState(isDarkMode, forceDarkEnabled);
      }
    });
  } catch (_) {}

  try {
    browser.runtime
      .sendMessage({ type: "get_dark_mode_state" })
      .then((res) => {
        if (res && typeof res === "object") {
          if (res.topMode) topFrameMode = String(res.topMode);
          applyForceDarkState(Boolean(res.isDark), Boolean(res.forceDark));
        }
      })
      .catch(() => {});
  } catch (_) {}

  if (typeof window.matchMedia === "function") {
    try {
      const mq = window.matchMedia("(prefers-color-scheme: dark)");
      if (typeof mq.addEventListener === "function") {
        mq.addEventListener("change", function () {
          scheduleReevaluate(120);
        });
      }
    } catch (_) {}
  }

  window.addEventListener("popstate", function () {
    scheduleReevaluate(180);
  });
  window.addEventListener("hashchange", function () {
    scheduleReevaluate(150);
  });

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", function () {
      applyForceDarkState(isDarkMode, forceDarkEnabled);
      scheduleReevaluate(220);
    });
  }
  window.addEventListener("load", function () {
    applyForceDarkState(isDarkMode, forceDarkEnabled);
    scheduleReevaluate(350);
  });
})();
