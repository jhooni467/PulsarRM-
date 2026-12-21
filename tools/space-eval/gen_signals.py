"""Genera las mezclas sintéticas (PCM float32 estéreo intercalado, 44,1 kHz) y sus stems para el análisis."""
import numpy as np, sys, os
import synth
from synth import *

OUT = 'sig'; os.makedirs(OUT, exist_ok=True)
DUR = 14.0

def stereo_reverb(x, seed, rt=0.9, wet=1.0):
    """Cola de reverberación estéreo sintética: ruido decorrelado con decaimiento exponencial, distinto en L y R."""
    rng = np.random.default_rng(seed); n = int(rt*SR)
    t = np.arange(n)/SR
    irL = rng.standard_normal(n)*np.exp(-6.9*t/rt); irR = rng.standard_normal(n)*np.exp(-6.9*t/rt)
    irL = lp(irL, 6000); irR = lp(irR, 6000); irL[:int(0.012*SR)] = 0; irR[:int(0.017*SR)] = 0
    from scipy.signal import fftconvolve
    yl = fftconvolve(x, irL)[:len(x)]; yr = fftconvolve(x, irR)[:len(x)]
    return yl*wet, yr*wet

def build():
    S = make_stems(DUR); sc = build_scenarios(DUR)
    def pn(x, p, g): l, r = pan(norm(x, g), p); return (l, r)
    # 9. Voz centrada + reverberación estéreo (ambiente)
    lead = S['lead']; rl, rr = stereo_reverb(lead, 5)
    d = {'lead': pn(lead, 0, .10), 'reverb': (norm(rl, .035), norm(rr, .035)), 'gtrL': pn(S['gtrL'], -.6, .04), 'gtrR': pn(S['gtrR'], .6, .04),
         'kick': pn(S['kick'], 0, .10), 'snare': pn(S['snare'], 0, .07), 'bass': pn(S['bass'], 0, .10)}
    sc['9 voz + reverberación estéreo'] = d
    # 10. Instrumental: batería + sintetizadores + efectos (sin voz)
    arp = pluck_arp = strum(DUR, [(0.0, [220, 330, 440, 554]), (3.5, [196, 294, 392, 494]), (7.0, [220, 330, 440, 554]), (10.5, [175, 262, 349, 440])], 4, 51, 1.6)
    d = {'pad': (norm(S['pad'][0], .06), norm(S['pad'][1], .06)), 'arpL': pn(arp, -.5, .05), 'arpR': pn(np.roll(arp, int(0.18*SR)), .5, .05),
         'hat': (norm(S['hat'][0], .03), norm(S['hat'][1], .03)), 'crash': (norm(S['crash'][0], .035), norm(S['crash'][1], .035)),
         'kick': pn(S['kick'], 0, .12), 'snare': pn(S['snare'], 0, .08), 'bass': pn(S['bass'], 0, .12)}
    sc['10 instrumental (batería, sintetizadores, efectos)'] = d
    # 11. Mezcla densa masterizada fuerte (picos cerca de 0 dBFS)
    dd = dict(sc['6 mezcla muy densa'])
    L = sum(v[0] for v in dd.values()); R = sum(v[1] for v in dd.values())
    g = 0.985/max(np.abs(L).max(), np.abs(R).max())
    sc['11 mezcla densa masterizada fuerte'] = {k: (v[0]*g, v[1]*g) for k, v in dd.items()}
    return sc

if __name__ == '__main__':
    sc = build(); names = []
    for i, (name, d) in enumerate(sc.items()):
        L = sum(v[0] for v in d.values()); R = sum(v[1] for v in d.values())
        # nivel de trabajo realista: pico ≈ 0,5 salvo la masterizada fuerte
        pk = max(np.abs(L).max(), np.abs(R).max())
        if not name.startswith('11'):
            g = 0.55/pk; L = L*g; R = R*g; d = {k: (v[0]*g, v[1]*g) for k, v in d.items()}
        fn = f'{OUT}/s{i:02d}'
        inter = np.empty(2*len(L), np.float32); inter[0::2] = L; inter[1::2] = R
        inter.tofile(fn + '.f32')
        np.savez(fn + '_stems.npz', **{k + '__L': v[0] for k, v in d.items()}, **{k + '__R': v[1] for k, v in d.items()})
        names.append(name); print(fn, name, 'pico', round(float(np.abs(inter).max()), 3))
    open(f'{OUT}/names.txt', 'w').write('\n'.join(names))
