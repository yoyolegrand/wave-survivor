"""Rendu de texte à la police bitmap de Minecraft 1.20.1 (ascii + accented + nonlatin), codes §, gras, ombre."""
from PIL import Image
import json
R = '/home/claude/codex/src/assets/minecraft/'
COL = {'0': 0x000000, '1': 0x0000AA, '2': 0x00AA00, '3': 0x00AAAA, '4': 0xAA0000, '5': 0xAA00AA, '6': 0xFFAA00, '7': 0xAAAAAA,
       '8': 0x555555, '9': 0x5555FF, 'a': 0x55FF55, 'b': 0x55FFFF, 'c': 0xFF5555, 'd': 0xFF55FF, 'e': 0xFFFF55, 'f': 0xFFFFFF}
GLYPH = {}
def _load():
    d = json.load(open(R + 'font/include/default.json'))
    for p in d['providers']:
        if p['type'] != 'bitmap': continue
        img = Image.open(R + 'textures/' + p['file'].split(':')[1]).convert('RGBA')
        rows = p['chars']; cw = img.width // len(rows[0]); ch = img.height // len(rows)
        height = p.get('height', 8); ascent = p['ascent']; scale = height / ch
        for j, row in enumerate(rows):
            for i, c in enumerate(row):
                if c in GLYPH or c == '\u0000': continue
                g = img.crop((i * cw, j * ch, (i + 1) * cw, (j + 1) * ch))
                bb = g.getbbox()
                w = 0 if bb is None else bb[2]
                if scale != 1: g = g.resize((max(1, round(cw * scale)), max(1, round(ch * scale))), Image.NEAREST); w = round(w * scale)
                GLYPH[c] = (g, w + 1, 7 - ascent)
_load()

def width(s):
    w, i, bold = 0, 0, False
    while i < len(s):
        c = s[i]
        if c == '§' and i + 1 < len(s):
            k = s[i + 1]; bold = True if k == 'l' else (False if k in COL or k == 'r' else bold); i += 2; continue
        if c == ' ': w += 4
        elif c in GLYPH: w += GLYPH[c][1] + (1 if bold else 0)
        else: w += 6
        i += 1
    return w

def draw(im, x, y, s, color=0xFFFFFF, shadow=True):
    """Dessine à l'échelle 1 (unités GUI) sur im."""
    def run(ox, oy, dark):
        cx, col, bold, i = ox, color, False, 0
        while i < len(s):
            c = s[i]
            if c == '§' and i + 1 < len(s):
                k = s[i + 1].lower()
                if k in COL: col, bold = COL[k], False
                elif k == 'l': bold = True
                elif k == 'r': col, bold = color, False
                i += 2; continue
            if c == ' ': cx += 4; i += 1; continue
            g = GLYPH.get(c)
            if g is None: cx += 6; i += 1; continue
            gi, adv, dy = g
            rgb = col if not dark else ((col >> 16 & 255) // 4 << 16 | (col >> 8 & 255) // 4 << 8 | (col & 255) // 4)
            tint = Image.new('RGBA', gi.size, ((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 255))
            m = gi.split()[3]
            for bx in ([0, 1] if bold else [0]):
                im.paste(tint, (cx + bx, oy + dy), m)
            cx += adv + (1 if bold else 0); i += 1
        return cx
    if shadow: run(x + 1, y + 1, True)
    return run(x, y, False)

def split(s, maxw):
    """Coupe en lignes (en conservant le dernier code couleur au début de chaque ligne)."""
    words = s.split(' '); lines = []; cur = ''; last = ''
    for w in words:
        t = (cur + ' ' + w) if cur else w
        if width(t) > maxw and cur:
            lines.append(cur)
            # code actif
            import re
            codes = re.findall('§[0-9a-fklr]', cur)
            last = ''.join(codes[-2:]) if codes else ''
            cur = last + w
        else: cur = t
    lines.append(cur)
    return lines
