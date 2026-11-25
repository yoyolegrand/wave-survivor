"""Aperçu fidèle d'un modèle Minecraft : boîtes + UV « box » + texture, projection orthographique, tampon de profondeur."""
import math
import numpy as np
from PIL import Image, ImageFilter
from texture import regions, key, iter_parts


def R3(rx, ry, rz):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def triangles(root, uv):
    """Liste de (3 sommets modèle, 3 uv) pour toutes les faces."""
    out = []

    def rec(p, M, T):
        Mp = M @ R3(*p.rot) @ np.diag(getattr(p, 'scale', [1.0, 1.0, 1.0]))
        Tp = T + M @ np.array(p.pivot, float)
        for c in p.cubes:
            mat, x, y, z, w, h, d = c
            u, v = uv[key(c)]
            X0, Y0, Z0, X1, Y1, Z1 = x, y, z, x + w, y + h, z + d
            V = {"v": (X0, Y0, Z0), "v1": (X1, Y0, Z0), "v2": (X1, Y1, Z0), "v3": (X0, Y1, Z0),
                 "v4": (X0, Y0, Z1), "v5": (X1, Y0, Z1), "v6": (X1, Y1, Z1), "v7": (X0, Y1, Z1)}
            Rg = regions(u, v, int(w), int(h), int(d))
            faces = {"down": ("v5", "v4", "v", "v1"), "up": ("v2", "v3", "v7", "v6"), "west": ("v", "v4", "v7", "v3"),
                     "north": ("v1", "v", "v3", "v2"), "east": ("v5", "v1", "v2", "v6"), "south": ("v4", "v5", "v6", "v7")}
            for f, names in faces.items():
                u1, v1, u2, v2 = Rg[f]
                if f == "up":
                    u1, v1, u2, v2 = Rg[f][0], Rg[f][3], Rg[f][2], Rg[f][1]
                P = [Mp @ np.array(V[n], float) + Tp for n in names]
                UV = [(u2, v1), (u1, v1), (u1, v2), (u2, v2)]
                out.append((P[0], P[1], P[2], UV[0], UV[1], UV[2], mat))
                out.append((P[0], P[2], P[3], UV[0], UV[2], UV[3], mat))
        for ch in p.children:
            rec(ch, Mp, Tp)
    rec(root, np.eye(3), np.zeros(3))
    return out


def render(root, uv, tex, glow, size=(900, 1100), yaw=35, pitch=12, scale=None, center=(0, -40, 0),
           bg=((10, 6, 22), (40, 22, 62)), bloom=True, fit=None, ground=True):
    """fit = (cx, cy, scale) imposé, sinon calculé pour remplir l'image (renvoyé dans img.info['fit'])."""
    W, H = size
    T = np.asarray(tex).astype(np.float32)
    Gt = np.asarray(glow).astype(np.float32)
    th, tw = T.shape[:2]
    img = np.zeros((H, W, 3), np.float32)
    for y in range(H):
        t = y / H
        img[y] = [bg[0][i] * (1 - t) + bg[1][i] * t for i in range(3)]
    zb = np.full((H, W), -1e9, np.float32)
    gl = np.zeros((H, W, 3), np.float32)
    # modèle -> affichage : x et y inversés (comme le rendu d'entité de Minecraft), puis caméra
    cy, sy = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    cp, sp = math.cos(math.radians(pitch)), math.sin(math.radians(pitch))
    light = np.array([-0.4, 0.8, 0.45]); light /= np.linalg.norm(light)

    def cam(P):
        x, y, z = -P[0], -P[1], P[2]
        x2, z2 = x * cy + z * sy, -x * sy + z * cy          # lacet
        y2, z3 = y * cp - z2 * sp, y * sp + z2 * cp          # tangage
        return x2, y2, z3, np.array([x, y, z])

    tris = triangles(root, uv)
    if fit is None:
        pts = np.array([cam(P)[:2] for t in tris for P in t[:3]])
        mn, mx = pts.min(0), pts.max(0)
        sc = scale or 0.88 * min(W / (mx[0] - mn[0]), H / (mx[1] - mn[1]))
        fit = ((mn[0] + mx[0]) / 2, (mn[1] + mx[1]) / 2, sc)
    fcx, fcy, sc = fit

    def view(P):
        x2, y2, z3, w = cam(P)
        return np.array([W / 2 + (x2 - fcx) * sc, H / 2 - (y2 - fcy) * sc, z3]), w

    for P0, P1, P2, a, b, c, mat in tris:
        A, wa = view(P0); B, wb = view(P1); Cc, wc = view(P2)
        n = np.cross(wb - wa, wc - wa)
        nn = np.linalg.norm(n)
        if nn < 1e-9:
            continue
        n /= nn
        shade = 0.5 + 0.5 * max(0.0, float(n @ light)) + 0.12 * abs(n[1])
        xs = [A[0], B[0], Cc[0]]; ys = [A[1], B[1], Cc[1]]
        x0, x1 = max(0, int(min(xs))), min(W - 1, int(max(xs)) + 1)
        y0, y1 = max(0, int(min(ys))), min(H - 1, int(max(ys)) + 1)
        if x0 > x1 or y0 > y1:
            continue
        X, Y = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        d = (B[1] - Cc[1]) * (A[0] - Cc[0]) + (Cc[0] - B[0]) * (A[1] - Cc[1])
        if abs(d) < 1e-9:
            continue
        l1 = ((B[1] - Cc[1]) * (X - Cc[0]) + (Cc[0] - B[0]) * (Y - Cc[1])) / d
        l2 = ((Cc[1] - A[1]) * (X - Cc[0]) + (A[0] - Cc[0]) * (Y - Cc[1])) / d
        l3 = 1 - l1 - l2
        m = (l1 >= -1e-4) & (l2 >= -1e-4) & (l3 >= -1e-4)
        if not m.any():
            continue
        z = l1 * A[2] + l2 * B[2] + l3 * Cc[2]
        U = l1 * a[0] + l2 * b[0] + l3 * c[0]
        V = l1 * a[1] + l2 * b[1] + l3 * c[1]
        ui = np.clip(np.floor(U - 1e-3 * np.sign(U - (a[0] + b[0] + c[0]) / 3)).astype(int), 0, tw - 1)
        vi = np.clip(np.floor(V - 1e-3 * np.sign(V - (a[1] + b[1] + c[1]) / 3)).astype(int), 0, th - 1)
        sub = zb[y0:y1 + 1, x0:x1 + 1]
        texel = T[vi, ui]
        ok = m & (z > sub) & (texel[..., 3] > 0)
        if not ok.any():
            continue
        sub[ok] = z[ok]
        col = texel[..., :3] * shade
        g = Gt[vi, ui]
        gm = g[..., 3] > 0
        col = np.where(gm[..., None], g[..., :3], col)
        img[y0:y1 + 1, x0:x1 + 1][ok] = col[ok]
        gsub = gl[y0:y1 + 1, x0:x1 + 1]
        gsub[ok] = np.where(gm[ok][:, None], g[..., :3][ok], 0)
    out = img
    if ground:   # niveau du sol de l'entité (y modèle = 24) : brume de l'abîme en dessous
        gy = int(H / 2 - ((-24) * cp - fcy) * sc)
        for yy in range(max(0, gy), H):
            a = min(1.0, (yy - gy) / (H * 0.35)) * 0.85
            out[yy] = out[yy] * (1 - a) + np.array([46, 20, 78]) * a
    if bloom:
        gi = Image.fromarray(np.clip(gl, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(6))
        out = out + np.asarray(gi, np.float32) * 0.55
    im = Image.fromarray(np.clip(out, 0, 255).astype(np.uint8))
    im.info["fit"] = fit
    return im
