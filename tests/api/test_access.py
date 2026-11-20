"""Who can call what, and whose data they can reach (test plan Part 07: T7-01 to T7-05, T7-09)."""
import unittest
import uuid

from client import Client, admin, fill, routes, TEST_PASSWORD


def a_cpu(client):
    return client.get("/api/pc-parts?type=cpu&limit=1").json()["items"][0]["part"]["partId"]


class AccessControl(unittest.TestCase):

    def test_t7_01_every_protected_route_needs_a_login(self):
        """T7-01: every /api/me and /api/admin route (read or write) answers 401 without a login."""
        anonymous = Client()
        protected = [(m, p) for m, p in routes() if p.startswith(("/api/me", "/api/admin"))]
        self.assertGreater(len(protected), 40, "the route list looks incomplete")
        for method, path in protected:
            with self.subTest(route=f"{method} {path}"):
                r = anonymous.request(method, fill(path), None if method == "GET" else {})
                self.assertEqual(r.status, 401)
                self.assertTrue(r.is_problem(), r.text[:200])

    def test_t7_02_a_regular_user_can_not_use_any_admin_route(self):
        """T7-02: every /api/admin route answers 403 to a logged-in regular user, and the target is unchanged."""
        user = Client().register()
        adm = admin()
        before = adm.get("/api/admin/users/3").json()                # Priya, a demo user
        for method, path in [(m, p) for m, p in routes() if p.startswith("/api/admin")]:
            with self.subTest(route=f"{method} {path}"):
                r = user.request(method, fill(path).replace("/users/1", "/users/3"), None if method == "GET" else {})
                self.assertEqual(r.status, 403)
        self.assertEqual(adm.get("/api/admin/users/3").json(), before)

    def _user_a(self):
        a = Client().register("User A")
        cpu = a_cpu(a)
        computer = a.post("/api/me/computers", {"computerId": "C063", "nickname": "A's PC"}).json()
        build = a.post("/api/me/builds", {"name": "A's build", "cpu": cpu}).json()
        wish = a.post("/api/me/wishlist", {"partId": cpu, "note": "A's note"}).json()
        feedback = a.post("/api/feedback", {"category": "suggestion", "subject": "A's feedback",
                                            "message": "private to A"}).json()
        return a, computer["userComputerId"], build["buildId"], wish["itemId"], feedback["feedbackId"]

    def test_t7_03_users_can_not_read_each_others_data(self):
        """T7-03: user B gets 404 for user A's saved computer, build, build history and feedback, and sees none of it."""
        a, computer, build, wish, feedback = self._user_a()
        b = Client().register("User B")
        for path in (f"/api/me/computers/{computer}", f"/api/me/builds/{build}", f"/api/me/builds/{build}/history",
                     f"/api/me/feedback/{feedback}"):
            with self.subTest(path=path):
                r = b.get(path)
                self.assertEqual(r.status, 404)
                self.assertNotIn("A's", r.text)
        for path in ("/api/me/computers", "/api/me/builds", "/api/me/wishlist", "/api/me/feedback"):
            with self.subTest(list=path):
                text = b.get(path).text
                self.assertNotIn("A's", text)
                self.assertNotIn("private to A", text)

    def test_t7_04_users_can_not_change_each_others_data(self):
        """T7-04: user B can't rename, make primary or delete A's computer, build or wishlist item."""
        a, computer, build, wish, _ = self._user_a()
        b = Client().register("User B")
        for method, path, body in [("PUT", f"/api/me/computers/{computer}", {"nickname": "hacked"}),
                                   ("POST", f"/api/me/computers/{computer}/primary", None),
                                   ("DELETE", f"/api/me/computers/{computer}", None),
                                   ("PUT", f"/api/me/builds/{build}", {"name": "hacked"}),
                                   ("DELETE", f"/api/me/builds/{build}", None),
                                   ("PATCH", f"/api/me/wishlist/{wish}", {"note": "hacked"}),
                                   ("DELETE", f"/api/me/wishlist/{wish}", None)]:
            with self.subTest(change=f"{method} {path}"):
                self.assertNotIn(b.request(method, path, body).status, (200, 201, 204))
        self.assertEqual(a.get(f"/api/me/computers/{computer}").json()["nickname"], "A's PC")
        self.assertEqual(a.get(f"/api/me/builds/{build}").json()["name"], "A's build")
        self.assertIn("A's note", a.get("/api/me/wishlist").text)

    def test_t7_05_a_user_can_not_give_themselves_a_role(self):
        """T7-05: role and ID fields sent by the browser are ignored; the account stays a regular user."""
        c = Client()
        r = c.post("/api/auth/register", {"email": f"api-check-role-{uuid.uuid4().hex[:8]}@example.com",
                                          "password": TEST_PASSWORD, "displayName": "Role test",
                                          "role": "admin", "userId": 1, "mustChangePassword": False})
        self.assertEqual(r.status, 201)
        self.assertEqual(r.json()["role"], "user")
        c.request("PATCH", "/api/me", {"displayName": "Role test 2", "role": "admin", "email": "admin@example.ac.uk"})
        me = c.get("/api/me").json()
        self.assertEqual(me["role"], "user")
        self.assertNotEqual(me["email"], "admin@example.ac.uk")
        self.assertEqual(c.get("/api/admin/users").status, 403)

    def test_t7_09_unknown_fields_change_nothing_protected(self):
        """T7-09: extra fields (isAdmin, userId, another owner's email) are ignored."""
        c = Client()
        email = f"api-check-unknown-{uuid.uuid4().hex[:8]}@example.com"
        r = c.post("/api/auth/register", {"email": email, "password": TEST_PASSWORD, "displayName": "Unknown fields",
                                          "isAdmin": True, "verified": True, "favouriteColour": "blue"})
        self.assertEqual(r.status, 201)
        self.assertEqual(r.json()["role"], "user")
        c.request("PATCH", "/api/me", {"displayName": "Still me", "email": "changed@example.com"})
        self.assertEqual(c.get("/api/me").json()["email"], email)
        c.post("/api/me/computers", {"computerId": "C063", "userId": 1, "ownerEmail": "admin@example.ac.uk"})
        self.assertEqual(len(c.get("/api/me/computers").json()), 1)            # saved to the caller's own account


if __name__ == "__main__":
    unittest.main()
