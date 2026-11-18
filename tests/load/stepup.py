"""Capacity test (T8-19, optional): add this file after locustfile.py, e.g.
    locust -f tests/load/locustfile.py,tests/load/stepup.py --host http://localhost:8080 --headless --html results/T8-19.html

Adds users in steps and stops after the largest. Look at the report for the point where response times pass the
agreed target or errors start: that's the capacity on this machine. Stop early (Ctrl+C) if the laptop struggles.

By default it adds 20 users every minute, up to 200 (10 minutes). Change that with environment variables, e.g.
    STEP_USERS=10 MAX_USERS=100 locust -f tests/load/locustfile.py,tests/load/stepup.py ...
    STEP_USERS     users added at each step (default 20)
    STEP_SECONDS   how long each step lasts, in seconds (default 60)
    MAX_USERS      the last step (default 200)
    SPAWN_RATE     users started per second within a step (default 5; new users register, which is slow on purpose)
"""
import os

from locust import LoadTestShape


class StepUpShape(LoadTestShape):
    step_users = int(os.environ.get("STEP_USERS", 20))
    step_seconds = int(os.environ.get("STEP_SECONDS", 60))
    max_users = int(os.environ.get("MAX_USERS", 200))
    spawn_rate = float(os.environ.get("SPAWN_RATE", 5))

    def tick(self):
        step = int(self.get_run_time() // self.step_seconds) + 1
        users = step * self.step_users
        if users > self.max_users:
            return None                                   # stop
        return users, self.spawn_rate
