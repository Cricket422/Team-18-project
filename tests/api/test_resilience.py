"""Failures and restarts (test plan T7-22, T7-23, T8-20). Run these last: they restart the app and stop the database.

They control the Docker setup in backend/ (docker compose). To point them at another setup, set these to commands:
  API_SQL           runs SQL read from standard input against the app's database (as its owner)
  API_RESTART_APP   restarts the backend
  API_STOP_DB       stops the database
  API_START_DB      starts it again
"""
import os
import pathlib
import shlex
import subprocess
import time
import unittest
import uuid

from client import Client, admin

ROOT = pathlib.Path(__file__).resolve().parents[2]
COMPOSE = "docker compose -f backend/docker-compose.yml"
SQL = os.environ.get("API_SQL", f"{COMPOSE} exec -T db psql -U postgres -d hardware -At -v ON_ERROR_STOP=1")
RESTART_APP = os.environ.get("API_RESTART_APP", f"{COMPOSE} restart app")
STOP_DB = os.environ.get("API_STOP_DB", f"{COMPOSE} stop db")
START_DB = os.environ.get("API_START_DB", f"{COMPOSE} start db")


def run(command, stdin=None):
    done = subprocess.run(shlex.split(command), cwd=ROOT, input=stdin, capture_output=True, text=True, timeout=180)
    if done.returncode != 0:
        raise AssertionError(f"{command} failed: {done.stderr.strip()[:500]}")
    return done.stdout.strip()


def sql(statement):
    return run(SQL, stdin=statement)


def wait_until_up(seconds=180):
    end = time.time() + seconds
    while time.time() < end:
        try:
            if Client().get("/api/applications").status == 200:
                return
        except OSError:
            pass
        time.sleep(2)
    raise AssertionError(f"the app didn't answer within {seconds} s")


FAULTS = """
CREATE TABLE IF NOT EXISTS public.fault_inject (target text);
CREATE OR REPLACE FUNCTION public.fail_audit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN IF EXISTS (SELECT 1 FROM public.fault_inject WHERE target = 'audit:' || NEW.action)
      THEN RAISE EXCEPTION 'injected failure (test)'; END IF; RETURN NEW; END $$;
CREATE OR REPLACE FUNCTION public.fail_part() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN IF EXISTS (SELECT 1 FROM public.fault_inject WHERE target = 'build_part')
      THEN RAISE EXCEPTION 'injected failure (test)'; END IF; RETURN NEW; END $$;
DROP TRIGGER IF EXISTS t_fail_audit ON app.admin_audit_log;
CREATE TRIGGER t_fail_audit BEFORE INSERT ON app.admin_audit_log FOR EACH ROW EXECUTE FUNCTION public.fail_audit();
DROP TRIGGER IF EXISTS t_fail_part ON app.saved_build_part;
CREATE TRIGGER t_fail_part BEFORE INSERT ON app.saved_build_part FOR EACH ROW EXECUTE FUNCTION public.fail_part();
GRANT SELECT ON public.fault_inject TO web_app;
TRUNCATE public.fault_inject;
"""
NO_FAULTS = """
DROP TRIGGER IF EXISTS t_fail_audit ON app.admin_audit_log; DROP TRIGGER IF EXISTS t_fail_part ON app.saved_build_part;
DROP FUNCTION IF EXISTS public.fail_audit(); DROP FUNCTION IF EXISTS public.fail_part();
DROP TABLE IF EXISTS public.fault_inject;
"""


class FailedWrites(unittest.TestCase):
    """T7-22: when a later step of a change fails, nothing from the earlier steps is kept.

    A temporary database trigger (removed afterwards) makes one chosen insert fail, part-way through the change."""

    @classmethod
    def setUpClass(cls):
        sql(FAULTS)
        cls.admin = admin()
        cls.cpu, cls.cpu2 = [p["part"]["partId"] for p in Client().get("/api/pc-parts?type=cpu&limit=2").json()["items"]]
        cls.board = Client().get("/api/pc-parts?type=motherboard&limit=1").json()["items"][0]["part"]["partId"]

    @classmethod
    def tearDownClass(cls):
        sql(NO_FAULTS)

    def fail(self, target):
        sql("TRUNCATE public.fault_inject;" + (f"INSERT INTO public.fault_inject VALUES ('{target}');" if target else ""))

    def tearDown(self):
        self.fail(None)

    def audit_count(self):
        return int(sql("SELECT count(*) FROM app.admin_audit_log"))

    def test_edit_with_an_email_already_taken_changes_nothing(self):
        """T7-22: an admin edit (name, then an email that's taken) is refused as a whole."""
        user = Client().register("Atomic edit before")
        uid = user.me["userId"]
        before, audits = self.admin.get(f"/api/admin/users/{uid}").text, self.audit_count()
        r = self.admin.request("PATCH", f"/api/admin/users/{uid}", {"displayName": "After", "email": "SAM@example.com"})
        self.assertEqual(r.status, 409)
        self.assertEqual(self.admin.get(f"/api/admin/users/{uid}").text, before)
        self.assertEqual(self.audit_count(), audits)

    def test_role_change_whose_audit_entry_fails_changes_nothing(self):
        """T7-22: a role change whose audit-log entry fails leaves the role and logins as they were."""
        user = Client().register("Atomic role")
        uid = user.me["userId"]
        self.fail("audit:role_change")
        self.assertEqual(self.admin.request("PUT", f"/api/admin/users/{uid}/role", {"role": "admin"}).status, 500)
        self.fail(None)
        self.assertEqual(sql(f"SELECT role FROM app.user_account WHERE user_id = {uid}"), "user")
        self.assertEqual(user.get("/api/me").status, 200, "the user's login should not have been ended")

    def test_account_deletion_whose_audit_entry_fails_deletes_nothing(self):
        """T7-22: an account deletion whose final audit-log entry fails deletes nothing."""
        user = Client().register("Atomic delete person")
        uid = user.me["userId"]
        user.post("/api/me/computers", {"computerId": "C063", "nickname": "keep me"})
        user.post("/api/me/builds", {"name": "keep build", "cpu": self.cpu, "motherboard": self.board})
        user.post("/api/feedback", {"category": "other", "subject": "Atomic test", "message": "From Atomic Delete Person"})
        snapshot = lambda: sql(f"""SELECT (SELECT display_name || email || is_active FROM app.user_account WHERE user_id = {uid})
            || (SELECT count(*) FROM app.user_computer WHERE user_id = {uid})
            || (SELECT count(*) FROM app.saved_build WHERE user_id = {uid})
            || (SELECT string_agg(message, '/') FROM app.feedback WHERE user_id = {uid})""")
        before = snapshot()
        self.fail("audit:account_delete")
        self.assertEqual(self.admin.request("DELETE", f"/api/admin/users/{uid}").status, 500)
        self.fail(None)
        self.assertEqual(snapshot(), before)
        self.assertEqual(user.get("/api/me").status, 200)

    def test_new_build_whose_part_fails_leaves_no_build(self):
        """T7-22: saving a new build whose part fails leaves no build and no stray parts."""
        user = Client().register("Atomic build")
        self.fail("build_part")
        self.assertEqual(user.post("/api/me/builds", {"name": "half", "cpu": self.cpu, "motherboard": self.board}).status, 500)
        self.fail(None)
        self.assertEqual(user.get("/api/me/builds").json(), [])
        self.assertEqual(sql("SELECT count(*) FROM app.saved_build_part p LEFT JOIN app.saved_build b USING (build_id) "
                             "WHERE b.build_id IS NULL"), "0")

    def test_build_edit_whose_part_fails_keeps_the_old_build(self):
        """T7-22: a build edit whose new part fails keeps the old name, parts and history."""
        user = Client().register("Atomic build edit")
        build = user.post("/api/me/builds", {"name": "original", "cpu": self.cpu, "motherboard": self.board}).json()["buildId"]
        state = lambda: (user.get(f"/api/me/builds/{build}").text, user.get(f"/api/me/builds/{build}/history").text)
        before = state()
        self.fail("build_part")
        r = user.request("PUT", f"/api/me/builds/{build}", {"name": "renamed", "cpu": self.cpu2, "motherboard": self.board})
        self.assertEqual(r.status, 500)
        self.fail(None)
        self.assertEqual(state(), before)


class Restarts(unittest.TestCase):

    def test_t7_23_saved_data_survives_a_restart(self):
        """T7-23: accounts, saved computers, builds and feedback are still there after the backend restarts."""
        email, password = f"api-check-restart-{uuid.uuid4().hex[:8]}@example.com", "api-check-password"
        c = Client()
        self.assertEqual(c.post("/api/auth/register", {"email": email, "password": password, "displayName": "Restart"}).status, 201)
        cpu = c.get("/api/pc-parts?type=cpu&limit=1").json()["items"][0]["part"]["partId"]
        c.post("/api/me/computers", {"computerId": "C063", "nickname": "before restart"})
        c.post("/api/me/builds", {"name": "before restart", "cpu": cpu})
        c.post("/api/feedback", {"category": "other", "subject": "Before restart", "message": "Still here?"})
        before = [c.get(p).text for p in ("/api/me/computers", "/api/me/builds", "/api/me/feedback")]

        run(RESTART_APP)
        wait_until_up()

        again = Client().login(email, password)        # logins are kept in memory, so log in again
        self.assertEqual([again.get(p).text for p in ("/api/me/computers", "/api/me/builds", "/api/me/feedback")], before)

    def test_t8_20_a_database_outage_fails_fast_and_recovers(self):
        """T8-20: with the database down, requests answer 503 within a few seconds, pages still load, and the backend
        recovers by itself once the database is back."""
        run(STOP_DB)
        try:
            for path in ("/api/applications", "/api/computers/C063"):
                with self.subTest(path=path):
                    started = time.time()
                    r = Client().get(path)
                    self.assertEqual(r.status, 503)
                    self.assertLess(time.time() - started, 10, "should give up after about 5 s (DB_CONNECT_TIMEOUT_MS)")
                    self.assertTrue(r.is_problem(), r.text[:200])
            self.assertEqual(Client().get("/index.html").status, 200)
        finally:
            run(START_DB)
        wait_until_up(120)


if __name__ == "__main__":
    unittest.main()
