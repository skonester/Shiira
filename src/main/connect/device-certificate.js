'use strict';

// Creates a PeerPayload Connect device identity's signing half without the
// native engine: an Ed25519 key and a self-signed X.509 v3 certificate,
// written as <dir>/device.key (PKCS#8 PEM) and <dir>/device.crt (PEM). This
// stands in for PeerPayload's `ppkeygen`, which Shiira does not ship.
//
// Connect peers check only that a contact card's certificate parses, holds an
// Ed25519 key, and that its SHA-256 equals the device ID
// (protocol/device.js). The certificate is still correctly self-signed and
// carries the device name as its common name, like ppkeygen's.

const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

const ED25519_OID = [1, 3, 101, 112];
const COMMON_NAME_OID = [2, 5, 4, 3];

function derLength(length) {
  if (length < 0x80) return Buffer.from([length]);
  const bytes = [];
  for (let n = length; n > 0; n >>= 8) bytes.unshift(n & 0xff);
  return Buffer.from([0x80 | bytes.length, ...bytes]);
}

function der(tag, ...contents) {
  const body = Buffer.concat(contents);
  return Buffer.concat([Buffer.from([tag]), derLength(body.length), body]);
}

const sequence = (...items) => der(0x30, ...items);
const set = (...items) => der(0x31, ...items);

function oid(parts) {
  const bytes = [40 * parts[0] + parts[1]];
  for (const part of parts.slice(2)) {
    const chunk = [part & 0x7f];
    for (let n = part >> 7; n > 0; n >>= 7) chunk.unshift(0x80 | (n & 0x7f));
    bytes.push(...chunk);
  }
  return der(0x06, Buffer.from(bytes));
}

// A positive INTEGER from unsigned big-endian bytes.
function unsignedInteger(bytes) {
  const trimmed = bytes[0] === 0 ? bytes.subarray(1) : bytes;
  return der(0x02, trimmed[0] & 0x80 ? Buffer.concat([Buffer.from([0]), trimmed]) : trimmed);
}

// RFC 5280 4.1.2.5: UTCTime through 2049, GeneralizedTime after.
function time(date) {
  const iso = date.toISOString().replace(/[-:T]/g, '').slice(0, 14) + 'Z';
  return date.getUTCFullYear() < 2050 ? der(0x17, Buffer.from(iso.slice(2))) : der(0x18, Buffer.from(iso));
}

const name = (commonName) => sequence(set(sequence(oid(COMMON_NAME_OID), der(0x0c, Buffer.from(commonName, 'utf8')))));

// Returns { certDer, certPem, keyPem } for a new Ed25519 identity.
function createDeviceCertificate(commonName, { now = new Date() } = {}) {
  if (typeof commonName !== 'string' || !commonName.trim() || Buffer.byteLength(commonName) > 64) {
    throw new Error('name must be 1-64 bytes');
  }
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ed25519');
  const algorithm = sequence(oid(ED25519_OID));
  const subject = name(commonName.trim());
  const serial = crypto.randomBytes(16);
  serial[0] &= 0x7f;

  const tbs = sequence(
    der(0xa0, der(0x02, Buffer.from([2]))), // [0] version v3
    unsignedInteger(serial),
    algorithm,
    subject, // issuer: self-signed
    sequence(time(new Date(now.getTime() - 60_000)), der(0x18, Buffer.from('99991231235959Z'))), // RFC 5280: no expiry
    subject,
    publicKey.export({ type: 'spki', format: 'der' })
  );
  const signature = crypto.sign(null, tbs, privateKey);
  const certDer = sequence(tbs, algorithm, der(0x03, Buffer.from([0]), signature));
  const base64 = certDer.toString('base64').match(/.{1,64}/g).join('\n');

  return {
    certDer,
    certPem: `-----BEGIN CERTIFICATE-----\n${base64}\n-----END CERTIFICATE-----\n`,
    keyPem: privateKey.export({ type: 'pkcs8', format: 'pem' }),
  };
}

// Writes device.crt and device.key into dir, as ppkeygen does.
function writeDeviceCertificate(dir, commonName) {
  const { certPem, keyPem } = createDeviceCertificate(commonName);
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'device.key'), keyPem, { mode: 0o600 });
  fs.writeFileSync(path.join(dir, 'device.crt'), certPem);
}

module.exports = { createDeviceCertificate, writeDeviceCertificate };
