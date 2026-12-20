import numpy as np, synth, harness as H, stft_proto as P, itertools
from depth_test import st as dst, L as dL, R as dR, pos_db
print(f"{'p':>3s} {'tau':>5s} {'N':>5s} | {'rev':>6s} {'keysP':>6s} {'gtrP':>6s} | rev-pts  RMS")
for p, tau, N in itertools.product((1.5, 3, 5), (0.08, 0.25), (2048, 4096)):
    P.N = N; P.HOP = N//4
    cfg = P.make_cfg(synth.SR, 0.5, p=p, tau=tau)
    oL, oR, o = P.process(dL, dR, cfg, dst)
    r, k, g = (H.side_boost_db(dst[x], o[x]) for x in ('rev', 'keysP', 'gtrP'))
    print(f"{p:3.1f} {tau:5.2f} {N:5d} | {r:+6.2f} {k:+6.2f} {g:+6.2f} | {r-max(k,g):+6.2f}  {20*np.log10(H.rms(np.r_[oL,oR])/H.rms(np.r_[dL,dR])):+.2f}")
