#version 330
#moj_import <minecraft:dynamictransforms.glsl>
in vec3 vue;
in float rang;
out vec4 fragColor;
// xyz : normale vers l'oeil, longueur 1 a 2 = eclat de l'onde ; w : distance
void main() {
    vec3 n = normalize(cross(dFdx(vue), dFdy(vue)));
    if (dot(n, vue) > 0.0) n = -n;
    float avance = ColorModulator.x;
    if (rang > avance) discard;
    float eclat = avance >= 1.0 ? 0.0 : 1.0 - smoothstep(0.0, 0.14, avance - rang);
    fragColor = vec4(n * (1.0 + eclat), length(vue));
}
