"""Logins, cookies and cross-site protection (test plan T7-14, T7-15, T7-17, T7-18, T7-19, T7-25)."""
import unittest

from client import Client, DEMO_ADMIN

WEBSITE_ORIGIN = "http://localhost:5173"      # one of the default CORS_ORIGINS
OTHER_ORIGIN = "http://evil.example"


def session_cookie(response):
    return next((c for c in response.headers.get_all("Set-Cookie") or [] if c.startswith("JSESSIONID=")), None)


class Sessions(unittest.TestCase):

    def test_t7_14_changes_need_the_csrf_token(self):
        """T7-14: a change without the CSRF token, or with a forged one, is refused (403) and nothing is saved."""
        c = Client().register()
        self.assertEqual(c.post("/api/me/computers", {"computerId": "C063"}, csrf=False).status, 403)
        self.assertEqual(c.post("/api/me/computers", {"computerId": "C063"}, csrf=False,
                                headers={"X-XSRF-TOKEN": "forged"}).status, 403)
        self.assertEqual(c.request("DELETE", "/api/me", {"password": "x"}, csrf=False,
                                   headers={"Origin": OTHER_ORIGIN}).status, 403)
        self.assertEqual(c.get("/api/me/computers").json(), [])
        self.assertEqual(c.post("/api/me/computers", {"computerId": "C063"}).status, 201)   # with the real token

    def test_t7_15_only_the_websites_own_origins_may_call_with_cookies(self):
        """T7-15: the configured website origin may call with cookies; any other origin is refused and never '*'."""
        allowed = Client().request("OPTIONS", "/api/me", headers={"Origin": WEBSITE_ORIGIN,
                                                                  "Access-Control-Request-Method": "GET"})
        self.assertEqual(allowed.status, 200)
        self.assertEqual(allowed.headers.get("Access-Control-Allow-Origin"), WEBSITE_ORIGIN)
        self.assertEqual(allowed.headers.get("Access-Control-Allow-Credentials"), "true")
        other = Client().request("OPTIONS", "/api/me", headers={"Origin": OTHER_ORIGIN,
                                                                "Access-Control-Request-Method": "GET"})
        self.assertEqual(other.status, 403)
        self.assertIsNone(other.headers.get("Access-Control-Allow-Origin"))
        plain = Client().get("/api/applications", headers={"Origin": OTHER_ORIGIN})
        self.assertNotIn(plain.headers.get("Access-Control-Allow-Origin"), ("*", OTHER_ORIGIN))

    def test_t7_17_the_session_cookie_is_httponly_and_samesite(self):
        """T7-17: the login cookie can't be read by page scripts and isn't sent by other websites' requests."""
        cookie = session_cookie(Client().post("/api/auth/login", {"email": DEMO_ADMIN[0], "password": DEMO_ADMIN[1]}))
        self.assertIsNotNone(cookie, "no session cookie set at login")
        self.assertIn("HttpOnly", cookie)
        self.assertIn("SameSite=Lax", cookie)
        self.assertIn("Path=/", cookie)

    def test_t7_18_logging_in_gives_a_new_session(self):
        """T7-18: a session ID planted before login is replaced, and the planted one never becomes logged in."""
        planted = "ATTACKERCHOSENSESSIONID0000000000"
        c = Client()
        r = c.post("/api/auth/login", {"email": DEMO_ADMIN[0], "password": DEMO_ADMIN[1]}, csrf=False,
                   headers={"Cookie": f"JSESSIONID={planted}; XSRF-TOKEN=t", "X-XSRF-TOKEN": "t"})
        self.assertEqual(r.status, 200)
        new = session_cookie(r)
        self.assertIsNotNone(new)
        self.assertNotIn(planted, new)
        self.assertEqual(Client().get("/api/me", headers={"Cookie": f"JSESSIONID={planted}"}).status, 401)

    def test_t7_19_errors_never_show_internals(self):
        """T7-19: error answers are short JSON messages: no stack traces, SQL, class names or passwords."""
        c = Client()
        cases = {
            "wrong password": c.post("/api/auth/login", {"email": DEMO_ADMIN[0], "password": "Secret-Typed-123"}),
            "validation": c.post("/api/auth/register", {"email": "not-an-email", "password": "short", "displayName": ""}),
            "malformed JSON": c.request("POST", "/api/feedback", raw=b"{oops", headers={"Content-Type": "application/json"}),
            "not found": c.get("/api/computers/NOPE"),
            "wrong method": c.request("DELETE", "/api/applications", {}),
            "no login": c.get("/api/me"),
        }
        for label, r in cases.items():
            with self.subTest(case=label):
                self.assertTrue(400 <= r.status < 500)
                self.assertTrue(r.is_problem(), r.text[:200])
                self.assertNotIn("Secret-Typed-123", r.text)
        unknown = Client().post("/api/auth/login", {"email": "nobody-here@example.com", "password": "whatever-123"})
        self.assertEqual(unknown.json()["detail"], cases["wrong password"].json()["detail"],
                         "a wrong password and an unknown email must look the same")

    def test_t7_25_logout_and_the_error_format(self):
        """T7-25: logout needs the CSRF token, answers 204 and ends the login; every error uses the same format."""
        c = Client().register()
        self.assertEqual(c.post("/api/auth/logout", csrf=False).status, 403)
        self.assertEqual(c.get("/api/me").status, 200)
        self.assertEqual(c.post("/api/auth/logout").status, 204)
        self.assertEqual(c.get("/api/me").status, 401)
        for r in (Client().get("/api/computers/NOPE"), Client().get("/api/me"), Client().register().get("/api/admin/users")):
            with self.subTest(status=r.status):
                self.assertTrue(r.is_problem(), r.text[:200])


if __name__ == "__main__":
    unittest.main()
