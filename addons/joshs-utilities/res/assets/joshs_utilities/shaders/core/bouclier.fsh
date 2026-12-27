#version 330
#moj_import <joshs_utilities:effet.glsl>
#define E A.x
#define RUP A.y
#define BAL A.z
#define JOURB A.w
#define RUPC B.xyz
#define VAC B.w
#define AXED C0.xyz
#define AXE vec2(C0.w,D0.x)
#define NI 8
in vec3 P,N; flat in vec3 C; in float bord; flat in float hz; flat in float vie; flat in float front;
out vec4 fragColor;
void main(){ vec3 v=normalize(P-O);
 float ps=dot(normalize(N),v); float face=ps<0.?1.:.38; float fr=pow(1.-min(abs(ps),1.),5.);
 float px=fwidth(bord); float trait=1.-smoothstep(px*.6,px*1.8+.03,bord); trait*=clamp(.55/max(px,.01),0.,1.);
 vec3 t=teinte(E); vec3 col=vec3(0); float a=0.;
 float fatigue=1.-smoothstep(.15,.5,E); float vac=1.-fatigue*.45*step(.55,br(vec3(T*9.,floor(dot(P,AXED)*.2),1.)));
 // au repos : seulement le lisere de profil
 float repos=fr*.26*vac*(1.+.8*fatigue)*(.10+.90*smoothstep(-.1,.85,dot(normalize(N),normalize(vec3(-.55,.75,-.35)))))*(.75+.5*trait); col+=t*repos; a+=repos*.9;
 // chaque plaque s'allume d'un bloc quand l'onde l'atteint
 for(int i=0;i<NI;i++){ float ti=IMP[i].w; if(ti<0.||ti>1.6) continue; float f=FORCES[i/4][i%4]; float r=distance(P,IMP[i].xyz);
   float dc=distance(C,IMP[i].xyz), k=ti-dc/26.; if(k<0.) continue; float al=min(1.,k*25.)*exp(-4.2*k)*(1.6*exp(-dc*.46)+.22*exp(-dc*.13))*(1.-smoothstep(1.1,1.5,ti));
   float lp=max(px*1.3,.035); float liser=smoothstep(0.,lp,bord)*(1.-smoothstep(lp,lp*2.6,bord)); float deg=pow(1.-bord,2.2);
   col+=f*al*( t*(.13+.42*deg) + mix(t,vec3(1),.55)*liser*1.35 ); a+=f*al*(.22+.5*liser);
   col+=f*mix(t,vec3(1),.8)*(exp(-r*r*1.1)*2.6*exp(-9.*ti)); }
 if(front>0.){ float ff=front*(1.-abs(2.*front-1.)*.3); col+=t*(trait+.12)*ff+mix(t,vec3(1),.6)*pow(front,6.)*.5; a+=ff*trait*.4; }
 if(RUP>=0.){ if(vie>0.){ float e=1.-smoothstep(0.,.18,bord); vec3 b=mix(vec3(1.,.85,.7),vec3(1.,.16,.08),smoothstep(0.,.35,vie)); col=b*(e*1.5+.20)*(1.-vie)*.75; a=(e*.6+.2)*(1.-vie); }
  else { col+=vec3(1.,.25,.15)*(trait*.5+.03)*smoothstep(0.,.05,RUP); } }
 fragColor=vec4(col*face*(1.+.9*JOURB),clamp(a*face*(1.+1.2*JOURB),0.,1.))*VAC; }
