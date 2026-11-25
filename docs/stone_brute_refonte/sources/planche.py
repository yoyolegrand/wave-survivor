import model, texture, paint, raster, javaparse
from PIL import Image, ImageDraw, ImageFont
F = lambda s, b=False: ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans%s.ttf" % ("-Bold" if b else ""), s)
texture.TEX_W = 256
root = model.build(); uv, th = texture.pack(root)
tex, glow = paint.paint(root, uv, th)
tex.save("stone_brute.png"); glow.save("stone_brute_glow.png")
nbox = sum(len(p.cubes) for p in texture.iter_parts(root))
oroot, ouv = javaparse.parse("/mnt/user-data/uploads/StoneBruteModel.java"); oroot.scale = [0.5] * 3
otex = Image.open("/mnt/user-data/uploads/stone_brute.png").convert("RGBA"); oglow = Image.open("/mnt/user-data/uploads/stone_brute_glow.png").convert("RGBA")
old = raster.render(oroot, ouv, otex, oglow, size=(520, 640), yaw=205, pitch=8)
model.animate(0)
new = raster.render(root, uv, tex, glow, size=(520, 640), yaw=205, pitch=8, fit=old.info["fit"])
prof = raster.render(root, uv, tex, glow, size=(520, 640), yaw=250, pitch=8, fit=old.info["fit"])
back = raster.render(root, uv, tex, glow, size=(520, 640), yaw=25, pitch=8, fit=old.info["fit"])
fit = old.info["fit"]
t = model.P["torso"]; kids, cubes, rk = t.children, t.cubes, root.children
t.children, t.cubes, root.children = [model.P["head"]], [], [t]
hf = raster.render(root, uv, tex, glow, size=(520, 520), yaw=222, pitch=6, ground=False).info["fit"]
t.children, t.cubes, root.children = kids, cubes, rk
head = raster.render(root, uv, tex, glow, size=(520, 520), yaw=222, pitch=6, fit=(hf[0], hf[1], hf[2] * 0.8), ground=False)
shots = []
for p, lab in ((0.3, "1. saisit un rocher"), (0.62, "2. le soulève"), (0.78, "3. le lance")):
    model.animate(10, throw=p)
    im = raster.render(root, uv, tex, glow, size=(400, 520), yaw=240, pitch=8)
    ImageDraw.Draw(im).text((14, 12), lab, font=F(16, True), fill=(240, 230, 250)); shots.append(im)
W = 520 * 4 + 50
S = Image.new("RGB", (W, 100 + 640 + 40 + 520 + 40), (14, 9, 24))
d = ImageDraw.Draw(S)
d.text((25, 18), "Stone Brute — proposition de refonte", font=F(34, True), fill=(238, 224, 255))
d.text((25, 62), "Même masse imposante et même corruption rose, silhouette et visage inspirés du golem de fer (%d boîtes, texture 256 × 256 + calque lumineux)" % nbox,
       font=F(16), fill=(190, 180, 215))
for i, (im, lab) in enumerate(((old, "ACTUEL"), (new, "REFONTE — de trois quarts"), (prof, "Refonte — profil (dos voûté)"), (back, "Refonte — de dos"))):
    S.paste(im, (10 + i * 530, 100))
    d.text((10 + i * 530 + 260, 748), lab, font=F(17, True), fill=(255, 210, 120) if i == 0 else (230, 225, 245), anchor="mt")
S.paste(head, (10, 790)); d.text((270, 1318), "Visage : arcade unique + long nez", font=F(16, True), fill=(230, 225, 245), anchor="mt")
for i, im in enumerate(shots):
    S.paste(im, (550 + i * 410, 790))
d.text((550 + 615, 1318), "Nouvelle compétence : LANCER DE ROCHER", font=F(16, True), fill=(230, 225, 245), anchor="mt")
S.save("stone_brute_refonte.png"); print(S.size)
