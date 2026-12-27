#version 330
#moj_import <joshs_utilities:effet.glsl>
#moj_import <minecraft:projection.glsl>
in vec3 aP;
in vec4 aV;
out vec3 P;
out vec4 V;
void main(){ P=aP; V=aV; gl_Position=ProjMat*(Vue*vec4(aP,1.)); }
