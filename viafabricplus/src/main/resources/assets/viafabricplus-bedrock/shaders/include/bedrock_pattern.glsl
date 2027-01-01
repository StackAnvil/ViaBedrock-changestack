layout(std140) uniform BedrockPatternInfo {
    vec4 BedrockPatternCount;
    vec4 BedrockPatternColors[7];
    vec4 BedrockPatternUv[7];
};

vec3 bedrock_pattern_color(sampler2D atlas, vec2 uv, vec3 base) {
    for (int i = 0; i < int(BedrockPatternCount.x); i++) {
        vec4 layer = texture(atlas, uv * BedrockPatternUv[i].zw + BedrockPatternUv[i].xy)
            * BedrockPatternColors[i];
        base = mix(base, layer.rgb, layer.a);
    }
    return base;
}
