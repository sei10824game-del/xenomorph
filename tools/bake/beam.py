"""Paints the sprites of the Godzilla-morph's acid ray (client/AcidBeam.java) into textures/fx. Premultiplied RGBA: colour without alpha adds light, colour with alpha covers.
usage: python3 tools/bake/beam.py"""
import numpy as np, os
from PIL import Image
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/xenomorph/textures/fx/'); os.makedirs(OUT, exist_ok=True)
R = np.random.default_rng(54)
def noise(h, w, fy, fx):
    """tileable band-limited noise, 0..1; fy / fx = features per tile"""
    y, x = np.meshgrid(np.fft.fftfreq(h) * h, np.fft.fftfreq(w) * w, indexing='ij'); k = np.sqrt((y / fy) ** 2 + (x / fx) ** 2)
    n = np.fft.ifft2(np.fft.fft2(R.standard_normal((h, w))) * np.exp(-(k - 0.6) ** 2 * 5)).real; return np.clip(.5 + n / n.std() * .21, 0, 1)
def ridge(n, p): return (1 - np.abs(2 * n - 1)) ** p
def ss(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
STOPS = [(0, (0, 0, 0, 0)), (.12, (8, 30, 3, 27)), (.32, (44, 124, 10, 102)), (.58, (132, 232, 34, 165)), (.85, (212, 255, 118, 225)), (1.12, (252, 255, 232, 255)), (9, (252, 255, 232, 255))]
def ramp(i): return np.stack([np.interp(i, [s[0] for s in STOPS], [s[1][c] for s in STOPS]) for c in range(4)], -1)
def save(n, a): Image.fromarray(np.clip(a, 0, 255).astype('uint8'), 'RGBA').save(OUT + n + '.png', optimize=True)
def warp(n, d):
    """shift every row sideways by d (pixels)"""
    h, w = n.shape; x = (np.arange(w)[None] + d) % w; i = x.astype(int); f = x - i; r = np.arange(h)[:, None]; return n[r, i] * (1 - f) + n[r, (i + 1) % w] * f

H, W = 512, 128; u = np.linspace(-1, 1, W)[None]; row = lambda f: noise(H, 4, f, 1)[:, :1]
# the sheath: braided strands of acid torn along the ray, ragged at the edge
strand = ridge(warp(noise(H, W, 5, 11), 16 * (row(4) - .5) + 8 * (row(9) - .5)), 2.2); fine = ridge(warp(noise(H, W, 12, 24), 10 * (row(6) - .5)), 3)
w = .50 + .16 * (row(7) - .5) + .20 * (noise(H, W, 9, 5) - .5); body = np.exp(-np.abs(u / w) ** 3.2)
save('beam_flow', ramp(body * (.30 + .72 * strand + .42 * fine) + .10 * np.exp(-(u / .62) ** 2) * (1 - u ** 4)))
# the core: almost white, only its rim boils
save('beam_core', ramp(1.32 * np.exp(-np.abs(u / (.46 + .10 * (noise(H, W, 14, 4) - .5) + .06 * (row(9) - .5))) ** 3.4) * (.86 + .28 * noise(H, W, 10, 8))) * ss(1, .9, np.abs(u))[..., None])
# light scattered in the air around it
halo = np.exp(-(u / .36) ** 2) * .30 * (.72 + .56 * noise(H, W, 5, 3)) * ss(1, .7, np.abs(u)); save('beam_halo', ramp(halo))
# a strand of lightning
c = .55 * (row(5) - .5) + .35 * (row(17) - .5) + .18 * (row(45) - .5); d = np.abs(u - c); save('beam_arc', ramp((1.25 * np.exp(-(d / .055) ** 2) + .42 * np.exp(-(d / .20) ** 2)) * (.6 + .7 * row(8)) * ss(1, .75, np.abs(u))))

# ---- sprites, 4 x 4 cells, white: the game tints them
S = 128; y, x = np.meshgrid(np.linspace(-1, 1, S), np.linspace(-1, 1, S), indexing='ij'); r = np.hypot(x, y); a = np.arctan2(y, x); rim = ss(1, .82, r); atlas = np.zeros((4 * S, 4 * S, 4))
def put(i, rgb, al): q = np.clip(np.stack([rgb] * 3 + [al], -1), 0, 1) * 255; atlas[i // 4 * S:(i // 4 + 1) * S, i % 4 * S:(i % 4 + 1) * S] = q
g = np.exp(-(r / .36) ** 2) * rim; put(0, g, g)                                                                             # 0 soft glow
rays = sum(np.exp(-(np.abs(np.sin((a - p) * .5 * 2)) * r / .035) ** 1.1) * np.exp(-r / l) for p, l in ((.2, .34), (1.25, .22), (2.2, .30), (2.75, .16))); s = np.clip(rays + 1.1 * np.exp(-(r / .13) ** 2), 0, 1) * rim; put(1, s, s)   # 1 flare
n = noise(S, S, 5, 5); q = np.exp(-((r - .80 - .05 * (n - .5)) / .055) ** 2) + .30 * ss(.25, .8, r) * ss(.86, .78, r); put(2, q * ss(1, .93, r), q * .55 * ss(1, .93, r))   # 2 shock ring
q = ss(1, .0, np.abs(x) / (.20 * ss(-1.05, .55, y) * ss(1.0, .62, y) + 1e-3)); put(3, q, q)                                       # 3 drop with a tail (tail at -y)
for i in range(4):                                                                                                                 # 4..7 vapour
    n = .55 * noise(S, S, 3, 3) + .3 * noise(S, S, 7, 7) + .15 * noise(S, S, 15, 15); q = ss(.02, .62, (1.05 - r) * 1.15 - .95 * (1 - n) + .18) * rim; put(4 + i, q * (.62 + .55 * n + .12 * -y), q)
for i in range(4):                                                                                                                 # 8..11 acid eating into a block face
    n = .6 * noise(S, S, 3, 3) + .4 * noise(S, S, 8, 8); m = ss(.0, .34, .98 - np.maximum(np.abs(x), np.abs(y)) ** 3 * .95 + 1.0 * (n - .60)); cr = ridge(noise(S, S, 5, 5), 7); b = ridge(noise(S, S, 11, 11), 4); edge = ss(.0, .5, m) * ss(1, .5, m)
    put(8 + i, m * (.30 + .9 * cr + .35 * b) + .7 * edge, m * .85)
for i in range(2):                                                                                                                 # 12, 13 torn rubble
    n = noise(S, S, 3, 3); q = ss(.0, .06, .74 - r + .55 * (n - .5) - .10 * np.abs(np.sin(a * 2.5 + i))); put(12 + i, q * (.35 + .5 * noise(S, S, 6, 6) + .15 * -y), q)
n = ridge(noise(S, S, 4, 4), 5); q = np.exp(-(r / .45) ** 2) * (.72 + .55 * n) * rim; put(14, q, 0 * q)                            # 14 light on the ground, caustics and all
q = np.exp(-(r / .16) ** 2) + .35 * np.exp(-(r / .42) ** 2) * rim; put(15, q, q * .8)                                              # 15 ember
save('sprites', atlas)
