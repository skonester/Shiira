'use strict';

// One Shiira device on PeerPayload Connect, for sharing page links between
// paired Shiira browsers. Adapted from PeerPayload's connect/core/node.js
// (Apache-2.0): same identity, contacts, pairing links, envelopes and mailbox,
// without file transfers or the native engine, plus the "shiira-link" message.
// Nothing here knows about Electron.
//
// Events (node.on):
//   "status"    { connected }                       mailbox connection changed
//   "contacts"  [contact, ...]                      contact list changed
//   "paired"    contact                             a pairing completed
//   "link"      { linkId, url, title, from, receivedAt }  a paired device sent a page
//   "log"       message

const crypto = require('crypto');
const { EventEmitter } = require('events');

const { makeMessage, parseMessage } = require('./peerpayload/protocol');
const { createIdentity, loadIdentity, hasIdentity, contactCard, safetyCode } = require('./peerpayload/core/identity');
const { seal } = require('./peerpayload/core/envelope');
const { createInvite, parseInvite } = require('./peerpayload/core/pairing');
const { openContacts } = require('./peerpayload/core/contacts');
const { postEnvelope, createMailboxClient } = require('./peerpayload/core/mailboxClient');

const DEFAULT_MAILBOX_URL = 'https://peerpayload-connect-mailbox.onrender.com';
const PAIR_RETRY_MS = 60_000;
const MAX_TITLE_LENGTH = 300;
const MAX_URL_LENGTH = 8192;
const SEEN_LINK_LIMIT = 500;

// A link Shiira is willing to send or offer to open: absolute http(s) only,
// no credentials. Returns the normalized URL string or null.
function shareableUrl(value) {
  if (typeof value !== 'string' || value.length > MAX_URL_LENGTH) return null;
  let parsed;
  try {
    parsed = new URL(value.trim());
  } catch {
    return null;
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return null;
  if (parsed.username || parsed.password) return null;
  const href = parsed.href;
  return href.length <= MAX_URL_LENGTH && !/\s/.test(href) ? href : null;
}

function cleanTitle(value) {
  if (typeof value !== 'string') return undefined;
  // Strip control characters and collapse whitespace; drop if empty.
  const text = value.replace(/[\u0000-\u001f\u007f]+/g, ' ').replace(/\s+/g, ' ').trim();
  if (!text) return undefined;
  // Cut by whole code points so a surrogate pair is never split.
  let out = '';
  for (const ch of text) {
    if (out.length + ch.length > MAX_TITLE_LENGTH) break;
    out += ch;
  }
  return out;
}

function createLinkShareNode({ dir, mailboxUrl = DEFAULT_MAILBOX_URL, pairRetryMs = PAIR_RETRY_MS }) {
  const events = new EventEmitter();
  let identity = null;
  let contacts = null;
  let client = null;
  let connected = false;
  let pairTimer = null;
  const seenLinks = new Set();

  const emit = (name, data) => events.emit(name, data);
  const log = message => emit('log', message);

  const contactView = c => c && { ...c, safetyCode: safetyCode(identity.fingerprint, c.fp) };
  const listContacts = () => contacts.list().map(contactView);
  const contactsChanged = () => emit('contacts', listContacts());

  function requireStarted() {
    if (!identity) throw new Error('this device has no identity yet');
  }

  // Contacts may collect their messages at a different mailbox from ours.
  function sendEnvelope(envelope) {
    const url = contacts.get(envelope.to)?.mailbox || mailboxUrl;
    if (!url) throw new Error('no mailbox configured');
    return postEnvelope(url, envelope);
  }

  function sendMessage(card, type, fields) {
    return sendEnvelope(seal({ identity, recipient: card, payload: makeMessage(type, fields) }));
  }

  function pairRequest(secret) {
    return { secret, card: contactCard(identity), ...(mailboxUrl && { mailbox: mailboxUrl }) };
  }

  function resendPairRequests() {
    for (const { fp, secret } of contacts.pendingPairings()) {
      sendMessage(contacts.card(fp), 'pair-request', pairRequest(secret))
        .catch(err => log(`pair request to ${fp.slice(0, 8)} not sent yet: ${err.message}`));
    }
  }

  function rememberLink(linkId) {
    seenLinks.add(linkId);
    if (seenLinks.size > SEEN_LINK_LIMIT) seenLinks.delete(seenLinks.values().next().value);
  }

  async function onEnvelope({ from, payload }) {
    const message = parseMessage(payload);
    if (!message) return;

    if (message.type === 'pair-request') {
      if (message.card.fp !== from) return;
      const existing = contacts.get(from);
      // Already paired (e.g. our answer was lost): just answer again.
      if (existing?.status !== 'paired') {
        if (!contacts.consumeInvite(message.secret, from)) {
          return log(`ignored a pair request from ${message.card.name}: invite unknown, used or expired`);
        }
        contacts.upsert(message.card, 'paired', { mailbox: message.mailbox });
        contactsChanged();
        emit('paired', contactView(contacts.get(from)));
      }
      await sendMessage(contacts.card(from), 'pair-accept');
    } else if (message.type === 'pair-accept') {
      // Only someone whose invite we answered can accept.
      if (contacts.get(from)?.status !== 'pending') return;
      contacts.upsert(contacts.card(from), 'paired');
      contactsChanged();
      emit('paired', contactView(contacts.get(from)));
    } else if (message.type === 'shiira-link') {
      const contact = contacts.get(from);
      if (contact?.status !== 'paired') return log(`ignored a link from unpaired device ${from.slice(0, 8)}`);
      if (seenLinks.has(message.linkId)) return;
      const url = shareableUrl(message.url);
      if (!url) return log(`ignored a link from ${contact.name}: not an http(s) URL`);
      rememberLink(message.linkId);
      emit('link', {
        linkId: message.linkId,
        url,
        title: cleanTitle(message.title) ?? null,
        from: { fp: contact.fp, name: contact.name },
        receivedAt: Date.now(),
      });
    }
  }

  // Loads the identity once, then (re)connects to the mailbox. Safe to call
  // again after stop().
  function start() {
    if (client) return;
    if (!identity) {
      if (!hasIdentity(dir)) return;
      identity = loadIdentity(dir);
      contacts = openContacts(dir);
    }

    if (mailboxUrl) {
      client = createMailboxClient({
        url: mailboxUrl,
        identity,
        onEnvelope,
        log,
        onStatus: (state, detail) => {
          if (detail) log(`mailbox: ${detail}`);
          if ((state === 'connected') !== connected) {
            connected = state === 'connected';
            emit('status', { connected });
          }
          if (state === 'connected') resendPairRequests();
        },
      });
      client.start();
      pairTimer = setInterval(resendPairRequests, pairRetryMs);
      pairTimer.unref?.();
    }
  }

  function stop() {
    clearInterval(pairTimer);
    pairTimer = null;
    client?.stop();
    client = null;
    if (connected) {
      connected = false;
      emit('status', { connected });
    }
  }

  return {
    on: (name, fn) => events.on(name, fn),
    off: (name, fn) => events.off(name, fn),
    start,
    stop,
    reconnectNow() {
      client?.reconnectNow();
    },

    status() {
      return {
        hasIdentity: Boolean(identity),
        name: identity?.name ?? null,
        fingerprint: identity?.fingerprint ?? null,
        mailboxUrl,
        connected,
      };
    },

    // Creates this device's identity (once) and starts it.
    setup(name) {
      if (identity || hasIdentity(dir)) throw new Error('this device already has an identity');
      createIdentity({ dir, name });
      start();
      return this.status();
    },

    // A one-time link (24 h by default) for another device to pair with this one.
    createInvite({ ttlMs } = {}) {
      requireStarted();
      if (!mailboxUrl) throw new Error('no mailbox configured');
      const invite = createInvite(identity, { mailbox: mailboxUrl, ttlMs });
      contacts.addInvite(invite);
      return { link: invite.link, expiresAt: invite.expiresAt };
    },

    // Adds the device behind someone's invite link and asks it to pair.
    async addContact(link) {
      requireStarted();
      const invite = parseInvite(link);
      if (invite.card.fp === identity.fingerprint) throw new Error("that's this device's own pairing link");
      contacts.upsert(invite.card, 'pending', {
        mailbox: invite.mailbox,
        pairing: { secret: invite.secret, expiresAt: invite.expiresAt },
      });
      contactsChanged();
      await sendMessage(invite.card, 'pair-request', pairRequest(invite.secret))
        .catch(err => log(`pair request not sent yet, will retry: ${err.message}`));
      return contactView(contacts.get(invite.card.fp));
    },

    contacts() {
      requireStarted();
      return listContacts();
    },

    removeContact(fp) {
      requireStarted();
      const removed = contacts.remove(fp);
      contactsChanged();
      return removed;
    },

    // Sends a page to a paired device. Resolves once the mailbox has it.
    async sendLink(fp, { url, title } = {}) {
      requireStarted();
      const contact = contacts.get(fp);
      if (contact?.status !== 'paired') throw new Error('that device is not paired');
      const safeUrl = shareableUrl(url);
      if (!safeUrl) throw new Error('only http and https pages can be sent');
      const linkId = crypto.randomBytes(16).toString('base64url');
      const fields = { linkId, url: safeUrl };
      const cleaned = cleanTitle(title);
      if (cleaned) fields.title = cleaned;
      await sendMessage(contacts.card(fp), 'shiira-link', fields);
      return { linkId };
    },
  };
}

module.exports = { createLinkShareNode, shareableUrl, cleanTitle, DEFAULT_MAILBOX_URL };
