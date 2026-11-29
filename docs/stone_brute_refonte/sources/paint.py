"""Texture du Stone Brute refondu : pierres maçonnées (7 nuances, joints de mortier), mousse sur le dessus avec coulures,
lianes à feuilles (transparentes), fissures de corruption roses lumineuses qui rayonnent du cœur, yeux roses,
cristaux de souillure, fleur fanée."""
import math, random
from PIL import Image
import texture as _tx
from texture import iter_parts, key, regions

BAYER = [[0, 2], [3, 1]]
C = {
    "S": [(84, 78, 68), (108, 100, 88), (130, 121, 107), (151, 142, 126), (170, 161, 144), (188, 180, 163), (210, 203, 187)],
    "mortar": (48, 43, 38),
    "M": [(30, 48, 18), (44, 68, 24), (60, 90, 30), (80, 114, 38), (104, 138, 50)],
    "G": [(255, 214, 240), (255, 140, 210), (255, 90, 180), (200, 56, 140), (120, 26, 80)],
    "K": [(70, 10, 40), (118, 24, 72), (168, 40, 110), (216, 70, 158), (250, 118, 198), (255, 176, 226), (255, 228, 244)],
    "vine": [(34, 56, 20), (50, 82, 26), (72, 110, 34), (96, 136, 46)],
    "petal": [(90, 14, 52), (140, 30, 86), (186, 52, 122), (220, 92, 160)],
}


def vnoise(seed, scale):
    r = random.Random(seed)
    g = {}

    def gv(i, j):
        if (i, j) not in g:
            g[(i, j)] = r.random()
        return g[(i, j)]

    def f(x, y):
        fx, fy = x / scale, y / scale
        i, j = math.floor(fx), math.floor(fy)
        tx, ty = fx - i, fy - j
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        return (gv(i, j) * (1 - tx) + gv(i + 1, j) * tx) * (1 - ty) + (gv(i, j + 1) * (1 - tx) + gv(i + 1, j + 1) * tx) * ty
    return f


def paint(root, uv, tex_h, seed=5):
    rng = random.Random(seed)
    base = Image.new("RGBA", (_tx.TEX_W, tex_h), (0, 0, 0, 0))
    glow = Image.new("RGBA", (_tx.TEX_W, tex_h), (0, 0, 0, 0))
    B, G = base.load(), glow.load()
    nz, nz2, nzm = vnoise(seed + 1, 4.0), vnoise(seed + 2, 2.0), vnoise(seed + 3, 3.0)

    def put(x, y, c, g=False):
        B[x, y] = c + (255,)
        if g:
            G[x, y] = c + (255,)

    def lv(v, x, y, top=6):
        v += (BAYER[y % 2][x % 2] / 4.0 - 0.375) * 0.5
        return max(0, min(top, int(round(v))))

    def stones(r, f, dark=False, moss=0.0, cracks=0):
        """Pierres maçonnées : cellules irrégulières, lumière en haut à gauche, joints de mortier ; mousse + coulures."""
        x0, y0, x1, y1 = r
        W, H = x1 - x0, y1 - y0
        if W <= 0 or H <= 0:
            return
        cell = 10
        pts = [(gx * cell + rng.uniform(0, cell), gy * cell * 0.8 + rng.uniform(0, cell * 0.8), rng.choice((3, 3, 4, 4, 5)))
               for gy in range(-1, int(H / (cell * 0.8)) + 2) for gx in range(-1, W // cell + 2)]
        fb = {"north": 0.3, "west": 0.0, "east": -0.4, "south": -0.6, "up": 0.6, "down": -1.6}[f] - (1.0 if dark else 0.0)
        drips = {x: rng.randint(1, 5) if rng.random() < 0.35 else 0 for x in range(W)}
        for ly in range(H):
            for lx in range(W):
                X, Y = x0 + lx, y0 + ly
                ds = sorted(((px - lx) ** 2 + ((py - ly) * 1.25) ** 2, i) for i, (px, py, tn) in enumerate(pts)
                            if abs(px - lx) < 2 * cell and abs(py - ly) < 2 * cell)
                gap = math.sqrt(ds[1][0]) - math.sqrt(ds[0][0])
                px, py, tn = pts[ds[0][1]]
                # mousse : sur le dessus, et sur le haut des faces latérales (bord irrégulier + coulures)
                if moss > 0:
                    edge = H * moss * (0.6 + 0.8 * nzm(X * 1.3, 0))
                    if f == "up" or ly < edge or (ly < edge + drips[lx] and drips[lx]):
                        mv = 2 + (nz2(X * 2, Y * 2) - 0.5) * 2.5 - (0.8 if ly >= edge else 0)
                        put(X, Y, C["M"][max(0, min(4, int(round(mv))))])
                        continue
                if gap < 0.6:
                    put(X, Y, C["mortar"])
                    continue
                v = tn + fb - ((lx - px) + (ly - py)) / cell * 1.1 + (nz2(X, Y) - 0.5) * 0.8
                if gap < 1.5:
                    v -= 0.6                                  # bord de pierre arrondi
                elif gap > 3.2:
                    v += 0.3                                  # bombé au centre de la pierre
                put(X, Y, C["S"][lv(v, X, Y)])
        # fissures de corruption (lumineuses)
        for _ in range(cracks):
            x, y = rng.uniform(x0 + 2, x1 - 2), rng.uniform(y0 + 2, y1 - 4)
            ang = rng.uniform(1.2, 1.9)
            for s in range(rng.randint(5, 9)):
                xi, yi = int(x), int(y)
                if x0 <= xi < x1 and y0 <= yi < y1:
                    put(xi, yi, C["G"][2 if s % 3 else 1], True)
                    if xi + 1 < x1:
                        put(xi + 1, yi, C["G"][4])
                x += math.cos(ang) * 1.0 + rng.uniform(-0.6, 0.6)
                y += math.sin(ang) * 1.0
                ang += rng.uniform(-0.5, 0.5)

    def star_cracks(r, cx, cy, rays=9, length=22):
        """Réseau de fissures roses qui rayonne du cœur (poitrail)."""
        x0, y0, x1, y1 = r
        for k in range(rays):
            ang = 2 * math.pi * k / rays + rng.uniform(-0.2, 0.2)
            x, y = cx, cy
            L = length * rng.uniform(0.6, 1.1)
            for s in range(int(L)):
                xi, yi = int(round(x)), int(round(y))
                if x0 <= xi < x1 and y0 <= yi < y1:
                    t = s / L
                    put(xi, yi, C["G"][0 if t < 0.15 else (1 if t < 0.4 else 2)], True)
                    for nx, ny in ((xi + 1, yi), (xi, yi + 1)):
                        if x0 <= nx < x1 and y0 <= ny < y1 and t < 0.7:
                            put(nx, ny, C["G"][3], True)
                x += math.cos(ang); y += math.sin(ang)
                ang += rng.uniform(-0.25, 0.25)
                if rng.random() < 0.08 and s > 4:                # embranchement court
                    bx, by, ba = x, y, ang + rng.choice((-0.9, 0.9))
                    for q in range(rng.randint(3, 6)):
                        bi, bj = int(round(bx)), int(round(by))
                        if x0 <= bi < x1 and y0 <= bj < y1:
                            put(bi, bj, C["G"][3], True)
                        bx += math.cos(ba); by += math.sin(ba)

    def vine(r, f):
        x0, y0, x1, y1 = r
        W, H = x1 - x0, y1 - y0
        for y in range(y0, y1):
            for x in range(x0, x1):
                lx, ly = x - x0, y - y0
                stem = abs(lx - (W / 2 - 0.5) - math.sin(ly * 0.6) * (W / 4)) < 0.7
                leaf = (ly % 5 in (1, 2)) and abs(lx - (W / 2 - 0.5)) < W / 2 and nzm(x * 3, y * 3) > 0.35
                if ly > H - 3 and nzm(x * 2, y) < 0.5:
                    continue
                if stem:
                    put(x, y, C["vine"][1])
                elif leaf:
                    put(x, y, C["vine"][3 if (lx + ly) % 3 == 0 else 2])

    def crystal_face(r, f, tier):
        x0, y0, x1, y1 = r
        W, H = x1 - x0, y1 - y0
        fb = {"north": 1, "west": 0, "east": -1, "south": -1, "up": 2, "down": -2}[f]
        base_ = {"pcrystal": 2, "pcrystal_mid": 3, "pcrystal_tip": 5}[tier]
        for y in range(y0, y1):
            t = (y - y0) / max(1, H - 1)
            for x in range(x0, x1):
                u = (x - x0) / max(1, W - 1)
                v = base_ + fb * 0.6 + (0.5 - t) * 1.6 + (0.8 if u + 0.6 * t < 0.55 else 0)
                l = max(0, min(6, int(round(v))))
                if x == x0 and f in ("north", "west"):
                    l = min(6, l + 2)
                if rng.random() < 0.02:
                    l = 6
                put(x, y, C["K"][l], tier == "pcrystal_tip" or (tier == "pcrystal_mid" and t < 0.6) or l >= 6)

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
            for f, r in R.items():
                if r[2] <= r[0] or r[3] <= r[1]:
                    continue
                if mat == "nose":                                     # nez : pierre lisse, arête claire, narines
                    for y in range(r[1], r[3]):
                        for x in range(r[0], r[2]):
                            ty = (y - r[1]) / max(1, r[3] - r[1] - 1)
                            base_v = {"north": 4.4, "west": 3.0, "east": 2.2, "south": 2.0, "up": 5.0, "down": 1.2}[f]
                            v = base_v - 0.8 * ty
                            if f == "north" and x - r[0] == (r[2] - r[0]) // 2:
                                v += 1.0
                            if f == "down" and (x - r[0]) in (1, r[2] - r[0] - 2) and (y - r[1]) in (1, 2):
                                put(x, y, C["mortar"]); continue
                            put(x, y, C["S"][lv(v, x, y)])
                    continue
                if mat in ("stone", "stone_dark", "stone_moss"):
                    big = min(w, h, d) >= 14
                    stones(r, f, dark=(mat == "stone_dark"), moss=(0.32 if mat == "stone_moss" and f != "down" else 0.0),
                           cracks=(1 if big and mat == "stone" and f in ("north", "east", "west") and rng.random() < 0.35 else 0))
                elif mat == "chest":
                    stones(r, f, moss=0.22 if f != "down" else 0.0)
                    if f == "north":
                        cx, cy = (r[0] + r[2]) / 2, r[1] + 14
                        star_cracks(r, cx, cy)
                elif mat == "moss":
                    for y in range(r[1], r[3]):
                        for x in range(r[0], r[2]):
                            if f not in ("up", "down") and y > r[1] and nzm(x * 2.5, 9) < 0.45:
                                continue                          # bord de mousse irrégulier
                            mv = 2 + (nz2(x * 2, y * 2) - 0.5) * 2.5 + (1 if f == "up" else -0.5)
                            put(x, y, C["M"][max(0, min(4, int(round(mv))))])
                elif mat == "vine":
                    vine(r, f)
                elif mat == "eye":
                    for y in range(r[1], r[3]):
                        for x in range(r[0], r[2]):
                            put(x, y, C["G"][0] if (y == r[1] and r[0] < x < r[2] - 1) else C["G"][2], True)
                elif mat == "heart":
                    cx, cy = (r[0] + r[2] - 1) / 2, (r[1] + r[3] - 1) / 2
                    for y in range(r[1], r[3]):
                        for x in range(r[0], r[2]):
                            q = max(abs(x - cx), abs(y - cy)) / max(1, (r[2] - r[0]) / 2)
                            put(x, y, C["G"][0 if q < 0.3 else (1 if q < 0.6 else (2 if q < 0.85 else 4))], True)
                elif mat.startswith("pcrystal"):
                    crystal_face(r, f, mat)
                elif mat == "flower":
                    for y in range(r[1], r[3]):
                        for x in range(r[0], r[2]):
                            l = 3 if f == "up" else (1 if f == "down" else 2)
                            if (x + y) % 3 == 0:
                                l = max(0, l - 1)
                            put(x, y, C["petal"][l])
    return base, glow
