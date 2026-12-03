"""Bad and hostile input (test plan T7-06 to T7-08, T7-10, T7-11, T7-13) and search filters and limits (T4-11, T4-12)."""
import unittest
import urllib.parse

from client import Client, admin

SCRIPT = "<script>alert('xss')</script>"


class BadInput(unittest.TestCase):

    def test_t7_06_unsupported_methods_are_refused(self):
        """T7-06: methods a route doesn't support are refused (405), and nothing changes."""
        c = Client().register()
        for method, path in [("PUT", "/api/applications"), ("DELETE", "/api/applications"),
                             ("POST", "/api/computers/C063"), ("DELETE", "/api/computers/C063"),
                             ("GET", "/api/auth/login"), ("PATCH", "/api/auth/register"), ("PUT", "/api/feedback"),
                             ("DELETE", "/api/me/computers"), ("PATCH", "/api/me/builds")]:
            with self.subTest(route=f"{method} {path}"):
                self.assertIn(c.request(method, path, None if method == "GET" else {}).status, (404, 405))
        self.assertEqual(c.get("/api/computers/C063").status, 200)

    def test_t7_07_malformed_json_is_a_clear_400(self):
        """T7-07: broken JSON and the wrong content type are refused with a JSON error, and nothing is created."""
        c = Client()
        cases = {
            "truncated JSON": c.request("POST", "/api/auth/register", raw=b'{"email": "api-check-bad-json@example.com", "password": ',
                                        headers={"Content-Type": "application/json"}),
            "text/plain body": c.request("POST", "/api/auth/register", raw=b"email=x&password=y",
                                         headers={"Content-Type": "text/plain"}),
            "invalid JSON to a search": c.request("POST", "/api/recommendations/by-software", raw=b"[not json",
                                                  headers={"Content-Type": "application/json"}),
        }
        for label, r in cases.items():
            with self.subTest(case=label):
                self.assertIn(r.status, (400, 415))
                self.assertTrue(r.is_problem(), r.text[:200])
        # "bad-json" can't appear in the other checks' random emails (api-check-<10 hex characters>), so a match
        # here can only be an account the broken request created
        self.assertEqual(admin().get("/api/admin/users?q=api-check-bad-json").json()["total"], 0)

    def test_t7_08_missing_fields_and_wrong_types_are_400(self):
        """T7-08: missing fields, wrong types and nulls are refused with a 400 naming the problem, never a 500."""
        c = Client().register()
        for label, path, body in [
                ("register, no password", "/api/auth/register", {"email": "api-check-x@example.com", "displayName": "x"}),
                ("register, email as a list", "/api/auth/register",
                 {"email": ["a@b.com"], "password": "abcdefghijk", "displayName": "x"}),
                ("register, null name", "/api/auth/register",
                 {"email": "api-check-y@example.com", "password": "abcdefghijk", "displayName": None}),
                ("save computer, RAM as text", "/api/me/computers", {"computerId": "C063", "ramGb": "lots"}),
                ("save computer, no computerId", "/api/me/computers", {"nickname": "x"}),
                ("search, apps as a string", "/api/recommendations/by-software", {"apps": "Blender"}),
                ("search, limit as text", "/api/recommendations/by-software", {"apps": ["Blender"], "limit": "five"}),
                ("feedback, null category", "/api/feedback", {"category": None, "subject": "abc", "message": "x"}),
                ("build check, RAM as a number", "/api/pc-builds/check", {"cpu": "x", "ram": 5})]:
            with self.subTest(case=label):
                r = c.post(path, body)
                self.assertEqual(r.status, 400)
                self.assertTrue(r.is_problem(), r.text[:200])

    def test_t7_10_bad_ids_are_a_clear_400_or_404(self):
        """T7-10: nonexistent, negative, malformed and very long IDs give 400/404, never data or a 500."""
        user, adm = Client().register(), admin()
        for client, path in [(user, "/api/computers/NOPE"), (user, "/api/computers/-1"), (user, "/api/computers/" + "A" * 5000),
                             (user, "/api/computers/C063%27%20OR%201=1--"), (user, "/api/me/computers/-1"),
                             (user, "/api/me/computers/abc"), (user, "/api/me/computers/99999999999999999999"),
                             (user, "/api/pc-parts/not-a-part"), (adm, "/api/admin/users/abc"),
                             (adm, "/api/admin/users/-5"), (adm, "/api/admin/hardware/0"), (adm, "/api/admin/software/99999")]:
            with self.subTest(path=path[:60]):
                r = client.get(path)
                self.assertTrue(400 <= r.status < 500, r.status)
                if r.status not in (414, 431):          # "too long" can be answered by the web server itself
                    self.assertTrue(r.is_problem() or r.status == 400, r.text[:200])

    def test_t7_11_script_input_comes_back_as_json_not_html(self):
        """T7-11: script text in a search or ID is never sent back as a web page, and answers say 'don't guess the type'."""
        c = Client()
        for label, r in [("parts search", c.get("/api/components?type=gpu&q=" + urllib.parse.quote(SCRIPT))),
                         ("app name", c.post("/api/recommendations/by-software", {"apps": [SCRIPT]})),
                         ("computer ID", c.get("/api/computers/" + urllib.parse.quote(SCRIPT, safe="")))]:
            with self.subTest(case=label):
                content_type = (r.headers.get("Content-Type") or "").split(";")[0]
                if content_type == "text/html":
                    # only the web server's own generic "400 Bad Request" page (for an encoded "/" in the path),
                    # which never repeats what was sent
                    self.assertEqual(r.status, 400)
                    self.assertNotIn("<script>", r.text)
                else:
                    self.assertEqual(r.headers.get("X-Content-Type-Options"), "nosniff")

    def test_t7_13_sql_injection_does_nothing(self):
        """T7-13: SQL-like text in logins, searches and stored text is treated as plain text."""
        c, adm = Client(), admin()
        for email, password in [("admin@example.ac.uk' --", "x"), ("' OR '1'='1", "' OR '1'='1"),
                                ("admin@example.ac.uk", "' OR '1'='1")]:
            with self.subTest(login=email):
                self.assertEqual(Client().post("/api/auth/login", {"email": email, "password": password}).status, 401)
        self.assertEqual(c.get("/api/components?type=gpu&q=" + urllib.parse.quote("rtx' OR '1'='1")).status, 200)
        self.assertEqual(adm.get("/api/admin/users?q=" + urllib.parse.quote("zzzz%' OR '1'='1")).json()["total"], 0)
        users_before = adm.get("/api/admin/users").json()["total"]
        r = c.post("/api/feedback", {"category": "other", "subject": "Robert'); DROP TABLE app.user_account;--",
                                     "message": "1; DELETE FROM app.feedback WHERE '1'='1"})
        self.assertEqual(r.status, 201)
        self.assertEqual(adm.get("/api/admin/users").json()["total"], users_before)
        brand = c.post("/api/recommendations/by-hardware", {"brands": ["Dell' OR '1'='1"], "limit": 50})
        self.assertIn(brand.status, (200, 400))
        if brand.status == 200:
            self.assertEqual(brand.json(), [])


class SearchFiltersAndLimits(unittest.TestCase):

    def test_t4_11_omitted_null_and_empty_filters_all_mean_no_filter(self):
        """T4-11: by hardware, omitted, null and empty filters give the same results; by software, apps is required."""
        c = Client()
        answers = [c.post("/api/recommendations/by-hardware", body) for body in (
            {"limit": 50},
            {"brands": None, "oses": None, "formFactors": None, "minRamGb": None, "limit": 50},
            {"brands": [], "oses": [], "formFactors": [], "storageTypes": [], "limit": 50})]
        for r in answers:
            self.assertEqual(r.status, 200)
        self.assertTrue(answers[0].json())
        self.assertEqual(answers[0].json(), answers[1].json())
        self.assertEqual(answers[0].json(), answers[2].json())
        for body in ({"apps": None}, {"apps": []}, {}):
            with self.subTest(by_software=body):
                self.assertEqual(c.post("/api/recommendations/by-software", body).status, 400)

    def test_t4_12_result_limits_are_1_to_50(self):
        """T4-12: limit 1 and 50 are honoured; 0 and 51 are refused."""
        c = Client()
        search = lambda limit: c.post("/api/recommendations/by-software", {"apps": ["Microsoft Word"], "limit": limit})
        self.assertEqual(len(search(1).json()), 1)
        fifty = search(50)
        self.assertEqual(fifty.status, 200)
        self.assertTrue(1 < len(fifty.json()) <= 50)
        self.assertEqual(search(0).status, 400)
        self.assertEqual(search(51).status, 400)


if __name__ == "__main__":
    unittest.main()
