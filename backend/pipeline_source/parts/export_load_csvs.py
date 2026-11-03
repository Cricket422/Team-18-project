"""Turn parts/out/*.csv (from import_parts.py) into one CSV per PC parts table, in docker/initdb/load/ next to the
rest of the catalogue, where 03_load_catalogue.sql loads them.

    python3 parts/export_load_csvs.py

Lists such as a cooler's sockets ('AM4|AM5') become one row each in cooler_socket, and every socket and board size
used goes into the socket and board_size lookup tables. Commit the CSVs it writes, like the other load CSVs.
"""
import csv
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "out")
LOAD = os.path.normpath(os.path.join(HERE, "..", "..", "docker", "initdb", "load"))
TYPES = {"cpu": "cpu", "motherboard": "motherboard", "ram": "ram", "gpu": "gpu", "psu": "psu",
         "pc_case": "case", "cpu_cooler": "cooler", "storage": "storage"}


def read(name):
    with open(os.path.join(OUT, name + ".csv"), newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def write(table, columns, rows):
    with open(os.path.join(LOAD, table + ".csv"), "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f, lineterminator="\n")   # same line endings as the other load CSVs
        w.writerow(columns)
        w.writerows(rows)
    print(f"{table:18} {len(rows):6,} rows")


def split(value):
    return [v for v in value.split("|") if v]


def main():
    if not os.path.isdir(OUT):
        raise SystemExit("Run parts/import_parts.py first.")
    os.makedirs(LOAD, exist_ok=True)
    data = {name: read(name) for name in TYPES}

    write("part", ["part_id", "part_type", "name", "brand", "maker_url", "verified_listings"],
          [[r["part_id"], part_type, r["name"], r["brand"], r["maker_url"], r["verified_listings"]]
           for name, part_type in TYPES.items() for r in data[name]])

    sockets = ({r["socket"] for r in data["cpu"]} | {r["socket"] for r in data["motherboard"]} |
               {s for r in data["cpu_cooler"] for s in split(r["sockets"])})
    write("socket", ["socket"], [[s] for s in sorted(sockets)])
    sizes = {r["form_factor"] for r in data["motherboard"]} | {s for r in data["pc_case"] for s in split(r["board_sizes"])}
    write("board_size", ["board_size"], [[s] for s in sorted(sizes)])

    write("part_cpu", ["part_id", "socket", "component_id", "tdp_w", "microarchitecture", "core_family",
                       "integrated_graphics"],
          [[r["part_id"], r["socket"], r["component_id"], r["tdp_w"], r["microarchitecture"], r["core_family"],
            r["integrated_graphics"]] for r in data["cpu"]])
    write("part_motherboard", ["part_id", "socket", "chipset", "board_size", "ram_type", "ram_slots", "ram_max_gb",
                               "sata_ports"],
          [[r["part_id"], r["socket"], r["chipset"], r["form_factor"], r["ram_type"], r["ram_slots"], r["ram_max_gb"],
            r["sata_ports"]] for r in data["motherboard"]])
    write("part_ram", ["part_id", "ram_type", "sticks", "stick_gb", "speed_mts", "cas_latency"],
          [[r["part_id"], r["ram_type"], r["sticks"], r["stick_gb"], r["speed_mts"], r["cas_latency"]]
           for r in data["ram"]])
    write("part_gpu", ["part_id", "component_id", "tdp_w", "length_mm", "slot_width", "pcie_6_pin", "pcie_8_pin",
                       "pcie_16_pin"],
          [[r["part_id"], r["component_id"], r["tdp_w"], r["length_mm"], r["slot_width"], r["pcie_6_pin"],
            r["pcie_8_pin"], r["pcie_16_pin"]] for r in data["gpu"]])
    write("part_psu", ["part_id", "psu_size", "wattage", "efficiency", "modular", "eps_8_pin", "pcie_8_pin",
                       "pcie_16_pin"],
          [[r["part_id"], r["form_factor"], r["wattage"], r["efficiency"], r["modular"], r["eps_8_pin"],
            r["pcie_8_pin"], r["pcie_16_pin"]] for r in data["psu"]])
    write("part_case", ["part_id", "case_style", "max_gpu_mm", "max_cooler_mm", "included_psu_w"],
          [[r["part_id"], r["form_factor"], r["max_gpu_mm"], r["max_cooler_mm"], r["included_psu_w"]]
           for r in data["pc_case"]])
    write("case_board_size", ["part_id", "board_size"],
          [[r["part_id"], s] for r in data["pc_case"] for s in split(r["board_sizes"])])
    write("case_psu_size", ["part_id", "psu_size"],
          [[r["part_id"], s] for r in data["pc_case"] for s in split(r["psu_sizes"])])
    write("part_cooler", ["part_id", "water_cooled", "height_mm", "radiator_mm"],
          [[r["part_id"], r["water_cooled"], r["height_mm"], r["radiator_mm"]] for r in data["cpu_cooler"]])
    write("cooler_socket", ["part_id", "socket"],
          [[r["part_id"], s] for r in data["cpu_cooler"] for s in split(r["sockets"])])
    write("part_storage", ["part_id", "storage_type", "drive_size", "m2_length", "interface", "capacity_gb"],
          [[r["part_id"], r["storage_type"], r["form_factor"], r["m2_size"], r["interface"], r["capacity_gb"]]
           for r in data["storage"]])


if __name__ == "__main__":
    main()
