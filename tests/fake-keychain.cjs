// Loaded before the smoke tests (electron -r). Keeps them away from the real key
// that protects this computer's saved passwords. Other entries pass through.
const Module = require('node:module');
const load = Module._load;
let key = null;
let fake = null;
Module._load = function (id, ...rest) {
  if (id !== 'keytar') return load.call(this, id, ...rest);
  const real = load.call(this, id, ...rest);
  return fake ||= { ...real, isFake: true,
    getPassword: async (service, account) => service === 'Shiira Browser' ? key : real.getPassword(service, account),
    setPassword: async (service, account, value) => { if (service === 'Shiira Browser') key = value; else await real.setPassword(service, account, value); },
    deletePassword: async (service, account) => service === 'Shiira Browser' ? Boolean(key) && !(key = null) : real.deletePassword(service, account)
  };
};
