const panel = document.getElementById("admin-panel");
const notice = document.createElement("p");
notice.className = "container";
notice.setAttribute("role", "status");
notice.textContent = "Checking administrator access…";
panel.before(notice);

async function checkAdminAccess() {
  try {
    const account = await api("GET", "/api/me");
    if (account.role !== "admin") {
      notice.textContent = "An administrator account is required.";
    } else if (account.mustChangePassword) {
      notice.textContent = "Change your password before opening the admin panel.";
    } else {
      panel.hidden = false;
      notice.remove();
      panel.dispatchEvent(new CustomEvent("admin-access-granted", { detail: { userId: account.userId } }));
    }
  } catch (error) {
    if (error.status === 401) {
      window.location.replace("admin-login.html");
    } else {
      notice.textContent = error.message;
    }
  }
}

checkAdminAccess();
