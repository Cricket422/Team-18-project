"""Import the PC parts the "build your own PC" feature uses, keeping only the most reliable records.

    python3 parts/fetch_buildcores.py     download the pinned BuildCores OpenDB release (once)
    python3 parts/import_parts.py         check every part, write parts/out/*.csv and parts/quality_report.md

Run after add_benchmarks.py: CPUs and graphics cards are linked to the benchmark scores in cpu_benchmarks.csv and
gpu_benchmarks.csv, the same scores the rest of the catalogue uses.

Every part goes through these stages, in order, and is left out at the first one it fails (the reason is recorded
in parts/out/excluded.csv and counted in the report):

  schema     passes BuildCores' own JSON schema for its category
  desktop    is a part for a desktop build that our checks cover (not laptop RAM, server boards, SAS drives, ...)
  complete   has every field a compatibility check needs (optional fields are allowed to be blank)
  sane       values are in a sensible range and agree with each other (e.g. RAM capacity = sticks x stick size)
  matched    CPUs and graphics cards only: matches a part with a benchmark score in our catalogue, and its cores,
             threads or memory agree with ours
  traceable  can be traced to an outside source: a retailer listing BuildCores has verified, or the maker's page
  unique     isn't a second copy of a part already included (same name)
  usable     can be part of a build: e.g. a motherboard needs an included CPU for its socket, an included case it
             fits in and included RAM of its type
"""
import collections
import csv
import json
import os
import random
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, ROOT)
sys.path.insert(0, HERE)
from match_key import match_key
from fetch_buildcores import PINNED_COMMIT, CATEGORIES

try:
    import jsonschema
except ImportError:
    sys.exit("Install jsonschema first:  pip install jsonschema")

DATA = os.path.join(HERE, "buildcores")
OUT = os.path.join(HERE, "out")
REPORT = os.path.join(HERE, "quality_report.md")
SPOT_CHECK = os.path.join(HERE, "spot_check.csv")
STAGES = ["schema", "desktop", "complete", "sane", "matched", "traceable", "unique", "usable"]
FILES = {"CPU": "cpu", "Motherboard": "motherboard", "RAM": "ram", "GPU": "gpu", "PSU": "psu",
         "PCCase": "pc_case", "CPUCooler": "cpu_cooler", "Storage": "storage"}
LABELS = {"CPU": "CPUs", "Motherboard": "Motherboards", "RAM": "RAM kits", "GPU": "Graphics cards",
          "PSU": "Power supplies", "PCCase": "Cases", "CPUCooler": "CPU coolers", "Storage": "Storage drives"}
SPOT_CHECK_PER_CATEGORY = 5


class Reject(Exception):
    """A part fails a stage: Reject("complete", "no socket")."""

    def __init__(self, stage, reason):
        super().__init__(reason)
        self.stage, self.reason = stage, reason



# Values BuildCores uses for "no built-in graphics" (seen in the data: "None", and "0" for the Ryzen 5 7500F)
NO_GRAPHICS = {"", "none", "0", "n/a", "no"}

def need(d, *path):
    """The value at path, or Reject("complete") when it's missing or blank."""
    v = d
    for p in path:
        v = v.get(p) if isinstance(v, dict) else None
    if v is None or v == "" or v == []:
        raise Reject("complete", "no " + ".".join(path))
    return v


def number(value, lo, hi, what):
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise Reject("complete", f"{what} isn't a number")
    if value == 0 and lo > 0:
        raise Reject("complete", f"{what} is 0 (not recorded)")
    if not lo <= value <= hi:
        raise Reject("sane", f"{what} {value:g} is outside {lo:g} to {hi:g}")
    return value


def optional_number(d, key, lo, hi, what):
    v = d.get(key)
    return None if v is None else number(v, lo, hi, what)


def socket_name(s):
    """One spelling per socket: 'LGA1700' and 'LGA 1700 ' -> 'LGA 1700'."""
    s = re.sub(r"\s+", " ", s.strip())
    return re.sub(r"^LGA(?=\d)", "LGA ", s)


# Cooler socket names that mean the same mounting as a CPU socket name
COOLER_SOCKETS = {"LGA 1151v2": "LGA 1151"}


def joined(values):
    return "|".join(str(v) for v in values)


# ---------------------------------------------------------------- our benchmark scores (from add_benchmarks.py)
def benchmark_index(path, kind_column, kinds):
    if not os.path.exists(path):
        sys.exit(f"{os.path.basename(path)} is missing: run the pipeline first (python3 run_all.py).")
    index = {}
    with open(path, newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if row[kind_column] not in kinds:
                continue
            for key in [row["match_key"], *(row["aliases"] or "").split("|")]:
                if key.strip():
                    index.setdefault(key.strip(), row)
    return index


SLUG = lambda s: re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")   # same IDs as database/build_db.py
OUR_CPUS = benchmark_index(os.path.join(ROOT, "cpu_benchmarks.csv"), "segment", {"Desktop"})
OUR_GPUS = benchmark_index(os.path.join(ROOT, "gpu_benchmarks.csv"), "gpu_type", {"Discrete", "Workstation"})


def buildcores_key(name):
    """Our match_key, after removing the extra words BuildCores puts in names ('OEM/Tray', '3.5 GHz', '6-Core',
    a trailing socket) and with Intel's 'i7 8700' written as PassMark writes it, 'i7-8700'."""
    s = name.lower()
    s = re.sub(r"\b(oem/tray|oem|tray|boxed|lhr)\b", " ", s)
    s = re.sub(r"\b\d+(\.\d+)?\s*ghz\b|\b\d+-core\b", " ", s)
    s = re.sub(r"\b(lga\s?\d+(-\d)?|am[2-5]\+?|fm[12]\+?)\s*$", " ", s.strip())
    s = re.sub(r"\b(\d+)\s*gb\b", r"\1gb", s)
    s = re.sub(r"\bextreme\b", " ", s)
    k = match_key(s)
    k = re.sub(r"\b(i[3579])\s+(\d{3,5}[a-z]{0,3})\b", r"\1-\2", k)
    return re.sub(r"\s+", " ", k).strip()


# ---------------------------------------------------------------- one function per category: record -> row
def cpu(d):
    sock = socket_name(need(d, "socket"))
    cores, threads = need(d, "cores", "total"), need(d, "cores", "threads")
    tdp = number(need(d, "specifications", "tdp"), 5, 500, "TDP (W)")
    number(cores, 1, 192, "cores"); number(threads, 1, 384, "threads")
    if threads < cores:
        raise Reject("sane", "fewer threads than cores")
    ours = OUR_CPUS.get(buildcores_key(d["metadata"]["name"]))
    if not ours:
        raise Reject("matched", "no benchmark score in our catalogue")
    if str(cores) != ours["cores"] or str(threads) != ours["threads"]:
        raise Reject("matched", f"{cores} cores/{threads} threads, but our catalogue says "
                                f"{ours['cores']}/{ours['threads']}")
    igpu = str(((d.get("specifications") or {}).get("integratedGraphics") or {}).get("model") or "").strip()
    if igpu.lower() in NO_GRAPHICS:   # BuildCores writes "None" for most CPUs without graphics, "0" for at least one
        igpu = ""
    return {"socket": sock, "microarchitecture": d.get("microarchitecture") or "",
            "core_family": d.get("coreFamily") or "", "cores": cores, "threads": threads, "tdp_w": tdp,
            "integrated_graphics": igpu,
            "component_id": "cpu-" + SLUG(ours["match_key"])}


BOARD_SIZES_SERVER = {"SSI EEB", "SSI CEB"}


def motherboard(d):
    form = need(d, "form_factor")
    if form in BOARD_SIZES_SERVER:
        raise Reject("desktop", f"server board ({form})")
    sock = socket_name(need(d, "socket"))
    chipset = need(d, "chipset")
    ram_type = need(d, "memory", "ram_type")
    slots = number(need(d, "memory", "slots"), 1, 16, "RAM slots")
    ram_max = number(need(d, "memory", "max"), 1, 4096, "max RAM (GB)")
    if ram_type not in ("DDR2", "DDR3", "DDR4", "DDR5"):
        raise Reject("sane", f"unknown RAM type {ram_type}")
    devices = d.get("storage_devices") or {}
    sata = devices.get("sata_6_gb_s")
    if sata is None:
        raise Reject("complete", "no storage_devices.sata_6_gb_s")
    sata = number(sata, 0, 16, "SATA ports") + number(devices.get("sata_3_gb_s") or 0, 0, 16, "SATA 3 Gb/s ports")
    if sata == 0:
        sata = ""   # BuildCores records 0 when the count is missing (the spot check found boards with 4-6 shown as 0)
    # M.2 slots aren't imported: the spot check found the counts wrong on 5 of 5 boards (duplicated slots, Wi-Fi
    # slots counted, and the same placeholder pair of slots on about 1,000 boards, even PCIe 3.0-era ones).
    return {"socket": sock, "chipset": chipset, "form_factor": form, "ram_type": ram_type, "ram_slots": slots,
            "ram_max_gb": ram_max, "sata_ports": sata}


RAM_PINS = {"DDR5": "288-pin DIMM", "DDR4": "288-pin DIMM", "DDR3": "240-pin DIMM", "DDR2": "240-pin DIMM"}


def ram(d):
    form = need(d, "form_factor")
    if "SO-DIMM" in form:
        raise Reject("desktop", "laptop RAM (SO-DIMM)")
    if d.get("registered") == "Registered" or re.search(r"\bregistered\b|\brdimm\b", d["metadata"]["name"], re.I):
        raise Reject("desktop", "server RAM (registered)")   # the field is sometimes wrong, so the name counts too
    ram_type = need(d, "ram_type")
    if RAM_PINS.get(ram_type) != form:
        raise Reject("sane", f"{ram_type} as {form}")
    sticks = number(need(d, "modules", "quantity"), 1, 8, "sticks")
    stick_gb = number(need(d, "modules", "capacity_gb"), 0.5, 256, "stick size (GB)")
    total = number(need(d, "capacity"), 1, 1024, "capacity (GB)")
    if sticks * stick_gb != total:
        raise Reject("sane", f"{sticks} x {stick_gb:g} GB isn't {total:g} GB")
    speed = number(need(d, "speed"), 200, 12000, "speed (MT/s)")
    return {"ram_type": ram_type, "sticks": sticks, "stick_gb": stick_gb, "capacity_gb": total, "speed_mts": speed,
            "cas_latency": d.get("cas_latency") or ""}


def gpu(d):
    chipset = need(d, "chipset")
    vram = number(need(d, "memory"), 0.5, 128, "memory (GB)")
    tdp = number(need(d, "tdp"), 10, 800, "TDP (W)")
    length = number(need(d, "length"), 60, 450, "length (mm)")
    power = need(d, "power_connectors")
    for key in ("pcie_6_pin", "pcie_8_pin", "pcie_12VHPWR", "pcie_12V_2x6"):
        if power.get(key) is None:
            raise Reject("complete", f"no power_connectors.{key}")
    key = re.sub(r"\s+\d+gb$", "", buildcores_key(chipset))
    vram_text = f"{vram:g}gb"
    ours = OUR_GPUS.get(f"{key} {vram_text}") or OUR_GPUS.get(key)
    if not ours:
        raise Reject("matched", "no benchmark score in our catalogue")
    if ours["typical_vram_gb"] and abs(float(ours["typical_vram_gb"]) - vram) > 0.01:
        raise Reject("matched", f"a {vram:g} GB version: our benchmark is for the {float(ours['typical_vram_gb']):g} GB one")
    counts = [power["pcie_6_pin"], power["pcie_8_pin"], power["pcie_12VHPWR"] + power["pcie_12V_2x6"]]
    if not any(counts) and tdp > 75:
        counts = ["", "", ""]   # a card over 75 W can't run on the slot alone: 0 connectors means not recorded
    return {"chipset": chipset, "vram_gb": vram, "tdp_w": tdp, "length_mm": length,
            "slot_width": slots if isinstance(slots := d.get("case_expansion_slot_width"), (int, float)) and 1 <= slots <= 5
                          else "",   # some records hold a length here (e.g. 140): those count as not known
            "pcie_6_pin": counts[0], "pcie_8_pin": counts[1], "pcie_16_pin": counts[2],
            "component_id": "gpu-" + SLUG(ours["match_key"])}


PSU_SIZES = {"ATX", "SFX", "SFX-L", "TFX", "Flex ATX", "ATX/EPS"}


def psu(d):
    form = need(d, "form_factor")
    if form not in PSU_SIZES:
        raise Reject("desktop", f"unusual power supply size ({form})")
    watts = number(need(d, "wattage"), 150, 2500, "wattage (W)")
    conn = need(d, "connectors")
    for key in ("atx_24_pin", "eps_8_pin", "pcie_6_plus_2_pin", "pcie_12vhpwr"):
        if conn.get(key) is None:
            raise Reject("complete", f"no connectors.{key}")
    if conn["atx_24_pin"] < 1:
        raise Reject("sane", "no 24-pin motherboard connector")
    counts = [conn["eps_8_pin"], conn["pcie_6_plus_2_pin"], conn["pcie_12vhpwr"]]
    if not any(counts):
        counts = ["", "", ""]   # no CPU or graphics connectors at all means not recorded (e.g. a Corsair RM750x)
    return {"form_factor": "ATX" if form == "ATX/EPS" else form, "wattage": watts,
            "efficiency": d.get("efficiency_rating") or "", "modular": d.get("modular") or "",
            "eps_8_pin": counts[0], "pcie_8_pin": counts[1], "pcie_16_pin": counts[2]}


def pc_case(d):
    boards = need(d, "supported_motherboard_form_factors")
    max_gpu = number(need(d, "max_video_card_length"), 100, 700, "max graphics card length (mm)")
    max_cooler = optional_number(d, "max_cpu_cooler_height", 10, 250, "max cooler height (mm)")
    included = need(d, "power_supply")
    if included in ("None", "Not Included"):
        psu_watts = ""
    elif re.fullmatch(r"\d+ W", included):
        psu_watts = int(included[:-2])
    else:
        raise Reject("complete", f"included power supply unclear ({included})")
    return {"form_factor": d.get("form_factor") or "", "board_sizes": joined(boards), "max_gpu_mm": max_gpu,
            "max_cooler_mm": "" if max_cooler is None else max_cooler,
            "psu_sizes": joined(d.get("supported_power_supply_form_factors") or []), "included_psu_w": psu_watts}


RADIATORS = {120, 140, 240, 280, 360, 420, 480}


def cpu_cooler(d):
    sockets = [COOLER_SOCKETS.get(socket_name(s), socket_name(s)) for s in need(d, "cpu_sockets")]
    water = d.get("water_cooled")
    if water is None:
        raise Reject("complete", "no water_cooled")
    if water:
        radiator = need(d, "radiator_size")
        if radiator not in RADIATORS:
            raise Reject("sane", f"unusual radiator size {radiator}")
        height = ""
    else:
        radiator = ""
        height = number(need(d, "height"), 10, 200, "height (mm)")
    return {"sockets": joined(sorted(set(sockets))), "water_cooled": bool(water), "height_mm": height,
            "radiator_mm": radiator}


STORAGE_SIZES = {'2.5"': "2.5in", '3.5"': "3.5in", "M.2-2230": "M.2", "M.2-2242": "M.2", "M.2-2260": "M.2",
                 "M.2-2280": "M.2"}


def storage(d):
    form = need(d, "form_factor")
    interface = need(d, "interface")
    if form not in STORAGE_SIZES or re.search(r"SAS|mSATA", interface):
        raise Reject("desktop", f"drive type our checks don't cover ({form}, {interface})")
    kind = need(d, "storage_type")
    capacity = number(need(d, "capacity"), 16, 40000, "capacity (GB)")
    nvme = d.get("nvme")
    if nvme is None:
        raise Reject("complete", "no nvme")
    bus = "NVMe" if "PCIe" in interface else "SATA" if "SATA" in interface else None
    if bus is None:
        raise Reject("sane", f"unknown interface {interface}")
    if (bus == "NVMe") != bool(nvme):
        raise Reject("sane", f"interface {interface} but nvme={nvme}")
    if STORAGE_SIZES[form] != "M.2" and bus == "NVMe":
        raise Reject("sane", f"NVMe drive in a {form} size")
    return {"storage_type": kind, "form_factor": STORAGE_SIZES[form],
            "m2_size": form[4:] if form.startswith("M.2") else "", "interface": bus, "capacity_gb": capacity}


CONVERT = {"CPU": cpu, "Motherboard": motherboard, "RAM": ram, "GPU": gpu, "PSU": psu, "PCCase": pc_case,
           "CPUCooler": cpu_cooler, "Storage": storage}


# ---------------------------------------------------------------- the stages
def traceable(d):
    maker = (d.get("general_product_information") or {}).get("manufacturer_url") or ""
    listings = (d.get("identifiers") or {}).get("retailer_listings") or []
    verified = sum(1 for listing in listings if listing.get("verified"))
    if not maker and not verified:
        raise Reject("traceable", "no maker's page and no verified retailer listing")
    return maker, verified


def load_category(category):
    folder = os.path.join(DATA, "open-db", category)
    with open(os.path.join(DATA, "schemas", f"{category}.schema.json"), encoding="utf-8") as f:
        validator = jsonschema.Draft7Validator(json.load(f))
    kept, rejected, total = [], [], 0
    for filename in sorted(os.listdir(folder)):
        if not filename.endswith(".json"):
            continue
        total += 1
        with open(os.path.join(folder, filename), encoding="utf-8") as f:
            d = json.load(f)
        meta = d.get("metadata") or {}
        part = {"part_id": d.get("opendb_id") or filename[:-5], "name": (meta.get("name") or "").strip(),
                "brand": meta.get("manufacturer") or ""}
        try:
            error = next(validator.iter_errors(d), None)
            if error is not None:
                raise Reject("schema", error.message[:120])
            if not part["name"] or not part["brand"]:
                raise Reject("complete", "no name or maker")
            row = CONVERT[category](d)
            part["maker_url"], part["verified_listings"] = traceable(d)
            kept.append({**part, **row})
        except Reject as r:
            rejected.append({**part, "stage": r.stage, "reason": r.reason})
    return total, kept, rejected


def remove_duplicates(rows):
    """Same name twice (usually colour variants with the same specs): keep the best-sourced one."""
    best = {}
    for row in sorted(rows, key=lambda r: (not r["maker_url"], -r["verified_listings"], r["part_id"])):
        best.setdefault(row["name"].lower(), row)
    kept_ids = {r["part_id"] for r in best.values()}
    dupes = [{**{k: r[k] for k in ("part_id", "name", "brand")}, "stage": "unique",
              "reason": "same name as another included part"} for r in rows if r["part_id"] not in kept_ids]
    return [r for r in rows if r["part_id"] in kept_ids], dupes


def remove_unusable(parts):
    """Leave out parts that can't be in any build with the other included parts. Repeats until nothing changes,
    because leaving out a motherboard can leave a CPU with nothing to go in."""
    dropped = {c: [] for c in parts}

    def drop(category, test, reason):
        keep = []
        for row in parts[category]:
            if test(row):
                keep.append(row)
            else:
                row["_reason"] = reason
                dropped[category].append(row)
        parts[category] = keep

    while True:
        before = sum(len(v) for v in parts.values())
        cpu_sockets = {r["socket"] for r in parts["CPU"]}
        board_sockets = {r["socket"] for r in parts["Motherboard"]}
        case_sizes = {s for r in parts["PCCase"] for s in r["board_sizes"].split("|")}
        board_sizes = {r["form_factor"] for r in parts["Motherboard"]}
        ram_types = {r["ram_type"] for r in parts["RAM"]}
        board_ram = {r["ram_type"] for r in parts["Motherboard"]}
        drop("CPU", lambda r: r["socket"] in board_sockets, "no included motherboard has its socket")
        drop("Motherboard", lambda r: r["socket"] in cpu_sockets, "no included CPU fits its socket")
        drop("Motherboard", lambda r: r["form_factor"] in case_sizes, "no included case takes its size")
        drop("Motherboard", lambda r: r["ram_type"] in ram_types, "no included RAM of its type")
        drop("RAM", lambda r: r["ram_type"] in board_ram, "no included motherboard takes its type")
        drop("CPUCooler", lambda r: bool(set(r["sockets"].split("|")) & cpu_sockets), "fits no included CPU's socket")
        drop("PCCase", lambda r: bool(set(r["board_sizes"].split("|")) & board_sizes), "takes no included motherboard")
        if sum(len(v) for v in parts.values()) == before:
            break
    return {c: [{**{k: r[k] for k in ("part_id", "name", "brand")}, "stage": "usable", "reason": r.pop("_reason")}
                for r in rows] for c, rows in dropped.items()}


def write_csv(path, rows, columns=None):
    columns = columns or list(rows[0].keys())
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=columns, extrasaction="ignore")
        w.writeheader()
        w.writerows(rows)


# ---------------------------------------------------------------- spot check and report
def claims(category, r):
    """The facts a person checks against the maker's page, in one line."""
    return {
        "CPU": lambda: f"socket {r['socket']}; {r['cores']} cores / {r['threads']} threads; TDP {r['tdp_w']} W",
        "Motherboard": lambda: f"socket {r['socket']}; {r['chipset']}; {r['form_factor']}; {r['ram_slots']} x "
                               f"{r['ram_type']} up to {r['ram_max_gb']} GB; {r['sata_ports'] or '?'} SATA",
        "RAM": lambda: f"{r['ram_type']} {r['sticks']} x {r['stick_gb']:g} GB = {r['capacity_gb']:g} GB; "
                       f"{r['speed_mts']} MT/s",
        "GPU": lambda: f"{r['chipset']}; {r['vram_gb']:g} GB; {r['length_mm']} mm long; {r['tdp_w']} W; power "
                       f"{r['pcie_6_pin']}x6-pin {r['pcie_8_pin']}x8-pin {r['pcie_16_pin']}x16-pin",
        "PSU": lambda: f"{r['wattage']} W; {r['form_factor']}; {r['pcie_8_pin']}x PCIe 8-pin, "
                       f"{r['pcie_16_pin']}x 16-pin",
        "PCCase": lambda: f"boards {r['board_sizes'].replace('|', ', ')}; GPU up to {r['max_gpu_mm']} mm; "
                          f"cooler up to {r['max_cooler_mm'] or '?'} mm",
        "CPUCooler": lambda: f"sockets {r['sockets'].replace('|', ', ')}; " +
                             (f"{r['radiator_mm']} mm radiator" if r["water_cooled"] else f"{r['height_mm']} mm tall"),
        "Storage": lambda: f"{r['storage_type']}; {r['form_factor']} {r['m2_size']}; {r['interface']}; "
                           f"{r['capacity_gb']} GB",
    }[category]()


def make_spot_check(parts):
    """A fixed random sample of included parts for a person to check against the maker's page. Created once:
    later runs keep the file so the results people fill in aren't lost."""
    if os.path.exists(SPOT_CHECK):
        return
    rng = random.Random(2026)
    rows = []
    for category in CATEGORIES:
        for r in rng.sample(parts[category], min(SPOT_CHECK_PER_CATEGORY, len(parts[category]))):
            rows.append({"round": 1, "category": category, "part_id": r["part_id"], "name": r["name"],
                         "claims": claims(category, r), "maker_url": r["maker_url"],
                         "buildcores_url": f"https://github.com/buildcores/buildcores-open-db/blob/{PINNED_COMMIT}"
                                           f"/open-db/{category}/{r['part_id']}.json",
                         "checked_by": "", "matches": "", "source_used": "", "notes": ""})
    write_csv(SPOT_CHECK, rows)


def spot_check_summary():
    with open(SPOT_CHECK, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    done = [r for r in rows if r["matches"].strip()]
    ok = [r for r in done if r["matches"].strip().lower() in ("yes", "y")]
    wrong = [r for r in done if r not in ok]
    rounds = sorted({r.get("round") or "1" for r in rows})
    lines = [f"{len(done)} of {len(rows)} sampled parts checked so far; {len(ok)} matched the source in every claim. "
             f"Checked by: {', '.join(sorted({r['checked_by'] for r in done})) or 'nobody yet'}.", "",
             "Round 1 is a random sample of every part type. Round 2 re-checks the types round 1 found problems in, "
             "after the import was fixed, with parts not checked before.", "",
             "| Part | " + " | ".join(f"Round {n}: matched / checked" for n in rounds) + " |",
             "| --- |" + " ---: |" * len(rounds)]
    for c in CATEGORIES:
        cells = []
        for n in rounds:
            checked = [r for r in done if r["category"] == c and (r.get("round") or "1") == n]
            cells.append(f"{sum(1 for r in checked if r in ok)} / {len(checked)}" if checked else "")
        lines.append(f"| {LABELS[c]} | " + " | ".join(cells) + " |")
    if wrong:
        lines += ["", "Parts that didn't match, and what was done about it:", ""]
    for r in wrong:
        lines.append(f"- **{r['category']}, {r['name'][:60]}:** {r['notes'] or 'no notes'}")
    return lines


def write_report(totals, parts, rejected):
    pct = lambda a, b: f"{100 * a / b:.0f}%" if b else "–"
    L = ["# PC parts data quality report", "",
         "Written by `parts/import_parts.py` every time it runs. Commit it with the code, so the group can see what "
         "changed.", "",
         f"Source: [BuildCores OpenDB](https://github.com/buildcores/buildcores-open-db) at commit "
         f"`{PINNED_COMMIT[:10]}`, licensed under CC BY-NC-SA 4.0. The website must credit it wherever these parts "
         "are shown.", "",
         "## What's included", "",
         "| Part | In BuildCores | Included | Share |", "| --- | ---: | ---: | ---: |"]
    for c in CATEGORIES:
        L.append(f"| {LABELS[c]} | {totals[c]:,} | {len(parts[c]):,} | {pct(len(parts[c]), totals[c])} |")
    L += ["", "## Where parts were left out", "",
          "Parts left at each stage (see the top of `import_parts.py` for what each stage checks).", "",
          "| Part | " + " | ".join(STAGES) + " |", "| --- |" + " ---: |" * len(STAGES)]
    for c in CATEGORIES:
        counts = collections.Counter(r["stage"] for r in rejected[c])
        L.append(f"| {LABELS[c]} | " + " | ".join(f"{counts[s]:,}" if counts[s] else "" for s in STAGES) + " |")
    L += ["", "## Most common reasons", ""]
    for c in CATEGORIES:
        reasons = collections.Counter(re.sub(r"\d+(\.\d+)?", "N", r["reason"]) if r["stage"] in ("sane", "matched")
                                      else r["reason"] for r in rejected[c])
        L.append(f"**{LABELS[c]}:** " + "; ".join(f"{why} ({n:,})" for why, n in reasons.most_common(5)) + ".")
        L.append("")
    case, gpu_rows, cooler = parts["PCCase"], parts["GPU"], parts["CPUCooler"]
    known = lambda rows, col: sum(1 for r in rows if r[col] != "")
    L += ["## Gaps in the included parts", "",
          "These fields are optional: a compatibility check that needs one should answer \"can't check\" when it's "
          "blank, never \"fits\". BuildCores often records 0 for a count it doesn't know (SATA ports, power "
          "connectors), so those zeros are treated as blank.", "",
          "| Field | Known for |", "| --- | ---: |",
          f"| Case: max cooler height | {pct(known(case, 'max_cooler_mm'), len(case))} of cases |",
          f"| Case: power supply sizes it takes | {pct(known(case, 'psu_sizes'), len(case))} of cases |",
          f"| Graphics card: slots it covers | {pct(known(gpu_rows, 'slot_width'), len(gpu_rows))} of cards |",
          f"| Graphics card: power connectors it needs | {pct(known(gpu_rows, 'pcie_8_pin'), len(gpu_rows))} of cards |",
          f"| Power supply: CPU and graphics connectors | {pct(known(parts['PSU'], 'pcie_8_pin'), len(parts['PSU']))} "
          "of power supplies |",
          f"| Motherboard: SATA ports | {pct(known(parts['Motherboard'], 'sata_ports'), len(parts['Motherboard']))} "
          "of motherboards |",
          f"| Water cooler: does the radiator fit the case | not in the data for any case |",
          f"| Motherboard: M.2 slots | not imported: the spot check found them wrong on 5 of 5 boards |", "",
          "## Checks against our own catalogue", "",
          f"- Every included CPU matched one of our benchmarked desktop CPUs and has the same cores and threads "
          f"({len(parts['CPU'])} CPUs, {len({r['component_id'] for r in parts['CPU']})} distinct models).",
          f"- Every included graphics card matched one of our benchmarked GPUs with the same memory size "
          f"({len(gpu_rows):,} cards, {len({r['component_id'] for r in gpu_rows})} distinct models).",
          f"- CPUs left out because their cores or threads disagree with our catalogue: "
          f"{sum(1 for r in rejected['CPU'] if 'but our catalogue' in r['reason'])}.",
          f"- Graphics cards left out because they're a memory-size version we have no benchmark for (e.g. an 8 GB "
          f"RX 570 when PassMark's score is for the 4 GB one): "
          f"{sum(1 for r in rejected['GPU'] if 'version: our benchmark' in r['reason']):,}. These aren't errors in "
          "BuildCores; adding those versions' scores to our benchmark list would bring them in.",
          "", "## Spot check against makers' pages", "",
          f"`parts/spot_check.csv` holds a fixed random sample of {SPOT_CHECK_PER_CATEGORY} included parts per "
          "category. For each one, compare the claims column with the maker's page (or a retailer if there's none), "
          "then fill in checked_by, matches (yes/no), source_used and notes.", ""]
    L += spot_check_summary()
    with open(REPORT, "w", encoding="utf-8") as f:
        f.write("\n".join(L) + "\n")


def main():
    if not os.path.isdir(os.path.join(DATA, "open-db")):
        sys.exit("The BuildCores data isn't downloaded yet: run  python3 parts/fetch_buildcores.py")
    os.makedirs(OUT, exist_ok=True)
    totals, parts, rejected = {}, {}, {}
    for c in CATEGORIES:
        totals[c], kept, rejected[c] = load_category(c)
        parts[c], dupes = remove_duplicates(kept)
        rejected[c] += dupes
    for c, rows in remove_unusable(parts).items():
        rejected[c] += rows
    for c in CATEGORIES:
        write_csv(os.path.join(OUT, FILES[c] + ".csv"), sorted(parts[c], key=lambda r: (r["brand"], r["name"])))
        print(f"{LABELS[c]:15} {len(parts[c]):6,} of {totals[c]:6,} included")
    write_csv(os.path.join(OUT, "excluded.csv"),
              [{"category": c, **r} for c in CATEGORIES for r in rejected[c]],
              ["category", "part_id", "name", "brand", "stage", "reason"])
    make_spot_check(parts)
    write_report(totals, parts, rejected)
    print("Wrote parts/out/*.csv, parts/quality_report.md and parts/spot_check.csv")


if __name__ == "__main__":
    main()
