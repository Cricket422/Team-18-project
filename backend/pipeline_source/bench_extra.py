"""Benchmark additions and CPU metadata added after the 13 Oct 2026 validation."""
GL_HIGH = "videocardbenchmark.net/high_end_gpus.html"
GL_MID = "videocardbenchmark.net/mid_range_gpus.html"
GL_MIDLOW = "videocardbenchmark.net/midlow_range_gpus.html"
G_CMP = "videocardbenchmark.net/compare (model page)"
CPU_PAGE = "cpubenchmark.net/cpu.php (model page)"
CPU_CMP = "cpubenchmark.net/compare (model page)"
LIST_LAPTOP = "cpubenchmark.net/laptop.html"

# Replace the 4-sample generic RTX 3050 Laptop entry with the main PassMark entries
REMOVE_GPUS = {"GeForce RTX 3050 Laptop GPU"}
REPLACE_GPU_SCORES = {"Radeon 780M": (6728, G_CMP)}   # generic 780M entry (id 4818), not the 'RadeonT' variant

EXTRA_GPUS = [
    # (name, G3D, type, typical VRAM GB, source)
    ("GeForce RTX 3050 4GB Laptop GPU", 9509, "Laptop", 4, GL_HIGH),
    ("GeForce RTX 3050 6GB Laptop GPU", 10118, "Laptop", 6, GL_HIGH),
    ("GeForce RTX 3050 Ti Laptop GPU", 10058, "Laptop", 4, GL_HIGH),
    ("GeForce RTX 2050", 7730, "Laptop", 4, GL_HIGH),
    ("GeForce GTX 1060 (Mobile)", 8160, "Laptop", 6, GL_HIGH),
    ("GeForce GTX 1070 (Mobile)", 10465, "Laptop", 8, GL_HIGH),
    ("GeForce GTX 1660 Ti (Mobile)", 10082, "Laptop", 6, GL_HIGH),
    ("GeForce RTX 2060 (Mobile)", 11353, "Laptop", 6, GL_HIGH),
    ("GeForce RTX 2070 (Mobile)", 12357, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 2080 (Mobile)", 15014, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 3070 Laptop GPU", 15003, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 3080 Laptop GPU", 16018, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 3070 Ti Laptop GPU", 17251, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 3080 Ti Laptop GPU", 18784, "Laptop", 16, GL_HIGH),
    ("GeForce RTX 4080 Laptop GPU", 24763, "Laptop", 12, GL_HIGH),
    ("GeForce RTX 4090 Laptop GPU", 27032, "Laptop", 16, GL_HIGH),
    ("GeForce RTX 5050 Laptop GPU", 14013, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 5060 Laptop GPU", 16763, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 5070 Laptop GPU", 19142, "Laptop", 8, GL_HIGH),
    ("GeForce RTX 5070 Ti Laptop GPU", 22491, "Laptop", 12, GL_HIGH),
    ("GeForce RTX 5080 Laptop GPU", 26299, "Laptop", 16, GL_HIGH),
    ("GeForce RTX 5090 Laptop GPU", 28422, "Laptop", 24, GL_HIGH),
    ("Radeon RX 5600M", 8829, "Laptop", 6, GL_HIGH),
    ("Radeon RX 6500M", 7311, "Laptop", 4, GL_HIGH),
    ("Radeon RX 6550M", 9678, "Laptop", 4, GL_HIGH),
    ("Radeon RX 6600M", 13754, "Laptop", 8, GL_HIGH),
    ("Radeon RX 6650M", 15222, "Laptop", 8, GL_HIGH),
    ("Radeon RX 6700M", 13683, "Laptop", 10, GL_HIGH),
    ("Radeon RX 6800M", 13305, "Laptop", 12, GL_HIGH),
    ("Radeon RX 6600S", 13569, "Laptop", 4, GL_HIGH),
    ("Radeon RX 6700S", 14970, "Laptop", 8, GL_HIGH),
    ("Radeon RX 6800S", 15594, "Laptop", 8, GL_HIGH),
    ("Radeon RX 7600M", 10937, "Laptop", 8, GL_HIGH),
    ("Radeon RX 7600M XT", 14322, "Laptop", 8, GL_HIGH),
    ("Radeon RX 7600S", 15584, "Laptop", 8, GL_HIGH),
    ("Radeon RX 7700S", 15480, "Laptop", 8, GL_HIGH),
    ("Radeon Pro 5300M", 5830, "Laptop", 4, G_CMP),
    ("Radeon Pro 5500M", 6713, "Laptop", 4, G_CMP),
    ("Radeon Pro 5600M", 9280, "Laptop", 8, G_CMP),
    ("Intel Arc A530M", 8010, "Laptop", 4, GL_HIGH),
    ("Intel Arc A730M", 9808, "Laptop", 12, GL_HIGH),
    ("Intel Arc A770M", 11918, "Laptop", 16, GL_HIGH),
    # Integrated
    ("Intel UHD Graphics 600", 310, "Integrated", None, G_CMP),
    ("Intel UHD Graphics 605", 364, "Integrated", None, G_CMP),
    ("Intel UHD Graphics 610", 682, "Integrated", None, GL_MIDLOW),
    ("Intel UHD Graphics 615", 715, "Integrated", None, GL_MIDLOW),
    ("Intel UHD Graphics 617", 805, "Integrated", None, GL_MIDLOW),
    ("Intel HD 520", 859, "Integrated", None, GL_MIDLOW),
    ("Intel UHD Graphics 730", 1544, "Integrated", None, G_CMP),
    ("Intel UHD Graphics (Xe, 11th–13th gen)", 1542, "Integrated", None, G_CMP),
    ("Intel Iris Plus 640", 1359, "Integrated", None, G_CMP),
    ("Intel Iris Plus 650", 1603, "Integrated", None, G_CMP),
    ("Intel Iris Plus 655", 1723, "Integrated", None, G_CMP),
    ("Intel Iris Plus", 1773, "Integrated", None, G_CMP),
    ("Intel Arc Graphics (integrated)", 5478, "Integrated", None, G_CMP),
    ("Radeon 610M", 1269, "Integrated", None, G_CMP),
    ("Radeon 660M", 2344, "Integrated", None, GL_MID),
    ("Radeon 680M", 4016, "Integrated", None, G_CMP),
    ("Radeon 740M", 2939, "Integrated", None, G_CMP),
    ("Radeon 760M", 5299, "Integrated", None, G_CMP),
    ("Radeon 880M", 7606, "Integrated", None, GL_HIGH),
    ("Radeon Vega 8 (Ryzen 5 3500U)", 2006, "Integrated", None, GL_MID),
    ("Radeon Graphics (Ryzen 7 4800H)", 2113, "Integrated", None, GL_MID),
    ("Radeon Graphics (Ryzen 5 5500U)", 1971, "Integrated", None, GL_MID),
    ("Radeon Graphics (Ryzen 7 5800H)", 2737, "Integrated", None, GL_MID),
    ("Radeon Graphics (Ryzen 5 5600G)", 2530, "Integrated", None, GL_MID),
    ("Radeon Graphics (Ryzen 7 5700G)", 2694, "Integrated", None, GL_MID),
    ("Radeon Graphics (Ryzen 5 7530U)", 2250, "Integrated", None, GL_MID),
    ("Qualcomm Adreno X1-45 GPU", 1905, "Integrated", None, GL_MID),
    ("Radeon HD 7750", 1701, "Discrete", 1, G_CMP),
    ("Radeon HD 7790", 3090, "Discrete", 2, GL_MID),
    ("GeForce GTX 750 Ti", 3901, "Discrete", 2, G_CMP),
    ("GeForce GTX 950", 5357, "Discrete", 2, G_CMP),
]

EXTRA_CPUS = [
    # (name, CPU Mark, single-thread, source)
    ("Intel Core i5-1035G4 @ 1.10GHz", 7542, 2137, CPU_PAGE),
    ("Intel Core i5-8210Y @ 1.60GHz", 2716, 1642, CPU_PAGE),
    ("Qualcomm Snapdragon X Plus - X1P-64-100", 21340, 3121, CPU_CMP),
    ("Apple M4 Max 14 Core", 38396, None, LIST_LAPTOP),
    ("Intel Core i3-3220 @ 3.30GHz", 2278, 1712, CPU_PAGE),
    ("Intel Core i3-8100 @ 3.60GHz", 6053, 2186, CPU_PAGE),
    ("AMD Ryzen 3 3100", 11510, 2410, CPU_PAGE),
]
REPLACE_CPU_SINGLE = {"Intel Core i7-9750H @ 2.60GHz": 2381}

# Physical cores / threads (hybrid Intel = P + E cores)
CORES = {
 "Intel Core2 Duo E8400 @ 3.00GHz": (2, 2), "Intel Core i3-530 @ 2.93GHz": (2, 4), "Intel Core i5-750 @ 2.67GHz": (4, 4),
 "Intel Core i5-2400 @ 3.10GHz": (4, 4), "Intel Core i3-3225 @ 3.30GHz": (2, 4), "Intel Core i5-3330 @ 3.00GHz": (4, 4),
 "Intel Core i5-3450 @ 3.10GHz": (4, 4), "Intel Core i5-3570K @ 3.40GHz": (4, 4), "Intel Core i7-3770 @ 3.40GHz": (4, 8),
 "Intel Core i3-4150 @ 3.50GHz": (2, 4), "Intel Core i5-4430 @ 3.00GHz": (4, 4), "Intel Core i5-4460 @ 3.20GHz": (4, 4),
 "Intel Core i5-4690 @ 3.50GHz": (4, 4), "Intel Core i7-4770 @ 3.40GHz": (4, 8), "Intel Core i7-4790 @ 3.60GHz": (4, 8),
 "Intel Core i7-4790K @ 4.00GHz": (4, 8), "Intel Core i3-6100 @ 3.70GHz": (2, 4), "Intel Core i3-6300 @ 3.80GHz": (2, 4),
 "Intel Core i5-6500 @ 3.20GHz": (4, 4), "Intel Core i5-6600 @ 3.30GHz": (4, 4), "Intel Core i5-6600K @ 3.50GHz": (4, 4),
 "Intel Core i7-6700 @ 3.40GHz": (4, 8), "Intel Core i7-6700K @ 4.00GHz": (4, 8), "Intel Core i7-6800K @ 3.40GHz": (6, 12),
 "Intel Core i7-7700 @ 3.60GHz": (4, 8), "Intel Core i7-7700K @ 4.20GHz": (4, 8), "Intel Core i5-8400 @ 2.80GHz": (6, 6),
 "Intel Core i7-8700 @ 3.20GHz": (6, 12), "Intel Core i7-8700K @ 3.70GHz": (6, 12), "Intel Core i5-9400F @ 2.90GHz": (6, 6),
 "Intel Core i5-9600K @ 3.70GHz": (6, 6), "Intel Core i7-9700 @ 3.00GHz": (8, 8), "Intel Core i7-9700K @ 3.60GHz": (8, 8),
 "Intel Core i9-9900K @ 3.60GHz": (8, 16), "Intel Core i3-10100 @ 3.60GHz": (4, 8), "Intel Core i5-10400 @ 2.90GHz": (6, 12),
 "Intel Core i5-10400F @ 2.90GHz": (6, 12), "Intel Core i7-10700 @ 2.90GHz": (8, 16), "Intel Core i7-10700K @ 3.80GHz": (8, 16),
 "Intel Core i5-11400 @ 2.60GHz": (6, 12), "Intel Core i5-11400F @ 2.60GHz": (6, 12), "Intel Core i7-11700K @ 3.60GHz": (8, 16),
 "Intel Core i3-12100": (4, 8), "Intel Core i3-12100F": (4, 8), "Intel Core i5-12400": (6, 12), "Intel Core i5-12400F": (6, 12),
 "Intel Core i5-12600K": (10, 16), "Intel Core i7-12700": (12, 20), "Intel Core i7-12700K": (12, 20), "Intel Core i7-12700KF": (12, 20),
 "Intel Core i9-12900K": (16, 24), "Intel Core i5-13600K": (14, 20), "Intel Core i7-13700K": (16, 24), "Intel Core i9-13900K": (24, 32),
 "Intel Core i5-14400F": (10, 16), "Intel Core i5-14600K": (14, 20), "Intel Core i7-14700K": (20, 28), "Intel Core i7-14700KF": (20, 28),
 "Intel Core i9-14900K": (24, 32), "Intel Core i9-14900KF": (24, 32), "Intel Core Ultra 5 245K": (14, 14),
 "Intel Core Ultra 7 265K": (20, 20), "Intel Core Ultra 9 285K": (24, 24),
 "Intel Celeron N4020 @ 1.10GHz": (2, 2), "Intel Celeron N4500 @ 1.10GHz": (2, 2), "Intel Pentium Silver N5000 @ 1.10GHz": (4, 4),
 "Intel Celeron J4125 @ 2.00GHz": (4, 4), "Intel Celeron N5100 @ 1.10GHz": (4, 4), "Intel Pentium Silver N6000 @ 1.10GHz": (4, 4),
 "Intel N100": (4, 4), "Intel Core i3-N305": (8, 8), "Intel Core i3-7100U @ 2.40GHz": (2, 4), "Intel Core i5-6200U @ 2.30GHz": (2, 4),
 "Intel Core i7-6500U @ 2.50GHz": (2, 4), "Intel Core i5-7200U @ 2.50GHz": (2, 4), "Intel Core i5-7300U @ 2.60GHz": (2, 4),
 "Intel Core i7-7700HQ @ 2.80GHz": (4, 8), "Intel Core i5-8250U @ 1.60GHz": (4, 8), "Intel Core i5-8265U @ 1.60GHz": (4, 8),
 "Intel Core i7-8550U @ 1.80GHz": (4, 8), "Intel Core i7-8750H @ 2.20GHz": (6, 12), "Intel Core i7-9750H @ 2.60GHz": (6, 12),
 "Intel Core i5-10210U @ 1.60GHz": (4, 8), "Intel Core i5-10300H @ 2.50GHz": (4, 8), "Intel Core i7-10750H @ 2.60GHz": (6, 12),
 "Intel Core i3-1115G4 @ 3.00GHz": (2, 4), "Intel Core i5-1135G7 @ 2.40GHz": (4, 8), "Intel Core i5-1145G7 @ 2.60GHz": (4, 8),
 "Intel Core i7-1165G7 @ 2.80GHz": (4, 8), "Intel Core i7-1185G7 @ 3.00GHz": (4, 8), "Intel Core i5-11400H @ 2.70GHz": (6, 12),
 "Intel Core i7-11800H @ 2.30GHz": (8, 16), "Intel Core i5-1235U": (10, 12), "Intel Core i7-1255U": (10, 12),
 "Intel Core i5-12450H": (8, 12), "Intel Core i7-12700H": (14, 20), "Intel Core i5-13420H": (8, 12), "Intel Core i7-13620H": (10, 16),
 "Intel Core i7-13700H": (14, 20), "Intel Core i9-14900HX": (24, 32), "Intel Core Ultra 7 155H": (16, 22),
 "Intel Core Ultra 7 258V": (8, 8), "Intel Core Ultra 9 275HX": (24, 24), "Intel Core i5-1035G4 @ 1.10GHz": (4, 8),
 "Intel Core i5-8210Y @ 1.60GHz": (2, 4), "Intel Core i3-3220 @ 3.30GHz": (2, 4),
 "Intel Core i3-8100 @ 3.60GHz": (4, 4), "AMD Ryzen 3 3100": (4, 8),
 "AMD Athlon 64 X2 Dual Core 6000+": (2, 2), "AMD Phenom 8650 Triple-Core": (3, 3), "AMD A6-3650 APU": (4, 4),
 "AMD FX-4350 Quad-Core": (4, 4), "AMD FX-6300 Six-Core": (6, 6), "AMD FX-8300 Eight-Core": (8, 8), "AMD FX-8350 Eight-Core": (8, 8),
 "AMD FX-9590 Eight-Core": (8, 8), "AMD Athlon Silver 3050U": (2, 2), "AMD Ryzen 3 3100U": (2, 4),
 "AMD Ryzen 3 1200": (4, 4), "AMD Ryzen 5 1400": (4, 8), "AMD Ryzen 5 1500X": (4, 8), "AMD Ryzen 5 1600": (6, 12),
 "AMD Ryzen 5 1600X": (6, 12), "AMD Ryzen 5 2600": (6, 12), "AMD Ryzen 5 2600X": (6, 12), "AMD Ryzen 7 2700X": (8, 16),
 "AMD Ryzen 3 3300X": (4, 8), "AMD Ryzen 5 3600": (6, 12), "AMD Ryzen 5 3600X": (6, 12), "AMD Ryzen 7 3700X": (8, 16),
 "AMD Ryzen 7 3800X": (8, 16), "AMD Ryzen 9 3900X": (12, 24), "AMD Ryzen 5 5500": (6, 12), "AMD Ryzen 5 5600": (6, 12),
 "AMD Ryzen 5 5600G": (6, 12), "AMD Ryzen 5 5600X": (6, 12), "AMD Ryzen 7 5700G": (8, 16), "AMD Ryzen 7 5700X": (8, 16),
 "AMD Ryzen 7 5700X3D": (8, 16), "AMD Ryzen 7 5800X": (8, 16), "AMD Ryzen 7 5800X3D": (8, 16), "AMD Ryzen 9 5900X": (12, 24),
 "AMD Ryzen 9 5950X": (16, 32), "AMD Ryzen 5 7500F": (6, 12), "AMD Ryzen 5 7600": (6, 12), "AMD Ryzen 5 7600X": (6, 12),
 "AMD Ryzen 7 7700": (8, 16), "AMD Ryzen 7 7700X": (8, 16), "AMD Ryzen 7 7800X3D": (8, 16), "AMD Ryzen 9 7900X": (12, 24),
 "AMD Ryzen 9 7950X": (16, 32), "AMD Ryzen 5 9600X": (6, 12), "AMD Ryzen 7 9700X": (8, 16), "AMD Ryzen 7 9800X3D": (8, 16),
 "AMD Ryzen 9 9900X": (12, 24), "AMD Ryzen 9 9950X": (16, 32), "AMD Ryzen 9 9950X3D": (16, 32),
 "AMD Ryzen 3 3300U": (4, 4), "AMD Ryzen 5 3500U": (4, 8), "AMD Ryzen 5 4500U": (6, 6), "AMD Ryzen 7 4800H": (8, 16),
 "AMD Ryzen 5 5500U": (6, 12), "AMD Ryzen 7 5800H": (8, 16), "AMD Ryzen 5 7520U": (4, 8), "AMD Ryzen 5 7530U": (6, 12),
 "AMD Ryzen 5 7640HS": (6, 12), "AMD Ryzen 7 7840HS": (8, 16), "AMD Ryzen AI 9 HX 370": (12, 24),
 "Apple M1 8 Core 3200 MHz": (8, 8), "Apple M1 Pro 10 Core 3200 MHz": (10, 10), "Apple M2 8 Core 3500 MHz": (8, 8),
 "Apple M3 8 Core": (8, 8), "Apple M3 Max 16 Core": (16, 16), "Apple M4 8 Core": (8, 8), "Apple M4 10 Core": (10, 10),
 "Apple M4 Pro 12 Core": (12, 12), "Apple M4 Pro 14 Core": (14, 14), "Apple M4 Max 14 Core": (14, 14),
 "Apple M4 Max 16 Core": (16, 16), "Apple M5 10 Core": (10, 10),
 "Qualcomm Snapdragon X - X1-26-100 (Oryon)": (8, 8), "Qualcomm Snapdragon X Elite - X1E-78-100": (12, 12),
 "Qualcomm Snapdragon X Plus - X1P-64-100": (10, 10),
}
CORES_FROM_PASSMARK = {"Intel Core i3-3220 @ 3.30GHz", "Intel Core i3-8100 @ 3.60GHz", "AMD Ryzen 3 3100","Intel Core i5-1035G4 @ 1.10GHz", "Intel Core i5-8210Y @ 1.60GHz", "Intel Core i7-9750H @ 2.60GHz",
                       "Qualcomm Snapdragon X Plus - X1P-64-100", "Qualcomm Snapdragon X Elite - X1E-78-100"}

# CPU -> its integrated GPU (row in gpu_benchmarks). F/KF chips and most Ryzen desktop CPUs have none listed.
IGPU = {}
for c in ["Intel Core i3-6100 @ 3.70GHz", "Intel Core i3-6300 @ 3.80GHz", "Intel Core i5-6500 @ 3.20GHz", "Intel Core i5-6600 @ 3.30GHz",
          "Intel Core i5-6600K @ 3.50GHz", "Intel Core i7-6700 @ 3.40GHz", "Intel Core i7-6700K @ 4.00GHz"]:
    IGPU[c] = "Intel HD 530"
for c in ["Intel Core i7-7700 @ 3.60GHz", "Intel Core i7-7700K @ 4.20GHz", "Intel Core i7-7700HQ @ 2.80GHz"]:
    IGPU[c] = "Intel HD 630"
for c in ["Intel Core i5-8400 @ 2.80GHz", "Intel Core i7-8700 @ 3.20GHz", "Intel Core i7-8700K @ 3.70GHz", "Intel Core i5-9600K @ 3.70GHz",
          "Intel Core i7-9700 @ 3.00GHz", "Intel Core i7-9700K @ 3.60GHz", "Intel Core i9-9900K @ 3.60GHz", "Intel Core i3-10100 @ 3.60GHz",
          "Intel Core i5-10400 @ 2.90GHz", "Intel Core i7-10700 @ 2.90GHz", "Intel Core i7-10700K @ 3.80GHz",
          "Intel Core i7-8750H @ 2.20GHz", "Intel Core i7-9750H @ 2.60GHz", "Intel Core i5-10300H @ 2.50GHz", "Intel Core i7-10750H @ 2.60GHz"]:
    IGPU[c] = "Intel UHD Graphics 630"
for c in ["Intel Core i5-11400 @ 2.60GHz", "Intel Core i3-12100", "Intel Core i5-12400"]:
    IGPU[c] = "Intel UHD Graphics 730"
for c in ["Intel Core i5-12600K", "Intel Core i7-12700", "Intel Core i7-12700K", "Intel Core i9-12900K", "Intel Core i5-13600K",
          "Intel Core i7-13700K", "Intel Core i9-13900K", "Intel Core i5-14600K", "Intel Core i7-14700K", "Intel Core i9-14900K"]:
    IGPU[c] = "Intel UHD Graphics 770"
for c in ["Intel Core i3-4150 @ 3.50GHz", "Intel Core i5-4430 @ 3.00GHz", "Intel Core i5-4460 @ 3.20GHz", "Intel Core i5-4690 @ 3.50GHz",
          "Intel Core i7-4770 @ 3.40GHz", "Intel Core i7-4790 @ 3.60GHz", "Intel Core i7-4790K @ 4.00GHz"]:
    IGPU[c] = "Intel HD 4600"
for c in ["Intel Core i3-3225 @ 3.30GHz", "Intel Core i5-3570K @ 3.40GHz", "Intel Core i7-3770 @ 3.40GHz"]:
    IGPU[c] = "Intel HD 4000"
for c in ["Intel Core i5-6200U @ 2.30GHz", "Intel Core i7-6500U @ 2.50GHz"]:
    IGPU[c] = "Intel HD 520"
for c in ["Intel Core i3-7100U @ 2.40GHz", "Intel Core i5-7200U @ 2.50GHz", "Intel Core i5-7300U @ 2.60GHz"]:
    IGPU[c] = "Intel HD 620"
for c in ["Intel Core i5-8250U @ 1.60GHz", "Intel Core i5-8265U @ 1.60GHz", "Intel Core i7-8550U @ 1.80GHz", "Intel Core i5-10210U @ 1.60GHz"]:
    IGPU[c] = "Intel UHD Graphics 620"
for c in ["Intel Core i5-1135G7 @ 2.40GHz", "Intel Core i5-1145G7 @ 2.60GHz", "Intel Core i7-1165G7 @ 2.80GHz",
          "Intel Core i7-1185G7 @ 3.00GHz", "Intel Core i5-1235U", "Intel Core i7-1255U", "Intel Core i7-12700H", "Intel Core i7-13700H"]:
    IGPU[c] = "Intel Iris Xe"
for c in ["Intel Core i3-1115G4 @ 3.00GHz", "Intel Core i5-12450H", "Intel Core i5-13420H", "Intel Core i7-13620H"]:
    IGPU[c] = "Intel UHD Graphics (Xe, 11th–13th gen)"
IGPU["Intel Core i3-8100 @ 3.60GHz"] = "Intel UHD Graphics 630"
IGPU["Intel Core i3-3220 @ 3.30GHz"] = "Intel HD 4000"
IGPU.update({
    "Intel Core i5-1035G4 @ 1.10GHz": "Intel Iris Plus", "Intel Celeron N4020 @ 1.10GHz": "Intel UHD Graphics 600",
    "Intel Pentium Silver N5000 @ 1.10GHz": "Intel UHD Graphics 605", "Intel Core i5-8210Y @ 1.60GHz": "Intel UHD Graphics 617",
    "Intel Core Ultra 7 155H": "Intel Arc Graphics (integrated)",
    "AMD Ryzen 5 3500U": "Radeon Vega 8 (Ryzen 5 3500U)", "AMD Ryzen 7 4800H": "Radeon Graphics (Ryzen 7 4800H)",
    "AMD Ryzen 5 5500U": "Radeon Graphics (Ryzen 5 5500U)", "AMD Ryzen 7 5800H": "Radeon Graphics (Ryzen 7 5800H)",
    "AMD Ryzen 5 5600G": "Radeon Graphics (Ryzen 5 5600G)", "AMD Ryzen 7 5700G": "Radeon Graphics (Ryzen 7 5700G)",
    "AMD Ryzen 5 7530U": "Radeon Graphics (Ryzen 5 7530U)", "AMD Ryzen 5 7520U": "Radeon 610M",
    "AMD Ryzen 5 7640HS": "Radeon 760M", "AMD Ryzen 7 7840HS": "Radeon 780M", "AMD Ryzen AI 9 HX 370": "Radeon 890M",
    "Qualcomm Snapdragon X Elite - X1E-78-100": "Qualcomm Adreno X1-85 GPU",
    "Qualcomm Snapdragon X Plus - X1P-64-100": "Qualcomm Adreno X1-85 GPU",
    "Qualcomm Snapdragon X - X1-26-100 (Oryon)": "Qualcomm Adreno X1-45 GPU",
})

CPU_ALIASES = {
    "Intel Core2 Duo E8400 @ 3.00GHz": "core 2 duo e8400|e8400",
    "Apple M1 8 Core 3200 MHz": "m1", "Apple M2 8 Core 3500 MHz": "m2", "Apple M3 8 Core": "m3",
    "Apple M1 Pro 10 Core 3200 MHz": "m1 pro", "Apple M4 8 Core": "m4", "Apple M4 Pro 12 Core": "m4 pro",
    "Apple M4 Max 14 Core": "m4 max", "Apple M3 Max 16 Core": "m3 max", "Apple M5 10 Core": "m5",
    "AMD Phenom 8650 Triple-Core": "phenom x3 8650",
}
CPU_ALIAS_NOTE = ("Apple aliases without a core count ('m4', 'm4 pro', 'm4 max') point to the lowest-core variant, "
                  "so a check errs on the cautious side.")
GPU_ALIASES = {
    "Radeon RX 470/570": "rx 470|rx 570", "Radeon HD 7970 / R9 280X": "hd 7970|r9 280x",
    "GeForce GTX 1060": "gtx 1060 6gb", "Radeon R9 270X": "r7 270x",
    "GeForce RTX 3050 4GB Laptop GPU": "rtx 3050 laptop",
    "Intel Arc Graphics (integrated)": "arc",
}

# ---- Added 25 Oct 2026 for the computers table (PassMark pages fetched that day) ----
import sys as _sys, os as _os
_sys.path.insert(0, _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "computers"))
from new_cpu_scores import NEW_CPUS as _NEW
CPU_ID = "cpubenchmark.net/cpu.php?id={} (fetched 25 Oct 2026)"
EXTRA_CPUS += [(n, m, st, CPU_ID.format(i)) for n, m, st, i in _NEW]
EXTRA_CPUS += [("Apple M1 Pro 8 Core 3200 MHz", 17187, 3751, CPU_ID.format(4584))]
CORES.update({
 "Intel Core i5-8259U @ 2.30GHz": (4, 8), "Intel Core i3-1000NG4 @ 1.10GHz": (2, 4), "Apple A18 Pro": (6, 6),
 "Apple M2 Max 12 Core 3680 MHz": (12, 12), "Intel Core i5-8500 @ 3.00GHz": (6, 6), "Intel Core i5-10500 @ 3.10GHz": (6, 12),
 "Intel Core i3-8100B @ 3.60GHz": (4, 4), "Intel Celeron N4120 @ 1.10GHz": (4, 4), "AMD Ryzen 3 7320U": (4, 8),
 "AMD Ryzen 5 7430U": (6, 12), "Intel Core i5-8500T @ 2.10GHz": (6, 6), "Intel Core i5-8400T @ 1.70GHz": (6, 6),
 "Intel Core i5-10500T @ 2.30GHz": (6, 12), "Intel Core i5-8350U @ 1.70GHz": (4, 8), "Intel Core i5-12500": (6, 12),
 "Qualcomm Snapdragon X Elite - X1E-80-100": (12, 12), "AMD Ryzen 5 PRO 4650U": (6, 12), "Intel Core i5-11300H @ 3.10GHz": (4, 8),
 "Intel Core i5-10500H @ 2.50GHz": (6, 12), "Intel Core i7-14700HX": (20, 28), "Intel Core i7-13650HX": (14, 20),
 "AMD Ryzen 7 4700U": (8, 8), "Intel Core Ultra 5 125H": (14, 18), "Intel Core i7-1260P": (12, 16), "Intel Core i5-1335U": (10, 12),
 "Intel Core Ultra 7 256V": (8, 8), "Intel Core 5 120U": (10, 12), "Intel Core i5-1035G7 @ 1.20GHz": (4, 8),
 "Intel Core i5-1035G1 @ 1.00GHz": (4, 8), "Intel Core 7 240H": (10, 16), "AMD Ryzen 9 4900HS": (8, 16),
 "AMD Ryzen 7 7445HS": (6, 12), "Intel Core i7-14650HX": (16, 24), "AMD Ryzen Z1 Extreme": (8, 16),
 "Intel Core i5-1155G7 @ 2.50GHz": (4, 8), "Apple M1 Pro 8 Core 3200 MHz": (8, 8),
})
GV = "videocardbenchmark.net/compare (fetched 25 Oct 2026)"
EXTRA_GPUS += [
    ("Intel Arc 140V GPU", 5146, "Integrated", None, GV),
    ("GeForce GTX 1650 (Mobile)", 6968, "Laptop", 4, GV),
    ("GeForce GTX 1650 with Max-Q Design", 6379, "Laptop", 4, GV),
    ("GeForce RTX 2060 with Max-Q Design", 9598, "Laptop", 6, GV),
    ("Radeon Pro 560X", 3678, "Laptop", 4, GV),
    ("Radeon Graphics (Ryzen 5 4500U)", 1796, "Integrated", None, GV),
    ("Radeon Graphics (Ryzen 5 PRO 4650U)", 1692, "Integrated", None, GV),
    ("Radeon Graphics (Ryzen 7 4700U)", 2034, "Integrated", None, GV),
    ("Radeon Graphics (Ryzen 5 7430U)", 2099, "Integrated", None, GV),
    ("Intel Graphics (Core Ultra U, generic)", 3272, "Integrated", None, GV),
]
for c in ["Intel Core i5-8500 @ 3.00GHz", "Intel Core i5-10500 @ 3.10GHz", "Intel Core i3-8100B @ 3.60GHz",
          "Intel Core i5-8500T @ 2.10GHz", "Intel Core i5-8400T @ 1.70GHz", "Intel Core i5-10500T @ 2.30GHz",
          "Intel Core i5-10500H @ 2.50GHz"]:
    IGPU[c] = "Intel UHD Graphics 630"
for c in ["Intel Core i5-8350U @ 1.70GHz"]:
    IGPU[c] = "Intel UHD Graphics 620"
for c in ["Intel Core i5-1335U", "Intel Core i5-1155G7 @ 2.50GHz", "Intel Core i7-1260P", "Intel Core 5 120U"]:
    IGPU[c] = "Intel Iris Xe"     # Core 5 120U: same 80-EU Xe-LP graphics as the i5-1335U, reported as 'Intel(R) Graphics'
for c in ["Intel Core i5-11300H @ 3.10GHz", "Intel Core i7-14700HX", "Intel Core i7-13650HX", "Intel Core i7-14650HX", "Intel Core 7 240H"]:
    IGPU[c] = "Intel UHD Graphics (Xe, 11th–13th gen)"
IGPU.update({
    "Intel Core i5-8259U @ 2.30GHz": "Intel Iris Plus 655", "Intel Core i3-1000NG4 @ 1.10GHz": "Intel Iris Plus",
    "Intel Core i5-1035G7 @ 1.20GHz": "Intel Iris Plus", "Intel Core i5-1035G1 @ 1.00GHz": "Intel UHD Graphics (Xe, 11th–13th gen)",
    "Intel Celeron N4120 @ 1.10GHz": "Intel UHD Graphics 600", "Intel Core i5-12500": "Intel UHD Graphics 770",
    "Intel Core Ultra 5 125H": "Intel Arc Graphics (integrated)", "Intel Core Ultra 7 256V": "Intel Arc 140V GPU",
    "AMD Ryzen 3 7320U": "Radeon 610M", "AMD Ryzen 5 7430U": "Radeon Graphics (Ryzen 5 7430U)",
    "AMD Ryzen 5 PRO 4650U": "Radeon Graphics (Ryzen 5 PRO 4650U)", "AMD Ryzen 7 4700U": "Radeon Graphics (Ryzen 7 4700U)",
    "AMD Ryzen 7 7445HS": "Radeon 660M", "AMD Ryzen Z1 Extreme": "Radeon 780M",
    "Qualcomm Snapdragon X Elite - X1E-80-100": "Qualcomm Adreno X1-85 GPU",
})
CPU_ALIASES.update({"Apple M1 Pro 8 Core 3200 MHz": "m1 pro 8", "Apple A18 Pro": "a18 pro", "Apple M2 Max 12 Core 3680 MHz": "m2 max"})
GPU_ALIASES.update({"GeForce GTX 1650 (Mobile)": "gtx 1650 mobile", "GeForce GTX 1650 with Max-Q Design": "gtx 1650 max-q",
                    "GeForce RTX 2060 with Max-Q Design": "rtx 2060 max-q"})
IGPU.update({"AMD Ryzen 5 4500U": "Radeon Graphics (Ryzen 5 4500U)"})
for c in ["Intel N100", "Intel Core i3-N305", "Intel Core i7-11800H @ 2.30GHz"]:
    IGPU[c] = "Intel UHD Graphics (Xe, 11th–13th gen)"
# Jasper Lake (16 EU) reports the generic 'Intel(R) UHD Graphics' name; PassMark's generic entry is an average across
# Xe parts, so it overstates this chip – but it is far above every integrated-GPU minimum in the dataset, so verdicts are unaffected.
IGPU["Intel Celeron N4500 @ 1.10GHz"] = "Intel UHD Graphics (Xe, 11th–13th gen)"
