#version 330
uniform sampler2D Decor;
uniform sampler2D Image;
uniform sampler2D Halo;
in vec2 texCoord;
out vec4 fragColor;
void main(){ vec4 e=texture(Image,texCoord); vec3 x=e.rgb+texture(Halo,texCoord).rgb*.55; if(max(x.r,max(x.g,x.b))<.002) discard; vec3 b=texture(Decor,texCoord).rgb*(1.-.55*min(e.a,1.)); x=1.-exp(-x*1.15); fragColor=vec4(1.-(1.-b)*(1.-x),1.); }
