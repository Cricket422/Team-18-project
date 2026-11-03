"""Export the catalogue tables from hardware.db (SQLite) to CSVs for 03_load_catalogue.sql."""
import os, sqlite3, csv
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(HERE, "load"); os.makedirs(OUT, exist_ok=True)
con = sqlite3.connect(os.path.join(os.path.dirname(HERE), "hardware.db"))
for t in ["application", "app_requirement", "part_requirement", "component", "computer", "computer_feature", "compatibility", "compatibility_issue"]:
    cur = con.execute(f"SELECT * FROM {t}")
    with open(os.path.join(OUT, f"{t}.csv"), "w", newline="", encoding="utf-8") as f:  # UTF-8 on every OS (Windows defaults to cp1252)
        w = csv.writer(f); w.writerow([d[0] for d in cur.description]); n = 0
        for row in cur: w.writerow(row); n += 1
    print(f"{t:22} {n}")
