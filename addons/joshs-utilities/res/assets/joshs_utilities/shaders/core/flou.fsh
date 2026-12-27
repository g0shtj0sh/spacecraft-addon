#version 330
#moj_import <joshs_utilities:effet.glsl>
uniform sampler2D Image;
in vec2 texCoord;
out vec4 fragColor;
void main(){ vec4 s=vec4(0); float t=0.; for(int i=-6;i<=6;i++){ float w=exp(-float(i*i)/14.); s+=w*texture(Image,texCoord+A.xy*float(i)); t+=w; } fragColor=s/t; }
