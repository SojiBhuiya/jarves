const { test } = require('node:test');
const assert = require('node:assert');
const { encryptBlob, decryptBlob, digitsOnly, extractText } = require('./server');

test('session blob encrypts and decrypts with device secret', () => {
  const secret = 'x'.repeat(40);
  const blob = encryptBlob(secret, '{"creds.json":"abc"}');
  assert.notStrictEqual(blob.includes('creds'), true);
  assert.strictEqual(decryptBlob(secret, blob), '{"creds.json":"abc"}');
  assert.throws(() => decryptBlob('y'.repeat(40), blob));
});

test('digitsOnly strips formatting', () => {
  assert.strictEqual(digitsOnly('+880 1XXX-XXXXXX'), '8801');
});

test('extractText reads conversation and voice note marker', () => {
  assert.strictEqual(extractText({ message: { conversation: 'hello' } }), 'hello');
  assert.strictEqual(extractText({ message: { audioMessage: {} } }), '[voice note]');
});
