"""Check the hardware submissions admins approved on the website, and pass the good ones to build_computers.py.

Admins export approved entries from the website (GET /api/admin/hardware/export, or the Admin tab on the test page)
and save the file in computers/submissions/. This script reads every file there, checks every entry again with the
same rules as the website (HardwareEntryValidator.java), and writes the entries that pass to
computers/accepted_submissions.json, which build_computers.py and build_db.py add to the catalogue.

An entry that fails any check is left out and reported; the rest of the pipeline carries on. Fix it on the website,
approve it again and export a new file. The files in submissions/ are kept in git, so every rebuild includes them.

Run after add_benchmarks.py:  python3 computers/import_submissions.py
"""
import datetime, glob, json, os, sys
from urllib.parse import urlparse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ROOT); sys.path.insert(0, os.path.join(ROOT, "validation")); sys.path.insert(0, os.path.join(ROOT, "computers"))
import pandas as pd
from computers_data import NEW
from machines import M as VALIDATION

FORMAT_VERSION = 1
FORM_FACTORS = {"laptop", "desktop"}
OSES = {"Windows", "macOS"}
WINDOWS_EDITIONS = {"Home", "Home (S mode)", "Pro", "Education", "Enterprise"}
STORAGE_TYPES = {"SSD", "NVMe SSD", "eMMC", "UFS", "HDD", "Fusion Drive"}
RAM_UPGRADES = {"S", "2", "M", "1", "2D", "4D", "T", "U"}
STORAGE_UPGRADES = {"M2", "M2+", "X", "E", "T", "U"}
GPU_UPGRADES = {"N", "F", "L", "R"}
WIFI = {"Wi-Fi 4", "Wi-Fi 5", "Wi-Fi 6", "Wi-Fi 6E", "Wi-Fi 7"}
CONFIDENCE = {"high", "medium", "low"}
PORTS = ["usbC", "thunderbolt", "usbA", "hdmi", "displayPort", "ethernet", "sdCard", "headphone"]
FIRST_YEAR = 2010

CPUS = pd.read_csv(os.path.join(ROOT, "cpu_benchmarks.csv")).set_index("cpu_name")
GPUS = pd.read_csv(os.path.join(ROOT, "gpu_benchmarks.csv")).set_index("gpu_name")
KNOWN_MODELS = {m["model"].lower() for m in VALIDATION} | {row[1].lower() for row in NEW}


def check(item):
    """Every problem with one exported item, as (field, message) pairs. Mirrors HardwareEntryValidator.java."""
    e, issues = item.get("entry") or {}, []
    add = lambda field, message: issues.append((field, message))

    def text(field, value, lo, hi):
        if not value:
            add(field, "is required")
        elif not lo <= len(value) <= hi:
            add(field, f"must be {lo} to {hi} characters")

    def one_of(field, value, allowed):
        if value is None:
            add(field, "is required")
        elif value not in allowed:
            add(field, f"must be one of {sorted(allowed)}")

    def num(field, value, lo, hi, required=True):
        if value is None:
            if required:
                add(field, "is required")
        elif not isinstance(value, (int, float)) or not lo <= value <= hi:
            add(field, f"must be {lo} to {hi}")

    def link(field, value):
        url = urlparse(value or "")
        if url.scheme not in ("http", "https") or not url.netloc:
            add(field, "must be an http(s) link")

    form, os_name, brand = e.get("formFactor"), e.get("os"), e.get("brand")
    laptop, desktop = form == "laptop", form == "desktop"
    text("brand", brand, 1, 40)
    text("model", e.get("model"), 5, 150)
    if e.get("model") and e["model"].lower() in KNOWN_MODELS:
        add("model", "is already in the catalogue")
    num("year", e.get("year"), FIRST_YEAR, datetime.date.today().year + 1)
    one_of("formFactor", form, FORM_FACTORS)
    one_of("os", os_name, OSES)
    if os_name == "Windows":
        one_of("windowsEdition", e.get("windowsEdition"), WINDOWS_EDITIONS)
        if e.get("osVersionMax") not in (10, 11):
            add("osVersionMax", "must be 10 or 11 for Windows")
    elif os_name == "macOS":
        if e.get("windowsEdition") is not None:
            add("windowsEdition", "must be left out for a Mac")
        num("osVersionMax", e.get("osVersionMax"), 10.13, 30)
        if brand and brand != "Apple":
            add("brand", "must be Apple for a Mac")
    if brand == "Apple" and os_name and os_name != "macOS":
        add("os", "must be macOS for an Apple computer")

    cpu = item.get("cpuName")
    if cpu not in CPUS.index:
        add("cpuName", f"'{cpu}' isn't in cpu_benchmarks.csv")
    apple = bool(cpu) and cpu.startswith("Apple")
    if apple and os_name and os_name != "macOS":
        add("cpuName", "is Apple silicon, which only runs macOS")
    if cpu and "Snapdragon" in cpu and os_name == "macOS":
        add("cpuName", "is a Snapdragon chip, which runs Windows, not macOS")
    num("boostGhz", e.get("boostGhz"), 0.5, 7)
    gpu = item.get("gpuName")
    if gpu is not None:
        if gpu not in GPUS.index:
            add("gpuName", f"'{gpu}' isn't in gpu_benchmarks.csv")
        elif GPUS.loc[gpu, "gpu_type"] == "Integrated":
            add("gpuName", "is built-in graphics, not a separate GPU")
        if apple:
            add("gpuName", "must be left out: Apple silicon has its own graphics")
        num("vramGb", e.get("vramGb"), 0.5, 64)
    else:
        if e.get("vramGb") is not None:
            add("vramGb", "only goes with a separate GPU")
        if cpu in CPUS.index and not apple and not isinstance(CPUS.loc[cpu, "integrated_gpu"], str):
            add("gpuName", "is required: this CPU has no built-in graphics")
    num("ramGb", e.get("ramGb"), 1, 512)
    num("storageGb", e.get("storageGb"), 16, 100000)
    one_of("storageType", e.get("storageType"), STORAGE_TYPES)
    link("source", e.get("source"))

    u = e.get("upgrades")
    if u is None:
        if not apple:
            add("upgrades", "are required")
    else:
        one_of("upgrades.ram", u.get("ram"), RAM_UPGRADES)
        rmax, ram = u.get("ramMaxGb"), e.get("ramGb")
        if u.get("ram") == "S":
            if rmax is not None and ram is not None and rmax != ram:
                add("upgrades.ramMaxGb", "must equal ramGb (or be left out) when the RAM is soldered")
        elif rmax is not None:
            num("upgrades.ramMaxGb", rmax, 1, 1024)
            if ram is not None and rmax < ram:
                add("upgrades.ramMaxGb", "can't be less than ramGb")
        if laptop and u.get("ram") in ("2D", "4D"):
            add("upgrades.ram", "desktop DIMM slots don't fit a laptop")
        one_of("upgrades.storage", u.get("storage"), STORAGE_UPGRADES)
        one_of("upgrades.gpu", u.get("gpu"), GPU_UPGRADES)
        if laptop and u.get("gpu") not in (None, "N"):
            add("upgrades.gpu", "must be N for a laptop")
        if not u.get("cpu"):
            add("upgrades.cpu", "is required")
        elif u["cpu"] != "N":
            if laptop:
                add("upgrades.cpu", "must be N for a laptop")
            elif len(u["cpu"]) < 3:
                add("upgrades.cpu", "give the socket and the CPUs it takes")

    f = e.get("features")
    if f is None:
        add("features", "are required")
    else:
        if laptop:
            num("features.displayIn", f.get("displayIn"), 10, 19)
            num("features.batteryWh", f.get("batteryWh"), 20, 110)
            if f.get("wifi") is None:
                add("features.wifi", "is required for a laptop")
        elif desktop:
            num("features.displayIn", f.get("displayIn"), 15, 35, required=False)
            if f.get("batteryWh") is not None:
                add("features.batteryWh", "must be left out for a desktop")
        if f.get("batteryClaimedHours") is not None:
            if f.get("batteryWh") is None:
                add("features.batteryClaimedHours", "only goes with a battery")
            num("features.batteryClaimedHours", f["batteryClaimedHours"], 1, 40)
        p = f.get("ports")
        if p is None:
            add("features.ports", "are required")
        else:
            for k in PORTS:
                v = p.get(k)
                if not isinstance(v, int) or not 0 <= v <= 20:
                    add(f"features.ports.{k}", "must be a whole number from 0 to 20")
            if isinstance(p.get("usbC"), int) and isinstance(p.get("thunderbolt"), int) and p["thunderbolt"] > p["usbC"]:
                add("features.ports.thunderbolt", "can't be more than usbC")
        if f.get("wifi") is not None:
            one_of("features.wifi", f["wifi"], WIFI)
        num("features.bluetooth", f.get("bluetooth"), 4, 6, required=False)
        one_of("features.confidence", f.get("confidence"), CONFIDENCE)
        if not f.get("sources"):
            add("features.sources", "give at least one link")
        for s in f.get("sources") or []:
            link("features.sources", s)
    return issues


accepted, rejected, seen = [], [], set()
files = sorted(glob.glob(os.path.join(ROOT, "computers", "submissions", "*.json")))
for path in files:
    with open(path, encoding="utf-8") as fh:
        data = json.load(fh)
    name = os.path.basename(path)
    if data.get("formatVersion") != FORMAT_VERSION:
        sys.exit(f"{name}: formatVersion {data.get('formatVersion')} isn't supported (expected {FORMAT_VERSION})")
    for item in data.get("submissions", []):
        model = (item.get("entry") or {}).get("model") or "?"
        where = f"{name} #{item.get('submissionId')} '{model}'"
        if model.lower() in seen:
            print(f"  skipped (already imported from an earlier file): {where}")
            continue
        issues = check(item)
        if issues:
            rejected.append(where)
            print(f"  REJECTED {where}:")
            for field, message in issues:
                print(f"      {field}: {message}")
            continue
        seen.add(model.lower())
        accepted.append({"file": name, "submissionId": item["submissionId"], "approvedBy": item.get("approvedBy"),
                         "approvedAt": item.get("approvedAt"), "cpuName": item["cpuName"],
                         "gpuName": item.get("gpuName"), "entry": item["entry"]})

with open(os.path.join(ROOT, "computers", "accepted_submissions.json"), "w", encoding="utf-8") as fh:
    json.dump(accepted, fh, indent=1, ensure_ascii=False)
print(f"hardware submissions: {len(files)} file(s), {len(accepted)} accepted, {len(rejected)} rejected")
