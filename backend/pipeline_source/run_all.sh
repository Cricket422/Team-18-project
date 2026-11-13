#!/bin/sh
# Rebuild everything from source: requirements, re-verification merge, admin-added software, benchmarks,
# admin-added hardware, computers.
set -e
cd "$(dirname "$0")"
python3 split_os.py > /dev/null
python3 merge_reverify.py > /dev/null
python3 software/import_software.py
python3 add_benchmarks.py
python3 computers/import_submissions.py
python3 computers/build_computers.py
python3 computers/make_workbook.py
python3 database/build_db.py
python3 database/postgres/export_load_csvs.py
if [ -d parts/buildcores/open-db ]; then     # PC parts: only once parts/fetch_buildcores.py has downloaded them
  python3 parts/import_parts.py
  python3 parts/export_load_csvs.py
else
  echo "PC parts skipped: run parts/fetch_buildcores.py first to include them"
fi
