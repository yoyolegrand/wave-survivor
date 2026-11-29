"""Lit un createBodyLayer() Java (CubeListBuilder) et reconstruit l'arbre de pièces pour l'aperçu."""
import re
from PIL import Image


class Part:
    def __init__(self, name, pivot=(0, 0, 0), rot=(0, 0, 0)):
        self.name, self.pivot, self.rot = name, list(pivot), list(rot)
        self.rest_pivot, self.rest_rot = list(pivot), list(rot)
        self.scale = [1.0, 1.0, 1.0]
        self.cubes, self.children = [], []

    def add(self, p):
        self.children.append(p)
        return p


def num(s):
    return float(s.strip().rstrip("fF"))


def parse(path):
    src = open(path, encoding="utf-8").read()
    body = src[src.index("createBodyLayer"):]
    root = Part("root")
    var = {"root": root}
    uv = {}
    n = 0
    pat = re.compile(r'(?:PartDefinition (\w+) = )?(\w+)\.addOrReplaceChild\("(\w+)", CubeListBuilder\.create\(\)(.*?), PartPose\.(ZERO|\w+\((.*?)\))\);')
    for m in pat.finditer(body):
        newvar, parent, name, cubes, pose, args = m.groups()
        pv, rt = (0, 0, 0), (0, 0, 0)
        if pose != "ZERO":
            a = [num(x) for x in args.split(",")]
            if pose.startswith("offsetAndRotation"):
                pv, rt = a[:3], a[3:6]
            elif pose.startswith("offset"):
                pv = a[:3]
            elif pose.startswith("rotation"):
                rt = a[:3]
        p = Part(name, pv, rt)
        for cm in re.finditer(r'\.texOffs\((\d+), (\d+)\)(?:\.mirror\((\w+)\))?\.addBox\(([^)]*)\)', cubes):
            u, v, mir, box = cm.groups()
            x, y, z, w, h, d = [num(t) for t in box.split(",")[:6]]
            mat = "c%d" % n
            n += 1
            p.cubes.append((mat, x, y, z, w, h, d))
            uv[(mat, int(w), int(h), int(d))] = (int(u), int(v))
        var[parent].add(p)
        if newvar:
            var[newvar] = p
    return root, uv
