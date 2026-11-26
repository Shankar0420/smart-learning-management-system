import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

function walkFiles(dir, exts) {
  const out = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (['node_modules', 'dist', 'public', 'tests'].includes(entry.name)) continue;
      out.push(...walkFiles(full, exts));
    } else if (exts.some(ext => entry.name.endsWith(ext))) {
      out.push(full);
    }
  }
  return out;
}

test('frontend contains no hardcoded admin registration keys or plaintext demo passwords', () => {
  const root = process.cwd();
  const files = walkFiles(root, ['.html', '.js', '.ts']);
  const bannedPatterns = [
    /ADMIN_SECRET_KEY_2026_GALGOTIAS/,
    /ADMIN_LOCAL_SECRET_KEY_2026/,
    /25bb53358f5b0802fc764175bf9a54e542f97cbc46581daab084cf439ca6f177/,
    /admin123/,
    /teacher123/,
    /student123/,
    /\/api\/auth\/register-admin/
  ];

  for (const file of files) {
    const content = fs.readFileSync(file, 'utf8');
    for (const pattern of bannedPatterns) {
      assert.equal(pattern.test(content), false, `Found banned secret/endpoint ${pattern} in ${file}`);
    }
  }
});

test('frontend pages and modules enforce repaired API contracts', () => {
  const root = process.cwd();

  const commonJs = fs.readFileSync(path.join(root, 'js/common.js'), 'utf8');
  assert.match(commonJs, /window\.api\.put\("\/api\/notifications\/read-all"/);
  assert.match(commonJs, /res\.unreadCount/);
  assert.match(commonJs, /n\.readStatus/);

  const materialsJs = fs.readFileSync(path.join(root, 'js/student/study-materials.js'), 'utf8');
  assert.match(materialsJs, /\/api\/materials\/search\?keyword=/);
  assert.match(materialsJs, /window\.api\.fetchBlobUrl/);
  assert.match(materialsJs, /window\.api\.download/);

  const gradesJs = fs.readFileSync(path.join(root, 'js/student/grades.js'), 'utf8');
  assert.match(gradesJs, /\/api\/certificates\/courses\/\$\{courseId\}\/generate/);
  assert.doesNotMatch(gradesJs, /\/api\/courses\/enrolled/);

  const learningJs = fs.readFileSync(path.join(root, 'js/student/learning.js'), 'utf8');
  assert.match(learningJs, /\/api\/discussions\/courses\/\$\{courseId\}/);
  assert.match(learningJs, /t\.replyCount/);
  assert.match(learningJs, /t\.authorName/);
  assert.match(learningJs, /r\.acceptedSolution/);

  const teacherProfileJs = fs.readFileSync(path.join(root, 'js/teacher/profile.js'), 'utf8');
  assert.match(teacherProfileJs, /\/api\/faculty\/me/);
  assert.match(teacherProfileJs, /\/api\/faculty\/documents/);
  assert.doesNotMatch(teacherProfileJs, /\/api\/faculty\/\$\{user\.id\}/);

  const registerAdminHtml = fs.readFileSync(path.join(root, 'pages/register-admin.html'), 'utf8');
  assert.match(registerAdminHtml, /window\.auth\.requireRole\("ADMIN"\)/);
  assert.match(registerAdminHtml, /\/api\/admin\/administrators/);
});

test('public mirror directory stays synchronized with frontend pages and scripts', () => {
  const root = process.cwd();
  const pairs = [
    ['index.html', 'public/index.html'],
    ['pages/login.html', 'public/pages/login.html'],
    ['pages/register-admin.html', 'public/pages/register-admin.html'],
    ['js/auth.js', 'public/js/auth.js'],
    ['js/api.js', 'public/js/api.js'],
    ['js/common.js', 'public/js/common.js'],
    ['js/student/study-materials.js', 'public/js/student/study-materials.js'],
    ['js/student/grades.js', 'public/js/student/grades.js'],
    ['js/teacher/profile.js', 'public/js/teacher/profile.js']
  ];

  for (const [src, pub] of pairs) {
    assert.equal(
      fs.readFileSync(path.join(root, src), 'utf8'),
      fs.readFileSync(path.join(root, pub), 'utf8'),
      `Public copy out of sync for ${src}`
    );
  }
});
