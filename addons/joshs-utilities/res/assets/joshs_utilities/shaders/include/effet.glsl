#version 330

// Commun au bouclier et au champ de force. Tout est calcule dans le repere du vaisseau (bouclier) ou de l'ouverture (champ), en blocs.
layout(std140) uniform Effet {
    mat4 Vue;        // repere local -> camera
    mat4 Inverse;    // camera -> repere local
    vec4 OeilT;      // camera dans le repere local, temps
    vec4 A;
    vec4 B;
    vec4 C0;
    vec4 D0;
    vec4 IMP[8];     // bouclier : place de l'impact, age (negatif = aucun)
    vec4 FORCES[2];
};
#define O OeilT.xyz
#define T OeilT.w
float h31(vec3 p){ p=fract(p*vec3(.1031,.1030,.0973)); p+=dot(p,p.yzx+33.33); return fract((p.x+p.y)*p.z);}
float br(vec3 p){ vec3 i=floor(p),f=fract(p); f=f*f*(3.-2.*f);
 return mix(mix(mix(h31(i),h31(i+vec3(1,0,0)),f.x),mix(h31(i+vec3(0,1,0)),h31(i+vec3(1,1,0)),f.x),f.y),
            mix(mix(h31(i+vec3(0,0,1)),h31(i+vec3(1,0,1)),f.x),mix(h31(i+vec3(0,1,1)),h31(i+vec3(1,1,1)),f.x),f.y),f.z);}
float fil(vec3 p){ return 1.-abs(2.*br(p)-1.); }                       // crete : 1 sur un filament
vec3 teinte(float e){ vec3 b=vec3(.20,.55,1.), a=vec3(1.,.56,.10), r=vec3(1.,.13,.07); return e>.45? mix(a,b,smoothstep(.45,.62,e)) : mix(r,a,smoothstep(.16,.34,e)); }
