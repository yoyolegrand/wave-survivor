"""Proposition B — « Atlas sombre », dans le style des écrans de la Conquête (cadres, or, Cinzel)."""
from blocks import *
PAGE_ICON['difficulty'] = 'bone'
GOLD, GOLD_D, TEAL = (233, 194, 90), (150, 112, 40), (64, 214, 200)
INK, MUT = (236, 232, 220), (150, 156, 175)

def frame(d, box, edge=GOLD, fill=(14, 17, 28, 245), inner=True):
    x0, y0, x1, y1 = box
    d.rectangle(box, fill=fill)
    d.rectangle(box, outline=(6, 7, 12))
    d.rectangle((x0 + 1, y0 + 1, x1 - 1, y1 - 1), outline=edge)
    if inner: d.rectangle((x0 + 3, y0 + 3, x1 - 3, y1 - 3), outline=tuple(int(c * 0.45) for c in edge))
    for cx, cy in ((x0 + 1, y0 + 1), (x1 - 1, y0 + 1), (x0 + 1, y1 - 1), (x1 - 1, y1 - 1)):   # coins en losange
        for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)): d.point((cx + dx, cy + dy), fill=(255, 230, 150))

def ornament(d, x0, x1, y, col=GOLD_D):
    m = (x0 + x1) // 2
    d.line((x0, y, m - 6, y), fill=col); d.line((m + 6, y, x1, y), fill=col)
    for k in range(4): d.line((m - 3 + k, y - k, m + 3 - k, y - k), fill=GOLD); d.line((m - 3 + k, y + k, m + 3 - k, y + k), fill=GOLD)

def paste_item(g, name, x, y, size=16):
    im = item(name) if isinstance(name, str) else name
    g.alpha_composite(im.resize((size, size), Image.NEAREST if im.width <= size else Image.LANCZOS), (x, y))

def codex_B(page='conquest_banners'):
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g)
    hd = []          # (fonction de dessin HD)
    L, T, W, H = 36, 14, 568, 332
    frame(d, (L, T, L + W, T + H))
    # En-tête
    d.rectangle((L + 4, T + 4, L + W - 4, T + 27), fill=(22, 26, 42))
    d.line((L + 4, T + 28, L + W - 4, T + 28), fill=GOLD_D)
    paste_item(g, 'book', L + 10, T + 8)
    hd.append(('cz', 'CODEX', L + 30, T + 7.5, 22, GOLD))
    # recherche
    sx = L + 170; d.rectangle((sx, T + 9, sx + 190, T + 22), fill=(10, 12, 20), outline=(70, 76, 98))
    d.ellipse((sx + 5, T + 11, sx + 11, T + 17), outline=MUT); d.line((sx + 10, T + 16, sx + 13, T + 19), fill=MUT)
    M.draw(g, sx + 17, T + 12, '§8Rechercher dans le Codex…', shadow=False)
    # boutons ◀ ▶ et fermer
    for i, s in enumerate(['◀', '▶']):
        bx = L + W - 74 + i * 22; d.rectangle((bx, T + 8, bx + 18, T + 23), fill=(30, 34, 50), outline=GOLD_D)
        M.draw(g, bx + 6, T + 12, '§6' + s)
    bx = L + W - 26; d.rectangle((bx, T + 8, bx + 18, T + 23), fill=(50, 24, 24), outline=(160, 70, 60)); M.draw(g, bx + 7, T + 12, '§cx')

    # Sommaire par chapitres
    SX, SW = L + 8, 150
    d.rectangle((SX, T + 33, SX + SW, T + H - 8), fill=(10, 12, 20))
    y = T + 36
    for name, ic, pages in CHAPTERS:
        open_ = page in pages
        d.rectangle((SX + 2, y, SX + SW - 2, y + 16), fill=(40, 34, 18) if open_ else (20, 24, 38))
        if open_: d.rectangle((SX + 2, y, SX + 3, y + 16), fill=GOLD)
        paste_item(g, ic, SX + 6, y)
        hd.append(('cz', name, SX + 26, y + 3.2, 11.5, GOLD if open_ else INK))
        M.draw(g, SX + SW - 8 - M.width(('▾' if open_ else '▸')), y + 4, ('§6▾' if open_ else '§8▸'))
        cnt = str(len(pages))
        if not open_: M.draw(g, SX + SW - 18 - M.width(cnt), y + 4, '§8' + cnt, shadow=False)
        y += 18
        if open_:
            for p in pages:
                sel = p == page
                if sel: d.rectangle((SX + 10, y, SX + SW - 4, y + 13), fill=(233, 194, 90, 60), outline=(233, 194, 90, 140))
                paste_item(g, item(PAGE_ICON.get(p, 'paper')).resize((12, 12), Image.LANCZOS), SX + 13, y + 1, 12)
                lab = TXT['toc'][p].replace('de la Conquête', '').strip()
                M.draw(g, SX + 28, y + 3, ('§f' if sel else '§7') + lab)
                y += 14
            y += 3
    # Contenu
    CX, CW = SX + SW + 10, L + W - (SX + SW + 10) - 14
    M.draw(g, CX, T + 34, '§8La Conquête  ›  §72 / 5', shadow=False)
    hd.append(('cz', 'Étendards de la Conquête', CX, T + 43, 17, GOLD))
    ornament(d, CX, CX + CW, T + 61)
    # Bandeau des 8 étendards (rendus réels)
    bandY = T + 66
    d.rectangle((CX, bandY, CX + CW, bandY + 64), fill=(20, 24, 40), outline=(40, 46, 66))
    for k in range(64): d.line((CX + 1, bandY + 1 + k, CX + CW - 1, bandY + 1 + k), fill=(int(20 + 10 * k / 64), int(24 + 6 * k / 64), int(40 + 8 * k / 64)))
    slot = CW / 8
    for i, b in enumerate(BANNER_IDS):
        bx = CX + int(slot * i + slot / 2)
        hd.append(('banner', b, bx, bandY + 3))
        hd.append(('czc', BANNER_FR[b], bx, bandY + 54.5, 8.5, INK if i < 3 else MUT))
    y = bandY + 70
    for ln in M.split(INTRO + " §7Écran : touche ", CW)[:2]: M.draw(g, CX, y, ln); y += 10
    # puce clavier [V]
    kx = CX + M.width(M.split(INTRO + " §7Écran : touche ", CW)[-1]) + 2
    d.rectangle((kx, y - 11, kx + 10, y - 1), fill=(60, 64, 80), outline=(200, 200, 210)); d.line((kx + 1, y - 2, kx + 9, y - 2), fill=(30, 32, 40))
    M.draw(g, kx + 3, y - 9, '§fV', shadow=False)
    y += 4
    # Déblocage : tableau 2 colonnes
    hd.append(('cz', 'Déblocage', CX, y, 12.5, GOLD)); y += 14
    colw = CW // 2
    for i, b in enumerate(BANNER_IDS):
        cx = CX + (i // 4) * colw; cy = y + (i % 4) * 13
        d.rectangle((cx, cy, cx + colw - 4, cy + 11), fill=(22, 26, 42) if (i % 2 == 0) else (18, 21, 34))
        g.alpha_composite(emblem(b).resize((10, 10), Image.LANCZOS if emblem(b).width > 16 else Image.NEAREST), (cx + 2, cy + 1))
        M.draw(g, cx + 15, cy + 2, '§f' + BANNER_FR[b], shadow=False)
        u = UNLOCK[b]; M.draw(g, cx + colw - 8 - M.width(u), cy + 2, ('§a' if 'départ' in u else '§7') + u, shadow=False)
    y += 4 * 13 + 6
    # Frise des niveaux
    hd.append(('cz', 'Niveaux 1 à 10', CX, y, 12.5, GOLD)); y += 16
    step = (CW - 44) / 9
    d.line((CX + 16, y + 6, CX + CW - 28, y + 6), fill=(70, 76, 98), width=1)
    for i, (n, lab, kind) in enumerate(LEVELS):
        nx = int(CX + 16 + step * i)
        col = {'star': (64, 214, 200), 'up': (120, 200, 90), 'chest': (200, 160, 80), 'silver': (195, 203, 217), 'crown': GOLD}.get(kind, (110, 116, 136))
        d.ellipse((nx - 7, y - 1, nx + 7, y + 13), fill=(14, 17, 28), outline=col)
        s = str(n); M.draw(g, nx - M.width(s) // 2 + 1, y + 3, s, ((col[0] << 16) | (col[1] << 8) | col[2]), shadow=False)
        M.draw(g, nx - M.width(lab) // 2, y + 15, '§7' + lab, shadow=False)
    y += 30
    # Encadré astuce
    d.rectangle((CX, y, CX + CW, y + 24), fill=(14, 40, 40), outline=(40, 140, 130))
    d.rectangle((CX, y, CX + 2, y + 24), fill=TEAL)
    M.draw(g, CX + 8, y + 3, '§bAstuce', shadow=False)
    M.draw(g, CX + 8, y + 13, '§7Les maîtrises actives se lancent avec la touche d\'étendard.', shadow=False)
    # barre de défilement
    d.rectangle((L + W - 9, T + 34, L + W - 7, T + H - 10), fill=(40, 44, 60)); d.rectangle((L + W - 9, T + 34, L + W - 7, T + 150), fill=GOLD_D)
    # Composition HD
    out = background(); out.alpha_composite(up(g)); dd = ImageDraw.Draw(out)
    for op in hd:
        if op[0] == 'cz':
            _, s, x, y_, px, col = op; dd.text((x * SC, y_ * SC), s, font=cz(int(px * SC / 3 * 2.2)), fill=col)
        elif op[0] == 'czc':
            _, s, x, y_, px, col = op; f = cz(int(px * SC / 3 * 2.2)); w = dd.textlength(s, font=f)
            dd.text((x * SC - w / 2, y_ * SC), s, font=f, fill=col)
        elif op[0] == 'banner':
            _, b, bx, by = op
            im = mini_banner(b, DESIGNS[b]); im = im.resize((im.width * 2, im.height * 2), Image.NEAREST)
            src = BN._emb_src.get(BN.BANNERS[b][2])
            out.alpha_composite(im, (bx * SC - im.width // 2, by * SC))
    return out

if __name__ == '__main__':
    codex_B().save('B_codex.png')
