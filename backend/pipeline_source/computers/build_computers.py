"""Build the computers table and the computer x app compatibility table.

Run after add_benchmarks.py:  python3 computers/build_computers.py
Verdict rules are the ones in validation/run_verdicts_v2.py (and the workbook's About sheet), plus:
  - Windows edition: an app that says Windows Home isn't supported fails on a Home machine.
  - Windows S mode: noted as a caveat (switching out of S mode is free and one-way).
  - Windows x86 PCs are also checked against the apps' Linux rows (reuse with Linux).
"""
import sys, re, math, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))   # the pipeline folder, wherever it is
sys.path.insert(0, ROOT); sys.path.insert(0, os.path.join(ROOT, "validation")); sys.path.insert(0, os.path.join(ROOT, "computers"))
import pandas as pd
import run_verdicts_v2 as V
from machines import M as VALIDATION
from computers_data import NEW, VERIFIED

C = pd.read_csv(os.path.join(ROOT, "cpu_benchmarks.csv")); G = pd.read_csv(os.path.join(ROOT, "gpu_benchmarks.csv"))
APPS = pd.read_csv(os.path.join(ROOT, "applications.csv")); R = pd.read_csv(os.path.join(ROOT, "requirements_by_os.csv"))
CPU = C.set_index("cpu_name"); GPU = G.set_index("gpu_name")
nn = lambda v: v is not None and not (isinstance(v, float) and math.isnan(v))

def cpu_by_name(name):
    if name in CPU.index: return name
    from match_key import match_key
    k = match_key(name)
    hit = C[(C.match_key == k) | C.aliases.fillna("").str.split("|").apply(lambda a: k in a)]
    return hit.cpu_name.iloc[0] if len(hit) else None

def gpu_flags(gpu, os_name, apple):
    """(directx, opengl, vulkan_1_3, metal) from the GPU family. Intel Gen9/Gen11 Vulkan 1.3 on Windows is left unknown."""
    g = gpu.lower()
    if os_name == "macOS":
        return None, 4.1, None, True
    if os_name == "Linux":                     # Mesa / NVIDIA drivers support Vulkan 1.3 on all of these GPUs
        return None, 4.6, True, None
    if "adreno" in g:
        return 12, None, True, None
    # Intel's Windows driver lists Vulkan 1.3 for '6th Generation Intel Core processors and higher' (and Gemini/Jasper Lake):
    # https://downloadmirror.intel.com/871509/ReleaseNotes_101.2140.pdf
    return 12, 4.6, True, None

# ---------- assemble machines ----------
rows = []
for m in VALIDATION:
    cpu = cpu_by_name(m["cpu_name"]); assert cpu, m["cpu_name"]
    os_ver = m["os_ver"]
    if m["arch"] == "apple": os_ver = 27.0                     # all Apple silicon Macs run macOS 27
    if m["os"] == "Windows" and m["id"] in ("M13", "M20"): os_ver = 11.0   # 8th/10th-gen Intel: Windows 11 eligible
    dg = m["dgpu"]
    gname = (m["gpu_name"] if m["arch"] == "apple" else
             (G.gpu_name[G.match_key == V.match_key(m["gpu_osname"])].iloc[0] if dg and (G.match_key == V.match_key(m["gpu_osname"])).any()
              else (m["gpu_name"] if dg else None)))
    if dg and gname == "NVIDIA GeForce RTX 3050 Laptop GPU": gname = "GeForce RTX 3050 4GB Laptop GPU"
    edition = "Home (S mode)" if "S mode" in m["os_label"] else ("Pro" if "Pro" in m["os_label"] or m["brand"] in ("Dell",) and "Latitude" in m["model"] else
               ("Home" if m["os"] == "Windows" else None))
    if m["model"].startswith("ThinkPad"): edition = "Pro"
    rows.append(dict(brand=m["brand"], model=m["model"], year=m["year"], form=m["form"], os=m["os"], windows_edition=edition,
                     os_version_max=os_ver, cpu=cpu, boost=m["boost_ghz"], gpu=gname, vram=m["vram_gb"], ram=m["ram_gb"],
                     storage=m["storage_gb"], stype=m["storage_type"], source=m["sources"], notes=m["notes"], arch=m["arch"]))
for (brand, model, year, form, os_name, edition, os_ver, cpu, boost, gpu, vram, ram, sto, stype, src, notes) in NEW:
    assert cpu in CPU.index, cpu
    hits = [u for k, u in VERIFIED.items() if model.startswith(k)]
    if hits: src = "Retail/review listing checked 25 Oct 2026: " + hits[0]
    arch = "apple" if cpu.startswith("Apple") else ("arm64" if "Snapdragon" in cpu else "x86")
    rows.append(dict(brand=brand, model=model, year=year, form=form, os=os_name, windows_edition=edition, os_version_max=os_ver,
                     cpu=cpu, boost=boost, gpu=gpu, vram=vram, ram=ram, storage=sto, stype=stype, source=src, notes=notes, arch=arch))

# ---------- computers added by admins (approved on the website, checked again by import_submissions.py) ----------
import json
SUBMITTED = []
_accepted = os.path.join(ROOT, "computers", "accepted_submissions.json")
if os.path.exists(_accepted):
    with open(_accepted, encoding="utf-8") as fh:
        SUBMITTED = json.load(fh)
for s in SUBMITTED:
    e, cpu = s["entry"], s["cpuName"]
    assert cpu in CPU.index, cpu
    arch = "apple" if cpu.startswith("Apple") else ("arm64" if "Snapdragon" in cpu else "x86")
    gpu = s["gpuName"] or (cpu + " GPU" if arch == "apple" else None)      # Apple: a label, as for the other Macs
    src = f"Admin submission #{s['submissionId']} (approved by {s['approvedBy']}): {e['source']}"
    rows.append(dict(brand=e["brand"], model=e["model"], year=e["year"], form=e["formFactor"], os=e["os"],
                     windows_edition=e.get("windowsEdition"), os_version_max=float(e["osVersionMax"]), cpu=cpu,
                     boost=e["boostGhz"], gpu=gpu, vram=e.get("vramGb") if s["gpuName"] else None, ram=e["ramGb"],
                     storage=e["storageGb"], stype=e["storageType"], source=src, notes=e.get("notes") or "", arch=arch))

# Intel Macs stop at a major version but keep getting point releases: latest are 14.8.9, 15.7.9 and 26.6.1
# (https://eclecticlight.co/2026/08/06/apple-has-just-released-security-updates-for-26-6-1-15-7-9-and-14-8-9/)
LAST_POINT = {14.0: 14.8, 15.0: 15.7, 26.0: 26.6}
for r in rows:
    if r["os"] == "macOS": r["os_version_max"] = LAST_POINT.get(r["os_version_max"], r["os_version_max"])
# Dropped 25 Oct 2026: Surface Pro tablets and the ROG Ally handheld (laptops and desktops only)
rows = [r for r in rows if r["form"] not in ("tablet", "handheld") and not r["model"].startswith("Surface Pro")]
rows.sort(key=lambda r: (r["brand"], r["year"], r["model"]))
# Stable computer IDs: ids/computer_ids.csv maps model -> computer_id; new models get the next number, never reused.
REG = os.path.join(ROOT, "ids", "computer_ids.csv")
reg = pd.read_csv(REG)
known = dict(zip(reg.model, reg.computer_id)); nxt = max(int(x[1:]) for x in reg.computer_id) + 1
for r in rows:
    if r["model"] not in known: known[r["model"]] = f"C{nxt:03d}"; nxt += 1
pd.DataFrame(sorted(known.items(), key=lambda kv: kv[1]), columns=["model", "computer_id"]).to_csv(REG, index=False)
rows.sort(key=lambda r: known[r["model"]])
comp = []
for r in rows:
    cid = known[r["model"]]
    cpu = CPU.loc[r["cpu"]]
    integrated = r["vram"] is None
    if integrated and r["arch"] != "apple":
        gname = cpu.integrated_gpu if isinstance(cpu.integrated_gpu, str) else None
        assert gname, f"no iGPU for {r['cpu']}"
    else:
        gname = r["gpu"]
    gscore = int(GPU.loc[gname].g3d_mark) if gname in GPU.index else None
    gtype = "Integrated" if integrated else ("Discrete" if gname in GPU.index else "Discrete")
    if r["arch"] == "apple": gtype = "Integrated (unified memory)"
    avx2 = None if r["arch"] != "x86" else not bool(re.search(r"celeron n4|pentium silver", r["cpu"], re.I))
    dx, gl, vk, metal = gpu_flags(gname or "", r["os"], r["arch"] == "apple")
    comp.append(dict(computer_id=cid, brand=r["brand"], model=r["model"], year=r["year"], form_factor=r["form"], os=r["os"],
                     os_version_max=r["os_version_max"], windows_edition=r["windows_edition"],
                     architecture={"x86": "x86-64", "arm64": "Arm64 (Windows on Arm)", "apple": "Apple silicon"}[r["arch"]],
                     cpu_name=r["cpu"], cpu_cores=int(cpu.cores) if nn(cpu.cores) else None,
                     cpu_threads=int(cpu.threads) if nn(cpu.threads) else None, cpu_boost_ghz=r["boost"], cpu_mark=int(cpu.cpu_mark),
                     gpu_name=gname, gpu_type=gtype, vram_gb=r["vram"], g3d_mark=gscore, ram_gb=r["ram"], storage_gb=r["storage"],
                     storage_type=r["stype"], avx2=avx2, directx=dx, opengl=gl, vulkan_1_3=vk, metal=metal,
                     also_checked_on_linux=(r["os"] == "Windows" and r["arch"] == "x86"),
                     config_source=r["source"], notes=r["notes"], _arch=r["arch"]))
CDF = pd.DataFrame(comp)

# ---------- verdicts ----------
HOME_BLOCK = R.windows_editions.fillna("").str.contains("Home isn't supported")

def machine_dict(c, os_name):
    linux = os_name == "Linux"
    dx, gl, vk, metal = gpu_flags(c["gpu_name"] or "", os_name, c["_arch"] == "apple")
    return dict(id=c["computer_id"], os=os_name, os_ver=(0.0 if linux else c["os_version_max"]), arch=c["_arch"],
                cpu_osname=c["cpu_name"], gpu_osname=c["gpu_name"] or "", cores=c["cpu_cores"], boost_ghz=c["cpu_boost_ghz"],
                vram_gb=c["vram_gb"], ram_gb=c["ram_gb"], storage_gb=c["storage_gb"], storage_type=c["storage_type"],
                avx2=c["avx2"], sse42=(True if c["_arch"] == "x86" else None), virt=True, dx=dx, gl=gl, vk13=vk, metal=metal,
                _cs=int(c["cpu_mark"]), _gs=(int(c["g3d_mark"]) if pd.notna(c["g3d_mark"]) else None))

def cpu_info(name):
    """vendor, line ('i3','i5','i7','i9','ultra','core3/5/7','celeron','n','ryzen','apple','snapdragon'), generation."""
    n = name.lower()
    if n.startswith("apple"): return dict(vendor="apple", line="apple", gen=None)
    if "snapdragon" in n: return dict(vendor="qualcomm", line="snapdragon", gen=None)
    if "ryzen z1" in n: return dict(vendor="amd", line="ryzen", gen=7)        # Zen 4 handheld chip
    if "i3-n" in n: return dict(vendor="intel", line="i3", gen=12)          # i3-N305 (Alder Lake-N, Core i3 brand)
    if "ryzen" in n:
        m = re.search(r"ryzen (?:\d|z1)\D*?(\d)(\d{2,3})", n)
        return dict(vendor="amd", line="ryzen", gen=int(m.group(1)) if m else None)
    if re.search(r"celeron|pentium silver", n): return dict(vendor="intel", line="celeron", gen=None)
    if re.search(r"\bn100\b", n): return dict(vendor="intel", line="n", gen=12)
    if "ultra" in n: return dict(vendor="intel", line="ultra", gen=14)
    m = re.search(r"core (\d) (\d)\d\d", n)                    # Core 5 120U / Core 7 240H (Raptor Lake refresh)
    if m: return dict(vendor="intel", line="i" + m.group(1), gen=13)
    m = re.search(r"i([3579])-(?:n)?(\d{4,5})", n)
    if m:
        num = m.group(2)
        gen = 12 if "-n" in n else (int(num[:2]) if num.startswith("1") and len(num) >= 4 and int(num[:2]) <= 14 else int(num[0]))
        return dict(vendor="intel", line="i" + m.group(1), gen=gen)
    return dict(vendor="other", line="other", gen=None)

RANK = {"i3": 3, "i5": 5, "i7": 7, "i9": 9, "ultra": 7}
def cpu_text_rule(text, cpu, os_name):
    """Resolve the vendor CPU wording for a known CPU. Returns (verdict_ok: True/False/None, reason)."""
    t = str(text).lower(); ci = cpu_info(cpu)
    apple, arm, amd, intel = ci["line"] == "apple", ci["vendor"] == "qualcomm", ci["vendor"] == "amd", ci["vendor"] == "intel"
    core = intel and ci["line"] in RANK
    if "9th gen or newer" in t:                                         # HandBrake
        if apple: return True, ""
        if amd: return True, ""
        if core: return (ci["gen"] >= 9, "" if ci["gen"] >= 9 else f"needs Intel Core 9th gen or newer ({ci['gen']}th gen)")
        if intel: return False, "needs Intel Core 9th gen or newer (not a Core CPU)"
        return None, "CPU family not covered by the rule"
    m = re.search(r"intel core i5 \((\d+)th gen\)", t) or re.search(r"intel core i5 \(late 2018", t)
    if m:                                                               # Cubase
        if apple or (arm and "arm" in t): return True, ""
        min_gen = int(m.group(1)) if m.lastindex else 8
        if amd: return (ci["gen"] is not None and ci["gen"] >= 3, "" if (ci["gen"] or 0) >= 3 else "needs AMD Ryzen 3000 series or newer")
        if core:
            ok = RANK[ci["line"]] >= 5 and ci["gen"] >= min_gen
            return ok, "" if ok else f"needs Intel Core i5 {min_gen}th gen or better"
        return False, "needs Intel Core i5 8th gen or better"
    if re.search(r"intel core i5 or apple silicon|dual-core intel core i5", t):   # Ableton (Mac), Fusion (Mac)
        if apple: return True, ""
        if core: return RANK[ci["line"]] >= 5, "" if RANK[ci["line"]] >= 5 else "needs Intel Core i5 or better"
        return False, "needs Intel Core i5 or better"
    if re.search(r"core i3", t):                                        # Plex, CapCut, Tableau, Epic, NVIDIA App
        if core or ci["line"] == "ryzen" or apple or arm: return True, ""
        if ci["line"] == "n": return None, "Intel N100 is not a Core i3 (performance is similar to an older i3)"
        if ci["line"] == "celeron": return False, "needs Intel Core i3 or better (Celeron)"
    return None, ""

def gpu_vendor_rule(app, c):
    """Apps that only work with one GPU vendor's hardware (Windows)."""
    g, cpu = str(c["gpu_name"]), c["cpu_name"]
    if app == "NVIDIA App":
        if "GeForce RTX" in g: return None
        if "GeForce GTX" in g: return "needs a GeForce RTX 20 series or newer GPU (this machine has a GTX card)"
        return "needs an NVIDIA GeForce RTX GPU"
    if app == "AMD Software: Adrenalin Edition":
        if c["form_factor"] == "handheld": return "AMD says handhelds aren't supported (use the maker's driver)"
        if "Ryzen" in cpu or "Radeon" in g: return None
        return "needs an AMD Radeon GPU or a Ryzen CPU with Radeon graphics"
    return None

V.hw = lambda m: (m["_cs"], m["_gs"], "table")       # scores come straight from the benchmark tables
STORAGE_TYPES = {"SSD": "SSD", "NVMe SSD": "NVMe SSD", "UFS": "SSD"}   # UFS flash counts as solid-state

# ---------- upgradeability ----------
from upgrade_data import U as UPG, APPLE_SILICON, VERIFIED_UPGRADE
for s in SUBMITTED:                                   # admin-added computers bring their own upgrade data
    u = s["entry"].get("upgrades")
    if u:
        UPG[s["entry"]["model"]] = (u["ram"], u.get("ramMaxGb"), u["storage"], u["gpu"], u["cpu"])
        VERIFIED_UPGRADE[s["entry"]["model"]] = f"Admin submission #{s['submissionId']}: {s['entry']['source']}"
RAM_LABEL = {"S": "Soldered (not upgradeable)", "2": "2 SO-DIMM slots", "M": "Part soldered + 1 SO-DIMM slot",
             "1": "1 SO-DIMM slot", "2D": "2 DIMM slots", "4D": "4 DIMM slots",
             "T": "Slots inside the case (service job)", "U": "Unknown"}
STO_LABEL = {"M2": "Replaceable M.2 SSD", "M2+": "Replaceable M.2 SSD + extra slot/bay", "X": "Soldered / proprietary (not upgradeable)",
             "E": "Soldered eMMC (not upgradeable)", "T": "Replaceable by a technician only", "U": "Unknown"}
GPU_LABEL = {"N": "Built in (not upgradeable)", "F": "Full-height PCIe x16 slot", "L": "Low-profile PCIe cards only",
             "R": "Only with an optional riser kit (small low-profile cards)"}
def upgrade_row(model, arch):
    hits = [k for k in UPG if model.startswith(k)]
    if not hits:
        assert arch == "apple", f"no upgrade data for {model}"
        return APPLE_SILICON, "Apple silicon: memory and storage are part of the chip/board"
    k = max(hits, key=len)
    return UPG[k], VERIFIED_UPGRADE.get(k, "Compiled from manufacturer documentation – not individually checked")
up_cols = []
for _, c in CDF.iterrows():
    (ram, rmax, sto, gpu, cpu), src = upgrade_row(c["model"], c["_arch"])
    up_cols.append(dict(_ram=ram, _sto=sto, _gpu=gpu, _cpu=cpu,
                        ram_upgrade=RAM_LABEL[ram], ram_max_gb=(c["ram_gb"] if ram == "S" else rmax),
                        storage_upgrade=STO_LABEL[sto], gpu_upgrade=GPU_LABEL[gpu],
                        cpu_upgrade=("Soldered (not upgradeable)" if cpu == "N" else f"Socketed: {cpu}"), upgrade_source=src))
CDF = pd.concat([CDF, pd.DataFrame(up_cols)], axis=1)

def num(s):
    m = re.search(r"\d+(\.\d+)?", str(s)); return float(m.group()) if m else None

def upgrade_for(issue, c):
    """(upgrade_possible, upgrade_note) for one failed component."""
    comp = issue["component"]
    if comp == "os_edition":
        return "Yes", "Upgrade Windows Home to Windows Pro (paid licence)"
    if comp == "os_version":
        if c["os"] == "Windows" and c["os_version_max"] < 11:
            return "Possibly", "Windows 11 support for this CPU isn't confirmed; otherwise a newer computer is needed"
        return "No", f"{c['os']} {c['os_version_max']:g} is the newest version this computer can run"
    if comp == "architecture":
        return "No", "Needs a different computer (" + ("Apple silicon Mac" if "Apple" in issue["message"] else "x86-64 Windows PC") + ")"
    if comp == "cpu":
        if c["_cpu"] == "N": return "No", "The CPU is soldered to the board"
        return "Possibly", f"Socketed CPU – {c['_cpu']}: a faster CPU from that range may meet the requirement"
    if comp == "ram":
        code, mx, need = c["_ram"], c["ram_max_gb"], num(issue["required"])
        if code == "S": return "No", "RAM is soldered"
        if code == "U": return "Unknown", "Not known whether the RAM can be upgraded"
        if code == "T": return "Possibly", f"RAM slots are inside the case (service job), up to {mx:g} GB" if pd.notna(mx) else "RAM slots are inside the case (service job)"
        if pd.isna(mx): return "Possibly", f"{c['ram_upgrade']}; maximum not known"
        if mx >= need: return "Yes", f"Add RAM to reach {need:g} GB ({c['ram_upgrade']}, max {mx:g} GB)"
        return "No", f"Maximum supported RAM is {mx:g} GB"
    if comp == "gpu":
        code = c["_gpu"]
        if code == "F": return "Yes", "Fit a graphics card in the PCIe x16 slot (check the power supply and case space)"
        if code == "L": return "Possibly", "Low-profile graphics cards only – limited choice"
        if code == "R": return "Possibly", "Needs an optional riser kit; small low-profile cards only"
        return "No", "Graphics are built in" + (" (laptop)" if c["form_factor"] == "laptop" else "")
    if comp == "storage":
        code = c["_sto"]
        if code in ("M2", "M2+"): return "Yes", "Fit a larger SSD" if issue["message"] == "storage too small" else "Fit an SSD"
        if code == "T": return "Possibly", "Drive can only be replaced by a technician"
        if code == "U": return "Unknown", "Not known whether the storage can be upgraded"
        return "No", "Storage is soldered"
    return "Unknown", ""

def item(kind, comp, msg, req=None, act=None):
    return dict(kind=kind, component=comp, message=msg, required=req, actual=act)

out, issues = [], []
for _, c in CDF.iterrows():
    oses = [c["os"]] + (["Linux"] if c["also_checked_on_linux"] else [])
    for os_name in oses:
        m = machine_dict(c, os_name)
        m["storage_type"] = STORAGE_TYPES.get(m["storage_type"], m["storage_type"])
        for idx, r in R[R.os == os_name].iterrows():
            v, items = V.verdict_items(m, r)
            text_cpu = [i for i in items if i["message"].startswith("CPU rule is text-only")]
            if text_cpu:                                   # resolve the vendor's CPU wording for this exact CPU
                ok, reason = cpu_text_rule(r.min_cpu, c["cpu_name"], os_name)
                r2 = r.copy(); r2["min_cpu"] = None
                v, items = V.verdict_items(m, r2)
                if ok is False: items.append(item("fail", "cpu", reason, r.min_cpu, c["cpu_name"]))
                elif ok is True: items.append(item("caveat", "cpu", "CPU family checked against the vendor's wording"))
                else: items.append(item("unknown", "cpu", reason or f"CPU rule is text-only ('{r.min_cpu}')", r.min_cpu, c["cpu_name"]))
            native = v not in ("Not available on this OS", "Runs in browser")
            if os_name == "Windows" and native:
                bad = gpu_vendor_rule(r.app_name, c)
                if bad: items.append(item("fail", "gpu", bad, r.min_gpu, c["gpu_name"]))
                if HOME_BLOCK[idx] and str(c["windows_edition"]).startswith("Home"):
                    items.append(item("fail", "os_edition", "Windows Home isn't supported (needs Pro, Enterprise or Education)",
                                      "Windows Pro, Enterprise or Education", "Windows Home"))
                if "S mode" in str(c["windows_edition"]):
                    items.append(item("caveat", "os_edition", "S mode: switch out of S mode (free) to install apps from outside the Microsoft Store"))
            for i in items:
                if i["message"].startswith("GPU not found"):
                    i["message"] = ("no PassMark GPU score for Apple GPUs" if c["_arch"] == "apple"
                                    else "no PassMark score for the Radeon Pro 5300")
            if os_name == "Linux" and native:
                items.append(item("caveat", "os_version", "if Linux is installed"))
            kinds = {i["kind"] for i in items}
            if native:
                v = "Fails minimum" if "fail" in kinds else ("Inconclusive" if "unknown" in kinds else
                     (v if v in ("Meets minimum", "Meets recommended") else "Meets minimum"))
            show = {"Fails minimum": "fail", "Inconclusive": "unknown"}.get(v)
            detail = "; ".join(i["message"] for i in items if i["kind"] == show) if show else ""
            caveats = "; ".join(i["message"] for i in items if i["kind"] == "caveat")
            path = None
            if v == "Fails minimum":
                ups = []
                for n, i in enumerate([i for i in items if i["kind"] == "fail"], 1):
                    up, note = upgrade_for(i, c)
                    ups.append(up)
                    issues.append(dict(computer_id=c["computer_id"], app_id=int(r.app_id), os=os_name, issue_no=n,
                                       issue_type="fail", component=i["component"], problem=i["message"],
                                       required=i["required"], computer_has=i["actual"], upgrade_possible=up, upgrade_note=note))
                path = "Yes" if all(u == "Yes" for u in ups) else ("Possibly" if all(u in ("Yes", "Possibly") for u in ups) else
                       ("Unknown" if all(u in ("Yes", "Possibly", "Unknown") for u in ups) else "No"))
            elif v == "Inconclusive":
                for n, i in enumerate([i for i in items if i["kind"] == "unknown"], 1):
                    issues.append(dict(computer_id=c["computer_id"], app_id=int(r.app_id), os=os_name, issue_no=n,
                                       issue_type="unknown", component=i["component"], problem=i["message"],
                                       required=i["required"], computer_has=i["actual"], upgrade_possible=None, upgrade_note=None))
            out.append(dict(computer_id=c["computer_id"], app_id=int(r.app_id), app_name=r.app_name, os=os_name,
                            verdict=v, detail=detail, caveats=caveats, upgrade_path=path))
ISSUES = pd.DataFrame(issues)
COMPAT = pd.DataFrame(out)

if __name__ == "__main__":
    CDF.drop(columns=["_arch", "_ram", "_sto", "_gpu", "_cpu"]).to_csv(os.path.join(ROOT, "computers", "computers.csv"), index=False)
    ISSUES.to_csv(os.path.join(ROOT, "computers", "compatibility_issues.csv"), index=False)
    COMPAT.drop(columns="app_name").to_csv(os.path.join(ROOT, "computers", "compatibility.csv"), index=False)
    print(len(CDF), "computers;", len(COMPAT), "compatibility rows")
    print(CDF.brand.value_counts().to_dict())
    print(COMPAT.groupby("os").verdict.value_counts().unstack(fill_value=0))
