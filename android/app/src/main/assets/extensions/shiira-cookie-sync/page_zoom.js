/*
 * Shiira GeckoView Live Page Zoom content script.
 * Applies user-selected zoom (50% - 200%) smoothly via standard CSS :root zoom
 * (natively supported in Gecko 126+ / GeckoView 133) with live updates across all tabs.
 */
(function () {
  "use strict";

  const STYLE_ID = "__shiira_page_zoom__";
  let currentZoomPercent = 100;

  function applyZoom(percent) {
    const numeric = Number(percent);
    const clamped = Number.isFinite(numeric)
      ? Math.max(50, Math.min(200, Math.round(numeric)))
      : 100;
    currentZoomPercent = clamped;

    try {
      const existing = document.getElementById(STYLE_ID);
      if (clamped === 100) {
        if (existing && existing.parentNode) {
          existing.parentNode.removeChild(existing);
        }
        return;
      }

      const factor = (clamped / 100).toFixed(2);
      const cssText = ":root { zoom: " + factor + " !important; }";
      if (existing) {
        if (existing.textContent !== cssText) {
          existing.textContent = cssText;
        }
        return;
      }

      const parent = document.head || document.documentElement;
      if (!parent) return;
      const style = document.createElement("style");
      style.id = STYLE_ID;
      style.textContent = cssText;
      parent.appendChild(style);
    } catch (_) {}
  }

  function findTargetVideo() {
    try {
      const videos = Array.from(document.querySelectorAll("video"));
      if (!videos.length) return null;
      const playing = videos.find((v) => !v.paused && !v.ended && v.readyState > 0);
      if (playing) return playing;
      let best = videos[0];
      let bestArea = -1;
      for (let i = 0; i < videos.length; i++) {
        const v = videos[i];
        const rect = v.getBoundingClientRect ? v.getBoundingClientRect() : null;
        const area = rect ? Math.max(0, rect.width) * Math.max(0, rect.height) : 0;
        if (area > bestArea || (v.readyState > 0 && best.readyState === 0)) {
          bestArea = area;
          best = v;
        }
      }
      return best;
    } catch (_) {
      return null;
    }
  }

  function serializeVideoState(video) {
    if (!video) {
      return {
        found: false,
        currentTimeMs: 0,
        durationMs: 0,
        paused: true,
        muted: false,
        playbackRate: 1.0
      };
    }
    const rawCur = Number(video.currentTime);
    const rawDur = Number(video.duration);
    const curMs = Number.isFinite(rawCur) && rawCur >= 0 ? Math.round(rawCur * 1000) : 0;
    const durMs = Number.isFinite(rawDur) && rawDur > 0 ? Math.round(rawDur * 1000) : 0;
    const rate = Number.isFinite(Number(video.playbackRate)) && video.playbackRate > 0 ? Number(video.playbackRate) : 1.0;
    return {
      found: true,
      currentTimeMs: curMs,
      durationMs: durMs,
      paused: Boolean(video.paused || video.ended),
      muted: Boolean(video.muted),
      playbackRate: rate
    };
  }

  function handleVideoCommand(msg) {
    const video = findTargetVideo();
    if (!video) return serializeVideoState(null);
    try {
      const cmd = String(msg.command || "");
      if (cmd === "play") {
        const p = video.play();
        if (p && typeof p.catch === "function") p.catch(() => {});
      } else if (cmd === "pause") {
        video.pause();
      } else if (cmd === "togglePlay") {
        if (video.paused || video.ended) {
          const p = video.play();
          if (p && typeof p.catch === "function") p.catch(() => {});
        } else {
          video.pause();
        }
      } else if (cmd === "seekBy") {
        const deltaSec = Number(msg.deltaMs || 0) / 1000;
        const dur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : Infinity;
        video.currentTime = Math.max(0, Math.min(dur, (video.currentTime || 0) + deltaSec));
      } else if (cmd === "seekTo") {
        const posSec = Math.max(0, Number(msg.positionMs || 0) / 1000);
        const dur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : Infinity;
        video.currentTime = Math.min(dur, posSec);
      } else if (cmd === "setMuted") {
        video.muted = Boolean(msg.muted);
      } else if (cmd === "setSpeed") {
        const rate = Number(msg.speed);
        if (Number.isFinite(rate) && rate >= 0.25 && rate <= 4.0) {
          video.playbackRate = rate;
        }
      }
    } catch (_) {}
    return serializeVideoState(video);
  }

  function captureDomSnapshotHtml() {
    try {
      const docEl = document.documentElement;
      if (!docEl) return null;
      const clone = docEl.cloneNode(true);
      const scripts = clone.querySelectorAll("script, link[rel='preload'][as='script'], style#__shiira_force_dark__");
      scripts.forEach((node) => {
        if (node && node.parentNode) node.parentNode.removeChild(node);
      });
      clone.removeAttribute("data-shiira-fd");
      let head = clone.querySelector("head");
      if (!head) {
        head = document.createElement("head");
        clone.insertBefore(head, clone.firstChild);
      }
      if (!head.querySelector("meta[charset]")) {
        const charsetMeta = document.createElement("meta");
        charsetMeta.setAttribute("charset", "utf-8");
        head.insertBefore(charsetMeta, head.firstChild);
      }
      if (!head.querySelector("base") && window.location && window.location.href) {
        const baseEl = document.createElement("base");
        baseEl.setAttribute("href", window.location.href);
        head.insertBefore(baseEl, head.firstChild);
      }
      const html = "<!DOCTYPE html>\n" + clone.outerHTML;
      if (html.length > 2600000) {
        return html.slice(0, 2600000);
      }
      return html;
    } catch (_) {
      return null;
    }
  }

  async function inspectWebManifestInPage() {
    try {
      const link = document.querySelector('link[rel~="manifest"]');
      const rawHref = link ? String(link.getAttribute("href") || "").trim() : "";
      if (!rawHref) return { ok: false };
      const manifestUrl = new URL(rawHref, window.location.href).href;
      if (!/^https?:\/\//i.test(manifestUrl)) return { ok: false };
      const resp = await fetch(manifestUrl, { credentials: "include" });
      if (!resp || !resp.ok) return { ok: false };
      const json = await resp.json();
      if (!json || typeof json !== "object") return { ok: false };
      const name = String(json.name || json.short_name || "").trim();
      const shortName = String(json.short_name || name || "").trim();
      let startUrl = window.location.href;
      if (json.start_url) {
        try {
          startUrl = new URL(String(json.start_url), manifestUrl).href;
        } catch (_) {}
      }
      const themeColor = json.theme_color ? String(json.theme_color).trim() : "";
      return {
        ok: true,
        name: name,
        shortName: shortName,
        startUrl: startUrl,
        themeColor: themeColor
      };
    } catch (_) {
      return { ok: false };
    }
  }

  function parseMaxIconSize(sizesAttr) {
    try {
      const raw = String(sizesAttr || "").trim().toLowerCase();
      if (!raw) return 0;
      if (raw === "any") return 512;
      let best = 0;
      const parts = raw.split(/\s+/);
      for (let i = 0; i < parts.length; i++) {
        const m = parts[i].match(/^(\d+)x(\d+)$/);
        if (m) {
          const dim = Math.max(Number(m[1]), Number(m[2]));
          if (Number.isFinite(dim) && dim > best) best = dim;
        }
      }
      return best;
    } catch (_) {
      return 0;
    }
  }

  function isLikelySvgIcon(href, typeAttr) {
    const t = String(typeAttr || "").toLowerCase();
    const u = String(href || "").toLowerCase();
    return (
      t.indexOf("svg") !== -1 ||
      u.indexOf("data:image/svg+xml") === 0 ||
      /\.svg(?:$|[?#])/i.test(u)
    );
  }

  async function extractPageIconsInPage() {
    const rasterCandidates = [];
    const seen = Object.create(null);
    let svgUrl = "";
    let hasSvgIcon = false;

    function pushRaster(rawUrl, sizeScore, isAppleTouch, isIco) {
      if (!rawUrl) return;
      let abs = "";
      try {
        abs = new URL(String(rawUrl).trim(), window.location.href).href;
      } catch (_) {
        return;
      }
      if (!/^https?:\/\//i.test(abs)) return;
      if (seen[abs]) return;
      seen[abs] = true;
      let score = sizeScore || 0;
      if (isAppleTouch && score === 0) score = 140;
      if (!isIco && score === 0) score = 48;
      if (isIco && score === 0) score = 16;
      rasterCandidates.push({ url: abs, score: score, isIco: Boolean(isIco) });
    }

    try {
      const links = document.querySelectorAll('link[rel*="icon"]');
      for (let i = 0; i < links.length; i++) {
        const link = links[i];
        const rel = String(link.getAttribute("rel") || "").toLowerCase();
        const href = String(link.getAttribute("href") || "").trim();
        if (!href) continue;
        if (rel.indexOf("mask-icon") !== -1) continue;
        const typeAttr = String(link.getAttribute("type") || "").toLowerCase();
        if (isLikelySvgIcon(href, typeAttr)) {
          hasSvgIcon = true;
          if (!svgUrl) {
            try {
              svgUrl = new URL(href, window.location.href).href;
            } catch (_) {}
          }
          continue;
        }
        const isApple = rel.indexOf("apple-touch-icon") !== -1;
        const isIco = typeAttr.indexOf("icon") !== -1 && /\.ico(?:$|[?#])/i.test(href);
        const maxDim = parseMaxIconSize(link.getAttribute("sizes"));
        pushRaster(href, maxDim, isApple, isIco);
      }

      const bestSoFar = rasterCandidates.reduce((m, c) => Math.max(m, c.score), 0);
      if (bestSoFar < 48) {
        const manifestLink = document.querySelector('link[rel~="manifest"]');
        const manifestHref = manifestLink ? String(manifestLink.getAttribute("href") || "").trim() : "";
        if (manifestHref) {
          try {
            const manifestUrl = new URL(manifestHref, window.location.href).href;
            if (/^https?:\/\//i.test(manifestUrl)) {
              const resp = await fetch(manifestUrl, { credentials: "include" });
              if (resp && resp.ok) {
                const json = await resp.json();
                if (json && Array.isArray(json.icons)) {
                  for (let j = 0; j < json.icons.length; j++) {
                    const ic = json.icons[j];
                    if (!ic || !ic.src) continue;
                    const icSrc = String(ic.src).trim();
                    const icType = String(ic.type || "").toLowerCase();
                    if (isLikelySvgIcon(icSrc, icType)) {
                      hasSvgIcon = true;
                      continue;
                    }
                    const sz = parseMaxIconSize(ic.sizes);
                    if (sz <= 512) {
                      try {
                        const absIc = new URL(icSrc, manifestUrl).href;
                        pushRaster(absIc, sz || 96, false, /\.ico(?:$|[?#])/i.test(absIc));
                      } catch (_) {}
                    }
                  }
                }
              }
            }
          } catch (_) {}
        }
      }
    } catch (_) {}

    rasterCandidates.sort((a, b) => {
      if (b.score !== a.score) return b.score - a.score;
      if (a.isIco !== b.isIco) return a.isIco ? 1 : -1;
      return 0;
    });

    return {
      ok: rasterCandidates.length > 0 || hasSvgIcon,
      icons: rasterCandidates.slice(0, 6).map((c) => c.url),
      svgUrl: svgUrl,
      hasSvgIcon: hasSvgIcon
    };
  }

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (!msg || typeof msg !== "object") return undefined;
      if (msg.type === "apply_page_zoom") {
        applyZoom(msg.zoomPercent);
        return undefined;
      }
      if (msg.type === "dom_video_query") {
        return Promise.resolve(serializeVideoState(findTargetVideo()));
      }
      if (msg.type === "dom_video_command") {
        return Promise.resolve(handleVideoCommand(msg));
      }
      if (msg.type === "capture_dom_snapshot") {
        const html = captureDomSnapshotHtml();
        return Promise.resolve({
          ok: Boolean(html && html.length > 0),
          html: html || "",
          title: document.title || ""
        });
      }
      if (msg.type === "inspect_web_manifest") {
        return inspectWebManifestInPage();
      }
      if (msg.type === "extract_page_icons") {
        return extractPageIconsInPage();
      }
      return undefined;
    });
  } catch (_) {}

  try {
    browser.runtime
      .sendMessage({ type: "get_zoom_percent" })
      .then((res) => {
        if (res && typeof res.zoomPercent === "number") {
          applyZoom(res.zoomPercent);
        }
      })
      .catch(() => {});
  } catch (_) {}

  if (document.readyState === "loading") {
    document.addEventListener(
      "DOMContentLoaded",
      function () {
        if (currentZoomPercent !== 100) {
          applyZoom(currentZoomPercent);
        }
      },
      { once: true }
    );
  }
})();
