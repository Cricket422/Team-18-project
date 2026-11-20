"""Pass/fail targets for a load test run, used in CI (add it to -f, e.g. -f tests/load/locustfile.py,tests/load/ci_targets.py).

Locust already ends with exit code 1 if any request failed. This adds the proposed response time target: the run
fails if the 95th percentile of all requests is over LOAD_MAX_P95_MS (default 2000 ms). The figures are also added
to the CI run's summary page when GITHUB_STEP_SUMMARY is set.
"""
import logging
import os

from locust import events

MAX_P95_MS = float(os.environ.get("LOAD_MAX_P95_MS", "2000"))


@events.quitting.add_listener
def _check_targets(environment, **kwargs):
    total = environment.stats.total
    p95 = total.get_response_time_percentile(0.95) or 0
    passed = total.num_failures == 0 and p95 <= MAX_P95_MS
    line = (f"{total.num_requests} requests, {total.num_failures} failures, median "
            f"{total.get_response_time_percentile(0.5) or 0:.0f} ms, 95th percentile {p95:.0f} ms, "
            f"{total.total_rps:.1f} requests/s (target: no failures, 95% under {MAX_P95_MS:.0f} ms)")
    logging.info("Load test: %s", line)
    if p95 > MAX_P95_MS:
        logging.error("Load test failed: 95th percentile %.0f ms is over %.0f ms", p95, MAX_P95_MS)
        environment.process_exit_code = 1
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        name = os.environ.get("LOAD_TEST_NAME", "Load test")
        with open(summary, "a", encoding="utf-8") as out:
            out.write(f"### {name}: {'passed' if passed else 'FAILED'}\n\n{line}\n\n")
