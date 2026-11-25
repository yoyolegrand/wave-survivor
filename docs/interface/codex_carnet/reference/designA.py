"""Proposition A — « Grimoire » : livre ouvert, parchemin, encre, marque-pages par chapitre."""
from blocks import *
import random
PAPER, PAPER_D, LEATHER, LEATHER_D, GILT = (233, 216, 176), (205, 182, 138), (92, 52, 34), (58, 30, 20), (214, 176, 92)
INKC = {'7': 0x4A3524, 'f': 0x1E120A, '6': 0x8A2E12, 'e': 0x7A4A00, '8': 0x8A7658, 'a': 0x2E6A1E, 'c': 0x9A2418, 'b': 0x1F5F66}
RIB = [(150, 40, 40), (60, 90, 150), (110, 60, 150), (180, 140, 40), (50, 110, 60), (40, 120, 120), (120, 90, 60)]

def ink():
    old = dict(M.COL); M.COL.update(INKC); return old

def parchment(d, box, seed=1):
    rnd = random.Random(seed); x0, y0, x1, y1 = box
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            e = min(x - x0, x1 - x, y - y0, y1 - y)
            k = 1 - 0.10 * max(0, (6 - e)) / 6 + rnd.uniform(-0.025, 0.025)
            d.point((x, y), fill=tuple(int(c * k) for c in PAPER))

def codex_A(page='conquest_banners'):
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W, H = 34, 12, 556, 336
    # couverture cuir
    d.rectangle((L, T, L + W, T + H), fill=LEATHER, outline=LEATHER_D)
    d.rectangle((L + 2, T + 2, L + W - 2, T + H - 2), outline=(120, 72, 44))
    for cx, cy in ((L, T), (L + W - 9, T), (L, T + H - 9), (L + W - 9, T + H - 9)):
        d.rectangle((cx, cy, cx + 9, cy + 9), fill=GILT, outline=(120, 90, 40)); d.rectangle((cx + 3, cy + 3, cx + 6, cy + 6), fill=(150, 110, 50))
    # pages
    mid = L + W // 2
    LP = (L + 8, T + 7, mid - 2, T + H - 7); RP = (mid + 2, T + 7, L + W - 8, T + H - 7)
    parchment(d, LP, 1); parchment(d, RP, 2)
    for k in range(8):   # ombre de reliure
        a = int(70 * (1 - k / 8))
        d.line((mid - 2 - k, T + 7, mid - 2 - k, T + H - 7), fill=(120, 90, 50, a)); d.line((mid + 2 + k, T + 7, mid + 2 + k, T + H - 7), fill=(120, 90, 50, a))
    d.rectangle((mid - 2, T + 5, mid + 2, T + H - 5), fill=LEATHER_D)
    # marque-pages (chapitres) sur la tranche droite
    for i, (name, ic, pages) in enumerate(CHAPTERS):
        ry = T + 22 + i * 40; sel = page in pages; c = RIB[i]
        x0 = L + W - 2; x1 = x0 + (22 if sel else 16)
        d.rectangle((x0, ry, x1, ry + 30), fill=c, outline=tuple(int(v * 0.6) for v in c))
        d.polygon([(x1, ry + 30), (x1 - 4, ry + 26), (x1, ry + 22)], fill=(0, 0, 0, 0))
        g.alpha_composite(item(ic).resize((12, 12), Image.LANCZOS if item(ic).width > 16 else Image.NEAREST), (x0 + (6 if sel else 3), ry + 9))
    old = ink()
    # ── Page gauche : chapitre ──
    lx, lw = LP[0] + 14, LP[2] - LP[0] - 28
    hd.append(('cz', 'CODEX', lx, T + 14, 10, (138, 46, 18)))
    M.draw(g, LP[2] - 14 - M.width('§8chapitre IV'), T + 17, '§8chapitre IV', shadow=False)
    d.line((lx, T + 28, LP[2] - 14, T + 28), fill=(150, 110, 70))
    g.alpha_composite(item('conquest_seal').resize((16, 16), Image.LANCZOS), (lx, T + 33))
    hd.append(('cz', 'La Conquête', lx + 21, T + 33.5, 15, (30, 18, 10)))
    y = T + 58
    for p in CHAPTERS[3][2]:
        sel = p == page
        icn = item(PAGE_ICON.get(p, 'paper'))
        g.alpha_composite(icn.resize((12, 12), Image.LANCZOS if icn.width > 16 else Image.NEAREST), (lx + 6, y - 1))
        lab = TXT['toc'][p].replace('de la Conquête', '').strip()
        M.draw(g, lx + 22, y + 1, ('§f§l' if sel else '§7') + lab, shadow=False)
        dots = '§8' + '.' * 40
        if sel:
            d.polygon([(lx - 2, y + 1), (lx + 3, y + 4), (lx - 2, y + 7)], fill=(154, 36, 24))
            d.line((lx + 22, y + 10, lx + 22 + M.width('§l' + lab), y + 10), fill=(154, 36, 24))
        y += 15
    # illustration : 3 étendards suspendus
    iy = y + 14
    d.line((lx + 10, iy + 3, LP[2] - 24, iy + 3), fill=(110, 80, 50))
    for k, b in enumerate(['warrior', 'archer', 'mage']):
        im = mini_banner(b, DESIGNS[b]); bx = lx + 18 + k * ((lw - 40) // 3) + 4
        g.alpha_composite(im, (bx, iy))
    M.draw(g, lx + lw // 2 - M.width('§8Les trois étendards de départ') // 2, iy + 82, '§8Les trois étendards de départ', shadow=False)
    M.draw(g, (LP[0] + LP[2]) // 2 - M.width('§8— 31 —') // 2, LP[3] - 14, '§8— 31 —', shadow=False)
    # ── Page droite : contenu ──
    rx, rw = RP[0] + 14, RP[2] - RP[0] - 28
    hd.append(('cz', 'Étendards de la Conquête', rx, T + 13, 14, (30, 18, 10)))
    y = T + 32
    d.line((rx, y, rx + rw, y), fill=(150, 110, 70)); d.rectangle((rx + rw // 2 - 2, y - 2, rx + rw // 2 + 2, y + 2), fill=(154, 36, 24))
    y += 6
    # lettrine
    hd.append(('cz', 'T', rx, y - 1, 22, (154, 36, 24)))
    txt = "§7on étendard est ta §fclasse§7 pour la partie : un kit de départ, un passif, des traits au choix et une maîtrise."
    ls = M.split(txt, rw - 16)
    for i, ln in enumerate(ls):
        M.draw(g, rx + (16 if i < 2 else 0), y + 2 + i * 10, ln if i == 0 else '§7' + ln, shadow=False)
    y += 2 + len(ls) * 10 + 6
    hd.append(('cz', 'Déblocage', rx, y, 11, (138, 46, 18))); y += 14
    for b in BANNER_IDS:
        e = emblem(b); g.alpha_composite(e.resize((10, 10), Image.LANCZOS if e.width > 16 else Image.NEAREST), (rx + 2, y - 1))
        M.draw(g, rx + 16, y, '§f' + BANNER_FR[b], shadow=False)
        u = UNLOCK[b]; uw = M.width(u); nx = rx + 16 + M.width(BANNER_FR[b]) + 3
        for xx in range(nx, rx + rw - uw - 3, 3): d.point((xx, y + 6), fill=(150, 120, 80))
        M.draw(g, rx + rw - uw, y, ('§a' if 'départ' in u else '§7') + u, shadow=False)
        y += 11
    y += 5
    hd.append(('cz', 'Niveaux', rx, y, 11, (138, 46, 18))); y += 15
    step = (rw - 22) / 9
    d.line((rx + 8, y + 5, rx + rw - 12, y + 5), fill=(150, 120, 80))
    for i, (n, lab, kind) in enumerate(LEVELS):
        nx = int(rx + 8 + step * i)
        col = {'star': (31, 95, 102), 'up': (46, 106, 30), 'chest': (122, 74, 0), 'silver': (110, 110, 120), 'crown': (154, 36, 24)}.get(kind, (120, 100, 80))
        r = 5 if n < 10 else 7
        d.ellipse((nx - r, y + 5 - r, nx + r, y + 5 + r), fill=PAPER, outline=col)
        s = str(n)
        M.draw(g, nx - M.width(s) // 2 + 1, y + 2, s, (col[0] << 16) | (col[1] << 8) | col[2], shadow=False)
    y += 14
    legend = '§b○ trait  §a○ passif  §e○ kit  §8○ argent  §c○ maîtrise'
    M.draw(g, rx + rw // 2 - M.width(legend) // 2, y, legend, shadow=False)
    y += 16
    # note en marge (encre rouge, cadre « croquis »)
    d.rectangle((rx, y, rx + rw, y + 30), fill=(240, 226, 190), outline=(154, 36, 24))
    d.line((rx + 2, y + 31, rx + rw + 1, y + 31), fill=(190, 150, 110)); d.line((rx + rw + 1, y + 2, rx + rw + 1, y + 31), fill=(190, 150, 110))
    M.draw(g, rx + 6, y + 4, '§c✎ Note', shadow=False)
    M.draw(g, rx + 6, y + 15, '§7Écran des étendards : touche', shadow=False)
    kx = rx + 6 + M.width('§7Écran des étendards : touche') + 4
    d.rectangle((kx, y + 13, kx + 10, y + 23), fill=(250, 244, 226), outline=(74, 53, 36)); M.draw(g, kx + 3, y + 15, '§fV', shadow=False)
    M.draw(g, (RP[0] + RP[2]) // 2 - M.width('§8— 32 —') // 2, RP[3] - 14, '§8— 32 —', shadow=False)
    # coin de page à tourner + flèches
    d.polygon([(RP[2] - 10, RP[3]), (RP[2], RP[3]), (RP[2], RP[3] - 10)], fill=PAPER_D)
    M.draw(g, RP[2] - 24, RP[3] - 14, '§6▶', shadow=False); M.draw(g, LP[0] + 10, LP[3] - 14, '§6◀', shadow=False)
    M.COL.clear(); M.COL.update(old)
    out = background(); out.alpha_composite(up(g)); dd = ImageDraw.Draw(out)
    for op in hd:
        _, s, x, y_, px, col = op; dd.text((x * SC, y_ * SC), s, font=cz(int(px * SC / 3 * 2.2)), fill=col)
    return out

if __name__ == '__main__':
    codex_A().save('A_codex.png')
