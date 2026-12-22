#!/usr/bin/env python3
"""Build Blossom's MakeHuman head assets (stage 2) from MakeHuman's CC0 data.

Usage:
  python3 tools/makehuman/build_assets.py --mh-data <makehuman clone>/makehuman/data \
      --skin-tex <projected 4096 skin texture> --out app/src/main/assets/heads/makehuman

Writes head.bin, lashes.bin, skin.jpg, lash_alpha.png, meta.txt and NOTICE.txt. See README.md.
"""
import argparse, json, os, struct, subprocess, sys, tempfile
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
MH_COMMIT = 'a8bc2d54ff0ac92e78ff71431b1023eda42bf482'
HEAD_CUT_Y = 5.75      # MakeHuman units; after the eye fit this lands at Blossom's neck join (~5.25)
SUBDIV_LEVELS = 1      # ~16.6k vertices (level 2 is ~66k)
SKIN_SIZE = 2048
LASH_SIZE = 512
UV_PAD = 8             # texels of padding around the head's UV box


def tri_fan(face):
    return [[face[0], face[k], face[k + 1]] for k in range(1, len(face) - 1)]


def split_uv_seams(V, N, F, FT, UV):
    """One output vertex per (position, uv) pair; triangles reindexed. Normals stay per position (smooth seams)."""
    key, pos, uvs, nrm, tris = {}, [], [], [], []
    for f, ft in zip(F, FT):
        for tri, ttri in zip(tri_fan(f), tri_fan(ft)):
            out = []
            for vi, ti in zip(tri, ttri):
                k = (vi, round(float(UV[ti][0]), 6), round(float(UV[ti][1]), 6))  # UV indices aren't shared across faces
                if k not in key:
                    key[k] = len(pos); pos.append(V[vi]); nrm.append(N[vi]); uvs.append(UV[ti])
                out.append(key[k])
            tris.append(out)
    return np.array(pos, np.float32), np.array(nrm, np.float32), np.array(uvs, np.float32), np.array(tris, np.int32).reshape(-1)


def face_weighted_cylinder_uv(P, front_frac=0.7, front_half_angle=np.pi / 3):
    """u from the angle around the head's vertical axis (front = 0), with the front +-60 deg given 70% of the width;
    v from height. The seam sits at the back of the head, under the hair."""
    up = P[:, 1] > np.median(P[:, 1]); zc = 0.5 * (P[up, 2].min() + P[up, 2].max())
    th = np.arctan2(P[:, 0], P[:, 2] - zc); a = np.abs(th)
    k = np.where(a <= front_half_angle, front_frac * a / front_half_angle,
                 front_frac + (1 - front_frac) * (a - front_half_angle) / (np.pi - front_half_angle))
    u = 0.5 + 0.5 * np.sign(th) * k
    v = (P[:, 1] - P[:, 1].min()) / (P[:, 1].max() - P[:, 1].min())
    return np.stack([u, v], 1)


def rebake(P, N, I, oldUV, tex, size):
    """New UVs from face_weighted_cylinder_uv (split at the back seam), and the texture re-baked into them."""
    from raster import raster_tris, bilinear, push_pull
    tris = I.reshape(-1, 3); cyl = face_weighted_cylinder_uv(P)
    key, pos, nrm, nuv, ouv, out = {}, [], [], [], [], []
    for t in tris:
        cu = cyl[t].copy()
        if cu[:, 0].max() - cu[:, 0].min() > 0.5: cu[cu[:, 0] < 0.5, 0] += 1.0   # wraps the back seam
        if cu[:, 0].min() >= 1.0: cu[:, 0] -= 1.0
        row = []
        for vi, c in zip(t, cu):
            k = (int(vi), round(float(c[0]), 6))
            if k not in key:
                key[k] = len(pos); pos.append(P[vi]); nrm.append(N[vi]); nuv.append(c); ouv.append(oldUV[vi])
            row.append(key[k])
        out.append(row)
    pos = np.array(pos, np.float32); nrm = np.array(nrm, np.float32); nuv = np.array(nuv); ouv = np.array(ouv)
    tri = np.array(out, np.int32)
    nuv[:, 0] = nuv[:, 0] / max(1.0, nuv[:, 0].max())          # the seam wrap may push u slightly past 1
    T = tex.size[0]; src = np.asarray(tex, np.float32)
    P2 = np.stack([nuv[:, 0] * size, (1 - nuv[:, 1]) * size], 1)
    _, tid, tb = raster_tris(P2[tri.reshape(-1)].reshape(-1, 2), np.zeros(len(tri) * 3),
                             np.arange(len(tri) * 3).reshape(-1, 3), size, size)
    cov = tid >= 0; ti = tid[cov]; b = tb[cov]
    o = (ouv[tri[ti]] * b[:, :, None]).sum(1)
    col = np.zeros((size, size, 3), np.float32); w = np.zeros((size, size), np.float32)
    col[cov] = bilinear(src, o[:, 0] * T, (1 - o[:, 1]) * T); w[cov] = 1
    col = push_pull(col, w)                                    # fill gaps so mipmaps don't bleed dark seams
    return pos, nrm, nuv.astype(np.float32), tri.reshape(-1), Image.fromarray(np.clip(col, 0, 255).astype(np.uint8))


def write_mesh(path, P, N, UV, I):
    with open(path, 'wb') as f:
        f.write(b'BAMH'); f.write(struct.pack('<iii', 1, len(P), len(I)))
        f.write(P.astype('<f4').tobytes()); f.write(N.astype('<f4').tobytes())
        f.write(UV.astype('<f4').tobytes()); f.write(I.astype('<i4').tobytes())


def sphere_centre(P):
    A = np.c_[2 * P, np.ones(len(P))]; b = (P ** 2).sum(1)
    return np.linalg.lstsq(A, b, rcond=None)[0][:3]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--mh-data', required=True); ap.add_argument('--skin-tex', required=True)
    ap.add_argument('--out', required=True)
    a = ap.parse_args()
    os.environ['MH_DATA'] = a.mh_data
    sys.path.insert(0, os.path.join(HERE, 'spike'))
    from fitlib import load_obj, adult_female, target_vars, load_target, head_faces, fit_mhclo, MH
    from subdiv import catmull_clark, vertex_normals
    os.makedirs(a.out, exist_ok=True)

    # 1. Young-adult female base + design d4 weights
    V, VT, F, FT, G = load_obj(MH + '3dobjs/base.obj'); Vb = adult_female(V)
    weights = json.load(open(os.path.join(HERE, 'd4.json')))['w']
    vars_ = dict(target_vars()); Vd = Vb.copy()
    for name, w in weights.items():
        for p in vars_[name]:
            i, d = load_target(p)
            if len(i): Vd[i] += w * d

    # 2. Head cut + subdivision
    hf = head_faces(Vb, F, G, ymin=HEAD_CUT_Y)
    used = np.unique(np.concatenate([F[i] for i in hf])); rm = -np.ones(len(V), int); rm[used] = np.arange(len(used))
    HV = Vd[used]; HF = [rm[F[i]].tolist() for i in hf]; HFT = [FT[i] for i in hf]
    SV, SF, SUV, SFT = HV, HF, VT, HFT
    for _ in range(SUBDIV_LEVELS):
        SV, SF, SUV, SFT = catmull_clark(SV, SF, SUV, SFT)
    SN = vertex_normals(SV, SF)
    P, N, UV, I = split_uv_seams(SV, SN, SF, SFT, SUV)

    # 3. New face-weighted UV layout (MakeHuman's gives the face a small corner of a body atlas); re-bake into it
    tex = Image.open(a.skin_tex).convert('RGB')
    P, N, UV, I, skin = rebake(P, N, I, UV, tex, SKIN_SIZE)
    skin.save(os.path.join(a.out, 'skin.jpg'), quality=90)
    write_mesh(os.path.join(a.out, 'head.bin'), P, N, UV, I)

    # 4. Lash cards (spike/lashes.py) + alpha texture
    with tempfile.TemporaryDirectory() as tmp:
        np.save(os.path.join(tmp, 'V.npy'), Vd)
        os.makedirs(os.path.join(tmp, 'out'))
        subprocess.run([sys.executable, os.path.join(HERE, 'spike', 'lashes.py'), os.path.join(tmp, 'V.npy'), 'x'],
                       cwd=tmp, check=True, env=dict(os.environ, PYTHONPATH=os.path.join(HERE, 'spike')))
        LV, LUV, LF = [], [], []
        for line in open(os.path.join(tmp, 'out', 'lashes_x.obj')):
            p = line.split()
            if not p: continue
            if p[0] == 'v': LV.append([float(x) for x in p[1:4]])
            elif p[0] == 'vt': LUV.append([float(x) for x in p[1:3]])
            elif p[0] == 'f': LF.append([int(t.split('/')[0]) - 1 for t in p[1:]])
        LV = np.array(LV, np.float32); LUV = np.array(LUV, np.float32)
        LI = np.array([t for f in LF for t in tri_fan(f)], np.int32).reshape(-1)
        LN = np.array(vertex_normals(LV, LF), np.float32)
        write_mesh(os.path.join(a.out, 'lashes.bin'), LV, LN, LUV, LI)
        Image.open(os.path.join(tmp, 'out', 'lash_tex.png')).resize((LASH_SIZE, LASH_SIZE), Image.LANCZOS) \
            .save(os.path.join(a.out, 'lash_alpha.png'))

    # 5. Eye centres (sphere fit of MakeHuman's eyeballs) and the skin's median linear colour
    EP = fit_mhclo(Vd, MH + 'eyes/high-poly/high-poly.mhclo')[0]
    eL = sphere_centre(EP[EP[:, 0] > 0]); eR = sphere_centre(EP[EP[:, 0] < 0])
    arr = np.asarray(skin, np.float32) / 255.0
    px = np.clip((UV[:, 0] * (SKIN_SIZE - 1)).astype(int), 0, SKIN_SIZE - 1)
    py = np.clip(((1 - UV[:, 1]) * (SKIN_SIZE - 1)).astype(int), 0, SKIN_SIZE - 1)
    mean = np.median(arr[py, px] ** 2.2, axis=0)
    with open(os.path.join(a.out, 'meta.txt'), 'w') as f:
        f.write(f'# makehumancommunity/makehuman@{MH_COMMIT} design=d4 subdiv={SUBDIV_LEVELS} cut={HEAD_CUT_Y}\n')
        f.write('eyeCentreL %.6f %.6f %.6f\n' % tuple(eL)); f.write('eyeCentreR %.6f %.6f %.6f\n' % tuple(eR))
        f.write('skinMeanRgb %.6f %.6f %.6f\n' % tuple(mean))
    with open(os.path.join(a.out, 'NOTICE.txt'), 'w') as f:
        f.write('Blossom MakeHuman head\n\n'
                'The head mesh, lash cards and their shape targets are derived from the MakeHuman base mesh and\n'
                'targets (https://github.com/makehumancommunity/makehuman, commit ' + MH_COMMIT + '),\n'
                'released by the MakeHuman project under CC0 1.0 Universal (public domain dedication).\n\n'
                'skin.jpg is projected from the app owner\'s own reference renders. lash_alpha.png is procedural.\n'
                'Rebuild with tools/makehuman/build_assets.py.\n')
    print('head V=%d tris=%d' % (len(P), len(I) // 3)); print('lashes V=%d' % len(LV)); print('meta ok', eL.round(4), mean.round(4))


if __name__ == '__main__':
    main()
# AI Studio sync refresh 2026-12-22
