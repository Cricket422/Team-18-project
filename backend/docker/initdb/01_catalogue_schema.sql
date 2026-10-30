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

-- Each app's CPU/GPU requirements as numbers, per OS. Used to check a single CPU or GPU against an app
-- and to suggest upgrade parts. One row per app_requirement row; NULL = not stated / not applicable.
CREATE TABLE part_requirement (
    app_id                      integer NOT NULL,
    os                          text    NOT NULL,
    min_cpu_score               integer,       -- PassMark CPU Mark of the vendor's minimum CPU
    rec_cpu_score               integer,
    min_cpu_cores               smallint,
    min_cpu_ghz                 numeric(4,2),  -- can't be checked from a CPU alone (no clock data)
    requires_avx2               boolean,
    requires_sse42              boolean,
    requires_virtualisation     boolean,
    requires_apple_silicon      boolean,
    rec_requires_apple_silicon  boolean,
    min_gpu_score               integer,       -- PassMark G3D Mark of the vendor's minimum GPU
    rec_gpu_score               integer,
    min_vram_shared_ok          boolean,       -- true = integrated graphics count towards min_vram_gb
    rec_vram_shared_ok          boolean,
    min_directx                 numeric(4,1),
    min_opengl                  numeric(4,1),
    requires_vulkan_1_3         boolean,
    requires_metal              boolean,
    requires_certified_gpu      boolean,
    PRIMARY KEY (app_id, os),
    FOREIGN KEY (app_id, os) REFERENCES app_requirement(app_id, os)
);

-- Stand-alone CPUs and GPUs with benchmark scores. component_id is built from the part's name
-- ('gpu-geforce-rtx-3060'), so it stays the same across reloads; retired parts get is_active = false.
CREATE TABLE component (
    component_id        text PRIMARY KEY,
    component_type      text     NOT NULL CHECK (component_type IN ('cpu', 'gpu')),
    name                text     NOT NULL,
    brand               text     NOT NULL,
    segment             text     NOT NULL,   -- CPU: Desktop, Laptop / low-power, Apple silicon, Arm (Windows)
                                             -- GPU: Discrete, Laptop, Integrated, Workstation
    score               integer  NOT NULL,   -- PassMark CPU Mark (CPUs) or G3D Mark (GPUs)
    single_thread_mark  integer,
    cores               smallint,
    threads             smallint,
    vram_gb             numeric(5,2),        -- GPUs; NULL = integrated (shared memory)
    integrated_gpu      text,                -- CPUs: the built-in graphics, if any
    match_key           text     NOT NULL,
    aliases             text,                -- other names, separated by '|'
    source              text,
    is_active           boolean  NOT NULL DEFAULT true
);

-- Screen, battery, ports and wireless for each computer (one row per computer), for the hardware search.
-- Kept in its own table so the computer table and everything that reads it are unchanged.
-- Port columns are counts; a "must have" filter checks > 0. thunderbolt_ports counts the USB-C ports that also do
-- Thunderbolt/USB4, so it is never more than usb_c_ports. NULL display/battery = the computer has none (desktops).
CREATE TABLE computer_feature (
    computer_id            text PRIMARY KEY REFERENCES computer(computer_id),
    display_in             numeric(3,1) CHECK (display_in > 0),          -- built-in screen, inches
    battery_wh             numeric(5,1) CHECK (battery_wh > 0),          -- capacity: what the battery filter uses
    battery_claimed_hours  numeric(4,1) CHECK (battery_claimed_hours > 0), -- manufacturer's claim, for display only
    usb_c_ports            smallint NOT NULL DEFAULT 0 CHECK (usb_c_ports >= 0),
    thunderbolt_ports      smallint NOT NULL DEFAULT 0 CHECK (thunderbolt_ports BETWEEN 0 AND usb_c_ports),
    usb_a_ports            smallint NOT NULL DEFAULT 0 CHECK (usb_a_ports >= 0),
    hdmi_ports             smallint NOT NULL DEFAULT 0 CHECK (hdmi_ports >= 0),
    displayport_ports      smallint NOT NULL DEFAULT 0 CHECK (displayport_ports >= 0),
    ethernet_ports         smallint NOT NULL DEFAULT 0 CHECK (ethernet_ports >= 0),
    sd_card_slots          smallint NOT NULL DEFAULT 0 CHECK (sd_card_slots >= 0),
    headphone_jacks        smallint NOT NULL DEFAULT 0 CHECK (headphone_jacks >= 0),
    wifi_standard          text CHECK (wifi_standard IN ('Wi-Fi 4', 'Wi-Fi 5', 'Wi-Fi 6', 'Wi-Fi 6E', 'Wi-Fi 7')),  -- NULL = none
    bluetooth_version      numeric(2,1) CHECK (bluetooth_version > 0),   -- NULL = none
    spec_confidence        text NOT NULL CHECK (spec_confidence IN ('high', 'medium', 'low')),
    spec_source            text,
    spec_notes             text
);

CREATE INDEX ix_compat_app      ON compatibility (app_id, is_native_os, verdict);
CREATE INDEX ix_compat_computer ON compatibility (computer_id, is_native_os);
CREATE INDEX ix_computer_filter ON computer (brand, os, form_factor) WHERE is_active;
CREATE INDEX ix_component_type  ON component (component_type, score) WHERE is_active;

INSERT INTO verdict_type VALUES
  ('Meets recommended',        1, true,  'Meets the vendor''s recommended specification'),
  ('Meets minimum',            2, true,  'Meets the minimum specification'),
  ('Runs in browser',          3, true,  'No app for this OS; use the web version'),
  ('Inconclusive',             4, false, 'Can''t tell from the published requirements'),
  ('Fails minimum',            5, false, 'Below the minimum specification'),
  ('Not available on this OS', 6, false, 'No version for this operating system');
