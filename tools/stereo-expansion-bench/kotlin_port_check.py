"""Transcripción literal de StereoExpander.kt a Python, comparada con el prototipo en C (new3_run)."""
import math, numpy as np, synth, harness as H
EDGES=[150,400,1000,2500,5000,10000]; W=[.55,1.0,1.1,.9,.5]
class Exp:
    def __init__(s, sr):
        s.sr=sr; B=5; s.b=0; s.fB0=[0]*B; s.fA1=[0]*B; s.fA2=[0]*B
        for b in range(B):
            lo,hi=EDGES[b],EDGES[b+1]
            if hi>=sr*.45: break
            c=math.sqrt(lo*hi); q=c/(hi-lo); w0=2*math.pi*c/sr; al=math.sin(w0)/(2*q); a0=1+al
            s.fB0[b]=al/a0; s.fA1[b]=-2*math.cos(w0)/a0; s.fA2[b]=(1-al)/a0; s.b=b+1
        s.st=1-math.exp(-1/(.30*sr)); s.at=1-math.exp(-1/(.25*sr)); s.re=1-math.exp(-1/(.12*sr)); s.sc=1-math.exp(-1/(.03*sr))
        z=lambda:[0.0]*5
        s.sZ1,s.sZ2,s.mZ1,s.mZ2,s.eM,s.eS,s.eMS,s.g,s.t=z(),z(),z(),z(),z(),z(),z(),z(),z()
        s.eMid=s.eSide=s.eSY=s.eY=0.0; s.gs=1.0; s.gst=1.0; s.cc=0
    def side(s, mid, side, width):
        extra=0.0
        for b in range(s.b):
            b0,a1,a2=s.fB0[b],s.fA1[b],s.fA2[b]
            sy=b0*side+s.sZ1[b]; s.sZ1[b]=-a1*sy+s.sZ2[b]; s.sZ2[b]=-b0*side-a2*sy
            my=b0*mid+s.mZ1[b]; s.mZ1[b]=-a1*my+s.mZ2[b]; s.mZ2[b]=-b0*mid-a2*my
            s.eM[b]+=s.st*(my*my-s.eM[b]); s.eS[b]+=s.st*(sy*sy-s.eS[b]); s.eMS[b]+=s.st*(my*sy-s.eMS[b]); extra+=s.g[b]*sy
        s.eMid+=s.st*(mid*mid-s.eMid); s.eSide+=s.st*(side*side-s.eSide); s.eSY+=s.st*(side*extra-s.eSY); s.eY+=s.st*(extra*extra-s.eY)
        s.cc+=1
        if s.cc>=32:
            s.cc=0; ew=width-1; am=min(max(ew/1.6,0),1); sS=sum(s.eS[:s.b]); sM=sum(s.eM[:s.b])
            guard=min(max(1-(sS/(sM+1e-9)-.35),.25),1)
            for b in range(s.b):
                rho2=min(max(s.eMS[b]**2/(s.eM[b]*s.eS[b]+1e-18),0),1); dif=.2+.8*(1-rho2)
                wanted=ew*W[b]*dif*guard; cap=max(math.sqrt(.6*s.eM[b]/(s.eS[b]+1e-18))-1,0); s.t[b]=min(wanted,cap)
            allowed=1.08+.25*am-1; s.gst=1.0
            if s.eY>1e-12:
                mx=(-s.eSY+math.sqrt(s.eSY**2+s.eY*allowed*(s.eMid+s.eSide)))/s.eY; s.gst=min(max(mx,0),1)
        for b in range(s.b): s.g[b]+=(s.at if s.t[b]>s.g[b] else s.re)*(s.t[b]-s.g[b])
        s.gs+=s.sc*(s.gst-s.gs)
        return side+s.gs*extra
sc=synth.build_scenarios(); st=sc['6 mezcla muy densa']; L,R=synth.stereo(st,14.0); g=.9/max(abs(L).max(),abs(R).max()); L,R=L*g,R*g
n=int(4*synth.SR); L,R=L[:n],R[:n]
cL,cR,_,_=H.run('new3',L,R,0.7)
e=Exp(synth.SR); w=1+0.7*1.6; pL=np.zeros(n); pR=np.zeros(n)
for i in range(n):
    m=(L[i]+R[i])*.5; s_=(L[i]-R[i])*.5; sn=e.side(m,s_,w); pL[i]=m+sn; pR[i]=m-sn
print("máx. diferencia Python(Kotlin) vs C:", np.max(np.abs(pL-cL)), np.max(np.abs(pR-cR)))
