import sys, json, glob, os, numpy as np
sys.path.insert(0, os.path.dirname(__file__))
from mhload import *
TD = MH + 'targets/'
FOLDERS = ['head', 'forehead', 'eyebrows', 'eyes', 'nose', 'mouth', 'chin', 'cheek']
EXCLUDE = ['head-age-decr', 'head-age-incr', 'head-fat-incr', 'head-fat-decr']  # age/fat locked
def target_vars():
    """Symmetric variables: l-/r- pairs merged. Returns list of (name, [paths])."""
    vs = {}
    for fo in FOLDERS:
        for p in sorted(glob.glob(TD + fo + '/*.target')):
            n = os.path.basename(p)[:-7]
            if n in EXCLUDE: continue
            key = n[2:] if n[:2] in ('l-', 'r-') else n
            vs.setdefault(key, []).append(p)
    return sorted(vs.items())
def load_deltas(nv, vars_):
    D = []
    for name, paths in vars_:
        d = np.zeros((nv, 3))
        for p in paths:
            i, dd = load_target(p)
            if len(i): d[i] += dd
        D.append(d)
    return np.array(D)  # (K, nv, 3)
def cam_from_three(eye, target, fov, w, h):
    eye = np.array(eye, float); target = np.array(target, float)
    f = target - eye; f /= np.linalg.norm(f)
    r = np.cross(f, [0, 1, 0]); r /= np.linalg.norm(r); u = np.cross(r, f)
    return dict(eye=eye, f=f, r=r, u=u, t=np.tan(np.radians(fov) / 2), w=w, h=h)
def pixel_ray(c, px, py):
    x = (px + 0.5) / c['w'] * 2 - 1; y = 1 - (py + 0.5) / c['h'] * 2
    d = c['f'] + x * c['t'] * c['w'] / c['h'] * c['r'] + y * c['t'] * c['u']
    return c['eye'], d / np.linalg.norm(d)
def tri_faces(F, fidx):
    T = []
    for i in fidx:
        f = F[i]
        T.append([f[0], f[1], f[2]])
        if len(f) == 4: T.append([f[0], f[2], f[3]])
    return np.array(T)
def raycast(V, T, o, d):
    """Moller-Trumbore against all tris; returns (tri, bary) of nearest hit or None."""
    a, b, c = V[T[:, 0]], V[T[:, 1]], V[T[:, 2]]
    e1 = b - a; e2 = c - a
    p = np.cross(d, e2); det = (e1 * p).sum(1)
    ok = np.abs(det) > 1e-12; inv = np.where(ok, 1 / np.where(ok, det, 1), 0)
    s = o - a; u = (s * p).sum(1) * inv
    q = np.cross(s, e1); v = (d * q).sum(1) * inv; t = (e2 * q).sum(1) * inv
    hit = ok & (u >= 0) & (v >= 0) & (u + v <= 1) & (t > 0)
    if not hit.any(): return None
    k = np.where(hit)[0][np.argmin(t[hit])]
    return k, np.array([1 - u[k] - v[k], u[k], v[k]])
# AI Studio sync refresh 2026-12-22
