"""The website only calls API routes the backend has (frontend-backend contract).

Reads every page and script in website/ for API paths ("/api/...", including `/api/computers/${id}`-style templates)
and checks each one against the routes in the running app's own OpenAPI description (/v3/api-docs). A path the backend
doesn't have, for example after a route is renamed or removed, fails here before a user meets the broken button.
"""
import pathlib
import re
import unittest

from client import routes

WEBSITE = pathlib.Path(__file__).resolve().parents[2] / "website"
API_PATH = re.compile(r"""(["'`])(/api/[^"'`\s]*)""")
# Routes Spring Security answers itself, so they aren't in the OpenAPI description (README: "Accounts")
FRAMEWORK_ROUTES = ["/api/auth/logout"]


def website_calls():
    """{path as written: [file:line, ...]} for every API path in the website's pages and scripts."""
    calls = {}
    for file in sorted([*WEBSITE.glob("*.html"), *WEBSITE.glob("js/*.js")]):
        if file.name.lower().startswith(("bootstrap", "jquery")):
            continue
        for number, line in enumerate(file.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            for match in API_PATH.finditer(line):
                calls.setdefault(match.group(2), []).append(f"{file.relative_to(WEBSITE)}:{number}")
    return calls


def matches(written, templates):
    """Whether a path as written in the website fits one of the backend's route templates."""
    path = re.sub(r"\$\{[^}]*\}", "X", written).split("?")[0].split("#")[0]    # `${id}` -> one path segment
    patterns = [re.compile("^" + re.sub(r"\\\{[^/]*?\\\}", "[^/]+", re.escape(t)) + "$") for t in templates]
    if any(p.match(path) for p in patterns):
        return True
    # a path the code adds to ("/api/admin/users/" + id): some route must continue it
    prefix = path if path.endswith("/") else path + "/"
    return any(re.sub(r"\{[^/]*\}", "X", t).startswith(prefix) or t.startswith(prefix) for t in templates)


class FrontendBackendContract(unittest.TestCase):

    def test_every_api_path_the_website_uses_exists(self):
        calls = website_calls()
        self.assertGreater(len(calls), 20, "found fewer API paths in the website than expected")
        templates = sorted({path for _, path in routes()} | set(FRAMEWORK_ROUTES))
        for written, places in sorted(calls.items()):
            with self.subTest(path=written, used_in=", ".join(places)):
                self.assertTrue(matches(written, templates),
                                f"{written} (in {', '.join(places)}) isn't a route the backend has")


if __name__ == "__main__":
    unittest.main()
