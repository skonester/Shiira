// Downloads and parses the filter lists away from the main thread. Parsing
// takes most of a second, which would otherwise freeze every window.
const { parentPort } = require('node:worker_threads');
const { FiltersEngine } = require('@ghostery/adblocker');
const { checkedFetch } = require('./filter-lists');

FiltersEngine.fromPrebuiltFull(checkedFetch(fetch)).then(
  engine => parentPort.postMessage({ bytes: engine.serialize() }),
  error => parentPort.postMessage({ error: error?.message || 'The filter lists could not be downloaded.' })
);
