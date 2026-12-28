"""Synthesises the three sounds of the Godzilla-morph's acid ray: charge (dorsal plates lighting one by one, dynamo hum), fire, burst."""
import numpy as np, subprocess, os, wave
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/xenomorph/sounds/xeno/'); SR = 32000; R = np.random.default_rng(1954)
def T(d): return np.arange(int(SR * d)) / SR
def band(n, lo, hi):
    f = np.fft.rfftfreq(n, 1 / SR); s = np.fft.rfft(R.standard_normal(n)) * (1 / (1 + (lo / np.maximum(f, 1)) ** 4)) * (1 / (1 + (f / hi) ** 4)); x = np.fft.irfft(s, n); return x / x.std()
def saw(f, h=14): p = 2 * np.pi * np.cumsum(f) / SR; return sum(np.sin(k * p + k) / k for k in range(1, h))
def ss(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
def write(n, x):
    x = np.tanh(x / (np.percentile(np.abs(x), 99.5) + 1e-9) * 1.15) * .88; p = OUT + n + '.ogg'; w = wave.open(p + '.wav', 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32000).astype('<i2').tobytes()); w.close()
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', p + '.wav', '-c:a', 'libvorbis', '-q:a', '4', p], check=True); os.remove(p + '.wav')
# charge: 34 ticks = 1.7 s
t = T(1.85); n = len(t); up = ss(0, 1.45, t); f = 38 + 150 * up ** 2.2
x = .55 * saw(f) * (.25 + .75 * up) * (.75 + .25 * np.sin(2 * np.pi * (7 + 22 * up) * t)) + .30 * np.sin(2 * np.pi * np.cumsum(220 + 1500 * up ** 3) / SR) * up ** 2 + .22 * band(n, 900, 5000) * up ** 3
for i in range(18):                                                                                         # a plate locks out with a crack, each one sooner than the last
    p = int(SR * 1.32 * (i / 18) ** .8); l = int(SR * .09); q = np.arange(l) / SR; x[p:p + l] += (1.5 * band(l, 1500, 9000) * np.exp(-q * 90) + 1.1 * np.sin(2 * np.pi * (170 + 14 * i) * q) * np.exp(-q * 45)) * (.45 + .04 * i)
p = int(SR * 1.40); l = n - p; q = np.arange(l) / SR; x[p:] *= np.exp(-q * 11); x[p:] += 1.9 * np.sin(2 * np.pi * np.cumsum(95 * np.exp(-q * 7) + 26) / SR) * np.exp(-q * 8) + .8 * band(l, 300, 2600) * ss(0, .22, q) * ss(.42, .28, q)     # all of them slam back, one breath in
write('beam_charge', x * ss(0, .03, t))
# fire: 44 ticks and the ray dying away
t = T(2.95); n = len(t); hold = ss(0, .03, t) * ss(2.75, 2.15, t); wob = 1 + .025 * np.sin(2 * np.pi * 5.5 * t) + .012 * np.cumsum(R.standard_normal(n)) / SR ** .5
roar = saw(74 * wob, 22) * (.7 + .3 * np.sin(2 * np.pi * 33 * t)); scream = np.sin(2 * np.pi * np.cumsum(610 * wob + 260 * np.exp(-t * 6)) / SR + 2.2 * np.sin(2 * np.pi * 148 * t)); air = band(n, 250, 3200) * (.8 + .2 * band(n, 2, 14)); hiss = band(n, 3500, 11000)
x = hold * (.55 * roar + .34 * scream + .62 * air + .20 * hiss) + 2.6 * np.sin(2 * np.pi * np.cumsum(120 * np.exp(-t * 9) + 30) / SR) * np.exp(-t * 3.4) + 1.6 * band(n, 120, 6000) * np.exp(-t * 11) + .35 * hiss * ss(2.0, 2.35, t) * np.exp(-np.maximum(0, t - 2.3) * 5)
write('beam_fire', x * ss(2.95, 2.7, t))
# burst: a wave of acid going up, then the ground frying
for i in (1, 2):
    t = T(1.7); n = len(t); x = 2.2 * np.sin(2 * np.pi * np.cumsum((90 + 25 * i) * np.exp(-t * 10) + 28) / SR) * np.exp(-t * 4.5) + 1.3 * band(n, 90, 2200) * np.exp(-t * 6) + .5 * band(n, 2500, 9000) * np.exp(-t * 2.6) * (.6 + .4 * np.sign(band(n, 5, 45)))
    write(f'beam_burst{i}', x * ss(1.7, 1.2, t))
