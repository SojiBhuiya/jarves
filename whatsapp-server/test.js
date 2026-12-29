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

const { normalizeName, matchContacts } = require('./server');

test('normalizeName strips honorifics', () => {
  assert.strictEqual(normalizeName('তামিম ভাই'), 'তামিম');
  assert.strictEqual(normalizeName('Tamim Vai'), 'tamim');
});

test('matchContacts finds Bengali and English variants', () => {
  const contacts = [
    { jid: '8801000000001@s.whatsapp.net', number: '8801000000001', names: ['Tamim'] },
    { jid: '8801000000002@s.whatsapp.net', number: '8801000000002', names: ['Rahim Uddin'] },
  ];
  assert.deepStrictEqual(
    matchContacts(contacts, ['তামিম ভাই', 'tamim']),
    [{ name: 'Tamim', number: '8801000000001' }],
  );
  assert.deepStrictEqual(matchContacts(contacts, ['করিম']), []);
});
