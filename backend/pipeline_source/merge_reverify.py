"""Merge sub-agent re-verification results (reverify/output_batch_*.json) into the per-OS tables.

Runs between split_os.py and add_benchmarks.py:
    python3 split_os.py && python3 merge_reverify.py && python3 add_benchmarks.py
Rules
- Confirmed: mark the app's rows as checked, with the agent's source.
- Corrected: replace each OS row's fields with the vendor's current values (null = not stated).
  Rows already corrected by hand from a vendor page today are kept; differences are logged as conflicts.
- Unverifiable: left unchanged.
"""
import glob, json, re
import pandas as pd

FIELDS = ["os_versions", "min_os_version", "min_cpu", "min_ram_gb", "min_gpu", "min_vram_gb", "min_storage_gb",
          "ssd_required", "rec_cpu", "rec_ram_gb", "rec_gpu", "rec_vram_gb", "rec_storage_gb"]
NUM = {"min_os_version", "min_ram_gb", "min_vram_gb", "min_storage_gb", "rec_ram_gb", "rec_vram_gb", "rec_storage_gb"}
STATUS = {"vendor": "Checked Oct 2026 – vendor page", "store listing": "Checked Oct 2026 – vendor page",
          "third-party quoting vendor": "Checked Oct 2026 – source quoting vendor"}
HAND_FIXED = "Checked Oct 2026"
# Rows decided by hand that a page summary shouldn't overturn (reason in the row's notes)
PROTECT = {("Microsoft Visio", "Windows"), ("Microsoft Access", "Windows"), ("Microsoft Project", "Windows")}

def num(v):
    if v is None or v == "":
        return None
    try:
        return float(v)
    except (TypeError, ValueError):
        m = re.search(r"\d+(\.\d+)?", str(v))
        return float(m.group()) if m else None

req = pd.read_csv("requirements_by_os.csv")
apps = pd.read_csv("applications.csv")
for c in FIELDS + ["notes", "check_status", "source_url", "availability"]:
    req[c] = req[c].astype(object)
hand_fixed_rows = set(req.index[req.check_status.astype(str).str.startswith(HAND_FIXED)])

results, log, conflicts, arm, intel = [], [], [], {}, {}
for f in sorted(glob.glob("reverify/output_batch_*.json")):
    results += json.load(open(f, encoding="utf-8"))

for res in results:
    app_id, name, result = res.get("app_id"), res.get("app_name"), res.get("result")
    if app_id not in set(apps.app_id):
        log.append((name, "SKIPPED – unknown app_id", "")); continue
    status = STATUS.get(res.get("source_type"), "Checked Oct 2026 – source quoting vendor")
    src = res.get("source_url")
    if result == "Unverifiable":
        log.append((name, "Unverifiable", "; ".join(res.get("differences") or []))); continue
    apps.loc[apps.app_id == app_id, ["check_status", "source_url"]] = [status, src]
    for os_name, vals in (res.get("os") or {}).items():
        if os_name not in ("Windows", "macOS", "Linux") or not isinstance(vals, dict):
            continue
        idx = req.index[(req.app_id == app_id) & (req.os == os_name)]
        if len(idx) != 1:
            continue
        i = idx[0]
        if os_name == "Windows" and vals.get("windows_arm_support"):
            arm[name] = (vals["windows_arm_support"], vals.get("notes"), src)
        if os_name == "macOS" and vals.get("mac_intel_supported") is not None:
            intel[name] = bool(vals["mac_intel_supported"])
        if i in hand_fixed_rows or (name, os_name) in PROTECT:
            if result == "Corrected":
                diffs = []
                for k in FIELDS:
                    new, old = vals.get(k), req.at[i, k]
                    if k in NUM:
                        new, old = num(new), (None if pd.isna(old) else float(old))
                    if new not in (None, "") and new != old and not (isinstance(old, str) and str(new).strip() == old.strip()):
                        diffs.append(f"{k}: kept {old!r}, agent {new!r}")
                if diffs:
                    conflicts.append((name, os_name, "; ".join(diffs)))
            continue
        req.at[i, "check_status"], req.at[i, "source_url"] = status, src
        if result != "Corrected":
            continue
        av = vals.get("availability") or req.at[i, "availability"]
        if av == "Native" and re.search(r"command[- ]line|console|CLI", str(vals.get("notes") or "") + str(vals.get("os_versions") or ""), re.I):
            av = "Command line only"
        req.at[i, "availability"] = av
        req.at[i, "supported"] = av != "Not available"
        if av in ("Native", "Command line only"):
            for k in FIELDS:
                v = vals.get(k)
                req.at[i, k] = num(v) if k in NUM else (True if (k == "ssd_required" and v) else (None if k == "ssd_required" else v))
            req.at[i, "notes"] = vals.get("notes")
        else:
            for k in FIELDS:
                req.at[i, k] = None
            req.at[i, "os_versions"] = "Any current browser" if av == "Browser" else None
            req.at[i, "min_storage_gb"] = 0 if av == "Browser" else None
            req.at[i, "notes"] = vals.get("notes") or ("Use the web version on this OS." if av == "Browser" else f"No {os_name} version.")
        if os_name == "macOS" and vals.get("mac_intel_supported") is False and av in ("Native", "Command line only"):
            ov = req.at[i, "os_versions"] or "macOS"
            if "Apple silicon only" not in ov:
                req.at[i, "os_versions"] = f"{ov} (Apple silicon only)"
    log.append((name, result, "; ".join(res.get("differences") or [])))

# 'ssd_recommended' isn't collected by the agents; leave as is.
req.to_csv("requirements_by_os.csv", index=False)
apps.to_csv("applications.csv", index=False)
json.dump({"windows_arm": arm, "mac_intel": intel}, open("reverify/platform_overrides.json", "w", encoding="utf-8"), indent=1)
pd.DataFrame(log, columns=["app_name", "result", "differences"]).to_csv("reverify/merge_log.csv", index=False)
pd.DataFrame(conflicts, columns=["app_name", "os", "conflict"]).to_csv("reverify/conflicts.csv", index=False)
print("results:", len(results), pd.Series([l[1] for l in log]).value_counts().to_dict())
print("conflicts with hand-fixed rows:", len(conflicts), "| Arm entries:", len(arm), "| Mac Intel flags:", len(intel))
