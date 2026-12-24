"""Shared overlays: the reflection sphere of the wet sheen (sheen.png) and the acid wounds (wound.png)."""
import sys, numpy as np
from PIL import Image
T = sys.argv[1]; N = 128
y, x = np.mgrid[0:N, 0:N]; X = (x + .5) / N * 2 - 1; Y = 1 - (y + .5) / N * 2; r = np.hypot(X, Y); ss = lambda a, b, t: (lambda k: k * k * (3 - 2 * k))(np.clip((t - a) / (b - a), 0, 1))
g = lambda cx, cy, sx, sy, rot=0: np.exp(-((((X - cx) * np.cos(rot) + (Y - cy) * np.sin(rot)) / sx) ** 2 + ((-(X - cx) * np.sin(rot) + (Y - cy) * np.cos(rot)) / sy) ** 2))
key = 1.0 * g(-.28, .55, .16, .10, .45) + .42 * g(-.22, .50, .38, .22, .35)            # key light: tight core in a soft halo
fill = .30 * g(.45, .38, .12, .20, -.5) + .10 * ss(.1, 1, Y) * ss(1.02, .7, r)            # second window and the open sky
rim = .40 * ss(.80, .97, r) * ss(1.03, .985, r) * (.35 + .65 * ss(-.6, .8, Y))          # grazing edge
low = .10 * g(.1, -.72, .5, .12)
rgb = key[..., None] * np.array((235, 245, 255.)) + fill[..., None] * np.array((170, 200, 235.)) + rim[..., None] * np.array((130, 165, 205.)) + low[..., None] * np.array((120, 110, 90.))
rgb[r > 1.02] = 0
Image.fromarray(np.clip(rgb, 0, 255).astype('uint8')).save(T + '/sheen.png', optimize=True)
M = 256; rng = np.random.default_rng(7); w = np.zeros((M, M, 3))
def blob(cx, cy, rad, c):
    yy, xx = np.mgrid[0:M, 0:M]; dx = np.minimum(abs(xx - cx), M - abs(xx - cx)); dy = np.minimum(abs(yy - cy), M - abs(yy - cy)); d = np.hypot(dx, dy) / rad; w[:] = np.maximum(w, np.array(c) * np.clip(1 - d, 0, 1)[..., None] ** 1.5)
for _ in range(34):                                                                       # ragged gashes welling with acid
    px, py = rng.uniform(0, M, 2); a = rng.uniform(0, 6.28); n = rng.integers(5, 13)
    for i in range(n): blob(px % M, py % M, rng.uniform(1.4, 2.8) * (1 - abs(i / n - .5)), (150, 235, 40)); a += rng.normal(0, .5); px += np.cos(a) * 1.7; py += np.sin(a) * 1.7
    if rng.random() < .5: blob(px % M, py % M, rng.uniform(2.5, 5), (90, 160, 20))
Image.fromarray(np.clip(w, 0, 255).astype('uint8')).save(T + '/wound.png', optimize=True)
