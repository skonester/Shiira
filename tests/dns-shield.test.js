const test = require('node:test');
const assert = require('node:assert/strict');
const DnsShield = require('../src/main/dns-shield');

const referer = (url, headers) => {
  const shield = new DnsShield();
  shield.enabled = true;
  return shield.getPrivacyHeaders({ url, referrer: 'https://from.example/private?q=1' }, headers);
};

test('Shield shortens a Referer sent to another site, and never makes one up', () => {
  const page = 'https://from.example/private?q=1';
  assert.deepEqual(referer('https://bank.example/pay', { Referer: page }), { Referer: 'https://from.example/' });
  assert.deepEqual(referer('https://bank.example/pay', { referer: page }), { referer: 'https://from.example/' });
  assert.deepEqual(referer('https://from.example/next', { Referer: page }), { Referer: page });
  assert.deepEqual(referer('https://bank.example/pay', {}), {}, 'a page that sends no Referer stays silent');
});
