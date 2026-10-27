"""Load the pipeline outputs into hardware.db using schema.sql. Run after ./run_all.sh."""
import os, sqlite3
import pandas as pd

HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(HERE)
DB = os.path.join(HERE, "hardware.db")
if os.path.exists(DB): os.remove(DB)
con = sqlite3.connect(DB)
con.executescript(open(os.path.join(HERE, "schema.sql"), encoding="utf-8").read())

VERDICTS = [("Meets recommended", 1, 1, "Meets the vendor's recommended specification"),
            ("Meets minimum", 2, 1, "Meets the minimum specification"),
            ("Runs in browser", 3, 1, "No app for this OS; use the web version"),
            ("Inconclusive", 4, 0, "Can't tell from the published requirements"),
            ("Fails minimum", 5, 0, "Below the minimum specification"),
            ("Not available on this OS", 6, 0, "No version for this operating system")]
con.executemany("INSERT INTO verdict_type VALUES (?,?,?,?)", VERDICTS)

def load(table, df):
    cols = [r[1] for r in con.execute(f"PRAGMA table_info({table})")]
    df = df[cols].astype(object).where(pd.notna(df[cols]), None)
    con.executemany(f"INSERT INTO {table} ({','.join(cols)}) VALUES ({','.join('?' * len(cols))})", df.values.tolist())

apps = pd.read_csv(os.path.join(ROOT, "applications.csv"))
load("application", apps)
load("app_requirement", pd.read_csv(os.path.join(ROOT, "requirements_by_os.csv")))
comp = pd.read_csv(os.path.join(ROOT, "computers", "computers.csv"))
for c in ("cpu_cores", "cpu_mark", "g3d_mark", "year"):
    comp[c] = comp[c].astype("Int64")
load("computer", comp)
x = pd.read_csv(os.path.join(ROOT, "computers", "compatibility.csv"))
x["is_native_os"] = (x.os == x.computer_id.map(comp.set_index("computer_id").os)).astype(int)
load("compatibility", x)
load("compatibility_issue", pd.read_csv(os.path.join(ROOT, "computers", "compatibility_issues.csv")))
con.commit()

for t in ("verdict_type", "application", "app_requirement", "computer", "compatibility", "compatibility_issue"):
    print(f"{t:22} {con.execute(f'SELECT COUNT(*) FROM {t}').fetchone()[0]:>6}")
bad = con.execute("PRAGMA foreign_key_check").fetchall()
assert not bad, bad[:5]
con.execute("VACUUM"); con.close()
print("foreign keys OK ->", DB)
