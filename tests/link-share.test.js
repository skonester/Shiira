const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { createDeviceCertificate } = require('../src/main/connect/device-certificate');
const { createLinkShareNode, shareableUrl, cleanTitle } = require('../src/main/connect/link-share-node');
const protocol = require('../src/main/connect/peerpayload/protocol');
const { seal } = require('../src/main/connect/peerpayload/core/envelope');
const { postEnvelope } = require('../src/main/connect/peerpayload/core/mailboxClient');
const { createIdentity, loadIdentity } = require('../src/main/connect/peerpayload/core/identity');
const { createMailbox } = require('./fixtures/peerpayload-mailbox/server');

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'shiira-link-share-'));
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
async function until(check, ms = 10000) {
  const end = Date.now() + ms;
  while (!check()) {
    if (Date.now() > end) throw new Error('timed out');
    await sleep(20);
  }
}

const mailboxes = [];
let mailboxA;
let mailboxB;
const nodes = [];

before(async () => {
  for (let i = 0; i < 2; i++) mailboxes.push(createMailbox({ log: { warn() {}, info() {}, error() {} } }));
  mailboxA = `http://127.0.0.1:${await mailboxes[0].listen(0, '127.0.0.1')}`;
  mailboxB = `http://127.0.0.1:${await mailboxes[1].listen(0, '127.0.0.1')}`;
});

after(async () => {
  for (const node of nodes) node.stop();
  for (const mailbox of mailboxes) await mailbox.close();
  fs.rmSync(tmp, { recursive: true, force: true });
});

function device(name, mailboxUrl) {
  const node = createLinkShareNode({ dir: path.join(tmp, name), mailboxUrl });
  const seen = { paired: [], links: [] };
  node.on('paired', contact => seen.paired.push(contact));
  node.on('link', link => seen.links.push(link));
  nodes.push(node);
  node.setup(name);
  return { node, seen };
}

test('device certificates are self-signed Ed25519 that Connect peers accept', () => {
  const { certDer, certPem, keyPem } = createDeviceCertificate('Shiira on Desk');
  const cert = new crypto.X509Certificate(certPem);
  assert.equal(cert.publicKey.asymmetricKeyType, 'ed25519');
  assert.ok(cert.verify(cert.publicKey), 'self-signature verifies');
  assert.match(cert.subject, /CN=Shiira on Desk/);
  assert.ok(new Date(cert.validTo) > new Date('9999-01-01'));
  assert.ok(cert.publicKey.equals(crypto.createPublicKey(crypto.createPrivateKey(keyPem))));
  const fingerprint = protocol.fingerprintOfDer(certDer);
  assert.ok(protocol.deviceKey(certDer.toString('base64'), fingerprint));
  assert.throws(() => createDeviceCertificate(''), /1-64 bytes/);
  assert.throws(() => createDeviceCertificate('x'.repeat(65)), /1-64 bytes/);
});

test('identities made without ppkeygen produce valid contact cards', () => {
  const identity = createIdentity({ dir: path.join(tmp, 'card-check'), name: 'Laptop' });
  const card = protocol.verifyCard(protocol.contactCard(loadIdentity(identity.dir)));
  assert.equal(card.name, 'Laptop');
  assert.equal(card.fp, identity.fingerprint);
});

test('only plain http(s) URLs are shareable', () => {
  assert.equal(shareableUrl('https://example.com/a b'), 'https://example.com/a%20b');
  assert.equal(shareableUrl('  http://example.com  '), 'http://example.com/');
  for (const bad of ['javascript:alert(1)', 'file:///etc/passwd', 'data:text/html,hi', 'shiira://settings',
    'https://user:pass@example.com/', 'not a url', '', null, 'https://x.example/' + 'a'.repeat(9000)]) {
    assert.equal(shareableUrl(bad), null, String(bad).slice(0, 40));
  }
  assert.equal(protocol.parseMessage({ type: 'shiira-link', linkId: 'abcdefgh', url: 'javascript:alert(1)' }), null);
});

test('titles are single-line and capped without splitting characters', () => {
  assert.equal(cleanTitle('  A\n\tpage\u0000 title '), 'A page title');
  assert.equal(cleanTitle('   '), undefined);
  assert.equal(cleanTitle(42), undefined);
  const long = cleanTitle('😀'.repeat(400));
  assert.equal(long.length, 300);
  assert.equal(long, '😀'.repeat(150));
});

test('two Shiira devices pair through invite links and share pages both ways', async () => {
  const desk = device('Desk', mailboxA);
  const phone = device('Phone', mailboxB);
  await until(() => desk.node.status().connected && phone.node.status().connected);

  const { link } = desk.node.createInvite();
  assert.ok(link.startsWith(protocol.LINK_PREFIX));
  const pending = await phone.node.addContact(link);
  assert.equal(pending.status, 'pending');
  await until(() => desk.seen.paired.length && phone.seen.paired.length);

  const deskFp = desk.node.status().fingerprint;
  const phoneFp = phone.node.status().fingerprint;
  assert.equal(desk.seen.paired[0].safetyCode, phone.seen.paired[0].safetyCode, 'both sides show the same safety code');
  assert.equal(phone.node.contacts()[0].status, 'paired');

  await desk.node.sendLink(phoneFp, { url: 'https://example.com/article?x=1', title: 'An\narticle' });
  await until(() => phone.seen.links.length === 1);
  assert.deepEqual(
    { url: phone.seen.links[0].url, title: phone.seen.links[0].title, from: phone.seen.links[0].from },
    { url: 'https://example.com/article?x=1', title: 'An article', from: { fp: deskFp, name: 'Desk' } }
  );

  await phone.node.sendLink(deskFp, { url: 'http://example.org/' });
  await until(() => desk.seen.links.length === 1);
  assert.equal(desk.seen.links[0].title, null);

  await assert.rejects(desk.node.sendLink(phoneFp, { url: 'javascript:alert(1)' }), /http and https/);
  await assert.rejects(desk.node.sendLink('0'.repeat(64), { url: 'https://example.com/' }), /not paired/);

  // The invite is single-use: a third device can't reuse it.
  const stranger = device('Stranger', mailboxA);
  await until(() => stranger.node.status().connected);
  await stranger.node.addContact(link);
  await sleep(300);
  assert.equal(desk.node.contacts().length, 1);
  assert.equal(stranger.seen.paired.length, 0);
});

test('turning sharing off and on again reconnects and keeps pairings', async () => {
  const desk = device('Desk3', mailboxA);
  const phone = device('Phone3', mailboxA);
  await until(() => desk.node.status().connected && phone.node.status().connected);
  await phone.node.addContact(desk.node.createInvite().link);
  await until(() => desk.seen.paired.length && phone.seen.paired.length);

  desk.node.stop();
  assert.equal(desk.node.status().connected, false);
  // Sent while the desk is offline: the mailbox holds it.
  await phone.node.sendLink(desk.node.status().fingerprint, { url: 'https://example.com/while-off' });
  desk.node.start();
  await until(() => desk.seen.links.length === 1);
  assert.equal(desk.seen.links[0].url, 'https://example.com/while-off');
  assert.equal(desk.node.contacts()[0].status, 'paired');
});

test('links from unpaired devices and redelivered copies are ignored', async () => {
  const desk = device('Desk2', mailboxA);
  await until(() => desk.node.status().connected);
  const deskFp = desk.node.status().fingerprint;
  const deskCard = protocol.verifyCard(protocol.contactCard(loadIdentity(path.join(tmp, 'Desk2'))));

  // A device that knows Desk's card but never paired.
  const outsiderIdentity = createIdentity({ dir: path.join(tmp, 'outsider'), name: 'Outsider' });
  const payload = protocol.makeMessage('shiira-link', { linkId: 'outsider-link-1', url: 'https://evil.example/' });
  await postEnvelope(mailboxA, seal({ identity: outsiderIdentity, recipient: deskCard, payload }));
  await sleep(300);
  assert.equal(desk.seen.links.length, 0);

  // A paired device sending the same linkId twice is shown once.
  const phone = device('Phone2', mailboxA);
  await until(() => phone.node.status().connected);
  await phone.node.addContact(desk.node.createInvite().link);
  await until(() => desk.seen.paired.length && phone.seen.paired.length);
  const phoneIdentity = loadIdentity(path.join(tmp, 'Phone2'));
  const again = protocol.makeMessage('shiira-link', { linkId: 'same-link-id', url: 'https://example.com/' });
  await postEnvelope(mailboxA, seal({ identity: phoneIdentity, recipient: deskCard, payload: again }));
  await postEnvelope(mailboxA, seal({ identity: phoneIdentity, recipient: deskCard, payload: again }));
  await until(() => desk.seen.links.length >= 1);
  await sleep(300);
  assert.equal(desk.seen.links.length, 1);
  assert.equal(desk.seen.links[0].from.fp, phone.node.status().fingerprint);
  assert.ok(deskFp);
});
