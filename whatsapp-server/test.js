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

const { sortedChats, sortedContacts, newChatContacts } = require('./server');

test('sortedChats returns latest first with resolved names', () => {
  const session = {
    contacts: new Map([
      ['8801000000001@s.whatsapp.net', { names: ['Tamim'] }],
    ]),
    chats: new Map([
      ['8801000000002@s.whatsapp.net', { jid: '8801000000002@s.whatsapp.net', name: 'Rahim', lastAt: 100 }],
      ['8801000000001@s.whatsapp.net', { jid: '8801000000001@s.whatsapp.net', name: '', lastAt: 200 }],
    ]),
  };
  const list = sortedChats(session);
  assert.strictEqual(list[0].name, 'Tamim');
  assert.strictEqual(list[1].name, 'Rahim');
});

test('contact and new-chat lists expose Personal Note only from real directory entries', () => {
  const session = {
    contacts: new Map([
      ['8801000000001@s.whatsapp.net', {
        jid: '8801000000001@s.whatsapp.net', number: '8801000000001', names: ['Personal Note'],
      }],
      ['8801000000002@s.whatsapp.net', {
        jid: '8801000000002@s.whatsapp.net', number: '8801000000002', names: ['Tamim'],
      }],
    ]),
    chats: new Map([
      ['8801000000002@s.whatsapp.net', {
        jid: '8801000000002@s.whatsapp.net', name: 'Tamim', lastAt: 100,
      }],
    ]),
  };
  const contacts = sortedContacts(session);
  assert.strictEqual(contacts.length, 2);
  assert.strictEqual(contacts.some((contact) => contact.name === 'Personal Note'), true);
  const newChats = newChatContacts(session);
  assert.deepStrictEqual(newChats.map((contact) => contact.name), ['Personal Note']);
});

const { unwrapMessage, messageKind } = require('./server');

test('extractText unwraps ephemeral/view-once so content is readable (0.0.142)', () => {
  assert.strictEqual(
    extractText({ message: { ephemeralMessage: { message: { conversation: 'কই আছো?' } } } }),
    'কই আছো?',
  );
  assert.strictEqual(
    extractText({ message: { viewOnceMessageV2: { message: { imageMessage: { caption: 'দেখো' } } } } }),
    'দেখো',
  );
  assert.strictEqual(
    extractText({ message: { ephemeralMessage: { message: { extendedTextMessage: { text: 'hi' } } } } }),
    'hi',
  );
});

test('messageKind detects wrapped voice notes (0.0.142)', () => {
  assert.strictEqual(
    messageKind({ message: { ephemeralMessage: { message: { audioMessage: { ptt: true } } } } }),
    'voice',
  );
  assert.strictEqual(messageKind({ message: { conversation: 'x' } }), 'text');
  assert.deepStrictEqual(unwrapMessage({ conversation: 'x' }), { conversation: 'x' });
});
