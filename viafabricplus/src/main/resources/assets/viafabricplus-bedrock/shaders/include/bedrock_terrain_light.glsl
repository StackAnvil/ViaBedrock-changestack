// Java 26.4 unpacks RG8_UNORM as byte / 255. Full light is 15 * 16 in either channel.
vec4 bedrock_terrain_light(sampler2D lightmap, vec2 uv) {
    return texture(lightmap, clamp(uv * (255.0 / 240.0), vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
}
