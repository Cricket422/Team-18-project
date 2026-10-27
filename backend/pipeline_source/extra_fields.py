"""Fields added after validation: Windows-on-Arm support, anti-cheat, Windows edition, certified GPUs."""
FACEOFIT = "https://www.faceofit.com/snapdragon-x-windows-11-limitations-app-driver-gaming-compatibility/"
ADOBE_ARM = "https://helpx.adobe.com/x-productkb/multi/windows-arm-support.html"
TECHSPOT = "https://www.techspot.com/news/111030-windows-arm-gets-native-xbox-app-game-pass.html"

# Windows on Arm (Snapdragon X etc.). Values: Native / Emulated / Native (limited) / Not supported / Not applicable.
# Anything not listed is 'Unknown' – most x64 apps run under Windows' Prism emulation, but drivers,
# kernel anti-cheat and virtualisation tools usually don't.
WIN_ARM = {
    # (status, note, source)
    "Google Chrome": ("Native", None, None), "Microsoft Edge": ("Native", None, None),
    "Mozilla Firefox": ("Native", None, None), "Brave": ("Native", None, None),
    "Microsoft Word": ("Native", None, None), "Microsoft Excel": ("Native", None, None),
    "Microsoft PowerPoint": ("Native", None, None), "Microsoft Outlook": ("Native", None, None),
    "Microsoft OneNote": ("Native", None, None), "Microsoft Defender": ("Native", None, None),
    "Windows Terminal": ("Native", None, None), "Microsoft PowerToys": ("Native", None, None),
    "Windows Subsystem for Linux (WSL)": ("Native", None, FACEOFIT),
    "Visual Studio Code": ("Native", None, FACEOFIT), "Visual Studio": ("Native", None, None),
    "Node.js": ("Native", None, FACEOFIT), "Python": ("Native", None, FACEOFIT),
    "Docker Desktop": ("Native", "Windows on Arm support is listed as Early Access by Docker.", FACEOFIT),
    "Adobe Photoshop": ("Native", None, FACEOFIT),
    "Adobe Premiere Pro": ("Native", "Native from v26.0; v25.x runs under emulation.", ADOBE_ARM),
    "Adobe After Effects": ("Native", "Native from v26.0; v25.x runs under emulation.", ADOBE_ARM),
    "Adobe Audition": ("Native", "Native from v26.0.", ADOBE_ARM),
    "Blender": ("Native", None, FACEOFIT),
    "DaVinci Resolve": ("Native", "Native Arm64 build, but user reports range from good to unusable.", FACEOFIT),
    "LM Studio": ("Native", "Snapdragon X supported.", "https://lmstudio.ai/docs/app/system-requirements"),
    "Unity": ("Native", "Editor supports Windows 11 Arm64.", "https://docs.unity3d.com/Manual/system-requirements.html"),
    "Xbox app": ("Native", "About 85% of PC Game Pass games run under emulation.", TECHSPOT),
    "ExpressVPN": ("Native", None, FACEOFIT),
    "Fortnite": ("Emulated", "Runs under emulation; Easy Anti-Cheat supports Arm. Expect 40–60% lower frame rates than comparable x86 laptops.", FACEOFIT),
    "Roblox": ("Emulated", "Roblox's anti-cheat supports Arm.", TECHSPOT),
    "Ableton Live": ("Emulated", "Runs via Prism emulation; most x64 VST plug-ins won't load.", "https://help.ableton.com/hc/articles/115001663530"),
    "Steam": ("Emulated", "Client runs under emulation; check each game.", TECHSPOT),
    "Oracle VirtualBox": ("Native (limited)", "Arm hosts can only run Arm guest VMs, not x86 Windows/Linux.", "https://heise.de/-10538305"),
    "NordVPN": ("Native (limited)", "Was waiting for native Arm64 drivers as of late 2025; check before relying on it.", FACEOFIT),
    "Valorant": ("Not supported", "Riot Vanguard anti-cheat is an x86 kernel driver.", FACEOFIT),
    "League of Legends": ("Not supported", "Riot Vanguard anti-cheat is an x86 kernel driver.", FACEOFIT),
    "Apex Legends": ("Not supported", "Easy Anti-Cheat Arm support isn't enabled for this game.", FACEOFIT),
    "EA Sports FC 26": ("Not supported", "EA's anti-cheat doesn't support Arm (EA is the main holdout).", TECHSPOT),
    "SOLIDWORKS": ("Not supported", "x86-64 only.", "https://www.solidworks.com/sw/support/SystemRequirements.html"),
    "VMware Workstation Pro": ("Not supported", "Driver install fails on Arm.", "https://community.broadcom.com/vmware-cloud-foundation/question/snapdragon-x-laptops-does-vmware-workstation-work"),
    "NVIDIA App": ("Not applicable", "Snapdragon PCs have no NVIDIA GPU.", None),
    "AMD Software: Adrenalin Edition": ("Not applicable", "Snapdragon PCs have no AMD GPU.", None),
    "MSI Afterburner": ("Not applicable", "Needs an NVIDIA or AMD GPU.", None),
}

# Anti-cheat used by each game (app-level). Kernel-level systems usually block Windows on Arm, VMs and Linux.
ANTI_CHEAT = {
    "Valorant": "Riot Vanguard (kernel)", "League of Legends": "Riot Vanguard (kernel)",
    "Fortnite": "Easy Anti-Cheat", "Apex Legends": "Easy Anti-Cheat", "Elden Ring": "Easy Anti-Cheat",
    "Counter-Strike 2": "Valve Anti-Cheat (VAC)", "Dota 2": "Valve Anti-Cheat (VAC)",
    "PUBG: Battlegrounds": "BattlEye", "Rainbow Six Siege X": "BattlEye", "Grand Theft Auto V (Enhanced)": "BattlEye",
    "Call of Duty (Black Ops 7 / Warzone)": "Ricochet (kernel)", "EA Sports FC 26": "EA Javelin (kernel)",
    "Helldivers 2": "nProtect GameGuard (kernel)", "Genshin Impact": "HoYoverse anti-cheat (kernel)",
    "Roblox": "Hyperion",
}

WINDOWS_EDITIONS = {
    "SOLIDWORKS": "Windows 11 Pro, Enterprise or Education (Home isn't supported)",
}

CERTIFIED_GPU = {"SOLIDWORKS", "Autodesk Maya", "Autodesk 3ds Max"}
