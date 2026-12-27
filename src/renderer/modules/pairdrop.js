// Addresses for PairDrop (https://github.com/schlagmichdoch/PairDrop, GPL-3.0), which sends
// pages, text and files between devices. Shiira for Android builds the same ones: PairDrop.kt.
export const DEFAULT_PAIRDROP = 'https://pairdrop.net/';

/** A PairDrop server's address without query or fragment, or null if it can't be one. */
export function pairDropServer(input) {
  const text = String(input || '').trim();
  try {
    const url = new URL(/^[a-z][a-z\d+.-]*:\/\//i.test(text) ? text : `https://${text}`);
    if (!/^https?:$/.test(url.protocol) || !url.hostname || url.username || url.password) return null;
    return `${url.origin}${url.pathname.replace(/\/*$/, '/')}`;
  } catch { return null; }
}

export function isPairDropUrl(url, server) {
  try {
    const page = new URL(url), home = new URL(server);
    return page.origin === home.origin && page.pathname.startsWith(home.pathname);
  } catch { return false; }
}

/** Opens PairDrop with `text` ready to send. After the "#" it never reaches PairDrop's server. */
export function pairDropSendUrl(server, text) {
  const bytes = new TextEncoder().encode(text);
  return `${server}?base64text=hash#${btoa(String.fromCharCode(...bytes))}`;
}

export const pairDropPairUrl = server => `${server}?init=pair`;
