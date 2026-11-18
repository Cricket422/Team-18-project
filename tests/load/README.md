# Load tests (Locust)

These cover test plan Part 08, T8-12 to T8-19. `locustfile.py` simulates visitors who each register once and then browse apps, search for computers that run them, open a computer, check a PC build, and save and remove a computer. One simulated admin browses the user, feedback, audit and hardware lists. Everyone pauses 1–5 seconds between actions, like a person reading the page.

## Set up (once)

```
pip install -r tests/load/requirements.txt
locust --version
```

Run the tests against the Docker stack, so the real database is part of the test. In the `backend` folder:

```
docker compose down -v          # start from the example data
docker compose up -d --build
```

Leave it a minute to start, and check http://localhost:8080 opens.

## Run a test

Every command below runs from the repository root. Each one prints a summary when it finishes and saves an HTML report (charts of response times, users and failures) and CSV files into `results/`. Make the folder first with `mkdir -p results`.

| Test | Command |
|---|---|
| **T8-12** one user | `locust -f tests/load/locustfile.py WebsiteUser --host http://localhost:8080 --headless -u 1 -r 1 -t 5m --html results/T8-12.html --csv results/T8-12` |
| **T8-13** 10 users | `locust -f tests/load/locustfile.py --host http://localhost:8080 --headless -u 10 -r 2 -t 5m --html results/T8-13.html --csv results/T8-13` |
| **T8-14** 20 users | `locust -f tests/load/locustfile.py --host http://localhost:8080 --headless -u 20 -r 2 -t 5m --html results/T8-14.html --csv results/T8-14` |
| **T8-15** mixed read/write | The same as T8-13 or T8-14: every visitor already saves and removes computers between searches. Use the T8-14 report, looking at the `[save]` and `[remove]` rows. |
| **T8-16** large catalogue | Not run: the catalogue is fixed at its real size. See the test plan note. |
| **T8-17** spike | `locust -f tests/load/locustfile.py,tests/load/spike.py --host http://localhost:8080 --headless --html results/T8-17.html --csv results/T8-17` (4 minutes: 2 users, then 30, then back to 2) |
| **T8-18** sustained | `locust -f tests/load/locustfile.py --host http://localhost:8080 --headless -u 10 -r 2 -t 30m --html results/T8-18.html --csv results/T8-18` |
| **T8-19** capacity (optional) | `locust -f tests/load/locustfile.py,tests/load/stepup.py --host http://localhost:8080 --headless --html results/T8-19.html --csv results/T8-19` (adds 5 users a minute, up to 60) |

`-u` is the number of users, `-r` how many are added per second, and `-t` how long it runs. T8-12 names `WebsiteUser` so the single user is a visitor rather than the admin. For the others, one of the users is always the admin.

To watch a test live instead, leave out `--headless` and the options after it, then open http://localhost:8089.

## Reading the results

In the HTML report (or `results/T8-xx_stats.csv`), for each request and the **Aggregated** row:

- **Failures** should be 0. Any failure is a defect: the report's Failures tab says which request and why.
- **95%ile (ms)**: 95% of requests were faster than this. Compare it with the target the team agreed (for example, under 1000 ms).
- **Requests/s**: how much work the site handled.

Record the numbers, pass or fail against the target, and the commit you tested in the test plan. Attach the HTML report as evidence.

## Things to know

- **Agree the targets before running**, or nothing can pass or fail.
- **Everything runs on one laptop**, Locust and the site alike, so the numbers are a rough guide to how the site behaves, not what a real server would do. Say so with the results, and close other heavy programs while testing.
- **Logging in is slow on purpose** (passwords are hashed with bcrypt). Each simulated user logs in once at the start, so the tests measure the site, not the password hashing. Expect the register and login rows to be the slowest.
- **Test accounts pile up**: each run creates one account per visitor (`load-…@example.com`). Run `docker compose down -v` (in `backend`) afterwards to reset the database.
- **Feedback isn't included**, because it's rate-limited: one user sending lots of feedback is refused by design.
- The admin login defaults to the demo admin. If you changed its password, set `LOAD_ADMIN_EMAIL` and `LOAD_ADMIN_PASSWORD` before running.
