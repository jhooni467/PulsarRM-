// Referencia en C de PhoneSpeakerProcessor.kt (mismo algoritmo, double). Solo para medir; no forma parte de la app.
#include <math.h>
#include <string.h>
#include <stdlib.h>
typedef struct { double b0,b1,b2,a1,a2,z1,z2; } Bq;
static inline double bq(Bq*f,double x){double y=f->b0*x+f->z1; f->z1=f->b1*x-f->a1*y+f->z2; f->z2=f->b2*x-f->a2*y; return y;}
static void bq_hp(Bq*f,double fc,double q,double sr){double w=2*M_PI*fc/sr,al=sin(w)/(2*q),c=cos(w),a0=1+al;f->b0=(1+c)/2/a0;f->b1=-(1+c)/a0;f->b2=f->b0;f->a1=-2*c/a0;f->a2=(1-al)/a0;f->z1=f->z2=0;}
static void bq_lp(Bq*f,double fc,double q,double sr){double w=2*M_PI*fc/sr,al=sin(w)/(2*q),c=cos(w),a0=1+al;f->b0=(1-c)/2/a0;f->b1=(1-c)/a0;f->b2=f->b0;f->a1=-2*c/a0;f->a2=(1-al)/a0;f->z1=f->z2=0;}
static void bq_bp(Bq*f,double fc,double q,double sr){double w=2*M_PI*fc/sr,al=sin(w)/(2*q),c=cos(w),a0=1+al;f->b0=al/a0;f->b1=0;f->b2=-al/a0;f->a1=-2*c/a0;f->a2=(1-al)/a0;f->z1=f->z2=0;}
static void bq_pk(Bq*f,double fc,double q,double db,double sr){double A=pow(10,db/40),w=2*M_PI*fc/sr,al=sin(w)/(2*q),c=cos(w),a0=1+al/A;f->b0=(1+al*A)/a0;f->b1=-2*c/a0;f->b2=(1-al*A)/a0;f->a1=-2*c/a0;f->a2=(1-al/A)/a0;f->z1=f->z2=0;}
static void bq_ls(Bq*f,double fc,double db,double sr){double A=pow(10,db/40),w=2*M_PI*fc/sr,c=cos(w),s=sin(w),al=s/2*sqrt(2.0),t=2*sqrt(A)*al;
 double a0=(A+1)+(A-1)*c+t; f->b0=A*((A+1)-(A-1)*c+t)/a0; f->b1=2*A*((A-1)-(A+1)*c)/a0; f->b2=A*((A+1)-(A-1)*c-t)/a0; f->a1=-2*((A-1)+(A+1)*c)/a0; f->a2=((A+1)+(A-1)*c-t)/a0; f->z1=f->z2=0;}
static inline double clampd(double x,double lo,double hi){return x<lo?lo:(x>hi?hi:x);}
static inline double coef(double tau,double sr){return 1-exp(-1/(tau*sr));}
#include "phone_speaker_ref.h"
