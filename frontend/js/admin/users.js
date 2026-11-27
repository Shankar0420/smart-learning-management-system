/**
 * Galgotias LMS 3.0
 * Super Administrator Approvals & User Directory Controller
 */

let allUsers = [];
let roleFilter = "ALL";
let searchQuery = "";
let rejectAction = null;
let mobileUpdateAction = null;

document.addEventListener("DOMContentLoaded", async () => {
  if (!window.auth.requireRole(["SUPER_ADMIN", "ADMIN"])) return;
  const current = window.auth.getCurrentUser();
  window.common.initDashboardLayout((current && current.role) || "SUPER_ADMIN", "users");

  const params = new URLSearchParams(window.location.search);
  const initialFilter = (params.get("filter") || "").toUpperCase();
  if (initialFilter) roleFilter = initialFilter;

  setupFilters();
  setupSearch();
  setupDialogs();
  await loadUsers();
});

function setupFilters() {
  const buttons = [
    ["filter-all", "ALL"],
    ["filter-super-admins", "SUPER_ADMIN"],
    ["filter-pending-students", "PENDING_STUDENTS"],
    ["filter-pending-teachers", "PENDING_TEACHERS"],
    ["filter-students", "STUDENT"],
    ["filter-teachers", "TEACHER"],
    ["filter-rejected", "REJECTED"],
    ["filter-active", "ACTIVE"],
    ["filter-inactive", "INACTIVE"]
  ];

  const syncActiveBtn = () => {
    buttons.forEach(([id, filter]) => {
      const btn = document.getElementById(id);
      if (btn) {
        btn.className = filter === roleFilter ? "btn btn-sm btn-primary" : "btn btn-sm btn-secondary";
      }
    });
  };
  syncActiveBtn();

  buttons.forEach(([id, filter]) => {
    document.getElementById(id)?.addEventListener("click", () => {
      roleFilter = filter;
      syncActiveBtn();
      renderUsersTable();
    });
  });
}

function setupSearch() {
  const input = document.getElementById("user-search-input");
  input?.addEventListener("input", () => {
    searchQuery = input.value.trim().toLowerCase();
    renderUsersTable();
  });
}

function setupDialogs() {
  const rejectForm = document.getElementById("dir-reject-form");
  rejectForm?.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!rejectAction) return;
    const reason = document.getElementById("dir-reject-reason").value.trim();
    const btn = document.getElementById("dir-reject-confirm");
    btn.disabled = true;
    try {
      await rejectAction(reason);
      document.getElementById("dir-reject-dialog").close();
    } finally {
      btn.disabled = false;
      rejectAction = null;
    }
  });

  const mobileInput = document.getElementById("dir-mobile-input");
  mobileInput?.addEventListener("input", () => {
    mobileInput.value = mobileInput.value.replace(/\D/g, "").slice(0, 10);
  });

  const mobileForm = document.getElementById("dir-mobile-form");
  mobileForm?.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!mobileUpdateAction) return;
    const val = mobileInput.value.trim();
    if (!/^\d{10}$/.test(val)) {
      window.common.showToast("Please enter a valid 10-digit mobile number.", "error");
      return;
    }
    const btn = document.getElementById("dir-mobile-confirm");
    btn.disabled = true;
    try {
      await mobileUpdateAction(val);
      document.getElementById("dir-mobile-dialog").close();
    } finally {
      btn.disabled = false;
      mobileUpdateAction = null;
    }
  });
}

async function loadUsers() {
  const container = document.getElementById("users-table-container");
  const errorArea = document.getElementById("users-error-area");
  errorArea.classList.add("hidden");

  try {
    const res = await window.api.get("/api/admin/users");
    allUsers = Array.isArray(res) ? res : [];
    renderUsersTable();
  } catch (error) {
    errorArea.innerText = error.message;
    errorArea.classList.remove("hidden");
    window.common.renderErrorState(container, error.message, () => loadUsers());
  }
}

function renderUsersTable() {
  const container = document.getElementById("users-table-container");
  const countBadge = document.getElementById("users-count-badge");

  const filtered = allUsers.filter(u => {
    const role = (u.role || "").toUpperCase();
    const approval = (u.approvalStatus || "APPROVED").toUpperCase();
    const isActive = u.active !== false;

    if (roleFilter === "PENDING_TEACHERS" && !(role === "TEACHER" && approval === "PENDING")) return false;
    if (roleFilter === "PENDING_STUDENTS" && !(role === "STUDENT" && approval === "PENDING")) return false;
    if (roleFilter === "REJECTED" && approval !== "REJECTED") return false;
    if (roleFilter === "ACTIVE" && !isActive) return false;
    if (roleFilter === "INACTIVE" && isActive) return false;
    if (roleFilter === "SUPER_ADMIN" && role !== "SUPER_ADMIN" && role !== "ADMIN") return false;
    if (["STUDENT", "TEACHER"].includes(roleFilter) && role !== roleFilter) return false;

    if (searchQuery) {
      const haystack = [
        u.name, u.mobileNumber, u.email, u.studentId, u.teacherId,
        u.professionalId, u.enrollmentNumber, u.employeeId, u.department, u.courseName, u.branch
      ].filter(Boolean).join(" ").toLowerCase();
      if (!haystack.includes(searchQuery)) return false;
    }
    return true;
  });

  countBadge.innerText = `${filtered.length} User${filtered.length === 1 ? "" : "s"}`;

  if (filtered.length === 0) {
    window.common.renderEmptyState(container, "No Matching Users", "Try clearing your search or switching directory filters.");
    return;
  }

  container.innerHTML = `
    <div class="table-responsive">
      <table class="table">
        <thead>
          <tr>
            <th>User &amp; Academic Details</th>
            <th>Mobile / Login ID</th>
            <th>Role &amp; Dept</th>
            <th>Approval &amp; Status</th>
            <th style="text-align: right;">Actions</th>
          </tr>
        </thead>
        <tbody>
          ${filtered.map(u => {
            const role = (u.role || "STUDENT").toUpperCase();
            const isProtected = role === "SUPER_ADMIN";
            const approval = (u.approvalStatus || "APPROVED").toUpperCase();
            const isActive = u.active !== false;
            const name = u.name || u.mobileNumber || "User";
            const mobile = u.mobileNumber || "-";
            const displayId = u.studentId || u.teacherId || u.professionalId || mobile;
            const roleBadgeCls = isProtected ? "badge-danger" : role === "ADMIN" ? "badge-danger" : role === "TEACHER" ? "badge-primary" : "badge-info";
            const appBadgeCls = approval === "APPROVED" ? "badge-success" : approval === "REJECTED" ? "badge-danger" : "badge-warning";

            return `
              <tr>
                <td>
                  <strong>${window.common.escapeHTML(name)}</strong>
                  ${u.enrollmentNumber ? `<div class="text-muted" style="font-size: 0.75rem;">Enroll: ${window.common.escapeHTML(u.enrollmentNumber)}</div>` : ""}
                  ${u.employeeId ? `<div class="text-muted" style="font-size: 0.75rem;">Emp: ${window.common.escapeHTML(u.employeeId)}</div>` : ""}
                  ${u.email ? `<div class="text-muted" style="font-size: 0.75rem;">${window.common.escapeHTML(u.email)}</div>` : ""}
                </td>
                <td>
                  <code class="tabular-nums" style="font-weight: 700;">${window.common.escapeHTML(mobile)}</code>
                  <div class="text-muted tabular-nums" style="font-size: 0.75rem;">ID: ${window.common.escapeHTML(displayId)}</div>
                </td>
                <td>
                  <span class="badge ${roleBadgeCls}">${window.common.escapeHTML(role)}</span>
                  <div class="text-muted" style="font-size: 0.75rem; margin-top: 0.25rem;">${window.common.escapeHTML(u.department || "-")}</div>
                </td>
                <td>
                  <span class="badge ${appBadgeCls}">${window.common.escapeHTML(approval)}</span>
                  <span class="badge ${isActive ? "badge-success" : "badge-neutral"}">${isActive ? "Active" : "Inactive"}</span>
                  ${u.rejectionReason ? `<div class="text-danger" style="font-size: 0.75rem; margin-top: 0.2rem;">${window.common.escapeHTML(u.rejectionReason)}</div>` : ""}
                </td>
                <td style="text-align: right; white-space: nowrap;">
                  <button type="button" class="btn btn-secondary btn-sm" onclick="inspectUserDossier(${u.id})">View</button>
                  ${isProtected ? `
                    <span class="badge" style="background: #f3e8ff; color: #6b21a8; border: 1px solid #d8b4fe;">🔒 Protected</span>
                  ` : `
                    ${approval === "PENDING" ? `
                      <button type="button" class="btn btn-primary btn-sm" style="background: #16a34a; border-color: #15803d;" onclick="dirApprove(${u.id}, '${role}', '${window.common.escapeHTML(name)}')">Approve</button>
                      <button type="button" class="btn btn-danger-outline btn-sm" onclick="dirReject(${u.id}, '${role}', '${window.common.escapeHTML(name)}')">Reject</button>
                    ` : `
                      <button type="button" class="btn ${isActive ? "btn-danger-outline" : "btn-outline"} btn-sm" onclick="dirToggleActive(${u.id}, ${!isActive}, '${window.common.escapeHTML(name)}')">
                        ${isActive ? "Deactivate" : "Activate"}
                      </button>
                    `}
                    <button type="button" class="btn btn-secondary btn-sm" onclick="openMobileUpdateDialog(${u.id}, '${window.common.escapeHTML(name)}', '${window.common.escapeHTML(mobile)}')">Edit Mobile</button>
                  `}
                </td>
              </tr>
            `;
          }).join("")}
        </tbody>
      </table>
    </div>
  `;
}

window.dirApprove = async function(id, role, name) {
  try {
    const seg = role === "TEACHER" ? "teachers" : "students";
    await window.api.put(`/api/admin/${seg}/${id}/approve`, {});
    window.common.showToast(`Approved ${role.toLowerCase()} "${name}"!`, "success");
    await loadUsers();
  } catch (err) {
    window.common.showToast(err.message || "Failed to approve user", "error");
  }
};

window.dirReject = function(id, role, name) {
  rejectAction = async (reason) => {
    const seg = role === "TEACHER" ? "teachers" : "students";
    await window.api.put(`/api/admin/${seg}/${id}/reject`, reason ? { reason } : {});
    window.common.showToast(`Rejected "${name}".`, "info");
    await loadUsers();
  };
  document.getElementById("dir-reject-subtitle").innerText = `Optionally specify why "${name}" is being rejected.`;
  document.getElementById("dir-reject-reason").value = "";
  const dialog = document.getElementById("dir-reject-dialog");
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "true");
};

window.dirToggleActive = async function(id, activate, name) {
  try {
    await window.api.put(`/api/admin/users/${id}/${activate ? "activate" : "deactivate"}`, {});
    window.common.showToast(`${activate ? "Activated" : "Deactivated"} "${name}".`, "success");
    await loadUsers();
  } catch (err) {
    window.common.showToast(err.message || "Failed to update account state", "error");
  }
};

window.openMobileUpdateDialog = function(id, name, currentMobile) {
  mobileUpdateAction = async (newMobile) => {
    await window.api.put(`/api/admin/users/${id}/mobile`, { mobileNumber: newMobile });
    window.common.showToast(`Updated mobile number for "${name}" to ${newMobile}.`, "success");
    await loadUsers();
  };
  document.getElementById("dir-mobile-subtitle").innerText = `Updating mobile number for "${name}" (updates login ID & display ID).`;
  document.getElementById("dir-mobile-input").value = currentMobile === "-" ? "" : currentMobile;
  const dialog = document.getElementById("dir-mobile-dialog");
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "true");
};

window.inspectUserDossier = function(id) {
  const u = allUsers.find(item => item.id === id);
  if (!u) return;
  const body = document.getElementById("user-detail-body");
  const footer = document.getElementById("user-detail-footer");

  const rows = [
    ["Full Name", u.name],
    ["Role", u.role],
    ["Mobile / Login ID", u.mobileNumber],
    ["Display ID", u.studentId || u.teacherId || u.professionalId || u.mobileNumber],
    ["Optional Email", u.email || "Not provided"],
    ["Approval Status", u.approvalStatus || "APPROVED"],
    ["Rejection Reason", u.rejectionReason || "-"],
    ["Enrollment Number", u.enrollmentNumber || "-"],
    ["Employee ID", u.employeeId || "-"],
    ["University", u.university || "Galgotias University"],
    ["Department", u.department || "-"],
    ["Course & Branch", [u.courseName, u.branch].filter(Boolean).join(" · ") || "-"],
    ["Semester / Section", [u.semester, u.section].filter(Boolean).join(" / ") || "-"],
    ["Academic Year", u.academicYear || "-"],
    ["Designation", u.designation || "-"],
    ["Qualification", u.qualification || "-"],
    ["Specialization", u.specialization || "-"]
  ];

  body.innerHTML = `
    <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 0.75rem; font-size: 0.85rem;">
      ${rows.map(([k, v]) => `
        <div>
          <div class="text-muted" style="font-size: 0.72rem; text-transform: uppercase; font-weight: 600;">${window.common.escapeHTML(k)}</div>
          <div style="font-weight: 600;">${window.common.escapeHTML(String(v || "-"))}</div>
        </div>
      `).join("")}
    </div>
  `;
  footer.innerHTML = `<button type="button" class="btn btn-secondary" onclick="document.getElementById('user-detail-dialog').close()">Close</button>`;
  const dialog = document.getElementById("user-detail-dialog");
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "true");
};
