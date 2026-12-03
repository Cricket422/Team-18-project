# Testing

How the project is tested: the kinds of test, where each lives, how to run it, and what it proves.

## The kinds of test at a glance

| Kind | What it proves | Where | How to run it | CI check | Status |
|---|---|---|---|---|---|
| **Unit** | One class or rule works on its own | `backend/src/test/java`, marked `@UnitTest`; `backend/pipeline_source/parts/test_build_checks.py` | `mvn test -Dgroups=unit` | Unit tests | In place (about 200 tests) |
| **Integration** | Parts work together: HTTP requests through the controllers, services and DAOs; the SQL against a real PostgreSQL | `backend/src/test/java`, marked `@IntegrationTest` | `mvn test -Dgroups=integration` (Docker needed for the PostgreSQL ones) | Integration tests | In place (about 300 tests) |
| **Regression** | Answers that must not change by accident: fixed bugs, and results agreed with the data pipeline | Tests also marked `@RegressionTest` | `mvn test -Dgroups=regression` | Regression tests | In place (about 50 tests) |
| **Coverage** | How much of the code the unit and integration tests run | JaCoCo, set up in `backend/pom.xml` | `mvn verify`, then open `backend/target/site/jacoco/index.html` | Coverage | In place |
| **Build / smoke** | The app builds, starts with a fresh database, and the basics answer | `tests/smoke/smoke_test.py` | Start the app (`docker compose up -d` in `backend`), then `python tests/smoke/smoke_test.py` | Smoke test, Docker image | In place (8 checks) |
| **API checks** | The running app, from the outside: access rules, bad and hostile input, sessions, CSRF and CORS, the website's files and API calls, failed writes, restarts and a database outage | `tests/api` | Start the app (`docker compose up -d` in `backend`), then in `tests/api`: `python -m unittest -v` | API checks | In place (29 checks) |
| **Security scanning** | No secrets (API keys, passwords, tokens) are committed; libraries and tools are kept up to date | gitleaks with `.gitleaks.toml`; Dependabot with `.github/dependabot.yml` | Secret scan: in CI. Dependabot: GitHub, weekly | Secret scan (and Dependabot's own pull requests) | In place |
| **System** | The finished app works as a whole, as delivered (Docker, full data) | `tests/system` | | | Planned |
| **End-to-end** | A user can complete the main workflows (the ones in the demo) through the website in a real browser, with no script or server errors | `tests/e2e` (Playwright) | Start the app (`docker compose up -d` in `backend`), install the tools once (see `tests/e2e/README.md`), then in `tests/e2e`: `python -m unittest -v` | End-to-end tests (in Chromium, Firefox and WebKit) | In place (54 tests) |
| **Performance** | One user at a time: logins, searches and writes are fast enough (test plan T8-08 to T8-10) | `tests/performance/test_speed.py` | Start the app (`docker compose up -d` in `backend`), then in `tests/performance`: `python -m unittest -v test_speed` | Performance tests | In place (3 tests) |
| **Load** | The app copes with many users at once (test plan T8-12 to T8-19) | `tests/load/locustfile.py` (Locust) | Start the app with Docker, then the command for each test in `tests/load/README.md` | Load tests (T8-14 and T8-17; the rest by hand) | In place |

Run every Java test with `mvn test` in the `backend` folder, or in IntelliJ right-click `backend/src/test/java` and choose **Run 'All Tests'**. To run one kind in IntelliJ, create a JUnit run configuration, set **Test kind** to **Tags**, and enter `unit`, `integration` or `regression`.

## How each test is labelled

Every Java test class carries exactly one of two annotations, from `backend/src/test/java/com/groupproject/hardwareapi/testing`:

- **`@UnitTest`**: no Spring application, database or Docker. Fast, and runs anywhere. Examples: `BuildChecksTest` (each PC compatibility rule), `PartChecksTest` (each CPU/GPU verdict rule), `BuildEditsTest` (working out what changed in a saved build), `RateLimiterTest`, and the `InMemory…DaoTest` classes (each DAO's in-memory version).
- **`@IntegrationTest`**: starts the Spring application or a real PostgreSQL. Examples: every `…EndpointsTest` (HTTP requests through the whole app with MockMvc, checking status codes, JSON and security), `SecurityRulesTest`, and the `Sql…DaoTest` classes (the real SQL in PostgreSQL 16, started in Docker by Testcontainers; skipped when Docker isn't running).

A class or single test that pins down a fixed bug or an agreed answer also carries **`@RegressionTest`**, with a comment saying what it protects.

`TestCategoriesTest` (a unit test) checks every test class has `@UnitTest` or `@IntegrationTest`, and fails naming any that doesn't. That matters because CI runs the two kinds separately: an unlabelled test would never run.

**Rules for new tests:**

1. Put `@UnitTest` or `@IntegrationTest` on the class (`@IntegrationTest` if it uses `@SpringBootTest`, `@Testcontainers` or a database).
2. When you fix a bug, first write a test that fails because of it, then fix it, and mark that test `@RegressionTest` with a comment saying what the bug was.
3. Keep the in-memory and SQL versions of a DAO in step: both run the same `…DaoContractTest`, so a new DAO method needs a contract test, which both then run.

## The regression tests

| Test | What it protects |
|---|---|
| `KnownBuildsTest` | Eleven example PC builds and their expected check results, shared with the Python data pipeline's `test_build_checks.py`, so the Java and Python compatibility rules must agree |
| `CatalogueDaoContractTest` (in memory and in PostgreSQL) | The software-search, hardware-filter and compatibility answers, which were taken from running the group's SQL queries on the sample data |
| `PcBuildUpgradeEndpointsTest`: three tests | A build with only a CPU crashed with a 500 error; "add another of your RAM kit" was offered for DDR4 RAM in a DDR5 board; the same graphics chip was suggested several times |
| `PcBuilderEndpointsTest`: one test | Ryzen 7000/9000 built-in graphics had no benchmark, so apps showed "Can't tell" |
| `SavedBuildDaoContractTest`: one test (in memory and in PostgreSQL) | The changes from one save could come back out of order in PostgreSQL |

## The smoke test

A smoke test answers one question quickly: does the app, as built, basically work? It doesn't test details (the unit and integration tests do that). It catches the failures that break everything at once: the image won't build, the app won't start, the database didn't load, or a setting is wrong.

In CI, the **Smoke test** check builds the Docker image, starts it with a brand new PostgreSQL exactly as the team does (`docker compose up`), and runs `tests/smoke/smoke_test.py` against it from the outside, over HTTP:

| Check | What a failure would mean |
|---|---|
| The app answers (waits up to 5 minutes for the first start) | It didn't start: a crash, a bad setting, or it can't reach the database |
| The website is served (`index.html`, `test.html`) | The website folder or static files aren't being served |
| The software catalogue loaded (at least 50 apps, including Blender) | The database scripts failed or loaded nothing |
| Search by software finds computers | The computer and requirement data, or the main search, is broken |
| Search by hardware finds computers | The hardware filter is broken |
| The PC builder's parts loaded | The PC parts data didn't load |
| Private pages need a login (`/api/me`, `/api/admin/users` give 401) | The security rules aren't switched on |
| Changes need a CSRF token (a POST without one gives 403) | CSRF protection is off |
| The demo admin can log in and open an admin page | Logins, sessions, password hashing or the test data are broken |

The **Docker image** check only publishes the image to `ghcr.io` after the smoke test (and every other check) has passed, so the image the team pulls has been started and checked. If the smoke test fails, the run shows the app's and database's logs.

To run it yourself, start the app (`docker compose up -d` in `backend`, or from IntelliJ), then from the top of the repository: `python tests/smoke/smoke_test.py` (`python3` on a Mac). It takes a few seconds. Give another address to check a different copy, e.g. `python tests/smoke/smoke_test.py http://localhost:8081`. It needs Python 3.9 or later and nothing else.

## The API checks

The **API checks** run the backend test plan's security and resilience tests automatically on every pull request, against the freshly built Docker image with a fresh demo database, the same way the smoke test does. Each check names its test plan ID (for example `T7-14`), so a failure points straight at the plan.

| File | Test plan | What it checks |
|---|---|---|
| `test_access.py` | T7-01 to T7-05, T7-09 | Every `/api/me` and `/api/admin` route needs a login (the route list comes from the app's own `/v3/api-docs`, so new routes are covered automatically); every admin route refuses a regular user; users can't read or change each other's data; role, ID and unknown fields sent by the browser are ignored |
| `test_input.py` | T7-06 to T7-08, T7-10, T7-11, T7-13, T4-11, T4-12 | Unsupported methods, malformed JSON, missing fields and wrong types, bad IDs, script text and SQL-like text are all refused or treated as plain text, never a 500; search filters and result limits |
| `test_sessions.py` | T7-14, T7-15, T7-17 to T7-19, T7-25 | CSRF protection, CORS (only the website's origins), the session cookie's settings, a new session at login, error messages that show nothing internal (and a wrong password looks the same as an unknown email), logout |
| `test_assets.py` | T8-03 | Every image, script, style sheet and font the pages load is served. The server is Linux, so a file name whose capitals differ (like `User.png` for `user.png`) fails here even though it works on a Mac |
| `test_contract.py` | (frontend-backend contract) | Every API path in the website's pages and scripts is a route the backend has, checked against the app's own `/v3/api-docs`, so a renamed or removed route fails here with the file and line that still uses it |
| `test_resilience.py` | T7-22, T7-23, T8-20 | A change whose later step fails keeps nothing (a temporary database trigger makes one insert fail); data survives a restart; a database outage answers 503 within about 5 seconds and the backend recovers by itself |

`test_resilience.py` restarts the app and stops the database, so CI runs it last, as its own step. It uses `docker compose` in `backend` by default; see the top of the file to point it at another setup.

To run them yourself, start the app (`docker compose up -d` in `backend`), then in `tests/api`: `python -m unittest -v test_access test_input test_sessions test_assets test_contract` (`python3` on a Mac), and `python -m unittest -v test_resilience` for the rest. They take under a minute. Like the smoke test they log in as the demo accounts and add test data, so use them on the demo database, not real data. They need Python 3.9 or later and nothing else. Set `API_BASE` to check another address.

## The end-to-end tests

The **end-to-end tests** drive a real browser (Chromium, Firefox or WebKit, Safari's engine, through Playwright) through the website the way a person would: filling in forms, clicking buttons and reading what the page shows. They follow the workflows shown in the demo video, one file per demo section, so a green run means every workflow in the demo works on that version of the site.

| File | Demo section | What it covers |
|---|---|---|
| `test_01_pages.py` | All | Every page opens without errors for a visitor, a user and an admin, and on a phone-sized screen; the header links, the phone menu and the privacy policy link work |
| `test_02_check_hardware.py` | 2. Check my hardware | The PC builder (parts that fit, build checks, what the build can run, the storage note, how to upgrade, switching to Linux), finding a pre-built computer; checking with no parts, saving without logging in |
| `test_03_recommendations.py` | 3. Recommendations | Pre-built computers and a PC to build for chosen apps, search by attributes; no apps picked, apps no computer can run |
| `test_04_accounts.py` | 4. Accounts | Register, log out and in, the account page, adding and removing an app, saving a computer, a build and a wishlist part and removing them, saved builds' verdicts, deactivating and reactivating, deleting an account; wrong passwords |
| `test_05_feedback.py` | 5. Feedback | A user sends feedback, the admin replies and changes its status, the user sees both; internal notes never reach the user; assigning; the GDPR privacy review of feedback from a deleted account; a visitor's feedback; an empty subject |
| `test_06_admin.py` | 6. Admin | Paging through users, changing a role, editing a profile, suspending, resetting a password, deleting a user, adding and approving a computer, editing software and adding a complete new app, finding computers for software, the audit log; ordinary users and visitors kept out |

As well as what each test checks on screen, every test fails if a page throws a script error or the API answers with a server error (5xx), so a broken script is caught even when the page looks fine. They were checked against two real bugs found during the final review: with the account page's old element names put back, the account tests fail, and with the old whole-catalogue storage note put back, the PC builder tests fail.

CI runs them three times, side by side: in Chromium (standing in for Chrome and Edge), Firefox and WebKit (Safari's engine). To run them yourself, start the app (`docker compose up -d` in `backend`), then in `tests/e2e`: `pip install -r requirements.txt` and `python -m playwright install chromium firefox webkit` once, then `python -m unittest -v` (`pip3` and `python3` on a Mac), adding `E2E_BROWSER=firefox` or `E2E_BROWSER=webkit` for the other browsers. They take about two minutes. Like the API checks, they add test data with unique names, so use them on the demo database only; they can be run again and again on it. `HEADED=1` shows the browser window, `E2E_BASE` tests another address, and every test saves a screenshot to `tests/e2e/results/`.

## Performance and load tests

Both run against the freshly built Docker image with a fresh demo database, like the smoke test, as two CI checks:

| CI check | Test plan | What it runs | Passes when |
|---|---|---|---|
| **Performance tests** | T8-08 to T8-10 | `tests/performance/test_speed.py`, one user at a time: 30 logins, 20 rounds of three searches, 20 feedback reports and 20 saved computers | 95% of logins and writes under 2 s and of searches under 500 ms, and the answers and records are right |
| **Load tests** | T8-14, T8-17 | `tests/load/locustfile.py` (Locust): 20 users for 5 minutes, then a spike from 2 to 30 users and back (4 minutes) | No failed requests and 95% of all requests under 2 s (`tests/load/ci_targets.py`) |

The targets are the ones proposed to the team. Each run's figures are printed in the log and on the run's summary page, and the Locust HTML reports are kept as the run's **load-reports** artifact.

GitHub's machines are shared and vary in speed, and Locust runs on the same machine as the app. So in CI these tests are ceilings that catch a real slowdown (a query that runs once per row, a missing index, a long timeout), not measurements to report. The figures for the test plan come from runs on fixed hardware, by hand: the sustained (T8-18) and capacity (T8-19) tests take 30–40 minutes and need fixed hardware, so they aren't in CI at all.

`tests/load/locustfile.py` simulates visitors who each register once, then search for computers, open one, check a PC build, and save and remove a computer, pausing between actions like a person. One simulated admin browses the admin lists. `tests/load/README.md` has the command for each test in the plan and explains how to read the report.

## Security scanning

**Secret scan.** On every pull request and push to `main`, [gitleaks](https://github.com/gitleaks/gitleaks) checks the files as they are and the commits in that change for API keys, passwords and tokens, using its standard rules. CI downloads a pinned version and checks it against its published checksum before running it. `.gitleaks.toml` lists the few lines that look like keys but aren't (for example the alphabet temporary passwords are drawn from); never add a real secret there. If the check finds a real key, removing it in a later commit isn't enough, because it stays in the history: revoke the key with its provider, make a new one, and keep it in an untracked `.env` file. Only each change's own commits are scanned, so a key committed in the past (like the Gemini key in `2d4c8e9`) doesn't fail every run; revoking it is what makes it safe.

**Dependabot.** `.github/dependabot.yml` has GitHub check once a week for newer versions of the backend's Maven libraries, the Java runtime image in `backend/Dockerfile`, Locust, and the actions this workflow uses, and open a pull request for each, so CI tests the update before anyone merges it. Warnings about known vulnerabilities, and pull requests that fix them straight away, also need **Dependabot alerts** and **Dependabot security updates** switched on in the repository's settings (Security), which only the repository's owner can do.

A scan of the Docker image itself (for example with Trivy) was considered and left out for now: the Trivy GitHub Action's release tags were taken over by malware in March 2026, and running a third-party scanner safely would mean pinning it to a reviewed commit.

## Coverage

On every pull request, the **Coverage** check combines the unit and integration runs. Its summary page shows the percentage of lines and branches covered, by package. The run's **coverage-report** artifact has the full report, with every class and line: download it and open `index.html`. Locally, `mvn verify` writes the same kind of report to `backend/target/site/jacoco/index.html`.

**Where it stands** (unit and integration tests together, PostgreSQL included):

| | Before the coverage work | After |
|---|---|---|
| Lines | 97% | 98% |
| Branches | 81% | 85.5% |
| Branches in `service` (the business rules) | 79% | 84% |
| Classes never used by a test | 1 | 0 |

**How the gaps were chosen.** Coverage shows what no test runs, not what matters, so tests were only added where an untested branch is a real behaviour someone could break: rules an admin's hardware entry must pass, what gets skipped when approved entries are exported, when a computer needs a CPU or graphics upgrade and which parts are suggested, a case with its own power supply, a part removed from a saved build, role changes, the rate limiter's memory clean-up, and the error answers when the database is down or something unexpected fails (which must not leak internal details). Each new test checks a result, not just that the code ran.

**What's still not covered, and why:**

- **Branches the sample data can't reach.** The in-memory parts sample has 69 parts, so some explanations in the PC build upgrade and suggested build services (for example "no RAM kit fits this board" or "no case fits these parts") never happen with it. They're reached with the full data the Docker image loads.
- **Paths that can't happen through the API.** For example, a suggested PC build for an app that only runs on Apple silicon: `macOS` isn't allowed for a PC build, so the request is refused before that branch.
- **Defensive code.** Null checks inside one-line helpers (`cores == null ? 0 : cores`), "can't happen" error handlers for reading stored JSON, and the `main` method. Testing these would raise the numbers without making anything safer.

## In CI

`.github/workflows/ci.yml` runs every check on every pull request and every push to `main`. A pull request lists them by name: **Unit tests**, **Integration tests**, **Regression tests**, **Coverage**, **Smoke test**, **API checks**, **End-to-end tests**, **Performance tests**, **Load tests** and **Docker image**. If a Java test fails, the run's artifacts include that kind's test reports. A pull request should only be merged when every check is green; protecting `main` on GitHub enforces this.

## What each feature is tested by

`InMemory…`/`Sql…` means the shared DAO contract test, run as a unit test (in memory) and as an integration test (PostgreSQL).

| Feature | Unit tests | Integration tests |
|---|---|---|
| Computers for chosen software | `InMemoryCatalogueDaoTest` | `SqlCatalogueDaoTest`, `ApiEndpointsTest` |
| Hardware filters | `InMemoryHardwareFilterTest` | `SqlHardwareFilterTest`, `HardwareFilterEndpointsTest` |
| One computer: details, apps, compatibility | `InMemoryCatalogueDaoTest` | `SqlCatalogueDaoTest`, `ApiEndpointsTest` |
| Upgrades for a computer | `UpgradeRulesTest`, `UpgradeServiceTest` | `ComponentEndpointsTest` |
| CPUs and GPUs: search and software check | `PartChecksTest`, `InMemoryComponentDaoTest` | `SqlComponentDaoTest`, `ComponentEndpointsTest` |
| Accounts and logging in | `InMemoryUserDaoTest` | `SqlUserDaoTest`, `AuthEndpointsTest`, `AccountEndpointsTest`, `SecurityRulesTest` |
| My computers and apps | `UpgradeAdjustmentsTest`, `InMemorySavedItemsDaoTest` | `SqlSavedItemsDaoTest`, `SavedItemsEndpointsTest` |
| Feedback | `RateLimiterTest`, `InMemoryFeedbackDaoTest` | `SqlFeedbackDaoTest`, `FeedbackEndpointsTest`, `FeedbackRateLimitTest` |
| Admin: feedback queue | | `AdminFeedbackEndpointsTest` |
| Admin: users and audit log | `InMemoryAuditDaoTest`, `InMemoryUserDaoTest` | `SqlAuditDaoTest`, `AdminUserEndpointsTest` |
| Admin: adding hardware | `InMemorySubmissionDaoTest` | `HardwareEntryValidatorTest`, `SqlSubmissionDaoTest`, `AdminHardwareEndpointsTest` |
| Admin: adding and editing software | `InMemorySoftwareSubmissionDaoTest`, `SoftwareTextTest` | `SoftwareEntryValidatorTest`, `SqlSoftwareSubmissionDaoTest`, `AdminSoftwareEndpointsTest` |
| PC builder: parts and build check | `BuildChecksTest`, `KnownBuildsTest`, `InMemoryPcPartDaoTest` | `SqlPcPartDaoTest`, `PcBuilderEndpointsTest` |
| What a build can run | `BuildSoftwareChecksTest` | `PcBuilderEndpointsTest` |
| Suggested PC builds | `BuildRecommendationRulesTest` | `PcBuildRecommendationEndpointsTest` |
| Upgrades for a build | | `PcBuildUpgradeEndpointsTest` |
| Saved PC builds and history | `BuildEditsTest`, `InMemorySavedBuildDaoTest` | `SqlSavedBuildDaoTest`, `SavedBuildEndpointsTest` |
| Wishlist | `InMemoryWishlistDaoTest` | `SqlWishlistDaoTest`, `WishlistEndpointsTest` |
| Deactivating and deleting accounts (UK GDPR) | `AccountErasureTest`, `PersonalDetailsRedactorTest`, the `InMemory…DaoTest` classes | `AccountDeletionEndpointsTest`, the `Sql…DaoTest` classes |

The end-to-end tests then check the same features through the website itself; *The end-to-end tests* above lists which file covers which.

## Limitations

- **The end-to-end tests use browser engines, not the real browsers on every device.** WebKit is Safari's engine but not Safari itself, and the phone check uses a phone-sized screen in a desktop engine, not a real phone. They show the workflows work; they don't check how the pages look, apart from the phone menu.
- **The PostgreSQL integration tests need Docker.** Without it they're skipped, not failed (they always run in CI).
- **The Python pipeline's known-build tests need the downloaded BuildCores data,** which isn't in the repository, so they're skipped in CI. The same builds are checked on the Java side by `KnownBuildsTest`, which uses the parts sample in the repository.
- **Performance and load tests (planned) will run on a GitHub machine or a laptop,** not a production server, so their numbers show relative behaviour (how response times change as load grows), not real-world capacity.
