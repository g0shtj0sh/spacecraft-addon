#version 330
#moj_import <joshs_utilities:effet.glsl>
#moj_import <minecraft:projection.glsl>
#define E A.x
#define RUP A.y
#define BAL A.z
#define JOURB A.w
#define RUPC B.xyz
#define VAC B.w
#define AXED C0.xyz
#define AXE vec2(C0.w,D0.x)
#define NI 8
in vec3 aP;
in vec3 aN;
in vec3 aC;
in vec3 aNC;
in vec2 aE;
out vec3 P,N; flat out vec3 C; out float bord; flat out float hz; flat out float vie; flat out float front;
mat3 rot(vec3 a,float t){ float c=cos(t),s=sin(t),o=1.-c; return mat3(c+a.x*a.x*o,a.x*a.y*o+a.z*s,a.x*a.z*o-a.y*s,a.x*a.y*o-a.z*s,c+a.y*a.y*o,a.y*a.z*o+a.x*s,a.x*a.z*o+a.y*s,a.y*a.z*o-a.x*s,c+a.z*a.z*o); }
void main(){ vec3 p=aP,n=aN; bord=aE.x; hz=aE.y; C=aC; vie=0.; front=0.;
 if(BAL<1.){ float k=(BAL*(AXE.y-AXE.x+5.)-(dot(aC,AXED)-AXE.x))/4.; front=1.-clamp(k*.5,0.,1.); k=clamp(k-hz*.35,0.,1.); p=aC+(p-aC)*k; if(k<=0.) p=vec3(1e6); }
 if(RUP>=0.){ float tau=RUP-distance(aC,RUPC)/60.-.10*hz; if(tau>0.){ vie=clamp(tau/1.25,0.,1.); vec3 ax=normalize(cross(aNC,vec3(hz-.5,fract(hz*7.)-.5,fract(hz*13.)-.5))+1e-4); mat3 m=rot(ax,(hz-.5)*vie*5.); p=aC+m*(p-aC)*(1.-vie*vie)*.94; n=m*n; p+=aNC*(1.-exp(-tau*2.2))*5.*(.5+hz); } }
 else { float a=0.; for(int i=0;i<NI;i++){ float dc=distance(aC,IMP[i].xyz), t=IMP[i].w-dc/26.; if(t>0.) a+=exp(-t*5.)*exp(-dc*.20)*min(1.,t*25.); } a=min(a,1.); p=aC+(p-aC)*(1.-.10*a)-aNC*.55*a; }
 P=p; N=n; gl_Position=ProjMat*(Vue*vec4(p,1.)); }
