#version 330

// Every vertex attribute a shader pack may read, mixed into one colour: used once, off screen, to check that this
// graphics card reads our five vertex buffers like the single one of the game.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec4 Normal;
in ivec2 mc_Entity;
in vec2 mc_midTexCoord;
in vec4 at_tangent;
in vec4 at_midBlock;

out vec4 mixed;

void main() {
    gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.5, 1.0);
    mixed = vec4(
        Color.r + UV0.x * 3.0 + float(UV2.x) / 16.0 + Normal.x * 2.0 + at_midBlock.x * 3.0,
        Color.g + UV0.y * 3.0 + float(UV2.y) / 16.0 + Normal.y * 2.0 + at_tangent.x * 3.0,
        Color.b + mc_midTexCoord.x * 3.0 + float(mc_Entity.x) / 16.0 + Normal.z * 2.0 + at_tangent.y * 3.0 + at_midBlock.y * 2.0,
        Color.a + mc_midTexCoord.y * 3.0 + float(mc_Entity.y) / 16.0 + at_tangent.z * 2.0 + at_tangent.w * 3.0 + at_midBlock.z * 2.0 + Normal.w + at_midBlock.w);
}
