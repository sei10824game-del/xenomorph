"""Paints every caste's skin from the geometry buffers of tools/dev/Bake.java.
usage: python3 -I paint.py <gbufDir> <textureDir> [caste ...]      (see bake.sh)
All patterns live in rest-pose space or on the surface's own (around, along) coordinates, so they flow across joints instead of tiling per box."""
import json, os, sys, glob, colorsys
import numpy as np
from PIL import Image
from concurrent.futures import ProcessPoolExecutor
HERE = os.path.dirname(os.path.abspath(__file__)); F = 13
PAL = json.load(open(os.path.join(HERE, 'palettes.json')))
HULL, BLOCK, TOOTH, SPIKE, CLAW, TUBE, BONE, ROPE, SOCKET = range(9)
CRANIUM, CREST, BLADE, MEMBRANE, SKULL, FLESH, TRUNK, LIMB, FACE, JAW, FIN, NECK, PAW = range(20, 33)

SMALL = {'facehugger': ['facehugger', 'flying_facehugger', 'octo_facehugger', 'praeto_facehugger', 'red_facehugger', 'k_facehugger'], 'chestburster': ['chestburster', 'red_chestburster', 'k_chestburster'], 'egg': ['egg', 'red_egg', 'k_egg'], 'predator': ['predator'], 'engineer': ['engineer']}
GEO = {t: g for g, ts in SMALL.items() for t in ts}
MAT = {}
def mat(m, *ids):
    for i in ids: MAT[i] = m
mat('armor', *'crusher charger brute king queen_mother true_king k_warrior k_fatalis k_drone k_praetorian k_queen palatine warden titan_xeno armored_xeno rhino_xeno symbiotic_brute alpha_xeno winterbeast smasher tusked_xeno spiker scorpion_xeno bull_alien hulk_xeno shulker_xeno'.split())
mat('flesh', *'neomorph newborn white_hybrid white_king pathogen_runner pathogen_blight pathogen_brute pathogen_queen harbinger bellyburster bloodburster goreburster infectoid protomorph larva giant_burster multiburster bodyburster queen_burster thrasher deacon worker boiler spitter burster exploder biomorph ultramorph dolphin_xeno beluga_xeno shark_xeno swimmer_xeno siren abomination'.split())
mat('scale', *'crocodile_xeno snake_xeno saurian_xeno lionworm_xeno godzillamorph jungle_xeno hog_xeno mantis_xeno husk_xeno'.split())
mat('armor', 'k_ravager'); mat('flesh', 'pathogen_drone', 'pathogen_stalker', 'pathogen_popper', 'pathogen_husk')
mat('metal', 'terminator_xeno', 'xenoborg')
mat('lava', 'blaze_xeno', 'scorched_xeno'); mat('ice', 'frost_xeno', 'frozen_xeno'); mat('void', 'void_xeno', 'phantom_xeno', 'chimera_queen')
mat('bone', 'bone_xeno', 'necromorph_xeno'); mat('wither', 'wither_xeno'); mat('toxic', 'blast_xeno', 'irradiated_xeno')

def h3(ix, iy, iz, s):
    h = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 1274126177 + s * 982451653) & 0xffffffff
    h = ((h ^ (h >> 13)) * 1274126177) & 0xffffffff; h ^= h >> 16
    return (h & 0xffffff) / float(0xffffff)
def noise(p, f, s=0):
    q = p * f; i = np.floor(q); t = q - i; t = t * t * (3 - 2 * t); i = i.astype(np.int64); r = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1): r = r + h3(i[:, 0] + a, i[:, 1] + b, i[:, 2] + c, s) * (t[:, 0] if a else 1 - t[:, 0]) * (t[:, 1] if b else 1 - t[:, 1]) * (t[:, 2] if c else 1 - t[:, 2])
    return r
def fbm(p, f, s=0, o=4):
    r = 0; a = .5; n = 0
    for k in range(o): r = r + a * noise(p, f * 2 ** k, s + k * 17); n += a; a *= .5
    return r / n
def cells(p, f, s=0):
    """distance to the nearest cell border (0 at a crack) and a random id per cell"""
    q = p * f; i = np.floor(q).astype(np.int64); d1 = np.full(len(p), 9.); d2 = d1.copy(); idn = np.zeros(len(p))
    for a in (-1, 0, 1):
        for b in (-1, 0, 1):
            for c in (-1, 0, 1):
                x, y, z = i[:, 0] + a, i[:, 1] + b, i[:, 2] + c
                d = np.sqrt((x + h3(x, y, z, s) - q[:, 0]) ** 2 + (y + h3(x, y, z, s + 1) - q[:, 1]) ** 2 + (z + h3(x, y, z, s + 2) - q[:, 2]) ** 2)
                n = d < d1; d2 = np.where(n, d1, np.minimum(d2, d)); idn = np.where(n, h3(x, y, z, s + 3), idn); d1 = np.where(n, d, d1)
    return d2 - d1, idn
def ss(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
def groove(x, w=.28): return 1 - ss(0, w, np.abs(((x + .5) % 1) - .5) * 2)          # 1 in the groove, 0 on the ridge
def lum(c): return float(np.dot(c, (.299, .587, .114)))
def lift(c, lo):                                                                     # raise luminance to at least lo, keeping the hue
    l = lum(c); return c if l >= lo else c * (lo / max(l, 4)) if l > 8 else c + (lo - l)
def sat(c, k): l = lum(c); return np.clip(l + (np.asarray(c, float) - l) * k, 0, 255)

def paint(cid, gdir):
    geo = GEO.get(cid, cid); N = int(round((os.path.getsize(f'{gdir}/{geo}.gbuf') / 4 / F) ** .5)); G = np.fromfile(f'{gdir}/{geo}.gbuf', '<f4').reshape(-1, F)
    meta = json.load(open(f'{gdir}/{geo}.json')); own = ~np.isnan(G[:, 0]); g = G[own]
    P, Nn, u, v, pid, ao, near = g[:, :3].astype(float), g[:, 3:6], g[:, 6], g[:, 7], g[:, 8].astype(int), g[:, 9], g[:, 10]
    seed = sum(map(ord, cid)); m = 'flesh' if cid in GEO else MAT.get(cid, 'bio'); pal = PAL[cid]
    W = np.array([x['w'] for x in meta])[pid]; H = np.array([x['h'] for x in meta])[pid]; K = np.array([x['kind'] for x in meta])[pid]; path = [x['path'] for x in meta]
    def on(f): return np.array([f(p) for p in path])[pid]
    last = [p.split('/')[-1] for p in path]
    L = lambda *n: np.array([l in n for l in last])[pid]
    head = on(lambda p: '/head' in p); arm = on(lambda p: '/arm' in p or '/xarm' in p); leg = on(lambda p: '/thigh' in p); tail = on(lambda p: 'tail' in p); tube = on(lambda p: '/tube' in p); inner = on(lambda p: p.endswith('/inner'))
    hand = on(lambda p: '/hand' in p) | L('foot'); torso = L('chest', 'body', 'hips'); neck = L('neck'); su, sv = u * W, v * H
    up = -Nn[:, 1]; w1 = fbm(P, .22, seed) - .5; w2 = fbm(P, .9, seed + 5) - .5; w3 = fbm(P, 2.6, seed + 9, 2) - .5

    # ---- palette
    c = [np.array(x, float) for x in pal['c']]; k = 1.0 if m in ('lava', 'ice', 'void', 'toxic') or cid.startswith('red') else .82
    dark = sat(c[0], k) * .42; mid = lift(sat((c[1] + c[2]) / 2, k), 40); light = lift(sat(c[3], k * .9), 104); light = light * min(1, 235 / max(light))
    if lum(mid) > 135: dark = sat(c[0], .9) * .5
    acc = np.array(pal['glow'][:3], float) if pal['glow'] else light
    bright = lum(mid) > 95

    # ---- anatomy: value field, 0.5 = mid tone
    V = .5 + .42 * w1 + .30 * w2 + .16 * w3
    ridge = np.zeros(len(V)); cut = np.zeros(len(V))                                   # raised strands / dark grooves
    plain = (K < 20) | (K >= TRUNK)                                                     # hulls and body lofts, i.e. skin
    limb = (arm | leg) & ~hand & plain & (K != SPIKE)
    n = np.maximum(3, np.round(W / 2.1)); strands = u * n + .35 * np.sin(v * 5 + pid) + .9 * w2
    q = groove(strands, .34) * limb; cut += .75 * q; ridge += limb * (1 - q) * .22                        # tendons run down the limbs
    q = groove(sv / 1.05 + .35 * w2, .30) * limb * ss(.28, .10, np.minimum(v, 1 - v)); cut += .55 * q     # wrinkled bands at the joints
    rib = torso & (np.abs(Nn[:, 1]) < .8); q = groove(P[:, 1] / 1.45 + .16 * np.abs(P[:, 0]) + .35 * w2, .36) * rib; cut += .8 * q; ridge += rib * (1 - q) * .25     # ribbed trunk
    q = groove(np.arctan2(P[:, 0], -P[:, 2]) * 2.2 + 1.2 * w2, .16) * rib; cut += .3 * q
    q = groove(sv / .85, .45) * (neck | tube); cut += .8 * q; ridge += (neck | tube) * (1 - q) * .3        # cartilage and hose rings
    q = groove(sv / 1.5 + .12, .34) * tail * (K != BLADE) * (K != SPIKE); cut += .8 * q; ridge += tail * (1 - q) * .22    # vertebral rings
    q = groove(u * 4 + .4 * w2, .14) * tail * (K == BONE); cut += .35 * q
    q = groove(sv / .7 + .3 * w2, .4) * hand * plain * (K != CLAW); cut += .5 * q
    q = groove(u * np.maximum(3, np.round(W / 1.5)) + w2, .22) * (hand & (K != CLAW)); cut += .4 * q
    vert = (K == BONE) & torso; ridge += vert * .5                                                        # spinal processes catch the light

    skullish = (K == CRANIUM) | (K == SKULL); crest = K == CREST; blade = K == BLADE; memb = K == MEMBRANE
    if m in ('armor', 'scale', 'metal'):
        f = {'armor': .34, 'scale': .42 if cid.startswith('godz') else .6, 'metal': .3}[m]; d, cid_ = cells(P + 1.2 * np.stack([w2, w1, w2], 1), f, seed)
        body = ~head & plain & (K != FIN) & (K != TOOTH) & (K != CLAW) if m == 'scale' else (torso | limb | crest | tail)
        q = ss(.16, .02, d) * body; soft = .35 if m == 'armor' else .6
        cut = cut * np.where(body, soft, 1) + q * (.75 if m != 'metal' else .5); V += body * (cid_ - .5) * (.22 if m != 'scale' else .16); ridge += body * ss(.10, .22, d) * ss(.5, .22, d) * .45
        if m == 'scale': ridge += body * ss(0, .5, d) * .5; V -= .5 * w3 * .16 * body
    if m == 'flesh':                                                                   # wet translucent skin: veins instead of cables, blotches, no hard grooves
        cut *= .5; ridge *= .6; vein = np.abs(fbm(P, .42, seed + 31, 2) - .5) + .02 * ss(.45, .6, fbm(P, .16, seed + 77, 2)); cut += ss(.022, .002, vein) * .22; V += .25 * (fbm(P, .4, seed + 40, 2) - .5)
    if m == 'bone': ridge += .25; cut += ss(.05, .0, np.abs(fbm(P, 1.1, seed + 3, 3) - .5)) * .5
    # craniums, crests, blades
    q = groove(u * 16, .30) * skullish * ss(.12, .3, v) * ss(1, .8, v) * (up > .1); cut += q * (.35 if m != 'flesh' else .12)
    cut += (skullish & (np.abs(up) < .28) & (m != 'flesh')) * groove(sv / 1.3, .5) * .5                    # sutured rim where dome meets jaw
    q = groove((np.arctan2(P[:, 0], 6 + v * 8)) * 7 + .5 * w1, .20) * crest; cut += q * .6; ridge += crest * ss(.78, .97, v) * .5 + crest * (np.abs(((u * 2) % 1) - .5) > .44) * .5
    cut += crest * groove(sv / 3.4 + .8 * w1, .12) * .45
    ridge += blade * (ss(.30, .5, np.abs(Nn[:, 0] * 0 + np.abs(((u * 2 + .5) % 1) - .5) * 2)) * .7 - .1); cut += blade * groove(sv / 2.2 + .5 * np.abs(((u * 2) % 1) - .5), .2) * .3
    fing = groove(v * 3, .16) * memb; ridge += fing * .8; cut += memb * ss(.03, .0, np.abs(fbm(P, .5, seed + 8, 3) - .5)) * .4

    if cid == 'pathogen_popper': cut *= ~torso; ridge *= ~torso; V = np.where(torso, .5 + (V - .5) * .5, V)          # taut, smooth skin over the swollen body
    V += .5 * ridge - .62 * np.clip(cut, 0, 1.1) + .13 * up
    occ = (.30 + .70 * np.clip(ao * 1.25, 0, 1) ** 1.1) * (.55 + .45 * ss(.12, .75, near))
    V = np.clip(V, .02, 1.25)
    col = np.where((V < .5)[:, None], dark + (mid - dark) * (V[:, None] * 2), mid + (light - mid) * (V[:, None] * 2 - 1))

    if geo in SMALL:                                                                   # hatchlings and eggs: pale wet leather with their own creases
        V = .56 + .5 * w1 + .34 * w2 + .14 * w3 + .12 * up
        if geo == 'egg':
            ang = np.arctan2(P[:, 0], P[:, 2]); body_ = on(lambda p: p.endswith('base')) & (K == LIMB); lining = (K == NECK) & (u > .5) | body_ & (v > .70)
            cr = groove(ang * 3.5 + 2.2 * w1 + .5 * w2, .22); V -= .34 * cr * ~lining; V -= .2 * ss(.03, 0, np.abs(fbm(P * (1, .35, 1), .8, seed, 3) - .5)); V += .22 * ss(12, 0, P[:, 1]) - .10 - .35 * ss(18, 24, P[:, 1])
        else: V -= .42 * groove(sv / (1.25 if geo == 'chestburster' else 1.05), .3) * (K == TRUNK) + .3 * groove(sv / 1.1, .35) * (K == BONE) + .25 * ss(.03, 0, np.abs(fbm(P, .8, seed, 3) - .5)); vein = np.abs(fbm(P, .7, seed + 31, 2) - .5) + .01
        V = np.clip(V, .05, 1.2); lo, mi, hi = [np.array(x, float) for x in (c[0] * .55, (c[1] + c[2]) / 2, np.minimum(c[3] * 1.12, 245))]
        col = np.where((V < .5)[:, None], lo + (mi - lo) * (V[:, None] * 2), mi + (hi - mi) * (V[:, None] * 2 - 1))
        if geo == 'egg': f = (np.array((172, 92, 84.)) * (.45 + .8 * V[:, None])); col = np.where(lining[:, None], f, col)

    if cid in ('predator', 'engineer'):
        pr = cid == 'predator'; metal = np.isin(K, [BLOCK, TUBE, HULL, SPIKE, FACE]) & ~(on(lambda p: p.endswith('head')) & (not pr)); cloth = K == MEMBRANE; suit = (np.isin(K, [TRUNK, LIMB, BONE]) | metal) & (not pr)
        sk = [(58, 46, 30), (150, 128, 84), (198, 180, 130)] if pr else [(104, 102, 104), (196, 194, 190), (232, 230, 226)]; ramp = lambda V, a, b, c_: np.where((V < .5)[:, None], np.array(a, float) + (np.array(b, float) - a) * (V[:, None] * 2), np.array(b, float) + (np.array(c_, float) - b) * (V[:, None] * 2 - 1))
        back = ss(-.2, .9, Nn[:, 2]); musc = .62 + .45 * w1 + .28 * w2 + .12 * w3 + .10 * up - .18 * ss(.03, 0, np.abs(fbm(P, .45, seed, 2) - .5))
        d, i_ = cells(P, .55, seed + 1); spots = ss(.10, .32, d) * (i_ > .45) * (back * .8 + .25 * (limb | leg | arm)) if pr else 0
        abs_ = torso & (Nn[:, 2] < -.35); musc = musc - .35 * abs_ * (ss(.5, .1, np.abs(P[:, 0])) + groove(P[:, 1] / 2.3, .16) * (P[:, 1] > 4.5))
        col = ramp(np.clip(musc - .55 * spots, .03, 1.1), *sk)
        if pr:                                                                         # mesh netting over the torso and thighs
            net = np.maximum(groove((P[:, 1] + P[:, 0] + P[:, 2]) / 1.1, .16), groove((P[:, 1] - P[:, 0] - P[:, 2]) / 1.1, .16)) * (torso | leg) * np.isin(K, [TRUNK, LIMB]) * (P[:, 1] < 19); col = col * (1 - .6 * net[:, None])
        sv_ = .55 + .3 * w1 + .3 * w2 + .3 * w3 + .25 * up; st = ramp(np.clip(sv_ - .5 * ss(.02, 0, np.abs(fbm(P, .7, seed + 5, 3) - .5)), .05, 1.1), (30, 27, 24), (104, 98, 86), (186, 178, 158))
        if pr: col = np.where(metal[:, None], st, col); col = np.where((K == FACE)[:, None], st * np.array((1.12, 1.08, 1.0)), col)
        rb = np.clip(.5 + .3 * w1 + .3 * w2 - .75 * groove(P[:, 1] / 1.0 + .22 * np.abs(P[:, 0]) + .3 * w2, .4) * np.isin(K, [TRUNK]) - .6 * groove(strands * 1.2, .3) * limb - .4 * groove(sv / 1.3, .3) * limb, .03, 1.1)
        if not pr: col = np.where(suit[:, None], ramp(rb, (18, 19, 22), (70, 74, 82), (142, 146, 150)), col)
        col = np.where(cloth[:, None], ramp(np.clip(.5 + w1 + .5 * w3 - .3 * groove(u * 9, .3), .05, 1), (34, 20, 14), (92, 58, 38), (140, 98, 66)), col)
        col = np.where((K == ROPE)[:, None], np.array((34, 30, 28.)) * (.7 + .8 * groove(sv / 1.1, .45)[:, None]) + np.array((150, 120, 60.)) * ((v > .62) & (v < .74))[:, None], col)
        col = np.where((K == BONE)[:, None] & pr, np.array((214, 202, 170.)) * (.7 + .5 * V[:, None]), col)
        col = np.where((K == SOCKET)[:, None], np.array((150, 26, 14.) if pr else (8, 8, 10.)), col); col = np.where((K == CLAW)[:, None], (np.array((170, 172, 176.)) * (.5 + .6 * v[:, None]) if pr else ramp(np.clip(musc, 0, 1), *sk)), col)
        occ = (.30 + .70 * np.clip(ao * 1.25, 0, 1) ** 1.1) * (.55 + .45 * ss(.12, .75, near)); out = np.zeros((N * N, 3)); out[own] = np.clip(col * np.where(K == SOCKET, 1, occ)[:, None], 0, 255); return pad(out, own, N), None

    # ---- hue variation and materials that ignore the skin ramp
    warm = np.array((1.10, .98, .86)) if not bright else np.array((1.08, .93, .90)); cool = np.array((.90, 1.0, 1.12))
    t = np.clip(.5 + 1.6 * w1, 0, 1)[:, None]; col *= warm * t + cool * (1 - t)
    if m == 'flesh': col = col * (1 - .35 * ss(.028, .004, vein)[:, None]) + np.array((120, 40, 60.)) * .35 * ss(.028, .004, vein)[:, None] * (.6 if bright else .3)
    def over(mask, rgb, a=1.): nonlocal col; a = (mask * a)[:, None]; col = col * (1 - a) + rgb * a
    if m not in ('flesh', 'bone', 'ice', 'lava') and not cid.startswith('godz'):        # hard glassy dome, darker than the body; a ghost of the skull shows through the brow
        dome = K == CRANIUM; over(dome, col * .62 + mid * .10)
        if m == 'bio':
            for s in (-1, 1): over(dome, col * .35, np.exp(-(((u * W - W * (.25 + s * .155)) / 1.05) ** 2 + ((v * H - 4.6) / .95) ** 2)) * .8)
            over(dome, light * .55, np.exp(-(((u - .25) * W / 1.7) ** 2 + ((v * H - 5.6) / 2.6) ** 2)) * .28)
    metalteeth = m in ('bio', 'armor', 'metal', 'wither'); tip = np.where(K == TOOTH, v, 0)
    ivory = np.array((206, 212, 220.)) if metalteeth else np.array((226, 212, 180.)); gum = np.array((70, 52, 56.)) if not bright else np.array((150, 80, 84.))
    over(K == TOOTH, gum + (ivory - gum) * ss(.05, .55, v)[:, None])
    horn = (K == CLAW) | (K == SPIKE); hornc = light * .8 + np.array((60, 56, 48.)) * .6 if not bright else np.array((92, 70, 58.))
    over(horn, np.clip(hornc, 0, 235), ss(.25, .95, v) * .85)
    over(inner & (K != TOOTH), np.array((132, 92, 96.)) * (.55 + .5 * V[:, None]) if m != 'metal' else np.array((150, 152, 160.)) * V[:, None], .8)
    lips = np.isin(K, [FACE, JAW]); over((K == JAW) & (up > .7) | (K == FACE) & (up < -.7), np.array((74, 30, 36.)) * (.7 + .6 * V[:, None]), .8)       # mouth lining
    # ---- organs only a few castes carry: riders, armour plates, arm blades, machine parts
    k_ = .55 + .6 * V[:, None]; over(on(lambda p: '/hug' in p), np.array((188, 160, 124.)) * k_, .92)
    over(on(lambda p: '/plate' in p), np.array((186, 170, 136.) if cid == 'jockey_xeno' else (150, 158, 172.)) * k_, .88)
    over(on(lambda p: '/frame' in p), np.array((178, 184, 194.)) * k_, .95); over(on(lambda p: '/cannon' in p), np.array((74, 78, 88.)) * k_, .9)
    over(arm & (K == BLADE), np.array((210, 214, 218.)), ss(.13, .02, np.minimum(np.abs(u - .25), np.abs(u - .75))) * .85)
    # ---- K-Series of AvP Extinction: gold hide, ringed tails, violet brows, the Ravager's steel-blue plates and silver blades
    if cid in ('k_runner', 'k_carrier'):
        over(tail & (K != BLADE) & (K != CLAW), np.array((30, 22, 20.)), ss(.42, .58, np.abs(((sv / 3.0) % 1) - .5) * 2) * .82)
        over(K == CRANIUM, np.array((62, 36, 70.)) * (.6 + .8 * V[:, None]), ss(.10, .30, np.abs(((u * 2) % 1) - .5)) * (.75 if cid == 'k_runner' else .4))
    if cid == 'red_drone': over(K == CRANIUM, np.array((104, 92, 104.)) * (.35 + .85 * V[:, None]), .55 + .4 * ss(.2, .8, v))                  # smoked glass over a dark maroon body
    if cid == 'red_warrior': over((K == CREST) | (K == BLADE) & arm, np.array((58, 10, 12.)) * (.6 + .7 * V[:, None]), ss(.35, .85, v) * .8)      # spikes and blades darken towards the tip
    if cid == 'k_ravager':
        over((torso | leg | (K == CRANIUM)) & (K != SPIKE) & (K != CLAW), np.array((112, 124, 160.)) * (.35 + .85 * V[:, None]), ss(-.05, .12, w1 + .5 * w2 + .12 * (K == CRANIUM)) * .85)
        over(arm & (K == BLADE), np.array((214, 218, 226.)) * (.55 + .55 * V[:, None]), .85)
    if cid == 'k_carrier': over((K == CREST) & torso, np.array((54, 34, 62.)) * (.6 + .8 * V[:, None]), ss(.35, .8, v) * .85)
    if cid in ('pathogen_drone', 'pathogen_stalker', 'pathogen_popper', 'pathogen_husk'): over(plain | (K == FLESH), np.array({'pathogen_drone': (250, 232, 224), 'pathogen_stalker': (240, 222, 236), 'pathogen_popper': (240, 248, 246), 'pathogen_husk': (222, 226, 212)}[cid], float) * (.56 + .60 * np.clip(V, 0, 1))[:, None], .7)          # milk-white
    if cid == 'pathogen_drone':                                                        # flayed chest: orange-red flesh between the ribs; horns and jaw fringe blush towards the tip
        raw = (torso & (K == TRUNK)) * ss(.15, .55, -Nn[:, 2]) * ss(.0, .16, w1 + .5 * w2 + .16); over(raw, np.array((196, 74, 40.)) * (.45 + .75 * V[:, None]), .9)
        over((K == CREST) & torso, np.array((206, 120, 96.)) * (.6 + .6 * V[:, None]), ss(.35, .95, v) * .6); over(on(lambda p: p.endswith('/jaw')) & (K == NECK), np.array((190, 120, 112.)) * (.6 + .6 * V[:, None]), .6)
    if cid == 'pathogen_stalker':
        over(inner, np.array((196, 62, 78.)) * (.45 + .75 * V[:, None]) * (1 - .3 * groove(sv / 1.4, .3)[:, None]), .95); over(K == MEMBRANE, np.array((88, 16, 20.)) * (.5 + .7 * V[:, None]), .95)
        over(K == FACE, np.array((178, 58, 44.)) * (.4 + .8 * V[:, None]), ss(.05, -.25, Nn[:, 2] * .0 + np.sin(u * 2 * np.pi)) * .9); over(head & (K == BLADE), np.array((226, 214, 188.)) * (.6 + .5 * V[:, None]), .95)
        over(arm & (K == BLADE), np.array((214, 186, 190.)) * (.55 + .6 * V[:, None]), .8); over(arm & (K == BLADE), np.array((150, 78, 84.)), ss(.6, 1, v) * .6)
    if cid in ('pathogen_popper', 'pathogen_husk'):                                    # a dead face: white eyes in dark sockets, black gullet, long teeth
        face = K == SKULL; eye = sum(np.exp(-(((u - .25 - s * .085) / .045) ** 2 + ((v - .60) / .055) ** 2)) for s in (-1, 1)); over(face & on(lambda p: p.endswith('/head')), np.array((52, 38, 42.)), eye * .85)
        over(face & on(lambda p: p.endswith('/head')), np.array((96, 34, 34.)), ss(.86, .97, v) * .5); over(head & (K == CREST), np.array((236, 238, 232.)), 1); over(K == MEMBRANE, np.array((40, 10, 12.)), .97); over(head & (K == BLADE), np.array((214, 204, 176.)), .95)
    if cid == 'pathogen_popper': over((K == CREST) & torso, np.array((150, 84, 84.)) * (.5 + .7 * V[:, None]), .7); over((K == FLESH) & torso, np.array((150, 70, 78.)) * (.5 + .7 * V[:, None]), ss(.62, .9, v) * .55)
    if cid == 'pathogen_husk':                                                         # rags of dark armour over pale skin
        rip = ss(-.02, .05, w2 * .9 + w1 * .5 + .13 - .30 * on(lambda p: p.endswith('/shin')) * ss(.3, .75, v) - .5 * on(lambda p: p.endswith('/fore')) * ss(.05, .5, v)); cloth = (K == TRUNK) | (K == LIMB)
        over(cloth, np.array((82, 84, 68.)) * (.45 + .9 * V[:, None]) * (1 - .35 * groove(P[:, 1] / .9 + P[:, 0] * .4, .2)[:, None]), rip * .96)
        ar = (K == CREST) & ~head; over(ar, np.array((104, 106, 88.)) * (.5 + .8 * V[:, None]) * (1 - .4 * groove(sv / 4.6, .1)[:, None]), .96); over(ar, np.array((120, 104, 78.)), ss(.18, .30, np.abs(w2)) * .35)
        over(hand & plain, np.array((206, 208, 198.)) * (.45 + .7 * V[:, None]), .6)
    cap = np.isin(K, [TUBE]) & tube & (v > .93); over(cap, np.array((6, 6, 7.)), .9)                       # hoses end in dark openings
    over(K == SOCKET, np.array((14, 8, 8.)), .9)
    over(K == ROPE, col * (.75 + .5 * groove(sv / 1.3, .4)[:, None]))
    if m == 'metal': g_ = col @ np.array((.299, .587, .114)); over(~head | crest, (g_[:, None] * .65 + col * .35) * 1.15)

    # ---- glow
    E = np.zeros(len(V))
    if pal['glow']:
        if m == 'lava': d, i_ = cells(P + 1.5 * np.stack([w2, w1, w2], 1), .42, seed + 2); E = ss(.13, .0, d) * (.55 + .9 * (fbm(P, .3, seed + 4, 2))) + .25 * (1 - near); over(np.ones(len(V)), col * .55)
        elif m == 'ice': E = ss(.05, .0, np.abs(fbm(P, .5, seed + 6, 3) - .5)) * .5 + horn * ss(.2, 1, v) * .6
        elif m == 'void': E = ss(.022, .0, np.abs(fbm(P, .42, seed + 6, 3) - .5)) * .95 + (K == CRANIUM) * .12
        elif m == 'toxic': d, i_ = cells(P, .5, seed + 2); E = (i_ > .62) * ss(.05, .5, d) * (torso | skullish | L('sacL', 'sacR')) + L('sacL', 'sacR') * .5
        elif m == 'wither': E = ss(.03, .0, np.abs(fbm(P, .45, seed + 6, 3) - .5)) * .9
        elif cid == 'godzillamorph': E = (K == FIN) * ss(.25, 1, v + .5 * w2)
        elif cid == 'pathogen_drone': E = raw * ss(.45, .75, fbm(P, .8, seed + 3, 2)) * .5
        elif m == 'flesh': d, i_ = cells(P, .55, seed + 2); E = (i_ > .72) * ss(.05, .45, d) * (torso | neck | skullish | (K == FLESH)) * .9 + (K == CRANIUM) * .4 * ss(.2, .8, fbm(P, .6, seed, 2) + .2)
        else: E = np.clip(cut, 0, 1) * torso * .55 * ss(.35, .7, fbm(P, .3, seed + 12, 2)) + L('jaw') * 0
        E = np.clip(E, 0, 1) * (K != TOOTH) * (K != CLAW)
        over(E > 0, acc * .75, E * .8)
    col = np.clip(col * occ[:, None], 0, 255)
    out = np.zeros((N * N, 3)); out[own] = col; rgb = pad(out, own, N)
    gl = None
    if pal['glow']: e = np.zeros((N * N, 3)); e[own] = acc * (E * (.35 + .65 * np.clip(ao * 1.3, 0, 1)))[:, None]; gl = e.reshape(N, N, 3)
    return rgb, gl

def pad(a, own, N):
    a = a.reshape(N, N, 3).copy(); o = own.reshape(N, N).copy()
    for _ in range(3):                                                                 # bleed island borders outward so filtering never picks up the void
        acc = np.zeros_like(a); cnt = np.zeros((N, N))
        for dy, dx in ((0, 1), (0, -1), (1, 0), (-1, 0)):
            s = np.roll(o, (dy, dx), (0, 1)); acc += np.roll(a, (dy, dx), (0, 1)) * s[..., None]; cnt += s
        f = ~o & (cnt > 0); a[f] = acc[f] / cnt[f][:, None]; o |= f
    a[~o] = a[o].mean(0); return a

def save(a, p, colors):
    Image.fromarray(np.clip(a, 0, 255).astype('uint8'), 'RGB').quantize(colors, Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).save(p, optimize=True)
def job(a):
    cid, gd, td = a; rgb, gl = paint(cid, gd); save(rgb, f'{td}/{cid}.png', 160)
    if gl is not None: save(gl, f'{td}/{cid}_glow.png', 48)
    return cid
if __name__ == '__main__':
    gd, td = sys.argv[1:3]; ids = sys.argv[3:] or [os.path.basename(p)[:-5] for p in sorted(glob.glob(gd + '/*.gbuf'))]
    ids = [t for i in ids for t in SMALL.get(i, [i])]
    with ProcessPoolExecutor() as ex: print(len(list(ex.map(job, [(i, gd, td) for i in ids]))), 'skins painted')
