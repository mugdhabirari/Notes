/**
 * Our secret notes: Cloudflare Worker (free plan)
 *
 *  POST /notify   { pairId }    Header: Authorization: Bearer <Firebase ID token>
 *    Checks the caller really is one of the two phones in that pair, then sends a silent
 *    push (FCM) to the OTHER phone so its widget refreshes within seconds.
 *
 *  Every hour (cron): deletes photos older than 24 hours, and leftovers of unlinked pairs.
 *
 * The Firebase service account key lives ONLY in the secret FIREBASE_SERVICE_ACCOUNT
 * (set with `npx wrangler secret put FIREBASE_SERVICE_ACCOUNT`). It is never in the app or in git.
 */
import { createRemoteJWKSet, importPKCS8, jwtVerify, SignJWT } from 'jose';

export interface Env {
  FIREBASE_SERVICE_ACCOUNT: string; // the whole service-account JSON file, as a secret
}

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
  private_key_id?: string;
}

type Fetch = typeof fetch;

export interface Deps {
  fetch: Fetch;
  /** Returns the Firebase user id (uid) if the token is genuine, otherwise throws. */
  verifyIdToken: (token: string, projectId: string) => Promise<string>;
  now: () => number;
}

// ---------------- Firebase ID token check ----------------

const GOOGLE_JWKS = createRemoteJWKSet(
  new URL('https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com'),
);

async function verifyFirebaseIdToken(token: string, projectId: string): Promise<string> {
  const { payload } = await jwtVerify(token, GOOGLE_JWKS, {
    issuer: `https://securetoken.google.com/${projectId}`,
    audience: projectId,
    algorithms: ['RS256'],
  });
  if (typeof payload.sub !== 'string' || payload.sub.length === 0) throw new Error('no uid');
  return payload.sub;
}

// ---------------- Google access token (from the service account) ----------------

let cachedToken: { value: string; expires: number } | null = null;

export function parseServiceAccount(env: Env): ServiceAccount {
  if (!env.FIREBASE_SERVICE_ACCOUNT) throw new Error('FIREBASE_SERVICE_ACCOUNT secret is not set');
  const sa = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT) as ServiceAccount;
  if (!sa.project_id || !sa.client_email || !sa.private_key) throw new Error('service account JSON is incomplete');
  return sa;
}

async function googleAccessToken(sa: ServiceAccount, deps: Deps): Promise<string> {
  if (cachedToken && cachedToken.expires > deps.now() + 60_000) return cachedToken.value;
  const key = await importPKCS8(sa.private_key, 'RS256');
  const assertion = await new SignJWT({
    scope: 'https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging',
  })
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT', ...(sa.private_key_id ? { kid: sa.private_key_id } : {}) })
    .setIssuer(sa.client_email)
    .setSubject(sa.client_email)
    .setAudience('https://oauth2.googleapis.com/token')
    .setIssuedAt()
    .setExpirationTime('1h')
    .sign(key);
  const res = await deps.fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion }),
  });
  if (!res.ok) throw new Error(`token exchange failed: ${res.status} ${await res.text()}`);
  const json = (await res.json()) as { access_token: string; expires_in: number };
  cachedToken = { value: json.access_token, expires: deps.now() + json.expires_in * 1000 };
  return json.access_token;
}

/** For tests. */
export function resetTokenCache() { cachedToken = null; }

// ---------------- Firestore REST helpers ----------------

type FsValue = { stringValue?: string; arrayValue?: { values?: FsValue[] } };
type FsDoc = { name: string; fields?: Record<string, FsValue> };

const docsBase = (sa: ServiceAccount) =>
  `https://firestore.googleapis.com/v1/projects/${sa.project_id}/databases/(default)/documents`;

async function getDoc(sa: ServiceAccount, token: string, path: string, deps: Deps): Promise<FsDoc | null> {
  const res = await deps.fetch(`${docsBase(sa)}/${path}`, { headers: { Authorization: `Bearer ${token}` } });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`firestore get ${path}: ${res.status}`);
  return (await res.json()) as FsDoc;
}

const str = (d: FsDoc | null, f: string) => d?.fields?.[f]?.stringValue;
const strList = (d: FsDoc | null, f: string) =>
  (d?.fields?.[f]?.arrayValue?.values ?? []).map((v) => v.stringValue).filter((s): s is string => !!s);

// ---------------- /notify ----------------

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

export async function handleNotify(req: Request, env: Env, deps: Deps): Promise<Response> {
  const auth = req.headers.get('Authorization') ?? '';
  const idToken = auth.startsWith('Bearer ') ? auth.slice(7).trim() : '';
  if (!idToken) return json(401, { error: 'missing token' });

  let body: { pairId?: unknown };
  try {
    body = (await req.json()) as { pairId?: unknown };
  } catch {
    return json(400, { error: 'bad json' });
  }
  const pairId = typeof body.pairId === 'string' ? body.pairId : '';
  if (!/^[A-Za-z0-9]{1,128}_[A-Za-z0-9]{1,128}$/.test(pairId)) return json(400, { error: 'bad pairId' });

  const sa = parseServiceAccount(env);
  let uid: string;
  try {
    uid = await deps.verifyIdToken(idToken, sa.project_id);
  } catch {
    return json(401, { error: 'invalid token' });
  }

  const token = await googleAccessToken(sa, deps);
  const pair = await getDoc(sa, token, `pairs/${pairId}`, deps);
  const members = strList(pair, 'members');
  if (!pair || members.length !== 2 || !members.includes(uid)) return json(403, { error: 'not your pair' });

  const other = members.find((m) => m !== uid)!;
  const user = await getDoc(sa, token, `users/${other}`, deps);
  const fcmToken = str(user, 'fcmToken');
  if (!fcmToken) return json(200, { sent: false, reason: 'partner has no push token yet' });

  const res = await deps.fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      message: {
        token: fcmToken,
        data: { type: 'refresh', pairId },
        android: { priority: 'HIGH', collapse_key: 'refresh', ttl: '3600s' },
      },
    }),
  });
  if (res.ok) return json(200, { sent: true });
  if (res.status === 404 || res.status === 400) {
    // Partner's token is stale (e.g. app reinstalled). Nothing to retry.
    return json(200, { sent: false, reason: `fcm ${res.status}` });
  }
  return json(502, { error: `fcm ${res.status}` });
}

// ---------------- hourly cleanup ----------------

async function runQuery(sa: ServiceAccount, token: string, parent: string, structuredQuery: unknown, deps: Deps) {
  const res = await deps.fetch(`${docsBase(sa)}/${parent}:runQuery`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ structuredQuery }),
  });
  if (!res.ok) throw new Error(`runQuery ${parent}: ${res.status}`);
  const rows = (await res.json()) as { document?: { name: string } }[];
  return rows.map((r) => r.document?.name).filter((n): n is string => !!n);
}

async function deleteByName(token: string, name: string, deps: Deps) {
  await deps.fetch(`https://firestore.googleapis.com/v1/${name}`, {
    method: 'DELETE',
    headers: { Authorization: `Bearer ${token}` },
  });
}

export async function cleanup(env: Env, deps: Deps): Promise<number> {
  const sa = parseServiceAccount(env);
  const token = await googleAccessToken(sa, deps);
  const nowIso = new Date(deps.now()).toISOString();
  let deleted = 0;
  let pageToken = '';
  do {
    const url = `${docsBase(sa)}/pairs?pageSize=100&mask.fieldPaths=status${pageToken ? `&pageToken=${encodeURIComponent(pageToken)}` : ''}`;
    const res = await deps.fetch(url, { headers: { Authorization: `Bearer ${token}` } });
    if (!res.ok) throw new Error(`list pairs: ${res.status}`);
    const page = (await res.json()) as { documents?: FsDoc[]; nextPageToken?: string };
    for (const pair of page.documents ?? []) {
      const pairPath = pair.name.split('/documents/')[1];
      const unlinked = str(pair, 'status') === 'unlinked';
      const names = await runQuery(sa, token, pairPath, {
        from: [{ collectionId: 'items' }],
        select: { fields: [{ fieldPath: '__name__' }] },
        ...(unlinked ? {} : {
          where: { fieldFilter: { field: { fieldPath: 'expiresAt' }, op: 'LESS_THAN', value: { timestampValue: nowIso } } },
        }),
        limit: 300,
      }, deps);
      for (const n of names) {
        await deleteByName(token, n, deps);
        deleted++;
      }
    }
    pageToken = page.nextPageToken ?? '';
  } while (pageToken);
  return deleted;
}

// ---------------- entry point ----------------

const realDeps: Deps = { fetch: (...a) => fetch(...a), verifyIdToken: verifyFirebaseIdToken, now: () => Date.now() };

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    const url = new URL(req.url);
    try {
      if (req.method === 'POST' && url.pathname === '/notify') return await handleNotify(req, env, realDeps);
      if (req.method === 'GET' && url.pathname === '/') return new Response('Our secret notes worker is running 💌');
      return json(404, { error: 'not found' });
    } catch (e) {
      console.error(e);
      return json(500, { error: 'server error' });
    }
  },

  async scheduled(_event: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    ctx.waitUntil(cleanup(env, realDeps).then((n) => console.log(`cleanup deleted ${n} items`)));
  },
} satisfies ExportedHandler<Env>;
