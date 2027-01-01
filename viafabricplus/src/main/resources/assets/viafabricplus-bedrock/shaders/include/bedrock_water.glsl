// Native classic water alpha (RenderChunk Transparent vertex shader in 1.26.60.5): a vertex alpha below 0.95 moves
// toward 1 over the camera distance divided by the fade distance. BedrockWaterSurface encodes water vertices with an
// alpha byte below 254: the upper bits hold the surface transparency in 126ths and the low bit marks flowing water.
// The result scales Java's water texture alpha (180) to the native texture alpha, 240 when still and 255 when flowing.
vec4 bedrock_water_color(vec4 color, float distance, float renderDistance) {
    int encoded = int(color.a * 255.0 + 0.5);
    if (encoded >= 254) return color;
    float transparency = float(encoded >> 1) / 126.0;
    if (transparency < 0.95) {
        // Native fog distance: the render distance less 1/16 of it up to 64 blocks, 8 up to 80 and 16 above.
        float margin = renderDistance <= 64.0 ? renderDistance / 16.0 : (renderDistance <= 80.0 ? 8.0 : 16.0);
        float fade = (renderDistance - margin) * 0.5 + 2.0;
        transparency = mix(transparency, 1.0, clamp(distance / fade, 0.0, 1.0));
    }
    return vec4(color.rgb, transparency * ((encoded & 1) == 1 ? 255.0 : 240.0) / 180.0);
}
