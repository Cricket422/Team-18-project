"""Load the pipeline outputs into hardware.db using schema.sql. Run after ./run_all.sh."""
import os, re, sqlite3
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
req = pd.read_csv(os.path.join(ROOT, "requirements_by_os.csv"))
load("app_requirement", req)
for c in ("min_cpu_score", "rec_cpu_score", "min_cpu_cores", "min_gpu_score", "rec_gpu_score"):
    req[c] = req[c].round().astype("Int64")
load("part_requirement", req)

# Stand-alone CPUs and GPUs, with IDs built from their names so they don't change between rebuilds
slug = lambda s: re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")
cpus = pd.read_csv(os.path.join(ROOT, "cpu_benchmarks.csv"))
gpus = pd.read_csv(os.path.join(ROOT, "gpu_benchmarks.csv"))
parts = pd.concat([
    pd.DataFrame({"component_id": "cpu-" + cpus.match_key.map(slug), "component_type": "cpu", "name": cpus.cpu_name,
                  "brand": cpus.brand, "segment": cpus.segment, "score": cpus.cpu_mark,
                  "single_thread_mark": cpus.single_thread_mark, "cores": cpus.cores, "threads": cpus.threads,
                  "vram_gb": None, "integrated_gpu": cpus.integrated_gpu, "match_key": cpus.match_key,
                  "aliases": cpus.aliases, "source": cpus.source}),
    pd.DataFrame({"component_id": "gpu-" + gpus.match_key.map(slug), "component_type": "gpu", "name": gpus.gpu_name,
                  "brand": gpus.brand, "segment": gpus.gpu_type, "score": gpus.g3d_mark,
                  "single_thread_mark": None, "cores": None, "threads": None,
                  "vram_gb": gpus.typical_vram_gb, "integrated_gpu": None, "match_key": gpus.match_key,
                  "aliases": gpus.aliases, "source": gpus.source})], ignore_index=True)
for c in ("score", "single_thread_mark", "cores", "threads"):
    parts[c] = pd.to_numeric(parts[c]).round().astype("Int64")
assert parts.component_id.is_unique, "two parts produce the same component_id"
load("component", parts)
comp = pd.read_csv(os.path.join(ROOT, "computers", "computers.csv"))
for c in ("cpu_cores", "cpu_mark", "g3d_mark", "year"):
    comp[c] = comp[c].astype("Int64")
load("computer", comp)

# Screen, battery, ports and wireless (researched per computer, with sources; see the file's README note)
import json
PORT_COLUMNS = {"usb_c": "usb_c_ports", "thunderbolt": "thunderbolt_ports", "usb_a": "usb_a_ports",
                "hdmi": "hdmi_ports", "displayport": "displayport_ports", "ethernet": "ethernet_ports",
                "sd_card": "sd_card_slots", "headphone": "headphone_jacks"}
with open(os.path.join(ROOT, "computers", "computer_features.json"), encoding="utf-8") as f:
    feats = json.load(f)
# computers added by admins bring their own (import_submissions.py checked them); IDs come from the ID registry
accepted_path = os.path.join(ROOT, "computers", "accepted_submissions.json")
if os.path.exists(accepted_path):
    ids = dict(pd.read_csv(os.path.join(ROOT, "ids", "computer_ids.csv"))[["model", "computer_id"]].values)
    with open(accepted_path, encoding="utf-8") as f:
        for s in json.load(f):
            e, ft = s["entry"], s["entry"]["features"]
            p = ft["ports"]
            feats.append({"computer_id": ids[e["model"]], "display_in": ft.get("displayIn"),
                          "battery_wh": ft.get("batteryWh"), "battery_claimed_hours": ft.get("batteryClaimedHours"),
                          "wifi": ft.get("wifi"), "bluetooth": ft.get("bluetooth"), "confidence": ft["confidence"],
                          "sources": ft["sources"], "notes": ft.get("notes") or f"From admin submission #{s['submissionId']}",
                          "ports": {"usb_c": p["usbC"], "thunderbolt": p["thunderbolt"], "usb_a": p["usbA"],
                                    "hdmi": p["hdmi"], "displayport": p["displayPort"], "ethernet": p["ethernet"],
                                    "sd_card": p["sdCard"], "headphone": p["headphone"]}})
feat_rows = []
for r in feats:
    row = {"computer_id": r["computer_id"], "display_in": r["display_in"], "battery_wh": r["battery_wh"],
           "battery_claimed_hours": r["battery_claimed_hours"], "wifi_standard": r["wifi"],
           "bluetooth_version": r["bluetooth"], "spec_confidence": r["confidence"],
           "spec_source": " | ".join(r["sources"]), "spec_notes": r["notes"] or None}
    row.update({col: int(r["ports"][key]) for key, col in PORT_COLUMNS.items()})
    feat_rows.append(row)
features = pd.DataFrame(feat_rows)
assert features.computer_id.is_unique, "two feature rows for one computer"
missing = set(comp.computer_id) - set(features.computer_id)
assert not missing, f"computers with no features: {sorted(missing)}"
load("computer_feature", features)
x = pd.read_csv(os.path.join(ROOT, "computers", "compatibility.csv"))
x["is_native_os"] = (x.os == x.computer_id.map(comp.set_index("computer_id").os)).astype(int)
load("compatibility", x)
load("compatibility_issue", pd.read_csv(os.path.join(ROOT, "computers", "compatibility_issues.csv")))
con.commit()

for t in ("verdict_type", "application", "app_requirement", "part_requirement", "component", "computer", "computer_feature", "compatibility", "compatibility_issue"):
    print(f"{t:22} {con.execute(f'SELECT COUNT(*) FROM {t}').fetchone()[0]:>6}")
bad = con.execute("PRAGMA foreign_key_check").fetchall()
assert not bad, bad[:5]
con.execute("VACUUM"); con.close()
print("foreign keys OK ->", DB)
