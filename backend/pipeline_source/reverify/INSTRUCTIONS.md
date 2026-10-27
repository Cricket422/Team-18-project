# Re-verification task: software hardware requirements

You are checking a batch of apps in a software-compatibility dataset against the vendors' CURRENT official requirements (today is 13 October 2026). Your input file lists, for each app, the dataset's current values for Windows, macOS and Linux. Find the real current requirements and report them in the exact JSON format below. Do NOT edit any file except your own output file.

## How to research
- Use WebSearch and WebFetch. The shell cannot reach most websites.
- Prefer the vendor's own system-requirements page (support/help/docs site, official store page). Record the exact URL you read.
- If the vendor page is unreadable (JS-only, age gate, blocked), try another vendor page: help-centre article, download page, release notes, Microsoft Store or Mac App Store listing. Fall back to a reputable third party that quotes the vendor only if nothing else works, and mark source_type accordingly.
- Steam store pages are often age-gated for automated fetches. Try `https://store.steampowered.com/api/appdetails?appids=<id>` (it returns JSON with pc_requirements / mac_requirements / linux_requirements). For games, the publisher's support site is also good.
- Spend a reasonable effort per app (a few fetches). If you can't verify an app, mark it "Unverifiable" rather than guessing. Never fill a figure from memory.

## What to record (per app, per OS)
For each of Windows, macOS and Linux:
- `availability`: "Native", "Browser" (only a web version), or "Not available".
- `os_versions`: the vendor's wording for supported OS versions, e.g. "Windows 10 (22H2) or 11", "macOS 14 or later", "Ubuntu 22.04+".
- `min_os_version`: a number only if the vendor states one: Windows 10 or 11; macOS major or major.minor (e.g. 14, 15.5, 10.15). If the vendor only says "three most recent macOS versions", use 15 (current versions are 15, 26 and 27) and say so in notes. Otherwise null.
- `mac_intel_supported`: true/false/null (macOS rows only).
- `min_cpu`, `rec_cpu`, `min_gpu`, `rec_gpu`: the vendor's wording (short), or null if not stated.
- `min_ram_gb`, `rec_ram_gb`, `min_storage_gb`, `rec_storage_gb`: numbers in GB (MB → GB, e.g. 512 MB = 0.5), or null if not stated.
- `min_vram_gb`, `rec_vram_gb`: ONLY if the vendor states a VRAM / GPU-memory figure. Do NOT infer it from a card name (e.g. "GTX 1060 6GB" alone is not a VRAM requirement). Otherwise null.
- `ssd_required`: true only if the vendor says an SSD is required; else null.
- `windows_arm_support` (Windows row only): "Native", "Emulated", "Not supported" or "Unknown", based on vendor statements or solid reports; null if you found nothing.
- `notes`: short; anything important that doesn't fit (e.g. "Intel Macs limited to v4.5", "requires TPM 2.0", "16 GB for 4K").

Use null for anything the vendor doesn't state. Null means "not stated", not "zero".

## Result per app
- `result`: "Confirmed" (dataset matches the vendor, allowing trivial differences), "Corrected" (you found differences), or "Unverifiable".
- `differences`: a short list of what's different from the dataset (empty if Confirmed).
- `source_url`, `source_type` ("vendor" | "store listing" | "third-party quoting vendor"), `source_date` if shown.

## Output
Write a single JSON array to your output file, one object per app, in this shape:
```text
{"app_id": 12, "app_name": "Example", "result": "Corrected", "differences": ["Windows min RAM 8 GB, not 4 GB"],
 "source_url": "https://...", "source_type": "vendor", "source_date": "2026-05",
 "os": {"Windows": {...fields above...}, "macOS": {...}, "Linux": {...}}}
```
Validate the file with `python3 -c "import json; json.load(open('<your file>'))"` before finishing. Write the file incrementally (e.g. after every few apps) so progress isn't lost.

Your final message should be brief: counts of Confirmed / Corrected / Unverifiable, the most significant corrections (one line each), and any apps you couldn't verify with the reason.
