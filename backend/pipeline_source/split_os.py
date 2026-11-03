"""Turn the per-app requirements list into a database-ready, per-OS layout."""
import re, csv
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment
from openpyxl.utils import get_column_letter
from openpyxl.worksheet.table import Table, TableStyleInfo

# Load the 200 source rows without running build.py's workbook code
src = open("build.py", encoding="utf-8").read().split("wb = Workbook()")[0]
ns = {}
exec(src, ns)
rows, NP = ns["rows"], ns["NP"]
assert len(rows) == 200

OSES = ["Windows", "macOS", "Linux"]
OS_KW = {
    "Windows": re.compile(r"\bwin(dows)?\b", re.I),
    "macOS": re.compile(r"\bmac(os)?\b", re.I),
    "Linux": re.compile(r"\b(linux|ubuntu|steamos|rocky)\b", re.I),
}

def clean(v):
    return None if v in (None, "", NP) else v

def split_top(s):
    """Split on , or ; outside parentheses."""
    out, depth, cur = [], 0, ""
    for ch in s:
        depth += ch == "("
        depth -= ch == ")"
        if ch in ",;" and depth == 0:
            out.append(cur.strip()); cur = ""
        else:
            cur += ch
    if cur.strip():
        out.append(cur.strip())
    return out

NUM = re.compile(r"(\d+(?:\.\d+)?)\s*(?:[–-]\s*\d+(?:\.\d+)?\s*)?(tb|gb|mb)\b", re.I)
PLAIN = re.compile(r"^~?\d+(\.\d+)?\s*(GB|MB|TB)\+?$")

def gb(text):
    text = clean(text)
    if text is None:
        return None
    if text.lower().startswith("none"):
        return 0
    m = NUM.search(text)
    if not m:
        return None
    n, unit = float(m.group(1)), m.group(2).lower()
    n = n / 1024 if unit == "mb" else n * 1024 if unit == "tb" else n
    return round(n, 3) if n % 1 else int(n)

def vram(text):
    """VRAM only when the vendor states it ('4 GB VRAM', '2 GB of GPU memory'), not from a model name like 'GTX 1060 6 GB'."""
    t = clean(text)
    if t is None or not re.search(r"VRAM|GPU memory", t, re.I):
        return None
    return gb(t)

def is_ssd(text):
    t = (clean(text) or "").lower()
    return ("ssd" in t or "nvme" in t) or None

def win_ver(seg):
    m = re.search(r"Windows\s*(\d+)", seg or "")
    return int(m.group(1)) if m else None

def mac_ver(seg):
    m = re.search(r"macOS\s*(\d+(?:\.\d+)?)", seg or "")
    return float(m.group(1)) if m and "." in m.group(1) else (int(m.group(1)) if m else None)

def availability(name, typ, os_str):
    """Return {os: 'Native'|'Browser'|'Not available'} and per-OS version text."""
    av, ver = {}, {}
    segs = split_top(os_str)
    web_only = typ == "Web app" or os_str.lower().startswith(("any os", "browser ("))
    for o in OSES:
        hits = [s for s in segs if OS_KW[o].search(s)]
        if web_only:
            av[o] = "Browser"
        elif hits:
            av[o] = "Native"
            ver[o] = "; ".join(hits)
        else:
            av[o] = "Not available"
    hybrid = (not web_only) and ("browser" in os_str.lower() or "web" in typ.lower() or "browser" in typ.lower())
    if hybrid:
        for o in OSES:
            if av[o] == "Not available":
                av[o] = "Browser"
    return av, ver

# ---------------- OS-specific overrides ----------------
M365 = ["Microsoft Word", "Microsoft Excel", "Microsoft PowerPoint", "Microsoft Outlook", "Microsoft OneNote"]
OV = {}   # (app, os) -> dict of field overrides
AV = {}   # (app, os) -> availability override

for app in M365:
    OV[(app, "Windows")] = {"min_gpu": "DirectX 9 or later", "min_storage_gb": 4}
    OV[(app, "macOS")] = {"min_gpu": "No graphics requirement", "min_storage_gb": 10,
                          "os_versions": "Three most recent macOS versions", "min_os_version": None}
    AV[(app, "Linux")] = "Browser"  # Microsoft 365 on the web

OV[("DaVinci Resolve", "Windows")] = {"min_ram_gb": 16, "note": "32 GB RAM when using Fusion."}
OV[("DaVinci Resolve", "macOS")] = {"min_ram_gb": 8, "min_cpu": "Apple silicon (Resolve 21); Intel Macs stay on Resolve 20",
                                    "note": "16 GB RAM when using Fusion. 1440×900 display minimum."}
OV[("DaVinci Resolve", "Linux")] = {"min_ram_gb": 32, "os_versions": "Rocky Linux"}

OV[("Minecraft (Java Edition)", "*")] = {"min_ram_gb": 8, "note": "12 GB RAM if using integrated graphics."}

OV[("LM Studio", "Windows")] = {"min_ram_gb": None, "min_cpu": "x64 with AVX2, or Snapdragon X"}
OV[("LM Studio", "macOS")] = {"min_ram_gb": 8, "min_cpu": "Apple silicon (M1 or newer); Intel Macs not supported",
                              "rec_vram_gb": None, "rec_gpu": "Apple silicon GPU (shares system memory)",
                              "note": "8 GB works only with small models."}
OV[("LM Studio", "Linux")] = {"min_ram_gb": None, "rec_ram_gb": None, "rec_vram_gb": None, "rec_gpu": None,
                              "note": "LM Studio publishes no RAM/GPU figures for Linux."}

OV[("Blender", "macOS")] = {"min_cpu": "Apple silicon", "min_gpu": "Apple silicon GPU (Metal)", "min_vram_gb": None,
                            "rec_gpu": "Apple silicon GPU (Metal)", "rec_vram_gb": None}

for app, v in [("Adobe Photoshop", 1.5), ("Adobe Lightroom Classic", 2), ("Adobe Lightroom (desktop)", 2)]:
    OV[(app, "Windows")] = {"min_gpu": f"DirectX 12 GPU, {v} GB VRAM"}
    OV[(app, "macOS")] = {"min_gpu": f"Metal GPU, {v} GB VRAM"}

OV[("Adobe After Effects", "macOS")] = {
    "min_cpu": "Apple silicon, or Intel Mac with discrete AMD GPU",
    "min_gpu": "Apple silicon (16 GB unified memory) or Intel Mac with AMD GPU, 4 GB VRAM",
    "min_vram_gb": None}

OV[("Counter-Strike 2", "Linux")] = {"min_gpu": "AMD GCN+ or NVIDIA Kepler+ with up-to-date Vulkan drivers",
                                     "min_vram_gb": None, "os_versions": "Ubuntu 20.04 / SteamOS 3.0"}
AV[("Counter-Strike 2", "macOS")] = "Not available"

# Games whose Mac specs differ from the Windows specs in the table
for app in ["League of Legends", "Dota 2", "The Sims 4", "World of Warcraft", "Stardew Valley", "Minecraft (Java Edition)"]:
    if app in ("Stardew Valley", "Minecraft (Java Edition)"):
        continue
    OV[(app, "macOS")] = {"min_cpu": None, "min_gpu": None, "min_vram_gb": None, "rec_cpu": None,
                          "rec_gpu": None, "rec_vram_gb": None,
                          "note": "Vendor lists separate Mac specs; see source."}

for o in ["macOS", "Linux"]:
    AV[("7-Zip", o)] = "Command line only"
    OV[("Unreal Engine 5", o)] = {"rec_cpu": None, "rec_ram_gb": None, "rec_gpu": None, "rec_vram_gb": None,
                                  "note": "Epic's figures are for Windows; see Epic's Mac/Linux pages."}
OV[("7-Zip", "Windows")] = {"os_versions": "Windows"}
OV[("7-Zip", "macOS")] = {"os_versions": "macOS (7-Zip command-line version)"}
OV[("7-Zip", "Linux")] = {"os_versions": "Linux (7-Zip command-line version)"}
OV[("QuickBooks", "Windows")] = {"os_versions": "Windows 10/11 (64-bit) – QuickBooks Desktop; QuickBooks Online runs in any browser"}
OV[("Cinema 4D", "Linux")] = {"note": "Linux is supported for render nodes only."}
for o in OSES:
    AV[("GitHub Copilot", o)] = "Native"
    OV[("GitHub Copilot", o)] = {"os_versions": "Any OS running VS Code, Visual Studio or a JetBrains IDE"}
OV[("Microsoft Copilot", "Windows")] = {"note": "Copilot+ PC on-device features need an NPU (40+ TOPS) and 16 GB RAM."}


# ---------------- Corrections after validation (13 Oct 2026) ----------------
CHK = "Checked Oct 2026 – vendor page"
CHK3 = "Checked Oct 2026 – source quoting vendor"
MAC3 = "macOS 15 or later (vendor supports the three most recent macOS versions: 15, 26 and 27 as of Oct 2026)"

# Fix 2: Microsoft 365 desktop apps still support Windows 10 (security updates until 10 Oct 2028)
for app in M365 + ["Microsoft Visio", "Microsoft Access", "Microsoft Project"]:
    OV.setdefault((app, "Windows"), {}).update({
        "os_versions": "Windows 10 or 11 (Windows 10 gets security updates until Oct 2028)", "min_os_version": 10,
        "note": "Microsoft 365 apps keep receiving security updates on Windows 10 until 10 Oct 2028."})
for app in M365:
    OV[(app, "macOS")].update({"os_versions": MAC3})
OV[("Microsoft Teams", "Windows")] = {"os_versions": "Windows 10 (build 19041+) or 11", "min_os_version": 10,
    "min_ram_gb": 4, "min_storage_gb": 3, "check_status": CHK,
    "source_url": "https://learn.microsoft.com/en-us/microsoftteams/teams-client-system-requirements"}
OV[("Microsoft Teams", "macOS")] = {"os_versions": MAC3, "min_ram_gb": 4, "min_storage_gb": 1.5, "check_status": CHK,
    "source_url": "https://learn.microsoft.com/en-us/microsoftteams/teams-client-system-requirements"}
OV[("Norton Antivirus", "macOS")] = {"os_versions": MAC3}

# Docker: Windows needs 8 GB (4 GB is the Mac figure); Mac supports current + 2 previous macOS
OV[("Docker Desktop", "Windows")] = {"min_ram_gb": 8, "check_status": CHK,
    "source_url": "https://docs.docker.com/desktop/setup/install/windows-install/"}
OV[("Docker Desktop", "macOS")] = {"os_versions": MAC3, "min_ram_gb": 4, "check_status": CHK,
    "source_url": "https://docs.docker.com/desktop/setup/install/mac-install/"}

# Fix 1: apps wrongly marked 'Not available' on Mac
AV[("Cyberpunk 2077", "macOS")] = "Native"
OV[("Cyberpunk 2077", "macOS")] = {
    "os_versions": "macOS 15.5 or later (Apple silicon only)", "min_cpu": "Apple silicon (M1 or newer)",
    "min_ram_gb": 16, "min_gpu": "Apple silicon GPU (Metal)", "min_vram_gb": None,
    "min_storage_gb": 92, "ssd_required": True, "rec_cpu": "Apple M3 Pro", "rec_ram_gb": 18,
    "rec_gpu": "Apple M3 Pro GPU", "rec_vram_gb": None, "rec_storage_gb": 92, "ssd_recommended": True,
    "note": "Mac version released Jul 2025. 159 GB if bought from the Mac App Store.", "check_status": CHK,
    "source_url": "https://support.cdprojektred.com/en/cyberpunk/mac/sp-technical/issue/2891/cyberpunk-2077-requisiti-soc"}
AV[("Baldur's Gate 3", "macOS")] = "Native"
OV[("Baldur's Gate 3", "macOS")] = {
    "os_versions": "macOS 14.7.1 or later", "min_cpu": "Apple M1, or Intel with AVX2 plus an AMD GPU with 4 GB VRAM",
    "min_ram_gb": 8, "min_gpu": "Apple M1 GPU, or AMD GPU with 4 GB VRAM (NVIDIA not supported)", "min_vram_gb": None,
    "min_storage_gb": 150, "ssd_required": True, "rec_cpu": "Apple M1 Pro or better", "rec_ram_gb": 16,
    "rec_gpu": "Apple M1 Pro GPU or better", "rec_vram_gb": None, "rec_storage_gb": 150, "ssd_recommended": True,
    "note": "Intel Macs need an AMD GPU with at least 4 GB VRAM.", "check_status": CHK,
    "source_url": "https://baldursgate3.game/support/system-requirements_47"}
AV[("Microsoft Defender", "macOS")] = "Native"
OV[("Microsoft Defender", "macOS")] = {"os_versions": "macOS 11 or later", "min_cpu": "Intel or Apple silicon",
    "note": "Microsoft Defender for Mac needs a Microsoft 365 Personal or Family subscription.", "check_status": CHK,
    "source_url": "https://www.microsoft.com/en-gb/microsoft-365/microsoft-defender-for-individuals"}
AV[("Razer Synapse", "macOS")] = "Native"
OV[("Razer Synapse", "macOS")] = {"os_versions": "macOS 15 or later (Apple silicon only)", "min_cpu": "Apple silicon",
    "note": "Synapse 4 for Mac is a Preview release.", "check_status": CHK,
    "source_url": "https://www.razer.com/mena-en/synapse-4-mac"}

# Adobe video apps v27.0: macOS 15+ on Apple silicon only; Windows 11 24H2+
ADOBE27 = "https://community.adobe.com/announcements-504/important-notice-upcoming-system-requirement-changes-in-v27-0-1639158"
for app in ["Adobe Premiere Pro", "Adobe After Effects", "Adobe Audition"]:
    OV[(app, "macOS")] = {"os_versions": "macOS 14 or later (v26.x)",
        "min_cpu": "Intel 6th gen or newer with AVX2, or Apple silicon",
        "note": "Adobe has announced that v27.0 will need macOS 15 and Apple silicon; Intel Macs will stay on v26.x.",
        "check_status": CHK, "source_url": ADOBE27}
    OV[(app, "Windows")] = {"os_versions": "Windows 11 version 24H2 or later", "min_os_version": 11}
OV[("Adobe After Effects", "macOS")].update({
    "min_gpu": "Apple silicon (16 GB unified memory) or Intel Mac with AMD GPU, 4 GB VRAM", "min_vram_gb": None})

# Apple pro apps
OV[("Logic Pro", "macOS")] = {"os_versions": "macOS 15.6 or later (Apple silicon only)", "min_cpu": "Apple silicon",
    "note": "Apple's support page lists macOS 26.6 for the newest release; older Logic versions run on 15.6.",
    "check_status": CHK, "source_url": "https://www.apple.com/logic-pro/specs/"}
OV[("Final Cut Pro", "macOS")] = {"os_versions": "macOS 15.6 or later", "min_ram_gb": 8, "rec_ram_gb": 16,
    "min_storage_gb": 7.2, "min_gpu": "Metal-capable GPU (Intel Macs)", "min_vram_gb": None,
    "note": "Some features (e.g. Visual Search, Transcript Search) need Apple silicon.", "check_status": CHK,
    "source_url": "https://www.apple.com/final-cut-pro/specs/"}
OV[("Xcode", "macOS")] = {"os_versions": "macOS 26.6 or later (Xcode 27)",
    "note": "Older Xcode releases run on older macOS (e.g. Xcode 26.0–26.3 on macOS 15.6+).", "check_status": CHK,
    "source_url": "https://developer.apple.com/xcode/system-requirements/"}

# Unreal Engine 5 on Mac: Apple silicon, 16 GB, macOS 14.5+
OV[("Unreal Engine 5", "macOS")] = {"os_versions": "macOS 14.5 or later (Apple silicon only)",
    "min_cpu": "Apple silicon (M1 or newer)", "min_ram_gb": 16, "min_gpu": "Metal 1.2 GPU (Apple silicon)", "min_vram_gb": None,
    "rec_cpu": "Apple M3", "rec_ram_gb": 32, "rec_gpu": None, "rec_vram_gb": None,
    "note": "Figures for UE 5.8. Nanite and Virtual Shadow Maps need M2 or later.", "check_status": CHK,
    "source_url": "https://dev.epicgames.com/documentation/en-us/unreal-engine/macos-development-requirements-for-unreal-engine"}

# SketchUp 2024–2026: OpenGL 3.1 (classic) / Metal 2 or DX12 (new engine); Windows 11; macOS 14+
SKU = "https://help.sketchup.com/en/sketchup/system-requirements"
OV[("SketchUp", "Windows")] = {"os_versions": "Windows 11", "min_os_version": 11, "min_cpu": "2 GHz+",
    "min_ram_gb": 8, "min_gpu": "OpenGL 3.1 (classic renderer) or DirectX 12 feature level 11.0 (new engine)",
    "min_vram_gb": None, "min_storage_gb": 6, "rec_gpu": "Discrete GPU with 8 GB VRAM", "rec_vram_gb": 8,
    "check_status": CHK, "source_url": SKU}
OV[("SketchUp", "macOS")] = {"os_versions": "macOS 14 or later", "min_cpu": "2.1 GHz+ Intel, or Apple M1",
    "min_ram_gb": 8, "min_gpu": "OpenGL 3.1 or Metal 2 GPU with 1 GB memory", "min_vram_gb": 1, "min_storage_gb": 6,
    "rec_gpu": None, "rec_vram_gb": None, "check_status": CHK, "source_url": SKU}

# Other Mac version fixes
OV[("Steam", "macOS")] = {"os_versions": "macOS 12 or later", "check_status": CHK3,
    "source_url": "https://www.macrumors.com/2025/08/06/steam-client-requires-macOS-12-october-15/"}
ABL = "https://help.ableton.com/hc/articles/115001663530"
OV[("Ableton Live", "Windows")] = {"os_versions": "Windows 10 (22H2) or 11", "min_os_version": 10,
    "min_cpu": "5th-gen Intel Core i5, or AMD Ryzen with AVX2 (Windows on Arm via emulation)", "min_ram_gb": 8,
    "min_storage_gb": 6, "check_status": CHK, "source_url": ABL}
OV[("Ableton Live", "macOS")] = {"os_versions": "macOS 11.7.10 or later (Intel Macs up to macOS 26)",
    "min_cpu": "Intel Core i5 or Apple silicon", "min_ram_gb": 8, "min_storage_gb": 8, "check_status": CHK, "source_url": ABL}
OV.setdefault(("Blender", "macOS"), {})["note"] = "Blender 5.0+ needs Apple silicon; Intel Macs can use Blender 4.5 LTS."
OV[("Ollama", "macOS")] = {"note": "On Intel Macs Ollama runs on the CPU only (no GPU acceleration)."}

# ---------------- build ----------------
app_rows, req_rows = [], []
for i, r in enumerate(rows, 1):
    (name, cat, typ, os_str, mincpu, minram, mingpu, mindisk,
     reccpu, recram, recgpu, recdisk, notes, source, status) = r
    app_id = i
    app_rows.append({"app_id": app_id, "app_name": name, "category": cat, "app_type": typ,
                     "notes": notes or None, "source_url": source, "check_status": status})
    av, ver = availability(name, typ, os_str)
    for o in OSES:
        a = AV.get((name, o), av[o])
        base = {"app_id": app_id, "app_name": name, "os": o, "availability": a,
                "supported": a != "Not available"}
        empty = dict.fromkeys(["os_versions", "min_os_version", "min_cpu", "min_ram_gb", "min_gpu",
                               "min_vram_gb", "min_storage_gb", "ssd_required", "rec_cpu", "rec_ram_gb",
                               "rec_gpu", "rec_vram_gb", "rec_storage_gb", "ssd_recommended", "notes"])
        rec = {**base, **empty, "check_status": status, "source_url": source}
        extra = []
        if a in ("Native", "Command line only"):
            v = ver.get(o)
            rec.update({
                "os_versions": v,
                "min_os_version": win_ver(v) if o == "Windows" else mac_ver(v) if o == "macOS" else None,
                "min_cpu": clean(mincpu), "min_ram_gb": gb(minram), "min_gpu": clean(mingpu),
                "min_vram_gb": vram(mingpu), "min_storage_gb": gb(mindisk), "ssd_required": is_ssd(mindisk),
                "rec_cpu": clean(reccpu), "rec_ram_gb": gb(recram), "rec_gpu": clean(recgpu),
                "rec_vram_gb": vram(recgpu), "rec_storage_gb": gb(recdisk), "ssd_recommended": is_ssd(recdisk),
            })
            # Keep the nuance when a figure isn't a plain number
            for label, txt in [("Min RAM", minram), ("Rec RAM", recram),
                               ("Min storage", mindisk), ("Rec storage", recdisk)]:
                t = clean(txt)
                if t and not PLAIN.match(t) and not t.lower().startswith("none"):
                    extra.append(f"{label} as published: {t}")
        elif a == "Browser":
            rec["os_versions"] = "Any current browser"
            rec["min_storage_gb"] = 0
            if typ != "Web app":
                extra.append("Use the web version on this OS.")
        else:
            extra.append(f"No {o} version.")
        for key in [(name, "*"), (name, o)]:
            ov = dict(OV.get(key, {}))
            if a == "Not available" or (a == "Browser" and typ != "Web app"):
                ov = {k: v for k, v in ov.items() if k == "note"}
            note = ov.pop("note", None)
            rec.update(ov)
            if note:
                extra.insert(0, note)
        if (name, o) in OV and "os_versions" in OV[(name, o)] and rec["os_versions"] and o != "Windows":
            rec["min_os_version"] = mac_ver(rec["os_versions"]) if o == "macOS" else None
        rec["notes"] = " ".join(extra) or None
        req_rows.append(rec)

# ---------------- write ----------------
APP_COLS = list(app_rows[0].keys())
REQ_COLS = ["app_id", "app_name", "os", "availability", "supported", "os_versions", "min_os_version",
            "min_cpu", "min_ram_gb", "min_gpu", "min_vram_gb", "min_storage_gb", "ssd_required",
            "rec_cpu", "rec_ram_gb", "rec_gpu", "rec_vram_gb", "rec_storage_gb", "ssd_recommended",
            "notes", "check_status", "source_url"]

for fname, cols, data in [("applications.csv", APP_COLS, app_rows), ("requirements_by_os.csv", REQ_COLS, req_rows)]:
    with open(fname, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=cols)
        w.writeheader()
        for d in data:
            w.writerow({k: ("" if d[k] is None else d[k]) for k in cols})

wb = Workbook()
font = Font(name="Arial", size=10)
hfont = Font(name="Arial", size=10, bold=True, color="FFFFFF")
fills = {"min": PatternFill("solid", fgColor="2F5496"), "rec": PatternFill("solid", fgColor="548235"),
         "ssd_required": PatternFill("solid", fgColor="2F5496"), "ssd_recommended": PatternFill("solid", fgColor="548235")}
dark = PatternFill("solid", fgColor="404040")

def sheet(ws, cols, data, tname, widths):
    ws.append(cols)
    for d in data:
        ws.append([d[c] for c in cols])
    for c in ws[1]:
        c.font = hfont
        c.fill = fills.get(c.value) or fills.get(c.value.split("_")[0]) or dark
        c.alignment = Alignment(vertical="center")
    for row in ws.iter_rows(min_row=2):
        for c in row:
            c.font = font
            c.alignment = Alignment(vertical="top", wrap_text=isinstance(c.value, str) and len(c.value) > 30)
    for i, col in enumerate(cols, 1):
        ws.column_dimensions[get_column_letter(i)].width = widths.get(col, 14)
    t = Table(displayName=tname, ref=f"A1:{get_column_letter(len(cols))}{len(data)+1}")
    t.tableStyleInfo = TableStyleInfo(name="TableStyleLight1", showRowStripes=True)
    ws.add_table(t)
    ws.freeze_panes = "D2" if tname == "RequirementsByOS" else "C2"

ws = wb.active
ws.title = "requirements_by_os"
sheet(ws, REQ_COLS, req_rows, "RequirementsByOS",
      {"app_id": 8, "app_name": 26, "os": 10, "availability": 15, "supported": 10, "os_versions": 30,
       "min_os_version": 10, "min_cpu": 30, "min_gpu": 30, "rec_cpu": 30, "rec_gpu": 30, "notes": 45,
       "check_status": 26, "source_url": 40})
ws2 = wb.create_sheet("applications")
sheet(ws2, APP_COLS, app_rows, "Applications",
      {"app_id": 8, "app_name": 30, "category": 16, "app_type": 16, "notes": 50, "source_url": 50, "check_status": 30})

about = wb.create_sheet("About")
lines = [
    ("Software hardware requirements – database layout", 13),
    ("Compiled 13 October 2026. 200 applications × 3 operating systems = 600 rows in requirements_by_os.", 0),
    ("", 0),
    ("Tables", 11),
    ("applications – one row per app (app_id is the key).", 0),
    ("requirements_by_os – one row per app per OS (key: app_id + os). Joins to applications on app_id.", 0),
    ("Both tables are also supplied as CSV files for direct import.", 0),
    ("", 0),
    ("Columns", 11),
    ("availability: Native (installable app) · Browser (use the web version) · Command line only · Not available.", 0),
    ("supported: TRUE unless availability is 'Not available'.", 0),
    ("min_os_version: Windows major version (10/11) or macOS version (e.g. 13, 10.15). Blank = not stated as a number; see os_versions.", 0),
    ("*_ram_gb, *_vram_gb, *_storage_gb: numbers in GB (MB converted, e.g. 512 MB = 0.5). Compare directly with the user's machine.", 0),
    ("min_storage_gb = 0 for browser rows (nothing to install).", 0),
    ("ssd_required / ssd_recommended: TRUE where the vendor names an SSD/NVMe drive; blank otherwise.", 0),
    ("min_cpu / min_gpu / rec_cpu / rec_gpu: vendor wording. Matching these to a user's CPU/GPU needs a benchmark lookup (e.g. model → score).", 0),
    ("notes: OS-specific caveats, plus the original wording wherever a figure was more than a single number.", 0),
    ("", 0),
    ("Blanks", 11),
    ("A blank (NULL) spec means the vendor doesn't publish that figure. Treat it as 'no stated requirement', not 'zero'.", 0),
    ("", 0),
    ("Example check (SQL)", 11),
    ("SELECT a.app_name, r.availability FROM requirements_by_os r JOIN applications a USING (app_id)", 0),
    ("WHERE r.os = 'Windows' AND r.supported AND (r.min_ram_gb IS NULL OR r.min_ram_gb <= :user_ram_gb)", 0),
    ("  AND (r.min_vram_gb IS NULL OR r.min_vram_gb <= :user_vram_gb) AND (r.min_os_version IS NULL OR r.min_os_version <= :user_os_version);", 0),
    ("", 0),
    ("check_status", 11),
    ("'Checked Oct 2026 – vendor page' / '– source quoting vendor' were verified today; 'Vendor spec, not re-checked – verify' should be confirmed before relying on it.", 0),
]
for t, size in lines:
    about.append([t])
    c = about.cell(about.max_row, 1)
    c.font = Font(name="Consolas" if t.startswith(("SELECT", "WHERE", "  AND")) else "Arial",
                  size=size or 10, bold=bool(size))
about.column_dimensions["A"].width = 140
wb.move_sheet("About", offset=-2)
wb.save("Software_Requirements_by_OS.xlsx")
print("apps", len(app_rows), "req rows", len(req_rows))
