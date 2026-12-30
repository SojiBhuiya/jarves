// Jarves WhatsApp server (phase 1).
// Baileys linked-device session for ONE personal account. The app talks to
// this server with a device secret it generates itself; the WhatsApp auth
// files are AES-256-GCM encrypted with a key derived from that secret and
// stored as an opaque blob in Cloudflare KV (via the jarves-mcp Worker),
// so Render's ephemeral disk / sleep never loses the pairing and KV never
// sees plaintext session keys. Messages are sent ONLY when the app calls
// /send or /send-voice (i.e. only when Sojeeb tells Maya to send).
const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const crypto = require('crypto');

const PORT = process.env.PORT || 3000;
const KV_URL = process.env.WA_KV_URL || 'https://jarves-mcp.sojeeb-butuni.workers.dev/wa-session';

const sessions = new Map(); // secretHash -> session object
const pairAttempts = new Map(); // secretHash -> [timestamps]

function sha256(text) {
  return crypto.createHash('sha256').update(text).digest('hex');
}

function encryptBlob(secret, plaintext) {
  const key = crypto.createHash('sha256').update('jarves-wa:' + secret).digest();
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const enc = Buffer.concat([cipher.update(plaintext, 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  return Buffer.concat([iv, tag, enc]).toString('base64');
}

function decryptBlob(secret, blob) {
  const key = crypto.createHash('sha256').update('jarves-wa:' + secret).digest();
  const raw = Buffer.from(blob, 'base64');
  const iv = raw.subarray(0, 12);
  const tag = raw.subarray(12, 28);
  const enc = raw.subarray(28);
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(enc), decipher.final()]).toString('utf8');
}

async function kvGet(secret) {
  const res = await fetch(KV_URL, { headers: { Authorization: 'Bearer ' + secret } });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error('kv get ' + res.status);
  const data = await res.json();
  return data.blob || null;
}

async function kvPut(secret, blob) {
  const res = await fetch(KV_URL, {
    method: 'PUT',
    headers: { Authorization: 'Bearer ' + secret, 'Content-Type': 'application/json' },
    body: JSON.stringify({ blob }),
  });
  if (!res.ok) throw new Error('kv put ' + res.status);
}

async function kvDelete(secret) {
  await fetch(KV_URL, { method: 'DELETE', headers: { Authorization: 'Bearer ' + secret } })
    .catch(() => {});
}

function authDirFor(hash) {
  return path.join(os.tmpdir(), 'jarves-wa-' + hash.slice(0, 16));
}

async function saveAuth(session) {
  try {
    const files = {};
    for (const name of fs.readdirSync(session.dir)) {
      files[name] = fs.readFileSync(path.join(session.dir, name)).toString('base64');
    }
    await kvPut(session.secret, encryptBlob(session.secret, JSON.stringify(files)));
  } catch (e) {
    console.error('saveAuth failed:', e.message);
  }
}

async function loadAuth(session) {
  fs.mkdirSync(session.dir, { recursive: true });
  const blob = await kvGet(session.secret).catch(() => null);
  if (!blob) return false;
  try {
    const files = JSON.parse(decryptBlob(session.secret, blob));
    for (const [name, b64] of Object.entries(files)) {
      if (/^[A-Za-z0-9._-]+$/.test(name)) {
        fs.writeFileSync(path.join(session.dir, name), Buffer.from(b64, 'base64'));
      }
    }
    return true;
  } catch (e) {
    console.error('loadAuth failed:', e.message);
    return false;
  }
}

// 0.0.136: WhatsApp chat/contact directory. Sojeeb said the number is
// already in his WhatsApp chats and Maya should find it herself instead of
// asking him. Names learned from history sync / contacts / chats / incoming
// pushNames are kept in contacts.json inside the auth dir, so they ride the
// same AES-256-GCM encrypted KV blob as the session — never plaintext in KV.
const HONORIFICS = ['ভাই', 'আপু', 'আপা', 'bhai', 'vai', 'apu', 'apa', 'brother', 'sister'];

function normalizeName(value) {
  return String(value || '')
    .toLowerCase()
    .replace(/[^\p{L}\p{M}\p{N}\s]/gu, ' ')
    .split(/\s+/)
    .filter((w) => w && !HONORIFICS.includes(w))
    .join(' ')
    .trim();
}

function jidUser(jid) { return String(jid || '').split('@')[0].split(':')[0]; }
function isPhoneJid(jid) { return String(jid || '').endsWith('@s.whatsapp.net'); }
function isLidJid(jid) { return String(jid || '').endsWith('@lid'); }

// 0.0.143: Baileys 7 addresses many chats by @lid, not phone JID. The old
// directory dropped every @lid contact/chat, so existing chats (Elias
// Enterprise, Personal Note) were invisible. Keep lid entries and learn
// lid<->phone mappings from contact id/lid pairs and message key alts.
function rememberContact(session, jid, names, phoneNumber) {
  if (!jid || !(isPhoneJid(jid) || isLidJid(jid))) return;
  const user = jidUser(jid);
  if (!/^\d{7,}$/.test(user)) return;
  const number = isPhoneJid(jid) ? user
    : String(phoneNumber || '').replace(/[^0-9]/g, '') ||
      (session.lidToPhone && session.lidToPhone.get(jid)) || '';
  if (isLidJid(jid) && number) {
    if (!session.lidToPhone) session.lidToPhone = new Map();
    session.lidToPhone.set(jid, number);
  }
  const clean = [...new Set((names || []).map((n) => String(n || '').trim()).filter(Boolean))];
  const existing = session.contacts.get(jid);
  const merged = [...new Set([...(existing ? existing.names : []), ...clean])];
  const mergedNumber = number || (existing && existing.number) || '';
  if (existing && merged.length === existing.names.length &&
      mergedNumber === (existing.number || '')) return;
  session.contacts.set(jid, { jid, number: mergedNumber, names: merged });
  scheduleContactsSave(session);
}

function scheduleContactsSave(session) {
  if (session.contactsSaveTimer) return;
  session.contactsSaveTimer = setTimeout(() => {
    session.contactsSaveTimer = null;
    try {
      fs.mkdirSync(session.dir, { recursive: true });
      fs.writeFileSync(
        path.join(session.dir, 'contacts.json'),
        JSON.stringify([...session.contacts.values()]),
      );
      saveAuth(session);
    } catch (e) {
      console.error('contacts save failed:', e.message);
    }
  }, 3000);
}

function loadContacts(session) {
  try {
    const raw = fs.readFileSync(path.join(session.dir, 'contacts.json'), 'utf8');
    for (const c of JSON.parse(raw)) {
      if (c && c.jid) {
        session.contacts.set(c.jid, c);
        if (isLidJid(c.jid) && c.number) {
          if (!session.lidToPhone) session.lidToPhone = new Map();
          session.lidToPhone.set(c.jid, c.number);
        }
      }
    }
  } catch (_) { /* first run: no directory yet */ }
}

// 0.0.137: chat list. He asked "মেসেজের লিস্টে সবার উপরে কার নাম আছে?" and
// Maya claimed no tool. Chats (name + last-message time) are kept in
// chats.json inside the auth dir, riding the same encrypted KV blob.
function chatTimestamp(chat) {
  const raw = chat && (chat.conversationTimestamp || chat.lastMessageRecvTimestamp ||
    chat.timestamp || chat.lastMsgTimestamp);
  const n = Number(raw && raw.low !== undefined ? raw.low : raw);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

function rememberChat(session, chat) {
  if (!chat || !chat.id || chat.id.endsWith('@broadcast')) return;
  const ts = chatTimestamp(chat);
  const existing = session.chats.get(chat.id);
  const name = String(chat.name || (existing && existing.name) || '').trim();
  const lastAt = Math.max(ts, existing ? existing.lastAt : 0);
  if (existing && existing.name === name && existing.lastAt === lastAt) return;
  session.chats.set(chat.id, { jid: chat.id, name, lastAt });
  scheduleChatsSave(session);
}

function scheduleChatsSave(session) {
  if (session.chatsSaveTimer) return;
  session.chatsSaveTimer = setTimeout(() => {
    session.chatsSaveTimer = null;
    try {
      fs.mkdirSync(session.dir, { recursive: true });
      fs.writeFileSync(
        path.join(session.dir, 'chats.json'),
        JSON.stringify([...session.chats.values()]),
      );
      saveAuth(session);
    } catch (e) {
      console.error('chats save failed:', e.message);
    }
  }, 3000);
}

function loadChats(session) {
  try {
    const raw = fs.readFileSync(path.join(session.dir, 'chats.json'), 'utf8');
    for (const c of JSON.parse(raw)) {
      if (c && c.jid) session.chats.set(c.jid, c);
    }
  } catch (_) { /* first run: no chat list yet */ }
}

// Call metadata is kept separately from message content. It is only populated by
// Baileys call events; an empty/unsynced response is never presented as a real list.
function loadCalls(session) {
  try {
    const raw = fs.readFileSync(path.join(session.dir, 'calls.json'), 'utf8');
    const calls = JSON.parse(raw);
    if (Array.isArray(calls)) session.calls.push(...calls);
  } catch (_) { /* first run: no call list yet */ }
}

function scheduleCallsSave(session) {
  if (session.callsSaveTimer) return;
  session.callsSaveTimer = setTimeout(() => {
    session.callsSaveTimer = null;
    try {
      fs.mkdirSync(session.dir, { recursive: true });
      fs.writeFileSync(path.join(session.dir, 'calls.json'), JSON.stringify(session.calls));
      saveAuth(session);
    } catch (e) {
      console.error('calls save failed:', e.message);
    }
  }, 3000);
}

function rememberCalls(session, calls) {
  if (!Array.isArray(session.calls)) session.calls = [];
  const list = Array.isArray(calls) ? calls : (calls ? [calls] : []);
  let changed = false;
  for (const call of list) {
    if (!call || typeof call !== 'object') continue;
    const entry = {
      callId: String(call.callId || call.id || ''),
      from: String(call.from || call.peerJid || call.remoteJid || ''),
      to: String(call.to || call.toJid || ''),
      at: String(call.at || call.timestamp || ''),
      status: String(call.status || ''),
      name: String(call.name || call.pushName || call.contactName || ''),
      number: digitsOnly(call.number || call.from || call.peerJid || call.remoteJid || ''),
    };
    const key = entry.callId || `${entry.from}|${entry.to}|${entry.at}`;
    if (!key || session.calls.some((old) =>
      (old.callId && old.callId === entry.callId) ||
      (`${old.from}|${old.to}|${old.at}` === key))) continue;
    session.calls.push(entry);
    changed = true;
  }
  if (session.calls.length > 100) session.calls.splice(0, session.calls.length - 100);
  if (changed) scheduleCallsSave(session);
}

/** Contact directory in a stable, displayable order. */
function selfNumber(session) {
  const me = session.me || (session.sock && session.sock.user && session.sock.user.id) || '';
  return isPhoneJid(me) ? jidUser(me) : '';
}
function selfJids(session) {
  const out = new Set();
  const user = session.sock && session.sock.user;
  for (const jid of [session.me, user && user.id, user && user.lid]) {
    if (jid) out.add(String(jid).split(':')[0] + '@' + String(jid).split('@')[1]);
  }
  const num = selfNumber(session);
  if (num) out.add(num + '@s.whatsapp.net');
  return out;
}
const SELF_ALIASES = ['Personal Note', 'Message yourself', 'নিজেকে মেসেজ', 'পার্সোনাল নোট'];
function sortedContacts(session, limit = 100) {
  const self = selfJids(session);
  return [...session.contacts.values()]
    .map((contact) => ({
      jid: contact.jid,
      number: contact.number ||
        (session.lidToPhone && session.lidToPhone.get(contact.jid)) || '',
      name: (contact.names || []).find((name) => String(name || '').trim()) ||
        contact.number || jidUser(contact.jid),
      names: contact.names || [],
      isSelf: self.has(contact.jid),
    }))
    .sort((a, b) => a.name.localeCompare(b.name))
    .slice(0, limit);
}

/** Contacts which do not yet have a persisted chat are new-chat candidates. */
function newChatContacts(session, limit = 50) {
  return sortedContacts(session, 1000).filter((contact) => !session.chats.has(contact.jid)).slice(0, limit);
}

/** Top chats in WhatsApp order (latest first), names resolved. */
function chatEntry(session, chat) {
  const contact = session.contacts.get(chat.jid);
  const number = isPhoneJid(chat.jid) ? jidUser(chat.jid)
    : (contact && contact.number) ||
      (session.lidToPhone && session.lidToPhone.get(chat.jid)) || '';
  const isSelf = selfJids(session).has(chat.jid) ||
    (!!number && number === selfNumber(session));
  const name = chat.name || (contact && contact.names && contact.names[0]) ||
    (isSelf ? 'Personal Note' : '') || number || jidUser(chat.jid);
  return {
    name, number, jid: chat.jid, lastAt: chat.lastAt || 0, isSelf,
    names: [...new Set([name, ...((contact && contact.names) || []),
      ...(isSelf ? SELF_ALIASES : [])].filter(Boolean))],
  };
}
function sortedChats(session, limit = 20) {
  const list = [...session.chats.values()]
    .sort((a, b) => (b.lastAt || 0) - (a.lastAt || 0))
    .map((chat) => chatEntry(session, chat));
  // 0.0.143: the self chat ("Personal Note" in his phone) always exists
  // even when history sync never delivered it as a named chat.
  const num = selfNumber(session);
  if (num && !list.some((c) => c.isSelf)) {
    list.push({
      name: 'Personal Note', number: num, jid: num + '@s.whatsapp.net',
      lastAt: 0, isSelf: true, names: SELF_ALIASES.slice(),
    });
  }
  return list.slice(0, limit);
}

/** Matches a spoken name (plus app-supplied Bengali/English variants). */
function nameScore(names, wanted) {
  let best = 0;
  for (const name of names || []) {
    const norm = normalizeName(name);
    if (!norm) continue;
    const tokens = norm.split(' ');
    for (const q of wanted) {
      const qTokens = q.split(' ');
      if (norm === q) best = Math.max(best, 5);
      else if (qTokens.every((t) => tokens.includes(t))) best = Math.max(best, 4);
      else if (tokens.some((t) => qTokens.includes(t))) best = Math.max(best, 3);
      else if (tokens.some((t) => qTokens.some((qt) =>
        qt.length >= 3 && (t.startsWith(qt) || qt.startsWith(t))))) best = Math.max(best, 2);
      else if (norm.includes(q) || q.includes(norm)) best = Math.max(best, 1);
    }
  }
  return best;
}
function normalizeNumberQuery(value) {
  let d = String(value || '').replace(/[^0-9]/g, '');
  if (d.length === 11 && d.startsWith('01')) d = '88' + d;
  if (d.length === 10 && d.startsWith('1')) d = '880' + d;
  return d;
}
/** Search chats+contacts by name (partial, any language variant) or number. */
function findChats(session, queries) {
  const raw = (queries || []).filter((v) => typeof v === 'string' && v.trim());
  const wanted = [...new Set(raw.map(normalizeName).filter(Boolean))];
  const numbers = raw.map(normalizeNumberQuery).filter((d) => d.length >= 7);
  const byJid = new Map();
  const consider = (entry, source) => {
    let score = nameScore(entry.names && entry.names.length ? entry.names : [entry.name], wanted);
    const num = normalizeNumberQuery(entry.number || '');
    for (const n of numbers) {
      if (num && num === n) score = Math.max(score, 6);
      else if (num && (num.endsWith(n) || n.endsWith(num))) score = Math.max(score, 5);
      else if (num && n.length >= 7 && num.includes(n.slice(-7))) score = Math.max(score, 3);
    }
    if (score <= 0) return;
    const prev = byJid.get(entry.jid);
    if (!prev || score > prev.score) byJid.set(entry.jid, { ...entry, source, score });
  };
  for (const chat of sortedChats(session, 1000)) consider(chat, 'whatsapp-chat');
  for (const contact of sortedContacts(session, 2000)) {
    consider({ ...contact, lastAt: 0 }, 'whatsapp-contact');
  }
  return [...byJid.values()]
    .sort((a, b) => b.score - a.score || (b.lastAt || 0) - (a.lastAt || 0))
    .slice(0, 10)
    .map((entry) => entry);
}
function matchContacts(contacts, queries) {
  const wanted = [...new Set((queries || []).map(normalizeName).filter(Boolean))];
  if (!wanted.length) return [];
  return contacts
    .map((contact) => ({
      name: (contact.names || [])[0] || '', number: contact.number || '',
      jid: contact.jid || '', score: nameScore(contact.names, wanted),
    }))
    .filter((c) => c.score > 0)
    .sort((a, b) => b.score - a.score).slice(0, 5)
    .map(({ name, number, jid }) => ({ name, number, jid }));
}

/** 0.0.142: WhatsApp wraps many messages (disappearing/view-once/edited);
 *  the old extractor saw only the wrapper, so Maya knew WHO messaged but
 *  not WHAT it said. Unwrap before reading any content. */
function unwrapMessage(message) {
  let m = message || {};
  for (let i = 0; i < 5; i++) {
    const inner =
      (m.ephemeralMessage && m.ephemeralMessage.message) ||
      (m.viewOnceMessage && m.viewOnceMessage.message) ||
      (m.viewOnceMessageV2 && m.viewOnceMessageV2.message) ||
      (m.viewOnceMessageV2Extension && m.viewOnceMessageV2Extension.message) ||
      (m.documentWithCaptionMessage && m.documentWithCaptionMessage.message) ||
      (m.editedMessage && m.editedMessage.message) ||
      (m.protocolMessage && m.protocolMessage.editedMessage);
    if (!inner) break;
    m = inner;
  }
  return m;
}

function extractText(msg) {
  const m = unwrapMessage(msg.message);
  return (
    m.conversation ||
    (m.extendedTextMessage && m.extendedTextMessage.text) ||
    (m.imageMessage && m.imageMessage.caption) ||
    (m.videoMessage && m.videoMessage.caption) ||
    (m.documentMessage && m.documentMessage.caption) ||
    (m.buttonsResponseMessage && m.buttonsResponseMessage.selectedDisplayText) ||
    (m.listResponseMessage && m.listResponseMessage.title) ||
    (m.templateButtonReplyMessage && m.templateButtonReplyMessage.selectedDisplayText) ||
    (m.reactionMessage && m.reactionMessage.text) ||
    (m.audioMessage ? '[voice note]' : '') ||
    ''
  );
}

function messageKind(msg) {
  const m = unwrapMessage(msg.message);
  if (m.audioMessage) return 'voice';
  if (m.imageMessage) return 'image';
  if (m.videoMessage) return 'video';
  if (m.documentMessage) return 'document';
  if (m.stickerMessage) return 'sticker';
  return 'text';
}

// 0.0.142: incoming queue survives a Render restart/sleep. It lives in
// incoming.json inside the auth dir, riding the same encrypted KV blob;
// /incoming drains it and the drained state is persisted too.
function loadIncoming(session) {
  try {
    const raw = fs.readFileSync(path.join(session.dir, 'incoming.json'), 'utf8');
    const list = JSON.parse(raw);
    if (Array.isArray(list)) session.incoming.push(...list.slice(-100));
  } catch (_) { /* first run: nothing waiting */ }
}

function scheduleIncomingSave(session) {
  if (session.incomingSaveTimer) return;
  session.incomingSaveTimer = setTimeout(() => {
    session.incomingSaveTimer = null;
    try {
      fs.mkdirSync(session.dir, { recursive: true });
      fs.writeFileSync(
        path.join(session.dir, 'incoming.json'),
        JSON.stringify(session.incoming.slice(-100)),
      );
      saveAuth(session);
    } catch (e) {
      console.error('incoming save failed:', e.message);
    }
  }, 1500);
}

// 0.0.143: stored chat history. messaging-history.set used to be read for
// chats/contacts only and its messages thrown away, and messages.upsert
// kept only new incoming — so "পুরাতন যা আছে সেটাই পড়ো" was impossible.
// Store bounded text/voice metadata per chat (voice keeps the raw proto
// so the audio can be downloaded later), persisted in the encrypted blob.
const MAX_MSGS_PER_CHAT = 200;
const MAX_STORED_CHATS = 300;
function loadMessages(session) {
  try {
    const raw = fs.readFileSync(path.join(session.dir, 'messages.json'), 'utf8');
    const obj = JSON.parse(raw);
    for (const [jid, list] of Object.entries(obj || {})) {
      if (Array.isArray(list)) session.messages.set(jid, list.slice(-MAX_MSGS_PER_CHAT));
    }
  } catch (_) { /* first run */ }
}
function scheduleMessagesSave(session) {
  if (session.messagesSaveTimer) return;
  session.messagesSaveTimer = setTimeout(() => {
    session.messagesSaveTimer = null;
    try {
      const entries = [...session.messages.entries()]
        .sort((a, b) => ((b[1].at(-1) || {}).at || 0) - ((a[1].at(-1) || {}).at || 0))
        .slice(0, MAX_STORED_CHATS);
      fs.mkdirSync(session.dir, { recursive: true });
      fs.writeFileSync(path.join(session.dir, 'messages.json'),
        JSON.stringify(Object.fromEntries(entries)));
      saveAuth(session);
    } catch (e) { console.error('messages save failed:', e.message); }
  }, 3000);
}
function reviveBuffers(value) {
  if (!value || typeof value !== 'object') return value;
  if (value.type === 'Buffer' && Array.isArray(value.data)) return Buffer.from(value.data);
  if (Array.isArray(value)) return value.map(reviveBuffers);
  const out = {};
  for (const [k, v] of Object.entries(value)) out[k] = reviveBuffers(v);
  return out;
}
function storeMessage(session, msg) {
  if (!msg || !msg.key || !msg.key.remoteJid || !msg.message) return;
  const jid = msg.key.remoteJid;
  if (jid.endsWith('@broadcast')) return;
  const kind = messageKind(msg);
  const text = extractText(msg);
  if (!text && kind === 'text') return;
  const tsRaw = msg.messageTimestamp;
  const ts = Number(tsRaw && tsRaw.low !== undefined ? tsRaw.low : tsRaw) || 0;
  const entry = {
    id: msg.key.id || '', fromMe: !!msg.key.fromMe,
    name: msg.pushName || '', kind, text: text || `[${kind}]`,
    at: ts ? ts * 1000 : Date.now(),
  };
  if (kind === 'voice') {
    const audio = unwrapMessage(msg.message).audioMessage || {};
    entry.mimetype = audio.mimetype || 'audio/ogg; codecs=opus';
    entry.seconds = Number(audio.seconds || 0) || 0;
    try { entry.raw = JSON.parse(JSON.stringify(msg)); } catch (_) {}
  }
  const list = session.messages.get(jid) || [];
  const idx = entry.id ? list.findIndex((m) => m.id === entry.id) : -1;
  if (idx >= 0) list[idx] = { ...list[idx], ...entry };
  else list.push(entry);
  list.sort((a, b) => a.at - b.at);
  session.messages.set(jid, list.slice(-MAX_MSGS_PER_CHAT));
  scheduleMessagesSave(session);
}
function storedMessages(session, jid, number) {
  const lists = [];
  const seen = new Set();
  const add = (key) => {
    if (!key || seen.has(key)) return;
    seen.add(key);
    if (session.messages.has(key)) lists.push(...session.messages.get(key));
  };
  add(jid);
  if (number) {
    add(number + '@s.whatsapp.net');
    for (const [lid, phone] of (session.lidToPhone || new Map())) {
      if (phone === number) add(lid);
    }
  }
  const byId = new Map();
  for (const m of lists) byId.set(m.id || `${m.at}|${m.text}`, m);
  return [...byId.values()].sort((a, b) => a.at - b.at);
}

async function startSocket(session) {
  if (session.sock) return session.sock;
  if (session.starting) return session.starting;
  session.starting = (async () => {
    const baileys = await import('@whiskeysockets/baileys');
    const makeWASocket = baileys.default;
    const { useMultiFileAuthState, DisconnectReason, Browsers, fetchLatestWaWebVersion, fetchLatestBaileysVersion } = baileys;
    await loadAuth(session);
    loadContacts(session);
    loadChats(session);
    loadCalls(session);
    if (!session.messagesLoaded) { loadMessages(session); session.messagesLoaded = true; }
    if (!session.incomingLoaded) { loadIncoming(session); session.incomingLoaded = true; }
    const { state, saveCreds } = await useMultiFileAuthState(session.dir);
    // Pairing is rejected ("Couldn't link device") when the WA Web
    // version presented is stale. fetchLatestWaWebVersion tracks the
    // live web client; fetchLatestBaileysVersion lags behind it.
    let version;
    for (const fetchVersion of [fetchLatestWaWebVersion, fetchLatestBaileysVersion]) {
      try {
        version = (await fetchVersion()).version;
        if (version) break;
      } catch (e) {
        console.error('version fetch failed:', e.message);
      }
    }
    if (!version) throw new Error('could not fetch WhatsApp Web version');
    session.waVersion = version.join('.');
    console.log('whatsapp web version', session.waVersion);
    const sock = makeWASocket({
      version,
      auth: state,
      // Canonical label proven for pairing-code flow; custom/Ubuntu labels
      // can leave companion_hello unanswered until the 60s query timeout,
      // which outlives the HTTP proxy and drops the app connection.
      browser: Browsers.macOS('Chrome'),
      defaultQueryTimeoutMs: 25000,
      // 0.0.136: history sync feeds the chat/contact directory so a name
      // already in his WhatsApp chats resolves to its number.
      syncFullHistory: true,
      markOnlineOnConnect: false,
    });
    session.sock = sock;
    session.registered = !!state.creds.registered;
    // 0.0.133: pairing code must only be requested after WhatsApp signals
    // readiness (first QR / open). Requesting earlier returns a code that
    // WhatsApp then rejects with "Couldn't link device".
    session.ready = new Promise((resolve) => { session.markReady = resolve; });
    if (session.registered) session.markReady();
    sock.ev.on('creds.update', async () => {
      await saveCreds();
      session.registered = !!state.creds.registered;
      saveAuth(session);
    });
    sock.ev.on('connection.update', async (update) => {
      const { connection, lastDisconnect, qr } = update;
      if (qr && session.markReady) session.markReady();
      if (connection === 'open') {
        session.connected = true;
        if (session.markReady) session.markReady();
        session.me = sock.user ? sock.user.id : null;
        console.log('whatsapp connected');
      }
      if (connection === 'close') {
        session.connected = false;
        session.sock = null;
        session.starting = null;
        const code = lastDisconnect && lastDisconnect.error &&
          lastDisconnect.error.output && lastDisconnect.error.output.statusCode;
        if (code === DisconnectReason.loggedOut) {
          session.registered = false;
          session.me = null;
          fs.rmSync(session.dir, { recursive: true, force: true });
          await kvDelete(session.secret);
          console.log('whatsapp logged out, session cleared');
        } else if (session.registered || code === DisconnectReason.restartRequired) {
          // 515 restart-required arrives right after linking; reconnect so
          // the freshly paired session comes up without another tap.
          setTimeout(() => startSocket(session).catch(() => {}), 2000);
        }
      }
    });
    // 0.0.136: build the name->number directory from every signal WhatsApp
    // sends about existing chats and contacts.
    const learnContact = (c) => {
      if (!c) return;
      const names = [c.name, c.notify, c.verifiedName, c.pushName];
      const id = c.id || c.jid;
      const lid = c.lid || (isLidJid(id) ? id : null);
      const phoneJid = isPhoneJid(id) ? id
        : (c.phoneNumber && isPhoneJid(c.phoneNumber) ? c.phoneNumber : null);
      if (lid && phoneJid) {
        if (!session.lidToPhone) session.lidToPhone = new Map();
        session.lidToPhone.set(lid, jidUser(phoneJid));
      }
      rememberContact(session, id, names, phoneJid ? jidUser(phoneJid) : '');
      if (lid && lid !== id) rememberContact(session, lid, names, phoneJid ? jidUser(phoneJid) : '');
      if (phoneJid && phoneJid !== id) rememberContact(session, phoneJid, names);
    };
    sock.ev.on('messaging-history.set', ({ chats, contacts, messages }) => {
      (contacts || []).forEach(learnContact);
      (chats || []).forEach((chat) => {
        learnContact({ id: chat.id, lid: chat.lidJid || chat.lid, name: chat.name });
        rememberChat(session, chat);
      });
      (messages || []).forEach((msg) => storeMessage(session, msg));
      console.log('whatsapp directory size', session.contacts.size,
        'chats', session.chats.size, 'stored chats', session.messages.size);
    });
    sock.ev.on('contacts.upsert', (contacts) => (contacts || []).forEach(learnContact));
    sock.ev.on('contacts.update', (contacts) => (contacts || []).forEach(learnContact));
    // Baileys versions expose call events under one of these names. Both are
    // metadata-only; no call recording or message content is stored.
    sock.ev.on('call', (calls) => rememberCalls(session, calls));
    sock.ev.on('calls.upsert', (calls) => rememberCalls(session, calls));
    sock.ev.on('chats.upsert', (chats) => (chats || []).forEach((chat) => {
      learnContact({ id: chat.id, lid: chat.lidJid || chat.lid, name: chat.name });
      rememberChat(session, chat);
    }));
    sock.ev.on('chats.update', (chats) => (chats || []).forEach((chat) => {
      learnContact({ id: chat.id, lid: chat.lidJid || chat.lid, name: chat.name });
      rememberChat(session, chat);
    }));
    sock.ev.on('messages.upsert', ({ messages, type }) => {
      for (const msg of messages) {
        const alt = msg.key.remoteJidAlt || msg.key.participantAlt;
        if (alt) {
          learnContact({
            id: msg.key.remoteJid,
            lid: isLidJid(msg.key.remoteJid) ? msg.key.remoteJid : alt,
            phoneNumber: isPhoneJid(alt) ? alt : null,
            name: msg.key.fromMe ? '' : (msg.pushName || ''),
          });
        } else if (!msg.key.fromMe && msg.pushName) {
          rememberContact(session, msg.key.remoteJid, [msg.pushName]);
        }
        rememberChat(session, {
          id: msg.key.remoteJid,
          name: msg.key.fromMe ? '' : (msg.pushName || ''),
          conversationTimestamp: msg.messageTimestamp,
        });
        storeMessage(session, msg);
      }
      if (type !== 'notify') return;
      (async () => {
        for (const msg of messages) {
          if (!msg.message || msg.key.fromMe) continue;
          const kind = messageKind(msg);
          const text = extractText(msg);
          if (!text && kind === 'text') continue;
          const entry = {
            from: (msg.key.remoteJid || '').split('@')[0],
            name: msg.pushName || '',
            kind,
            text: text || `[${kind}]`,
            at: new Date().toISOString(),
          };
          // 0.0.142: a voice note must be hearable, not just labelled.
          // Download the audio (bounded) so the app can transcribe it
          // with Sojeeb's saved Gemini key.
          if (kind === 'voice') {
            try {
              const audio = unwrapMessage(msg.message).audioMessage || {};
              entry.mimetype = audio.mimetype || 'audio/ogg; codecs=opus';
              entry.seconds = Number(audio.seconds || 0) || 0;
              const { downloadMediaMessage } = baileys;
              const buffer = await downloadMediaMessage(
                msg, 'buffer', {}, { logger: undefined, reuploadRequest: sock.updateMediaMessage },
              );
              if (buffer && buffer.length > 0 && buffer.length <= 4_000_000) {
                entry.audioBase64 = buffer.toString('base64');
              }
            } catch (e) {
              console.error('voice download failed:', e.message);
            }
          }
          session.incoming.push(entry);
          if (session.incoming.length > 100) session.incoming.shift();
        }
        scheduleIncomingSave(session);
      })().catch((e) => console.error('incoming failed:', e.message));
    });
    return sock;
  })();
  try {
    return await session.starting;
  } finally {
    if (session.sock) session.starting = null;
  }
}

function getSession(secret) {
  const hash = sha256(secret);
  if (!sessions.has(hash)) {
    sessions.set(hash, {
      secret,
      hash,
      dir: authDirFor(hash),
      sock: null,
      starting: null,
      connected: false,
      registered: false,
      me: null,
      incoming: [],
      contacts: new Map(),
      contactsSaveTimer: null,
      chats: new Map(),
      chatsSaveTimer: null,
      calls: [],
      callsSaveTimer: null,
      messages: new Map(),
      messagesSaveTimer: null,
      lidToPhone: new Map(),
    });
  }
  return sessions.get(hash);
}

function digitsOnly(value) {
  return String(value || '').replace(/[^0-9]/g, '');
}

async function resolveJid(sock, to) {
  if (String(to || '').includes('@')) return String(to);
  const digits = digitsOnly(to);
  if (digits.length < 7) throw new Error('bad number');
  const results = await sock.onWhatsApp(digits);
  if (results && results[0] && results[0].exists) return results[0].jid;
  return digits + '@s.whatsapp.net';
}

function sendJson(res, status, obj) {
  if (res.headersSent || res.writableEnded) return;
  const body = JSON.stringify(obj);
  res.writeHead(status, { 'Content-Type': 'application/json' });
  res.end(body);
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > 8 * 1024 * 1024) reject(new Error('too large'));
      else chunks.push(chunk);
    });
    req.on('end', () => {
      try {
        resolve(chunks.length ? JSON.parse(Buffer.concat(chunks).toString('utf8')) : {});
      } catch (e) {
        reject(e);
      }
    });
    req.on('error', reject);
  });
}

async function handle(req, res) {
  const url = new URL(req.url, 'http://localhost');
  if (url.pathname === '/health') {
    return sendJson(res, 200, { ok: true, service: 'jarves-whatsapp', baileys: '7.3.1' });
  }
  const auth = req.headers.authorization || '';
  const secret = auth.startsWith('Bearer ') ? auth.slice(7).trim() : '';
  if (secret.length < 32) return sendJson(res, 401, { ok: false, error: 'unauthorized' });
  const session = getSession(secret);

  try {
    if (url.pathname === '/status' && req.method === 'GET') {
      if (!session.sock && !session.starting) {
        // Wake a previously paired session so status is truthful.
        const blob = await kvGet(secret).catch(() => null);
        if (blob) startSocket(session).catch(() => {});
      }
      return sendJson(res, 200, {
        ok: true,
        connected: session.connected,
        registered: session.registered,
        me: session.me,
        waiting: session.incoming.length,
      });
    }
    if (url.pathname === '/pair' && req.method === 'POST') {
      const body = await readBody(req);
      const phone = digitsOnly(body.phone);
      if (phone.length < 10) return sendJson(res, 400, { ok: false, error: 'bad phone' });
      const now = Date.now();
      const attempts = (pairAttempts.get(session.hash) || []).filter((t) => now - t < 3600_000);
      if (attempts.length >= 5) return sendJson(res, 429, { ok: false, error: 'too many pairing attempts, wait an hour' });
      attempts.push(now);
      pairAttempts.set(session.hash, attempts);
      if (session.registered || session.connected) {
        return sendJson(res, 200, { ok: true, alreadyConnected: true, connected: session.connected });
      }
      // 0.0.133: every pairing attempt starts fresh. A half-finished auth
      // state from a failed attempt makes the next code invalid too.
      if (session.sock) {
        try { session.sock.end(undefined); } catch (_) {}
        session.sock = null;
        session.starting = null;
      }
      fs.rmSync(session.dir, { recursive: true, force: true });
      await kvDelete(session.secret);
      const sock = await startSocket(session);
      await Promise.race([
        session.ready,
        new Promise((_, reject) =>
          setTimeout(() => reject(new Error('WhatsApp did not respond. Wait a few minutes and try again.')), 15000)),
      ]);
      const code = await sock.requestPairingCode(phone);
      const formatted = code.length === 8 ? code.slice(0, 4) + '-' + code.slice(4) : code;
      return sendJson(res, 200, { ok: true, code: formatted });
    }
    if (url.pathname === '/lookup' && req.method === 'POST') {
      // 0.0.136: find a number by name from his existing WhatsApp chats.
      const body = await readBody(req);
      const queries = [body.name, ...(Array.isArray(body.variants) ? body.variants : [])]
        .filter((v) => typeof v === 'string' && v.trim());
      if (!queries.length) return sendJson(res, 400, { ok: false, error: 'name needed' });
      await startSocket(session);
      // Wait for the socket + a brief history-sync settle so a chat that
      // already exists has had a chance to land in the directory.
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      if (session.connected && session.contacts.size === 0) {
        await new Promise((r) => setTimeout(r, 4000));
      }
      const matches = matchContacts([...session.contacts.values()], queries);
      return sendJson(res, 200, {
        ok: true, connected: session.connected,
        directory: session.contacts.size, matches,
      });
    }
    if (url.pathname === '/chats' && req.method === 'GET') {
      // 0.0.137: chat list in WhatsApp order. History sync is already on
      // (syncFullHistory); if no chats have landed yet, say so honestly
      // instead of inventing a list.
      await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      if (session.connected && session.chats.size === 0) {
        await new Promise((r) => setTimeout(r, 4000));
      }
      return sendJson(res, 200, {
        ok: true, connected: session.connected,
        synced: session.chats.size > 0,
        chats: sortedChats(session, Math.min(1000, Math.max(1, Number(url.searchParams.get('limit')) || 20))),
        directory: session.chats.size, contacts: session.contacts.size,
      });
    }
    if (url.pathname === '/contacts' && req.method === 'GET') {
      await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      return sendJson(res, 200, {
        ok: true, connected: session.connected,
        synced: session.contacts.size > 0,
        contacts: sortedContacts(session),
      });
    }
    if (url.pathname === '/search' && req.method === 'POST') {
      // WhatsApp's searchable directory, queried by the same strong-name
      // matcher as /lookup. No result is invented when history is unsynced.
      const body = await readBody(req);
      const queries = [body.name, ...(Array.isArray(body.variants) ? body.variants : [])]
        .filter((v) => typeof v === 'string' && v.trim());
      if (!queries.length) return sendJson(res, 400, { ok: false, error: 'name needed' });
      await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      return sendJson(res, 200, {
        ok: true, connected: session.connected,
        synced: session.contacts.size > 0,
        matches: matchContacts([...session.contacts.values()], queries),
      });
    }
    if (url.pathname === '/new-chat' && req.method === 'GET') {
      await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      return sendJson(res, 200, {
        ok: true, connected: session.connected,
        synced: session.contacts.size > 0 || session.chats.size > 0,
        chats: newChatContacts(session),
      });
    }
    if (url.pathname === '/calls' && req.method === 'GET') {
      await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      return sendJson(res, 200, {
        ok: true, connected: session.connected,
        synced: session.calls.length > 0,
        calls: session.calls,
      });
    }
    if (url.pathname === '/find' && req.method === 'POST') {
      // 0.0.143: find a chat/contact by name OR number (partial ok).
      const body = await readBody(req);
      const queries = [body.query, body.name, body.number,
        ...(Array.isArray(body.variants) ? body.variants : [])]
        .filter((v) => typeof v === 'string' && v.trim());
      if (!queries.length) return sendJson(res, 400, { ok: false, error: 'query needed' });
      await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      if (session.connected && session.chats.size === 0) {
        await new Promise((r) => setTimeout(r, 4000));
      }
      return sendJson(res, 200, {
        ok: true, connected: session.connected,
        synced: session.chats.size > 0 || session.contacts.size > 0,
        directory: session.chats.size, contacts: session.contacts.size,
        matches: findChats(session, queries),
      });
    }
    if (url.pathname === '/number-name' && req.method === 'POST') {
      // 0.0.143: read-only number -> name lookup. Never a send.
      const body = await readBody(req);
      const number = normalizeNumberQuery(body.number || body.query || '');
      if (number.length < 7) return sendJson(res, 400, { ok: false, error: 'number needed' });
      const sock = await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      const matches = findChats(session, [number]);
      let exists = null; let businessName = '';
      if (session.connected && number.length >= 10) {
        try {
          const results = await sock.onWhatsApp(number);
          exists = !!(results && results[0] && results[0].exists);
        } catch (_) {}
        try {
          const profile = await sock.getBusinessProfile(number + '@s.whatsapp.net');
          businessName = (profile && (profile.name || profile.verifiedName)) || '';
        } catch (_) {}
      }
      const top = matches[0] || null;
      return sendJson(res, 200, {
        ok: true, connected: session.connected, number, exists,
        name: (top && top.name) || businessName || '',
        businessName, matches,
        isSelf: number === selfNumber(session),
      });
    }
    if (url.pathname === '/chat-messages' && req.method === 'POST') {
      // 0.0.143: read inside an existing chat (history, not only new).
      const body = await readBody(req);
      const queries = [body.query, body.name, body.number,
        ...(Array.isArray(body.variants) ? body.variants : [])]
        .filter((v) => typeof v === 'string' && v.trim());
      const sock = await startSocket(session);
      const deadline = Date.now() + 20000;
      while (!session.connected && Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 500));
      }
      let chat = null;
      if (body.jid) {
        chat = sortedChats(session, 1000).find((c) => c.jid === body.jid) ||
          { jid: body.jid, name: '', number: isPhoneJid(body.jid) ? jidUser(body.jid) : '' };
      } else if (queries.length) {
        const matches = findChats(session, queries);
        if (matches.length === 1) chat = matches[0];
        else if (matches.length > 1 &&
            (matches[0].score > matches[1].score || body.number)) chat = matches[0];
        if (!chat && matches.length > 1) {
          return sendJson(res, 200, {
            ok: true, connected: session.connected, ambiguous: true,
            matches, messages: [],
          });
        }
        if (!chat && body.number) {
          const number = normalizeNumberQuery(body.number);
          chat = { jid: number + '@s.whatsapp.net', name: '', number };
        }
      }
      if (!chat) {
        return sendJson(res, 200, {
          ok: true, connected: session.connected, found: false, messages: [],
          directory: session.chats.size, contacts: session.contacts.size,
        });
      }
      let stored = storedMessages(session, chat.jid, chat.number);
      const limit = Math.min(100, Math.max(1, Number(body.limit) || 30));
      // Ask WhatsApp for older history when we have an anchor message.
      if (session.connected && stored.length < limit && stored.length > 0 &&
          typeof sock.fetchMessageHistory === 'function') {
        try {
          const oldest = stored[0];
          await sock.fetchMessageHistory(limit, {
            remoteJid: chat.jid, fromMe: oldest.fromMe, id: oldest.id,
          }, Math.floor(oldest.at / 1000));
          await new Promise((r) => setTimeout(r, 3500));
          stored = storedMessages(session, chat.jid, chat.number);
        } catch (e) { console.error('fetchMessageHistory failed:', e.message); }
      }
      const slice = stored.slice(-limit);
      const out = [];
      for (const m of slice) {
        const entry = {
          id: m.id, fromMe: m.fromMe, name: m.name || chat.name || '',
          kind: m.kind, text: m.text, at: m.at, seconds: m.seconds || 0,
        };
        if (m.kind === 'voice' && body.includeVoiceAudio && m.raw) {
          try {
            const baileys = await import('@whiskeysockets/baileys');
            const buffer = await baileys.downloadMediaMessage(
              reviveBuffers(m.raw), 'buffer', {},
              { logger: undefined, reuploadRequest: sock.updateMediaMessage },
            );
            if (buffer && buffer.length > 0 && buffer.length <= 4_000_000) {
              entry.audioBase64 = buffer.toString('base64');
              entry.mimetype = m.mimetype || 'audio/ogg; codecs=opus';
            }
          } catch (e) { console.error('history voice download failed:', e.message); }
        }
        out.push(entry);
      }
      return sendJson(res, 200, {
        ok: true, connected: session.connected, found: true,
        chat: { name: chat.name, number: chat.number, jid: chat.jid, isSelf: !!chat.isSelf },
        stored: stored.length, messages: out,
      });
    }
    if (url.pathname === '/send' && req.method === 'POST') {
      const body = await readBody(req);
      if (!body.to || !body.text) return sendJson(res, 400, { ok: false, error: 'to and text needed' });
      const sock = await startSocket(session);
      if (!session.connected) return sendJson(res, 409, { ok: false, error: 'whatsapp not connected yet' });
      const jid = await resolveJid(sock, body.to);
      await sock.sendMessage(jid, { text: String(body.text) });
      return sendJson(res, 200, { ok: true, sent: true });
    }
    if (url.pathname === '/send-voice' && req.method === 'POST') {
      const body = await readBody(req);
      if (!body.to || !body.audioBase64) return sendJson(res, 400, { ok: false, error: 'to and audioBase64 needed' });
      const sock = await startSocket(session);
      if (!session.connected) return sendJson(res, 409, { ok: false, error: 'whatsapp not connected yet' });
      const jid = await resolveJid(sock, body.to);
      await sock.sendMessage(jid, {
        audio: Buffer.from(body.audioBase64, 'base64'),
        mimetype: body.mimetype || 'audio/ogg; codecs=opus',
        ptt: true,
      });
      return sendJson(res, 200, { ok: true, sent: true });
    }
    if (url.pathname === '/incoming' && req.method === 'GET') {
      if (!session.sock && !session.starting) {
        const blob = await kvGet(secret).catch(() => null);
        if (blob) startSocket(session).catch(() => {});
      }
      const messages = session.incoming.splice(0, session.incoming.length);
      if (messages.length) scheduleIncomingSave(session);
      return sendJson(res, 200, { ok: true, connected: session.connected, messages });
    }
    if (url.pathname === '/disconnect' && req.method === 'POST') {
      if (session.sock) {
        try { await session.sock.logout(); } catch (_) {}
      }
      session.sock = null;
      session.connected = false;
      session.registered = false;
      fs.rmSync(session.dir, { recursive: true, force: true });
      await kvDelete(secret);
      return sendJson(res, 200, { ok: true, disconnected: true });
    }
    return sendJson(res, 404, { ok: false, error: 'not found' });
  } catch (e) {
    console.error(url.pathname, e.message);
    const msg = /timed out|not ready/i.test(e.message)
      ? 'WhatsApp did not respond. Wait a few minutes and try again.'
      : e.message;
    return sendJson(res, 500, { ok: false, error: msg });
  }
}

if (require.main === module) {
  process.on('unhandledRejection', (e) => console.error('unhandledRejection', e && e.message));
  process.on('uncaughtException', (e) => console.error('uncaughtException', e && e.message));
  http.createServer((req, res) => {
    handle(req, res).catch((e) => sendJson(res, 500, { ok: false, error: 'Server problem. Try again.' }));
  }).listen(PORT, () => console.log('jarves-whatsapp listening on ' + PORT));
}

module.exports = {
  encryptBlob, decryptBlob, digitsOnly, extractText, normalizeName, matchContacts,
  sortedChats, sortedContacts, newChatContacts, chatTimestamp, rememberCalls,
  unwrapMessage, messageKind, findChats, normalizeNumberQuery, storeMessage,
  storedMessages, rememberContact, rememberChat, selfNumber,
};
