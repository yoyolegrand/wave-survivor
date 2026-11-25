"""Autres onglets de l'autel de Renaissance dans le style retenu (V1 + V2)."""
from renais_final import *

def base(sel, title, sub):
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g); hd = []
    L, T, W = 24, 12, 592
    header(g, d, hd, L, T, W)
    cx0 = sidebar(g, d, hd, L, T, sel); cw = L + W - 8 - cx0
    hd.append(('cz', title, cx0, T + 34, 15, VIO_L))
    M.draw(g, cx0, T + 52, '§7' + sub, shadow=False)
    return g, d, hd, L, T, W, cx0, cw

def sub_h(hd, d, x, y, w, t):
    hd.append(('cz', t, x, y, 11, VIO_L)); d.line((x + 2 + len(t) * 6 + 10, y + 7, x + w, y + 7), fill=(60, 44, 86))

def pr_btn(g, d, x, y, w, label, ok=True, gold=False):
    c = GOLD if gold else VIO_L
    d.rectangle((x, y, x + w, y + 14), fill=((70, 52, 14) if gold else (70, 34, 104)) if ok else (30, 24, 40), outline=c if ok else (70, 60, 90))
    M.draw(g, x + w // 2 - M.width(label) // 2, y + 3, ('§e' if gold else '§f') + label if ok else '§8' + label, shadow=False)

# ───────── Boutique ─────────
RELICS = [('anneau_ancrage', 'Anneau d\'ancrage', 40, '0/1'), ('amulette_brasier', 'Amulette du brasier', 55, '0/1'), ('calice_sang', 'Calice de sang', 70, '1/1'),
          ('charme_phylactere', 'Charme phylactère', 60, '0/1'), ('ceinture_plomb', 'Ceinture de plomb', 35, '0/1'), ('bourse_colporteur', 'Bourse du colporteur', 30, '0/2'),
          ('talisman_souffle', 'Talisman du souffle', 45, '0/1'), ('croc_alpha', 'Croc alpha', 50, '0/1'), ('lanterne_vigie', 'Lanterne de vigie', 40, '0/1')]
def boutique():
    g, d, hd, L, T, W, cx0, cw = base(1, 'Boutique', 'Dépense tes PR en compétences et en reliques exclusives.')
    y = T + 66
    sub_h(hd, d, cx0, y, cw, 'Compétences'); y += 16
    d.rectangle((cx0, y, cx0 + cw, y + 26), fill=(20, 14, 32), outline=(60, 44, 86))
    icon(g, 'experience_bottle', cx0 + 5, y + 5); M.draw(g, cx0 + 26, y + 4, '§aPoint de compétence', shadow=False)
    M.draw(g, cx0 + 26, y + 14, '§8Un point à dépenser dans l\'arbre de compétences.', shadow=False)
    pr_btn(g, d, cx0 + cw - 96, y + 6, 90, 'Acheter · 25 PR')
    y += 36
    sub_h(hd, d, cx0, y, cw, 'Reliques exclusives'); y += 16
    cols = 3; cwid = (cw - 2 * 6) // cols
    for i, (ic, nm, cost, lim) in enumerate(RELICS):
        x = cx0 + (i % cols) * (cwid + 6); yy = y + (i // cols) * 62
        owned = lim.split('/')[0] == lim.split('/')[1]
        d.rectangle((x, yy, x + cwid, yy + 56), fill=(24, 16, 38) if not owned else (18, 30, 22), outline=(80, 56, 120) if not owned else (60, 120, 70))
        d.rectangle((x + 5, yy + 6, x + 29, yy + 30), fill=(12, 8, 20), outline=(90, 60, 130))
        icon(g, ic, x + 9, yy + 10)
        n2 = nm
        while M.width(n2) > cwid - 40: n2 = n2[:-2] + '…'
        M.draw(g, x + 35, yy + 8, '§f' + n2, shadow=False)
        M.draw(g, x + 35, yy + 19, ('§a✔ acquise ' if owned else '§8achetées ') + lim, shadow=False)
        if owned: M.draw(g, x + cwid // 2 - M.width('§aDans ta collection') // 2, yy + 40, '§aDans ta collection', shadow=False)
        else: pr_btn(g, d, x + 5, yy + 37, cwid - 10, 'Acheter · %d PR' % cost, ok=cost <= PR)
    return compose(g, hd)

# ───────── Forge ─────────
FORGE = [('anneau_ancrage', 'Anneau d\'ancrage', 2, {1: 2, 2: 1}, '▲ Niv. III · 20 PR', True),
         ('calice_sang', 'Calice de sang', 3, {3: 1, 1: 1}, '▲ Niv. IV · 40 PR + 2 Éclats', True),
         ('talisman_souffle', 'Talisman du souffle', 1, {1: 1}, 'Doublon requis', False),
         ('coeur_titan', 'Cœur du Titan', 4, {4: 1}, 'Niveau max', None),
         ('croc_alpha', 'Croc alpha', 1, {1: 2}, '▲ Niv. II · 10 PR', True)]
def forge():
    g, d, hd, L, T, W, cx0, cw = base(2, 'Forge', 'Améliore tes reliques avec un doublon, fusionne-les, renforce ton armure.')
    y = T + 66
    # sélecteur segmenté
    segs = [('▲ Améliorer', True), ('✦ Fusionner', False), ('Armure de la Faille', False)]
    x = cx0
    for t, s in segs:
        w = M.width(t) + 16
        d.rectangle((x, y, x + w, y + 15), fill=(66, 32, 98) if s else (24, 16, 38), outline=VIO_L if s else (70, 56, 96))
        M.draw(g, x + 8, y + 4, ('§f' if s else '§7') + t, shadow=False); x += w
    # convertisseur de poussières
    t = '31/48'; tw_ = M.width('Poussières → Éclat ' + t) + 26; bx = cx0 + cw - tw_
    d.rectangle((bx, y, bx + tw_, y + 15), fill=(24, 16, 38), outline=(70, 56, 96))
    icon(g, 'rift_shard', bx + 3, y + 1, 13); M.draw(g, bx + 20, y + 4, '§7Poussières → Éclat §8' + t, shadow=False)
    y += 24
    for ic, nm, best, copies, act, ok in FORGE:
        d.rectangle((cx0, y, cx0 + cw, y + 34), fill=(20, 14, 32), outline=(60, 44, 86))
        d.rectangle((cx0 + 5, y + 5, cx0 + 29, y + 29), fill=(12, 8, 20), outline=(90, 60, 130)); icon(g, ic, cx0 + 9, y + 9)
        M.draw(g, cx0 + 36, y + 6, '§f' + nm, shadow=False)
        # niveaux I à IV
        for l in range(1, 5):
            lx = cx0 + 36 + (l - 1) * 26
            c = GOLD if l <= best else (50, 42, 66)
            d.rectangle((lx, y + 19, lx + 22, y + 28), fill=(40, 30, 14) if l <= best else (18, 14, 26), outline=c)
            M.draw(g, lx + 11 - M.width(ROMAN[l]) // 2, y + 20, ('§6' if l <= best else '§8') + ROMAN[l], shadow=False)
        cp = '  '.join('%s×%d' % (ROMAN[k], v) for k, v in sorted(copies.items()))
        M.draw(g, cx0 + 150, y + 20, '§8copies : §7' + cp, shadow=False)
        if ok is None: M.draw(g, cx0 + cw - 8 - M.width('§6Niveau max'), y + 13, '§6Niveau max', shadow=False)
        else: bw_ = max(124, M.width(act) + 14); pr_btn(g, d, cx0 + cw - 8 - bw_, y + 10, bw_, act, ok=ok, gold=ok)
        y += 39
    return compose(g, hd)

# ───────── Faille ─────────
TITLES = [('Brise-Titan', 'Normal', 'fissures violettes', True), ('Briseur de Colosses', 'Difficile', 'éclats d\'obsidienne en orbite', True),
          ('Fléau de l\'Abîme', 'Cauchemar', 'faille animée', False)]
def faille():
    g, d, hd, L, T, W, cx0, cw = base(4, 'Faille', 'Panthéon des tueurs de Titans · héritage payé en Marques du Titan.')
    y = T + 66
    # stats
    for k, (lab, val, ic) in enumerate((('Titans vaincus', '3', 'trophee_titan'), ('Podiums', '1', 'gold_ingot'), ('Marques du Titan', '4 ✦', 'sceau_titan'))):
        x = cx0 + k * (cw // 3); w = cw // 3 - 4
        d.rectangle((x, y, x + w, y + 24), fill=(20, 14, 32), outline=(60, 44, 86)); icon(g, ic, x + 4, y + 4)
        M.draw(g, x + 24, y + 3, '§8' + lab, shadow=False); M.draw(g, x + 24, y + 13, '§d' + val, shadow=False)
    y += 32
    sub_h(hd, d, cx0, y, cw, 'Panthéon'); y += 16
    tw = (cw - 8) // 3
    for i, (nm, diff, aura, got) in enumerate(TITLES):
        x = cx0 + i * (tw + 4)
        d.rectangle((x, y, x + tw, y + 50), fill=(50, 24, 80) if got else (18, 14, 26), outline=VIO_L if got else (60, 50, 80))
        if got: stars(d, (x + 1, y + 1, x + tw - 1, y + 49), seed=i + 7, n=25)
        hd.append(('czc', nm, x + tw / 2, y + 6, 10, GOLD if got else (110, 100, 130)))
        s = 'Titan en ' + diff + ' ou plus'; M.draw(g, x + tw // 2 - M.width(s) // 2, y + 22, ('§7' if got else '§8') + s, shadow=False)
        s = 'aura : ' + aura
        while M.width(s) > tw - 6: s = s[:-2] + '…'
        M.draw(g, x + tw // 2 - M.width(s) // 2, y + 34, ('§d' if got else '§8') + s, shadow=False)
    y += 58
    sub_h(hd, d, cx0, y, cw, 'Héritage de la Faille'); y += 16
    # chemin horizontal de 5 nœuds sur ciel
    sky = (cx0, y, cx0 + cw, y + 58); d.rectangle(sky, fill=(10, 6, 20), outline=(60, 44, 86)); stars(d, sky, seed=9, n=50)
    names = ['Cœur d\'acier', 'Œil du stratège', 'Prospecteur', 'Survivant de l\'abîme', 'Vétéran des colosses']
    owned = 2; step = (cw - 120) / 4
    pts = [(int(cx0 + 60 + step * k), y + 29 + (6 if k % 2 else -4)) for k in range(5)]
    for k in range(4): d.line((*pts[k], *pts[k + 1]), fill=VIO if owned > k + 1 else (54, 44, 76))
    for k, (px, py) in enumerate(pts):
        st = 'own' if owned > k else 'next' if owned == k else 'lock'
        if st == 'own':
            for rr, a in ((8, 35), (6, 70)): d.ellipse((px - rr, py - rr, px + rr, py + rr), fill=(168, 85, 247, a))
            d.ellipse((px - 4, py - 4, px + 4, py + 4), fill=(232, 214, 255), outline=VIO_L)
        elif st == 'next': d.ellipse((px - 6, py - 6, px + 6, py + 6), outline=GOLD); d.ellipse((px - 2, py - 2, px + 2, py + 2), fill=GOLD)
        else: d.ellipse((px - 3, py - 3, px + 3, py + 3), fill=(44, 38, 60), outline=(84, 74, 108))
        n = names[k]; M.draw(g, px - M.width(n) // 2, py + (10 if k % 2 == 0 else -18), ('§f' if st == 'own' else '§e' if st == 'next' else '§8') + n, shadow=False)
    y += 64
    d.rectangle((cx0, y, cx0 + cw, y + 34), fill=(30, 18, 46), outline=GOLD); d.rectangle((cx0, y, cx0 + 2, y + 34), fill=GOLD)
    hd.append(('cz', 'Prospecteur de faille', cx0 + 8, y + 3, 11, GOLD))
    M.draw(g, cx0 + 8, y + 19, '§f+1 Éclat de Faille à chaque victoire contre le Titan', shadow=False)
    pr_btn(g, d, cx0 + cw - 132, y + 4, 126, 'Débloquer · 3 Marques', gold=True)
    M.draw(g, cx0, y + 40, '§8Marques : 1 par victoire, +1 en Cauchemar, +1 au 1er du podium. Gardées à la Renaissance.', shadow=False)
    return compose(g, hd)

# ───────── Vocations : liste des métiers ─────────
ROLES = [('Arcaniste', 'amethyst_shard', 12, 2, 'Rupture'), ('Mineur', 'iron_pickaxe', 7, 1, None), ('Bâtisseur', 'brick', 15, 0, 'Bastion'),
         ('Commandant', 'goat_horn', 4, 3, None), ('Intendant', 'bundle', 9, 0, None), ('Alchimiste', 'potion', 20, 1, 'Grand œuvre'),
         ('Chasseur de primes', 'crossbow_standby', 2, 2, None), ('Augure', 'ender_eye', 6, 0, None), ('Récupérateur', 'iron_nugget', 0, 0, None)]
def vocations():
    g, d, hd, L, T, W, cx0, cw = base(5, 'Vocations', 'Progresse avec chaque métier du mode Kingdom. Clique sur un métier pour son arbre.')
    y = T + 68; cols = 3; w = (cw - 12) // 3
    for i, (nm, ic, mast, pts, ult) in enumerate(ROLES):
        x = cx0 + (i % cols) * (w + 6); yy = y + (i // cols) * 86
        sel = i == 0
        d.rectangle((x, yy, x + w, yy + 80), fill=(30, 18, 46) if sel else (20, 14, 32), outline=VIO_L if sel else (60, 44, 86))
        d.ellipse((x + 6, yy + 6, x + 34, yy + 34), fill=(12, 8, 20), outline=(90, 60, 130))
        d.arc((x + 6, yy + 6, x + 34, yy + 34), -90, -90 + 18 * mast, fill=VIO_L, width=2)
        icon(g, ic, x + 12, yy + 12)
        hd.append(('cz', nm if len(nm) < 15 else 'Chasseur', x + 40, yy + 7, 10.5, INKV))
        M.draw(g, x + 40, yy + 22, '§7Maîtrise §f%d§8/20' % mast, shadow=False)
        if pts: d.rectangle((x + w - 34, yy + 6, x + w - 6, yy + 17), fill=(70, 52, 14), outline=GOLD); M.draw(g, x + w - 31, yy + 8, '§e★ %d' % pts, shadow=False)
        bw2 = w - 12; d.rectangle((x + 6, yy + 42, x + 6 + bw2, yy + 46), fill=(40, 34, 54)); d.rectangle((x + 6, yy + 42, x + 6 + int(bw2 * mast / 20), yy + 46), fill=VIO)
        M.draw(g, x + 6, yy + 54, ('§dUltime : §f' + ult) if ult else '§8Ultime : non débloqué', shadow=False)
        M.draw(g, x + 6, yy + 66, '§8%d point(s) dépensé(s)' % (mast - pts), shadow=False)
    return compose(g, hd)

# ───────── Vocations : arbre d'un métier ─────────
TREE = [('Résonance', ['2e Catalyseur', 'Essence de fermeture', 'Bouclier', 'Double fermeture'], [2, 1, 1, 0]),
        ('Purification', ['Purification rapide', 'Foyer guérisseur', 'Zone sacrée', 'Butin sacré'], [3, 2, 0, 0]),
        ('Arcanes offensives', ['Onde de choc', 'Dégâts magiques', 'Foudre', 'Orbe arcanique'], [1, 0, 0, 0])]
def vocation_tree():
    g, d, hd, L, T, W, cx0, cw = base(5, 'Arcaniste', 'Maîtrise 12 / 20 · ★ 2 points à dépenser · 10 dépensés')
    icon(g, 'amethyst_shard', cx0 + cw - 18, T + 34)
    M.draw(g, cx0 + cw - 70, T + 52, '§7◀ Retour', shadow=False)
    top = T + 66; colw = (cw - 8) // 3
    sky = (cx0, top, cx0 + cw, top + 186); d.rectangle(sky, fill=(10, 6, 20), outline=(60, 44, 86)); stars(d, sky, seed=5)
    for i, (bn, tal, ranks) in enumerate(TREE):
        x = cx0 + i * (colw + 4)
        hd.append(('cz', bn, x + 8, top + 5, 10.5, INKV))
        pts = [(x + 16, top + 34 + k * 40) for k in range(4)]
        for k in range(3): d.line((*pts[k], *pts[k + 1]), fill=VIO if ranks[k + 1] > 0 else (54, 44, 76))
        for k, (px, py) in enumerate(pts):
            rk = ranks[k]; mx_ = 3
            st = 'own' if rk > 0 else 'next' if k == 0 or ranks[k - 1] > 0 else 'lock'
            if st == 'own':
                for rr, a in ((9, 35), (7, 70)): d.ellipse((px - rr, py - rr, px + rr, py + rr), fill=(168, 85, 247, a))
                d.ellipse((px - 5, py - 5, px + 5, py + 5), fill=(232, 214, 255), outline=VIO_L)
            elif st == 'next': d.ellipse((px - 6, py - 6, px + 6, py + 6), outline=GOLD); d.ellipse((px - 2, py - 2, px + 2, py + 2), fill=GOLD)
            else: d.ellipse((px - 3, py - 3, px + 3, py + 3), fill=(44, 38, 60), outline=(84, 74, 108))
            M.draw(g, px + 12, py - 9, ('§f' if st == 'own' else '§e' if st == 'next' else '§8') + tal[k], shadow=False)
            for p in range(mx_):
                qx = px + 12 + p * 9; d.rectangle((qx, py + 2, qx + 6, py + 6), fill=VIO_L if p < rk else (40, 34, 54))
    # ultime
    y = top + 192
    hd.append(('cz', 'Talent ultime · 15 points dépensés + 50 PR', cx0, y, 10.5, GOLD)); y += 15
    for k, (nm, desc) in enumerate((('Rupture', 'Fermer un Catalyseur rend +15 % des PV max de la Porte vulnérables.'),
                                    ('Nexus', '1 fois par assaut : un Catalyseur allié affaiblit les monstres autour de lui.'))):
        x = cx0 + k * (cw // 2 + 2); w = cw // 2 - 2
        d.rectangle((x, y, x + w, y + 40), fill=(40, 30, 14) if k == 0 else (20, 14, 32), outline=GOLD if k == 0 else (70, 56, 96))
        hd.append(('cz', nm, x + 6, y + 3, 10.5, GOLD if k == 0 else MUTV))
        ls = M.split(('§7' if k == 0 else '§8') + desc, w - 12)
        for j, ln in enumerate(ls[:2]): M.draw(g, x + 6, y + 17 + j * 10, ln if j == 0 else ('§7' if k == 0 else '§8') + ln, shadow=False)
    M.draw(g, cx0, y + 46, '§8Un seul ultime au choix · Réinitialiser l\'arbre : 30 PR', shadow=False)
    return compose(g, hd)

if __name__ == '__main__':
    boutique().save('R_tab_boutique.png'); forge().save('R_tab_forge.png'); faille().save('R_tab_faille.png')
    vocations().save('R_tab_vocations.png'); vocation_tree().save('R_tab_vocations_arbre.png')
