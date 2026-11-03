"""Normalise a CPU/GPU name so it can be looked up in cpu_benchmarks / gpu_benchmarks (match_key + aliases).

Works on the names PassMark uses and on the names operating systems report, e.g.
  'Intel(R) Core(TM) i5-3450 CPU @ 3.10GHz'   -> 'i5-3450'
  'AMD Ryzen 5 3600 6-Core Processor'         -> 'ryzen 5 3600'
  '13th Gen Intel(R) Core(TM) i5-13420H'      -> 'i5-13420h'
  'NVIDIA GeForce GTX 1060 6GB'               -> 'gtx 1060 6gb'   (listed as an alias)
  'AMD Radeon RX 580 Series'                  -> 'rx 580'
  'Intel(R) UHD Graphics 630'                 -> 'uhd 630'
  'AMD Ryzen 7 5800H with Radeon Graphics'    -> 'ryzen 7 5800h'
  'Snapdragon(R) X Elite - X1E78100 - Qualcomm(R) Oryon(TM) CPU' -> 'snapdragon x1e78100'

A blank key (e.g. 'AMD Radeon(TM) Graphics') or the bare key 'uhd' ('Intel(R) UHD Graphics') means the
name alone can't identify the GPU: use the CPU's integrated_gpu column in cpu_benchmarks instead.
"""
import re

def match_key(name: str) -> str:
    s = name.lower()
    s = re.sub(r"\((r|tm)\)", "", s)                     # (R), (TM)
    s = re.sub(r"^\d+(st|nd|rd|th) gen\s+", "", s)       # '13th Gen ...'
    s = re.sub(r"@.*", "", s)                            # '@ 3.10GHz'
    s = re.sub(r"\d+\s*mhz", "", s)
    s = re.sub(r"\s+w(ith|/)\s+radeon.*$", "", s)       # 'Ryzen 7 5800H with Radeon Graphics'
    m = re.search(r"\bx(1[ep]?)-?(\d{2})-?(\d{3})\b", s) if "snapdragon" in s else None
    if m:                                                # Snapdragon: keep only the model code
        return "snapdragon x" + m.group(1) + m.group(2) + m.group(3)
    s = re.sub(r"\b\d+-core processor\b", " ", s)        # AMD '6-Core Processor'
    s = re.sub(r"\b(cpu|processor|series)\b", " ", s)
    s = re.sub(r"\b(intel|amd|qualcomm|nvidia|apple|geforce|radeon|apu|graphics|gpu)\b", " ", s)
    s = re.sub(r"\b(eight|six|quad|triple)-core\b", " ", s)
    s = re.sub(r"\bcore(?!2)\b", " ", s)                 # 'Core i5' -> 'i5' (keeps 'Core2')
    return re.sub(r"\s+", " ", s).strip(" -")


def lookup(name: str, table: dict, aliases: dict):
    """table: match_key -> score; aliases: alias -> score. Tries the key, then without a trailing '<n>gb'."""
    k = match_key(name)
    if k in ("", "uhd"):          # generic integrated-GPU names: resolve via the CPU instead
        return None
    for cand in (k, re.sub(r"\s+\d+gb$", "", k)):
        if cand in table:
            return table[cand]
        if cand in aliases:
            return aliases[cand]
    return None


if __name__ == "__main__":
    for n in ["Intel(R) Core(TM) i5-3450 CPU @ 3.10GHz", "AMD Ryzen 5 3600 6-Core Processor",
              "13th Gen Intel(R) Core(TM) i5-13420H", "NVIDIA GeForce GTX 1060 6GB",
              "AMD Radeon RX 580 Series", "Intel(R) UHD Graphics 630", "Apple M2",
              "AMD Ryzen 7 5800H with Radeon Graphics", "Snapdragon(R) X Elite - X1E78100 - Qualcomm(R) Oryon(TM) CPU",
              "Qualcomm Snapdragon X Plus - X1P-64-100", "AMD Radeon(TM) Graphics", "NVIDIA GeForce RTX 3050 Laptop GPU",
              "Intel(R) Arc(TM) Graphics", "AMD Radeon Pro 5300M"]:
        print(f"{n!r:45} -> {match_key(n)!r}")
