#version 330
#moj_import <joshs_utilities:effet.glsl>
#moj_import <minecraft:projection.glsl>
out vec2 coin;
flat out mat4 versLocal;
flat out float parPixel;
void main(){ vec2 q=vec2((gl_VertexID<<1)&2,gl_VertexID&2); coin=q; gl_Position=vec4(q*2.-1.,0.,1.); versLocal=Inverse*inverse(ProjMat); parPixel=2./ProjMat[1][1]; }
