"""Refresh docker/initdb/load/*.csv from the pipeline's hardware.db.

    python3 tools/export_load_csvs.py path/to/hardware.db
    docker compose down -v && docker compose up -d      # reload the database with the new data
"""
import csv, os, sqlite3, sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docker", "initdb", "load")
os.makedirs(OUT, exist_ok=True)
con = sqlite3.connect(sys.argv[1])
for table in ["application", "app_requirement", "computer", "compatibility", "compatibility_issue"]:
    cur = con.execute(f"SELECT * FROM {table}")
    with open(os.path.join(OUT, f"{table}.csv"), "w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow([d[0] for d in cur.description])
        n = 0
        for row in cur:
            writer.writerow(row)
            n += 1
    print(f"{table:22} {n}")
