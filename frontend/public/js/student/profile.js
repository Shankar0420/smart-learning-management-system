/**
 * Galgotias LMS 3.0
 * Student Profile Controller
 */

document.addEventListener("DOMContentLoaded", async () => {
  if (!window.auth.requireRole("STUDENT")) return;
  window.common.initDashboardLayout("STUDENT", "profile");

  const localUser = window.auth.getCurrentUser();
  let user = localUser;

  try {
    const fresh = await window.api.get("/api/users/me");
    if (fresh) {
      user = fresh;
      localStorage.setItem("lms_user", JSON.stringify({ ...(localUser || {}), ...fresh }));
    }
  } catch (e) {
    // Use locally stored profile if backend is temporarily unreachable
  }

  if (user) {
    const name = user.name || user.mobileNumber || "Student";
    const mobile = user.mobileNumber || "-";
    const studentId = user.studentId || user.mobileNumber || user.professionalId || "Assigned on Approval";
    const email = user.email || "Not provided";
    const role = (user.role || "STUDENT").toUpperCase();
    const approvalStatus = (user.approvalStatus || "APPROVED").toUpperCase();

    document.getElementById("profile-avatar").innerText = name.charAt(0).toUpperCase();
    document.getElementById("profile-name").innerText = name;
    document.getElementById("profile-role").innerText = role;
    document.getElementById("profile-student-id").innerText = studentId;
    document.getElementById("profile-mobile").innerText = mobile;
    document.getElementById("profile-enrollment-number").innerText = user.enrollmentNumber || "-";
    document.getElementById("profile-email").innerText = email;
    document.getElementById("profile-university").innerText = user.university || "Galgotias University";
    document.getElementById("profile-department").innerText = user.department || "-";

    const courseBranch = [user.courseName, user.branch].filter(Boolean).join(" · ") || "-";
    document.getElementById("profile-course-branch").innerText = courseBranch;

    const semSec = [user.semester ? `Sem ${user.semester}` : null, user.section ? `Sec ${user.section}` : null]
      .filter(Boolean).join(" · ") || "-";
    document.getElementById("profile-semester-section").innerText = semSec;
    document.getElementById("profile-academic-year").innerText = user.academicYear || "-";
    document.getElementById("profile-created").innerText =
      user.createdAt ? window.common.formatDate(user.createdAt) : "Registered Academic User";

    const statusBadge = document.getElementById("profile-status-badge");
    const statusText = document.getElementById("profile-status-text");
    const isActive = user.active !== false && user.status !== "INACTIVE";
    statusBadge.className = isActive ? "badge badge-success" : "badge badge-danger";
    statusBadge.innerText = isActive ? "Active" : "Inactive";
    statusText.innerText = isActive ? "Active Account" : "Inactive / Suspended";
    statusText.style.color = isActive ? "var(--success)" : "var(--danger)";

    const approvalBadge = document.getElementById("profile-approval-status");
    if (approvalBadge) {
      approvalBadge.innerText = approvalStatus;
      approvalBadge.className =
        approvalStatus === "APPROVED"
          ? "badge badge-success"
          : approvalStatus === "REJECTED"
            ? "badge badge-danger"
            : "badge badge-warning";
    }
  }
});
