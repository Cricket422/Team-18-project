"""Add CPU/GPU benchmark lookup tables and score/feature columns to the per-OS requirements."""
import re, csv
import pandas as pd
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment
from openpyxl.utils import get_column_letter
from openpyxl.worksheet.table import Table, TableStyleInfo
from bench_data import CPUS, GPUS, CPU_MAP, CPU_MAP_NOTES, GPU_MAP, GPU_MAP_NOTES
import bench_extra as BX
import extra_fields as XF
import json, os
from dropped_apps import DROPPED
_PO = json.load(open("reverify/platform_overrides.json", encoding="utf-8")) if os.path.exists("reverify/platform_overrides.json") else {}
for _n, (_st, _nt, _src) in _PO.get("windows_arm", {}).items():
    if _n not in XF.WIN_ARM and _st in ("Native", "Emulated", "Not supported"):
        XF.WIN_ARM[_n] = (_st, _nt, _src)
MAC_INTEL = _PO.get("mac_intel", {})

GPUS = [g for g in GPUS if g[0] not in BX.REMOVE_GPUS]
GPUS = [(n, BX.REPLACE_GPU_SCORES[n][0], t, v, BX.REPLACE_GPU_SCORES[n][1]) if n in BX.REPLACE_GPU_SCORES else (n, m, t, v, src)
        for n, m, t, v, src in GPUS] + BX.EXTRA_GPUS
CPUS = [(n, m, BX.REPLACE_CPU_SINGLE.get(n, st), src) for n, m, st, src in CPUS] + BX.EXTRA_CPUS

# ---------------- benchmark tables ----------------
from match_key import match_key

CPU_ALIASES, GPU_ALIASES = BX.CPU_ALIASES, BX.GPU_ALIASES

def brand(name):
    n = name.lower()
    for b in ["intel", "amd", "apple", "qualcomm"]:
        if n.startswith(b):
            return b.capitalize() if b != "amd" else "AMD"
    if n.startswith(("geforce", "rtx")):
        return "NVIDIA"
    if n.startswith("radeon"):
        return "AMD"
    return None

def cpu_segment(name):
    n = name.lower()
    if n.startswith("apple"):
        return "Apple silicon"
    if "snapdragon" in n:
        return "Arm (Windows)"
    if re.search(r"\d{3,5}(u|h|hs|hx|hq|mq|qm|m|g4|g7|v)\b", n) or re.search(r"\b(celeron|pentium silver|n100|i3-n|athlon silver)", n):
        return "Laptop / low-power"
    return "Desktop"

cpu_rows = []
for i, (name, mark, st, src) in enumerate(sorted(CPUS, key=lambda r: r[1]), 1):
    cpu_rows.append({"cpu_id": i, "cpu_name": name, "brand": brand(name), "segment": cpu_segment(name),
                     "cpu_mark": mark, "single_thread_mark": st, "match_key": match_key(name),
                     "aliases": CPU_ALIASES.get(name), "source": src,
                     "cores": BX.CORES.get(name, (None, None))[0], "threads": BX.CORES.get(name, (None, None))[1],
                     "cores_source": ("PassMark model page" if name in BX.CORES_FROM_PASSMARK else
                                      "Manufacturer spec (compiled, not re-checked)" if name in BX.CORES else None),
                     "integrated_gpu": BX.IGPU.get(name)})
gpu_rows = []
for i, (name, mark, typ, vram, src) in enumerate(sorted(GPUS, key=lambda r: r[1]), 1):
    gpu_rows.append({"gpu_id": i, "gpu_name": name, "brand": brand(name), "gpu_type": typ,
                     "typical_vram_gb": vram, "g3d_mark": mark, "match_key": match_key(name),
                     "aliases": GPU_ALIASES.get(name), "source": src})
CPU_SCORE = {r["cpu_name"]: r["cpu_mark"] for r in cpu_rows}
GPU_SCORE = {r["gpu_name"]: r["g3d_mark"] for r in gpu_rows}
assert len(CPU_SCORE) == len(cpu_rows) and len(GPU_SCORE) == len(gpu_rows), "duplicate names"
for c, g in BX.IGPU.items():
    assert c in CPU_SCORE, c
    assert g in GPU_SCORE, g
missing_cores = [n for n in CPU_SCORE if n not in BX.CORES]
assert not missing_cores, missing_cores
# Requirements added or edited by admins on the website name benchmark parts directly (software/import_software.py)
_SW = "software/benchmark_map.json"
if os.path.exists(_SW):
    for _table, _map in json.load(open(_SW, encoding="utf-8")).items():
        target = CPU_MAP if _table == "cpu" else GPU_MAP
        for _text, _names in _map.items():
            if target.get(_text, _names) != _names:
                print(f"  note: '{_text}' already has a benchmark mapping; keeping it")
            target.setdefault(_text, _names)
for v in CPU_MAP.values():
    for n in v: assert n in CPU_SCORE, n
for v in GPU_MAP.values():
    for n in v: assert n in GPU_SCORE, n

# ---------------- score + rule extraction ----------------
def score(text, table, mapping, notes):
    s_, b_, _ = score3(text, table, mapping, notes)
    return s_, b_

def score3(text, table, mapping, notes):
    """Returns (lenient score = lowest alternative, basis, strict score = highest alternative)."""
    if not isinstance(text, str) or text not in mapping:
        return None, None, None
    alts = [(n, table[n]) for n in mapping[text]]
    lo = min(alts, key=lambda a: a[1])
    hi = max(alts, key=lambda a: a[1])
    basis = "Lowest of: " + ", ".join(f"{n} ({s:,})" for n, s in alts) if len(alts) > 1 else f"{lo[0]} ({lo[1]:,})"
    if text in notes:
        basis += ". " + notes[text]
    return lo[1], basis, hi[1]

GEN_RULE = re.compile(r"(\d+)(st|nd|rd|th) gen|Ryzen \d000 or newer|Core Ultra|Latest-gen", re.I)

def generic_basis(text):
    if not isinstance(text, str):
        return None
    if GEN_RULE.search(text):
        return "Generation rule, not a single model – no score. Check the CPU generation/features instead."
    if re.search(r"\b(Core i[3579]|Ryzen [3579])\b(?![-\s]?\d{3,5})", text):
        return "CPU family only (e.g. 'Core i5'), not a model – no score."
    return None

def cores(text):
    t = (text or "").lower() if isinstance(text, str) else ""
    m = re.search(r"(\d+)[- ]cores?\b|(\d+)-core", t)
    if m:
        return int(m.group(1) or m.group(2))
    if "dual-core" in t or "dual core" in t:
        return 2
    if "quad-core" in t or "quad core" in t:
        return 4
    return None

def ghz(text):
    if not isinstance(text, str):
        return None
    m = re.search(r"(\d+(?:\.\d+)?)\s*(?:[–-]\s*\d+(?:\.\d+)?\s*)?GHz", text)
    return float(m.group(1)) if m else None

def flag(text, pat):
    return True if isinstance(text, str) and re.search(pat, text, re.I) else None

def dx(text):
    if not isinstance(text, str):
        return None
    nums = [int(n) for n in re.findall(r"(?:DirectX|DX)\s*(\d+)", text)]
    m = re.search(r"DX(\d+)/(\d+)", text)
    if m:
        nums.append(int(m.group(1)))
    return min(nums) if nums else None

def opengl(text):
    if not isinstance(text, str):
        return None
    m = re.search(r"OpenGL\s*(\d+(?:\.\d+)?)", text)
    return float(m.group(1)) if m else None

req = pd.read_csv("requirements_by_os.csv")
apps = pd.read_csv("applications.csv")

assert set(DROPPED) <= set(apps.app_name), set(DROPPED) - set(apps.app_name)
apps = apps[~apps.app_name.isin(DROPPED)].reset_index(drop=True)
req = req[~req.app_name.isin(DROPPED)].reset_index(drop=True)
# Stable app IDs: ids/app_ids.csv maps app_name -> app_id. Existing apps keep their ID for ever (the website's
# saved apps and feedback point at them); new apps get the next unused number; IDs of dropped apps are never reused.
REG = "ids/app_ids.csv"
reg = pd.read_csv(REG)
known = dict(zip(reg.app_name, reg.app_id)); nxt = int(reg.app_id.max()) + 1
for n in apps.sort_values("app_id").app_name:
    if n not in known: known[n] = nxt; nxt += 1
pd.DataFrame(sorted(known.items(), key=lambda kv: kv[1]), columns=["app_name", "app_id"]).to_csv(REG, index=False)
apps["app_id"] = apps.app_name.map(known)
req["app_id"] = req.app_name.map(known)
apps = apps.sort_values("app_id").reset_index(drop=True)
assert req.app_id.notna().all()

new_cols = {k: [] for k in [
    "min_cpu_score", "min_cpu_score_basis", "rec_cpu_score", "rec_cpu_score_basis",
    "min_gpu_score", "min_gpu_score_basis", "rec_gpu_score", "rec_gpu_score_basis",
    "min_cpu_cores", "rec_cpu_cores", "min_cpu_ghz", "rec_cpu_ghz",
    "requires_64bit", "requires_avx2", "requires_sse42", "requires_virtualisation", "requires_apple_silicon",
    "min_directx", "min_opengl", "requires_vulkan_1_3", "requires_metal",
    "min_cpu_score_strict", "rec_cpu_score_strict", "min_gpu_score_strict", "rec_gpu_score_strict",
    "rec_requires_apple_silicon", "min_ram_gb_igpu", "min_vram_shared_ok", "rec_vram_shared_ok", "mac_intel_supported",
    "windows_arm_support", "windows_arm_note", "windows_editions", "requires_certified_gpu",
    "min_cpu_status", "min_ram_status", "min_gpu_status", "min_storage_status", "min_os_version_status"]}

def status_text(val, native, browser, none_pat=None):
    if browser:
        return "N/A (browser)"
    if not native:
        return "N/A (not available)"
    if val is None or (isinstance(val, float) and pd.isna(val)):
        return "Not stated"
    if none_pat and isinstance(val, str) and re.search(none_pat, val, re.I):
        return "None required"
    return "Stated"

for _, r in req.iterrows():
    native = r["availability"] in ("Native", "Command line only")
    mc, rc, mg, rg = (r[c] if native else None for c in ["min_cpu", "rec_cpu", "min_gpu", "rec_gpu"])
    s, b = score(mc, CPU_SCORE, CPU_MAP, CPU_MAP_NOTES)
    new_cols["min_cpu_score"].append(s); new_cols["min_cpu_score_basis"].append(b or generic_basis(mc))
    s, b = score(rc, CPU_SCORE, CPU_MAP, CPU_MAP_NOTES)
    new_cols["rec_cpu_score"].append(s); new_cols["rec_cpu_score_basis"].append(b or generic_basis(rc))
    s, b = score(mg, GPU_SCORE, GPU_MAP, GPU_MAP_NOTES)
    new_cols["min_gpu_score"].append(s); new_cols["min_gpu_score_basis"].append(b)
    s, b = score(rg, GPU_SCORE, GPU_MAP, GPU_MAP_NOTES)
    new_cols["rec_gpu_score"].append(s); new_cols["rec_gpu_score_basis"].append(b)
    new_cols["min_cpu_cores"].append(cores(mc)); new_cols["rec_cpu_cores"].append(cores(rc))
    # GHz only from generic clock rules, not model strings like 'Core i3-3225 3.3 GHz'
    new_cols["min_cpu_ghz"].append(ghz(mc) if mc not in CPU_MAP else None)
    new_cols["rec_cpu_ghz"].append(ghz(rc) if rc not in CPU_MAP else None)
    osv = r["os_versions"] if native else None
    new_cols["requires_64bit"].append(flag(mc, r"64-bit|x64|x86-64|arm64") or flag(osv, r"64-bit"))
    new_cols["requires_avx2"].append(flag(mc, r"AVX2|6th gen|Ryzen 1000"))
    new_cols["requires_sse42"].append(flag(mc, r"SSE4\.2"))
    new_cols["requires_virtualisation"].append(flag(mc, r"virtualisation|VT-x|AMD-V"))
    apple_only = (r["os"] == "macOS" and native and (
        (isinstance(mc, str) and ((mc.strip().startswith("Apple silicon") and "Intel" not in mc and " or " not in mc)
                                  or re.search(r"Intel Macs not supported|Resolve 21", mc)))
        or (isinstance(osv, str) and "Apple silicon only" in osv)))     # even with no CPU stated
    new_cols["requires_apple_silicon"].append(True if apple_only else None)
    new_cols["min_directx"].append(dx(mg) if r["os"] == "Windows" else None)
    new_cols["min_opengl"].append(opengl(mg))
    new_cols["requires_vulkan_1_3"].append(flag(mg, r"Vulkan 1\.3"))
    new_cols["requires_metal"].append(True if r["os"] == "macOS" and flag(mg, r"Metal") else None)
    for k, txt, table, mp, nt in [("min_cpu_score_strict", mc, CPU_SCORE, CPU_MAP, CPU_MAP_NOTES),
                                  ("rec_cpu_score_strict", rc, CPU_SCORE, CPU_MAP, CPU_MAP_NOTES),
                                  ("min_gpu_score_strict", mg, GPU_SCORE, GPU_MAP, GPU_MAP_NOTES),
                                  ("rec_gpu_score_strict", rg, GPU_SCORE, GPU_MAP, GPU_MAP_NOTES)]:
        new_cols[k].append(score3(txt, table, mp, nt)[2])
    new_cols["rec_requires_apple_silicon"].append(True if (r["os"] == "macOS" and native and isinstance(rc, str)
        and (rc.startswith("Apple") or apple_only)) else None)
    notes_txt = r["notes"] if isinstance(r["notes"], str) else ""
    m = re.search(r"(\d+) GB(?: RAM)? (?:with|if using) integrated", notes_txt)
    new_cols["min_ram_gb_igpu"].append(int(m.group(1)) if (m and native) else None)
    new_cols["min_vram_shared_ok"].append(True if native and pd.notna(r["min_vram_gb"]) and r["min_vram_gb"] <= 2 else None)
    new_cols["rec_vram_shared_ok"].append(True if native and pd.notna(r["rec_vram_gb"]) and r["rec_vram_gb"] <= 2 else None)
    if r["os"] == "macOS" and native:
        intel_txt = " ".join(x for x in [mc, osv] if isinstance(x, str))
        mi = MAC_INTEL.get(r["app_name"])
        new_cols["mac_intel_supported"].append("No" if apple_only or mi is False else
                                               "Yes" if (mi is True or re.search(r"Intel", intel_txt)) else "Not stated")
    else:
        new_cols["mac_intel_supported"].append(None)
    if r["os"] == "Windows" and native:
        st, nt, src = XF.WIN_ARM.get(r["app_name"], ("Unknown", None, None))
        new_cols["windows_arm_support"].append(st)
        new_cols["windows_arm_note"].append(" ".join(x for x in [nt, f"Source: {src}" if src else None] if x) or None)
    else:
        new_cols["windows_arm_support"].append(None); new_cols["windows_arm_note"].append(None)
    new_cols["windows_editions"].append(XF.WINDOWS_EDITIONS.get(r["app_name"]) if r["os"] == "Windows" and native else None)
    new_cols["requires_certified_gpu"].append(True if native and (r["app_name"] in XF.CERTIFIED_GPU or flag(mg, "certified")) else None)
    browser = r["availability"] == "Browser"
    new_cols["min_cpu_status"].append(status_text(mc, native, browser, r"^(Any |Almost any)"))
    new_cols["min_ram_status"].append(status_text(r["min_ram_gb"] if native else None, native, browser))
    new_cols["min_gpu_status"].append(status_text(mg, native, browser, r"No graphics requirement"))
    new_cols["min_storage_status"].append(status_text(r["min_storage_gb"] if native else None, native, browser))
    if browser or not native:
        new_cols["min_os_version_status"].append(status_text(None, native, browser))
    elif pd.notna(r["min_os_version"]):
        new_cols["min_os_version_status"].append("Stated")
    else:
        new_cols["min_os_version_status"].append("Not stated as a number" if isinstance(osv, str) else "Not stated")

for k, v in new_cols.items():
    req[k] = v

# Column order: keep identity + availability first, put score columns beside their text columns
order = ["app_id", "app_name", "os", "availability", "supported", "os_versions", "min_os_version",
         "min_os_version_status", "mac_intel_supported", "windows_arm_support", "windows_arm_note", "windows_editions",
         "min_cpu", "min_cpu_status", "min_cpu_score", "min_cpu_score_strict", "min_cpu_score_basis", "min_cpu_cores", "min_cpu_ghz",
         "min_ram_gb", "min_ram_status", "min_ram_gb_igpu",
         "min_gpu", "min_gpu_status", "min_gpu_score", "min_gpu_score_strict", "min_gpu_score_basis",
         "min_vram_gb", "min_vram_shared_ok", "min_directx", "min_opengl",
         "min_storage_gb", "min_storage_status", "ssd_required",
         "rec_cpu", "rec_cpu_score", "rec_cpu_score_strict", "rec_cpu_score_basis", "rec_cpu_cores", "rec_cpu_ghz",
         "rec_ram_gb", "rec_gpu", "rec_gpu_score", "rec_gpu_score_strict", "rec_gpu_score_basis",
         "rec_vram_gb", "rec_vram_shared_ok", "rec_storage_gb", "ssd_recommended",
         "requires_64bit", "requires_avx2", "requires_sse42", "requires_virtualisation",
         "requires_apple_silicon", "rec_requires_apple_silicon", "requires_vulkan_1_3", "requires_metal", "requires_certified_gpu",
         "notes", "check_status", "source_url"]
assert set(order) == set(req.columns), set(req.columns) ^ set(order)
req = req[order]
for c in ["min_cpu_score", "rec_cpu_score", "min_gpu_score", "rec_gpu_score", "min_cpu_cores", "rec_cpu_cores", "min_directx",
          "min_cpu_score_strict", "rec_cpu_score_strict", "min_gpu_score_strict", "rec_gpu_score_strict", "min_ram_gb_igpu"]:
    req[c] = req[c].astype("Int64")

cpu_df, gpu_df = pd.DataFrame(cpu_rows), pd.DataFrame(gpu_rows)
for c in ["single_thread_mark", "cores", "threads"]:
    cpu_df[c] = cpu_df[c].astype("Int64")
apps["anti_cheat"] = apps["app_name"].map(XF.ANTI_CHEAT)

# ---------------- write CSVs ----------------
req.to_csv("requirements_by_os.csv", index=False)
apps.to_csv("applications.csv", index=False)
cpu_df.to_csv("cpu_benchmarks.csv", index=False)
gpu_df.to_csv("gpu_benchmarks.csv", index=False)

# ---------------- write workbook ----------------
font = Font(name="Arial", size=10)
hfont = Font(name="Arial", size=10, bold=True, color="FFFFFF")
BLUE, GREEN, DARK, PURPLE = (PatternFill("solid", fgColor=c) for c in ("2F5496", "548235", "404040", "7030A0"))

def header_fill(col):
    if col.startswith("min_") or col == "ssd_required":
        return BLUE
    if col.startswith("rec_") or col == "ssd_recommended":
        return GREEN
    if col.startswith("requires_"):
        return PURPLE
    return DARK

def sheet(ws, df, tname, widths, freeze):
    cols = list(df.columns)
    ws.append(cols)
    for row in df.itertuples(index=False):
        ws.append([None if (v is pd.NA or (isinstance(v, float) and pd.isna(v))) else
                   (bool(v) if isinstance(v, (bool,)) else v) for v in row])
    for c in ws[1]:
        c.font, c.fill = hfont, header_fill(c.value)
        c.alignment = Alignment(vertical="center")
    for row in ws.iter_rows(min_row=2):
        for c in row:
            c.font = font
            c.alignment = Alignment(vertical="top", wrap_text=isinstance(c.value, str) and len(c.value) > 30)
            if isinstance(c.value, int) and c.column_letter and ws.cell(1, c.column).value.endswith(("score", "mark")):
                c.number_format = "#,##0"
    for i, col in enumerate(cols, 1):
        ws.column_dimensions[get_column_letter(i)].width = widths.get(col, 13)
    t = Table(displayName=tname, ref=f"A1:{get_column_letter(len(cols))}{len(df)+1}")
    t.tableStyleInfo = TableStyleInfo(name="TableStyleLight1", showRowStripes=True)
    ws.add_table(t)
    ws.freeze_panes = freeze

wb = Workbook()
about = wb.active
about.title = "About"
w = {"app_name": 26, "os_versions": 28, "min_cpu": 30, "min_gpu": 30, "rec_cpu": 30, "rec_gpu": 30,
     "min_cpu_score_basis": 40, "rec_cpu_score_basis": 40, "min_gpu_score_basis": 40, "rec_gpu_score_basis": 40,
     "notes": 45, "check_status": 26, "source_url": 40, "availability": 15}
sheet(wb.create_sheet("requirements_by_os"), req, "RequirementsByOS", w, "D2")
sheet(wb.create_sheet("applications"), apps, "Applications",
      {"app_name": 30, "category": 16, "app_type": 16, "notes": 50, "source_url": 50, "check_status": 30}, "C2")
sheet(wb.create_sheet("cpu_benchmarks"), cpu_df, "CpuBenchmarks",
      {"cpu_name": 42, "segment": 18, "match_key": 30, "aliases": 30, "source": 38}, "C2")
sheet(wb.create_sheet("gpu_benchmarks"), gpu_df, "GpuBenchmarks",
      {"gpu_name": 32, "gpu_type": 13, "match_key": 26, "aliases": 22, "source": 38}, "C2")

n_cpu_scored = req["min_cpu_score"].notna().sum() + req["rec_cpu_score"].notna().sum()
lines = [
    ("Software hardware requirements – database layout", 13),
    (f"Compiled 13 October 2026, updated 25 October 2026. {len(apps)} apps × 3 OSes = {len(req)} requirement rows; {len(cpu_df)} CPUs and {len(gpu_df)} GPUs in the benchmark tables.", 0),
    ("", 0),
    ("Tables (CSV copies supplied for import)", 11),
    ("applications – one row per app. Key: app_id.", 0),
    ("requirements_by_os – one row per app per OS. Key: app_id + os. Joins to applications on app_id.", 0),
    ("cpu_benchmarks – PassMark CPU Mark (multi-thread) and, where collected, single-thread mark. Key: cpu_id.", 0),
    ("gpu_benchmarks – PassMark G3D Mark. Key: gpu_id.", 0),
    ("", 0),
    ("How the CPU/GPU check works", 11),
    ("1. Look up the user's CPU and GPU in cpu_benchmarks / gpu_benchmarks (match on match_key or aliases – see 'Matching' below).", 0),
    ("2. Compare their cpu_mark / g3d_mark with min_cpu_score / min_gpu_score (and rec_* for 'runs well').", 0),
    ("3. Also check the rule columns: requires_avx2, requires_64bit, requires_virtualisation, requires_apple_silicon, min_cpu_cores, min_cpu_ghz, min_directx, min_opengl, requires_vulkan_1_3.", 0),
    ("Where a vendor lists alternatives ('i5-6600K / Ryzen 5 1600'), the score is the LOWER of the two – the vendor says either is enough. *_score_basis shows which models and scores were used.", 0),
    ("*_score_strict = the HIGHER alternative instead. Use the lenient score for 'can it run?' and the strict one if you'd rather avoid false passes.", 0),
    ("Blank score = the vendor names a family or generation ('Core i5', 'Intel 6th gen or newer') or a generic rule, not a model. The basis column says which.", 0),
    ("min_cpu_cores is physical cores, as vendors state it. Compare with cpu_benchmarks.cores (threads are listed separately).", 0),
    ("", 0),
    ("Stated vs not stated", 11),
    ("min_cpu_status / min_ram_status / min_gpu_status / min_storage_status / min_os_version_status say whether a blank means the vendor gave no figure ('Not stated') or said nothing is needed ('None required').", 0),
    ("Suggested app behaviour: 'Not stated' → show 'vendor doesn't say' rather than a green tick. 'Not stated as a number' → the OS text names a range (e.g. 'recent macOS') – show os_versions.", 0),
    ("", 0),
    ("Integrated graphics and shared memory", 11),
    ("Integrated / Apple GPUs have no dedicated VRAM. Rule: if min_vram_shared_ok is TRUE (the VRAM limit is 2 GB or less), an integrated GPU passes the VRAM check as long as system RAM meets min_ram_gb. Above 2 GB, treat integrated graphics as failing the VRAM check.", 0),
    ("min_ram_gb_igpu = the higher RAM figure some vendors give for integrated graphics (e.g. Minecraft 12 GB). Use it instead of min_ram_gb when the user's GPU is integrated.", 0),
    ("If the OS only reports a generic GPU name (e.g. 'AMD Radeon(TM) Graphics'), use the CPU's integrated_gpu from cpu_benchmarks.", 0),
    ("", 0),
    ("Platform columns", 11),
    ("mac_intel_supported: Yes / No / Not stated, for macOS rows. requires_apple_silicon = TRUE means Intel Macs fail; rec_requires_apple_silicon = TRUE means Intel Macs can't reach the recommended level.", 0),
    ("windows_arm_support (Windows rows): Native / Emulated / Native (limited) / Not supported / Not applicable / Unknown, for Snapdragon and other Arm PCs. 'Unknown' – most x64 apps run under Windows' Prism emulation, but kernel anti-cheat, drivers and VM tools usually don't. windows_arm_note gives the reason and source.", 0),
    ("applications.anti_cheat names the game's anti-cheat; kernel-level ones usually block Arm PCs, VMs and Linux.", 0),
    ("windows_editions: set when an app excludes some Windows editions (e.g. SOLIDWORKS: no Windows Home). requires_certified_gpu: the vendor only supports certified workstation GPUs.", 0),
    ("Windows in S mode can only install Microsoft Store apps – treat most native rows as unavailable on S-mode machines.", 0),
    ("macOS 'three most recent versions' is stored as 15 (current versions: 15, 26, 27 as of Oct 2026). Raise it when macOS 28 ships.", 0),
    ("", 0),
    ("Blank rule/score columns mean 'no stated requirement', not zero.", 0),
    ("requires_avx2 / requires_sse42 apply to Intel/AMD (x86) CPUs only. Where the vendor also accepts Arm or Apple silicon, those CPUs pass this check.", 0),
    ("", 0),
    ("Matching a user's hardware", 11),
    ("match_key = the name lower-cased with brand words, 'Core', clock speed, (R)/(TM), 'CPU', 'N-Core Processor', 'Series' and 'Nth Gen' removed – see match_key.py.", 0),
    ("Run the name the OS reports through the same function: 'Intel(R) Core(TM) i5-3450 CPU @ 3.10GHz' → 'i5-3450'; 'AMD Ryzen 5 3600 6-Core Processor' → 'ryzen 5 3600'; 'AMD Radeon RX 580 Series' → 'rx 580'. aliases holds extra keys separated by |.", 0),
    ("If a user's exact model is missing, fall back to asking the user, or to a nearby model in the same family – the tables cover models the requirements name plus commonly owned CPUs and GPUs.", 0),
    (BX.CPU_ALIAS_NOTE, 0),
    ("Laptop GPUs are listed separately from desktop ones (e.g. 'RTX 3050 4GB Laptop GPU' = 9,509 vs desktop RTX 3050 8GB = 12,461). Older laptop cards (GTX 10-series) report the same name as the desktop card – ask the user if it's a laptop.", 0),
    ("cores/threads come from manufacturer specs (cores_source says which were re-checked).", 0),
    ("", 0),
    ("Example check (SQL)", 11),
    ("SELECT a.app_name FROM requirements_by_os r JOIN applications a USING (app_id)", 0),
    ("WHERE r.os = :user_os AND r.supported", 0),
    ("  AND (r.min_ram_gb IS NULL OR r.min_ram_gb <= :ram_gb) AND (r.min_vram_gb IS NULL OR r.min_vram_gb <= :vram_gb)", 0),
    ("  AND (r.min_cpu_score IS NULL OR r.min_cpu_score <= :cpu_mark) AND (r.min_gpu_score IS NULL OR r.min_gpu_score <= :g3d_mark)", 0),
    ("  AND (r.requires_avx2 IS NULL OR :has_avx2) AND (r.requires_apple_silicon IS NULL OR :is_apple_silicon);", 0),
    ("", 0),
    ("Benchmark caveats", 11),
    ("Scores were read from cpubenchmark.net and videocardbenchmark.net on 13 Oct 2026; they drift slightly as PassMark adds results. 'source' shows which page each came from.", 0),
    ("PassMark's terms restrict reusing its data – fine for a university prototype, but check its licence (or switch to an openly licensed source) before a public launch.", 0),
    ("Apple-silicon GPUs have no G3D score here; Mac GPU checks rely on requires_metal / requires_apple_silicon / min_ram_gb instead.", 0),
    ("", 0),
    ("Changes after validation (13 Oct 2026)", 11),
    ("A test against 26 real PCs found errors that are now fixed: Mac availability (Cyberpunk 2077, Baldur's Gate 3, Defender, Razer Synapse), Office on Windows 10, VRAM figures inferred from model names, SketchUp's OpenGL rule, Docker's Windows RAM, Unreal Engine on Mac, Adobe v27 Apple-silicon-only, Logic Pro Apple-silicon-only, the RTX 3050 Laptop score, and missing GPU/CPU entries.", 0),
    (f"Dropped 25 Oct 2026 (no confirmable current requirements): {', '.join(DROPPED)}.", 0),
    (f"Still open: Visio, Access and Project (Windows) kept at Windows 10 by hand – Microsoft's page lists Windows 11, but Microsoft 365 Apps get security updates on Windows 10 until Oct 2028; "
     f"{int(((req.os=='macOS') & req.availability.isin(['Native','Command line only']) & req.min_os_version.isna()).sum())} native Mac rows without a numeric minimum macOS; "
     f"{int(((req.os=='Windows') & (req.windows_arm_support=='Unknown')).sum())} Windows rows with Arm support 'Unknown'.", 0),
    ("Mixed-scale caution: compare CPU Mark only with CPU Mark, G3D only with G3D. Laptop and desktop parts with similar names score very differently.", 0),
]
for t, size in lines:
    about.append([t])
    c = about.cell(about.max_row, 1)
    c.font = Font(name="Consolas" if t.startswith(("SELECT", "WHERE", "  AND")) else "Arial", size=size or 10, bold=bool(size))
about.column_dimensions["A"].width = 150
wb.save("Software_Requirements_by_OS.xlsx")
print("req rows", len(req), "cpus", len(cpu_df), "gpus", len(gpu_df))
print("rows with min_cpu_score:", req.min_cpu_score.notna().sum(), " rec_cpu_score:", req.rec_cpu_score.notna().sum())
print("rows with min_gpu_score:", req.min_gpu_score.notna().sum(), " rec_gpu_score:", req.rec_gpu_score.notna().sum())
