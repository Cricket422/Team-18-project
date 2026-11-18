"""Capacity test (T8-19, optional): add this file after locustfile.py, e.g.
    locust -f tests/load/locustfile.py,tests/load/stepup.py --host http://localhost:8080 --headless --html results/T8-19.html

Adds 5 users every minute, up to 60, then stops. Look at the report for the point where response times pass the
agreed target or errors start: that's the capacity on this machine. Stop early (Ctrl+C) if the laptop struggles.
"""
from locust import LoadTestShape


class StepUpShape(LoadTestShape):
    step_users, step_seconds, max_users = 5, 60, 60

    def tick(self):
        step = int(self.get_run_time() // self.step_seconds) + 1
        users = step * self.step_users
        if users > self.max_users:
            return None                                   # stop
        return users, self.step_users
