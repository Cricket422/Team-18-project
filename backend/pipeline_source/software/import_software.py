"""Apply the software changes admins approved on the website: new apps, and edits to apps already in the catalogue.

Admins export approved entries from the website (GET /api/admin/software/export, or the Admin tab on the test page)
and save the file in software/submissions/. This script reads every file there, checks every entry again with the
same rules as the website (SoftwareEntryValidator.java), and writes the entries that pass into applications.csv and
requirements_by_os.csv, ready for add_benchmarks.py. It also writes software/benchmark_map.json, which tells
add_benchmarks.py which benchmark CPUs and GPUs each new requirement names, so they get scores like the rest.

An entry that fails any check is left out and reported; the rest of the pipeline carries on. Fix it on the website,
approve it again and export a new file. The files in submissions/ are kept in git, so every rebuild includes them.

  - A new app gets a row in applications.csv and one per OS in requirements_by_os.csv. add_benchmarks.py then gives
    it the next app ID (ids/app_ids.csv), as for any new app.
  - An edit replaces the app's rows. Fields the website can't see (minOsVersion, ssd, appType and the app's notes)
    are kept when the entry leaves them out (null).
  - If an entry appears in more than one file (it was exported twice), the copy in the last file by name is used.
    Entries are applied in the order they were approved, so a later edit of the same app wins.

Run after merge_reverify.py and before add_benchmarks.py:  python3 software/import_software.py
"""
import datetime, glob, json, os, sys
from urllib.parse import urlparse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HERE = os.path.join(ROOT, "software")
sys.path.insert(0, ROOT)
import pandas as pd
from bench_data import CPUS, GPUS
import bench_extra as BX
from dropped_apps import DROPPED

FORMAT_VERSION = 1
KINDS = {"new", "edit"}
OSES = ["Windows", "macOS", "Linux"]
AVAILABILITIES = {"Native", "Command line only", "Browser", "Not available"}
NATIVE = {"Native", "Command line only"}
CATEGORIES = {"3D / CAD", "3D / game dev", "AI assistant", "Audio", "Browser", "Business", "Cloud storage",
              "Communication", "Creative", "Data / analytics", "Development", "Gaming", "Hardware tool", "Local AI",
              "Media", "Office", "Productivity", "Security", "Utility"}
APP_TYPES = {"Desktop app", "Game", "Desktop + web", "Web + desktop", "Web app", "Runtime",
             "Desktop + browser extension", "Editor extension", "OS feature", "Server app"}
MAX_PARTS = 3
APPLE_SILICON_ONLY = " (Apple silicon only)"

# The benchmark tables' names and scores, built the same way as in add_benchmarks.py
CPU_SCORE = {c[0]: c[1] for c in CPUS} | {c[0]: c[1] for c in BX.EXTRA_CPUS}
GPU_SCORE = {g[0]: BX.REPLACE_GPU_SCORES[g[0]][0] if g[0] in BX.REPLACE_GPU_SCORES else g[1]
             for g in GPUS if g[0] not in BX.REMOVE_GPUS} | {g[0]: g[1] for g in BX.EXTRA_GPUS}
CPU_NAMES, GPU_NAMES = set(CPU_SCORE), set(GPU_SCORE)

APP_IDS = dict(pd.read_csv(os.path.join(ROOT, "ids", "app_ids.csv")).values.tolist())   # app_name -> app_id


# ---------------------------------------------------------------- wording (keep in step with SoftwareText.java)

def names(ids, part_names):
    return " or ".join(part_names.get(i, i) for i in ids) if ids else None


def cpu_text(r, part_names):
    """'A or B, 4 cores, AVX2'; cpuText as given if set; None if nothing is stated."""
    if not r:
        return None
    if r.get("cpuText"):
        return r["cpuText"]
    parts = [p for p in [names(r.get("cpuComponentIds"), part_names),
                         f"{r['cpuCores']} cores" if r.get("cpuCores") is not None else None,
                         "AVX2" if r.get("avx2") is True else None] if p]
    return ", ".join(parts) or None


def gpu_text(r, part_names):
    """'A or B, DirectX 12, certified GPU'; gpuText as given if set; None if nothing is stated."""
    if not r:
        return None
    if r.get("gpuText"):
        return r["gpuText"]
    parts = [p for p in [names(r.get("gpuComponentIds"), part_names),
                         f"DirectX {r['directX']}" if r.get("directX") is not None else None,
                         "certified GPU" if r.get("certifiedGpu") is True else None] if p]
    return ", ".join(parts) or None


def os_versions_text(p):
    text = p.get("osVersions")
    if p.get("appleSiliconOnly") is True and (text is None or "Apple silicon only" not in text):
        return APPLE_SILICON_ONLY.strip() if text is None else text + APPLE_SILICON_ONLY
    return text


# ---------------------------------------------------------------- checks (keep in step with SoftwareEntryValidator.java)

def empty(r):
    """True if nothing is stated (unticked boxes count as nothing)."""
    if not r:
        return True
    return not any([r.get("cpuText"), r.get("cpuComponentIds"), r.get("cpuCores") is not None, r.get("avx2") is True,
                    r.get("ramGb") is not None, r.get("gpuText"), r.get("gpuComponentIds"),
                    r.get("vramGb") is not None, r.get("directX") is not None, r.get("certifiedGpu") is True,
                    r.get("storageGb") is not None, r.get("ssd") is True])


def check(item, apps):
    """Every problem with one exported item, as (field, message) pairs. apps: applications.csv as it stands."""
    e, issues = item.get("entry") or {}, []
    part_names = item.get("partNames") or {}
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

    def num(field, value, lo, hi):
        if value is not None and (not isinstance(value, (int, float)) or isinstance(value, bool)
                                  or not lo <= value <= hi):
            add(field, f"must be {lo} to {hi}")

    def link(field, value):
        url = urlparse(value or "")
        if url.scheme not in ("http", "https") or not url.netloc:
            add(field, "must be an http(s) link")

    def parts(field, ids, known, label, csv):
        if ids is None:
            return
        if len(ids) > MAX_PARTS:
            add(field, f"can list at most {MAX_PARTS} alternatives")
        seen = set()
        for i, pid in enumerate(ids):
            name = part_names.get(pid)
            if pid in seen:
                add(f"{field}[{i}]", "is listed twice")
            elif name not in known:
                add(f"{field}[{i}]", f"'{name or pid}' isn't a {label} in {csv}")
            seen.add(pid)

    def requirements(at, r, os_name):
        if not r:
            return
        if r.get("cpuText") and (r.get("cpuComponentIds") or r.get("cpuCores") is not None or r.get("avx2") is True):
            add(f"{at}.cpuText", "use either the CPU wording or the CPU fields (parts, cores, AVX2), not both")
        parts(f"{at}.cpuComponentIds", r.get("cpuComponentIds"), CPU_NAMES, "CPU", "cpu_benchmarks.csv")
        num(f"{at}.cpuCores", r.get("cpuCores"), 1, 128)
        num(f"{at}.ramGb", r.get("ramGb"), 0.5, 1024)
        if r.get("gpuText") and (r.get("gpuComponentIds") or r.get("directX") is not None
                                 or r.get("certifiedGpu") is True):
            add(f"{at}.gpuText", "use either the GPU wording or the GPU fields (parts, DirectX, certified), not both")
        parts(f"{at}.gpuComponentIds", r.get("gpuComponentIds"), GPU_NAMES, "GPU", "gpu_benchmarks.csv")
        num(f"{at}.vramGb", r.get("vramGb"), 0.25, 128)
        if r.get("directX") is not None and os_name != "Windows":
            add(f"{at}.directX", "is only for Windows")
        else:
            num(f"{at}.directX", r.get("directX"), 9, 12)
        num(f"{at}.storageGb", r.get("storageGb"), 0.01, 50000)

    kind, name, edit = e.get("kind"), e.get("appName"), e.get("kind") == "edit"
    one_of("kind", kind, KINDS)
    text("appName", name, 2, 80)
    known = {n.lower(): n for n in apps.app_name}
    if edit:
        if e.get("appId") is None:
            add("appId", "is required for an edit")
        elif name and APP_IDS.get(name) != e["appId"]:
            add("appName", f"isn't the name of app {e['appId']} (an edit can't rename an app)")
        elif name not in set(apps.app_name) or name in DROPPED:
            add("appId", f"app {e['appId']} isn't in the catalogue any more")
    elif kind == "new":
        if e.get("appId") is not None:
            add("appId", "must be left out for a new app")
        if name and name.lower() in known:
            add("appName", f"is already in the catalogue ('{known[name.lower()]}')")
        elif name in DROPPED:
            add("appName", "was dropped from the catalogue (dropped_apps.py); take it off that list first")

    one_of("category", e.get("category"), CATEGORIES)
    if e.get("appType") is not None or not edit:
        one_of("appType", e.get("appType"), APP_TYPES)
    link("sourceUrl", e.get("sourceUrl"))

    platforms, seen, available = e.get("platforms") or [], set(), False
    for i, p in enumerate(platforms):
        at = f"platforms[{i}]"
        if not p:
            add(at, "is empty")
            continue
        os_name, avail = p.get("os"), p.get("availability")
        if os_name in OSES and os_name in seen:
            add(f"{at}.os", f"{os_name} is listed twice")
        seen.add(os_name)
        available |= avail is not None and avail != "Not available"
        one_of(f"{at}.os", os_name, set(OSES))
        one_of(f"{at}.availability", avail, AVAILABILITIES)
        if p.get("sourceUrl") is not None:
            link(f"{at}.sourceUrl", p["sourceUrl"])
        if avail not in AVAILABILITIES:
            continue
        if avail not in NATIVE:
            why = f"must be left out when availability is {avail}"
            if not empty(p.get("minimum")):
                add(f"{at}.minimum", why)
            if not empty(p.get("recommended")):
                add(f"{at}.recommended", why)
            if p.get("minOsVersion") is not None:
                add(f"{at}.minOsVersion", why)
            if p.get("appleSiliconOnly") is True:
                add(f"{at}.appleSiliconOnly", why)
            continue
        text(f"{at}.osVersions", p.get("osVersions"), 2, 200)
        if os_name == "Windows":
            num(f"{at}.minOsVersion", p.get("minOsVersion"), 7, 11)
        elif os_name == "macOS":
            num(f"{at}.minOsVersion", p.get("minOsVersion"), 10, 30)
        elif p.get("minOsVersion") is not None:
            add(f"{at}.minOsVersion", "isn't used for Linux")
        if p.get("appleSiliconOnly") is True and os_name != "macOS":
            add(f"{at}.appleSiliconOnly", "is only for macOS")
        mn, rc = p.get("minimum"), p.get("recommended")
        requirements(f"{at}.minimum", mn, os_name)
        requirements(f"{at}.recommended", rc, os_name)
        if mn and rc:
            for k in ["cpuCores", "ramGb", "vramGb", "directX", "storageGb"]:
                if rc.get(k) is not None and mn.get(k) is not None and rc[k] < mn[k]:
                    add(f"{at}.recommended.{k}", f"must be at least the minimum ({mn[k]})")
            for key, scores in [("cpuComponentIds", CPU_SCORE), ("gpuComponentIds", GPU_SCORE)]:
                r_ids, m_ids = rc.get(key) or [], mn.get(key) or []
                r_s = [scores.get(part_names.get(i)) for i in r_ids]
                m_s = [scores.get(part_names.get(i)) for i in m_ids]
                if r_s and m_s and None not in r_s + m_s and min(r_s) < min(m_s):
                    add(f"{at}.recommended.{key}", "must be at least as fast as the minimum "
                                                   f"(benchmark score {min(r_s)} < {min(m_s)})")
    missing = [o for o in OSES if o not in seen]
    if missing:
        add("platforms", "needs a row for " + ", ".join(missing))
    elif not available:
        add("platforms", "the app must be available on at least one OS")
    return issues


# ---------------------------------------------------------------- applying

def apply(item, apps, req, cpu_map, gpu_map, today):
    """Writes one checked entry into the two tables (returned changed)."""
    e, part_names = item["entry"], item.get("partNames") or {}
    name, edit = e["appName"], e["kind"] == "edit"
    status = f"{'Edited' if edit else 'Added'} on the website ({today})"
    if edit:
        i = apps.index[apps.app_name == name][0]
        apps.loc[i, ["category", "source_url", "check_status"]] = [e["category"], e["sourceUrl"], status]
        if e.get("appType") is not None:
            apps.loc[i, "app_type"] = e["appType"]
        if e.get("notes") is not None:
            apps.loc[i, "notes"] = e["notes"]
        app_id = apps.loc[i, "app_id"]
    else:
        app_id = int(apps.app_id.max()) + 1          # temporary: add_benchmarks.py gives the real, stable ID
        apps = pd.concat([apps, pd.DataFrame([{"app_id": app_id, "app_name": name, "category": e["category"],
                                               "app_type": e["appType"], "notes": e.get("notes"),
                                               "source_url": e["sourceUrl"], "check_status": status}])],
                         ignore_index=True)

    rows = []
    for p in e["platforms"]:
        old = req[(req.app_name == name) & (req.os == p["os"])]
        old = old.iloc[0].to_dict() if edit and len(old) else {}
        native = p["availability"] in NATIVE
        mn, rc = (p.get("minimum") or {}) if native else {}, (p.get("recommended") or {}) if native else {}

        def keep(value, column):
            """For an edit, a field the website can't see keeps its value when the entry leaves it out."""
            return old.get(column) if value is None and edit else value

        def ssd(r, column):
            """True, or None for not stated; for an edit, left out (null) keeps the current value."""
            if not native:
                return None
            if r.get("ssd") is None:
                return keep(None, column)
            return True if r["ssd"] else None

        row = {"app_id": app_id, "app_name": name, "os": p["os"], "availability": p["availability"],
               "supported": p["availability"] != "Not available",
               "os_versions": os_versions_text(p) if native else p.get("osVersions"),
               "min_os_version": keep(p.get("minOsVersion"), "min_os_version") if native else None,
               "min_cpu": cpu_text(mn, part_names), "min_ram_gb": mn.get("ramGb"),
               "min_gpu": gpu_text(mn, part_names), "min_vram_gb": mn.get("vramGb"),
               "min_storage_gb": mn.get("storageGb"), "ssd_required": ssd(mn, "ssd_required"),
               "rec_cpu": cpu_text(rc, part_names), "rec_ram_gb": rc.get("ramGb"),
               "rec_gpu": gpu_text(rc, part_names), "rec_vram_gb": rc.get("vramGb"),
               "rec_storage_gb": rc.get("storageGb"), "ssd_recommended": ssd(rc, "ssd_recommended"),
               "notes": p.get("notes"), "check_status": status,
               "source_url": p.get("sourceUrl") or e["sourceUrl"]}
        rows.append(row)
        for r, text_of, mapping, key in [(mn, cpu_text, cpu_map, "cpuComponentIds"),
                                         (rc, cpu_text, cpu_map, "cpuComponentIds"),
                                         (mn, gpu_text, gpu_map, "gpuComponentIds"),
                                         (rc, gpu_text, gpu_map, "gpuComponentIds")]:
            if r.get(key) and not r.get(key.replace("ComponentIds", "Text")):
                mapping[text_of(r, part_names)] = [part_names[i] for i in r[key]]

    rows.sort(key=lambda r: OSES.index(r["os"]))
    if edit:   # in place, so the rows keep their order
        for row in rows:
            i = req.index[(req.app_name == name) & (req.os == row["os"])]
            if len(i):
                req.loc[i[0], list(row)] = list(row.values())
            else:
                req = pd.concat([req, pd.DataFrame([row], columns=req.columns)], ignore_index=True)
    else:
        req = pd.concat([req, pd.DataFrame(rows, columns=req.columns)], ignore_index=True)
    return apps, req


def main():
    apps = pd.read_csv(os.path.join(ROOT, "applications.csv"))
    req = pd.read_csv(os.path.join(ROOT, "requirements_by_os.csv"))
    for c in req.columns:
        if c not in ("app_id",):
            req[c] = req[c].astype(object)
    for c in ("notes", "app_type", "check_status", "source_url", "category"):
        apps[c] = apps[c].astype(object)

    # every item, by submission ID; a later file's copy replaces an earlier one
    items, files = {}, sorted(glob.glob(os.path.join(HERE, "submissions", "*.json")))
    for path in files:
        with open(path, encoding="utf-8") as fh:
            data = json.load(fh)
        name = os.path.basename(path)
        if data.get("formatVersion") != FORMAT_VERSION:
            sys.exit(f"{name}: formatVersion {data.get('formatVersion')} isn't supported (expected {FORMAT_VERSION})")
        for item in data.get("submissions", []):
            items[item.get("submissionId")] = dict(item, file=name)

    accepted, rejected, cpu_map, gpu_map = [], [], {}, {}
    today = datetime.date.today().isoformat()
    for item in sorted(items.values(), key=lambda it: (it.get("approvedAt") or "", it.get("submissionId") or 0)):
        e = item.get("entry") or {}
        where = f"{item['file']} #{item.get('submissionId')} {e.get('kind')} '{e.get('appName')}'"
        issues = check(item, apps)
        if issues:
            rejected.append(where)
            print(f"  REJECTED {where}:")
            for field, message in issues:
                print(f"      {field}: {message}")
            continue
        apps, req = apply(item, apps, req, cpu_map, gpu_map, today)
        accepted.append({"file": item["file"], "submissionId": item["submissionId"], "kind": e["kind"],
                         "appName": e["appName"], "approvedBy": item.get("approvedBy"),
                         "approvedAt": item.get("approvedAt")})
        print(f"  applied {where}")

    if accepted:   # otherwise leave the files exactly as merge_reverify.py wrote them
        apps.to_csv(os.path.join(ROOT, "applications.csv"), index=False)
        req.to_csv(os.path.join(ROOT, "requirements_by_os.csv"), index=False)
    with open(os.path.join(HERE, "benchmark_map.json"), "w", encoding="utf-8") as fh:
        json.dump({"cpu": cpu_map, "gpu": gpu_map}, fh, indent=1, ensure_ascii=False)
    with open(os.path.join(HERE, "accepted_software.json"), "w", encoding="utf-8") as fh:
        json.dump(accepted, fh, indent=1, ensure_ascii=False)
    print(f"software submissions: {len(files)} file(s), {len(accepted)} applied, {len(rejected)} rejected")


if __name__ == "__main__":
    main()
