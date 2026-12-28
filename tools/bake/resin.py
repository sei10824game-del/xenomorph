"""Textures, models and block states of everything the hive secretes, for its four strains (black, red, K-Series, pathogen). Run from the repo root: python3 tools/bake/resin.py"""
import json, os
import numpy as np
from PIL import Image
A = 'src/main/resources/assets/xenomorph/'; TEX = A + 'textures/block/'
PAL = {0: ((26, 23, 21), (98, 88, 70), (74, 80, 70)), 1: ((24, 8, 8), (96, 31, 25), (96, 56, 48)), 2: ((30, 23, 13), (112, 87, 49), (96, 86, 56)), 3: ((46, 46, 50), (152, 150, 142), (90, 96, 100))}
N = 64; Y, X = np.mgrid[0:N, 0:N] / N * 2 * np.pi
sfx = lambda s: f'_{s}' if s else ''

def tn(seed, o=4, f0=1, sx=1, sy=1):
    r = np.random.default_rng(seed); v = 0
    for k in range(14 * o): fx, fy = r.integers(-f0 * 2 - k // 14 * 2, f0 * 2 + k // 14 * 2 + 1, 2); v = v + np.cos(sx * fx * X + sy * fy * Y + r.random() * 6.283) / (1.2 + np.hypot(fx, fy))
    return v / np.abs(v).max()
def light(h, pal, a=0., rough=2.3, tint=None):
    """Lights a height field with a wet gloss, colouring it from pit to crest."""
    lo, hi, gl = map(np.array, pal); gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) * rough; gy = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) * rough
    n = np.stack([-gx, -gy, np.ones_like(h)], -1); n /= np.linalg.norm(n, axis=-1, keepdims=True); hh = np.clip((h - h.min()) / (h.max() - h.min()), 0, 1)
    L = np.array((-.45 + .10 * np.cos(a), -.6 + .10 * np.sin(a), .66)); L /= np.linalg.norm(L); H = L + (0, 0, 1); H /= np.linalg.norm(H)
    base = lo + (hi - lo) * (hh ** 1.4)[..., None]; base = base * (1 + .10 * tn(12)[..., None] * np.array((1.2, .9, .5)))
    if tint is not None: base = base * (1 - tint[1][..., None]) + np.array(tint[0]) * tint[1][..., None] * (.5 + .5 * hh)[..., None]
    return base * (.42 + .78 * np.clip(n @ L, 0, 1))[..., None] * (.55 + .45 * hh)[..., None] + (np.clip(n @ H, 0, 1) ** 30)[..., None] * gl
def save(a, name, alpha=None):
    a = np.clip(a, 0, 255).astype('uint8')
    if alpha is None: Image.fromarray(a).quantize(64, dither=Image.Dither.NONE).save(TEX + name + '.png', optimize=True)
    else: Image.fromarray(np.dstack([a, alpha.astype('uint8') * 255])).save(TEX + name + '.png', optimize=True)

wx, wy = tn(3) * 1.1, tn(4) * 1.1
strand = np.abs(np.sin((2 * X + wx * 1.6 + np.sin(Y + wy) * .9))) ** .7; cross_ = np.abs(np.sin((X + 3 * Y + wy * 1.8))) ** .8
RESIN = .62 * np.maximum(strand, .82 * cross_) + .22 * tn(8, 5, 2) + .10 * tn(9, 6, 5)
# rib: tendons running along the bone
RIB = .6 * np.abs(np.sin(2 * X + tn(21) * 1.5 + .5 * np.sin(Y + tn(24)))) ** .5 + .3 * tn(22, 4, 1, 3, 1) + .14 * np.abs(np.sin(Y + tn(25) * .8)) ** .4 + .12 * tn(23, 6, 5)
# node: folded, pitted flesh
NODE = .5 * np.abs(np.sin(2.5 * X * 2 / 2.5 + tn(31) * 1.5)) ** .7 + .3 * tn(32, 5, 2) + .15 * tn(33, 6, 5)
# web: wavering cables with finer threads between them; tiles downwards so that strands hang on for any length
wh = np.zeros((N, N)); r = np.random.default_rng(7); px = np.arange(N)[None, :]; ty = Y[:, :1]
for x, w in ((9, 2.6), (21, 1.5), (31, 3.2), (43, 1.7), (54, 2.4)):
    c = x + 2.6 * np.sin(ty + r.random() * 6.28) + 1.4 * np.sin(2 * ty + r.random() * 6.28); t = w * (1 + .3 * np.sin(3 * ty + r.random() * 6.28)); wh = np.maximum(wh, np.clip(1 - ((px - c) / t) ** 2, 0, 1) * (.6 + w * .14))
for k in range(7):
    a, b = sorted(r.choice([9, 21, 31, 43, 54], 2, replace=False)); y0, sag = r.integers(0, N), r.uniform(4, 11)
    for i in np.linspace(0, 1, 160): u = int(a + (b - a) * i); v = int(y0 + sag * np.sin(np.pi * i)) % N; wh[v, u] = max(wh[v, u], .55); wh[(v + 1) % N, u] = max(wh[(v + 1) % N, u], .4)

E = lambda f, t, faces='nsewud', tex='#t', rot=None, cull=None, **kw: dict({'from': f, 'to': t, 'faces': {n: dict({'texture': tex}, **({'cullface': cull} if cull else {})) for n in (dict(n='north', s='south', e='east', w='west', u='up', d='down')[c] for c in faces)}}, **({'rotation': rot} if rot else {}), **kw)
def model(name, o): json.dump(o, open(A + f'models/block/{name}.json', 'w'), separators=(',', ':'))
def state(name, v): json.dump({'variants': v}, open(A + f'blockstates/{name}.json', 'w'), separators=(',', ':'))
Z = lambda o, a, ang: {'origin': o, 'axis': a, 'angle': ang}

def cables(seed):
    """Raised cables and knots on every side of the cube; each is culled together with the side it sits on."""
    r = np.random.default_rng(seed); out = [E([0, 0, 0], [16, 16, 16])]
    for c in 'nsewud': out[0]['faces'][dict(n='north', s='south', e='east', w='west', u='up', d='down')[c]]['cullface'] = dict(n='north', s='south', e='east', w='west', u='up', d='down')[c]
    for side in ('north', 'south', 'east', 'west', 'up', 'down'):
        ax = {'north': 2, 'south': 2, 'east': 0, 'west': 0, 'up': 1, 'down': 1}[side]; hi = side in ('south', 'east', 'up')
        for x, w, dep in ((r.uniform(1, 4), r.uniform(1.6, 2.6), r.uniform(.8, 1.5)), (r.uniform(8, 12), r.uniform(1.2, 2.2), r.uniform(.6, 1.2))):
            along = 1 if ax != 1 else 2; across = 3 - ax - along; f, t = [0.] * 3, [0.] * 3
            f[ax], t[ax] = (16, 16 + dep) if hi else (-dep, 0); f[along], t[along] = -.6, 16.6; f[across], t[across] = x, x + w
            ang = float(r.choice([-22.5, 0, 22.5])); fs = [c for c in 'nsewud' if dict(n=2, s=2, e=0, w=0, u=1, d=1)[c] != ax or dict(n='north', s='south', e='east', w='west', u='up', d='down')[c] == side]
            e = E([round(v, 2) for v in f], [round(v, 2) for v in t], fs, rot=Z([8, 8, 8], 'xyz'[ax], ang), cull=side); u = round(min(x + w, 15.9) - w, 2)
            for v in e['faces'].values(): v['uv'] = [u, 0, round(u + w, 2), 16]          # one length of tendon on every face, never past the edge of the sprite
            out.append(e)
    return out
rings = [E([4, 0, 4], [12, 16, 12]), E([6, 0, 1.6], [10, 16, 3.4], 'nsew'), E([6, 0, 12.6], [10, 16, 14.4], 'nsew')]
for y in (.5, 5.8, 11.1): rings += [E([2, y + 1, 2], [14, y + 3.2, 14]), E([3, y, 3], [13, y + 4.2, 13])]
for e in rings:
    for f, v in e['faces'].items(): v['uv'] = [e['from'][0] if f in ('north', 'south', 'up', 'down') else e['from'][2], 16 - e['to'][1] if f not in ('up', 'down') else e['from'][2], e['to'][0] if f in ('north', 'south', 'up', 'down') else e['to'][2], 16 - e['from'][1] if f not in ('up', 'down') else e['to'][2]]
mound = [E([1, 0, 1], [15, 3.4, 15]), E([2, 0, 2], [14, 6, 14], rot=Z([8, 0, 8], 'y', 22.5)), E([3.4, 5, 3.4], [12.6, 8.4, 12.6]), E([4.4, 6, 4.4], [11.6, 10.4, 11.6], rot=Z([8, 0, 8], 'y', 45)),
         E([5.6, 10, 5.6], [10.4, 12, 10.4], tex='#g', forge_data={'block_light': 15, 'sky_light': 15})]
for x, z in ((0, 6), (13, 9), (7, -.5), (5, 13.4)): mound.append(E([x, 0, z], [x + 3, 2.2, z + 3], rot=Z([x + 1.5, 0, z + 1.5], 'y', 45)))
for x, z in ((3.2, 6.6), (11, 7.4), (7, 3.1), (8, 11.2)): mound.append(E([x, 7.4, z], [x + 1.8, 9.2, z + 1.8], tex='#g', forge_data={'block_light': 12, 'sky_light': 12}))
STAIRS = json.load(open(A + 'blockstates/resin_stairs.json'))['variants']; STAIRS = {k: v for k, v in STAIRS.items() if 'strain' not in k} or {k.replace(',strain=0', ''): v for k, v in STAIRS.items() if k.endswith('strain=0')}
sres, sst, srib, sweb, snode = {}, {}, {}, {}, {}
for s, pal in PAL.items():
    x = sfx(s); lo, hi, gl = pal
    save(np.concatenate([light(RESIN, pal, f * np.pi / 2) for f in range(4)]), 'resin' + x); open(TEX + f'resin{x}.png.mcmeta', 'w').write('{"animation": {"frametime": 14, "interpolate": true}}')
    save(light(RIB, (lo, tuple(min(255, int(c * 1.55)) for c in hi), gl), rough=2.0), 'resin_rib' + x)
    save(light(np.where(wh > 0, wh, .2), (tuple(int(c * 1.3) for c in lo), tuple(min(255, int(c * 1.3)) for c in hi), gl), rough=1.6), 'resin_web' + x, wh > .12)
    ash = tuple(int(c * .55 + 46) for c in hi); save(light(NODE, (lo, ash, gl), rough=2.4, tint=((86, 118, 60), np.clip(.55 - Y / 6.28, 0, 1) * .8)), 'hive_node' + x)
    t = f'xenomorph:block/resin{x}'
    model('resin' + x, {'parent': 'minecraft:block/cube_all', 'textures': {'all': t}})
    for k in (1, 2): model(f'resin_cables{k}{x}', {'parent': 'minecraft:block/block', 'textures': {'t': t, 'particle': t}, 'elements': cables(40 + k)})
    for m, p in (('', 'stairs'), ('_inner', 'inner_stairs'), ('_outer', 'outer_stairs')): model(f'resin_stairs{m}{x}', {'parent': 'minecraft:block/' + p, 'textures': {'bottom': t, 'top': t, 'side': t}})
    model('resin_rib' + x, {'parent': 'minecraft:block/block', 'textures': {'t': f'xenomorph:block/resin_rib{x}', 'particle': t}, 'elements': rings})
    model('resin_web' + x, {'parent': 'minecraft:block/cross', 'render_type': 'minecraft:cutout', 'textures': {'cross': f'xenomorph:block/resin_web{x}'}})
    model('hive_node' + x, {'parent': 'minecraft:block/block', 'textures': {'t': f'xenomorph:block/hive_node{x}', 'g': 'xenomorph:block/hive_node_glow', 'particle': f'xenomorph:block/hive_node{x}'}, 'elements': mound})
    M = lambda n, **k: dict(model=f'xenomorph:block/{n}{x}', **k)
    sres[f'strain={s}'] = [M('resin', weight=4), M('resin_cables1', weight=3), M('resin_cables2', weight=3), M('resin_cables1', weight=2, y=180), M('resin_cables2', weight=2, y=90)]
    for k, v in STAIRS.items(): v = dict(v[0] if isinstance(v, list) else v); v['model'] = v['model'] + x; sst[f'{k},strain={s}'] = v
    srib[f'axis=y,strain={s}'] = M('resin_rib'); srib[f'axis=z,strain={s}'] = M('resin_rib', x=90); srib[f'axis=x,strain={s}'] = M('resin_rib', x=90, y=90)
    sweb[f'strain={s}'] = [M('resin_web'), M('resin_web', y=90), M('resin_web', y=180)]; snode[f'strain={s}'] = [M('hive_node', y=y) for y in (0, 90, 180, 270)]
g = .6 + .4 * tn(41); save(np.stack([g * 120, g * 225, g * 96], -1), 'hive_node_glow')
for n, v in (('resin', sres), ('resin_stairs', sst), ('resin_rib', srib), ('resin_web', sweb), ('hive_node', snode)): state(n, v)
D = 'src/main/resources/data/xenomorph/'
for n in ('resin_rib', 'hive_node'): json.dump({'parent': f'xenomorph:block/{n}'}, open(A + f'models/item/{n}.json', 'w'))
json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'xenomorph:block/resin_web'}}, open(A + 'models/item/resin_web.json', 'w'))
drop = lambda *e: {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'xenomorph:{i}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]} for i in e]}
for n, e in (('resin_rib', ['resin_rib']), ('resin_web', ['resin_web']), ('hive_node', ['resin', 'acid_gland', 'royal_jelly'])): json.dump(drop(*e), open(D + f'loot_tables/blocks/{n}.json', 'w'))
json.dump({'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': ['R', 'R', 'R'], 'key': {'R': {'item': 'xenomorph:resin'}}, 'result': {'item': 'xenomorph:resin_rib', 'count': 4}}, open(D + 'recipes/resin_rib.json', 'w'))
json.dump({'type': 'minecraft:crafting_shapeless', 'category': 'building', 'ingredients': [{'item': 'xenomorph:resin'}, {'item': 'minecraft:string'}], 'result': {'item': 'xenomorph:resin_web', 'count': 4}}, open(D + 'recipes/resin_web.json', 'w'))
