#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform BedrockLightmapInfo {
    vec4 SkyColor;
    vec4 LightLevels[4];
    vec4 Factors; // sky factor, gamma factor, darkness pulse, night vision
    vec4 State; // lightning flash, End builder, End flash intensity, underwater vision
} lightmapInfo;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float brightness(int level) {
    return lightmapInfo.LightLevels[level / 4][level % 4];
}

void main() {
    int blockLevel = clamp(int(floor(texCoord.x * 16.0)), 0, 15);
    int skyLevel = clamp(int(floor(texCoord.y * 16.0)), 0, 15);
    float block = brightness(blockLevel) * 1.6;
    vec3 blockColor = vec3(block,
        ((block * 0.6 + 0.4) * 0.6 + 0.4) * block,
        (block * block * 0.6 + 0.4) * block);
    float sky = brightness(skyLevel);
    vec3 color;
    if (lightmapInfo.State.y != 0.0) {
        // The End adds flash-scaled sky light in a fixed purple tint, then lifts the sum.
        vec3 endSky = vec3(0.8941176533699036, 0.364705890417099, 1.0) * sky * lightmapInfo.State.z;
        color = (blockColor + endSky) * 0.75 + vec3(0.22, 0.28, 0.25);
    } else {
        float skyFactor = lightmapInfo.Factors.x;
        vec3 skyColor = vec3(sky);
        if (lightmapInfo.State.x == 0.0) {
            float tint = lightmapInfo.SkyColor.a * 0.3;
            skyColor = lightmapInfo.SkyColor.rgb * sky * tint
                + vec3((1.0 - tint) * (skyFactor * 0.95 + 0.05) * sky);
        }
        skyColor.rg *= skyFactor * 0.65 + 0.35;
        color = (blockColor + skyColor) * 0.96 + vec3(0.03);
    }
    float vision = lightmapInfo.Factors.w;
    if (vision > 0.0) {
        float maximum = max(max(color.r, color.g), color.b);
        color = color * (vision / maximum) + color * (1.0 - vision);
    }
    // Under water the builder repeats that normalization with the eased underwater visibility.
    float underwater = lightmapInfo.State.w;
    if (underwater > 0.0) {
        float maximum = max(max(color.r, color.g), color.b);
        color = color * (underwater / maximum) + color * (1.0 - underwater);
    }
    color = clamp(color - vec3(lightmapInfo.Factors.z), 0.0, 1.0);
    vec3 inverse = vec3(1.0) - color;
    vec3 gamma = vec3(1.0) - inverse * inverse * inverse * inverse;
    float gammaFactor = lightmapInfo.Factors.y;
    color = gamma * gammaFactor + color * (1.0 - gammaFactor);
    color = color * 0.96 + vec3(0.03);
    // Native image construction truncates channels to bytes before upload.
    color = floor(clamp(color, 0.0, 1.0) * 255.0) / 255.0;
    fragColor = vec4(color, 1.0);
}
