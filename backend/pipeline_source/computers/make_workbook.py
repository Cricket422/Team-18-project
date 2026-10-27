"""Write Computers_Compatibility.xlsx from computers/computers.csv and computers/compatibility.csv."""
import os
import pandas as pd
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter
from openpyxl.formatting.rule import CellIsRule

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))   # the pipeline folder, wherever it is
D = os.path.join(ROOT, "computers") + os.sep
C = pd.read_csv(D + "computers.csv")
X = pd.read_csv(D + "compatibility.csv")
A = pd.read_csv(os.path.join(ROOT, "applications.csv"))[["app_id", "app_name", "category"]]
X = X.merge(A[["app_id", "app_name"]], on="app_id")

CODE = {"Meets recommended": "Rec", "Meets minimum": "Min", "Fails minimum": "Fail", "Inconclusive": "?",
        "Runs in browser": "Web", "Not available on this OS": "N/A"}
FILL = {"Rec": "1E7B34", "Min": "A9D18E", "Fail": "E06666", "?": "FFD966", "Web": "9FC5E8", "N/A": "D9D9D9"}
FONT_C = {"Rec": "FFFFFF"}
F = "Arial"
H = Font(name=F, bold=True, color="FFFFFF"); HF = PatternFill("solid", fgColor="1F3864")
BODY = Font(name=F, size=10); BOLD = Font(name=F, bold=True, size=10)
thin = Side(style="thin", color="BFBFBF")

wb = Workbook()

# ---------------- About ----------------
ws = wb.active; ws.title = "About"
n_lin = int(C.also_checked_on_linux.sum())
lines = [
    ("Computers × software compatibility", Font(name=F, bold=True, size=14)),
    (f"Built 25 October 2026. {len(C)} popular laptops and desktops (2018–2026) from HP, Apple, Dell, Lenovo, Acer, "
     f"Samsung, Microsoft, LG, Alienware, ASUS and MSI, each checked against the {A.shape[0]} apps in Software_Requirements_by_OS.xlsx.", BODY),
    ("", BODY),
    ("Sheets", BOLD),
    ("computers – one row per machine (key: computer_id). Each is the model's most common retail configuration; config_source says where that came from.", BODY),
    ("matrix – one row per machine, one column per app, for the machine's own operating system. Counts per verdict on the left.", BODY),
    (f"matrix_linux – the {n_lin} x86 Windows PCs checked against the apps' Linux versions (useful for reusing an older PC with Linux).", BODY),
    ("compatibility – the same results as a long table: computer_id + app_id + os → verdict and the reason. This is the table to load into the database.", BODY),
    ("", BODY),
    ("Codes", BOLD),
    ("Rec = meets the vendor's recommended spec · Min = meets the minimum · Fail = below the minimum (reason in compatibility.detail) · "
     "? = can't tell from the published requirements · Web = no app for this OS, use the web version · N/A = not available on this OS", BODY),
    ("", BODY),
    ("How each machine is described", BOLD),
    ("os_version_max is the newest OS the machine can officially run: Windows 11 for every Windows PC here except the HP Laptop 14-dq0033dx "
     "(Celeron N4020, eligibility not confirmed, kept at Windows 10); macOS 27 for every Apple silicon Mac; Intel Macs at their last version "
     "(14.8, 15.7 or 26.6 – the latest point releases, Aug 2026).", BODY),
    ("CPU and GPU scores come from cpu_benchmarks / gpu_benchmarks (PassMark). Integrated GPUs are scored through the CPU's integrated_gpu column. "
     "Apple GPUs and the iMac 2020's Radeon Pro 5300 have no PassMark G3D score.", BODY),
    ("Windows edition matters for apps that don't support Windows Home (e.g. SOLIDWORKS). Machines sold in S mode are flagged: apps from outside "
     "the Microsoft Store need S mode switched off first (free, one-way).", BODY),
    ("Vulkan 1.3: Intel's Windows driver lists it for 6th-gen Core and newer (https://downloadmirror.intel.com/871509/ReleaseNotes_101.2140.pdf); "
     "NVIDIA, AMD and Adreno X1 support it; macOS has no native Vulkan, so Vulkan-1.3 apps come out as '?' on Macs.", BODY),
    ("", BODY),
    ("How the verdict is worked out", BOLD),
    ("Same rules as the requirements workbook's About sheet (OS version, Apple silicon, Windows on Arm, AVX2, cores, RAM, VRAM with the "
     "shared-memory rule, storage, SSD, CPU and GPU scores). For this table the CPU wording vendors use ('Intel Core i3 or above', "
     "'Intel Core 9th gen or newer', 'Core i5 8th gen / Ryzen 3000') is also resolved, since each machine's exact CPU is known.", BODY),
    ("Vendor-locked apps: NVIDIA App needs a GeForce RTX 20-series or newer GPU; AMD Software needs Radeon graphics (AMD says handhelds aren't "
     "supported).", BODY),
    ("", BODY),
    ("Limits", BOLD),
    ("'Meets minimum' means the machine meets the published minimum, not that the app runs well. Benchmark scores are averages – a laptop GPU "
     "running at low power can be slower than its score suggests.", BODY),
    ("Configurations marked 'compiled, not individually re-checked' come from manufacturers' spec sheets for a common retail model; the "
     "best-seller rankings (laptopmedia.com, Amazon data) and Apple/everymac pages are cited where used. A shop may sell other configurations "
     "of the same model – check RAM and storage on the actual unit.", BODY),
    ("PassMark data: check PassMark's licence before publishing their scores in a public app.", BODY),
]
for i, (t, f) in enumerate(lines, 1):
    c = ws.cell(row=i, column=1, value=t); c.font = f; c.alignment = Alignment(wrap_text=True, vertical="top")
ws.column_dimensions["A"].width = 150

def table(ws, df, widths=None):
    ws.append(list(df.columns))
    for c in ws[1]: c.font = H; c.fill = HF; c.alignment = Alignment(vertical="center", wrap_text=True)
    for row in df.itertuples(index=False):
        ws.append([None if (isinstance(v, float) and pd.isna(v)) else v for v in row])
    for row in ws.iter_rows(min_row=2):
        for c in row: c.font = BODY
    for i, col in enumerate(df.columns, 1):
        ws.column_dimensions[get_column_letter(i)].width = (widths or {}).get(col, max(10, min(40, len(col) + 2)))
    ws.freeze_panes = "B2"; ws.auto_filter.ref = ws.dimensions

# ---------------- computers ----------------
ws = wb.create_sheet("computers")
table(ws, C, {"model": 60, "cpu_name": 38, "gpu_name": 36, "config_source": 60, "notes": 50, "brand": 11})

# ---------------- matrices ----------------
apps = A.sort_values("app_id")
def matrix(name, sub, comps):
    ws = wb.create_sheet(name)
    piv = sub.pivot_table(index="computer_id", columns="app_id", values="verdict", aggfunc="first")
    fixed = ["computer_id", "brand", "model", "os"]
    counts = ["Rec", "Min", "Fail", "?", "Web", "N/A"]
    head = fixed + [f"# {k}" for k in counts] + [a for a in apps.app_name]
    ws.append(head)
    first_app_col = len(fixed) + len(counts) + 1
    last_col = get_column_letter(len(head))
    for r_i, (_, c) in enumerate(comps.iterrows(), 2):
        row = [c.computer_id, c.brand, c.model, name == "matrix_linux" and "Linux" or c.os]
        a0, a1 = get_column_letter(first_app_col), last_col
        row += [f'=COUNTIF({a0}{r_i}:{a1}{r_i},"{k}")' if k != "?" else f'=COUNTIF({a0}{r_i}:{a1}{r_i},"~?")' for k in counts]
        row += [CODE[piv.at[c.computer_id, aid]] for aid in apps.app_id]
        ws.append(row)
    for cell in ws[1]:
        cell.font = H; cell.fill = HF
        cell.alignment = Alignment(text_rotation=90 if cell.column >= first_app_col else 0, vertical="bottom", horizontal="center", wrap_text=cell.column < first_app_col)
    ws.row_dimensions[1].height = 150
    for row in ws.iter_rows(min_row=2):
        for cell in row:
            cell.font = BODY
            if cell.column >= first_app_col:
                cell.alignment = Alignment(horizontal="center"); cell.border = Border(left=thin, right=thin, top=thin, bottom=thin)
    rng = f"{get_column_letter(first_app_col)}2:{last_col}{ws.max_row}"
    for k, col in FILL.items():
        ws.conditional_formatting.add(rng, CellIsRule(operator="equal", formula=[f'"{k}"'],
                                      fill=PatternFill("solid", fgColor=col, bgColor=col),
                                      font=Font(name=F, size=10, color=FONT_C.get(k, "000000"))))
    widths = {1: 11, 2: 11, 3: 52, 4: 9}
    for i in range(1, len(head) + 1):
        ws.column_dimensions[get_column_letter(i)].width = widths.get(i, 7 if i < first_app_col else 4.5)
    ws.freeze_panes = ws.cell(row=2, column=first_app_col)
    ws.auto_filter.ref = f"A1:{last_col}{ws.max_row}"

own = X[X.os == X.computer_id.map(C.set_index("computer_id").os)]
matrix("matrix", own, C)
matrix("matrix_linux", X[X.os == "Linux"], C[C.also_checked_on_linux])

# ---------------- compatibility (long) ----------------
ws = wb.create_sheet("compatibility")
L = X.merge(C[["computer_id", "model"]], on="computer_id")[["computer_id", "model", "app_id", "app_name", "os", "verdict", "detail"]]
L = L.sort_values(["computer_id", "os", "app_id"])
table(ws, L, {"model": 48, "app_name": 30, "verdict": 22, "detail": 100})

wb.save(os.path.join(ROOT, "computers", "Computers_Compatibility.xlsx"))
print("saved", len(C), "computers,", len(L), "rows")
