"""Refresh docker/initdb/load/*.csv from the pipeline's hardware.db.

    python3 tools/export_load_csvs.py path/to/hardware.db      (Windows: python instead of python3)
    docker compose down -v      then      docker compose up -d      (reloads the database with the new data)
"""
import csv, os, sqlite3, sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docker", "initdb", "load")
os.makedirs(OUT, exist_ok=True)
con = sqlite3.connect(sys.argv[1])
for table in ["application", "app_requirement", "part_requirement", "component", "computer", "computer_feature", "compatibility", "compatibility_issue"]:
    cur = con.execute(f"SELECT * FROM {table}")
    with open(os.path.join(OUT, f"{table}.csv"), "w", newline="", encoding="utf-8") as f:  # UTF-8 on every OS (Windows defaults to cp1252)
        writer = csv.writer(f)
        writer.writerow([d[0] for d in cur.description])
        n = 0
        for row in cur:
            writer.writerow(row)
            n += 1
    print(f"{table:22} {n}")
