import numpy as np
from collections import defaultdict
def catmull_clark(V, F, UV=None, FT=None):
    """Quad/tri Catmull-Clark with boundary rules; UVs subdivided linearly per face (face-varying)."""
    V = np.asarray(V, float); nv = len(V)
    edge_faces = defaultdict(list)
    for fi, f in enumerate(F):
        for k in range(len(f)):
            a, b = f[k], f[(k + 1) % len(f)]
            edge_faces[(min(a, b), max(a, b))].append(fi)
    fp = np.array([V[f].mean(0) for f in F])
    edges = list(edge_faces.keys()); eidx = {e: i for i, e in enumerate(edges)}
    ep = np.zeros((len(edges), 3)); is_b = np.zeros(len(edges), bool)
    for i, e in enumerate(edges):
        fs = edge_faces[e]
        if len(fs) == 2: ep[i] = (V[e[0]] + V[e[1]] + fp[fs[0]] + fp[fs[1]]) / 4
        else: ep[i] = (V[e[0]] + V[e[1]]) / 2; is_b[i] = True
    vf = defaultdict(list); ve = defaultdict(list)
    for fi, f in enumerate(F):
        for a in f: vf[a].append(fi)
    for i, e in enumerate(edges): ve[e[0]].append(i); ve[e[1]].append(i)
    nvp = V.copy()
    for v in range(nv):
        es = ve[v]
        if not es: continue
        bes = [i for i in es if is_b[i]]
        if bes:
            if len(bes) == 2:
                nb = [edges[i][0] if edges[i][1] == v else edges[i][1] for i in bes]
                nvp[v] = (V[nb[0]] + 6 * V[v] + V[nb[1]]) / 8
            continue
        n = len(es); Fa = fp[vf[v]].mean(0)
        R = np.mean([(V[edges[i][0]] + V[edges[i][1]]) / 2 for i in es], 0)
        nvp[v] = (Fa + 2 * R + (n - 3) * V[v]) / n
    NV = np.vstack([nvp, ep, fp]); E0 = nv; F0 = nv + len(edges)
    NF = []; NUV = []; NFT = []
    for fi, f in enumerate(F):
        m = len(f)
        for k in range(m):
            a = f[k]; b = f[(k + 1) % m]; z = f[(k - 1) % m]
            e_ab = E0 + eidx[(min(a, b), max(a, b))]; e_za = E0 + eidx[(min(z, a), max(z, a))]
            NF.append([a, e_ab, F0 + fi, e_za])
            if UV is not None:
                t = FT[fi]; ua = UV[t[k]]; ub = UV[t[(k + 1) % m]]; uz = UV[t[(k - 1) % m]]; uc = UV[t].mean(0)
                base = len(NUV); NUV += [ua, (ua + ub) / 2, uc, (uz + ua) / 2]; NFT.append([base, base + 1, base + 2, base + 3])
    return NV, NF, (np.array(NUV) if UV is not None else None), NFT
def vertex_normals(V, F):
    N = np.zeros_like(V)
    for f in F:
        for k in range(1, len(f) - 1):
            n = np.cross(V[f[k]] - V[f[0]], V[f[k + 1]] - V[f[0]])
            for i in (f[0], f[k], f[k + 1]): N[i] += n
    return N / np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-12)
def write_obj_n(path, V, UV, F, FT, N):
    with open(path, 'w') as fo:
        fo.write(''.join('v %.6f %.6f %.6f\n' % tuple(v) for v in V))
        fo.write(''.join('vt %.6f %.6f\n' % tuple(t) for t in UV))
        fo.write(''.join('vn %.5f %.5f %.5f\n' % tuple(n) for n in N))
        for f, t in zip(F, FT):
            fo.write('f ' + ' '.join('%d/%d/%d' % (i + 1, j + 1, i + 1) for i, j in zip(f, t)) + '\n')
# AI Studio sync refresh 2026-12-22
