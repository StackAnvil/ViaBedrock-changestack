#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform LightmapInfo {
    float SkyFactor;
    float BlockFactor;
    float NightVisionFactor;
    float DarknessScale;
    float BossOverlayWorldDarkeningFactor;
    float BrightnessFactor;
    vec3 BlockLightTint;
    vec3 SkyLightColor;
    vec3 AmbientColor;
    vec3 NightVisionColor;
} lightmapInfo;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 classicLight(vec2 index) {
    vec2 levels = index / 15.0;
    vec2 brightness = levels / (4.0 - 3.0 * levels);
    // LightmapInfo has no dimension ID. Recognize only the ambient colors sent by ClassicLighting.
    vec3 ambient = round(lightmapInfo.AmbientColor * 255.0);
    bool nether = all(equal(ambient, vec3(76.0, 64.0, 54.0)));
    bool endDimension = all(equal(ambient, vec3(61.0, 76.0, 68.0)));
    if (nether) brightness = min(brightness + 0.1, vec2(1.0));
    // The classic palette has steady block light. Java's block factor includes torch flicker.
    float block = brightness.x * 1.6;
    vec3 emission = block * vec3(1.0, 0.36 * block + 0.64, 0.6 * block * block + 0.4);
    vec3 sky = brightness.y * lightmapInfo.SkyLightColor * lightmapInfo.SkyFactor;
    // The registry floor already includes the final lift. Undo it before applying gamma.
    vec3 floorColor = max((lightmapInfo.AmbientColor - 0.03) / 0.96, vec3(0.0));
    vec3 color = (emission + sky) * 0.96 + floorColor;
    if (nether) {
        color = (emission + vec3(brightness.y)) * 0.96 + 0.03;
    } else if (endDimension) {
        // Use the available sky factor as a proxy for the End flash.
        vec3 flash = vec3(228.0, 93.0, 255.0) / 255.0 * brightness.y * lightmapInfo.SkyFactor;
        color = (emission + flash) * 0.75 + vec3(0.22, 0.28, 0.25);
    }
    float peak = max(max(color.r, color.g), color.b);
    color = mix(color, color / max(peak, 1.0 / 255.0), lightmapInfo.NightVisionFactor);
    color = mix(color, color * vec3(0.7, 0.6, 0.6), lightmapInfo.BossOverlayWorldDarkeningFactor);
    color = clamp(color - lightmapInfo.DarknessScale, 0.0, 1.0);
    vec3 inverse = 1.0 - color;
    vec3 gamma = 1.0 - inverse * inverse * inverse * inverse;
    color = mix(color, gamma, lightmapInfo.BrightnessFactor);
    return floor((color * 0.96 + 0.03) * 255.0) / 255.0;
}

void main() {
    // Java 26.4 samples at packed / 255 + half a texel. Bedrock uses packed / 240.
    // Resample the finished image so terrain and text keep their own shaders.
    vec2 position = clamp(floor(texCoord * 16.0) * (255.0 / 240.0) - 0.5, 0.0, 15.0);
    vec2 low = floor(position);
    vec2 high = ceil(position);
    vec2 weight = fract(position);
    vec3 bottom = mix(classicLight(low), classicLight(vec2(high.x, low.y)), weight.x);
    vec3 top = mix(classicLight(vec2(low.x, high.y)), classicLight(high), weight.x);
    fragColor = vec4(mix(bottom, top, weight.y), 1.0);
}
