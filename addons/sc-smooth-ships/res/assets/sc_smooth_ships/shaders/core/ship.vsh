#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:sample_lightmap.glsl>

layout(std140) uniform Ship {
    mat4 Pose;
    ivec4 World;       // block light, sky light (0 to 15)
    vec4 Shades[32];   // one brightness per face direction
};

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;          // block light ; sky light + 256 x face direction

uniform sampler2D Sampler2;

invariant gl_Position;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    vec3 pos = Pose[0].xyz * Position.x + Pose[1].xyz * Position.y + Pose[2].xyz * Position.z + Pose[3].xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);

    int face = UV2.y >> 8;
    // whole steps of 1/255, like a colour written by the game
    vec3 lit = floor(round(Color.rgb * 255.0) * Shades[face / 4][face % 4]) / 255.0;
    ivec2 light = ivec2(max(UV2.x, World.x), (UV2.y & 255) * World.y / 15);
    vertexColor = vec4(min(lit, 1.0), Color.a) * sample_lightmap(Sampler2, light);
    texCoord0 = UV0;
}
