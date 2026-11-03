#!/bin/sh
# Runs 03_load_catalogue.sql from the load/ folder, because its \copy commands read CSVs from the current folder.
# (The postgres image runs this automatically on the first start, after 01 and 02 and before 04.)
set -e
cd /docker-entrypoint-initdb.d/load
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -f ../03_load_catalogue.sql.inc
