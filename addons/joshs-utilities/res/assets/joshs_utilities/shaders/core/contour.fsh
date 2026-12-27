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
uniform sampler2D Profondeur;
in vec2 coin;
flat in mat4 versLocal;
flat in float parPixel;
out vec4 fragColor;
// contour de ce qui traverse : tout point de la scene a quelques centimetres du plan
void main(){ ivec2 taille=textureSize(Profondeur,0); float z=texelFetch(Profondeur,ivec2(gl_FragCoord.xy),0).r; if(z<=0.) discard;
 vec4 q=versLocal*vec4(coin*2.-1.,D0.z>.5?z:z*2.-1.,1.); vec3 P=q.xyz/q.w; vec3 dx=dFdx(P),dy=dFdy(P); float e=bordOuv(P.xy); if(e<.12) discard;
 vec3 n=normalize(cross(dx,dy)+vec3(0.,0.,1e-9)); float loin=distance(P,O);
 float h=abs(P.z-HC); float face=1.-.85*smoothstep(.55,.95,abs(n.z)); float px=loin*parPixel/float(taille.y); float g=exp(-pow(h/max(.045,px),2.))*1.5+exp(-h/.22)*.42; g*=face*ACT; if(!(g>=.02)) discard;
 fragColor=vec4((mix(vec3(.20,.55,1.),vec3(.85,.95,1.),clamp(g*.7,0.,1.)))*g*VAC,clamp(g*.4,0.,1.)); }
