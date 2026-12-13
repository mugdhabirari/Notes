// Run: cd worker && npm test   (uses a fake Google; no real accounts touched)
import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { exportPKCS8, generateKeyPair, decodeJwt } from 'jose';
import { handleNotify, cleanup, resetTokenCache, type Deps, type Env } from '../src/index.ts';

const A = 'aaaUser', B = 'bbbUser', S = 'sssUser';
const PAIR = `${A}_${B}`;
const { privateKey } = await generateKeyPair('RS256', { extractable: true });
const env: Env = {
  FIREBASE_SERVICE_ACCOUNT: JSON.stringify({
    project_id: 'demo-proj', client_email: 'worker@demo-proj.iam.gserviceaccount.com',
    private_key: await exportPKCS8(privateKey), private_key_id: 'k1',
  }),
};

type Call = { url: string; method: string; body?: string };
function fakeGoogle(state: { pairs: Record<string, any>; users: Record<string, any>; items?: Record<string, string[]> }) {
  const calls: Call[] = [];
  const fetchFn = async (input: any, init: any = {}) => {
    const url = String(input);
    const method = init.method ?? 'GET';
    const body = typeof init.body === 'string' ? init.body : init.body?.toString();
    calls.push({ url, method, body });
    const ok = (j: unknown) => new Response(JSON.stringify(j), { status: 200 });
    if (url === 'https://oauth2.googleapis.com/token') return ok({ access_token: 'gtoken', expires_in: 3600 });
    const m = url.match(/documents\/(pairs|users)\/([^/:?]+)$/);
    if (m && method === 'GET') {
      const d = (m[1] === 'pairs' ? state.pairs : state.users)[m[2]];
      return d ? ok(d) : new Response('{}', { status: 404 });
    }
    if (url.includes('/documents/pairs?')) {
      return ok({ documents: Object.entries(state.pairs).map(([id, d]) => ({ name: `projects/demo-proj/databases/(default)/documents/pairs/${id}`, fields: d.fields })) });
    }
    const q = url.match(/documents\/pairs\/([^/:]+):runQuery$/);
    if (q) return ok((state.items?.[q[1]] ?? []).map((n) => ({ document: { name: n } })));
    if (url.includes('fcm.googleapis.com')) return ok({ name: 'msg' });
    if (method === 'DELETE') return ok({});
    return new Response('?', { status: 500 });
  };
  return { calls, fetchFn };
}

const pairDoc = (status = 'active') => ({ fields: { members: { arrayValue: { values: [{ stringValue: A }, { stringValue: B }] } }, status: { stringValue: status } } });
const userDoc = (t: string) => ({ fields: { fcmToken: { stringValue: t } } });
const deps = (fetchFn: any, uid: string | null): Deps => ({
  fetch: fetchFn,
  verifyIdToken: async () => { if (!uid) throw new Error('bad'); return uid; },
  now: () => Date.parse('2026-12-13T12:00:00Z'),
});
const req = (body: unknown, token: string | null = 'idtoken') => new Request('https://w/notify', {
  method: 'POST', body: JSON.stringify(body),
  headers: token ? { Authorization: `Bearer ${token}` } : {},
});

beforeEach(() => resetTokenCache());

test('no token → 401', async () => {
  const g = fakeGoogle({ pairs: {}, users: {} });
  const r = await handleNotify(req({ pairId: PAIR }, null), env, deps(g.fetchFn, A));
  assert.equal(r.status, 401);
});

test('fake token → 401', async () => {
  const g = fakeGoogle({ pairs: { [PAIR]: pairDoc() }, users: {} });
  const r = await handleNotify(req({ pairId: PAIR }), env, deps(g.fetchFn, null));
  assert.equal(r.status, 401);
  assert.ok(!g.calls.some((c) => c.url.includes('fcm')));
});

test('bad pairId → 400', async () => {
  const g = fakeGoogle({ pairs: {}, users: {} });
  const r = await handleNotify(req({ pairId: '../users/x' }), env, deps(g.fetchFn, A));
  assert.equal(r.status, 400);
});

test('a stranger cannot push to our phones → 403', async () => {
  const g = fakeGoogle({ pairs: { [PAIR]: pairDoc() }, users: { [A]: userDoc('tA'), [B]: userDoc('tB') } });
  const r = await handleNotify(req({ pairId: PAIR }), env, deps(g.fetchFn, S));
  assert.equal(r.status, 403);
  assert.ok(!g.calls.some((c) => c.url.includes('fcm')));
});

test('A posting pushes a silent refresh to B (and only B)', async () => {
  const g = fakeGoogle({ pairs: { [PAIR]: pairDoc() }, users: { [A]: userDoc('tA'), [B]: userDoc('tB') } });
  const r = await handleNotify(req({ pairId: PAIR }), env, deps(g.fetchFn, A));
  assert.equal(r.status, 200);
  assert.deepEqual(await r.json(), { sent: true });
  const fcm = g.calls.find((c) => c.url.includes('fcm.googleapis.com/v1/projects/demo-proj/messages:send'))!;
  const msg = JSON.parse(fcm.body!).message;
  assert.equal(msg.token, 'tB');
  assert.equal(msg.android.priority, 'HIGH');
  assert.equal(msg.data.type, 'refresh');
  assert.equal(msg.notification, undefined); // silent: no visible notification

  // The service account was used to sign a proper Google token request.
  const tok = g.calls.find((c) => c.url === 'https://oauth2.googleapis.com/token')!;
  const claims = decodeJwt(new URLSearchParams(tok.body!).get('assertion')!);
  assert.equal(claims.iss, 'worker@demo-proj.iam.gserviceaccount.com');
  assert.match(String(claims.scope), /firebase\.messaging/);
});

test('partner without push token yet → ok, nothing sent', async () => {
  const g = fakeGoogle({ pairs: { [PAIR]: pairDoc() }, users: {} });
  const r = await handleNotify(req({ pairId: PAIR }), env, deps(g.fetchFn, B));
  assert.equal(r.status, 200);
  assert.equal((await r.json() as any).sent, false);
});

test('hourly cleanup deletes expired photos and unlinked leftovers', async () => {
  const base = 'projects/demo-proj/databases/(default)/documents/pairs';
  const g = fakeGoogle({
    pairs: { [PAIR]: pairDoc('active'), 'cccUser_dddUser': pairDoc('unlinked') },
    users: {},
    items: { [PAIR]: [`${base}/${PAIR}/items/oldPhoto`], 'cccUser_dddUser': [`${base}/cccUser_dddUser/items/n1`, `${base}/cccUser_dddUser/items/n2`] },
  });
  const n = await cleanup(env, deps(g.fetchFn, null));
  assert.equal(n, 3);
  const queries = g.calls.filter((c) => c.url.endsWith(':runQuery')).map((c) => JSON.parse(c.body!).structuredQuery);
  assert.equal(queries[0].where.fieldFilter.field.fieldPath, 'expiresAt'); // active pair: only expired
  assert.equal(queries[0].where.fieldFilter.value.timestampValue, '2026-12-13T12:00:00.000Z');
  assert.equal(queries[1].where, undefined);                                // unlinked pair: everything
  assert.equal(g.calls.filter((c) => c.method === 'DELETE').length, 3);
});
