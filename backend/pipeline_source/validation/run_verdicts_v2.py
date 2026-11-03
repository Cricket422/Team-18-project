"""Re-run the 26 validation machines against the corrected dataset, using the rules in the About sheet."""
import sys, re, math, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))   # the pipeline folder, wherever it is
sys.path.insert(0, ROOT)
import pandas as pd
from match_key import match_key, lookup
from machines import M

R = pd.read_csv(os.path.join(ROOT, 'requirements_by_os.csv'))
C = pd.read_csv(os.path.join(ROOT, 'cpu_benchmarks.csv')); G = pd.read_csv(os.path.join(ROOT, 'gpu_benchmarks.csv'))
GBYNAME = dict(zip(G.gpu_name, G.g3d_mark))

def tabs(df, col):
    t = dict(zip(df.match_key, df[col])); a = {}
    for k, s in zip(df.aliases.fillna(''), df[col]):
        for x in k.split('|'):
            if x: a[x] = s
    return t, a
CT, CA = tabs(C, 'cpu_mark'); GT, GA = tabs(G, 'g3d_mark')
CPU_IGPU = {}
for k, al, ig in zip(C.match_key, C.aliases.fillna(''), C.integrated_gpu):
    if isinstance(ig, str):
        CPU_IGPU[k] = ig
        for x in al.split('|'):
            if x: CPU_IGPU[x] = ig
nn = lambda v: v is not None and not (isinstance(v, float) and math.isnan(v))
FAMILY = re.compile(r'(\d+(st|nd|rd|th) gen|core i[3-9]|\bi[3579]\b|ryzen|latest-gen)', re.I)

def hw(m):
    """Resolve scores from the OS-reported names (what the app would see)."""
    cs = lookup(m['cpu_osname'], CT, CA)
    gs = lookup(m['gpu_osname'], GT, GA)
    gsrc = 'name'
    if gs is None and m['vram_gb'] is None:            # integrated GPU: fall back to the CPU's iGPU
        ig = CPU_IGPU.get(match_key(m['cpu_osname']))
        if ig:
            gs, gsrc = GBYNAME[ig], f'via CPU ({ig})'
    return cs, gs, gsrc

def verdict_items(m, r):
    """Structured verdict: (verdict, items). Each item is a dict with
    kind ('fail' | 'unknown' | 'caveat'), component, message, required, actual."""
    if r.availability == 'Not available': return 'Not available on this OS', []
    if r.availability == 'Browser': return 'Runs in browser', []
    items = []
    def add(kind, comp, msg, req=None, act=None):
        items.append(dict(kind=kind, component=comp, message=msg,
                          required=None if req is None else str(req), actual=None if act is None else str(act)))
    fail = lambda *a: add('fail', *a); unk = lambda *a: add('unknown', *a); cav = lambda *a: add('caveat', *a)
    cs, gs, gsrc = hw(m)
    arm = m['arch'] == 'arm64'; apple = m['arch'] == 'apple'; x86 = m['arch'] == 'x86'
    integrated = m['vram_gb'] is None
    g = lambda v: f"{v:g}"
    if arm and r.os == 'Windows':
        st = r.windows_arm_support
        if st == 'Not supported': fail('architecture', f"not supported on Windows on Arm ({r.windows_arm_note})", 'x86-64 Windows PC', 'Windows on Arm')
        elif st == 'Not applicable': fail('architecture', 'not applicable on Snapdragon PCs', 'x86-64 Windows PC', 'Windows on Arm')
        elif st == 'Unknown': cav('architecture', 'Windows on Arm support unknown (usually runs under emulation)')
        elif st == 'Native (limited)': cav('architecture', f"limited on Arm: {r.windows_arm_note}")
    mv = r.min_os_version
    if nn(mv) and m['os_ver'] < mv:
        fail('os_version', f"needs {r.os} {mv:g}+, machine on {m['os_ver']:g}", f"{r.os} {mv:g}", f"{r.os} {m['os_ver']:g} (newest it can run)")
    elif r.min_os_version_status == 'Not stated as a number' and r.os == 'macOS' and m['os_ver'] < 15:
        unk('os_version', f"macOS requirement is text ('{r.os_versions}'), machine on {m['os_ver']:g}", r.os_versions, f"macOS {m['os_ver']:g}")
    if r.requires_apple_silicon is True and not apple: fail('architecture', 'requires Apple silicon', 'Apple silicon Mac', 'Intel Mac')
    if r.requires_avx2 is True and x86 and not m['avx2']: fail('cpu', 'CPU lacks AVX2', 'CPU with AVX2', 'no AVX2')
    if r.requires_sse42 is True and x86 and not m['sse42']: fail('cpu', 'CPU lacks SSE4.2', 'CPU with SSE4.2', 'no SSE4.2')
    if r.requires_virtualisation is True and not m['virt']: fail('cpu', 'virtualisation not available', 'hardware virtualisation', 'not available')
    if nn(r.min_cpu_cores) and m['cores'] < r.min_cpu_cores: fail('cpu', f"needs {r.min_cpu_cores:g} cores, has {m['cores']}", f"{g(r.min_cpu_cores)} cores", f"{m['cores']} cores")
    if nn(r.min_cpu_ghz) and m['boost_ghz'] < r.min_cpu_ghz: fail('cpu', f"needs {r.min_cpu_ghz:g} GHz", f"{g(r.min_cpu_ghz)} GHz", f"{m['boost_ghz']} GHz")
    if nn(r.min_directx) and m['dx'] is not None and m['dx'] < r.min_directx: fail('gpu', f"needs DirectX {r.min_directx:g}", f"DirectX {g(r.min_directx)}", f"DirectX {m['dx']}")
    if nn(r.min_opengl) and r.os != 'macOS':
        if m['gl'] is None: unk('gpu', 'OpenGL level unknown', f"OpenGL {g(r.min_opengl)}", 'not known')
        elif m['gl'] < r.min_opengl: fail('gpu', f"needs OpenGL {r.min_opengl:g}", f"OpenGL {g(r.min_opengl)}", f"OpenGL {m['gl']}")
    if r.requires_vulkan_1_3 is True:
        if m['vk13'] is None: unk('gpu', 'Vulkan 1.3 support unknown', 'Vulkan 1.3', 'not known')
        elif not m['vk13']: fail('gpu', 'no Vulkan 1.3', 'Vulkan 1.3', 'not supported')
    if r.requires_metal is True and not m['metal']: fail('gpu', 'no Metal', 'Metal', 'not supported')
    ram_need = r.min_ram_gb_igpu if (integrated and nn(r.min_ram_gb_igpu)) else r.min_ram_gb
    if nn(ram_need) and m['ram_gb'] < ram_need: fail('ram', f"RAM {m['ram_gb']} GB < {ram_need:g} GB", f"{g(ram_need)} GB", f"{g(m['ram_gb'])} GB")
    if nn(r.min_vram_gb):
        if integrated:
            if r.min_vram_shared_ok is not True: fail('gpu', f"needs {r.min_vram_gb:g} GB dedicated VRAM (integrated GPU)", f"{g(r.min_vram_gb)} GB dedicated VRAM", 'integrated GPU (shared memory)')
        elif m['vram_gb'] < r.min_vram_gb: fail('gpu', f"VRAM {m['vram_gb']} < {r.min_vram_gb:g} GB", f"{g(r.min_vram_gb)} GB VRAM", f"{g(m['vram_gb'])} GB VRAM")
    if nn(r.min_storage_gb) and m['storage_gb'] < r.min_storage_gb: fail('storage', 'storage too small', f"{g(r.min_storage_gb)} GB free space", f"{g(m['storage_gb'])} GB drive")
    if r.ssd_required is True and m['storage_type'] not in ('NVMe SSD', 'SSD'): fail('storage', 'SSD required', 'SSD', m['storage_type'])
    if nn(r.min_cpu_score):
        if cs is None: unk('cpu', f"CPU not found ({m['cpu_osname']})", f"CPU Mark {g(r.min_cpu_score)}", 'no score')
        elif cs < r.min_cpu_score: fail('cpu', f"CPU score {cs} < {r.min_cpu_score:g}", f"CPU Mark {g(r.min_cpu_score)} ({r.min_cpu})", f"CPU Mark {cs}")
    elif nn(r.min_cpu) and FAMILY.search(str(r.min_cpu)) and r.requires_avx2 is not True and r.requires_apple_silicon is not True:
        if not ((apple and re.search('apple silicon', str(r.min_cpu), re.I)) or (arm and re.search('arm|snapdragon', str(r.min_cpu), re.I))):
            unk('cpu', f"CPU rule is text-only ('{r.min_cpu}')", r.min_cpu, m['cpu_osname'])
    if nn(r.min_gpu_score):
        if gs is None: unk('gpu', f"GPU not found ({m['gpu_osname']})", f"G3D Mark {g(r.min_gpu_score)}", 'no score')
        elif gs < r.min_gpu_score: fail('gpu', f"GPU score {gs} < {r.min_gpu_score:g}", f"G3D Mark {g(r.min_gpu_score)} ({r.min_gpu})", f"G3D Mark {gs}")
    kinds = {i['kind'] for i in items}
    if 'fail' in kinds: return 'Fails minimum', [i for i in items if i['kind'] != 'unknown' or True]
    if 'unknown' in kinds: return 'Inconclusive', items
    certified_gap = r.requires_certified_gpu is True
    rec_ok, any_rec = True, False
    for need, have in [(r.rec_ram_gb, m['ram_gb']), (r.rec_cpu_score, cs), (r.rec_gpu_score, gs), (r.rec_storage_gb, m['storage_gb'])]:
        if nn(need):
            any_rec = True
            rec_ok &= have is not None and have >= need
    if nn(r.rec_vram_gb):
        any_rec = True
        rec_ok &= (r.rec_vram_shared_ok is True) if integrated else m['vram_gb'] >= r.rec_vram_gb
    if r.rec_requires_apple_silicon is True and not apple: rec_ok = False
    if certified_gap: cav('gpu', 'vendor supports certified workstation GPUs only')
    if any_rec and rec_ok and not certified_gap: return 'Meets recommended', items
    return 'Meets minimum', items

def verdict(m, r):
    """String form (used by the validation scripts): the same messages as before."""
    v, items = verdict_items(m, r)
    if v == 'Fails minimum': keep = ['fail']
    elif v == 'Inconclusive': keep = ['unknown']
    else: keep = ['caveat']
    return v, '; '.join(i['message'] for i in items if i['kind'] in keep)

if __name__ == '__main__':
    out = []
    for m in M:
        for _, r in R.iterrows():
            if r.os != m['os']: continue
            v, why = verdict(m, r)
            out.append(dict(machine_id=m['id'], machine=m['model'], app_name=r.app_name, verdict_class=v, detail=why))
    V = pd.DataFrame(out); V.to_csv(os.path.join(ROOT, 'validation', 'verdicts_v2.csv'), index=False)
    old = pd.read_csv(os.path.join(ROOT, 'validation', 'verdicts.csv'))
    print('OLD:', old.verdict_class.value_counts().to_dict())
    print('NEW:', V.verdict_class.value_counts().to_dict())
    # coverage with OS-reported names
    cpu_ok = sum(lookup(m['cpu_osname'], CT, CA) is not None for m in M)
    gpu_ok = sum(hw(m)[1] is not None for m in M if not m['arch'] == 'apple')
    print(f"CPU found from OS name: {cpu_ok}/26; GPU found (name or via CPU), non-Apple: {gpu_ok}/{sum(m['arch']!='apple' for m in M)}")
    print([m['id'] for m in M if lookup(m['cpu_osname'], CT, CA) is None], [ (m['id'], m['gpu_osname']) for m in M if m['arch']!='apple' and hw(m)[1] is None])
    # re-check the hand-verified sample
    S = pd.read_csv(os.path.join(ROOT, 'validation', 'checked_sample.csv'))
    S = S[S.checked_result.isin(['Incorrect', 'Partly correct'])]
    J = S.merge(V, on=['machine_id', 'app_name'], how='left')
    pd.set_option('display.width', 250); pd.set_option('display.max_colwidth', 90)
    print(J[['machine_id', 'app_name', 'checked_result', 'dataset_class', 'verdict_class', 'detail', 'real_world_answer']].to_string())
