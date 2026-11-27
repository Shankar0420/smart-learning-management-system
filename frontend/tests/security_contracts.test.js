import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";

const root = process.cwd();

function walkFiles(dir) {
  const results = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...walkFiles(full));
    } else if (/\.(html|js|css)$/.test(entry.name)) {
      results.push(full);
    }
  }
  return results;
}

test("frontend contains no hardcoded admin keys, plaintext passwords, or authorized Super Admin mobile", () => {
  const sourceDirs = ["index.html", "pages", "admin", "teacher", "student", "js"];
  const bannedPatterns = [
    /Admin123!/,
    /Teacher123!/,
    /Student123!/,
    /admin123/,
    /ADMIN_REG_SECRET/,
    /x-admin-key/i,
    /\/api\/auth\/register-admin/,
    /9905340058/
  ];

  for (const rel of sourceDirs) {
    const fullPath = path.join(root, rel);
    const files = fs.statSync(fullPath).isDirectory() ? walkFiles(fullPath) : [fullPath];
    for (const file of files) {
      const content = fs.readFileSync(file, "utf8");
      for (const pattern of bannedPatterns) {
        assert.equal(
          pattern.test(content),
          false,
          `Security violation: ${pattern} matched in ${path.relative(root, file)}`
        );
      }
    }
  }
});

test("frontend pages and modules enforce LMS 3.0 mobile auth and Super Admin contracts", () => {
  const loginHtml = fs.readFileSync(path.join(root, "pages/login.html"), "utf8");
  assert.match(loginHtml, /name="mobileNumber"/);
  assert.match(loginHtml, /\/api\/auth\/login/);
  assert.match(loginHtml, /rememberMe/);
  assert.doesNotMatch(loginHtml, /register-admin\.html[^"]*">Register/);

  const registerAdmin = fs.readFileSync(path.join(root, "pages/register-admin.html"), "utf8");
  assert.match(registerAdmin, /\/api\/auth\/super-admin\/status/);
  assert.match(registerAdmin, /\/api\/auth\/super-admin\/setup/);
  assert.match(registerAdmin, /confirmPassword/);

  const registerStudent = fs.readFileSync(path.join(root, "pages/register.html"), "utf8");
  assert.match(registerStudent, /name="mobileNumber"/);
  assert.match(registerStudent, /\/api\/auth\/register/);
  assert.match(registerStudent, /PENDING_APPROVAL/);

  const registerTeacher = fs.readFileSync(path.join(root, "pages/register-teacher.html"), "utf8");
  assert.match(registerTeacher, /name="mobileNumber"/);
  assert.match(registerTeacher, /\/api\/auth\/register-teacher/);

  const adminUsersHtml = fs.readFileSync(path.join(root, "admin/users.html"), "utf8");
  assert.doesNotMatch(adminUsersHtml, /Register Administrator/);

  const adminDashboardJs = fs.readFileSync(path.join(root, "js/admin/dashboard.js"), "utf8");
  assert.match(adminDashboardJs, /requireRole\(\["SUPER_ADMIN", "ADMIN"\]\)/);
  assert.match(adminDashboardJs, /\/api\/admin\/password-recovery/);
  assert.match(adminDashboardJs, /\/api\/admin\/security-alerts/);
  assert.match(adminDashboardJs, /\/api\/admin\/overview\/academics/);
  assert.match(adminDashboardJs, /\/api\/admin\/system\/health/);
  assert.match(adminDashboardJs, /\/api\/admin\/system\/backup-status/);

  const commonJs = fs.readFileSync(path.join(root, "js/common.js"), "utf8");
  assert.match(commonJs, /\/api\/auth\/change-password/);
  assert.match(commonJs, /SUPER_ADMIN:/);
  assert.match(commonJs, /aria-expanded/);
  assert.match(commonJs, /bindModalDismiss/);
});

test("public mirror directory stays synchronized with frontend pages and scripts", () => {
  const dirsToSyncCheck = ["index.html", "pages", "admin", "teacher", "student", "js", "css"];
  for (const rel of dirsToSyncCheck) {
    const srcPath = path.join(root, rel);
    const pubPath = path.join(root, "public", rel);
    const files = fs.statSync(srcPath).isDirectory() ? walkFiles(srcPath) : [srcPath];

    for (const srcFile of files) {
      const subRel = path.relative(srcPath, srcFile);
      const mirrorFile = subRel ? path.join(pubPath, subRel) : pubPath;
      assert.ok(fs.existsSync(mirrorFile), `Missing public mirror file: ${path.relative(root, mirrorFile)}`);
      assert.equal(
        fs.readFileSync(srcFile, "utf8"),
        fs.readFileSync(mirrorFile, "utf8"),
        `Public mirror out of sync: ${path.relative(root, mirrorFile)}`
      );
    }
  }
});
