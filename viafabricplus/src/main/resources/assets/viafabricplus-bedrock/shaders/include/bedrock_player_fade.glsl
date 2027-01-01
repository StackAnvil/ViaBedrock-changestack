float bedrock_player_bayer(vec2 cell) {
    vec2 whole = floor(cell);
    return fract(whole.x * 0.5 + whole.y * whole.y * 0.75);
}

bool bedrock_player_visible(float viewDepth, vec2 pixel) {
    float distance = clamp(viewDepth, 0.0, 1.0);
    float coverage = distance * distance * (3.0 - distance * 2.0);
    vec2 cell = floor(pixel);
    float coarse = bedrock_player_bayer(cell * 0.25);
    float medium = bedrock_player_bayer(cell * 0.5);
    float fine = bedrock_player_bayer(cell);
    float threshold = (medium + coarse * 0.25) * 0.25 + 0.0078125 + fine;
    return coverage > threshold;
}
