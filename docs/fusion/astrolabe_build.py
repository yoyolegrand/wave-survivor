"""Astrolabe de fusion : textures 32×32, modèles bloc/anneaux/cœur/item, blockstate. Sortie dans out/assets/wavesurvivor/."""
import os, json, math
import numpy as np
from PIL import Image

OUT = '/home/claude/fusion/final/out/assets/wavesurvivor/'
TB, MB, MI, BS = OUT + 'textures/block/', OUT + 'models/block/', OUT + 'models/item/', OUT + 'blockstates/'
for d in (TB, MB, MI, BS, OUT + 'textures/item/'): os.makedirs(d, exist_ok=True)
T = 32
def hx(h): return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)
def noise(seed, amp): return np.random.default_rng(seed).uniform(-amp, amp, (T, T))
def img(a): return Image.fromarray(np.clip(np.dstack([a, np.full(a.shape[:2], 255)]), 0, 255).astype(np.uint8), 'RGBA')
def base(c, amp, seed): return np.zeros((T, T, 3)) + hx(c) + noise(seed, amp)[..., None]
def save(a, n): img(a).save(TB + n + '.png')
def anim(frames, n, ft):
    img(np.concatenate(frames, 0)).save(TB + n + '.png')
    json.dump({'animation': {'frametime': ft, 'interpolate': True}}, open(TB + n + '.png.mcmeta', 'w'), indent=2)

# ------------------------------------------------------------------ textures
# marbre nocturne veiné (socle)
mb = base('2E2838', 4, 1); yy, xx = np.mgrid[0:T, 0:T]
vein = np.abs(np.sin((xx * 0.32 + yy * 0.18) + 2.2 * np.sin(yy * 0.21 + xx * 0.07)))
mb[vein < 0.10] = hx('6A5A86'); mb[(vein >= 0.10) & (vein < 0.18)] *= 1.18
mb[0:2] = hx('B88A3A'); mb[1] = hx('7A5524'); mb[-1] *= 0.6          # liseré laiton en haut du flanc
save(mb, 'fusion_astrolabe_marble')
# dessus du socle : marbre + cadre laiton + cercle gravé
mt = base('2E2838', 4, 2); mt[(vein.T < 0.10)] = hx('5E5078')
fr_ = np.zeros((T, T), bool); fr_[:2] = fr_[-2:] = fr_[:, :2] = fr_[:, -2:] = True
mt[fr_] = hx('B88A3A'); mt[0, :] = mt[:, 0] = hx('E2B860'); mt[-1, :] = mt[:, -1] = hx('6A4A20')
d = np.hypot(xx - 15.5, yy - 15.5); mt[(d > 11.2) & (d < 12.2)] = hx('8C6A3A'); mt[(d > 7.2) & (d < 8.0)] = hx('5A4A70')
for k in range(12):
    a = 2 * math.pi * k / 12
    for r in (12.8, 13.6): mt[int(15.5 + r * math.sin(a)), int(15.5 + r * math.cos(a))] = hx('C99A48')
for (y, x) in ((2, 2), (2, 29), (29, 2), (29, 29)): mt[y, x] = hx('46E6DC') if (x + y) % 4 == 0 else hx('C86BFF')
save(mt, 'fusion_astrolabe_marble_top')
# laiton ancien poli (pied, couronne, griffes)
br = base('B08030', 8, 3)
for x in range(T): br[:, x] *= 1.0 + 0.22 * math.sin(x * 0.3) ** 2
br[:, :2] *= 1.25; br[:, -2:] *= 0.7; br[0] = hx('F2CC78'); br[-1] = hx('5A3C18'); br[::8] *= 0.88
save(br, 'fusion_astrolabe_brass')
bt = base('B88A34', 7, 4); bt[d < 9] *= 0.92; bt[(d > 9) & (d < 10)] = hx('F2CC78'); bt[(d > 13) & (d < 14)] = hx('7A5524')
save(bt, 'fusion_astrolabe_brass_top')
# anneau : bande de laiton gravée de graduations
rg = base('C0903A', 6, 5); rg[:, ::4] *= 0.72; rg[:, 2::8] *= 1.2; rg[0:3] = hx('F6D488'); rg[-3:] = hx('6A4A20')
save(rg, 'fusion_astrolabe_ring')
# gemmes émissives (turquoise / violet)
def gem(c1, c2, c3):
    g = np.zeros((T, T, 3)) + hx(c1); dd = np.hypot(xx - 12, yy - 12)
    g[dd < 16] = hx(c2); g[dd < 8] = hx(c3); g[3:7, 3:7] = hx('FFFFFF'); return g
save(gem('1A6E78', '3FD8D0', 'A6FFF8'), 'fusion_astrolabe_gem_teal')
save(gem('4A2A8A', 'A060F0', 'E2B4FF'), 'fusion_astrolabe_gem_violet')
# bande de runes (animée) : version calme et version active (turquoise/violet qui alternent)
RUNE = "#.##.#..###.#.##..#.###.#..##.#."
def runes(f, hot):
    a = np.zeros((T, T, 3)) + hx('1C1626') + noise(9, 3)[..., None]
    p = 0.5 + 0.5 * math.sin(f / 8 * 2 * math.pi)
    for x, ch in enumerate(RUNE):
        if ch != '#': continue
        col = hx('3FC8C0') if (not hot or (x // 4 + f) % 2 == 0) else hx('B070F8')
        k = (0.55 + 0.5 * p) * (1.35 if hot else 1.0)
        for y in range(T):
            if (y // 4 + x) % 3 != 1: a[y, x] = np.minimum(col * k, 255)
        a[::8, x] = np.minimum(col * k * 1.4, 255)
    a[0] = hx('7A5524'); a[-1] = hx('7A5524'); return a
anim([runes(f, False) for f in range(8)], 'fusion_astrolabe_runes', 4)
anim([runes(f, True) for f in range(8)], 'fusion_astrolabe_runes_active', 2)
# cœur de cristal (animé) : tourbillon turquoise → violet
def core(f):
    ang = np.arctan2(yy - 15.5, xx - 15.5); rr = np.hypot(xx - 15.5, yy - 15.5) / 16
    s = 0.5 + 0.5 * np.sin(ang * 2 + rr * 9 - f * 2 * math.pi / 10)
    a = hx('3FD8D0')[None, None] * s[..., None] + hx('A860F8')[None, None] * (1 - s[..., None])
    a = a * (1.15 - 0.35 * rr[..., None]); a[rr < 0.18] = hx('FFF6E0'); return np.floor(a / 10) * 10
anim([core(f) for f in range(10)], 'fusion_astrolabe_core', 3)

# ------------------------------------------------------------------ modèles
def faces(tex, sz, which='nsewud', uv_off=(0, 0), cull=None):
    dx, dy, dz = sz; o = uv_off
    U = lambda w, h: [o[0], o[1], min(16, o[0] + max(w, 0.5)), min(16, o[1] + max(h, 0.5))]
    m = {'n': ('north', dx, dy), 's': ('south', dx, dy), 'e': ('east', dz, dy), 'w': ('west', dz, dy), 'u': ('up', dx, dz), 'd': ('down', dx, dz)}
    f = {}
    for k in which:
        nm, w, h = m[k]; f[nm] = {'uv': [round(v, 3) for v in U(w, h)], 'texture': '#' + (tex[k] if isinstance(tex, dict) else tex)}
        if cull and nm in cull: f[nm]['cullface'] = nm
    return f
def el(fr, to, tex, which='nsewud', uv_off=(0, 0), rot=None, glow=False, name=None, cull=None):
    fr = [round(v, 3) for v in fr]; to = [round(v, 3) for v in to]
    e = {'from': fr, 'to': to, 'faces': faces(tex, [to[i] - fr[i] for i in range(3)], which, uv_off, cull)}
    if name: e['name'] = name
    if rot: e['rotation'] = rot
    if glow: e['forge_data'] = {'block_light': 15, 'sky_light': 15}
    return e

def ring_elements(c, r, t, dep, plane, tex, gemtex, n=16, name='anneau'):
    """Anneau de n segments ; plane='xy' (axe z) ou 'zy' (axe x). Angles d'élément ∈ {-45,-22.5,0,22.5,45}."""
    E = []; L = 2 * r * math.tan(math.pi / n) + t * 0.45
    for k in range(n):
        th = 2 * math.pi * k / n; phi = (math.degrees(th) + 90) % 180
        if phi > 135: phi -= 180
        if -45 <= phi <= 45: long_first, alpha = True, phi
        else: long_first, alpha = False, phi - 90 if phi > 0 else phi + 90
        u, v = r * math.cos(th), r * math.sin(th)                   # coordonnées dans le plan
        hu, hv = (L / 2, t / 2) if long_first else (t / 2, L / 2)
        if plane == 'xy':
            cc = (c[0] + u, c[1] + v, c[2]); half = (hu, hv, dep / 2); axis = 'z'
        else:                                                         # plan (y, z) : u→y, v→z
            cc = (c[0], c[1] + u, c[2] + v); half = (dep / 2, hu, hv); axis = 'x'
        fr = [cc[i] - half[i] for i in range(3)]; to = [cc[i] + half[i] for i in range(3)]
        rot = {'angle': round(alpha, 1), 'axis': axis, 'origin': [round(x, 3) for x in cc]} if abs(alpha) > 1e-6 else None
        E.append(el(fr, to, tex, rot=rot, name='%s_%d' % (name, k), uv_off=(0, (k % 4) * 3)))
        if k % 4 == 0:                                                # 4 gemmes serties
            g = t * 0.5 + 0.15
            E.append(el([cc[i] - g for i in range(3)], [cc[i] + g for i in range(3)], gemtex, glow=True, name='%s_gemme_%d' % (name, k)))
    return E

TEX = {'marble': 'wavesurvivor:block/fusion_astrolabe_marble', 'marble_top': 'wavesurvivor:block/fusion_astrolabe_marble_top',
       'brass': 'wavesurvivor:block/fusion_astrolabe_brass', 'brass_top': 'wavesurvivor:block/fusion_astrolabe_brass_top',
       'runes': 'wavesurvivor:block/fusion_astrolabe_runes', 'ring': 'wavesurvivor:block/fusion_astrolabe_ring',
       'gem_teal': 'wavesurvivor:block/fusion_astrolabe_gem_teal', 'gem_violet': 'wavesurvivor:block/fusion_astrolabe_gem_violet',
       'core': 'wavesurvivor:block/fusion_astrolabe_core', 'particle': 'wavesurvivor:block/fusion_astrolabe_marble'}
CENTER = (8, 14, 8)                       # centre des anneaux et du cœur (px de modèle) — pivot du BER
R_OUT, R_IN = 6.5, 5.0

def static_elements():
    E = [el([0, 0, 0], [16, 2, 16], {'n': 'marble', 's': 'marble', 'e': 'marble', 'w': 'marble', 'u': 'marble_top', 'd': 'marble'}, name='socle', cull=['down', 'north', 'south', 'east', 'west']),
         el([1.5, 2, 1.5], [14.5, 3, 14.5], 'runes', 'nsew', uv_off=(1, 6), glow=True, name='bande_runes'),
         el([1.5, 2.99, 1.5], [14.5, 3, 14.5], 'marble_top', 'u', uv_off=(1.5, 1.5), name='dessus_bande'),
         el([6, 3, 6], [10, 6, 10], 'brass', 'nsew', uv_off=(6, 2), name='pied'),
         el([5, 6, 5], [11, 7, 11], {'n': 'brass', 's': 'brass', 'e': 'brass', 'w': 'brass', 'u': 'brass_top', 'd': 'brass'}, name='couronne')]
    for (x, z) in ((5, 5), (10, 5), (5, 10), (10, 10)):           # 4 griffes qui pointent vers le cœur
        E.append(el([x, 7, z], [x + 1, 9, z + 1], 'brass', 'nsewu', uv_off=(x % 8, 0), name='griffe'))
    for (x, z) in ((0.5, 0.5), (14.5, 0.5), (0.5, 14.5), (14.5, 14.5)):
        E.append(el([x, 2, z], [x + 1, 3.5, z + 1], 'gem_teal' if (x + z) % 28 == 1 else 'gem_violet', glow=True, name='gemme_coin'))
    return E
def core_elements():
    c = CENTER
    return [el([c[0] - 1.1, c[1] - 1.5, c[2] - 1.1], [c[0] + 1.1, c[1] + 1.5, c[2] + 1.1], 'core', rot={'angle': 45, 'axis': 'y', 'origin': list(c)}, glow=True, name='coeur'),
            el([c[0] - 0.6, c[1] - 3.0, c[2] - 0.6], [c[0] + 0.6, c[1] + 3.0, c[2] + 0.6], 'core', rot={'angle': 45, 'axis': 'y', 'origin': list(c)}, glow=True, name='coeur_pointe')]
OUTER = ring_elements(CENTER, R_OUT, 0.9, 0.9, 'xy', 'ring', 'gem_teal', name='anneau_ext')
INNER = ring_elements(CENTER, R_IN, 0.75, 0.75, 'zy', 'ring', 'gem_violet', name='anneau_int')

def model(name, elements, tex_keys, credit, extra=None):
    m = {'credit': 'Wave Survivor — Astrolabe de fusion : ' + credit, 'parent': 'block/block', 'render_type': 'minecraft:cutout',
         'textures': {k: TEX[k] for k in tex_keys + ['particle']}, 'elements': elements}
    if extra: m.update(extra)
    json.dump(m, open(MB + name + '.json', 'w'), indent=1)
ST_KEYS = ['marble', 'marble_top', 'brass', 'brass_top', 'runes', 'gem_teal', 'gem_violet']
model('fusion_astrolabe', static_elements(), ST_KEYS, 'socle statique (anneaux, cœur et reliques rendus par le BER)')
act = json.load(open(MB + 'fusion_astrolabe.json')); act['textures']['runes'] = 'wavesurvivor:block/fusion_astrolabe_runes_active'
act['credit'] += ' — variante active'; json.dump(act, open(MB + 'fusion_astrolabe_active.json', 'w'), indent=1)
model('fusion_astrolabe_ring_outer', OUTER, ['ring', 'gem_teal'], 'anneau extérieur (BER, pivot 8,14,8)')
model('fusion_astrolabe_ring_inner', INNER, ['ring', 'gem_violet'], 'anneau intérieur (BER, pivot 8,14,8)')
model('fusion_astrolabe_core', core_elements(), ['core'], 'cœur de cristal (BER, pivot 8,14,8)')
DISPLAY = {'gui': {'rotation': [30, 225, 0], 'translation': [0, -1.5, 0], 'scale': [0.5, 0.5, 0.5]},
           'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.25, 0.25, 0.25]},
           'fixed': {'rotation': [0, 0, 0], 'translation': [0, -1, 0], 'scale': [0.45, 0.45, 0.45]},
           'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.3, 0.3, 0.3]},
           'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.32, 0.32, 0.32]},
           'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [0.32, 0.32, 0.32]}}
model('fusion_astrolabe_full', static_elements() + core_elements() + OUTER + INNER, ST_KEYS + ['ring', 'core'],
      'modèle complet figé (objet en main / inventaire)', {'display': DISPLAY})
json.dump({'parent': 'wavesurvivor:block/fusion_astrolabe_full'}, open(MI + 'fusion_astrolabe.json', 'w'), indent=1)
json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'wavesurvivor:item/fusion_catalyst'}}, open(MI + 'fusion_catalyst.json', 'w'), indent=1)
json.dump({'variants': {'active=false': {'model': 'wavesurvivor:block/fusion_astrolabe'}, 'active=true': {'model': 'wavesurvivor:block/fusion_astrolabe_active'}}},
          open(BS + 'fusion_astrolabe.json', 'w'), indent=1)
Image.open('/home/claude/fusion/final/fusion_catalyst.png').save(OUT + 'textures/item/fusion_catalyst.png')
print('ok', len(OUTER), len(INNER))
