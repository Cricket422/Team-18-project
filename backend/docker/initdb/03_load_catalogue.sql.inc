-- Reload the catalogue from the pipeline's CSVs without touching the app schema.
-- Run from the folder that holds the load CSVs:   cd database/postgres/load && psql -d <db> -f ../03_load_catalogue.sql
-- Everything happens in one transaction, so the website keeps seeing the old catalogue until COMMIT.
\set ON_ERROR_STOP on
BEGIN;
SET search_path = catalogue;

CREATE TEMP TABLE s_application     (LIKE application)          ON COMMIT DROP;
CREATE TEMP TABLE s_app_requirement (LIKE app_requirement)      ON COMMIT DROP;
CREATE TEMP TABLE s_computer        (LIKE computer)             ON COMMIT DROP;
CREATE TEMP TABLE s_compatibility   (LIKE compatibility)        ON COMMIT DROP;
CREATE TEMP TABLE s_issue           (LIKE compatibility_issue)  ON COMMIT DROP;
CREATE TEMP TABLE s_part_requirement (LIKE part_requirement)    ON COMMIT DROP;
CREATE TEMP TABLE s_component       (LIKE component)            ON COMMIT DROP;
CREATE TEMP TABLE s_computer_feature (LIKE computer_feature)    ON COMMIT DROP;
CREATE TEMP TABLE s_part (part_id uuid, part_type text, name text, brand text, maker_url text,
                          verified_listings smallint) ON COMMIT DROP;
CREATE TEMP TABLE s_socket           (LIKE socket)            ON COMMIT DROP;
CREATE TEMP TABLE s_board_size       (LIKE board_size)        ON COMMIT DROP;
CREATE TEMP TABLE s_part_cpu         (LIKE part_cpu INCLUDING DEFAULTS) ON COMMIT DROP;
CREATE TEMP TABLE s_part_motherboard (LIKE part_motherboard INCLUDING DEFAULTS) ON COMMIT DROP;
CREATE TEMP TABLE s_part_ram         (LIKE part_ram INCLUDING DEFAULTS) ON COMMIT DROP;
CREATE TEMP TABLE s_part_gpu         (LIKE part_gpu INCLUDING DEFAULTS) ON COMMIT DROP;
CREATE TEMP TABLE s_part_psu         (LIKE part_psu INCLUDING DEFAULTS) ON COMMIT DROP;
CREATE TEMP TABLE s_part_case        (LIKE part_case INCLUDING DEFAULTS) ON COMMIT DROP;
CREATE TEMP TABLE s_case_board_size  (LIKE case_board_size)   ON COMMIT DROP;
CREATE TEMP TABLE s_case_psu_size    (LIKE case_psu_size)     ON COMMIT DROP;
CREATE TEMP TABLE s_part_cooler      (LIKE part_cooler INCLUDING DEFAULTS) ON COMMIT DROP;
CREATE TEMP TABLE s_cooler_socket    (LIKE cooler_socket)     ON COMMIT DROP;
CREATE TEMP TABLE s_part_storage     (LIKE part_storage INCLUDING DEFAULTS) ON COMMIT DROP;
ALTER TABLE s_part_ram DROP COLUMN capacity_gb;   -- worked out by the database from sticks x stick_gb
ALTER TABLE s_application DROP COLUMN is_active;
ALTER TABLE s_computer    DROP COLUMN is_active;
ALTER TABLE s_component   DROP COLUMN is_active;

\copy s_application     FROM 'application.csv'         CSV HEADER
\copy s_app_requirement FROM 'app_requirement.csv'     CSV HEADER
\copy s_computer        FROM 'computer.csv'            CSV HEADER
\copy s_compatibility   FROM 'compatibility.csv'       CSV HEADER
\copy s_issue           FROM 'compatibility_issue.csv' CSV HEADER
\copy s_part_requirement FROM 'part_requirement.csv'   CSV HEADER
\copy s_component       FROM 'component.csv'          CSV HEADER
\copy s_computer_feature FROM 'computer_feature.csv'  CSV HEADER
\copy s_part             FROM 'part.csv'              CSV HEADER
\copy s_socket           FROM 'socket.csv'            CSV HEADER
\copy s_board_size       FROM 'board_size.csv'        CSV HEADER
\copy s_part_cpu (part_id, socket, component_id, tdp_w, microarchitecture, core_family, integrated_graphics) FROM 'part_cpu.csv' CSV HEADER
\copy s_part_motherboard (part_id, socket, chipset, board_size, ram_type, ram_slots, ram_max_gb, sata_ports) FROM 'part_motherboard.csv' CSV HEADER
\copy s_part_ram (part_id, ram_type, sticks, stick_gb, speed_mts, cas_latency) FROM 'part_ram.csv' CSV HEADER
\copy s_part_gpu (part_id, component_id, tdp_w, length_mm, slot_width, pcie_6_pin, pcie_8_pin, pcie_16_pin) FROM 'part_gpu.csv' CSV HEADER
\copy s_part_psu (part_id, psu_size, wattage, efficiency, modular, eps_8_pin, pcie_8_pin, pcie_16_pin) FROM 'part_psu.csv' CSV HEADER
\copy s_part_case (part_id, case_style, max_gpu_mm, max_cooler_mm, included_psu_w) FROM 'part_case.csv' CSV HEADER
\copy s_case_board_size  FROM 'case_board_size.csv'   CSV HEADER
\copy s_case_psu_size    FROM 'case_psu_size.csv'     CSV HEADER
\copy s_part_cooler (part_id, water_cooled, height_mm, radiator_mm) FROM 'part_cooler.csv' CSV HEADER
\copy s_cooler_socket    FROM 'cooler_socket.csv'     CSV HEADER
\copy s_part_storage (part_id, storage_type, drive_size, m2_length, interface, capacity_gb) FROM 'part_storage.csv' CSV HEADER

-- apps and computers: update in place (IDs are stable); anything no longer in the dataset is retired, not deleted
INSERT INTO application SELECT *, true FROM s_application
ON CONFLICT (app_id) DO UPDATE SET app_name = EXCLUDED.app_name, category = EXCLUDED.category, is_active = true;
UPDATE application SET is_active = false WHERE app_id NOT IN (SELECT app_id FROM s_application);

INSERT INTO computer SELECT *, true FROM s_computer
ON CONFLICT (computer_id) DO UPDATE SET
    brand = EXCLUDED.brand, model = EXCLUDED.model, year = EXCLUDED.year, form_factor = EXCLUDED.form_factor,
    os = EXCLUDED.os, os_version_max = EXCLUDED.os_version_max, windows_edition = EXCLUDED.windows_edition,
    architecture = EXCLUDED.architecture, cpu_name = EXCLUDED.cpu_name, cpu_cores = EXCLUDED.cpu_cores,
    cpu_mark = EXCLUDED.cpu_mark, gpu_name = EXCLUDED.gpu_name, gpu_type = EXCLUDED.gpu_type, vram_gb = EXCLUDED.vram_gb,
    g3d_mark = EXCLUDED.g3d_mark, ram_gb = EXCLUDED.ram_gb, storage_gb = EXCLUDED.storage_gb,
    storage_type = EXCLUDED.storage_type, ram_upgrade = EXCLUDED.ram_upgrade, ram_max_gb = EXCLUDED.ram_max_gb,
    storage_upgrade = EXCLUDED.storage_upgrade, gpu_upgrade = EXCLUDED.gpu_upgrade, cpu_upgrade = EXCLUDED.cpu_upgrade,
    config_source = EXCLUDED.config_source, upgrade_source = EXCLUDED.upgrade_source, is_active = true;
UPDATE computer SET is_active = false WHERE computer_id NOT IN (SELECT computer_id FROM s_computer);

-- CPUs and GPUs: same approach as computers (IDs are stable, so update in place and retire what's gone)
INSERT INTO component SELECT *, true FROM s_component
ON CONFLICT (component_id) DO UPDATE SET
    component_type = EXCLUDED.component_type, name = EXCLUDED.name, brand = EXCLUDED.brand, segment = EXCLUDED.segment,
    score = EXCLUDED.score, single_thread_mark = EXCLUDED.single_thread_mark, cores = EXCLUDED.cores,
    threads = EXCLUDED.threads, vram_gb = EXCLUDED.vram_gb, integrated_gpu = EXCLUDED.integrated_gpu,
    match_key = EXCLUDED.match_key, aliases = EXCLUDED.aliases, source = EXCLUDED.source, is_active = true;
UPDATE component SET is_active = false WHERE component_id NOT IN (SELECT component_id FROM s_component);

-- derived tables: nothing in the app schema points at these, so replace them wholesale
DELETE FROM computer_feature;
DELETE FROM compatibility_issue;
DELETE FROM compatibility;
DELETE FROM part_requirement;
DELETE FROM app_requirement;
INSERT INTO app_requirement     SELECT * FROM s_app_requirement;
INSERT INTO part_requirement    SELECT * FROM s_part_requirement;
INSERT INTO compatibility       SELECT * FROM s_compatibility;
INSERT INTO compatibility_issue SELECT * FROM s_issue;
INSERT INTO computer_feature    SELECT * FROM s_computer_feature;

-- PC parts: same idea. part rows are updated in place and retired, never deleted, because saved builds will point
-- at them; each part's type-specific row (and its lists) is replaced. Socket and board size names are only added.
INSERT INTO socket     SELECT * FROM s_socket     ON CONFLICT DO NOTHING;
INSERT INTO board_size SELECT * FROM s_board_size ON CONFLICT DO NOTHING;
INSERT INTO part (part_id, part_type, name, brand, maker_url, verified_listings, is_active)
SELECT *, true FROM s_part
ON CONFLICT (part_id) DO UPDATE SET name = EXCLUDED.name, brand = EXCLUDED.brand, maker_url = EXCLUDED.maker_url,
    verified_listings = EXCLUDED.verified_listings, is_active = true;   -- part_type never changes for an ID
UPDATE part SET is_active = false WHERE part_id NOT IN (SELECT part_id FROM s_part);
DELETE FROM part_cpu         WHERE part_id IN (SELECT part_id FROM s_part);
DELETE FROM part_motherboard WHERE part_id IN (SELECT part_id FROM s_part);
DELETE FROM part_ram         WHERE part_id IN (SELECT part_id FROM s_part);
DELETE FROM part_gpu         WHERE part_id IN (SELECT part_id FROM s_part);
DELETE FROM part_psu         WHERE part_id IN (SELECT part_id FROM s_part);
DELETE FROM part_case        WHERE part_id IN (SELECT part_id FROM s_part);   -- also its case_board_size/psu_size rows
DELETE FROM part_cooler      WHERE part_id IN (SELECT part_id FROM s_part);   -- also its cooler_socket rows
DELETE FROM part_storage     WHERE part_id IN (SELECT part_id FROM s_part);
INSERT INTO part_cpu         SELECT * FROM s_part_cpu;
INSERT INTO part_motherboard SELECT * FROM s_part_motherboard;
INSERT INTO part_ram (part_id, part_type, ram_type, sticks, stick_gb, speed_mts, cas_latency) SELECT * FROM s_part_ram;
INSERT INTO part_gpu         SELECT * FROM s_part_gpu;
INSERT INTO part_psu         SELECT * FROM s_part_psu;
INSERT INTO part_case        SELECT * FROM s_part_case;
INSERT INTO case_board_size  SELECT * FROM s_case_board_size;
INSERT INTO case_psu_size    SELECT * FROM s_case_psu_size;
INSERT INTO part_cooler      SELECT * FROM s_part_cooler;
INSERT INTO cooler_socket    SELECT * FROM s_cooler_socket;
INSERT INTO part_storage     SELECT * FROM s_part_storage;

SELECT (SELECT count(*) FROM application WHERE is_active) AS active_apps,
       (SELECT count(*) FROM computer WHERE is_active)    AS active_computers,
       (SELECT count(*) FROM component WHERE is_active)   AS active_components,
       (SELECT count(*) FROM compatibility)               AS compatibility_rows,
       (SELECT count(*) FROM part WHERE is_active)        AS active_pc_parts;
COMMIT;
