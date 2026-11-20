"""Spike test (T8-17): add this file after locustfile.py, e.g.
    locust -f tests/load/locustfile.py,tests/load/spike.py --host http://localhost:8080 --headless --html results/T8-17.html

2 users for 1 minute, a sudden jump to 30 users for 1 minute, then back to 2 for 2 minutes to see whether the site
recovers (response times return to the first minute's level, no lasting errors).
"""
from locust import LoadTestShape


class SpikeShape(LoadTestShape):
    stages = [(60, 2, 2), (120, 30, 30), (240, 2, 30)]   # (until second, users, users added/removed per second)

    def tick(self):
        t = self.get_run_time()
        for until, users, rate in self.stages:
            if t < until:
                return users, rate
        return None                                       # stop
