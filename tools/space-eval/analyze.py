import numpy as np, subprocess, sys, os, json
from scipy import signal as sg
SR = 44100
SKIP = int(2.0*SR)
BANDS = [(150, 400), (400, 1000), (1000, 2500), (2500, 5000), (5000, 10000), (10000, 16000)]
BNAMES = ['150-400', '0,4-1k', '1-2,5k', '2,5-5k', '5-10k', '10-16k']
ROOT = os.path.dirname(os.path.abspath(__file__))

def load(fn):
    x = np.fromfile(fn, np.float32).astype(np.float64); return x[0::2], x[1::2]
def bpf(x, lo, hi):
    sos = sg.butter(4, [lo/(SR/2), hi/(SR/2)], 'band', output='sos'); return sg.sosfilt(sos, x)
def e(x): return float(np.mean(x[SKIP:]**2)) + 1e-30
def db10(a, b): return 10*np.log10(a/b)

def run_kotlin(cp, sig, out, mode, aS, aP, pcm16=False):
    cmd = ['java', '-cp', cp, 'com.pulsarrm.nativeplayer.RunnerKt', sig, out, str(SR), mode, str(aS), str(aP)] + (['pcm16'] if pcm16 else [])
    subprocess.run(cmd, check=True)

def metrics(L0, R0, L1, R1, stems=None):
    M0, S0 = (L0+R0)/2, (L0-R0)/2; M1, S1 = (L1+R1)/2, (L1-R1)/2
    r = {}
    r['side_gain_band'] = [db10(e(bpf(S1, lo, hi)), e(bpf(S0, lo, hi))) for lo, hi in BANDS]
    r['SM_pre_band'] = [db10(e(bpf(S0, lo, hi)), e(bpf(M0, lo, hi))) for lo, hi in BANDS]
    r['SM_post_band'] = [db10(e(bpf(S1, lo, hi)), e(bpf(M1, lo, hi))) for lo, hi in BANDS]
    r['mid_change_db'] = db10(e(M1), e(M0))
    r['mid_err_rel'] = float(np.sqrt(np.mean((M1-M0)[SKIP:]**2)/np.mean(M0[SKIP:]**2)))
    r['loud_change_db'] = db10(e(L1)+e(R1), e(L0)+e(R0))
    r['loud_change_mid_band_db'] = db10(e(bpf(L1, 200, 8000))+e(bpf(R1, 200, 8000)), e(bpf(L0, 200, 8000))+e(bpf(R0, 200, 8000)))
    c = lambda a, b: float(np.mean(a[SKIP:]*b[SKIP:])/np.sqrt(e(a)*e(b)))
    r['corr_pre'] = c(L0, R0); r['corr_post'] = c(L1, R1)
    r['peak_pre'] = float(max(np.abs(L0).max(), np.abs(R0).max())); r['peak_post'] = float(max(np.abs(L1).max(), np.abs(R1).max()))
    r['over098'] = int(np.sum(np.abs(L1) > 0.9801) + np.sum(np.abs(R1) > 0.9801))
    r['mono_err_db'] = db10(float(np.mean(((L1+R1)-(L0+R0))[SKIP:]**2)) + 1e-30, e(L0+R0))
    if stems:
        sm = {}
        for k in {n.split('__')[0] for n in stems.files}:
            l, rr = stems[k+'__L'], stems[k+'__R']
            if e(l) + e(rr) < 1e-9: continue
            aL = np.dot(L1[SKIP:], l[SKIP:])/np.dot(l[SKIP:], l[SKIP:]); aR = np.dot(R1[SKIP:], rr[SKIP:])/np.dot(rr[SKIP:], rr[SKIP:])
            ild0 = 10*np.log10(e(l)/e(rr)); ild1 = 20*np.log10(max(abs(aL), 1e-9)) - 20*np.log10(max(abs(aR), 1e-9)) + ild0
            sm[k] = (ild0, ild1, 20*np.log10(max(abs(aL), 1e-9)), 20*np.log10(max(abs(aR), 1e-9)))
        r['stems'] = sm
    return r

def report(name, r, keys=('lead', 'gtrL', 'gtrR', 'hat', 'crash', 'pad', 'arpL', 'arpR', 'reverb', 'kick', 'bass')):
    print(f"  banda          " + ' '.join(f"{b:>8}" for b in BNAMES))
    print(f"  S/M antes  dB  " + ' '.join(f"{v:8.1f}" for v in r['SM_pre_band']))
    print(f"  S/M después dB " + ' '.join(f"{v:8.1f}" for v in r['SM_post_band']))
    print(f"  refuerzo lateral dB " + ' '.join(f"{v:+8.1f}" for v in r['side_gain_band']))
    print(f"  centro M: {r['mid_change_db']:+.2f} dB (error rel {r['mid_err_rel']:.3f}) | sonoridad total {r['loud_change_db']:+.2f} dB (200 Hz–8 kHz {r['loud_change_mid_band_db']:+.2f}) | "
          f"corr L/R {r['corr_pre']:.2f}→{r['corr_post']:.2f} | pico {r['peak_pre']:.3f}→{r['peak_post']:.3f} | >0,98: {r['over098']} | mono {r['mono_err_db']:.1f} dB")
    if 'stems' in r:
        parts = []
        for k in keys:
            if k in r['stems']:
                i0, i1, gl, gr = r['stems'][k]; parts.append(f"{k}: ILD {i0:+.1f}→{i1:+.1f} dB (nivel L {gl:+.1f}, R {gr:+.1f})")
        print('  ' + ' | '.join(parts))

if __name__ == '__main__':
    cp = sys.argv[1]; mode = sys.argv[2]; aS = sys.argv[3]; aP = sys.argv[4]
    names = open(f'{ROOT}/sig/names.txt').read().split('\n')
    only = sys.argv[5].split(',') if len(sys.argv) > 5 else None
    for i, nm in enumerate(names):
        if only and str(i) not in only: continue
        fn = f'{ROOT}/sig/s{i:02d}'; out = f'/tmp/out_{i:02d}.f32'
        run_kotlin(cp, fn + '.f32', out, mode, aS, aP)
        L0, R0 = load(fn + '.f32'); L1, R1 = load(out); st = np.load(fn + '_stems.npz')
        print(f"[{mode} st={aS} sp={aP}] {nm}"); report(nm, metrics(L0, R0, L1, R1, st))
