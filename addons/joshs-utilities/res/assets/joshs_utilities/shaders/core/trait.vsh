#version 330
#moj_import <joshs_utilities:effet.glsl>
#moj_import <minecraft:projection.glsl>
in vec3 aP;
in vec4 aC;
out vec4 teint;
void main(){ teint=aC; gl_Position=ProjMat*(Vue*vec4(aP,1.)); }
