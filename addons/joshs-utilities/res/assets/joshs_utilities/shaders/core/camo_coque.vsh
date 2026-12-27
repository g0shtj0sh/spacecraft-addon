#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
in vec3 Position;
in vec2 UV0;
out vec3 vue;
out float rang;
void main() {
    vec4 p = ModelViewMat * vec4(Position, 1.0);
    vue = p.xyz;
    rang = UV0.x;
    gl_Position = ProjMat * p;
    gl_Position.z *= 1.002; // profondeur inversee : passe juste devant la coque normale
}
