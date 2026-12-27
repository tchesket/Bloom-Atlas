import numpy as np
def raster_tris(P2, Z, tris, H, W, attrs=None, zbuf=None, idbuf=None):
    """P2: (n,2) pixel coords (x right, y down), Z: (n,) depth (larger = closer). Fills zbuf (and idbuf with tri id,
    plus barycentrics) using a z-test. Returns zbuf, idbuf, bary(H,W,3)."""
    if zbuf is None: zbuf = np.full((H, W), -np.inf)
    if idbuf is None: idbuf = np.full((H, W), -1, int)
    bary = np.zeros((H, W, 3), np.float32)
    for ti, (a, b, c) in enumerate(tris):
        pa, pb, pc = P2[a], P2[b], P2[c]
        x0 = int(max(np.floor(min(pa[0], pb[0], pc[0])), 0)); x1 = int(min(np.ceil(max(pa[0], pb[0], pc[0])), W - 1))
        y0 = int(max(np.floor(min(pa[1], pb[1], pc[1])), 0)); y1 = int(min(np.ceil(max(pa[1], pb[1], pc[1])), H - 1))
        if x1 < x0 or y1 < y0: continue
        den = (pb[1] - pc[1]) * (pa[0] - pc[0]) + (pc[0] - pb[0]) * (pa[1] - pc[1])
        if abs(den) < 1e-12: continue
        xs, ys = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        l0 = ((pb[1] - pc[1]) * (xs - pc[0]) + (pc[0] - pb[0]) * (ys - pc[1])) / den
        l1 = ((pc[1] - pa[1]) * (xs - pc[0]) + (pa[0] - pc[0]) * (ys - pc[1])) / den
        l2 = 1 - l0 - l1
        inside = (l0 >= -1e-6) & (l1 >= -1e-6) & (l2 >= -1e-6)
        if not inside.any(): continue
        z = l0 * Z[a] + l1 * Z[b] + l2 * Z[c]
        sub = zbuf[y0:y1 + 1, x0:x1 + 1]
        upd = inside & (z > sub)
        if not upd.any(): continue
        sub[upd] = z[upd]
        idbuf[y0:y1 + 1, x0:x1 + 1][upd] = ti
        bb = bary[y0:y1 + 1, x0:x1 + 1]
        bb[upd] = np.stack([l0, l1, l2], -1)[upd]
    return zbuf, idbuf, bary
def bilinear(img, x, y):
    H, W = img.shape[:2]
    x = np.clip(x - 0.5, 0, W - 1.001); y = np.clip(y - 0.5, 0, H - 1.001)
    x0 = np.floor(x).astype(int); y0 = np.floor(y).astype(int); fx = (x - x0)[..., None]; fy = (y - y0)[..., None]
    return (img[y0, x0] * (1 - fx) * (1 - fy) + img[y0, x0 + 1] * fx * (1 - fy) + img[y0 + 1, x0] * (1 - fx) * fy + img[y0 + 1, x0 + 1] * fx * fy)
def push_pull(col, w):
    """Fill pixels with w==0 from neighbours via a pyramid (col: HxWx3, w: HxW)."""
    if min(col.shape[:2]) <= 2: return col
    H, W = w.shape
    cw = col * w[..., None]
    h2, w2 = (H + 1) // 2, (W + 1) // 2
    pc = np.zeros((h2 * 2, w2 * 2, 3)); pw = np.zeros((h2 * 2, w2 * 2))
    pc[:H, :W] = cw; pw[:H, :W] = w
    sc = pc.reshape(h2, 2, w2, 2, 3).sum((1, 3)); sw = pw.reshape(h2, 2, w2, 2).sum((1, 3))
    lc = np.where(sw[..., None] > 0, sc / np.maximum(sw, 1e-9)[..., None], 0); lw = np.minimum(sw, 1)
    lc = push_pull(lc, lw)
    from scipy.ndimage import zoom
    up = zoom(lc, (2, 2, 1), order=1)[:H, :W]
    if up.shape[0] < H or up.shape[1] < W: up = np.pad(up, ((0, H - up.shape[0]), (0, W - up.shape[1]), (0, 0)), mode='edge')
    wc = np.clip(w, 0, 1)[..., None]
    return col * wc + up * (1 - wc)
# AI Studio sync refresh 2026-12-22
