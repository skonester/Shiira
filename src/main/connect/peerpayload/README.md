# Vendored PeerPayload Connect code

Source: PeerPayload (PeerPayload Connect, https://github.com/Aditya-Karn234/PeerPayload), Copyright 2026 Aditya Karn,
licensed under the Apache License, Version 2.0. See `LICENSE` and `NOTICE`
in this folder.

Copied from a local checkout of the PeerPayload monorepo on 2026-12-20 (not a
git checkout, so no upstream commit is recorded):

- `protocol/*.js` from `protocol/`
- `core/{identity,envelope,pairing,contacts,mailboxClient}.js` from `connect/core/`

Changes made for Shiira:

- All files: `require("peerpayload-protocol")` now points to `../protocol`.
- `core/identity.js`: `createIdentity` creates the Ed25519 device
  certificate with `src/main/connect/device-certificate.js` instead of running
  the native `ppkeygen` binary, and no longer takes `keygenPath`.
- `protocol/messages.js`: adds the `shiira-link` message type.

Shiira does not ship the native transfer engine, `connect/core/transfers.js`
or `connect/core/node.js`. `src/main/connect/link-share-node.js` is adapted
from `node.js`.
