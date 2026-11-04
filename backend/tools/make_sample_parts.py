"""Write src/main/resources/sample-pc-parts.json: the PC parts the in-memory profile serves.

    python3 tools/make_sample_parts.py        (from the backend folder; python on Windows)

Takes every part the known builds use (src/test/resources/pc-builder/known_builds.json), so the same builds can be
tested without a database, plus a few more of each type, from the parts load CSVs in docker/initdb/load/. Run it
again after the parts data changes. The SQL tests load the same file into PostgreSQL, so both versions of the data
access are tested on identical parts.
"""
import csv
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
BACKEND = os.path.dirname(HERE)
LOAD = os.path.join(BACKEND, "docker", "initdb", "load")
KNOWN = os.path.join(BACKEND, "src", "test", "resources", "pc-builder", "known_builds.json")
OUT = os.path.join(BACKEND, "src", "main", "resources", "sample-pc-parts.json")
EXTRA_PER_TYPE = 6

TYPE_TABLES = {"cpu": "part_cpu", "motherboard": "part_motherboard", "ram": "part_ram", "gpu": "part_gpu",
               "psu": "part_psu", "case": "part_case", "cooler": "part_cooler", "storage": "part_storage"}
LIST_TABLES = ["case_board_size", "case_psu_size", "cooler_socket"]
INTEGERS = {"verified_listings", "tdp_w", "ram_slots", "ram_max_gb", "sata_ports", "sticks", "speed_mts",
            "cas_latency", "pcie_6_pin", "pcie_8_pin", "pcie_16_pin", "wattage", "eps_8_pin", "included_psu_w",
            "capacity_gb"}
DECIMALS = {"stick_gb", "length_mm", "slot_width", "max_gpu_mm", "max_cooler_mm", "height_mm", "radiator_mm"}


def read(table):
    with open(os.path.join(LOAD, table + ".csv"), newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def typed(row):
    out = {}
    for k, v in row.items():
        if v == "":
            out[k] = None
        elif k in INTEGERS:
            out[k] = int(float(v))
        elif k in DECIMALS:
            out[k] = float(v)
        elif k == "water_cooled":
            out[k] = v == "True"
        else:
            out[k] = v
    return out


def main():
    with open(KNOWN, encoding="utf-8") as f:
        known = json.load(f)
    wanted = set()
    for build in [known["good"]] + [b["changes"] for b in known["builds"]]:
        for value in build.values():
            for part in value if isinstance(value, list) else [value] if value else []:
                wanted.add(part["id"])
    parts = read("part")
    by_type = {}
    for p in sorted(parts, key=lambda p: p["part_id"]):
        by_type.setdefault(p["part_type"], []).append(p["part_id"])
    for ids in by_type.values():
        wanted.update(ids[:EXTRA_PER_TYPE])

    data = {"part": [typed(p) for p in parts if p["part_id"] in wanted]}
    for table in list(TYPE_TABLES.values()) + LIST_TABLES:
        data[table] = [typed(r) for r in read(table) if r["part_id"] in wanted]
    data["socket"] = sorted({r["socket"] for t in ("part_cpu", "part_motherboard", "cooler_socket")
                             for r in data[t]})
    data["board_size"] = sorted({r["board_size"] for t in ("part_motherboard", "case_board_size") for r in data[t]})
    missing = wanted - {p["part_id"] for p in data["part"]}
    if missing:
        raise SystemExit(f"Not in the load CSVs: {sorted(missing)}")
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"_about": "Written by tools/make_sample_parts.py: don't edit by hand.", **data}, f, indent=1,
                  ensure_ascii=False)
        f.write("\n")
    print(f"Wrote {len(data['part'])} parts to {os.path.relpath(OUT, BACKEND)}")


if __name__ == "__main__":
    main()
