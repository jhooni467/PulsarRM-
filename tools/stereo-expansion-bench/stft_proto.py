"""Prototipo (numpy) del procesado espectral por bins: coherencia M/S por bin → ensanchar solo lo difuso."""
import numpy as np
N = 2048; HOP = 512
def make_cfg(sr, amount, p=1.5, tau=0.15, floor=0.0, cap_ratio=0.6):
    f = np.arange(N//2+1)*sr/N
    w = np.interp(f, [0, 150, 250, 400, 1000, 2500, 5000, 8000, 12000, sr/2], [0, 0, .5, .9, 1.0, 1.0, .85, .5, .35, .3])
    return dict(sr=sr, amount=amount, w=w, p=p, tau=tau, floor=floor, cap=cap_ratio)

def process(L, R, cfg, probes=None):
    sr = cfg['sr']; n = len(L); win = np.hanning(N+1)[:-1]; norm = np.sum(win**2)/HOP  # 1.5
    pad = N
    Lp = np.r_[np.zeros(pad), L, np.zeros(pad+N)]; Rp = np.r_[np.zeros(pad), R, np.zeros(pad+N)]
    probes = probes or {}
    P = {k: (np.r_[np.zeros(pad), v[0], np.zeros(pad+N)], np.r_[np.zeros(pad), v[1], np.zeros(pad+N)]) for k, v in probes.items()}
    width = 1 + cfg['amount']*1.6; base = width-1
    a_s = 1-np.exp(-HOP/(cfg['tau']*sr)); a_att = 1-np.exp(-HOP/(0.25*sr)); a_rel = 1-np.exp(-HOP/(0.12*sr))
    nb = N//2+1
    pmm = np.zeros(nb); pss = np.zeros(nb); pms = np.zeros(nb, complex); g = np.zeros(nb)
    out_s = np.zeros_like(Lp); out_probe = {k: np.zeros_like(Lp) for k in P}
    nfr = (len(Lp)-N)//HOP+1; gtrace = []
    aE = 1.0
    for t in range(nfr):
        i0 = t*HOP; seg = slice(i0, i0+N)
        Lf = np.fft.rfft(Lp[seg]*win); Rf = np.fft.rfft(Rp[seg]*win)
        M = (Lf+Rf)/2; S = (Lf-Rf)/2
        pmm += a_s*(np.abs(M)**2-pmm); pss += a_s*(np.abs(S)**2-pss); pms += a_s*(M*np.conj(S)-pms)
        coh2 = np.clip(np.abs(pms)**2/(pmm*pss+1e-18), 0, 1)
        diffuse = (1-coh2)**cfg['p']
        # guardián de anchura global (banda 150 Hz–10 kHz)
        sel = slice(7, int(10000/(sr/N)))
        ratio = pss[sel].sum()/(pmm[sel].sum()+1e-12); guard = np.clip(1-(ratio-0.35), 0.25, 1)
        tgt = base*cfg['w']*(cfg['floor']+(1-cfg['floor'])*diffuse)*guard
        capb = np.maximum(np.sqrt(cfg['cap']*pmm/(pss+1e-18))-1, 0)
        tgt = np.minimum(tgt, capb)
        # suavizado en frecuencia (1-2-1) y en tiempo (ataque/release)
        tgt = np.convolve(np.pad(tgt, 1, mode='edge'), [.25, .5, .25], 'valid')
        g += np.where(tgt > g, a_att, a_rel)*(tgt-g)
        # tope de energía global (como el actual)
        amount = cfg['amount']; allowed = 1.08+0.25*amount-1.0
        Sp = S*(1+g)
        Etot = np.sum(np.abs(M[sel])**2+np.abs(S[sel])**2); dE = np.sum(np.abs(Sp[sel])**2-np.abs(S[sel])**2)
        aT = 1.0 if dE <= allowed*Etot else float(np.clip(np.sqrt(allowed*Etot/(dE+1e-18)), 0, 1))
        aE += 0.4*(aT-aE)
        gain = 1+aE*g
        s_t = np.fft.irfft(S*gain, N)*win
        out_s[seg] += s_t
        for k, (pl, pr) in P.items():
            Sk = (np.fft.rfft(pl[seg]*win)-np.fft.rfft(pr[seg]*win))/2
            out_probe[k][seg] += np.fft.irfft(Sk*gain, N)*win
        gtrace.append(aE)
    S_out = out_s/norm
    # M retrasado igual que el procesado: la salida n corresponde a la entrada n (se compensa el relleno)
    M_in = (Lp+Rp)/2
    sl = slice(pad, pad+n)
    outL = (M_in+S_out)[sl]; outR = (M_in-S_out)[sl]
    po = {}
    for k, (pl, pr) in P.items():
        Mk = (pl+pr)/2; Sk = out_probe[k]/norm; po[k] = ((Mk+Sk)[sl], (Mk-Sk)[sl])
    return outL, outR, po
