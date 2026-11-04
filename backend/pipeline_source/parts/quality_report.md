# PC parts data quality report

Written by `parts/import_parts.py` every time it runs. Commit it with the code, so the group can see what changed.

Source: [BuildCores OpenDB](https://github.com/buildcores/buildcores-open-db) at commit `86ca0333de`, licensed under CC BY-NC-SA 4.0. The website must credit it wherever these parts are shown.

## What's included

| Part | In BuildCores | Included | Share |
| --- | ---: | ---: | ---: |
| CPUs | 790 | 142 | 18% |
| Motherboards | 3,701 | 1,508 | 41% |
| RAM kits | 4,876 | 2,363 | 48% |
| Graphics cards | 3,865 | 1,501 | 39% |
| Power supplies | 3,308 | 1,056 | 32% |
| Cases | 3,808 | 1,699 | 45% |
| CPU coolers | 2,424 | 1,306 | 54% |
| Storage drives | 3,505 | 1,853 | 53% |

## Where parts were left out

Parts left at each stage (see the top of `import_parts.py` for what each stage checks).

| Part | schema | desktop | complete | sane | matched | traceable | unique | usable |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| CPUs |  |  | 1 |  | 614 | 4 | 29 |  |
| Motherboards |  | 19 | 10 | 1 |  | 2,068 | 5 | 90 |
| RAM kits |  | 298 | 1 | 3 |  | 2,036 | 160 | 15 |
| Graphics cards |  |  | 130 | 2 | 791 | 1,424 | 17 |  |
| Power supplies |  | 12 | 6 | 5 |  | 2,224 | 5 |  |
| Cases | 1 |  | 283 | 4 |  | 1,817 | 4 |  |
| CPU coolers |  |  | 17 | 1 |  | 1,068 | 3 | 29 |
| Storage drives |  | 116 | 2 | 17 |  | 1,497 | 20 |  |

## Most common reasons

**CPUs:** no benchmark score in our catalogue (614); same name as another included part (29); no maker's page and no verified retailer listing (4); no name or maker (1).

**Motherboards:** no maker's page and no verified retailer listing (2,068); no included CPU fits its socket (90); server board (SSI EEB) (11); server board (SSI CEB) (8); same name as another included part (5).

**RAM kits:** no maker's page and no verified retailer listing (2,036); same name as another included part (160); server RAM (registered) (155); laptop RAM (SO-DIMM) (143); no included motherboard takes its type (15).

**Graphics cards:** no maker's page and no verified retailer listing (1,424); no benchmark score in our catalogue (615); a N GB version: our benchmark is for the N GB one (176); no power_connectors.pcie_6_pin (84); TDP (W) is 0 (not recorded) (23).

**Power supplies:** no maker's page and no verified retailer listing (2,224); unusual power supply size (Mini-ITX) (12); same name as another included part (5); no N-pin motherboard connector (4); no name or maker (4).

**Cases:** no maker's page and no verified retailer listing (1,817); no max_video_card_length (147); no power_supply (88); no name or maker (15); max graphics card length (mm) is 0 (not recorded) (7).

**CPU coolers:** no maker's page and no verified retailer listing (1,068); fits no included CPU's socket (29); no height (8); height (mm) is 0 (not recorded) (3); no radiator_size (3).

**Storage drives:** no maker's page and no verified retailer listing (1,497); drive type our checks don't cover (PCIe, M.2 PCIe 3.0 x4) (29); drive type our checks don't cover (3.5", SAS 12.0 Gb/s) (20); same name as another included part (20); drive type our checks don't cover (3.5", SAS 6.0 Gb/s) (16).

## Gaps in the included parts

These fields are optional: a compatibility check that needs one should answer "can't check" when it's blank, never "fits". BuildCores often records 0 for a count it doesn't know (SATA ports, power connectors), so those zeros are treated as blank.

| Field | Known for |
| --- | ---: |
| Case: max cooler height | 72% of cases |
| Case: power supply sizes it takes | 41% of cases |
| Graphics card: slots it covers | 64% of cards |
| Graphics card: power connectors it needs | 82% of cards |
| Power supply: CPU and graphics connectors | 59% of power supplies |
| Motherboard: SATA ports | 65% of motherboards |
| Water cooler: does the radiator fit the case | not in the data for any case |
| Motherboard: M.2 slots | not imported: the spot check found them wrong on 5 of 5 boards |

## Checks against our own catalogue

- Every included CPU matched one of our benchmarked desktop CPUs and has the same cores and threads (142 CPUs, 115 distinct models).
- Every included graphics card matched one of our benchmarked GPUs with the same memory size (1,501 cards, 93 distinct models).
- CPUs left out because their cores or threads disagree with our catalogue: 0.
- Graphics cards left out because they're a memory-size version we have no benchmark for (e.g. an 8 GB RX 570 when PassMark's score is for the 4 GB one): 176. These aren't errors in BuildCores; adding those versions' scores to our benchmark list would bring them in.

## Spot check against makers' pages

`parts/spot_check.csv` holds a fixed random sample of 5 included parts per category. For each one, compare the claims column with the maker's page (or a retailer if there's none), then fill in checked_by, matches (yes/no), source_used and notes.

50 of 50 sampled parts checked so far; 40 matched the source in every claim. Checked by: Claude (automated web check, 3 Nov 2026).

Round 1 is a random sample of every part type. Round 2 re-checks the types round 1 found problems in, after the import was fixed, with parts not checked before.

| Part | Round 1: matched / checked | Round 2: matched / checked |
| --- | ---: | ---: |
| CPUs | 5 / 5 |  |
| Motherboards | 0 / 5 | 5 / 5 |
| RAM kits | 4 / 5 |  |
| Graphics cards | 4 / 5 |  |
| Power supplies | 3 / 5 | 5 / 5 |
| Cases | 4 / 5 |  |
| CPU coolers | 5 / 5 |  |
| Storage drives | 5 / 5 |  |

Parts that didn't match, and what was done about it:

- **Motherboard, Gigabyte B650 AORUS PRO AX AM5 DDR5 ATX:** page says 3 M.2 (not 6), 4 SATA (not 0) and up to 256 GB DDR5 (not 192 GB). Fixed: M.2 counts no longer imported; SATA 0 now treated as unknown.
- **Motherboard, GIGABYTE B550 AORUS PRO AC (AM4 AMD/B550/ATX/Dual M.2/SATA 6:** page says 2 M.2 slots, not 3 (the third is the Wi-Fi slot); everything else correct. Fixed: M.2 counts no longer imported.
- **Motherboard, Gigabyte A520M DS3H AC DDR4 Micro ATX:** page says 1 M.2 (not 2) and 4 SATA (not 0). Fixed: M.2 counts no longer imported; SATA 0 now treated as unknown.
- **Motherboard, ASRock A520 M-HVS AM4 DDR4 Micro ATX:** page says 1 M.2 (not 2) and 4 SATA (not 0). Fixed: M.2 counts no longer imported; SATA 0 now treated as unknown.
- **Motherboard, Asus B350 PRIME-PLUS AM4 DDR4 ATX:** page says 1 M.2 (not 2) and 6 SATA (not 0); 64 GB max RAM not confirmed. Fixed: M.2 counts no longer imported; SATA 0 now treated as unknown.
- **RAM, Kingston FURY Renegade Pro Black Registered DDR5-5600 CL28 1:** specs right, but it is registered ECC (RDIMM) server memory that won't work in desktop boards; BuildCores' "registered" field says Unbuffered. Fixed: RAM with "Registered" or "RDIMM" in its name is now left out.
- **GPU, Acer Nitro OC Radeon RX 7800 XT 16GB GDDR6 Black:** Acer gives 260 W, not 263 W (263 W is AMD's reference figure); everything else matches. Minor: no change needed for power supply sizing.
- **PSU, Corsair RM750x ATX 750W Fully Modular 80+ Gold Certified:** 750 W right, but it has PCIe 8-pin and a 12V-2x6 16-pin connector, not 0 of each. Fixed: all-zero connector counts now treated as unknown.
- **PSU, SeaSonic PRIME PX-1600 ATX 3.0 Black / Silver ATX 1600W Full:** 1600 W ATX right, but it has 6 PCIe 8-pin and 2 16-pin, not 0. Fixed: all-zero connector counts now treated as unknown.
- **PCCase, be quiet! Silent Base 601 ATX Mid Tower Black:** also takes E-ATX (missing from our list); 449 mm GPU only with the drive cage removed (287 mm with it); cooler up to 185 mm (ours is blank). Not fixed in the data: the compatibility checks must treat a missing board size as "not listed" rather than "doesn't fit", and say a long card may need the drive cage removed.
