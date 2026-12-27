const test = require('node:test');
const assert = require('node:assert/strict');
const load = () => import('../src/renderer/modules/pairdrop.js');

test('PairDrop server addresses are cleaned up, and bad ones refused', async () => {
  const { pairDropServer } = await load();
  assert.equal(pairDropServer('pairdrop.net'), 'https://pairdrop.net/');
  assert.equal(pairDropServer(' https://my.host/drop?x=1#y '), 'https://my.host/drop/');
  assert.equal(pairDropServer('http://192.168.1.5:3000'), 'http://192.168.1.5:3000/');
  for (const bad of ['', null, 'javascript:alert(1)', 'file:///C:/x', 'https://user:pass@host/', 'not a host']) assert.equal(pairDropServer(bad), null, String(bad));
});

// The same addresses are expected in PairDropTest.kt.
test('a page to send travels only after the "#", which browsers never send to a server', async () => {
  const { pairDropSendUrl, pairDropPairUrl, DEFAULT_PAIRDROP } = await load();
  assert.equal(pairDropSendUrl(DEFAULT_PAIRDROP, 'https://example.com/a?b=1'), 'https://pairdrop.net/?base64text=hash#aHR0cHM6Ly9leGFtcGxlLmNvbS9hP2I9MQ==');
  const url = new URL(pairDropSendUrl(DEFAULT_PAIRDROP, 'https://example.com/ü'));
  assert.equal(url.search, '?base64text=hash');
  assert.equal(Buffer.from(url.hash.slice(1), 'base64').toString('utf8'), 'https://example.com/ü');
  assert.equal(pairDropPairUrl(DEFAULT_PAIRDROP), 'https://pairdrop.net/?init=pair');
});

test('only pages on the chosen server count as PairDrop', async () => {
  const { isPairDropUrl } = await load();
  assert.equal(isPairDropUrl('https://pairdrop.net/?init=pair', 'https://pairdrop.net/'), true);
  assert.equal(isPairDropUrl('https://pairdrop.net.evil.com/', 'https://pairdrop.net/'), false);
  assert.equal(isPairDropUrl('https://my.host/other', 'https://my.host/drop/'), false);
  assert.equal(isPairDropUrl('', 'https://pairdrop.net/'), false);
});
