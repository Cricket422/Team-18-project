"""Run every query in queries.sql against hardware.db with example inputs."""
import os, re, sqlite3, json
HERE = os.path.dirname(os.path.abspath(__file__))
con = sqlite3.connect(os.path.join(HERE, "hardware.db")); con.row_factory = sqlite3.Row
sql = open(os.path.join(HERE, "queries.sql"), encoding="utf-8").read()
Q = {m.group(1): m.group(2).strip().rstrip(";") for m in re.finditer(r"-- name: (\w+)\n(.*?;)", sql, re.S)}

def run(name, limit=12, **p):
    rows = con.execute(Q[name], p).fetchall()
    print(f"\n== {name}  {json.dumps(p)}  -> {len(rows)} rows")
    for r in rows[:limit]:
        print("  ", {k: r[k] for k in r.keys()})
    if len(rows) > limit: print(f"   ... {len(rows) - limit} more")
    return rows

apps = json.dumps(["Blender", "Steam", "Microsoft Word", "Spotify"])
run("q1_computers_for_apps", apps=apps)
run("q1_computers_for_apps", apps=json.dumps(["Cyberpunk 2077", "Adobe Premiere Pro"]))
run("q1b_computers_for_apps_after_upgrade", apps=json.dumps(["Cyberpunk 2077", "Adobe Premiere Pro"]))
run("q2_apps_for_computer", limit=6, computer_id="C067", include_linux=0)
run("q2_apps_for_computer", limit=3, computer_id="C067", include_linux=1)
for cid, app in [("C063", "Microsoft Flight Simulator 2024"), ("C048", "Cyberpunk 2077"), ("C030", "Logic Pro"), ("C089", "SOLIDWORKS")]:
    run("q3a_verdict", computer_id=cid, app_name=app)
    run("q3b_failing_components", computer_id=cid, app_name=app)
run("q3c_requirements_vs_computer", computer_id="C063", app_name="Microsoft Flight Simulator 2024")
run("q4_find_computers", brands=json.dumps(["Dell", "HP"]), oses=json.dumps(["Windows"]), form_factors=json.dumps(["laptop"]),
    architecture=None, min_ram_gb=16, min_storage_gb=None, min_year=2021, ram_upgradeable=1)
run("q4_find_computers", brands=None, oses=json.dumps(["macOS"]), form_factors=None, architecture="Apple silicon",
    min_ram_gb=None, min_storage_gb=512, min_year=None, ram_upgradeable=None)
