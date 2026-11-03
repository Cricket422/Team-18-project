"""Machine specs used for the validation. Each entry: specs + citation.
Fields marked (derived) come from the CPU/GPU architecture rather than a per-machine spec sheet."""
import csv, os

M = []
def add(**k): M.append(k)

# cpu_name / gpu_name = vendor-style names a user would type; *_osname = what Windows/macOS typically reports
add(id="M01",brand="HP",model="HP Laptop 14-dq0033dx (Celeron N4020, 4 GB, 64 GB eMMC)",year=2020,form="laptop",
    os="Windows",os_ver=10.0,os_label="Windows 10 (S mode, as shipped)",arch="x86",
    cpu_name="Intel Celeron N4020",cpu_osname="Intel(R) Celeron(R) N4020 CPU @ 1.10GHz",cores=2,base_ghz=1.1,boost_ghz=2.8,
    gpu_name="Intel UHD Graphics 600",gpu_osname="Intel(R) UHD Graphics 600",dgpu=False,vram_gb=None,ram_gb=4,storage_gb=64,storage_type="eMMC",
    avx2=False,sse42=True,virt=True,dx=12,gl=4.4,vk13=None,metal=None,
    sources="https://support.hp.com/tw-zh/document/c07939684 (HP spec 4P8N0UA: N4020, 4 GB DDR4, 64 GB eMMC); Intel ARK N4020 https://www.intel.com/content/www/us/en/products/sku/197310/ (SSE4.2, no AVX listed, VT-x, UHD 600, DX12, OpenGL 4.4); OS: Quill listing 'Windows 10' https://Quill.com/hp-14-dq0010nr-14-laptop-intel-celeron-4gb-memory-64-gb-emmc-windows-10-47x74uaaba/cbs/55425743.html",
    notes="Windows 11 eligibility not confirmed at SKU level (Microsoft lists series 'Celeron N4000 Series'); tested as Windows 10.")
add(id="M02",brand="HP",model="HP Victus 15-fa0xxx (i5-12450H, RTX 3050 4 GB, 16 GB)",year=2022,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i5-12450H",cpu_osname="12th Gen Intel(R) Core(TM) i5-12450H",cores=8,base_ghz=2.0,boost_ghz=4.4,
    gpu_name="NVIDIA GeForce RTX 3050 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 3050 Laptop GPU",dgpu=True,vram_gb=4,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.net/HP-Victus-15-fa0054ns.770433.0.html (CPU/GPU/16 GB DDR4/Win 11; SSD capacity not on page, 512 GB assumed typical)",notes="")
add(id="M03",brand="HP",model="HP OmniBook X 14-fe0xxx (Snapdragon X Elite X1E-78-100, 16 GB, 1 TB)",year=2024,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home (Arm64)",arch="arm64",
    cpu_name="Qualcomm Snapdragon X Elite - X1E-78-100",cpu_osname="Snapdragon(R) X Elite - X1E78100 - Qualcomm(R) Oryon(TM) CPU",cores=12,base_ghz=3.4,boost_ghz=3.8,
    gpu_name="Qualcomm Adreno X1-85 GPU",gpu_osname="Qualcomm(R) Adreno(TM) X1-85 GPU",dgpu=False,vram_gb=None,ram_gb=16,storage_gb=1000,storage_type="NVMe SSD",
    avx2=None,sse42=None,virt=True,dx=12,gl=None,vk13=True,metal=None,
    sources="https://galaxus.nl/en/s1/product/hp-omnibook-x-14-fe0660ng-356cm-14-16gb-1tb-ssd-xelite-14-snapdragon-x-elite-x1e-78-100-16-gb-1000-g-46867306 (X1E-78-100, 16 GB, 1 TB); Virgin Megastore listing for Windows 11/Adreno https://www.virginmegastore.qa/electronics-accessories/computers-accessories/computers/laptop-computers/hp-omnibook-x-laptop---14-fe0001ne-snapdragon-x-elite-x1e-78-100-16gb-ram-1tb-ssd-qualcomm-adreno-gpu-14-inch-2-2k-windows-11-home---meteor-silver/p/1105725",
    notes="Windows on Arm. OpenGL support level on Adreno X1 not verified (set unknown).")
add(id="M04",brand="Apple",model="MacBook Air (Retina, 13-inch, 2018) i5-8210Y, 8 GB, 128 GB",year=2018,form="laptop",
    os="macOS",os_ver=14.0,os_label="macOS 14 Sonoma (maximum supported)",arch="x86",
    cpu_name="Intel Core i5-8210Y",cpu_osname="Intel Core i5-8210Y",cores=2,base_ghz=1.6,boost_ghz=3.6,
    gpu_name="Intel UHD Graphics 617",gpu_osname="Intel UHD Graphics 617",dgpu=False,vram_gb=None,ram_gb=8,storage_gb=128,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=None,gl=4.1,vk13=None,metal=True,
    sources="https://support.apple.com/kb/SP783 (i5 1.6 GHz dual-core, UHD 617, 8 GB, 128/256 GB); https://everymac.com/systems/apple/macbook-air/specs/macbook-air-core-i5-1.6-13-retina-display-late-2018-specs.html (i5-8210Y, max macOS 14 Sonoma, not Sequoia); https://support.apple.com/en-us/120282 (not on Sequoia list)",notes="macOS OpenGL tops out at 4.1.")
add(id="M05",brand="Apple",model="MacBook Pro 16-inch 2019 i7-9750H, Radeon Pro 5300M 4 GB, 16 GB, 512 GB",year=2019,form="laptop",
    os="macOS",os_ver=26.0,os_label="macOS 26 Tahoe (last release for Intel Macs)",arch="x86",
    cpu_name="Intel Core i7-9750H",cpu_osname="Intel Core i7-9750H",cores=6,base_ghz=2.6,boost_ghz=4.5,
    gpu_name="AMD Radeon Pro 5300M",gpu_osname="AMD Radeon Pro 5300M",dgpu=True,vram_gb=4,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=None,gl=4.1,vk13=None,metal=True,
    sources="https://support.apple.com/en-us/111932 (Apple tech specs); https://support.apple.com/en-us/122867 (Tahoe list includes it); https://9to5mac.com/2026/05/18/macos-27-will-drop-support-for-these-four-mac-models/ (macOS 27 drops it)",notes="")
add(id="M06",brand="Apple",model="MacBook Air 13-inch M1 2020 (8-core CPU, 7-core GPU, 8 GB, 256 GB)",year=2020,form="laptop",
    os="macOS",os_ver=26.0,os_label="macOS 26 Tahoe",arch="apple",
    cpu_name="Apple M1",cpu_osname="Apple M1",cores=8,base_ghz=3.2,boost_ghz=3.2,
    gpu_name="Apple M1 7-core GPU",gpu_osname="Apple M1",dgpu=False,vram_gb=None,ram_gb=8,storage_gb=256,storage_type="NVMe SSD",
    avx2=None,sse42=None,virt=True,dx=None,gl=4.1,vk13=None,metal=True,
    sources="https://support.apple.com/kb/SP825 (M1, 8-core CPU, 7/8-core GPU, 8/16 GB, 128 GB-2 TB); Tahoe list https://support.apple.com/en-us/122867",notes="Unified memory (no VRAM figure).")
add(id="M07",brand="Apple",model="MacBook Pro 14-inch 2024 M4 Pro (12-core CPU, 16-core GPU, 24 GB, 512 GB)",year=2024,form="laptop",
    os="macOS",os_ver=26.0,os_label="macOS 26 Tahoe",arch="apple",
    cpu_name="Apple M4 Pro 12 Core",cpu_osname="Apple M4 Pro",cores=12,base_ghz=4.5,boost_ghz=4.5,
    gpu_name="Apple M4 Pro 16-core GPU",gpu_osname="Apple M4 Pro",dgpu=False,vram_gb=None,ram_gb=24,storage_gb=512,storage_type="NVMe SSD",
    avx2=None,sse42=None,virt=True,dx=None,gl=4.1,vk13=None,metal=True,
    sources="https://support.apple.com/en-gu/121553 (M4 Pro 12/14-core, 16/20-core GPU, 24 GB base, 512 GB base)",notes="Unified memory.")
add(id="M08",brand="Dell",model="Inspiron 15 3511 (i3-1115G4, 8 GB, 256 GB)",year=2021,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i3-1115G4",cpu_osname="11th Gen Intel(R) Core(TM) i3-1115G4 @ 3.00GHz",cores=2,base_ghz=3.0,boost_ghz=4.1,
    gpu_name="Intel UHD Graphics (Tiger Lake 48EU)",gpu_osname="Intel(R) UHD Graphics",dgpu=False,vram_gb=None,ram_gb=8,storage_gb=256,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.91mobiles.com/dell-3511-d560658win9bd-core-i3-11th-gen-8-gb-256-gb-windows-11-laptop-price-in-india-151604 (i3-1115G4 up to 4.1 GHz, 8 GB DDR4, 256 GB SSD, Win 11)",notes="")
add(id="M09",brand="Dell",model="XPS 15 9530 (i7-13700H, RTX 4060 8 GB, 16 GB)",year=2023,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i7-13700H",cpu_osname="13th Gen Intel(R) Core(TM) i7-13700H",cores=14,base_ghz=2.4,boost_ghz=5.0,
    gpu_name="NVIDIA GeForce RTX 4060 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 4060 Laptop GPU",dgpu=True,vram_gb=8,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.net/Dell-XPS-15-9530-RTX-4060.739127.0.html (i7-13700H, RTX 4060 8 GB, 16 GB DDR5, Win 11; SSD capacity not on page, 512 GB assumed)",notes="")
add(id="M10",brand="Dell",model="Inspiron Desktop 3910 (i5-12400, 16 GB, 512 GB, integrated graphics)",year=2022,form="desktop",
    os="Windows",os_ver=11.0,os_label="Windows 11",arch="x86",
    cpu_name="Intel Core i5-12400",cpu_osname="12th Gen Intel(R) Core(TM) i5-12400",cores=6,base_ghz=2.5,boost_ghz=4.4,
    gpu_name="Intel UHD Graphics 730",gpu_osname="Intel(R) UHD Graphics 730",dgpu=False,vram_gb=None,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://globallinker.com/products/dell-inspiron-3910-i5-12400-16gb-ddr4-512gb-ssd-win-11-office-h-s-2021-integrated-none-wired-keyboard-mouse-1-year-onsite-hardware-service-na-d262192win8-7779581 (i5-12400, 16 GB, 512 GB NVMe, integrated, Win 11)",notes="UHD 730 inferred as the i5-12400 iGPU (not named on the reseller page).")
add(id="M11",brand="Lenovo",model="IdeaPad Slim 3 15AMN8 (Ryzen 5 7520U, 8 GB, 512 GB)",year=2023,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="AMD Ryzen 5 7520U",cpu_osname="AMD Ryzen 5 7520U with Radeon Graphics",cores=4,base_ghz=2.8,boost_ghz=4.3,
    gpu_name="AMD Radeon 610M",gpu_osname="AMD Radeon(TM) Graphics",dgpu=False,vram_gb=None,ram_gb=8,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.91mobiles.com/lenovo-15amn8-82xq008uin-amd-quad-core-ryzen-5-8-gb-512-gb-windows-11-laptop-price-in-india-166549 (Ryzen 5 7520U 4c up to 4.3 GHz, Radeon 610M, 8 GB LPDDR5, 512 GB, Win 11)",notes="")
add(id="M12",brand="Lenovo",model="Legion 5 15ACH6H (Ryzen 7 5800H, RTX 3060 6 GB, 16 GB)",year=2021,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11",arch="x86",
    cpu_name="AMD Ryzen 7 5800H",cpu_osname="AMD Ryzen 7 5800H with Radeon Graphics",cores=8,base_ghz=3.2,boost_ghz=4.4,
    gpu_name="NVIDIA GeForce RTX 3060 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 3060 Laptop GPU",dgpu=True,vram_gb=6,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.net/Lenovo-Legion-5-15ACH6H-5800H-3060.567013.0.html (5800H, RTX 3060 Laptop 6 GB, 16 GB DDR4-3200, 512 GB)",notes="")
add(id="M13",brand="Lenovo",model="ThinkPad T480 (i5-8250U, 8 GB, 256 GB)",year=2018,form="laptop",
    os="Windows",os_ver=10.0,os_label="Windows 10 Pro (as shipped)",arch="x86",
    cpu_name="Intel Core i5-8250U",cpu_osname="Intel(R) Core(TM) i5-8250U CPU @ 1.60GHz",cores=4,base_ghz=1.6,boost_ghz=3.4,
    gpu_name="Intel UHD Graphics 620",gpu_osname="Intel(R) UHD Graphics 620",dgpu=False,vram_gb=None,ram_gb=8,storage_gb=256,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=None,metal=None,
    sources="https://www.notebookcheck.com/Lenovo-Thinkpad-T480-20L50000SP.319638.0.html (20L50000SP: i5-8250U, UHD 620, 8 GB, 256 GB SSD, Windows 10 Pro)",notes="Eligible for Windows 11 (8th-gen) but tested on shipped Windows 10.")
add(id="M14",brand="Acer",model="Aspire 3 A315-35 (Celeron N4500, 4 GB, 128 GB)",year=2021,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home in S mode",arch="x86",
    cpu_name="Intel Celeron N4500",cpu_osname="Intel(R) Celeron(R) N4500 @ 1.10GHz",cores=2,base_ghz=1.1,boost_ghz=2.8,
    gpu_name="Intel UHD Graphics (Jasper Lake 16EU)",gpu_osname="Intel(R) UHD Graphics",dgpu=False,vram_gb=None,ram_gb=4,storage_gb=128,storage_type="NVMe SSD",
    avx2=False,sse42=True,virt=True,dx=12,gl=4.5,vk13=None,metal=None,
    sources="https://shop.sumillion.com/acer-aspire-3-a315-35-15-6-hd-n4500-4gb-128gb-notebook-nx-a6lek-00p.html (N4500, 4 GB, 128 GB NVMe, Win 11 S mode); ISA from Intel ARK Jasper Lake sibling N5105 https://www.intel.com/content/www/us/en/products/sku/212328/ (SSE4.2, no AVX2, VT-x, OpenGL 4.5, DX12)",notes="S mode only runs Microsoft Store apps until switched out (not captured by the dataset). ISA taken from the N5105 ARK page (same Jasper Lake family); N4500 page itself not fetched.")
add(id="M15",brand="Acer",model="Nitro V 15 ANV15-51 (i5-13420H, RTX 4050 6 GB, 16 GB)",year=2023,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i5-13420H",cpu_osname="13th Gen Intel(R) Core(TM) i5-13420H",cores=8,base_ghz=2.1,boost_ghz=4.6,
    gpu_name="NVIDIA GeForce RTX 4050 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 4050 Laptop GPU",dgpu=True,vram_gb=6,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.com/Acer-Nitro-V-15-ANV15-51.777833.0.html (i5-13420H, RTX 4050 6 GB, 16 GB DDR5, Win 11; 512 GB SSD per a sister-config review)",notes="")
add(id="M16",brand="Acer",model="Predator Orion 3000 PO3-640 (i5-12400F, RTX 3060 12 GB, 16 GB)",year=2021,form="desktop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i5-12400F",cpu_osname="12th Gen Intel(R) Core(TM) i5-12400F",cores=6,base_ghz=2.5,boost_ghz=4.4,
    gpu_name="NVIDIA GeForce RTX 3060",gpu_osname="NVIDIA GeForce RTX 3060",dgpu=True,vram_gb=12,ram_gb=16,storage_gb=256,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.acer.com/gb-en/predator/desktops-and-all-in-ones/predator-orion/orion-3000/pdp/DG.E2WEK.006 (spec table: i5-12400F, RTX 3060 up to 12 GB, 16 GB, 256 GB SSD + 1 TB HDD; marketing text on the same page contradicts this)",notes="256 GB SSD + 1 TB HDD; SSD size used for storage checks.")
add(id="M17",brand="Samsung",model="Galaxy Book4 Pro 14 NP940XGK (Core Ultra 7 155H, 16 GB, 512 GB)",year=2024,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core Ultra 7 155H",cpu_osname="Intel(R) Core(TM) Ultra 7 155H",cores=16,base_ghz=1.4,boost_ghz=4.8,
    gpu_name="Intel Arc Graphics",gpu_osname="Intel(R) Arc(TM) Graphics",dgpu=False,vram_gb=None,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.bhphotovideo.com/c/product/1811818-REG/samsung_np940xgk_kg1us_galaxy_book4_pro_14.html (Ultra 7 155H, Arc graphics, 16 GB, 512 GB, Win 11 Home)",notes="")
add(id="M18",brand="Samsung",model="Galaxy Book2 15.6 NP550XED (i5-1235U, 8 GB, 256 GB)",year=2022,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i5-1235U",cpu_osname="12th Gen Intel(R) Core(TM) i5-1235U",cores=10,base_ghz=1.3,boost_ghz=4.4,
    gpu_name="Intel Iris Xe Graphics",gpu_osname="Intel(R) Iris(R) Xe Graphics",dgpu=False,vram_gb=None,ram_gb=8,storage_gb=256,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.net/Samsung-Galaxy-Book2-15-i5-1235U.684955.0.html (i5-1235U, Iris Xe G7 80EU, Win 11; the reviewed unit was 16 GB/512 GB, retail NP550XED-KF2BR listed as 8 GB/256 GB at https://www.kabum.com.br/produto/520072/)",notes="8 GB/256 GB retail config used; Notebookcheck's unit had 16 GB/512 GB.")
add(id="M19",brand="Microsoft",model="Surface Laptop 7 13.8-inch (Snapdragon X Plus X1P-64-100, 16 GB, 512 GB)",year=2024,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 (Arm64)",arch="arm64",
    cpu_name="Qualcomm Snapdragon X Plus - X1P-64-100",cpu_osname="Snapdragon(R) X Plus - X1P64100 - Qualcomm(R) Oryon(TM) CPU",cores=10,base_ghz=3.4,boost_ghz=3.4,
    gpu_name="Qualcomm Adreno X1-85 GPU",gpu_osname="Qualcomm(R) Adreno(TM) X1-85 GPU",dgpu=False,vram_gb=None,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=None,sse42=None,virt=True,dx=12,gl=None,vk13=True,metal=None,
    sources="https://www.cdw.com/product/sur-lt7-13in-x1p-64-100-16-512-w11-p/7941190 (X1P-64-100 up to 3.6 GHz, Adreno, 16 GB LPDDR5X, 512 GB, Win 11 Pro)",notes="Windows on Arm; GPU name for the X1P-64-100 assumed to be Adreno X1-85 for lookup (not verified).")
add(id="M20",brand="Microsoft",model="Surface Pro 7 (i5-1035G4, 8 GB, 128 GB)",year=2019,form="laptop",
    os="Windows",os_ver=10.0,os_label="Windows 10 Home (as shipped)",arch="x86",
    cpu_name="Intel Core i5-1035G4",cpu_osname="10th Gen Intel(R) Core(TM) i5-1035G4",cores=4,base_ghz=1.1,boost_ghz=3.7,
    gpu_name="Intel Iris Plus Graphics G4",gpu_osname="Intel(R) Iris(R) Plus Graphics",dgpu=False,vram_gb=None,ram_gb=8,storage_gb=128,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=None,metal=None,
    sources="https://galaxus.fr/en/s1/product/microsoft-surface-pro-7-1230-intel-core-i5-1035g4-8-gb-128-gb-notebooks-11826160 (i5-1035G4, 8 GB, 128 GB, Windows 10 Home)",notes="Eligible for Windows 11; tested on shipped Windows 10. Base clock from Intel spec (1.1 GHz), not on that page.")
add(id="M21",brand="Microsoft",model="Surface Laptop Studio 2 (i7-13700H, RTX 4060 8 GB, 32 GB, 1 TB)",year=2023,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i7-13700H",cpu_osname="13th Gen Intel(R) Core(TM) i7-13700H",cores=14,base_ghz=2.4,boost_ghz=5.0,
    gpu_name="NVIDIA GeForce RTX 4060 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 4060 Laptop GPU",dgpu=True,vram_gb=8,ram_gb=32,storage_gb=1000,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://en.wikipedia.org/wiki/Surface_Laptop_Studio_2 (i7-13700H, RTX 4050/4060 options, up to 64 GB); https://windowscentral.com/hardware/surface/surface-laptop-studio-2-arrives-with-powerful-intel-13th-gen-chips-nvidia-rtx-4060-graphics-and-ai-capabilities; B&H z1i-00001 32 GB/1 TB https://www.bhphotovideo.com/c/product/1781711-REG/microsoft_z1i_00001_surface_pro_an_4.html",notes="8 GB VRAM for the 4060 is the standard RTX 4060 Laptop spec, not stated on the Wikipedia page.")
add(id="M22",brand="LG",model="gram 16 16Z90P (i7-1165G7, 16 GB, 1 TB)",year=2021,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home (shipped with Windows 10)",arch="x86",
    cpu_name="Intel Core i7-1165G7",cpu_osname="11th Gen Intel(R) Core(TM) i7-1165G7 @ 2.80GHz",cores=4,base_ghz=2.8,boost_ghz=4.7,
    gpu_name="Intel Iris Xe Graphics",gpu_osname="Intel(R) Iris(R) Xe Graphics",dgpu=False,vram_gb=None,ram_gb=16,storage_gb=1000,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://notebookcheck-cn.com/LG-Gram-16-2021.565437.0.html (i7-1165G7, Iris Xe 96EU, 16 GB LPDDR4X, 1 TB SSD in the reviewed unit, Windows 10 Home as shipped)",notes="Tested as upgraded to Windows 11 (eligible: 11th-gen).")
add(id="M23",brand="LG",model="gram Pro 16 16Z90SP (Core Ultra 7 155H, RTX 3050 4 GB, 32 GB, 1 TB)",year=2024,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core Ultra 7 155H",cpu_osname="Intel(R) Core(TM) Ultra 7 155H",cores=16,base_ghz=1.4,boost_ghz=4.8,
    gpu_name="NVIDIA GeForce RTX 3050 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 3050 Laptop GPU",dgpu=True,vram_gb=4,ram_gb=32,storage_gb=1000,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.net/LG-gram-Pro-16Z90SP.824935.0.html (Ultra 7 155H, RTX 3050 Laptop 4 GB, 32 GB DDR5, 1 TB, Win 11 Home)",notes="")
add(id="M24",brand="Alienware",model="Aurora R16 (i7-14700KF, RTX 4070 12 GB, 32 GB DDR5, 1 TB)",year=2023,form="desktop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i7-14700KF",cpu_osname="14th Gen Intel(R) Core(TM) i7-14700KF",cores=20,base_ghz=3.4,boost_ghz=5.6,
    gpu_name="NVIDIA GeForce RTX 4070",gpu_osname="NVIDIA GeForce RTX 4070",dgpu=True,vram_gb=12,ram_gb=32,storage_gb=1000,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://tomshardware.com/news/alienware-aurora-r16-14th-gen-intel-nvidia-rtx-4090 (14700KF/14900KF; RTX 4070 or 4090; 32 GB DDR5; 1 TB reviewed config; launched 17 Oct 2023 for the 14th-gen refresh); https://www.bestbuy.com/product/alienware-aurora-r16-gaming-desktop-intel-core-i7-14700kf-32gb-memory-nvidia-geforce-rtx-4070-super-1tb-ssd-black/J3K4L6XL8F (4070 SUPER variant)",notes="Plain RTX 4070 per Tom's Hardware launch config.")
add(id="M25",brand="Alienware",model="m18 R2 (i9-14900HX, RTX 4090 Laptop 16 GB, 32 GB, 2 TB)",year=2024,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i9-14900HX",cpu_osname="14th Gen Intel(R) Core(TM) i9-14900HX",cores=24,base_ghz=2.2,boost_ghz=5.8,
    gpu_name="NVIDIA GeForce RTX 4090 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 4090 Laptop GPU",dgpu=True,vram_gb=16,ram_gb=32,storage_gb=2000,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.net/Alienware-m18-R2.821562.0.html (i9-14900HX, RTX 4090 Laptop 16 GB, 32 GB DDR5-5600, 2 TB, Win 11 Home)",notes="")
add(id="M26",brand="Alienware",model="x14 R2 (i7-13620H, RTX 4050 6 GB, 16 GB)",year=2023,form="laptop",
    os="Windows",os_ver=11.0,os_label="Windows 11 Home",arch="x86",
    cpu_name="Intel Core i7-13620H",cpu_osname="13th Gen Intel(R) Core(TM) i7-13620H",cores=10,base_ghz=2.4,boost_ghz=4.9,
    gpu_name="NVIDIA GeForce RTX 4050 Laptop GPU",gpu_osname="NVIDIA GeForce RTX 4050 Laptop GPU",dgpu=True,vram_gb=6,ram_gb=16,storage_gb=512,storage_type="NVMe SSD",
    avx2=True,sse42=True,virt=True,dx=12,gl=4.6,vk13=True,metal=None,
    sources="https://www.notebookcheck.net/Alienware-x14-R2-2023.713827.0.html (i7-13620H, RTX 4050 Laptop 6 GB, 16 GB DDR5-4800, up to 4 TB; 512 GB assumed)",notes="Storage size assumed.")

if __name__=="__main__":
    keys=list(M[0].keys())
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'machines.csv'), 'w', newline='', encoding='utf-8') as f:
        w=csv.DictWriter(f,fieldnames=keys); w.writeheader(); [w.writerow(m) for m in M]
    print(len(M))
