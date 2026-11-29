from common import *
def codex_avant(page='conquest_banners'):
    g = Image.new('RGBA', (GW, GH)); d = ImageDraw.Draw(g)
    pw, ph = 480, 320; L, T = (GW - pw) // 2, (GH - ph) // 2; SIDE = 128
    d.rectangle((L, T, L + pw - 1, T + ph - 1), fill=(20, 16, 24, 240))
    d.rectangle((L, T, L + pw - 1, T + 1), fill=(245, 158, 11))
    d.rectangle((L + SIDE + 4, T + 26, L + SIDE + 4, T + ph - 8), fill=(255, 255, 255, 85))
    emo = []
    M.draw(g, L + 8 + 10, T + 9, '§6§lCodex'); emo.append((L + 8, T + 9, '📖', (255, 170, 0)))
    # bouton Fermer (style vanilla)
    bx, by = L + pw - 66, T + 5
    d.rectangle((bx, by, bx + 59, by + 15), fill=(110, 110, 110)); d.rectangle((bx, by, bx + 59, by + 15), outline=(0, 0, 0))
    d.line((bx + 1, by + 1, bx + 58, by + 1), fill=(170, 170, 170)); d.line((bx + 1, by + 14, bx + 58, by + 14), fill=(80, 80, 80))
    M.draw(g, bx + 30 - M.width('Fermer') // 2, by + 4, 'Fermer', 0xFFFFFF)
    rows = (ph - 36) // 16; idx = PAGES.index(page); first = max(0, idx - rows + 3)
    for r in range(rows):
        i = first + r
        if i >= len(PAGES): break
        y = T + 28 + r * 16
        if i == idx: d.rectangle((L + 6, y, L + SIDE - 1, y + 13), fill=(245, 158, 11, 102))
        lab = TXT['toc'][PAGES[i]]
        while M.width('   ' + lab) > SIDE - 14: lab = lab[:-1]
        M.draw(g, L + 10 + 10, y + 4, ('§f' if i == idx else '§7') + lab)
        emo.append((L + 10, y + 4, ICONS[i], (255, 255, 255) if i == idx else (170, 170, 170)))
    M.draw(g, L + SIDE - 12, T + 12, '§8▲'); M.draw(g, L + SIDE - 12, T + ph - 11, '§8▼')
    tx = L + SIDE + 12; tw = pw - SIDE - 24
    M.draw(g, tx + 10, T + 28, '§e§l' + TXT['toc'][page]); emo.append((tx, T + 28, ICONS[idx], (255, 255, 85)))
    body = TXT['banners'] if page == 'conquest_banners' else ''
    lines = []
    for para in body.split('\n'):
        lines += [''] if not para else M.split(para, tw)
    y = T + 42; vis = (T + ph - 10 - y) // 10
    for ln in lines[:vis]:
        M.draw(g, tx, y, ln); y += 10
    # barre de défilement
    th = vis * 10; d.rectangle((L + pw - 8, T + 42, L + pw - 6, T + 42 + th), fill=(255, 255, 255, 51))
    bh = max(12, th * vis // len(lines)); d.rectangle((L + pw - 8, T + 42, L + pw - 6, T + 42 + bh), fill=(245, 158, 11))
    out = background(); out.alpha_composite(up(g))
    dd = ImageDraw.Draw(out); f = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 24)
    for x, y, e, c in emo:
        if all(ord(ch) in CM for ch in e): dd.text((x * SC, y * SC - 3), e, font=f, fill=c)
    return out
from fontTools.ttLib import TTFont
CM = TTFont('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf').getBestCmap()
if __name__ == '__main__':
    codex_avant().save('avant_codex.png')
