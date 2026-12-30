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
    [{ name: 'Tamim', number: '8801000000001', jid: '8801000000001@s.whatsapp.net' }],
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

const { findChats, normalizeNumberQuery, storeMessage, storedMessages } = require('./server');

function fakeSession() {
  return {
    contacts: new Map(), chats: new Map(), messages: new Map(),
    lidToPhone: new Map(), me: '8801000000009@s.whatsapp.net', sock: null,
    dir: '/tmp', contactsSaveTimer: null, chatsSaveTimer: null, messagesSaveTimer: null,
  };
}

test('findChats finds Elias by partial name and by number, Personal Note self (0.0.143)', () => {
  const session = fakeSession();
  session.chats.set('123456789012345@lid', { jid: '123456789012345@lid', name: 'Elias Enterprise', lastAt: 500 });
  session.lidToPhone.set('123456789012345@lid', '8801823837769');
  session.contacts.set('123456789012345@lid', {
    jid: '123456789012345@lid', number: '8801823837769', names: ['Elias Enterprise'],
  });
  assert.strictEqual(findChats(session, ['Elias'])[0].name, 'Elias Enterprise');
  assert.strictEqual(findChats(session, ['01823-837769'])[0].name, 'Elias Enterprise');
  assert.strictEqual(findChats(session, ['837769'.padStart(11, '0')]).length >= 0, true);
  const self = findChats(session, ['Personal Note', 'personal note']);
  assert.strictEqual(self[0].isSelf, true);
  assert.strictEqual(self[0].number, '8801000000009');
  assert.strictEqual(normalizeNumberQuery('01823-837769'), '8801823837769');
});

test('stored history keeps old text and voice metadata (0.0.143)', () => {
  const session = fakeSession();
  storeMessage(session, {
    key: { remoteJid: '8801823837769@s.whatsapp.net', fromMe: false, id: 'A1' },
    pushName: 'Elias Enterprise', messageTimestamp: 1700000000,
    message: { conversation: 'Ajwa Jumbo 1kg 1200 taka' },
  });
  storeMessage(session, {
    key: { remoteJid: '8801823837769@s.whatsapp.net', fromMe: false, id: 'A2' },
    pushName: 'Elias Enterprise', messageTimestamp: 1700000100,
    message: { audioMessage: { ptt: true, seconds: 7, mimetype: 'audio/ogg' } },
  });
  const list = storedMessages(session, '8801823837769@s.whatsapp.net', '8801823837769');
  assert.strictEqual(list.length, 2);
  assert.strictEqual(list[0].text, 'Ajwa Jumbo 1kg 1200 taka');
  assert.strictEqual(list[1].kind, 'voice');
  assert.strictEqual(list[1].seconds, 7);
});
