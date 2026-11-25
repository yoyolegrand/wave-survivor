"""Autel de Renaissance — onglet Héritage : avant + 3 variantes (teinte violette)."""
from blocks import *
import math
F = json.load(open('/home/claude/codex/renais_txt.json')) if os.path.exists('/home/claude/codex/renais_txt.json') else None
WID = Image.open(SRC + 'assets/minecraft/textures/gui/widgets.png').convert('RGBA')

BR = [('survivor', '🛡 Survivant', 'totem_of_undying', (90, 170, 255)), ('merchant', '💰 Marchand', 'emerald', (90, 210, 120)), ('lord', '♛ Seigneur', 'golden_helmet', (240, 190, 70))]
NODES = {'survivor': 4, 'merchant': 2, 'lord': 6}
STATS = [('Vitalité', 'golden_apple', 6, '+12 PV', 'c'), ('Force', 'iron_sword', 4, '+4', '6'), ('Célérité', 'sugar', 3, '+15 %', 'b'),
         ('Frappe rapide', 'feather', 2, '+0,2', 'e'), ('Carapace', 'iron_chestplate', 5, '+5', '7'), ('Robustesse', 'diamond_chestplate', 1, '+1', '3'),
         ('Ancrage', 'iron_boots', 0, '—', '8'), ('Fortune', 'rabbit_foot', 2, '+2', 'a')]
COST = [5, 10, 15, 25, 40, 50, 60, 75, 90]
PR, RANK, TITLE, INV, NEED = 85, 2, 'Ressuscité', 140, 200
TABS = [('Sacrifice', 'skeleton_skull'), ('Boutique', 'gold_ingot'), ('Forge', 'anvil'), ('Héritage', 'oak_sapling'), ('Faille', 'rift_shard'), ('Vocations', 'enchanted_book')]
TAB_ICON = ['bone', 'gold_ingot', 'iron_ingot', 'wheat_seeds', 'rift_shard', 'enchanted_book']
VIO, VIO_L, VIO_D, GOLD = (168, 85, 247), (210, 170, 255), (70, 34, 110), (233, 194, 90)
TXT_H = json.load(open('/home/claude/codex/heritage_txt.json'))

def node_txt(b, n): return TXT_H['heritage.%s.%d' % (b, n)]

def vbutton(g, x, y, w, h, label, state='normal'):
    v = {'normal': 66, 'hover': 86, 'off': 46}[state]
    left = WID.crop((0, v, w // 2, v + 20)); right = WID.crop((200 - (w - w // 2), v, 200, v + 20))
    b = Image.new('RGBA', (w, 20)); b.paste(left, (0, 0)); b.paste(right, (w // 2, 0))
    if h != 20: b = b.crop((0, 0, w, h - 2)).resize((w, h - 2)); top = b; b = Image.new('RGBA', (w, h)); b.paste(top, (0, 0)); b.paste(WID.crop((0, v + 18, w, v + 20)), (0, h - 2))
    g.alpha_composite(b, (x, y))
    M.draw(g, x + w // 2 - M.width(label) // 2, y + (h - 8) // 2, label, 0xFFFFFF if state != 'off' else 0xA0A0A0)

def icon(g, name, x, y, s=16):
    im = item(name); g.alpha_composite(im.resize((s, s), Image.LANCZOS if im.width > s else Image.NEAREST), (x, y))

# ───────── Avant ─────────
def avant():
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g)
    PW, PH = 430, 310; L, T = (GW - PW) // 2, (GH - PH) // 2
    d.rectangle((L, T, L + PW - 1, T + PH - 1), fill=(20, 10, 30, 240))
    d.rectangle((L, T, L + PW - 1, T + 1), fill=VIO); d.rectangle((L, T + PH - 2, L + PW - 1, T + PH - 1), fill=VIO)
    t = '§5§l✦ RENAISSANCE ✦'; M.draw(g, L + PW // 2 - M.width(t) // 2, T + 8, t)
    pr = '§d%d PR' % PR; M.draw(g, L + PW - 8 - M.width(pr), T + 8, pr)
    tx = GW // 2 - 183
    labs = ['§5⚱ Sacrifice', '§d✦ Boutique', '⚒ Forge', '🌳 Héritage', 'Faille', 'Vocations']
    for i, l in enumerate(labs):
        vbutton(g, tx + i * 61, T + 22, 59, 18, l.replace('⚱ ', '').replace('✦ ', '').replace('⚒ ', '').replace('🌳 ', ''), 'off' if i == 3 else 'normal')
    M.draw(g, L + 8, T + 44, 'Rang %d · %s' % (RANK, TITLE), 0xE0B040, shadow=True)
    M.draw(g, L + 8, T + 54, 'Prochain rang : %d/%d PR investis · §a✔§7 horde gagnée' % (INV, NEED), 0xBBBBBB)
    NW, NH, NP = 97, 17, 19
    for i, (b, nm, ic, c) in enumerate(BR + [('body', '💪 Corps', None, None)]):
        x = L + 12 + i * (NW + 6)
        M.draw(g, x + (10 if i < 4 else 10), T + 68, '§l' + nm.split(' ', 1)[1])
        for n in range(1, 10):
            y = T + 78 + (n - 1) * NP
            if i < 3:
                own = NODES[b] >= n; nxt = NODES[b] == n - 1
                bg = (46, 125, 50) if own else (141, 110, 0) if nxt else (42, 42, 51)
                ol = (102, 187, 106) if own else (255, 213, 79) if nxt else (68, 68, 85)
                d.rectangle((x, y, x + NW - 1, y + NH - 1), fill=bg, outline=ol)
                s = node_txt(b, n)
                while M.width(s + '…') > NW - 8: s = s[:-1]
                M.draw(g, x + 4, y + 5, s + '…', 0xFFFFFF if own else 0xFFF3C4 if nxt else 0x777788, shadow=False)
            elif n <= 8:
                nm2, ic2, lv, val, col = STATS[n - 1]
                lab = '§f%d/10 §%s%s' % (lv, col, nm2)
                vbutton(g, x, y, NW, NH, lab)
        if i < 3:
            lv = NODES[b]; vbutton(g, x, T + 78 + 9 * NP + 3, NW, 16, 'Débloquer · %d PR' % COST[lv], 'normal' if PR >= COST[lv] else 'off')
    vbutton(g, L + 8, T + PH - 30, PW - 16, 18, '🔥 Renaître', 'off')
    out = background(); out.alpha_composite(up(g))
    return out

if __name__ == '__main__':
    avant().save('R_avant.png')
