"""Load tests for the website's backend (test plan Part 08, T8-12 to T8-19).

Each simulated visitor registers its own account once, then repeatedly does what a real visitor does: browses the
apps, searches for computers that run them, opens a computer, checks a PC build, and saves and removes a computer.
One simulated admin browses the user, feedback and audit lists. Between actions each one pauses 1-5 seconds, like a
person reading the page.

Run it against the Docker stack (docker compose up -d), not the in-memory profile, so the database is included.
Commands for each test are in tests/load/README.md. For example, 10 users for 5 minutes with an HTML report:

    locust -f tests/load/locustfile.py --host http://localhost:8080 --headless \
           --users 10 --spawn-rate 2 --run-time 5m --html results/T8-13.html --csv results/T8-13

Afterwards, docker compose down -v removes the test accounts (it resets the database to the example data).
"""
import os
import random
import uuid

from locust import HttpUser, between, task

PASSWORD = "load-test-password"          # for the accounts this script creates; not a real secret
ADMIN_EMAIL = os.environ.get("LOAD_ADMIN_EMAIL", "admin@example.ac.uk")      # the demo admin in 06_test_data.sql
ADMIN_PASSWORD = os.environ.get("LOAD_ADMIN_PASSWORD", "demo-password")
PART_SEARCHES = [("rtx 3060", "gpu"), ("rx 6600", "gpu"), ("i5 8500", "cpu"), ("ryzen 5 3600", "cpu"), ("i7", "cpu")]


class Shared:
    """Catalogue data every simulated user picks from; fetched once by the first user, then reused."""
    app_names = []
    cpu_ids = []
    motherboard_ids = []


def csrf_header(user):
    """The anti-forgery token the backend expects on every change (its cookie is set by GET /api/auth/csrf)."""
    return {"X-XSRF-TOKEN": user.client.cookies.get("XSRF-TOKEN", "")}


def load_catalogue(user):
    if not Shared.app_names:
        apps = user.client.get("/api/applications", name="/api/applications").json()
        Shared.app_names = [a["appName"] for a in apps]
    if not Shared.cpu_ids:
        cpus = user.client.get("/api/pc-parts?type=cpu&limit=50", name="/api/pc-parts?type=[type]").json()
        Shared.cpu_ids = [i["part"]["partId"] for i in cpus["items"]]
        boards = user.client.get("/api/pc-parts?type=motherboard&limit=50", name="/api/pc-parts?type=[type]").json()
        Shared.motherboard_ids = [i["part"]["partId"] for i in boards["items"]]


class WebsiteUser(HttpUser):
    """A logged-in visitor looking for a computer for their apps."""
    weight = 9
    wait_time = between(1, 5)

    def on_start(self):
        # Register once (which also logs in). Logging in is slow on purpose (bcrypt), so it isn't repeated.
        self.client.get("/api/auth/csrf", name="/api/auth/csrf")
        email = f"load-{uuid.uuid4().hex[:12]}@example.com"
        self.client.post("/api/auth/register", name="/api/auth/register", headers=csrf_header(self),
                         json={"email": email, "password": PASSWORD, "displayName": "Load test user"})
        load_catalogue(self)
        self.computer_ids = []

    @task(2)
    def browse_apps(self):
        self.client.get("/api/applications", name="/api/applications")

    @task(4)
    def search_by_software(self):
        apps = random.sample(Shared.app_names, k=random.randint(1, 3))
        response = self.client.post("/api/recommendations/by-software", name="/api/recommendations/by-software",
                                    json={"apps": apps, "limit": 10})
        if response.ok:
            found = [c["computerId"] for c in response.json()]
            if found:
                self.computer_ids = found

    @task(2)
    def open_computer(self):
        if self.computer_ids:
            self.client.get(f"/api/computers/{random.choice(self.computer_ids)}", name="/api/computers/[id]")

    @task(1)
    def check_one_app(self):
        if self.computer_ids:
            self.client.get(f"/api/computers/{random.choice(self.computer_ids)}/compatibility",
                            params={"app": random.choice(Shared.app_names)}, name="/api/computers/[id]/compatibility")

    @task(1)
    def find_part(self):
        q, kind = random.choice(PART_SEARCHES)
        self.client.get("/api/components", params={"q": q, "type": kind, "limit": 10}, name="/api/components")

    @task(2)
    def check_build(self):
        if Shared.cpu_ids and Shared.motherboard_ids:
            self.client.post("/api/pc-builds/check", name="/api/pc-builds/check",
                             json={"cpu": random.choice(Shared.cpu_ids),
                                   "motherboard": random.choice(Shared.motherboard_ids)})

    @task(1)
    def view_saved_computers(self):
        self.client.get("/api/me/computers", name="/api/me/computers")

    @task(1)
    def save_and_remove_computer(self):
        # A write: save a computer, then remove it again (each account can save at most 20)
        if not self.computer_ids:
            return
        response = self.client.post("/api/me/computers", name="/api/me/computers [save]", headers=csrf_header(self),
                                    json={"computerId": random.choice(self.computer_ids), "nickname": "Load test"})
        if response.status_code == 201:
            saved_id = response.json()["userComputerId"]
            self.client.delete(f"/api/me/computers/{saved_id}", name="/api/me/computers/[id] [remove]",
                               headers=csrf_header(self))


class AdminUser(HttpUser):
    """One admin working through the admin pages."""
    fixed_count = 1
    wait_time = between(2, 6)

    def on_start(self):
        self.client.get("/api/auth/csrf", name="/api/auth/csrf")
        self.client.post("/api/auth/login", name="/api/auth/login", headers=csrf_header(self),
                         json={"email": ADMIN_EMAIL, "password": ADMIN_PASSWORD})

    @task(3)
    def list_users(self):
        self.client.get("/api/admin/users", name="/api/admin/users")

    @task(2)
    def list_feedback(self):
        self.client.get("/api/admin/feedback", name="/api/admin/feedback")

    @task(1)
    def audit_log(self):
        self.client.get("/api/admin/audit", name="/api/admin/audit")

    @task(1)
    def hardware_submissions(self):
        self.client.get("/api/admin/hardware", name="/api/admin/hardware")
