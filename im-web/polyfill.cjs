const crypto = require('crypto');

// Polyfill getRandomValues directly on the imported crypto module object
if (!crypto.getRandomValues) {
  crypto.getRandomValues = function (arr) {
    return crypto.randomFillSync(arr);
  };
}

if (!globalThis.crypto) {
  globalThis.crypto = crypto.webcrypto || {};
}
if (!globalThis.crypto.getRandomValues) {
  globalThis.crypto.getRandomValues = crypto.getRandomValues;
}
