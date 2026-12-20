// Banco de pruebas en C: reproduce (1) el algoritmo ACTUAL de Expansión estéreo y (2) el NUEVO, con la misma
// estructura y constantes que la versión Kotlin. Sirve para medir con señales sintéticas antes de escribir Kotlin.
#include <math.h>
#include <string.h>
#include <stdlib.h>

typedef struct { double b0,b1,b2,a1,a2,z1,z2; } Bq;
static inline double bq(Bq *f, double x) {
    double y = f->b0 * x + f->z1;
    f->z1 = f->b1 * x - f->a1 * y + f->z2;
    f->z2 = f->b2 * x - f->a2 * y;
    return y;
}
static void bq_hp(Bq *f, double fc, double sr) {
    double w0 = 2*M_PI*fc/sr, al = sin(w0)/(2*0.70710678), c = cos(w0), a0 = 1+al;
    f->b0=(1+c)/2/a0; f->b1=-(1+c)/a0; f->b2=f->b0; f->a1=-2*c/a0; f->a2=(1-al)/a0; f->z1=f->z2=0;
}
static void bq_lp(Bq *f, double fc, double sr) {
    double w0 = 2*M_PI*fc/sr, al = sin(w0)/(2*0.70710678), c = cos(w0), a0 = 1+al;
    f->b0=(1-c)/2/a0; f->b1=(1-c)/a0; f->b2=f->b0; f->a1=-2*c/a0; f->a2=(1-al)/a0; f->z1=f->z2=0;
}
static void bq_bp(Bq *f, double fc, double q, double sr) { // RBJ, ganancia de pico 0 dB
    double w0 = 2*M_PI*fc/sr, al = sin(w0)/(2*q), c = cos(w0), a0 = 1+al;
    f->b0=al/a0; f->b1=0; f->b2=-al/a0; f->a1=-2*c/a0; f->a2=(1-al)/a0; f->z1=f->z2=0;
}
static inline double clampd(double x, double lo, double hi) { return x < lo ? lo : (x > hi ? hi : x); }

// ----------------------------------------------------------------------------------------------- ALGORITMO ACTUAL
#define MAX_EXTRA_WIDTH 1.6
void old_run(const double *inL, const double *inR, long n, double sr, double amount, double *outL, double *outR) {
    Bq hp, lp; bq_hp(&hp, 150, sr); bq_lp(&lp, 6000, sr);
    int lpOn = sr*0.45 > 6000;
    double coef = 1 - exp(-1/(0.25*sr));
    double eM=0,eS=0,eC=0,eX=0;
    double width = 1 + amount*MAX_EXTRA_WIDTH;
    for (long i = 0; i < n; i++) {
        double M = (inL[i]+inR[i])*0.5, S = (inL[i]-inR[i])*0.5;
        double h = bq(&hp, S), x = h;
        if (lpOn) { double l = bq(&lp, h); x = l + 0.7*(h-l); }
        eM += coef*(M*M-eM); eS += coef*(S*S-eS); eC += coef*(S*x-eC); eX += coef*(x*x-eX);
        double ratio = eS/(eM+1e-9);
        double guard = clampd(1-(ratio-0.35), 0.25, 1);
        double gain = (width-1)*guard;
        double am = clampd((width-1)/MAX_EXTRA_WIDTH, 0, 1);
        double allowed = 1.08 + 0.25*am - 1.0;
        if (eX > 1e-12) {
            double base = eM+eS;
            double maxGain = (-eC + sqrt(eC*eC + eX*allowed*base))/eX;
            if (gain > maxGain) gain = maxGain < 0 ? 0 : maxGain;
        }
        double Sn = S + gain*x;
        outL[i] = M + Sn; outR[i] = M - Sn;
    }
}

// ----------------------------------------------------------------------------------------------- ALGORITMO NUEVO
#define NB 5
static const double EDGES[NB+1] = {150, 400, 1000, 2500, 5000, 10000};
// Peso del refuerzo por banda cuando el contenido lateral NO parece vocal (inst) y cuando sí (voc).
static const double W_INST[NB] = {0.45, 0.50, 0.50, 0.50, 0.55};
static const double W_VOC [NB] = {0.70, 1.00, 1.15, 0.95, 0.55};
#define CTRL 32
#define STAT_TAU 0.30
#define ENV_TAU 0.015
#define COV_TAU 1.5
#define AFF_TAU 0.60
#define DIFF_FLOOR 0.20
#define CAP_RATIO 0.60
#define GAIN_ATTACK_TAU 0.25
#define GAIN_RELEASE_TAU 0.12
#define A_TAU 0.03
#define F_LO 0.40
#define F_SPAN 0.35
#define C_LO 0.15
#define C_SPAN 0.55

typedef struct {
    double sr; int nb; Bq bm[NB], bs[NB];
    double eM[NB], eS[NB], eMS[NB];
    double sk, ek, ck, mk, gca, gcr, ak, lk;
    double envS, envM, mS, mM, vS, vM, cov;
    double aff, g[NB], tgt[NB], a, aTgt;
    double eMid, eSide, eSY, eY;
    int ctrl;
} Exp;

static void exp_init(Exp *e, double sr) {
    memset(e, 0, sizeof(*e)); e->sr = sr; e->nb = 0;
    for (int b = 0; b < NB; b++) {
        if (EDGES[b+1] < sr*0.45) {
            double fc = sqrt(EDGES[b]*EDGES[b+1]), q = fc/(EDGES[b+1]-EDGES[b]);
            bq_bp(&e->bm[b], fc, q, sr); bq_bp(&e->bs[b], fc, q, sr); e->nb = b+1;
        }
    }
    e->sk = 1-exp(-1/(STAT_TAU*sr)); e->ek = 1-exp(-1/(ENV_TAU*sr)); e->ck = 1-exp(-1/(COV_TAU*sr));
    e->mk = e->ck; e->gca = 1-exp(-1/(GAIN_ATTACK_TAU*sr)); e->gcr = 1-exp(-1/(GAIN_RELEASE_TAU*sr));
    e->ak = 1-exp(-1/(A_TAU*sr)); e->lk = 1-exp(-(double)CTRL/(AFF_TAU*sr));
    e->a = 1; e->aTgt = 1; e->ctrl = 0;
}

// Una muestra estéreo. Devuelve S' (lado procesado). 'width' = 1 + intensidad*MAX_EXTRA_WIDTH.
// Si probe != NULL se procesa además un «stem» con los MISMOS parámetros (solo para medir).
typedef struct { Bq bs[NB]; } Probe;
static double exp_sample(Exp *e, double L, double R, double width, double amount, double *affOut) {
    double M = (L+R)*0.5, S = (L-R)*0.5;
    double sb[NB], mb[NB], Y = 0;
    for (int b = 0; b < e->nb; b++) {
        sb[b] = bq(&e->bs[b], S); mb[b] = bq(&e->bm[b], M);
        e->eM[b] += e->sk*(mb[b]*mb[b]-e->eM[b]);
        e->eS[b] += e->sk*(sb[b]*sb[b]-e->eS[b]);
        e->eMS[b] += e->sk*(mb[b]*sb[b]-e->eMS[b]);
        Y += e->g[b]*sb[b];
    }
    // envolventes de la zona vocal (400 Hz–2,5 kHz) del lado y del centro, y su covarianza lenta
    double vs = e->nb > 2 ? fabs(sb[1]+sb[2]) : 0, vm = e->nb > 2 ? fabs(mb[1]+mb[2]) : 0;
    e->envS += e->ek*(vs-e->envS); e->envM += e->ek*(vm-e->envM);
    e->mS += e->mk*(e->envS-e->mS); e->mM += e->mk*(e->envM-e->mM);
    double dS = e->envS-e->mS, dM = e->envM-e->mM;
    e->vS += e->ck*(dS*dS-e->vS); e->vM += e->ck*(dM*dM-e->vM); e->cov += e->ck*(dS*dM-e->cov);
    e->eMid += e->sk*(M*M-e->eMid); e->eSide += e->sk*(S*S-e->eSide);
    e->eSY += e->sk*(S*Y-e->eSY); e->eY += e->sk*(Y*Y-e->eY);

    if (++e->ctrl >= CTRL) {
        e->ctrl = 0;
        double base = width-1;
        double sumS = 0, sumM = 0;
        for (int b = 0; b < e->nb; b++) { sumS += e->eS[b]; sumM += e->eM[b]; }
        double ratio = sumS/(sumM+1e-9);
        double guard = clampd(1-(ratio-0.35), 0.25, 1);
        double F = e->nb > 2 ? (e->eS[1]+e->eS[2])/(sumS+1e-12) : 0;
        double C = e->cov/sqrt(e->vS*e->vM+1e-18);
        double affRaw = clampd((F-F_LO)/F_SPAN,0,1) * clampd((C-C_LO)/C_SPAN,0,1);
        e->aff += e->lk*(affRaw - e->aff);
        for (int b = 0; b < e->nb; b++) {
            double rho2 = (e->eMS[b]*e->eMS[b])/(e->eM[b]*e->eS[b]+1e-18);
            double diffuse = DIFF_FLOOR + (1-DIFF_FLOOR)*(1-clampd(rho2,0,1));
            double w = W_INST[b] + (W_VOC[b]-W_INST[b])*e->aff;
            double t = base*w*diffuse*guard;
            double cap = sqrt(CAP_RATIO*e->eM[b]/(e->eS[b]+1e-18)) - 1; if (cap < 0) cap = 0;
            e->tgt[b] = t < cap ? t : cap;
        }
        double allowed = 1.08 + 0.25*amount - 1.0, bse = e->eMid+e->eSide;
        double aT = 1;
        if (e->eY > 1e-12) {
            double maxA = (-e->eSY + sqrt(e->eSY*e->eSY + e->eY*allowed*bse))/e->eY;
            aT = clampd(maxA, 0, 1);
        }
        e->aTgt = aT;
    }
    for (int b = 0; b < e->nb; b++) e->g[b] += (e->tgt[b] > e->g[b] ? e->gca : e->gcr)*(e->tgt[b]-e->g[b]);
    e->a += e->ak*(e->aTgt - e->a);
    if (affOut) *affOut = e->aff;
    return S + e->a*Y;
}

// Procesa la mezcla y, opcionalmente, nprobe «stems» con los mismos parámetros adaptativos (solo medición).
// trace (opcional, 6*n/CTRL dobles): a, aff, g0..g4 por bloque de control.
void new_run(const double *inL, const double *inR, long n, double sr, double amount,
             int nprobe, const double **pL, const double **pR, double **oPL, double **oPR,
             double *outL, double *outR, double *trace) {
    Exp e; exp_init(&e, sr);
    double width = 1 + amount*MAX_EXTRA_WIDTH;
    Probe *pr = nprobe ? calloc(nprobe, sizeof(Probe)) : NULL;
    for (int k = 0; k < nprobe; k++) for (int b = 0; b < e.nb; b++) pr[k].bs[b] = e.bs[b];
    for (long i = 0; i < n; i++) {
        double aff;
        double M = (inL[i]+inR[i])*0.5;
        double Sn = exp_sample(&e, inL[i], inR[i], width, amount, &aff);
        outL[i] = M + Sn; outR[i] = M - Sn;
        for (int k = 0; k < nprobe; k++) {
            double m = (pL[k][i]+pR[k][i])*0.5, s = (pL[k][i]-pR[k][i])*0.5, y = 0;
            for (int b = 0; b < e.nb; b++) y += e.g[b]*bq(&pr[k].bs[b], s);
            double sn = s + e.a*y; oPL[k][i] = m + sn; oPR[k][i] = m - sn;
        }
        if (trace && (i % CTRL) == 0) {
            long j = i/CTRL; trace[j*7] = e.a; trace[j*7+1] = e.aff;
            for (int b = 0; b < NB; b++) trace[j*7+2+b] = e.g[b];
        }
    }
    free(pr);
}

// Igual que old_run pero aplicando los mismos parámetros adaptativos a «stems» (solo medición).
void old_run_probe(const double *inL, const double *inR, long n, double sr, double amount,
                   int nprobe, const double **pL, const double **pR, double **oPL, double **oPR,
                   double *outL, double *outR) {
    Bq hp, lp; bq_hp(&hp, 150, sr); bq_lp(&lp, 6000, sr);
    Bq *php = calloc(nprobe ? nprobe : 1, sizeof(Bq)), *plp = calloc(nprobe ? nprobe : 1, sizeof(Bq));
    for (int k = 0; k < nprobe; k++) { php[k] = hp; plp[k] = lp; }
    int lpOn = sr*0.45 > 6000;
    double coef = 1 - exp(-1/(0.25*sr));
    double eM=0,eS=0,eC=0,eX=0;
    double width = 1 + amount*MAX_EXTRA_WIDTH;
    for (long i = 0; i < n; i++) {
        double M = (inL[i]+inR[i])*0.5, S = (inL[i]-inR[i])*0.5;
        double h = bq(&hp, S), x = h;
        if (lpOn) { double l = bq(&lp, h); x = l + 0.7*(h-l); }
        eM += coef*(M*M-eM); eS += coef*(S*S-eS); eC += coef*(S*x-eC); eX += coef*(x*x-eX);
        double ratio = eS/(eM+1e-9);
        double guard = clampd(1-(ratio-0.35), 0.25, 1);
        double gain = (width-1)*guard;
        double am = clampd((width-1)/MAX_EXTRA_WIDTH, 0, 1);
        double allowed = 1.08 + 0.25*am - 1.0;
        if (eX > 1e-12) {
            double base = eM+eS;
            double maxGain = (-eC + sqrt(eC*eC + eX*allowed*base))/eX;
            if (gain > maxGain) gain = maxGain < 0 ? 0 : maxGain;
        }
        double Sn = S + gain*x;
        outL[i] = M + Sn; outR[i] = M - Sn;
        for (int k = 0; k < nprobe; k++) {
            double m = (pL[k][i]+pR[k][i])*0.5, s = (pL[k][i]-pR[k][i])*0.5;
            double hh = bq(&php[k], s), xx = hh;
            if (lpOn) { double l = bq(&plp[k], hh); xx = l + 0.7*(hh-l); }
            double sn = s + gain*xx; oPL[k][i] = m + sn; oPR[k][i] = m - sn;
        }
    }
    free(php); free(plp);
}

// ----------------------------------------------------------------------------------------------- NUEVO v2: 12 bandas
#define NB2 12
typedef struct {
    double sr; int nb; double fc[NB2]; Bq bm[NB2], bs[NB2];
    double eM[NB2], eS[NB2], eMS[NB2], envS[NB2], mS[NB2], vS[NB2], cov[NB2], v[NB2];
    double envM, mM, vM; double g[NB2], tgt[NB2], wV[NB2];
    double a, aTgt, eMid, eSide, eSY, eY; int ctrl, vocLo, vocHi;
    double sk, ek, ck, gca, gcr, ak, lk;
} Exp2;
static double wv_of(double fc) { return fc < 250 ? 0.6 : fc < 400 ? 0.8 : fc < 3000 ? 1.15 : fc < 5000 ? 0.9 : 0.55; }
static void exp2_init(Exp2 *e, double sr) {
    memset(e, 0, sizeof(*e)); e->sr = sr; e->vocLo = 99; e->vocHi = -1;
    double r = pow(9600.0/150.0, 1.0/NB2);
    for (int b = 0; b < NB2; b++) {
        double f1 = 150*pow(r, b), f2 = f1*r, fc = sqrt(f1*f2);
        if (f2 < sr*0.45) { bq_bp(&e->bm[b], fc, fc/(f2-f1), sr); bq_bp(&e->bs[b], fc, fc/(f2-f1), sr); e->nb = b+1; }
        e->fc[b] = fc; e->wV[b] = wv_of(fc);
        if (fc >= 400 && fc <= 2500) { if (b < e->vocLo) e->vocLo = b; if (b > e->vocHi) e->vocHi = b; }
    }
    e->sk = 1-exp(-1/(STAT_TAU*sr)); e->ek = 1-exp(-1/(ENV_TAU*sr)); e->ck = 1-exp(-1/(COV_TAU*sr));
    e->gca = 1-exp(-1/(GAIN_ATTACK_TAU*sr)); e->gcr = 1-exp(-1/(GAIN_RELEASE_TAU*sr));
    e->ak = 1-exp(-1/(A_TAU*sr)); e->lk = 1-exp(-(double)CTRL/(AFF_TAU*sr)); e->a = 1; e->aTgt = 1;
}
#define W_I2 0.45
static double exp2_sample(Exp2 *e, double L, double R, double width, double amount) {
    double M = (L+R)*0.5, S = (L-R)*0.5, sb[NB2], mb[NB2], Y = 0, vm = 0;
    for (int b = 0; b < e->nb; b++) {
        sb[b] = bq(&e->bs[b], S); mb[b] = bq(&e->bm[b], M);
        e->eM[b] += e->sk*(mb[b]*mb[b]-e->eM[b]); e->eS[b] += e->sk*(sb[b]*sb[b]-e->eS[b]); e->eMS[b] += e->sk*(mb[b]*sb[b]-e->eMS[b]);
        Y += e->g[b]*sb[b];
        if (b >= e->vocLo && b <= e->vocHi) vm += fabs(mb[b]);
    }
    e->envM += e->ek*(vm-e->envM); e->mM += e->ck*(e->envM-e->mM);
    double dM = e->envM-e->mM; e->vM += e->ck*(dM*dM-e->vM);
    for (int b = 0; b < e->nb; b++) {
        e->envS[b] += e->ek*(fabs(sb[b])-e->envS[b]); e->mS[b] += e->ck*(e->envS[b]-e->mS[b]);
        double dS = e->envS[b]-e->mS[b]; e->vS[b] += e->ck*(dS*dS-e->vS[b]); e->cov[b] += e->ck*(dS*dM-e->cov[b]);
    }
    e->eMid += e->sk*(M*M-e->eMid); e->eSide += e->sk*(S*S-e->eSide); e->eSY += e->sk*(S*Y-e->eSY); e->eY += e->sk*(Y*Y-e->eY);
    if (++e->ctrl >= CTRL) {
        e->ctrl = 0; double base = width-1, sumS = 0, sumM = 0;
        for (int b = 0; b < e->nb; b++) { sumS += e->eS[b]; sumM += e->eM[b]; }
        double guard = clampd(1-(sumS/(sumM+1e-9)-0.35), 0.25, 1);
        for (int b = 0; b < e->nb; b++) {
            double C = e->cov[b]/sqrt(e->vS[b]*e->vM+1e-18);
            double vraw = clampd((C-C_LO)/C_SPAN, 0, 1);
            e->v[b] += e->lk*(vraw - e->v[b]);
            double rho2 = clampd((e->eMS[b]*e->eMS[b])/(e->eM[b]*e->eS[b]+1e-18), 0, 1);
            double diffuse = DIFF_FLOOR + (1-DIFF_FLOOR)*(1-rho2);
            double w = W_I2 + (e->wV[b]-W_I2)*e->v[b];
            double t = base*w*diffuse*guard;
            double cap = sqrt(CAP_RATIO*e->eM[b]/(e->eS[b]+1e-18)) - 1; if (cap < 0) cap = 0;
            e->tgt[b] = t < cap ? t : cap;
        }
        double allowed = 1.08 + 0.25*amount - 1.0, aT = 1;
        if (e->eY > 1e-12) { double mx = (-e->eSY + sqrt(e->eSY*e->eSY + e->eY*allowed*(e->eMid+e->eSide)))/e->eY; aT = clampd(mx, 0, 1); }
        e->aTgt = aT;
    }
    for (int b = 0; b < e->nb; b++) e->g[b] += (e->tgt[b] > e->g[b] ? e->gca : e->gcr)*(e->tgt[b]-e->g[b]);
    e->a += e->ak*(e->aTgt - e->a);
    return S + e->a*Y;
}
void new2_run(const double *inL, const double *inR, long n, double sr, double amount,
              int nprobe, const double **pL, const double **pR, double **oPL, double **oPR, double *outL, double *outR) {
    Exp2 e; exp2_init(&e, sr); double width = 1 + amount*MAX_EXTRA_WIDTH;
    Bq (*pb)[NB2] = nprobe ? calloc(nprobe, sizeof(Bq)*NB2) : NULL;
    for (int k = 0; k < nprobe; k++) for (int b = 0; b < e.nb; b++) pb[k][b] = e.bs[b];
    for (long i = 0; i < n; i++) {
        double M = (inL[i]+inR[i])*0.5, Sn = exp2_sample(&e, inL[i], inR[i], width, amount);
        outL[i] = M + Sn; outR[i] = M - Sn;
        for (int k = 0; k < nprobe; k++) {
            double m = (pL[k][i]+pR[k][i])*0.5, s = (pL[k][i]-pR[k][i])*0.5, y = 0;
            for (int b = 0; b < e.nb; b++) y += e.g[b]*bq(&pb[k][b], s);
            double sn = s + e.a*y; oPL[k][i] = m + sn; oPR[k][i] = m - sn;
        }
    }
    free(pb);
}

// ----------------------------------------------------------------------------------------------- NUEVO v3 (propuesta final)
// Sin detector vocal (las pruebas mostraron que no discrimina): 5 bandas, decorrelación por banda, guardián de
// anchura, tope respecto al centro por banda, tope de energía global y suavizado de ganancias.
static const double W3[NB] = {0.55, 1.00, 1.10, 0.90, 0.50};
typedef struct {
    int nb; Bq bm[NB], bs[NB]; double eM[NB], eS[NB], eMS[NB], g[NB], tgt[NB];
    double a, aTgt, eMid, eSide, eSY, eY; int ctrl; double sk, gca, gcr, ak;
} Exp3;
static void exp3_init(Exp3 *e, double sr) {
    memset(e, 0, sizeof(*e));
    for (int b = 0; b < NB; b++) if (EDGES[b+1] < sr*0.45) {
        double fc = sqrt(EDGES[b]*EDGES[b+1]), q = fc/(EDGES[b+1]-EDGES[b]);
        bq_bp(&e->bm[b], fc, q, sr); bq_bp(&e->bs[b], fc, q, sr); e->nb = b+1;
    }
    e->sk = 1-exp(-1/(STAT_TAU*sr)); e->gca = 1-exp(-1/(GAIN_ATTACK_TAU*sr)); e->gcr = 1-exp(-1/(GAIN_RELEASE_TAU*sr));
    e->ak = 1-exp(-1/(A_TAU*sr)); e->a = 1; e->aTgt = 1;
}
static double exp3_sample(Exp3 *e, double L, double R, double width, double amount) {
    double M = (L+R)*0.5, S = (L-R)*0.5, Y = 0;
    for (int b = 0; b < e->nb; b++) {
        double s = bq(&e->bs[b], S), m = bq(&e->bm[b], M);
        e->eM[b] += e->sk*(m*m-e->eM[b]); e->eS[b] += e->sk*(s*s-e->eS[b]); e->eMS[b] += e->sk*(m*s-e->eMS[b]);
        Y += e->g[b]*s;
    }
    e->eMid += e->sk*(M*M-e->eMid); e->eSide += e->sk*(S*S-e->eSide); e->eSY += e->sk*(S*Y-e->eSY); e->eY += e->sk*(Y*Y-e->eY);
    if (++e->ctrl >= CTRL) {
        e->ctrl = 0; double base = width-1, sumS = 0, sumM = 0;
        for (int b = 0; b < e->nb; b++) { sumS += e->eS[b]; sumM += e->eM[b]; }
        double guard = clampd(1-(sumS/(sumM+1e-9)-0.35), 0.25, 1);
        for (int b = 0; b < e->nb; b++) {
            double rho2 = clampd((e->eMS[b]*e->eMS[b])/(e->eM[b]*e->eS[b]+1e-18), 0, 1);
            double diffuse = DIFF_FLOOR + (1-DIFF_FLOOR)*(1-rho2);
            double t = base*W3[b]*diffuse*guard;
            double cap = sqrt(CAP_RATIO*e->eM[b]/(e->eS[b]+1e-18)) - 1; if (cap < 0) cap = 0;
            e->tgt[b] = t < cap ? t : cap;
        }
        double allowed = 1.08 + 0.25*amount - 1.0, aT = 1;
        if (e->eY > 1e-12) { double mx = (-e->eSY + sqrt(e->eSY*e->eSY + e->eY*allowed*(e->eMid+e->eSide)))/e->eY; aT = clampd(mx, 0, 1); }
        e->aTgt = aT;
    }
    for (int b = 0; b < e->nb; b++) e->g[b] += (e->tgt[b] > e->g[b] ? e->gca : e->gcr)*(e->tgt[b]-e->g[b]);
    e->a += e->ak*(e->aTgt - e->a);
    return S + e->a*Y;
}
void new3_run(const double *inL, const double *inR, long n, double sr, double amount,
              int nprobe, const double **pL, const double **pR, double **oPL, double **oPR, double *outL, double *outR, double *trace) {
    Exp3 e; exp3_init(&e, sr); double width = 1 + amount*MAX_EXTRA_WIDTH;
    Bq (*pb)[NB] = nprobe ? calloc(nprobe, sizeof(Bq)*NB) : NULL;
    for (int k = 0; k < nprobe; k++) for (int b = 0; b < e.nb; b++) pb[k][b] = e.bs[b];
    for (long i = 0; i < n; i++) {
        double M = (inL[i]+inR[i])*0.5, Sn = exp3_sample(&e, inL[i], inR[i], width, amount);
        outL[i] = M + Sn; outR[i] = M - Sn;
        for (int k = 0; k < nprobe; k++) {
            double m = (pL[k][i]+pR[k][i])*0.5, s = (pL[k][i]-pR[k][i])*0.5, y = 0;
            for (int b = 0; b < e.nb; b++) y += e.g[b]*bq(&pb[k][b], s);
            double sn = s + e.a*y; oPL[k][i] = m + sn; oPR[k][i] = m - sn;
        }
        if (trace && (i % CTRL) == 0) { long j = i/CTRL; trace[j*7] = e.a; for (int b = 0; b < NB; b++) trace[j*7+2+b] = e.g[b]; }
    }
    free(pb);
}
