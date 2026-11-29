"""STONE BRUTE — REFONTE (2.0). Espace modèle Minecraft dessiné à l'échelle 2 (racine réduite de moitié) : y vers le BAS,
sol à y = 48 dans ces unités, avant = -Z. Inspiré du golem de fer (grand nez, arcade unique, longs bras, lianes) tout en
gardant la masse du Stone Brute (épaules en rochers, poings énormes) et sa corruption rose (fissures, cristaux, fleur fanée)."""
import math


class Part:
    def __init__(self, name, pivot=(0, 0, 0), rot=(0, 0, 0)):
        self.name, self.pivot, self.rot = name, list(pivot), list(rot)
        self.rest_pivot, self.rest_rot = list(pivot), list(rot)
        self.scale = [1.0, 1.0, 1.0]
        self.cubes, self.children = [], []

    def box(self, mat, x, y, z, w, h, d):
        self.cubes.append((mat, x, y, z, w, h, d))
        return self

    def add(self, p):
        self.children.append(p)
        return p


def crystal(parent, name, pos, rot, s):
    c = parent.add(Part(name, pos, rot))
    a, b = max(2, round(5 * s)), max(2, round(3 * s))
    h1, h2, h3 = round(7 * s), round(6 * s), round(4 * s)
    c.box("pcrystal", -a / 2, -h1, -a / 2, a, h1, a)
    c.box("pcrystal_mid", -b / 2, -h1 - h2, -b / 2, b, h2, b)
    c.box("pcrystal_tip", -1, -h1 - h2 - h3, -1, 2, h3, 2)


HUNCH = 0.14
P = {}


def build():
    P.clear()
    root = Part("root")
    root.scale = [0.5, 0.5, 0.5]
    P["pelvis"] = root.add(Part("pelvis"))
    P["pelvis"].box("stone", -15, -4, -9, 30, 12, 18)
    for sx, nm in ((-1, "leg_r"), (1, "leg_l")):
        leg = root.add(Part(nm, (sx * 11, 8, 0)))
        leg.box("stone", -8, 0, -8, 16, 20, 16)
        shin = leg.add(Part(nm + "_shin", (0, 19, 0)))
        shin.box("stone", -9, 0, -9, 18, 17, 18)
        shin.box("stone_dark", -10, 15, -12, 20, 6, 22)                 # pied
        P[nm], P[nm + "_shin"] = leg, shin
    torso = root.add(Part("torso", (0, -4, 0), (HUNCH, 0, 0)))
    torso.box("stone", -13, -14, -9, 26, 14, 18)                        # taille étroite (golem de fer)
    torso.box("chest", -23, -44, -12, 46, 30, 24)                       # grand poitrail
    torso.box("stone_moss", -18, -50, -8, 36, 7, 20)                    # haut du dos
    torso.box("heart", -4, -34, -13, 8, 8, 1)                           # cœur corrompu, d'où partent les fissures
    for k, (x, h) in enumerate(((-19, 20), (-12, 26), (9, 16), (16, 23))):
        torso.box("vine", x, -44, -13, 4, h, 1)                         # lianes pendantes sur le poitrail
    P["torso"] = torso
    # ── tête « golem de fer » : basse et en avant, arcade unique, long nez ──
    head = torso.add(Part("head", (0, -48, -7), (-HUNCH, 0, 0)))
    head.box("stone_moss", -10, -22, -10, 20, 22, 18)
    head.box("moss", -10.5, -23, -10.5, 21, 3, 19)                      # mousse sur le crâne
    head.box("stone_dark", -11, -17, -13, 22, 4, 4)                     # arcade
    head.box("eye", -8, -13, -10.5, 5, 2, 1)
    head.box("eye", 3, -13, -10.5, 5, 2, 1)
    head.box("nose", -2.5, -13, -15, 5, 11, 5)                          # LE NEZ
    head.box("stone_dark", -6, -3, -10.5, 12, 2, 1)                     # bouche (fente)
    P["head"] = head
    # ── bras : épaule-rocher, longs bras, poings énormes ──
    for sx, nm in ((-1, "arm_r"), (1, "arm_l")):
        arm = torso.add(Part(nm, (sx * 31, -42, 0), (-HUNCH + 0.05, 0, -sx * 0.1)))
        arm.box("stone_moss", -12, -12, -12, 24, 20, 24)                # épaule-rocher
        arm.box("moss", -12.5, -13, -12.5, 25, 3, 25)
        arm.box("vine", sx * 8 - 2, -10, -13, 4, 22, 1)                  # liane qui pend de l'épaule
        arm.box("stone", -8, 6, -8, 16, 24, 16)                         # bras
        fore = arm.add(Part(nm + "_fore", (0, 28, 0), (-0.12, 0, 0)))
        fore.box("stone", -9, 0, -9, 18, 24, 18)                        # avant-bras
        fore.box("stone_dark", -11, 22, -11, 22, 16, 22)                # poing
        P[nm], P[nm + "_fore"] = arm, fore
    # cristaux de corruption sur l'épaule gauche, fleur fanée sur l'épaule droite
    for k, (x, z, rx, rz, s) in enumerate(((2, 2, 0.2, 0.45, 1.4), (-4, 5, 0.55, 0.15, 1.0), (6, -4, -0.25, 0.7, 0.8))):
        crystal(P["arm_l"], "arm_l_crystal%d" % k, (x, -13, z), (rx, 0, rz), s)
    fl = P["arm_r"].add(Part("flower", (-4, -13, -3), (0.25, 0, -0.35)))
    fl.box("vine", -0.5, -8, -0.5, 1, 8, 1)
    fl.box("flower", -2.5, -11, -2.5, 5, 3, 5)
    P["flower"] = fl
    return root


# ─── Animations (identiques au Java) ───
def env(p):
    return math.sin(math.pi * max(0.0, min(1.0, p)))


def kf(p, keys):
    if p <= keys[0][0]:
        return keys[0][1]
    for (a, va), (b, vb) in zip(keys, keys[1:]):
        if p <= b:
            u = (p - a) / (b - a) if b > a else 1.0
            u = u * u * (3 - 2 * u)
            return va + (vb - va) * u
    return keys[-1][1]


K = {
    # LANCER DE ROCHER : se baisse et saisit (0-0.35), soulève au-dessus de la tête (0.35-0.62), lance (0.62-0.8), revient
    "throw_arm": [(0, 0), (0.3, -0.9), (0.38, -0.9), (0.6, -3.0), (0.68, -3.0), (0.8, -1.2), (1, 0)],
    "throw_torso": [(0, 0), (0.3, 0.5), (0.38, 0.5), (0.6, -0.25), (0.68, -0.25), (0.8, 0.35), (1, 0)],
    "throw_knee": [(0, 0), (0.3, 0.55), (0.38, 0.55), (0.6, 0), (1, 0)],
}


def animate(t, walk=0.0, amount=0.0, attack=0.0, throw=-1.0):
    """attack = avancement de la Frappe écrasante (0 si aucune) ; throw = avancement du lancer (-1 si aucun)."""
    torso, head = P["torso"], P["head"]
    root_y = 0.0
    w = walk * 0.42
    a = min(1.0, amount * 1.4)
    for nm, ph in (("leg_l", 0.0), ("leg_r", math.pi)):
        P[nm].rot = [math.cos(w + ph) * 0.85 * a, 0, 0]
    P["leg_l_shin"].rot = [max(0.0, -math.sin(w)) * 0.7 * a, 0, 0]
    P["leg_r_shin"].rot = [max(0.0, math.sin(w)) * 0.7 * a, 0, 0]
    impact = 1 - abs(math.sin(w))
    torso.pivot = [0, -4 + impact * impact * 3.0 * a, 0]
    torso.rot = [HUNCH + 0.08 * a + 0.02 * math.sin(t * 0.05), math.cos(w) * 0.12 * a, math.sin(w) * 0.13 * a]
    head.rot = [-HUNCH + 0.03 * math.sin(t * 0.04), -math.cos(w) * 0.08 * a, -math.sin(w) * 0.1 * a]
    P["flower"].rot = [0.25 + 0.06 * math.sin(t * 0.09), 0, -0.35 + 0.05 * math.sin(t * 0.07)]
    for sx, nm, ph in ((-1, "arm_r", 0.0), (1, "arm_l", math.pi)):
        P[nm].rot = [-HUNCH + 0.05 + math.cos(w + ph) * 0.7 * a, 0, -sx * (0.1 + 0.06 * a + 0.02 * math.sin(t * 0.04))]
        P[nm + "_fore"].rot = [-0.12 - max(0.0, math.sin(w + ph - 0.6)) * 0.35 * a, 0, 0]
    if attack > 0:   # FRAPPE ÉCRASANTE (inchangée) : le poing droit se lève très haut puis s'abat
        tw = 1 - abs(1 - 2 * attack)
        P["arm_r"].rot[0] += -2.7 + 2.6 * tw
        P["arm_r_fore"].rot[0] += 0.3
        torso.rot[0] += 0.25 * (1 - tw)
    if throw >= 0:   # LANCER DE ROCHER
        ar = kf(throw, K["throw_arm"])
        for nm in ("arm_r", "arm_l"):
            P[nm].rot[0] += ar
        torso.rot[0] += kf(throw, K["throw_torso"])
        k = kf(throw, K["throw_knee"])
        for nm in ("leg_r", "leg_l"):
            P[nm].rot[0] -= k
            P[nm + "_shin"].rot[0] += 2 * k
        root_y = 9 * k
    torso.pivot[1] += root_y
    P["pelvis"].pivot = [0, root_y, 0]
    P["leg_l"].pivot = [11, 8 + root_y, 0]
    P["leg_r"].pivot = [-11, 8 + root_y, 0]
