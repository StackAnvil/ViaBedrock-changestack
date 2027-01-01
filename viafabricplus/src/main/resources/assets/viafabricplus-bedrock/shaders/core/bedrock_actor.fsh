#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

#ifdef GLINT
#include <viafabricplus-bedrock:bedrock_glint.glsl>
uniform sampler2D BedrockGlintTexture;
layout(location = 7) in vec4 glintTexCoords;
#ifdef GLINT_LIGHTMAP
layout(location = 8) in vec3 glintTileLight;
#endif
#endif

#if defined(COLOR_MASK) || defined(COLOR_SECOND_TEXTURE)
layout(std140) uniform BedrockTintInfo {
    vec4 BedrockTint;
};
#endif
#ifdef PLAYER_NEAR_FADE
#include <viafabricplus-bedrock:bedrock_player_fade.glsl>
layout(location = 9) in float bedrockPlayerViewDepth;
#endif

uniform sampler2D Sampler0;
#ifdef PATTERN
#include <viafabricplus-bedrock:bedrock_pattern.glsl>
#endif
#if defined(PATTERN) || defined(MULTIPLICATIVE_TINT)
uniform sampler2D BedrockPatternTexture;
#endif
#ifdef MASKED_MULTITEXTURE
uniform sampler2D BedrockMaskTexture;
#endif
#ifdef USE_MULTITEXTURE
uniform sampler2D BedrockSecondTexture;
uniform sampler2D BedrockThirdTexture;
#endif
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
#ifndef IGNORE_LIGHTING
layout(location = 4) in vec4 lightMapColor;
#endif
layout(location = 5) in vec4 overlayColor;
layout(location = 6) in vec2 texCoord0;
layout(location = 0) out vec4 fragColor;

void main() {
#ifdef PLAYER_NEAR_FADE
    if (!bedrock_player_visible(bedrockPlayerViewDepth, gl_FragCoord.xy)) discard;
#endif
    vec4 color = texture(Sampler0, texCoord0);
#ifdef PATTERN
    color.rgb = bedrock_pattern_color(BedrockPatternTexture, texCoord0, color.rgb);
    color.a = vertexColor.a * ColorModulator.a;
#endif
#ifdef COLOR_MASK
#ifdef ALPHA_TEST
    if (color.a <= 0.0) {
        discard;
    }
#endif
    color.rgb = mix(color.rgb, color.rgb * BedrockTint.rgb, color.a);
    color.a *= BedrockTint.a;
#endif
#ifdef MULTIPLICATIVE_TINT
    // The pattern image carries the secondary palette tint; its alpha masks how much covers the base.
    vec4 patternLayer = texture(BedrockPatternTexture, texCoord0);
    color = mix(color, patternLayer, patternLayer.a);
#endif
#ifdef MASKED_MULTITEXTURE
    vec4 mask = texture(BedrockMaskTexture, texCoord0);
    float keepBase = clamp(ceil((mask.r + mask.g + mask.b) * (1.0 - mask.a)), 0.0, 1.0);
    color = mix(mask, color, keepBase);
#endif
#ifdef USE_MULTITEXTURE
    // Native multitexture layers share one UV set: markings overlay the base, then the armor/decor layer.
    vec4 secondLayer = texture(BedrockSecondTexture, texCoord0);
    vec4 thirdLayer = texture(BedrockThirdTexture, texCoord0);
#ifdef COLOR_SECOND_TEXTURE
    // Horse armor is a grayscale layer colored by the controller's armor color.
    thirdLayer.rgb = mix(thirdLayer.rgb, thirdLayer.rgb * BedrockTint.rgb, thirdLayer.a);
#endif
    color = mix(color, secondLayer, secondLayer.a);
    color = mix(color, thirdLayer, thirdLayer.a);
#endif
#ifdef USE_EMISSIVE
    // Native AlphaTestEmissive uses inverse alpha as the emissive mask and
    // discards only entirely empty texels, including their RGB channels.
#ifdef ALPHA_TEST
    if (dot(color, vec4(1.0)) <= 0.0) {
        discard;
    }
#endif
#ifndef PATTERN
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
#endif
    vec3 lighting = vertexColor.rgb * ColorModulator.rgb;
#ifndef IGNORE_LIGHTING
    lighting *= lightMapColor.rgb;
#endif
    color.rgb *= mix(vec3(1.0), lighting, color.a);
#else
    // Native ENTITY survives only when alpha is strictly above DiscardValue.x.
#if defined(ALPHA_TEST) && !defined(COLOR_MASK)
    if (color.a <= 0.5) {
        discard;
    }
#endif
#ifndef PATTERN
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
#endif
    color.rgb *= vertexColor.rgb * ColorModulator.rgb;
#ifndef IGNORE_LIGHTING
    color.rgb *= lightMapColor.rgb;
#endif
#endif
#ifdef GUI_PORTRAIT
    // Source alpha controls cutout and emission above. Surviving GUI fragments
    // carry material coverage, with control opacity independent of that sample.
    color.a = vertexColor.a * ColorModulator.a;
#endif
#ifndef PATTERN
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart,
        FogRenderDistanceEnd, FogColor);
#endif
#ifdef GLINT
    vec3 firstGlint = texture(BedrockGlintTexture, fract(glintTexCoords.xy)).rgb;
    vec3 secondGlint = texture(BedrockGlintTexture, fract(glintTexCoords.zw)).rgb;
    vec3 tileLight = BedrockGlintTileLight.rgb;
#ifdef GLINT_LIGHTMAP
    tileLight *= glintTileLight;
#endif
    vec3 glint = (firstGlint + secondGlint) * BedrockGlintColor.rgb * tileLight;
#ifdef PATTERN
    color.rgb += glint * glint;
#else
    fragColor.rgb += glint * glint;
    fragColor.a = abs((firstGlint.r + secondGlint.r) * BedrockGlintColor.a * BedrockGlintTileLight.a);
#ifdef GUI_PORTRAIT
    fragColor.a = vertexColor.a * ColorModulator.a;
#endif
#endif
#endif
#ifdef PATTERN
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart,
        FogRenderDistanceEnd, FogColor);
#endif
}
