import numpy as np, sys
import synth, harness as H
sc = synth.build_scenarios()
AMOUNT = float(sys.argv[1]) if len(sys.argv) > 1 else 0.5
ALGS = sys.argv[2].split(',') if len(sys.argv) > 2 else ['old','new']
VOC = ['back1','back2','back3','back4']; INS = ['gtrL','gtrR','pad','hat','crash']
def group(stems, names):
    ks = [k for k in names if k in stems]; return ks
def agg_boost(stem_in, stem_out, names):
    # energía lateral total del grupo, antes y después
    s0 = sum(np.mean(((stem_in[k][0]-stem_in[k][1])/2)**2) for k in names); s1 = sum(np.mean(((stem_out[k][0]-stem_out[k][1])/2)**2) for k in names)
    return 10*np.log10((s1+1e-18)/(s0+1e-18)) if s0 > 1e-12 else float('nan')
print(f"Intensidad {AMOUNT:.0%}  (antes → ACTUAL | NUEVO).  Valores en dB; lados = energía lateral (L−R) por elemento tras el procesado, medida con los mismos parámetros adaptativos de la mezcla.\n")
hdr = f"{'escenario':44s} {'alg':5s} {'RMS mezcla':>10s} {'pico':>6s} {'mono L+R':>9s} {'coros':>7s} {'instr.':>7s} {'voz ppal M':>10s} {'voz ppal S':>10s} {'selectiv.':>9s} {'aff':>5s}"
print(hdr)
for name, stems in sc.items():
    L, R = H.synth.stereo(stems, 14.0)
    pk = max(np.abs(L).max(), np.abs(R).max()); g = 0.9/pk
    L, R = L*g, R*g; st = {k: (v[0]*g, v[1]*g) for k, v in stems.items()}
    for alg in ALGS:
        oL, oR, ost, tr = H.run(alg, L, R, AMOUNT, st, trace=(alg == 'new'))
        mono_err = np.max(np.abs((oL+oR)-(L+R)))
        vg = agg_boost(st, ost, group(st, VOC)); ig = agg_boost(st, ost, group(st, INS))
        lead_M = 20*np.log10(H.rms((ost['lead'][0]+ost['lead'][1])/2)/H.rms((st['lead'][0]+st['lead'][1])/2))
        lead_S = H.side_boost_db(st['lead'], ost['lead'])
        kL, kR = H.knee(oL), H.knee(oR)
        dr = 20*np.log10(H.rms(np.r_[kL, kR])/H.rms(np.r_[L, R])); dp_ = 20*np.log10(max(np.abs(kL).max(), np.abs(kR).max())/pk/g)
        sel = (vg - ig) if not (np.isnan(vg) or np.isnan(ig)) else float('nan')
        aff = f"{np.mean(tr[1::7][:len(L)//32]):.2f}" if alg == 'new' else '  -'
        print(f"{name:44s} {alg:5s} {dr:+10.2f} {dp_:+6.2f} {mono_err:9.1e} {vg:+7.2f} {ig:+7.2f} {lead_M:+10.3f} {lead_S:+10.2f} {sel:+9.2f} {aff:>5s}")
    print()
