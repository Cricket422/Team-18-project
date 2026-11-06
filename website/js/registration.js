
document.getElementById("registration-form").addEventListener("submit", async (event) => {
  event.preventDefault();

  const email = document.getElementById("InputEmail").value.trim();
  const displayName = document.getElementById("InputDisplayName").value.trim();
  const password = document.getElementById("InputPassword").value;
  const confirmPassword = document.getElementById("InputConfirmPassword").value;

  const message = document.getElementById("registration-message");
  const button = document.getElementById("register-button");

  message.textContent = "";
  message.className = "mt-3";

  if (password !== confirmPassword) {
    message.className = "alert alert-danger mt-3";
    message.textContent = "Passwords do not match.";
    return;
  }

  button.disabled = true;
  button.textContent = "Creating account...";

  try {
    await api("POST", "/api/auth/register", {
      email: email,
      password: password,
      displayName: displayName
    });

    // Registration also logs the user in.
    window.location.href = "index.html";

  } catch (error) {
    message.className = "alert alert-danger mt-3";
    message.textContent = error.message;
  } finally {
    button.disabled = false;
    button.textContent = "Register";
  }
});
