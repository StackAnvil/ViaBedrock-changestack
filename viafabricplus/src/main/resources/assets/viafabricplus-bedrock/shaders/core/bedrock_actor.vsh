#version 330
#extension GL_ARB_separate_shader_objects : require

#ifndef IGNORE_LIGHTING
#include <minecraft:sample_lightmap.glsl>
uniform sampler2D Sampler2;
#endif
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

#ifdef GLINT
#include <viafabricplus-bedrock:bedrock_glint.glsl>
layout(location = 7) out vec4 glintTexCoords;
#ifdef GLINT_LIGHTMAP
layout(location = 8) out vec3 glintTileLight;
#endif
#endif

#ifdef PLAYER_NEAR_FADE
layout(location = 9) out float bedrockPlayerViewDepth;
#endif

uniform sampler2D Sampler1;
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
#ifndef IGNORE_LIGHTING
layout(location = 4) out vec4 lightMapColor;
#endif
layout(location = 5) out vec4 overlayColor;
layout(location = 6) out vec2 texCoord0;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
#ifdef PLAYER_NEAR_FADE
    bedrockPlayerViewDepth = -view.z;
#endif
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    if ((UV1.y & 32768) != 0) {
        vec3 rgb = vec3(UV1.x & 255, (UV1.x >> 8) & 255, UV1.y & 255) / 255.0;
        overlayColor = vec4(rgb, 1.0 - float((UV1.y >> 8) & 127) / 127.0);
    } else {
        overlayColor = texelFetch(Sampler1, UV1, 0);
    }
    // Native ENTITY shades world-space normals before the camera transform.
    vec3 normal = normalize(Normal);
    float verticalNormal = normal.y;
#if defined(NETHER_LIGHTING) && !defined(IGNORE_LIGHTING)
    verticalNormal = -verticalNormal;
#endif
    float shade = 0.45 - 0.1 * normal.x * normal.x + 0.1 * normal.z * normal.z
        + 0.35 * (1.0 - overlayColor.a) + 0.275 * (verticalNormal + 1.0);
    vertexColor = vec4(Color.rgb * shade, Color.a);
#ifndef IGNORE_LIGHTING
    lightMapColor = sample_lightmap(Sampler2, UV2);
#endif
#ifdef GLINT
    // Glint animates its two secondary UV pairs without moving the base texture.
    texCoord0 = UV0;
#ifdef GLINT_LIGHTMAP
    // The same texture sample as the base actor, before face shading or vertex tint.
    glintTileLight = ColorModulator.rgb;
#ifndef IGNORE_LIGHTING
    glintTileLight *= lightMapColor.rgb;
#endif
#endif
    // The draw's UV transform maps atlas coordinates to the item's own icon; it is the identity for actor textures.
    vec2 glintSource = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
    glintTexCoords = vec4(bedrock_glint_uv(glintSource, BedrockGlintAnimation.x, BedrockGlintAnimation.z),
                          bedrock_glint_uv(glintSource, BedrockGlintAnimation.y, BedrockGlintAnimation.w));
#else
    texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
#endif
}
