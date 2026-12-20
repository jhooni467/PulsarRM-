import numpy as np, synth, harness as H
from scipy import signal as sg
SR = synth.SR; dur = 14.0
S = synth.make_stems(dur)
rng = np.random.default_rng(5)
def ir(n, rt=0.9, seed=0):
    r = np.random.default_rng(seed); t = np.arange(n)/SR; return r.standard_normal(n)*np.exp(-t*6.9/rt)
lead = S['lead']
rev = (sg.fftconvolve(lead, ir(int(0.9*SR), 0.9, 1))[:len(lead)], sg.fftconvolve(lead, ir(int(0.9*SR), 0.9, 2))[:len(lead)])
def pn(x, p, g): l, r = synth.pan(synth.norm(x, g), p); return (l, r)
keys = synth.pad(dur, [261.6, 329.6, 392], 77, 0.002)
st = {'lead': pn(lead, 0, .09), 'rev': (synth.norm(rev[0], .035), synth.norm(rev[1], .035)), 'keysP': pn(keys, -.5, .05),
      'gtrP': pn(S['gtrL'], .6, .05), 'kick': pn(S['kick'], 0, .10), 'snare': pn(S['snare'], 0, .07), 'bass': pn(S['bass'], 0, .10)}
L, R = synth.stereo(st, dur); g = 0.9/max(np.abs(L).max(), np.abs(R).max()); L, R = L*g, R*g; st = {k: (v[0]*g, v[1]*g) for k, v in st.items()}
def pos_db(a):  # posición lateral = |S|/|M| en dB
    M = (a[0]+a[1])/2; S_ = (a[0]-a[1])/2; return 20*np.log10(H.rms(S_)/H.rms(M))
print("Fuente puntual desplazada (keysP −0,5; gtrP +0,6) vs reverberación decorrelada (rev). Intensidad 50 %.")
print(f"{'alg':5s} {'rev lados':>10s} {'keysP lados':>12s} {'keysP pos.':>11s} {'gtrP lados':>11s} {'gtrP pos.':>10s} {'RMS mezcla':>11s}")
for alg in ('old', 'new3'):
    oL, oR, o, _ = H.run(alg, L, R, 0.5, st)
    rms_d = 20*np.log10(H.rms(np.r_[H.knee(oL), H.knee(oR)])/H.rms(np.r_[L, R]))
    print(f"{alg:5s} {H.side_boost_db(st['rev'], o['rev']):+10.2f} {H.side_boost_db(st['keysP'], o['keysP']):+12.2f} {pos_db(o['keysP'])-pos_db(st['keysP']):+11.2f} {H.side_boost_db(st['gtrP'], o['gtrP']):+11.2f} {pos_db(o['gtrP'])-pos_db(st['gtrP']):+10.2f} {rms_d:+11.2f}")
