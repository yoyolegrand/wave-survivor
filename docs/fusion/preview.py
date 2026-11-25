"""Rendu des modèles JSON de l'astrolabe (lecture des vrais fichiers) + animation de fusion en spirale."""
import sys, json, math
sys.path.insert(0, '/home/claude/forge3d'); sys.path.insert(0, '/home/claude/fusion')
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from forge3d import *
from vox import Scene
from recolor import frame0, fuse
import krender as KR
KR.SC = 19
RW, RH, RCY = 620, 640, 600
A_ = '/home/claude/fusion/final/out/assets/wavesurvivor/'
CENTER = np.array([8, 14, 8], float)
FACE = {'north': ((0, 0, 0), (1, 0, 0), (0, 1, 0), (0, 0, -1)), 'south': ((0, 0, 1), (1, 0, 0), (0, 1, 0), (0, 0, 1)),
        'west': ((0, 0, 0), (0, 0, 1), (0, 1, 0), (-1, 0, 0)), 'east': ((1, 0, 0), (0, 0, 1), (0, 1, 0), (1, 0, 0)),
        'up': ((0, 1, 0), (1, 0, 0), (0, 0, 1), (0, 1, 0)), 'down': ((0, 0, 0), (1, 0, 0), (0, 0, 1), (0, -1, 0))}
_tc = {}
def tex(path):
    if path not in _tc: _tc[path] = np.asarray(Image.open(A_ + 'textures/' + path.split(':')[1] + '.png').convert('RGB')).astype(float)
    return _tc[path]
def Rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def Ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def Rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])
def to_world(p): return np.array([16 - p[0] - 8, p[1] + Y0, 16 - p[2] - 8])
def build(S, name, frame=0, M=None, scale=1.0, emk=2.0, tex_over=None):
    md = json.load(open(A_ + 'models/block/%s.json' % name)); tx_ = dict(md['textures'])
    if tex_over: tx_.update(tex_over)
    M = np.eye(3) if M is None else M
    for e in md['elements']:
        fr, to = np.array(e['from'], float), np.array(e['to'], float); ext = to - fr
        R = np.eye(3); org = np.zeros(3)
        if 'rotation' in e:
            r = e['rotation']; org = np.array(r['origin'], float); R = {'x': Rx, 'y': Ry, 'z': Rz}[r['axis']](math.radians(r['angle']))
        glow = 'forge_data' in e
        for fn, fd in e['faces'].items():
            o, a_, b_, n = FACE[fn]
            P0 = fr + np.array(o) * ext; A = np.array(a_) * ext; B = np.array(b_) * ext
            tx = tex(tx_[fd['texture'][1:]]); fh = tx.shape[0] // 32; f0 = (frame % fh) * 32
            u0, v0, u1, v1 = fd['uv']
            nu = max(1, int(round(np.linalg.norm(A) * 2))); nv = max(1, int(round(np.linalg.norm(B) * 2)))
            for i in range(nu):
                for j in range(nv):
                    tu = u0 + (u1 - u0) * (i + 0.5) / nu
                    tv = v0 + (v1 - v0) * ((1 - (j + 0.5) / nv) if fn not in ('up', 'down') else (j + 0.5) / nv)
                    col = tx[f0 + min(31, int(tv * 2)), min(31, int(tu * 2))]
                    q0 = P0 + A * i / nu + B * j / nv
                    pts = [R @ (p - org) + org for p in (q0, q0 + A / nu, q0 + B / nv)]
                    pts = [(M @ (p - CENTER)) * scale + CENTER for p in pts]
                    pts = [to_world(p) for p in pts]
                    nn = M @ (R @ np.array(n, float)); nn = np.array([-nn[0], nn[1], -nn[2]])
                    S.faces.append((pts[0], pts[1] - pts[0], pts[2] - pts[0], nn, col, emk if glow else 0.0, 0))

CAM_YAW = 0.62
def relic(S, img, pos, size=7.0, spin=0.0, em=0.6, alpha_k=1.0):
    """Objet 16×16 en plaque de voxels, face caméra, tourne sur lui-même (spin)."""
    a = np.asarray(img.convert('RGBA')).astype(float); px = size / 16
    yaw = math.pi - CAM_YAW + spin; right = np.array([math.cos(yaw), 0, math.sin(yaw)])
    w = to_world(pos)
    for y in range(16):
        for x in range(16):
            if a[y, x, 3] < 128: continue
            c = w + right * (x - 7.5) * px + np.array([0, (7.5 - y) * px, 0])
            S.box(c[0] - px / 2, c[1] - px / 2, c[2] - px / 2, px, px, px, a[y, x, :3] * alpha_k, em)

A = frame0('/home/claude/fusion/src/necklace_of_tide.png'); B = frame0('/home/claude/fusion/src/necklace_of_the_desert.png'); FU = fuse(A, B)

def scene(rot, active, frame, r1=None, r2=None, res=None, core_s=1.0, spark=0, ring_k=1.0, flash=0):
    S = Scene(); plinth(S)
    build(S, 'fusion_astrolabe_active' if active else 'fusion_astrolabe', frame)
    build(S, 'fusion_astrolabe_ring_outer', 0, Ry(rot) @ Rx(0.5), emk=2.0 * ring_k)
    build(S, 'fusion_astrolabe_ring_inner', 0, Ry(-1.35 * rot) @ Rz(-0.5), emk=2.0 * ring_k)
    if core_s > 0.05: build(S, 'fusion_astrolabe_core', frame, Ry(rot * 2), scale=core_s, emk=2.2 + flash)
    for r in (r1, r2):
        if r: relic(S, r[0], r[1], spin=r[2], em=r[3] if len(r) > 3 else 0.5)
    if res: relic(S, FU, res[0], size=res[1], spin=res[2], em=0.9)
    if spark: sparks(S, to_world(CENTER), spark, 6, frame, 'B8F8F0', 3.0)
    if flash: ring(S, (0, Y0 + 2.2, 0), 9 + flash * 3, '9AF5EE', 3.0, n=36, y=0.2)
    return S

if __name__ == '__main__':
    which = sys.argv[1] if len(sys.argv) > 1 else 'still'
    if which == 'still':
        out = []
        for act in (False, True):
            S = scene(0.25, act, 0); out.append(render(S, RW, RH, RCY, bloom=1.2))
        sh = Image.new('RGB', (out[0].width * 2, out[0].height))
        for i, o in enumerate(out): sh.paste(o.convert('RGB'), (i * o.width, 0))
        sh.save('preview_model.png'); print('ok')

    if which == 'anim':
        FONT = ImageFont.truetype('/home/claude/kit/out/font/cinzel.ttf', 28)
        TL = []; rot = 0.0; th = 0.0
        for i in range(3): rot += 0.12; TL.append(dict(rot=rot, act=False, cap='', d=140))
        for i in range(3):
            rot += 0.12; b = math.sin(i * 1.3) * 0.4
            TL.append(dict(rot=rot, act=False, r1=(A, CENTER + [7.5, b, 0], 0.0), r2=(B, CENTER + [-7.5, -b, 0], 0.0) if i > 0 else None,
                           cap='Relics placed' if i else 'Shape relic placed', d=260))
        N = 14
        for i in range(N):
            t = (i + 1) / N; w = 0.35 + 2.2 * t ** 1.6; th += w; rot += 0.12 + 0.9 * t
            r = 7.5 * (1 - t ** 1.4); y = 0.5 * math.sin(th * 0.5) * (1 - t)
            p1 = CENTER + [r * math.cos(th), y, r * math.sin(th)]; p2 = CENTER + [r * math.cos(math.pi - th), -y, r * math.sin(math.pi - th)]
            TL.append(dict(rot=rot, act=True, r1=(A, p1, 0.6 * math.sin(th), 0.5 + 1.2 * t), r2=(B, p2, -0.6 * math.sin(th), 0.5 + 1.2 * t), core_s=1.0 + 0.5 * t,
                           spark=int(14 * t), ring_k=1 + t, cap='Fusing...', d=max(60, int(150 - 90 * t))))
        for k in (1, 2):
            rot += 0.9; TL.append(dict(rot=rot, act=True, core_s=1.6 if k == 1 else 0.0, flash=k, spark=24, ring_k=2.0, cap='', d=90))
        for i in range(6):
            sp = max(0.12, 0.8 - 0.14 * i); rot += sp; s_ = min(9.0, 3.0 + 1.5 * i)
            TL.append(dict(rot=rot, act=i < 3, core_s=0.0, res=(CENTER + [0, 0.4 * math.sin(i), 0], s_, 0.25 * math.sin(i * 0.9)), spark=12 if i < 2 else 0,
                           ring_k=1.5 if i < 3 else 1.0, cap='Fused relic', d=1400 if i == 5 else 110))
        frames, durs = [], []
        for fi, f in enumerate(TL):
            S = scene(f['rot'], f['act'], fi, f.get('r1'), f.get('r2'), f.get('res'), f.get('core_s', 1.0), f.get('spark', 0), f.get('ring_k', 1.0), f.get('flash', 0))
            im = render(S, RW, RH, RCY, bloom=1.0 + 0.5 * f.get('ring_k', 1.0) - 0.5 + (0.8 if f.get('flash') else 0)).convert('RGB')
            if f['cap']:
                d = ImageDraw.Draw(im); col = (255, 226, 140) if f['cap'] == 'Fused relic' else (240, 232, 214)
                tw = d.textlength(f['cap'], font=FONT); d.text(((RW - tw) / 2 + 2, RH - 52), f['cap'], font=FONT, fill=(0, 0, 0))
                d.text(((RW - tw) / 2, RH - 54), f['cap'], font=FONT, fill=col)
            frames.append(im); durs.append(f['d']); print(fi, flush=True)
            if fi == 4: im.save('astro_v2_placed.png')
            if fi == 14: im.save('astro_v2_spiral.png')
        frames[-1].save('astro_v2_result.png')
        frames[0].save('anim_astrolabe_v3.gif', save_all=True, append_images=frames[1:], duration=durs, loop=0)
        print('done')
