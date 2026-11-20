// Calls the backend API. Add to every page that talks to the backend, before the page's own script:
//   <script src="js/api.js"></script>
// Open the site through the backend (http://localhost:8080/index.html), not as a file.
// Guide: "Connecting the website to the backend API".

// The backend's anti-forgery token (CSRF). It lives in a cookie;
// the first call fetches it if it isn't there yet.
function csrfCookie() {
  const m = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
  return m ? decodeURIComponent(m[1]) : null;
}
async function csrfToken() {
  if (!csrfCookie()) await fetch("/api/auth/csrf");
  return csrfCookie();
}

// Calls the backend and returns the JSON answer.
// On an error it throws, with a message you can show the user.
async function api(method, url, body) {
  const options = { method, headers: { Accept: "application/json" } };
  if (body !== undefined) {
    options.headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(body);
  }
  let response;
  try {
    if (method !== "GET") {
      options.headers["X-XSRF-TOKEN"] = await csrfToken();
    }
    response = await fetch(url, options);
  } catch (e) {
    // no answer at all: the server is down or the connection dropped (status 0)
    const error = new Error("Can't reach the server. Check your connection and try again.");
    error.status = 0;
    throw error;
  }
  if (response.status === 204) return null;   // success, nothing to send back
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const error = new Error(errorMessage(data, response.status));
    error.status = response.status;   // 400, 401, 403, 404, 409, 422, 429 or 503 (0 if no answer, above)
    error.data = data;                // the full error JSON
    throw error;
  }
  return data;
}

// Turns the backend's error JSON into one readable sentence.
function errorMessage(problem, status) {
  if (!problem) return "Something went wrong (error " + status + ").";
  let message = problem.detail || problem.title || "Error " + status;
  if (Array.isArray(problem.errors) && problem.errors.length) {
    message += ": " + problem.errors
        .map(e => typeof e === "string" ? e
            : e.message.startsWith(e.field) ? e.message      // already names the field
            : e.field + " " + e.message)
        .join("; ");
  }
  return message;
}

// Makes text safe to put inside innerHTML. Use it on every value from the backend
// when you build HTML with a template string, e.g. `<td>${esc(c.model)}</td>`,
// because names, subjects and nicknames are typed by users.
function esc(text) {
  return String(text ?? "").replace(/[&<>"']/g, c =>
      ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
}
