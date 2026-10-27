# Hardware recommendation API

Spring Boot REST API for the website. It reads the `catalogue` schema built by the data pipeline and answers the group's queries Q1–Q4 over HTTP.

## Running it

You need Java 17 or newer. Open the folder in IntelliJ using **File → Open**, then select `pom.xml` and choose **Open as Project**. IntelliJ downloads the dependencies itself.

### Option A: no database (sample data)

The `in-memory` profile serves 8 real computers and 8 real apps from `src/main/resources/sample-catalogue.json`. It's useful for frontend work.

In IntelliJ, open the run configuration for `HardwareApiApplication` and set **Active profiles** to `in-memory`. Or from a terminal:

```sh
mvn spring-boot:run -Dspring-boot.run.profiles=in-memory
```

### Option B: real data in Docker (recommended)

With Docker Desktop running, open a terminal in this folder. In IntelliJ that's the **Terminal** tab at the bottom. Then run:

```sh
docker compose up -d
```

This starts PostgreSQL 16 and, on the first start only, loads the full catalogue: 185 apps, 110 computers and 35,150 verdicts, plus the example users from `06_test_data.sql`. It uses the group's own scripts, copied into `docker/initdb/`. Then run `HardwareApiApplication` **without** a profile. The defaults below already match this database, so nothing needs setting.

| Command | What it does |
|---|---|
| `docker compose down` | Stop the database. The data is kept. |
| `docker compose down -v` | Stop it and delete the data. The next `up` loads everything again. |
| `python3 tools/export_load_csvs.py path/to/hardware.db` (on Windows, `python` instead of `python3`) | Refresh `docker/initdb/load/*.csv` after the pipeline produces a new `hardware.db`. Run `down -v` and then `up -d` afterwards. |

The database is at `localhost:5432`, in a database called `hardware`. The admin login is `postgres` / `postgres`, which works in tools like pgAdmin or IntelliJ's Database panel. The API uses the read-only `web_app` login.

If the database doesn't load, run `docker compose logs db` to see why. If the log says "permission denied" (Mac or Linux), run `chmod -R a+rX docker`. Then run `docker compose down -v`, followed by `docker compose up -d`.

**On Windows:** run commands one at a time rather than joining them with `&&`, because Windows PowerShell 5.1 (the default in IntelliJ's Terminal) doesn't support it. Docker Desktop needs WSL 2, which its installer sets up.

If `docker compose up` says port 5432 is already in use, another PostgreSQL is running on your computer. Stop it, or change the left-hand port in `docker-compose.yml` (for example `"5433:5432"`) and set `DB_URL` to match.

### Option C: your own PostgreSQL

1. Set up the database with the group's `database/` scripts (see that folder's README). The API connects as the read-only `web_app` login.
2. Run the app with these environment variables set. In IntelliJ, put them in the run configuration under **Environment variables**.

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/hardware` |
| `DB_USER` | `web_app` |
| `DB_PASSWORD` | `change-me` |
| `CORS_ORIGINS` | `http://localhost:3000,http://localhost:5173` (the website's address) |

When it's running:

- **http://localhost:8080/test.html** is a simple test page with the app picker, hardware filters, results and computer details. It shows every request and response, so frontend developers can see exactly what to send. The page is `src/main/resources/static/test.html`.
- **http://localhost:8080/swagger-ui.html** is interactive documentation where you can try every endpoint.

## Endpoints

Errors use the standard "problem details" JSON, with `status`, `detail` and, for validation errors, an `errors` list. An empty array `[]` is a normal answer that means nothing matched.

### `POST /api/recommendations/by-software`: computers that run all of these apps (Q1)

```json
{ "apps": ["Microsoft Flight Simulator 2024", "DaVinci Resolve"], "limit": 5 }
```
```json
[
  { "computerId": "C022", "brand": "Alienware", "model": "m18 R2 (i9-14900HX, RTX 4090 Laptop 16 GB, 32 GB, 2 TB)",
    "year": 2024, "formFactor": "laptop", "os": "Windows", "appsAtRecommended": 1 }
]
```

The real response lists up to `limit` computers; one is shown here.

- App names must match `GET /api/applications` exactly. Unknown names give a **400** that lists them in `unknownApps`.
- Duplicate names and extra spaces are removed before searching.
- Results are sorted with the most apps at the recommended spec first, then the newest. `limit` is 1–50 and defaults to 5.

### `POST /api/recommendations/by-hardware`: computers matching filters (Q4)

```json
{ "brands": ["Dell", "HP"], "oses": ["Windows"], "formFactors": ["laptop"], "minRamGb": 16, "limit": 5 }
```

Every field is optional. Leaving a field out means "no preference", so `{}` returns the newest computers.

- `oses` accepts `Windows` and `macOS`.
- `formFactors` accepts `laptop` and `desktop`.

The response contains `computerId, brand, model, year, formFactor, os, ramGb, ramUpgrade`.

### `GET /api/computers/{id}/apps?includeLinux=false&limit=5`: apps that run on a computer (Q2)

Returns the best verdicts first. With `includeLinux=true`, Linux verdicts are added after the native ones. An unknown id gives **404**.

### `GET /api/computers/{id}/compatibility?app=Blender`: does this app run, and what fails if not (Q3)

```json
{ "computerId": "C063", "appName": "Microsoft Flight Simulator 2024", "verdict": "Fails minimum",
  "detail": "RAM 8 GB < 16 GB; CPU score 9500 < 10689; GPU score 1224 < 9636", "upgradePath": "Possibly",
  "issues": [ { "issueType": "fail", "component": "ram", "problem": "RAM 8 GB < 16 GB",
                "required": "16 GB", "computerHas": "8 GB", "upgradePossible": "Yes",
                "upgradeNote": "Add RAM to reach 16 GB (4 DIMM slots, max 64 GB)" } ] }
```

The real response has one entry in `issues` for each failing part (here also `cpu` and `gpu`); one is shown.

### `GET /api/applications?category=Gaming`: apps for the software picker

Returns `[ { "appId": 69, "appName": "Steam", "category": "Gaming" }, ... ]`, sorted by category and then name. Leave out `category` to get all apps.

## How it's organised

Requests flow controller → service → DAO. The services and DAOs are interfaces, so Spring injects whichever implementation is active.

```mermaid
classDiagram
    direction TB
    class RecommendationController {
        +bySoftware(SoftwareRecommendationRequest) List~ComputerRecommendation~
        +byHardware(HardwareSearchRequest) List~ComputerSummary~
    }
    class ComputerController {
        +appsRunningOn(String computerId, boolean includeLinux, int limit) List~AppOnComputer~
        +compatibility(String computerId, String app) CompatibilityResult
    }
    class ApplicationController {
        +list(String category) List~ApplicationSummary~
    }
    class RecommendationService { <<interface>> }
    class ComputerService { <<interface>> }
    class ApplicationService { <<interface>> }
    class CatalogueDao {
        <<interface>>
        +findComputersRunningAll(List~String~ appNames, int limit)
        +searchComputers(HardwareSearchRequest, int limit)
        +findAppsRunningOn(String computerId, boolean includeLinux, int limit)
        +findCompatibility(String computerId, String appName)
        +findActiveApplications(String category)
        +findActiveAppNames(Collection~String~)
        +computerExists(String computerId)
    }
    class SqlCatalogueDao { -NamedParameterJdbcTemplate jdbc }
    class InMemoryCatalogueDao { -sample-catalogue.json }
    RecommendationController --> RecommendationService
    ComputerController --> ComputerService
    ApplicationController --> ApplicationService
    RecommendationService <|.. RecommendationServiceImpl
    ComputerService <|.. ComputerServiceImpl
    ApplicationService <|.. ApplicationServiceImpl
    RecommendationServiceImpl --> CatalogueDao
    ComputerServiceImpl --> CatalogueDao
    ApplicationServiceImpl --> CatalogueDao
    CatalogueDao <|.. SqlCatalogueDao : default profile
    CatalogueDao <|.. InMemoryCatalogueDao : in-memory profile
```

| Package | Contents |
|---|---|
| `controller` | HTTP only: reading the request, validation, and choosing the status code |
| `service` | Rules, for example removing duplicate app names, rejecting unknown ones, and returning 404 for missing computers |
| `dao` | Data access. `SqlCatalogueDao` holds the group's SQL from `05_queries.sql`. `InMemoryCatalogueDao` does the same queries in Java |
| `dto` | Request and response records. Each response matches one query's `SELECT` list, so no entity class is needed |
| `exception` | Custom exceptions and `ApiExceptionHandler`, which turns them into JSON errors |

**How the SQL differs from `05_queries.sql`:** queries use `:named` JDBC parameters, and lists are sent as real `text[]` arrays. "No filter" is an empty list instead of NULL. `LIMIT` is a parameter, and `computer_id` is an extra sort key so that ties always come back in the same order.

## Tests

Run `mvn test`, or right-click `src/test/java` in IntelliJ and choose **Run 'All Tests'**.

- **`ApiEndpointsTest`** sends HTTP requests through the whole app, with the in-memory DAO. It covers every endpoint, status code and error body.
- **`CatalogueDaoContractTest`** is one set of checks that both DAOs must pass. The expected answers came from running the group's SQL on the sample data in PostgreSQL. It's run by:
  - **`InMemoryCatalogueDaoTest`**, which always runs;
  - **`SqlCatalogueDaoTest`**, which runs the real SQL in a throwaway PostgreSQL 16 using Docker (Testcontainers). It's **skipped if Docker isn't running**, so install Docker Desktop to include it.

To rebuild the sample data from a newer `hardware.db`, run `python3 tools/make_sample_catalogue.py path/to/hardware.db` (`python` on Windows). If the verdicts change, the expected values in `CatalogueDaoContractTest` may need updating.

## Not built yet

These need user login first: the user dashboard (U1), saved computers and apps, feedback, and the admin queue (A1–A3). Login can be added with Spring Security, and those features then follow the same controller → service → DAO pattern, using the `app` schema.
