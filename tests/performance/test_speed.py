"""Speed baselines with one user at a time (test plan T8-08 to T8-10).

Each test repeats a request, times every answer, and checks the 95th percentile against the proposed targets
(T8-08 and T8-10: 2 s; T8-09: 500 ms for one user). Response times on a shared machine like CI's vary a lot, so these
are ceilings that catch a real slowdown (a query that runs once per row, a missing index, a long timeout), not
measurements to report: those come from the load test runs on fixed hardware (tests/load).

Run against the Docker stack (docker compose up -d in backend). Standard library only; uses tests/api/client.py.
The address comes from API_BASE (default http://localhost:8080); PERF_TARGET_SCALE multiplies every target.
"""
import os
import pathlib
import statistics
import sys
import time
import unittest
import uuid

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "api"))
from client import Client, admin, TEST_PASSWORD  # noqa: E402

SCALE = float(os.environ.get("PERF_TARGET_SCALE", "1"))


def timed(call):
    started = time.perf_counter()
    response = call()
    return (time.perf_counter() - started) * 1000, response


def p95(times):
    ordered = sorted(times)
    return ordered[max(0, round(0.95 * len(ordered)) - 1)]


class Speed(unittest.TestCase):

    def check(self, label, times, target_ms):
        target = target_ms * SCALE
        print(f"\n  {label}: {len(times)} requests, median {statistics.median(times):.0f} ms, "
              f"95th percentile {p95(times):.0f} ms, slowest {max(times):.0f} ms (target: 95% under {target:.0f} ms)")
        self.assertLess(p95(times), target, f"{label}: 95th percentile over {target:.0f} ms")

    def test_t8_08_login(self):
        """T8-08: 30 logins with 5 accounts, a few a second; 95% within 2 s (each checks the password with bcrypt)."""
        accounts = []
        for _ in range(5):
            c = Client().register("Speed login")
            accounts.append(c.email)
        times = []
        for i in range(30):
            ms, r = timed(lambda: Client().post("/api/auth/login", {"email": accounts[i % 5], "password": TEST_PASSWORD}))
            self.assertEqual(r.status, 200)
            times.append(ms)
            time.sleep(0.3)
        self.check("login", times, 2000)

    def test_t8_09_searches(self):
        """T8-09: 20 rounds of three fixed searches; 95% within 500 ms each, and the answers are right."""
        c = Client()
        searches = {
            "by hardware (match)": ({"brands": ["Dell"], "formFactors": ["laptop"], "minRamGb": 16, "limit": 50},
                                    "/api/recommendations/by-hardware"),
            "by hardware (no match)": ({"minRamGb": 1024, "limit": 50}, "/api/recommendations/by-hardware"),
            "by software": ({"apps": ["Blender", "Microsoft Word"], "limit": 5}, "/api/recommendations/by-software"),
        }
        times = {label: [] for label in searches}
        answers = {}
        for _ in range(20):
            for label, (body, path) in searches.items():
                ms, r = timed(lambda: c.post(path, body))
                self.assertEqual(r.status, 200)
                times[label].append(ms)
                answers[label] = r.json()
        for label in searches:
            self.check(label, times[label], 500)
        self.assertTrue(answers["by hardware (match)"])
        self.assertTrue(all(x["brand"] == "Dell" and x["formFactor"] == "laptop" for x in answers["by hardware (match)"]))
        self.assertEqual(answers["by hardware (no match)"], [])
        self.assertTrue(answers["by software"])

    def test_t8_10_writes(self):
        """T8-10: 20 feedback reports and 20 saved computers; 95% within 2 s, and exactly those records are created."""
        computers = [x["computerId"] for x in Client().post("/api/recommendations/by-hardware", {"limit": 50}).json()][:20]
        self.assertEqual(len(computers), 20)
        senders = [Client().register("Speed feedback"), Client().register("Speed feedback")]   # 10 reports an hour each
        saver = Client().register("Speed saves")
        run = uuid.uuid4().hex[:8]
        feedback_times, save_times = [], []
        for i in range(20):
            ms, r = timed(lambda: senders[i % 2].post("/api/feedback", {
                "category": "suggestion", "subject": f"Speed test {run}", "message": f"Report {i} of 20"}))
            self.assertEqual(r.status, 201)      # each message differs, so none counts as a repeat
            feedback_times.append(ms)
            ms, r = timed(lambda: saver.post("/api/me/computers", {"computerId": computers[i]}))
            self.assertEqual(r.status, 201)
            save_times.append(ms)
        self.check("send feedback", feedback_times, 2000)
        self.check("save a computer", save_times, 2000)
        self.assertEqual(sum(len(s.get("/api/me/feedback").json()) for s in senders), 20)
        self.assertEqual(sorted(x["computerId"] for x in saver.get("/api/me/computers").json()), sorted(computers))
        self.assertEqual(admin().get(f"/api/admin/feedback?status=all&limit=100").text.count(f"Speed test {run}"), 20)


if __name__ == "__main__":
    unittest.main()
