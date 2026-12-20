import numpy as np, synth, harness as H, stft_proto as P
from depth_test import st as dst, L as dL, R as dR, pos_db
cfg = P.make_cfg(synth.SR, 0.5)
oL, oR, o = P.process(dL, dR, cfg, dst)
print("STFT por bins (intensidad 50%%): rev lados %+.2f | keysP lados %+.2f pos %+.2f | gtrP lados %+.2f pos %+.2f | mono err %.1e | RMS %+.2f" % (
    H.side_boost_db(dst['rev'], o['rev']), H.side_boost_db(dst['keysP'], o['keysP']), pos_db(o['keysP'])-pos_db(dst['keysP']),
    H.side_boost_db(dst['gtrP'], o['gtrP']), pos_db(o['gtrP'])-pos_db(dst['gtrP']), np.max(np.abs((oL+oR)-(dL+dR))),
    20*np.log10(H.rms(np.r_[oL, oR])/H.rms(np.r_[dL, dR]))))
