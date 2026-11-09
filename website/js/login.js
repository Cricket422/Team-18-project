const form = document.getElementById("user-login-form");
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
      email: document.getElementById("user-email").value.trim(),
      password: document.getElementById("PasswordLogin").value
    });
    if (account.role !== "user") {
      message.textContent = "Please use the administrator sign-in page for an admin account.";
    } else if (account.mustChangePassword) {
      message.textContent = "Change your password before opening your account.";
    } else {
      window.location.replace("account.html");
    }
  } catch (error) {
    message.textContent = error.message;
  } finally {
    button.disabled = false;
  }
});
