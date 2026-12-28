#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;

in float shade;
in float strength;
in vec2 uv;

out vec4 fragColor;

#if defined(AMBER)
const vec3 DEEP = vec3(0.10, 0.05, 0.00), BRIGHT = vec3(1.00, 0.70, 0.12);
#elif defined(LOST)
const vec3 DEEP = vec3(0.20, 0.03, 0.02), BRIGHT = vec3(1.00, 0.45, 0.34);
#else
const vec3 DEEP = vec3(0.05, 0.22, 0.48), BRIGHT = vec3(0.46, 0.82, 1.00);
#endif

void main() {
    vec4 skin = texture(Sampler0, uv);
    if (skin.a < 0.1) {
        discard;
    }
    // Le skin devient de la lumière : ses valeurs restent, ses couleurs presque plus.
    float light = pow(dot(skin.rgb, vec3(0.30, 0.59, 0.11)), 0.58) * shade;
    vec3 color = mix(DEEP, BRIGHT, light) + vec3(0.35 * light * light * light);
#ifndef AMBER
    color = mix(color, skin.rgb * shade * 1.15, 0.22);
#endif
    // Lignes de balayage collées au modèle, effacées quand il est trop petit pour qu'elles soient nettes.
    float v = uv.y * 128.0;
    float seconds = GameTime * 1200.0;
    float lines = 0.5 + 0.5 * sin((v - seconds * 1.5) * 6.28318);
    color *= 1.0 - 0.30 * lines * clamp(1.0 - fwidth(v) * 1.6, 0.0, 1.0);
    fragColor = vec4(color, strength) * ColorModulator;
}
