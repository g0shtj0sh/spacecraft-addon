#version 330
#moj_import <joshs_utilities:effet.glsl>
#define OUV A
#define TEN B.x
#define VAC B.y
#define CEDE B.z
#define DECH B.w
#define BRE C0
#define ACT D0.x
#define HC D0.y
float bordOuv(vec2 p){ return min(min(p.x-OUV.x,OUV.z-p.x),min(p.y-OUV.y,OUV.w-p.y)); }
in vec3 P; in vec4 V; out vec4 fragColor;
void main(){ vec3 v=normalize(P-O);
 vec2 p=P.xy; float e=bordOuv(p); float demi=.5*min(OUV.z-OUV.x,OUV.w-OUV.y); vec3 bleu=vec3(.20,.55,1.), clair=vec3(.72,.90,1.);
 float ech=1.+.16*demi; float grain=(br(vec3(p/ech*1.1,T*1.5))-.5)*.55*ech+(br(vec3(p/ech*4.,T*3.))-.5)*.14*ech;
 if(DECH>0.){ float gr=(br(vec3(p/ech*.8,3.))-.5)*2.4*ech+(br(vec3(p/ech*2.6,7.))-.5)*.9*ech; float dm=length(OUV.zw-OUV.xy); grain=min(length(p-BRE.xy),length(p-BRE.zw)*1.35)+gr-DECH*DECH*dm*1.05-.02*dm*DECH; if(grain<0.) discard; }
 float lim=TEN*(demi+.8*ech); float k=lim-e; if(TEN<1.) k+=grain-.3*ech; if(TEN<1.&&k<0.) discard;      // tendu depuis les bords (alveole par alveole)
 float inc=1.-abs(v.z); float obl=inc*inc*inc;
 vec3 w=vec3(p*.42,T*.16); w.xy+=1.3*vec2(br(w+5.),br(w+11.)); float fl=pow(fil(w*1.3),7.);
 float proche=exp(-e/.05)*1.3+exp(-e/.30)*.55, halo=exp(-e/(.12*demi+.35))*.20, loin=.012+.012*br(vec3(p*.25,T*.22));
 vec3 col=clair*proche+bleu*(halo+loin)+bleu*fl*exp(-e/(.30*demi+.4))*.14+bleu*obl*(.10+.10*fl);
 float a=proche*.5+halo*.25;
 if(TEN<1.){ float f=exp(-k*2.2); col+=clair*f*1.0+bleu*pow(fil(vec3(p/ech*1.6,T)),6.)*exp(-k*.8/ech)*.9; a+=f*.4; }
 // l'objet : lisere qui epouse le bord du trou, vagues du voile (pentes calculees par la simulation)
 float x=max(V.x,0.), bordT=.045+.012*demi; vec2 pe=V.yz; float raide=length(pe); float reflet=max(dot(pe,normalize(vec2(-.5,.85))),0.);
 col+=V.w*(clair*exp(-x/(bordT*1.2))*1.5+bleu*exp(-x/(.09*demi))*.55*smoothstep(.45*demi,.2*demi,x)); a+=V.w*exp(-x/(bordT*1.2))*.5;
 col+=mix(bleu,clair,.35)*(1.-exp(-raide*raide*.9))*.22+clair*pow(min(reflet,1.4),2.)*.34+bleu*fl*min(raide,1.)*.08; a+=.10*min(raide,1.);
 float trou=smoothstep(-.6*bordT,.0,V.x); col*=trou; a*=trou;
 if(CEDE>0.){ vec3 amb=vec3(1.,.46,.12); float seg=br(vec3(p/ech*.9,floor(T*17.)*1.7)); float ok=mix(1.,smoothstep(.22+.30*CEDE,.42+.30*CEDE,seg),smoothstep(0.,.25,CEDE)); vec3 ch=vec3(dot(col,vec3(.4)))*amb*2.6; col=mix(col,ch,.8*CEDE)*(.12+.88*ok);
  float on=sin(length(p-BRE.xy)*3.2/ech-T*13.); col+=amb*CEDE*(pow(.5+.5*on,5.)*.22*exp(-length(p-BRE.xy)*.28/ech)+.05); a+=.10*CEDE; if(DECH>0.){ float g=max(grain,0.)/ech; col+=mix(amb,vec3(1.,.9,.75),exp(-g*6.))*(exp(-g*9.)*2.2+exp(-g*1.6)*.35); a+=exp(-g*5.)*.5; } }
 fragColor=vec4(col*VAC,clamp(a*VAC,0.,1.)); }
