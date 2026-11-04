"""Tests for build_checks.py.

    python3 -m unittest parts/test_build_checks.py -v        (from pipeline_source)

RuleTests use made-up parts, so they run anywhere. KnownBuildTests use real parts from parts/out/ (run
import_parts.py first; they're skipped if it hasn't run), and each part is looked up by its ID and checked by name,
so a newer BuildCores release that changes a part shows up as a failing test rather than a silently different answer.
The builds are in src/test/resources/pc-builder/known_builds.json, which the Java tests use too.
"""
import json
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_checks as bc
from build_checks import OK, WARNING, PROBLEM, CANT_CHECK


def statuses(results):
    return {r["check"]: r["status"] for r in results}


# ---------------------------------------------------------------- made-up parts
def cpu(**kw):
    return {"name": "CPU", "socket": "AM5", "microarchitecture": "Zen 4", "core_family": "Raphael", "tdp_w": 105,
            "integrated_graphics": "AMD Radeon Graphics", **kw}


def board(**kw):
    return {"name": "Board", "socket": "AM5", "chipset": "AMD B650", "form_factor": "ATX", "ram_type": "DDR5",
            "ram_slots": 4, "ram_max_gb": 192, "sata_ports": 4, **kw}


def ram(**kw):
    return {"name": "RAM", "ram_type": "DDR5", "sticks": 2, "stick_gb": 16, "capacity_gb": 32, "speed_mts": 6000, **kw}


def gpu(**kw):
    return {"name": "GPU", "tdp_w": 200, "length_mm": 300, "pcie_6_pin": 0, "pcie_8_pin": 2, "pcie_16_pin": 0, **kw}


def psu(**kw):
    return {"name": "PSU", "form_factor": "ATX", "wattage": 750, "eps_8_pin": 2, "pcie_8_pin": 4, "pcie_16_pin": 0,
            **kw}


def case(**kw):
    return {"name": "Case", "board_sizes": ["ATX", "Micro ATX", "Mini-ITX"], "max_gpu_mm": 350, "max_cooler_mm": 165,
            "psu_sizes": ["ATX"], "included_psu_w": None, **kw}


def cooler(**kw):
    return {"name": "Cooler", "sockets": ["AM4", "AM5"], "water_cooled": False, "height_mm": 155, "radiator_mm": None,
            **kw}


def drive(**kw):
    return {"name": "Drive", "storage_type": "SSD", "form_factor": "2.5in", "m2_size": "", "interface": "SATA",
            "capacity_gb": 1000, **kw}


class RuleTests(unittest.TestCase):
    # ---- CPU and motherboard
    def test_matching_socket_and_chipset(self):
        self.assertEqual(statuses(bc.check_cpu_board(cpu(), board())), {"cpu_socket": OK})

    def test_different_socket(self):
        r = bc.check_cpu_board(cpu(socket="LGA 1700"), board())
        self.assertEqual(statuses(r), {"cpu_socket": PROBLEM})
        self.assertIn("LGA 1700", r[0]["message"])

    def test_same_socket_unsupported_generation(self):   # 8th-gen Intel on a 200-series board: LGA 1151 both
        r = bc.check_cpu_board(cpu(socket="LGA 1151", microarchitecture="Coffee Lake"),
                               board(socket="LGA 1151", chipset="Intel Z270"))
        self.assertEqual(statuses(r), {"cpu_socket": PROBLEM})

    def test_supported_after_bios_update(self):          # Ryzen 9000 on a 600-series board
        r = bc.check_cpu_board(cpu(microarchitecture="Zen 5"), board(chipset="AMD B650"))
        self.assertEqual(statuses(r), {"cpu_socket": WARNING})
        self.assertIn("BIOS", r[0]["message"])

    def test_raven_ridge_on_b550_unsupported(self):
        r = bc.check_cpu_board(cpu(socket="AM4", microarchitecture="Zen", core_family="Raven Ridge"),
                               board(socket="AM4", chipset="AMD B550", ram_type="DDR4"))
        self.assertEqual(statuses(r), {"cpu_socket": PROBLEM})

    def test_chipset_table_details(self):   # cases the AMD/Intel source check changed or confirmed
        def answer(arch, chipset, socket="LGA 1151", family=""):
            return bc.check_cpu_board(cpu(socket=socket, microarchitecture=arch, core_family=family or arch),
                                      board(socket=socket, chipset=chipset))[0]["status"]
        self.assertEqual(answer("Kaby Lake", "Intel Z170"), WARNING)          # 100-series: BIOS update
        self.assertEqual(answer("Kaby Lake", "Intel Z270"), OK)
        self.assertEqual(answer("Coffee Lake", "Intel Z370", family="Coffee Lake Refresh"), WARNING)  # 9th gen
        self.assertEqual(answer("Coffee Lake", "Intel Z390", family="Coffee Lake Refresh"), OK)
        self.assertEqual(answer("Rocket Lake", "Intel B460", socket="LGA 1200"), PROBLEM)
        self.assertEqual(answer("Raptor Lake Refresh", "Intel B760", socket="LGA 1700"), WARNING)
        self.assertEqual(answer("Zen", "AMD X570", socket="AM4", family="Raven Ridge"), OK)
        self.assertEqual(answer("Zen", "AMD X570", socket="AM4", family="Summit Ridge"), PROBLEM)
        self.assertEqual(answer("Zen 2", "AMD A320", socket="AM4", family="Matisse"), WARNING)   # up to the maker
        self.assertEqual(answer("Skylake", "Intel C236"), WARNING)            # workstation: check the list

    def test_unknown_chipset_asks_to_check(self):
        r = bc.check_cpu_board(cpu(), board(chipset="AMD Q999"))
        self.assertEqual(statuses(r), {"cpu_socket": WARNING})

    def test_chipset_without_maker_prefix(self):
        self.assertEqual(statuses(bc.check_cpu_board(cpu(), board(chipset="B850"))), {"cpu_socket": OK})

    # ---- RAM
    def test_ram_fits(self):
        self.assertEqual(statuses(bc.check_ram([ram()], board())), {"ram_type": OK, "ram_slots": OK, "ram_max": OK})

    def test_wrong_ram_type_stops_other_ram_checks(self):
        self.assertEqual(statuses(bc.check_ram([ram(ram_type="DDR4")], board())), {"ram_type": PROBLEM})

    def test_too_many_sticks(self):
        r = statuses(bc.check_ram([ram(sticks=4, capacity_gb=64)], board(ram_slots=2)))
        self.assertEqual(r["ram_slots"], PROBLEM)

    def test_over_listed_maximum_is_only_a_warning(self):  # makers raise the maximum with BIOS updates
        r = statuses(bc.check_ram([ram(sticks=2, stick_gb=128, capacity_gb=256)], board(ram_max_gb=192)))
        self.assertEqual(r["ram_max"], WARNING)

    def test_two_kits_add_up_and_warn(self):
        r = statuses(bc.check_ram([ram(), ram()], board()))
        self.assertEqual((r["ram_slots"], r["ram_mixed"]), (OK, WARNING))
        r = statuses(bc.check_ram([ram(), ram(), ram()], board()))
        self.assertEqual(r["ram_slots"], PROBLEM)

    # ---- case
    def test_board_size_listed(self):
        self.assertEqual(statuses(bc.check_board_case(board(), case())), {"board_case": OK})

    def test_smaller_board_than_listed_fits(self):
        self.assertEqual(statuses(bc.check_board_case(board(form_factor="Mini-ITX"), case(board_sizes=["ATX"]))),
                         {"board_case": OK})

    def test_bigger_board_than_listed_is_a_warning(self):   # case lists are sometimes incomplete (spot check)
        self.assertEqual(statuses(bc.check_board_case(board(form_factor="EATX"), case())), {"board_case": WARNING})

    def test_gpu_too_long(self):
        self.assertEqual(statuses(bc.check_gpu_case(gpu(length_mm=360), case())), {"gpu_length": PROBLEM})
        self.assertEqual(statuses(bc.check_gpu_case(gpu(length_mm=350), case())), {"gpu_length": OK})

    # ---- cooler
    def test_cooler_socket(self):
        self.assertEqual(statuses(bc.check_cooler_cpu(cooler(), cpu())), {"cooler_socket": OK})
        self.assertEqual(statuses(bc.check_cooler_cpu(cooler(sockets=["LGA 1700"]), cpu())),
                         {"cooler_socket": PROBLEM})

    def test_cooler_same_mounting(self):
        r = bc.check_cooler_cpu(cooler(sockets=["LGA 1700"]), cpu(socket="LGA 1851"))
        self.assertEqual(statuses(r), {"cooler_socket": OK})
        r = bc.check_cooler_cpu(cooler(sockets=["AM4"]), cpu())
        self.assertEqual(statuses(r), {"cooler_socket": WARNING})

    def test_cooler_height(self):
        self.assertEqual(statuses(bc.check_cooler_case(cooler(height_mm=170), case())), {"cooler_case": PROBLEM})
        self.assertEqual(statuses(bc.check_cooler_case(cooler(height_mm=165), case())), {"cooler_case": OK})

    def test_cooler_height_unknown_is_never_ok(self):
        self.assertEqual(statuses(bc.check_cooler_case(cooler(), case(max_cooler_mm=None))),
                         {"cooler_case": CANT_CHECK})

    def test_water_cooler_cant_be_checked(self):
        r = bc.check_cooler_case(cooler(water_cooled=True, height_mm=None, radiator_mm=360), case())
        self.assertEqual(statuses(r), {"cooler_case": CANT_CHECK})

    # ---- power
    def test_power_estimate(self):   # CPU + GPU + 100 W for everything else
        self.assertEqual(bc.power_estimate(cpu(tdp_w=105), gpu(tdp_w=200)), 405)
        self.assertEqual(bc.power_estimate(cpu(tdp_w=65), None), 165)

    def test_wattage(self):           # needs 405 W: below is a problem, below 405 x 1.3 = 526.5 a warning
        self.assertEqual(statuses(bc.check_power(cpu(), gpu(), 400, "x")), {"psu_wattage": PROBLEM})
        self.assertEqual(statuses(bc.check_power(cpu(), gpu(), 500, "x")), {"psu_wattage": WARNING})
        self.assertEqual(statuses(bc.check_power(cpu(), gpu(), 550, "x")), {"psu_wattage": OK})

    def test_connectors(self):
        self.assertEqual(statuses(bc.check_psu_gpu(psu(), gpu())), {"psu_connectors": OK})
        self.assertEqual(statuses(bc.check_psu_gpu(psu(pcie_8_pin=1), gpu())), {"psu_connectors": PROBLEM})

    def test_six_pin_counts_as_one_plug(self):
        self.assertEqual(statuses(bc.check_psu_gpu(psu(pcie_8_pin=2), gpu(pcie_6_pin=1, pcie_8_pin=1))),
                         {"psu_connectors": OK})

    def test_sixteen_pin_by_adapter(self):
        card = gpu(pcie_8_pin=0, pcie_16_pin=1)
        self.assertEqual(statuses(bc.check_psu_gpu(psu(pcie_8_pin=3), card)), {"psu_connectors": WARNING})
        self.assertEqual(statuses(bc.check_psu_gpu(psu(pcie_8_pin=1), card)), {"psu_connectors": PROBLEM})
        self.assertEqual(statuses(bc.check_psu_gpu(psu(pcie_16_pin=1), card)), {"psu_connectors": OK})

    def test_unknown_connectors_are_never_ok(self):
        self.assertEqual(statuses(bc.check_psu_gpu(psu(pcie_8_pin=None), gpu())), {"psu_connectors": CANT_CHECK})
        self.assertEqual(statuses(bc.check_psu_gpu(psu(), gpu(pcie_8_pin=None))), {"psu_connectors": CANT_CHECK})

    def test_psu_size(self):
        self.assertEqual(statuses(bc.check_psu_case(psu(), case())), {"psu_case": OK})
        self.assertEqual(statuses(bc.check_psu_case(psu(), case(psu_sizes=["SFX"]))), {"psu_case": PROBLEM})
        self.assertEqual(statuses(bc.check_psu_case(psu(form_factor="SFX"), case(psu_sizes=[]))),
                         {"psu_case": CANT_CHECK})
        self.assertEqual(statuses(bc.check_psu_case(psu(), case(included_psu_w=300))), {"psu_case": WARNING})

    # ---- storage and display
    def test_sata_ports(self):
        self.assertEqual(statuses(bc.check_storage([drive()] * 4, board())), {"storage_sata": OK})
        self.assertEqual(statuses(bc.check_storage([drive()] * 5, board())), {"storage_sata": PROBLEM})
        self.assertEqual(statuses(bc.check_storage([drive()], board(sata_ports=None))), {"storage_sata": CANT_CHECK})

    def test_m2_is_never_ok(self):
        r = bc.check_storage([drive(form_factor="M.2", m2_size="2280", interface="NVMe")], board())
        self.assertEqual(statuses(r), {"storage_m2": CANT_CHECK})

    def test_display(self):
        self.assertEqual(statuses(bc.check_display(cpu(integrated_graphics=""), None)), {"display": PROBLEM})
        self.assertEqual(bc.check_display(cpu(integrated_graphics=""), gpu()), [])
        self.assertEqual(bc.check_display(cpu(), None), [])

    # ---- the whole build
    def test_partial_build_only_runs_checks_it_can(self):
        parts = {"cpu": {"c": cpu()}, "motherboard": {"b": board()}}
        result = bc.check_build({"cpu": "c", "motherboard": "b"}, parts)
        self.assertEqual(statuses(result["checks"]), {"cpu_socket": OK})
        self.assertEqual(result["verdict"], "works")

    def test_verdict(self):
        parts = {"cpu": {"c": cpu(), "i": cpu(socket="LGA 1700")}, "motherboard": {"b": board()},
                 "cooler": {"k": cooler()}, "case": {"x": case(max_cooler_mm=None)}}
        self.assertEqual(bc.check_build({"cpu": "i", "motherboard": "b"}, parts)["verdict"], "won't work")
        self.assertEqual(bc.check_build({"cpu": "c", "cooler": "k", "case": "x"}, parts)["verdict"], "check the notes")


# ---------------------------------------------------------------- real parts from parts/out
# The builds and their expected answers are shared with the Java tests, so both versions give the same answers.
KNOWN_BUILDS_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "test", "resources",
                                 "pc-builder", "known_builds.json")
with open(KNOWN_BUILDS_FILE, encoding="utf-8") as f:
    KNOWN = json.load(f)


@unittest.skipUnless(os.path.isdir(bc.OUT), "run parts/import_parts.py first")
class KnownBuildTests(unittest.TestCase):
    parts = None

    @classmethod
    def setUpClass(cls):
        cls.parts = bc.load_parts()

    def build(self, changes):
        spec = {**KNOWN["good"], **changes}
        build = {}
        for kind, value in spec.items():
            if value is None:
                continue
            for part in value if isinstance(value, list) else [value]:
                self.assertIn(part["id"], self.parts[kind], f"{part['name']} is no longer in the imported {kind} data")
                self.assertEqual(self.parts[kind][part["id"]]["name"], part["name"])
            build[kind] = [p["id"] for p in value] if isinstance(value, list) else value["id"]
        return build

    def test_known_builds(self):
        for known in KNOWN["builds"]:
            title, changes, verdict, expected = known["title"], known["changes"], known["verdict"], known["expected"]
            with self.subTest(title):
                result = bc.check_build(self.build(changes), self.parts)
                got = statuses(result["checks"])
                for name, status in expected.items():
                    self.assertEqual(got.get(name), status, f"{name}: {result['checks']}")
                if verdict:
                    self.assertEqual(result["verdict"], verdict)
                if not changes:   # the good build: every check that ran is listed above
                    self.assertEqual(set(got), set(expected))


if __name__ == "__main__":
    unittest.main()
