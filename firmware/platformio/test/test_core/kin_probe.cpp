#include <stdio.h>
#include "../../lib/EscavCore/src/Kinematics.h"
using namespace escav;
int main(){ struct T{float s,b,k,u;int hit;const char*src;} t[]={
 {0,0,0,0,0,"neutra CAD"},{0,0,0,3,0,"CAD limite cacamba +3.84"},{0,0,0,5,1,""},{0,0,1,0,0,"CAD braco +1.73"},{0,0,3,0,1,""},{0,2,0,0,0,"CAD lanca +2.9"},{0,4,0,0,1,""},
 {0,-20,-35,-20,0,"trabalho"},{0,30,-80,0,0,""},{0,20,-35,50,0,"ciclo"},{90,-35,-35,50,0,""},{0,-85,0,0,0,""},{0,-85,-130,0,0,""},{0,-85,-130,-90,0,""},{0,-85,-130,90,0,""},{0,-60,-60,90,0,""},{0,-60,-60,-90,0,""},{0,50,-130,0,0,""},{0,-85,35,0,0,""},{0,-30,30,0,0,""},{-90,50,-100,0,0,""},{0,-85,0,90,1,"CAD bate lanca"},{0,-85,35,60,1,"CAD bate torre/lanca"},{8,0,0,0,0,"CAD giro 8.17"},{9.5,0,0,0,1,"CAD giro bate chassi"},{0,-20,21,-20,0,"CAD braco max 21.39"},{0,-20,23,-20,1,""},{0,75,-35,-20,0,"CAD lanca max 75.2"},{0,77,-35,-20,1,""}};
 int bad=0; for(auto&x:t){ Pose p{{x.s,x.b,x.k,x.u}}; int h=checkPose(p,0.f); bool ok=(h!=0)==(x.hit!=0); bad+=!ok; printf("%s (%g,%g,%g,%g) -> %s %s\n",ok?"ok ":"XX ",x.s,x.b,x.k,x.u,hitName(h),x.src);} 
 V2 d=teeth(Pose{{0,-20,-35,-20}}); printf("dentes trabalho %.1f %.1f (CAD min x/z da cacamba 129.8 82.45)\n",d.x,d.z);
 for(auto&p:PRESETS) printf("preset %s: %s\n",p.name,hitName(checkPose(p.p,2.f)));
 printf("divergencias %d\n",bad); return bad; }
