from renais import *
import designB as DB

SHORT = {
 'survivor': ['Bouclier d\'entrée', 'Second souffle', 'Retour rapide', 'Garde réflexe', 'Dernier rempart', 'Rush lucratif', 'Vie de rab', 'Relance offerte', 'Cartes rares'],
 'merchant': ['Bourse de départ', 'Marchandage', 'Clés offertes', 'Bon rendement', 'Clé chanceuse', 'Éclats des ruines', 'Forge amicale', 'Défi rentable', 'Butin double'],
 'lord': ['Trésor royal', 'Maçons zélés', 'Choix du roi', 'Monolithe solide', 'Début paisible', 'Mentor', 'Récoltes du Calme', 'Réparations', 'Monolithe vivace']}
ROMAN = ['', 'I', 'II', 'III', 'IV', 'V']
INKV = (236, 232, 220); MUTV = (160, 150, 180)

def col(c): return (c[0] << 16) | (c[1] << 8) | c[2]

def header(g, d, hd, L, T, W, title='AUTEL DE RENAISSANCE'):
    DB.frame(d, (L, T, L + W, T + 336), edge=VIO_L, fill=(16, 10, 26, 245))
    d.rectangle((L + 4, T + 4, L + W - 4, T + 27), fill=(30, 18, 46)); d.line((L + 4, T + 28, L + W - 4, T + 28), fill=VIO)
    icon(g, 'nether_star', L + 10, T + 8)
    hd.append(('cz', title, L + 30, T + 8.5, 15, VIO_L))
    # PR
    s = '%d PR' % PR; w = M.width(s) + 26; x = L + W - 32 - w
    d.rectangle((x, T + 8, x + w, T + 23), fill=(44, 20, 66), outline=VIO)
    icon(g, 'experience_bottle', x + 3, T + 8, 14); M.draw(g, x + 20, T + 12, '§d' + s)
    bx = L + W - 26; d.rectangle((bx, T + 8, bx + 18, T + 23), fill=(50, 24, 24), outline=(160, 70, 60)); M.draw(g, bx + 7, T + 12, '§cx')

def marker(d, x, y, state, r=4):
    if state == 'own':
        d.ellipse((x - r, y - r, x + r, y + r), fill=VIO, outline=VIO_L)
        d.line((x - 2, y, x - 1, y + 2), fill=(255, 255, 255)); d.line((x - 1, y + 2, x + 2, y - 2), fill=(255, 255, 255))
    elif state == 'next':
        d.ellipse((x - r - 1, y - r - 1, x + r + 1, y + r + 1), outline=GOLD); d.ellipse((x - 1, y - 1, x + 1, y + 1), fill=GOLD)
    else:
        d.ellipse((x - r, y - r, x + r, y + r), fill=(30, 26, 40), outline=(70, 64, 90))

def rank_band(g, d, hd, x, y, w):
    # médaillon
    cx, cy = x + 16, y + 16
    d.ellipse((cx - 15, cy - 15, cx + 15, cy + 15), fill=(40, 20, 60), outline=GOLD)
    d.ellipse((cx - 12, cy - 12, cx + 12, cy + 12), outline=(140, 100, 40))
    hd.append(('czc', ROMAN[RANK], cx, cy - 7.5, 13, GOLD))
    hd.append(('cz', 'Rang %d · %s' % (RANK, TITLE), x + 38, y + 1, 13, GOLD))
    bw = w - 38 - 130
    d.rectangle((x + 38, y + 20, x + 38 + bw, y + 26), fill=(20, 14, 30), outline=(80, 60, 110))
    d.rectangle((x + 39, y + 21, x + 39 + int((bw - 2) * INV / NEED), y + 25), fill=VIO)
    M.draw(g, x + 38, y + 29, '§7%d / %d PR investis   §a✔ §7horde gagnée' % (INV, NEED), shadow=False)
    # bouton Renaître (pas encore dispo)
    rx = x + w - 122
    d.rectangle((rx, y + 6, rx + 120, y + 26), fill=(40, 28, 20), outline=(120, 90, 60))
    icon(g, 'blaze_powder', rx + 4, y + 8)
    M.draw(g, rx + 24, y + 9, '§8Renaître', shadow=False); M.draw(g, rx + 24, y + 18, '§8encore 60 PR', shadow=False)

def detail(g, d, hd, x, y, w, b, n, state):
    d.rectangle((x, y, x + w, y + 34), fill=(30, 18, 46), outline=GOLD if state == 'next' else VIO)
    d.rectangle((x, y, x + 2, y + 34), fill=GOLD if state == 'next' else VIO)
    bname = dict((k, v) for k, v, _, _ in BR)[b].split(' ', 1)[1]
    hd.append(('cz', '%s · %s' % (SHORT[b][n - 1], bname), x + 8, y + 3, 11, GOLD if state == 'next' else VIO_L))
    M.draw(g, x + 8, y + 19, '§f' + node_txt(b, n), shadow=False)
    if state == 'next':
        s = 'Débloquer · %d PR' % COST[n - 1]; bw = M.width(s) + 12; bx = x + w - bw - 6
        d.rectangle((bx, y + 4, bx + bw, y + 16), fill=(70, 52, 14), outline=GOLD); M.draw(g, bx + 6, y + 6, '§e' + s)

def compose(g, hd):
    out = background(); out.alpha_composite(up(g)); dd = ImageDraw.Draw(out)
    for op in hd:
        _, s, x, y_, px, c = op; f = cz(int(px * SC / 3 * 2.2))
        if op[0] == 'czc': x = x - dd.textlength(s, font=f) / SC / 2
        dd.text((x * SC, y_ * SC), s, font=f, fill=c)
    return out

# ───────── Variante 1 : Atlas violet ─────────
def v1():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W = 24, 12, 592
    header(g, d, hd, L, T, W)
    # navigation verticale
    nx0, nw = L + 7, 100
    d.rectangle((nx0, T + 33, nx0 + nw, T + 330), fill=(12, 8, 20))
    for i, (t, _) in enumerate(TABS):
        y = T + 37 + i * 24; sel = i == 3
        if sel: d.rectangle((nx0 + 2, y, nx0 + nw - 2, y + 20), fill=(60, 30, 90)); d.rectangle((nx0 + 2, y, nx0 + 3, y + 20), fill=VIO_L)
        icon(g, TAB_ICON[i], nx0 + 7, y + 2)
        hd.append(('cz', t, nx0 + 28, y + 5, 10.5, INKV if sel else MUTV))
    cx0 = nx0 + nw + 8; cw = L + W - 8 - cx0
    rank_band(g, d, hd, cx0, T + 34, cw)
    # colonnes
    top = T + 80; colw = (cw - 9) // 4
    for i, (b, nm, ic, c) in enumerate(BR):
        x = cx0 + i * (colw + 3)
        d.rectangle((x, top, x + colw, top + 196), fill=(20, 14, 32), outline=(60, 44, 86))
        icon(g, ic, x + 4, top + 3, 14)
        hd.append(('cz', nm.split(' ', 1)[1], x + 21, top + 4.5, 10.5, INKV))
        s = '%d/9' % NODES[b]; M.draw(g, x + colw - 4 - M.width(s), top + 6, '§8' + s, shadow=False)
        d.line((x + 3, top + 19, x + colw - 3, top + 19), fill=(60, 44, 86))
        for n in range(1, 10):
            y = top + 24 + (n - 1) * 19
            st = 'own' if NODES[b] >= n else 'next' if NODES[b] == n - 1 else 'lock'
            if n < 9:
                d.line((x + 9, y + 4, x + 9, y + 23), fill=VIO if NODES[b] > n else (50, 44, 66))
            if b == 'survivor' and n == 5: d.rectangle((x + 2, y - 3, x + colw - 2, y + 12), fill=(70, 52, 14, 120), outline=GOLD)
            marker(d, x + 9, y + 4, st)
            lab = SHORT[b][n - 1]
            M.draw(g, x + 18, y, ('§f' if st == 'own' else '§e' if st == 'next' else '§8') + lab, shadow=False)
    # Corps
    x = cx0 + 3 * (colw + 3)
    d.rectangle((x, top, x + colw, top + 196), fill=(20, 14, 32), outline=(60, 44, 86))
    icon(g, 'golden_apple', x + 4, top + 3, 14); hd.append(('cz', 'Corps', x + 21, top + 4.5, 10.5, INKV))
    d.line((x + 3, top + 19, x + colw - 3, top + 19), fill=(60, 44, 86))
    for k, (nm, ic, lv, val, cc) in enumerate(STATS):
        y = top + 23 + k * 21
        icon(g, ic, x + 3, y, 12)
        M.draw(g, x + 18, y + 1, '§' + cc + nm, shadow=False)
        for p in range(10):
            px0 = x + 18 + p * 6; d.rectangle((px0, y + 12, px0 + 4, y + 15), fill=VIO_L if p < lv else (40, 34, 54))
        d.rectangle((x + colw - 13, y + 1, x + colw - 4, y + 10), fill=(44, 20, 66), outline=VIO); M.draw(g, x + colw - 10, y + 2, '§d+', shadow=False)
    detail(g, d, hd, cx0, top + 202, cw, 'survivor', 5, 'next')
    hd.append(('cz', '', 0, 0, 1, VIO))
    return compose(g, hd)

# ───────── Variante 2 : Constellations ─────────
def v2():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W = 24, 12, 592
    header(g, d, hd, L, T, W)
    # onglets « gemmes » en haut
    x = L + 8
    for i, (t, _) in enumerate(TABS):
        w = M.width(t) + 30; sel = i == 3
        d.rounded_rectangle((x, T + 32, x + w, T + 49), 4, fill=(66, 32, 98) if sel else (26, 18, 40), outline=VIO_L if sel else (66, 52, 92))
        icon(g, TAB_ICON[i], x + 4, T + 33, 14); M.draw(g, x + 21, T + 37, ('§f' if sel else '§7') + t)
        x += w + 4
    # ciel étoilé de fond (zone des branches)
    zx0, zy0, zx1, zy1 = L + 160, T + 56, L + W - 8, T + 290
    d.rectangle((zx0, zy0, zx1, zy1), fill=(12, 8, 22), outline=(60, 44, 86))
    import random; r = random.Random(3)
    for _ in range(90): d.point((r.randint(zx0 + 2, zx1 - 2), r.randint(zy0 + 2, zy1 - 2)), fill=(r.randint(90, 200),) * 2 + (r.randint(150, 255),))
    # 3 constellations
    cw3 = (zx1 - zx0) // 3
    for i, (b, nm, ic, c) in enumerate(BR):
        bx = zx0 + i * cw3 + 14
        icon(g, ic, bx - 4, zy0 + 5, 14); hd.append(('cz', nm.split(' ', 1)[1], bx + 13, zy0 + 6.5, 10.5, INKV))
        pts = []
        for n in range(1, 10):
            px = bx + 6 + (7 if n % 2 == 0 else 0); py = zy0 + 30 + (n - 1) * 24
            pts.append((px, py))
        for n in range(8):
            (x0, y0), (x1, y1) = pts[n], pts[n + 1]
            d.line((x0, y0, x1, y1), fill=VIO if NODES[b] > n + 1 else (54, 44, 76), width=1)
        for n in range(1, 10):
            px, py = pts[n - 1]; st = 'own' if NODES[b] >= n else 'next' if NODES[b] == n - 1 else 'lock'
            if st == 'own':
                for rr in (8, 6): d.ellipse((px - rr, py - rr, px + rr, py + rr), fill=(168, 85, 247, 40 if rr == 8 else 70))
                d.ellipse((px - 4, py - 4, px + 4, py + 4), fill=(230, 210, 255), outline=VIO_L)
            elif st == 'next':
                d.ellipse((px - 6, py - 6, px + 6, py + 6), outline=GOLD); d.ellipse((px - 3, py - 3, px + 3, py + 3), fill=GOLD)
            else:
                d.ellipse((px - 3, py - 3, px + 3, py + 3), fill=(40, 34, 56), outline=(80, 70, 104))
            lab = SHORT[b][n - 1]
            M.draw(g, px + 9, py - 4, ('§f' if st == 'own' else '§e' if st == 'next' else '§8') + lab, shadow=False)
        if b == 'survivor':
            px, py = pts[4]; d.rectangle((px + 7, py - 6, px + 9 + M.width(SHORT[b][4]) + 2, py + 6), outline=GOLD)
    # colonne gauche : médaillon de rang + Corps en médaillons
    lx = L + 8; lw = 146
    d.rectangle((lx, T + 56, lx + lw, T + 290), fill=(20, 14, 32), outline=(60, 44, 86))
    cx, cy = lx + lw // 2, T + 88
    # anneau de progression
    d.ellipse((cx - 24, cy - 24, cx + 24, cy + 24), outline=(60, 44, 86), width=3)
    d.arc((cx - 24, cy - 24, cx + 24, cy + 24), -90, -90 + 360 * INV / NEED, fill=VIO_L, width=3)
    d.ellipse((cx - 18, cy - 18, cx + 18, cy + 18), fill=(40, 20, 60), outline=GOLD)
    hd.append(('czc', ROMAN[RANK], cx, cy - 10, 17, GOLD))
    hd.append(('czc', TITLE, cx, cy + 28, 12, GOLD))
    s = '%d / %d PR' % (INV, NEED); M.draw(g, cx - M.width(s) // 2, cy + 44, '§7' + s, shadow=False)
    s2 = '§a✔ §7horde gagnée'; M.draw(g, cx - M.width(s2) // 2, cy + 54, s2, shadow=False)
    hd.append(('cz', 'Corps', lx + 6, cy + 68, 10.5, INKV))
    for k, (nm, ic, lv, val, cc) in enumerate(STATS):
        mx = lx + 8 + (k % 4) * 34 + 2; my = cy + 84 + (k // 4) * 34
        d.ellipse((mx, my, mx + 26, my + 26), fill=(30, 20, 46), outline=(60, 44, 86), width=1)
        d.arc((mx, my, mx + 26, my + 26), -90, -90 + 36 * lv, fill=VIO_L, width=2)
        icon(g, ic, mx + 6, my + 5, 14)
        s = str(lv); M.draw(g, mx + 22 - M.width(s), my + 18, '§f' + s)
    # carte de détail + Renaître
    detail(g, d, hd, L + 8, T + 296, W - 140, 'survivor', 5, 'next')
    rx = L + W - 126
    d.rectangle((rx, T + 296, rx + 118, T + 330), fill=(40, 28, 20), outline=(120, 90, 60))
    icon(g, 'blaze_powder', rx + 5, T + 305); M.draw(g, rx + 26, T + 303, '§8Renaître', shadow=False); M.draw(g, rx + 26, T + 314, '§8encore 60 PR', shadow=False)
    return compose(g, hd)

# ───────── Variante 3 : Autel radial ─────────
def v3():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W = 24, 12, 592
    header(g, d, hd, L, T, W)
    # onglets en bas (barre d'autel)
    x = L + 8; ty = T + 312
    for i, (t, _) in enumerate(TABS):
        w = 94; sel = i == 3
        d.rectangle((x, ty, x + w, ty + 18), fill=(66, 32, 98) if sel else (26, 18, 40), outline=VIO_L if sel else (66, 52, 92))
        icon(g, TAB_ICON[i], x + 4, ty + 1); M.draw(g, x + 22, ty + 5, ('§f' if sel else '§7') + t); x += w + 3
    # cercle d'autel
    cx, cy = L + 186, T + 176
    for rr, a in ((124, 30), (122, 60)): d.ellipse((cx - rr, cy - rr, cx + rr, cy + rr), outline=(90, 60, 130, a))
    for rr in (108, 68): d.ellipse((cx - rr, cy - rr, cx + rr, cy + rr), outline=(60, 44, 86))
    # rayons des 3 branches (−90°, 30°, 150°)
    angs = [-90, 30, 150]
    for i, (b, nm, ic, c) in enumerate(BR):
        a = math.radians(angs[i])
        for n in range(1, 10):
            rr = 30 + n * 10
            px, py = cx + rr * math.cos(a), cy + rr * math.sin(a)
            st = 'own' if NODES[b] >= n else 'next' if NODES[b] == n - 1 else 'lock'
            if n < 9:
                r2 = 30 + (n + 1) * 10
                d.line((px, py, cx + r2 * math.cos(a), cy + r2 * math.sin(a)), fill=VIO if NODES[b] > n else (54, 44, 76))
            if st == 'own':
                d.ellipse((px - 6, py - 6, px + 6, py + 6), fill=(168, 85, 247, 60)); d.ellipse((px - 3, py - 3, px + 3, py + 3), fill=(230, 210, 255))
            elif st == 'next':
                d.ellipse((px - 5, py - 5, px + 5, py + 5), outline=GOLD); d.ellipse((px - 2, py - 2, px + 2, py + 2), fill=GOLD)
            else:
                d.ellipse((px - 2, py - 2, px + 2, py + 2), fill=(70, 60, 96))
        ex, ey = cx + 132 * math.cos(a), cy + 132 * math.sin(a)
        icon(g, ic, int(ex - 8), int(ey - 8))
        s = '%d/9' % NODES[b]; M.draw(g, int(ex - M.width(s) / 2), int(ey + 9), '§7' + s, shadow=False)
    # Corps : 8 orbes sur l'anneau extérieur, entre les branches
    for k, (nm, ic, lv, val, cc) in enumerate(STATS):
        a = math.radians(-90 + 15 + k * 45 + (15 if k % 2 else 0))
        a = math.radians([-60, -30, 0+ 60 - 60, 60, 90, 120, 180, 210][k] if False else (-90 + 22 + k * 45))
        px, py = cx + 108 * math.cos(a), cy + 108 * math.sin(a)
        d.ellipse((px - 11, py - 11, px + 11, py + 11), fill=(24, 16, 38), outline=(60, 44, 86))
        d.arc((px - 11, py - 11, px + 11, py + 11), -90, -90 + 36 * lv, fill=VIO_L, width=2)
        icon(g, ic, int(px - 6), int(py - 6), 12)
    # médaillon central
    d.ellipse((cx - 26, cy - 26, cx + 26, cy + 26), fill=(40, 20, 60), outline=GOLD, width=2)
    d.arc((cx - 30, cy - 30, cx + 30, cy + 30), -90, -90 + 360 * INV / NEED, fill=VIO_L, width=2)
    hd.append(('czc', ROMAN[RANK], cx, cy - 12, 19, GOLD))
    # panneau de droite : rang + détail du nœud + Renaître
    px0 = L + 352; pw = L + W - 8 - px0
    d.rectangle((px0, T + 36, px0 + pw, T + 306), fill=(20, 14, 32), outline=(60, 44, 86))
    hd.append(('cz', 'Rang %d · %s' % (RANK, TITLE), px0 + 8, T + 41, 12.5, GOLD))
    M.draw(g, px0 + 8, T + 58, '§7%d / %d PR investis' % (INV, NEED), shadow=False); M.draw(g, px0 + 8, T + 68, '§a✔ §7horde gagnée', shadow=False)
    d.line((px0 + 6, T + 82, px0 + pw - 6, T + 82), fill=(60, 44, 86))
    hd.append(('cz', 'Dernier rempart', px0 + 8, T + 88, 12.5, GOLD))
    M.draw(g, px0 + 8, T + 104, '§8Survivant · nœud 5 / 9', shadow=False)
    y = T + 118
    for ln in M.split('§f' + node_txt('survivor', 5), pw - 16): M.draw(g, px0 + 8, y, ln if ln.startswith('§') else '§f' + ln, shadow=False); y += 10
    s = 'Débloquer · %d PR' % COST[4]; bw = pw - 16
    d.rectangle((px0 + 8, y + 6, px0 + 8 + bw, y + 22), fill=(70, 52, 14), outline=GOLD); M.draw(g, px0 + 8 + bw // 2 - M.width(s) // 2, y + 10, '§e' + s)
    y += 36; d.line((px0 + 6, y, px0 + pw - 6, y), fill=(60, 44, 86)); y += 6
    hd.append(('cz', 'Corps', px0 + 8, y, 10.5, INKV)); y += 14
    for k, (nm, ic, lv, val, cc) in enumerate(STATS[:4]):
        icon(g, ic, px0 + 8, y - 1, 10); M.draw(g, px0 + 22, y, '§' + cc + nm, shadow=False)
        s = '%d/10' % lv; M.draw(g, px0 + pw - 10 - M.width(s), y, '§7' + s, shadow=False); y += 11
    M.draw(g, px0 + 8, y + 2, '§8… survole un orbe pour le détail', shadow=False)
    rx = px0 + 8; ry = T + 280
    d.rectangle((rx, ry, rx + pw - 16, ry + 20), fill=(40, 28, 20), outline=(120, 90, 60))
    icon(g, 'blaze_powder', rx + 4, ry + 2); M.draw(g, rx + 24, ry + 6, '§8Renaître · encore 60 PR', shadow=False)
    return compose(g, hd)

if __name__ == '__main__':
    v1().save('R_v1_atlas.png'); v2().save('R_v2_constellations.png'); v3().save('R_v3_autel.png')
