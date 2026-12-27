// Decides whether a saved login belongs to the page asking for it.
const { parse } = require('tldts');

function split(value, { allowBare = false } = {}) {
  let text = String(value || '').trim();
  const bare = allowBare && !/^[a-z][a-z0-9+.-]*:\/\//i.test(text);
  if (bare) text = `https://${text}`;
  let url;
  try { url = new URL(text); } catch { return null; }
  if (url.protocol !== 'http:' && url.protocol !== 'https:') return null;
  const host = url.hostname.replace(/\.$/, '');
  if (!host) return null;
  const { domain, isIcann, isPrivate } = parse(host, { allowPrivateDomains: true });
  // No registered domain: localhost, an IP address, or a name on the local network.
  const local = !domain || !(isIcann || isPrivate);
  return { host, port: url.port, scheme: url.protocol, bare, local, domain: local ? null : domain };
}

// Same registered domain (accounts.example.com and www.example.com), never part
// of a name. Local addresses must match exactly, including the port, because
// each port can be a different program. A login saved for https is not offered
// to an unencrypted page.
function matchSite(savedUrl, pageUrl) {
  const saved = split(savedUrl, { allowBare: true });
  const page = split(pageUrl);
  if (!saved || !page) return null;
  const exact = saved.host === page.host;
  if (saved.local || page.local) {
    if (!exact || saved.port !== page.port || (!saved.bare && saved.scheme !== page.scheme)) return null;
    return 'exact';
  }
  if (saved.domain !== page.domain) return null;
  if (saved.scheme === 'https:' && page.scheme !== 'https:') return null;
  return exact ? 'exact' : 'domain';
}

function siteLabel(savedUrl) {
  return split(savedUrl, { allowBare: true })?.host || String(savedUrl || '');
}

module.exports = { matchSite, siteLabel };
