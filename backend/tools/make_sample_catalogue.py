"""Make src/main/resources/sample-catalogue.json: a small slice of the real catalogue.

The in-memory DAO serves this file, and the SQL DAO tests load the same rows into PostgreSQL,
so both DAOs are checked against identical data.

    python3 tools/make_sample_catalogue.py path/to/hardware.db
"""
import json, os, sqlite3, sys

COMPUTERS = ["C063", "C048", "C042", "C046", "C022", "C007", "C061", "C065"]
APPS = ["Microsoft Word", "Blender", "Steam", "Microsoft Flight Simulator 2024",
        "Visual Studio Code", "DaVinci Resolve", "Adobe Photoshop", "Docker Desktop"]
RETIRED = {"C065"}   # marked inactive so the tests can check that retired computers are hidden

con = sqlite3.connect(sys.argv[1])
con.row_factory = sqlite3.Row
def rows(sql, params):
    return [dict(r) for r in con.execute(sql, params)]

cq, aq = ",".join("?" * len(COMPUTERS)), ",".join("?" * len(APPS))
apps = rows(f"SELECT * FROM application WHERE app_name IN ({aq}) ORDER BY app_id", APPS)
ids = [a["app_id"] for a in apps]
iq = ",".join("?" * len(ids))
data = {
    "verdict_type": rows("SELECT * FROM verdict_type ORDER BY sort_rank", []),
    "application": [{**a, "is_active": True} for a in apps],
    "app_requirement": rows(f"SELECT * FROM app_requirement WHERE app_id IN ({iq}) ORDER BY app_id, os", ids),
    "part_requirement": rows(f"SELECT * FROM part_requirement WHERE app_id IN ({iq}) ORDER BY app_id, os", ids),
    # every CPU and GPU (about 500), so part search and upgrade suggestions work in the in-memory profile too
    "component": [{**c, "is_active": True} for c in rows("SELECT * FROM component ORDER BY component_id", [])],
    "computer": [{**c, "is_active": c["computer_id"] not in RETIRED}
                 for c in rows(f"SELECT * FROM computer WHERE computer_id IN ({cq}) ORDER BY computer_id", COMPUTERS)],
    "computer_feature": rows(f"SELECT * FROM computer_feature WHERE computer_id IN ({cq}) ORDER BY computer_id", COMPUTERS),
    "compatibility": rows(f"SELECT * FROM compatibility WHERE computer_id IN ({cq}) AND app_id IN ({iq}) "
                          "ORDER BY computer_id, app_id, os", COMPUTERS + ids),
    "compatibility_issue": rows(f"SELECT * FROM compatibility_issue WHERE computer_id IN ({cq}) AND app_id IN ({iq}) "
                                "ORDER BY computer_id, app_id, os, issue_no", COMPUTERS + ids),
}
for r in data["verdict_type"]: r["runs"] = bool(r["runs"])
for r in data["compatibility"]: r["is_native_os"] = bool(r["is_native_os"])
PART_FLAGS = ["requires_avx2", "requires_sse42", "requires_virtualisation", "requires_apple_silicon",
              "rec_requires_apple_silicon", "min_vram_shared_ok", "rec_vram_shared_ok", "requires_vulkan_1_3",
              "requires_metal", "requires_certified_gpu"]
for r in data["part_requirement"]:          # SQLite stores booleans as 0/1; PostgreSQL wants true/false
    for f in PART_FLAGS:
        r[f] = None if r[f] is None else bool(r[f])
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "sample-catalogue.json")
with open(out, "w", encoding="utf-8") as f:
    json.dump(data, f, indent=1)
print({k: len(v) for k, v in data.items()})
