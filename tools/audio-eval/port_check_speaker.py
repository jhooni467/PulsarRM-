"""Transcripción literal de PhoneSpeakerProcessor.kt a Python, comparada con la referencia en C (speaker_core.h)."""
import math, os, subprocess, sys, tempfile
import numpy as np
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, os.path.join(HERE, '..', 'stereo-expansion-bench'))
import synth
SR = 44100
# La referencia en C se compila y se carga desde pipeline_eval (que ya hace el trabajo de gcc/ctypes).
import importlib.util
spec = importlib.util.spec_from_file_location('pipeline_eval_lib', os.path.join(HERE, 'pipeline_eval.py'))
src = open(os.path.join(HERE, 'pipeline_eval.py')).read().split("results = []")[0]
ns = {'__file__': os.path.join(HERE, 'pipeline_eval.py')}; exec(compile(src, 'pipeline_eval_head', 'exec'), ns)
spk = lambda x, a: ns['speaker'](x, a)
PI=math.pi
class BQ:
    def __init__(s): s.b0=1;s.b1=0;s.b2=0;s.a1=0;s.a2=0;s.z1=0.0;s.z2=0.0
    def process(s,x):
        y=s.b0*x+s.z1; s.z1=s.b1*x-s.a1*y+s.z2; s.z2=s.b2*x-s.a2*y; return y
    def lowPass(s,fc,q,sr):
        w=2*PI*fc/sr; al=math.sin(w)/(2*q); c=math.cos(w); a0=1+al
        s.b0=(1-c)/2/a0; s.b1=(1-c)/a0; s.b2=s.b0; s.a1=-2*c/a0; s.a2=(1-al)/a0
    def highPass(s,fc,q,sr):
        w=2*PI*fc/sr; al=math.sin(w)/(2*q); c=math.cos(w); a0=1+al
        s.b0=(1+c)/2/a0; s.b1=-(1+c)/a0; s.b2=s.b0; s.a1=-2*c/a0; s.a2=(1-al)/a0
    def bandPass(s,fc,q,sr):
        w=2*PI*fc/sr; al=math.sin(w)/(2*q); c=math.cos(w); a0=1+al
        s.b0=al/a0; s.b1=0; s.b2=-al/a0; s.a1=-2*c/a0; s.a2=(1-al)/a0
def co(t,sr): return 1-math.exp(-1/(t*sr))
def lin(d): return 10.0**(d/20.0)
class K:
    def __init__(s,sr):
        s.hi=sr>=32000
        for n in 'lp90 lp120 hp45 hpHarm lpHarm bpBody bpPresence bpHarsh hpSustain lpSustain hpMI hpMO'.split(): setattr(s,n,BQ())
        Q=0.7071
        s.lp90.lowPass(90,Q,sr); s.lp120.lowPass(120,Q,sr); s.hp45.highPass(45,Q,sr); s.hpHarm.highPass(120,Q,sr); s.lpHarm.lowPass(420,Q,sr)
        s.bpBody.bandPass(354,1.4,sr); s.bpPresence.bandPass(2300,1.1,sr)
        if s.hi: s.bpHarsh.bandPass(6700,1.7,sr); s.lpSustain.lowPass(7000,Q,sr)
        s.hpSustain.highPass(700,Q,sr); s.hpMI.highPass(150,Q,sr); s.hpMO.highPass(150,Q,sr)
        s.kI=co(.4,sr); s.kS=co(.7,sr); s.kL=co(.06,sr); s.kFU=co(.0015,sr); s.kFD=co(.025,sr); s.kSU=co(.02,sr); s.kSD=co(.15,sr)
        s.kDA=co(.012,sr); s.kDR=co(.30,sr); s.kC=co(.005,sr); s.kM=co(.8,sr); s.kAct=co(.05,sr); s.kBU=co(.005,sr); s.kBD=co(.05,sr)
        s.bassEnv=s.eBody=s.ePres=s.eHarsh=s.eIn=s.eOut=s.level=s.envFast=s.envSlow=0.0
        s.presDb=s.harshDb=0.0; s.sg=1.0; s.st=1.0; s.dg=1.0; s.dt=1.0; s.mk=1.0; s.mt=1.0; s.amount=0.0; s.wet=0.0; s.cc=0
    def process(s,mid,intensity,active):
        s.amount+=s.kI*(intensity-s.amount); s.wet+=s.kAct*((1.0 if active else 0.0)-s.wet)
        if (not active) and s.wet<1e-4: s.wet=0.0; return mid
        a=s.amount; m=mid
        sub=s.lp90.process(m); bass=s.hp45.process(s.lp120.process(m)); ab=abs(bass)
        s.bassEnv+=(s.kBU if ab>s.bassEnv else s.kBD)*(ab-s.bassEnv)
        n=bass/(s.bassEnv+2e-4); n=max(-4.0,min(4.0,n))
        harm=(0.6*math.tanh(2.2*n)+0.4*(abs(n)-0.64))*s.bassEnv
        hb=s.lpHarm.process(s.hpHarm.process(harm)); cut=1.0-lin(-3.0*a)
        d1=-cut*sub+1.6*a*hb
        body=s.bpBody.process(m); pres=s.bpPresence.process(m)
        s.eBody+=s.kS*(body*body-s.eBody); s.ePres+=s.kS*(pres*pres-s.ePres)
        d2=(lin(s.presDb)-1.0)*pres
        if s.hi:
            h=s.bpHarsh.process(m); s.eHarsh+=s.kS*(h*h-s.eHarsh); d2+=(lin(-s.harshDb)-1.0)*h
        d3=0.0
        if s.hi:
            band=s.lpSustain.process(s.hpSustain.process(m)); ax=abs(band)
            s.envFast+=(s.kFU if ax>s.envFast else s.kFD)*(ax-s.envFast); s.envSlow+=(s.kSU if ax>s.envSlow else s.kSD)*(ax-s.envSlow)
            s.sg+=s.kC*(s.st-s.sg); d3=(s.sg-1.0)*band
        sm=m+d1+d2+d3
        s.level+=s.kL*(sm*sm-s.level); s.dg+=(s.kDA if s.dt<s.dg else s.kDR)*(s.dt-s.dg); comp=sm*s.dg
        hi_=s.hpMI.process(m); ho=s.hpMO.process(comp); s.eIn+=s.kS*0.5*(hi_*hi_-s.eIn); s.eOut+=s.kS*0.5*(ho*ho-s.eOut)
        s.mk+=s.kM*(s.mt-s.mk); proc=comp*s.mk
        s.cc+=1
        if s.cc>=32: s.cc=0; s.targets(a)
        return m+s.wet*(proc-m)
    def targets(s,a):
        aud=1.0 if s.eBody>1e-8 else 0.0
        rp=10*math.log10((s.ePres+1e-12)/(s.eBody+1e-12)); rh=10*math.log10((s.eHarsh+1e-12)/(s.ePres+1e-12))
        harsh=min(max((rh+2.0)/5.0,0),1)*aud*(1.0 if s.hi else 0.0); need=min(max((-5.0-rp)/5.0,0),1)*aud
        s.presDb+=0.25*(3.5*a*need*(1-harsh)-s.presDb); s.harshDb+=0.25*(2.6*a*harsh-s.harshDb)
        tail=(s.envSlow-s.envFast)/(s.envSlow+1e-6); enough=1.0 if s.envSlow>3e-4 else 0.0
        s.st=1.0+0.9*a*min(max(2.2*tail,0),1)*enough
        L=10*math.log10(s.level+1e-12); R=1.0+0.4*a; over=L+20.0
        if over<-5: red=0.0
        elif over>5: red=over*(1-1/R)
        else: x=over+5; red=x*x/20.0*(1-1/R)
        s.dt=lin(-red)
        s.mt=min(max(math.sqrt(s.eIn/s.eOut)*lin(0.3*a),lin(-3)),lin(3)) if (s.eIn>1e-9 and s.eOut>1e-12) else 1.0
sc=synth.build_scenarios(); L,R=synth.stereo(sc['6 mezcla muy densa'],14.0); g=.9/max(abs(L).max(),abs(R).max()); m=((L+R)/2*g)[:3*SR]
ref=spk(m,0.7)
k=K(SR); k.amount=0.7; k.wet=1.0
out=np.array([k.process(float(x),0.7,True) for x in m])
print("máx. diferencia Python(Kotlin) vs C:", np.max(np.abs(out-ref)))
