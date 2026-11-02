#!/bin/sh
# Rebuild everything from source: requirements, re-verification merge, benchmarks, admin-added hardware, computers.
set -e
cd "$(dirname "$0")"
python3 split_os.py > /dev/null
python3 merge_reverify.py > /dev/null
python3 add_benchmarks.py
python3 computers/import_submissions.py
python3 computers/build_computers.py
python3 computers/make_workbook.py
python3 database/build_db.py
python3 database/postgres/export_load_csvs.py
