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

SELECT (SELECT count(*) FROM application WHERE is_active) AS active_apps,
       (SELECT count(*) FROM computer WHERE is_active)    AS active_computers,
       (SELECT count(*) FROM component WHERE is_active)   AS active_components,
       (SELECT count(*) FROM compatibility)               AS compatibility_rows;
COMMIT;
