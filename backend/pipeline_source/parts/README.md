# PC parts for "build your own PC"

The parts (CPUs, motherboards, RAM, graphics cards, power supplies, cases, CPU coolers and storage) come from
[BuildCores OpenDB](https://github.com/buildcores/buildcores-open-db), an open database of about 50,000 PC parts.
Only the most reliable records are kept: [quality_report.md](quality_report.md) shows how many, and why the rest
were left out.

`run_all.py` runs this stage too, once `fetch_buildcores.py` has downloaded the data (it skips it otherwise).

## Running it

From the `pipeline_source` folder, after `python3 run_all.py` has run at least once (on Windows, `python` instead
of `python3`):

```sh
pip install jsonschema
python3 parts/fetch_buildcores.py
python3 parts/import_parts.py
```

1. `fetch_buildcores.py` downloads one fixed version of BuildCores (the commit in `PINNED_COMMIT`) into
   `parts/buildcores/` (a 30 MB download, 150 MB unpacked). It's git-ignored: the data is downloaded, never committed. Pinning the
   version means everyone gets the same parts, and a rebuild never changes without someone deciding it should.
2. `import_parts.py` checks every part and writes:
   - `parts/out/<part>.csv`: the included parts, one file per type (git-ignored, rebuilt every run).
   - `parts/out/excluded.csv`: every part left out, with the stage and the reason (git-ignored).
   - `parts/quality_report.md`: the counts and reasons (committed, so changes show up in pull requests).
   - `parts/spot_check.csv`: a sample to check by hand (created once, then kept; committed).

## In the database

The parts are in the `catalogue` schema (see the end of `docker/initdb/01_catalogue_schema.sql`) and load with the
rest of the catalogue when Docker starts.

- `part` holds what every part has; `part_cpu`, `part_motherboard`, ... hold what only that type has, keyed by the
  same `part_id` (BuildCores' ID). A saved build can point at any part with one foreign key.
- Lists are rows: `cooler_socket` (the sockets a cooler fits), `case_board_size` and `case_psu_size`. `socket` and
  `board_size` are lookup tables, so every table spells them the same way.
- CPUs and graphics cards link to the existing `component` table by `component_id`, where their benchmark score
  (and a CPU's cores and threads) already live, so nothing is stored twice.
- NULL means "not known", and the checks in the schema (e.g. a water cooler must have a radiator size and no
  height) stop impossible combinations getting in.
- A reload updates parts in place and retires (`is_active = false`) any part a newer release drops, rather than
  deleting it, because saved builds will point at parts.

To change the parts: run the three commands above, then `python3 parts/export_load_csvs.py` (or just
`python3 run_all.py`, which runs all of them once the data is downloaded). That rewrites the parts CSVs in
`docker/initdb/load/`; commit them and reload the database as the backend README describes.

## What makes a part "reliable"

Each part must pass every stage below, in order. The first stage it fails is recorded as the reason.

| Stage | A part is kept only if |
| --- | --- |
| schema | it passes BuildCores' own JSON schema for its type |
| desktop | it's for a desktop build our checks cover: no laptop RAM, server boards or RAM, SAS drives or add-in card SSDs |
| complete | it has every field a compatibility check needs. A 0 counts as missing, since BuildCores uses it for "not recorded". |
| sane | its values are in a sensible range and agree with each other (e.g. RAM capacity = sticks x stick size, an NVMe drive is M.2) |
| matched | **CPUs and graphics cards only:** it matches a part with a PassMark score in `cpu_benchmarks.csv` / `gpu_benchmarks.csv`, and its cores and threads (CPUs) or memory size (cards) agree with ours. Each row gets the same `component_id` as the `catalogue.component` table, so software checks reuse the existing scores. |
| traceable | it can be traced to an outside source: the maker's product page, or a retailer listing BuildCores has verified |
| unique | it isn't a second record with the same name (usually a colour variant): the best-sourced one is kept |
| usable | it can be in a build with the other included parts: a CPU needs a motherboard with its socket, a motherboard needs a CPU, a case and RAM it takes, and so on |

Fields some parts don't have (a case's max cooler height, the power supply sizes it takes, how many slots a
graphics card covers) are kept blank. A check that needs one must answer "can't check", never "fits".

## Compatibility checks

`build_checks.py` checks a build (any mix of CPU, motherboard, RAM, graphics card, power supply, case, cooler and
storage) and answers each check with **ok**, **warning** (probably works, but something to check or do),
**problem** (won't work) or **cant_check** (the data doesn't say; never treated as ok). A check only runs when both
its parts are chosen, so it also answers "will this CPU work in my PC's motherboard?".

| Check | What it compares |
| --- | --- |
| cpu_socket | CPU and motherboard sockets, then whether the chipset supports that CPU generation: some only after a BIOS update (warning), some not at all (problem, e.g. an 8th-gen Intel CPU on a Z270 board, same LGA 1151 socket) |
| ram_type, ram_slots, ram_max | RAM type, sticks against slots, and total against the board's listed maximum (a warning only, as BIOS updates raise it) |
| board_case | the board size against the sizes the case lists; smaller boards fit cases that take bigger ones |
| gpu_length | the card's length against the case's maximum |
| cooler_socket, cooler_case | the cooler's sockets (LGA 1851 coolers = LGA 1700, LGA 1200 = LGA 115x; AM4 coolers on AM5 = warning) and its height against the case's maximum |
| psu_wattage | the power supply against CPU power + graphics card power + 100 W for the rest: below that is a problem, below 1.3 x that a warning. **This is our own rule of thumb, not a standard.** |
| psu_connectors | PCIe 8-pin and 16-pin plugs the card needs against those the power supply has (a 16-pin by adapter is a warning) |
| psu_case | the power supply's size against the sizes the case takes |
| storage_sata, storage_m2 | SATA drives against the board's SATA ports; M.2 drives are always "can't check", as M.2 slot data wasn't reliable |
| display | a CPU without built-in graphics and no graphics card |

Run the tests from `pipeline_source` with `python3 -m unittest parts/test_build_checks.py -v`. They test every
check with made-up parts, and 11 real builds from the imported data (a good build and ten known problems). The Java
version in the backend will be tested with the same builds.

Which CPU generations each chipset supports was checked against Intel's and AMD's statements on 3 Nov 2026 (AMD's
own pages couldn't be opened, so those rest on coverage quoting AMD):
[Intel desktop chipset support](https://www.intel.com/content/www/us/en/support/articles/000056574/processors.html),
[Intel 11th gen on 400-series](https://intel.com/content/www/us/en/support/articles/000058578.html),
[Intel 13th gen on 600-series](https://www.intel.com/content/www/us/en/support/articles/000092983.html),
[14th gen BIOS updates](https://www.club386.com/motherboard-manufacturers-begin-releasing-bios-updates-for-intel-next-gen-14th-gen-core-cpus/),
[Zen 3 on 300-series](https://techpowerup.com/292955),
[Zen 3 on B450/X470](https://www.vortez.net/news_story/amd_revises_position_on_zen_3_backwards_compatibility_for_b450x470.html),
[X570 and first-gen Ryzen](https://www.techspot.com/news/80288-amd-x570-chipset-wont-support-first-generation-ryzen.html),
[B550 CPU support](https://www.computerbase.de/2020-05/amd-b550-chipsatz-funktionen-cpu-support/),
[Ryzen 9000 on 600-series](https://thepcenthusiast.com/msi-600-series-amd-motherboards-compatible-with-ryzen-9000-cpus/),
[LGA 1851 coolers](https://www.heise.de/en/news/Intel-Arrow-Lake-CPU-coolers-remain-compatible-but-there-are-restrictions-9980790.html),
[AM5 coolers](https://amp.hothardware.com/news/is-your-cpu-cooler-compatible-with-am5-for-zen-4),
[LGA 1200 coolers](https://tomshardware.com/news/lga115x-cpu-coolers-are-seemingly-compatible-with-new-lga1200-socket).
Older platforms (e.g. Haswell, AMD FX) and workstation chipsets aren't in the table, so they get a warning to check
the board maker's CPU support list.

## Checking by hand

Open `spot_check.csv` (Excel or Numbers is fine; save it as CSV). For each row, compare the `claims` column with
the maker's page (`maker_url`), or a retailer if there isn't one, then fill in `checked_by`, `matches` (yes/no),
`source_used` and `notes`. Run `import_parts.py` again and the report counts the results.

## Credit

BuildCores OpenDB is licensed under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Any page
showing these parts must credit it, e.g. "Part data from BuildCores OpenDB (CC BY-NC-SA 4.0)", with a link.
