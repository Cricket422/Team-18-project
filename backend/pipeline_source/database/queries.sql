-- The four queries the web app needs. Named parameters (:name) work with SQLite drivers (Python sqlite3,
-- better-sqlite3, etc.). List parameters are JSON arrays, e.g. :apps = '["Blender","Steam"]', read with json_each().
-- In PostgreSQL replace json_each(:x) with jsonb_array_elements_text(:x::jsonb), or pass arrays and use = ANY(:x).


-- ==================================================================== Q1
-- "I want to use these apps" -> computers that run ALL of them (on the computer's own OS).
-- :apps = JSON array of app names
-- name: q1_computers_for_apps
WITH chosen AS (
    SELECT a.app_id FROM application a JOIN json_each(:apps) j ON j.value = a.app_name
)
SELECT c.computer_id, c.brand, c.model, c.year, c.form_factor, c.os,
       SUM(x.verdict = 'Meets recommended') AS apps_at_recommended,
       COUNT(*)                             AS apps_checked
FROM computer c
JOIN compatibility x ON x.computer_id = c.computer_id AND x.is_native_os = 1
JOIN verdict_type v  ON v.verdict = x.verdict
WHERE x.app_id IN (SELECT app_id FROM chosen)
GROUP BY c.computer_id
HAVING SUM(v.runs) = (SELECT COUNT(*) FROM chosen)
ORDER BY apps_at_recommended DESC, c.year DESC, c.brand;

-- Q1b (optional): computers that would run them all after upgrades, for the "reuse" angle.
-- name: q1b_computers_for_apps_after_upgrade
WITH chosen AS (
    SELECT a.app_id FROM application a JOIN json_each(:apps) j ON j.value = a.app_name
)
SELECT c.computer_id, c.brand, c.model, c.year, c.os,
       GROUP_CONCAT(CASE WHEN v.runs = 0 THEN a.app_name END, ', ') AS needs_upgrade_for
FROM computer c
JOIN compatibility x ON x.computer_id = c.computer_id AND x.is_native_os = 1
JOIN verdict_type v  ON v.verdict = x.verdict
JOIN application a   ON a.app_id = x.app_id
WHERE x.app_id IN (SELECT app_id FROM chosen)
GROUP BY c.computer_id
HAVING SUM(v.runs = 1 OR x.upgrade_path = 'Yes') = (SELECT COUNT(*) FROM chosen)
   AND SUM(v.runs) < (SELECT COUNT(*) FROM chosen)
ORDER BY c.year DESC;


-- ==================================================================== Q2
-- "I have this computer" -> the software it can run.
-- :computer_id, :include_linux (0 or 1: also list apps it could run if Linux were installed)
-- name: q2_apps_for_computer
SELECT a.app_name, a.category, x.os, x.verdict, x.caveats
FROM compatibility x
JOIN application a  ON a.app_id = x.app_id
JOIN verdict_type v ON v.verdict = x.verdict
WHERE x.computer_id = :computer_id
  AND v.runs = 1
  AND (x.is_native_os = 1 OR :include_linux = 1)
ORDER BY x.is_native_os DESC, v.sort_rank, a.category, a.app_name;


-- ==================================================================== Q3
-- "I have this computer and want this app" -> verdict, the components that fall short, and whether they can be upgraded.
-- :computer_id, :app_name
-- name: q3a_verdict
SELECT c.model, a.app_name, x.os, x.verdict, x.detail, x.caveats,
       x.upgrade_path AS can_be_fixed_by_upgrading
FROM compatibility x
JOIN computer c    ON c.computer_id = x.computer_id
JOIN application a ON a.app_id = x.app_id
WHERE x.computer_id = :computer_id AND a.app_name = :app_name AND x.is_native_os = 1;

-- name: q3b_failing_components
SELECT i.issue_type, i.component, i.problem, i.required, i.computer_has, i.upgrade_possible, i.upgrade_note
FROM compatibility_issue i
JOIN application a ON a.app_id = i.app_id
JOIN computer c    ON c.computer_id = i.computer_id AND c.os = i.os
WHERE i.computer_id = :computer_id AND a.app_name = :app_name
ORDER BY i.issue_type, i.issue_no;

-- name: q3c_requirements_vs_computer
SELECT r.os_versions, r.min_cpu, r.min_ram_gb, r.min_gpu, r.min_vram_gb, r.min_storage_gb,
       r.rec_cpu, r.rec_ram_gb, r.rec_gpu, r.rec_vram_gb, r.rec_storage_gb, r.notes, r.source_url,
       c.cpu_name, c.ram_gb, c.gpu_name, c.vram_gb, c.storage_gb, c.os_version_max,
       c.ram_upgrade, c.ram_max_gb, c.storage_upgrade, c.gpu_upgrade, c.cpu_upgrade
FROM computer c
JOIN app_requirement r ON r.os = c.os
JOIN application a     ON a.app_id = r.app_id
WHERE c.computer_id = :computer_id AND a.app_name = :app_name;


-- ==================================================================== Q4
-- "I want a computer like this" -> matching computers. Every filter is optional (pass NULL to ignore it).
-- :brands, :oses, :form_factors = JSON arrays; :min_ram_gb, :min_storage_gb, :min_year = numbers;
-- :architecture = 'x86-64' | 'Arm64 (Windows on Arm)' | 'Apple silicon'; :ram_upgradeable = 1 to require upgradeable RAM
-- name: q4_find_computers
SELECT c.computer_id, c.brand, c.model, c.year, c.form_factor, c.os, c.architecture,
       c.cpu_name, c.ram_gb, c.storage_gb, c.gpu_name, c.ram_upgrade
FROM computer c
WHERE (:brands        IS NULL OR c.brand       IN (SELECT value FROM json_each(:brands)))
  AND (:oses          IS NULL OR c.os          IN (SELECT value FROM json_each(:oses)))
  AND (:form_factors  IS NULL OR c.form_factor IN (SELECT value FROM json_each(:form_factors)))
  AND (:architecture  IS NULL OR c.architecture = :architecture)
  AND (:min_ram_gb    IS NULL OR c.ram_gb     >= :min_ram_gb)
  AND (:min_storage_gb IS NULL OR c.storage_gb >= :min_storage_gb)
  AND (:min_year      IS NULL OR c.year       >= :min_year)
  AND (:ram_upgradeable IS NULL OR :ram_upgradeable = 0 OR c.ram_upgrade NOT IN ('Soldered (not upgradeable)', 'Unknown'))
ORDER BY c.year DESC, c.brand, c.model;

-- Q4 + Q1 combined (e.g. "a Dell or HP laptop that runs Blender and Steam"): add the Q1 HAVING clause, or
-- JOIN the Q1 result on computer_id.
