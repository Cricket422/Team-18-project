# Performance tests

Speed baselines with one user at a time (test plan T8-08 to T8-10): 30 logins, 20 rounds of three searches, and 20
feedback reports and saved computers, each checked against the proposed targets (95% of logins and writes under 2 s,
searches under 500 ms) and for the right answers. CI runs them on every pull request (the **Performance tests**
check); see *Performance and load tests* in [TESTING.md](../../TESTING.md).

```sh
cd backend && docker compose up -d && cd ../tests/performance
python3 -m unittest -v test_speed
```

Python 3.9 or later, nothing to install (it uses `tests/api/client.py`). `API_BASE` sets the app's address;
`PERF_TARGET_SCALE` multiplies every target (e.g. `0.5` to check against half). It adds test accounts, feedback and
saved computers, so run it against the demo database only.
