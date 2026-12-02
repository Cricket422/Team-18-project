# Hardware recommendation API

Spring Boot REST API for the website. It reads the `catalogue` schema built by the data pipeline and answers the group's queries Q1–Q4 over HTTP. It also lets users look up a stand-alone CPU or graphics card, check it against software, and get upgrade suggestions for a computer.

## Running it

**Only working on the website?** Use [Option D](#option-d-everything-in-docker-no-java-or-ide): it needs only Docker Desktop, no Java or IDE.

To work on the backend itself you need Java 17 or newer. Open the folder in IntelliJ using **File → Open**, then select `pom.xml` and choose **Open as Project**. IntelliJ downloads the dependencies itself.

Whichever option you use, the backend also serves the group's `website/` folder, so the site is at **http://localhost:8080/index.html**. Open the pages there (not as files), so they share an address with the API and logins work. Edits to the website show after a browser refresh. The folder is set by `spring.web.resources.static-locations` in `application.properties`.

### Option A: no database (sample data)

The `in-memory` profile serves 8 real computers, 8 real apps and every CPU and GPU (430 parts) from `src/main/resources/sample-catalogue.json`. It's useful for frontend work.

In IntelliJ, open the run configuration for `HardwareApiApplication` and set **Active profiles** to `in-memory`. Or from a terminal:

```sh
mvn spring-boot:run -Dspring-boot.run.profiles=in-memory
```

### Option B: real data in Docker (recommended)

With Docker Desktop running, open a terminal in this folder. In IntelliJ that's the **Terminal** tab at the bottom. Then run:

```sh
docker compose up -d db
```

This starts PostgreSQL 16 and, on the first start only, loads the full catalogue: 185 apps, 110 computers, 499 CPUs and GPUs, 35,150 verdicts and 11,428 PC parts for "build your own PC" (see `pipeline_source/parts/README.md`), plus the example users from `06_test_data.sql`. It uses the group's own scripts, copied into `docker/initdb/`. Then run `HardwareApiApplication` **without** a profile. The defaults below already match this database, so nothing needs setting.

**Already had the database before the PC parts, saved PC builds, wishlist or account deletion were added?** New tables and columns are only created on a first start. Run `docker compose down -v` and then `docker compose up -d db` (or `up -d --build` for everything) to rebuild it. This also resets accounts, saved items and feedback to the example data.

| Command | What it does |
|---|---|
| `docker compose down` | Stop the database (and the backend, if it's running in Docker). The data is kept. |
| `docker compose down -v` | Stop it and delete the data. The next `up` loads everything again. |
| `python3 tools/export_load_csvs.py path/to/hardware.db` (on Windows, `python` instead of `python3`) | Refresh `docker/initdb/load/*.csv` after the pipeline produces a new `hardware.db`. Then either run `down -v` and `up -d` (which also resets accounts and feedback), or the next command. |
| `docker compose exec db sh /docker-entrypoint-initdb.d/03a_run_load.sh` | Load the refreshed catalogue into the running database, keeping accounts, saved items, feedback and hardware submissions. |

The database is at `localhost:5432`, in a database called `hardware`. The admin login is `postgres` / `postgres`, which works in tools like pgAdmin or IntelliJ's Database panel. The API uses the read-only `web_app` login.

If the database doesn't load, run `docker compose logs db` to see why. If the log says "permission denied" (Mac or Linux), run `chmod -R a+rX docker`. Then run `docker compose down -v`, followed by `docker compose up -d db`.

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
| `DB_CONNECT_TIMEOUT_MS` | `5000` (how long a request waits for the database before answering 503) |
| `CORS_ORIGINS` | `http://localhost:3000,http://localhost:5173` (the website's address) |

### Option D: everything in Docker (no Java or IDE)

For working on the website, and for demos: Docker runs the backend as well as the database, so the only thing to install is [Docker Desktop](https://www.docker.com/products/docker-desktop/). GitHub builds the backend's image from `main` after every change (see *CI* below), so nobody needs to build it.

1. Install Docker Desktop and start it.
2. Get the project from GitHub (GitHub Desktop, or `git clone`), on the `main` branch.
3. Open a terminal in the `backend` folder (Mac: Terminal; Windows: PowerShell) and run:

```sh
docker compose pull
docker compose up -d
```

The first start loads the data, which takes a minute or two. After that it starts in seconds. When `docker compose ps` shows both `hardware-db` and `hardware-api` running, open **http://localhost:8080/index.html**.

| Command | What it does |
|---|---|
| `docker compose pull` | Get the latest backend that GitHub built from `main`. Run it after pulling the project, then `up -d` again. |
| `docker compose up -d` | Start both. |
| `docker compose up -d --build` | Start both, building the backend from your own copy of the code (for testing backend changes that aren't on `main` yet). |
| `docker compose logs app` | The backend's log, if a page shows errors or nothing loads. |
| `docker compose down` | Stop both. The data is kept. |

- **`pull` says "denied" or "unauthorized"?** The image is private to the repository. Ask Lewis to make it public (see *CI*), or log in once with `docker login ghcr.io` (your GitHub username, and a [personal access token](https://github.com/settings/tokens) with the `read:packages` scope as the password).
- **The database comes from your copy of the project** (`docker/initdb`), so pull the project too, not just the image. If a change adds tables, `docker compose down -v` and `up -d` reloads it.

- **Website changes need no rebuild**: the `website/` folder is shared with the container, so save and refresh.
- **Port 8080 or 5432 in use?** Something else (often another copy of the backend, or IntelliJ running it) is using it. Stop that first.
- **Backend developers** running the app from IntelliJ start only the database with `docker compose up -d db`, so the two don't fight over port 8080.

When it's running:

- **http://localhost:8080/test.html** is a simple test page with the app picker (with **Suggest a PC to build**, which can open the suggestion in the PC builder), hardware filters (including screen, battery, ports and wireless), results, computer details with full specs, a **CPU & GPU** tab, a **PC builder** tab (pick parts, see which ones fit, check the whole build, see what software it can run and how to upgrade it for an app (**Use this** swaps the part in), and save it to your account; **Fill in demo build** loads a working one), upgrade suggestions, an **Account** tab (including **My PC builds**: open one in the PC builder, see what it can run or its history, or delete it; and **My wishlist**: notes, and how each part fits a saved build; parts are added with **Add to wishlist** on a part's details in the PC builder), a **Feedback** tab (anyone can send feedback; logged-in users see their reports and replies) and, for admins only, an **Admin** tab (feedback queue, users, hardware entries and the audit log). Log in as `admin@example.ac.uk` / `demo-password` to see it. It shows every request and response, so frontend developers can see exactly what to send. The page is `src/main/resources/static/test.html`.
  - The **Account** tab logs in (use **Fill in demo user Sam**) or registers. Once logged in, it shows **My computers** and **My software**, a **Check my apps** button, and settings for your name, password and closing the account. Computer details on the other tabs get a **Save to My computers** button.
  - Its `api()` function shows how a frontend should send the CSRF token: read the `XSRF-TOKEN` cookie and send it as the `X-XSRF-TOKEN` header on every POST, PUT, PATCH or DELETE (only the recommendation searches don't need it). The website's `website/js/api.js` does the same, for every page to use.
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
{ "brands": ["Dell", "HP"], "oses": ["Windows"], "formFactors": ["laptop"], "minRamGb": 16,
  "minStorageGb": 512, "storageTypes": ["SSD", "NVMe SSD"], "minDisplayIn": 13, "maxDisplayIn": 14.5,
  "minBatteryWh": 50, "ports": ["usb-c", "hdmi"], "minWifi": "Wi-Fi 6", "minBluetooth": 5.0, "limit": 5 }
```

Every field is optional. Leaving a field out means "no preference", so `{}` returns the newest computers, and a request with only the original four filters works exactly as before.

| Filter | Accepts | Notes |
|---|---|---|
| `oses` | `Windows`, `macOS` | |
| `formFactors` | `laptop`, `desktop` | |
| `minRamGb`, `minStorageGb` | a number of GB | |
| `storageTypes` | `SSD`, `NVMe SSD`, `eMMC`, `UFS`, `HDD`, `Fusion Drive` | matches any of them |
| `minDisplayIn`, `maxDisplayIn` | inches | **400** if min is more than max. Leaves out desktops with no screen (all-in-ones like the iMac stay in). |
| `minBatteryWh` | watt-hours | Battery **capacity**, which every maker states the same way. The makers' "up to N hours" claims are measured differently, so they're returned for display but not filtered on. Leaves out desktops. |
| `ports` | `usb-c`, `thunderbolt`, `usb-a`, `hdmi`, `displayport`, `ethernet`, `sd-card`, `headphone` | "Must have": every port listed must be there at least once. `thunderbolt` means Thunderbolt or USB4. |
| `minWifi` | `Wi-Fi 4`, `Wi-Fi 5`, `Wi-Fi 6`, `Wi-Fi 6E`, `Wi-Fi 7` | "At least": `Wi-Fi 6` also matches 6E and 7. Computers without Wi-Fi are left out. |
| `minBluetooth` | a version, e.g. `5.0` | "At least". |

Each result has `computerId, brand, model, year, formFactor, os, ramGb, ramUpgrade, storageGb, storageType` and `features`:

```json
{ "features": { "displayIn": 14.2, "batteryWh": 72.4, "batteryClaimedHours": 24,
    "ports": { "usbC": 3, "thunderbolt": 3, "usbA": 0, "hdmi": 1, "displayPort": 0, "ethernet": 0, "sdCard": 1, "headphone": 1 },
    "wifi": "Wi-Fi 6E", "bluetooth": 5.3, "confidence": "high" } }
```

`displayIn`, `batteryWh`, `batteryClaimedHours`, `wifi` and `bluetooth` are `null` when the computer doesn't have that (or the maker publishes no battery claim). `confidence` says how sure the data is (see *Screen, battery, ports and wireless data* below).

### `POST /api/recommendations/pc-build`: a PC to build for these apps

The self-built answer to the by-software search, to show next to the pre-built computers. Body: `{"apps": ["Cyberpunk 2077", "Blender"], "target": "recommended", "os": "Windows"}`. `target` is `recommended` (the default) or `minimum`; `os` is `Windows` (the default) or `Linux`; add `"brand": "AMD"` or `"Intel"` for one CPU maker only, and `"newParts": true` for parts that are still sold new.

1. **`needs`** works out what the apps need together: the highest CPU Mark, G3D Mark, video memory and RAM any app asks for at the target level (recommended where the app gives it, otherwise minimum), and the apps' storage added up plus 64 GB for the operating system. There are floors, so a build is usable: at least 8 GB of RAM (16 GB at recommended) and a 256 GB drive (512 GB). `needs.why` says which app set each number.
2. **The parts data has no prices**, so each part is the **least powerful one that's enough** (the same rule as the upgrade suggestions), not necessarily the cheapest:
   - **CPU:** the lowest-scoring one of that maker that's fast enough (with built-in graphics first when no app needs a graphics card).
   - **Graphics card:** the lowest-scoring one that's enough, or none when no app needs one and the CPU has built-in graphics.
   - **Then the rest,** each the first in a sensible order that passes every compatibility check with the parts already chosen: motherboard (Micro ATX first), RAM (the board's type, the smallest kit that's enough, two sticks, a usual speed), storage (SSD, M.2 first, the smallest that's enough), power supply (ATX, the build's estimate plus 30%), case and air cooler.
   - If nothing fits a CPU (say, no board in the data takes it without a problem), the next CPU up is tried.
3. **Each build goes through the same checks as the PC builder:** `check` is the build check (never `won't work`), `software` is what it can run for the apps asked about, and `shortfalls` lists any app that doesn't reach the target, with why (usually empty).

```json
{ "os": "Windows", "target": "recommended",
  "needs": { "cpuScore": 29750, "cpuCores": 4, "gpuScore": 13366, "vramGb": 8.0, "ramGb": 32.0, "storageGb": 512,
             "why": ["29750 CPU Mark: for Cyberpunk 2077", "…"] },
  "builds": [ { "brand": "AMD",
                "parts": [ { "slot": "cpu", "part": { "name": "AMD Ryzen 5 9600X", "…": "…" },
                             "why": "The lowest-scoring AMD CPU with a CPU Mark of at least 29750 and 4+ cores that the other parts fit (it scores 30038)" },
                           "… gpu, motherboard, ram, storage, psu, case, cooler …" ],
                "check": { "verdict": "check the notes", "…": "…" }, "software": { "…": "…" },
                "shortfalls": [], "notes": ["The parts data doesn't rate how much heat a cooler can handle. …"] },
              { "brand": "Intel", "…": "…" } ],
  "notPossible": [], "notes": ["The parts data has no prices, so …"] }
```

`notPossible` lists apps no PC can run (not on that OS, or Apple silicon only), and if that's all of them, `builds` is empty. A maker with no CPU fast enough gets no build, and `notes` says why. The usual 400s apply: no apps, more than 30, unknown names (`unknownApps`), or a bad `target`, `os` or `brand`. For light apps the least powerful parts can be old platforms (DDR3, for example), which suits second-hand buying. With `"newParts": true`, only CPUs (and so motherboards and RAM) for platforms still sold new are used: AM4, AM5, LGA 1700 and LGA 1851. For Word, Chrome and Spotify at minimum spec, that changes the suggestions from an A10-7850K (FM2+, DDR3) and an i3 6100 (LGA 1151) to a Ryzen 3 2200G (AM4, DDR4) and an i3 12100 (LGA 1700, DDR5); `notes` says the option was on.

### `GET /api/computers/{id}`: one computer's full specs

The same fields as a search result, for one computer (including retired ones). An unknown id gives **404**.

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

### CPUs and GPUs on their own

These use two tables the pipeline adds: `component` (499 CPUs and GPUs with PassMark scores, including popular older parts back to about 2011) and `part_requirement` (each app's CPU and GPU requirements as numbers, per OS). Part IDs are built from the name, such as `gpu-rtx-3060` or `cpu-i5-8500`, so they stay the same when the data is rebuilt.

### `GET /api/components?q=rtx 3060&type=gpu&limit=10`: find a part

Every word must appear in the part's name, so `rtx 3060`, `i5 8500` and `ryzen 5 3600` all work. Exact matches come first, then shorter names. `type` (`cpu` or `gpu`) is optional, and `limit` is 1–50.

```json
[ { "componentId": "gpu-rtx-3060", "componentType": "gpu", "name": "GeForce RTX 3060", "brand": "NVIDIA",
    "segment": "Discrete", "score": 16886, "cores": null, "threads": null, "vramGb": 12.0, "integratedGpu": null } ]
```

`GET /api/components/{id}` returns one part, or **404**.

`GET /api/components/all?type=cpu` returns every part (about 500, so there's no paging) for a pick-from-a-list menu: CPUs before GPUs, then by brand, then by name. `type` is optional (`cpu` or `gpu`); anything else is a **400**.

### `GET /api/components/{id}/software?os=Windows&app=Blender&app=Steam`: how a part does with software

Leave out `app` to check every app. `os` is `Windows` (the default), `macOS` or `Linux`. The response has the part, a `summary` count for each verdict, and one entry for each app:

```json
{ "appName": "Microsoft Flight Simulator 2024", "verdict": "Below minimum",
  "minimum": "Radeon RX 5700 or GeForce GTX 970", "minScore": 9636, "minVramGb": 4.0,
  "reasons": ["G3D Mark 1224 is below the minimum of 9636 (Radeon RX 5700 or GeForce GTX 970)"],
  "caveats": [], "notChecked": [] }
```

| Verdict | Meaning |
|---|---|
| Meets recommended / Meets minimum | Compared against the vendor's numbers |
| Below minimum | `reasons` says why: score, cores, video memory or Apple silicon |
| No specific requirement | The vendor gives nothing scoreable for this part (e.g. "Pentium 4 or newer") |
| Can't tell | The minimum names a family ("Core i5"), not a model |
| Runs in browser / Not available on this OS | From the app's availability on that OS |

A part on its own can't show everything. AVX2, clock speed, DirectX or OpenGL level, RAM and storage are listed under `notChecked` instead of being guessed. The rules are the pipeline's own (`validation/run_verdicts_v2.py`), limited to one part. Across the full data, they agree with the pipeline's computer verdicts on every CPU and GPU score failure.

### `GET /api/computers/{id}/upgrades?app=…&target=minimum&limit=5`: what to upgrade

`target` is `minimum` (just run it) or `recommended` (run it well). For the CPU and the GPU separately, the response says whether the part falls short, whether it can be swapped (`Yes`, `Possibly`, `No` or `Not needed`), the computer's own upgrade note, and `suggestions`:

- **Least powerful part that's enough first,** so users don't overbuy.
- **GPUs:** desktop graphics cards only, with enough video memory. There are none when graphics are built in (all laptops). A note like "Low-profile PCIe cards only" is passed on, because size can't be checked.
- **CPUs:** none when soldered. For socketed Intel desktops, only the generations the socket takes, read from notes like "Socketed: LGA1151 (Intel 8th–9th gen)".
- **`otherIssues`** lists anything else that fails today (RAM, storage, OS version), with its own upgrade note.

If the app has no version for the computer's OS, or only runs in a browser, `message` explains this and `parts` is empty.

### Build your own PC

About 11,400 desktop parts from BuildCores OpenDB, in eight types: `cpu`, `motherboard`, `ram`, `gpu`, `psu`, `case`, `cooler` and `storage`. How they were chosen and checked is in `pipeline_source/parts/README.md`. Parts are identified by BuildCores' IDs (UUIDs). These endpoints are public: no login, and no CSRF token for the POST.

**Credit:** the parts data is © BuildCores, under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Any page that shows it must say so and link the licence.

### `GET /api/pc-parts?type=motherboard&q=b650&cpu=…&limit=20&offset=0`: find parts that fit

`type` is required. `q` narrows by maker and name, and every word must match. To check results against what the user has already picked, add the picked parts' IDs using the same names as the build check: `cpu`, `motherboard`, `ram` (repeat for each kit), `gpu`, `psu`, `case`, `cooler`, `storage` (repeat for each drive).

Each result is checked as if it took its own slot. A motherboard result replaces a chosen motherboard, and a RAM or storage result is checked as the only kit or drive. Results that **won't work are left out** unless `showAll=true`. The order is parts that fit, then ones with notes, then (with `showAll`) ones that won't work; within each group, by maker and then name.

```json
{ "total": 100, "limit": 20, "offset": 0,
  "items": [ { "part": { "partId": "29c3dafb-…", "partType": "motherboard", "name": "ASROCK B650 LIVEMIXER AM5 DDR5 ATX",
                         "brand": "ASRock", "socket": "AM5", "chipset": "AMD B650", "ramType": "DDR5", "…": "…" },
               "verdict": "works",
               "checks": [ { "check": "cpu_socket", "status": "ok", "message": "AM5 CPU on a B650 motherboard." } ] } ] }
```

`verdict` is `null` when nothing picked can be compared with the part (for example, searching cases with only a CPU picked). `checks` only has the checks this part takes part in. The "has graphics" check is left out here, because a graphics card can still be added. `limit` is 1–50 and `offset` is 0–10000. A bad `type`, `limit`, `offset` or `q` (over 60 characters) is a **400** with an `errors` list of messages. A picked ID that doesn't exist or is the wrong kind of part is a **400** naming the field, e.g. `{"field": "cpu", "message": "… is a gpu, not a cpu"}`.

`GET /api/pc-parts/{id}` returns one part, including retired ones, or **404**. Every part has `partId`, `partType`, `name`, `brand`, `makerUrl` and `active`, plus its type's own fields, such as `socket` and `tdpW` for a CPU or `boardSizes` and `maxGpuMm` for a case. A `null` number means the data doesn't say.

### `POST /api/pc-builds/check`: does this build work?

Every part is optional, so `{"cpu": "…", "motherboard": "…"}` answers "will this CPU work in my board?".

```json
{ "cpu": "4dcfffec-…", "motherboard": "578fa78a-…", "ram": ["ef29d4c6-…"], "gpu": "f9166535-…",
  "psu": "14850433-…", "case": "af6bc043-…", "cooler": "0b849da6-…", "storage": ["6dd0af31-…"] }
```

The response has a `verdict` (`works`, `check the notes` or `won't work`), every check the parts allowed, what a complete build is still `missing`, and the `parts` themselves:

```json
{ "verdict": "works",
  "checks": [ { "check": "cpu_socket", "status": "ok", "message": "AM5 CPU on a B650 motherboard." } ],
  "missing": ["ram", "psu", "case", "storage", "cooler (unless the CPU comes with one)"],
  "parts": { "cpu": [ { "partId": "4dcfffec-…", "name": "AMD Ryzen 7 7800X3D", "…": "…" } ], "motherboard": [ … ] } }
```

| Status | Meaning |
|---|---|
| `ok` | Fits, going by the data |
| `warning` | Probably works, but there's something to check or do (e.g. update the BIOS first) |
| `problem` | Won't work as chosen |
| `cant_check` | The data doesn't say. This is never treated as `ok` |

The checks are the CPU socket and chipset; RAM type, slots and maximum; board, graphics card, cooler and power supply size against the case; cooler socket; power supply wattage (CPU + graphics card + 100 W, with 30% headroom) and connectors; SATA ports; and whether there's any graphics output. The rules are in `service/BuildChecks` and match `pipeline_source/parts/build_checks.py`. Both are tested against the same builds in `src/test/resources/pc-builder/known_builds.json`. At most 4 RAM kits and 12 drives; an unknown or wrong-type ID is a **400** as above.

### `POST /api/pc-builds/software`: what can this build run?

The same body as the build check (a `cpu` is required), plus `os` (`Windows`, the default, or `Linux`, since a self-built PC can't run macOS) and optionally `apps` (exact names from `GET /api/applications`, at most 30; leave it out for every app).

Each app gets the same verdicts as the CPU & GPU check (`Meets recommended`, `Meets minimum`, `Below minimum`, `Can't tell`, `No specific requirement`, `Runs in browser`, `Not available on this OS`), for each of four parts and overall:

- **CPU and graphics** use the same rules as `GET /api/components/{id}/software`, through each part's benchmark.
- **RAM** is all the kits added up, and **storage** is all the drives added up, against the app's minimum and recommended amounts.
- **The app's verdict is the worst of the four.** A fast CPU with too little RAM is `Below minimum`, and `reasons` says `RAM: 16 GB in the build, needs 32 GB`. Each reason starts with the part it's about.

```json
{ "os": "Windows", "buildVerdict": "works", "graphics": "ASUS Dual GeForce RTX 4070 12GB GDDR6X",
  "summary": { "Meets recommended": 3, "Meets minimum": 4, "No specific requirement": 1 },
  "notes": ["Storage is checked one app at a time. Installed together, these apps need at least 74 GB, …"],
  "apps": [ { "appName": "Microsoft Flight Simulator 2024", "category": "Gaming", "verdict": "Meets recommended",
              "cpu": { "verdict": "Meets recommended", "…": "…" }, "gpu": { "verdict": "Meets recommended", "…": "…" },
              "ram": { "verdict": "Meets recommended", "haveGb": 32, "minGb": 16.0, "recGb": 32.0 },
              "storage": { "verdict": "Meets recommended", "haveGb": 4000, "minGb": 50.0, "recGb": 50.0 },
              "reasons": [], "caveats": [], "notChecked": [] } ] }
```

- **No graphics card:** the CPU's built-in graphics are used when the catalogue has a benchmark for them (most of them, such as Intel UHD Graphics 630 and the Radeon Graphics in Ryzen 7000 and 9000 CPUs). Otherwise (for example, the Core Ultra 200S CPUs, which PassMark doesn't score) apps that need graphics are `Can't tell`. A CPU with no built-in graphics makes every app `Below minimum`, because the PC can't show a picture. `graphics` and `notes` say which of these happened.
- **No RAM or drive yet:** those parts are `Can't tell` for apps that state an amount.
- **`buildVerdict`** is the build check's verdict, so a page can warn when the parts don't fit together.
- AVX2, clock speed and DirectX, OpenGL or Vulkan level are listed under `notChecked`, not guessed.
- Errors: no CPU, `macOS`, or a bad part ID is a **400** naming the field; unknown app names are a **400** listing them in `unknownApps`.

### `POST /api/pc-builds/upgrades`: what to upgrade for one app

The same body as the build check (a `cpu` is required), plus `app` (an exact name), `target` (`minimum`, the default, or `recommended`), `os` (`Windows`, the default, or `Linux`) and `limit` (suggestions per part, 1–10, default 3). For a saved build, use `GET /api/me/builds/{id}/upgrades?app=…&target=…` (logged in).

It answers for the four parts apps have requirements for, in the order CPU, graphics, RAM, storage: whether each one reaches the target and, if not, the **least powerful upgrades that are enough** (the same rule as the computer upgrade suggestions). Every suggestion must also **fit the rest of the build**:

- **CPU:** fast enough, with enough cores, and takes your motherboard and cooler. If nothing fast enough fits your board, `note` says so and why (for example, "The CPU is LGA 1700 but the motherboard is AM4").
- **Graphics card:** fast enough with enough video memory, fits your case, and your power supply has the wattage and plugs for it. With no card, the action is `add`. There's one card per graphics chip, so the list isn't three versions of the same card.
- **RAM:** adding another of the kit you have comes first, when the board has the slots, because you keep what you've got. Then replacement kits of the board's type, the smallest first.
- **Storage:** an extra drive, keeping yours, with an SSD first and the smallest that's enough.

```json
{ "appName": "Microsoft Flight Simulator 2024", "os": "Windows", "target": "recommended", "verdictNow": "Below minimum",
  "message": "To meet Microsoft Flight Simulator 2024's recommended spec, upgrade the graphics card.",
  "parts": [ { "slot": "cpu", "verdictNow": "Meets recommended", "needs": "CPU Mark 17416+", "upgradeNeeded": false, "options": [], "note": null },
             { "slot": "gpu", "verdictNow": "Below minimum", "needs": "G3D Mark 16026+, 8 GB+ of video memory", "upgradeNeeded": true,
               "options": [ { "action": "add", "part": { "name": "Asus STRIX GAMING Advanced GeForce RTX 2070 8GB GDDR6 Black", "…": "…" },
                              "why": "G3D Mark 16052 (needs 16026), 8 GB; fits your case and power supply",
                              "appVerdictAfter": "Meets recommended", "notes": [] } ], "note": null },
             "… ram, storage …" ] }
```

`appVerdictAfter` is the app's verdict with just that one change, so it can still be short if another part needs upgrading too. `notes` lists any warnings the change brings, such as "update the BIOS first" or a power supply with little headroom; a change that would cause a problem is never suggested. Errors: no CPU, no `app`, a bad `target`, `os` or `limit`, or a bad part ID is a **400**; an unknown app is a **400** with `unknownApps`. If the app isn't on that OS (or runs in a browser), `parts` is empty and `message` says so.

## Security and logins

Spring Security sits in front of every request (`config/SecurityConfig`):

| Path | Who can call it |
|---|---|
| `/api/admin/**` | Admins only (`role = 'admin'` in `app.user_account`) |
| `/api/me/**` | Anyone logged in |
| Everything else (catalogue, recommendations, parts, PC builder, `/api/auth/**`, Swagger, test page) | Anyone |

- **Logins use a session.** After logging in, the browser holds only a random session ID in the `JSESSIONID` cookie. It's `HttpOnly` (page scripts can't read it) and `SameSite=Lax` (not sent on requests other websites start). Set `SESSION_COOKIE_SECURE=true` once the site uses HTTPS.
- **Passwords are hashed with BCrypt** (salted and deliberately slow), so the database never holds a password.
- **Requests that change data need a CSRF token.** Call `GET /api/auth/csrf` when the page loads: it returns `{"headerName": "X-XSRF-TOKEN", "token": "…"}` (also set as the `XSRF-TOKEN` cookie). Send the token in the `X-XSRF-TOKEN` header on every POST, PUT, PATCH or DELETE. The read-only recommendation and PC build check POSTs don't need it.
- **Frontends on another address** (e.g. `localhost:5173`) must call `fetch(url, { credentials: "include" })` so the cookie is sent, and be listed in `api.cors.allowed-origins`.
- **Security errors are JSON** like every other error: **401** = not logged in, **403** = not allowed, or the CSRF token is missing or wrong.

### Accounts

| Request | What it does |
|---|---|
| `GET /api/auth/csrf` | A CSRF token (see above). |
| `POST /api/auth/register` | Body `{"email", "password", "displayName"}`. Creates the account and logs in: **201** with the account. **400** lists every invalid field; **409** if the email already has an account (any upper/lower case). |
| `POST /api/auth/login` | Body `{"email", "password"}`. **200** with the account. **401** `"Email or password is incorrect"` for a wrong password, an unknown email, or a suspended or deleted account alike, so it doesn't reveal who has an account. An account the user deactivated is reactivated by logging in, and the answer then has `"reactivated": true`. |
| `GET /api/me` | The logged-in account, or **401**. |
| `PATCH /api/me` | Body `{"displayName"}`. **200** with the updated account. |
| `POST /api/me/password` | Body `{"currentPassword", "newPassword"}`. **204**; **400** if the current password is wrong or the new one breaks the rules (or is the same). The session gets a new ID and CSRF token, and the account is logged out in every other browser. |
| `DELETE /api/me` | Body `{"password"}` to **deactivate** the account, or `{"password", "permanent": true}` to **delete** it (see [Deactivating or deleting an account](#deactivating-or-deleting-an-account)). Logs out: **204**; **400** if the password is wrong; **409** if you're the last admin and asked to delete. |
| `POST /api/auth/logout` | Ends the session: **204**. |

Every POST here needs the CSRF token. An account looks like this (never the password or its hash):

```json
{"userId": 2, "email": "sam@example.com", "displayName": "Sam", "role": "user",
 "createdAt": "2026-10-30T11:26:28.588785Z", "lastLoginAt": "2026-10-30T11:26:35.499343Z",
 "mustChangePassword": false}
```

- **Passwords:** 10 to 72 characters (and at most 72 bytes, BCrypt's limit). Length beats complexity rules, so there are no "must contain a symbol" rules.
- **Emails** are stored in lower case, with spaces around them removed.
- **Logging in** gives the session a new ID and a new CSRF token, so values picked up before login can't be reused. Fetch the token again afterwards.
- **Temporary passwords:** after an admin resets a password, logging in returns `"mustChangePassword": true`. Until the user chooses a new password (`POST /api/me/password`, with the temporary one as `currentPassword`), every other `/api/me` request gets **403** with `"passwordChangeRequired": true`, so the frontend can send them to a "choose a new password" page.
- **Logins can be ended from elsewhere:** changing your password, or an admin suspending you, resetting your password, or changing your role or email, ends your other logins (their next request gets **401**). Each account records a `sessions_valid_from` time, and every `/api/me` and `/api/admin` request checks its login started after it.
- **Deactivating an account** (`DELETE /api/me` without `"permanent"`) sets `is_active = false`, marks it as deactivated by the user (`deactivated_by_user`) and deletes nothing. Every browser logged in to it gets **401** on its next request. Logging in again with the right password reactivates it; the old logins stay ended. **Deleting** it is different: see below.
- **Users only ever reach their own account:** `/api/me` takes the user from the session, never from an ID in the request. Changing the password or closing the account asks for the password again, so a computer left logged in can't be taken over.
- **Demo accounts:** `admin@example.ac.uk` (admin), `sam@example.com` and `priya@example.com`, all with the password `demo-password`. They're in `06_test_data.sql` for Docker and created automatically in the in-memory profile. For trying the site only.

### Deactivating or deleting an account

Users have two choices, and admins can delete an account for someone who asks (for example by email). Deleting is how the site meets the UK GDPR "right to erasure".

| | Deactivate | Delete |
|---|---|---|
| **How** | `DELETE /api/me` with `{"password": "..."}` | `DELETE /api/me` with `{"password": "...", "permanent": true}`, or an admin's `DELETE /api/admin/users/{id}` |
| **Logging in** | Every login ends. Logging in again with the right password **reactivates** it (the login answer has `"reactivated": true`) | Every login ends, and it can't log in again |
| **Email, name, password** | Kept | Replaced: the email becomes `deleted-<id>@deleted.invalid`, the name `Deleted user`, and no password can match. The real email is free to register again. |
| **Saved computers, apps, builds, wishlist** | Kept | Deleted |
| **Feedback they sent** | Kept, linked to the account | Kept but anonymised (below) |
| **Undo** | The user logs in again, or an admin reactivates it | Can't be undone |

**Why the account row isn't deleted:** the audit log, feedback replies and hardware submissions point at accounts by ID. Keeping the row with its personal details replaced (anonymising) leaves those records intact while nothing in them identifies the person any more.

**Feedback from a deleted account** is kept, because it can still help fix the data, but:
1. The obvious personal details are blanked automatically: the person's name (and each word of it 3 letters or longer), their email, any other email address, phone numbers and UK postcodes, e.g. `"call me on 07700 900123"` becomes `"call me on [phone removed]"`. The same goes for replies and notes on it.
2. The link to the account and any contact email are removed.
3. It's marked `"privacyCheckNeeded": true`, so an admin checks the rest by hand: the automatic blanking can't spot another person's name or an address written out in words. Text is never sent to an AI service to check, because that would mean handing the personal data to another company.

Feedback they sent while logged out with the same email as their contact address is treated the same way. If they were an admin, feedback assigned to them goes back to the queue unassigned.

**The audit log** keeps a record that the account was deleted, by ID only (`account_delete`, with counts of what was removed). Earlier entries about the account whose details could hold its personal data (`account_edit` with an old name or email, `suspend` with a reason) have their details replaced with `[removed: account deleted]`. The website's database login still can't change the log any other way: only the `app.erase_audit_details()` function can, and only for a deleted account (`02_app_schema.sql`, `04_roles.sql`).

**Deactivated by the user or suspended by an admin?** Both make the account inactive, but only one the user deactivated can be reactivated by logging in. A suspended account still gets "Email or password is incorrect", so suspension can't be undone by the user, and an admin who suspends an account the user had deactivated stops it reactivating itself. Admins see which it is from `"deactivatedByUser"` on each account. Accounts deactivated before this was added count as suspended (an admin can reactivate them).

**Rules:** the last admin can't delete their own account (**409**); admins can't delete their own account from the admin pages, or another admin's (remove their admin role first); a deleted account can't be reactivated, edited, suspended or have its password reset (**409**). Deleting an already deleted account is accepted and changes nothing.

### My computers and my software

Saved items for the logged-in user (`app.user_computer` and `app.user_app`). All need a login, and changes need the CSRF token.

| Request | What it does |
|---|---|
| `GET /api/me/computers` | Your computers, the primary one first. |
| `POST /api/me/computers` | Body `{"computerId": "C063", "nickname": "Study PC", "ramGb": 16, "storageGb": 512, "primary": true}` (only `computerId` is required). **201**. Your first computer is always primary. Each model is saved once: saving one you already have gives **200** with it, unchanged, so sending the request twice is safe. **400** for an unknown computer or more than 20. |
| `GET /api/me/computers/{id}` | One of your computers. |
| `PUT /api/me/computers/{id}` | Body `{"nickname", "ramGb", "storageGb"}`: replaces all three (leave one out to clear it). |
| `POST /api/me/computers/{id}/primary` | Makes it your primary computer. |
| `DELETE /api/me/computers/{id}` | **204**. If it was primary, your oldest remaining computer becomes primary. |
| `GET /api/me/apps` | Your apps. |
| `POST /api/me/apps` | Body `{"appName": "Blender"}` (exact name from `/api/applications`). **201**, or **200** if already saved; **400** for an unknown name. |
| `DELETE /api/me/apps/{appId}` | **204**, or **404** if you hadn't saved it. |
| `GET /api/me/check?computer={id}` | Checks every saved app against your primary computer (or the one given). **404** if you haven't saved a computer. |

A saved computer comes back with its catalogue details. `ramGb` is the RAM it has now: your upgrade if you recorded one, otherwise `stockRamGb`.

**`/api/me/check` takes your upgrades into account.** The catalogue's verdicts are for each computer as shipped. If you've recorded 16 GB of RAM in a computer that shipped with 8 GB, a "needs 16 GB" failure no longer applies. Each app shows the `stockVerdict`, the `verdict` with your upgrades, what still fails (`issues`), and what your upgrades fixed (`fixedByUpgrades`). The rules are deliberately cautious (`UpgradeAdjustments`):
- Only RAM and storage failures with a size in GB can be fixed. A requirement for an SSD can't be, because the drive type isn't recorded.
- If every failure is fixed, the verdict becomes "Meets minimum", never "Meets recommended", because the catalogue doesn't record recommended RAM and storage amounts.

**Users only ever see their own items.** The user always comes from the session, and every SQL statement filters on `user_id`, so another user's computer ID gives **404**, the same as one that doesn't exist. The demo user Sam has the same saved computers and apps as in `06_test_data.sql`.

### My PC builds

Builds saved from the PC builder or a suggested build. Logged in, with the CSRF token for changes, like the rest of `/api/me`. Users only ever reach their own builds: another user's build ID is a **404**.

| Request | What it does |
|---|---|
| `GET /api/me/builds` | Your builds, newest first. |
| `POST /api/me/builds` | Body: a `name` (1–60 characters) plus the same part fields as `POST /api/pc-builds/check`, with at least one part. **201** with the saved build. **400** for a bad part ID (naming the field, e.g. `ram[1]`), no parts, or more than 20 builds. A build that won't work can still be saved, so it can be fixed later. |
| `GET /api/me/builds/{id}` | One build. |
| `PUT /api/me/builds/{id}` | Same body as POST: replaces the name and every part, and records what changed in the history. Sending the build unchanged records nothing. |
| `DELETE /api/me/builds/{id}` | **204**. |
| `GET /api/me/builds/{id}/history` | What changed and when (see below). |
| `GET /api/me/builds/{id}/upgrades?app=…&target=minimum` | What to upgrade to run one app, as `POST /api/pc-builds/upgrades`. |
| `GET /api/me/builds/{id}/software?os=Windows` | What the build can run, as `POST /api/pc-builds/software`: your saved apps, or every app if you haven't saved any. **400** if the build has no CPU. |

Each build comes back as `{"buildId", "name", "check", "retiredParts", "createdAt", "updatedAt"}`. `check` is the build check (`verdict`, `checks`, `missing` and the `parts` themselves), **worked out fresh on every read**, so saved builds get any improvements to the rules or data. Only the part IDs are stored (`app.saved_build` and `app.saved_build_part`). `retiredParts` names parts a newer data release dropped. They still work in the build, because the parts reload never deletes a part, only retires it, but they're no longer sold new.

**History.** Every save is recorded in `app.saved_build_change`, so users can see their upgrades over time, and which old part came out (for example, to sell it on). Each entry has a `change`:

| `change` | When | Fields |
|---|---|---|
| `created` | The build was first saved | `newName` |
| `renamed` | The name changed | `oldName`, `newName` |
| `added` / `removed` | A part went in or came out of a slot | `slot`, and `newPart` or `oldPart` |
| `replaced` | One part swapped for another in the same slot, e.g. a graphics card upgrade | `slot`, `oldPart`, `newPart` |

```json
[ { "changeId": 3, "changedAt": "2026-11-04T21:50:53Z", "change": "replaced", "slot": "gpu",
    "oldPart": { "partId": "f9166535-…", "name": "ASUS Dual GeForce RTX 4070 12GB GDDR6X", "active": true },
    "newPart": { "partId": "d2fa0e60-…", "name": "Asus ROG STRIX GAMING OC GeForce RTX 4090 24GB GDDR6X Black", "active": true },
    "oldName": null, "newName": null,
    "summary": "Graphics card: Asus ROG STRIX GAMING OC GeForce RTX 4090 24GB GDDR6X Black replaced ASUS Dual GeForce RTX 4070 12GB GDDR6X" },
  { "changeId": 1, "changedAt": "2026-11-04T21:50:50Z", "change": "created", "slot": null, "oldPart": null,
    "newPart": null, "oldName": null, "newName": "My PC", "summary": "Saved as \u201cMy PC\u201d" } ]
```

The newest save comes first; the changes from one save share a time and are in build order (a rename first). With several RAM kits or drives, a kit that came out and one that went in count as `replaced`, and any extra as `added` or `removed`. Swapping the same kits around isn't a change. `summary` is a ready-made line for the page. The history is deleted with the build.

The database also refuses a part saved in the wrong slot (a foreign key on the part ID and its type), and more than one CPU, board, card, power supply, case or cooler. The demo user Sam has one saved build, "Gaming PC idea", in the Docker data, saved 30 days ago.

### My wishlist

PC parts the user likes and might buy later (any of the PC builder's eight types), each with an optional note. Logged in, with the CSRF token for changes. Users only ever reach their own items: another user's item ID is a **404**.

| Request | What it does |
|---|---|
| `GET /api/me/wishlist` | Your items, the most recently added first. |
| `GET /api/me/wishlist?build={id}` | The same, plus how each part would fit one of your saved builds (`fit`, below). **404** if it isn't your build. |
| `POST /api/me/wishlist` | Body `{"partId": "...", "note": "wait for a sale"}` (the note is optional, up to 200 characters). **201** with the new item; **200** with the existing one if the part is already on your wishlist; **400** (field `partId`) for an unknown part or more than 100 items. |
| `PATCH /api/me/wishlist/{id}` | Body `{"note": "..."}`: replaces the note. A blank or missing note clears it. |
| `DELETE /api/me/wishlist/{id}` | **204**. |

Each item is `{"itemId", "part", "note", "addedAt", "retired", "fit"}`. `part` is the whole part, as `GET /api/pc-parts/{id}`, with its type's own fields. `retired` is `true` when a newer data release dropped the part (it's no longer sold new). `fit` is `null` unless you ask with `?build=`:

```json
{ "itemId": 1, "part": { "partId": "d2fa0e60-…", "partType": "gpu", "name": "Asus ROG STRIX GAMING OC GeForce RTX 4090 24GB GDDR6X Black", "…": "…" },
  "note": "If it ever goes on sale", "addedAt": "2026-10-20T10:00:00Z", "retired": false,
  "fit": { "buildId": 1, "buildName": "Gaming PC idea", "action": "replace", "replaces": ["ASUS Dual GeForce RTX 4070 12GB GDDR6X"],
           "verdict": "check the notes", "checks": [ { "check": "psu_wattage", "status": "warning", "message": "…" } ] } }
```

The part is checked as if it took its slot in that build, the same rule as `GET /api/pc-parts`: a graphics card replaces the build's card, and a RAM kit or drive is checked as the build's only one. `action` is `add` when the build has nothing in that slot, `in build` when the build already has this very part, otherwise `replace` (with the names of the parts it would replace). `verdict` is `works`, `check the notes`, `won't work`, or `null` when nothing in the build can be compared with it; `checks` are only the checks this part takes part in. The items are stored in `app.wishlist_item`, one row per part per user. The demo user Sam has three items.

### Feedback

Anyone can send feedback; logged-in users can follow up on theirs (`app.feedback` and `app.feedback_comment`).

| Request | What it does |
|---|---|
| `POST /api/feedback` | Body below. **201** with the stored report. Works logged in or out; needs the CSRF token either way. |
| `GET /api/me/feedback` | Everything you've sent, newest first, with the admins' replies. Needs a login. |
| `GET /api/me/feedback/{id}` | One report you sent, or **404** (also for someone else's). |

```json
{"category": "incorrect_result", "subject": "Flight Simulator verdict looks wrong",
 "message": "I upgraded the GPU and it runs fine.", "computerId": "C063",
 "appName": "Microsoft Flight Simulator 2024", "os": "Windows", "pageUrl": "http://localhost:5173/computer/C063"}
```

- **Required:** `category` (`incorrect_result`, `missing_software`, `missing_computer`, `data_error`, `website_bug`, `suggestion` or `other`), `subject` (3 to 200 characters) and `message` (up to 5000).
- **Optional:** `computerId` and `appName` (must exist, else **400**), `os` (only with `appName`, because a verdict is for one app on one OS), `pageUrl`, and `contactEmail` for someone who isn't logged in (ignored when logged in, since the account has an email).
- **Replies, not notes:** a report comes back with `status` (`new`, `in_review`, `resolved`, `dismissed`) and the admins' `replies`. Admins' internal notes, the priority and who it's assigned to are never sent to the sender.
- **Repeats:** logged in, sending an identical report (same category, subject, message, computer, app and OS) again within 10 minutes gives **200** with the first one instead of storing it twice, so a retry after a lost connection is safe. Logged-out reports can't be told apart by sender, so they're always stored.
- **Flood protection:** at most 10 reports an hour per account, or per network address when logged out (**429** after that). Change it with `FEEDBACK_MAX_PER_HOUR`. The count is kept in memory, so it resets when the app restarts.
- The demo user Sam has the same example report (with one admin reply and one internal note) as `06_test_data.sql`.

### Admin: the feedback queue

Admins only (anyone else gets **401** or **403**). The role is re-checked against the database on every request, so an admin who is demoted loses access straight away. Changes need the CSRF token.

| Request | What it does |
|---|---|
| `GET /api/admin/feedback` | The queue, most urgent first (high priority, then oldest). Filters below. Returns `{"total", "limit", "offset", "items": [...]}`. |
| `GET /api/admin/feedback/{id}` | One report with everything: the sender's email (or the contact email they left), the page they were on, replies and internal notes. |
| `PATCH /api/admin/feedback/{id}` | Body with any of `status`, `priority`, `subject`, `message` and `privacyChecked`, e.g. `{"status": "resolved"}`. Resolving or dismissing records `resolvedAt`; reopening clears it. For feedback from a deleted account, blank what the automatic check missed and mark it done in one go: `{"message": "My neighbour [name removed] says it works", "privacyChecked": true}`. |
| `PATCH /api/admin/feedback/{id}/comments/{commentId}` | Body `{"body": "..."}`. Replaces the text of a reply or note, e.g. to blank a name. **404** if the report has no such comment. |
| `PUT /api/admin/feedback/{id}/assignee` | Body `{"adminId": 1}`. **400** unless that account is an active admin. |
| `DELETE /api/admin/feedback/{id}/assignee` | Leaves it with nobody. |
| `POST /api/admin/feedback/{id}/comments` | Body `{"body": "Thanks, fixed.", "internal": false}`. A reply (the sender sees it) or, with `"internal": true`, a note only admins see. **201** with the whole report. |

Queue filters (all optional): `status` (repeatable: `new`, `in_review`, `resolved`, `dismissed`, or `open` = new + in_review, the default, or `all`), `priority`, `category`, `assignee` (`me`, `none` or a user ID), `privacyCheck=needed` (only feedback from deleted accounts still waiting for a privacy check; `status` then defaults to `all`), `limit` (1 to 100, default 50) and `offset`.

Each item has `feedbackId, category, subject, status, priority, sender, assignedTo, computerId, appName, os, commentCount, createdAt, updatedAt, privacyCheckNeeded`. `sender` and `assignedTo` are `{"userId", "displayName", "email"}`; for a logged-out sender only `email` is set (and only if they left one).

### Admin: users and the audit log

Admins only; changes need the CSRF token.

| Request | What it does |
|---|---|
| `GET /api/admin/users` | Accounts, oldest first. Filters: `q` (part of an email or name), `role` (`user`, `admin`), `status` (`active`, `inactive`, `all`, the default), `limit`, `offset`. Never includes password hashes. |
| `GET /api/admin/users/{id}` | One account, how many computers and apps it has saved and feedback it has sent, and the 20 latest admin actions on it (`history`). |
| `POST /api/admin/users/{id}/suspend` | Optional body `{"reason": "..."}`. Blocks logging in and ends their current logins. |
| `POST /api/admin/users/{id}/reactivate` | Lets a suspended (or self-deactivated) account log in again. Not a deleted one. |
| `PUT /api/admin/users/{id}/role` | Body `{"role": "admin"}` or `{"role": "user"}`. Ends their current logins, so the new role applies straight away. |
| `POST /api/admin/users/{id}/password-reset` | Sets a random temporary password (e.g. `k7Qm-3xTa-Rp9w-Hs2E`) and returns it **once**; only its hash is stored. Ends their logins; they must choose a new password when they next log in. |
| `PATCH /api/admin/users/{id}` | Body `{"displayName", "email"}` (either or both). **409** if the email belongs to another account. Changing the email ends their logins. |
| `DELETE /api/admin/users/{id}` | Deletes the account permanently, e.g. when the person emails to ask (see [Deactivating or deleting an account](#deactivating-or-deleting-an-account)). **200** with the deleted account (`"deleted": true`). |
| `GET /api/admin/audit` | Every admin action, newest first. Filters: `userId` (actions on that account), `adminId` (actions by that admin), `limit`, `offset`. |

**Rules** (breaking one gives **409** with the reason):
- **Not on yourself.** Use your own account settings instead.
- **Other admins can only be demoted.** Suspending, resetting the password of, or editing another admin needs their admin role removed first, so one admin can't quietly take over another's account. That step is logged too.
- **Never the last admin.** The last active admin can't be demoted or suspended.
- **Deleted accounts are final.** Nothing about a deleted account can be changed (each account has `"deleted": true` or `false`).
- Changes that change nothing (suspending a suspended account, say) are accepted and not logged.

**The audit log** (`app.admin_audit_log`) records who did what to whom and when: `suspend`, `reactivate`, `role_change` ("role user -> admin"), `password_reset` (never the password), `account_edit` ("email old -> new") and `account_delete` (counts only), plus the hardware and software actions below (`hardware_create`, `_update`, `_approve`, `_delete`, `_export`, and the same for `software_`). Each change and its log entry are saved in one transaction. The website's database login can add entries but not change or delete them (`04_roles.sql`), so the history can't be rewritten. The one exception is blanking a deleted account's personal details (above).

### Admin: adding hardware

The website can't write to the catalogue: only the data pipeline can, because it also works out which apps each computer runs. So admins propose computers here, and the pipeline adds them. An entry moves **draft → approved → imported**:

1. **Draft:** `POST /api/admin/hardware` with a `HardwareEntry` (see `dto/HardwareEntry.java` for every field). Only `model` is needed to save a draft; the response lists every `issue` that would stop it being approved, e.g. `{"field": "features.batteryWh", "message": "is required"}`.
2. **Approved:** `POST /api/admin/hardware/{id}/approve` only works with **no issues** (otherwise **422** with the list). Editing an approved entry puts it back to draft, so it has to pass again.
3. **Export:** `GET /api/admin/hardware/export` gives a file of every approved entry that still passes. Save it in `pipeline_source/computers/submissions/` and run `python run_all.py`.
4. **Imported:** the pipeline checks every entry again (`computers/import_submissions.py`), adds the ones that pass with new computer IDs and verdicts, and lists any it skipped with the reasons. Refresh the Docker data (see *Running it*). The website then shows those entries as `imported`, with the `computerId` each became. From then on they can't be edited or deleted; changes go through the pipeline's data.

| Request | What it does |
|---|---|
| `GET /api/admin/hardware?status=draft` | Submissions (`draft`, `approved`, `imported` or `all`, the default), most recently changed first, each with its `issueCount`. |
| `GET /api/admin/hardware/{id}` | One submission: the entry, its issues, who created and approved it, and `computerId` once imported. |
| `POST /api/admin/hardware` | Save a new draft. **201**; **409** if another submission has the same model name. |
| `PUT /api/admin/hardware/{id}` | Replace the entry (an approved one goes back to draft). **409** once imported. |
| `POST /api/admin/hardware/{id}/approve` | Approve it. **422** with the issues if it isn't ready. |
| `DELETE /api/admin/hardware/{id}` | Delete a draft or approved entry. **409** once imported. |
| `GET /api/admin/hardware/export` | The file for the pipeline (`approved-YYYY-MM-DD.json`). |
| `GET /api/admin/hardware/options` | The allowed values for the coded fields (form factors, Windows editions, upgrade codes, Wi-Fi standards...), for building a form. |

**What "compliant" means** (`HardwareEntryValidator`, repeated in Python by `import_submissions.py`):
- **Everything required is there and in range:** brand, model, year, form factor, OS (with a Windows edition and version 10 or 11, or a macOS version), CPU, boost clock, RAM, storage and its type, and a source link.
- **The parts exist and fit together:** the CPU and GPU are in the parts database. Apple silicon only goes in Apple Macs, and Snapdragon chips only with Windows. A CPU without built-in graphics needs a separate GPU, and a separate GPU needs its memory size.
- **Upgrades suit the form factor:** a laptop can't have a socketed CPU, a GPU slot or desktop DIMM slots. Maximum RAM can't be below the RAM fitted.
- **Features:** laptops need a screen size, a battery and Wi-Fi; desktops have no battery. Port counts run from 0 to 20, with no more Thunderbolt ports than USB-C. There's a confidence level, and at least one source link.
- **Nothing is duplicated:** the model isn't already in the catalogue or in another submission.

Every create, edit, approval, deletion and export goes in the audit log (`GET /api/admin/audit?submissionId=…`).

### Admin: adding and editing software

Software works like hardware: admins propose a change, and the pipeline makes it. A submission is either a **new** app or an **edit** of an app already in the catalogue (its requirements, category, type or notes). It moves **draft → approved → imported** in the same way, and the endpoints mirror the hardware ones under `/api/admin/software`.

- **To start an edit**, `GET /api/admin/software/current/{appId}` gives the app as an entry, filled in from the catalogue. Change what you need and `POST` it. An edit **can't rename** the app, because the pipeline gives each app its ID by name (saved apps and feedback point at that ID).
- **Requirements** are given per OS (one row each for Windows, macOS and Linux, with `availability` Native, Command line only, Browser or Not available). The minimum and recommended CPU and GPU can be **parts from the database** (`cpuComponentIds`, up to 3 alternatives, plus cores and AVX2; `gpuComponentIds` plus DirectX and "certified GPU"). The site can then compare them with any computer by benchmark score. Or they can be **the vendor's wording** (`cpuText` / `gpuText`) when it doesn't name a model.
- **The response shows a `preview`:** the rows the pipeline will write, with the CPU and GPU wording built from the parts (e.g. "Intel Core i5-8400 @ 2.80GHz or AMD Ryzen 5 2600, 4 cores"). For an edit it also shows the `current` rows.
- **One open submission per app.** A second change to the same app gets **409** until the first is imported or deleted.
- **Imported** means the catalogue now shows the change. For a new app, its name is in the catalogue (the response then has its new `appId`). For an edit, the app's rows match the preview. Changes to fields the website can't see (the OS version number, SSD, app type, the app's notes) aren't visible in the catalogue, so an edit must change something that is.

| Request | What it does |
|---|---|
| `GET /api/admin/software?status=draft` | Submissions (`draft`, `approved`, `imported` or `all`), most recently changed first, each with its `kind` and `issueCount`. |
| `GET /api/admin/software/current/{appId}` | An app from the catalogue as an edit entry, to start an edit from. **404** if there's no such app. |
| `GET /api/admin/software/{id}` | One submission: the entry, its issues, the `preview` (and `current` rows for an edit), and who created and approved it. |
| `POST /api/admin/software` | Save a new draft (only `kind` and `appName` are needed). **201**; **409** if the app already has an open submission. |
| `PUT /api/admin/software/{id}` | Replace the entry (an approved one goes back to draft). **409** once imported. |
| `POST /api/admin/software/{id}/approve` | Approve it. **422** with the issues if it isn't ready. |
| `DELETE /api/admin/software/{id}` | Delete a draft or approved entry. **409** once imported. |
| `GET /api/admin/software/export` | The file for the pipeline (`software-YYYY-MM-DD.json`): save it in `pipeline_source/software/submissions/` and run `python run_all.py`. |
| `GET /api/admin/software/options` | Categories, app types, OSes, availability values and DirectX versions, for building a form. |

**What "compliant" means** (`SoftwareEntryValidator`, repeated in Python by `software/import_software.py`):
- **The right app:** a new app isn't already in the catalogue. An edit names an app that is (and isn't retired), and keeps its name.
- **About the app:** a category and app type from the lists (an edit can leave the type out to keep it), and a source link.
- **One row per OS,** and the app is available on at least one. Where it only runs in a browser or isn't available, there are no requirements.
- **Numbers in range,** and recommended at least the minimum. That includes the parts: the slowest recommended CPU or GPU must score at least the slowest minimum one. The CPUs and GPUs exist in the parts database. DirectX is only for Windows, "Apple silicon only" only for macOS, and the OS version number is 7–11 for Windows or 10–30 for macOS.
- **An edit changes something** the catalogue shows.

The pipeline step runs after `merge_reverify.py` and before `add_benchmarks.py`. It writes the entries into `applications.csv` and `requirements_by_os.csv`, and tells `add_benchmarks.py` which benchmark parts each new requirement names, so they get scores and verdicts like every other app. See `pipeline_source/software/submissions/README.md`.

## Screen, battery, ports and wireless data

These come from `catalogue.computer_feature`, one row per computer, kept separate so the `computer` table and everything that reads it are unchanged. The values were researched per computer from manufacturer spec sheets (Apple Tech Specs, HP QuickSpecs, Lenovo PSREF, Dell spec sheets…) and notebookcheck reviews, and a sample was then checked independently. Each row keeps its sources (`spec_source`), any caveats (`spec_notes`) and a `spec_confidence`:

- **high**: the manufacturer's spec for this exact model;
- **medium**: a reliable review, or the model comes in variants (battery size, wireless card) and the most common one was used;
- **low**: couldn't be confirmed.

The data lives in the pipeline at `pipeline_source/computers/computer_features.json` and goes through the usual route (`build_db.py` → `export_load_csvs.py` → `docker/initdb/load/computer_feature.csv`).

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

The CPU/GPU features follow the same pattern, in their own classes so the classes above are unchanged:

```mermaid
classDiagram
    direction TB
    class ComponentController {
        +search(String q, String type, int limit) List~ComponentSummary~
        +listAll(String type) List~ComponentSummary~
        +get(String componentId) ComponentSummary
        +software(String componentId, String os, List~String~ apps) ComponentCheck
    }
    class UpgradeController {
        +upgrades(String computerId, String app, String target, int limit) UpgradeAdvice
    }
    class ComponentService { <<interface>> }
    class UpgradeService { <<interface>> }
    class PartChecks { +check(ComponentSummary, PartRequirement) AppPartCheck }
    class ComponentDao {
        <<interface>>
        +searchComponents(String type, List~String~ words, int limit)
        +listComponents(String type)
        +findComponent(String componentId)
        +findPartRequirements(String os, List~String~ appNames)
        +findComputerParts(String computerId)
        +findUpgradeCandidates(String type, List~String~ segments, int minScore, BigDecimal minVramGb, String brand)
    }
    ComponentController --> ComponentService
    UpgradeController --> UpgradeService
    ComponentService <|.. ComponentServiceImpl
    UpgradeService <|.. UpgradeServiceImpl
    ComponentServiceImpl --> PartChecks
    ComponentServiceImpl --> ComponentDao
    UpgradeServiceImpl --> ComponentDao
    UpgradeServiceImpl --> CatalogueDao : today's verdict and issues
    ComponentDao <|.. SqlComponentDao : default profile
    ComponentDao <|.. InMemoryComponentDao : in-memory profile
```

| Package | Contents |
|---|---|
| `controller` | HTTP only: reading the request, validation, and choosing the status code |
| `service` | Rules, for example removing duplicate app names, rejecting unknown ones, and returning 404 for missing computers |
| `dao` | Data access. `SqlCatalogueDao` holds the group's SQL from `05_queries.sql` (kept with the group's database documents, not in this repo). `InMemoryCatalogueDao` does the same queries in Java |
| `dto` | Request and response records. Each response matches one query's `SELECT` list, so no entity class is needed |
| `model` | Internal records the services work with (`PartRequirement`, `ComputerParts`, `UserAccount`); never returned as-is |
| `security` | The logged-in user (`AccountPrincipal`), looking accounts up by email for Spring Security, `SessionLogin` (stores a login in the session), `CurrentUser` (checks on every request that the account is still open, and for admin pages that it's still an admin) and `RateLimiter` (the hourly feedback limit) |
| `exception` | Custom exceptions and `ApiExceptionHandler`, which turns them into JSON errors |
| `config` | `SecurityConfig` (access rules, sessions, CSRF, password hashing) and `CorsConfig` (which websites may call the API) |

**How the SQL differs from `05_queries.sql`:** queries use `:named` JDBC parameters, and lists are sent as real `text[]` arrays. "No filter" is an empty list instead of NULL. `LIMIT` is a parameter, and `computer_id` is an extra sort key so that ties always come back in the same order.

## CI

`.github/workflows/ci.yml` runs on GitHub (the repository's **Actions** tab) for every pull request and every push to `main`. Each kind of test is its own check (see `TESTING.md` at the top of the repository):

1. **Unit tests:** `mvn verify -Dgroups=unit`, plus the Python build-check tests (`pipeline_source/parts/test_build_checks.py`).
2. **Integration tests:** `mvn verify -Dgroups=integration`. GitHub's machines have Docker, so the PostgreSQL tests run too.
3. **Regression tests:** `mvn verify -Dgroups=regression`.
4. **Coverage:** combines the unit and integration runs' coverage. The run's summary page shows it by package, and the **coverage-report** artifact has the full report.
5. **Smoke test:** builds the image, starts it with a fresh database using `docker-compose.yml`, and runs `tests/smoke/smoke_test.py` against it: the app answers, the website is served, the data loaded, the searches work, and logins and the security rules are on. See `TESTING.md`.
6. **Docker image:** builds the backend's image for Intel/Windows PCs and Apple silicon Macs. On `main` it's published as `ghcr.io/cricket422/hardware-api:latest` (and tagged with the commit), which `docker compose pull` fetches, but only once every other check has passed. Pull requests only check that it builds.

A red cross on a pull request means don't merge it yet: open **Details** to see which step failed. If a Java test failed, the run's **Artifacts** has the test reports.

One-off settings on GitHub (repository admin):

- **Protect `main`:** *Settings → Branches → Add rule* for `main`: require a pull request, and require the **Unit tests**, **Integration tests**, **Regression tests**, **Coverage**, **Smoke test** and **Docker image** checks to pass. Nothing that breaks the build can then reach `main`.
- **Who can pull the image:** after the first run on `main`, the image is under the owner's *Packages*. It's linked to this repository, so it's as private as the repository. To let anyone (including the module leader) pull it without logging in, open the package's *Package settings → Change visibility → Public*. It contains only the backend, with no real passwords or keys.

## Tests

Run `mvn test`, or right-click `src/test/java` in IntelliJ and choose **Run 'All Tests'**. Every test class is marked `@UnitTest` or `@IntegrationTest` (and tests that pin down a fixed bug also `@RegressionTest`), so one kind can be run on its own, e.g. `mvn test -Dgroups=unit`. `TESTING.md` at the top of the repository explains the kinds, how to run each, and the rules for new tests. `mvn verify` also writes a coverage report to `target/site/jacoco/index.html`.

- **`ApiEndpointsTest`** sends HTTP requests through the whole app, with the in-memory DAO. It covers every endpoint, status code and error body.
- **`CatalogueDaoContractTest`** is one set of checks that both DAOs must pass. The expected answers came from running the group's SQL on the sample data in PostgreSQL. It's run by:
  - **`InMemoryCatalogueDaoTest`**, which always runs;
  - **`SqlCatalogueDaoTest`**, which runs the real SQL in a throwaway PostgreSQL 16 using Docker (Testcontainers). It's **skipped if Docker isn't running**, so install Docker Desktop to include it.
- **`AuthEndpointsTest`** covers registering, logging in and out, and `/api/me`, including duplicate emails, wrong passwords and session IDs changing on login. **`AccountEndpointsTest`** covers changing the name and password and closing the account, including a closed account being logged out in every browser. **`UserDaoContractTest`** (run by `InMemoryUserDaoTest` and `SqlUserDaoTest`) checks both account stores the same way as the catalogue.
- **`WishlistEndpointsTest`** and **`WishlistDaoContractTest`** (run by `InMemoryWishlistDaoTest` and `SqlWishlistDaoTest`) cover the wishlist: adding (including twice), notes, removing, users only reaching their own items, and how parts fit a saved build.
- **`SavedBuildEndpointsTest`** and **`SavedBuildDaoContractTest`** (run by `InMemorySavedBuildDaoTest` and `SqlSavedBuildDaoTest`) cover saved PC builds: saving, listing, replacing and deleting, the limits, users only reaching their own builds, checking a build against your saved apps, and the history. **`BuildEditsTest`** covers working out what changed between two versions of a build. **`PcBuildUpgradeEndpointsTest`** covers build upgrades: the least powerful parts that are enough, cards the power supply can't run, RAM of the board's type, adding to the RAM you have, CPUs that don't fit the board, and bad input.
- **`SavedItemsEndpointsTest`**, **`SavedItemsDaoContractTest`** (run by `InMemorySavedItemsDaoTest` and `SqlSavedItemsDaoTest`) and **`UpgradeAdjustmentsTest`** cover saved computers and apps, including that users can't reach each other's items and how upgrades change verdicts.
- **`FeedbackEndpointsTest`**, **`FeedbackDaoContractTest`** (run by `InMemoryFeedbackDaoTest` and `SqlFeedbackDaoTest`), **`FeedbackRateLimitTest`** and **`RateLimiterTest`** cover sending feedback logged in and out, following it up, replies versus internal notes, and the hourly limit.
- **`AdminFeedbackEndpointsTest`** covers the admin queue: who can use it, filters, paging, status changes, assigning only to admins, and replies versus internal notes.
- **`AccountDeletionEndpointsTest`**, **`AccountErasureTest`** and **`PersonalDetailsRedactorTest`** cover deactivating and deleting accounts: what's deleted and what's kept, feedback being blanked, unlinked and flagged, the admin privacy check, the audit log, the rules (wrong password, last admin, deleted accounts being final), and the automatic blanking leaving hardware names like `RTX 4070` alone. The DAO contract tests check each store's part (`erase`, `deleteAllForUser`, `anonymise`, `eraseDetails`) in memory and in PostgreSQL.
- **`AdminUserEndpointsTest`**, **`UserDaoContractTest`** and **`AuditDaoContractTest`** (each run in memory and against PostgreSQL) cover managing users: every rule, logins ending after suspension, role changes and password resets, the temporary-password flow, unique emails and the audit log.
- **`HardwareEntryValidatorTest`**, **`AdminHardwareEndpointsTest`** and **`SubmissionDaoContractTest`** (in memory and against PostgreSQL) cover adding hardware: every compliance rule, the draft → approved → imported workflow, the export file, and imported entries being locked.
- **`SoftwareEntryValidatorTest`**, **`SoftwareTextTest`**, **`AdminSoftwareEndpointsTest`** and **`SoftwareSubmissionDaoContractTest`** (in memory and against PostgreSQL) do the same for software: every rule, the wording built for the pipeline (which `software/import_software.py` must build identically), filling in an edit from the catalogue, one open submission per app, and new apps and edits showing as imported.
- **`SecurityRulesTest`** checks the access rules above: what's public, what needs a login or the admin role, CSRF, CORS and password hashing.
- **`HardwareFilterEndpointsTest`** and **`HardwareFilterContractTest`** (run by `InMemoryHardwareFilterTest` and `SqlHardwareFilterTest`) cover the storage, screen, battery, port and wireless filters, `GET /api/computers/{id}`, and that requests with only the original filters behave as before.
- **`PcBuilderEndpointsTest`**, **`PcPartDaoContractTest`** (run by `InMemoryPcPartDaoTest` and `SqlPcPartDaoTest`), **`BuildChecksTest`** and **`KnownBuildsTest`** cover the PC builder: searching and checking against picked parts, every compatibility rule, and the shared example builds. **`BuildSoftwareChecksTest`** covers what a build can run: the worst-part rule, RAM and storage totals, and builds without a graphics card. **`BuildRecommendationRulesTest`** and **`PcBuildRecommendationEndpointsTest`** cover suggested builds: the needs and floors, picking parts that fit, and the target rule.
- **`ComponentEndpointsTest`**, **`ComponentDaoContractTest`** (run by `InMemoryComponentDaoTest` and `SqlComponentDaoTest`), **`PartChecksTest`** and **`UpgradeRulesTest`** do the same for the CPU/GPU features. The last two test the verdict rules and the socket matching on their own.

To rebuild the sample data from a newer `hardware.db`, run `python3 tools/make_sample_catalogue.py path/to/hardware.db` (`python` on Windows). If the verdicts change, the expected values in `CatalogueDaoContractTest` may need updating. The PC parts sample (`sample-pc-parts.json`) comes from `python3 tools/make_sample_parts.py`, after the parts pipeline has run.
