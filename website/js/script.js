window.onload = function () {
  document.getElementById("nav").innerHTML = `<nav class="navbar sticky-top navbar-expand-lg">
  <div class="container container-fluid">
    <a class="navbar-brand" href="index.html" style="font-family: 'Poppins', sans-serif; font-weight: bold; font-size: 25px;">
      <img src="images/Logo.svg" alt="Logo" width="35" height="35" class="d-inline-block align-text-top">
      <font color="#0f766e">re</font><font color="#000000">compute</font>
    </a>
     <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNavAltMarkup" aria-controls="navbarNavAltMarkup" aria-expanded="false" aria-label="Toggle navigation">
      <span class="navbar-toggler-icon"></span>
    </button>
<div class="collapse navbar-collapse " id="navbarNavAltMarkup">
      <div class="navbar-nav ms-auto" style="font-size: 20px;">
        <a class="nav-link" href="registration.html">Register</a>
        <a class="nav-link" href="login.html">Login</a>
        <a class="nav-link" href="hardware-form.html">Hardware Form</a>
        <a class="nav-link" href="feedback.html">Feedback</a>
        <a class="nav-link" href="account.html">Account</a>
        <a class="nav-link d-none" href="admin-index.html">Admin</a>
      </div>
    </div>
  </div>
</nav>`;

  document.getElementById("footer").innerHTML = `

    <div class="container">

        <hr>

        <!-- Footer -->
        <footer>
            <div class="row">
                <div class="col-lg-12">
                    <p style='font-family: Garamond';>Hardware E-Waste Webstite - Group 18 - 2026 - <a href="information.html">Privacy Policy</a></p>
                </div>
            </div>
        </footer>

    </div>`;
}

document.addEventListener('DOMContentLoaded', () => {
  const usersModal = document.getElementById('usersModal');
  if (usersModal) {
    usersModal.addEventListener('show.bs.modal', event => {
      // Button that triggered the modal
      const button = event.relatedTarget;

      // Extract info from data-bs-* attributes
      const recipient = button.getAttribute('data-bs-whatever');

      // Update the modal's content
      const modalTitle = usersModal.querySelector('.modal-title');
      modalTitle.textContent = `User Actions for ${recipient}`;
    });
  }
});

document.addEventListener('DOMContentLoaded', () => {
  const hardwareModal = document.getElementById('hardwareModal');
  if (hardwareModal) {
    hardwareModal.addEventListener('show.bs.modal', event => {
      // Button that triggered the modal
      const button = event.relatedTarget;

      // Extract info from data-bs-* attributes
      const recipient = button.getAttribute('data-bs-whatever');

      // Update the modal's content
      const modalTitle = hardwareModal.querySelector('.modal-title');
      modalTitle.textContent = `Hardware Actions for ${recipient}`;
    });
  }
});

document.addEventListener('DOMContentLoaded', () => {
  const softwareModal = document.getElementById('softwareModal');
  if (softwareModal) {
    softwareModal.addEventListener('show.bs.modal', event => {
      // Button that triggered the modal
      const button = event.relatedTarget;

      // Extract info from data-bs-* attributes
      const recipient = button.getAttribute('data-bs-whatever');

      // Update the modal's content
      const modalTitle = softwareModal.querySelector('.modal-title');
      modalTitle.textContent = `Software Actions for ${recipient}`;
    });
  }
});

document.addEventListener('DOMContentLoaded', () => {
  const feedbackModal = document.getElementById('feedbackModal');
  if (feedbackModal) {
    feedbackModal.addEventListener('show.bs.modal', event => {
      // Button that triggered the modal
      const button = event.relatedTarget;

      // Extract info from data-bs-* attributes
      const recipient = button.getAttribute('data-bs-whatever');

      // Update the modal's content
      const modalTitle = feedbackModal.querySelector('.modal-title');
      modalTitle.textContent = `this is the feedback submission no # ${recipient}`;
    });
  }
});
window.addEventListener("pageshow", async () => {
  const adminLink = document.querySelector('#nav a[href="admin-index.html"]');
  adminLink?.classList.add("d-none");

  try {
    const response = await fetch("/api/me");
    if (!response.ok && response.status !== 401) {
      throw new Error(`Account check failed (${response.status})`);
    }

    const account = response.ok ? await response.json() : null;
    adminLink?.classList.toggle("d-none", account?.role !== "admin");

    const guestLinks = document.querySelectorAll(
      '#nav a[href="login.html"], a[href="registration.html"], a.btn'
    );

    for (const link of guestLinks) {
      if (link.matches('a[href="login.html"], a[href="registration.html"]') ||
          link.textContent.trim() === "Join Now!") {
        link.classList.toggle("d-none", Boolean(account));
      }
    }
  } catch (error) {
    console.error("Could not update account links.", error);
  }
});

