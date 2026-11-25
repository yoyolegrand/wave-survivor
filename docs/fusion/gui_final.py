"""Écran final de l'Astrolabe de fusion : fonds 1:1 (256×256), widgets, layout.json et aperçu ×3 avec texte."""
import sys, json, math, os
sys.path.insert(0, '/home/claude/fusion')
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageEnhance
from recolor import frame0, fuse

OUT = '/home/claude/fusion/final/out/assets/wavesurvivor/textures/gui/'; os.makedirs(OUT, exist_ok=True)
W_, H_ = 176, 186
GOLD, GOLD_L, GOLD_D, BRONZE = (214, 170, 84), (255, 226, 140), (120, 84, 34), (70, 46, 22)
TEAL, VIO, TXT, MUT, OK, KO = (70, 230, 220), (200, 107, 255), (240, 232, 214), (168, 158, 190), (110, 230, 150), (240, 90, 90)

LAYOUT = {
  'fuse': {'texture': 'wavesurvivor:textures/gui/fusion_astrolabe_fuse.png', 'size': [W_, H_], 'astrolabe_center': [91, 60],
           'slots': {'shape': [19, 33], 'colours': [19, 67], 'catalyst': [83, 24], 'result': [83, 52]},
           'sockets_inner': {'shape': [18, 32, 18], 'colours': [18, 66, 18], 'catalyst': [82, 23, 18], 'result': [78, 47, 26]},
           'labels': {'Shape': [27, 52.5, 'center'], 'Colours': [27, 86.5, 'center'], 'Fused relic': [91, 76.5, 'center']},
           'info_title': [116, 27], 'checks': {'x_diamond': 118, 'x_text': 122, 'y0': 37, 'dy': 8,
           'rows': ['Same slot', 'Different relics', 'Never fused', 'Catalyst']}, 'cost': {'label': [116, 70], 'value': [130, 70]},
           'button': [116, 78, 53, 15], 'button_text': 'Fuse'},
  'separate': {'texture': 'wavesurvivor:textures/gui/fusion_astrolabe_separate.png', 'size': [W_, H_], 'astrolabe_center': [91, 57],
           'slots': {'fused': [25, 49], 'shape_out': [87, 31], 'colours_out': [87, 67]},
           'sockets_inner': {'fused': [20, 44, 26], 'shape_out': [86, 30, 18], 'colours_out': [86, 66, 18]},
           'labels': {'Fused relic': [33, 73, 'center']}, 'info_lines': [[116, 32, 'Gives back both'], [116, 40, 'original relics']],
           'cost': {'label': [116, 64], 'value': [130, 64]}, 'button': [116, 78, 53, 15], 'button_text': 'Separate'},
  'tabs': {'fuse': [10, 9, 51, 12], 'separate': [64, 9, 47, 12], 'title': [142, 10.5, 'Fusion Astrolabe']},
  'player_inventory': {'main': [8, 104], 'hotbar': [8, 162]},
  'widgets': {'texture': 'wavesurvivor:textures/gui/fusion_astrolabe_widgets.png', 'size': [256, 128],
              'btn_fuse': {'normal': [0, 0], 'hover': [0, 15], 'disabled': [0, 30], 'wh': [53, 15]},
              'btn_separate': {'normal': [56, 0], 'hover': [56, 15], 'disabled': [56, 30], 'wh': [53, 15]},
              'check_ok': [112, 0, 5, 5], 'check_ko': [118, 0, 5, 5], 'check_wait': [124, 0, 5, 5],
              'socket_glow': [0, 48, 34, 34], 'catalyst_ghost': [40, 48, 16, 16], 'astro_lit': [64, 48, 72, 72]},
  'colors': {'gold_light': '#FFE28C', 'text': '#F0E8D6', 'muted': '#A89EBE', 'teal': '#46E6DC', 'violet': '#C86BFF', 'ok': '#6EE696', 'ko': '#F05A5A'},
  'fonts': {'titles': 'wavesurvivor:cinzel_hud', 'body': 'wavesurvivor:inter_hud', 'body_bold': 'wavesurvivor:inter_hud_bold'}}

def background(tab):
    L = LAYOUT['fuse' if tab == 0 else 'separate']; cx, cy = L['astrolabe_center']
    im = Image.new('RGBA', (256, 256)); px = im.load(); d = ImageDraw.Draw(im)
    rng = np.random.default_rng(3)
    for y in range(H_):
        for x in range(W_):
            t = y / H_; n = rng.integers(-3, 4)
            px[x, y] = (max(0, int(34 - 14 * t) + n), max(0, int(20 - 6 * t) + n), max(0, int(52 - 12 * t) + n), 255)
    for _ in range(70):
        x, y = rng.integers(8, W_ - 8), rng.integers(24, 92)
        px[x, y] = (180, 170, 230, 255) if rng.random() < 0.7 else (255, 230, 160, 255)
    for r, col in ((34, (90, 66, 120)), (27, (74, 54, 100)), (20, (100, 76, 132))):
        d.ellipse((cx - r, cy - r, cx + r, cy + r), outline=col + (255,))
    for k in range(12):
        a = 2 * math.pi * k / 12
        d.line((cx + 27 * math.cos(a), cy + 27 * math.sin(a), cx + 34 * math.cos(a), cy + 34 * math.sin(a)), fill=(110, 84, 140, 255))
    d.rectangle((0, 0, W_ - 1, H_ - 1), outline=(18, 10, 22, 255)); d.rectangle((1, 1, W_ - 2, H_ - 2), outline=BRONZE + (255,))
    d.rectangle((2, 2, W_ - 3, H_ - 3), outline=GOLD + (255,)); d.rectangle((4, 4, W_ - 5, H_ - 5), outline=GOLD_D + (255,))
    d.line((3, 3, W_ - 4, 3), fill=GOLD_L + (255,)); d.line((3, 3, 3, H_ - 4), fill=GOLD_L + (255,))
    for (x, y, gem) in ((3, 3, TEAL), (W_ - 4, 3, VIO), (3, H_ - 4, VIO), (W_ - 4, H_ - 4, TEAL)):
        d.polygon([(x, y - 4), (x + 4, y), (x, y + 4), (x - 4, y)], fill=GOLD + (255,), outline=GOLD_D + (255,))
        d.rectangle((x - 1, y - 1, x + 1, y + 1), fill=gem + (255,)); px[x - 1, y - 1] = (255, 255, 255, 255)
    for x in range(20, W_ - 20, 8): d.polygon([(x, 1), (x + 2, 3), (x, 5), (x - 2, 3)], fill=GOLD_D + (255,))
    for i, key in enumerate(('fuse', 'separate')):
        x, y, w, h = LAYOUT['tabs'][key]; on = i == tab
        d.rectangle((x, y, x + w - 1, y + h - 1), fill=(74, 50, 26, 255) if on else (36, 24, 44, 255), outline=(GOLD if on else (88, 70, 100)) + (255,))
        if on: d.line((x + 1, y + 1, x + w - 2, y + 1), fill=GOLD_L + (255,))
    d.rectangle((6, 98, W_ - 7, H_ - 7), fill=(16, 10, 22, 255))
    d.line((6, 97, W_ - 7, 97), fill=GOLD + (255,)); d.line((6, 98, W_ - 7, 98), fill=GOLD_D + (255,))
    for xx in (W_ // 2 - 6, W_ // 2, W_ // 2 + 6): d.polygon([(xx, 94), (xx + 2, 97), (xx, 100), (xx - 2, 97)], fill=GOLD + (255,))
    cols = {'shape': TEAL, 'colours': VIO, 'catalyst': GOLD_L, 'result': GOLD, 'fused': GOLD, 'shape_out': TEAL, 'colours_out': VIO}
    for k, (x, y, s) in L['sockets_inner'].items():
        col = cols[k]
        d.rectangle((x - 2, y - 2, x + s + 1, y + s + 1), fill=GOLD_D + (255,)); d.rectangle((x - 1, y - 1, x + s, y + s), outline=col + (255,))
        d.rectangle((x, y, x + s - 1, y + s - 1), fill=(14, 8, 20, 255))
        for (qx, qy) in ((x - 2, y - 2), (x + s + 1, y - 2), (x - 2, y + s + 1), (x + s + 1, y + s + 1)): d.point((qx, qy), fill=col + (255,))
    if tab == 0:
        for k in range(9):
            t = k / 8; d.point((38 + 37 * t, 41 + 17 * t), fill=TEAL + (255,)); d.point((38 + 37 * t, 75 - 13 * t), fill=VIO + (255,))
        d.point((91, 43), fill=GOLD_L + (255,)); d.point((91, 44), fill=GOLD + (255,))
    else:
        for k in range(8):
            t = k / 7; d.point((50 + 32 * t, 52 - 12 * t), fill=TEAL + (255,)); d.point((50 + 32 * t, 62 + 12 * t), fill=VIO + (255,))
    for r in range(3):
        for c in range(9):
            x, y = 8 + c * 18, 104 + r * 18
            d.rectangle((x - 1, y - 1, x + 16, y + 16), fill=(40, 28, 52, 255)); d.rectangle((x, y, x + 15, y + 15), fill=(22, 14, 30, 255))
            d.line((x - 1, y + 16, x + 16, y + 16), fill=(70, 52, 34, 255)); d.line((x + 16, y - 1, x + 16, y + 16), fill=(70, 52, 34, 255))
    for c in range(9):
        x, y = 8 + c * 18, 162
        d.rectangle((x - 1, y - 1, x + 16, y + 16), fill=(52, 36, 24, 255)); d.rectangle((x, y, x + 15, y + 15), fill=(26, 16, 30, 255))
    return im

def button(d, x, y, kind, state):
    w, h = 53, 15
    if kind == 'fuse': fill, edge, hi = [(92, 62, 24), (124, 86, 30), (46, 36, 40)][state], [GOLD_L, (255, 246, 200), (96, 84, 96)][state], [GOLD_L, (255, 250, 220), (110, 98, 110)][state]
    else: fill, edge, hi = [(24, 58, 64), (30, 86, 92), (36, 40, 48)][state], [TEAL, (170, 255, 250), (86, 96, 104)][state], [(160, 255, 250), (220, 255, 252), (100, 110, 116)][state]
    d.rectangle((x, y, x + w - 1, y + h - 1), fill=fill + (255,), outline=edge + (255,)); d.line((x + 1, y + 1, x + w - 2, y + 1), fill=hi + (255,))
    d.line((x + 1, y + h - 2, x + w - 2, y + h - 2), fill=tuple(int(c * 0.6) for c in fill) + (255,))
    if state < 2:
        gl, gr = (VIO, TEAL) if kind == 'fuse' else (TEAL, VIO)
        d.point((x + 2, y + h // 2), fill=gl + (255,)); d.point((x + w - 3, y + h // 2), fill=gr + (255,))

def widgets(cat):
    im = Image.new('RGBA', (256, 128)); d = ImageDraw.Draw(im)
    for st in range(3): button(d, 0, st * 15, 'fuse', st); button(d, 56, st * 15, 'separate', st)
    for x0, col in ((112, OK), (118, KO), (124, (120, 110, 140))):
        for yy_, (a_, b_) in enumerate(((1, 3), (0, 4), (0, 4), (0, 4), (1, 3))): d.line((x0 + a_, yy_, x0 + b_, yy_), fill=col + (255,))
        d.point((x0 + 1, 2), fill=tuple(min(255, c + 70) for c in col) + (255,))
    g = np.zeros((34, 34, 4)); yy, xx = np.mgrid[0:34, 0:34]; dd = np.maximum(np.abs(xx - 16.5), np.abs(yy - 16.5))
    a = np.clip(1 - np.abs(dd - 14) / 3, 0, 1); g[..., :3] = GOLD_L; g[..., 3] = a * 200
    im.alpha_composite(Image.fromarray(g.astype(np.uint8)), (0, 48))
    gh = ImageEnhance.Color(cat).enhance(0.0); gh = ImageEnhance.Brightness(gh).enhance(0.7)
    ga = np.asarray(gh.resize((16, 16), Image.BOX)).copy(); ga[..., 3] = (ga[..., 3] * 0.4).astype(np.uint8)
    im.alpha_composite(Image.fromarray(ga), (40, 48))
    L_ = np.zeros((72, 72, 4)); yy, xx = np.mgrid[0:72, 0:72]; rr = np.hypot(xx - 35.5, yy - 35.5)
    a = np.clip(1 - np.abs(rr - 30.5) / 3.5, 0, 1) * 220 + np.clip(1 - np.abs(rr - 23.5) / 2, 0, 1) * 140
    L_[..., :3] = GOLD_L; L_[..., 3] = np.clip(a, 0, 255)
    im.alpha_composite(Image.fromarray(L_.astype(np.uint8)), (64, 48))
    return im

# ----------------------------------------------------------------- aperçu ×3 (texte + objets comme en jeu)
S = 3
FONT = '/home/claude/kit/out/font/'
def f(sz, w='inter'): return ImageFont.truetype(FONT + w + '.ttf', int(sz * S))
def text(img, xy, t, font, col, shadow=True, center=False):
    d = ImageDraw.Draw(img); x, y = xy[0] * S, xy[1] * S
    if center: x -= d.textlength(t, font=font) / 2
    if shadow: d.text((x + S, y + S), t, font=font, fill=(0, 0, 0, 200))
    d.text((x, y), t, font=font, fill=col + (255,))
def glow(img, x, y, r, col, a=110):
    arr = np.zeros((img.size[1], img.size[0], 4)); yy, xx = np.mgrid[0:img.size[1], 0:img.size[0]]
    dd = np.hypot(xx - x * S, yy - y * S) / (r * S); arr[..., :3] = col; arr[..., 3] = np.clip(1 - dd, 0, 1) ** 2 * a
    img.alpha_composite(Image.fromarray(arr.astype(np.uint8)))
def item(img, it, xy, size=16):
    off = (16 - size) / 2; img.alpha_composite(it.resize((size * S, size * S), Image.NEAREST), (int((xy[0] + off) * S), int((xy[1] + off) * S)))
def preview(tab, bg, wd, A, B, FU, CAT):
    L = LAYOUT['fuse' if tab == 0 else 'separate']; img = bg.crop((0, 0, W_, H_)).copy()
    bx, by = L['button'][:2]; key = 'btn_fuse' if tab == 0 else 'btn_separate'
    u, v = LAYOUT['widgets'][key]['normal']; img.alpha_composite(wd.crop((u, v, u + 53, v + 15)), (bx, by))
    img = img.resize((W_ * S, H_ * S), Image.NEAREST); sl = L['slots']
    if tab == 0:
        glow(img, 27, 41, 16, TEAL, 70); glow(img, 27, 75, 16, VIO, 70); glow(img, 91, 60, 26, GOLD_L, 90); glow(img, 91, 32, 10, GOLD_L, 60)
        item(img, A, sl['shape']); item(img, B, sl['colours']); item(img, CAT, sl['catalyst']); item(img, FU, (sl['result'][0], sl['result'][1]), 24)
        for k, (x, y, al) in L['labels'].items(): text(img, (x, y), k, f(5.5, 'inter_bold' if k == 'Fused relic' else 'inter'), GOLD_L if k == 'Fused relic' else MUT, center=True)
        text(img, L['info_title'], 'Necklace + Necklace', f(5.6, 'inter_bold'), TEAL)
        c = L['checks']
        for i, s in enumerate(c['rows']):
            y = c['y0'] + i * c['dy']; u = LAYOUT['widgets']['check_ok']
            img.alpha_composite(wd.crop((u[0], u[1], u[0] + 5, u[1] + 5)).resize((5 * S, 5 * S), Image.NEAREST), ((c['x_diamond'] - 2) * S, int((y + 1) * S)))
            text(img, (c['x_text'], y), s, f(5.3), (196, 236, 206), False)
        text(img, L['cost']['label'], 'Cost', f(5.3), MUT, False); text(img, L['cost']['value'], '40 PR', f(5.6, 'inter_bold'), GOLD_L)
        text(img, (bx + 26.5, by + 2.5), 'Fuse', f(8, 'cinzel'), (255, 238, 196), center=True)
    else:
        glow(img, 33, 57, 24, GOLD_L, 90); glow(img, 95, 39, 15, TEAL, 70); glow(img, 95, 75, 15, VIO, 70)
        item(img, FU, (sl['fused'][0], sl['fused'][1]), 24); item(img, A, sl['shape_out']); item(img, B, sl['colours_out'])
        text(img, (33, 73), 'Fused relic', f(5.5, 'inter_bold'), GOLD_L, center=True)
        for x, y, t in L['info_lines']: text(img, (x, y), t, f(5.6, 'inter_bold'), TXT)
        text(img, L['cost']['label'], 'Cost', f(5.3), MUT, False); text(img, L['cost']['value'], '20 PR', f(5.6, 'inter_bold'), GOLD_L)
        text(img, (bx + 26.5, by + 2.5), 'Separate', f(7.2, 'cinzel'), (220, 255, 250), center=True)
    text(img, (35, 10.5), 'Fuse', f(6.5, 'cinzel'), GOLD_L if tab == 0 else MUT, center=True)
    text(img, (87, 10.5), 'Separate', f(6.2, 'cinzel'), GOLD_L if tab == 1 else MUT, center=True)
    text(img, (142, 10.5), 'Fusion Astrolabe', f(5.5, 'cinzel'), (190, 170, 220), center=True)
    return img

if __name__ == '__main__':
    CAT = Image.open('/home/claude/fusion/final/fusion_catalyst.png').convert('RGBA')
    A = frame0('/home/claude/fusion/src/necklace_of_tide.png'); B = frame0('/home/claude/fusion/src/necklace_of_the_desert.png'); FU = fuse(A, B)
    bf, bs, wd = background(0), background(1), widgets(CAT)
    bf.save(OUT + 'fusion_astrolabe_fuse.png'); bs.save(OUT + 'fusion_astrolabe_separate.png'); wd.save(OUT + 'fusion_astrolabe_widgets.png')
    json.dump(LAYOUT, open('/home/claude/fusion/final/out/layout_fusion_astrolabe.json', 'w'), indent=1, ensure_ascii=False)
    a, b = preview(0, bf, wd, A, B, FU, CAT), preview(1, bs, wd, A, B, FU, CAT)
    out = Image.new('RGBA', (a.width * 2 + 60, a.height + 220), (10, 8, 14, 255))
    out.alpha_composite(a, (0, 0)); out.alpha_composite(b, (a.width + 60, 0))
    out.alpha_composite(wd.resize((256 * 3 // 2, 128 * 3 // 2), Image.NEAREST), (20, a.height + 20))
    out.save('/home/claude/fusion/final/gui_final_preview.png'); print('ok')
