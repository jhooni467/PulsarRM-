import sys, numpy as np, analyze as A
cp, mode = sys.argv[1], sys.argv[2]; amts = sys.argv[3].split(','); only = sys.argv[4].split(',')
names = open('sig/names.txt').read().split('\n')
print(f"{'escenario':44} {'int':>4} {'lado dB(med)':>12} {'S/M post(med)':>13} {'corr':>10} {'sonor.dB':>8} {'pico':>11} {'gtrL ILD':>14}")
for i in only:
    i = int(i); fn = f'sig/s{i:02d}'
    for a in amts:
        out = f'/tmp/o.f32'
        A.run_kotlin(cp, fn+'.f32', out, mode, a if mode=='stereo' else 0.5, a if mode=='speaker' else 0.6)
        L0,R0 = A.load(fn+'.f32'); L1,R1 = A.load(out); r = A.metrics(L0,R0,L1,R1,np.load(fn+'_stems.npz'))
        g = r['stems'].get('gtrL'); gs = f"{g[0]:+.1f}→{g[1]:+.1f}" if g else '-'
        print(f"{names[i][:44]:44} {float(a)*100:4.0f} {np.mean(r['side_gain_band'][:5]):12.1f} {np.mean(r['SM_post_band'][:5]):13.1f} {r['corr_pre']:.2f}→{r['corr_post']:.2f} {r['loud_change_db']:8.2f} {r['peak_pre']:.2f}→{r['peak_post']:.2f} {gs:>14}")
