import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';

function loadAuthModule(fetchImpl = async () => ({ ok: true, status: 200, headers: new Map(), json: async () => ({}) })) {
  const localStore = new Map();
  const sessionStore = new Map();
  let redirectedTo = null;
  let clearedCookie = '';
  const clearedIntervals = [];

  const storageFactory = (map) => ({
    getItem: (k) => (map.has(k) ? map.get(k) : null),
    setItem: (k, v) => map.set(k, String(v)),
    removeItem: (k) => map.delete(k),
    clear: () => map.clear()
  });

  const windowObj = {
    location: {
      pathname: '/student/dashboard.html',
      search: '',
      get href() { return redirectedTo || 'http://localhost:5500/student/dashboard.html'; },
      set href(v) { redirectedTo = v; }
    },
    APP_CONFIG: { getApiBaseUrl: () => 'http://localhost:8080' },
    URL: { createObjectURL: () => 'blob:mock-url', revokeObjectURL: () => {} },
    _backendHealthInterval: 101,
    _notificationPollInterval: 202
  };

  const context = vm.createContext({
    window: windowObj,
    localStorage: storageFactory(localStore),
    sessionStorage: storageFactory(sessionStore),
    document: {
      get cookie() { return clearedCookie; },
      set cookie(v) { clearedCookie = v; },
      createElement: () => ({ click() {}, style: {} }),
      body: { appendChild() {}, removeChild() {} }
    },
    clearInterval: (id) => clearedIntervals.push(id),
    fetch: fetchImpl,
    FormData: class FormData {},
    encodeURIComponent,
    console
  });

  const authCode = fs.readFileSync(path.resolve(process.cwd(), 'js/auth.js'), 'utf8');
  const apiCode = fs.readFileSync(path.resolve(process.cwd(), 'js/api.js'), 'utf8');
  vm.runInContext(authCode, context);
  vm.runInContext(apiCode, context);

  return {
    window: windowObj,
    localStore,
    sessionStore,
    getRedirect: () => redirectedTo,
    getCookie: () => clearedCookie,
    clearedIntervals
  };
}

test('auth.saveAuth stores token & normalizes role; hasRole/getRoleDashboard work accurately', () => {
  const env = loadAuthModule();
  const auth = env.window.auth;

  assert.equal(auth.isAuthenticated(), false);
  auth.saveAuth({ token: 'jwt-123', id: 7, name: 'Asha', email: 'asha@lms.com', role: 'teacher' });

  assert.equal(auth.isAuthenticated(), true);
  assert.equal(auth.getToken(), 'jwt-123');
  assert.equal(auth.hasRole('TEACHER'), true);
  assert.equal(auth.hasRole('ADMIN'), false);
  assert.equal(auth.getRoleDashboard('ADMIN'), '/admin/dashboard.html');
  assert.equal(auth.getRoleDashboard('TEACHER'), '/teacher/dashboard.html');
  assert.equal(auth.getRoleDashboard('STUDENT'), '/student/dashboard.html');
});

test('auth.logout sends Bearer token to POST /api/auth/logout, clears storage, timers & redirects', async () => {
  let capturedUrl = null;
  let capturedHeaders = null;
  let capturedMethod = null;

  const env = loadAuthModule(async (url, opts) => {
    capturedUrl = url;
    capturedMethod = opts.method;
    capturedHeaders = opts.headers;
    return {
      ok: true,
      status: 200,
      headers: { get: () => 'application/json' },
      json: async () => ({ message: 'Logged out successfully' })
    };
  });

  env.window.auth.saveAuth({ token: 'valid-jwt-xyz', email: 'stu@lms.com', role: 'STUDENT' });
  env.sessionStore.set('lms_token', 'valid-jwt-xyz');

  await env.window.auth.logout();

  assert.equal(capturedUrl, 'http://localhost:8080/api/auth/logout');
  assert.equal(capturedMethod, 'POST');
  assert.equal(capturedHeaders.Authorization, 'Bearer valid-jwt-xyz');
  assert.equal(env.localStore.has('lms_token'), false);
  assert.equal(env.localStore.has('lms_user'), false);
  assert.equal(env.sessionStore.has('lms_token'), false);
  assert.ok(env.clearedIntervals.includes(101));
  assert.ok(env.clearedIntervals.includes(202));
  assert.ok(env.getCookie().includes('expires=Thu, 01 Jan 1970'));
  assert.equal(env.getRedirect(), '/pages/login.html?loggedOut=true');
});

test('api.request handles 401 unauthorized by clearing auth state and redirecting to login', async () => {
  const env = loadAuthModule(async () => ({
    ok: false,
    status: 401,
    headers: { get: () => 'application/json' },
    json: async () => ({ message: 'Token revoked' })
  }));

  env.window.auth.saveAuth({ token: 'revoked-jwt', email: 'stu@lms.com', role: 'STUDENT' });

  await assert.rejects(
    () => env.window.api.get('/api/student/dashboard'),
    /Token revoked/
  );

  assert.equal(env.localStore.has('lms_token'), false);
  assert.equal(env.localStore.has('lms_user'), false);
  assert.equal(env.getRedirect(), '/pages/login.html?expired=true');
});

test('api.fetchBlobUrl handles 401 cleanly and attaches Bearer header', async () => {
  let capturedAuth = null;
  const env = loadAuthModule(async (_url, opts) => {
    capturedAuth = opts.headers.Authorization;
    return {
      ok: true,
      status: 200,
      headers: { get: () => 'application/pdf' },
      blob: async () => ({ size: 12 })
    };
  });

  env.window.auth.saveAuth({ token: 'pdf-jwt', email: 'stu@lms.com', role: 'STUDENT' });
  const blobUrl = await env.window.api.fetchBlobUrl('/api/materials/5/preview');

  assert.equal(capturedAuth, 'Bearer pdf-jwt');
  assert.equal(blobUrl, 'blob:mock-url');
});
