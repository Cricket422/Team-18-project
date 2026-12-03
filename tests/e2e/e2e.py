"""
Shared helpers for the end-to-end tests: one real browser (Chromium, through Playwright) per test file, a fresh
browser profile per test, the demo accounts, and checks that run after every test.

After every test, the test fails if the page threw a script error or the API answered with a server error (5xx), even
when everything on screen looked right. Every test saves a screenshot of each page as it left it to tests/e2e/results/
(ignored by Git), which shows what went wrong when a test fails.

Settings (environment variables):
  E2E_BASE     the running app's address (default http://localhost:8080)
  E2E_BROWSER  chromium (default; stands in for Chrome and Edge), firefox, or webkit (Safari's engine)
  HEADED=1   show the browser window instead of running it hidden
  SLOWMO=250 wait this many milliseconds between browser actions, to watch what the test does
"""
import os
import re
import time
import unittest
from pathlib import Path

from playwright.sync_api import expect, sync_playwright

BASE = os.environ.get("E2E_BASE", os.environ.get("API_BASE", "http://localhost:8080")).rstrip("/")
BROWSER = os.environ.get("E2E_BROWSER", "chromium").lower()
DEMO_ADMIN = ("admin@example.ac.uk", "demo-password")      # backend/docker/initdb/06_test_data.sql
DEMO_USER = ("sam@example.com", "demo-password")
TEST_PASSWORD = "e2e-test-password"
RESULTS = Path(__file__).resolve().parent / "results"

expect.set_options(timeout=15_000)                          # how long expect() waits for the page to catch up


def unique(prefix):
    """A name no earlier run has used, so the tests can run again on the same database."""
    return f"{prefix} {time.strftime('%H%M%S')}-{time.time_ns() % 100_000}"


def navigation_abort(error):
    """WebKit (Safari's engine) reports the site's own requests that are cancelled because the test moved to another
    page as "Fetch API cannot load ... due to access control checks". Chromium and Firefox cancel them silently, and
    a person never sees it, so it isn't a fault in the site. Any other error still fails the test."""
    text = str(error)
    return BROWSER == "webkit" and "due to access control checks" in text and BASE.split("//", 1)[1] + "/api/" in text


class BrowserTest(unittest.TestCase):
    """Base class: self.page is a new browser tab, logged out, for every test."""

    @classmethod
    def setUpClass(cls):
        cls.playwright = sync_playwright().start()
        if BROWSER not in ("chromium", "firefox", "webkit"):
            raise ValueError("E2E_BROWSER must be chromium, firefox or webkit, not " + BROWSER)
        cls.browser = getattr(cls.playwright, BROWSER).launch(
            headless=os.environ.get("HEADED") != "1", slow_mo=int(os.environ.get("SLOWMO", "0")))

    @classmethod
    def tearDownClass(cls):
        cls.browser.close()
        cls.playwright.stop()

    def setUp(self):
        self.page = self.new_page()

    def new_page(self):
        """A separate browser profile (its own cookies and storage): a second person using the site."""
        context = self.browser.new_context(viewport={"width": 1280, "height": 900}, base_url=BASE)
        page = context.new_page()
        page.problems = []
        page.on("pageerror", lambda e: None if navigation_abort(e) else
                page.problems.append(f"script error on {page.url}: {e}"))
        page.on("response", lambda r: page.problems.append(f"server error {r.status} from {r.request.method} {r.url}")
                if r.status >= 500 else None)
        self.addCleanup(context.close)
        self.addCleanup(self.check_no_problems, page)
        self.addCleanup(self.screenshot, page, len(self.browser.contexts))
        return page

    def screenshot(self, page, n):
        """The page as the test left it, kept as evidence (and to see what went wrong when a test fails)."""
        RESULTS.mkdir(exist_ok=True)
        try:
            page.screenshot(path=str(RESULTS / f"{BROWSER}-{self.id().split('.', 1)[1]}-{n}.png"), full_page=True)
        except Exception:
            pass

    def check_no_problems(self, page):
        self.assertEqual(page.problems, [], "the page reported errors")

    # ---------------------------------------------------------------- logging in and out, like a person would

    def log_in(self, account=DEMO_USER, page=None):
        page = page or self.page
        email, password = account
        page.goto("/login.html")
        page.fill("#user-email", email)
        page.fill("#PasswordLogin", password)
        page.click("#user-login-form button[type=submit]")
        page.wait_for_url(re.compile(r"/(account|admin-index)\.html$"))
        return page

    def register(self, email, name, page=None):
        page = page or self.page
        page.goto("/registration.html")
        page.fill("#InputEmail", email)
        page.fill("#InputDisplayName", name)
        page.fill("#InputPassword", TEST_PASSWORD)
        page.fill("#InputConfirmPassword", TEST_PASSWORD)
        page.click("#register-button")
        page.wait_for_url(re.compile(r"/index\.html$"))
        return page

    # ---------------------------------------------------------------- setting up data through the API

    def api(self, page, method, path, body=None):
        """Call the API as the person logged in on this page (same cookies), sending the CSRF token like the site."""
        request = page.context.request
        request.get(BASE + "/api/auth/csrf")
        token = next((c["value"] for c in page.context.cookies() if c["name"] == "XSRF-TOKEN"), "")
        response = request.fetch(BASE + path, method=method, data=body,
                                 headers={"X-XSRF-TOKEN": token, "Content-Type": "application/json"})
        self.assertLess(response.status, 300, f"{method} {path} answered {response.status}: {response.text()}")
        return response.json() if response.text() else None

    # ---------------------------------------------------------------- the hardware form

    def open_form(self, *steps, page=None):
        """Open hardware-form.html and click through its choice buttons, e.g. open_form("check", "builder")."""
        page = page or self.page
        page.goto("/hardware-form.html")
        for step in steps:
            page.click(f"[data-go='{step}']")
        return page

    def pick_part(self, slot, search, name, page=None):
        """Type in one of the PC builder's part boxes and pick the result with this exact name."""
        page = page or self.page
        page.fill(f"#nw-{slot} input", search)
        results = page.locator(f"#nw-{slot} select")
        expect(results.locator("option", has_text=name).first).to_be_attached()
        results.select_option(label=next(t for t in results.locator("option").all_inner_texts() if t.startswith(name)))
        expect(page.locator(f"#nw-{slot} .badge", has_text=name)).to_be_visible()

    def pick_apps(self, root, *apps, page=None):
        """Tick apps in one of the form's app pickers (filtering the list first, like a person would)."""
        page = page or self.page
        for app in apps:
            page.fill(f"{root} input[type=search]", app)
            page.locator(f"{root} input[type=checkbox][value=\"{app}\"]").check()
