"""Fit the frontal portrait to the shipped d4 head. Input is the original stage-2 assets.

Run after build_assets.py. Supply the owner's frontal reference (5676) and a separate
output directory. Copy head.bin, skin.jpg (sRGB diffuse albedo), and meta.txt alongside the existing
lashes. The photographed eyes, hair and background are excluded from the bake.
"""
import argparse
import struct
from pathlib import Path

import numpy as np
from PIL import Image
from scipy.interpolate import LinearNDInterpolator
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates

from build_assets import write_mesh
from spike.raster import bilinear, raster_tris


def smooth(low, high, x):
    t = np.clip((x - low) / (high - low), 0, 1)
    return t * t * (3 - 2 * t)


def load_head(path):
    data = path.read_bytes()
    magic, version, count, indices = struct.unpack_from('<4siii', data)
    if (magic, version) != (b'BAMH', 1) or len(data) != 16 + 32 * count + 4 * indices:
        raise ValueError('Expected the stage-2 BAMH head')
    floats = np.frombuffer(data, '<f4', count=count * 8, offset=16)
    p, n, uv = np.split(floats, [count * 3, count * 6])
    triangles = np.frombuffer(data, '<i4', offset=16 + count * 32).reshape(-1, 3)
    return p.reshape(-1, 3), n.reshape(-1, 3), uv.reshape(-1, 2), triangles


def sculpt(p):
    x, y, z = p.T
    # Fade above the jaw and behind the face so the eyes, lashes and neck join retain their fit.
    jaw = np.exp(-((y - 6.09) / .23) ** 2) * smooth(.57, 1.10, z)
    chin = np.exp(-(x / .31) ** 2 - ((y - 5.98) / .16) ** 2) * smooth(.86, 1.19, z)
    mouth = np.exp(-(x / .29) ** 4 - ((y - 6.20) / .12) ** 4) * smooth(.98, 1.24, z)
    return np.column_stack((x * (1 - .057 * jaw + .09 * mouth), y, z + .072 * chin))


def sculpt_normals(p, normals):
    h = .0005
    jac = np.stack([(sculpt(p + d) - sculpt(p - d)) / (2*h)
                    for d in np.eye(3) * h], axis=2)
    result = np.linalg.solve(jac.transpose(0, 2, 1), normals[..., None])[..., 0]
    return result / np.linalg.norm(result, axis=1, keepdims=True)


def portrait_plane(photo):
    # Each row is a landmark on the neutral front mesh and the corresponding
    # point on the 615 x 768 reference. Pair left and right independently.
    pairs = [
        (85,120,200,237),(256,120,343,244),(427,120,478,237),
        (108,160,202,264),(144,170,219,262),(171,155,249,258),(201,154,279,262),(233,160,318,274),
        (279,160,376,274),(311,154,407,264),(341,155,436,258),(368,170,459,261),(404,160,472,263),
        (161,193,227,301),(186,183,266,290),(215,195,305,309),(187,205,266,316),
        (297,195,380,309),(326,183,410,290),(351,193,455,300),(325,205,410,316),
        (256,185,343,300),(256,227,343,344),(256,262,344,383),
        (223,272,309,394),(238,276,330,397),(256,285,345,408),(274,276,364,396),(289,272,380,392),
        (108,250,201,374),(404,250,465,374),(145,316,222,440),(367,316,447,440),
        (207,330,280,445),(238,318,329,434),(256,320,343,438),(274,318,358,434),(305,330,398,444),
        (232,330,313,449),(256,332,343,451),(280,330,373,448),(256,351,343,472),
        (225,348,310,467),(287,348,376,465),(181,370,245,485),(331,370,431,485),
        (213,405,292,523),(256,414,342,532),(299,405,390,521),
    ]
    landmarks = np.array(pairs)
    y, x = np.mgrid[:430, :512]
    source = LinearNDInterpolator(landmarks[:, :2], landmarks[:, 2:])(x, y)
    valid = np.isfinite(source[..., 0])
    sx, sy = np.nan_to_num(source).transpose(2, 0, 1)
    ref = np.asarray(photo.convert('RGB'), dtype=float)
    col = bilinear(ref, sx * ref.shape[1] / 615, sy * ref.shape[0] / 768)
    # Limit coverage to skin and brows. Feather just outside the actual eye openings.
    side = np.abs(x - 256)
    top = 147 + 19 * smooth(73, 118, side) + 34 * smooth(116, 154, side)
    weight = (valid * smooth(top-5, top+6, y) * (1-smooth(381, 407, y))
              * (1-smooth(111, 148, side)))
    # Keep triangulation edges and the reference hairline out of the lower cheeks.
    weight *= smooth(3, 28, distance_transform_edt(valid))
    weight *= 1 - smooth(105, 136, side + 40 * smooth(288, 394, y))
    for cx in (188, 324):
        radius = np.hypot((x-cx)/28, (y-194)/11.5)
        weight *= smooth(.90, 1.12, radius)
    # Estimate broad illumination using skin-only samples. Keep the chroma of
    # brows and lips and the small changes in brightness that define their edges.
    feature = ((y < 178) | ((side < 55) & (y > 308) & (y < 360)) |
               ((side < 44) & (y > 250) & (y < 290)) | ((side > 30) & (y < 215)))
    w = weight * (~feature)
    # Estimate diffuse illumination in linear light. Compare mirrored facial
    # samples to suppress directional key light while keeping their RGB pigment.
    lin = np.where(col / 255 <= .04045, col / (255 * 12.92), ((col / 255 + .055) / 1.055) ** 2.4)
    lum = lin @ np.array([.2126, .7152, .0722])
    den = gaussian_filter(w, 31)
    illumination = (gaussian_filter(w * lum, 31) + .35 * .012) / (den + .012)
    lin *= np.clip(.35 / illumination, .48, 1.95)[..., None]
    corrected = lin @ np.array([.2126, .7152, .0722])
    mid = gaussian_filter(corrected, 3)
    mirror = np.minimum(2 * 256 - x, x.shape[1]-1)
    partner = mid[y, mirror]
    bilateral = weight * weight[y, mirror]
    # Average side lighting on skin. Preserve small asymmetric pigmentation.
    balance = 1 + .75 * bilateral * (np.clip((mid + partner) / (2*np.maximum(mid,.025)), .65, 1.45) - 1)
    # Remove bright specular outliers (nose tip / lips); the renderer supplies specular.
    glint = np.maximum(corrected - mid - .012, 0)
    lin *= (balance * (1 - .88*glint / np.maximum(corrected, .025)))[..., None]
    lin = np.clip(lin, 0, 1)
    col = 255 * np.where(lin <= .0031308, 12.92 * lin, 1.055 * lin ** (1/2.4) - .055)
    # Match the neutral cheek to the median of the packaged skin so the neck fade stays continuous.
    cheek = (y > 229) & (y < 271) & (side > 57) & (side < 89)
    col *= np.array([187, 134, 110]) / np.median(col[cheek], axis=0)
    # Outside the lid margin, ease back into neutral orbital skin. The eyeballs
    # and lash cards supply the pupil, iris, and lash detail in the app.
    orbital = np.zeros_like(weight)
    for cx in (188, 324):
        orbital = np.maximum(orbital, 1 - smooth(.88, 1.4, np.hypot((x-cx)/30, (y-194)/13)))
    col = col * (1 - .60 * orbital[..., None]) + np.array([179, 124, 104]) * (.60 * orbital[..., None])
    return np.dstack([col, weight])


def bake(p, normals, uv, tris, original, portrait):
    size = original.shape[0]
    # Prefer the forward-most surface where cylindrical UVs fold under the nose or lips.
    pixels = np.column_stack([uv[:, 0], 1 - uv[:, 1]]) * size
    _, triangles, bary = raster_tris(pixels, p[:, 2], tris, size, size)
    out = original.copy()
    for row in range(0, size, 64):
        tri = triangles[row:row+64]
        faces = tris[np.maximum(tri, 0)]
        b = bary[row:row+64, :, :, None]
        pos = (p[faces] * b).sum(axis=2)
        nz = (normals[faces, 2] * b[..., 0]).sum(axis=2)
        x = 256 + 230 * pos[..., 0]
        y = 192 + 230 * (6.796061 - pos[..., 1])
        sample = np.stack([map_coordinates(c, [y,x], order=1, mode='constant')
                           for c in portrait.transpose(2,0,1)], axis=-1)
        w = sample[..., 3] * smooth(-.17, .42, nz) * smooth(.62, .98, pos[..., 2]) * (tri >= 0)
        old = original[row:row+64]
        out[row:row+64] = np.clip(old + w[..., None] * (sample[..., :3] - old), 0, 255)
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--base', required=True, type=Path)
    ap.add_argument('--front', required=True, type=Path)
    ap.add_argument('--out', required=True, type=Path)
    a = ap.parse_args()
    if a.out.resolve() == a.base.resolve():
        ap.error('Select a separate output directory to avoid applying the sculpt twice.')
    p, n, uv, tri = load_head(a.base / 'head.bin')
    skin = np.asarray(Image.open(a.base / 'skin.jpg').convert('RGB'))
    result = bake(p, n, uv, tri, skin, portrait_plane(Image.open(a.front)))
    a.out.mkdir(exist_ok=True, parents=True)
    Image.fromarray(result).save(a.out / 'skin.jpg', quality=94, subsampling=0)
    # The app normalizes the sRGB sample by the asset's median skin colour.
    # Match the sampling and 2.2 transfer used by build_assets and the renderer.
    encoded = np.asarray(Image.open(a.out / 'skin.jpg'), dtype=np.float32) / 255
    xy = np.column_stack((uv[:, 0], 1 - uv[:, 1]))
    ij = np.clip(xy * (skin.shape[0]-1), 0, skin.shape[0]-1).astype(int)
    median = np.median(encoded[ij[:, 1], ij[:, 0]] ** 2.2, axis=0)
    meta = (a.base / 'meta.txt').read_text().splitlines()
    meta = [('skinMeanRgb %.6f %.6f %.6f' % tuple(median)) if line.startswith('skinMeanRgb ')
            else line for line in meta]
    (a.out / 'meta.txt').write_text('\n'.join(meta) + '\n')
    write_mesh(a.out / 'head.bin', sculpt(p), sculpt_normals(p, n), uv, tri.ravel())


if __name__ == '__main__':
    main()
