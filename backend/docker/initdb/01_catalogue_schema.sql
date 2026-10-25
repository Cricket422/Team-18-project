-- Hardware catalogue (PostgreSQL). Read-only for the website; rebuilt by the data pipeline via 03_load_catalogue.sql.
-- Same tables as the SQLite version, plus is_active on application/computer: anything dropped from the dataset is
-- retired (is_active = false) rather than deleted, because website data (saved computers, saved apps, feedback) points at it.

CREATE SCHEMA IF NOT EXISTS catalogue;
SET search_path = catalogue;

CREATE TABLE verdict_type (
    verdict      text PRIMARY KEY,
    sort_rank    smallint NOT NULL UNIQUE,
    runs         boolean  NOT NULL,          -- true = the user can use the app on this computer
    description  text     NOT NULL
);

CREATE TABLE application (
    app_id     integer PRIMARY KEY,          -- stable: assigned by the pipeline (ids/app_ids.csv), never reused
    app_name   text    NOT NULL UNIQUE,
    category   text    NOT NULL,
    is_active  boolean NOT NULL DEFAULT true
);

CREATE TABLE app_requirement (
    app_id          integer NOT NULL REFERENCES application(app_id),
    os              text    NOT NULL CHECK (os IN ('Windows', 'macOS', 'Linux')),
    availability    text    NOT NULL CHECK (availability IN ('Native', 'Browser', 'Command line only', 'Not available')),
    os_versions     text,
    min_cpu         text,
    min_ram_gb      numeric(6,2),
    min_gpu         text,
    min_vram_gb     numeric(6,2),
    min_storage_gb  numeric(8,2),
    rec_cpu         text,
    rec_ram_gb      numeric(6,2),
    rec_gpu         text,
    rec_vram_gb     numeric(6,2),
    rec_storage_gb  numeric(8,2),
    notes           text,
    source_url      text,
    PRIMARY KEY (app_id, os)
);

CREATE TABLE computer (
    computer_id      text PRIMARY KEY,       -- stable: 'C001', assigned by the pipeline (ids/computer_ids.csv), never reused
    brand            text NOT NULL,
    model            text NOT NULL UNIQUE,
    year             smallint NOT NULL,
    form_factor      text NOT NULL CHECK (form_factor IN ('laptop', 'desktop')),
    os               text NOT NULL CHECK (os IN ('Windows', 'macOS')),
    os_version_max   numeric(5,2) NOT NULL,
    windows_edition  text,
    architecture     text NOT NULL CHECK (architecture IN ('x86-64', 'Arm64 (Windows on Arm)', 'Apple silicon')),
    cpu_name         text NOT NULL,
    cpu_cores        smallint,
    cpu_mark         integer,
    gpu_name         text,
    gpu_type         text,
    vram_gb          numeric(5,2),
    g3d_mark         integer,
    ram_gb           numeric(6,2) NOT NULL,
    storage_gb       numeric(8,2) NOT NULL,
    storage_type     text NOT NULL,
    ram_upgrade      text NOT NULL,
    ram_max_gb       numeric(6,2),
    storage_upgrade  text NOT NULL,
    gpu_upgrade      text NOT NULL,
    cpu_upgrade      text NOT NULL,
    config_source    text,
    upgrade_source   text,
    is_active        boolean NOT NULL DEFAULT true
);

CREATE TABLE compatibility (
    computer_id   text    NOT NULL REFERENCES computer(computer_id),
    app_id        integer NOT NULL,
    os            text    NOT NULL,
    is_native_os  boolean NOT NULL,
    verdict       text    NOT NULL REFERENCES verdict_type(verdict),
    detail        text,
    caveats       text,
    upgrade_path  text CHECK (upgrade_path IN ('Yes', 'Possibly', 'Unknown', 'No')),
    PRIMARY KEY (computer_id, app_id, os),
    FOREIGN KEY (app_id, os) REFERENCES app_requirement(app_id, os)
);

CREATE TABLE compatibility_issue (
    computer_id       text     NOT NULL,
    app_id            integer  NOT NULL,
    os                text     NOT NULL,
    issue_no          smallint NOT NULL,
    issue_type        text     NOT NULL CHECK (issue_type IN ('fail', 'unknown')),
    component         text     NOT NULL CHECK (component IN ('os_version', 'os_edition', 'architecture', 'cpu', 'ram', 'gpu', 'storage')),
    problem           text     NOT NULL,
    required          text,
    computer_has      text,
    upgrade_possible  text CHECK (upgrade_possible IN ('Yes', 'Possibly', 'Unknown', 'No')),
    upgrade_note      text,
    PRIMARY KEY (computer_id, app_id, os, issue_no),
    FOREIGN KEY (computer_id, app_id, os) REFERENCES compatibility(computer_id, app_id, os) ON DELETE CASCADE
);

CREATE INDEX ix_compat_app      ON compatibility (app_id, is_native_os, verdict);
CREATE INDEX ix_compat_computer ON compatibility (computer_id, is_native_os);
CREATE INDEX ix_computer_filter ON computer (brand, os, form_factor) WHERE is_active;

INSERT INTO verdict_type VALUES
  ('Meets recommended',        1, true,  'Meets the vendor''s recommended specification'),
  ('Meets minimum',            2, true,  'Meets the minimum specification'),
  ('Runs in browser',          3, true,  'No app for this OS; use the web version'),
  ('Inconclusive',             4, false, 'Can''t tell from the published requirements'),
  ('Fails minimum',            5, false, 'Below the minimum specification'),
  ('Not available on this OS', 6, false, 'No version for this operating system');
