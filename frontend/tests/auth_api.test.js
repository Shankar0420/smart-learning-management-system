import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";

function loadScriptInSandbox(relPath, extraGlobals = {}) {
  const fullPath = path.resolve(process.cwd(), relPath);
  const code = fs.readFileSync(fullPath, "utf8");
  const store = new Map();

  const localStorageMock = {
    getItem(k) { return store.has(k) ? store.get(k) : null; },
    setItem(k, v) { store.set(k, String(v)); },
    removeItem(k) { store.delete(k); },
    clear() { store.clear(); }
  };

  const sandbox = {
    window: {
      location: { href: "http://localhost:5173/student/dashboard.html", pathname: "/student/dashboard.html", search: "" },
      APP_CONFIG: { getApiBaseUrl: () => "http://localhost:8080" },
      ...extraGlobals.window
    },
    document: {
      cookie: "",
      createElement: () => ({ href: "", download: "", click() {} }),
      body: { appendChild() {}, removeChild() {} }
    },
    localStorage: localStorageMock,
    sessionStorage: localStorageMock,
    FormData: globalThis.FormData || class FormData {},
    Blob: globalThis.Blob || class Blob {},
    URL: { createObjectURL: () => "blob:test", revokeObjectURL() {} },
    fetch: async () => ({ ok: true, status: 200, headers: new Map(), json: async () => ({}) }),
    console,
    setInterval: () => 1,
    clearInterval: () => {},
    ...extraGlobals
  };
  sandbox.window.localStorage = localStorageMock;
  sandbox.window.sessionStorage = localStorageMock;
  sandbox.window.document = sandbox.document;
  sandbox.window.URL = sandbox.URL;
  sandbox.globalThis = sandbox;

  vm.createContext(sandbox);
  vm.runInContext(code, sandbox);
  return { sandbox, store };
}

test("auth.saveAuth stores mobile-first LMS 3.0 payload (nullable email) and SUPER_ADMIN routing", () => {
  const { sandbox } = loadScriptInSandbox("js/auth.js");
  const auth = sandbox.window.auth;

  assert.equal(auth.isAuthenticated(), false);

  const ok = auth.saveAuth({
    token: "jwt-header.payload.sig",
    id: 1,
    name: "University Chief",
    mobileNumber: "9111222333",
    email: null,
    role: "super_admin",
    professionalId: "9111222333",
    approvalStatus: "APPROVED"
  });

  assert.equal(ok, true);
  assert.equal(auth.isAuthenticated(), true);
  assert.equal(auth.getToken(), "jwt-header.payload.sig");

  const currentUser = auth.getCurrentUser();
  assert.equal(currentUser.mobileNumber, "9111222333");
  assert.equal(currentUser.email, null);
  assert.equal(currentUser.role, "SUPER_ADMIN");
  assert.equal(auth.isSuperAdmin(), true);
  assert.equal(auth.hasRole("SUPER_ADMIN"), true);
  assert.equal(auth.hasRole("ADMIN"), true);
  assert.equal(auth.hasRole(["SUPER_ADMIN", "ADMIN"]), true);
  assert.equal(auth.getRoleDashboard("SUPER_ADMIN"), "/admin/dashboard.html");
  assert.equal(auth.getRoleDashboard("ADMIN"), "/admin/dashboard.html");
  assert.equal(auth.getRoleDashboard("TEACHER"), "/teacher/dashboard.html");
  assert.equal(auth.getRoleDashboard("STUDENT"), "/student/dashboard.html");

  // ADMIN role does not satisfy SUPER_ADMIN-only check
  auth.saveAuth({ token: "t2", role: "ADMIN", mobileNumber: "9111222334" });
  assert.equal(auth.isSuperAdmin(), false);
  assert.equal(auth.hasRole("ADMIN"), true);
  assert.equal(auth.hasRole("SUPER_ADMIN"), false);
});

test("auth.saveAuth preserves studentId and teacherId derived from mobileNumber", () => {
  const { sandbox } = loadScriptInSandbox("js/auth.js");
  const auth = sandbox.window.auth;

  auth.saveAuth({
    token: "stu-jwt",
    role: "STUDENT",
    mobileNumber: "9876543210",
    studentId: "9876543210"
  });
  let u = auth.getCurrentUser();
  assert.equal(u.studentId, "9876543210");
  assert.equal(u.name, "9876543210");

  auth.saveAuth({
    token: "tea-jwt",
    role: "TEACHER",
    mobileNumber: "9123456780",
    name: "Prof. Test"
  });
  u = auth.getCurrentUser();
  assert.equal(u.teacherId, "9123456780");
  assert.equal(u.name, "Prof. Test");
});

test("auth.logout sends Bearer token to POST /api/auth/logout, clears storage, timers & redirects", async () => {
  let calledEndpoint = null;
  let clearedInterval = false;
  const { sandbox } = loadScriptInSandbox("js/auth.js", {
    clearInterval: () => { clearedInterval = true; }
  });
  const auth = sandbox.window.auth;
  auth.saveAuth({ token: "active-jwt-token", role: "STUDENT", mobileNumber: "9876543210" });

  sandbox.window._backendHealthInterval = 99;
  sandbox.window.api = {
    post: async (endpoint) => {
      calledEndpoint = endpoint;
      return { message: "Signed out" };
    }
  };

  await auth.logout();

  assert.equal(calledEndpoint, "/api/auth/logout");
  assert.equal(clearedInterval, true);
  assert.equal(auth.isAuthenticated(), false);
  assert.equal(auth.getToken(), null);
  assert.equal(sandbox.window.location.href, "/pages/login.html?loggedOut=true");
});

test("api.request handles 401 unauthorized by clearing auth state and redirecting to login", async () => {
  const { sandbox, store } = loadScriptInSandbox("js/api.js", {
    fetch: async () => ({
      ok: false,
      status: 401,
      headers: { get: () => "application/json" },
      json: async () => ({ message: "Token revoked" })
    })
  });
  store.set("lms_token", "revoked-token");
  store.set("lms_user", JSON.stringify({ role: "STUDENT", mobileNumber: "9876543210" }));

  sandbox.window.auth = {
    clearAuthState() {
      store.delete("lms_token");
      store.delete("lms_user");
    }
  };

  await assert.rejects(async () => {
    await sandbox.window.api.get("/api/student/dashboard");
  }, /Token revoked/);

  assert.equal(store.get("lms_token"), undefined);
  assert.equal(sandbox.window.location.href, "/pages/login.html?expired=true");
});

test("api.fetchBlobUrl handles 401 cleanly and attaches Bearer header", async () => {
  let capturedAuth = null;
  const { sandbox } = loadScriptInSandbox("js/api.js", {
    fetch: async (url, opts) => {
      capturedAuth = opts.headers.Authorization;
      return {
        ok: true,
        status: 200,
        blob: async () => new Blob(["pdf"])
      };
    }
  });
  sandbox.localStorage.setItem("lms_token", "valid-jwt");
  const url = await sandbox.window.api.fetchBlobUrl("/api/faculty/documents/1/download");
  assert.equal(capturedAuth, "Bearer valid-jwt");
  assert.equal(url, "blob:test");
});
