# Recompute (Team 18)

Recompute helps people buy less and reuse more. It checks whether a computer someone already owns can run the software they need, suggests the smallest upgrade if it can't, and points to refurbished and second-hand options before new ones. It also has a PC builder, user accounts with saved computers, apps, builds and a wishlist, a feedback system, and an admin area.

The project has three parts:

| Folder | What it is |
|---|---|
| `website/` | The frontend: HTML, CSS and JavaScript pages (Bootstrap) |
| `backend/` | The Java Spring Boot REST API, which also serves the website, plus the PostgreSQL database set-up and sample data (`backend/docker/initdb/`) |
| `tests/` | Smoke, API, performance and load tests that run against the running app |

The quickest way to run everything is with Docker, which works the same on Windows, macOS and Linux and needs nothing else installed.

## 1. Prerequisites

**Required**

| Software | Version | Notes |
|---|---|---|
| [Docker Desktop](https://www.docker.com/products/docker-desktop/) (Windows, macOS) or Docker Engine with the Compose plugin (Linux) | Docker Desktop 4.x, or Docker Engine 23+ with Compose v2 | Runs the database and the backend. On Windows, the installer sets up WSL 2, which Docker needs. On macOS, choose the Apple Silicon or Intel download to match your Mac. |
| A web browser | Any current version of Chrome, Edge, Firefox or Safari | |
| About 2 GB of free disk space and an internet connection | | For the Docker images and the Java libraries on the first start |

**Optional**

| Software | Version | Needed for |
|---|---|---|
| [Git](https://git-scm.com/downloads) | Any recent version | Cloning the repository (or download it as a ZIP instead) |
| Java (JDK) | 17 or newer | Running the backend without Docker, or running the Java tests |
| [Maven](https://maven.apache.org/download.cgi) | 3.9 or newer | The same as Java (IntelliJ IDEA includes its own Maven) |
| Python | 3.9 or newer | Running the smoke, API and performance tests in `tests/` |

You don't need to install PostgreSQL: Docker runs PostgreSQL 16 for you.

## 2. Get the code

Either clone the repository:

```sh
git clone https://github.com/Cricket422/Team-18-project.git
```

or download it from GitHub (**Code → Download ZIP**) and unzip it.

## 3. Start the application (Docker, recommended)

1. **Start Docker.** Open Docker Desktop and wait until it says it's running. On Linux, make sure the Docker service is running (`sudo systemctl start docker`).
2. **Open a terminal in the project's `backend` folder.**
   - **Windows:** in File Explorer, open the `backend` folder, right-click an empty space and choose **Open in Terminal** (or open PowerShell and `cd` to the folder).
   - **macOS:** open Terminal and type `cd ` followed by the path to the folder (you can drag the folder onto the Terminal window to fill in the path), then press Return.
   - **Linux:** open a terminal and `cd` to the folder.
3. **Build and start everything:**

   ```sh
   docker compose up -d --build
   ```

   This builds the backend from the code in this repository, starts PostgreSQL 16, creates the database and loads the sample data. The first start takes a few minutes (it downloads the images and Java libraries, then loads the data); later starts take seconds.

   On Linux, if you get a "permission denied" error about the Docker socket, put `sudo` in front of each `docker` command.

4. **Check it's running:**

   ```sh
   docker compose ps
   ```

   Both `hardware-db` and `hardware-api` should show as running (the database as "healthy").

5. **Open the site:** **http://localhost:8080/index.html**

### Useful addresses

| Address | What it is |
|---|---|
| http://localhost:8080/index.html | The website's home page |
| http://localhost:8080/login.html | User login (the admin logs in here too, or at `admin-login.html`) |
| http://localhost:8080/admin-index.html | The admin area (admin accounts only) |
| http://localhost:8080/swagger-ui.html | Interactive API documentation (Swagger) for all the backend endpoints |
| http://localhost:8080/test.html | A developer test page that shows every API request and response |

## 4. Test logins

The sample data includes three accounts. They all use the password **`demo-password`**.

| Role | Email | What it shows |
|---|---|---|
| Admin | `admin@example.ac.uk` | The admin area: users, feedback, hardware and software submissions, and the audit log |
| User | `sam@example.com` | An account with saved computers, apps, a wishlist, a saved PC build and example feedback |
| User | `priya@example.com` | A second ordinary user |

You can also register a new account from the site. To look inside the database with a tool such as DBeaver, pgAdmin or IntelliJ's Database panel, connect to `localhost`, port `5432`, database `hardware`, user `postgres`, password `postgres`.

These are local development credentials for testing only.

## 5. Sample data and database set-up

The database is set up automatically on the first start, by the scripts in `backend/docker/initdb/`:

| Script | What it does |
|---|---|
| `01_catalogue_schema.sql` | Creates the `catalogue` schema: computers, CPUs, GPUs, PC parts, applications and their requirements |
| `02_app_schema.sql` | Creates the `app` schema: user accounts, saved computers and apps, builds, wishlist, feedback, submissions and the audit log |
| `03_load_catalogue.sql.inc` and `03a_run_load.sh` | Load the catalogue from the CSV files in `load/`: 185 apps, 110 computers, 499 CPUs and GPUs and about 11,000 PC parts |
| `04_roles.sql` | Creates the restricted `web_app` login the backend uses (it can only read the catalogue) |
| `06_test_data.sql` | Adds the test accounts above and their example data |

These scripts only run when the database is empty. To reset everything back to the sample data, see section 7.

## 6. Configuration (environment variables)

**Nothing needs to be set to run the application.** The defaults match the Docker set-up. These variables only need changing for a different database or a live deployment:

| Variable | Default | What it does |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/hardware` (Docker sets the right address itself) | The database address |
| `DB_USER` | `web_app` | The database login the backend uses |
| `DB_PASSWORD` | `change-me` | Its password (change it for any real deployment) |
| `DB_CONNECT_TIMEOUT_MS` | `5000` | How long a request waits for the database before showing an error |
| `CORS_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Other addresses allowed to call the API from a browser (not needed when using the site at port 8080) |
| `SESSION_COOKIE_SECURE` | `false` | Set to `true` when the site is served over HTTPS |
| `SESSION_TIMEOUT` | `2h` | How long a login lasts without activity |
| `FEEDBACK_MAX_PER_HOUR` | `10` | How many feedback reports one user or network address can send per hour |
| `GEMINI_API_KEY` | (empty) | **Optional.** Turns on the AI explanation and listing-search buttons. Without it, those buttons say the AI service isn't available, and everything else works normally. |

To set the optional AI key with Docker, create a file called `.env` in the `backend` folder containing `GEMINI_API_KEY=your-key`, then run `docker compose up -d` again. The `.env` file is ignored by Git, so the key is never committed. Don't put keys in any other file.

## 7. Stopping and resetting

Run these in the `backend` folder:

| Command | What it does |
|---|---|
| `docker compose down` | Stop the application. The data is kept for next time. |
| `docker compose up -d` | Start it again. |
| `docker compose down -v` | Stop it and delete the database. The next `docker compose up -d` loads the sample data again from scratch. |
| `docker compose logs app` | Show the backend's log, if a page shows errors or doesn't load. |
| `docker compose logs db` | Show the database's log, if the data doesn't load. |

On Windows PowerShell 5.1, run commands one at a time rather than joining them with `&&`.

## 8. Running without Docker (alternative)

These options need Java 17 or newer and Maven 3.9 or newer (or IntelliJ IDEA, which includes both).

**Option A: the real database in Docker, the backend from IntelliJ or Maven** (for working on the backend)

1. In the `backend` folder, start only the database: `docker compose up -d db`
2. Run the backend:
   - **IntelliJ IDEA:** **File → Open**, select `backend/pom.xml`, choose **Open as Project**, then run `HardwareApiApplication`.
   - **Terminal:** in the `backend` folder, run `mvn spring-boot:run`
3. Open http://localhost:8080/index.html

**Option B: no database at all** (sample data in memory)

This needs no Docker. It uses a small built-in sample (8 computers, 8 apps, every CPU and GPU) and the same three test logins, and resets every time the app restarts. In the `backend` folder, run:

```sh
mvn spring-boot:run -Dspring-boot.run.profiles=in-memory
```

Then open http://localhost:8080/index.html. Use the Docker set-up to see the full catalogue.

## 9. Running the tests

| Tests | How to run them | Needs |
|---|---|---|
| Java unit, integration and regression tests (about 660 tests) | In the `backend` folder: `mvn test` | Java 17+ and Maven. The database tests also need Docker running; without it they are skipped. |
| Smoke test (8 checks) | Start the app, then from the top folder: `python tests/smoke/smoke_test.py` | Python 3.9+ |
| API checks | Start the app, then in `tests/api`: `python -m unittest -v test_access test_input test_sessions test_assets test_contract` | Python 3.9+ |
| Performance tests | Start the app, then in `tests/performance`: `python -m unittest -v test_speed` | Python 3.9+ |
| End-to-end tests (54 browser tests of the main workflows) | Start the app, then in `tests/e2e`: `pip install -r requirements.txt` and `python -m playwright install chromium firefox webkit` (once), then `python -m unittest -v` (add `E2E_BROWSER=firefox` or `webkit` for the other browsers) | Python 3.9+ and Playwright (installed by those commands) |

On macOS and Linux, use `python3` and `pip3` instead of `python` and `pip`. The Python tests add test data, so run them on the sample database, not real data. All of these also run automatically on GitHub Actions for every pull request. `TESTING.md` describes every kind of test, `tests/e2e/README.md` explains the end-to-end tests, and `tests/load/README.md` explains the Locust load tests.

## 10. Troubleshooting

| Problem | Fix |
|---|---|
| "port is already allocated" or "address already in use" for 8080 or 5432 | Another program is using the port, often another copy of the backend or a PostgreSQL installed on your computer. Stop it, then run `docker compose up -d` again. |
| `docker` isn't recognised, or "Cannot connect to the Docker daemon" | Docker isn't installed or isn't running. Start Docker Desktop (or the Docker service on Linux) and try again. |
| The data doesn't load, and `docker compose logs db` mentions "permission denied" (macOS or Linux) | In the `backend` folder, run `chmod -R a+rX docker`, then `docker compose down -v` and `docker compose up -d`. |
| The pages load but show "Can't reach the server" | The backend isn't running or is still starting. Check `docker compose ps` and `docker compose logs app`. |
| Pages don't work when opened as files | Open them through http://localhost:8080/, not by double-clicking the HTML files, so they can reach the API and logins work. |

## Further documentation

- `backend/README.md`: every API endpoint, the security design and how the backend is organised
- `TESTING.md`: the test strategy and how to run each kind of test
- `docs/early-planning/`: the team's first planning notes (for reference only; the design has since changed)
