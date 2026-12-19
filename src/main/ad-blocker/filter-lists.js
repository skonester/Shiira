// Keeps the downloaded ad-block lists current. The one-day lifetime follows
// Silas (MIT). See THIRD_PARTY_NOTICES/silas-MIT.txt.
const fs = require('node:fs');
const path = require('node:path');

const MAX_AGE = 24 * 60 * 60 * 1000;
const BUILD_TIMEOUT = 3 * 60 * 1000;

// The library parses any response body as a filter list, including an error
// page. Reject those so a bad response can never replace working lists.
function checkedFetch(fetchImpl) {
  return async url => {
    const response = await fetchImpl(url, { signal: AbortSignal.timeout(60000) });
    if (!response.ok) throw new Error(`Filter list request failed (HTTP ${response.status}).`);
    return response;
  };
}

async function listsUpdatedAt(file) {
  try { return (await fs.promises.stat(file)).mtimeMs; } catch { return null; }
}

function isStale(updatedAt, now = Date.now()) {
  // A timestamp in the future means the clock changed; don't trust it.
  return !updatedAt || now - updatedAt >= MAX_AGE || updatedAt > now + 60000;
}

async function replaceFile(file, bytes) {
  const temporary = `${file}.tmp`;
  await fs.promises.writeFile(temporary, bytes);
  await fs.promises.rename(temporary, file);
}

function buildFilterLists() {
  const { Worker } = require('node:worker_threads');
  return new Promise((resolve, reject) => {
    const worker = new Worker(path.join(__dirname, 'filter-lists-worker.js'));
    const finish = (settle, value) => {
      clearTimeout(timer);
      settle(value);
      void worker.terminate();
    };
    const timer = setTimeout(() => finish(reject, new Error('The filter list update timed out.')), BUILD_TIMEOUT);
    worker.once('message', message => message.bytes ? finish(resolve, message.bytes) : finish(reject, new Error(message.error)));
    worker.once('error', error => finish(reject, error));
    worker.once('exit', () => finish(reject, new Error('The filter list update stopped early.')));
  });
}

module.exports = { MAX_AGE, checkedFetch, listsUpdatedAt, isStale, replaceFile, buildFilterLists };
