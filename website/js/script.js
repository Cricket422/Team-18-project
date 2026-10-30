window.onload = function() {
    document.getElementById("nav").innerHTML = `<nav class="navbar sticky-top navbar-expand-lg">
  <div class="container container-fluid">
    <a class="navbar-brand" href="index.html" style="color:green;font-weight:bold; font-size: 30px;">
      <img src="images/Recycle.png" alt="Logo" width="30" height="30" class="d-inline-block align-text-top">
      Hardware E-Waste
    </a>
     <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNavAltMarkup" aria-controls="navbarNavAltMarkup" aria-expanded="false" aria-label="Toggle navigation">
      <span class="navbar-toggler-icon"></span>
    </button>
<div class="collapse navbar-collapse " id="navbarNavAltMarkup">
      <div class="navbar-nav ms-auto" style="font-size: 20px;">
        <a class="nav-link" href="registraition.html">Register</a>
        <a class="nav-link" href="login.html">Login</a>
        <a class="nav-link" href="hardware-form.html">Hardware Form</a>
        <a class="nav-link" href="feedback.html">Feedback</a>
        <a class="nav-link" href="account.html">Account</a>
        <a class="nav-link" href="admin-index.html">Admin</a>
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
                    <p style='font-family: Garamond';>Hardware E-Waste Webstite - Group 18 - 2026</p>
                </div>
            </div>
        </footer>

    </div>`;
}
