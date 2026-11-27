/**
 * Galgotias LMS 3.0
 * Super Administrator Profile Controller
 */

document.addEventListener("DOMContentLoaded", async () => {
  if (!window.auth.requireRole(["SUPER_ADMIN", "ADMIN"])) return;

  const localUser = window.auth.getCurrentUser();
  const role = (localUser && localUser.role ? localUser.role : "SUPER_ADMIN").toUpperCase();
  window.common.initDashboardLayout(role, "profile");

  let user = localUser;
  try {
    const fresh = await window.api.get("/api/users/me");
    if (fresh) {
      user = fresh;
      const merged = { ...(localUser || {}), ...fresh };
      localStorage.setItem("lms_user", JSON.stringify(merged));
    }
  } catch (e) {
    // Fall back to cached session user if request fails
  }

  if (user) {
    const name = user.name || user.mobileNumber || "Super Administrator";
    const mobile = user.mobileNumber || user.professionalId || "-";
    const email = user.email || "Not provided";
    const actualRole = (user.role || role).toUpperCase();
    const profId = user.professionalId || mobile;
    const isProtected = actualRole === "SUPER_ADMIN";

    document.getElementById("admin-profile-avatar").innerText = name.charAt(0).toUpperCase();
    document.getElementById("admin-profile-name").innerText = name;
    document.getElementById("admin-profile-role-badge").innerText = actualRole;
    document.getElementById("admin-profile-role-pill").innerText = isProtected
      ? "EXCLUSIVE SUPER ADMINISTRATOR"
      : "SYSTEM ADMINISTRATOR";
    document.getElementById("admin-profile-mobile").innerText = mobile;
    document.getElementById("admin-profile-id").innerText = profId;
    document.getElementById("admin-profile-email").innerText = email;
    document.getElementById("admin-profile-status").innerText =
      (user.active !== false ? "Active" : "Inactive") + (isProtected ? " · Protected Singleton" : "");
    document.getElementById("admin-profile-created").innerText =
      user.createdAt ? window.common.formatDate(user.createdAt) : "System Initialized";
  }
});
