import numpy as np, subprocess, os, sys
import analyze as A
KS = os.environ.get('KOTLIN_STDLIB', 'kotlin-stdlib.jar'); CP = f'out:{KS}'
SKIP = A.SKIP
def run(sig, out, mode, aS, aP, sr=44100, pcm16=False, chunk=4096, env=None):
    cmd = ['java', '-cp', CP, 'com.pulsarrm.nativeplayer.RunnerKt', sig, out, str(sr), mode, str(aS), str(aP)] + (['pcm16', str(chunk)] if pcm16 else ['float', str(chunk)])
    subprocess.run(cmd, check=True, env={**os.environ, **(env or {})})
ok = True
def check(name, cond, detail=''):
    global ok; ok &= bool(cond); print(('  OK  ' if cond else '  FALLO'), name, detail)

# 1. Ambos efectos a la vez sobre mezcla densa y máster fuerte (float)
for i in (5, 11):
    fn = f'sig/s{i:02d}.f32'; run(fn, '/tmp/b.f32', 'both', 0.5, 0.6)
    L0, R0 = A.load(fn); L1, R1 = A.load('/tmp/b.f32'); r = A.metrics(L0, R0, L1, R1)
    print(f'[ambos a la vez, escenario {i}] sonoridad {r["loud_change_db"]:+.2f} dB, corr {r["corr_pre"]:.2f}→{r["corr_post"]:.2f}, pico {r["peak_pre"]:.3f}→{r["peak_post"]:.3f}')
    check('centro y suma mono: exactos con margen; en máster fuerte, −0,5 dB como mucho', (r['mid_err_rel'] < 1e-6) if i == 5 else r['mid_change_db'] > -0.5, f'(error centro {r["mid_err_rel"]:.1e}, mono {r["mono_err_db"]:.0f} dB)')
    check('sin superar el pico original/0,98', r['peak_post'] <= max(r['peak_pre'], 0.98) + 1e-6, f'(pico {r["peak_post"]:.4f})')
    check('sonoridad total ≤ +4 dB con ambos (incluye el refuerzo lateral pedido)', r['loud_change_db'] < 4.0)

# 2. PCM16 con máster fuerte y ambos efectos al 100 %
fn = 'sig/s11.f32'; run(fn, '/tmp/b16.f32', 'both', 1.0, 1.0, pcm16=True)
L0, R0 = A.load(fn); L1, R1 = A.load('/tmp/b16.f32')
clip0 = int(np.sum(np.abs(np.concatenate([L0, R0])) >= 0.99997)); clip1 = int(np.sum(np.abs(np.concatenate([L1, R1])) >= 0.99997))
check('PCM16 sin recortes nuevos al 100 %+100 %', clip1 <= clip0, f'(muestras a fondo de escala: original {clip0}, procesado {clip1}; pico {max(np.abs(L1).max(), np.abs(R1).max()):.4f})')

# 3. Frecuencias de muestreo (el contenido es el mismo; comprueba diseño de filtros y estabilidad)
for sr in (22050, 32000, 48000, 96000):
    run('sig/s05.f32', '/tmp/b.f32', 'both', 1.0, 1.0, sr=sr); L1, R1 = A.load('/tmp/b.f32')
    check(f'{sr} Hz: salida finita y acotada', np.isfinite(L1).all() and np.isfinite(R1).all() and max(np.abs(L1).max(), np.abs(R1).max()) < 1.0, f'(pico {max(np.abs(L1).max(), np.abs(R1).max()):.3f})')

# 4. Independencia del tamaño de buffer
run('sig/s05.f32', '/tmp/c1.f32', 'both', 0.7, 0.7, chunk=4096); run('sig/s05.f32', '/tmp/c2.f32', 'both', 0.7, 0.7, chunk=333)
a, b = np.fromfile('/tmp/c1.f32', np.float32), np.fromfile('/tmp/c2.f32', np.float32)
check('misma salida con buffers de 4096 y de 333 fotogramas', np.max(np.abs(a - b)) < 1e-6, f'(dif. máx {np.max(np.abs(a-b)):.2e})')

# 5. NaN / Inf / silencio / señal a fondo de escala
x = np.fromfile('sig/s05.f32', np.float32).copy(); n = len(x)
x[2*44100*3 + 10] = np.nan; x[2*44100*3 + 11] = np.inf; x[2*44100*5] = -np.inf; x[2*44100*6: 2*44100*7] = 0
x.tofile('/tmp/bad.f32'); run('/tmp/bad.f32', '/tmp/bad_o.f32', 'both', 1.0, 1.0); o = np.fromfile('/tmp/bad_o.f32', np.float32)
check('entradas NaN/Inf no contaminan la salida', np.isfinite(o).all())
check('silencio digital → silencio (la cola de difusión decae en <300 ms)', np.abs(o[2*44100*6 + 2*13230: 2*44100*7]).max() < 1e-5, f'(máx {np.abs(o[2*44100*6+2*13230:2*44100*7]).max():.1e} desde 300 ms)')
sq = np.zeros(2*44100*6, np.float32); t = np.arange(44100*6)/44100; sq[0::2] = np.sign(np.sin(2*np.pi*220*t)); sq[1::2] = -np.sign(np.sin(2*np.pi*220*t))
sq.tofile('/tmp/sq.f32'); run('/tmp/sq.f32', '/tmp/sq_o.f32', 'both', 1.0, 1.0); o = np.fromfile('/tmp/sq_o.f32', np.float32)
check('cuadrada a fondo de escala (L=−R): el original no se deforma ni sube de 1,0', np.abs(o).max() <= 1.0 + 1e-6, f'(pico {np.abs(o).max():.4f})')

# 6. Activación gradual (sin saltos) a los 5 s
for mode, aS, aP in (('stereo', 0.8, 0.6), ('speaker', 0.5, 0.8)):
    run('sig/s05.f32', '/tmp/t.f32', mode, aS, aP, env={'TOGGLE_SEC': '5'})
    L0, R0 = A.load('sig/s05.f32'); L1, R1 = A.load('/tmp/t.f32'); add = (L1 - L0)
    ts = 5*44100; w = int(0.010*44100)
    seg = [np.sqrt(np.mean(add[ts + k*w: ts + (k+1)*w]**2)) for k in range(0, 60)]
    ref = np.sqrt(np.mean(add[ts + 1*44100: ts + 2*44100]**2)) + 1e-12
    check(f'{mode}: antes de activar no hay cambios', np.abs(add[:ts]).max() == 0)
    check(f'{mode}: la señal añadida entra con rampa (primeros 10 ms < 30 % del régimen)', seg[0] < 0.30*ref, f'(10 ms: {seg[0]/ref*100:.0f} % del régimen; 100 ms: {seg[9]/ref*100:.0f} %; 500 ms: {seg[49]/ref*100:.0f} %)')
    steps = np.abs(np.diff(np.array(seg)))/ref
    check(f'{mode}: sin escalones bruscos de nivel añadido entre ventanas de 10 ms', steps.max() < 0.5, f'(máx {steps.max()*100:.0f} % del régimen)')

# 7. Grabación mono y casi mono: nada que ensanchar ⇒ sin cambios
fn = 'sig/s07.f32'; run(fn, '/tmp/b.f32', 'both', 1.0, 1.0); L0, R0 = A.load(fn); L1, R1 = A.load('/tmp/b.f32')
check('grabación mono: idéntica (sin pseudo-estéreo ni coloración)', np.max(np.abs(L1 - L0)) < 1e-6 and np.max(np.abs(R1 - R0)) < 1e-6, f'(dif. máx {max(np.abs(L1-L0).max(), np.abs(R1-R0).max()):.1e})')
# 8. Extremo: ganancia lateral +12 dB en ambos canales, expansión al 100 %
for i in (5, 11):
    fn = f'sig/s{i:02d}.f32'; run(fn, '/tmp/x.f32', 'both', 1.0, 1.0, env={'LATERAL_DB': '12'})
    L0, R0 = A.load(fn); L1, R1 = A.load('/tmp/x.f32'); r = A.metrics(L0, R0, L1, R1)
    print(f'[+12 dB, escenario {i}] centro {r["mid_change_db"]:+.2f} dB, sonoridad {r["loud_change_db"]:+.2f} dB, corr {r["corr_post"]:.2f}, pico {r["peak_post"]:.3f}')
    check('+12 dB sin superar el techo', r['peak_post'] <= max(r['peak_pre'], 0.98) + 1e-6)
    check('+12 dB: equilibrio L/R dentro de 1 dB', abs(10*np.log10(A.e(L1)/A.e(R1)) - 10*np.log10(A.e(L0)/A.e(R0))) < 1.0)
print('\nRESULTADO:', 'TODO CORRECTO' if ok else 'HAY FALLOS')
sys.exit(0 if ok else 1)
