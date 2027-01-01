layout(std140) uniform BedrockGlintInfo {
    vec4 BedrockGlintAnimation;
    vec4 BedrockGlintScale;
    vec4 BedrockGlintColor;
    vec4 BedrockGlintTileLight;
};

vec2 bedrock_glint_uv(vec2 uv, float offset, float angle) {
    vec2 centered = uv - 0.5;
    float c = cos(angle);
    float s = sin(angle);
    return (vec2(c * centered.x + s * centered.y + offset,
                 c * centered.y - s * centered.x) + 0.5) * BedrockGlintScale.xy;
}
