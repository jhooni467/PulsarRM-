import ctypes, numpy as np, sys
import synth
lib = ctypes.CDLL('/home/claude/dsp/libexp.so')
dp = ctypes.POINTER(ctypes.c_double); dpp = ctypes.POINTER(dp)
SR = synth.SR
def _p(a): return a.ctypes.data_as(dp)
def knee(x, k=0.95):
    a = np.abs(x); over = a > k
    return np.where(over, np.sign(x)*(k + (1-k)*np.tanh((a-k)/(1-k))), x)

def run(kind, L, R, amount, probes=None, trace=False):
    n = len(L); L = np.ascontiguousarray(L, float); R = np.ascontiguousarray(R, float)
    oL = np.zeros(n); oR = np.zeros(n)
    names = list(probes) if probes else []
    pl = [np.ascontiguousarray(probes[k][0], float) for k in names]; pr = [np.ascontiguousarray(probes[k][1], float) for k in names]
    ol = [np.zeros(n) for _ in names]; orr = [np.zeros(n) for _ in names]
    PA = (dp*max(len(names),1))(*[_p(a) for a in pl]); PB = (dp*max(len(names),1))(*[_p(a) for a in pr])
    OA = (dp*max(len(names),1))(*[_p(a) for a in ol]); OB = (dp*max(len(names),1))(*[_p(a) for a in orr])
    tr = np.zeros(7*(n//32+2)) if trace else None
    if kind == 'old':
        lib.old_run_probe(_p(L), _p(R), ctypes.c_long(n), ctypes.c_double(SR), ctypes.c_double(amount), len(names), PA, PB, OA, OB, _p(oL), _p(oR))
    elif kind == 'new3':
        lib.new3_run(_p(L), _p(R), ctypes.c_long(n), ctypes.c_double(SR), ctypes.c_double(amount), len(names), PA, PB, OA, OB, _p(oL), _p(oR), _p(tr) if trace else None)
    elif kind == 'new2':
        lib.new2_run(_p(L), _p(R), ctypes.c_long(n), ctypes.c_double(SR), ctypes.c_double(amount), len(names), PA, PB, OA, OB, _p(oL), _p(oR))
    else:
        lib.new_run(_p(L), _p(R), ctypes.c_long(n), ctypes.c_double(SR), ctypes.c_double(amount), len(names), PA, PB, OA, OB, _p(oL), _p(oR), _p(tr) if trace else None)
    out = {k: (ol[i], orr[i]) for i, k in enumerate(names)}
    return oL, oR, out, tr

def db(x): return 20*np.log10(max(x, 1e-12))
def rms(x): return np.sqrt(np.mean(np.square(x)))
def side_boost_db(a, b):  # energía lateral procesada / original
    S0 = (a[0]-a[1])/2; S1 = (b[0]-b[1])/2
    return 10*np.log10((np.mean(S1**2)+1e-18)/(np.mean(S0**2)+1e-18))
