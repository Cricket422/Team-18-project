"""Tests for build_checks.py.

    python3 -m unittest parts/test_build_checks.py -v        (from pipeline_source)

RuleTests use made-up parts, so they run anywhere. KnownBuildTests use real parts from parts/out/ (run
import_parts.py first; they're skipped if it hasn't run), and each part is looked up by its ID and checked by name,
so a newer BuildCores release that changes a part shows up as a failing test rather than a silently different answer.
The Java version of the checks will be tested with the same builds.
"""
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
GOOD = {  # a sensible AM5 gaming build: every check passes
    "cpu": ("4dcfffec-423b-4052-8aca-db6c0f84bb43", "AMD Ryzen 7 7800X3D"),
    "motherboard": ("578fa78a-0ece-4592-ac81-d9bfbf4ace8e", "ASRock B650 Pro RS WiFi DDR5 ATX"),
    "ram": [("ef29d4c6-3a70-42cc-9952-34d38eeed6ad", "ADATA XPG ARMAX DDR5-6000 32 (2x16GB) CL30 Black")],
    "gpu": ("f9166535-11dd-4b3b-91ad-7eff4e4ad5e0", "ASUS Dual GeForce RTX 4070 12GB GDDR6X"),
    "psu": ("14850433-fda4-4b97-9f26-5565dc606b19", "ADATA XPG KYBER Black 850W Non-Modular 80+ Gold Certified"),
    "case": ("af6bc043-68a5-4e6f-a632-65fc79050cea", "APNX V1 ATX Mid Tower Black / Brown with Tempered Glass Side Panel"),
    "cooler": ("0b849da6-5d34-4623-b50d-8565cbbfdefe", "ARCTIC Freezer 34 CO Air 157mm Black / Silver"),
    "storage": [("6dd0af31-deb3-4af5-9f94-a234c4426f95", 'Hitachi 0B36040 4TB 3.5" HDD 7200RPM SATA 6.0 Gb/s')],
}
HDD = ("6dd0af31-deb3-4af5-9f94-a234c4426f95", 'Hitachi 0B36040 4TB 3.5" HDD 7200RPM SATA 6.0 Gb/s')
KNOWN_BUILDS = [
    # (what it shows, changes to GOOD (None = remove the part), expected verdict, expected check results)
    ("A sensible AM5 build works", {}, "works",
     {"cpu_socket": OK, "ram_type": OK, "ram_slots": OK, "ram_max": OK, "board_case": OK, "gpu_length": OK,
      "cooler_socket": OK, "cooler_case": OK, "psu_wattage": OK, "psu_connectors": OK, "psu_case": OK,
      "storage_sata": OK}),
    ("An Intel CPU on an AMD board", {"cpu": ("19fbd8f2-a226-4b83-9e5d-683db638d337", "Intel Core i5 12400F")},
     "won't work", {"cpu_socket": PROBLEM, "cooler_socket": OK}),
    ("DDR4 RAM on a DDR5 board",
     {"ram": [("1d5c8f4e-5dac-436f-b58a-411a899edb0f", "ADATA XPG GAMMIX D10 Black / Silver DDR4-3200 CL16 32GB (2x16GB)")]},
     "won't work", {"ram_type": PROBLEM}),
    ("An 8th-gen Intel CPU on a 7th-gen board: same socket, wrong chipset",
     {"cpu": ("31fc5960-2957-41b4-b592-3565bc9b5aea", "Intel Core i7 8700"),
      "motherboard": ("f0098a76-8239-48b3-acc2-6b57825d5dc4", "ASRock Z270 Killer SLI LGA1151 DDR4 ATX"),
      "ram": [("1d5c8f4e-5dac-436f-b58a-411a899edb0f", "ADATA XPG GAMMIX D10 Black / Silver DDR4-3200 CL16 32GB (2x16GB)")],
      "cooler": None}, "won't work", {"cpu_socket": PROBLEM, "ram_type": OK}),
    ("A Ryzen 5000 on a B450 board needs a BIOS update",
     {"cpu": ("3796bb7f-b124-4628-9592-cb2b3bf47e08", "AMD Ryzen 5 5600X"),
      "motherboard": ("3fad93d5-8a93-4fe2-8c1b-d2c7d354b563", "ASRock B450 Pro4 ATX AM4 Motherboard"),
      "ram": [("1d5c8f4e-5dac-436f-b58a-411a899edb0f", "ADATA XPG GAMMIX D10 Black / Silver DDR4-3200 CL16 32GB (2x16GB)")]},
     "check the notes", {"cpu_socket": WARNING, "ram_type": OK, "cooler_socket": OK}),
    ("An RTX 4090 in a small case on a 450 W power supply",
     {"gpu": ("d2fa0e60-8fa4-4703-a741-ced72bac4e74", "Asus ROG STRIX GAMING OC GeForce RTX 4090 24GB GDDR6X Black"),
      "psu": ("afd1e689-6491-4221-939c-27d19e9027e3", "Asus TUF Gaming B Black 450W Non-Modular 80+ Bronze Certified ATX"),
      "case": ("56fbeb3b-830c-480b-891a-f7b3b11e2bb7", "Azza Spectra ATX Mid Tower Black with Tempered Glass Side Panel and USB 3.2 Gen 1 Type-A, USB 2.0 Type-A Front Panel")},
     "won't work", {"gpu_length": PROBLEM, "psu_wattage": PROBLEM}),
    ("A CPU without graphics and no graphics card",
     {"cpu": ("19fbd8f2-a226-4b83-9e5d-683db638d337", "Intel Core i5 12400F"),
      "motherboard": ("16b7ebc9-2c67-4333-9b1c-27463c5bb7b0", "ASROCK PHANTOM GAMING B760I LIGHTNING WIFI LGA1700 DDR5 MINI-ITX"),
      "gpu": None}, "won't work", {"cpu_socket": OK, "display": PROBLEM, "board_case": OK}),
    ("A 165 mm cooler in a case that takes 155 mm",
     {"cooler": ("75da2f8e-ab51-4a19-a897-4532efadb4f6", "APNX AP1-V 76.3 CFM Air 165mm Black"),
      "case": ("56fbeb3b-830c-480b-891a-f7b3b11e2bb7", "Azza Spectra ATX Mid Tower Black with Tempered Glass Side Panel and USB 3.2 Gen 1 Type-A, USB 2.0 Type-A Front Panel")},
     "won't work", {"cooler_case": PROBLEM, "cooler_socket": OK}),
    ("An LGA 1851 CPU with a cooler that lists LGA 1700 (same mounting)",
     {"cpu": ("7cbf59b4-fe0b-4941-8d69-51bb87d8fe51", "Intel Core Ultra 5 245K"),
      "motherboard": ("e761f025-717c-4a7a-a008-2dd8217d4941", "ASROCK Z890 PHANTOM GAMING RIPTIDE WIFI LGA1851 DDR5 ATX"),
      "cooler": ("75da2f8e-ab51-4a19-a897-4532efadb4f6", "APNX AP1-V 76.3 CFM Air 165mm Black")},
     None, {"cpu_socket": OK, "cooler_socket": OK, "cooler_case": OK}),
    ("Five hard drives on a board with four SATA ports", {"storage": [HDD] * 5}, "won't work",
     {"storage_sata": PROBLEM}),
    ("Upgrade check: only a CPU and the board it's going into",
     {"cpu": ("3796bb7f-b124-4628-9592-cb2b3bf47e08", "AMD Ryzen 5 5600X"),
      "motherboard": ("3fad93d5-8a93-4fe2-8c1b-d2c7d354b563", "ASRock B450 Pro4 ATX AM4 Motherboard"),
      "ram": None, "gpu": None, "psu": None, "case": None, "cooler": None, "storage": None},
     "check the notes", {"cpu_socket": WARNING}),
]


@unittest.skipUnless(os.path.isdir(bc.OUT), "run parts/import_parts.py first")
class KnownBuildTests(unittest.TestCase):
    parts = None

    @classmethod
    def setUpClass(cls):
        cls.parts = bc.load_parts()

    def build(self, changes):
        spec = {**GOOD, **changes}
        build = {}
        for kind, value in spec.items():
            if value is None:
                continue
            for part_id, name in value if isinstance(value, list) else [value]:
                self.assertIn(part_id, self.parts[kind], f"{name} is no longer in the imported {kind} data")
                self.assertEqual(self.parts[kind][part_id]["name"], name)
            build[kind] = [p for p, _ in value] if isinstance(value, list) else value[0]
        return build

    def test_known_builds(self):
        for title, changes, verdict, expected in KNOWN_BUILDS:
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
