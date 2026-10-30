-- Hardware compatibility database
-- Written for SQLite; uses only standard SQL types and constraints, so it ports to PostgreSQL/MySQL with minor changes
-- (TEXT -> VARCHAR, INTEGER booleans -> BOOLEAN).
--
-- Compatibility is pre-computed by the build pipeline (requirements + benchmark scores + rule engine) and stored here,
-- so the web app only needs simple lookups and joins. Re-run the pipeline and reload when requirements or computers change.

PRAGMA foreign_keys = ON;

-- ---------------------------------------------------------------- reference
CREATE TABLE verdict_type (
    verdict      TEXT PRIMARY KEY,
    sort_rank    INTEGER NOT NULL UNIQUE,      -- 1 = best
    runs         INTEGER NOT NULL CHECK (runs IN (0, 1)),   -- 1 = the user can use the app on this computer
    description  TEXT NOT NULL
);

-- ---------------------------------------------------------------- software
CREATE TABLE application (
    app_id    INTEGER PRIMARY KEY,
    app_name  TEXT NOT NULL UNIQUE,
    category  TEXT NOT NULL
);

-- What each app needs, per operating system. Shown to the user in query 3.
CREATE TABLE app_requirement (
    app_id          INTEGER NOT NULL REFERENCES application(app_id),
    os              TEXT    NOT NULL CHECK (os IN ('Windows', 'macOS', 'Linux')),
    availability    TEXT    NOT NULL CHECK (availability IN ('Native', 'Browser', 'Command line only', 'Not available')),
    os_versions     TEXT,
    min_cpu         TEXT,
    min_ram_gb      REAL,
    min_gpu         TEXT,
    min_vram_gb     REAL,
    min_storage_gb  REAL,
    rec_cpu         TEXT,
    rec_ram_gb      REAL,
    rec_gpu         TEXT,
    rec_vram_gb     REAL,
    rec_storage_gb  REAL,
    notes           TEXT,
    source_url      TEXT,
    PRIMARY KEY (app_id, os)
);

-- ---------------------------------------------------------------- hardware
CREATE TABLE computer (
    computer_id      TEXT PRIMARY KEY,                      -- 'C001'
    brand            TEXT NOT NULL,
    model            TEXT NOT NULL,
    year             INTEGER NOT NULL,
    form_factor      TEXT NOT NULL CHECK (form_factor IN ('laptop', 'desktop')),
    os               TEXT NOT NULL CHECK (os IN ('Windows', 'macOS')),
    os_version_max   REAL NOT NULL,                         -- newest OS version it can officially run
    windows_edition  TEXT,                                  -- 'Home', 'Pro', 'Home (S mode)'; NULL for Macs
    architecture     TEXT NOT NULL CHECK (architecture IN ('x86-64', 'Arm64 (Windows on Arm)', 'Apple silicon')),
    cpu_name         TEXT NOT NULL,
    cpu_cores        INTEGER,
    cpu_mark         INTEGER,                               -- PassMark CPU Mark
    gpu_name         TEXT,
    gpu_type         TEXT,
    vram_gb          REAL,                                  -- NULL = integrated / unified memory
    g3d_mark         INTEGER,                               -- PassMark G3D Mark (NULL for Apple GPUs)
    ram_gb           REAL NOT NULL,
    storage_gb       REAL NOT NULL,
    storage_type     TEXT NOT NULL,
    -- upgradeability (used by query 3)
    ram_upgrade      TEXT NOT NULL,                         -- 'Soldered (not upgradeable)', '2 SO-DIMM slots', ...
    ram_max_gb       REAL,                                  -- most RAM it supports (NULL = not known)
    storage_upgrade  TEXT NOT NULL,
    gpu_upgrade      TEXT NOT NULL,
    cpu_upgrade      TEXT NOT NULL,
    config_source    TEXT,
    upgrade_source   TEXT
);

-- Screen, battery, ports and wireless for each computer (one row per computer), for the hardware search.
-- Port columns are counts; thunderbolt_ports counts the USB-C ports that also do Thunderbolt/USB4.
-- NULL display/battery = the computer has none (desktops). Data: computers/computer_features.json.
CREATE TABLE computer_feature (
    computer_id            TEXT PRIMARY KEY REFERENCES computer(computer_id),
    display_in             REAL CHECK (display_in > 0),
    battery_wh             REAL CHECK (battery_wh > 0),
    battery_claimed_hours  REAL CHECK (battery_claimed_hours > 0),
    usb_c_ports            INTEGER NOT NULL DEFAULT 0 CHECK (usb_c_ports >= 0),
    thunderbolt_ports      INTEGER NOT NULL DEFAULT 0 CHECK (thunderbolt_ports BETWEEN 0 AND usb_c_ports),
    usb_a_ports            INTEGER NOT NULL DEFAULT 0 CHECK (usb_a_ports >= 0),
    hdmi_ports             INTEGER NOT NULL DEFAULT 0 CHECK (hdmi_ports >= 0),
    displayport_ports      INTEGER NOT NULL DEFAULT 0 CHECK (displayport_ports >= 0),
    ethernet_ports         INTEGER NOT NULL DEFAULT 0 CHECK (ethernet_ports >= 0),
    sd_card_slots          INTEGER NOT NULL DEFAULT 0 CHECK (sd_card_slots >= 0),
    headphone_jacks        INTEGER NOT NULL DEFAULT 0 CHECK (headphone_jacks >= 0),
    wifi_standard          TEXT CHECK (wifi_standard IN ('Wi-Fi 4', 'Wi-Fi 5', 'Wi-Fi 6', 'Wi-Fi 6E', 'Wi-Fi 7')),
    bluetooth_version      REAL CHECK (bluetooth_version > 0),
    spec_confidence        TEXT NOT NULL CHECK (spec_confidence IN ('high', 'medium', 'low')),
    spec_source            TEXT,
    spec_notes             TEXT
);

-- Each app's CPU/GPU requirements as numbers, per OS: used to check a single CPU or GPU against an app,
-- and to suggest upgrade parts. One row per app_requirement row. NULL = not stated / not applicable.
CREATE TABLE part_requirement (
    app_id                      INTEGER NOT NULL,
    os                          TEXT    NOT NULL,
    min_cpu_score               INTEGER,           -- PassMark CPU Mark of the vendor's minimum CPU
    rec_cpu_score               INTEGER,
    min_cpu_cores               INTEGER,
    min_cpu_ghz                 REAL,              -- not checkable from a CPU alone (no clock data); reported as not checked
    requires_avx2               INTEGER CHECK (requires_avx2 IN (0, 1)),
    requires_sse42              INTEGER CHECK (requires_sse42 IN (0, 1)),
    requires_virtualisation     INTEGER CHECK (requires_virtualisation IN (0, 1)),
    requires_apple_silicon      INTEGER CHECK (requires_apple_silicon IN (0, 1)),
    rec_requires_apple_silicon  INTEGER CHECK (rec_requires_apple_silicon IN (0, 1)),
    min_gpu_score               INTEGER,           -- PassMark G3D Mark of the vendor's minimum GPU
    rec_gpu_score               INTEGER,
    min_vram_shared_ok          INTEGER CHECK (min_vram_shared_ok IN (0, 1)),   -- 1 = integrated graphics count for min_vram_gb
    rec_vram_shared_ok          INTEGER CHECK (rec_vram_shared_ok IN (0, 1)),
    min_directx                 REAL,
    min_opengl                  REAL,
    requires_vulkan_1_3         INTEGER CHECK (requires_vulkan_1_3 IN (0, 1)),
    requires_metal              INTEGER CHECK (requires_metal IN (0, 1)),
    requires_certified_gpu      INTEGER CHECK (requires_certified_gpu IN (0, 1)),
    PRIMARY KEY (app_id, os),
    FOREIGN KEY (app_id, os) REFERENCES app_requirement(app_id, os)
);

-- Stand-alone CPUs and GPUs with their benchmark scores (from cpu_benchmarks.csv / gpu_benchmarks.csv).
-- component_id is built from the part's name ('gpu-geforce-rtx-3060'), so it stays the same across rebuilds.
CREATE TABLE component (
    component_id        TEXT PRIMARY KEY,
    component_type      TEXT    NOT NULL CHECK (component_type IN ('cpu', 'gpu')),
    name                TEXT    NOT NULL,
    brand               TEXT    NOT NULL,
    segment             TEXT    NOT NULL,          -- CPU: 'Desktop', 'Laptop / low-power', 'Apple silicon', 'Arm (Windows)'
                                                   -- GPU: 'Discrete', 'Laptop', 'Integrated', 'Workstation'
    score               INTEGER NOT NULL,          -- PassMark CPU Mark (CPUs) or G3D Mark (GPUs)
    single_thread_mark  INTEGER,                   -- CPUs only, where collected
    cores               INTEGER,                   -- CPUs only
    threads             INTEGER,                   -- CPUs only
    vram_gb             REAL,                      -- GPUs only; NULL = integrated (shared memory)
    integrated_gpu      TEXT,                      -- CPUs only: the built-in graphics, if any
    match_key           TEXT    NOT NULL,          -- normalised name used for matching and search ranking
    aliases             TEXT,                      -- other names, separated by '|'
    source              TEXT
);

-- ---------------------------------------------------------------- results
-- One row per computer x app x OS. Windows x86 PCs also have rows for os = 'Linux' (is_native_os = 0).
CREATE TABLE compatibility (
    computer_id   TEXT    NOT NULL REFERENCES computer(computer_id),
    app_id        INTEGER NOT NULL REFERENCES application(app_id),
    os            TEXT    NOT NULL CHECK (os IN ('Windows', 'macOS', 'Linux')),
    is_native_os  INTEGER NOT NULL CHECK (is_native_os IN (0, 1)),   -- 1 = the OS the computer ships with
    verdict       TEXT    NOT NULL REFERENCES verdict_type(verdict),
    detail        TEXT,                                  -- reasons, for 'Fails minimum' / 'Inconclusive'
    caveats       TEXT,                                  -- notes that don't stop it running (S mode, Arm emulation, ...)
    upgrade_path  TEXT CHECK (upgrade_path IN ('Yes', 'Possibly', 'Unknown', 'No')),  -- only for 'Fails minimum'
    PRIMARY KEY (computer_id, app_id, os),
    FOREIGN KEY (app_id, os) REFERENCES app_requirement(app_id, os)
);

-- Each failed (or unconfirmable) component, and whether it can be upgraded. Used by query 3.
CREATE TABLE compatibility_issue (
    computer_id       TEXT    NOT NULL,
    app_id            INTEGER NOT NULL,
    os                TEXT    NOT NULL,
    issue_no          INTEGER NOT NULL,
    issue_type        TEXT    NOT NULL CHECK (issue_type IN ('fail', 'unknown')),
    component         TEXT    NOT NULL CHECK (component IN ('os_version', 'os_edition', 'architecture', 'cpu', 'ram', 'gpu', 'storage')),
    problem           TEXT    NOT NULL,
    required          TEXT,
    computer_has      TEXT,
    upgrade_possible  TEXT CHECK (upgrade_possible IN ('Yes', 'Possibly', 'Unknown', 'No')),   -- NULL for 'unknown' issues
    upgrade_note      TEXT,
    PRIMARY KEY (computer_id, app_id, os, issue_no),
    FOREIGN KEY (computer_id, app_id, os) REFERENCES compatibility(computer_id, app_id, os)
);

-- ---------------------------------------------------------------- indexes for the four queries
CREATE INDEX ix_compat_app      ON compatibility (app_id, is_native_os, verdict);     -- query 1
CREATE INDEX ix_compat_computer ON compatibility (computer_id, is_native_os);         -- queries 2, 3
CREATE INDEX ix_computer_filter ON computer (brand, os, form_factor);                 -- query 4
