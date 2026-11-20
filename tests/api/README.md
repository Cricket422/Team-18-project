# API checks

The backend test plan's security, input and resilience tests, run from the outside against a running app. CI runs
them on every pull request (the **API checks** check); see *The API checks* in [TESTING.md](../../TESTING.md) for what
each file covers.

```sh
cd backend && docker compose up -d && cd ../tests/api
python3 -m unittest -v test_access test_input test_sessions test_assets
python3 -m unittest -v test_resilience        # restarts the app and stops the database, so run it last
```

Python 3.9 or later, nothing to install. `API_BASE` sets the app's address (default `http://localhost:8080`).
They use the demo accounts and add test data, so run them against the demo database only.
