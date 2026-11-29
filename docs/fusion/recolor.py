"""Fusion de textures : la relique 1 garde sa forme et ses reliefs, la relique 2 lui donne sa palette."""
import numpy as np
from PIL import Image

def frame0(p):
    im = Image.open(p).convert('RGBA'); return im.crop((0, 0, im.width, im.width))

def lum(c): return c[..., 0] * 0.299 + c[..., 1] * 0.587 + c[..., 2] * 0.114

def kmeans(X, k, it=20, seed=0):
    r = np.random.default_rng(seed); k = min(k, len(np.unique(X, axis=0)))
    C = X[r.choice(len(X), k, replace=False)]
    for _ in range(it):
        lab = ((X[:, None] - C[None]) ** 2).sum(-1).argmin(1)
        for j in range(k):
            if (lab == j).any(): C[j] = X[lab == j].mean(0)
    return C, lab

def fuse(a_img, b_img, k=4, keep_outline=True):
    A = np.asarray(a_img).astype(float); B = np.asarray(b_img).astype(float)
    ma = A[..., 3] > 20; mb = B[..., 3] > 20
    pa = A[ma][:, :3]; pb = B[mb][:, :3]
    la = lum(pa)
    body = la >= 40 if keep_outline else np.ones(len(pa), bool)      # le contour très sombre reste tel quel
    Ca, laba = kmeans(pa[body], k); Cb, labb = kmeans(pb[lum(pb) >= 40] if (lum(pb) >= 40).sum() > k else pb, k, seed=1)
    # couleurs de la relique 2 classées par importance (surface × saturation), idem pour la relique 1
    def rank(C, lab, X):
        area = np.bincount(lab, minlength=len(C)); sat = C.max(1) - C.min(1) + 20
        return np.argsort(-(area * sat))
    ra, rb = rank(Ca, laba, pa[body]), rank(Cb, labb, pb)
    m = {ra[i]: rb[min(i, len(rb) - 1)] for i in range(len(ra))}
    newc = pa.copy(); sub = newc[body]
    for j in range(len(Ca)):
        sel = laba == j; tgt = Cb[m[j]]
        # on garde le relief : luminosité du pixel / luminosité moyenne de sa couleur d'origine
        ratio = (lum(sub[sel]) + 8) / (lum(Ca[j][None])[0] + 8)
        sub[sel] = np.clip(tgt[None] * ratio[:, None], 0, 255)
    newc[body] = sub
    out = A.copy(); o = out[ma]; o[:, :3] = newc; out[ma] = o
    return Image.fromarray(out.astype(np.uint8), 'RGBA')

if __name__ == '__main__':
    from PIL import ImageDraw, ImageFont
    S = 'src/'
    pairs = [('ring_of_grudged', 'affinity_ring_ice', 'Ring of Grudged', 'Ice Affinity Ring', 'Bague'),
             ('necklace_of_tide', 'necklace_of_the_desert', 'Necklace of Tide', 'Necklace of the Desert', 'Collier'),
             ('affinity_ring_fire', 'firestorm_ring', 'Fire Affinity Ring', 'Firestorm Ring', 'Bague'),
             ('amulet_of_spectral_shift', 'necklace_of_tide', 'Amulet of Spectral Shift', 'Necklace of Tide', 'Collier')]
    F = ImageFont.truetype('/home/claude/kit/out/font/cinzel.ttf', 26); f2 = ImageFont.truetype('/home/claude/kit/out/font/inter.ttf', 18)
    sheet = Image.new('RGBA', (1500, 60 + 250 * len(pairs)), (16, 14, 24, 255)); d = ImageDraw.Draw(sheet)
    d.text((40, 16), 'Fusion des textures : forme de la relique 1, couleurs de la relique 2', font=F, fill=(236, 196, 110))
    for k, (a, b, na, nb, slot) in enumerate(pairs):
        A = frame0(S + a + '.png'); Bi = frame0(S + b + '.png'); R = fuse(A, Bi)
        y = 70 + k * 250
        for i, (im, lab) in enumerate([(A, na + '  (relique 1)'), (Bi, nb + '  (relique 2)'), (R, 'Relique fusionnée')]):
            x = 60 + i * 480
            d.rounded_rectangle((x - 10, y - 6, x + 182, y + 186), 14, fill=(30, 28, 44, 255), outline=(236, 196, 110, 255) if i == 2 else (70, 70, 90, 255), width=3)
            sheet.alpha_composite(im.resize((176, 176), Image.NEAREST), (x - 2, y + 2))
            d.text((x - 6, y + 196), lab, font=f2, fill=(230, 226, 214))
            if i < 2: d.text((x + 260, y + 66), '+' if i == 0 else '=', font=ImageFont.truetype('/home/claude/kit/out/font/cinzel_title.ttf', 60), fill=(63, 200, 192))
        d.text((1340, y + 70), slot, font=f2, fill=(150, 156, 172))
    sheet.save('fusion_textures.png'); print('ok')
