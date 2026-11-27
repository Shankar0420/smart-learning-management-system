/**
 * Galgotias LMS 3.0
 * 20-Module Super Administrator Control Center Controller
 */

let pendingRejectHandler = null;

document.addEventListener("DOMContentLoaded", async () => {
  if (!window.auth.requireRole(["SUPER_ADMIN", "ADMIN"])) return;

  const user = window.auth.getCurrentUser();
  window.common.initDashboardLayout((user && user.role) || "SUPER_ADMIN", "dashboard");

  initControlCenterTabs();
  initRejectionDialog();
  setupAnnouncementForm();
  await refreshAllControlCenter();
});

function initControlCenterTabs() {
  const tabBtns = document.querySelectorAll(".cc-tab-btn");
  tabBtns.forEach(btn => {
    btn.addEventListener("click", () => {
      const targetId = btn.getAttribute("data-cc-panel");
      tabBtns.forEach(other => other.setAttribute("aria-selected", String(other === btn)));
      document.querySelectorAll("section[role='tabpanel']").forEach(panel => {
        panel.hidden = panel.id !== targetId;
      });
    });
  });
}

function initRejectionDialog() {
  const dialog = document.getElementById("rejection-reason-dialog");
  const form = document.getElementById("rejection-reason-form");
  const closeBtn = document.getElementById("reject-dialog-close");
  const cancelBtn = document.getElementById("reject-dialog-cancel");
  const reasonInput = document.getElementById("reject-reason-input");

  const close = () => {
    pendingRejectHandler = null;
    reasonInput.value = "";
    if (typeof dialog.close === "function" && dialog.open) dialog.close("cancel");
  };
  closeBtn?.addEventListener("click", close);
  cancelBtn?.addEventListener("click", close);

  form?.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!pendingRejectHandler) return;
    const reason = reasonInput.value.trim();
    const submitBtn = document.getElementById("reject-dialog-submit");
    submitBtn.disabled = true;
    try {
      await pendingRejectHandler(reason);
      close();
    } finally {
      submitBtn.disabled = false;
    }
  });
}

function openRejectionDialog(title, subtitle, onConfirm) {
  pendingRejectHandler = onConfirm;
  document.getElementById("reject-dialog-title").innerText = title;
  document.getElementById("reject-dialog-subtitle").innerText = subtitle;
  document.getElementById("reject-reason-input").value = "";
  const dialog = document.getElementById("rejection-reason-dialog");
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "true");
}

window.refreshAllControlCenter = async function() {
  await Promise.all([
    loadAdminDashboardStats(),
    loadApprovalsCenter(),
    loadPasswordRecoveryQueue(),
    loadAcademicOverview(),
    loadAdminAnnouncements(),
    loadAcademicCalendarEvents(),
    loadSystemHealthAndBackup(),
    loadSecurityAlerts(),
    loadSuperAdminNotifications(),
    loadAdminAuditLogs()
  ]);
};

async function loadAdminDashboardStats() {
  const errorArea = document.getElementById("admin-error-area");
  errorArea.classList.add("hidden");

  try {
    const data = await window.api.get("/api/admin/dashboard");
    document.getElementById("stat-admin-students").innerText = data.totalStudents ?? 0;
    document.getElementById("stat-admin-teachers").innerText = data.totalTeachers ?? 0;
    document.getElementById("stat-admin-active").innerText = data.activeAccounts ?? 0;
    document.getElementById("stat-admin-inactive").innerText = data.inactiveAccounts ?? 0;
    document.getElementById("stat-admin-pending-teachers").innerText = data.pendingTeachers ?? 0;
    document.getElementById("stat-admin-pending-students").innerText = data.pendingStudents ?? 0;
    document.getElementById("stat-admin-courses").innerText = data.totalCourses ?? 0;
    document.getElementById("stat-admin-enrollments").innerText = data.totalEnrollments ?? 0;
    document.getElementById("stat-admin-recoveries").innerText = data.pendingPasswordRecoveries ?? 0;
    document.getElementById("stat-admin-alerts").innerText = data.securityAlertsCount ?? 0;
    document.getElementById("stat-admin-rejected").innerText = data.rejectedRegistrations ?? 0;
    document.getElementById("stat-admin-materials").innerText = data.totalMaterials ?? 0;
    document.getElementById("stat-admin-quizzes").innerText = data.totalQuizzes ?? 0;
    document.getElementById("stat-admin-assignments").innerText = data.totalAssignments ?? 0;
  } catch (error) {
    errorArea.innerText = error.message;
    errorArea.classList.remove("hidden");
  }
}

async function loadApprovalsCenter() {
  const studentsContainer = document.getElementById("pending-students-table-container");
  const teachersContainer = document.getElementById("pending-teachers-table-container");
  const rejectedContainer = document.getElementById("rejected-registrations-container");
  const pendingStudentBadge = document.getElementById("pending-students-count-badge");
  const pendingTeacherBadge = document.getElementById("pending-teachers-count-badge");
  const rejectedBadge = document.getElementById("rejected-count-badge");

  try {
    const reg = await window.api.get("/api/admin/registrations");
    const pendingStudents = reg.pendingStudents || [];
    const pendingTeachers = reg.pendingTeachers || [];
    const rejectedList = reg.rejectedRegistrations || [];

    pendingStudentBadge.innerText = `${pendingStudents.length} Pending`;
    pendingTeacherBadge.innerText = `${pendingTeachers.length} Pending`;
    rejectedBadge.innerText = `${rejectedList.length} Rejected`;

    renderPendingStudentsTable(studentsContainer, pendingStudents);
    renderPendingTeachersTable(teachersContainer, pendingTeachers);
    renderRejectedRegistrationsTable(rejectedContainer, rejectedList);
  } catch (err) {
    // Fallback if non-SUPER_ADMIN limited role hits only pending lists
    try {
      const [students, teachers] = await Promise.all([
        window.api.get("/api/admin/students/pending"),
        window.api.get("/api/admin/teachers/pending")
      ]);
      pendingStudentBadge.innerText = `${(students || []).length} Pending`;
      pendingTeacherBadge.innerText = `${(teachers || []).length} Pending`;
      renderPendingStudentsTable(studentsContainer, students || []);
      renderPendingTeachersTable(teachersContainer, teachers || []);
      window.common.renderEmptyState(rejectedContainer, "Super Admin Only", "Rejected registration history requires SUPER_ADMIN clearance.");
    } catch (innerErr) {
      window.common.renderErrorState(studentsContainer, innerErr.message, () => loadApprovalsCenter());
      window.common.renderErrorState(teachersContainer, innerErr.message, () => loadApprovalsCenter());
    }
  }
}

function renderPendingStudentsTable(container, list) {
  if (!list || list.length === 0) {
    window.common.renderEmptyState(container, "No Pending Students", "All student registrations have been reviewed.");
    return;
  }
  container.innerHTML = `
    <div class="table-responsive">
      <table class="table">
        <thead>
          <tr>
            <th>Student Name</th>
            <th>Mobile / Student ID</th>
            <th>Enrollment &amp; Course</th>
            <th>Registered On</th>
            <th style="text-align: right;">Decision</th>
          </tr>
        </thead>
        <tbody>
          ${list.map(s => {
            const name = s.name || "Student";
            const mobile = s.mobileNumber || "-";
            const academic = [s.department, s.courseName, s.branch, s.semester ? `Sem ${s.semester}` : null].filter(Boolean).join(" · ") || "General";
            return `
              <tr>
                <td>
                  <strong>${window.common.escapeHTML(name)}</strong>
                  ${s.email ? `<div class="text-muted" style="font-size: 0.75rem;">${window.common.escapeHTML(s.email)}</div>` : ""}
                </td>
                <td><code class="tabular-nums" style="font-weight: 700;">${window.common.escapeHTML(mobile)}</code></td>
                <td>
                  <div>${window.common.escapeHTML(s.enrollmentNumber || "No Enroll Code")}</div>
                  <div class="text-muted" style="font-size: 0.75rem;">${window.common.escapeHTML(academic)}</div>
                </td>
                <td class="text-muted tabular-nums">${window.common.formatDate(s.createdAt)}</td>
                <td style="text-align: right; white-space: nowrap;">
                  <button type="button" class="btn btn-primary btn-sm" style="background: #16a34a; border-color: #15803d;" onclick="approveStudentAction('${s.id}', '${window.common.escapeHTML(name)}')">Approve</button>
                  <button type="button" class="btn btn-danger-outline btn-sm" onclick="rejectStudentAction('${s.id}', '${window.common.escapeHTML(name)}')">Reject</button>
                </td>
              </tr>
            `;
          }).join("")}
        </tbody>
      </table>
    </div>
  `;
}

function renderPendingTeachersTable(container, list) {
  if (!list || list.length === 0) {
    window.common.renderEmptyState(container, "No Pending Teachers", "All faculty applications have been reviewed.");
    return;
  }
  container.innerHTML = `
    <div class="table-responsive">
      <table class="table">
        <thead>
          <tr>
            <th>Faculty Name</th>
            <th>Mobile / Teacher ID</th>
            <th>Department &amp; Designation</th>
            <th>Applied On</th>
            <th style="text-align: right;">Decision</th>
          </tr>
        </thead>
        <tbody>
          ${list.map(t => {
            const name = t.name || "Faculty";
            const mobile = t.mobileNumber || "-";
            return `
              <tr>
                <td>
                  <strong>${window.common.escapeHTML(name)}</strong>
                  ${t.email ? `<div class="text-muted" style="font-size: 0.75rem;">${window.common.escapeHTML(t.email)}</div>` : ""}
                </td>
                <td>
                  <code class="tabular-nums" style="font-weight: 700;">${window.common.escapeHTML(mobile)}</code>
                  ${t.employeeId ? `<div class="text-muted" style="font-size: 0.75rem;">Emp: ${window.common.escapeHTML(t.employeeId)}</div>` : ""}
                </td>
                <td>
                  <div>${window.common.escapeHTML(t.department || "-")}</div>
                  <div class="text-muted" style="font-size: 0.75rem;">${window.common.escapeHTML(t.designation || "Faculty")}</div>
                </td>
                <td class="text-muted tabular-nums">${window.common.formatDate(t.createdAt)}</td>
                <td style="text-align: right; white-space: nowrap;">
                  <button type="button" class="btn btn-primary btn-sm" style="background: #16a34a; border-color: #15803d;" onclick="approveTeacherAction('${t.id}', '${window.common.escapeHTML(name)}')">Approve</button>
                  <button type="button" class="btn btn-danger-outline btn-sm" onclick="rejectTeacherAction('${t.id}', '${window.common.escapeHTML(name)}')">Reject</button>
                </td>
              </tr>
            `;
          }).join("")}
        </tbody>
      </table>
    </div>
  `;
}

function renderRejectedRegistrationsTable(container, list) {
  if (!list || list.length === 0) {
    window.common.renderEmptyState(container, "No Rejected Registrations", "No student or teacher registrations have been rejected.");
    return;
  }
  container.innerHTML = `
    <div class="table-responsive">
      <table class="table">
        <thead>
          <tr>
            <th>Name</th>
            <th>Mobile Number</th>
            <th>Role</th>
            <th>Rejection Reason</th>
            <th>Created</th>
          </tr>
        </thead>
        <tbody>
          ${list.map(u => `
            <tr>
              <td><strong>${window.common.escapeHTML(u.name || "-")}</strong></td>
              <td><code class="tabular-nums">${window.common.escapeHTML(u.mobileNumber || "-")}</code></td>
              <td><span class="badge badge-neutral">${window.common.escapeHTML(u.role || "-")}</span></td>
              <td class="text-danger" style="font-size: 0.84rem;">${window.common.escapeHTML(u.rejectionReason || "No reason specified")}</td>
              <td class="text-muted tabular-nums">${window.common.formatDate(u.createdAt)}</td>
            </tr>
          `).join("")}
        </tbody>
      </table>
    </div>
  `;
}

window.approveStudentAction = async function(id, name) {
  try {
    await window.api.put(`/api/admin/students/${id}/approve`, {});
    window.common.showToast(`Approved student "${name}"!`, "success");
    await refreshAllControlCenter();
  } catch (err) {
    window.common.showToast(err.message || "Failed to approve student", "error");
  }
};

window.rejectStudentAction = function(id, name) {
  openRejectionDialog(
    "Reject Student Registration",
    `Enter an optional rejection reason for student "${name}".`,
    async (reason) => {
      await window.api.put(`/api/admin/students/${id}/reject`, reason ? { reason } : {});
      window.common.showToast(`Rejected student "${name}".`, "info");
      await refreshAllControlCenter();
    }
  );
};

window.approveTeacherAction = async function(id, name) {
  try {
    await window.api.put(`/api/admin/teachers/${id}/approve`, {});
    window.common.showToast(`Approved faculty "${name}"!`, "success");
    await refreshAllControlCenter();
  } catch (err) {
    window.common.showToast(err.message || "Failed to approve teacher", "error");
  }
};

window.rejectTeacherAction = function(id, name) {
  openRejectionDialog(
    "Reject Teacher Application",
    `Enter an optional rejection reason for faculty "${name}".`,
    async (reason) => {
      await window.api.put(`/api/admin/teachers/${id}/reject`, reason ? { reason } : {});
      window.common.showToast(`Rejected faculty "${name}".`, "info");
      await refreshAllControlCenter();
    }
  );
};

window.loadPasswordRecoveryQueue = async function() {
  const container = document.getElementById("password-recovery-container");
  try {
    const requests = await window.api.get("/api/admin/password-recovery");
    if (!requests || requests.length === 0) {
      window.common.renderEmptyState(container, "No Password Recovery Requests", "No password reset requests have been submitted.");
      return;
    }

    container.innerHTML = `
      <div class="table-responsive">
        <table class="table">
          <thead>
            <tr>
              <th>User &amp; Role</th>
              <th>Mobile Number</th>
              <th>Status</th>
              <th>Requested / Expiry</th>
              <th>IP / Notes</th>
              <th style="text-align: right;">Actions</th>
            </tr>
          </thead>
          <tbody>
            ${requests.map(r => {
              const status = (r.status || "").toUpperCase();
              const isPending = status === "PENDING_VERIFICATION" || status === "PENDING";
              const badgeCls =
                status === "PENDING_VERIFICATION" ? "badge-warning"
                : status === "APPROVED" ? "badge-info"
                : status === "USED" ? "badge-success"
                : "badge-danger";

              return `
                <tr>
                  <td>
                    <strong>${window.common.escapeHTML(r.userName || "-")}</strong>
                    <div class="text-muted" style="font-size: 0.75rem;">${window.common.escapeHTML(r.userRole || "-")}</div>
                  </td>
                  <td><code class="tabular-nums">${window.common.escapeHTML(r.mobileNumber || "-")}</code></td>
                  <td><span class="badge ${badgeCls}">${window.common.escapeHTML(status)}</span></td>
                  <td class="text-muted tabular-nums" style="font-size: 0.8rem;">
                    <div>Req: ${window.common.formatDate(r.createdAt)}</div>
                    ${r.expiryDate ? `<div>Exp: ${window.common.formatDate(r.expiryDate)}</div>` : ""}
                  </td>
                  <td style="font-size: 0.8rem;">
                    <div>IP: <code>${window.common.escapeHTML(r.requestedIp || "-")}</code></div>
                    ${r.rejectionReason ? `<div class="text-danger">${window.common.escapeHTML(r.rejectionReason)}</div>` : ""}
                  </td>
                  <td style="text-align: right; white-space: nowrap;">
                    ${isPending ? `
                      <button type="button" class="btn btn-primary btn-sm" style="background: #16a34a; border-color: #15803d;" onclick="approveRecoveryRequest(${r.id})">Approve &amp; Issue Code</button>
                      <button type="button" class="btn btn-danger-outline btn-sm" onclick="rejectRecoveryRequest(${r.id}, '${window.common.escapeHTML(r.mobileNumber || "")}')">Reject</button>
                    ` : `<span class="text-muted" style="font-size: 0.8rem;">Processed</span>`}
                  </td>
                </tr>
              `;
            }).join("")}
          </tbody>
        </table>
      </div>
    `;
  } catch (err) {
    window.common.renderErrorState(container, err.message, () => loadPasswordRecoveryQueue());
  }
};

window.approveRecoveryRequest = async function(id) {
  try {
    const res = await window.api.post(`/api/admin/password-recovery/${id}/approve`, {});
    const code = res.oneTimeResetCode;
    document.getElementById("rec-modal-account").innerText = `${res.userName || "User"} (${res.mobileNumber || "-"})`;
    document.getElementById("rec-modal-code").innerText = code || "(Generated)";
    document.getElementById("rec-modal-expiry").innerText = res.expiryDate
      ? `Expires at: ${window.common.formatDate(res.expiryDate)}`
      : "";

    const copyBtn = document.getElementById("rec-modal-copy-btn");
    copyBtn.onclick = async () => {
      if (code && navigator.clipboard) {
        await navigator.clipboard.writeText(code).catch(() => {});
        window.common.showToast("Recovery code copied to clipboard!", "success");
      }
    };

    const dialog = document.getElementById("recovery-code-dialog");
    if (typeof dialog.showModal === "function") dialog.showModal();
    else dialog.setAttribute("open", "true");

    window.common.showToast("Password recovery request approved!", "success");
    await Promise.all([loadPasswordRecoveryQueue(), loadAdminDashboardStats()]);
  } catch (err) {
    window.common.showToast(err.message || "Failed to approve recovery request", "error");
  }
};

window.rejectRecoveryRequest = function(id, mobile) {
  openRejectionDialog(
    "Reject Password Recovery",
    `Provide a reason for rejecting password recovery for mobile ${mobile}.`,
    async (reason) => {
      await window.api.post(`/api/admin/password-recovery/${id}/reject`, reason ? { reason } : {});
      window.common.showToast("Password recovery request rejected.", "info");
      await Promise.all([loadPasswordRecoveryQueue(), loadAdminDashboardStats()]);
    }
  );
};

async function loadAcademicOverview() {
  const grid = document.getElementById("academic-modules-kpi-grid");
  const matsEl = document.getElementById("cc-materials-container");
  const quizzesEl = document.getElementById("cc-quizzes-container");
  const assignEl = document.getElementById("cc-assignments-container");
  const attEl = document.getElementById("cc-attendance-container");
  const gradesEl = document.getElementById("cc-grades-container");
  const discEl = document.getElementById("cc-discussions-container");

  try {
    const ov = await window.api.get("/api/admin/overview/academics");
    const metrics = [
      ["Courses", ov.totalCourses],
      ["Study Materials", ov.totalMaterials],
      ["Quizzes", ov.totalQuizzes],
      ["Quiz Attempts", ov.totalQuizAttempts],
      ["Assignments", ov.totalAssignments],
      ["Submissions", ov.totalSubmissions],
      ["Attendance Sessions", ov.totalAttendanceSessions],
      ["Attendance Marks", ov.totalAttendanceRecords],
      ["Grades Recorded", ov.totalGrades],
      ["Faculty Documents", ov.totalFacultyDocuments],
      ["Discussions", ov.totalDiscussions],
      ["Calendar Events", ov.totalCalendarEvents],
      ["Announcements", ov.totalAnnouncements]
    ];
    grid.innerHTML = metrics.map(([label, val]) => `
      <div class="cc-mini-stat">
        <div class="cc-mini-label">${window.common.escapeHTML(label)}</div>
        <div class="cc-mini-value">${val ?? 0}</div>
      </div>
    `).join("");

    renderMiniTable(matsEl, ov.recentMaterials, ["Title", "Course", "Type"], m => [
      m.title, m.courseTitle, m.fileType
    ], "No study materials uploaded yet.");

    renderMiniTable(quizzesEl, ov.recentQuizzes, ["Quiz", "Course", "Marks"], q => [
      q.title, q.courseTitle, String(q.totalMarks ?? "-")
    ], "No quizzes created yet.");

    renderMiniTable(assignEl, ov.recentAssignments, ["Assignment", "Course", "Max"], a => [
      a.title, a.courseTitle, String(a.maxMarks ?? "-")
    ], "No assignments created yet.");

    renderMiniTable(attEl, ov.recentAttendanceSessions, ["Course", "Topic", "Faculty"], s => [
      s.courseTitle, s.topic || "-", s.teacherName
    ], "No attendance sessions recorded yet.");

    renderMiniTable(gradesEl, ov.recentGrades, ["Student", "Course", "Score"], g => [
      `${g.studentName} (${g.studentMobile || "-"})`, g.courseTitle, `${g.marks}/${g.totalMarks}`
    ], "No grades awarded yet.");

    renderMiniTable(discEl, ov.recentDiscussions, ["Thread", "Course", "Author"], t => [
      t.title, t.courseTitle, t.authorName
    ], "No discussion threads started yet.");
  } catch (err) {
    grid.innerHTML = `<div class="alert alert-danger">${window.common.escapeHTML(err.message)}</div>`;
  }
}

function renderMiniTable(container, rows, headers, rowMapper, emptyText) {
  if (!container) return;
  if (!rows || rows.length === 0) {
    container.innerHTML = `<p class="text-muted" style="padding: 1rem; font-size: 0.84rem;">${window.common.escapeHTML(emptyText)}</p>`;
    return;
  }
  container.innerHTML = `
    <div class="table-responsive">
      <table class="table">
        <thead>
          <tr>${headers.map(h => `<th>${window.common.escapeHTML(h)}</th>`).join("")}</tr>
        </thead>
        <tbody>
          ${rows.map(r => {
            const cells = rowMapper(r);
            return `<tr>${cells.map(c => `<td>${window.common.escapeHTML(String(c ?? "-"))}</td>`).join("")}</tr>`;
          }).join("")}
        </tbody>
      </table>
    </div>
  `;
}

async function loadAcademicCalendarEvents() {
  const container = document.getElementById("cc-calendar-container");
  try {
    const events = await window.api.get("/api/calendar/events");
    renderMiniTable(container, Array.isArray(events) ? events : [], ["Event", "Type", "Date"], ev => [
      ev.title || ev.eventTitle, ev.eventType || ev.category || "-", window.common.formatDate(ev.eventDate || ev.startDate)
    ], "No academic calendar events scheduled.");
  } catch (e) {
    container.innerHTML = `<p class="text-danger" style="padding: 1rem;">Unable to load academic calendar events (${window.common.escapeHTML(e.message || "Error")}).</p>`;
  }
}

async function loadSystemHealthAndBackup() {
  const healthEl = document.getElementById("system-health-container");
  const healthBadge = document.getElementById("cc-health-badge");
  const backupEl = document.getElementById("system-backup-container");
  const backupBadge = document.getElementById("cc-backup-badge");

  try {
    const h = await window.api.get("/api/admin/system/health");
    const isUp = h.status === "UP" && h.databaseConnected;
    healthBadge.className = isUp ? "badge badge-success" : "badge badge-warning";
    healthBadge.innerText = h.status || "UNKNOWN";
    healthEl.innerHTML = `
      <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 0.75rem; font-size: 0.875rem;">
        <div><strong>Application:</strong> ${window.common.escapeHTML(h.application || "Galgotias LMS 3.0")}</div>
        <div><strong>Database Engine:</strong> ${window.common.escapeHTML(h.databaseEngine || "-")}</div>
        <div><strong>DB Connected:</strong> ${h.databaseConnected ? "✅ Connected" : "❌ Down"}</div>
        <div><strong>Java Runtime:</strong> <code>${window.common.escapeHTML(h.javaVersion || "-")}</code></div>
        <div><strong>Super Admins:</strong> <strong class="tabular-nums">${h.superAdminCount ?? 0}</strong></div>
        <div><strong>Pending Approvals:</strong> <strong class="tabular-nums">${h.pendingApprovals ?? 0}</strong></div>
      </div>
    `;
  } catch (err) {
    healthBadge.className = "badge badge-danger";
    healthBadge.innerText = "Error";
    healthEl.innerHTML = `<p class="text-danger">${window.common.escapeHTML(err.message)}</p>`;
  }

  try {
    const b = await window.api.get("/api/admin/system/backup-status");
    const verified = b.status === "VERIFIED";
    backupBadge.className = verified ? "badge badge-success" : "badge badge-warning";
    backupBadge.innerText = `${b.status} (${b.backupCount ?? 0})`;
    const files = b.backups || [];
    backupEl.innerHTML = files.length === 0
      ? `<p class="text-muted">No SQL backup archives found in backup paths.</p>`
      : `<ul style="padding-left: 1.1rem; font-size: 0.84rem; margin: 0;">
          ${files.slice(0, 6).map(f => `
            <li style="margin-bottom: 0.35rem;">
              <code>${window.common.escapeHTML(f.name)}</code> (${Math.round((f.sizeBytes || 0) / 1024)} KB)
            </li>
          `).join("")}
        </ul>`;
  } catch (err) {
    backupBadge.className = "badge badge-danger";
    backupBadge.innerText = "Unavailable";
    backupEl.innerHTML = `<p class="text-danger">${window.common.escapeHTML(err.message)}</p>`;
  }
}

async function loadSecurityAlerts() {
  const container = document.getElementById("security-alerts-container");
  try {
    const alerts = await window.api.get("/api/admin/security-alerts");
    if (!alerts || alerts.length === 0) {
      window.common.renderEmptyState(container, "No Security Alerts", "No suspicious login attempts or access violations recorded.");
      return;
    }
    container.innerHTML = `
      <div class="table-responsive">
        <table class="table">
          <thead>
            <tr>
              <th>Alert</th>
              <th>Details</th>
              <th>Category</th>
              <th>Time</th>
            </tr>
          </thead>
          <tbody>
            ${alerts.slice(0, 20).map(a => `
              <tr>
                <td><strong class="text-danger">${window.common.escapeHTML(a.title || "Security Alert")}</strong></td>
                <td style="font-size: 0.84rem;">${window.common.escapeHTML(a.message || "-")}</td>
                <td><span class="badge badge-danger">${window.common.escapeHTML(a.category || "SECURITY")}</span></td>
                <td class="text-muted tabular-nums">${window.common.formatDate(a.createdAt)}</td>
              </tr>
            `).join("")}
          </tbody>
        </table>
      </div>
    `;
  } catch (err) {
    window.common.renderErrorState(container, err.message, () => loadSecurityAlerts());
  }
}

async function loadSuperAdminNotifications() {
  const container = document.getElementById("super-admin-notifications-container");
  try {
    const notes = await window.api.get("/api/notifications");
    if (!notes || notes.length === 0) {
      window.common.renderEmptyState(container, "No System Notifications", "Centralized notifications appear here as events occur.");
      return;
    }
    container.innerHTML = `
      <div class="table-responsive">
        <table class="table">
          <thead>
            <tr>
              <th>Title</th>
              <th>Message</th>
              <th>Category</th>
              <th>Status</th>
              <th>Created</th>
            </tr>
          </thead>
          <tbody>
            ${notes.slice(0, 20).map(n => `
              <tr>
                <td><strong>${window.common.escapeHTML(n.title)}</strong></td>
                <td style="font-size: 0.84rem;">${window.common.escapeHTML(n.message)}</td>
                <td><span class="badge badge-info">${window.common.escapeHTML(n.category || "SYSTEM")}</span></td>
                <td><span class="badge ${n.readStatus ? "badge-neutral" : "badge-warning"}">${n.readStatus ? "Read" : "Unread"}</span></td>
                <td class="text-muted tabular-nums">${window.common.formatDate(n.createdAt)}</td>
              </tr>
            `).join("")}
          </tbody>
        </table>
      </div>
    `;
  } catch (err) {
    window.common.renderErrorState(container, err.message, () => loadSuperAdminNotifications());
  }
}

async function loadAdminAnnouncements() {
  const container = document.getElementById("admin-announcements-container");
  if (!container) return;

  try {
    const notices = await window.api.get("/api/announcements").catch(() => []);
    if (!notices || notices.length === 0) {
      container.innerHTML = `<p class="text-muted" style="font-size: 0.85rem;">No university announcements published yet.</p>`;
      return;
    }

    container.innerHTML = notices.slice(0, 8).map(n => {
      const badgeColor = n.priority === "URGENT" ? "badge-danger" : (n.priority === "HIGH" ? "badge-warning" : "badge-info");
      return `
        <div style="padding: 0.85rem 1rem; border: 1px solid var(--border-color); border-radius: var(--radius-sm); margin-bottom: 0.75rem; display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem;">
          <div>
            <div style="display: flex; align-items: center; gap: 0.5rem; margin-bottom: 0.25rem; flex-wrap: wrap;">
              <strong style="color: var(--dark); font-size: 0.92rem;">${window.common.escapeHTML(n.title)}</strong>
              <span class="badge ${badgeColor}">${window.common.escapeHTML(n.priority || "NORMAL")}</span>
              <span class="badge badge-neutral">Audience: ${window.common.escapeHTML(n.targetRole || "ALL")}</span>
            </div>
            <p style="font-size: 0.84rem; color: var(--text-secondary); margin: 0;">${window.common.escapeHTML(n.content)}</p>
          </div>
          <button type="button" class="btn btn-danger-outline btn-sm" onclick="handleDeleteAnnouncement(${n.id})" title="Delete notice">&times;</button>
        </div>
      `;
    }).join("");
  } catch (e) {
    container.innerHTML = `<p class="text-danger">Unable to load notices.</p>`;
  }
}

window.handleDeleteAnnouncement = async function(id) {
  try {
    await window.api.delete(`/api/announcements/${id}`);
    window.common.showToast("Announcement deleted.", "info");
    await loadAdminAnnouncements();
  } catch (err) {
    window.common.showToast(err.message || "Failed to delete notice", "error");
  }
};

function setupAnnouncementForm() {
  const form = document.getElementById("admin-announcement-form");
  if (!form) return;
  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    const btn = document.getElementById("adm-ann-submit-btn");
    btn.disabled = true;
    try {
      await window.api.post("/api/announcements", {
        title: document.getElementById("adm-ann-title").value.trim(),
        priority: document.getElementById("adm-ann-priority").value,
        targetRole: document.getElementById("adm-ann-target").value,
        content: document.getElementById("adm-ann-content").value.trim()
      });
      window.common.showToast("University announcement published!", "success");
      window.common.closeModal("admin-announcement-modal");
      form.reset();
      await loadAdminAnnouncements();
    } catch (err) {
      window.common.showToast(err.message || "Failed to publish notice", "error");
    } finally {
      btn.disabled = false;
    }
  });
}

async function loadAdminAuditLogs() {
  const container = document.getElementById("admin-audit-logs-container");
  if (!container) return;

  try {
    const logs = await window.api.get("/api/admin/audit-logs");
    if (!logs || logs.length === 0) {
      window.common.renderEmptyState(container, "No Audit Trail Records", "System actions and security events will log automatically.");
      return;
    }

    container.innerHTML = `
      <div class="table-responsive">
        <table class="table">
          <thead>
            <tr>
              <th>Actor Mobile / Identifier</th>
              <th>Action</th>
              <th>Entity</th>
              <th>Details</th>
              <th>Timestamp</th>
            </tr>
          </thead>
          <tbody>
            ${logs.slice(0, 30).map(log => {
              const actor = log.actorMobile || log.userEmail || "SYSTEM";
              const isDanger = log.action && (log.action.includes("REJECT") || log.action.includes("DEACTIVATE") || log.action.includes("FAIL") || log.action.includes("DENIED"));
              const isSuccess = log.action && (log.action.includes("APPROVE") || log.action.includes("CREATE") || log.action.includes("SETUP"));
              const badgeCls = isDanger ? "badge-danger" : (isSuccess ? "badge-success" : "badge-neutral");

              return `
                <tr>
                  <td><code class="tabular-nums">${window.common.escapeHTML(actor)}</code></td>
                  <td><span class="badge ${badgeCls}">${window.common.escapeHTML(log.action || "EVENT")}</span></td>
                  <td style="font-size: 0.82rem;">${window.common.escapeHTML(log.entityType || "-")} ${log.entityId ? `#${window.common.escapeHTML(log.entityId)}` : ""}</td>
                  <td style="font-size: 0.82rem; max-width: 320px;">${window.common.escapeHTML(log.details || "-")}</td>
                  <td class="text-muted tabular-nums" style="font-size: 0.8rem;">${window.common.formatDate(log.createdAt)}</td>
                </tr>
              `;
            }).join("")}
          </tbody>
        </table>
      </div>
    `;
  } catch (err) {
    window.common.renderErrorState(container, err.message, () => loadAdminAuditLogs());
  }
}
