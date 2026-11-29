"""Style retenu : V1 (onglets à gauche, colonnes lisibles, Corps à crans) + V2 (ciel étoilé, constellations, médaillon à anneau)."""
from renais_v import *
import random

def sidebar(g, d, hd, L, T, sel):
    nx0, nw = L + 7, 100
    d.rectangle((nx0, T + 33, nx0 + nw, T + 330), fill=(12, 8, 20))
    for i, (t, _) in enumerate(TABS):
        y = T + 37 + i * 24; s = i == sel
        if s: d.rectangle((nx0 + 2, y, nx0 + nw - 2, y + 20), fill=(60, 30, 90)); d.rectangle((nx0 + 2, y, nx0 + 3, y + 20), fill=VIO_L)
        icon(g, TAB_ICON[i], nx0 + 7, y + 2)
        hd.append(('cz', t, nx0 + 28, y + 5, 10.5, INKV if s else MUTV))
    # rang en bas de la colonne (médaillon à anneau)
    cx, cy = nx0 + nw // 2, T + 262
    d.ellipse((cx - 22, cy - 22, cx + 22, cy + 22), outline=(60, 44, 86), width=3)
    d.arc((cx - 22, cy - 22, cx + 22, cy + 22), -90, -90 + 360 * INV / NEED, fill=VIO_L, width=3)
    d.ellipse((cx - 16, cy - 16, cx + 16, cy + 16), fill=(40, 20, 60), outline=GOLD)
    hd.append(('czc', ROMAN[RANK], cx, cy - 9, 15, GOLD))
    hd.append(('czc', TITLE, cx, cy + 25, 10.5, GOLD))
    s = '%d/%d PR' % (INV, NEED); M.draw(g, cx - M.width(s) // 2, cy + 39, '§7' + s, shadow=False)
    return nx0 + nw + 8

def stars(d, box, seed=3, n=110):
    r = random.Random(seed); x0, y0, x1, y1 = box
    for _ in range(n):
        c = r.randint(80, 200); d.point((r.randint(x0 + 2, x1 - 2), r.randint(y0 + 2, y1 - 2)), fill=(c, c, min(255, c + 40), r.randint(120, 255)))

def heritage():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W = 24, 12, 592
    header(g, d, hd, L, T, W)
    cx0 = sidebar(g, d, hd, L, T, 3); cw = L + W - 8 - cx0
    # bandeau : titre de l'onglet + Renaître
    hd.append(('cz', 'Héritage', cx0, T + 34, 15, VIO_L))
    M.draw(g, cx0, T + 52, '§7Bonus permanents, remis à zéro à chaque Renaissance.', shadow=False)
    rx = cx0 + cw - 122
    d.rectangle((rx, T + 34, rx + 120, T + 56), fill=(40, 28, 20), outline=(120, 90, 60))
    icon(g, 'blaze_powder', rx + 4, T + 37); M.draw(g, rx + 24, T + 37, '§8Renaître', shadow=False); M.draw(g, rx + 24, T + 46, '§8encore 60 PR', shadow=False)
    # ciel des branches
    top = T + 64; colw = (cw - 9) // 4
    sky = (cx0, top, cx0 + 3 * (colw + 3) - 3, top + 214)
    d.rectangle(sky, fill=(10, 6, 20), outline=(60, 44, 86)); stars(d, sky)
    for i, (b, nm, ic, c) in enumerate(BR):
        x = cx0 + i * (colw + 3)
        if i:
            for yy in range(top + 4, top + 210, 3): d.point((x - 2, yy), fill=(50, 40, 70))
        icon(g, ic, x + 4, top + 4, 14)
        hd.append(('cz', nm.split(' ', 1)[1], x + 21, top + 5.5, 10.5, INKV))
        s = '%d/9' % NODES[b]; M.draw(g, x + colw - 4 - M.width(s), top + 7, '§8' + s, shadow=False)
        pts = [(x + 9 + (4 if n % 2 == 0 else 0), top + 30 + (n - 1) * 20) for n in range(1, 10)]
        for n in range(8):
            (a0, b0), (a1, b1) = pts[n], pts[n + 1]
            d.line((a0, b0, a1, b1), fill=VIO if NODES[b] > n + 1 else (54, 44, 76))
        for n in range(1, 10):
            px, py = pts[n - 1]; st = 'own' if NODES[b] >= n else 'next' if NODES[b] == n - 1 else 'lock'
            if b == 'survivor' and n == 5:
                d.rectangle((x + 2, py - 7, x + colw - 3, py + 7), fill=(70, 52, 14, 110), outline=GOLD)
            if st == 'own':
                for rr, a in ((7, 35), (5, 70)): d.ellipse((px - rr, py - rr, px + rr, py + rr), fill=(168, 85, 247, a))
                d.ellipse((px - 3, py - 3, px + 3, py + 3), fill=(232, 214, 255), outline=VIO_L)
            elif st == 'next':
                d.ellipse((px - 5, py - 5, px + 5, py + 5), outline=GOLD); d.ellipse((px - 2, py - 2, px + 2, py + 2), fill=GOLD)
            else:
                d.ellipse((px - 2, py - 2, px + 2, py + 2), fill=(44, 38, 60), outline=(84, 74, 108))
            M.draw(g, px + 9, py - 4, ('§f' if st == 'own' else '§e' if st == 'next' else '§8') + SHORT[b][n - 1], shadow=False)
    # Corps
    x = cx0 + 3 * (colw + 3)
    d.rectangle((x, top, x + colw, top + 214), fill=(20, 14, 32), outline=(60, 44, 86))
    icon(g, 'golden_apple', x + 4, top + 4, 14); hd.append(('cz', 'Corps', x + 21, top + 5.5, 10.5, INKV))
    d.line((x + 3, top + 21, x + colw - 3, top + 21), fill=(60, 44, 86))
    for k, (nm, ic, lv, val, cc) in enumerate(STATS):
        y = top + 26 + k * 23
        icon(g, ic, x + 3, y, 12)
        M.draw(g, x + 18, y + 1, '§' + cc + nm, shadow=False)
        for p in range(10):
            px0 = x + 18 + p * 6; d.rectangle((px0, y + 12, px0 + 4, y + 15), fill=VIO_L if p < lv else (40, 34, 54))
        d.rectangle((x + colw - 13, y + 1, x + colw - 4, y + 10), fill=(44, 20, 66), outline=VIO); M.draw(g, x + colw - 10, y + 2, '§d+', shadow=False)
    detail(g, d, hd, cx0, top + 220, cw, 'survivor', 5, 'next')
    return compose(g, hd)

# ───────── Sacrifice ─────────
RAR = {'c': ('Commun', (157, 157, 151), '10 → 1 PR'), 'r': ('Rare', (58, 179, 218), '3 → 1 PR'), 'e': ('Épique', (168, 85, 247), '1 → 1 PR'),
       'l': ('Légendaire', (233, 194, 90), '1 → 3 PR')}
INV_ITEMS = [  # (item, quantité, rareté, sélectionné)
    ('rotten_flesh', 64, 'c', 64), ('bone', 37, 'c', 30), ('string', 18, 'c', 0), ('gunpowder', 22, 'c', 0), ('arrow', 48, None, 0), ('cooked_beef', 12, None, 0),
    ('bread', 40, None, 0), ('ender_pearl', 6, 'r', 6), ('blaze_rod', 4, 'r', 0),
    ('diamond', 3, 'e', 2), ('emerald', 14, 'r', 0), ('iron_ingot', 25, 'c', 0), ('gold_ingot', 9, 'c', 0), ('grace_shard', 7, 'r', 0), ('taint_shard', 3, 'r', 0),
    ('nether_star', 1, 'l', 1), ('totem_of_undying', 1, 'e', 0), ('', 0, None, 0),
    ('', 0, None, 0), ('spider_eye', 9, 'c', 0), ('phantom_membrane', 5, 'r', 5), ('ghast_tear', 2, 'e', 0), ('', 0, None, 0), ('', 0, None, 0), ('', 0, None, 0), ('', 0, None, 0), ('', 0, None, 0),
    ('diamond_sword', 1, None, 0), ('iron_pickaxe', 1, None, 0), ('bow', 1, None, 0), ('cooked_beef', 20, None, 0), ('apple', 30, None, 0), ('', 0, None, 0), ('', 0, None, 0), ('', 0, None, 0), ('', 0, None, 0)]

def sacrifice():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W = 24, 12, 592
    header(g, d, hd, L, T, W)
    cx0 = sidebar(g, d, hd, L, T, 0); cw = L + W - 8 - cx0
    hd.append(('cz', 'Sacrifice', cx0, T + 34, 15, VIO_L))
    M.draw(g, cx0, T + 52, '§7Offre tes objets à l\'autel contre des PR. Clic : tout · clic droit : 1.', shadow=False)
    # grille d'inventaire (3 rangées + barre rapide séparée)
    C = 24; gx = cx0 + 4; gy = T + 68
    d.rectangle((gx - 4, gy - 4, gx + 9 * C + 3, gy + 4 * C + 9), fill=(10, 6, 20), outline=(60, 44, 86))
    for i, (it, q, r, s) in enumerate(INV_ITEMS):
        row, colm = i // 9, i % 9
        x = gx + colm * C; y = gy + row * C + (6 if row == 3 else 0)
        rc = RAR[r][1] if r else None
        d.rectangle((x, y, x + C - 2, y + C - 2), fill=(70, 30, 110) if s else (28, 22, 40), outline=rc if rc else (44, 38, 60))
        if s:
            d.rectangle((x - 1, y - 1, x + C - 1, y + C - 1), outline=VIO_L)
        if it:
            icon(g, it, x + 2, y + 2)
            if q > 1 or s:
                t = str(s) if s else str(q)
                M.draw(g, x + C - 2 - M.width(t), y + C - 9, ('§d' if s else '§f') + t)
            if r is None: g.alpha_composite(Image.new('RGBA', (C - 1, C - 1), (8, 4, 14, 150)), (x, y))
    # légende des raretés
    ly = gy + 4 * C + 14
    x = gx - 4
    for k in 'creL'.lower():
        nm, c, rate = RAR[k]
        d.rectangle((x, ly + 1, x + 6, ly + 7), outline=c); M.draw(g, x + 9, ly, '§7' + nm, shadow=False); x += M.width(nm) + 14
    M.draw(g, gx - 4, ly + 12, '§8Assombri : non sacrifiable', shadow=False)
    M.draw(g, gx - 4, ly + 22, '§8Armure et main secondaire : jamais prises', shadow=False)
    # panneau Offrande (droite)
    px0 = gx + 9 * C + 12; pw = cx0 + cw - px0
    d.rectangle((px0, gy - 4, px0 + pw, T + 330), fill=(20, 14, 32), outline=(60, 44, 86))
    hd.append(('cz', 'Offrande', px0 + 8, gy, 12, INKV))
    y = gy + 18
    tot = 0
    for k, n, pr in (('c', 94, 9), ('r', 11, 3), ('e', 2, 2), ('l', 1, 3)):
        nm, c, rate = RAR[k]
        d.rectangle((px0 + 8, y + 1, px0 + 14, y + 7), fill=c)
        M.draw(g, px0 + 19, y, '§f%d× ' % n + '§7' + nm, shadow=False)
        s = '+%d PR' % pr; M.draw(g, px0 + pw - 8 - M.width(s), y, '§d' + s, shadow=False)
        M.draw(g, px0 + 19, y + 10, '§8' + rate + (' · 4 non utilisés' if k == 'c' else ''), shadow=False)
        y += 24; tot += pr
    d.line((px0 + 6, y, px0 + pw - 6, y), fill=(60, 44, 86)); y += 6
    hd.append(('cz', 'Total', px0 + 8, y, 12, INKV)); s = '+%d PR' % tot
    hd.append(('cz', s, px0 + pw - 8 - 30, y - 1, 14, VIO_L))
    y += 22
    # boutons
    d.rectangle((px0 + 8, y, px0 + 8 + 44, y + 16), fill=(30, 20, 46), outline=(80, 60, 110)); M.draw(g, px0 + 30 - M.width('Tout') // 2, y + 4, '§7Tout')
    d.rectangle((px0 + 56, y, px0 + 100, y + 16), fill=(30, 20, 46), outline=(80, 60, 110)); M.draw(g, px0 + 78 - M.width('Vider') // 2, y + 4, '§7Vider')
    y += 22
    d.rectangle((px0 + 8, y, px0 + pw - 8, y + 26), fill=(80, 30, 120), outline=VIO_L)
    icon(g, 'bone', px0 + 12, y + 5)
    hd.append(('cz', 'Sacrifier · %d PR' % tot, px0 + 32, y + 6.5, 12, (255, 240, 255)))
    M.draw(g, px0 + 8, y + 31, '§8Deuxième clic pour confirmer', shadow=False)
    return compose(g, hd)

if __name__ == '__main__':
    heritage().save('R_final_heritage.png'); sacrifice().save('R_final_sacrifice.png')
