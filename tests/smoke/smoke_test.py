"""
Smoke test: is the running app basically working?

Starts nothing itself. Point it at a running backend (by default http://localhost:8080) and it checks, quickly and
from the outside, the things that break when the app as a whole is broken: it answers, the website is served, the
catalogue and PC parts data loaded into the database, the main searches work, logins work, and the security rules
are on. It doesn't test the details: that's what the unit and integration tests are for.

Run it after starting the app (Python 3.9 or later, no packages to install):

    cd backend
    docker compose up -d
    cd ..
    python tests/smoke/smoke_test.py                  # or python3 on a Mac
    python tests/smoke/smoke_test.py http://localhost:8080 --wait 180

CI runs it against the freshly built Docker image (the "Smoke test" check in .github/workflows/ci.yml).
It logs in as the demo admin from docker/initdb/06_test_data.sql, so it's meant for the demo database, not real data.
Exit code 0 = every check passed, 1 = something failed (each failure is listed).
"""
import argparse
import http.cookiejar
import json
import sys
import time
import urllib.error
import urllib.request

DEMO_ADMIN = ("admin@example.ac.uk", "demo-password")
KNOWN_APP = "Blender"          # in docker/initdb/load/application.csv


class Client:
    """A tiny HTTP client that keeps cookies (the session and the CSRF token), like a browser."""

    def __init__(self, base):
        self.base = base.rstrip("/")
        self.cookies = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies))

    def request(self, method, path, body=None, csrf=False):
        data = None if body is None else json.dumps(body).encode()
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header("Accept", "application/json, text/html")
        if body is not None:
            req.add_header("Content-Type", "application/json")
        if csrf:
            token = next((c.value for c in self.cookies if c.name == "XSRF-TOKEN"), None)
            if token:
                req.add_header("X-XSRF-TOKEN", token)
        try:
            with self.opener.open(req, timeout=30) as res:
                return res.status, res.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            return e.code, e.read().decode("utf-8", "replace")

    def json(self, method, path, body=None, csrf=False):
        status, text = self.request(method, path, body, csrf)
        try:
            return status, json.loads(text) if text else None
        except ValueError:
            return status, text


def wait_until_up(client, seconds):
    """The app takes a little while to start (longer on the first start, while the database loads)."""
    deadline = time.time() + seconds
    while True:
        try:
            status, _ = client.request("GET", "/api/applications")
            if status == 200:
                return True
        except (urllib.error.URLError, ConnectionError, OSError):
            pass
        if time.time() > deadline:
            return False
        time.sleep(2)


def checks(c):
    """Each check returns None if it passed, or a sentence saying what went wrong."""

    def expect(status, wanted, what):
        return None if status == wanted else f"{what}: expected HTTP {wanted}, got {status}"

    def website():
        for page in ("/index.html", "/test.html"):
            status, text = c.request("GET", page)
            if status != 200 or "<html" not in text.lower():
                return f"{page}: expected the page, got HTTP {status}"

    def catalogue_loaded():
        status, apps = c.json("GET", "/api/applications")
        if status != 200 or not isinstance(apps, list):
            return f"GET /api/applications: HTTP {status}"
        names = {a.get("name") or a.get("appName") for a in apps}
        if len(apps) < 50 or KNOWN_APP not in names:
            return f"the software catalogue looks empty or incomplete ({len(apps)} apps, {KNOWN_APP} present: {KNOWN_APP in names})"

    def search_by_software():
        status, rows = c.json("POST", "/api/recommendations/by-software", {"apps": [KNOWN_APP], "limit": 3})
        if status != 200:
            return expect(status, 200, "POST /api/recommendations/by-software")
        if not rows:
            return f"no computers can run {KNOWN_APP}: the computer data didn't load"

    def search_by_hardware():
        status, rows = c.json("POST", "/api/recommendations/by-hardware", {"minRamGb": 8, "limit": 3})
        if status != 200:
            return expect(status, 200, "POST /api/recommendations/by-hardware")
        if not rows:
            return "the hardware filter found no computers with 8 GB of RAM"

    def pc_parts_loaded():
        status, page = c.json("GET", "/api/pc-parts?type=cpu&limit=1")
        if status != 200:
            return expect(status, 200, "GET /api/pc-parts")
        if not page or not page.get("items"):
            return "the PC builder has no CPUs: the parts data didn't load"

    def private_pages_need_a_login():
        for path in ("/api/me", "/api/admin/users"):
            status, _ = c.request("GET", path)
            if status != 401:
                return f"GET {path} without logging in: expected HTTP 401, got {status}"

    def changes_need_a_csrf_token():
        status, _ = c.request("POST", "/api/feedback", {"category": "other", "subject": "Smoke test", "message": "x"})
        return expect(status, 403, "POST /api/feedback without a CSRF token")

    def admin_can_log_in():
        status, _ = c.request("GET", "/api/auth/csrf")          # sets the XSRF-TOKEN cookie
        if status != 200:
            return expect(status, 200, "GET /api/auth/csrf")
        email, password = DEMO_ADMIN
        status, me = c.json("POST", "/api/auth/login", {"email": email, "password": password}, csrf=True)
        if status != 200:
            return f"logging in as the demo admin: expected HTTP 200, got {status}"
        if me.get("role") != "admin":
            return f"the demo admin logged in with role {me.get('role')!r}"
        status, _ = c.request("GET", "/api/admin/users?limit=1")
        return expect(status, 200, "GET /api/admin/users as the admin")

    return [
        ("The website is served", website),
        ("The software catalogue loaded", catalogue_loaded),
        ("Search by software finds computers", search_by_software),
        ("Search by hardware finds computers", search_by_hardware),
        ("The PC builder's parts loaded", pc_parts_loaded),
        ("Private pages need a login", private_pages_need_a_login),
        ("Changes need a CSRF token", changes_need_a_csrf_token),
        ("The demo admin can log in", admin_can_log_in),
    ]


def main():
    parser = argparse.ArgumentParser(description="Smoke test for the running app.")
    parser.add_argument("base", nargs="?", default="http://localhost:8080", help="where the app is running")
    parser.add_argument("--wait", type=int, default=120, help="seconds to wait for it to start (default 120)")
    args = parser.parse_args()

    client = Client(args.base)
    print(f"Smoke test against {client.base}")
    if not wait_until_up(client, args.wait):
        print(f"FAIL  The app didn't answer within {args.wait} seconds")
        return 1
    print("ok    The app answers")

    failures = 0
    for name, check in checks(client):
        started = time.time()
        try:
            problem = check()
        except Exception as e:                       # a crash in a check is a failure, not a broken test run
            problem = f"{type(e).__name__}: {e}"
        took = f"({(time.time() - started) * 1000:.0f} ms)"
        if problem:
            failures += 1
            print(f"FAIL  {name} {took}\n      {problem}")
        else:
            print(f"ok    {name} {took}")

    print(f"\n{len(checks(client)) - failures} of {len(checks(client))} checks passed" if failures
          else f"\nAll {len(checks(client))} checks passed")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
