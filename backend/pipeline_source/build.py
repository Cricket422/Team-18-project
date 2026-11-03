from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter
from openpyxl.worksheet.table import Table, TableStyleInfo

NP = "Not published"
V = "Checked Oct 2026 – vendor page"
V2 = "Checked Oct 2026 – source quoting vendor"
K = "Vendor spec, not re-checked – verify"
W = "Web app – browser only"
B = "Built into the OS"

# (name, category, type, os, minCPU, minRAM, minGPU, minDisk, recCPU, recRAM, recGPU, recDisk, notes, source, status)
rows = [
# Browsers
("Google Chrome","Browser","Desktop app","Windows 10+, macOS 12+, Linux 64-bit","x86-64 with SSE3 (Pentium 4 / Athlon 64 or newer)",NP,NP,NP,NP,NP,NP,NP,"8 GB+ RAM is comfortable for heavy tab use.","https://support.google.com/chrome/a/answer/7100626",K),
("Microsoft Edge","Browser","Desktop app","Windows 10/11, recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Pre-installed on Windows.","https://www.microsoft.com/edge",K),
("Mozilla Firefox","Browser","Desktop app","Windows 10+, macOS 10.15+, Linux","Pentium 4 or newer with SSE2","2 GB (64-bit)",NP,"200 MB",NP,NP,NP,NP,"","https://www.mozilla.org/firefox/system-requirements/",K),
("Safari","Browser","Desktop app","macOS only","Any Mac running a supported macOS",NP,NP,NP,NP,NP,NP,NP,"Bundled with macOS; version tied to macOS version.","https://www.apple.com/safari/",B),
("Opera","Browser","Desktop app","Windows 10+, macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"","https://www.opera.com",K),
("Brave","Browser","Desktop app","Windows 10+, macOS 12+, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Chromium-based; similar needs to Chrome.","https://brave.com",K),
# Office
("Microsoft Word","Office","Desktop app","Windows 11 (Win 10 security updates only); 3 most recent macOS","1.6 GHz, 2-core","4 GB (64-bit)","DirectX 9+ (Win); none (Mac)","4 GB (Win) / 10 GB (Mac)",NP,NP,NP,NP,"Same requirements apply to all Microsoft 365 apps. 1280×768 display.","https://support.microsoft.com/en-us/office/system-requirements/system-requirements-for-microsoft-365-for-business-education-and-government-use",V),
("Microsoft Excel","Office","Desktop app","Windows 11; 3 most recent macOS","1.6 GHz, 2-core","4 GB (64-bit)","DirectX 9+ (Win)","4 GB (Win) / 10 GB (Mac)",NP,NP,NP,NP,"Very large workbooks benefit from 16 GB+ RAM and 64-bit Office.","https://support.microsoft.com/en-us/office/system-requirements/system-requirements-for-microsoft-365-for-business-education-and-government-use",V),
("Microsoft PowerPoint","Office","Desktop app","Windows 11; 3 most recent macOS","1.6 GHz, 2-core","4 GB (64-bit)","DirectX 9+ (Win)","4 GB (Win) / 10 GB (Mac)",NP,NP,NP,NP,"","https://support.microsoft.com/en-us/office/system-requirements/system-requirements-for-microsoft-365-for-business-education-and-government-use",V),
("Microsoft Outlook","Office","Desktop app","Windows 11; 3 most recent macOS","1.6 GHz, 2-core","4 GB (64-bit)","DirectX 9+ (Win)","4 GB (Win) / 10 GB (Mac)",NP,NP,NP,NP,"Some features need Microsoft Edge WebView2.","https://support.microsoft.com/en-us/office/system-requirements/system-requirements-for-microsoft-365-for-business-education-and-government-use",V),
("Microsoft OneNote","Office","Desktop app","Windows 11; 3 most recent macOS","1.6 GHz, 2-core","4 GB (64-bit)","DirectX 9+ (Win)","4 GB (Win) / 10 GB (Mac)",NP,NP,NP,NP,"","https://support.microsoft.com/en-us/office/system-requirements/system-requirements-for-microsoft-365-for-business-education-and-government-use",V),
("Google Docs","Office","Web app","Any OS with a current browser","Any device running a current browser",NP,NP,"None",NP,NP,NP,NP,"Current Chrome, Firefox, Edge or Safari.","https://support.google.com/docs/answer/2375082",W),
("Google Sheets","Office","Web app","Any OS with a current browser","Any device running a current browser",NP,NP,"None",NP,NP,NP,NP,"Large sheets run better with more RAM.","https://support.google.com/docs/answer/2375082",W),
("Google Slides","Office","Web app","Any OS with a current browser","Any device running a current browser",NP,NP,"None",NP,NP,NP,NP,"","https://support.google.com/docs/answer/2375082",W),
("LibreOffice","Office","Desktop app","Windows 10+, macOS 11+, Linux","x86-64 or Apple silicon","256 MB",NP,"1.5 GB",NP,"512 MB",NP,NP,"Free and open source.","https://www.libreoffice.org/get-help/system-requirements/",K),
("Apple iWork (Pages, Numbers, Keynote)","Office","Desktop app","Recent macOS (see App Store listing)","Any Mac on a supported macOS",NP,NP,NP,NP,NP,NP,NP,"Free on the Mac App Store.","https://www.apple.com/iwork/",K),
("Notion","Productivity","Desktop + web","Windows 10+, recent macOS, browser",NP,NP,NP,NP,NP,NP,NP,NP,"Also runs fully in a browser.","https://www.notion.com/desktop",K),
("Evernote","Productivity","Desktop + web","Windows 10+, recent macOS, browser",NP,NP,NP,NP,NP,NP,NP,NP,"","https://evernote.com/download",K),
("Adobe Acrobat Reader","Productivity","Desktop app","Windows 10/11, recent macOS","1.5 GHz or faster","2 GB",NP,"~1 GB",NP,NP,NP,NP,"1024×768 display.","https://helpx.adobe.com/reader/system-requirements.html",K),
("Grammarly","Productivity","Desktop + browser extension","Windows 10+, recent macOS",NP,NP,NP,NP,NP,NP,NP,NP,"Lightweight.","https://www.grammarly.com/desktop",K),
# Communication
("Zoom","Communication","Desktop app","Windows 10+, recent macOS, Linux","Single-core 1 GHz",NP,NP,NP,"Dual-core 2 GHz+ (Intel i3/i5/i7 or AMD equivalent)","4 GB",NP,NP,"Virtual backgrounds and HD video need a newer CPU.","https://support.zoom.com/hc/en/article?id=zm_kb&sysparm_article=KB0060748",K),
("Microsoft Teams","Communication","Desktop app","Windows 10/11, recent macOS","1.1 GHz, 2-core","4 GB",NP,"3 GB",NP,"8 GB+ (practical)",NP,NP,"Video calls and background effects benefit from a quad-core CPU.","https://learn.microsoft.com/en-us/microsoftteams/hardware-requirements-for-the-teams-app",K),
("Slack","Communication","Desktop + web","Windows 10+, recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Also runs in a browser.","https://slack.com/help/articles/115002037526",K),
("Discord","Communication","Desktop + web","Windows 10+, recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Also runs in a browser.","https://support.discord.com",K),
("WhatsApp Desktop","Communication","Desktop app","Windows 10+, macOS 11+",NP,NP,NP,NP,NP,NP,NP,NP,"Needs a linked phone.","https://www.whatsapp.com/download",K),
("Telegram Desktop","Communication","Desktop app","Windows, macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Very lightweight.","https://desktop.telegram.org",K),
("Google Meet","Communication","Web app","Any OS with a current browser","Recent multi-core CPU",NP,NP,"None",NP,NP,NP,NP,"Current Chrome, Firefox, Edge or Safari.","https://support.google.com/meet/answer/7317473",W),
("Mozilla Thunderbird","Communication","Desktop app","Windows 10+, macOS 10.15+, Linux","Pentium 4 or newer with SSE2","2 GB (64-bit)",NP,"200 MB",NP,NP,NP,NP,"","https://www.thunderbird.net/system-requirements/",K),
("Signal Desktop","Communication","Desktop app","Windows 10+ (64-bit), recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Needs a linked phone.","https://signal.org/download/",K),
("Cisco Webex","Communication","Desktop app","Windows 10/11, recent macOS",NP,"4 GB",NP,NP,NP,"8 GB",NP,NP,"","https://help.webex.com",K),
# Cloud storage
("Microsoft OneDrive","Cloud storage","Desktop app","Windows 10/11 (built in), recent macOS",NP,NP,NP,"Space for synced files",NP,NP,NP,NP,"Pre-installed on Windows.","https://support.microsoft.com/onedrive",B),
("Google Drive for desktop","Cloud storage","Desktop app","Windows 10+, recent macOS",NP,NP,NP,"Space for synced/cached files",NP,NP,NP,NP,"","https://support.google.com/drive/answer/10838124",K),
("Dropbox","Cloud storage","Desktop app","Windows 10+, recent macOS, Linux",NP,NP,NP,"Space for synced files",NP,NP,NP,NP,"","https://help.dropbox.com/installs/system-requirements",K),
("iCloud","Cloud storage","Desktop app","Built into macOS; Windows 10/11 app",NP,NP,NP,"Space for synced files",NP,NP,NP,NP,"","https://support.apple.com/icloud",K),
# AI
("ChatGPT","AI assistant","Desktop + web","Windows 10/11, macOS (Apple silicon), browser",NP,NP,NP,NP,NP,NP,NP,NP,"Runs in the cloud; local hardware barely matters.","https://openai.com/chatgpt/download/",K),
("Claude","AI assistant","Desktop + web","Windows, macOS, browser",NP,NP,NP,NP,NP,NP,NP,NP,"Runs in the cloud; local hardware barely matters.","https://claude.ai/download",K),
("Microsoft Copilot","AI assistant","Desktop + web","Windows 10/11, macOS, browser",NP,NP,NP,NP,NP,NP,NP,NP,"Copilot+ PC on-device features need an NPU (40+ TOPS) and 16 GB RAM.","https://www.microsoft.com/copilot",K),
("Google Gemini","AI assistant","Web app","Any OS with a current browser","Any device running a current browser",NP,NP,"None",NP,NP,NP,NP,"","https://gemini.google.com",W),
("Perplexity","AI assistant","Desktop + web","Windows, macOS, browser",NP,NP,NP,NP,NP,NP,NP,NP,"","https://www.perplexity.ai",K),
# Media
("Spotify","Media","Desktop app","Windows 10+, recent macOS",NP,NP,NP,"~250 MB + cache",NP,NP,NP,NP,"","https://support.spotify.com",K),
("VLC Media Player","Media","Desktop app","Windows, macOS, Linux","Almost any CPU from the last 15 years",NP,NP,"~150 MB",NP,NP,NP,NP,"4K/HDR playback benefits from GPU hardware decoding.","https://www.videolan.org/vlc/",K),
("Apple Music / iTunes","Media","Desktop app","Built into macOS; Windows 10/11 app",NP,NP,NP,NP,NP,NP,NP,NP,"","https://support.apple.com/music",K),
("Netflix","Media","Desktop + web","Windows 10/11 app, browser",NP,NP,NP,NP,NP,NP,NP,NP,"4K needs HDCP 2.2 display and a supported browser/app.","https://help.netflix.com/node/23742",K),
("Windows Media Player","Media","Desktop app","Windows only (built in)",NP,NP,NP,NP,NP,NP,NP,NP,"","https://support.microsoft.com",B),
("Audacity","Media","Desktop app","Windows 10/11, recent macOS, Linux","2 GHz","4 GB",NP,NP,NP,"8 GB",NP,NP,"","https://support.audacityteam.org/basics/downloading-and-installing-audacity",K),
("OBS Studio","Media","Desktop app","Windows 10/11 (64-bit), recent macOS, Linux","Multi-core 64-bit CPU",NP,"DirectX 11-capable GPU",NP,NP,NP,"GPU with hardware encoder (NVENC, AMF, Quick Sync)",NP,"Streaming/recording load depends heavily on resolution and encoder.","https://obsproject.com/download",K),
("HandBrake","Media","Desktop app","Windows 10+, macOS, Linux (64-bit)","Intel Core i3 / AMD equivalent or newer","Free: 512 MB (SD) / 1.5 GB (HD)",NP,"~100 MB + output space",NP,"4 GB+ free (4K)",NP,NP,"Encoding is CPU-heavy; hardware encoders speed it up.","https://handbrake.fr/docs/en/latest/technical/system-requirements.html",K),
# Creative
("Adobe Photoshop","Creative","Desktop app","Windows 10/11 (64-bit); recent macOS","Multicore Intel/AMD with AVX2 + SSE4.2, or Arm","8 GB","DirectX 12 / Metal, 1.5 GB VRAM","20 GB",NP,"16 GB+","4 GB VRAM (4K displays+)","100 GB","Figures from Adobe's v25.x page; current-version page lists the same RAM. Display 1280×800 min, 1920×1080 rec.","https://helpx.adobe.com/photoshop/system-requirements.html",V2),
("Adobe Illustrator","Creative","Desktop app","Windows 10/11 (64-bit); recent macOS","Multicore Intel/AMD with 64-bit support, or Arm","8 GB","DirectX 12, 1 GB VRAM","3 GB",NP,"16 GB","4 GB VRAM","SSD","","https://helpx.adobe.com/illustrator/system-requirements.html",K),
("Adobe Premiere Pro","Creative","Desktop app","Windows 11 v24H2; recent macOS","Intel 6th gen / AMD Ryzen 1000 or newer, AVX2","8 GB","2 GB VRAM","8 GB + media drive","Intel 11th gen (Quick Sync) / Ryzen 3000 or newer","16 GB (HD) / 32 GB+ (4K)","4 GB (HD) / 6 GB+ (4K) VRAM","Fast SSD + separate media drive","Minimum is for HD editing. RAM/GPU figures from Adobe's 24.x page; CPU/OS from current page.","https://helpx.adobe.com/premiere-pro/system-requirements.html",V),
("Adobe After Effects","Creative","Desktop app","Windows 11 v24H2; recent macOS (Apple silicon or Intel + AMD GPU)","Intel 6th gen / AMD Ryzen 1000 or newer, AVX2 (or Snapdragon X)","16 GB","4 GB VRAM (NVIDIA Maxwell+ or discrete AMD/Intel with OpenCL)",NP,"Intel 11th gen (Quick Sync) / Ryzen 3000 or newer","16 GB for HD (more for 4K)","8 GB VRAM",NP,"Applies to After Effects 26.0–26.2.","https://helpx.adobe.com/after-effects/system-requirements.html",V),
("Adobe Lightroom Classic","Creative","Desktop app","Windows 10/11 (64-bit); recent macOS","Intel/AMD with AVX2, or Apple silicon","8 GB","DirectX 12 / Metal, 2 GB VRAM","4 GB",NP,"16 GB+","4 GB VRAM (4K displays+)","SSD","","https://helpx.adobe.com/lightroom-classic/system-requirements.html",K),
("Adobe InDesign","Creative","Desktop app","Windows 10/11 (64-bit); recent macOS","Multicore Intel/AMD, or Apple silicon","8 GB",NP,"3.6 GB",NP,"16 GB",NP,"SSD","","https://helpx.adobe.com/indesign/system-requirements.html",K),
("Canva","Creative","Web + desktop","Browser; Windows 10+, recent macOS app","Any device running a current browser",NP,NP,"None (web)",NP,NP,NP,NP,"Video editing in Canva is smoother with 8 GB+ RAM.","https://www.canva.com/help/",W),
("Figma","Creative","Web + desktop","Browser with WebGL 2; Windows 10+, recent macOS app",NP,NP,"GPU with WebGL 2 / hardware acceleration",NP,NP,NP,NP,NP,"Large files are RAM-hungry; 16 GB helps.","https://help.figma.com/hc/en-us/articles/360039827194",W),
("GIMP","Creative","Desktop app","Windows 10+, macOS 11+, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Free; runs on modest hardware.","https://www.gimp.org/downloads/",K),
("Blender","Creative","Desktop app","Windows 10/11, macOS 13+ (Apple silicon only), Linux","4 cores with SSE4.2","8 GB","GPU with 2 GB VRAM, OpenGL 4.3",NP,"8 cores","32 GB","GPU with 8 GB VRAM",NP,"Cycles GPU rendering has its own per-vendor requirements. Figures for Blender 5.x.","https://www.blender.org/download/requirements/",V2),
("DaVinci Resolve","Creative","Desktop app","Windows 10/11, macOS 14+ (Resolve 21: Apple silicon only), Rocky Linux","Modern multi-core CPU","16 GB Win (32 GB with Fusion); 8 GB Mac (16 GB with Fusion); 32 GB Linux","2 GB VRAM, OpenCL 1.2 or CUDA",NP,NP,NP,NP,"SSD for cache","Blackmagic publishes minimums only. 1440×900 display min on Mac.","https://www.blackmagicdesign.com/support/family/davinci-resolve-and-fusion",V2),
("Final Cut Pro","Creative","Desktop app","Recent macOS only","Apple silicon or supported Intel Mac","4 GB","Metal-capable GPU, 1 GB VRAM","~7 GB",NP,"8 GB (4K, 3D titles, 360°)",NP,NP,"Apple silicon recommended for newest features.","https://www.apple.com/final-cut-pro/specs/",K),
("CapCut","Creative","Desktop + web","Windows 10+, recent macOS, browser",NP,NP,NP,NP,NP,NP,NP,NP,"","https://www.capcut.com",K),
("Paint.NET","Creative","Desktop app","Windows 10 (1809+) / 11, 64-bit","Any modern 64-bit CPU",NP,NP,"~1 GB",NP,"2 GB+",NP,NP,"Windows only.","https://www.getpaint.net/download.html",K),
("Affinity","Creative","Desktop app","Windows 10/11 (64-bit), recent macOS","64-bit Intel/AMD or Apple silicon",NP,"DirectX 10-compatible (Win)",NP,NP,"8 GB",NP,NP,"","https://www.affinity.studio",K),
# Development
("Visual Studio Code","Development","Desktop app","Windows 10/11, recent macOS, Linux","1.6 GHz","1 GB",NP,"~500 MB",NP,NP,NP,NP,"Extensions and language servers raise real-world RAM use.","https://code.visualstudio.com/docs/supporting/requirements",K),
("Visual Studio","Development","Desktop app","Windows 10/11 (64-bit)","x64 or Arm64, 1.8 GHz+","4 GB",NP,"850 MB–210 GB depending on workloads","Quad-core or better","16 GB",NP,"SSD, 20–50 GB typical","Windows only.","https://learn.microsoft.com/en-us/visualstudio/releases/2022/system-requirements",K),
("Git / GitHub Desktop","Development","Desktop app","Windows 10+ (64-bit), recent macOS",NP,NP,NP,NP,NP,NP,NP,NP,"Very lightweight.","https://desktop.github.com",K),
("IntelliJ IDEA","Development","Desktop app","Windows 10/11 (64-bit), recent macOS, Linux","Any modern 64-bit CPU","2 GB free RAM",NP,"3.5 GB",NP,"8 GB total",NP,"SSD, 5 GB free","","https://www.jetbrains.com/help/idea/installation-guide.html",K),
("PyCharm","Development","Desktop app","Windows 10/11 (64-bit), recent macOS, Linux","Any modern 64-bit CPU","2 GB free RAM",NP,"3.5 GB",NP,"8 GB total",NP,"SSD, 5 GB free","","https://www.jetbrains.com/help/pycharm/installation-guide.html",K),
("Xcode","Development","Desktop app","Recent macOS only (each Xcode needs a specific macOS)","Apple silicon or supported Intel Mac",NP,NP,"~40 GB+ with simulators",NP,"16 GB (practical)",NP,NP,"Check Apple's page for the exact macOS each Xcode version needs.","https://developer.apple.com/xcode/system-requirements/",K),
("Android Studio","Development","Desktop app","Windows 10 64-bit+, macOS, Linux, ChromeOS","x86-64 with virtualisation (Intel VT-x / AMD-V), or Apple silicon","8 GB (16 GB with emulator)",NP,"8 GB (IDE + SDK + emulator)","Latest-gen CPU","32 GB+","GPU with 8 GB VRAM (emulator)","16 GB+ SSD","Emulator is the heavy part.","https://developer.android.com/studio/install",V),
("Docker Desktop","Development","Desktop app","Windows 10 22H2+/11 64-bit (WSL 2), current + 2 previous macOS, Linux","64-bit CPU with virtualisation enabled in BIOS","4 GB",NP,NP,NP,"8–16 GB",NP,NP,"","https://docs.docker.com/desktop/setup/install/windows-install/",K),
("Notepad++","Development","Desktop app","Windows only","Any CPU",NP,NP,"~15 MB",NP,NP,NP,NP,"","https://notepad-plus-plus.org",K),
("Postman","Development","Desktop + web","Windows 10+, recent macOS, Linux, browser",NP,NP,NP,NP,NP,NP,NP,NP,"","https://learning.postman.com",K),
("Cursor","Development","Desktop app","Windows, macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Built on VS Code; AI runs in the cloud.","https://cursor.com",K),
# Gaming
("Steam","Gaming","Desktop app","Windows 10/11 (64-bit), recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"Each game has its own requirements on its store page.","https://help.steampowered.com",K),
("Epic Games Launcher","Gaming","Desktop app","Windows 10/11 (64-bit), recent macOS",NP,NP,NP,NP,NP,NP,NP,NP,"Each game has its own requirements.","https://www.epicgames.com/help",K),
("Xbox app","Gaming","Desktop app","Windows 10/11",NP,NP,NP,NP,NP,NP,NP,NP,"PC Game Pass titles list their own specs.","https://support.xbox.com",K),
("Battle.net","Gaming","Desktop app","Windows 10/11 (64-bit), recent macOS",NP,NP,NP,NP,NP,NP,NP,NP,"Each game has its own requirements.","https://us.support.blizzard.com",K),
("EA app","Gaming","Desktop app","Windows 10/11 (64-bit)",NP,NP,NP,NP,NP,NP,NP,NP,"Each game has its own requirements.","https://help.ea.com",K),
("Minecraft (Java Edition)","Gaming","Game","Windows, macOS, Linux (64-bit)","4-core CPU","8 GB (discrete GPU) / 12 GB (integrated GPU)","Vulkan 1.3 GPU, 2 GB VRAM",NP,"See Mojang article","See Mojang article","See Mojang article",NP,"New 2026 specs. Min targets 1080p/30 fps 'Fast'; recommended targets 1080p/60 fps 'Fancy'. Bedrock Edition differs.","https://www.minecraft.net/en-us/article/minecraft-java-edition-system-requirements",V),
("Roblox","Gaming","Game","Windows 10+, recent macOS","1.6 GHz CPU (2005 or newer)","1 GB","DirectX 10-capable",NP,NP,NP,NP,NP,"Performance varies hugely by experience.","https://en.help.roblox.com/hc/en-us/articles/203312800",K),
("Fortnite","Gaming","Game","Windows 10 22H2 / 11 (64-bit)","Core i3-3225 3.3 GHz","8 GB","Intel HD 4000 / AMD Radeon Vega 8",NP,"Core i5-7300U / Ryzen 3 3300U","16 GB+","GTX 960 / R9 280, 2 GB VRAM","NVMe SSD","Epic preset: i7-8700 / Ryzen 7 3700X, RTX 3070 / RX 6700 XT 8 GB.","https://www.epicgames.com/help/en-US/c-202300000001636/a202300000012731",V),
("League of Legends","Gaming","Game","Windows 10/11 (64-bit), macOS","Core i3-530 / AMD A6-3650 (SSE3)","2 GB","GeForce 400 series / Radeon HD 6570 / Intel HD 4600, 1 GB VRAM","16 GB HDD","Core i5-3300 / Ryzen 3 1200 (SSE4)","4 GB","GeForce 560 / Radeon HD 6950 / Intel UHD 630, 2 GB VRAM","16 GB SSD","Actual install is larger than listed (~20+ GB). 64-bit Windows required.","https://support-leagueoflegends.riotgames.com/hc/en-us/articles/201752654",V),
("Counter-Strike 2","Gaming","Game","Windows 10, Linux/SteamOS (no macOS)","Intel Core i5-750 or higher","8 GB","1 GB+ DirectX 11, Shader Model 5.0","85 GB",NP,NP,NP,NP,"Valve publishes minimum specs only.","https://store.steampowered.com/app/730/CounterStrike_2/",V2),
# Utilities & security
("7-Zip","Utility","Desktop app","Windows (also Linux/macOS CLI)","Any CPU",NP,NP,"~5 MB",NP,NP,NP,NP,"","https://www.7-zip.org",K),
("WinRAR","Utility","Desktop app","Windows","Any CPU",NP,NP,"~10 MB",NP,NP,NP,NP,"","https://www.win-rar.com",K),
("CCleaner","Utility","Desktop app","Windows 10/11, recent macOS",NP,NP,NP,NP,NP,NP,NP,NP,"","https://www.ccleaner.com",K),
("Malwarebytes","Security","Desktop app","Windows 10/11, recent macOS",NP,"2 GB",NP,"250 MB",NP,NP,NP,NP,"","https://support.malwarebytes.com",K),
("Microsoft Defender","Security","Desktop app","Windows 10/11 (built in)",NP,NP,NP,NP,NP,NP,NP,NP,"Included with Windows.","https://support.microsoft.com",B),
("Norton Antivirus","Security","Desktop app","Windows 10/11, current + 2 previous macOS",NP,"2 GB",NP,"300 MB",NP,NP,NP,NP,"","https://support.norton.com",K),
("1Password","Security","Desktop app","Windows 10+, recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"","https://support.1password.com",K),
("Bitwarden","Security","Desktop app","Windows 10+, recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"","https://bitwarden.com/help/",K),
("TeamViewer","Utility","Desktop app","Windows 10+, recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"","https://www.teamviewer.com",K),
("AnyDesk","Utility","Desktop app","Windows, macOS, Linux",NP,NP,NP,"~5 MB",NP,NP,NP,NP,"","https://anydesk.com",K),
("NordVPN","Security","Desktop app","Windows 10/11 (64-bit), recent macOS, Linux",NP,NP,NP,NP,NP,NP,NP,NP,"","https://support.nordvpn.com",K),
("Microsoft PowerToys","Utility","Desktop app","Windows 10 22H2 / 11 (64-bit or Arm64)",NP,NP,NP,NP,NP,NP,NP,NP,"Windows only.","https://learn.microsoft.com/windows/powertoys/",K),
# Business
("AutoCAD","Business","Desktop app","Windows 10/11 (64-bit), recent macOS","2.5–2.9 GHz","8 GB","2 GB VRAM, DirectX 11","10 GB SSD","3+ GHz","32 GB","8 GB VRAM, DirectX 12","10 GB SSD","1920×1080 display.","https://www.autodesk.com/support/technical/article/caas/sfdcarticles/sfdcarticles/System-requirements-for-AutoCAD.html",K),
("Salesforce","Business","Web app","Any OS with a current browser","Any device running a current browser",NP,NP,"None",NP,NP,NP,NP,"Lightning Experience: current Chrome, Edge, Firefox or Safari.","https://help.salesforce.com",W),
("QuickBooks","Business","Web + desktop","QuickBooks Online: browser. Desktop: Windows 10/11 (64-bit)","Desktop: 2.4 GHz","Desktop: 8 GB",NP,"Desktop: 2.5 GB",NP,"Desktop: 16 GB",NP,"SSD","QuickBooks Desktop isn't sold in every country (e.g. UK uses Online).","https://quickbooks.intuit.com",K),
("Trello","Business","Web + desktop","Browser; Windows, macOS app","Any device running a current browser",NP,NP,"None",NP,NP,NP,NP,"","https://support.atlassian.com/trello/",W),
("Asana","Business","Web + desktop","Browser; Windows, macOS app","Any device running a current browser",NP,NP,"None",NP,NP,NP,NP,"","https://help.asana.com",W),
]
from rows2 import rows2
rows = rows + rows2
assert len(rows) == 200, len(rows)

wb = Workbook()
ws = wb.active
ws.title = "Requirements"
headers = ["#","Application","Category","Type","Supported OS",
           "Min CPU","Min RAM","Min GPU","Min storage",
           "Rec CPU","Rec RAM","Rec GPU","Rec storage",
           "Notes","Source","How checked"]
ws.append(headers)
for i, r in enumerate(rows, 1):
    ws.append([i, *r])

base = Font(name="Arial", size=10)
hdr = Font(name="Arial", size=10, bold=True, color="FFFFFF")
thin = Side(style="thin", color="D0D0D0")
minfill = PatternFill("solid", fgColor="2F5496")
recfill = PatternFill("solid", fgColor="548235")
genfill = PatternFill("solid", fgColor="404040")
for c in ws[1]:
    c.font = hdr
    c.alignment = Alignment(wrap_text=True, vertical="center")
    col = c.column
    c.fill = minfill if 6 <= col <= 9 else recfill if 10 <= col <= 13 else genfill
for row in ws.iter_rows(min_row=2):
    for c in row:
        c.font = base
        c.alignment = Alignment(wrap_text=True, vertical="top")
        c.border = Border(bottom=thin)
    row[14].hyperlink = row[14].value
    row[14].font = Font(name="Arial", size=10, color="0563C1", underline="single")
    if row[6].value == NP: pass
widths = [5,26,14,14,30,28,22,28,18,28,22,28,18,40,40,26]
for i, w in enumerate(widths, 1):
    ws.column_dimensions[get_column_letter(i)].width = w
ws.freeze_panes = "C2"
ws.row_dimensions[1].height = 30
tab = Table(displayName="Requirements", ref=f"A1:P{len(rows)+1}")
tab.tableStyleInfo = TableStyleInfo(name="TableStyleLight1", showRowStripes=True)
ws.add_table(tab)

# About sheet
a = wb.create_sheet("About")
lines = [
 ("Hardware requirements for 200 popular computer applications", True),
 ("Compiled 13 October 2026. Vendors change requirements with new versions — check the Source link before buying hardware.", False),
 ("", False),
 ("How checked (last column)", True),
 (f"{V}: figures compared against the vendor's own page today.", False),
 (f"{V2}: figures taken today from a page quoting the vendor's official numbers.", False),
 (f"{K}: the vendor's published figures as known before today, not re-checked in this pass.", False),
 (f"{W}: runs in a browser; any device with a current browser works.", False),
 (f"{B}: ships with the operating system.", False),
 ("", False),
 ("Reading the table", True),
 ("'Not published' means the vendor doesn't state that figure. Many everyday apps only list a supported OS.", False),
 ("Blue headers = minimum (it will run). Green headers = recommended (it will run well).", False),
 ("Entries marked '(practical)' are common-sense guidance, not a vendor figure.", False),
 ("Games: requirements are for the game itself (1080p unless noted). Launchers (Steam, Epic, etc.) are light; each game lists its own specs.", False),
]
for t, bold in lines:
    a.append([t])
    a.cell(a.max_row, 1).font = Font(name="Arial", size=12 if bold and a.max_row == 1 else 10, bold=bold)
a.column_dimensions["A"].width = 120
wb.save("Software_Hardware_Requirements.xlsx")
print("ok", len(rows))
