"""Placement des UV (« box UV » de Minecraft) et peinture procédurale de la texture + du calque lumineux."""
import math, random
from PIL import Image
import numpy as np

TEX_W = 512


def iter_parts(p):
    yield p
    for c in p.children:
        yield from iter_parts(c)


def key(c):
    mat, x, y, z, w, h, d = c
    return (mat, int(w), int(h), int(d))


def pack(root):
    """Shelf packing ; les boîtes identiques (même matière, même taille) partagent la même zone de texture."""
    keys = []
    for p in iter_parts(root):
        for c in p.cubes:
            k = key(c)
            if k not in keys:
                keys.append(k)
    keys.sort(key=lambda k: (-(k[3] + k[2]), -(2 * (k[1] + k[3]))))
    uv, x, y, row_h = {}, 0, 0, 0
    for k in keys:
        _, w, h, d = k
        bw, bh = 2 * (w + d), d + h
        if x + bw > TEX_W:
            x, y, row_h = 0, y + row_h, 0
        uv[k] = (x, y)
        x += bw
        row_h = max(row_h, bh)
    tex_h = y + row_h
    th = 64
    while th < tex_h:
        th *= 2
    return uv, th


def regions(u, v, w, h, d):
    """Rectangles (x0, y0, x1, y1) des 6 faces, disposition de ModelPart.Cube (1.20)."""
    return {
        "down": (u + d, v, u + d + w, v + d), "up": (u + d + w, v, u + d + 2 * w, v + d),
        "west": (u, v + d, u + d, v + d + h), "north": (u + d, v + d, u + d + w, v + d + h),
        "east": (u + d + w, v + d, u + 2 * d + w, v + d + h), "south": (u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h),
    }


C = {
    "s_dd": (28, 16, 42), "s_d": (40, 26, 60), "s_m": (68, 46, 98), "s_l": (100, 74, 138), "s_hl": (144, 116, 188),
    "s_out": (16, 9, 26), "s_sheen": (66, 98, 130), "s_sheen_l": (96, 140, 168),
    "b_1": (102, 90, 128), "b_2": (88, 76, 112), "b_3": (70, 58, 92), "b_ln": (38, 28, 56), "b_hl": (124, 112, 150),
    "ring": (70, 230, 220), "ring_d": (28, 112, 118),
    "eye": (160, 255, 248), "eye_d": (70, 220, 210),
    "bone": (232, 224, 244), "bone_d": (186, 174, 204), "bone_l": (248, 244, 252),
    "cr_d": (82, 34, 140), "cr": (132, 58, 206), "cr_l": (190, 130, 250), "cr_hl": (232, 200, 255),
    "void": (14, 4, 24), "void_v": (150, 70, 230),
}


def paint(root, uv, tex_h, seed=7):
    rng = random.Random(seed)
    base = Image.new("RGBA", (TEX_W, tex_h), (0, 0, 0, 0))
    glow = Image.new("RGBA", (TEX_W, tex_h), (0, 0, 0, 0))
    B, G = base.load(), glow.load()

    def put(x, y, c, g=False):
        B[x, y] = c + (255,)
        if g:
            G[x, y] = c + (255,)

    BIG = ["1111111111",
           "1223333221",
           "1344443221",
           "1344332211",
           "1233322211",
           ".12222211.",
           "..000000.."]
    SMALL = ["111111",
             "133221",
             "134321",
             ".1221.",
             "..00.."]

    def scales(r, big=True, jitter=True, dark=False, veins=0.0):
        """Écailles de serpent en tuiles qui se chevauchent (bord libre arrondi vers la queue = bas de la texture).
        Les rangées du bas sont posées d'abord, celles du haut les recouvrent ; quelques bords d'écailles laissent
        voir une veine turquoise (calque lumineux), quelques écailles ont un reflet irisé."""
        x0, y0, x1, y1 = r
        W, H = x1 - x0, y1 - y0
        if W <= 0 or H <= 0:
            return
        st = BIG if big else SMALL
        sw, sh = len(st[0]), (5 if big else 3)
        pal = [C["s_out"], C["s_d"], C["s_m"], C["s_l"], C["s_hl"]]
        if dark:
            pal = [C["s_out"], C["s_dd"], C["s_d"], C["s_m"], C["s_l"]]
        buf = {}
        for ly in range(H):
            for lx in range(W):
                buf[(lx, ly)] = (pal[1], False)
        rows = list(range(-2, H // sh + 2))
        for row in reversed(rows):
            off = (sw // 2) * (row % 2)
            for col in range(-1, W // sw + 2):
                glow_s = rng.random() < veins
                sheen = rng.random() < 0.08
                ox, oy = col * sw + off - sw // 2, row * sh
                for sy, line in enumerate(st):
                    for sx, ch in enumerate(line):
                        if ch == ".":
                            continue
                        lx, ly = ox + sx, oy + sy
                        if not (0 <= lx < W and 0 <= ly < H):
                            continue
                        v = int(ch)
                        if v == 0 and glow_s:
                            buf[(lx, ly)] = (C["ring"], True)
                        elif sheen and v >= 3:
                            buf[(lx, ly)] = (C["s_sheen"] if v == 3 else C["s_sheen_l"], False)
                        else:
                            buf[(lx, ly)] = (pal[v], False)
        for (lx, ly), (c, g) in buf.items():
            put(x0 + lx, y0 + ly, c, g)

    def fill(r, c):
        for y in range(r[1], r[3]):
            for x in range(r[0], r[2]):
                put(x, y, c)

    done = set()
    for p in iter_parts(root):
        for c in p.cubes:
            k = key(c)
            if k in done:
                continue
            done.add(k)
            mat, w, h, d = k
            u, v = uv[k]
            R = regions(u, v, w, h, d)
            if mat in ("body",):
                for f in ("west", "east"):
                    scales(R[f], veins=0.08)
                scales(R["south"], dark=True, veins=0.04)
                x0, y0, x1, y1 = R["south"]                        # arête dorsale
                mid = (x0 + x1) // 2
                for y in range(y0, y1):
                    put(mid - 1, y, C["cr_d"]); put(mid, y, C["cr_d"])
                x0, y0, x1, y1 = R["north"]                        # ventre : grandes écailles ventrales arrondies
                for y in range(y0, y1):
                    ry = (y - y0) % 4
                    for x in range(x0, x1):
                        e = min(x - x0, x1 - 1 - x)
                        if ry == 3:
                            col = C["b_ln"]
                        elif e == 0:
                            col = C["b_ln"]
                        elif ry == 0:
                            col = C["b_3"] if e < 3 else C["b_2"]
                        elif ry == 1:
                            col = C["b_2"] if e < 2 else C["b_1"]
                        else:
                            col = C["b_3"] if e < 2 else (C["b_hl"] if e > (x1 - x0) // 2 - 3 else C["b_2"])
                        put(x, y, col)
                for f in ("down", "up"):
                    fill(R[f], C["s_d"])
                for f in ("west", "east", "south", "north"):        # anneau lumineux au bas du segment
                    x0, y0, x1, y1 = R[f]
                    for x in range(x0, x1):
                        put(x, y1 - 1, C["ring"], True)
                        put(x, y1 - 2, C["ring_d"])
            elif mat in ("skull", "snout", "snout_top", "brow", "jaw"):
                for f in R:
                    scales(R[f], big=(mat in ("skull", "snout") and f not in ("down", "up")), dark=(f in ("down",) and mat != "jaw"), veins=0.04)
                if mat == "snout":
                    x0, y0, x1, y1 = R["north"]                     # naseaux
                    for sx in (x0 + 3, x1 - 5):
                        put(sx, y0 + 3, C["void"]); put(sx + 1, y0 + 3, C["void"])
                if mat == "jaw":
                    x0, y0, x1, y1 = R["down"]                      # dessous de la mâchoire : plaques claires
                    for y in range(y0, y1):
                        col = [C["b_1"], C["b_2"], C["b_3"]][(y - y0) % 3]
                        for x in range(x0, x1):
                            put(x, y, col)
                if mat == "brow":
                    x0, y0, x1, y1 = R["north"]
                    for x in range(x0, x1):
                        put(x, y1 - 1, C["cr_d"])
            elif mat in ("eye", "eye_small"):
                for f, r in R.items():
                    for y in range(r[1], r[3]):
                        for x in range(r[0], r[2]):
                            put(x, y, C["eye"] if (y - r[1]) < (r[3] - r[1]) - 1 else C["eye_d"], True)
            elif mat == "tooth":
                for f, r in R.items():
                    for y in range(r[1], r[3]):
                        for x in range(r[0], r[2]):
                            t = (y - r[1]) / max(1, r[3] - r[1] - 1)
                            put(x, y, C["bone_l"] if x == r[0] else (C["bone"] if t < 0.7 else C["bone_d"]))
            elif mat.startswith("crystal"):
                g_all = mat == "crystal_tip"
                for f, r in R.items():
                    x0, y0, x1, y1 = r
                    for y in range(y0, y1):
                        t = (y - y0) / max(1, y1 - y0 - 1)           # 0 en haut
                        for x in range(x0, x1):
                            if mat == "crystal":
                                c = C["cr"] if t < 0.4 else C["cr_d"]
                            elif mat == "crystal_mid":
                                c = C["cr_l"] if t < 0.5 else C["cr"]
                            else:
                                c = C["cr_hl"] if t < 0.6 else C["cr_l"]
                            if x == x0 and f in ("north", "west"):
                                c = C["cr_hl"]                       # arête claire
                            put(x, y, c, g_all or (mat == "crystal_mid" and t < 0.5))
            elif mat in ("palate", "gullet"):
                for f, r in R.items():
                    x0, y0, x1, y1 = r
                    for y in range(y0, y1):
                        for x in range(x0, x1):
                            vein = (x - x0) % 5 == 2 or (y - y0) % 6 == 3
                            put(x, y, C["void_v"] if vein else C["void"], vein)
    return base, glow
