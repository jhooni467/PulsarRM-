// ---- núcleo (espejo de PhoneSpeakerProcessor.kt) ----
int spk_mask=0xFF;
typedef struct {
  double sr;
  Bq lp90, lp120, hp45, hpH120, lpH420, bpB, bpP, bpH, hpS700, lpS7k, hpE1, hpE2;
  double envVb;                       // seguidor del bajo
  double eB, eP, eH;                  // energías lentas de las bandas de análisis
  double eIn, eOut;                   // energías >150 Hz de entrada y de salida (antes del makeup)
  double lvl;                         // nivel RMS para la dinámica
  double ef, es;                      // envolventes rápida y lenta (sustain)
  double gP, gPt, gH, gHt;            // ganancias dB presencia / recorte aspereza (suavizada, objetivo)
  double gs, gst;                     // ganancia sustain
  double gc, gct;                     // ganancia compresor
  double gm, gmt;                     // makeup
  double a, w;                        // intensidad y activación suavizadas
  long cnt;
  double kInt, kStat, kEnv, kA_ef, kR_ef, kA_es, kR_es, kLvl, kGA, kGR, kSm, kCtl, kMk, kVbA, kVbR, kAct;
} Spk;
static void spk_init(Spk*s,double sr){
  memset(s,0,sizeof(*s)); s->sr=sr;
  bq_lp(&s->lp90,90,0.7071,sr); bq_lp(&s->lp120,120,0.7071,sr); bq_hp(&s->hp45,45,0.7071,sr);
  bq_hp(&s->hpH120,120,0.7071,sr); bq_lp(&s->lpH420,420,0.7071,sr);
  bq_bp(&s->bpB,354,1.4,sr); bq_bp(&s->bpP,2300,1.1,sr); bq_bp(&s->bpH,6700,1.7,sr);
  bq_hp(&s->hpS700,700,0.7071,sr); bq_lp(&s->lpS7k,7000,0.7071,sr);
  bq_hp(&s->hpE1,150,0.7071,sr); bq_hp(&s->hpE2,150,0.7071,sr);
  s->gs=1; s->gst=1; s->gc=1; s->gct=1; s->gm=1; s->gmt=1;
  s->kStat=coef(0.7,sr); s->kLvl=coef(0.06,sr); s->kEnv=coef(0.03,sr);
  s->kA_ef=coef(0.0015,sr); s->kR_ef=coef(0.025,sr); s->kA_es=coef(0.02,sr); s->kR_es=coef(0.15,sr);
  s->kGA=coef(0.012,sr); s->kGR=coef(0.30,sr); s->kSm=coef(0.15,sr); s->kCtl=coef(0.005,sr);
  s->kMk=coef(0.8,sr); s->kInt=coef(0.4,sr); s->kAct=coef(0.05,sr); s->kVbA=coef(0.005,sr); s->kVbR=coef(0.05,sr);
}
#define SPK_CTL 32
static inline double db2lin(double d){return pow(10.0,d/20.0);}
static double spk_sample(Spk*s,double m,double aT,double wT){
  s->a += s->kInt*(aT-s->a);
  s->w += s->kAct*(wT-s->w);
  double a=s->a;
  // --- análisis y etapas ---
  double lp90=bq(&s->lp90,m);
  double bbLow=bq(&s->hp45,bq(&s->lp120,m));
  double bP=bq(&s->bpP,m), bH=bq(&s->bpH,m), bB=bq(&s->bpB,m);
  // 1) bajos: recorte de subgraves + armónicos
  double ab=fabs(bbLow); s->envVb += (ab>s->envVb?s->kVbA:s->kVbR)*(ab-s->envVb);
  double nrm=bbLow/(s->envVb+2e-4); if(nrm>4)nrm=4; if(nrm<-4)nrm=-4;
  double harm=(0.6*tanh(2.2*nrm)+0.4*(fabs(nrm)-0.64))*s->envVb;
  double hb=bq(&s->lpH420,bq(&s->hpH120,harm));
  double cSub=1.0-db2lin(-3.0*a);
  double d1=-cSub*lp90 + 1.6*a*hb;
  // 2) equilibrio tonal adaptativo
  s->eB+=s->kStat*(bB*bB-s->eB); s->eP+=s->kStat*(bP*bP-s->eP); s->eH+=s->kStat*(bH*bH-s->eH);
  double d2=(db2lin(s->gP)-1.0)*bP + (db2lin(-s->gH)-1.0)*bH;
  // 3) sustain (ambiente / detalle)
  double xb=bq(&s->lpS7k,bq(&s->hpS700,m)); double axb=fabs(xb);
  s->ef+=(axb>s->ef?s->kA_ef:s->kR_ef)*(axb-s->ef); s->es+=(axb>s->es?s->kA_es:s->kR_es)*(axb-s->es);
  s->gs+=s->kCtl*(s->gst-s->gs);
  double d3=(s->gs-1.0)*xb;
  if(!(spk_mask&1))d1=0; if(!(spk_mask&2))d2=0; if(!(spk_mask&4))d3=0;
  double z=m+d1+d2+d3;
  // 4) dinámica suave
  s->lvl+=s->kLvl*(z*z-s->lvl);
  s->gc+=((s->gct<s->gc)?s->kGA:s->kGR)*(s->gct-s->gc);
  double zc=z*((spk_mask&8)?s->gc:1.0);
  // 5) igualación de sonoridad (>150 Hz)
  double hi=bq(&s->hpE1,m), ho=bq(&s->hpE2,zc);
  s->eIn+=s->kStat*0.5*(hi*hi-s->eIn); s->eOut+=s->kStat*0.5*(ho*ho-s->eOut);
  s->gm+=s->kMk*(s->gmt-s->gm);
  double y=zc*((spk_mask&16)?s->gm:1.0);
  // --- control cada SPK_CTL muestras ---
  if(++s->cnt>=SPK_CTL){ s->cnt=0;
    double rP=10*log10((s->eP+1e-12)/(s->eB+1e-12)); double rH=10*log10((s->eH+1e-12)/(s->eP+1e-12));
    double ok=(s->eB>1e-8)?1.0:0.0;
    double harsh=clampd((rH+2.0)/5.0,0,1)*ok;
    double need=clampd((-5.0-rP)/5.0,0,1)*ok;
    s->gPt=3.5*a*need*(1.0-harsh); s->gHt=2.6*a*harsh;
    s->gP+=0.25*(s->gPt-s->gP); s->gH+=0.25*(s->gHt-s->gH);
    double d=(s->es-s->ef)/(s->es+1e-6); double on=(s->es>3e-4)?1.0:0.0;
    s->gst=1.0+0.9*a*clampd(2.2*d,0,1)*on;
    double Ldb=10*log10(s->lvl+1e-12), R=1.0+0.4*a, kw=10.0, thr=-20.0, over=Ldb-thr, red;
    if(over<-kw/2)red=0; else if(over>kw/2)red=over*(1-1/R); else red=(over+kw/2)*(over+kw/2)/(2*kw)*(1-1/R);
    s->gct=db2lin(-red);
    if(s->eIn>1e-9 && s->eOut>1e-12){ double g=sqrt(s->eIn/s->eOut)*db2lin(0.3*a); s->gmt=clampd(g,db2lin(-3.0),db2lin(3.0)); } else s->gmt=1.0;
    // se evita que el «makeup» sea mayor de lo que permite un eventual recorte (lo resuelve el limitador del mezclador)
  }
  return m+s->w*(y-m);
}
void spk_run(const double*in,double*out,long n,double sr,double intensity,const double*enable){
  Spk*s=(Spk*)malloc(sizeof(Spk)); spk_init(s,sr); s->a=intensity; s->w=enable?enable[0]:1.0;
  for(long i=0;i<n;i++){ double m=in[i]; out[i]=spk_sample(s,m,intensity,enable?enable[i]:1.0); }
  free(s);
}
