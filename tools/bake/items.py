"""Item icons (32x32, bevel-lit from vector shapes) and the tileable, wet resin block. usage: python3 -I items.py <texturesDir>"""
import sys, numpy as np
from PIL import Image, ImageDraw, ImageFilter
OUT = sys.argv[1]; S = 512; U = S / 32
rng = np.random.default_rng(11)
def smooth_noise(seed, cells, n=S):
    g = np.random.default_rng(seed).random((cells, cells)); im = Image.fromarray((g * 255).astype('uint8')).resize((n, n), Image.Resampling.BICUBIC); return np.asarray(im, float) / 255 - .5
class Icon:
    def __init__(s): s.rgb = np.zeros((S, S, 3)); s.a = np.zeros((S, S))
    def mask(s, kind, pts, r=1.):
        im = Image.new('L', (S, S), 0); d = ImageDraw.Draw(im)
        P = [(x * U, y * U) for x, y in pts]
        if kind == 'poly': d.polygon(P, fill=255)
        elif kind == 'oval': d.ellipse([P[0][0], P[0][1], P[1][0], P[1][1]], fill=255)
        elif kind == 'rect': d.rounded_rectangle([P[0][0], P[0][1], P[1][0], P[1][1]], r * U, fill=255)
        elif kind == 'line':
            w = r if isinstance(r, tuple) else (r, r); n = 160; seg = np.linspace(0, len(P) - 1, n)
            for t in seg: i = min(int(t), len(P) - 2); f = t - i; x = P[i][0] * (1 - f) + P[i + 1][0] * f; y = P[i][1] * (1 - f) + P[i + 1][1] * f; q = (w[0] + (w[1] - w[0]) * t / (len(P) - 1)) * U; d.ellipse([x - q, y - q, x + q, y + q], fill=255)
        elif kind == 'curve':
            t = np.linspace(0, 1, 40)[:, None]; A = np.array(P); q = A if len(A) == 2 else ((1 - t) ** 2 * A[0] + 2 * t * (1 - t) * A[1] + t * t * A[2]); return s.mask('line', [(x / U, y / U) for x, y in q], r)
        return np.asarray(im, float) / 255
    def put(s, kind, pts, col, r=1., bevel=1.6, gloss=.5, grain=.10, flat=False, cut=None, outline=True):
        m = s.mask(kind, pts, r) if isinstance(kind, str) else kind
        if cut is not None: m = m * (1 - cut)
        im = Image.fromarray((m * 255).astype('uint8')); h = sum(np.asarray(im.filter(ImageFilter.GaussianBlur(bevel * U * k)), float) / 255 for k in (.35, .8, 1.5)) / 3 * m
        gy, gx = np.gradient(h * bevel * U * 2.2); n = np.stack([-gx, -gy, np.ones_like(gx)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True)
        L = np.array((-.5, -.62, .6)); L /= np.linalg.norm(L); dif = np.clip(n @ L, 0, 1); H = L + np.array((0, 0, 1)); H /= np.linalg.norm(H); sp = np.clip(n @ H, 0, 1) ** 28
        lit = 1. if flat else (.38 + .85 * dif); c = np.array(col, float) * np.asarray(lit)[..., None] if not flat else np.ones((S, S, 1)) * np.array(col, float)
        c = c * (1 + grain * 2 * (smooth_noise(int(sum(col)), 24) + .6 * smooth_noise(int(sum(col)) + 1, 60)))[..., None] + 255 * gloss * sp[..., None] * (0 if flat else 1)
        if outline:                                                       # dark contour keeps the silhouette readable on any slot colour
            big = np.asarray(im.filter(ImageFilter.MaxFilter(int(.9 * U) | 1)), float) / 255; e = np.clip(big - m, 0, 1); s.rgb = s.rgb * (1 - e[..., None]) + np.array(col, float) * .16 * e[..., None]; s.a = np.maximum(s.a, e)
        s.rgb = s.rgb * (1 - m[..., None]) + c * m[..., None]; s.a = np.maximum(s.a, m); return s
    def glow(s, x, y, r, col, k=.8):
        yy, xx = np.mgrid[0:S, 0:S] / U; g = np.exp(-(((xx - x) ** 2 + (yy - y) ** 2) / r ** 2)) * k; s.rgb = s.rgb + np.array(col, float) * (g * (s.a > .5))[..., None]; return s
    def save(s, name):
        k = int(U); a = s.a.reshape(32, k, 32, k).mean((1, 3)); c = (s.rgb * s.a[..., None]).reshape(32, k, 32, k, 3).mean((1, 3)) / np.maximum(a, 1e-3)[..., None]
        im = Image.fromarray(np.clip(c, 0, 255).astype('uint8'), 'RGB').quantize(28, Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).convert('RGB'); o = np.dstack([np.asarray(im), np.where(a > .42, 255, 0).astype('uint8')]); o[a <= .42] = 0
        Image.fromarray(o, 'RGBA').save(f'{OUT}/item/{name}.png', optimize=True)

ACID = (128, 226, 44); STEEL = (112, 118, 126); DARK = (44, 47, 54); BONE = (222, 210, 178); BLACK = (30, 32, 40)
def armor(pre, main, trim, core):
    i = Icon(); i.put('poly', [(6, 21), (6, 12), (10, 6), (22, 6), (26, 12), (26, 21), (22, 23), (21, 17), (11, 17), (10, 23)], main); i.put('curve', [(8, 14), (16, 10), (24, 14)], trim, .9); i.put('curve', [(16, 4.5), (16, 8), (16, 13)], trim, 1.1); i.put('rect', [(11, 14.5), (21, 18)], core, 1.2, gloss=.9); i.save(pre + '_helmet')
    i = Icon(); i.put('poly', [(4, 7), (11, 4), (13, 7), (19, 7), (21, 4), (28, 7), (28, 15), (24, 16), (24, 28), (8, 28), (8, 16), (4, 15)], main)
    for k in range(4): i.put('curve', [(9.5, 13 + k * 3.8), (16, 15.4 + k * 3.8), (22.5, 13 + k * 3.8)], trim, .75, bevel=.8)
    i.put('oval', [(14, 9), (18, 13)], core, gloss=.9); i.put('curve', [(5.5, 9), (8, 5.5), (11, 6)], trim, .9); i.put('curve', [(26.5, 9), (24, 5.5), (21, 6)], trim, .9); i.save(pre + '_chestplate')
    i = Icon(); i.put('poly', [(7, 4), (25, 4), (26.5, 28), (18.5, 28), (16.5, 13), (15.5, 13), (13.5, 28), (5.5, 28)], main); i.put('rect', [(6.5, 4), (25.5, 8)], trim, 1); i.put('oval', [(8, 15), (12.5, 20)], trim); i.put('oval', [(19.5, 15), (24, 20)], trim); i.put('rect', [(14.5, 4.5), (17.5, 7.5)], core, .8, gloss=.9); i.save(pre + '_leggings')
    i = Icon()
    for x in (3.5, 17.5): i.put('poly', [(x + 1.5, 8), (x + 8, 8), (x + 8.5, 17), (x + 11, 20), (x + 11, 25), (x, 25), (x + .8, 17)], main); i.put('rect', [(x + 1, 8), (x + 8.5, 11)], trim, .8); i.put('rect', [(x, 23), (x + 11, 25.5)], DARK if pre[0] == 'a' else trim, .6); i.put('oval', [(x + 3, 14), (x + 6.5, 17.5)], core, gloss=.9)
    i.save(pre + '_boots')
armor('acidproof', (70, 82, 74), (150, 158, 96), (64, 190, 214)); armor('bone', (176, 162, 128), BONE, (120, 60, 52))

i = Icon(); i.put('oval', [(5, 6), (27, 27)], (74, 128, 30), bevel=3); i.put('oval', [(8, 9), (24, 25)], ACID, bevel=3, gloss=.9, outline=False); i.glow(17, 18, 5, (90, 110, 20))
for q in ([(6, 20), (12, 14), (10, 7)], [(26, 18), (20, 22), (13, 27)]): i.put('curve', q, (58, 96, 28), .7, outline=False)
i.put('curve', [(20, 7), (22, 3), (27, 3.5)], (92, 70, 48), (1.6, .8)); i.save('acid_gland')
i = Icon(); i.put('line', [(3.5, 28.5), (22, 10)], (72, 56, 44), 1.15); 
for k in range(4): i.put('line', [(6 + k * 3, 24 - k * 3), (7.6 + k * 3, 25.6 - k * 3)], (120, 104, 80), .7, bevel=.6, outline=False)
i.put('poly', [(29.5, 2.5), (27.5, 12.5), (22.5, 13), (19, 9.5), (19.5, 4.5)], BLACK, gloss=1.); i.put('line', [(21.5, 10.5), (28.6, 3.4)], ACID, (.9, .3), outline=False, gloss=.8); i.glow(25, 7, 3, (40, 80, 10)); i.save('acid_spear')
i = Icon(); i.put('line', [(9, 23), (23, 9)], BONE, 2.5, bevel=2)
for x, y in ((7, 22), (10, 25.5), (22, 6.8), (25.6, 10)): i.put('oval', [(x - 3, y - 3), (x + 3, y + 3)], BONE, bevel=2)
i.put('line', [(12.5, 22), (15, 18.5), (14, 16.5)], (112, 92, 66), .45, outline=False, flat=True); i.save('bone_fragment')
def ovum(name, shell, seam, hot=None):
    i = Icon(); i.put('poly', [(9, 28), (5, 29.5), (8, 25)], shell); i.put('poly', [(23, 28), (27, 29.5), (24, 25)], shell); i.put('oval', [(7, 4), (25, 29)], shell, bevel=4)
    for q in ([(16, 4), (10, 9), (8.5, 15)], [(16, 4), (22, 9), (23.5, 15)], [(16, 4), (16.5, 9), (15.5, 15)]): i.put('curve', q, seam, .6, bevel=.6, outline=False)
    if hot: i.glow(16, 19, 6, hot, 1.)
    i.save(name)
ovum('egg', (96, 88, 58), (52, 44, 30)); ovum('minion_egg', (70, 150, 58), (30, 74, 26), (70, 110, 10))
i = Icon(); i.put('rect', [(9, 12), (24, 17)], (150, 60, 40), 1.4); i.put('rect', [(11, 15), (22, 21)], (196, 148, 54), 2.6, bevel=2); i.put('line', [(23, 14.5), (28.5, 14.5)], STEEL, 1.1); i.put('poly', [(6, 14), (11, 14), (10, 24), (6.5, 24)], DARK); i.put('rect', [(2.5, 12.5), (9, 16)], DARK, 1); i.put('poly', [(28, 11.5), (31, 14.5), (28, 17.5), (29, 14.5)], (255, 150, 40), gloss=1); i.glow(29, 14.5, 2, (120, 60, 0)); i.save('flamethrower')
i = Icon(); i.put('oval', [(3, 3), (29, 29)], DARK, bevel=2.4); i.put('oval', [(6, 6), (26, 26)], (12, 44, 26), outline=False, gloss=.25)
for r in (4, 7.4): ring = i.mask('oval', [(16 - r, 16 - r), (16 + r, 16 + r)]) - i.mask('oval', [(16 - r + .6, 16 - r + .6), (16 + r - .6, 16 + r - .6)]); i.put(ring, None, (50, 170, 90), flat=True, outline=False)
i.put('poly', [(16, 8), (18.6, 18), (16, 16.6), (13.4, 18)], (240, 64, 44), outline=False, gloss=.8); i.put('oval', [(20, 19), (22, 21)], ACID, flat=True, outline=False); i.glow(16, 14, 5, (70, 10, 5)); i.save('hive_locator')
i = Icon(); i.put('line', [(4, 28), (18, 14)], (92, 66, 42), 1.3); i.put('poly', [(9.5, 8.5), (17, 2.5), (29.5, 15), (23.5, 22.5), (18, 19), (13, 14)], (66, 122, 56), bevel=3)
for x, y in ((12.5, 7.5), (17.5, 6), (25.5, 14.5), (24.5, 19)): i.put('oval', [(x - 1.7, y - 1.7), (x + 1.7, y + 1.7)], (126, 176, 96), bevel=1, outline=False)
i.save('hulk_hammer')
i = Icon(); i.put('rect', [(6, 3), (26, 21)], DARK, 2); i.put('rect', [(8.5, 5.5), (23.5, 17.5)], (10, 52, 30), 1, outline=False, gloss=.3)
for r in (4, 8): i.put('curve', [(16 - r, 17), (16, 17 - r * 1.8), (16 + r, 17)], (40, 150, 76), .3, flat=True, outline=False)
for x, y in ((13, 9), (18.5, 8), (20, 12)): i.put('oval', [(x - 1, y - 1), (x + 1, y + 1)], (170, 255, 120), flat=True, outline=False)
i.put('rect', [(11, 20), (21, 29)], (96, 82, 58), 1.4); i.put('rect', [(13, 22), (19, 24)], (200, 60, 44), .6, outline=False); i.save('motion_tracker')
i = Icon(); i.put('rect', [(10.5, 8), (21.5, 28)], (150, 170, 176), 3); i.put('rect', [(12, 12), (20, 26.5)], ACID, 2.4, outline=False, gloss=.9); i.put('rect', [(11.5, 3), (20.5, 9)], STEEL, 1); i.put('curve', [(13.5, 24), (18.5, 19), (14, 13)], (36, 86, 20), .8, outline=False, flat=True); i.glow(16, 19, 5, (60, 90, 10)); i.save('mutagen')
i = Icon(); i.put('rect', [(7, 11), (24, 17)], (86, 92, 70), 1.2); i.put('rect', [(9, 8), (20, 11)], (60, 66, 52), .8); i.put('line', [(24, 12.7), (30, 12.7)], DARK, .9); i.put('line', [(24, 15.6), (28, 15.6)], DARK, 1.1); i.put('poly', [(1.5, 11), (7, 11), (7, 16), (4, 18.5), (1.5, 18.5)], DARK); i.put('poly', [(9, 17), (13, 17), (11.5, 24), (8, 24)], DARK); i.put('poly', [(16, 17), (20, 17), (21, 25), (17, 25.5)], (70, 74, 82)); i.put('rect', [(18, 12.4), (22, 14.2)], (255, 90, 40), .3, flat=True, outline=False); i.save('pulse_rifle')
i = Icon(); i.put('rect', [(7, 9), (25, 28)], (170, 176, 170), 4); i.put('rect', [(9, 13), (23, 26.5)], (242, 196, 84), 3.4, outline=False, gloss=.9, bevel=3); i.put('rect', [(9, 4), (23, 9.5)], (112, 74, 46), 1.4); i.glow(16, 20, 5, (70, 45, 0)); i.save('royal_jelly')
i = Icon(); i.put('poly', [(12, 3), (20, 2.5), (23, 8), (20, 13), (24, 18), (21, 24), (23, 29.5), (13, 28), (9, 22), (12, 16), (8, 9)], (188, 178, 146), bevel=1.2, gloss=.7)
for y in (7, 11.5, 16.5, 21.5, 25.5): i.put('curve', [(10, y), (16, y + 2), (22, y - .5)], (120, 106, 80), .4, flat=True, outline=False)
i.save('shed_skin')
i = Icon(); i.put('rect', [(3, 10), (29, 27)], (186, 40, 38), 2.2); cut = i.mask('rect', [(12.5, 7.4), (19.5, 11)], 1); i.put('rect', [(10.5, 5.5), (21.5, 11)], (210, 212, 214), 1.6, cut=cut); i.put('rect', [(14, 13), (18, 24.5)], (238, 238, 234), .4, outline=False); i.put('rect', [(10.2, 16.8), (21.8, 20.7)], (238, 238, 234), .4, outline=False); i.save('surgical_kit')
i = Icon(); i.put('poly', [(8, 20), (24, 20), (25, 29), (7, 29)], (42, 24, 70), bevel=2)
for x, dx in ((8.5, -3), (13.2, -1), (18.4, 1), (23, 3.4)): i.put('curve', [(x, 21), (x + dx * .4, 11), (x + dx + 2, 3)], (124, 62, 214), (1.7, .35), gloss=.9)
i.glow(16, 22, 6, (60, 20, 110)); i.save('void_claw')
i = Icon(); i.put('poly', [(6, 4), (24, 3), (26, 6), (26, 28), (8, 29.5), (6, 27)], (28, 38, 36), bevel=1.6); i.put('poly', [(8, 27.4), (25, 26), (25, 28), (8.5, 29.2)], (206, 200, 176), outline=False, gloss=0); i.put('line', [(7.4, 5), (7.4, 28)], (14, 20, 18), .9, outline=False)
i.put('oval', [(11.5, 7), (22, 13)], (120, 220, 80), outline=False, gloss=.7); i.put('oval', [(12, 10.5), (20, 14)], (28, 38, 36), flat=True, outline=False)
for y in (17, 20, 23): i.put('line', [(11.5, y), (21.5, y - .6)], (86, 170, 70), .45, flat=True, outline=False)
i.save('xenopedia')

# ---- resin: strands of secreted cable over cell pits, wet; four frames of drifting glint
N = 64; Y, X = np.mgrid[0:N, 0:N] / N * 2 * np.pi
def tn(seed, o=4, f0=1):
    r = np.random.default_rng(seed); v = 0
    for k in range(14 * o): fx, fy = r.integers(-f0 * 2 - k // 14 * 2, f0 * 2 + k // 14 * 2 + 1, 2); v = v + np.cos(fx * X + fy * Y + r.random() * 6.283) / (1.2 + np.hypot(fx, fy))
    return v / np.abs(v).max()
wx, wy = tn(3) * 1.1, tn(4) * 1.1
strand = np.abs(np.sin((2 * X + wx * 1.6 + np.sin(Y + wy) * .9))) ** .7; cross_ = np.abs(np.sin((X + 3 * Y + wy * 1.8) / 1.)) ** .8; pits = tn(8, 5, 2)
h = .62 * np.maximum(strand, .82 * cross_) + .22 * pits + .10 * tn(9, 6, 5)
gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) * 3.2; gy = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) * 3.2; n = np.stack([-gx, -gy, np.ones_like(h)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True)
frames = []
hh = np.clip((h - h.min()) / (h.max() - h.min()), 0, 1)
for f in range(4):
    a = f * np.pi / 2; L = np.array((-.45 + .10 * np.cos(a), -.6 + .10 * np.sin(a), .66)); L /= np.linalg.norm(L); H = L + (0, 0, 1); H /= np.linalg.norm(H)
    dif = np.clip(n @ L, 0, 1); sp = np.clip(n @ H, 0, 1) ** 36
    base = np.array((26, 23, 21)) + (np.array((98, 88, 70)) - (26, 23, 21)) * (hh ** 1.4)[..., None]; base = base * (1 + .10 * tn(12)[..., None] * np.array((1.2, .9, .5)))
    frames.append(base * (.42 + .78 * dif)[..., None] * (.55 + .45 * hh)[..., None] + sp[..., None] * np.array((118, 124, 112)))
Image.fromarray(np.clip(np.concatenate(frames), 0, 255).astype('uint8')).quantize(64, dither=Image.Dither.NONE).save(OUT + '/block/resin.png', optimize=True)
