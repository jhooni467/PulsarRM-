#!/usr/bin/env python3
"""
Comprobaciones con señales sintéticas de Expansión Speaker + Expansión estéreo + mezclador (NativeAudioProcessor).

Usa las referencias en C (stereo-expansion-bench/expander.c y phone_speaker_ref.c, espejo del código Kotlin) y una réplica en
Python del mezclador de NativeAudioProcessor.queueInput. NO ejecuta el código Kotlin: la fidelidad Kotlin <-> referencia se
comprueba aparte con port_check_speaker.py y kotlin_port_check.py. Que estas comprobaciones pasen NO valida la calidad sonora.

Uso: python3 pipeline_eval.py     (necesita numpy, scipy y gcc)
"""
import ctypes, os, subprocess, sys, tempfile
import numpy as np
from scipy import signal as sg

HERE = os.path.dirname(os.path.abspath(__file__))
BENCH = os.path.join(HERE, '..', 'stereo-expansion-bench')
sys.path.insert(0, BENCH)
import synth

tmp = tempfile.mkdtemp()
subprocess.check_call(['gcc', '-O2', '-shared', '-fPIC', '-o', f'{tmp}/libspk.so', f'{HERE}/phone_speaker_ref.c', '-lm'])
subprocess.check_call(['gcc', '-O2', '-shared', '-fPIC', '-o', f'{tmp}/libexp.so', f'{BENCH}/expander.c', '-lm'])
spk_lib = ctypes.CDLL(f'{tmp}/libspk.so'); exp_lib = ctypes.CDLL(f'{tmp}/libexp.so')
dp = ctypes.POINTER(ctypes.c_double)
spk_lib.spk_run.argtypes = [dp, dp, ctypes.c_long, ctypes.c_double, ctypes.c_double, dp]
P = lambda a: a.ctypes.data_as(dp)
SR = 44100
CEIL = 0.98
RELEASE = 1 - np.exp(-1 / (0.008 * SR))

def speaker(m, a, sr=SR, enable=None):
    m = np.ascontiguousarray(m, float); o = np.zeros_like(m)
    e = None if enable is None else np.ascontiguousarray(enable, float)
    spk_lib.spk_run(P(m), P(o), len(m), float(sr), float(a), None if e is None else P(e))
    return o

def expander(L, R, amount, sr=SR):
    L = np.ascontiguousarray(L, float); R = np.ascontiguousarray(R, float); n = len(L)
    oL = np.zeros(n); oR = np.zeros(n)
    names = 0
    A = (dp * 1)(); B = (dp * 1)(); C = (dp * 1)(); D = (dp * 1)()
    exp_lib.new3_run(P(L), P(R), ctypes.c_long(n), ctypes.c_double(sr), ctypes.c_double(amount), 0, A, B, C, D, P(oL), P(oR), None)
    return oL, oR

def head(base, add):
    if add == 0: return 1.0
    allowed = max(abs(base), CEIL)
    if abs(base + add) <= allowed: return 1.0
    t = allowed if add > 0 else -allowed
    return min(max((t - base) / add, 0.0), 1.0)

def pipeline(L, R, exp_amount=None, spk_amount=None, enable=None, sr=SR, return_scale=False):
    """Réplica de NativeAudioProcessor.queueInput para 2 canales (sin EQ, balance ni limitador de usuario)."""
    mid = (L + R) / 2; side = (L - R) / 2
    add_side = np.zeros_like(L); add_mid = np.zeros_like(L)
    if exp_amount is not None and exp_amount > 0:
        eL, eR = expander(L, R, exp_amount, sr); add_side = (eL - eR) / 2 - side
    if spk_amount is not None:
        add_mid = speaker(mid, spk_amount, sr, enable) - mid
    aL = add_mid + add_side; aR = add_mid - add_side
    oL = np.empty_like(L); oR = np.empty_like(R); ks = np.empty_like(L); k = 1.0
    for i in range(len(L)):
        w = min(head(L[i], aL[i]), head(R[i], aR[i]))
        k = w if w < k else k + (w - k) * RELEASE
        oL[i] = L[i] + aL[i] * k; oR[i] = R[i] + aR[i] * k; ks[i] = k
    return (oL, oR, ks) if return_scale else (oL, oR)

def rms(x): return float(np.sqrt(np.mean(np.square(x))))
def db(x): return 20 * np.log10(max(x, 1e-12))
def hp(x, fc=150): b, a = sg.butter(2, fc / (SR / 2), 'high'); return sg.lfilter(b, a, x)
def band(x, lo, hi): b, a = sg.butter(2, [lo / (SR / 2), hi / (SR / 2)], 'band'); return db(rms(sg.lfilter(b, a, x)))
def pink(n, seed=1, level=0.1):
    w = np.random.default_rng(seed).standard_normal(n)
    p = sg.lfilter([0.049922035, -0.095993537, 0.050612699, -0.004408786], [1, -2.494956002, 2.017265875, -0.522189400], w)
    return p * level / rms(p)

results = []
def check(name, ok, detail=''):
    results.append(ok); print(('  OK   ' if ok else '  FALLA'), name, detail)

def mixes(seconds=8.0):
    out = {}
    for k, st in synth.build_scenarios().items():
        L, R = synth.stereo(st, 14.0); g = 0.9 / max(abs(L).max(), abs(R).max())
        n = int(seconds * SR); out[k] = (L[:n] * g, R[:n] * g)
    return out

print('1. Identidad, silencio y estabilidad')
x = pink(3 * SR)
off = speaker(x, 0.6, enable=np.zeros(len(x)))
check('Expansión Speaker desactivada: salida idéntica a la entrada', np.array_equal(off, x))
check('Intensidad 0 %: diferencia < −80 dB', db(rms(speaker(x, 0.0) - x)) < -80, f'({db(rms(speaker(x,0.0)-x)):.0f} dB)')
z = speaker(np.zeros(SR), 0.8); check('Silencio: salida exactamente 0', not z.any())
rng = np.random.default_rng(7); burst = np.zeros(6 * SR); burst[SR:SR + 3000] = rng.uniform(-1, 1, 3000); burst[3 * SR:3 * SR + 50] = 1.0
yb = speaker(burst, 1.0); check('Ráfagas y clics: salida finita', np.isfinite(yb).all())
for sr in (22050, 32000, 48000, 96000):
    t = np.arange(2 * sr) / sr; y = speaker(0.3 * np.sin(2 * np.pi * 440 * t) + 0.1 * np.sin(2 * np.pi * 90 * t), 0.7, sr)
    check(f'Frecuencia de muestreo {sr} Hz: finita y sin amplificación excesiva', np.isfinite(y).all() and abs(y).max() < 1.0 * 0.4 * 2.5, f'(pico {abs(y).max():.2f})')

print('2. Sonoridad y balance (ruido rosa, la señal de referencia más neutra)')
for a in (0.3, 0.6, 1.0):
    y = speaker(x, a); d = db(rms(hp(y)[SR:])) - db(rms(hp(x)[SR:]))
    check(f'Ruido rosa {int(a*100)} %: sonoridad por encima de 150 Hz entre −0,5 y +0,6 dB', -0.5 <= d <= 0.6, f'({d:+.2f} dB)')
    if a == 0.6:
        worst = max(abs(band(y[SR:], lo, hi) - band(x[SR:], lo, hi)) for lo, hi in ((250, 500), (500, 1000), (1000, 2000), (2000, 4000), (4000, 8000)))
        check('Ruido rosa 60 %: ninguna banda de 250 Hz–8 kHz cambia más de 0,5 dB', worst <= 0.5, f'(máx {worst:.2f} dB)')

print('3. Bajo para altavoz pequeño')
t = np.arange(4 * SR) / SR; tone = 0.3 * np.sin(2 * np.pi * 80 * t); y = speaker(tone, 0.6)
def lev(sig, f0):
    s = np.abs(np.fft.rfft(sig[SR:] * np.hanning(len(sig) - SR))); f = np.fft.rfftfreq(len(sig) - SR, 1 / SR); i = np.argmin(abs(f - f0)); return 20 * np.log10(s[i - 3:i + 4].max() + 1e-12)
fund = lev(y, 80) - lev(tone, 80); h2 = lev(y, 160) - lev(y, 80); h3 = lev(y, 240) - lev(y, 80)
check('Bajo 80 Hz: la fundamental no baja más de 1,5 dB', fund > -1.5, f'({fund:+.1f} dB)')
check('Bajo 80 Hz: 2.º y 3.er armónico entre −30 y −10 dBc (presentes, sin saturar)', -30 < h2 < -10 and -30 < h3 < -10, f'(2.º {h2:.1f}, 3.º {h3:.1f} dBc)')

print('4. Mezclas sintéticas (centro: voz/bajo/bombo; lados: instrumentos y ambiente)')
M = mixes()
for name, (L, R) in M.items():
    m = (L + R) / 2; y = speaker(m, 0.6); s = slice(SR, None)
    dl = db(rms(hp(y)[s])) - db(rms(hp(m)[s]))
    worst = max(abs(band(y[s], lo, hi) - band(m[s], lo, hi)) for lo, hi in ((150, 400), (400, 1000), (1000, 2500), (2500, 5000), (5000, 10000)))
    check(f'{name}: sonoridad {dl:+.2f} dB, banda más cambiada {worst:.2f} dB', -0.7 <= dl <= 0.8 and worst <= 2.0)
L, R = M['6 mezcla muy densa']; m = (L + R) / 2; y = speaker(m, 1.0)
w = int(0.1 * SR); n = len(m) // w
g = (10 * np.log10(np.mean(y[:n * w].reshape(n, w) ** 2, 1) / np.mean(m[:n * w].reshape(n, w) ** 2, 1)))[10:]
check('Mezcla densa 100 %: ganancia entre ventanas de 100 ms sin saltos > 4 dB', np.abs(np.diff(g)).max() <= 4.0, f'(máx {np.abs(np.diff(g)).max():.2f} dB)')
en = np.r_[np.zeros(2 * SR), np.ones(4 * SR)]; tone = 0.3 * np.sin(2 * np.pi * 440 * np.arange(6 * SR) / SR); ya = speaker(tone, 0.6, enable=en)
d = np.diff(ya - tone); steady = np.abs(d[4 * SR:]).max(); onset = np.abs(d[2 * SR:2 * SR + SR // 4]).max()
check('Activación gradual: el escalón al encender no supera al del régimen normal', onset <= 1.05 * steady, f'(al encender {onset:.5f}, normal {steady:.5f})')
check('Activación gradual: sin efecto antes de activar', np.abs((ya - tone)[:2 * SR]).max() == 0)

print('5. Mezclador: picos, señal original intacta y compatibilidad mono')
L, R = M['6 mezcla muy densa']; L = L[:5 * SR] / 0.9 * 0.999; R = R[:5 * SR] / 0.9 * 0.999  # 5 s: el mezclador en Python es lento
oL, oR = pipeline(L, R, 1.0, 1.0)
lim = np.maximum(np.abs(np.stack([L, R])), CEIL)
check('Cerca de 0 dBFS con ambos efectos al 100 %: ninguna muestra pasa de max(|original|, 0,98)', (np.abs(np.stack([oL, oR])) <= lim + 1e-9).all(), f'(pico {max(abs(oL).max(), abs(oR).max()):.4f})')
hotL, hotR = np.minimum(np.abs(L) * 1.02, 1.0) * np.sign(L), np.minimum(np.abs(R) * 1.02, 1.0) * np.sign(R)
hL, hR = pipeline(hotL, hotR, 1.0, 1.0)
above = np.abs(hotL) > CEIL
check('Muestras que ya superan el techo: los efectos nunca las hacen mayores', (np.abs(hL[above]) <= np.abs(hotL[above]) + 1e-9).all() and (np.abs(hR[np.abs(hotR) > CEIL]) <= np.abs(hotR[np.abs(hotR) > CEIL]) + 1e-9).all(), f'({above.sum()} muestras)')
Lm, Rm = M['2 armonías vocales en estéreo']
oL, oR = pipeline(Lm, Rm, 1.0, None)
check('Solo expansión estéreo: L+R idéntico a la entrada (compatible con mono)', np.abs((oL + oR) - (Lm + Rm)).max() < 1e-9, f'({np.abs((oL+oR)-(Lm+Rm)).max():.1e})')
sL, sR = pipeline(Lm, Rm, None, 0.8)
check('Solo Expansión Speaker: L−R idéntico a la entrada (no depende del lado)', np.abs((sL - sR) - (Lm - Rm)).max() < 1e-9, f'({np.abs((sL-sR)-(Lm-Rm)).max():.1e})')
bL, bR, kb = pipeline(Lm, Rm, 1.0, 0.8, return_scale=True)
eL, eR, ke = pipeline(Lm, Rm, 1.0, None, return_scale=True)
sL, sR, ks_ = pipeline(Lm, Rm, None, 0.8, return_scale=True)
unclipped = (kb > 0.999999) & (ke > 0.999999) & (ks_ > 0.999999)
dm = np.abs(((bL + bR) / 2 - (sL + sR) / 2))[unclipped].max(); ds = np.abs(((bL - bR) / 2 - (eL - eR) / 2))[unclipped].max()
check('Ambos efectos: el centro es el de Speaker solo y los lados los de la expansión sola (no se pisan)', dm < 1e-6 and ds < 1e-6, f'(Δcentro {dm:.1e}, Δlados {ds:.1e}; {unclipped.mean()*100:.0f} % de muestras sin recorte)')
mono = Lm.copy(); oL, oR = pipeline(mono, mono.copy(), 1.0, 0.8)
check('Grabación mono (L=R): la expansión estéreo no añade nada; Speaker mantiene L=R', np.abs(oL - oR).max() < 1e-9)
loud = np.abs(((bL + bR) / 2)); gain = db(rms(bL[SR:] + bR[SR:])) - db(rms(Lm[SR:] + Rm[SR:]))
check('Ambos efectos: el volumen del mono (L+R) no baja y no sube más de 1 dB', -0.3 <= gain <= 1.0, f'({gain:+.2f} dB)')

print('6. Escalones de nivel (fuerte → casi silencio → fuerte)')
st = np.r_[0.8 * pink(2 * SR, 3, 0.3) / 0.3 * 0.3, 0.005 * pink(2 * SR, 4, 1.0), 0.8 * pink(2 * SR, 5, 0.3) / 0.3 * 0.3]; st = np.clip(st, -0.97, 0.97)
ys = speaker(st, 1.0)
w = int(0.05 * SR); n = len(st) // w
gg = 10 * np.log10((np.mean(ys[:n * w].reshape(n, w) ** 2, 1) + 1e-12) / (np.mean(st[:n * w].reshape(n, w) ** 2, 1) + 1e-12))
edge = np.zeros(n, bool)
for step in (2 * SR, 4 * SR): edge[step // w - 1:step // w + 2] = True   # ventanas que contienen el propio escalón (cola de filtros ~20 ms)
gg = gg[~edge]
check('Escalones de nivel (sin la ventana del propio corte): ganancia entre −4 y +4 dB', gg.min() > -4 and gg.max() < 4, f'({gg.min():+.1f} … {gg.max():+.1f} dB)')

print()
print(f'{sum(results)}/{len(results)} comprobaciones superadas')
sys.exit(0 if all(results) else 1)
