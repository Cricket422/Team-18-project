"""Compatibility checks for a PC build made of parts from import_parts.py.

    from build_checks import load_parts, check_build
    parts = load_parts()                       # reads parts/out/*.csv
    result = check_build({"cpu": "<part_id>", "motherboard": "<part_id>", "ram": ["<part_id>"], "gpu": ...,
                          "psu": ..., "case": ..., "cooler": ..., "storage": ["<part_id>", ...]}, parts)

Every part is optional, and a check only runs when both parts it compares are in the build, so the same function
works for a complete new build and for "will this new part work with my PC?".

Each check gives one of four answers:
    ok          works
    warning     probably works, but there's something to check or do (e.g. a BIOS update)
    problem     won't work as chosen
    cant_check  the data doesn't say (e.g. the case's max cooler height isn't known). Never treated as "ok".

The backend will implement the same rules in Java, tested with the same builds as test_build_checks.py.
"""
import csv
import math
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "out")

OK, WARNING, PROBLEM, CANT_CHECK = "ok", "warning", "problem", "cant_check"

# ---------------------------------------------------------------- loading
FILES = {"cpu": "cpu", "motherboard": "motherboard", "ram": "ram", "gpu": "gpu", "psu": "psu", "case": "pc_case",
         "cooler": "cpu_cooler", "storage": "storage"}
NUMBERS = {"tdp_w", "cores", "threads", "ram_slots", "ram_max_gb", "sata_ports", "sticks", "stick_gb", "capacity_gb",
           "speed_mts", "length_mm", "slot_width", "pcie_6_pin", "pcie_8_pin", "pcie_16_pin", "wattage", "eps_8_pin",
           "max_gpu_mm", "max_cooler_mm", "included_psu_w", "height_mm", "radiator_mm", "vram_gb"}
LISTS = {"board_sizes", "psu_sizes", "sockets"}


def _value(column, text):
    if column in LISTS:
        return [v for v in text.split("|") if v]
    if column in NUMBERS:
        return None if text == "" else float(text)
    if column == "water_cooled":
        return text == "True"
    return text


def load_parts(folder=OUT):
    """{part type: {part_id: part}}, with numbers as numbers, lists as lists and blanks (not known) as None."""
    parts = {}
    for part_type, name in FILES.items():
        with open(os.path.join(folder, name + ".csv"), newline="", encoding="utf-8") as f:
            parts[part_type] = {r["part_id"]: {k: _value(k, v) for k, v in r.items()} for r in csv.DictReader(f)}
    return parts


# ---------------------------------------------------------------- what each chipset supports
# Generations, from the CPU's microarchitecture (or core family, where BuildCores puts "Refresh" there)
GENERATION = {
    "Skylake": "intel-6", "Kaby Lake": "intel-7", "Coffee Lake": "intel-8", "Coffee Lake Refresh": "intel-9",
    "Comet Lake": "intel-10", "Rocket Lake": "intel-11", "Alder Lake": "intel-12",
    "Raptor Lake": "intel-13", "Raptor Lake Refresh": "intel-14", "Arrow Lake": "intel-arrow",
    "Zen": "zen", "Zen+": "zen+", "Zen 2": "zen2", "Zen 3": "zen3", "Zen 4": "zen4", "Zen 5": "zen5",
}
FAMILY_GENERATION = {"Coffee Lake Refresh": "intel-9", "Raven Ridge": "raven-ridge", "Picasso": "zen+"}


def generation(cpu):
    return FAMILY_GENERATION.get(cpu["core_family"]) or GENERATION.get(cpu["microarchitecture"])


# chipset -> {generation: OK / "bios" / PROBLEM}. "bios" = supported, but a board made before the CPU came out needs a
# BIOS update first. A generation missing from its chipset's entry (or a chipset not listed, such as workstation
# C-series chipsets) is answered with a warning to check the board maker's CPU support list.
# Checked against Intel's and AMD's support statements on 3 Nov 2026; sources are in README.md.
_AM4_500 = {"zen2": OK, "zen3": "bios", "zen": PROBLEM, "zen+": PROBLEM, "raven-ridge": PROBLEM}
_AM5_600 = {"zen4": OK, "zen5": "bios"}
_AM5_800 = {"zen4": OK, "zen5": OK}
CHIPSETS = {
    **{c: {"intel-6": OK, "intel-7": "bios", "intel-8": PROBLEM, "intel-9": PROBLEM}
       for c in ("H110", "B150", "H170", "Z170", "Q150", "Q170")},
    **{c: {"intel-6": OK, "intel-7": OK, "intel-8": PROBLEM, "intel-9": PROBLEM}
       for c in ("B250", "H270", "Z270", "Q250", "Q270")},
    **{c: {"intel-8": OK, "intel-9": "bios", "intel-6": PROBLEM, "intel-7": PROBLEM}
       for c in ("H310", "B360", "H370", "Z370", "Q370")},
    **{c: {"intel-8": OK, "intel-9": OK, "intel-6": PROBLEM, "intel-7": PROBLEM} for c in ("B365", "Z390")},
    **{c: {"intel-10": OK, "intel-11": "bios"} for c in ("Z490", "H470", "Q470")},
    **{c: {"intel-10": OK, "intel-11": PROBLEM} for c in ("H410", "B460")},
    **{c: {"intel-10": OK, "intel-11": OK} for c in ("H510", "B560", "H570", "Z590", "Q570")},
    **{c: {"intel-12": OK, "intel-13": "bios", "intel-14": "bios"} for c in ("H610", "B660", "H670", "Z690", "Q670")},
    **{c: {"intel-12": OK, "intel-13": OK, "intel-14": "bios"} for c in ("B760", "H770", "Z790")},
    **{c: {"intel-arrow": OK} for c in ("H810", "B860", "Z890")},
    **{c: {"zen": OK, "zen+": "bios", "raven-ridge": "bios", "zen2": "bios", "zen3": "bios"} for c in ("B350", "X370")},
    "A320": {"zen": OK, "zen+": "bios", "raven-ridge": "bios", "zen3": "bios"},   # Zen 2: up to the board maker
    **{c: {"zen": OK, "zen+": OK, "raven-ridge": OK, "zen2": "bios", "zen3": "bios"} for c in ("B450", "X470")},
    "X570": {"zen+": OK, "raven-ridge": OK, "zen2": OK, "zen3": "bios", "zen": PROBLEM},
    **{c: _AM4_500 for c in ("B550", "A520")},
    **{c: _AM5_600 for c in ("A620", "A620A", "B650", "B650E", "X670", "X670E")},
    **{c: _AM5_800 for c in ("B840", "B850", "X870", "X870E")},
}

# Coolers: a socket that uses the same cooler mounting as another, so a cooler listing the other fits.
# (cpu socket, socket the cooler lists, status, note)
COOLER_MOUNTS = [
    ("LGA 1851", "LGA 1700", OK, "LGA 1851 uses the same cooler mounting as LGA 1700"),
    ("LGA 1200", "LGA 1151", OK, "LGA 1200 uses the same cooler mounting as LGA 1151"),
    ("LGA 1200", "LGA 1150", OK, "LGA 1200 uses the same cooler mounting as LGA 1150"),
    ("AM5", "AM4", WARNING, "the maker doesn't list AM5, but AM5 takes most AM4 coolers: check it doesn't need its own "
                            "backplate"),
]

# Motherboard sizes in order: a case that takes a size also takes the smaller ones (their screw holes are a subset).
BOARD_RANK = {"Thin Mini-ITX": 1, "Mini-ITX": 1, "Mini DTX": 2, "DTX": 2, "Flex ATX": 3, "Micro ATX": 3, "ATX": 4,
              "EATX": 5, "XL ATX": 5, "SSI CEB": 5, "SSI EEB": 6}

# Power supply sizing (our own rule, not a standard): the CPU's and graphics card's rated power, plus 100 W for the
# motherboard, RAM, drives and fans. A power supply below that is a problem; below 1.3 x that (no headroom for
# boost power, ageing or upgrades) is a warning.
OTHER_PARTS_W = 100
HEADROOM = 1.3


def chipset_name(board):
    return board["chipset"].replace("AMD ", "").replace("Intel ", "").strip()


# ---------------------------------------------------------------- the checks
def check(name, status, message):
    return {"check": name, "status": status, "message": message}


def check_cpu_board(cpu, board):
    if cpu["socket"] != board["socket"]:
        return [check("cpu_socket", PROBLEM, f"The CPU is {cpu['socket']} but the motherboard is {board['socket']}.")]
    chipset = chipset_name(board)
    support = CHIPSETS.get(chipset, {}).get(generation(cpu))
    if support == OK:
        return [check("cpu_socket", OK, f"{cpu['socket']} CPU on a {chipset} motherboard.")]
    if support == "bios":
        return [check("cpu_socket", WARNING, f"The {chipset} chipset supports this CPU, but a board made before the "
                                             "CPU came out needs a BIOS update first (some boards can update without "
                                             "a CPU; otherwise ask the seller).")]
    if support == PROBLEM:
        return [check("cpu_socket", PROBLEM, f"The socket matches, but {chipset} motherboards don't support "
                                             f"{cpu['microarchitecture']} CPUs.")]
    return [check("cpu_socket", WARNING, f"The socket matches, but check that the {chipset} motherboard supports this "
                                         "CPU on the maker's CPU support list.")]


def check_ram(kits, board):
    results = []
    types = {k["ram_type"] for k in kits}
    if types != {board["ram_type"]}:
        wrong = ", ".join(sorted(types - {board["ram_type"]}))
        results.append(check("ram_type", PROBLEM, f"The motherboard takes {board['ram_type']}, not {wrong}."))
        return results
    results.append(check("ram_type", OK, f"{board['ram_type']} RAM in a {board['ram_type']} motherboard."))
    sticks = sum(k["sticks"] for k in kits)
    if sticks > board["ram_slots"]:
        results.append(check("ram_slots", PROBLEM, f"{sticks:g} sticks of RAM but only {board['ram_slots']:g} slots."))
    else:
        results.append(check("ram_slots", OK, f"{sticks:g} of {board['ram_slots']:g} RAM slots used."))
    total = sum(k["capacity_gb"] for k in kits)
    if total > board["ram_max_gb"]:
        results.append(check("ram_max", WARNING, f"{total:g} GB is more than the {board['ram_max_gb']:g} GB the "
                                                 "maker lists (newer BIOS versions sometimes raise the maximum)."))
    else:
        results.append(check("ram_max", OK, f"{total:g} GB, within the {board['ram_max_gb']:g} GB maximum."))
    if len(kits) > 1:
        results.append(check("ram_mixed", WARNING, "More than one RAM kit: mixed kits don't always run together at "
                                                   "their rated speed. One kit with all the sticks is safer."))
    return results


def check_board_case(board, case):
    size, takes = board["form_factor"], case["board_sizes"]
    if size in takes:
        return [check("board_case", OK, f"The case takes {size} motherboards.")]
    largest = max((BOARD_RANK.get(s, 0) for s in takes), default=0)
    if BOARD_RANK.get(size, 99) <= largest:
        return [check("board_case", OK, f"The case takes larger boards than {size}, so a {size} board fits.")]
    return [check("board_case", WARNING, f"The maker doesn't list {size} motherboards for this case (it lists "
                                         f"{', '.join(takes)}): check the case's specification before buying.")]


def check_gpu_case(gpu, case):
    if gpu["length_mm"] > case["max_gpu_mm"]:
        return [check("gpu_length", PROBLEM, f"The graphics card is {gpu['length_mm']:g} mm long; the case takes up "
                                             f"to {case['max_gpu_mm']:g} mm.")]
    return [check("gpu_length", OK, f"The {gpu['length_mm']:g} mm graphics card fits (the case takes up to "
                                    f"{case['max_gpu_mm']:g} mm; on some cases that's with a drive cage removed).")]


def check_cooler_cpu(cooler, cpu):
    if cpu["socket"] in cooler["sockets"]:
        return [check("cooler_socket", OK, f"The cooler fits {cpu['socket']}.")]
    for cpu_socket, listed, status, note in COOLER_MOUNTS:
        if cpu["socket"] == cpu_socket and listed in cooler["sockets"]:
            return [check("cooler_socket", status, note[0].upper() + note[1:] + ".")]
    return [check("cooler_socket", PROBLEM, f"The cooler isn't made for {cpu['socket']} (it fits "
                                            f"{', '.join(cooler['sockets'])}).")]


def check_cooler_case(cooler, case):
    if cooler["water_cooled"]:
        return [check("cooler_case", CANT_CHECK, f"Check the case has room for a {cooler['radiator_mm']:g} mm "
                                                 "radiator: the data doesn't record radiator space.")]
    if case["max_cooler_mm"] is None:
        return [check("cooler_case", CANT_CHECK, f"The cooler is {cooler['height_mm']:g} mm tall, but the case's "
                                                 "maximum cooler height isn't known.")]
    if cooler["height_mm"] > case["max_cooler_mm"]:
        return [check("cooler_case", PROBLEM, f"The cooler is {cooler['height_mm']:g} mm tall; the case takes up to "
                                              f"{case['max_cooler_mm']:g} mm.")]
    return [check("cooler_case", OK, f"The {cooler['height_mm']:g} mm cooler fits under the case's "
                                      f"{case['max_cooler_mm']:g} mm limit.")]


def power_estimate(cpu, gpu):
    return (cpu["tdp_w"] if cpu else 0) + (gpu["tdp_w"] if gpu else 0) + OTHER_PARTS_W


def check_power(cpu, gpu, watts, source):
    need = power_estimate(cpu, gpu)
    advised = math.ceil(need * HEADROOM / 50) * 50
    if watts < need:
        return [check("psu_wattage", PROBLEM, f"The {source} gives {watts:g} W; this build needs about {need:g} W. "
                                              f"Choose at least {advised} W.")]
    if watts < need * HEADROOM:
        return [check("psu_wattage", WARNING, f"The {source} gives {watts:g} W against about {need:g} W needed: "
                                              f"little headroom. {advised} W or more is safer.")]
    return [check("psu_wattage", OK, f"The {source} gives {watts:g} W; this build needs about {need:g} W.")]


def check_psu_gpu(psu, gpu):
    if gpu["pcie_8_pin"] is None:
        return [check("psu_connectors", CANT_CHECK, "The graphics card's power connectors aren't known.")]
    if psu["pcie_8_pin"] is None:
        return [check("psu_connectors", CANT_CHECK, "The power supply's connectors aren't known.")]
    need_8 = gpu["pcie_6_pin"] + gpu["pcie_8_pin"]          # a 6+2-pin plug also fits a 6-pin socket
    need_16 = gpu["pcie_16_pin"]
    if need_8 > psu["pcie_8_pin"]:
        return [check("psu_connectors", PROBLEM, f"The graphics card needs {need_8:g} PCIe 8-pin (or 6-pin) "
                                                 f"connectors; the power supply has {psu['pcie_8_pin']:g}.")]
    if need_16 > psu["pcie_16_pin"]:
        if psu["pcie_8_pin"] - need_8 >= 2 * need_16:
            return [check("psu_connectors", WARNING, "The graphics card needs a 16-pin (12VHPWR) connector the power "
                                                     "supply doesn't have. The adapter from PCIe 8-pin plugs that "
                                                     "comes with most such cards will work: check one is included.")]
        return [check("psu_connectors", PROBLEM, "The graphics card needs a 16-pin (12VHPWR) connector, and the power "
                                                 "supply has neither one nor enough PCIe 8-pin plugs for an adapter.")]
    return [check("psu_connectors", OK, "The power supply has the connectors the graphics card needs.")]


def check_psu_case(psu, case):
    if case["included_psu_w"] is not None:
        return [check("psu_case", WARNING, f"The case comes with a {case['included_psu_w']:g} W power supply, so a "
                                           "separate one may not fit or be needed.")]
    if not case["psu_sizes"]:
        if psu["form_factor"] == "ATX" and "ATX" in case["board_sizes"]:
            return [check("psu_case", OK, "An ATX power supply in an ATX case.")]
        return [check("psu_case", CANT_CHECK, f"The power supply sizes the case takes aren't known: check it takes "
                                              f"{psu['form_factor']}.")]
    if psu["form_factor"] in case["psu_sizes"]:
        return [check("psu_case", OK, f"The case takes {psu['form_factor']} power supplies.")]
    return [check("psu_case", PROBLEM, f"The case takes {', '.join(case['psu_sizes'])} power supplies, not "
                                       f"{psu['form_factor']}.")]


def check_storage(drives, board):
    results = []
    sata = [d for d in drives if d["interface"] == "SATA" and d["form_factor"] != "M.2"]
    m2 = [d for d in drives if d["form_factor"] == "M.2"]
    if sata:
        if board is None or board["sata_ports"] is None:
            results.append(check("storage_sata", CANT_CHECK, f"{len(sata)} SATA drive(s): the motherboard's number "
                                                             "of SATA ports isn't known."))
        elif len(sata) > board["sata_ports"]:
            results.append(check("storage_sata", PROBLEM, f"{len(sata)} SATA drives but the motherboard has "
                                                          f"{board['sata_ports']:g} SATA ports."))
        else:
            results.append(check("storage_sata", OK, f"{len(sata)} of {board['sata_ports']:g} SATA ports used."))
    if m2:
        sata_m2 = [d for d in m2 if d["interface"] == "SATA"]
        note = " Check the slots take M.2 SATA drives too." if sata_m2 else ""
        results.append(check("storage_m2", CANT_CHECK, f"Check the motherboard has {len(m2)} free M.2 slot(s) for "
                                                       f"{', '.join(sorted({d['m2_size'] for d in m2}))} drives "
                                                       f"(M.2 slot data isn't reliable enough to use).{note}"))
    return results


def check_display(cpu, gpu):
    if gpu is None and not cpu["integrated_graphics"]:
        return [check("display", PROBLEM, "This CPU has no built-in graphics, so the build needs a graphics card.")]
    return []


def check_build(build, parts):
    """Run every check that the chosen parts allow. Returns {"verdict", "checks", "missing"}."""
    def get(kind):
        part_id = build.get(kind)
        return parts[kind][part_id] if part_id else None

    def get_all(kind):
        return [parts[kind][i] for i in build.get(kind) or []]

    cpu, board, gpu, psu, case, cooler = (get(k) for k in ("cpu", "motherboard", "gpu", "psu", "case", "cooler"))
    ram, drives = get_all("ram"), get_all("storage")
    results = []
    if cpu and board:
        results += check_cpu_board(cpu, board)
    if ram and board:
        results += check_ram(ram, board)
    if board and case:
        results += check_board_case(board, case)
    if gpu and case:
        results += check_gpu_case(gpu, case)
    if cooler and cpu:
        results += check_cooler_cpu(cooler, cpu)
    if cooler and case:
        results += check_cooler_case(cooler, case)
    if psu and (cpu or gpu):
        results += check_power(cpu, gpu, psu["wattage"], "power supply")
    elif case and case["included_psu_w"] is not None and (cpu or gpu):
        results += check_power(cpu, gpu, case["included_psu_w"], "case's included power supply")
    if psu and gpu:
        results += check_psu_gpu(psu, gpu)
    if psu and case:
        results += check_psu_case(psu, case)
    if drives:
        results += check_storage(drives, board)
    if cpu and board and (psu or case):            # looks like a whole build, not "will this CPU fit my board?"
        results += check_display(cpu, gpu)

    statuses = {r["status"] for r in results}
    verdict = ("won't work" if PROBLEM in statuses else "check the notes" if statuses & {WARNING, CANT_CHECK}
               else "works")
    missing = [k for k in ("cpu", "motherboard", "ram", "psu", "case", "storage") if not build.get(k)]
    if cpu and not cooler:
        missing.append("cooler (unless the CPU comes with one)")
    return {"verdict": verdict, "checks": results, "missing": missing}
