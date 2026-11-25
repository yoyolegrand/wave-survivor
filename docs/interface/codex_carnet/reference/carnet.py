from blocks import *
import designA as A, designB as B
OBJ = [('link_altar', 'ender_eye', 1, 1, [('pr', 10), ('grace_fragment', 2)]),
       ('waves_5', 'iron_sword', 5, 5, [('pr', 15)]),
       ('blessing', 'grace_shard', 1, 1, [('pr', 10), ('relance_benediction', 1)]),
       ('spend_pr', 'experience_bottle', 0, 1, [('pr', 10)]),
       ('relic', 'anneau_ancrage', 0, 1, [('key_pouch', 1)]),
       ('win_horde', 'totem_of_undying', 3, 5, [('pr', 25), ('sanctified_apple', 1)]),
       ('conquest_fortress', 'conquest_seal', 0, 1, [('conquest_seal', 3)])]
C = TXT['carnet']
TABS = [('Démarrage', 'book'), ('Objectifs', 'writable_book'), ('Ressources', 'emerald'), ('Codex', 'knowledge_book')]

def icon(g, name, x, y, s=16):
    im = item(name); g.alpha_composite(im.resize((s, s), Image.LANCZOS if im.width > s else Image.NEAREST), (x, y))

def carnet_B():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W, H = 36, 14, 568, 332
    B.frame(d, (L, T, L + W, T + H))
    d.rectangle((L + 4, T + 4, L + W - 4, T + 27), fill=(22, 26, 42)); d.line((L + 4, T + 28, L + W - 4, T + 28), fill=B.GOLD_D)
    icon(g, 'survivor_notebook', L + 10, T + 8); hd.append(('cz', 'CARNET DU SURVIVANT', L + 30, T + 8.5, 14, B.GOLD))
    x = L + 214
    for i, (t, ic) in enumerate(TABS):
        w = M.width(t) + 26; sel = i == 1
        d.rectangle((x, T + 7, x + w, T + 24), fill=(44, 36, 18) if sel else (26, 30, 46), outline=B.GOLD if sel else (60, 66, 88))
        icon(g, ic, x + 4, T + 8, 14); M.draw(g, x + 21, T + 12, ('§e' if sel else '§7') + t); x += w + 4
    bx = L + W - 26; d.rectangle((bx, T + 8, bx + 18, T + 23), fill=(50, 24, 24), outline=(160, 70, 60)); M.draw(g, bx + 7, T + 12, '§cx')
    # résumé
    done = sum(1 for o in OBJ if o[2] >= o[3])
    hd.append(('cz', 'Objectifs', L + 14, T + 35, 14, B.GOLD))
    M.draw(g, L + 80, T + 39, '§7%d / %d accomplis' % (done, len(OBJ)))
    bw = 200; bx0 = L + W - 20 - bw
    d.rectangle((bx0, T + 39, bx0 + bw, T + 45), fill=(10, 12, 20), outline=(60, 66, 88)); d.rectangle((bx0 + 1, T + 40, bx0 + 1 + int((bw - 2) * done / len(OBJ)), T + 44), fill=B.GOLD)
    y = T + 54
    for oid, ic, p, th, rw in OBJ:
        ok = p >= th; cx0, cx1 = L + 12, L + W - 14
        d.rectangle((cx0, y, cx1, y + 36), fill=(18, 40, 26) if ok else (20, 24, 38), outline=(60, 140, 80) if ok else (52, 58, 80))
        d.rectangle((cx0, y, cx0 + 2, y + 36), fill=(90, 200, 110) if ok else (70, 76, 98))
        d.rectangle((cx0 + 8, y + 6, cx0 + 31, y + 29), fill=(10, 12, 20), outline=(60, 66, 88)); icon(g, ic, cx0 + 12, y + 10)
        if ok: d.ellipse((cx0 + 24, y + 2, cx0 + 34, y + 12), fill=(60, 170, 80), outline=(20, 60, 30)); M.draw(g, cx0 + 27, y + 4, '§f✔', shadow=False)
        M.draw(g, cx0 + 40, y + 6, ('§a' if ok else '§f') + C['carnet.obj.' + oid])
        M.draw(g, cx0 + 40, y + 18, '§8' + C['carnet.obj.' + oid + '.d'][:58] + ('…' if len(C['carnet.obj.' + oid + '.d']) > 58 else ''), shadow=False)
        # récompenses (icônes)
        rx = cx1 - 8
        for k, n in reversed(rw):
            if k == 'pr':
                s = '%d PR' % n; rx -= M.width(s) + 4; M.draw(g, rx, y + 7, ('§8' if ok else '§6') + s)
            else:
                rx -= 20; icon(g, k, rx, y + 3); M.draw(g, rx + 17 - M.width(str(n)), y + 12, '§f' + str(n))
        # progression
        pw = 90; px0 = cx1 - 8 - pw
        d.rectangle((px0, y + 25, px0 + pw, y + 29), fill=(10, 12, 20)); d.rectangle((px0, y + 25, px0 + int(pw * min(1, p / th)), y + 29), fill=(90, 200, 110) if ok else B.GOLD)
        s = '%d/%d' % (p, th); M.draw(g, px0 - 6 - M.width(s), y + 23, '§7' + s, shadow=False)
        y += 40
    out = background(); out.alpha_composite(up(g)); dd = ImageDraw.Draw(out)
    for _, s, x, y_, px, col in hd: dd.text((x * SC, y_ * SC), s, font=cz(int(px * SC / 3 * 2.2)), fill=col)
    return out

def carnet_A():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W, H = 92, 28, 456, 320
    # carnet en cuir : une page, élastique, onglets en haut
    for i, (t, ic) in enumerate(TABS):
        tx = L + 24 + i * 104; sel = i == 1; c = A.RIB[i]
        d.rectangle((tx, T - (16 if sel else 13), tx + 96, T + 4), fill=c, outline=tuple(int(v * 0.6) for v in c))
        icon(g, ic, tx + 4, T - (14 if sel else 11), 12); M.draw(g, tx + 19, T - (12 if sel else 9), '§f' + t)
    d.rectangle((L, T, L + W, T + H), fill=A.LEATHER, outline=A.LEATHER_D)
    d.rectangle((L + W - 18, T, L + W - 12, T + H), fill=(40, 22, 14))    # élastique
    P = (L + 8, T + 7, L + W - 24, T + H - 7)
    A.parchment(d, P, 5)
    for yy in range(P[1] + 34 + 23, P[3] - 10, 12): d.line((P[0] + 6, yy, P[2] - 6, yy), fill=(200, 184, 150))   # lignes
    d.line((P[0] + 34, P[1] + 4, P[0] + 34, P[3] - 4), fill=(210, 140, 130))   # marge rouge
    old = A.ink()
    px, pw = P[0] + 42, P[2] - P[0] - 52
    hd.append(('cz', 'Objectifs', px, T + 14, 15, (30, 18, 10)))
    done = sum(1 for o in OBJ if o[2] >= o[3])
    M.draw(g, P[2] - 14 - M.width('§8%d / %d' % (done, len(OBJ))), T + 20, '§8%d / %d' % (done, len(OBJ)), shadow=False)
    y = P[1] + 34
    for oid, ic, p, th, rw in OBJ:
        ok = p >= th
        # case à cocher dessinée à l'encre
        d.rectangle((P[0] + 18, y + 1, P[0] + 26, y + 9), outline=(74, 53, 36))
        if ok:
            for k in range(4): d.point((P[0] + 19 + k, y + 4 + k), fill=(46, 106, 30)); d.point((P[0] + 20 + k, y + 4 + k), fill=(46, 106, 30))
            for k in range(7): d.point((P[0] + 23 + k, y + 7 - k), fill=(46, 106, 30)); d.point((P[0] + 24 + k, y + 7 - k), fill=(46, 106, 30))
        icon(g, ic, px, y - 2, 12)
        name = C['carnet.obj.' + oid]
        M.draw(g, px + 16, y + 1, ('§8' if ok else '§f') + name, shadow=False)
        if ok: d.line((px + 16, y + 5, px + 16 + M.width(name), y + 5), fill=(74, 53, 36))
        # récompense à droite
        rx = P[2] - 12
        for k, n in reversed(rw):
            if k == 'pr': s = '%d PR' % n; rx -= M.width(s) + 4; M.draw(g, rx, y + 1, ('§8' if ok else '§6') + s, shadow=False)
            else: rx -= 16; icon(g, k, rx, y - 2, 12); M.draw(g, rx + 13 - M.width(str(n)), y + 5, '§f' + str(n), shadow=False)
        M.draw(g, px + 16, y + 13, '§8' + C['carnet.obj.' + oid + '.d'][:52] + ('…' if len(C['carnet.obj.' + oid + '.d']) > 52 else ''), shadow=False)
        if not ok and th > 1:
            bx = P[2] - 70; d.rectangle((bx, y + 14, bx + 56, y + 18), outline=(120, 90, 60)); d.rectangle((bx + 1, y + 15, bx + 1 + int(54 * p / th), y + 17), fill=(154, 36, 24))
        y += 36
    M.COL.clear(); M.COL.update(old)
    out = background(); out.alpha_composite(up(g)); dd = ImageDraw.Draw(out)
    for _, s, x, y_, pxx, col in hd: dd.text((x * SC, y_ * SC), s, font=cz(int(pxx * SC / 3 * 2.2)), fill=col)
    return out

if __name__ == '__main__':
    carnet_B().save('B_carnet.png'); carnet_A().save('A_carnet.png')

START = [('altar', 'ender_eye'), ('blessings', 'grace_shard'), ('renaissance', 'experience_bottle'), ('shrine', 'seraph_shrine'),
         ('kingdom', 'golden_helmet'), ('conquest', 'conquest_seal'), ('rift', 'rift_shard')]
RES = [('coins', 'emerald'), ('essence', 'echo_shard'), ('materials', 'iron_ingot'), ('pr', 'experience_bottle'), ('grace', 'grace_fragment'),
       ('taint', 'taint_fragment'), ('reagents', 'blaze_powder'), ('mastery', 'enchanted_book'), ('pouch', 'key_pouch'),
       ('vestige', 'compass_00'), ('seals', 'conquest_seal'), ('banner_xp', 'conquest_rally_banner')]

def notebook(tab):
    """Carnet A : couverture, onglets, page lignée, marge. Renvoie (g, d, hd, P, old_colors)."""
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W, H = 92, 28, 456, 320
    for i, (t, ic) in enumerate(TABS):
        tx = L + 24 + i * 104; sel = i == tab; c = A.RIB[i]
        d.rectangle((tx, T - (16 if sel else 13), tx + 96, T + 4), fill=c, outline=tuple(int(v * 0.6) for v in c))
        icon(g, ic, tx + 4, T - (14 if sel else 11), 12); M.draw(g, tx + 19, T - (12 if sel else 9), '§f' + t)
    d.rectangle((L, T, L + W, T + H), fill=A.LEATHER, outline=A.LEATHER_D)
    d.rectangle((L + W - 18, T, L + W - 12, T + H), fill=(40, 22, 14))
    P = (L + 8, T + 7, L + W - 24, T + H - 7)
    A.parchment(d, P, 5 + tab)
    return g, d, hd, P

def finish(g, hd, old):
    M.COL.clear(); M.COL.update(old)
    out = background(); out.alpha_composite(up(g)); dd = ImageDraw.Draw(out)
    for _, s, x, y_, pxx, col in hd: dd.text((x * SC, y_ * SC), s, font=cz(int(pxx * SC / 3 * 2.2)), fill=col)
    return out

def split_page(tab, entries, sel, title_of, body_fn, icon_of):
    g, d, hd, P = notebook(tab); old = A.ink()
    sx = P[0] + 12; sw = 118; split = sx + sw + 6
    for yy in range(P[1] + 30, P[3] - 6, 3): d.point((split, yy), fill=(170, 140, 100))     # pointillés de séparation
    hd.append(('cz', 'Sommaire' if tab == 0 else 'Ressources', sx, P[1] + 6, 11, (138, 46, 18)))
    y = P[1] + 26
    for i, e in enumerate(entries):
        s = i == sel
        icon(g, icon_of(e), sx, y - 2, 12)
        name = title_of(e)
        while M.width(name) > sw - 18: name = name[:-2] + '…'
        if tab == 0: name = '%d. %s' % (i + 1, name)
        while M.width(name) > sw - 18: name = name[:-2] + '…'
        M.draw(g, sx + 15, y + 1, ('§f§l' if s else '§7') + name if False else ('§f' if s else '§7') + name, shadow=False)
        if s:
            d.line((sx + 15, y + 10, sx + 15 + M.width(name), y + 10), fill=(154, 36, 24))
            d.polygon([(sx - 7, y + 1), (sx - 3, y + 4), (sx - 7, y + 7)], fill=(154, 36, 24))
        y += 15
    cx = split + 10; cw = P[2] - cx - 12
    body_fn(g, d, hd, cx, cw, P)
    return finish(g, hd, old)

def start_body(i):
    def f(g, d, hd, cx, cw, P):
        k, ic = START[i]
        icon(g, ic, cx, P[1] + 7, 16)
        hd.append(('cz', C['carnet.start.' + k + '.t'], cx + 21, P[1] + 7.5, 13, (30, 18, 10)))
        d.line((cx, P[1] + 26, cx + cw, P[1] + 26), fill=(150, 110, 70))
        y = P[1] + 33
        for para in C['carnet.start.' + k].split('\n'):
            ls = M.split(para, cw - 8)
            d.rectangle((cx, y + 3, cx + 2, y + 5), fill=(154, 36, 24))
            for j, ln in enumerate(ls):
                M.draw(g, cx + 7, y, ln if j == 0 else '§7' + ln, shadow=False); y += 10
            y += 4
        # lien vers le Codex (encre rouge) + pagination
        lk = '➜ ' + C['carnet.see_codex']
        M.draw(g, cx, P[3] - 32, '§c' + lk, shadow=False); d.line((cx, P[3] - 23, cx + M.width(lk), P[3] - 23), fill=(154, 36, 24))
        pg = '§6◀   §8%d / %d   §6▶' % (i + 1, len(START))
        M.draw(g, (cx + cx + cw) // 2 - M.width(pg) // 2, P[3] - 14, pg, shadow=False)
    return f

def res_body(i):
    def f(g, d, hd, cx, cw, P):
        k, ic = RES[i]
        icon(g, ic, cx, P[1] + 7, 16)
        hd.append(('cz', C['carnet.res.' + k], cx + 21, P[1] + 7.5, 13, (30, 18, 10)))
        d.line((cx, P[1] + 26, cx + cw, P[1] + 26), fill=(150, 110, 70))
        y = P[1] + 34
        for head, key in ((C['carnet.res.where'], '.where'), (C['carnet.res.use'], '.use')):
            hd.append(('cz', head, cx, y, 10, (138, 46, 18))); y += 13
            t = C['carnet.res.' + k + key]
            if not t.startswith('§'): t = '§7' + t
            for j, ln in enumerate(M.split(t, cw)):
                M.draw(g, cx, y, ln if j == 0 else '§7' + ln, shadow=False); y += 10
            y += 8
    return f

if __name__ == '__main__':
    split_page(0, START, 0, lambda e: C['carnet.start.' + e[0] + '.t'], start_body(0), lambda e: e[1]).save('A_carnet_demarrage.png')
    split_page(2, RES, 3, lambda e: C['carnet.res.' + e[0]], res_body(3), lambda e: e[1]).save('A_carnet_ressources.png')
