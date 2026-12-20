import numpy as np, synth, harness as H, time
sc = synth.build_scenarios()
def prep(stems):
    L, R = synth.stereo(stems, 14.0); g = 0.9/max(np.abs(L).max(), np.abs(R).max())
    return L*g, R*g, {k: (v[0]*g, v[1]*g) for k, v in stems.items()}
print("== Reparto del refuerzo lateral por elemento (dB de energía lateral) — escenario 6 (denso) y 2 (armonías), intensidad 50 % ==")
for key in ('6 mezcla muy densa', '2 armonías vocales en estéreo', '5 muchos instrumentos laterales, poca voz'):
    L, R, st = prep(sc[key]); print(key)
    res = {a: H.run(a, L, R, 0.5, st)[2] for a in ('old', 'new3')}
    names = [k for k in st if k not in ('lead', 'kick', 'snare', 'bass')]
    print("   " + " ".join(f"{k:>7s}" for k in names)); 
    for a in ('old', 'new3'): print(f"{a:>4s}" + " ".join(f"{H.side_boost_db(st[k], res[a][k]):+7.2f}" for k in names))
print("\n== Suavidad (intensidad 100 %): variación máxima del refuerzo lateral entre ventanas de 100 ms, y tiempo de cálculo ==")
for key in ('2 armonías vocales en estéreo', '6 mezcla muy densa', '7 panorama muy marcado'):
    L, R, st = prep(sc[key])
    for a in ('old', 'new3'):
        t = time.time(); oL, oR, _, _ = H.run(a, L, R, 1.0); dt = time.time()-t
        w = int(0.1*H.SR); n = len(L)//w
        S0 = ((L-R)/2)[:n*w].reshape(n, w); S1 = ((oL-oR)/2)[:n*w].reshape(n, w)
        gdb = 10*np.log10((np.mean(S1**2, 1)+1e-18)/(np.mean(S0**2, 1)+1e-18)); d = np.abs(np.diff(gdb[5:]))
        kL, kR = H.knee(oL), H.knee(oR); nk = int(np.sum((np.abs(oL) > 0.95) | (np.abs(oR) > 0.95)))
        print(f"{key:44s} {a:5s} refuerzo medio {gdb[5:].mean():+5.2f} dB, máx. salto/100 ms {d.max():4.2f} dB, p95 {np.percentile(d,95):4.2f}, muestras > 0,95: {nk:6d}, CPU {dt/(len(L)/H.SR)*1000:5.1f} ms/s (C -O2)")
print("\n== Intensidad 100 %: RMS de la mezcla y compatibilidad mono (todas) ==")
for key, stems in sc.items():
    L, R, st = prep(stems); row = []
    for a in ('old', 'new3'):
        oL, oR, _, _ = H.run(a, L, R, 1.0); kL, kR = H.knee(oL), H.knee(oR)
        row.append((20*np.log10(H.rms(np.r_[kL, kR])/H.rms(np.r_[L, R])), np.max(np.abs((oL+oR)-(L+R)))))
    print(f"{key:44s} RMS old {row[0][1-1]:+5.2f} dB new {row[1][0]:+5.2f} dB | error mono old {row[0][1]:.0e} new {row[1][1]:.0e}")
