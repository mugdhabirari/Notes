// Tests for firestore.rules. Run: cd tests/rules && npm install && npm test
// Pretends to be three phones: A and B (the couple) and S (a stranger).
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import {
  initializeTestEnvironment, assertSucceeds, assertFails,
} from '@firebase/rules-unit-testing';
import {
  doc, getDoc, setDoc, updateDoc, deleteDoc, collection, addDoc, getDocs, query, where,
  serverTimestamp, Timestamp, Bytes, deleteField,
} from 'firebase/firestore';

const A = 'aaaUser', B = 'bbbUser', S = 'sssUser';
const PAIR = `${A}_${B}`;
const CODE_A = 'AAA222', CODE_B = 'BBB333', CODE_S = 'SSS444';
let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-our-secret-notes',
    firestore: { rules: readFileSync('../../firestore.rules', 'utf8'), host: '127.0.0.1', port: 8080 },
  });
});
after(async () => env.cleanup());
beforeEach(async () => env.clearFirestore());

const db = (uid) => env.authenticatedContext(uid).firestore();
const anon = () => env.unauthenticatedContext().firestore();

async function seedCodes() {
  await env.withSecurityRulesDisabled(async (ctx) => {
    const d = ctx.firestore();
    await setDoc(doc(d, 'codes', CODE_A), { uid: A, createdAt: Timestamp.now() });
    await setDoc(doc(d, 'codes', CODE_B), { uid: B, createdAt: Timestamp.now() });
    await setDoc(doc(d, 'codes', CODE_S), { uid: S, createdAt: Timestamp.now() });
  });
}
const startBody = (me, codeOfOther, name = 'M') => ({
  members: [A, B], status: 'pending', confirmed: { [me]: true }, names: { [me]: name },
  proof: { [me]: codeOfOther }, createdAt: serverTimestamp(),
});
async function activePair() {
  await seedCodes();
  await setDoc(doc(db(A), 'pairs', PAIR), startBody(A, CODE_B));
  await updateDoc(doc(db(B), 'pairs', PAIR), {
    'confirmed.bbbUser': true, 'names.bbbUser': 'J', 'proof.bbbUser': CODE_A, status: 'active',
  });
}
const note = (uid, extra = {}) => ({
  type: 'note', authorUid: uid, authorName: 'M', createdAt: serverTimestamp(), text: 'hi', ...extra,
});

// ---------- codes ----------
test('signed-out phones can do nothing', async () => {
  await seedCodes();
  await assertFails(getDoc(doc(anon(), 'codes', CODE_A)));
  await assertFails(setDoc(doc(anon(), 'codes', 'ZZZ999'), { uid: 'x', createdAt: serverTimestamp() }));
});

test('a phone can create its own code, look one up, but not list or steal', async () => {
  await seedCodes();
  await assertSucceeds(setDoc(doc(db(A), 'codes', 'NEW234'), { uid: A, createdAt: serverTimestamp() }));
  await assertSucceeds(getDoc(doc(db(S), 'codes', CODE_A)));
  await assertFails(getDocs(collection(db(S), 'codes')));
  await assertFails(setDoc(doc(db(S), 'codes', CODE_A), { uid: S, createdAt: serverTimestamp() })); // overwrite
  await assertFails(setDoc(doc(db(S), 'codes', 'FAK234'), { uid: A, createdAt: serverTimestamp() })); // someone else's uid
  await assertFails(setDoc(doc(db(A), 'codes', 'bad'), { uid: A, createdAt: serverTimestamp() })); // bad format
  await assertFails(deleteDoc(doc(db(S), 'codes', CODE_A)));
  await assertSucceeds(deleteDoc(doc(db(A), 'codes', CODE_A)));
});

// ---------- users ----------
test('push tokens are private to their phone', async () => {
  await assertSucceeds(setDoc(doc(db(A), 'users', A), { fcmToken: 't', updatedAt: serverTimestamp() }));
  await assertFails(getDoc(doc(db(B), 'users', A)));
  await assertFails(setDoc(doc(db(B), 'users', A), { fcmToken: 'evil', updatedAt: serverTimestamp() }));
});

// ---------- pairing ----------
test('full pairing flow works with both codes', async () => {
  await activePair();
  const snap = await getDoc(doc(db(A), 'pairs', PAIR));
  if (snap.data().status !== 'active') throw new Error('not active');
});

test('cannot start a pair without knowing the other code', async () => {
  await seedCodes();
  await assertFails(setDoc(doc(db(A), 'pairs', PAIR), startBody(A, CODE_S))); // S's code, not B's
  await assertFails(setDoc(doc(db(A), 'pairs', PAIR), startBody(A, 'NOPE22')));
});

test('a stranger cannot create, read or join our pair', async () => {
  await activePair();
  await assertFails(getDoc(doc(db(S), 'pairs', PAIR)));
  await assertFails(setDoc(doc(db(S), 'pairs', PAIR), startBody(A, CODE_B)));
  await assertFails(updateDoc(doc(db(S), 'pairs', PAIR), { status: 'unlinked' }));
  await assertFails(getDocs(query(collection(db(S), 'pairs'), where('members', 'array-contains', A))));
});

test('a phone cannot activate a pair alone or confirm twice', async () => {
  await seedCodes();
  const body = startBody(A, CODE_B);
  body.status = 'active';
  await assertFails(setDoc(doc(db(A), 'pairs', PAIR), body));
  await assertSucceeds(setDoc(doc(db(A), 'pairs', PAIR), startBody(A, CODE_B)));
  await assertFails(updateDoc(doc(db(A), 'pairs', PAIR), {
    'confirmed.bbbUser': true, 'proof.aaaUser': CODE_B, status: 'active',
  }));
});

test('confirming needs the other phone\'s real code', async () => {
  await seedCodes();
  await setDoc(doc(db(A), 'pairs', PAIR), startBody(A, CODE_B));
  await assertFails(updateDoc(doc(db(B), 'pairs', PAIR), {
    'confirmed.bbbUser': true, 'names.bbbUser': 'J', 'proof.bbbUser': CODE_S, status: 'active',
  }));
});

test('members can list their pairs, rename themselves only, and unlink', async () => {
  await activePair();
  await assertSucceeds(getDocs(query(collection(db(B), 'pairs'), where('members', 'array-contains', B))));
  await assertSucceeds(updateDoc(doc(db(B), 'pairs', PAIR), { 'names.bbbUser': 'Jo' }));
  await assertFails(updateDoc(doc(db(B), 'pairs', PAIR), { 'names.aaaUser': 'hacked' }));
  await assertFails(updateDoc(doc(db(B), 'pairs', PAIR), { members: [B, S] }));
  await assertSucceeds(updateDoc(doc(db(B), 'pairs', PAIR), { status: 'unlinked' }));
  await assertFails(deleteDoc(doc(db(A), 'pairs', PAIR)));
});

test('after unlinking, the pair can be started again with codes', async () => {
  await activePair();
  await updateDoc(doc(db(A), 'pairs', PAIR), { status: 'unlinked' });
  await assertSucceeds(setDoc(doc(db(B), 'pairs', PAIR), startBody(B, CODE_A, 'J')));
});

// ---------- items ----------
test('the two phones can post and read notes, doodles and photos', async () => {
  await activePair();
  const items = collection(db(A), 'pairs', PAIR, 'items');
  await assertSucceeds(addDoc(items, note(A)));
  await assertSucceeds(addDoc(items, {
    type: 'doodle', authorUid: A, authorName: 'M', createdAt: serverTimestamp(), image: Bytes.fromUint8Array(new Uint8Array(1000)),
  }));
  await assertSucceeds(addDoc(items, {
    type: 'photo', authorUid: A, authorName: 'M', createdAt: serverTimestamp(),
    image: Bytes.fromUint8Array(new Uint8Array(1000)),
    expiresAt: Timestamp.fromMillis(Date.now() + 24 * 3600 * 1000),
  }));
  const seen = await assertSucceeds(getDocs(collection(db(B), 'pairs', PAIR, 'items')));
  if (seen.size !== 3) throw new Error(`B saw ${seen.size} items`);
});

test('a stranger can never read or post items', async () => {
  await activePair();
  await addDoc(collection(db(A), 'pairs', PAIR, 'items'), note(A));
  await assertFails(getDocs(collection(db(S), 'pairs', PAIR, 'items')));
  await assertFails(addDoc(collection(db(S), 'pairs', PAIR, 'items'), note(S)));
});

test('no posting before both phones confirmed, or after unlinking', async () => {
  await seedCodes();
  await setDoc(doc(db(A), 'pairs', PAIR), startBody(A, CODE_B));
  await assertFails(addDoc(collection(db(A), 'pairs', PAIR, 'items'), note(A)));
  await env.clearFirestore();
  await activePair();
  await updateDoc(doc(db(A), 'pairs', PAIR), { status: 'unlinked' });
  await assertFails(addDoc(collection(db(A), 'pairs', PAIR, 'items'), note(A)));
  await assertFails(getDocs(collection(db(B), 'pairs', PAIR, 'items')));
});

test('items must be honest and small', async () => {
  await activePair();
  const items = collection(db(A), 'pairs', PAIR, 'items');
  await assertFails(addDoc(items, note(B)));                              // pretending to be B
  await assertFails(addDoc(items, note(A, { text: '' })));
  await assertFails(addDoc(items, note(A, { text: 'x'.repeat(501) })));
  await assertFails(addDoc(items, note(A, { createdAt: Timestamp.fromMillis(0) }))); // fake time
  await assertFails(addDoc(items, note(A, { extra: 1 })));
  await assertFails(addDoc(items, {
    type: 'photo', authorUid: A, authorName: 'M', createdAt: serverTimestamp(),
    image: Bytes.fromUint8Array(new Uint8Array(10)),
    expiresAt: Timestamp.fromMillis(Date.now() + 30 * 24 * 3600 * 1000), // tries to live 30 days
  }));
  await assertFails(addDoc(items, {
    type: 'doodle', authorUid: A, authorName: 'M', createdAt: serverTimestamp(),
    image: Bytes.fromUint8Array(new Uint8Array(950 * 1024)),                // too big
  }));
});

test('items cannot be edited; members can delete', async () => {
  await activePair();
  const ref = await addDoc(collection(db(A), 'pairs', PAIR, 'items'), note(A));
  await assertFails(updateDoc(doc(db(B), 'pairs', PAIR, 'items', ref.id), { text: 'changed' }));
  await assertFails(deleteDoc(doc(db(S), 'pairs', PAIR, 'items', ref.id)));
  await assertSucceeds(deleteDoc(doc(db(B), 'pairs', PAIR, 'items', ref.id)));
});

// ---------- voice notes ----------
const voice = (uid, extra = {}) => ({
  type: 'voice', authorUid: uid, authorName: 'M', createdAt: serverTimestamp(),
  audio: Bytes.fromUint8Array(new Uint8Array(240 * 1024)), durationMs: 12000, wave: [1, 4, 7, 3, 9], ...extra,
});

test('the two phones can post and play voice notes', async () => {
  await activePair();
  await assertSucceeds(addDoc(collection(db(A), 'pairs', PAIR, 'items'), voice(A)));
  const seen = await assertSucceeds(getDocs(collection(db(B), 'pairs', PAIR, 'items')));
  if (seen.size !== 1) throw new Error('B did not see the voice note');
});

test('voice notes: strangers blocked, max ~1 minute, no huge files', async () => {
  await activePair();
  const items = collection(db(A), 'pairs', PAIR, 'items');
  await assertFails(addDoc(collection(db(S), 'pairs', PAIR, 'items'), voice(S)));
  await assertFails(addDoc(items, voice(A, { durationMs: 5 * 60 * 1000 })));         // 5 minutes
  await assertFails(addDoc(items, voice(A, { durationMs: 12.5 })));                 // not a whole number
  await assertFails(addDoc(items, voice(A, { audio: Bytes.fromUint8Array(new Uint8Array(950 * 1024)) })));
  await assertFails(addDoc(items, voice(A, { wave: new Array(100).fill(1) })));
  await assertFails(addDoc(items, voice(B)));                                        // pretending to be B
});

test('old photos stay as memories (nothing forces deletion), still no editing', async () => {
  await activePair();
  const ref = await addDoc(collection(db(A), 'pairs', PAIR, 'items'), {
    type: 'photo', authorUid: A, authorName: 'M', createdAt: serverTimestamp(),
    image: Bytes.fromUint8Array(new Uint8Array(100)), expiresAt: Timestamp.fromMillis(Date.now() + 3600 * 1000),
  });
  await assertSucceeds(getDoc(doc(db(B), 'pairs', PAIR, 'items', ref.id)));
  await assertFails(updateDoc(doc(db(B), 'pairs', PAIR, 'items', ref.id), { expiresAt: Timestamp.fromMillis(Date.now() + 99e9) }));
});
