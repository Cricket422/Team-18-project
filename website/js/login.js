document.addEventListener("DOMContentLoaded", () => {
  const form = document.getElementById("login-form");
  const emailInput = document.getElementById("UsernameLogin");
  const passwordInput = document.getElementById("PasswordLogin");
  const status = document.getElementById("login-status");
  const submitButton = form?.querySelector('button[type="submit"]');

  if (!form || !emailInput || !passwordInput || !status || !submitButton) {
    console.error("Login: required form elements are missing.");
    return;
  }

  form.addEventListener("submit", async (event) => {
    event.preventDefault();

    const email = emailInput.value.trim();
    const password = passwordInput.value;

    if (!email || !password) {
      status.textContent = "Please enter your email and password.";
      return;
    }

    submitButton.disabled = true;
    status.className = "mt-3 text-muted";
    status.textContent = "Logging in...";

    try {
      const account = await api("POST", "/api/auth/login", {
        email,
        password,
      });

      passwordInput.value = "";

      if (account.reactivated === true) {
        sessionStorage.setItem(
          "account-notice",
          "Your account has been successfully reactivated.",
        );
      }

      window.location.replace("account.html");
    } catch (error) {
      status.className = "mt-3 text-danger";
      status.textContent =
        error.message || "Login failed. Please check your credentials.";
    } finally {
      submitButton.disabled = false;
    }
  });
});
