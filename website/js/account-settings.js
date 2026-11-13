document.addEventListener("DOMContentLoaded", () => {
  // Display a notification after automatic account reactivation
  const accountNotice = sessionStorage.getItem("account-notice");

  if (accountNotice) {
    const notification = document.createElement("div");
    notification.className = "alert alert-success container my-3";
    notification.setAttribute("role", "status");
    notification.textContent = accountNotice;

    const settings = document.getElementById("account-settings");

    if (settings) {
      settings.before(notification);
    }

    sessionStorage.removeItem("account-notice");
  }
  const deactivateButton = document.getElementById("deactivate-account-btn");

  const deleteButton = document.getElementById("delete-account-btn");

  const modalElement = document.getElementById("accountActionModal");

  const modalTitle = document.getElementById("accountActionModalLabel");

  const modalDescription = document.getElementById("accountActionDescription");

  const passwordInput = document.getElementById("accountActionPassword");

  const confirmButton = document.getElementById("confirmAccountAction");

  const form = document.getElementById("account-action-form");

  const modalStatus = document.getElementById("accountModalStatus");

  const pageStatus = document.getElementById("account-action-status");

  if (
    !deactivateButton ||
    !deleteButton ||
    !modalElement ||
    !form ||
    !passwordInput ||
    !confirmButton ||
    !window.bootstrap?.Modal ||
    typeof api !== "function"
  ) {
    console.error("Account Settings could not initialise.");
    return;
  }

  const accountModal = new bootstrap.Modal(modalElement);

  let currentAction = null;
  let processing = false;

  // Open confirmation window
  function openConfirmation(action) {
    if (processing) return;

    currentAction = action;

    passwordInput.value = "";
    modalStatus.textContent = "";
    pageStatus.textContent = "";

    if (action === "deactivate") {
      modalTitle.textContent = "Deactivate Account";

      modalDescription.textContent =
        "Your account will be temporarily deactivated. " +
        "Your data will be saved, and you can reactivate " +
        "your account by logging in again.";

      confirmButton.textContent = "Confirm Deactivation";

      confirmButton.className = "btn btn-warning";
    } else {
      modalTitle.textContent = "Delete Account Permanently";

      modalDescription.textContent =
        "WARNING: This action cannot be undone. " +
        "Your account and associated personal data " +
        "will be permanently deleted.";

      confirmButton.textContent = "Delete Permanently";

      confirmButton.className = "btn btn-danger";
    }

    accountModal.show();
  }

  // Button events
  deactivateButton.addEventListener("click", () => {
    openConfirmation("deactivate");
  });

  deleteButton.addEventListener("click", () => {
    openConfirmation("delete");
  });

  // Confirm action
  form.addEventListener("submit", async (event) => {
    event.preventDefault();

    if (processing || !currentAction) return;

    const password = passwordInput.value;

    if (!password) {
      modalStatus.textContent = "Please enter your password.";
      passwordInput.focus();
      return;
    }

    processing = true;
    confirmButton.disabled = true;

    modalStatus.textContent = "Processing request...";

    const permanent = currentAction === "delete";

    try {
      await api("DELETE", "/api/me", {
        password: password,
        permanent: permanent,
      });

      passwordInput.value = "";

      pageStatus.textContent = permanent
        ? "Your account has been permanently deleted."
        : "Your account has been deactivated.";

      // Close confirmation window
      accountModal.hide();

      // Return to login
      window.location.replace("login.html");
    } catch (error) {
      modalStatus.textContent =
        error.message || "Operation failed. Please try again.";

      processing = false;
      confirmButton.disabled = false;
    }
  });

  // Reset modal when cancelled
  modalElement.addEventListener("hidden.bs.modal", () => {
    if (processing) return;

    passwordInput.value = "";
    modalStatus.textContent = "";
    currentAction = null;
    confirmButton.disabled = false;
  });
});
