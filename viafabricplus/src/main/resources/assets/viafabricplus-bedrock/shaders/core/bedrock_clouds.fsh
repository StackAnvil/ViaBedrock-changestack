#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:oit.glsl>
layout(location = 1) in vec4 vertexColor;
#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

void main() {
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, vertexColor.a);
    #else
        #ifdef OIT_ACCUMULATE
        fragColor = sampleColorForAccumulation(vertexColor);
        #else
        fragColor = vertexColor;
        #endif
    #endif
}
