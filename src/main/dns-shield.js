// Adapted from Silver Browser (github.com/nichin-labs/silver) by Hitroo Labs — Apache License 2.0.
// See THIRD_PARTY_NOTICES/APACHE-2.0.txt. Ghost AI agent not included.
//
// Shiira Shield - Encrypted DNS (DNS-over-HTTPS) + tracking-header stripping.

const { app } = require('electron');

// Cloudflare DoH endpoints
const DOH_SERVERS = [
  'https://cloudflare-dns.com/dns-query',
  'https://1.1.1.1/dns-query',
  'https://1.0.0.1/dns-query'
];

class DnsShield {
  constructor() {
    this.enabled = false;
    this.currentIp = '';
    this.currentLocation = '';
  }

  enable() {
    this.enabled = true;

    // 'secure' never falls back to the network's own DNS. If Cloudflare can't be
    // reached, pages don't load until Shield is turned off.
    app.configureHostResolver({
      secureDnsMode: 'secure',
      secureDnsServers: DOH_SERVERS
    });

    this.refreshStatus().catch(() => {});
    console.log('[Shield] Enabled - DNS-over-HTTPS via Cloudflare 1.1.1.1');
  }

  disable() {
    this.enabled = false;
    app.configureHostResolver({
      secureDnsMode: 'off',
      secureDnsServers: []
    });
    console.log('[Shield] Disabled');
  }

  isEnabled() {
    return this.enabled;
  }

  /**
   * Strip known tracking headers and trim cross-origin referrers.
   * Called from installBrowserHeaderOverrides' onBeforeSendHeaders callback.
   */
  getPrivacyHeaders(details, headers) {
    if (!this.enabled) return headers;

    delete headers['x-client-data'];
    delete headers['X-Client-Data'];
    delete headers['x-chrome-uma-enabled'];
    delete headers['x-chrome-variations'];

    // Tell other sites which site the visitor came from, but not which page.
    // Never add a Referer the page left out, or name a site that isn't the real one.
    const name = Object.keys(headers).find(key => key.toLowerCase() === 'referer');
    if (name) {
      try {
        const from = new URL(headers[name]).origin;
        if (from !== new URL(details.url).origin) headers[name] = from + '/';
      } catch (e) {
        delete headers[name];
      }
    }

    return headers;
  }

  async refreshStatus() {
    try {
      const resp = await fetch('https://1.1.1.1/cdn-cgi/trace');
      const text = await resp.text();
      for (const line of text.split('\n')) {
        if (line.startsWith('ip=')) this.currentIp = line.slice(3);
        if (line.startsWith('loc=')) this.currentLocation = line.slice(4);
      }
    } catch (e) {
      // Network unavailable - keep last known status
    }
  }

  async getStatus() {
    await this.refreshStatus();

    let latency = 0;
    try {
      const start = Date.now();
      await fetch('https://1.1.1.1/cdn-cgi/trace', { method: 'HEAD' });
      latency = Date.now() - start;
    } catch (e) {
      // Network unavailable
    }

    return {
      enabled: this.enabled,
      dohEnabled: this.enabled,
      ip: this.currentIp,
      location: this.currentLocation,
      latency
    };
  }
}

module.exports = DnsShield;
