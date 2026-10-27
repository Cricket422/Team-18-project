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
