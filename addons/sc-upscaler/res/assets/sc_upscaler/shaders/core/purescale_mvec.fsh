#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D ObjMotion;
uniform sampler2D InDepth;

layout(std140) uniform MvecConfig {
    mat4 InvCurViewProj;
    mat4 PrevViewProj;
    vec4 CameraDelta;
    vec4 Params;     // profondeur 0..1, à l'endroit (proche = 0), proximité de la main (0 : pas dans l'image)
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    float d = texture(InDepth, texCoord).r;
    float pres = Params.y > 0.5 ? 1.0 - d : d;   // proche = 1, ciel = 0

    // La main suit l'écran.
    if (Params.z > 0.0 && pres > Params.z) {
        fragColor = vec4(0.0);
        return;
    }

    vec4 obj = texture(ObjMotion, texCoord);
    if (obj.a > 0.5) {
        fragColor = vec4(obj.xy, 0.0, 0.0);
        return;
    }

    vec2 prevUv = texCoord;
    vec4 rel = InvCurViewProj * vec4(texCoord * 2.0 - 1.0, Params.x > 0.5 ? d : d * 2.0 - 1.0, 1.0);
    if (abs(rel.w) > 1e-8) {
        // Le ciel est à l'infini : seule la rotation de la caméra le déplace.
        vec4 prevClip = PrevViewProj * vec4(rel.xyz / rel.w + (pres > 0.0 ? CameraDelta.xyz : vec3(0.0)), 1.0);
        if (prevClip.w > 0.0) prevUv = prevClip.xy / prevClip.w * 0.5 + 0.5;
    }

    fragColor = vec4(prevUv - texCoord, 0.0, 0.0);
}
