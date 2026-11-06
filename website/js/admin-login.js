const form = document.getElementById("admin-login-form");
const message = document.createElement("p");
message.setAttribute("role", "status");
form.append(message);

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const button = form.querySelector('button[type="submit"]');
  button.disabled = true;
  message.textContent = "Signing in…";
  try {
    const account = await api("POST", "/api/auth/login", {
      email: document.getElementById("admin-email").value.trim(),
      password: document.getElementById("PasswordLogin").value
    });
    if (account.role !== "admin") {
      message.textContent = "An administrator account is required.";
    } else if (account.mustChangePassword) {
      message.textContent = "Change your password before opening the admin panel.";
    } else {
      window.location.replace("admin-index.html");
    }
  } catch (error) {
    message.textContent = error.message;
  } finally {
    button.disabled = false;
  }
});
