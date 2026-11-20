"""
Shared helpers for the API checks: a small HTTP client that behaves like a browser (keeps the session and CSRF
cookies, sends the CSRF header on changes), plus the demo accounts. Standard library only, like the smoke test.

The address of the running app comes from API_BASE (default http://localhost:8080).
"""
import http.cookiejar
import json
import os
import urllib.error
import urllib.request
import uuid

BASE = os.environ.get("API_BASE", "http://localhost:8080").rstrip("/")
DEMO_ADMIN = ("admin@example.ac.uk", "demo-password")       # backend/docker/initdb/06_test_data.sql
DEMO_USER = ("sam@example.com", "demo-password")
TEST_PASSWORD = "api-check-password"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


class Response:
    def __init__(self, status, headers, body):
        self.status = status
        self.headers = headers          # an http.client.HTTPMessage: .get(name), .get_all(name)
        self.text = body

    def json(self):
        return json.loads(self.text) if self.text else None

    @property
    def ok(self):
        return 200 <= self.status < 300

    def is_problem(self):
        """The backend's error format: JSON with a status and a title or detail, and nothing internal in it."""
        try:
            body = self.json()
        except ValueError:
            return False
        text = json.dumps(body)
        return (isinstance(body, dict) and body.get("status") == self.status and ("title" in body or "detail" in body)
                and not any(leak in text for leak in ("Exception", "at com.", "org.springframework", "SQL", "jdbc")))


class Client:
    """One browser-like visitor."""

    def __init__(self):
        self.cookies = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies), NoRedirect)
        self.me = None
        self.email = None

    def cookie(self, name):
        return next((c.value for c in self.cookies if c.name == name), None)

    def request(self, method, path, body=None, csrf=True, headers=None, raw=None):
        """Sends a request. body is sent as JSON; raw sends exact bytes instead (for malformed input)."""
        if csrf and method not in ("GET", "HEAD", "OPTIONS") and not self.cookie("XSRF-TOKEN"):
            self.request("GET", "/api/auth/csrf")
        data = raw if raw is not None else (None if body is None else json.dumps(body).encode())
        req = urllib.request.Request(BASE + path, data=data, method=method)
        req.add_header("Accept", "application/json")
        if body is not None and raw is None:
            req.add_header("Content-Type", "application/json")
        if csrf and method not in ("GET", "HEAD", "OPTIONS"):
            req.add_header("X-XSRF-TOKEN", self.cookie("XSRF-TOKEN") or "")
        for name, value in (headers or {}).items():
            req.add_header(name, value)
        try:
            with self.opener.open(req, timeout=30) as res:
                return Response(res.status, res.headers, res.read().decode("utf-8", "replace"))
        except urllib.error.HTTPError as e:
            return Response(e.code, e.headers, e.read().decode("utf-8", "replace"))

    def get(self, path, **kw):
        return self.request("GET", path, **kw)

    def post(self, path, body=None, **kw):
        return self.request("POST", path, body, **kw)

    def register(self, name="API check user"):
        self.email = f"api-check-{uuid.uuid4().hex[:10]}@example.com"
        r = self.post("/api/auth/register", {"email": self.email, "password": TEST_PASSWORD, "displayName": name})
        assert r.status == 201, (r.status, r.text)
        self.me = r.json()
        return self

    def login(self, email, password):
        r = self.post("/api/auth/login", {"email": email, "password": password})
        assert r.status == 200, (r.status, r.text)
        self.me = r.json()
        return self


def admin():
    return Client().login(*DEMO_ADMIN)


def routes():
    """Every API operation, from the app's own OpenAPI description, as (METHOD, path template)."""
    spec = Client().get("/v3/api-docs").json()
    return sorted((method.upper(), path) for path, ops in spec["paths"].items()
                  for method in ops if method in ("get", "post", "put", "patch", "delete"))


def fill(path):
    """A path template with placeholder IDs filled in, e.g. /api/me/computers/{id} -> /api/me/computers/1."""
    out = []
    for part in path.split("/"):
        if part.startswith("{") and part.endswith("}"):
            out.append({"computerId": "C063", "appId": "53"}.get(part[1:-1], "1"))
        else:
            out.append(part)
    return "/".join(out)
