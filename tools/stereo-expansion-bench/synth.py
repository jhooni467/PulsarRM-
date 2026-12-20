import numpy as np
from scipy import signal as sg
SR = 44100

def t_axis(dur): return np.arange(int(dur*SR))/SR
def pan(x, p):  # p en [-1,1], ley de potencia constante
    th = (p+1)*np.pi/4; return np.cos(th)*x, np.sin(th)*x
def bpf(x, fc, q):
    w0 = 2*np.pi*fc/SR; al = np.sin(w0)/(2*q); c = np.cos(w0)
    return sg.lfilter([al, 0, -al], [1+al, -2*c, 1-al], x)
def lp(x, fc, order=2): b, a = sg.butter(order, fc/(SR/2)); return sg.lfilter(b, a, x)
def hp(x, fc, order=2): b, a = sg.butter(order, fc/(SR/2), 'high'); return sg.lfilter(b, a, x)
def env_events(dur, events, att=0.03, rel=0.09):
    """events: lista de (inicio, duración) → envolvente silábica suave."""
    n = int(dur*SR); e = np.zeros(n)
    for s, d in events:
        i0, i1 = int(s*SR), min(int((s+d)*SR), n)
        if i1 <= i0: continue
        e[i0:i1] = 1
    k = int(att*SR); r = int(rel*SR)
    e = np.convolve(e, np.ones(k)/k, 'same')
    e = sg.lfilter([1-np.exp(-1/(rel*SR))], [1, -np.exp(-1/(rel*SR))], e)
    return e

VOWELS = {'a': (650, 1100, 2500), 'i': (350, 2000, 2800), 'o': (450, 800, 2500), 'e': (500, 1700, 2500)}
def voice(dur, notes, events, vowel='a', vib_phase=0.0, jitter_seed=0, breath=0.02):
    """notes: lista de (inicio, f0). Voz armónica con formantes, vibrato y envolvente silábica."""
    rng = np.random.default_rng(jitter_seed); n = int(dur*SR); t = t_axis(dur)
    f0 = np.zeros(n)
    for i, (s, f) in enumerate(notes):
        e = notes[i+1][0] if i+1 < len(notes) else dur
        f0[int(s*SR):int(e*SR)] = f
    f0 = lp(f0, 8, 1) * (1 + 0.004*np.sin(2*np.pi*5.5*t + vib_phase) + 0.0015*lp(rng.standard_normal(n), 3, 1)*8)
    ph = 2*np.pi*np.cumsum(f0)/SR; x = np.zeros(n)
    kmax = int(5000/ max(f0[f0 > 0].min(), 80))
    for k in range(1, kmax+1):
        x += np.sin(k*ph + rng.uniform(0, 6.28))*k**-1.1*(k*f0 < 5500)
    f1, f2, f3 = VOWELS[vowel]
    y = 0.25*x + bpf(x, f1, 5) + 0.8*bpf(x, f2, 7) + 0.5*bpf(x, f3, 9)
    y += breath*hp(rng.standard_normal(n), 3000)*np.abs(x)/ (np.abs(x).max()+1e-9)
    return y*env_events(dur, events)

def pluck(freq, dur, rng, decay=0.996):
    N = int(SR/freq); n = int(dur*SR)
    x = np.zeros(n); x[:N] = rng.uniform(-1, 1, N)
    a = np.zeros(N+2); a[0] = 1; a[N] = -0.5*decay; a[N+1] = -0.5*decay
    y = sg.lfilter([1.0], a, x)
    return y
def strum(dur, chords, rate=2, seed=0, tone=1.0):
    rng = np.random.default_rng(seed); n = int(dur*SR); out = np.zeros(n)
    for ci, (cs, notes) in enumerate(chords):
        ce = chords[ci+1][0] if ci+1 < len(chords) else dur
        tt = cs
        while tt < ce - 0.2:
            for j, f in enumerate(notes):
                s = int((tt + j*0.012)*SR); y = pluck(f*(1+rng.normal(0, 0.0007)), 0.9, rng)
                m = min(len(y), n-s)
                if m > 0: out[s:s+m] += y[:m]*(0.8+0.2*rng.random())
            tt += 1/rate
    return lp(out, 4500*tone)
def pad(dur, chord, seed=0, detune=0.004):
    rng = np.random.default_rng(seed); t = t_axis(dur); out = np.zeros_like(t)
    for f in chord:
        for d in (-detune, 0, detune):
            out += sg.sawtooth(2*np.pi*f*(1+d*(1+0.2*rng.standard_normal()))*t + rng.uniform(0, 6.28))*0.25
    return lp(out, 2600)*(0.5+0.5*np.sin(2*np.pi*0.15*t + seed))
def noise_hits(dur, times, seed, fc=7000, decay=0.04, fhigh=True):
    rng = np.random.default_rng(seed); n = int(dur*SR); x = rng.standard_normal(n)
    e = np.zeros(n)
    for s in times: e[int(s*SR):int(s*SR)+1] = 1
    e = sg.lfilter([1], [1, -np.exp(-1/(decay*SR))], e)
    return (hp(x, fc, 3) if fhigh else bpf(x, fc, 1.2))*e
def kick(dur, times):
    n = int(dur*SR); out = np.zeros(n); tt = np.arange(int(0.25*SR))/SR
    k = np.sin(2*np.pi*(50*tt + 70*(1-np.exp(-tt*30))/30*0 + 100*(1-np.exp(-tt*25))/25))*np.exp(-tt*14)
    for s in times:
        i = int(s*SR); m = min(len(k), n-i)
        if m > 0: out[i:i+m] += k[:m]
    return out
def snare(dur, times, seed=1):
    rng = np.random.default_rng(seed); n = int(dur*SR); out = np.zeros(n); tt = np.arange(int(0.2*SR))/SR
    s = (bpf(rng.standard_normal(len(tt)), 1800, 0.8)*0.8 + np.sin(2*np.pi*190*tt)*0.5)*np.exp(-tt*22)
    for st in times:
        i = int(st*SR); m = min(len(s), n-i)
        if m > 0: out[i:i+m] += s[:m]
    return out
def bass(dur, notes):
    n = int(dur*SR); t = t_axis(dur); out = np.zeros(n)
    for i, (s, f) in enumerate(notes):
        e = notes[i+1][0] if i+1 < len(notes) else dur
        i0, i1 = int(s*SR), int(e*SR); out[i0:i1] = sg.sawtooth(2*np.pi*f*t[i0:i1])*np.exp(-(t[i0:i1]-s)*2.0)
    return lp(out, 450)

# --------------------------------------------------------------------------------------------------------------
def make_stems(dur=14.0, seed=3):
    rng = np.random.default_rng(seed); st = {}
    # rítmica silábica común (la voz principal y los coros cantan las mismas sílabas, con ligeras diferencias)
    lead_ev = []; tcur = 0.4
    while tcur < dur-0.8:
        d = rng.choice([0.22, 0.30, 0.45, 0.70]); lead_ev.append((tcur, d*0.92)); tcur += d + rng.choice([0.05, 0.10, 0.25])
    notes = [(0.0, 220), (1.7, 247), (3.3, 261.6), (5.0, 247), (6.8, 220), (8.5, 196), (10.2, 220), (12.0, 261.6)]
    st['lead'] = voice(dur, notes, lead_ev, 'a', 0.0, 1)
    def back(ratio, vowel, ph, sd, delay):
        ev = [(s+delay+rng.normal(0, 0.012), d) for s, d in lead_ev]
        return voice(dur, [(s, f*ratio) for s, f in notes], ev, vowel, ph, sd)
    st['back1'] = back(1.2599, 'o', 1.0, 11, 0.015)
    st['back2'] = back(1.4983, 'e', 2.0, 12, 0.025)
    st['back3'] = back(0.7937, 'i', 3.0, 13, 0.010)
    st['back4'] = back(1.8877, 'o', 4.0, 14, 0.020)
    chords = [(0.0, [110, 164.8, 220, 277.2, 329.6]), (3.5, [87.3, 130.8, 174.6, 220, 261.6]), (7.0, [98, 146.8, 196, 247, 293.7]), (10.5, [110, 164.8, 220, 277.2, 329.6])]
    st['gtrL'] = strum(dur, chords, 2, 21); st['gtrR'] = strum(dur, chords, 2, 22)
    st['pad'] = [pad(dur, [220, 277.2, 329.6, 440], 31), pad(dur, [220, 277.2, 329.6, 440], 32)]
    beat = 0.5; times8 = np.arange(0, dur-0.2, beat/2)
    st['hat'] = [noise_hits(dur, times8, 41), noise_hits(dur, times8, 42)]
    st['crash'] = [noise_hits(dur, [0.0, 7.0], 43, 5000, 0.8), noise_hits(dur, [0.0, 7.0], 44, 5000, 0.8)]
    st['kick'] = kick(dur, np.arange(0, dur-0.3, beat*2)); st['snare'] = snare(dur, np.arange(beat, dur-0.3, beat*2))
    st['bass'] = bass(dur, [(0, 55), (3.5, 43.65), (7, 49), (10.5, 55)])
    return st

def norm(x, rms): return x/ (np.sqrt(np.mean(x**2))+1e-12)*rms
def stereo(stems_spec, dur):
    """stems_spec: dict nombre -> (L, R) ya con panorama y nivel (lineal)."""
    L = sum(v[0] for v in stems_spec.values()); R = sum(v[1] for v in stems_spec.values()); return L, R

def build_scenarios(dur=14.0):
    S = make_stems(dur); sc = {}
    def pn(x, p, g): l, r = pan(norm(x, g), p); return (l, r)
    def wide(pair, g): return (norm(pair[0], g), norm(pair[1], g))
    base_rhythm = lambda: {'kick': pn(S['kick'], 0, .10), 'snare': pn(S['snare'], 0, .07), 'bass': pn(S['bass'], 0, .10)}
    # 1. voz principal marcada y coros suaves (coros abiertos y suaves)
    d = {'lead': pn(S['lead'], 0, .10), 'back1': pn(S['back1'], -.55, .022), 'back2': pn(S['back2'], .55, .022), 'gtrL': pn(S['gtrL'], -.7, .035), 'gtrR': pn(S['gtrR'], .7, .035), **base_rhythm()}
    sc['1 voz principal + coros suaves'] = d
    # 2. armonías distribuidas en estéreo
    d = {'lead': pn(S['lead'], 0, .09), 'back1': pn(S['back1'], -.8, .05), 'back2': pn(S['back2'], .8, .05), 'back3': pn(S['back3'], -.4, .04), 'back4': pn(S['back4'], .4, .04), 'gtrL': pn(S['gtrL'], -.7, .03), 'gtrR': pn(S['gtrR'], .7, .03), **base_rhythm()}
    sc['2 armonías vocales en estéreo'] = d
    # 3. varias voces simultáneas (todas con nivel parecido)
    d = {'lead': pn(S['lead'], 0, .07), 'back1': pn(S['back1'], -.6, .06), 'back2': pn(S['back2'], .6, .06), 'back3': pn(S['back3'], -.2, .06), 'back4': pn(S['back4'], .2, .06), 'pad': (norm(S['pad'][0], .03), norm(S['pad'][1], .03)), **base_rhythm()}
    sc['3 varias voces simultáneas'] = d
    # 4. voces secundarias mezcladas en el centro
    d = {'lead': pn(S['lead'], 0, .09), 'back1': pn(S['back1'], 0, .05), 'back2': pn(S['back2'], 0, .05), 'back3': pn(S['back3'], 0, .04), 'gtrL': pn(S['gtrL'], -.7, .035), 'gtrR': pn(S['gtrR'], .7, .035), **base_rhythm()}
    sc['4 coros mezclados en el centro'] = d
    # 5. muchos instrumentos laterales y poca voz
    d = {'lead': pn(S['lead'], 0, .06), 'gtrL': pn(S['gtrL'], -.9, .08), 'gtrR': pn(S['gtrR'], .9, .08), 'pad': (norm(S['pad'][0], .06), norm(S['pad'][1], .06)), 'hat': (norm(S['hat'][0], .03), norm(S['hat'][1], .03)), **base_rhythm()}
    sc['5 muchos instrumentos laterales, poca voz'] = d
    # 6. mezcla muy densa
    d = {'lead': pn(S['lead'], 0, .08), 'back1': pn(S['back1'], -.5, .04), 'back2': pn(S['back2'], .5, .04), 'back3': pn(S['back3'], -.3, .035), 'back4': pn(S['back4'], .3, .035),
         'gtrL': pn(S['gtrL'], -.8, .07), 'gtrR': pn(S['gtrR'], .8, .07), 'pad': (norm(S['pad'][0], .06), norm(S['pad'][1], .06)),
         'hat': (norm(S['hat'][0], .03), norm(S['hat'][1], .03)), 'crash': (norm(S['crash'][0], .03), norm(S['crash'][1], .03)), **base_rhythm()}
    sc['6 mezcla muy densa'] = d
    # 7. panoramización muy marcada (todo a los extremos, ping-pong)
    d = {'lead': pn(S['lead'], 0, .09), 'gtrL': pn(S['gtrL'], -1, .09), 'gtrR': pn(S['gtrR'], 1, .09), 'back1': pn(S['back1'], -1, .04), 'back2': pn(S['back2'], 1, .04),
         'hat': pn(S['hat'][0], 1, .03), 'crash': pn(S['crash'][0], -1, .03), **base_rhythm()}
    sc['7 panorama muy marcado'] = d
    # 8a. grabación mono; 8b. poca información lateral
    d = {'lead': pn(S['lead'], 0, .10), 'back1': pn(S['back1'], 0, .04), 'gtrL': pn(S['gtrL'], 0, .06), 'gtrR': pn(S['gtrR'], 0, .04), 'hat': pn(S['hat'][0], 0, .02), **base_rhythm()}
    sc['8a grabación mono'] = d
    d = {'lead': pn(S['lead'], 0, .10), 'back1': pn(S['back1'], -.12, .04), 'gtrL': pn(S['gtrL'], -.15, .06), 'gtrR': pn(S['gtrR'], .15, .06), 'pad': (norm(S['pad'][0], .03), norm(S['pad'][1], .03)), **base_rhythm()}
    d['pad'] = tuple(0.1*np.array(x) + 0.9*0.5*(d['pad'][0]+d['pad'][1]) for x in d['pad'])
    sc['8b poca información lateral'] = d
    return sc
