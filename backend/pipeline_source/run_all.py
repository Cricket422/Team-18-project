"""Rebuild everything from source, on any OS (Windows, macOS, Linux). Same steps as run_all.sh.

    python run_all.py        (python3 on macOS/Linux)
"""
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
STEPS = [
    ("split_os.py", True),                 # True = hide the step's own output, as run_all.sh does
    ("merge_reverify.py", True),
    ("software/import_software.py", False),       # software added or changed by admins on the website
    ("add_benchmarks.py", False),
    ("computers/import_submissions.py", False),   # hardware approved by admins on the website
    ("computers/build_computers.py", False),
    ("computers/make_workbook.py", False),
    ("database/build_db.py", False),
    ("database/postgres/export_load_csvs.py", False),
    ("parts/import_parts.py", False),             # PC parts: only if parts/fetch_buildcores.py has downloaded them
    ("parts/export_load_csvs.py", False),
]
PARTS_DATA = os.path.join(HERE, "parts", "buildcores", "open-db")

for script, quiet in STEPS:
    if script.startswith("parts/") and not os.path.isdir(PARTS_DATA):
        print(f"== {script} skipped: run parts/fetch_buildcores.py first to include the PC parts", flush=True)
        continue
    print(f"== {script}", flush=True)
    result = subprocess.run([sys.executable, os.path.join(HERE, *script.split("/"))], cwd=HERE,
                            stdout=subprocess.DEVNULL if quiet else None)
    if result.returncode != 0:
        sys.exit(f"Stopped: {script} failed (exit code {result.returncode}).")
print("Done.")
