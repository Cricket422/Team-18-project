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

-- ---- PC parts for "build your own PC" -------------------------------------------------------------------------
-- From BuildCores OpenDB (CC BY-NC-SA 4.0: the website must credit it), checked by pipeline_source/parts/import_parts.py.
-- * part holds what every part has; a table per type holds what only that type has, keyed by the same part_id
--   (supertype/subtype), so anything that saves a build can point at any part with one foreign key.
-- * part_id is BuildCores' own ID, so it stays the same across releases. A part dropped from a newer release is
--   retired (is_active = false), not deleted.
-- * Lists are rows (cooler_socket, case_board_size, case_psu_size); socket and board_size are lookup tables.
-- * A CPU's cores and threads and a graphics card's benchmark score come from component via component_id.
-- * NULL means "not known"; the compatibility checks answer "can't check" for it.

CREATE TABLE socket (
    socket  text PRIMARY KEY                    -- 'AM5', 'LGA 1700', ...
);

CREATE TABLE board_size (
    board_size  text PRIMARY KEY                -- 'ATX', 'Micro ATX', 'Mini-ITX', ...
);

CREATE TABLE part (
    part_id            uuid PRIMARY KEY,         -- BuildCores OpenDB ID
    part_type          text    NOT NULL CHECK (part_type IN
                           ('cpu', 'motherboard', 'ram', 'gpu', 'psu', 'case', 'cooler', 'storage')),
    name               text    NOT NULL,
    brand              text    NOT NULL,
    maker_url          text,                     -- the maker's product page, if known
    verified_listings  smallint NOT NULL CHECK (verified_listings >= 0),  -- retailer listings BuildCores verified
    is_active          boolean NOT NULL DEFAULT true,   -- false = dropped from a newer release (kept for saved builds)
    UNIQUE (part_id, part_type)                  -- lets each type table insist its part has the right type
);

CREATE TABLE part_cpu (
    part_id              uuid PRIMARY KEY,
    part_type            text NOT NULL DEFAULT 'cpu' CHECK (part_type = 'cpu'),
    socket               text NOT NULL REFERENCES socket,
    component_id         text NOT NULL REFERENCES component,   -- benchmark score, cores and threads live there
    tdp_w                smallint NOT NULL CHECK (tdp_w > 0),
    microarchitecture    text,
    core_family          text,
    integrated_graphics  text,                  -- NULL = none (needs a graphics card)
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

CREATE TABLE part_motherboard (
    part_id     uuid PRIMARY KEY,
    part_type   text NOT NULL DEFAULT 'motherboard' CHECK (part_type = 'motherboard'),
    socket      text NOT NULL REFERENCES socket,
    chipset     text NOT NULL,
    board_size  text NOT NULL REFERENCES board_size,
    ram_type    text NOT NULL CHECK (ram_type IN ('DDR2', 'DDR3', 'DDR4', 'DDR5')),
    ram_slots   smallint NOT NULL CHECK (ram_slots BETWEEN 1 AND 16),
    ram_max_gb  smallint NOT NULL CHECK (ram_max_gb > 0),
    sata_ports  smallint CHECK (sata_ports > 0),  -- NULL = not known
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

CREATE TABLE part_ram (
    part_id      uuid PRIMARY KEY,
    part_type    text NOT NULL DEFAULT 'ram' CHECK (part_type = 'ram'),
    ram_type     text NOT NULL CHECK (ram_type IN ('DDR2', 'DDR3', 'DDR4', 'DDR5')),
    sticks       smallint NOT NULL CHECK (sticks BETWEEN 1 AND 8),
    stick_gb     numeric(5,1) NOT NULL CHECK (stick_gb > 0),
    capacity_gb  numeric(6,1) GENERATED ALWAYS AS (sticks * stick_gb) STORED,
    speed_mts    smallint NOT NULL CHECK (speed_mts > 0),
    cas_latency  smallint,
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

CREATE TABLE part_gpu (
    part_id       uuid PRIMARY KEY,
    part_type     text NOT NULL DEFAULT 'gpu' CHECK (part_type = 'gpu'),
    component_id  text NOT NULL REFERENCES component,   -- benchmark score and memory size live there
    tdp_w         smallint NOT NULL CHECK (tdp_w > 0),
    length_mm     numeric(5,1) NOT NULL CHECK (length_mm > 0),
    slot_width    numeric(2,1),                         -- NULL = not known
    pcie_6_pin    smallint,                             -- power connectors it needs; all three NULL = not known
    pcie_8_pin    smallint,
    pcie_16_pin   smallint,                             -- 12VHPWR / 12V-2x6
    CHECK ((pcie_6_pin IS NULL) = (pcie_8_pin IS NULL) AND (pcie_8_pin IS NULL) = (pcie_16_pin IS NULL)),
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

CREATE TABLE part_psu (
    part_id      uuid PRIMARY KEY,
    part_type    text NOT NULL DEFAULT 'psu' CHECK (part_type = 'psu'),
    psu_size     text NOT NULL CHECK (psu_size IN ('ATX', 'SFX', 'SFX-L', 'TFX', 'Flex ATX')),
    wattage      smallint NOT NULL CHECK (wattage > 0),
    efficiency   text,
    modular      text,
    eps_8_pin    smallint,                              -- connectors it has; all three NULL = not known
    pcie_8_pin   smallint,
    pcie_16_pin  smallint,
    CHECK ((eps_8_pin IS NULL) = (pcie_8_pin IS NULL) AND (pcie_8_pin IS NULL) = (pcie_16_pin IS NULL)),
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

CREATE TABLE part_case (
    part_id         uuid PRIMARY KEY,
    part_type       text NOT NULL DEFAULT 'case' CHECK (part_type = 'case'),
    case_style      text,                               -- 'ATX Mid Tower', 'Mini ITX Tower', ...
    max_gpu_mm      numeric(5,1) NOT NULL CHECK (max_gpu_mm > 0),
    max_cooler_mm   numeric(5,1) CHECK (max_cooler_mm > 0), -- NULL = not known
    included_psu_w  smallint CHECK (included_psu_w > 0),-- NULL = no power supply included
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

CREATE TABLE case_board_size (                          -- the motherboard sizes a case takes (at least one)
    part_id     uuid REFERENCES part_case ON DELETE CASCADE,
    board_size  text REFERENCES board_size,
    PRIMARY KEY (part_id, board_size)
);

CREATE TABLE case_psu_size (                            -- the power supply sizes it takes; no rows = not known
    part_id   uuid REFERENCES part_case ON DELETE CASCADE,
    psu_size  text NOT NULL CHECK (psu_size IN ('ATX', 'SFX', 'SFX-L', 'TFX', 'Flex ATX')),
    PRIMARY KEY (part_id, psu_size)
);

CREATE TABLE part_cooler (
    part_id       uuid PRIMARY KEY,
    part_type     text NOT NULL DEFAULT 'cooler' CHECK (part_type = 'cooler'),
    water_cooled  boolean NOT NULL,
    height_mm     numeric(5,1) CHECK (height_mm > 0),       -- air coolers
    radiator_mm   numeric(5,1) CHECK (radiator_mm > 0),     -- water coolers
    CHECK (CASE WHEN water_cooled THEN radiator_mm IS NOT NULL AND height_mm IS NULL
                ELSE height_mm IS NOT NULL AND radiator_mm IS NULL END),
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

CREATE TABLE cooler_socket (                            -- the sockets a cooler fits (at least one)
    part_id  uuid REFERENCES part_cooler ON DELETE CASCADE,
    socket   text REFERENCES socket,
    PRIMARY KEY (part_id, socket)
);

CREATE TABLE part_storage (
    part_id       uuid PRIMARY KEY,
    part_type     text NOT NULL DEFAULT 'storage' CHECK (part_type = 'storage'),
    storage_type  text NOT NULL CHECK (storage_type IN ('SSD', 'HDD', 'SSHD')),
    drive_size    text NOT NULL CHECK (drive_size IN ('2.5in', '3.5in', 'M.2')),
    m2_length     text CHECK ((drive_size = 'M.2') = (m2_length IS NOT NULL)),  -- '2280', '2242', ...
    interface     text NOT NULL CHECK (interface IN ('SATA', 'NVMe')),
    capacity_gb   integer NOT NULL CHECK (capacity_gb > 0),
    CHECK (interface = 'SATA' OR drive_size = 'M.2'),
    FOREIGN KEY (part_id, part_type) REFERENCES part (part_id, part_type)
);

-- The lookups the compatibility checks make most
CREATE INDEX ix_cpu_socket        ON part_cpu (socket);
CREATE INDEX ix_board_socket      ON part_motherboard (socket, ram_type);
CREATE INDEX ix_cooler_socket     ON cooler_socket (socket);
CREATE INDEX ix_case_board_size   ON case_board_size (board_size);
CREATE INDEX ix_part_name         ON part (part_type, lower(name));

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
