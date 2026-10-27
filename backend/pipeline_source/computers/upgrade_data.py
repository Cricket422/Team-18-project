"""What can be upgraded on each computer. Keyed by the start of the model name (stable across renumbering).

RAM:      S = soldered (no upgrade) · 2 = two SO-DIMM slots · M = soldered + one SO-DIMM slot · 1 = one SO-DIMM slot
          2D / 4D = two / four desktop DIMM slots · T = slots, but inside the case (Apple service / technician job) · U = unknown
Storage:  M2 = user-replaceable M.2 SSD · M2+ = M.2 plus a second slot or 2.5" bay · X = soldered or Apple-proprietary
          E = soldered eMMC · T = replaceable by a technician only · U = unknown
GPU:      N = no (laptop / all-in-one / mini PC) · F = full-height PCIe x16 slot · L = low-profile PCIe card only
          R = only with an optional riser kit (single-slot, low-profile cards)
CPU:      N = soldered · otherwise the socket and the CPU range it takes (a socket upgrade only helps within that range)
ram_max_gb: the most RAM the machine supports (None = not known)
Compiled 25 Oct 2026 from manufacturer documentation; rows in VERIFIED_UPGRADE were checked against a source that day.
"""
U = {
 # ---------------- ASUS ----------------
 "VivoBook 15 F512DA": ("M", 20, "M2+", "N", "N"),
 "ROG Zephyrus G14 GA401IV": ("M", 24, "M2", "N", "N"),
 "TUF Gaming F15 FX506LH": ("2", 32, "M2+", "N", "N"),
 "ROG Strix G16 G614JV": ("2", 32, "M2+", "N", "N"),
 "Vivobook 16 X1605VA": ("M", 24, "M2", "N", "N"),
 "Zenbook 14 OLED UX3405MA": ("S", 16, "M2", "N", "N"),
 "ROG Strix G16 G615": ("2", 32, "M2+", "N", "N"),
 "TUF Gaming A15 FA506": ("2", 32, "M2+", "N", "N"),
 "Vivobook 16 X1607QA": ("S", 16, "M2", "N", "N"),
 # ---------------- Acer ----------------
 "Nitro 5 AN515-55": ("2", 32, "M2+", "N", "N"),
 "Swift 3 SF314-42": ("S", 8, "M2", "N", "N"),
 "Aspire 3 A315-35": ("2", 32, "M2+", "N", "N"),
 "Aspire 5 A515-56": ("M", 20, "M2+", "N", "N"),
 "Predator Helios 300 PH315-54": ("2", 32, "M2+", "N", "N"),
 "Predator Orion 3000 PO3-640": ("2D", 64, "M2+", "F", "LGA1700 (Intel 12th–14th gen)"),
 "Aspire Go 15 AG15-31P": ("S", 8, "M2", "N", "N"),
 "Nitro V 15 ANV15-51": ("2", 32, "M2+", "N", "N"),
 "Swift Go 14 SFG14-72": ("S", 16, "M2", "N", "N"),
 # ---------------- Alienware ----------------
 "m15 R3": ("2", 32, "M2+", "N", "N"),
 "Aurora R16": ("2D", 64, "M2+", "F", "LGA1700 (Intel 12th–14th gen)"),
 "x14 R2": ("S", 16, "M2", "N", "N"),
 "m18 R2": ("2", 64, "M2+", "N", "N"),
 "16 Aurora AC16250": ("2", 32, "M2+", "N", "N"),
 # ---------------- Apple ----------------
 "Mac mini 2018": ("T", 64, "X", "N", "N"),
 "MacBook Air (Retina, 13-inch, 2018)": ("S", 16, "X", "N", "N"),
 "MacBook Pro 13-inch 2018": ("S", 16, "X", "N", "N"),
 "MacBook Pro 16-inch 2019": ("S", 64, "X", "N", "N"),
 "iMac 21.5-inch 4K 2019": ("T", 32, "T", "N", "N"),
 "MacBook Air 13-inch 2020, Intel": ("S", 16, "X", "N", "N"),
 "iMac 27-inch 2020": ("4D", 128, "X", "N", "N"),
 # every Apple silicon Mac: unified memory and storage on the board (Mac mini M4 / Mac Studio modules are Apple-only)
 # ---------------- Dell ----------------
 "Latitude 5490": ("2", 32, "M2", "N", "N"),
 "OptiPlex 7060 Micro": ("2", 32, "M2+", "N", "LGA1151 (Intel 8th–9th gen, 35 W T-series)"),
 "XPS 13 9370": ("S", 16, "M2", "N", "N"),
 "OptiPlex 7080 Micro": ("2", 64, "M2+", "N", "LGA1200 (Intel 10th–11th gen, 35 W T-series)"),
 "XPS 13 9310": ("S", 32, "M2", "N", "N"),
 "XPS 8940": ("4D", 128, "M2+", "F", "LGA1200 (Intel 10th–11th gen)"),
 "Inspiron 15 3511": ("2", 16, "M2+", "N", "N"),
 "Latitude 5420": ("2", 64, "M2", "N", "N"),
 "G15 5520": ("2", 32, "M2+", "N", "N"),
 "Inspiron 15 3520": ("2", 16, "M2+", "N", "N"),
 "Inspiron Desktop 3910": ("2D", 64, "M2+", "F", "LGA1700 (Intel 12th–13th gen)"),
 "OptiPlex 3000 SFF": ("2D", 64, "M2+", "L", "LGA1700 (Intel 12th–13th gen)"),
 "XPS 15 9530": ("2", 64, "M2+", "N", "N"),
 "XPS 13 9345": ("S", 32, "M2", "N", "N"),
 # ---------------- HP ----------------
 "EliteBook 840 G5": ("2", 32, "M2", "N", "N"),
 "EliteDesk 800 G4 SFF": ("4D", 64, "M2+", "L", "LGA1151 (Intel 8th–9th gen)"),
 "ENVY x360 13": ("S", 16, "M2", "N", "N"),
 "HP Laptop 14-dq0033dx": ("S", 4, "E", "N", "N"),
 "ProDesk 400 G7 SFF": ("2D", 64, "M2+", "L", "LGA1200 (Intel 10th–11th gen)"),
 "HP 14 (14-dq": ("S", 4, "E", "N", "N"),
 "Pavilion 15 (15-eg0": ("2", 16, "M2", "N", "N"),
 "ProBook 450 G8": ("2", 32, "M2+", "N", "N"),
 "Spectre x360 14": ("S", 16, "M2", "N", "N"),
 "HP Victus 15-fa0": ("2", 32, "M2+", "N", "N"),
 "HP 15 (15-fc0": ("S", 8, "M2", "N", "N"),
 "HP 17 (17-cp2": ("2", 32, "M2", "N", "N"),
 "HP 15 (15-fd0": ("1", 16, "M2", "N", "N"),
 "HP OmniBook X 14": ("S", 32, "M2", "N", "N"),
 "Victus 15 (15-fa2": ("2", 32, "M2+", "N", "N"),
 # ---------------- LG ----------------
 "gram 14 14Z90N": ("M", 24, "M2+", "N", "N"),
 "gram 16 16Z90P": ("S", 16, "M2+", "N", "N"),
 "gram 17 17Z90Q": ("S", 32, "M2+", "N", "N"),
 "gram Pro 16 16Z90SP": ("S", 32, "M2+", "N", "N"),
 # ---------------- Lenovo ----------------
 "ThinkCentre M720q Tiny": ("2", 32, "M2+", "R", "LGA1151 (Intel 8th–9th gen, 35 W T-series)"),
 "ThinkPad T480": ("2", 32, "M2+", "N", "N"),
 "ThinkPad X1 Carbon Gen 6": ("S", 16, "M2", "N", "N"),
 "ThinkPad E14 Gen 2": ("M", 24, "M2+", "N", "N"),
 "ThinkPad T14 Gen 1 AMD": ("M", 32, "M2", "N", "N"),
 "IdeaPad 5 14ALC05": ("S", 16, "M2", "N", "N"),
 "IdeaPad Gaming 3 15IHU6": ("2", 32, "M2+", "N", "N"),
 "Legion 5 15ACH6H": ("2", 32, "M2+", "N", "N"),
 "IdeaPad 1 15AMN7": ("S", 16, "M2", "N", "N"),
 "IdeaPad Slim 3 14IAH8": ("S", 16, "M2", "N", "N"),
 "IdeaPad Slim 3 15AMN8": ("S", 16, "M2", "N", "N"),
 "Yoga Slim 7x 14Q8X9": ("S", 32, "M2", "N", "N"),
 "LOQ 15 Gen 10": ("2", 32, "M2+", "N", "N"),
 "Legion 5i Gen 10": ("2", 32, "M2+", "N", "N"),
 # ---------------- MSI ----------------
 "GF63 Thin 10SCXR": ("2", 64, "M2+", "N", "N"),
 "Modern 14 B11MOU": ("2", 64, "M2", "N", "N"),
 "Thin GF63 12UC": ("2", 64, "M2+", "N", "N"),
 # ---------------- Microsoft ----------------
 "Surface Laptop 2": ("S", 16, "X", "N", "N"),
 "Surface Laptop 3": ("S", 16, "M2", "N", "N"),
 "Surface Laptop Go (": ("S", 8, "M2", "N", "N"),
 "Surface Laptop 5": ("S", 16, "M2", "N", "N"),
 "Surface Laptop Go 3": ("S", 16, "M2", "N", "N"),
 "Surface Laptop Studio 2": ("S", 64, "M2", "N", "N"),
 "Surface Laptop 7": ("S", 64, "M2", "N", "N"),
 # ---------------- Samsung ----------------
 "Galaxy Book NP750XDA": ("U", None, "M2", "N", "N"),
 "Galaxy Book2 15.6 NP550XED": ("U", None, "M2", "N", "N"),
 "Galaxy Book3 NP750XFG": ("S", 16, "M2", "N", "N"),
 "Galaxy Book4 Edge 14": ("S", 32, "M2", "N", "N"),
 "Galaxy Book4 Pro 14": ("S", 32, "M2", "N", "N"),
 "Galaxy Book5 Pro 14": ("S", 32, "M2", "N", "N"),
}
APPLE_SILICON = ("S", None, "X", "N", "N")   # max RAM = what it shipped with

VERIFIED_UPGRADE = {
 "Aspire 3 A315-35": "https://laptopmedia.com/?p=919331 (2 SO-DIMM, up to 32 GB; M.2 NVMe + 2.5-inch bay)",
 "Aspire Go 15 AG15-31P": "https://laptopmedia.com/?p=1761330 (RAM soldered, 8 GB max; removable M.2 SSD)",
 "16 Aurora AC16250": "https://laptopmedia.com/?p=1840259 (2 DDR5 SO-DIMM, Dell max 32 GB; two M.2 2230 slots)",
 "Galaxy Book3 NP750XFG": "https://www.ipc-computer.eu/samsung/notebook/galaxy-book3-15-np750xfg/ (RAM soldered, 8–16 GB)",
 "Modern 14 B11MOU": "https://www.buffalo.jp/taiou/search-pc/detail/?id=161057 (2 slots, 1 free, max 64 GB)",
}
